//! The four profiles, group by group. docs/TWEAKS.md explains them.
//!
//! Values stand in the order battery, balanced, performance. Gaming starts from
//! performance and goes further where the code says so. An empty value leaves the node alone. Nodes that a phone doesn't have are skipped.

use crate::actions;
use crate::conf;
use crate::device::{Device, Table};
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
    Gaming,
}

impl Mode {
    pub fn from_name(name: &str) -> Option<Mode> {
        [Mode::Battery, Mode::Balanced, Mode::Performance, Mode::Gaming]
            .into_iter()
            .find(|mode| mode.name() == name)
    }

    pub fn name(self) -> &'static str {
        match self {
            Mode::Gaming => "gaming",
            _ => self.pick("battery", "balanced", "performance"),
        }
    }

    fn is_fast(self) -> bool {
        self.pick(false, false, true)
    }

    fn pick<T>(self, battery: T, balanced: T, performance: T) -> T {
        match self {
            Mode::Battery => battery,
            Mode::Balanced => balanced,
            Mode::Performance | Mode::Gaming => performance,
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
    release_pins(e, &device);
    actions::apply_features(e);
    let unthrottled = mode == Mode::Gaming && e.includes("thermal");
    actions::gaming_throttle(e, !unthrottled);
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

/// For what only Gaming changes. Otherwise the phone's own value comes back.
fn while_gaming(e: &mut Engine, on: bool, node: &str, value: &str) {
    if on {
        e.write_if_present(node, value);
    } else if let Some(own) = e.original(node) {
        if e.read(node).as_ref() != Some(&own) {
            e.write(node, &own);
        }
    }
}

/// A group that is off leaves its values as they are, but never what Gaming pinned.
fn release_pins(e: &mut Engine, device: &Device) {
    if !e.includes("cpu") {
        for folder in &device.clusters {
            while_gaming(e, false, &format!("{folder}/scaling_min_freq"), "");
        }
        for node in core_controls(e).into_iter().flatten() {
            while_gaming(e, false, &node, "");
        }
        memory_bus(e, false);
    }
    if !e.includes("gpu") {
        release_gpu(e);
        if let Some(limits) = device.gpu_limits(e) {
            while_gaming(e, false, &limits.min_node, "");
        }
        while_gaming(e, false, "/proc/gpufreq/gpufreq_limited_thermal_ignore", "");
        for node in ["throttling", "force_no_nap", "force_bus_on", "force_clk_on", "force_rail_on"] {
            if let Some(gpu) = &device.gpu {
                while_gaming(e, false, &format!("{gpu}/{node}"), "");
            }
        }
    }
    if !e.includes("io") {
        storage_awake(e, false);
    }
    if !e.includes("sched") {
        while_gaming(e, false, &format!("{KERNEL}/sched_boost"), "");
    }
}

/// The nodes that let the kernel park cores: those named `enable` and those named `disable`.
fn core_controls(e: &Engine) -> [Vec<String>; 2] {
    let cores = e.list(CPU, |name| name.starts_with("cpu"));
    let named = |file: &str| {
        let nodes = cores.iter().map(|core| format!("{CPU}/{core}/core_ctl/{file}"));
        nodes.filter(|node| e.exists(node)).collect::<Vec<_>>()
    };
    let enable = named("enable");
    let disable = if enable.is_empty() { named("disable") } else { Vec::new() };
    [enable, disable]
}

/// Full speed for the memory and cache buses, which otherwise follow the load.
fn memory_bus(e: &mut Engine, on: bool) {
    let class = "/sys/class/devfreq";
    let is_bus = |name: &str| {
        ["cpubw", "gpubw", "llcc", "ddr", "l3", "devfreq_mif"].iter().any(|part| name.contains(part))
            && !["npu", "cdsp", "snoc"].iter().any(|part| name.contains(part))
    };
    for bus in e.list(class, is_bus) {
        let max = e.read(&format!("{class}/{bus}/max_freq")).unwrap_or_default();
        while_gaming(e, on, &format!("{class}/{bus}/min_freq"), &max);
    }
    // Qualcomm since kernel 5.10
    for bus in ["DDR", "LLCC", "L3"] {
        let bus = format!("{CPU}/bus_dcvs/{bus}");
        let max = e.read(&format!("{bus}/hw_max_freq")).unwrap_or_default();
        while_gaming(e, on, &format!("{bus}/boost_freq"), &max);
    }
}

/// Keeps UFS storage at full clock instead of slowing down between requests.
fn storage_awake(e: &mut Engine, on: bool) {
    let devices = "/sys/bus/platform/devices";
    for ufs in e.list(devices, |name| name.contains("ufs")) {
        for switch in ["clkscale_enable", "clkgate_enable"] {
            while_gaming(e, on, &format!("{devices}/{ufs}/{switch}"), "0");
        }
    }
}

/// Fixes a MediaTek GPU at one step, which its driver otherwise picks by load. Older
/// drivers then also ignore their heat and battery power limits, so the user has to ask for it.
fn lock_gpu(e: &mut Engine, percent: u64) {
    release_gpu(e);
    let places = [
        ("/proc/gpufreqv2/fix_target_opp_index", "/proc/gpufreqv2/stack_working_opp_table", true),
        ("/proc/gpufreqv2/fix_target_opp_index", "/proc/gpufreqv2/gpu_working_opp_table", true),
        ("/proc/gpufreq/gpufreq_opp_freq", "/proc/gpufreq/gpufreq_opp_dump", false),
    ];
    for (node, table, by_index) in places {
        // `[00] freq: 836000, volt: ...` or `[00] freq = 836000, volt = ...`
        let text = e.read(table).unwrap_or_default();
        let steps: Vec<u64> = text
            .split("freq")
            .skip(1)
            .filter_map(|rest| rest.trim_start_matches([' ', ':', '=']).split(',').next()?.parse().ok())
            .collect();
        let most = steps.iter().max().unwrap_or(&0) * percent / 100;
        let step = steps.iter().enumerate().filter(|(_, step)| **step <= most).max_by_key(|(_, step)| **step);
        let is_free = e.read(node).is_some_and(|state| state.contains("disabled"));
        if let (Some((index, step)), true) = (step, is_free) {
            e.write(node, &if by_index { index as u64 } else { *step }.to_string());
            return;
        }
    }
}

/// Only what this app fixed: the drivers answer "disabled" while nothing is.
pub fn release_gpu(e: &mut Engine) {
    for (node, free) in
        [("/proc/gpufreqv2/fix_target_opp_index", "-1"), ("/proc/gpufreq/gpufreq_opp_freq", "0")]
    {
        let was_free = e.original(node).is_some_and(|state| state.contains("disabled"));
        if was_free && e.read(node).is_some_and(|state| !state.contains("disabled")) {
            e.write(node, free);
        }
    }
}

fn limit(e: &Engine, name: &str) -> Option<u64> {
    e.custom.get(name)?.parse().ok()
}

/// Governors that every kernel has. Another one that is in use came with the phone or
/// its kernel, such as `walt`, `sched_pixel` or `sugov_ext`, and fits it better.
const GENERIC_GOVERNORS: [&str; 7] =
    ["schedutil", "interactive", "ondemand", "conservative", "performance", "powersave", "userspace"];

/// The user's pick, or the phone's own one if it is a vendor's. A cluster that lacks the
/// pick falls back to its default.
fn pick_governor(e: &mut Engine, folder: &str) -> Option<String> {
    let available = e.read(&format!("{folder}/scaling_available_governors")).unwrap_or_default();
    let has = |name: &str| available.split_whitespace().any(|governor| governor == name);
    if let Some(picked) = e.custom.get("CPU_GOVERNOR").filter(|name| has(name)) {
        return Some(picked.clone());
    }
    // Not the current one: that may be the pick of another profile.
    let own = e.original(&format!("{folder}/scaling_governor")).unwrap_or_default();
    if has(&own) && !GENERIC_GOVERNORS.contains(&own.as_str()) {
        return Some(own);
    }
    ["schedutil", "interactive"].into_iter().find(|name| has(name)).map(String::from)
}

/// Delays in microseconds, frequencies in kHz.
fn tune_governor(e: &mut Engine, mode: Mode, governor: &str, folder: &str, table: Option<Table>) {
    let v = |a, b, c| mode.pick(a, b, c);
    // The kernel group sets these too, and its values win.
    let kernel = e.includes("kernel");
    let own = |a, b, c| if kernel { "" } else { mode.pick(a, b, c) };
    let hispeed = table.map(|t| mode.pick(t.ceil(50), t.max, t.max).to_string()).unwrap_or_default();
    let (up, down) = (v("8000", "4000", "500"), v("32000", "16000", "20000"));
    match governor {
        "schedutil" => {
            let nodes = [
                ("up_rate_limit_us", up),
                ("down_rate_limit_us", down),
                ("pl", v("0", "0", "1")),
                ("iowait_boost_enable", own("0", "0", "1")),
                // Kernels with only this one use it in both directions. A long delay
                // would also hold back the way up.
                ("rate_limit_us", up),
                ("hispeed_load", v("99", "89", "80")),
                ("hispeed_freq", &hispeed),
            ];
            write_all(e, folder, &nodes);
        }
        "interactive" => {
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
            write_all(e, folder, &nodes);
        }
        // The rest of a vendor's governor is tuned for its phone.
        _ => {
            for (node, value) in [("up_rate_limit_us", up), ("down_rate_limit_us", down)] {
                e.write_if_present(&format!("{folder}/{node}"), value);
            }
        }
    }
}

/// Governor, boost and frequency limits.
fn cpu(e: &mut Engine, mode: Mode, device: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let mut shared = None;
    for folder in &device.clusters {
        let Some(governor) = pick_governor(e, folder) else {
            continue;
        };
        e.write(&format!("{folder}/scaling_governor"), &governor);
        let table = device.cpu_table(e, folder);
        let own = format!("{folder}/{governor}");
        if e.is_dir(&own) {
            tune_governor(e, mode, &governor, &own, table);
        } else {
            shared = Some((governor, table));
        }
    }
    // Some kernels keep one folder for all clusters. The fastest one's table counts.
    if let Some((governor, table)) = shared {
        let folder = format!("{CPU}/cpufreq/{governor}");
        if e.is_dir(&folder) {
            tune_governor(e, mode, &governor, &folder, table);
        }
    }

    // How far a touch raises the clocks. Each core gets a step of its own table.
    let boost = "/sys/module/cpu_boost/parameters";
    if e.is_dir(boost) {
        if mode.is_fast() {
            let map = device.boost_map(e, 60);
            e.write(&format!("{boost}/input_boost_freq"), &map);
        }
        e.write(&format!("{boost}/input_boost_ms"), v("0", "", "128"));
    }
    let boost = "/sys/module/cpu_input_boost/parameters";
    if e.is_dir(boost) {
        e.write(&format!("{boost}/input_boost_duration"), v("0", "", "128"));
        if mode.is_fast() {
            for (node, cluster) in [("hp", device.clusters.last()), ("lp", device.clusters.first())] {
                let table = cluster.and_then(|folder| device.cpu_table(e, folder));
                let step = table.map(|t| t.floor(60).to_string()).unwrap_or_default();
                e.write(&format!("{boost}/input_boost_freq_{node}"), &step);
            }
        }
    }

    // Battery stops near each cluster's efficiency knee, where more speed costs far
    // more energy. Performance starts warm but can still idle: a core that is pinned
    // at its maximum heats up and throttles. Gaming accepts that.
    let ceiling = limit(e, "CPU_CEILING_PCT").unwrap_or(mode.pick(70, 100, 100));
    let gaming = mode == Mode::Gaming;
    device.set_cpu_limits(e, if gaming { 100 } else { mode.pick(0, 0, 30) }, ceiling);
    memory_bus(e, gaming);

    let [enable, disable] = core_controls(e);
    for (nodes, on, off) in [(enable, "1", "0"), (disable, "0", "1")] {
        for node in nodes {
            match mode {
                Mode::Battery | Mode::Balanced => {
                    e.write(&node, on);
                }
                _ => while_gaming(e, gaming, &node, off),
            }
        }
    }
    e.write_if_present(&format!("{CPU}/cpuidle/use_deepest_state"), v("1", "1", "0"));
}

/// Frame response versus idle power.
fn gpu(e: &mut Engine, mode: Mode, device: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    let gaming = mode == Mode::Gaming;
    let forced = if gaming { "1" } else { "0" };
    let unthrottled = gaming && e.includes("thermal");
    let limits = device.gpu_limits(e);
    if let Some(gpu) = &limits {
        let max = gpu.table.ceil(limit(e, "GPU_CEILING_PCT").unwrap_or(mode.pick(70, 100, 100)));
        let min = gpu.table.floor(if gaming { 100 } else { mode.pick(0, 0, 40) }).min(max);
        let mut nodes = [(&gpu.max_node, max), (&gpu.min_node, min)];
        // Older kernels refuse a maximum below the current minimum.
        if e.read(&gpu.min_node).and_then(|now| now.parse().ok()).is_some_and(|now: u64| now > max) {
            nodes.reverse();
        }
        for (node, value) in nodes {
            e.write(node, &value.to_string());
        }
    }
    if let Some(gpu) = &device.gpu {
        let level = e.read(&format!("{gpu}/{}", v("min_pwrlevel", "min_pwrlevel", "max_pwrlevel")));
        let nodes = [
            ("throttling", if unthrottled { "0" } else { "1" }),
            ("thermal_pwrlevel", "0"),
            ("devfreq/adrenoboost", if gaming { "3" } else { v("0", "0", "2") }),
            ("force_no_nap", forced),
            ("bus_split", v("1", "1", "0")),
            ("default_pwrlevel", level.as_deref().unwrap_or_default()),
            ("force_bus_on", forced),
            ("force_clk_on", forced),
            ("force_rail_on", forced),
            ("idle_timer", v("36", "96", "80")),
        ];
        write_all(e, gpu, &nodes);
    } else if limits.is_none() {
        e.log("skip: no known GPU controls");
    }
    if gaming && e.feature("FEATURE_GPU_LOCK") == "1" {
        lock_gpu(e, limit(e, "GPU_CEILING_PCT").unwrap_or(100));
    } else {
        release_gpu(e);
    }

    let ignore = if unthrottled { "1" } else { "0" };
    e.write_if_present("/proc/gpufreq/gpufreq_limited_thermal_ignore", ignore);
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
    storage_awake(e, mode == Mode::Gaming);
    let v = |a, b, c| mode.pick(a, b, c);
    let read_ahead = limit(e, "IO_READ_AHEAD").map(|kb| kb.to_string());
    let nodes = [
        ("add_random", "0"),
        ("iostats", "0"),
        ("read_ahead_kb", read_ahead.as_deref().unwrap_or(v("128", "128", "512"))),
        // Phones with eMMC storage or an SD card depend on merged requests.
        ("nomerges", "0"),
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
        // 1 moves everything to the big cores, which heats the phone up.
        ("sched_boost", if mode == Mode::Gaming { "1" } else { "0" }),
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

/// Boost for visible apps.
fn stune(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
    // Kernels since 5.4 have uclamp instead: the least load, in percent, that the
    // scheduler assumes. The other profiles go back to the phone's own value.
    let uclamp = "/dev/cpuctl/top-app/cpu.uclamp.min";
    if let Some(own) = e.original(uclamp) {
        let wanted = if mode == Mode::Gaming { "50.00" } else { v("", "", "20.00") };
        let is_lower = |wanted: f32| own.parse::<f32>().is_ok_and(|percent| percent < wanted);
        e.write(uclamp, if wanted.parse().is_ok_and(is_lower) { wanted } else { &own });
    }
    if !e.is_dir("/dev/stune") {
        return;
    }
    let groups = [
        ("background/", "0", "0"),
        ("foreground/", v("0", "0", "50"), v("1", "1", "0")),
        ("rt/", "0", "0"),
        ("top-app/", v("5", "10", "50"), "1"),
        ("", "0", "0"),
    ];
    for (group, boost, prefer_idle) in groups {
        e.write(&format!("/dev/stune/{group}schedtune.boost"), boost);
        e.write(&format!("/dev/stune/{group}schedtune.prefer_idle"), prefer_idle);
    }
}

/// Performance turns the old Qualcomm limits off, which can raise the temperature.
/// Gaming also stops the vendor's thermal services, after all groups.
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
        ("vfs_cache_pressure", v("50", "50", "100")),
    ];
    write_all(e, "/proc/sys/vm", &nodes);
    // Kernels before 4.12 can end apps by themselves. The last two numbers, in pages of
    // free memory, are for apps in the background: they make room for the game earlier.
    let killer = "/sys/module/lowmemorykiller/parameters/minfree";
    let own = e.original(killer).unwrap_or_default();
    let mut pages: Vec<u64> = own.split(',').filter_map(|pages| pages.parse().ok()).collect();
    if let [_, _, _, _, hidden, empty] = &mut pages[..] {
        *hidden += *hidden / 2;
        *empty += *empty / 2;
        let wanted = pages.iter().map(u64::to_string).collect::<Vec<_>>().join(",");
        while_gaming(e, mode == Mode::Gaming, killer, &wanted);
    }
    // Tidying memory in advance takes CPU time in the middle of a game.
    for node in ["compaction_proactiveness", "watermark_boost_factor"] {
        while_gaming(e, mode == Mode::Gaming, &format!("/proc/sys/vm/{node}"), "0");
    }
}

fn fs(e: &mut Engine, _: Mode, _: &Device) {
    let nodes = [("dir-notify-enable", "0"), ("lease-break-time", "20"), ("leases-enable", "1")];
    write_all(e, "/proc/sys/fs", &nodes);
}

/// Touch boost and panel power.
fn display(e: &mut Engine, mode: Mode, _: &Device) {
    let v = |a, b, c| mode.pick(a, b, c);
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
        e.write(node, if mode == Mode::Gaming { "0" } else { mode.pick("0", "1", "1") });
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
    // Everything outside these groups keeps its own shares. Lowering those of visible
    // apps would put them behind it, so only the background gives way.
    let is_background = |name: &str| name.contains("background") || name.starts_with("bg_");
    let shares = |name: &str| format!("/dev/cpuctl/{name}/cpu.shares");
    let mut visible = 1024;
    for group in ["foreground", "top-app"] {
        if let Some(own) = e.original(&shares(group)) {
            e.write(&shares(group), &own);
            visible = own.parse().unwrap_or(visible);
        }
    }
    for group in e.list("/dev/cpuctl", is_background) {
        let own = e.original(&shares(&group)).and_then(|own| own.parse::<u64>().ok());
        if let Some(own) = own {
            let share = (visible * mode.pick(25, 42, 6) / 100).min(own);
            e.write(&shares(&group), &share.to_string());
        }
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
    let nodes = [
        ("ipv4/tcp_fin_timeout", v("20", "30", "30")),
        ("ipv4/tcp_tw_reuse", "1"),
        ("ipv4/tcp_keepalive_time", v("300", "600", "600")),
    ];
    write_all(e, "/proc/sys/net", &nodes);
    let most = v("4194304", "6291456", "12582912");
    let buffers = [
        ("ipv4/tcp_rmem", format!("4096 87380 {most}")),
        ("ipv4/tcp_wmem", format!("4096 {} {most}", v("16384", "87380", "87380"))),
        ("core/rmem_max", most.into()),
        ("core/wmem_max", most.into()),
    ];
    for (node, wanted) in buffers {
        let node = format!("/proc/sys/net/{node}");
        // Phones with fast modems come with bigger buffers. Never go below those.
        let own = e.original(&node).unwrap_or_default();
        e.write(&node, &larger(&wanted, &own));
    }
}

/// The larger number at each place.
fn larger(wanted: &str, own: &str) -> String {
    let mut own = own.split_whitespace().map(|n| n.parse().unwrap_or(0));
    let numbers = wanted.split(' ').map(|n| n.parse().unwrap_or(0u64).max(own.next().unwrap_or(0)));
    numbers.map(|n| n.to_string()).collect::<Vec<_>>().join(" ")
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
