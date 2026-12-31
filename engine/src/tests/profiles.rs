//! What each profile writes, on phones of every kind.

use std::collections::BTreeMap;
use std::fs;

use super::{Phone, CPU, GPU_MAX, GPU_MIN};
use crate::engine::Counts;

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

// Android's shell calculates with 32 bits. Percentages of a GPU clock in Hz
// overflowed, and it chose the lowest step instead of these.

#[test]
fn battery_matches_the_shell_engine() {
    let changed = [(GPU_MAX, "490000000")];
    compare("battery", "battery", "", include_str!("../../tests/battery.txt"), &changed);
}

#[test]
fn balanced_matches_the_shell_engine() {
    compare("balanced", "balanced", "", include_str!("../../tests/balanced.txt"), &[]);
}

#[test]
fn performance_matches_the_shell_engine() {
    let changed = [(GPU_MIN, "490000000")];
    compare("performance", "performance", "", include_str!("../../tests/performance.txt"), &changed);
}

#[test]
fn custom_limits_match_the_shell_engine() {
    let conf =
        "TWEAK_GROUPS=\"cpu gpu kernel sched stune io vm fs ksm doze network display renice system\"\n\
        CPU_CEILING_PCT=50\nGPU_CEILING_PCT=60\nVM_SWAPPINESS=60\nIO_READ_AHEAD=256\n";
    let changed = [(GPU_MAX, "490000000"), (GPU_MIN, "490000000")];
    compare("limits", "performance", conf, include_str!("../../tests/limits.txt"), &changed);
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
