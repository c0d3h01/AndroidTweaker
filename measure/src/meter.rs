//! Turns the battery values any app may read into comparable ones.
//!
//! It learns the unit and sign of the phone's current, then measures drain in two ways:
//! from the average current, which takes seconds, and from the charge counter, which takes
//! minutes but misses nothing between two readings. No result is better than the phone's
//! own fuel gauge.

use std::collections::VecDeque;

const HOUR_MS: f64 = 3_600_000.0;
const CURRENT_WINDOW_MS: i64 = 60_000;
const COUNTER_WINDOW_MS: i64 = 6 * 3_600_000;

/// With the screen on, a longer gap means that nobody was reading.
const WATCHED_GAP_MS: i64 = 5 * 60_000;
const SEGMENT_MS: i64 = 10 * 60_000;

/// A few readings, so that the spike of opening the app doesn't decide alone.
const MIN_SAMPLES: usize = 3;
const MIN_SPAN_MS: i64 = 1_400;
const MIN_COUNTED_MS: i64 = 60_000;

/// One third off is no measurement.
const MAX_COUNT_ERROR: f64 = 0.34;

/// The counter moves back a little when the gauge corrects itself; more means charging.
const JITTER_UAH: i64 = 20_000;

/// From here on, one percent of rounding is at most 2.5% of the capacity.
const HEALTH_LEVEL: i32 = 40;

/// So many readings in a row overrule the sign learned before.
const SURE_AFTER: u32 = 4;

/// As microamps this is under 20 mA, as milliamps over 20 A: only the first can happen.
const SURELY_MICROAMPS: i64 = 20_000;

/// As milliamps, more than a phone draws or charges with.
const MOST_MILLIAMPS: i64 = 10_000;

/// Anything above this is a driver error.
const MOST_MICROAMPS: i64 = 100_000_000;

/// Raw battery values exactly as Android or the kernel gave them; `None` is "not supported".
#[derive(Clone, Debug, Default)]
pub struct Raw {
    /// A clock that also counts sleep.
    pub elapsed_ms: i64,
    pub level: Option<i32>,
    pub charging: bool,
    pub plugged: bool,
    pub screen_on: bool,
    pub current_now: Option<i64>,
    pub current_sysfs: Vec<i64>,
    pub current_average: Option<i64>,
    pub counter: Option<i64>,
    pub design_mah: Option<i32>,
    pub full_mah: Option<i32>,
}

/// Drain in percent per hour, measured for `ms`. `error` is its largest counting error, as a share of it.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Counted {
    pub per_hour: f32,
    pub error: f32,
    pub ms: i64,
}

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Metered {
    pub current_ma: Option<i32>,
    pub counter_uah: Option<i64>,
    /// Average over the last minute; positive charges the battery.
    pub average_ma: Option<i32>,
    /// Drain right now from the average, with the screen on and off the charger.
    pub now_per_hour: Option<f32>,
    pub screen_on: Option<Counted>,
    pub screen_off: Option<Counted>,
    /// What the battery holds when full, from the charge that is in it now.
    pub capacity_mah: Option<i32>,
    /// Whether that is exact enough to judge the battery's health.
    pub capacity_for_health: bool,
}

/// Android documents battery current in microamps, but some phones report milliamps.
/// One source keeps its unit, so this learns it from readings that only fit one of them:
/// a phone that is certainly busy never moves less than 10 mA.
#[derive(Default)]
struct Scale {
    micro: bool,
    milli: bool,
    /// Goes up when earlier values turn out to have had the wrong unit.
    corrections: u32,
}

impl Scale {
    /// `busy` is true while the current can't really be close to zero.
    fn read(&mut self, raw: Option<i64>, busy: bool) -> Option<f64> {
        let raw = raw.filter(|raw| (-MOST_MICROAMPS..=MOST_MICROAMPS).contains(raw))?;
        let size = raw.abs();
        if size >= SURELY_MICROAMPS {
            if self.milli {
                self.corrections += 1;
            }
            self.micro = true;
            self.milli = false;
        } else if !self.micro && !self.milli && busy && (1..MOST_MILLIAMPS).contains(&size) {
            self.milli = true;
        }
        Some(if self.milli { raw as f64 } else { raw as f64 / 1000.0 })
    }
}

struct Tick {
    at: i64,
    counter: Option<i64>,
    unplugged: bool,
    screen_on: bool,
}

struct Segment {
    screen_on: bool,
    start: i64,
    end: i64,
    used_uah: i64,
}

/// Averages never mix readings from two of these.
#[derive(Clone, Copy, PartialEq)]
struct State {
    plugged: bool,
    charging: bool,
    screen_on: bool,
}

#[derive(Default)]
pub struct Meter {
    now_scale: Scale,
    sysfs_scale: Scale,
    average_scale: Scale,

    /// Whether this phone reports a draining battery as negative, as it should.
    drain_is_negative: Option<bool>,
    against: u32,

    currents: VecDeque<(i64, f64)>,
    state: Option<State>,
    corrections: u32,

    segments: VecDeque<Segment>,
    last: Option<Tick>,
    step_uah: Option<i64>,

    measured_mah: Option<i32>,
    measured_at_level: i32,
}

impl Meter {
    pub fn add(&mut self, raw: &Raw) -> Metered {
        let unplugged = !raw.plugged;
        let current = self.current(raw);
        let counter = raw.counter.and_then(|counter| counter_uah(counter, raw.level));
        let state = State { plugged: raw.plugged, charging: raw.charging, screen_on: raw.screen_on };
        self.remember(current, raw.elapsed_ms, state);
        self.learn_capacity(counter, raw);
        self.count(Tick { at: raw.elapsed_ms, counter, unplugged, screen_on: raw.screen_on });

        let trusted = self.measured_mah.filter(|_| self.measured_at_level >= HEALTH_LEVEL);
        let capacity =
            trusted.or(raw.full_mah).or(self.measured_mah).or(raw.design_mah).filter(|mah| *mah > 0);
        let average = self.average();
        let now_per_hour = match (average, capacity) {
            (Some(average), Some(capacity)) if unplugged && raw.screen_on && self.steady() => {
                Some((-average / f64::from(capacity) * 100.0) as f32).filter(|rate| *rate > 0.0)
            }
            _ => None,
        };
        Metered {
            current_ma: current.map(round),
            counter_uah: counter,
            average_ma: average.map(round),
            now_per_hour,
            screen_on: capacity.and_then(|mah| self.counted(true, mah)),
            screen_off: capacity.and_then(|mah| self.counted(false, mah)),
            capacity_mah: self.measured_mah,
            // Some phones only multiply the level with the design capacity. That says nothing about wear.
            capacity_for_health: self.measured_at_level >= HEALTH_LEVEL
                && matches!((self.step_uah, self.measured_mah), (Some(step), Some(mah)) if step < i64::from(mah) * 5),
        }
    }

    fn current(&mut self, raw: &Raw) -> Option<f64> {
        let busy = (!raw.plugged && raw.screen_on) || (raw.charging && raw.level.unwrap_or(100) < 90);
        // Every source learns from every reading, also when an earlier one is used.
        let now = self.now_scale.read(raw.current_now, busy);
        let mut candidates: Vec<f64> = now.into_iter().collect();
        candidates
            .extend(raw.current_sysfs.iter().filter_map(|value| self.sysfs_scale.read(Some(*value), busy)));
        candidates.extend(self.average_scale.read(raw.current_average, busy));
        // Many phones answer zero for what they don't measure.
        let Some(ma) = candidates.iter().copied().find(|ma| *ma != 0.0) else {
            return candidates.first().copied().filter(|_| raw.plugged && !raw.charging);
        };
        if !raw.plugged {
            let negative = ma < 0.0;
            if self.drain_is_negative.is_some_and(|known| known != negative) {
                self.against += 1;
                if self.against < SURE_AFTER {
                    // Just after unplugging, the gauge still shows the charger's current.
                    return None;
                }
            }
            self.drain_is_negative = Some(negative);
            self.against = 0;
            return Some(-ma.abs());
        }
        Some(match self.drain_is_negative {
            // A weak charger can really lose against a busy phone.
            Some(true) => ma,
            _ if raw.charging => ma.abs(),
            Some(false) => -ma,
            None => ma,
        })
    }

    fn remember(&mut self, current: Option<f64>, at: i64, now: State) {
        let fixed =
            self.now_scale.corrections + self.sysfs_scale.corrections + self.average_scale.corrections;
        if self.state != Some(now) || fixed != self.corrections {
            self.currents.clear();
        }
        self.state = Some(now);
        self.corrections = fixed;
        self.currents.extend(current.map(|ma| (at, ma)));
        while self.currents.front().is_some_and(|(first, _)| at - first > CURRENT_WINDOW_MS) {
            self.currents.pop_front();
        }
    }

    fn average(&self) -> Option<f64> {
        if self.currents.is_empty() {
            return None;
        }
        // Not `sum()`: it starts at -0.0, which would show in the sign of an average of zero.
        let total = self.currents.iter().fold(0.0, |total, (_, ma)| total + ma);
        Some(total / self.currents.len() as f64)
    }

    fn steady(&self) -> bool {
        match (self.currents.front(), self.currents.back()) {
            (Some(first), Some(last)) => {
                self.currents.len() >= MIN_SAMPLES && last.0 - first.0 >= MIN_SPAN_MS
            }
            _ => false,
        }
    }

    /// The level is a whole percent, so the higher it is, the less its rounding matters.
    fn learn_capacity(&mut self, counter: Option<i64>, raw: &Raw) {
        let (Some(counter), Some(level)) = (counter, raw.level) else { return };
        // Near full, phones keep showing 100% while the charge already falls.
        let trust = if level > 95 { 20 } else { level };
        if !(20..=100).contains(&level) || trust < self.measured_at_level {
            return;
        }
        let full = round(counter as f64 / 10.0 / f64::from(level));
        let plausible = match raw.design_mah.or(raw.full_mah) {
            Some(expected) => (0.4..=1.3).contains(&(full as f32 / expected as f32)),
            None => (1_000..=20_000).contains(&full),
        };
        if plausible {
            self.measured_mah = Some(full);
            self.measured_at_level = trust;
        }
    }

    fn count(&mut self, tick: Tick) {
        while self.segments.front().is_some_and(|first| tick.at - first.end > COUNTER_WINDOW_MS) {
            self.segments.pop_front();
        }
        let (at, counter, unplugged) = (tick.at, tick.counter, tick.unplugged);
        let Some(from) = self.last.replace(tick) else { return };
        let (Some(before), Some(after)) = (from.counter, counter) else { return };
        if !from.unplugged || !unplugged {
            return;
        }
        let gap = at - from.at;
        let used = before - after;
        if gap <= 0 || (from.screen_on && gap > WATCHED_GAP_MS) {
            return;
        }
        // Charged in between, or the gauge jumped: more than 10 A for that long.
        if used < -JITTER_UAH || used as f64 > 200_000.0 + gap as f64 / HOUR_MS * 10_000_000.0 {
            return;
        }
        if used != 0 {
            self.step_uah = Some(self.step_uah.unwrap_or(i64::MAX).min(used.abs()));
        }
        match self.segments.back_mut() {
            Some(open)
                if open.screen_on == from.screen_on
                    && open.end == from.at
                    && open.end - open.start < SEGMENT_MS =>
            {
                open.end = at;
                open.used_uah += used;
            }
            _ => self.segments.push_back(Segment {
                screen_on: from.screen_on,
                start: from.at,
                end: at,
                used_uah: used,
            }),
        }
    }

    fn counted(&self, screen_on: bool, capacity_mah: i32) -> Option<Counted> {
        let (mut ms, mut used, mut stretches, mut end) = (0, 0, 0, i64::MIN);
        for segment in self.segments.iter().filter(|segment| segment.screen_on == screen_on) {
            ms += segment.end - segment.start;
            used += segment.used_uah;
            if segment.start != end {
                stretches += 1;
            }
            end = segment.end;
        }
        let step = self.step_uah?;
        if ms < MIN_COUNTED_MS || used <= 0 {
            return None;
        }
        // Each stretch can start and end between two steps of the counter.
        let error = step as f64 * f64::from(stretches).sqrt() / used as f64;
        if error > MAX_COUNT_ERROR {
            return None;
        }
        let per_hour = used as f64 / 10.0 / f64::from(capacity_mah) / (ms as f64 / HOUR_MS);
        Some(Counted { per_hour: per_hour as f32, error: error as f32, ms })
    }
}

/// Documented as µAh; some phones report mAh. `None` when it can't be the charge of a battery.
fn counter_uah(raw: i64, level: Option<i32>) -> Option<i64> {
    match raw {
        ..=0 => None,
        // As µAh this would be an empty battery.
        1..20_000 if level.unwrap_or(0) >= 2 => Some(raw * 1_000),
        30_000_001.. => None,
        _ => Some(raw),
    }
}

/// Halves go up, also below zero, as everywhere else in the app.
fn round(value: f64) -> i32 {
    let floor = value.floor();
    (if value - floor >= 0.5 { floor + 1.0 } else { floor }) as i32
}

/// `BatteryMeterTest` in `:domain` covers the measuring itself, through Java.
#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn halves_round_up_like_in_kotlin() {
        let rounded = [2.5, -2.5, -2.6, 0.499_999_999_999_999_94, 1e12].map(round);
        assert_eq!(rounded, [3, -2, -3, 0, i32::MAX]);
    }

    #[test]
    fn drain_is_exact_on_a_steady_load() {
        let mut meter = Meter::default();
        let mut last = Metered::default();
        for second in 0..=600 {
            last = meter.add(&Raw {
                elapsed_ms: second * 1_000,
                screen_on: true,
                current_now: Some(-600_000),
                counter: Some(2_250_000 - second * 600_000 / 3_600),
                full_mah: Some(4_500),
                ..Raw::default()
            });
        }
        assert_eq!(last.current_ma, Some(-600));
        let counted = last.screen_on.unwrap();
        // 600 mA out of 4500 mAh.
        assert!((counted.per_hour - 13.333).abs() < 0.01, "{counted:?}");
        assert_eq!(counted.ms, 600_000);
    }
}
