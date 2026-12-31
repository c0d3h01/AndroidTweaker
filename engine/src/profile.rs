//! Applies the four profiles. What each group changes stands in its script, in
//! `scripts/tweaks`, and docs/TWEAKS.md explains it.
//!
//! Here is what has to work whatever those scripts say: Gaming ends with its profile,
//! and the parts that a shell can't do well.

use crate::actions;
use crate::conf;
use crate::device::Device;
use crate::engine::Engine;
use crate::script;

const CPU: &str = "/sys/devices/system/cpu";
const KERNEL: &str = "/proc/sys/kernel";

/// In this order. Each is a script of the same name.
const GROUPS: [&str; 15] = [
    "renice", "cpu", "gpu", "io", "sched", "stune", "thermal", "vm", "fs", "display", "ksm", "kernel",
    "network", "doze", "system",
];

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
            Mode::Battery => "battery",
            Mode::Balanced => "balanced",
            Mode::Performance => "performance",
        }
    }
}

pub fn apply(e: &mut Engine, mode: Mode) -> bool {
    e.note(&format!("notify: applying : {}", mode.name()));
    let file = e.dir.join(format!("custom/{}.conf", mode.name()));
    if let Ok(custom) = conf::load(&file) {
        e.custom = custom;
    }
    for group in GROUPS {
        if e.wants(group) {
            script::run(e, group, Some(mode), script::UNWATCHED);
        }
        // If a write crashes the phone, the log shows how far it got.
        e.flush();
    }
    let device = Device::detect(e);
    release_pins(e, &device);
    actions::apply_features(e);
    let unthrottled = mode == Mode::Gaming && e.includes("thermal");
    actions::gaming_throttle(e, !unthrottled);
    let hz = e.custom.get("APP_FPS").and_then(|hz| hz.parse().ok());
    actions::app_fps(e, hz);
    // Last, so that what they set stays.
    script::run_list(e, &format!("SCRIPTS_{}", mode.name().to_uppercase()), Some(mode));
    e.print_summary();
    e.note(&format!("notify: Applied : {}", mode.name()));
    true
}

/// For what only Gaming changes. Otherwise the phone's own value comes back.
pub fn while_gaming(e: &mut Engine, on: bool, node: &str, value: &str) {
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
pub fn lock_gpu(e: &mut Engine, percent: u64) {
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

/// Governors that every kernel has. Another one that is in use came with the phone or
/// its kernel, such as `walt`, `sched_pixel` or `sugov_ext`, and fits it better.
const GENERIC_GOVERNORS: [&str; 7] =
    ["schedutil", "interactive", "ondemand", "conservative", "performance", "powersave", "userspace"];

/// The user's pick, or the phone's own one if it is a vendor's. A cluster that lacks the
/// pick falls back to its default.
pub fn pick_governor(e: &mut Engine, folder: &str) -> Option<String> {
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

/// The larger number at each place.
pub fn larger(wanted: &str, own: &str) -> String {
    let mut own = own.split_whitespace().map(|n| n.parse().unwrap_or(0));
    let numbers = wanted.split(' ').map(|n| n.parse().unwrap_or(0u64).max(own.next().unwrap_or(0)));
    numbers.map(|n| n.to_string()).collect::<Vec<_>>().join(" ")
}
