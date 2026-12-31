//! What the battery monitor decides at each reading: charge sessions, alarms, reports, and when
//! to look again. The app keeps the state and passes it back in.

use serde::{Deserialize, Serialize};

use crate::battery::{self, Charge, Plugged, Reading, Session, Status};

const MINUTE: i64 = 60_000;
const HOUR: i64 = 60 * MINUTE;

const CHARGE_CONTROL_MS: i64 = 20_000;
const ALARM_COOLDOWN_MS: i64 = 30 * MINUTE;
/// Shorter than this, it was a loose cable.
const SHORTEST_SESSION_MS: i64 = 45_000;

/// The clocks at one reading. `elapsed` goes on in sleep.
#[derive(Clone, Copy, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Clock {
    elapsed_ms: i64,
    deep_sleep_ms: i64,
    now_ms: i64,
}

/// The charge or discharge that is going on.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Tracker {
    charge: Option<Open>,
    discharge: Option<Open>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Tracked {
    state: Tracker,
    completed: Vec<Session>,
    started_charge: bool,
}

impl Tracker {
    pub fn add(mut self, reading: &Reading, clock: Clock) -> Tracked {
        let mut completed = Vec::new();
        let mut started_charge = false;
        if let Some(level) = reading.level {
            let charging = reading.charging();
            if charging || (reading.is_plugged() && reading.status == Status::Full) {
                match &mut self.charge {
                    Some(open) => open.update(reading, charging, clock),
                    None => {
                        self.charge = Some(Open::new(reading, true, clock));
                        started_charge = true;
                    }
                }
                completed.extend(end(&mut self.discharge, reading, level, clock));
            } else if reading.is_plugged() {
                completed.extend(end(&mut self.discharge, reading, level, clock));
                if let Some(open) = &mut self.charge {
                    open.update(reading, false, clock);
                }
            } else {
                completed.extend(end(&mut self.charge, reading, level, clock));
                match &mut self.discharge {
                    Some(open) => open.update(reading, false, clock),
                    None => self.discharge = Some(Open::new(reading, false, clock)),
                }
            }
        }
        Tracked { state: self, completed, started_charge }
    }

    /// The session that is still going on, as it would be saved if it ended with `reading`.
    pub fn current(&self, reading: &Reading) -> Option<Session> {
        self.charge.as_ref().or(self.discharge.as_ref())?.finish(reading.level?, reading.at)
    }
}

fn end(open: &mut Option<Open>, reading: &Reading, level: i32, clock: Clock) -> Option<Session> {
    let mut open = open.take()?;
    open.update(reading, false, clock);
    open.finish(level, clock.now_ms)
}

#[derive(Clone, Debug, Serialize, Deserialize)]
struct Open {
    charging: bool,
    charger: Plugged,
    start: i64,
    start_level: i32,
    start_counter: Option<i64>,
    last_counter: Option<i64>,
    last_tick: i64,
    last_deep: i64,
    last_current: Option<i32>,
    last_screen_on: bool,
    added_mah: f32,
    peak_power_w: f32,
    peak_temp_c: Option<f32>,
    screen_on_ms: i64,
    screen_off_ms: i64,
    deep_sleep_ms: i64,
}

impl Open {
    fn new(first: &Reading, charging: bool, clock: Clock) -> Open {
        Open {
            charging,
            charger: first.plugged,
            start: first.at,
            start_level: first.level.unwrap_or(0),
            start_counter: first.charge_counter_uah,
            last_counter: first.charge_counter_uah,
            last_tick: clock.elapsed_ms,
            last_deep: clock.deep_sleep_ms,
            last_current: first.current_ma,
            last_screen_on: first.screen_on,
            added_mah: 0.0,
            peak_power_w: first.power().unwrap_or(0.0),
            peak_temp_c: first.temp_c,
            screen_on_ms: 0,
            screen_off_ms: 0,
            deep_sleep_ms: 0,
        }
    }

    fn update(&mut self, next: &Reading, charging_now: bool, clock: Clock) {
        let time = (clock.elapsed_ms - self.last_tick).max(0);
        self.last_tick = clock.elapsed_ms;
        self.deep_sleep_ms += (clock.deep_sleep_ms - self.last_deep).max(0);
        self.last_deep = clock.deep_sleep_ms;
        if self.last_screen_on {
            self.screen_on_ms += time;
        } else {
            self.screen_off_ms += time;
        }
        self.last_screen_on = next.screen_on;
        if self.charging && charging_now {
            // After a long gap the current says little about the time in between.
            let ma = next.current_ma.or(self.last_current).unwrap_or(0).max(0);
            self.added_mah += (i64::from(ma) * time.min(2 * MINUTE)) as f32 / HOUR as f32;
        }
        self.last_counter = next.charge_counter_uah;
        self.last_current = next.current_ma;
        self.peak_power_w = self.peak_power_w.max(next.power().unwrap_or(0.0));
        self.peak_temp_c =
            next.temp_c.map(|temp| self.peak_temp_c.map_or(temp, |peak| peak.max(temp))).or(self.peak_temp_c);
    }

    fn finish(&self, end_level: i32, end: i64) -> Option<Session> {
        if end - self.start < SHORTEST_SESSION_MS {
            return None;
        }
        let gained = (end_level - self.start_level).max(0);
        let counted =
            self.start_counter.zip(self.last_counter).map(|(start, last)| (last - start) as f32 / 1000.0);
        let added = counted.filter(|mah| *mah > 0.0).unwrap_or(self.added_mah);
        let capacity = (self.charging && gained >= 15 && added > 0.0)
            .then(|| (added / gained as f32 * 100.0).round() as i32)
            .filter(|mah| (500..=20_000).contains(mah));
        let charge = Charge {
            start_level: self.start_level,
            end_level,
            peak_temp_c: self.peak_temp_c,
            peak_power_w: Some(self.peak_power_w),
        };
        Some(Session {
            start: self.start,
            end,
            charging: self.charging,
            start_level: self.start_level,
            end_level,
            added_mah: added.round().max(0.0) as i32,
            peak_power_w: self.peak_power_w,
            peak_temp_c: self.peak_temp_c,
            charger: self.charger,
            quality: if self.charging { battery::quality(&charge) } else { 0 },
            capacity_mah: capacity,
            screen_on_ms: self.screen_on_ms,
            screen_off_ms: self.screen_off_ms,
            deep_sleep_ms: self.deep_sleep_ms,
        })
    }
}

/// The settings of the monitor that matter in here.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Settings {
    notify_full: bool,
    notify_low: bool,
    low_level: i32,
    notify_level: bool,
    level_alarm: i32,
    notify_high_temp: bool,
    high_temp_c: i32,
    notify_low_temp: bool,
    low_temp_c: i32,
    overnight_report: bool,
    weekly_summary: bool,
}

/// Which alarms went off, so that each one comes only once.
#[derive(Clone, Debug, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Alarms {
    full: bool,
    low: bool,
    level: Option<i32>,
    hot_at: i64,
    cold_at: i64,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(tag = "type", rename_all = "camelCase", rename_all_fields = "camelCase")]
pub enum Alert {
    Full { level: i32 },
    Low { level: i32 },
    Level { threshold: i32, level: i32, rising: bool },
    HighTemp { temp_c: f32, threshold: i32 },
    LowTemp { temp_c: f32, threshold: i32 },
}

#[derive(Debug, Serialize)]
pub struct Alerted {
    state: Alarms,
    alerts: Vec<Alert>,
}

impl Alarms {
    pub fn charge_started(self) -> Alarms {
        Alarms { full: false, ..self }
    }

    pub fn level_changed(mut self, level: Option<i32>, before: Option<i32>) -> Alarms {
        let Some(level) = level.filter(|level| before != Some(*level)) else { return self };
        self.low &= level <= before.unwrap_or(level);
        self.full &= level >= 100;
        self.level = self.level.filter(|told| (level - told).abs() < 3);
        self
    }

    pub fn check(mut self, reading: &Reading, before: Option<i32>, settings: &Settings, now: i64) -> Alerted {
        let mut alerts = Vec::new();
        let Some(level) = reading.level else { return Alerted { state: self, alerts } };
        let plugged = reading.is_plugged();
        if settings.notify_full && !self.full && (reading.status == Status::Full || (level >= 100 && plugged))
        {
            self.full = true;
            alerts.push(Alert::Full { level });
        }
        if settings.notify_low && !self.low && !plugged && level <= settings.low_level {
            self.low = true;
            alerts.push(Alert::Low { level });
        }
        if let Some(before) = before.filter(|_| settings.notify_level && self.level.is_none()) {
            let threshold = settings.level_alarm;
            let up = plugged && before < threshold && level >= threshold;
            let down = !plugged && before > threshold && level <= threshold;
            if up || down {
                self.level = Some(level);
                alerts.push(Alert::Level { threshold, level, rising: up });
            }
        }
        if let Some(temp_c) = reading.temp_c {
            let (hot, cold) = (settings.high_temp_c, settings.low_temp_c);
            if settings.notify_high_temp && temp_c >= hot as f32 && cooled_down(&mut self.hot_at, now) {
                alerts.push(Alert::HighTemp { temp_c, threshold: hot });
            }
            if settings.notify_low_temp && temp_c <= cold as f32 && cooled_down(&mut self.cold_at, now) {
                alerts.push(Alert::LowTemp { temp_c, threshold: cold });
            }
        }
        Alerted { state: self, alerts }
    }
}

fn cooled_down(last: &mut i64, now: i64) -> bool {
    let over = now - *last >= ALARM_COOLDOWN_MS;
    if over {
        *last = now;
    }
    over
}

#[derive(Clone, Copy, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Cadence {
    refresh_seconds: i32,
    screen_on: bool,
    plugged: bool,
    charging: bool,
    charge_control: bool,
    needs_idle_sample: bool,
}

/// How long the monitor may sleep before the next reading, or nothing to wait for the next
/// broadcast. Screen-off without alarms costs nothing.
pub fn refresh_delay(at: Cadence) -> Option<i64> {
    let active = i64::from(at.refresh_seconds.clamp(15, 60)) * 1000;
    if at.plugged && at.charge_control {
        Some(if at.screen_on { active.min(CHARGE_CONTROL_MS) } else { CHARGE_CONTROL_MS })
    } else if at.screen_on {
        Some(active)
    } else if at.charging {
        Some(30_000)
    } else {
        at.needs_idle_sample.then_some(5 * MINUTE)
    }
}

/// Software charge holds.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", default)]
pub struct Charging {
    pub charge_limit: i32,
    pub charge_bypass: bool,
    pub temp_fuse: i32,
}

/// Whether charging may have to stop now. Clearly below every limit, the engine needn't look.
pub fn may_hold(rules: Charging, level: Option<i32>, temp_c: Option<f32>) -> bool {
    rules.charge_bypass
        || (rules.charge_limit > 0 && level.is_none_or(|level| level >= rules.charge_limit - 1))
        || (rules.temp_fuse > 0 && temp_c.is_none_or(|temp| temp >= (rules.temp_fuse - 1) as f32))
}

/// The local date and hour, and the periods that already had their report.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Today {
    /// Days since 1970.
    day: i64,
    hour: i32,
    overnight_day: Option<i64>,
    weekly_week: Option<String>,
}

/// The reports to send now, by the period that they are for.
#[derive(Clone, Debug, Default, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Due {
    overnight_day: Option<i64>,
    weekly_week: Option<String>,
}

pub fn reports_due(settings: &Settings, today: &Today) -> Due {
    let morning = settings.overnight_report && (6..=10).contains(&today.hour);
    // 1970 began on a Thursday.
    let monday = (today.day + 3).rem_euclid(7) == 0;
    let week = (settings.weekly_summary && monday && today.hour >= 8).then(|| iso_week_of_monday(today.day));
    Due {
        overnight_day: morning.then_some(today.day).filter(|day| today.overnight_day != Some(*day)),
        weekly_week: week.filter(|week| today.weekly_week.as_ref() != Some(week)),
    }
}

/// A week belongs to the year that its Thursday is in, such as `2026-53`.
fn iso_week_of_monday(monday: i64) -> String {
    let thursday = monday + 3;
    let mut year = 1970 + thursday / 366;
    while new_year(year + 1) <= thursday {
        year += 1;
    }
    format!("{year}-{}", (thursday - new_year(year)) / 7 + 1)
}

/// Days from 1970 to the first day of `year`.
fn new_year(year: i64) -> i64 {
    let past = year - 1;
    past * 365 + past / 4 - past / 100 + past / 400 - 719_162
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn weeks_are_named_as_the_calendar_does() {
        assert_eq!(new_year(1970), 0);
        assert_eq!(new_year(2024), 19_723);
        // Mondays: 2024-01-01, 2024-12-30, 2026-12-28 and 2027-01-04.
        for (day, week) in [(19_723, "2024-1"), (20_087, "2025-1"), (20_815, "2026-53"), (20_822, "2027-1")] {
            assert_eq!(iso_week_of_monday(day), week);
        }
    }

    #[test]
    fn each_report_comes_once() {
        let settings = serde_json::from_str::<Settings>(
            r#"{"notifyFull":true,"notifyLow":true,"lowLevel":15,"notifyLevel":false,"levelAlarm":80,"notifyHighTemp":true,
            "highTempC":45,"notifyLowTemp":false,"lowTempC":5,"overnightReport":true,"weeklySummary":true}"#,
        )
        .unwrap();
        let today = Today { day: 20_815, hour: 9, overnight_day: Some(20_814), weekly_week: None };
        let due = reports_due(&settings, &today);
        assert_eq!(due, Due { overnight_day: Some(20_815), weekly_week: Some("2026-53".into()) });
        let sent = Today { overnight_day: due.overnight_day, weekly_week: due.weekly_week, ..today };
        assert_eq!(reports_due(&settings, &sent), Due::default());
        // Tuesday at noon.
        assert_eq!(reports_due(&settings, &Today { day: 20_816, hour: 12, ..sent }), Due::default());
    }
}
