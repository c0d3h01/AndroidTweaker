//! The battery history as files: the compact JSON of version 2 and of backups, and CSV.
//! A damaged entry is skipped, never fatal.

use serde::{Deserialize, Serialize};
use serde_json::{json, Map, Value};

use crate::battery::{Plugged, Session};
use crate::settings::within;

/// The settings of the battery monitor.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Settings {
    monitor_enabled: bool,
    refresh_seconds: i32,
    icon_style: i32,
    notify_full: bool,
    notify_low: bool,
    low_level: i32,
    notify_level: bool,
    level_alarm: i32,
    notify_high_temp: bool,
    high_temp_c: i32,
    notify_low_temp: bool,
    low_temp_c: i32,
    charging_summary: bool,
    overnight_report: bool,
    weekly_summary: bool,
    anomaly_alert: bool,
}

impl Settings {
    /// The icon with percent and temperature.
    const ICON: i32 = 2;

    /// The same as the defaults of `BatterySettings` in Kotlin.
    const DEFAULT: Settings = Settings {
        monitor_enabled: false,
        refresh_seconds: 5,
        icon_style: Settings::ICON,
        notify_full: true,
        notify_low: true,
        low_level: 15,
        notify_level: false,
        level_alarm: 80,
        notify_high_temp: true,
        high_temp_c: 45,
        notify_low_temp: false,
        low_temp_c: 5,
        charging_summary: true,
        overnight_report: true,
        weekly_summary: true,
        anomaly_alert: false,
    };

    pub fn clean(self) -> Settings {
        Settings {
            refresh_seconds: within(self.refresh_seconds, 2..=60),
            icon_style: if (0..=3).contains(&self.icon_style) { self.icon_style } else { Settings::ICON },
            low_level: within(self.low_level, 2..=50),
            level_alarm: within(self.level_alarm, 5..=100),
            high_temp_c: within(self.high_temp_c, 35..=70),
            low_temp_c: within(self.low_temp_c, -20..=20),
            ..self
        }
    }
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Sample {
    at: i64,
    level: i32,
    temp_c: Option<f32>,
    current_ma: Option<i32>,
    voltage_mv: Option<i32>,
    charging: bool,
    screen_on: bool,
}

/// Reads values of one entry, also those that are text by mistake.
struct Entry<'a>(&'a Map<String, Value>);

impl Entry<'_> {
    fn real(&self, key: &str) -> Option<f64> {
        match self.0.get(key)? {
            Value::Number(number) => number.as_f64(),
            Value::String(text) => text.parse().ok(),
            _ => None,
        }
    }

    fn long(&self, key: &str) -> Option<i64> {
        self.0.get(key)?.as_i64().or_else(|| self.real(key).map(|value| value as i64))
    }

    fn int(&self, key: &str) -> Option<i32> {
        self.long(key).map(|value| value.clamp(i32::MIN.into(), i32::MAX.into()) as i32)
    }

    fn flag(&self, key: &str) -> Option<bool> {
        match self.0.get(key)? {
            Value::Bool(on) => Some(*on),
            Value::String(text) => text.parse().ok(),
            _ => None,
        }
    }
}

pub fn settings(text: &str) -> Settings {
    let d = Settings::DEFAULT;
    let Ok(Value::Object(stored)) = serde_json::from_str(text) else { return d };
    let entry = Entry(&stored);
    let int = |key, default| entry.int(key).unwrap_or(default);
    let flag = |key, default| entry.flag(key).unwrap_or(default);
    Settings {
        monitor_enabled: flag("monitorEnabled", d.monitor_enabled),
        refresh_seconds: int("refreshSeconds", d.refresh_seconds),
        icon_style: int("iconStyle", d.icon_style),
        notify_full: flag("notifyFull", d.notify_full),
        notify_low: flag("notifyLow", d.notify_low),
        low_level: int("lowLevel", d.low_level),
        notify_level: flag("notifyLevel", d.notify_level),
        level_alarm: int("levelAlarm", d.level_alarm),
        notify_high_temp: flag("notifyHighTemp", d.notify_high_temp),
        high_temp_c: int("highTempC", d.high_temp_c),
        notify_low_temp: flag("notifyLowTemp", d.notify_low_temp),
        low_temp_c: int("lowTempC", d.low_temp_c),
        charging_summary: flag("chargingSummary", d.charging_summary),
        overnight_report: flag("overnightReport", d.overnight_report),
        weekly_summary: flag("weeklySummary", d.weekly_summary),
        anomaly_alert: flag("anomalyAlert", d.anomaly_alert),
    }
    .clean()
}

pub fn samples(text: &str) -> Vec<Sample> {
    entries(text, |entry| {
        Some(Sample {
            at: entry.long("t")?,
            level: entry.int("l").unwrap_or(0),
            temp_c: entry.real("c").map(|temp| temp as f32),
            current_ma: entry.int("i"),
            voltage_mv: entry.int("v"),
            charging: entry.flag("g").unwrap_or(false),
            screen_on: entry.flag("s").unwrap_or(false),
        })
    })
}

pub fn sessions(text: &str) -> Vec<Session> {
    entries(text, |entry| {
        let long = |key| entry.long(key).unwrap_or(0);
        let int = |key| entry.int(key).unwrap_or(0);
        Some(Session {
            start: entry.long("a")?,
            end: long("b"),
            charging: entry.flag("c").unwrap_or(false),
            start_level: int("d"),
            end_level: int("e"),
            added_mah: int("f"),
            peak_power_w: entry.real("g").unwrap_or(0.0) as f32,
            peak_temp_c: entry.real("h").map(|temp| temp as f32),
            charger: entry
                .0
                .get("i")
                .and_then(|name| Plugged::deserialize(name).ok())
                .unwrap_or(Plugged::None),
            quality: int("j"),
            capacity_mah: entry.int("k"),
            screen_on_ms: long("l"),
            screen_off_ms: long("m"),
            deep_sleep_ms: long("n"),
        })
    })
}

fn entries<T>(text: &str, read: impl Fn(Entry) -> Option<T>) -> Vec<T> {
    let Ok(Value::Array(stored)) = serde_json::from_str(text) else { return Vec::new() };
    stored.iter().filter_map(|entry| read(Entry(entry.as_object()?))).collect()
}

/// Backup format version 1.
pub fn backup(settings: &Settings, samples: &[Sample], sessions: &[Session], created: i64) -> String {
    let sample = |p: &Sample| {
        without_nulls(json!({
            "t": p.at, "l": p.level, "c": p.temp_c, "i": p.current_ma, "v": p.voltage_mv, "g": p.charging, "s": p.screen_on,
        }))
    };
    let session = |s: &Session| {
        without_nulls(json!({
            "a": s.start, "b": s.end, "c": s.charging, "d": s.start_level, "e": s.end_level, "f": s.added_mah,
            "g": s.peak_power_w, "h": s.peak_temp_c, "i": s.charger, "j": s.quality, "k": s.capacity_mah,
            "l": s.screen_on_ms, "m": s.screen_off_ms, "n": s.deep_sleep_ms,
        }))
    };
    json!({
        "version": 1,
        "created": created,
        "settings": settings,
        "samples": samples.iter().map(sample).collect::<Vec<_>>(),
        "sessions": sessions.iter().map(session).collect::<Vec<_>>(),
    })
    .to_string()
}

fn without_nulls(mut entry: Value) -> Value {
    if let Value::Object(fields) = &mut entry {
        fields.retain(|_, value| !value.is_null());
    }
    entry
}

/// The header of the samples keeps the layout of version 2, which doesn't name the first column.
pub fn csv(sessions: &[Session], samples: &[Sample]) -> String {
    let mut lines = vec![
        "kind,start,end,charging,start_level,end_level,added_mah,peak_power_w,peak_temp_c,quality,screen_on_ms,screen_off_ms,deep_sleep_ms"
            .to_string(),
    ];
    let temp = |temp: Option<f32>| temp.map_or(String::new(), |temp| format!("{temp:.1}"));
    let int = |value: Option<i32>| value.map_or(String::new(), |value| value.to_string());
    lines.extend(sessions.iter().map(|s| {
        format!(
            "session,{},{},{},{},{},{},{:.2},{},{},{},{},{}",
            s.start,
            s.end,
            s.charging,
            s.start_level,
            s.end_level,
            s.added_mah,
            s.peak_power_w,
            temp(s.peak_temp_c),
            s.quality,
            s.screen_on_ms,
            s.screen_off_ms,
            s.deep_sleep_ms
        )
    }));
    lines.push(String::new());
    lines.push("time,level,temp_c,current_ma,voltage_mv,charging,screen_on".to_string());
    lines.extend(samples.iter().map(|p| {
        let (temp, current, voltage) = (temp(p.temp_c), int(p.current_ma), int(p.voltage_mv));
        format!("sample,{},{},{temp},{current},{voltage},{},{}", p.at, p.level, p.charging, p.screen_on)
    }));
    lines.join("\n") + "\n"
}
