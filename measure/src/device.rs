//! Reads what the kernel files of many phones say about CPU, GPU, memory and heat.

use std::collections::{BTreeMap, HashMap};

use serde::{Deserialize, Serialize, Serializer};

use crate::units;

const CPU_ROOT: &str = "/sys/devices/system/cpu/";
const THERMAL_ROOT: &str = "/sys/class/thermal/";
const MOST_ZONES: usize = 8;

type Files = BTreeMap<String, String>;

/// Path and value, in the order that the files were listed.
pub struct Values(Vec<(String, String)>);

impl Serialize for Values {
    fn serialize<S: Serializer>(&self, to: S) -> Result<S::Ok, S::Error> {
        to.collect_map(self.0.iter().map(|(path, value)| (path, value)))
    }
}

/// The `<path>=<value>` lines of `nodes::read` or of a shell.
pub fn values(output: &str) -> Values {
    let lines = output.lines().filter(|line| line.starts_with('/')).filter_map(|line| line.split_once('='));
    let filled = lines.map(|(path, value)| (path.to_string(), value.trim().to_string()));
    Values(filled.filter(|(_, value)| !value.is_empty()).collect())
}

/// Splits `<root><entry>/<file>` values by entry.
fn entries<'a>(values: &'a Files, root: &str) -> BTreeMap<&'a str, HashMap<&'a str, &'a str>> {
    let mut found: BTreeMap<_, HashMap<_, _>> = BTreeMap::new();
    for (path, value) in values {
        if let Some((entry, file)) = path.strip_prefix(root).and_then(|rest| rest.split_once('/')) {
            found.entry(entry).or_default().insert(file, value.as_str());
        }
    }
    found
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Core {
    index: i32,
    online: bool,
    #[serde(rename = "curKHz")]
    current: Option<i64>,
    #[serde(rename = "minKHz")]
    min: Option<i64>,
    #[serde(rename = "maxKHz")]
    max: Option<i64>,
    governor: Option<String>,
}

pub fn cores(values: &Files) -> Vec<Core> {
    let mut cores: Vec<Core> = entries(values, CPU_ROOT)
        .into_iter()
        .filter_map(|(name, files)| {
            let index = name.strip_prefix("cpu")?.parse().ok()?;
            let khz = |names: [&str; 2]| to_khz(names.iter().find_map(|name| files.get(name)?.parse().ok())?);
            Some(Core {
                index,
                online: index == 0 || files.get("online") != Some(&"0"),
                current: khz(["cpufreq/scaling_cur_freq", "cpufreq/cpuinfo_cur_freq"]),
                min: khz(["cpufreq/cpuinfo_min_freq", "cpufreq/scaling_min_freq"]),
                max: khz(["cpufreq/cpuinfo_max_freq", "cpufreq/scaling_max_freq"]),
                governor: files.get("cpufreq/scaling_governor").map(|name| name.to_string()),
            })
        })
        .collect();
    cores.sort_by_key(|core| core.index);
    cores
}

#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Cluster {
    label: String,
    cores: Vec<Core>,
    governor: Option<String>,
    #[serde(rename = "curKHz")]
    current: Option<i64>,
    #[serde(rename = "minKHz")]
    min: Option<i64>,
    #[serde(rename = "maxKHz")]
    max: Option<i64>,
}

/// Neighbours with the same lowest and highest speed belong together.
pub fn clusters(mut cores: Vec<Core>) -> Vec<Cluster> {
    cores.sort_by_key(|core| core.index);
    let groups: Vec<&[Core]> = cores.chunk_by(|a, b| (a.min, a.max) == (b.min, b.max)).collect();
    let last = groups.len().saturating_sub(1);
    let label = |index| match (index, last) {
        (_, 0) => "CLUSTER".to_string(),
        (0, _) => "LITTLE".to_string(),
        (_, 1) => "BIG".to_string(),
        _ if index == last => "PRIME".to_string(),
        (_, 2) => "MID".to_string(),
        _ => format!("MID {index}"),
    };
    let cluster = |(index, group): (usize, &&[Core])| Cluster {
        label: label(index),
        governor: group.iter().find_map(|core| core.governor.clone()),
        current: group.iter().filter_map(|core| core.current).max(),
        min: group.iter().filter_map(|core| core.min).min(),
        max: group.iter().filter_map(|core| core.max).max(),
        cores: group.to_vec(),
    };
    groups.iter().enumerate().map(cluster).collect()
}

/// Most kernels tell kHz, but some MHz or GHz.
fn to_khz(raw: i64) -> Option<i64> {
    match raw {
        ..=0 => None,
        1..100 => Some(raw * 1_000_000),
        100..100_000 => Some(raw * 1_000),
        100_000..=10_000_000 => Some(raw),
        _ => Some(raw / 1_000),
    }
}

/// GPU clocks come in Hz, kHz, MHz or GHz.
fn to_hz(raw: i64) -> Option<i64> {
    match raw {
        ..=0 => None,
        1..100 => Some(raw * 1_000_000_000),
        100..=10_000 => Some(raw * 1_000_000),
        10_001..=10_000_000 => Some(raw * 1_000),
        _ => Some(raw),
    }
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Zone {
    name: String,
    temp_c: f32,
}

pub fn zones(values: &Files) -> Vec<Zone> {
    let zone = |files: HashMap<&str, &str>| {
        Some(Zone {
            name: files.get("type")?.to_string(),
            temp_c: units::celsius(files.get("temp")?.parse().ok()?)?,
        })
    };
    rank_zones(entries(values, THERMAL_ROOT).into_values().filter_map(zone).collect())
}

/// The most useful zones first, and only the hottest of each name.
fn rank_zones(zones: Vec<Zone>) -> Vec<Zone> {
    const ORDER: [&str; 11] =
        ["CPU 0", "CPU 1", "CPU", "SoC", "GPU", "Skin", "Battery", "Charger", "Board", "Modem", "Wi-Fi"];
    let mut hottest: BTreeMap<String, f32> = BTreeMap::new();
    for zone in zones {
        let temp = hottest.entry(zone_name(&zone.name)).or_insert(f32::NEG_INFINITY);
        *temp = temp.max(zone.temp_c);
    }
    let mut ranked: Vec<Zone> = hottest.into_iter().map(|(name, temp_c)| Zone { name, temp_c }).collect();
    ranked.sort_by_key(|zone| ORDER.iter().position(|name| *name == zone.name).unwrap_or(ORDER.len()));
    ranked.truncate(MOST_ZONES);
    ranked
}

/// Turns `cpu-0-0-usr` or `soc-thermal` into a short name.
fn zone_name(raw: &str) -> String {
    const NAMES: [(&str, &str); 16] = [
        ("cpu", "CPU"),
        ("gpu", "GPU"),
        ("battery", "Battery"),
        ("skin", "Skin"),
        ("soc", "SoC"),
        ("pmic", "PMIC"),
        ("charger", "Charger"),
        ("chg", "Charger"),
        ("usb", "Board"),
        ("xo", "Board"),
        ("modem", "Modem"),
        ("mdm", "Modem"),
        ("wifi", "Wi-Fi"),
        ("wlan", "Wi-Fi"),
        ("quiet", "Quiet"),
        ("nsp", "NSP"),
    ];
    let lower = raw.to_lowercase();
    match NAMES.iter().find(|(part, _)| lower.contains(part)) {
        Some((_, "CPU")) if lower.contains('0') => "CPU 0".to_string(),
        Some((_, "CPU")) if lower.contains('1') => "CPU 1".to_string(),
        Some((_, name)) => name.to_string(),
        None => {
            let words = raw.split(['_', '-', ' ']).filter(|word| !word.is_empty());
            words.map(capital).collect::<Vec<_>>().join(" ")
        }
    }
}

pub fn capital(word: &str) -> String {
    let mut letters = word.chars();
    letters.next().map_or(String::new(), |first| first.to_uppercase().chain(letters).collect())
}

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Gpu {
    path: String,
    model: Option<String>,
    cur_hz: Option<i64>,
    min_hz: Option<i64>,
    max_hz: Option<i64>,
    governor: Option<String>,
    busy_percent: Option<i32>,
    temp_c: Option<f32>,
}

/// The GPU whose files are in `dir`. Their names are relative to it.
pub fn gpu(dir: &str, files: &Files) -> Gpu {
    let text = |names: &[&str]| names.iter().find_map(|name| files.get(*name));
    let hz = |names: &[&str]| to_hz(names.iter().find_map(|name| files.get(*name)?.parse().ok())?);
    let place = dir.to_lowercase();
    let maker = [("kgsl", "Adreno"), ("mali", "Mali")].into_iter().find(|(part, _)| place.contains(part));
    Gpu {
        path: dir.to_string(),
        model: text(&["gpu_model", "model"]).cloned().or(maker.map(|(_, name)| name.to_string())),
        cur_hz: hz(&[
            "devfreq/cur_freq",
            "devfreq/scaling_cur_freq",
            "cur_freq",
            "scaling_cur_freq",
            "gpu_clock",
            "clk",
        ]),
        min_hz: hz(&["devfreq/min_freq", "min_freq", "scaling_min_freq"]),
        max_hz: hz(&["devfreq/max_freq", "max_freq", "scaling_max_freq"]),
        governor: text(&["devfreq/governor", "gpu_governor", "governor"]).cloned(),
        busy_percent: ["gpu_busy_percentage", "utilization", "load"]
            .iter()
            .find_map(|name| percent(files.get(*name)?))
            .or_else(|| busy_pair(files.get("gpubusy")?)),
        temp_c: files.get("temp").and_then(|raw| units::celsius(raw.parse().ok()?)),
    }
}

fn percent(text: &str) -> Option<i32> {
    let text = text.trim();
    let value: f64 = text.strip_suffix('%').unwrap_or(text).trim().parse().ok()?;
    (0.0..=100.0).contains(&value).then(|| value.round_ties_even() as i32)
}

/// `gpubusy` holds the busy time and the whole time.
fn busy_pair(text: &str) -> Option<i32> {
    let mut parts = text.split_whitespace().map(str::parse::<i64>);
    let (busy, total) = (parts.next()?.ok()?, parts.next()?.ok()?);
    let percent = busy.checked_mul(100)?.checked_div(total).filter(|_| total > 0)?;
    (0..=100).contains(&percent).then_some(percent as i32)
}

/// The name of the GPU in what Android's graphics driver says about itself.
pub fn gpu_name(gles: &str) -> Option<String> {
    let text = gles.trim();
    if text.to_lowercase().contains("swiftshader") {
        return Some("SwiftShader (software)".to_string());
    }
    // Vendor, renderer and version. A comma in brackets doesn't separate them.
    let mut depth = 0_usize;
    let mut fields = text.split(|letter| {
        match letter {
            '(' => depth += 1,
            ')' => depth = depth.saturating_sub(1),
            _ => {}
        }
        letter == ',' && depth == 0
    });
    let renderer = fields.nth(1).unwrap_or(text).trim();
    if renderer.to_lowercase().starts_with("android emulator") {
        // "Android Emulator OpenGL ES Translator (Apple M5)" names the computer's GPU, but a
        // wrapper such as ANGLE names nothing.
        let inner = renderer
            .split_once('(')
            .map_or("", |(_, rest)| rest.rsplit_once(')').map_or(rest, |(name, _)| name));
        let wrapper =
            ["", "angle", "llvmpipe", "mesa", "softpipe"].contains(&inner.trim().to_lowercase().as_str());
        let known = !wrapper && !inner.contains('(');
        return Some(if known {
            format!("{} (emulator)", inner.trim())
        } else {
            "Android Emulator".to_string()
        });
    }
    let cleaned = renderer.replace("(TM)", " ").split_whitespace().collect::<Vec<_>>().join(" ");
    let model = cleaned.split('(').next().unwrap_or("").trim();
    let name = if model.is_empty() { text.split(',').next().unwrap_or("").trim() } else { model };
    let name: String = name.chars().take(34).collect();
    (!name.is_empty()).then_some(name)
}

/// What the clusters offer, from one line each. `userspace` stays at one speed without a program
/// that sets it.
pub fn governors(lines: &[String]) -> Vec<String> {
    let mut names: Vec<String> = Vec::new();
    for name in lines.iter().flat_map(|line| line.split_whitespace()) {
        if name != "userspace" && !names.iter().any(|known| known == name) {
            names.push(name.to_string());
        }
    }
    names
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Memory {
    total_bytes: i64,
    available_bytes: i64,
    swap_total_bytes: Option<i64>,
    swap_free_bytes: Option<i64>,
}

/// Reads `/proc/meminfo`, which counts in kB.
pub fn memory(text: &str) -> Option<Memory> {
    let bytes = |name: &str| {
        let value = text.lines().find_map(|line| line.trim_start().strip_prefix(name)?.strip_prefix(':'))?;
        value.split_whitespace().next()?.parse::<i64>().ok()?.checked_mul(1024)
    };
    Some(Memory {
        total_bytes: bytes("MemTotal")?,
        available_bytes: bytes("MemAvailable").or_else(|| bytes("MemFree"))?,
        swap_total_bytes: bytes("SwapTotal"),
        swap_free_bytes: bytes("SwapFree"),
    })
}

/// CPU time since the start of the phone.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct Ticks {
    busy: i64,
    idle: i64,
}

impl Ticks {
    pub fn usage_since(self, before: Ticks) -> Option<f32> {
        let (work, rest) = (self.busy - before.busy, self.idle - before.idle);
        (work >= 0 && rest >= 0 && work + rest > 0).then(|| 100.0 * work as f32 / (work + rest) as f32)
    }
}

/// The `cpu` line of `/proc/stat`. Linux counts guest time in user time already, so only the
/// first eight numbers matter.
pub fn ticks(line: &str) -> Option<Ticks> {
    let mut fields = line.split_whitespace();
    if fields.next() != Some("cpu") {
        return None;
    }
    let counts: Vec<i64> =
        fields.take(8).map(|count| count.parse().ok().filter(|count| *count >= 0)).collect::<Option<_>>()?;
    let idle = counts.get(3)? + counts.get(4).unwrap_or(&0);
    Some(Ticks { busy: counts.iter().sum::<i64>() - idle, idle })
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Warmth {
    Cool,
    Warm,
    Hot,
}

/// How the phone feels. The battery is close to the hand; a busy CPU is always hotter than that.
pub fn warmth(battery: Option<f32>, cpu: Option<f32>) -> Option<Warmth> {
    battery.or(cpu)?;
    let reaches =
        |hand, chip| battery.is_some_and(|temp| temp >= hand) || cpu.is_some_and(|temp| temp >= chip);
    Some(if reaches(42.0, 80.0) {
        Warmth::Hot
    } else if reaches(38.0, 60.0) {
        Warmth::Warm
    } else {
        Warmth::Cool
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn speeds_come_in_every_unit() {
        assert_eq!(
            [2, 1_800, 1_800_000, 1_800_000_000].map(to_khz),
            [2_000_000, 1_800_000, 1_800_000, 1_800_000].map(Some)
        );
        assert_eq!(
            [1, 850, 850_000, 850_000_000].map(to_hz),
            [1_000_000_000, 850_000_000, 850_000_000, 850_000_000].map(Some)
        );
        assert_eq!((to_khz(0), to_hz(-1)), (None, None));
    }

    #[test]
    fn percentages_keep_to_what_is_possible() {
        assert_eq!(["42.8 %", "101%", "-5%", "20 50"].map(percent), [Some(43), None, None, None]);
        assert_eq!(["25 100", "0 0", "5"].map(busy_pair), [Some(25), None, None]);
    }

    #[test]
    fn zones_have_short_names() {
        let names =
            ["cpu-0-0-usr", "soc-thermal", "gpu-thermal", "skin-therm", "battery", "back_cam"].map(zone_name);
        assert_eq!(names, ["CPU 0", "SoC", "GPU", "Skin", "Battery", "Back Cam"]);
    }

    #[test]
    fn four_clusters_are_numbered_in_the_middle() {
        let core = |index, max| Core {
            index,
            online: true,
            current: None,
            min: None,
            max: Some(max),
            governor: None,
        };
        let labels: Vec<String> = clusters((0..4).map(|n| core(n, i64::from(n))).collect())
            .into_iter()
            .map(|cluster| cluster.label)
            .collect();
        assert_eq!(labels, ["LITTLE", "MID 1", "MID 2", "PRIME"]);
        assert!(clusters(Vec::new()).is_empty());
    }
}
