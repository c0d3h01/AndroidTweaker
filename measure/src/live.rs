//! What the overlay and the widgets show: the engine's `watch` lines as values with a unit,
//! how full they are and whether they are high.

use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

/// One moment of the phone. A value that this phone or its access doesn't give is missing.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Sample {
    pub fps: Option<f32>,
    pub cpu: Option<f32>,
    #[serde(rename = "cpuKHz")]
    pub cpu_khz: Option<i64>,
    pub cpu_temp: Option<f32>,
    pub gpu: Option<f32>,
    pub gpu_hz: Option<i64>,
    /// The highest speed that the GPU has.
    pub gpu_top_hz: Option<i64>,
    pub gpu_temp: Option<f32>,
    pub ram_total_kb: Option<i64>,
    pub ram_free_kb: Option<i64>,
    pub power_w: Option<f32>,
    pub battery_temp: Option<f32>,
    pub battery: Option<i32>,
    /// Bytes per second in both directions.
    pub network: Option<i64>,
    /// The highest speed that the CPU has.
    #[serde(rename = "cpuTopKHz")]
    pub cpu_top_khz: Option<i64>,
}

/// A line of the engine's `watch`, or nothing for anything else that it says.
pub fn parse(line: &str) -> Option<Sample> {
    let mut sample = Sample::default();
    let mut known = false;
    for (name, value) in line.split(' ').filter_map(|part| part.split_once('=')) {
        known |= match name {
            "fps" => set(&mut sample.fps, value),
            "cpu" => set(&mut sample.cpu, value),
            "clock" => set(&mut sample.cpu_khz, value),
            "top" => set(&mut sample.cpu_top_khz, value),
            "heat" => set(&mut sample.cpu_temp, value),
            "gpu" => set(&mut sample.gpu, value),
            "gpuclock" => set(&mut sample.gpu_hz, value),
            "gputop" => set(&mut sample.gpu_top_hz, value),
            "gpuheat" => set(&mut sample.gpu_temp, value),
            "ram" => set(&mut sample.ram_total_kb, value),
            "free" => set(&mut sample.ram_free_kb, value),
            _ => false,
        };
    }
    known.then_some(sample)
}

fn set<T: std::str::FromStr>(place: &mut Option<T>, value: &str) -> bool {
    *place = value.parse().ok();
    true
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Level {
    Calm,
    Warm,
    Hot,
}

/// A number, its unit, and how full (0 to 1) it is where that makes sense.
#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Value {
    pub number: String,
    pub unit: &'static str,
    pub share: Option<f32>,
    pub level: Level,
}

/// Every reading that there is something to show for, by its name in the app.
/// `screen_hz` is what full speed means for FPS.
pub fn values(sample: &Sample, screen_hz: f32) -> BTreeMap<&'static str, Value> {
    let ram = sample.ram_total_kb.filter(|total| *total > 0).zip(sample.ram_free_kb);
    let clock_share = |khz: i64| {
        let top = sample.cpu_top_khz.filter(|top| *top > 0)?;
        Some(khz as f32 / top as f32)
    };
    let found = [
        ("FPS", sample.fps.map(|fps| plain(whole(fps), "", Some(fps / screen_hz.max(30.0))))),
        ("CPU", sample.cpu.map(|cpu| percent(cpu, 80.0, 95.0))),
        ("CPU_CLOCK", sample.cpu_khz.map(|khz| plain(decimal(khz as f32 / 1e6, 2), "GHz", clock_share(khz)))),
        ("CPU_TEMP", sample.cpu_temp.map(|temp| degrees(temp, 70.0, 85.0))),
        ("GPU", sample.gpu.map(|gpu| percent(gpu, 80.0, 95.0))),
        ("GPU_CLOCK", sample.gpu_hz.map(|hz| plain(whole(hz as f32 / 1e6), "MHz", None))),
        ("GPU_TEMP", sample.gpu_temp.map(|temp| degrees(temp, 70.0, 85.0))),
        ("RAM", ram.map(|(total, free)| percent(100.0 * (total - free) as f32 / total as f32, 85.0, 94.0))),
        ("POWER", sample.power_w.map(|watts| plain(decimal(watts.abs(), 1), "W", Some(watts.abs() / 10.0)))),
        ("BATTERY", sample.battery.map(battery)),
        ("BATTERY_TEMP", sample.battery_temp.map(|temp| degrees(temp, 40.0, 45.0))),
        ("NETWORK", sample.network.map(speed)),
    ];
    found.into_iter().filter_map(|(name, value)| Some((name, value?))).collect()
}

fn plain(number: String, unit: &'static str, share: Option<f32>) -> Value {
    Value { number, unit, share: share.map(|share| share.clamp(0.0, 1.0)), level: Level::Calm }
}

fn percent(value: f32, warm: f32, hot: f32) -> Value {
    Value { level: level(value, warm, hot), ..plain(whole(value), "%", Some(value / 100.0)) }
}

/// The meter starts at 20 degrees: no phone in use is colder.
fn degrees(value: f32, warm: f32, hot: f32) -> Value {
    Value {
        level: level(value, warm, hot),
        ..plain(whole(value), "°", Some((value - 20.0) / (hot + 10.0 - 20.0)))
    }
}

fn battery(percent: i32) -> Value {
    let level = match percent {
        ..=10 => Level::Hot,
        11..=20 => Level::Warm,
        _ => Level::Calm,
    };
    Value { level, ..plain(percent.to_string(), "%", Some(percent as f32 / 100.0)) }
}

fn speed(bytes: i64) -> Value {
    if bytes >= 1_000_000 {
        plain(decimal(bytes as f32 / 1e6, 1), "MB/s", None)
    } else {
        plain((bytes / 1000).to_string(), "KB/s", None)
    }
}

fn level(value: f32, warm: f32, hot: f32) -> Level {
    if value >= hot {
        Level::Hot
    } else if value >= warm {
        Level::Warm
    } else {
        Level::Calm
    }
}

fn whole(value: f32) -> String {
    decimal(value, 0)
}

/// Rounds halves up, as people do.
fn decimal(value: f32, digits: i32) -> String {
    let scale = 10f64.powi(digits);
    format!("{:.*}", digits as usize, (f64::from(value) * scale).round() / scale)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_lines_with_values_are_samples() {
        let sample = parse("cpu=50.0 clock=1800000 other=3 ram=10 free=4").unwrap();
        assert_eq!((sample.cpu, sample.cpu_khz, sample.ram_free_kb), (Some(50.0), Some(1_800_000), Some(4)));
        assert_eq!(parse("sh: dumpsys: not found"), None);
        assert_eq!(parse("a=b"), None);
        assert_eq!(parse(""), None);
    }

    #[test]
    fn values_tell_what_is_known() {
        let sample = Sample { power_w: Some(-3.25), battery: Some(18), ..Sample::default() };
        let values = values(&sample, 60.0);
        assert_eq!(values.keys().copied().collect::<Vec<_>>(), ["BATTERY", "POWER"]);
        assert_eq!((values["POWER"].number.as_str(), values["BATTERY"].level), ("3.3", Level::Warm));
    }
}
