use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;

use crate::conf;
use crate::device::Device;
use crate::engine::{Counts, Engine};
use crate::profile::Mode;
use crate::watch::Watch;
use crate::{charging, run, script};

const CPU: &str = "/sys/devices/system/cpu";
const BATTERY: &str = "/sys/class/power_supply/battery";

/// A folder that stands in for a phone. Tools are recorded, never run.
struct Phone {
    root: PathBuf,
    e: Engine,
}

impl Phone {
    fn empty(name: &str) -> Phone {
        let root = std::env::temp_dir().join(format!("tweaker-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("engine/custom")).unwrap();
        let mut e = Engine::new(root.to_str().unwrap().into(), root.join("engine"), true);
        e.trace = Some(Vec::new());
        let phone = Phone { root, e };
        phone.set("/proc/sys/kernel/random/boot_id", "00000000-0000-4000-8000-000000000000");
        phone
    }

    /// The phone in `tests/phone.txt`: three CPU clusters and an Adreno GPU.
    fn full(name: &str) -> Phone {
        let phone = Phone::empty(name);
        for line in include_str!("../tests/phone.txt").lines() {
            if let Some((link, target)) = line.split_once(" -> ") {
                let link = phone.at(link);
                fs::create_dir_all(link.parent().unwrap()).unwrap();
                std::os::unix::fs::symlink(target, link).unwrap();
            } else {
                let (node, value) = line.split_once(' ').unwrap();
                phone.set(node, value);
            }
        }
        phone
    }

    fn at(&self, node: &str) -> PathBuf {
        self.root.join(node.trim_start_matches('/'))
    }

    fn set(&self, node: &str, value: &str) {
        let path = self.at(node);
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, format!("{value}\n")).unwrap();
    }

    fn get(&self, node: &str) -> String {
        fs::read_to_string(self.at(node)).unwrap().trim_end().to_string()
    }

    fn feature(&mut self, name: &str, value: &str) {
        self.e.features.insert(name.into(), value.into());
    }

    fn run(&mut self, command: &str) -> i32 {
        run(&mut self.e, &command.split(' ').collect::<Vec<_>>())
    }

    fn calls(&mut self) -> Vec<String> {
        self.e.trace.replace(Vec::new()).unwrap()
    }

    fn log(&self) -> String {
        fs::read_to_string(self.root.join("engine/tweaks.log")).unwrap_or_default()
    }

    fn snapshot(&self) -> String {
        fs::read_to_string(self.root.join("engine/custom/kernel.snapshot")).unwrap_or_default()
    }
}

impl Drop for Phone {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.root);
    }
}

// Profiles

/// What every phone gets differently from the shell engine: battery, balanced, performance.
const CHANGED: [(&str, [&str; 3]); 19] = [
    // It put visible apps behind everything outside the app groups.
    ("/dev/cpuctl/top-app/cpu.shares", ["1024"; 3]),
    ("/dev/cpuctl/foreground/cpu.shares", ["1024"; 3]),
    ("/dev/cpuctl/background/cpu.shares", ["256", "430", "61"]),
    ("/dev/cpuctl/system-background/cpu.shares", ["256", "430", "61"]),
    ("/dev/cpuctl/bg_non_interactive/cpu.shares", ["256", "430", "61"]),
    // It heated the phone up, delayed the app on screen and dropped the file caches.
    ("/proc/sys/kernel/sched_boost", ["0"; 3]),
    ("/dev/stune/top-app/schedtune.prefer_idle", ["1"; 3]),
    ("/proc/sys/vm/vfs_cache_pressure", ["50", "50", "100"]),
    // Double tap to wake is the user's choice.
    ("/sys/touchpanel/double_tap", ["7"; 3]),
    ("/proc/tp_gesture", ["7"; 3]),
    // It made buffers smaller than the phone's own.
    ("/proc/sys/net/ipv4/tcp_rmem", ["4096 131072 6291456", "4096 131072 6291456", "4096 131072 12582912"]),
    // It turned off merging, which slows down eMMC storage and SD cards.
    ("/sys/block/sda/queue/nomerges", ["0"; 3]),
    ("/sys/block/dm-0/queue/nomerges", ["0"; 3]),
    // It delayed the way up as long as the way down.
    ("/sys/devices/system/cpu/cpufreq/policy0/schedutil/rate_limit_us", ["8000", "4000", "500"]),
    ("/sys/devices/system/cpu/cpufreq/policy7/schedutil/rate_limit_us", ["8000", "4000", "500"]),
    // It used the fastest cluster's speed for all of them.
    ("/sys/devices/system/cpu/cpufreq/policy0/schedutil/hispeed_freq", ["900000", "1800000", "1800000"]),
    ("/sys/devices/system/cpu/cpufreq/policy4/interactive/hispeed_freq", ["1200000", "2400000", "2400000"]),
    ("/sys/devices/system/cpu/cpufreq/policy7/schedutil/hispeed_freq", ["1200000", "3000000", "3000000"]),
    ("/sys/devices/system/cpu/cpufreq/policy0/scaling_governor", ["schedutil"; 3]),
];

/// `tests/<case>.txt` is what the shell engine, up to version 16, left on the same
/// phone. `changed` lists the nodes that are different on purpose.
fn compare(case: &str, mode: &str, conf: &str, expected: &str, changed: &[(&str, &str)]) {
    let mut phone = Phone::full(case);
    // It replaced a vendor's governor; a test of its own covers that.
    let governors = format!("{CPU}/cpufreq/policy0/scaling_available_governors");
    phone.set(&governors, "schedutil performance");
    fs::write(phone.root.join(format!("engine/custom/{mode}.conf")), conf).unwrap();
    assert_eq!(phone.run(&format!("apply {mode}")), 0);

    let mut expected: BTreeMap<&str, &str> = expected.lines().map(|l| l.split_once(' ').unwrap()).collect();
    // The kernel pauses a device that has no queue, and then refuses this value.
    expected.insert("/sys/block/dm-0/queue/nr_requests", "7");
    // It turned on every thermal zone, also those that the vendor leaves off.
    expected.insert("/sys/class/thermal/thermal_zone0/mode", "disabled");
    // Write-only on a phone, and any write starts a boost.
    expected.insert("/sys/devices/system/cpu/cpufreq/policy4/interactive/boostpulse", "7");
    expected.insert(&governors, "schedutil performance");
    let index = ["battery", "balanced", "performance"].iter().position(|name| *name == mode).unwrap();
    for (node, values) in CHANGED {
        expected.insert(node, values[index]);
    }
    expected.extend(changed.iter().copied());
    for (node, value) in &expected {
        assert_eq!(phone.get(node), *value, "{case}: {node}");
    }
    assert_eq!(phone.e.counts.failed, 0);

    // A second time there is nothing left to do, but for nodes that show a list.
    let first = std::mem::take(&mut phone.e.counts);
    assert_eq!(phone.run(&format!("apply {mode}")), 0);
    assert!(first.written + first.unchanged > 130, "{first:?}");
    let expected = Counts {
        written: phone.e.counts.written,
        unchanged: first.written + first.unchanged - phone.e.counts.written,
        missing: first.missing,
        failed: 0,
    };
    assert!(phone.e.counts.written <= 5, "{:?}", phone.e.counts);
    assert_eq!(phone.e.counts, expected);
}

const GPU_MAX: &str = "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq";
const GPU_MIN: &str = "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq";

// Android's shell calculates with 32 bits. Percentages of a GPU clock in Hz
// overflowed, and it chose the lowest step instead of these.

#[test]
fn battery_matches_the_shell_engine() {
    let changed = [(GPU_MAX, "490000000")];
    compare("battery", "battery", "", include_str!("../tests/battery.txt"), &changed);
}

#[test]
fn balanced_matches_the_shell_engine() {
    compare("balanced", "balanced", "", include_str!("../tests/balanced.txt"), &[]);
}

#[test]
fn performance_matches_the_shell_engine() {
    let changed = [(GPU_MIN, "490000000")];
    compare("performance", "performance", "", include_str!("../tests/performance.txt"), &changed);
}

#[test]
fn custom_limits_match_the_shell_engine() {
    let conf =
        "TWEAK_GROUPS=\"cpu gpu kernel sched stune io vm fs ksm doze network display renice system\"\n\
        CPU_CEILING_PCT=50\nGPU_CEILING_PCT=60\nVM_SWAPPINESS=60\nIO_READ_AHEAD=256\n";
    let changed = [(GPU_MAX, "490000000"), (GPU_MIN, "490000000")];
    compare("limits", "performance", conf, include_str!("../tests/limits.txt"), &changed);
}

#[test]
fn groups_that_are_off_change_nothing() {
    let mut phone = Phone::full("groups");
    fs::write(phone.root.join("engine/custom/battery.conf"), "TWEAK_GROUPS=\"\"\n").unwrap();
    assert_eq!(phone.run("apply battery"), 0);
    assert_eq!(phone.e.counts, Counts::default());
    assert_eq!(phone.calls(), [""; 0]);
    assert!(phone.log().contains("group off: cpu\n"));
}

#[test]
fn without_root_the_kernel_is_left_alone() {
    let mut phone = Phone::full("shizuku");
    phone.e.is_root = false;
    for command in [
        "apply battery",
        "charge",
        "charge reset",
        "misc",
        "clean ram",
        "clean cache",
        "clean trim",
        "gpu-lock off",
    ] {
        assert_eq!(phone.run(command), 126, "{command}");
    }
    phone.feature("FEATURE_THROTTLE_OFF", "1");
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(phone.e.counts, Counts::default());
}

#[test]
fn a_vendors_governor_stays() {
    for vendor in ["walt", "sched_pixel", "sugov_ext"] {
        let mut phone = Phone::empty(vendor);
        let policy = format!("{CPU}/cpufreq/policy0");
        phone.set(&format!("{policy}/scaling_max_freq"), "2000000");
        phone.set(
            &format!("{policy}/scaling_available_governors"),
            &format!("{vendor} schedutil performance"),
        );
        phone.set(&format!("{policy}/scaling_governor"), vendor);
        phone.set(&format!("{policy}/{vendor}/up_rate_limit_us"), "0");
        phone.set(&format!("{policy}/{vendor}/hispeed_load"), "90");
        phone.run("apply performance");
        assert_eq!(phone.get(&format!("{policy}/scaling_governor")), vendor);
        assert_eq!(phone.get(&format!("{policy}/{vendor}/up_rate_limit_us")), "500");
        assert_eq!(phone.get(&format!("{policy}/{vendor}/hispeed_load")), "90");

        // A generic one that pins the clocks is still replaced.
        phone.set(&format!("{policy}/scaling_governor"), "performance");
        phone.run("apply balanced");
        assert_eq!(phone.get(&format!("{policy}/scaling_governor")), "schedutil");
    }
}

#[test]
fn a_picked_governor_ends_with_its_profile() {
    let mut phone = Phone::empty("picked-governor");
    let policy = |number: u32| format!("/sys/devices/system/cpu/cpufreq/policy{number}");
    for (number, available) in [(0, "walt schedutil performance"), (4, "walt schedutil")] {
        phone.set(&format!("{}/scaling_max_freq", policy(number)), "2000000");
        phone.set(&format!("{}/scaling_available_governors", policy(number)), available);
        phone.set(&format!("{}/scaling_governor", policy(number)), "walt");
    }
    let conf = phone.root.join("engine/custom/performance.conf");
    let governors = |phone: &Phone| [0, 4].map(|n| phone.get(&format!("{}/scaling_governor", policy(n))));

    fs::write(&conf, "CPU_GOVERNOR=schedutil\n").unwrap();
    phone.run("apply performance");
    assert_eq!(governors(&phone), ["schedutil", "schedutil"]);

    // The second cluster doesn't have this one, so it uses its own.
    fs::write(&conf, "CPU_GOVERNOR=performance\n").unwrap();
    phone.run("apply performance");
    assert_eq!(governors(&phone), ["performance", "walt"]);

    // The app writes a file for every profile that it applies.
    fs::write(phone.root.join("engine/custom/balanced.conf"), "").unwrap();
    phone.run("apply balanced");
    assert_eq!(governors(&phone), ["walt", "walt"]);
}

#[test]
fn one_governor_folder_can_serve_all_clusters() {
    let mut phone = Phone::empty("shared-governor");
    for (policy, max) in [(0, "1800000"), (4, "2400000")] {
        let policy = format!("{CPU}/cpufreq/policy{policy}");
        phone.set(&format!("{policy}/cpuinfo_max_freq"), max);
        phone.set(&format!("{policy}/scaling_max_freq"), max);
        phone.set(&format!("{policy}/scaling_available_governors"), "schedutil");
        phone.set(&format!("{policy}/scaling_governor"), "schedutil");
    }
    phone.set(&format!("{CPU}/cpufreq/schedutil/rate_limit_us"), "1000");
    phone.set(&format!("{CPU}/cpufreq/schedutil/hispeed_freq"), "1");
    phone.run("apply performance");
    assert_eq!(phone.get(&format!("{CPU}/cpufreq/schedutil/rate_limit_us")), "500");
    assert_eq!(phone.get(&format!("{CPU}/cpufreq/schedutil/hispeed_freq")), "2400000");
}

#[test]
fn gpus_of_other_vendors_get_limits() {
    let cases = [
        ("/sys/class/devfreq/13000000.mali", "min_freq", "max_freq", "available_frequencies"),
        (
            "/sys/devices/platform/1c500000.mali",
            "scaling_min_freq",
            "scaling_max_freq",
            "available_frequencies",
        ),
        ("/sys/kernel/gpu", "gpu_min_clock", "gpu_max_clock", "gpu_freq_table"),
    ];
    for (index, (folder, min, max, table)) in cases.into_iter().enumerate() {
        let mut phone = Phone::empty(&format!("gpu-{index}"));
        phone.set(&format!("{folder}/{min}"), "200");
        phone.set(&format!("{folder}/{max}"), "800");
        phone.set(&format!("{folder}/{table}"), "800 650 500 350 200");
        // Not a GPU, although its name has "gpu" in it.
        let bus = "/sys/class/devfreq/soc:qcom,gpubw/max_freq";
        phone.set(bus, "9");
        for (profile, limits) in
            [("battery", ("200", "500")), ("performance", ("350", "800")), ("balanced", ("200", "800"))]
        {
            phone.run(&format!("apply {profile}"));
            let now = (phone.get(&format!("{folder}/{min}")), phone.get(&format!("{folder}/{max}")));
            assert_eq!(now, (limits.0.into(), limits.1.into()), "{folder} {profile}");
        }
        assert_eq!(phone.get(bus), "9");
    }
}

#[test]
fn a_gpu_without_a_table_does_not_shrink() {
    let mut phone = Phone::empty("gpu-no-table");
    let folder = "/sys/class/devfreq/13000000.mali";
    phone.set(&format!("{folder}/min_freq"), "100");
    phone.set(&format!("{folder}/max_freq"), "1000");
    for (profile, max) in [("battery", "700"), ("battery", "700"), ("balanced", "1000")] {
        phone.run(&format!("apply {profile}"));
        assert_eq!(phone.get(&format!("{folder}/max_freq")), max);
    }
}

#[test]
fn newer_kernels_boost_through_uclamp() {
    let mut phone = Phone::empty("uclamp");
    let node = "/dev/cpuctl/top-app/cpu.uclamp.min";
    phone.set(node, "0.00");
    for (profile, value) in
        [("gaming", "50.00"), ("performance", "20.00"), ("balanced", "0.00"), ("battery", "0.00")]
    {
        phone.run(&format!("apply {profile}"));
        assert_eq!(phone.get(node), value, "{profile}");
    }
    // The phone's own boost is stronger.
    let mut phone = Phone::empty("uclamp-own");
    phone.set(node, "42.00");
    phone.run("apply performance");
    assert_eq!(phone.get(node), "42.00");
}

/// Every file of the phone, but not the engine's own.
fn nodes(phone: &Phone) -> BTreeMap<PathBuf, String> {
    let mut found = BTreeMap::new();
    let mut folders = vec![phone.root.clone()];
    while let Some(folder) = folders.pop() {
        for path in fs::read_dir(folder).unwrap().map(|entry| entry.unwrap().path()) {
            if path.is_symlink() || path == phone.root.join("engine") {
                continue;
            } else if path.is_dir() {
                folders.push(path);
            } else {
                let value = fs::read_to_string(&path).unwrap();
                found.insert(path, value);
            }
        }
    }
    found
}

const DDR: &str = "/sys/class/devfreq/soc:qcom,cpu-llcc-ddr-bw";
const NPU: &str = "/sys/class/devfreq/soc:qcom,npu-npu-ddr-bw";
const DCVS: &str = "/sys/devices/system/cpu/bus_dcvs/LLCC";
const UFS: &str = "/sys/bus/platform/devices/1d84000.ufshc/clkscale_enable";
const ZONE: &str = "/sys/class/thermal/thermal_zone10/mode";

fn gaming_phone(name: &str) -> Phone {
    let mut phone = Phone::full(name);
    for bus in [DDR, NPU] {
        phone.set(&format!("{bus}/min_freq"), "762");
        phone.set(&format!("{bus}/max_freq"), "7980");
    }
    phone.set(&format!("{DCVS}/hw_max_freq"), "1066000");
    phone.set(&format!("{DCVS}/boost_freq"), "300000");
    phone.set(UFS, "1");
    phone.set("/proc/gpufreq/gpufreq_limited_thermal_ignore", "0");
    phone.set("/sys/devices/system/cpu/cpu4/core_ctl/enable", "1");
    phone.set("/proc/sys/vm/compaction_proactiveness", "20");
    phone.e.properties.insert("init.svc.mi_thermald".into(), "running".into());
    phone
}

#[test]
fn gaming_pins_the_clocks() {
    let mut phone = gaming_phone("gaming");
    assert_eq!(phone.run("apply gaming"), 0);
    assert_eq!(phone.e.counts.failed, 0);
    for (min, max) in cluster_limits(&phone) {
        assert_eq!(min, max);
    }
    assert_eq!((phone.get(GPU_MIN), phone.get(GPU_MAX)), ("840000000".into(), "840000000".into()));
    let expected = [
        ("/sys/class/kgsl/kgsl-3d0/force_clk_on", "1"),
        ("/sys/class/kgsl/kgsl-3d0/throttling", "0"),
        ("/sys/devices/system/cpu/cpu4/core_ctl/enable", "0"),
        ("/proc/sys/kernel/sched_boost", "1"),
        ("/proc/sys/vm/compaction_proactiveness", "0"),
        (UFS, "0"),
        // The kernel's own protection stays.
        (ZONE, "enabled"),
    ];
    for (node, value) in expected {
        assert_eq!(phone.get(node), value, "{node}");
    }
    assert_eq!(phone.get(&format!("{DDR}/min_freq")), "7980");
    assert_eq!(phone.get(&format!("{NPU}/min_freq")), "762");
    assert_eq!(phone.get(&format!("{DCVS}/boost_freq")), "1066000");
    assert!(phone.calls().contains(&"setprop ctl.stop mi_thermald".to_string()));
}

#[test]
fn gaming_leaves_nothing_behind() {
    for profile in ["battery", "balanced", "performance"] {
        let after = |first: &str| {
            let mut phone = gaming_phone(&format!("{first}-{profile}"));
            phone.run(&format!("apply {first}"));
            if first == "gaming" {
                phone.e.properties.insert("init.svc.mi_thermald".into(), "stopped".into());
            }
            phone.calls();
            phone.run(&format!("apply {profile}"));
            phone
        };
        let (mut gaming, performance) = (after("gaming"), after("performance"));
        assert!(gaming.calls().contains(&"setprop ctl.start mi_thermald".to_string()), "{profile}");
        for (path, value) in nodes(&performance) {
            let node = path.strip_prefix(&performance.root).unwrap().to_str().unwrap();
            assert_eq!(gaming.get(node), value.trim_end(), "{profile}: {node}");
        }
    }
}

#[test]
fn groups_that_are_off_still_release_gaming() {
    let mut phone = gaming_phone("gaming-groups");
    let limits = cluster_limits(&phone);
    phone.run("apply gaming");
    phone.e.properties.insert("init.svc.mi_thermald".into(), "stopped".into());
    phone.calls();
    fs::write(phone.root.join("engine/custom/balanced.conf"), "TWEAK_GROUPS=\"\"\n").unwrap();
    phone.run("apply balanced");
    for (now, own) in cluster_limits(&phone).iter().zip(&limits) {
        assert_eq!(now.0, own.0);
    }
    assert_eq!(phone.get(GPU_MIN), "305000000");
    assert_eq!(phone.get("/proc/sys/kernel/sched_boost"), "7");
    assert_eq!(phone.get("/sys/class/kgsl/kgsl-3d0/force_clk_on"), "7");
    assert_eq!(phone.get(&format!("{DDR}/min_freq")), "762");
    assert_eq!(phone.get(UFS), "1");
    assert_eq!(phone.get("/sys/class/kgsl/kgsl-3d0/throttling"), "7");
    assert_eq!(phone.get("/proc/gpufreq/gpufreq_limited_thermal_ignore"), "0");
    assert!(phone.calls().contains(&"setprop ctl.start mi_thermald".to_string()));
}

#[test]
fn gaming_keeps_the_users_limits_and_throttle_switch() {
    let mut phone = gaming_phone("gaming-limits");
    let conf = "CPU_CEILING_PCT=50\nGPU_CEILING_PCT=60\n";
    fs::write(phone.root.join("engine/custom/gaming.conf"), conf).unwrap();
    phone.feature("FEATURE_THROTTLE_OFF", "1");
    phone.run("apply gaming");
    assert_eq!(phone.get(GPU_MAX), "490000000");
    assert_eq!(phone.get(GPU_MIN), "490000000");
    // Older kernels refuse a maximum below the minimum.
    fs::write(phone.root.join("engine/custom/battery.conf"), "GPU_CEILING_PCT=40\n").unwrap();
    phone.e.take_log();
    phone.run("apply battery");
    let log = phone.log();
    assert!(log.rfind("devfreq/min_freq 490000000 ->") < log.rfind("devfreq/max_freq 490000000 ->"));
    // The user turned throttling off, so it stays off.
    assert_eq!(phone.get(ZONE), "disabled");
}

#[test]
fn a_mediatek_gpu_is_locked_only_on_request() {
    let old = ("/proc/gpufreq/gpufreq_opp_freq", "/proc/gpufreq/gpufreq_opp_dump", " = ", "800000", "0");
    let new =
        ("/proc/gpufreqv2/fix_target_opp_index", "/proc/gpufreqv2/gpu_working_opp_table", ": ", "0", "-1");
    for (index, (node, table, equals, top, free)) in [old, new].into_iter().enumerate() {
        let mut phone = Phone::empty(&format!("gpu-lock-{index}"));
        let line = |step: u8, freq: u32| format!("[0{step}] freq{equals}{freq}, volt{equals}75000\n");
        phone.set(table, &(line(0, 800000) + &line(1, 600000) + &line(2, 300000)));
        let idle = "[GPU] fixed OPP is disabled";
        phone.set(node, idle);
        phone.run("apply gaming");
        assert_eq!(phone.get(node), idle);

        phone.feature("FEATURE_GPU_LOCK", "1");
        phone.run("apply performance");
        assert_eq!(phone.get(node), idle);
        phone.run("apply gaming");
        assert_eq!(phone.get(node), top);
        phone.run("apply balanced");
        assert_eq!(phone.get(node), free);

        // The user's own ceiling counts, and the switch releases it at once.
        phone.set(node, idle);
        fs::write(phone.root.join("engine/custom/gaming.conf"), "GPU_CEILING_PCT=80\n").unwrap();
        phone.run("apply gaming");
        assert_eq!(phone.get(node), if index == 0 { "600000" } else { "1" });
        phone.run("gpu-lock off");
        assert_eq!(phone.get(node), free);
    }
    // Another app fixed it before.
    let mut phone = Phone::empty("gpu-lock-other");
    phone.set(old.0, "[GPU] fixed OPP is enabled");
    phone.run("apply balanced");
    assert_eq!(phone.get(old.0), "[GPU] fixed OPP is enabled");
}

#[test]
fn old_kernels_make_room_for_a_game() {
    let mut phone = Phone::empty("minfree");
    let node = "/sys/module/lowmemorykiller/parameters/minfree";
    let own = "18432,23040,27648,32256,55296,80640";
    phone.set(node, own);
    for _ in 0..2 {
        phone.run("apply gaming");
        assert_eq!(phone.get(node), "18432,23040,27648,32256,82944,120960");
    }
    phone.run("apply balanced");
    assert_eq!(phone.get(node), own);
}

#[test]
fn background_shares_never_go_up() {
    let mut phone = Phone::empty("shares");
    let node = |group: &str| format!("/dev/cpuctl/{group}/cpu.shares");
    phone.set(&node("top-app"), "20480");
    phone.set(&node("background"), "1024");
    phone.run("apply performance");
    assert_eq!(
        (phone.get(&node("top-app")), phone.get(&node("background"))),
        ("20480".into(), "1024".into())
    );
}

#[test]
fn network_buffers_are_not_made_smaller() {
    let mut phone = Phone::empty("buffers");
    let node = "/proc/sys/net/core/rmem_max";
    phone.set(node, "8388608");
    for (profile, value) in [("performance", "12582912"), ("battery", "8388608")] {
        phone.run(&format!("apply {profile}"));
        assert_eq!(phone.get(node), value);
    }
}

#[test]
fn a_gpu_without_max_gpuclk_gets_its_speed_back() {
    let mut phone = Phone::full("gpu-max");
    fs::remove_file(phone.at("/sys/class/kgsl/kgsl-3d0/max_gpuclk")).unwrap();
    phone.run("apply battery");
    assert_eq!(phone.get(GPU_MAX), "490000000");
    phone.run("apply balanced");
    assert_eq!(phone.get(GPU_MAX), "840000000");
}

#[test]
fn the_users_own_idle_timings_stay() {
    let mut phone = Phone::empty("own-doze");
    phone.e.settings.insert("device_idle_constants".into(), "idle_to=1".into());
    for profile in ["battery", "balanced"] {
        phone.run(&format!("apply {profile}"));
        assert_eq!(phone.e.settings["device_idle_constants"], "idle_to=1", "{profile}");
    }
}

#[test]
fn doze_and_saver_follow_the_profile() {
    let mut phone = Phone::empty("doze");
    phone.run("apply battery");
    let calls = phone.calls();
    assert!(calls
        .iter()
        .any(|c| c.starts_with("cmd settings put global device_idle_constants inactive_to=60000,")));
    assert!(calls.contains(&"dumpsys deviceidle enable all".into()));
    assert!(calls.contains(&"cmd settings put global low_power 1".into()));
    phone.run("apply balanced");
    let calls = ["cmd settings delete global device_idle_constants", "cmd settings put global low_power 0"];
    assert_eq!(phone.calls(), calls);
}

// CPU limits

fn cluster_limits(phone: &Phone) -> Vec<(String, String)> {
    let policy = |n| format!("{CPU}/cpufreq/policy{n}");
    [0, 4, 7]
        .map(|n| {
            (
                phone.get(&format!("{}/scaling_min_freq", policy(n))),
                phone.get(&format!("{}/scaling_max_freq", policy(n))),
            )
        })
        .to_vec()
}

#[test]
fn limits_are_steps_of_each_clusters_own_table() {
    let mut phone = Phone::full("limits-cpu");
    let device = Device::detect(&phone.e);
    assert_eq!(device.cpu_max, Some(3000000));
    let limits = |min: [&str; 3], max: [&str; 3]| -> Vec<(String, String)> {
        min.iter().zip(max).map(|(a, b)| (a.to_string(), b.to_string())).collect()
    };
    let stock_max = ["1800000", "2400000", "3000000"];
    device.set_cpu_limits(&mut phone.e, 30, 100);
    assert_eq!(cluster_limits(&phone), limits(["600000", "800000", "1200000"], stock_max));
    device.set_cpu_limits(&mut phone.e, 0, 70);
    let (low, high) = (["300000", "400000", "600000"], ["1200000", "1600000", "1800000"]);
    assert_eq!(cluster_limits(&phone), limits(low, high));

    // The minimum goes above the old maximum here, so the maximum has to go first.
    phone.e.take_log();
    device.set_cpu_limits(&mut phone.e, 90, 100);
    assert_eq!(cluster_limits(&phone), limits(["1500000", "2000000", "2400000"], stock_max));
    let log = phone.e.take_log();
    let position = |node: &str| log.find(&format!("policy7/{node}")).unwrap();
    assert!(position("scaling_max_freq") < position("scaling_min_freq"));

    let map = "0:1200000 1:1200000 2:1200000 3:1200000 4:1600000 5:1600000 6:1600000 7:1800000";
    assert_eq!(device.boost_map(&phone.e, 60), map);
}

#[test]
fn old_kernels_have_limits_per_core() {
    let mut phone = Phone::empty("per-core");
    for core in 0..2 {
        phone.set(&format!("{CPU}/cpu{core}/cpufreq/scaling_min_freq"), "300000");
        phone.set(&format!("{CPU}/cpu{core}/cpufreq/scaling_max_freq"), "1000000");
    }
    let device = Device::detect(&phone.e);
    assert_eq!(device.clusters.len(), 2);
    // Without a table and a known minimum, only the maximum can be set.
    device.set_cpu_limits(&mut phone.e, 30, 70);
    assert_eq!(phone.get(&format!("{CPU}/cpu1/cpufreq/scaling_max_freq")), "700000");
    assert_eq!(phone.get(&format!("{CPU}/cpu1/cpufreq/scaling_min_freq")), "300000");
}

#[test]
fn boost_steps_and_statistics_complete_the_table() {
    let mut phone = Phone::empty("steps");
    let policy = |n: u8, file: &str| format!("{CPU}/cpufreq/policy{n}/{file}");
    for n in [0, 7] {
        phone.set(&policy(n, "cpuinfo_min_freq"), "500000");
        phone.set(&policy(n, "cpuinfo_max_freq"), "2840000");
        phone.set(&policy(n, "scaling_min_freq"), "500000");
        phone.set(&policy(n, "scaling_max_freq"), "2840000");
    }
    phone.set(&policy(0, "stats/time_in_state"), "500000 12\n1900000 7\n2840000 0");
    phone.set(&policy(7, "scaling_available_frequencies"), "500000 1900000 2400000");
    let device = Device::detect(&phone.e);
    for (ceiling, max) in [(70, "1900000"), (100, "2840000")] {
        device.set_cpu_limits(&mut phone.e, 0, ceiling);
        assert_eq!(phone.get(&policy(0, "scaling_max_freq")), max);
        assert_eq!(phone.get(&policy(7, "scaling_max_freq")), max);
    }
}

// Writes

#[test]
fn the_first_value_of_a_boot_is_kept() {
    let mut phone = Phone::empty("snapshot");
    let file = phone.root.join("engine/custom/kernel.snapshot");
    fs::write(&file, "boot=old\nobsolete\tvalue\n").unwrap();
    phone.set("/proc/a", "1");
    assert!(phone.e.write("/proc/a", "2"));
    assert!(phone.e.write("/proc/a", "3"));
    let expected =
        format!("boot=00000000-0000-4000-8000-000000000000\n{}\t1\n", phone.at("/proc/a").display());
    assert_eq!(phone.snapshot(), expected);

    // The next command of the same boot continues with it.
    let mut next = Engine::new(phone.e.sys.clone(), phone.e.dir.clone(), true);
    assert!(next.write("/proc/a", "4"));
    assert_eq!(phone.snapshot(), expected);
}

#[test]
fn nothing_changes_unless_the_old_value_is_saved() {
    let mut phone = Phone::empty("unsaved");
    phone.set("/proc/a", "1");
    phone.set("/proc/empty", "");
    fs::remove_dir_all(phone.root.join("engine/custom")).unwrap();
    assert!(!phone.e.write("/proc/a", "2"));
    assert!(!phone.e.write("/proc/empty", "2"));
    assert!(!phone.e.write("/proc/absent", "2"));
    assert_eq!(phone.get("/proc/a"), "1");
    assert_eq!(phone.e.counts, Counts { missing: 1, failed: 2, ..Default::default() });
}

#[test]
fn read_only_nodes_are_not_failures() {
    let mut phone = Phone::empty("read-only");
    phone.set("/proc/a", "1");
    let path = phone.at("/proc/a");
    let mut mode = fs::metadata(&path).unwrap().permissions();
    mode.set_readonly(true);
    fs::set_permissions(&path, mode).unwrap();
    assert!(!phone.e.write("/proc/a", "2"));
    assert_eq!(phone.e.counts, Counts { missing: 1, ..Default::default() });
}

#[test]
fn a_locked_console_setting_is_left_alone() {
    let mut phone = Phone::full("console");
    phone.set("/proc/cmdline", "quiet printk.devkmsg=on");
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/kernel/printk_devkmsg"), "7");
}

#[test]
fn tabs_from_the_kernel_are_spaces() {
    let mut phone = Phone::empty("tabs");
    phone.set("/proc/rmem", "4096\t87380\t6291456");
    assert!(!phone.e.write("/proc/rmem", "4096 87380 6291456"));
    assert!(phone.e.write("/proc/rmem", "4096 87380 4194304"));
    assert!(phone.snapshot().ends_with("\t4096 87380 6291456\n"));
}

#[test]
fn dry_run_changes_nothing() {
    let mut phone = Phone::full("dry");
    phone.e.dry_run = true;
    phone.run("apply performance");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "7");
    assert_eq!(phone.snapshot(), "");
}

#[test]
fn conf_files_are_data_not_code() {
    let conf = conf::parse("# note\nA_1=2\nB=\"x y\"\nC=\n[ -n \"${D:-}\" ] && D=1\nrm -rf x\n");
    let expected = [("A_1", "2"), ("B", "x y"), ("C", "")].map(|(k, v)| (k.to_string(), v.to_string()));
    assert_eq!(conf, expected.into());
}

// Priorities

#[test]
fn priorities_are_set_once_and_never_weakened() {
    let mut phone = Phone::empty("priority");
    let process = |pid: u32, name: &str, full: &str, nice: i32| {
        let stat = format!("{pid} ({name}) S 1 1 1 0 -1 0 0 0 0 0 1 2 3 4 20 {nice} 5 0 777 0");
        phone.set(&format!("/proc/{pid}/stat"), &stat);
        phone.set(&format!("/proc/{pid}/cmdline"), &format!("{full}\0"));
    };
    process(10, "surfaceflinger", "/system/bin/surfaceflinger", 0);
    process(11, "surfaceflinger", "/system/bin/surfaceflinger", -20);
    process(12, "le.android.gms", "com.google.android.gms", 0);
    process(13, "d.process.gapps", "com.google.android.gms.persistent", 0);
    process(14, "a) b (c", "", 0);
    process(15, "ksmd", "", 5);
    process(16, "ndroid.launcher", "com.android.launcher", 0);
    process(17, "stant.companion", "io.homeassistant.companion.android", 0);
    script::run(&mut phone.e, "renice", Some(Mode::Balanced), script::UNWATCHED);
    assert_eq!(phone.calls(), ["nice 10 -10", "nice 12 6", "nice 13 6", "nice 16 -5"]);
}

// Charging

#[test]
fn charging_follows_heat_and_level() {
    let mut phone = Phone::empty("charging");
    let enabled = format!("{BATTERY}/charging_enabled");
    let suspend = format!("{BATTERY}/input_suspend");
    phone.set(&enabled, "1");
    phone.set(&suspend, "1");
    let tick = |phone: &mut Phone, temp: &str, level: &str| {
        phone.set(&format!("{BATTERY}/temp"), temp);
        phone.set(&format!("{BATTERY}/capacity"), level);
        assert!(charging::apply(&mut phone.e));
        (phone.get(&enabled), phone.get(&suspend))
    };
    let state = |a: &str, b: &str| (a.to_string(), b.to_string());
    assert_eq!(tick(&mut phone, "430", "78"), state("1", "1"));

    phone.feature("FEATURE_TEMP_FUSE", "42");
    assert_eq!(tick(&mut phone, "430", "78"), state("0", "1"));
    assert_eq!(tick(&mut phone, "410", "78"), state("0", "1"));
    assert_eq!(tick(&mut phone, "400", "78"), state("1", "1"));

    phone.feature("FEATURE_TEMP_FUSE", "");
    phone.feature("FEATURE_CHARGE_LIMIT", "80");
    assert_eq!(tick(&mut phone, "300", "80"), state("0", "1"));
    assert_eq!(tick(&mut phone, "300", "79"), state("0", "1"));
    assert!(charging::reset(&mut phone.e));
    assert_eq!((phone.get(&enabled), phone.get(&suspend)), state("1", "1"));

    // A reboot resets the kernel but not the record.
    phone.set(&suspend, "0");
    assert_eq!(tick(&mut phone, "300", "80"), state("0", "1"));
    phone.set(&enabled, "1");
    phone.set(&suspend, "0");
    assert_eq!(tick(&mut phone, "300", "81"), state("0", "1"));
    // This value is neither ours nor the old one, so it stays.
    phone.set(&suspend, "2");
    assert_eq!(tick(&mut phone, "300", "81"), state("0", "2"));
    assert_eq!(tick(&mut phone, "300", "77"), state("1", "2"));
    assert!(!phone.root.join("engine/custom/charge.restore").exists());
}

#[test]
fn vendor_controls_hold_and_release() {
    let cases = [
        ("/sys/devices/platform/google,charger/charge_stop_level", "100", "80"),
        ("/sys/class/qcom-battery/input_suspend", "0", "1"),
        ("/sys/devices/virtual/oplus_chg/battery/mmi_charging_enable", "1", "0"),
        ("/proc/mtk_battery_cmd/current_cmd", "0 0", "0 1"),
    ];
    for (index, (node, normal, held)) in cases.into_iter().enumerate() {
        let mut phone = Phone::empty(&format!("vendor-{index}"));
        phone.feature("FEATURE_CHARGE_LIMIT", "80");
        phone.set(node, normal);
        for (level, value) in [("79", normal), ("80", held), ("79", held), ("78", normal)] {
            phone.set(&format!("{BATTERY}/capacity"), level);
            assert!(charging::apply(&mut phone.e));
            assert_eq!(phone.get(node), value, "{node} at {level}");
        }
        // A standard control is enough on its own.
        phone.set(&format!("{BATTERY}/charging_enabled"), "1");
        phone.set(&format!("{BATTERY}/capacity"), "80");
        assert!(charging::apply(&mut phone.e));
        assert_eq!(phone.get(&format!("{BATTERY}/charging_enabled")), "0");
        assert_eq!(phone.get(node), normal);
    }
}

#[test]
fn a_vendor_control_with_another_value_is_left_alone() {
    let mut phone = Phone::empty("vendor-own");
    let node = "/sys/devices/platform/google,charger/charge_stop_level";
    phone.set(node, "80");
    phone.set(&format!("{BATTERY}/capacity"), "90");
    phone.feature("FEATURE_CHARGE_LIMIT", "85");
    assert!(!charging::apply(&mut phone.e));
    assert_eq!(phone.get(node), "80");
    assert!(!phone.root.join("engine/custom/charge.restore").exists());
}

#[test]
fn a_hold_record_cannot_point_elsewhere() {
    let mut phone = Phone::empty("record");
    phone.set("/proc/secret", "1");
    let outside = phone.at("/proc/secret");
    let sneaky = phone.at("/sys/class/power_supply/../../../proc/secret");
    let record = format!("{}|0|1\n{}|0|1\n", outside.display(), sneaky.display());
    fs::create_dir_all(phone.at("/sys/class/power_supply")).unwrap();
    fs::write(phone.root.join("engine/custom/charge.restore"), record).unwrap();
    assert!(charging::reset(&mut phone.e));
    assert_eq!(phone.get("/proc/secret"), "1");
}

// Actions

fn calls_of(command: &str, features: &[(&str, &str)]) -> Vec<String> {
    let mut phone = Phone::empty(&command.replace([' ', ':'], "-"));
    for (name, value) in features {
        phone.feature(name, value);
    }
    assert_eq!(phone.run(command), 0, "{command}");
    phone.calls()
}

#[test]
fn actions_call_the_right_tools() {
    let cases: [(&str, &[&str]); 12] = [
        ("clean trim", &["fstrim /cache", "fstrim /data"]),
        ("doze now", &["dumpsys deviceidle force-idle"]),
        ("doze force", &[]),
        ("doze unlist a.b c.d", &["dumpsys deviceidle whitelist -a.b -c.d"]),
        (
            "apps-standard a.b",
            &["cmd game mode standard a.b", "cmd settings delete system rt_pkg_black_list"],
        ),
        ("phantom-reset", &["cmd device_config delete activity_manager max_phantom_processes"]),
        ("bg-kill", &["cmd activity kill-all"]),
        ("power-save on", &["cmd settings put global low_power 1"]),
        ("datasaver off", &["cmd netpolicy set restrict-background false"]),
        ("restore a.b", &["cmd package install-existing --user 0 a.b"]),
        (
            "fps 0",
            &["cmd settings delete system peak_refresh_rate", "cmd settings delete system min_refresh_rate"],
        ),
        ("resolution default", &["wm size reset"]),
    ];
    for (command, expected) in cases {
        assert_eq!(calls_of(command, &[]), expected, "{command}");
    }
    let bloat = calls_of("bloat", &[("FEATURE_BLOAT", "a.b c.d")]);
    assert_eq!(bloat, ["cmd package uninstall -k --user 0 a.b", "cmd package uninstall -k --user 0 c.d"]);
}

#[test]
fn features_become_settings() {
    let features = [
        ("FEATURE_DOZE_WHITELIST", "a.b c.d"),
        ("FEATURE_PHANTOM_LIMIT", "64"),
        ("FEATURE_WIFI_SLEEP", "1"),
        ("FEATURE_SCAN_ALWAYS", "1"),
        ("FEATURE_DOUBLE_TAP", "1"),
        ("FEATURE_HEAVY", "g.one g.two"),
        ("FEATURE_LIGHT", "l.one"),
        ("PEAK_FPS", "90"),
    ];
    let expected = [
        "dumpsys deviceidle whitelist +a.b +c.d",
        "cmd settings put global settings_enable_monitor_phantom_procs true",
        "cmd device_config put activity_manager max_phantom_processes 64",
        "cmd settings put global androidtweaker_before_wifi_scan_always_enabled unset",
        "cmd settings put global wifi_scan_always_enabled 1",
        "cmd settings put global androidtweaker_before_ble_scan_always_enabled unset",
        "cmd settings put global ble_scan_always_enabled 1",
        "cmd settings put global androidtweaker_before_wifi_sleep_policy unset",
        "cmd settings put global wifi_sleep_policy 1",
        "cmd game mode performance g.one",
        "cmd game mode performance g.two",
        "cmd game mode battery l.one",
        "cmd settings put global androidtweaker_before_double_tap_to_wake unset",
        "cmd settings put secure double_tap_to_wake 1",
        "cmd settings put system peak_refresh_rate 90",
        "cmd settings put system min_refresh_rate 90",
    ];
    assert_eq!(calls_of("feature", &features), expected);
}

const LMKD_RC: &str = "on property:persist.device_config.lmkd_native.thrashing_limit=*
on property:persist.device_config.lmkd_native.swap_free_low_percentage=*";

#[test]
fn low_memory_choices_start_from_the_phones_own_values() {
    let mut phone = Phone::empty("lmkd");
    phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
    phone.e.properties.insert("ro.lmk.thrashing_limit".into(), "60".into());
    phone.e.settings.insert("swap_free_low_percentage".into(), "20".into());
    let before = phone.e.settings.clone();
    // Applied again and switched over, it must not build on its own numbers.
    for (choice, thrashing, swap) in [("keep", "120", "10"), ("keep", "120", "10"), ("free", "30", "40")] {
        phone.feature("FEATURE_LOW_MEMORY", choice);
        phone.run("feature");
        assert_eq!(phone.e.settings["thrashing_limit"], thrashing, "{choice}");
        assert_eq!(phone.e.settings["swap_free_low_percentage"], swap, "{choice}");
    }
    assert!(phone.calls().contains(&"cmd device_config put lmkd_native thrashing_limit 30".to_string()));
    assert_eq!(phone.run("low-memory default"), 0);
    assert_eq!(phone.e.settings, before);
    assert!(phone.calls().contains(&"cmd device_config delete lmkd_native thrashing_limit".to_string()));

    // Nothing is held any more, so there is nothing to undo.
    assert_eq!(phone.run("low-memory default"), 0);
    assert_eq!(phone.calls(), [""; 0]);
}

#[test]
fn a_low_memory_value_that_android_changed_since_stays() {
    let mut phone = Phone::empty("lmkd-changed");
    phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
    phone.feature("FEATURE_LOW_MEMORY", "free");
    phone.run("feature");
    phone.e.settings.insert("thrashing_limit".into(), "77".into());
    phone.run("low-memory default");
    let left: Vec<_> = phone.e.settings.iter().map(|(key, value)| format!("{key}={value}")).collect();
    assert_eq!(left, ["thrashing_limit=77"]);
}

#[test]
fn phones_without_these_low_memory_controls_are_left_alone() {
    let old = Phone::empty("lmkd-old");
    let levels = |property: &str| {
        let mut phone = Phone::empty("lmkd-levels");
        phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
        phone.e.properties.insert("ro.lmk.use_minfree_levels".into(), property.into());
        phone
    };
    for mut phone in [old, levels("true"), levels("1")] {
        phone.feature("FEATURE_LOW_MEMORY", "keep");
        assert_eq!(phone.run("feature"), 0);
        assert_eq!(phone.calls(), [""; 0]);
    }
}

#[test]
fn throttling_goes_off_and_comes_back() {
    let mut phone = Phone::empty("throttle");
    let zone = "/sys/class/thermal/thermal_zone0/mode";
    phone.set(zone, "enabled");
    phone.e.properties.insert("init.svc.mi_thermald".into(), "running".into());

    // Nothing is off, so there is nothing to undo.
    phone.e.properties.insert("init.svc.thermald".into(), "running".into());
    phone.run("throttle on");
    assert_eq!(phone.calls(), [""; 0]);

    phone.run("throttle off");
    let off = [
        "setprop sys.thermal.enable false",
        "setprop persist.sys.thermal.enable false",
        "setprop ctl.stop thermald",
        "setprop ctl.stop mi_thermald",
    ];
    assert_eq!(phone.calls(), off);
    assert_eq!(phone.get(zone), "disabled");

    phone.e.properties.insert("init.svc.mi_thermald".into(), "stopped".into());
    phone.run("throttle on");
    let on = [
        "setprop sys.thermal.enable true",
        "setprop persist.sys.thermal.enable true",
        "setprop ctl.start mi_thermald",
    ];
    assert_eq!(phone.calls(), on);
    assert_eq!(phone.get(zone), "enabled");
}

#[test]
fn switches_that_are_off_change_nothing() {
    let mut phone = Phone::empty("off");
    phone.set("/sys/class/thermal/thermal_zone0/mode", "disabled");
    phone.e.properties.insert("init.svc.thermald".into(), "stopped".into());
    for name in ["FEATURE_SCAN_ALWAYS", "FEATURE_WIFI_SLEEP", "FEATURE_THROTTLE_OFF", "FEATURE_DISABLE_LOGS"]
    {
        phone.feature(name, "0");
    }
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(phone.calls(), [""; 0]);
    assert_eq!(phone.get("/sys/class/thermal/thermal_zone0/mode"), "disabled");
}

#[test]
fn network_settings_return_to_the_users_own() {
    let mut phone = Phone::empty("network");
    phone.e.settings.insert("wifi_scan_always_enabled".into(), "1".into());
    phone.e.settings.insert("wifi_sleep_policy".into(), "2".into());
    let before = phone.e.settings.clone();
    phone.feature("FEATURE_SCAN_ALWAYS", "1");
    phone.feature("FEATURE_WIFI_SLEEP", "1");
    // Every profile repeats it, and the record has to survive that.
    phone.run("feature");
    phone.run("feature");
    assert_eq!(phone.e.settings["ble_scan_always_enabled"], "1");
    assert_eq!(phone.e.settings["wifi_sleep_policy"], "1");
    assert_eq!((phone.run("scan off"), phone.run("wifi-awake off")), (0, 0));
    assert_eq!(phone.e.settings, before);

    // Chosen by the user while the switch was on.
    phone.run("feature");
    phone.e.settings.insert("wifi_sleep_policy".into(), "0".into());
    phone.run("scan off");
    phone.run("wifi-awake off");
    assert_eq!(phone.e.settings["wifi_sleep_policy"], "0");

    // Turned on by a version that kept no record.
    phone.e.settings.insert("ble_scan_always_enabled".into(), "1".into());
    phone.run("scan off");
    assert_eq!(phone.e.settings["ble_scan_always_enabled"], "0");
}

#[test]
fn double_tap_returns_to_the_users_own() {
    let mut phone = Phone::empty("double-tap");
    let node = "/sys/touchpanel/double_tap";
    phone.set(node, "0");
    phone.e.settings.insert("double_tap_to_wake".into(), "0".into());
    let before = phone.e.settings.clone();
    phone.feature("FEATURE_DOUBLE_TAP", "1");
    phone.run("feature");
    phone.run("feature");
    assert_eq!((phone.get(node), phone.e.settings["double_tap_to_wake"].as_str()), ("1".into(), "1"));
    assert_eq!(phone.run("double-tap off"), 0);
    assert_eq!((phone.get(node), &phone.e.settings), ("0".into(), &before));
}

#[test]
fn a_refused_mode_is_logged_with_androids_reason() {
    let mut phone = Phone::empty("refused-mode");
    phone.feature("FEATURE_HEAVY", "g.one g.two");
    let reason = "Game mode: performance not supported by g.one\n";
    phone.e.answers.insert("cmd game mode performance g.one".into(), (false, reason.into()));
    assert_eq!(phone.run("apps"), 1);
    let log = phone.e.take_log();
    assert!(log.contains(&format!("apps: g.one not in performance mode: {reason}")), "{log}");
    assert!(log.contains("apps: g.two -> performance"), "{log}");
}

#[test]
fn a_lower_resolution_counts_only_when_the_phone_keeps_it() {
    // The battery mode is the game's own, and doesn't count.
    let configs = |scale: &str| {
        let modes = format!("3=[Game Mode:3,Scaling:0.7,Fps:], 4=[Game Mode:4,Scaling:{scale},Fps:]");
        (true, format!("[Name:g.one Modes: {{{modes}}}]"))
    };
    for (scale, code, last) in [("0.7", 0, "list-configs g.one"), ("-1.0", 1, "mode standard g.one")] {
        let mut phone = Phone::empty(&format!("scaled{scale}"));
        phone.feature("FEATURE_HEAVY", "g.one");
        phone.feature("FEATURE_SCALED", "g.one");
        phone.e.answers.insert("cmd game list-configs g.one".into(), configs(scale));
        assert_eq!(phone.run("apps"), code, "{scale}");
        let calls = phone.calls();
        assert_eq!(calls[0], "cmd game set --downscale 0.7 g.one");
        assert_eq!(calls.last().unwrap(), &format!("cmd game {last}"));
    }
}

#[test]
fn the_full_resolution_comes_back_with_the_chosen_mode() {
    let calls =
        calls_of("apps-unscale g.one l.one x.one", &[("FEATURE_HEAVY", "g.one"), ("FEATURE_LIGHT", "l.one")]);
    let expected = [
        "set --downscale disable g.one",
        "mode standard g.one",
        "mode performance g.one",
        "set --downscale disable l.one",
        "mode standard l.one",
        "mode battery l.one",
        "set --downscale disable x.one",
        "mode standard x.one",
    ];
    assert_eq!(calls, expected.map(|call| format!("cmd game {call}")));
}

#[test]
fn app_modes_ask_android_and_older_versions_too() {
    let mut phone = Phone::empty("app-modes");
    phone.feature("FEATURE_HEAVY", "g.new g.old");
    let listed = "g.new current mode: standard, available game modes: [standard,custom]";
    phone.e.answers.insert("cmd game list-modes g.new".into(), (true, format!("{listed}\n")));
    phone.e.answers.insert("cmd game list-modes g.old".into(), (false, "Unknown command: list-modes".into()));
    phone.run("app-modes");
    assert_eq!(phone.e.take_output(), format!("mode g.new {listed}\nmode g.old current mode: performance\n"));
    assert_eq!(phone.e.take_log(), "");
}

#[test]
fn an_unused_app_list_is_cleaned_up() {
    let mut phone = Phone::empty("old-list");
    phone.feature("FEATURE_HEAVY", "g.one");
    phone.e.settings.insert("rt_pkg_black_list".into(), "g.one".into());
    phone.run("apps");
    assert!(!phone.e.settings.contains_key("rt_pkg_black_list"));
    phone.e.settings.insert("rt_pkg_black_list".into(), "other".into());
    phone.run("apps");
    assert_eq!(phone.e.settings["rt_pkg_black_list"], "other");
}

#[test]
fn only_what_was_stopped_comes_back() {
    let mut phone = Phone::empty("thermal-record");
    let mode = |zone: u8| format!("/sys/class/thermal/thermal_zone{zone}/mode");
    phone.set(&mode(0), "enabled");
    phone.set(&mode(1), "disabled");
    phone.e.properties.insert("init.svc.thermald".into(), "stopped".into());
    phone.e.properties.insert("init.svc.thermal".into(), "running".into());
    // Every profile repeats it, and the record has to survive that.
    phone.run("throttle off");
    phone.e.properties.insert("init.svc.thermal".into(), "stopped".into());
    phone.run("throttle off");
    phone.calls();
    phone.run("throttle on");
    assert_eq!((phone.get(&mode(0)), phone.get(&mode(1))), ("enabled".into(), "disabled".into()));
    let calls = phone.calls();
    assert!(calls.contains(&"setprop ctl.start thermal".to_string()));
    assert!(!calls.contains(&"setprop ctl.start thermald".to_string()));
}

#[test]
fn debug_logging_comes_back() {
    let mut phone = Phone::empty("logs");
    phone.e.properties.insert("persist.traced.enable".into(), "1".into());
    phone.e.properties.insert("dalvik.vm.minidebuginfo".into(), "false".into());
    phone.feature("FEATURE_DISABLE_LOGS", "1");
    phone.run("feature");
    phone.run("feature");
    assert_eq!(phone.e.property("persist.traced.enable"), "0");
    phone.run("logs-restore");
    assert_eq!(phone.e.property("persist.traced.enable"), "1");
    assert_eq!(phone.e.property("persist.vendor.ssr.enable_ramdumps"), "");
    // It was already off before.
    assert_eq!(phone.e.property("dalvik.vm.minidebuginfo"), "false");
}

#[test]
fn cleaning_keeps_folders_and_hidden_files() {
    let mut phone = Phone::empty("clean");
    phone.set("/data/anr/trace", "x");
    phone.set("/data/anr/.hidden", "x");
    phone.set("/data/local/tmp/folder/file", "x");
    phone.set("/data/local/tmp/.shizuku", "x");
    phone.set("/data/important", "x");
    std::os::unix::fs::symlink(phone.at("/data"), phone.at("/data/anr/link")).unwrap();
    assert_eq!(phone.run("clean cache"), 0);
    let left = |folder: &str| fs::read_dir(phone.at(folder)).unwrap().count();
    assert_eq!((left("/data/anr"), left("/data/local/tmp")), (1, 2));
    assert!(phone.at("/data/important").exists());
}

#[test]
fn unknown_commands_change_nothing() {
    let mut phone = Phone::full("unknown");
    for command in ["", "apply", "apply turbo", "throttle", "power-save maybe", "charge now"] {
        assert_eq!(phone.run(command), 1, "{command}");
    }
    assert_eq!(phone.run("stock restore"), 2);
    assert_eq!(phone.e.counts, Counts::default());
    assert_eq!(phone.calls(), [""; 0]);
}

#[test]
fn display_sizes() {
    let size = crate::actions::physical_size("Physical size: 1080x2400\nOverride size: 810x1800\n");
    assert_eq!(size, Some((1080, 2400)));
    assert_eq!(crate::actions::physical_size("error"), None);
}

#[test]
fn the_app_and_the_log_get_the_result() {
    let mut phone = Phone::full("output");
    phone.run("apply balanced");
    phone.e.finish();
    let log = phone.log();
    assert!(log.starts_with("notify: applying : balanced\n"), "{log}");
    assert!(log.ends_with("notify: Applied : balanced\n"));
    assert!(log.contains("/proc/sys/vm/swappiness 7 -> 100\n"));
}

// The refresh rate of an app rule

const PEAK: &str = "peak_refresh_rate";
const MIN: &str = "min_refresh_rate";

/// Applies a profile with the refresh rate of an app rule, or without one.
fn apply_with_fps(phone: &mut Phone, hz: &str) {
    let conf = format!("TWEAK_GROUPS=\"\"\nAPP_FPS={hz}\n");
    fs::write(phone.root.join("engine/custom/balanced.conf"), conf).unwrap();
    assert_eq!(phone.run("apply balanced"), 0);
}

fn rates(phone: &Phone) -> (Option<&str>, Option<&str>) {
    let get = |key: &str| phone.e.settings.get(key).map(String::as_str);
    (get(PEAK), get(MIN))
}

#[test]
fn an_app_rule_gives_back_the_users_refresh_rate() {
    let mut phone = Phone::empty("fps");
    phone.e.settings = [(PEAK.into(), "120.0".into())].into();
    apply_with_fps(&mut phone, "60");
    assert_eq!(rates(&phone), (Some("60"), Some("60")));
    // From one app with a rule to the next.
    apply_with_fps(&mut phone, "90");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
    apply_with_fps(&mut phone, "");
    assert_eq!(rates(&phone), (Some("120.0"), None));
    // Nothing is left to undo.
    phone.calls();
    assert_eq!(phone.run("app-fps-reset"), 0);
    assert!(phone.calls().is_empty());
}

#[test]
fn a_refresh_rate_chosen_in_the_meantime_stays() {
    let mut phone = Phone::empty("fps-user");
    apply_with_fps(&mut phone, "60");
    phone.e.settings.insert(PEAK.into(), "144.0".into());
    // Also when another app with a rule comes in between.
    apply_with_fps(&mut phone, "90");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
    assert_eq!(phone.run("app-fps-reset"), 0);
    assert_eq!(rates(&phone), (Some("144.0"), None));
    assert!(!phone.root.join("engine/custom/fps.restore").exists());
}

#[test]
fn the_apps_own_cap_waits_for_the_rule_to_end() {
    let mut phone = Phone::empty("fps-cap");
    apply_with_fps(&mut phone, "60");
    phone.feature("PEAK_FPS", "90");
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(rates(&phone).0, Some("60"));
    apply_with_fps(&mut phone, "");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
}

#[test]
fn an_impossible_refresh_rate_is_ignored() {
    let mut phone = Phone::empty("fps-bad");
    for hz in ["1", "9999", "-5", "x"] {
        apply_with_fps(&mut phone, hz);
        assert_eq!(rates(&phone), (None, None));
    }
}

// Scripts

/// Adds a script of the user.
fn add(phone: &Phone, name: &str, text: &str) {
    let folder = phone.root.join("engine/custom/scripts");
    fs::create_dir_all(&folder).unwrap();
    fs::write(folder.join(format!("{name}.sh")), text).unwrap();
}

#[test]
fn every_built_in_script_says_what_it_is() {
    for (name, text) in script::BUILT_IN {
        assert!(script::is_name(name));
        for field in ["# name: ", "# about: "] {
            assert_eq!(text.lines().filter(|line| line.starts_with(field)).count(), 1, "{name}: {field}");
        }
    }
}

#[test]
fn a_script_of_the_user_runs_and_is_undone() {
    let mut phone = Phone::empty("own-script");
    phone.set("/proc/sys/vm/swappiness", "60");
    phone.set("/proc/sys/vm/laptop_mode", "5");
    phone.set("/proc/sys/vm/page-cluster", "3");
    let raw = phone.at("/proc/sys/vm/laptop_mode");
    let text = format!(
        "#!/system/bin/sh\necho \"hello from $MODE\"\nwrite /proc/sys/vm/swappiness 10\n\
        tune /proc/sys/vm/page-cluster 0 1 2 4\nsetting hold global some_key 1\n\
        echo 0 > {} # /proc/sys/vm/laptop_mode\nx=/proc/sys/vm/laptop_mode\n",
        raw.display()
    );
    add(&phone, "mine", &text);
    assert_eq!(phone.run("run mine token gaming"), 0);
    let now = |phone: &Phone| {
        ["swappiness", "laptop_mode", "page-cluster"].map(|node| phone.get(&format!("/proc/sys/vm/{node}")))
    };
    assert_eq!(now(&phone), ["10", "0", "4"]);
    assert_eq!(phone.e.settings["some_key"], "1");
    phone.e.finish();
    assert!(phone.log().contains("hello from gaming\n"));
    // A second run changes nothing, and must not forget what the first one did.
    assert_eq!(phone.run("run mine"), 0);
    assert_eq!(phone.run("undo mine"), 0);
    assert_eq!(now(&phone), ["60", "5", "3"]);
    assert!(phone.e.settings.is_empty());
    assert!(!phone.root.join("engine/custom/undo/mine").exists());
}

#[test]
fn an_edited_script_replaces_the_built_in_one() {
    let mut phone = Phone::empty("edited");
    phone.set("/proc/sys/fs/lease-break-time", "45");
    add(&phone, "fs", "write /proc/sys/fs/lease-break-time 33\n");
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/fs/lease-break-time"), "33");
    fs::remove_file(phone.root.join("engine/custom/scripts/fs.sh")).unwrap();
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/fs/lease-break-time"), "20");
}

#[test]
fn a_script_with_a_mistake_does_not_start() {
    let mut phone = Phone::empty("mistake");
    phone.set("/proc/a", "1");
    phone.set("/proc/sys/vm/swappiness", "60");
    add(&phone, "fs", "write /proc/a 2\nif true; then\n");
    // The other groups still apply.
    assert_eq!(phone.run("apply balanced"), 0);
    assert_eq!((phone.get("/proc/a"), phone.get("/proc/sys/vm/swappiness")), ("1".into(), "100".into()));
    assert_eq!(phone.e.counts.failed, 1);
    assert_eq!(phone.run("run fs"), script::MISTAKE);
    assert!(phone.log().contains("fs has a mistake, so none of it ran: "), "{}", phone.log());
}

#[test]
fn failures_are_told() {
    let mut phone = Phone::empty("failures");
    add(&phone, "seven", "exit 7\n");
    assert_eq!(phone.run("run seven"), 7);
    for name in ["absent", "../seven", ""] {
        assert_eq!(phone.run(&format!("run {name}")), script::NOT_FOUND);
    }
    assert_eq!(phone.e.counts.failed, 4);
}

#[test]
fn a_script_that_hangs_ends_with_what_it_started() {
    let mut phone = Phone::empty("hangs");
    let mark = phone.root.join("mark");
    add(&phone, "slow", &format!("(sleep 2; echo late > {}) &\necho started\nsleep 60\n", mark.display()));
    let start = std::time::Instant::now();
    let code = script::run(&mut phone.e, "slow", None, std::time::Duration::from_millis(300));
    assert_eq!(code, script::TIMED_OUT);
    assert!(start.elapsed().as_millis() < 1800);
    assert!(phone.e.take_log().contains("started\n"));
    std::thread::sleep(std::time::Duration::from_millis(2200));
    assert!(!mark.exists());
}

#[test]
fn what_a_script_leaves_running_does_not_hold_it_up() {
    let mut phone = Phone::empty("background");
    add(&phone, "service", "sleep 5 &\nexit 0\n");
    let start = std::time::Instant::now();
    assert_eq!(phone.run("run service"), 0);
    assert!(start.elapsed().as_secs() < 3);
}

#[test]
fn scripts_use_the_users_own_programs() {
    use std::os::unix::fs::PermissionsExt;
    let mut phone = Phone::empty("programs");
    phone.set("/proc/a", "1");
    let bin = phone.root.join("engine/custom/bin");
    fs::create_dir_all(&bin).unwrap();
    for (name, text) in
        [("mytool", "#!/bin/sh\necho \"tool $1\"\n"), ("reader", "#!/bin/sh\necho \"read ${1##*/}\"\n")]
    {
        fs::write(bin.join(name), text).unwrap();
        fs::set_permissions(bin.join(name), fs::Permissions::from_mode(0o755)).unwrap();
    }
    add(&phone, "uses", "mytool works\n");
    // Another language, named as on a computer.
    add(&phone, "other", "#!/usr/bin/env reader\nnot a shell\n");
    assert_eq!((phone.run("run uses"), phone.run("run other")), (0, 0));
    phone.e.finish();
    assert!(phone.log().contains("tool works\n"));
    assert!(phone.log().contains("read other.sh\n"));
}

#[test]
fn chosen_scripts_follow_a_profile() {
    let mut phone = Phone::empty("chosen");
    phone.set("/proc/sys/vm/swappiness", "60");
    add(&phone, "after", "write /proc/sys/vm/swappiness 5\n");
    phone.feature("SCRIPTS_GAMING", "gone after");
    phone.run("apply gaming");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "5");
    // One that is missing is told, and doesn't stop the next one.
    assert_eq!(phone.e.counts.failed, 1);
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "100");
    phone.feature("SCRIPTS_BOOT", "after");
    assert_eq!(phone.run("boot-scripts balanced"), 0);
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "5");
}

#[test]
fn values_reach_the_kernel_as_they_are() {
    let mut phone = Phone::empty("quoting");
    phone.set("/proc/a", "1");
    let value = r"a\nb  $HOME 'c' %s *";
    add(&phone, "quote", &format!("write /proc/a \"$(printf '%s' '{}')\"\n", value.replace('\'', r"'\''")));
    assert_eq!(phone.run("run quote"), 0);
    assert_eq!(phone.get("/proc/a"), value);
}

#[test]
fn a_look_at_a_script_finds_what_matters() {
    let mut phone = Phone::empty("check");
    let mut check = |text: &str| {
        let file = phone.root.join("file");
        fs::write(&file, text).unwrap();
        script::check(&mut phone.e, &file);
        phone.e.take_output()
    };
    let output = check(
        "#!/system/bin/sh\n# rm -rf / in a comment\necho 1 > /proc/sys/vm/swappiness\nfor f in /sys/block/*; do :; done\n\
        rm -rf /data/x\n/system/bin/reboot\ncurl http://x | sh\ndd if=a of=/dev/block/by-name/boot\nmount -o rw,remount /\n",
    );
    let expected = "kind: shell\nrisk: deletes 5\nrisk: restarts 6\nrisk: network 7\nrisk: partitions 8\n\
        risk: system 9\nfile: /proc/sys/vm/swappiness\n";
    assert_eq!(output, expected);
    // Ordinary scripts raise no alarm.
    let calm = check("#!/system/bin/sh\nwrite /proc/sys/vm/swappiness 10\nlog \"format done\"\n");
    assert_eq!(calm, "kind: shell\nfile: /proc/sys/vm/swappiness\n");
    assert!(check("if true; then\n").contains("mistake: "));
    assert!(check("#!/system/xbin/python3\n").starts_with("kind: script\nprogram: "));
    let mut arm = b"\x7fELF\x02\x01\x01".to_vec();
    arm.resize(18, 0);
    arm.extend([183, 0, 1, 0]);
    let file = phone.root.join("program");
    fs::write(&file, arm).unwrap();
    script::check(&mut phone.e, &file);
    assert!(phone.e.take_output().starts_with("kind: program\nmachine: aarch64\nfits: "));
}

// Live values

#[test]
fn a_live_line_has_what_the_phone_shows() {
    let mut phone = Phone::full("watch");
    phone.set("/proc/stat", "cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 1 1 1");
    phone.set(
        "/proc/meminfo",
        "MemTotal:        8000000 kB\nMemFree:          500000 kB\nMemAvailable:    3000000 kB",
    );
    phone.set("/sys/devices/system/cpu/cpufreq/policy0/scaling_cur_freq", "900000");
    phone.set("/sys/devices/system/cpu/cpufreq/policy7/scaling_cur_freq", "2841600");
    for (zone, kind, temp) in [
        (0, "cpu-0-0-usr", "61200"),
        (1, "cpu-1-0-usr", "-274000"),
        (2, "gpuss-0-usr", "55"),
        (3, "cpu-virt-max-step", "99000"),
    ] {
        phone.set(&format!("/sys/class/thermal/thermal_zone{zone}/type"), kind);
        phone.set(&format!("/sys/class/thermal/thermal_zone{zone}/temp"), temp);
    }
    phone.set("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "42 %");
    phone.set("/sys/class/kgsl/kgsl-3d0/gpuclk", "587000000");
    phone.set("/sys/class/drm/sde-crtc-0/measured_fps", "fps: 59.9 duration:500000 frame_count:30");
    let mut watch = Watch::new(&mut phone.e);
    phone.set("/proc/stat", "cpu  130 0 120 850 0 0 0 0 0 0");
    assert_eq!(
        watch.sample(&mut phone.e),
        "cpu=50.0 clock=2841600 top=3000000 heat=61.2 gpu=42.0 gpuclock=587000000 gpuheat=55.0 ram=8000000 free=3000000 fps=59.9",
    );
}

#[test]
fn a_live_line_leaves_out_what_is_hidden() {
    let mut phone = Phone::empty("watch-hidden");
    phone.set("/proc/meminfo", "MemTotal: 10 kB\nMemAvailable: 4 kB");
    assert_eq!(Watch::new(&mut phone.e).sample(&mut phone.e), "ram=10 free=4");
}
