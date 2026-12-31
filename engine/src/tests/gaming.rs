//! What only Gaming holds, and that nothing of it stays.

use std::collections::BTreeMap;
use std::fs;
use std::path::PathBuf;

use super::{cluster_limits, Phone, GPU_MAX, GPU_MIN};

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
