use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;

use crate::conf;
use crate::device::Device;
use crate::engine::{Counts, Engine};
use crate::{charging, priority, run};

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

/// `tests/<case>.txt` is what the shell engine, up to version 16, left on the same
/// phone. `changed` lists the nodes that are different on purpose.
fn compare(case: &str, mode: &str, conf: &str, expected: &str, changed: &[(&str, &str)]) {
    let mut phone = Phone::full(case);
    fs::write(phone.root.join(format!("engine/custom/{mode}.conf")), conf).unwrap();
    assert_eq!(phone.run(&format!("apply {mode}")), 0);

    let mut expected: BTreeMap<&str, &str> = expected.lines().map(|l| l.split_once(' ').unwrap()).collect();
    // The kernel pauses a device that has no queue, and then refuses this value.
    expected.insert("/sys/block/dm-0/queue/nr_requests", "7");
    // It turned on every thermal zone, also those that the vendor leaves off.
    expected.insert("/sys/class/thermal/thermal_zone0/mode", "disabled");
    // Write-only on a phone, and any write starts a boost.
    expected.insert("/sys/devices/system/cpu/cpufreq/policy4/interactive/boostpulse", "7");
    expected.extend(changed.iter().copied());
    for (node, value) in &expected {
        assert_eq!(phone.get(node), *value, "{case}: {node}");
    }
    assert_eq!(phone.e.counts.failed, 0);

    // A second time there is nothing left to do, but for nodes that show a list.
    let first = std::mem::take(&mut phone.e.counts);
    assert_eq!(phone.run(&format!("apply {mode}")), 0);
    assert!(first.written > 130, "{first:?}");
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
    for command in ["apply battery", "charge", "charge reset", "misc", "clean ram", "clean cache"] {
        assert_eq!(phone.run(command), 126, "{command}");
    }
    phone.feature("FEATURE_THROTTLE_OFF", "1");
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(phone.e.counts, Counts::default());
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
    priority::apply(&mut phone.e);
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
    let cases: [(&str, &[&str]); 11] = [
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
        "cmd settings put system rt_pkg_black_list g.one g.two",
        "cmd settings put system peak_refresh_rate 90",
        "cmd settings put system min_refresh_rate 90",
    ];
    assert_eq!(calls_of("feature", &features), expected);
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
