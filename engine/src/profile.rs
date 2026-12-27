//! The three profiles, group by group. docs/TWEAKS.md explains them.
//!
//! Values stand in the order battery, balanced, performance. An empty value leaves
//! the node alone. Nodes that a phone doesn't have are skipped.

use crate::actions;
use crate::conf;
use crate::device::Device;
use crate::engine::Engine;
use crate::priority;

const CPU: &str = "/sys/devices/system/cpu";
const KERNEL: &str = "/proc/sys/kernel";

/// Also recognises what an earlier version set. If this text changes, keep the old one for that.
const DOZE_TIMES: &str = "inactive_to=60000,sensing_to=0,locating_to=0,location_accuracy=2000,\
motion_inactive_to=0,idle_after_inactive_to=0,idle_pending_to=60000,max_idle_pending_to=120000,\
idle_pending_factor=2.0,idle_to=900000,max_idle_to=21600000,idle_factor=2.0,\
max_temp_app_whitelist_duration=60000,mms_temp_app_whitelist_duration=30000,\
sms_temp_app_whitelist_duration=20000,light_after_inactive_to=10000,light_pre_idle_to=60000,\
light_idle_to=180000,light_idle_factor=2.0,light_max_idle_to=900000,\
light_idle_maintenance_min_budget=30000,light_idle_maintenance_max_budget=60000";

type Group = fn(&mut Engine, Mode, &Device);

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Mode {
    Battery,
    Balanced,
    Performance,
}

impl Mode {
    pub fn from_name(name: &str) -> Option<Mode> {
        [Mode::Battery, Mode::Balanced, Mode::Performance].into_iter().find(|mode| mode.name() == name)
    }

    pub fn name(self) -> &'static str {
        self.pick("battery", "balanced", "performance")
    }

    fn pick<T>(self, battery: T, balanced: T, performance: T) -> T {
        match self {
            Mode::Battery => battery,
            Mode::Balanced => balanced,
            Mode::Performance => performance,
        }
    }
}

pub fn apply(e: &mut Engine, mode: Mode) -> bool {
    e.note(&format!("notify: applying : {}", mode.name()));
    let file = e.dir.join(format!("custom/{}.conf", mode.name()));
    if let Ok(custom) = conf::load(&file) {
        e.custom = custom;
    }
    let device = Device::detect(e);

    let groups: [(&str, Group); 15] = [
        ("renice", |e, _, _| priority::apply(e)),
        ("cpu", cpu),
        ("gpu", gpu),
        ("io", io),
        ("sched", sched),
        ("stune", stune),
        ("thermal", thermal),
        ("vm", vm),
        ("fs", fs),
        ("display", display),
        ("ksm", ksm),
        ("kernel", kernel),
        ("network", network),
        ("doze", doze),
        ("system", |e, mode, _| actions::set_saver(e, mode == Mode::Battery)),
    ];
    for (name, group) in groups {
        if e.wants(name) {
            group(e, mode, &device);
        }
        // If a write crashes the phone, the log shows how far it got.
        e.flush();
    }
    actions::apply_features(e);
    let hz = limit(e, "APP_FPS").and_then(|hz| hz.try_into().ok());
    actions::app_fps(e, hz);
    e.print_summary();
    e.note(&format!("notify: Applied : {}", mode.name()));
    true
}

fn write_all(e: &mut Engine, folder: &str, nodes: &[(&str, &str)]) {
    for (node, value) in nodes {
        e.write(&format!("{folder}/{node}"), value);
    }
}

fn limit(e: &Engine, name: &str) -> Option<u64> {
    e.custom.get(name)?.parse().ok()
}

/// Ramp-up delays, boost and frequency limits, in kHz and microseconds.
fn cpu(e: &mut Engine, mode: Mode, device: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    // The kernel group sets these too, and its values win.
    let kernel = e.includes("kernel");
    let own = |a, b, c| if kernel { "" } else { mode.pick(a, b, c) };
    let top = device.cpu_max.unwrap_or(0);
    let hispeed = mode.pick(top / 2, top, u32::MAX.into()).to_string();
    for folder in &device.clusters {
        let governors = e.read(&format!("{folder}/scaling_available_governors")).unwrap_or_default();
        if governors.contains("schedutil") {
            e.write(&format!("{folder}/scaling_governor"), "schedutil");
            let nodes = [
                ("up_rate_limit_us", v("8000", "4000", "500")),
                ("down_rate_limit_us", v("32000", "16000", "20000")),
                ("pl", v("0", "0", "1")),
                ("iowait_boost_enable", own("0", "0", "1")),
                ("rate_limit_us", v("32000", "16000", "20000")),
                ("hispeed_load", v("99", "89", "80")),
                ("hispeed_freq", &hispeed),
            ];
            write_all(e, &format!("{folder}/schedutil"), &nodes);
        } else if governors.contains("interactive") {
            e.write(&format!("{folder}/scaling_governor"), "interactive");
            let nodes = [
                ("timer_rate", v("50000", "40000", "20000")),
                ("boost", own("0", "0", "1")),
                ("timer_slack", own("50000", "40000", "20000")),
                ("use_migration_notif", "1"),
                ("ignore_hispeed_on_notif", "1"),
                ("use_sched_load", "1"),
                ("fastlane", "1"),
                ("fast_ramp_down", v("1", "0", "0")),
                ("sampling_rate", own("50000", "40000", "20000")),
                ("sampling_rate_min", v("75000", "50000", "20000")),
                ("min_sample_time", v("75000", "50000", "20000")),
                ("go_hispeed_load", v("99", "89", "80")),
                ("hispeed_freq", &hispeed),
            ];
            write_all(e, &format!("{folder}/interactive"), &nodes);
        }
    }

    // How far a touch raises the clocks. Each core gets a step of its own table.
    let boost = "/sys/module/cpu_boost/parameters";
    if e.is_dir(boost) {
        if mode == Mode::Performance {
            let map = device.boost_map(e, 60);
            e.write(&format!("{boost}/input_boost_freq"), &map);
        }
        e.write(&format!("{boost}/input_boost_ms"), v("0", "", "128"));
    }
    let boost = "/sys/module/cpu_input_boost/parameters";
    if e.is_dir(boost) {
        e.write(&format!("{boost}/input_boost_duration"), v("0", "", "128"));
        if mode == Mode::Performance {
            for (node, cluster) in [("hp", device.clusters.last()), ("lp", device.clusters.first())] {
                let table = cluster.and_then(|folder| device.cpu_table(e, folder));
                let step = table.map(|t| t.floor(60).to_string()).unwrap_or_default();
                e.write(&format!("{boost}/input_boost_freq_{node}"), &step);
            }
        }
    }

    // Battery stops near each cluster's efficiency knee, where more speed costs far
    // more energy. Performance starts warm but can still idle: a core that is pinned
    // at its maximum heats up and throttles.
    let ceiling = limit(e, "CPU_CEILING_PCT").unwrap_or(mode.pick(70, 100, 100));
    device.set_cpu_limits(e, mode.pick(0, 0, 30), ceiling);

    if mode != Mode::Performance {
        for core in e.list(CPU, |name| name.starts_with("cpu")) {
            let control = format!("{CPU}/{core}/core_ctl");
            if e.exists(&format!("{control}/enable")) {
                e.write(&format!("{control}/enable"), "1");
            } else {
                e.write_if_present(&format!("{control}/disable"), "0");
            }
        }
    }
    e.write_if_present(&format!("{CPU}/cpuidle/use_deepest_state"), v("1", "1", "0"));
}

/// Frame response versus idle power. Frequencies are in Hz.
fn gpu(e: &mut Engine, mode: Mode, device: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    if let Some(gpu) = &device.gpu {
        let table = device.gpu_table(e, gpu);
        let stock_max = e.read(&format!("{gpu}/max_gpuclk"));
        let max = match (limit(e, "GPU_CEILING_PCT").or(mode.pick(Some(70), None, None)), &table) {
            (Some(percent), Some(table)) => table.ceil(percent).to_string(),
            (_, Some(table)) => stock_max.unwrap_or_else(|| table.ceil(100).to_string()),
            _ => stock_max.unwrap_or_default(),
        };
        let min = table.map(|t| t.floor(mode.pick(0, 0, 40)).to_string()).unwrap_or_default();
        let level = e.read(&format!("{gpu}/{}", v("min_pwrlevel", "min_pwrlevel", "max_pwrlevel")));
        let nodes = [
            ("throttling", "1"),
            ("thermal_pwrlevel", "0"),
            ("devfreq/adrenoboost", v("0", "0", "2")),
            ("force_no_nap", "0"),
            ("bus_split", v("1", "1", "0")),
            ("devfreq/max_freq", &max),
            ("devfreq/min_freq", &min),
            ("default_pwrlevel", level.as_deref().unwrap_or_default()),
            ("force_bus_on", "0"),
            ("force_clk_on", "0"),
            ("force_rail_on", "0"),
            ("idle_timer", v("36", "96", "80")),
        ];
        write_all(e, gpu, &nodes);
    } else {
        e.log("skip: no known GPU controls");
    }

    e.write_if_present("/proc/gpufreq/gpufreq_limited_thermal_ignore", "0");
    e.write_if_present("/proc/mali/dvfs_enable", "1");
    e.write_if_present("/sys/module/pvrsrvkm/parameters/gpu_dvfs_enable", "1");
    e.write_if_present("/sys/module/simple_gpu_algorithm/parameters/simple_gpu_activate", "1");

    let idler = "/sys/module/adreno_idler/parameters";
    if e.is_dir(idler) {
        let nodes = [
            ("adreno_idler_active", v("Y", "Y", "N")),
            ("adreno_idler_idleworkload", v("10000", "6000", "")),
            ("adreno_idler_downdifferential", v("35", "25", "")),
            ("adreno_idler_idlewait", v("15", "25", "")),
        ];
        write_all(e, idler, &nodes);
    }
}

/// Read-ahead (KiB), queue depth and merging.
fn io(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let read_ahead = limit(e, "IO_READ_AHEAD").map(|kb| kb.to_string());
    let nodes = [
        ("add_random", "0"),
        ("iostats", "0"),
        ("read_ahead_kb", read_ahead.as_deref().unwrap_or(v("128", "128", "512"))),
        ("nomerges", v("0", "2", "2")),
        ("rq_affinity", v("0", "1", "2")),
    ];
    for disk in e.list("/sys/block", |_| true) {
        let disk = format!("/sys/block/{disk}");
        if !e.is_dir(&format!("{disk}/queue")) {
            continue;
        }
        write_all(e, &format!("{disk}/queue"), &nodes);
        // Loop, RAM and mapped devices have no queue of their own. The kernel would
        // still pause each one, for up to 0.1 s, before it refuses the value.
        if e.exists(&format!("{disk}/device")) {
            e.write(&format!("{disk}/queue/nr_requests"), v("64", "64", "256"));
        }
    }
}

/// Task wake-up, migration and fairness. Newer kernels no longer have most of these.
fn sched(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let features = v(
        "NEXT_BUDDY TTWU_QUEUE NO_WAKEUP_PREEMPTION NO_GENTLE_FAIR_SLEEPERS ARCH_POWER",
        "NEXT_BUDDY TTWU_QUEUE NO_GENTLE_FAIR_SLEEPERS WAKEUP_PREEMPTION",
        "NEXT_BUDDY TTWU_QUEUE NO_GENTLE_FAIR_SLEEPERS NO_WAKEUP_PREEMPTION",
    );
    for feature in features.split(' ') {
        e.write_if_present("/sys/kernel/debug/sched_features", feature);
    }
    let nodes = [
        ("sched_child_runs_first", v("1", "0", "0")),
        ("sched_boost", v("0", "0", "1")),
        ("perf_cpu_time_max_percent", v("10", "15", "25")),
        ("sched_autogroup_enabled", "1"),
        ("random/urandom_min_reseed_secs", "90"),
        ("sched_tunable_scaling", "0"),
        ("sched_latency_ns", v("8000000", "4000000", "10000000")),
        ("sched_min_granularity_ns", v("2000000", "500000", "1666666")),
        ("sched_wakeup_granularity_ns", v("4000000", "2000000", "5000000")),
        ("sched_migration_cost_ns", "5000000"),
        ("sched_min_task_util_for_colocation", "0"),
        ("sched_nr_migrate", v("8", "32", "128")),
        ("sched_schedstats", "0"),
        ("sched_sync_hint_enable", "0"),
        ("sched_user_hint", "0"),
        ("sched_conservative_pl", v("", "", "0")),
    ];
    write_all(e, KERNEL, &nodes);
    e.write_if_present("/sys/kernel/sched/gentle_fair_sleepers", v("0", "1", "0"));
    // The kernel group sets these too, and its values win.
    if !e.includes("kernel") {
        let nodes = [
            ("random/read_wakeup_threshold", v("64", "64", "128")),
            ("random/write_wakeup_threshold", v("128", "256", "1024")),
        ];
        write_all(e, KERNEL, &nodes);
        quiet_console(e);
    }
}

/// Boost for visible apps, on kernels before uclamp.
fn stune(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    if !e.is_dir("/dev/stune") {
        return;
    }
    let groups = [
        ("background/", "0", "0"),
        ("foreground/", v("0", "0", "50"), v("1", "1", "0")),
        ("rt/", "0", "0"),
        ("top-app/", v("5", "10", "50"), v("1", "1", "0")),
        ("", "0", "0"),
    ];
    for (group, boost, prefer_idle) in groups {
        e.write(&format!("/dev/stune/{group}schedtune.boost"), boost);
        e.write(&format!("/dev/stune/{group}schedtune.prefer_idle"), prefer_idle);
    }
}

/// Performance turns the vendor's limits off, which can raise the temperature.
fn thermal(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    if e.is_dir("/sys/module/msm_thermal") {
        let nodes = [
            ("vdd_restriction/enabled", v("1", "0", "0")),
            ("core_control/enabled", v("1", "1", "0")),
            ("parameters/enabled", v("Y", "Y", "N")),
        ];
        write_all(e, "/sys/module/msm_thermal", &nodes);
    }
    e.write_if_present("/sys/module/workqueue/parameters/power_efficient", v("Y", "Y", "N"));
    e.write_if_present(&format!("{CPU}/sched_mc_power_savings"), v("2", "1", "0"));
}

/// Writeback, swapping and reclaim. Dropping the caches is left to "Free RAM":
/// right after it every app has to load from storage again.
fn vm(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let swappiness = limit(e, "VM_SWAPPINESS").unwrap_or(100).to_string();
    let nodes = [
        ("dirty_background_ratio", v("5", "10", "5")),
        ("dirty_ratio", v("50", "30", "20")),
        ("dirty_expire_centisecs", v("3000", "1000", "500")),
        ("dirty_writeback_centisecs", "3000"),
        ("page-cluster", "0"),
        ("stat_interval", "60"),
        ("swappiness", &swappiness),
        ("laptop_mode", "0"),
        ("vfs_cache_pressure", v("50", "50", "200")),
    ];
    write_all(e, "/proc/sys/vm", &nodes);
}

fn fs(e: &mut Engine, _: Mode, _: &Device) {
    let nodes = [("dir-notify-enable", "0"), ("lease-break-time", "20"), ("leases-enable", "1")];
    write_all(e, "/proc/sys/fs", &nodes);
}

/// Touch boost, double tap to wake and panel power.
fn display(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    e.write_if_present("/sys/touchpanel/double_tap", "1");
    e.write_if_present("/proc/tp_gesture", "1");
    let touch = ["/sys/module/msm_performance/parameters/touchboost", "/sys/power/pnpmgr/touch_boost"];
    if let Some(node) = touch.iter().find(|node| e.exists(node)) {
        e.write(node, v("0", "0", "1"));
    }
    e.write_if_present("/sys/module/battery_saver/parameters/enabled", v("Y", "", "N"));
    e.write_if_present("/sys/kernel/sched/arch_power", v("", "", "0"));
    e.write_if_present("/sys/module/pm2/parameters/idle_sleep_mode", v("", "Y", "N"));
    e.write_if_present("/sys/class/lcd/panel/power_reduce", v("1", "0", "0"));
}

/// Merging equal memory pages saves RAM and costs CPU time.
fn ksm(e: &mut Engine, mode: Mode, _: &Device) {
    let run = ["/sys/kernel/mm/ksm/run", "/sys/kernel/mm/uksm/run"];
    if let Some(node) = run.iter().find(|node| e.exists(node)) {
        e.write(node, mode.pick("0", "1", "1"));
    }
}

/// Governor flags, CPU shares and wakeups.
fn kernel(e: &mut Engine, mode: Mode, device: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let flags = [
        ("boost", v("0", "1", "1")),
        ("io_is_busy", v("0", "1", "1")),
        ("iowait_boost_enable", v("0", "1", "1")),
        ("sampling_rate", v("50000", "20000", "10000")),
        ("timer_slack", v("20000", "10000", "5000")),
    ];
    // Governors keep their settings per cluster or in one common folder.
    let common = format!("{CPU}/cpufreq");
    for parent in device.clusters.iter().chain([&common]) {
        for folder in e.list(parent, |_| true) {
            let folder = format!("{parent}/{folder}");
            if e.is_dir(&folder) {
                for (flag, value) in flags {
                    e.write_if_present(&format!("{folder}/{flag}"), value);
                }
            }
        }
    }

    e.write(&format!("{KERNEL}/sched_cfs_boost"), v("0", "0", "1"));
    let is_group = |name: &str| {
        ["top-app", "foreground", "system-background", "background"].contains(&name)
            || name.starts_with("bg_")
    };
    for group in e.list("/dev/cpuctl", is_group) {
        let shares = if group.contains("background") { v("10", "22", "5") } else { v("40", "52", "80") };
        e.write_if_present(&format!("/dev/cpuctl/{group}/cpu.shares"), shares);
    }
    let nodes = [
        ("random/read_wakeup_threshold", v("64", "128", "256")),
        ("random/write_wakeup_threshold", v("256", "512", "1024")),
    ];
    write_all(e, KERNEL, &nodes);
    quiet_console(e);

    if mode == Mode::Battery {
        let wakeup = "/sys/module/wakeup/parameters";
        let is_network = |name: &str| {
            (name.starts_with("enable_wlan") && name.ends_with("_ws")) || name == "enable_qcom_rx_wakelock_ws"
        };
        for switch in e.list(wakeup, is_network) {
            e.write(&format!("{wakeup}/{switch}"), "N");
        }
    }
}

/// Stops programs from writing to the kernel log, which costs wakeups.
fn quiet_console(e: &mut Engine) {
    // A choice on the kernel's command line is locked.
    let locked = e.read("/proc/cmdline").is_some_and(|line| line.contains("printk.devkmsg="));
    if !locked {
        e.write(&format!("{KERNEL}/printk_devkmsg"), "off");
    }
}

/// TCP timeouts and socket buffers.
fn network(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let most = v("4194304", "6291456", "12582912");
    let nodes = [
        ("ipv4/tcp_fin_timeout", v("20", "30", "30")),
        ("ipv4/tcp_tw_reuse", "1"),
        ("ipv4/tcp_keepalive_time", v("300", "600", "600")),
        ("ipv4/tcp_rmem", &format!("4096 87380 {most}")),
        ("ipv4/tcp_wmem", &format!("4096 {} {most}", v("16384", "87380", "87380"))),
        ("core/rmem_max", most),
        ("core/wmem_max", most),
    ];
    write_all(e, "/proc/sys/net", &nodes);
}

/// Battery enters idle earlier, which can delay background work. Timings that the user set stay.
fn doze(e: &mut Engine, mode: Mode, _: &Device) {
    // Android shows "null" for a setting that isn't there.
    let current = e.setting("global", "device_idle_constants").unwrap_or_else(|| "null".into());
    if mode == Mode::Battery {
        if current == "null" || current == DOZE_TIMES {
            e.put_setting("global", "device_idle_constants", DOZE_TIMES);
            e.log("doze: aggressive idle timings on");
        } else {
            e.log("doze: kept your own idle timings");
        }
        e.start("dumpsys", &["deviceidle", "enable", "all"]);
    } else if current == DOZE_TIMES {
        e.delete_setting("global", "device_idle_constants");
    }
}
