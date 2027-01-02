//! What the battery history says: drain, time left, health, and how the time was spent.

use std::collections::{BTreeMap, BTreeSet};

use serde::{Deserialize, Serialize};

use crate::units;

const HOUR: i64 = 3_600_000;

/// How far back the drain rates look.
const DRAIN_WINDOW_MS: i64 = 6 * HOUR;
/// How far back `overnight` looks.
const OVERNIGHT_WINDOW_MS: i64 = 9 * HOUR;
/// With the screen on, samples are at most a minute apart: a longer gap wasn't watched.
const SCREEN_ON_GAP_MS: i64 = 5 * 60_000;
/// The level is a whole percent, so a smaller drop can be off by more than a fifth.
const SETTLED_DROP: i32 = 5;
/// Counted for this long, the charge counter beats the level history.
const LONG_COUNT_MS: i64 = 10 * 60_000;
const SHORT_COUNT_MS: i64 = 3 * 60_000;
const SETTLED_ERROR: f32 = 0.05;

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Sample {
    pub at: i64,
    pub level: i32,
    pub charging: bool,
    pub screen_on: bool,
}

#[derive(Clone, Copy, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Counted {
    per_hour: f32,
    error: f32,
    ms: i64,
}

/// What the meter worked out from the readings so far.
#[derive(Clone, Copy, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Live {
    average_ma: Option<i32>,
    now_per_hour: Option<f32>,
    screen_on: Option<Counted>,
    screen_off: Option<Counted>,
    capacity_mah: Option<i32>,
}

/// Drain in percent per hour, or nothing while it isn't known. A rough one is a first estimate.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Rates {
    pub screen_on: Option<f32>,
    pub screen_off: Option<f32>,
    pub screen_on_rough: bool,
    pub screen_off_rough: bool,
}

#[derive(Clone, Copy)]
struct Drain {
    per_hour: f32,
    rough: bool,
}

impl Rates {
    fn new(on: Option<Drain>, off: Option<Drain>) -> Rates {
        Rates {
            screen_on: on.map(|drain| drain.per_hour),
            screen_off: off.map(|drain| drain.per_hour),
            screen_on_rough: on.is_some_and(|drain| drain.rough),
            screen_off_rough: off.is_some_and(|drain| drain.rough),
        }
    }

    /// Takes the best of this level history and what the meter measured.
    pub fn refined_by(self, live: Option<&Live>) -> Rates {
        let Some(live) = live else { return self };
        let on = self.screen_on.map(|per_hour| Drain { per_hour, rough: self.screen_on_rough });
        let off = self.screen_off.map(|per_hour| Drain { per_hour, rough: self.screen_off_rough });
        Rates::new(best(on, live.screen_on, live.now_per_hour), best(off, live.screen_off, None))
    }
}

fn best(history: Option<Drain>, counted: Option<Counted>, now: Option<f32>) -> Option<Drain> {
    let exact = counted.filter(|count| count.error <= SETTLED_ERROR && count.ms >= SHORT_COUNT_MS);
    let long = exact.filter(|count| count.ms >= LONG_COUNT_MS);
    let sure = |count: Counted| Drain { per_hour: count.per_hour, rough: false };
    long.map(sure)
        .or(history.filter(|drain| !drain.rough))
        .or(exact.map(sure))
        .or(now.map(|per_hour| Drain { per_hour, rough: true }))
        .or(counted.map(|count| Drain { per_hour: count.per_hour, rough: true }))
        .or(history)
}

pub fn rates(samples: &[Sample], now: i64) -> Rates {
    Rates::new(level_drain(samples, true, now), level_drain(samples, false, now))
}

/// Drain over the last six hours in one screen state. Each sample accounts for the time up to
/// the next one, so time in the other screen state or on the charger never counts.
fn level_drain(samples: &[Sample], screen_on: bool, now: i64) -> Option<Drain> {
    let (mut time, mut drop) = (0, 0);
    let mut previous: Option<&Sample> = None;
    for sample in samples {
        if !(0..=100).contains(&sample.level) || now - sample.at > DRAIN_WINDOW_MS {
            continue;
        }
        let Some(from) = previous.replace(sample) else { continue };
        if from.charging || from.screen_on != screen_on {
            continue;
        }
        let gap = sample.at - from.at;
        // A higher level means it was charged in between.
        if sample.level > from.level || (screen_on && gap > SCREEN_ON_GAP_MS) {
            continue;
        }
        time += gap;
        drop += from.level - sample.level;
    }
    let hours = time as f32 / HOUR as f32;
    // Without a drop, all that is known is that it's slow.
    if hours < 0.15 || drop == 0 {
        return None;
    }
    Some(Drain { per_hour: (drop as f32 / hours).min(60.0), rough: drop < SETTLED_DROP })
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Plugged {
    None,
    Ac,
    Usb,
    Wireless,
    Dock,
}

#[derive(Clone, Copy, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Status {
    Charging,
    Discharging,
    Full,
    Idle,
    Unknown,
}

/// One battery reading. The app sends more than is needed here.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Reading {
    pub at: i64,
    pub level: Option<i32>,
    pub status: Status,
    pub plugged: Plugged,
    pub current_ma: Option<i32>,
    pub voltage_mv: Option<i32>,
    pub temp_c: Option<f32>,
    pub charge_counter_uah: Option<i64>,
    pub screen_on: bool,
    design_mah: Option<i32>,
    full_mah: Option<i32>,
    live: Option<Live>,
    system_to_full_ms: Option<i64>,
}

impl Reading {
    pub fn is_plugged(&self) -> bool {
        self.plugged != Plugged::None
    }

    pub fn charging(&self) -> bool {
        self.status == Status::Charging
    }

    pub fn power(&self) -> Option<f32> {
        units::power(self.current_ma, self.voltage_mv)
    }

    fn capacity(&self) -> Option<i32> {
        let known = |mah: &i32| *mah > 0;
        self.full_mah
            .filter(known)
            .or(self.live.and_then(|live| live.capacity_mah))
            .or(self.design_mah.filter(known))
    }

    fn current(&self) -> Option<i32> {
        self.live.and_then(|live| live.average_ma).or(self.current_ma)
    }
}

/// Time left on battery, from measured drain or live current.
pub fn remaining(rates: Rates, reading: &Reading) -> Option<i64> {
    let level = reading.level.filter(|_| !reading.is_plugged())?;
    let rates = rates.refined_by(reading.live.as_ref());
    let rate = if reading.screen_on { rates.screen_on } else { rates.screen_off };
    if let Some(rate) = rate.filter(|rate| *rate > 0.2) {
        return Some((level as f32 / rate * HOUR as f32) as i64);
    }
    lasts(reading.capacity()?, level, reading.current()?.saturating_abs())
}

/// Drain in percent per hour over a usual day: the time with the screen on and off as in the
/// last discharges. Nothing while either rate is unknown.
pub fn pace(rates: Rates, sessions: &[Session]) -> Option<f32> {
    let spent = screen_stats(sessions);
    let (on, off) = (spent.screen_on_ms as f32, spent.screen_off_ms as f32);
    if on + off < 3.0 * HOUR as f32 {
        return None;
    }
    Some((rates.screen_on? * on + rates.screen_off? * off) / (on + off))
}

pub fn to_full(reading: &Reading) -> Option<i64> {
    let level = reading.level.filter(|level| reading.is_plugged() && *level < 100)?;
    // Android knows how this phone slows down near full.
    if let Some(known) = reading.system_to_full_ms.filter(|ms| *ms > 0) {
        return Some(known);
    }
    // Below zero the charger can't keep up, so the battery never gets full.
    lasts(reading.capacity()?, 100 - level, reading.current()?)
}

/// How long `current` takes for some percent of the battery.
fn lasts(capacity: i32, percent: i32, current: i32) -> Option<i64> {
    let charge = capacity as f32 * percent as f32 / 100.0;
    (current >= 20).then(|| (charge / current as f32 * HOUR as f32) as i64)
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Overnight {
    from_level: i32,
    to_level: i32,
    duration_ms: i64,
}

/// The longest stretch off the charger, so a top-up in the night doesn't hide the drain.
pub fn overnight(samples: &[Sample], now: i64) -> Option<Overnight> {
    let mut stretches: Vec<Vec<&Sample>> = vec![Vec::new()];
    for sample in samples.iter().filter(|sample| sample.at >= now - OVERNIGHT_WINDOW_MS) {
        let last = stretches.last().and_then(|stretch| stretch.last());
        if sample.charging || last.is_some_and(|last| sample.level > last.level) {
            stretches.push(Vec::new());
        }
        if !sample.charging {
            stretches.last_mut()?.push(sample);
        }
    }
    let length = |stretch: &[&Sample]| stretch[stretch.len() - 1].at - stretch[0].at;
    // The first of equally long ones.
    let longest =
        stretches.iter().filter(|stretch| stretch.len() >= 3).rev().max_by_key(|stretch| length(stretch))?;
    let (first, last, duration) = (longest[0], longest[longest.len() - 1], length(longest));
    (duration >= 2 * HOUR && first.level > last.level).then_some(Overnight {
        from_level: first.level,
        to_level: last.level,
        duration_ms: duration,
    })
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Session {
    pub start: i64,
    pub end: i64,
    pub charging: bool,
    pub start_level: i32,
    pub end_level: i32,
    pub added_mah: i32,
    pub peak_power_w: f32,
    pub peak_temp_c: Option<f32>,
    pub charger: Plugged,
    pub quality: i32,
    pub capacity_mah: Option<i32>,
    pub screen_on_ms: i64,
    pub screen_off_ms: i64,
    pub deep_sleep_ms: i64,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Confidence {
    Learning,
    Approximate,
    Estimated,
    Verified,
}

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HealthInput {
    sessions: Vec<Session>,
    design_mah: Option<i32>,
    phone_full_mah: Option<i32>,
    cycles: Option<i32>,
    counter_full_mah: Option<i32>,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Health {
    capacity_mah: Option<i32>,
    design_mah: Option<i32>,
    percent: Option<i32>,
    confidence: Confidence,
    sessions_used: usize,
    cycles: Option<i32>,
}

/// Confidence and capacity from charge sessions; the capacity that the phone tells wins when it
/// is plausible. What the charge in the battery says now is a first answer without waiting.
pub fn health(input: &HealthInput) -> Health {
    let design = input.design_mah;
    let answer = |capacity: Option<i32>, confidence, sessions_used| Health {
        capacity_mah: capacity,
        design_mah: design,
        percent: capacity.zip(design).map(|(capacity, design)| {
            ((capacity as f32 * 100.0 / design as f32).round() as i32).clamp(0, 130)
        }),
        confidence,
        sessions_used,
        cycles: input.cycles,
    };
    let plausible =
        |mah: i32| design.is_none_or(|design| (0.4..=1.3).contains(&(mah as f32 / design as f32)));
    let usable: Vec<&Session> = input
        .sessions
        .iter()
        .filter(|session| {
            session.charging
                && session.end_level - session.start_level >= 15
                && session.added_mah > 0
                && session.end - session.start >= 5 * 60_000
        })
        .collect();
    if let Some(told) = input.phone_full_mah.filter(|full| plausible(*full)) {
        let confidence = if usable.len() >= 2 { Confidence::Verified } else { Confidence::Estimated };
        return answer(Some(told), confidence, usable.len());
    }
    let mut measured: Vec<i32> = match design {
        Some(_) => {
            usable.iter().filter_map(|session| session.capacity_mah).filter(|mah| plausible(*mah)).collect()
        }
        None => Vec::new(),
    };
    if let Some(counted) = input.counter_full_mah.filter(|_| measured.len() < 2) {
        return answer(Some(counted), Confidence::Approximate, measured.len());
    }
    if measured.is_empty() {
        return answer(None, Confidence::Learning, if design.is_none() { usable.len() } else { 0 });
    }
    measured.sort_unstable();
    let median = measured[measured.len() / 2];
    let spread = (measured[measured.len() - 1] - measured[0]) as f32 / median as f32;
    let confidence = match measured.len() {
        ..=1 => Confidence::Learning,
        2..=3 => Confidence::Approximate,
        _ if spread <= 0.04 => Confidence::Verified,
        _ => Confidence::Estimated,
    };
    answer(Some(median), confidence, measured.len())
}

#[derive(Clone, Copy, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Charge {
    pub start_level: i32,
    pub end_level: i32,
    pub peak_temp_c: Option<f32>,
    pub peak_power_w: Option<f32>,
}

/// What share of a charge was easy on the battery. A high end level, heat and extreme power
/// each take points away.
pub fn quality(charge: &Charge) -> i32 {
    let mut score = 100.0;
    score -= (charge.end_level - 80).max(0) as f32 * 1.5;
    score -= (charge.peak_temp_c.unwrap_or(35.0) - 35.0).max(0.0) * 3.0;
    score -= (charge.peak_power_w.unwrap_or(0.0) - 25.0).max(0.0) * 0.4;
    if charge.end_level - charge.start_level < 20 {
        score += 4.0;
    }
    (score.round() as i32).clamp(0, 100)
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ScreenStats {
    screen_on_ms: i64,
    screen_off_ms: i64,
    awake_ms: i64,
    deep_sleep_ms: i64,
}

pub fn screen_stats(sessions: &[Session]) -> ScreenStats {
    let sum = |of: fn(&Session) -> i64| sessions.iter().filter(|session| !session.charging).map(of).sum();
    ScreenStats {
        screen_on_ms: sum(|session| session.screen_on_ms),
        screen_off_ms: sum(|session| session.screen_off_ms),
        awake_ms: sum(|session| (session.screen_off_ms - session.deep_sleep_ms).max(0)),
        deep_sleep_ms: sum(|session| session.deep_sleep_ms),
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Summary {
    charge_count: usize,
    added_mah: i32,
    average_quality: Option<i32>,
    screen_on_ms: i64,
    deep_sleep_ms: i64,
    drain_percent: i32,
}

pub fn summary(sessions: &[Session], since: i64) -> Summary {
    let (charges, drains): (Vec<&Session>, Vec<&Session>) =
        sessions.iter().filter(|session| session.end >= since).partition(|session| session.charging);
    let quality: i64 = charges.iter().map(|session| i64::from(session.quality)).sum();
    Summary {
        charge_count: charges.len(),
        added_mah: charges.iter().map(|session| session.added_mah).sum(),
        average_quality: (!charges.is_empty()).then(|| (quality as f64 / charges.len() as f64) as i32),
        screen_on_ms: drains.iter().map(|session| session.screen_on_ms).sum(),
        deep_sleep_ms: drains.iter().map(|session| session.deep_sleep_ms).sum(),
        drain_percent: drains.iter().map(|session| (session.start_level - session.end_level).max(0)).sum(),
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum Change {
    Shown,
    Hidden,
    ScreenOff,
}

/// One change of what is on screen. `activity` tells the screens of one app apart.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Event {
    at: i64,
    #[serde(rename = "type")]
    change: Change,
    package_name: String,
    activity: Option<String>,
}

/// How long each app was on screen between `since` and `now`. The events are in order and may
/// start before `since`, so that an app already open then counts from there.
pub fn screen_time(events: &[Event], since: i64, now: i64) -> BTreeMap<&str, i64> {
    let mut total = BTreeMap::new();
    // Since when an app is on screen, and with which of its activities.
    let mut open: BTreeMap<&str, (i64, BTreeSet<Option<&str>>)> = BTreeMap::new();
    let mut close = |name, from: i64, at: i64| {
        let time = at.min(now) - from.max(since);
        if time > 0 {
            *total.entry(name).or_insert(0) += time;
        }
    };
    for event in events {
        let name = event.package_name.as_str();
        match event.change {
            Change::Shown => {
                open.entry(name)
                    .or_insert_with(|| (event.at, BTreeSet::new()))
                    .1
                    .insert(event.activity.as_deref());
            }
            Change::Hidden => {
                if let Some((from, shown)) = open.get_mut(name) {
                    shown.remove(&event.activity.as_deref());
                    if shown.is_empty() {
                        close(name, *from, event.at);
                        open.remove(name);
                    }
                }
            }
            Change::ScreenOff => {
                std::mem::take(&mut open)
                    .into_iter()
                    .for_each(|(name, (from, _))| close(name, from, event.at));
            }
        }
    }
    open.into_iter().for_each(|(name, (from, _))| close(name, from, now));
    total
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum Speed {
    NotCharging,
    Slow,
    Standard,
    Fast,
    SuperFast,
}

pub fn charge_speed(current_ma: Option<i32>, power_w: Option<f32>, plugged: Plugged) -> Speed {
    let (ma, watts) = (current_ma.unwrap_or(0), power_w.unwrap_or(0.0));
    match plugged {
        Plugged::None => Speed::NotCharging,
        _ if watts >= 15.0 || ma >= 3_000 => Speed::SuperFast,
        _ if watts >= 7.0 || ma >= 1_500 => Speed::Fast,
        _ if watts >= 2.0 || ma >= 500 => Speed::Standard,
        _ => Speed::Slow,
    }
}
