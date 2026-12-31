//! The user's settings: what is allowed, and how the engine gets to know them.

use std::collections::BTreeSet;
use std::ops::RangeInclusive;

use serde::{Deserialize, Serialize};

use crate::monitor::Charging;

pub const FPS: RangeInclusive<i32> = 30..=240;
pub const CEILING: RangeInclusive<i32> = 20..=100;

/// The codes are stored on phones, so they never change. 3 was retired.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Profile {
    Battery,
    Balanced,
    Performance,
    Gaming,
}

impl Profile {
    pub fn code(self) -> i32 {
        match self {
            Profile::Battery => 1,
            Profile::Balanced => 2,
            Profile::Performance => 4,
            Profile::Gaming => 5,
        }
    }

    pub fn from_code(code: i32) -> Option<Profile> {
        [Profile::Battery, Profile::Balanced, Profile::Performance, Profile::Gaming]
            .into_iter()
            .find(|profile| profile.code() == code)
    }
}

/// Zero turns a setting off; anything else has to be in `range`.
pub fn zero_or(value: i32, range: RangeInclusive<i32>) -> i32 {
    if value == 0 {
        0
    } else {
        within(value, range)
    }
}

/// A name like `com.example.app`, or nothing for text that could be anything else.
pub fn clean_package(name: &str) -> Option<String> {
    let name = name.trim();
    let word = |part: &str| {
        !part.is_empty() && part.bytes().all(|byte| byte.is_ascii_alphanumeric() || byte == b'_')
    };
    (name.contains('.') && name.split('.').all(word)).then(|| name.to_string())
}

pub fn within(value: i32, range: RangeInclusive<i32>) -> i32 {
    value.clamp(*range.start(), *range.end())
}

fn clean_packages(names: BTreeSet<String>) -> BTreeSet<String> {
    names.iter().filter_map(|name| clean_package(name)).collect()
}

/// The switches that don't belong to a profile. Zero and empty leave the phone alone.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Tuning {
    pub charging: Charging,
    pub throttle_off: bool,
    pub force_doze: bool,
    pub doze_whitelist: BTreeSet<String>,
    pub auto_data_saver: bool,
    pub auto_power_save: bool,
    pub kill_background: bool,
    pub disable_logs: bool,
    pub phantom_limit: i32,
    pub wifi_sleep: bool,
    pub scan_always: bool,
    pub heavy_apps: BTreeSet<String>,
    pub light_apps: BTreeSet<String>,
    /// The heavy apps that run with a lower resolution, for lack of a performance mode.
    pub scaled_apps: BTreeSet<String>,
    pub bloat: BTreeSet<String>,
    pub resolution: String,
    pub peak_fps: i32,
    pub double_tap_wake: bool,
    pub gpu_lock: bool,
    pub low_memory: String,
}

impl Tuning {
    pub fn clean(self) -> Tuning {
        let one_of = |value: String, known: [&str; 2], other: &str| {
            if known.contains(&value.as_str()) {
                value
            } else {
                other.to_string()
            }
        };
        let light_apps = clean_packages(self.light_apps);
        // An app cannot be heavy and light at once; light wins.
        let heavy_apps = &clean_packages(self.heavy_apps) - &light_apps;
        Tuning {
            charging: Charging {
                charge_limit: zero_or(self.charging.charge_limit, 50..=100),
                temp_fuse: zero_or(self.charging.temp_fuse, 35..=60),
                ..self.charging
            },
            phantom_limit: zero_or(self.phantom_limit, 4..=64),
            peak_fps: zero_or(self.peak_fps, FPS),
            scaled_apps: &self.scaled_apps & &heavy_apps,
            heavy_apps,
            light_apps,
            doze_whitelist: clean_packages(self.doze_whitelist),
            bloat: clean_packages(self.bloat),
            resolution: one_of(self.resolution, ["low", "16:9"], "default"),
            low_memory: one_of(self.low_memory, ["keep", "free"], ""),
            ..self
        }
    }

    /// `KEY=value` lines that the engine reads before any command.
    pub fn conf(&self) -> String {
        let flag = |on: bool| if on { "1" } else { "0" }.to_string();
        let number = |value: i32| if value == 0 { String::new() } else { value.to_string() };
        let list = |names: &BTreeSet<String>| format!("\"{}\"", join(names));
        let lines = [
            ("FEATURE_CHARGE_LIMIT", number(self.charging.charge_limit)),
            ("FEATURE_CHARGE_BYPASS", flag(self.charging.charge_bypass)),
            ("FEATURE_TEMP_FUSE", number(self.charging.temp_fuse)),
            ("FEATURE_THROTTLE_OFF", flag(self.throttle_off)),
            ("FEATURE_GPU_LOCK", flag(self.gpu_lock)),
            ("FEATURE_FORCE_DOZE", flag(self.force_doze)),
            ("FEATURE_DOZE_WHITELIST", list(&self.doze_whitelist)),
            ("FEATURE_DISABLE_LOGS", flag(self.disable_logs)),
            ("FEATURE_PHANTOM_LIMIT", number(self.phantom_limit)),
            ("FEATURE_LOW_MEMORY", self.low_memory.clone()),
            ("FEATURE_WIFI_SLEEP", flag(self.wifi_sleep)),
            ("FEATURE_SCAN_ALWAYS", flag(self.scan_always)),
            ("FEATURE_DOUBLE_TAP", flag(self.double_tap_wake)),
            ("FEATURE_HEAVY", list(&self.heavy_apps)),
            ("FEATURE_LIGHT", list(&self.light_apps)),
            ("FEATURE_SCALED", list(&self.scaled_apps)),
            ("FEATURE_BLOAT", list(&self.bloat)),
            ("RESOLUTION", self.resolution.clone()),
            ("PEAK_FPS", self.peak_fps.to_string()),
        ];
        let lines = lines.into_iter().map(|(key, value)| format!("{key}={value}\n"));
        "# AndroidTweaker — generated feature switches. Rewritten on every change.\n".to_string()
            + &lines.collect::<String>()
    }
}

pub fn join(names: impl IntoIterator<Item = impl AsRef<str>>) -> String {
    names.into_iter().map(|name| name.as_ref().to_string()).collect::<Vec<_>>().join(" ")
}

/// Drops changes that the current access could not carry out, so that a stale screen can't save
/// them.
pub fn allowed(current: Tuning, requested: Tuning, shell: bool, root: bool) -> Tuning {
    match (shell, root) {
        (false, _) => current,
        (true, true) => requested.clean(),
        (true, false) => Tuning {
            charging: current.charging,
            throttle_off: current.throttle_off,
            gpu_lock: current.gpu_lock,
            disable_logs: current.disable_logs,
            ..requested.clean()
        },
    }
}

/// The groups of the engine in its own order, as in `engine/src/profile.rs`.
const GROUPS: [&str; 15] = [
    "cpu", "gpu", "kernel", "sched", "stune", "io", "vm", "fs", "ksm", "thermal", "doze", "network",
    "display", "renice", "system",
];

/// What the user changed about one profile. A missing limit keeps what the profile ships.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Limits {
    groups: BTreeSet<String>,
    cpu_ceiling: Option<i32>,
    gpu_ceiling: Option<i32>,
    swappiness: Option<i32>,
    read_ahead_kb: Option<i32>,
    governor: Option<String>,
}

/// The slowest and fastest speed that a profile allows, in percent.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct Speeds {
    cpu: Option<(i32, i32)>,
    gpu: Option<(i32, i32)>,
}

impl Limits {
    pub fn clean(self) -> Limits {
        let name = |name: &String| {
            !name.is_empty()
                && name.bytes().all(|byte| byte.is_ascii_alphanumeric() || byte == b'_' || byte == b'-')
        };
        Limits {
            groups: self.groups.into_iter().filter(|group| GROUPS.contains(&group.as_str())).collect(),
            cpu_ceiling: self.cpu_ceiling.map(|percent| within(percent, CEILING)),
            gpu_ceiling: self.gpu_ceiling.map(|percent| within(percent, CEILING)),
            swappiness: self.swappiness.map(|value| within(value, 0..=200)),
            read_ahead_kb: self.read_ahead_kb.map(|value| within(value, 32..=4096)),
            governor: self.governor.filter(name),
        }
    }

    /// `KEY=value` lines for the engine. A ceiling is a percentage of what the phone offers, so it
    /// doesn't depend on the profile. `refresh_hz` is the rate of an app rule; without one the
    /// engine undoes an earlier one.
    pub fn conf(&self, refresh_hz: i32) -> String {
        let groups = join(GROUPS.iter().filter(|group| self.groups.contains(**group)));
        let number = |value: Option<i32>| value.map(|value| value.to_string());
        let lines = [
            ("TWEAK_GROUPS", Some(format!("\"{groups}\""))),
            ("CPU_CEILING_PCT", number(self.cpu_ceiling)),
            ("GPU_CEILING_PCT", number(self.gpu_ceiling)),
            ("VM_SWAPPINESS", number(self.swappiness)),
            ("IO_READ_AHEAD", number(self.read_ahead_kb)),
            ("CPU_GOVERNOR", self.governor.clone()),
            ("APP_FPS", number(Some(refresh_hz).filter(|hz| *hz != 0))),
        ];
        let lines = lines.into_iter().filter_map(|(key, value)| Some(format!("{key}={}\n", value?)));
        "# AndroidTweaker — generated per-profile overrides. Rewritten on every apply.\n".to_string()
            + &lines.collect::<String>()
    }

    /// What the engine will set, as `cpu()` and `gpu()` in `engine/src/profile.rs` do.
    pub fn speeds(&self, profile: Profile) -> Speeds {
        let fastest = if profile == Profile::Battery { 70 } else { 100 };
        let (cpu, gpu) = match profile {
            Profile::Battery | Profile::Balanced => (0, 0),
            Profile::Performance => (30, 40),
            Profile::Gaming => (100, 100),
        };
        let range = |group: &str, slowest: i32, limit: Option<i32>| {
            let top = limit.unwrap_or(fastest);
            self.groups.contains(group).then(|| (slowest.min(top), top))
        };
        Speeds { cpu: range("cpu", cpu, self.cpu_ceiling), gpu: range("gpu", gpu, self.gpu_ceiling) }
    }
}
