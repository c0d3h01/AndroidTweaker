//! Automatic: picks a profile from what the phone is doing. The one that the user applied by
//! hand stays the base and comes back when no rule matches.
//!
//! The order is strict, the levels have a band so that they can't flicker around a limit, and a
//! change has to hold for a moment, so that a glance at another app doesn't cost two switches.
//! Heat never waits.

use std::collections::{BTreeMap, BTreeSet};

use serde::{Deserialize, Serialize};

use crate::detect::Found;
use crate::settings::{clean_package, within, zero_or, Profile, CEILING, FPS};

/// Minimum time between switches that can wait.
const DWELL_MS: i64 = 30_000;
/// How long a target must hold before it is applied.
const SETTLE_MS: i64 = 10_000;
const APP_SETTLE_MS: i64 = 4_000;
/// The phone must cool this far below the limit before the heat rule lets go.
const THERMAL_RELEASE_C: i32 = 3;
/// The level must rise this far above the limit before the low battery rule lets go.
const LOW_RELEASE: i32 = 5;
const DAY_MINUTES: i32 = 24 * 60;
/// Nobody plans further ahead than this: after the chosen time, a new day begins.
const AHEAD_MINUTES: i32 = 18 * 60;
/// Phones turn off before they are quite empty.
const EMPTY: f32 = 2.0;

/// A profile with what an app rule adds to it. Zero and nothing add nothing.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Tune {
    pub profile: Profile,
    pub refresh_hz: i32,
    pub cpu_ceiling: Option<i32>,
}

impl From<Profile> for Tune {
    fn from(profile: Profile) -> Tune {
        Tune { profile, refresh_hz: 0, cpu_ceiling: None }
    }
}

/// What one app gets while it is on screen.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Rule {
    profile_code: i32,
    refresh_hz: i32,
    cpu_ceiling: Option<i32>,
}

impl Rule {
    const EMPTY: Rule = Rule { profile_code: -1, refresh_hz: 0, cpu_ceiling: None };

    fn of(profile: Profile) -> Rule {
        Rule { profile_code: profile.code(), ..Rule::EMPTY }
    }

    fn clean(self) -> Rule {
        Rule {
            profile_code: known(self.profile_code),
            refresh_hz: zero_or(self.refresh_hz, FPS),
            cpu_ceiling: self.cpu_ceiling.map(|percent| within(percent, CEILING)),
        }
    }
}

fn known(code: i32) -> i32 {
    Profile::from_code(code).map_or(-1, Profile::code)
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Settings {
    enabled: bool,
    /// Modes for apps without a rule, from what [`crate::detect`] found out.
    detect: bool,
    apps: BTreeMap<String, Rule>,
    performance_apps: BTreeSet<String>,
    battery_apps: BTreeSet<String>,
    low_battery: i32,
    thermal_limit: i32,
    night: bool,
    night_start: i32,
    night_end: i32,
    charging_profile: i32,
    /// The battery should last until this minute of the day, or -1.
    lasts_until: i32,
}

impl Settings {
    /// Keeps to what is allowed, and turns the two lists of versions up to 3.6 into rules.
    pub fn clean(self) -> Settings {
        // Battery wins over Performance as the safer choice, and a rule wins over both lists.
        let old =
            |names: BTreeSet<String>, profile| names.into_iter().map(move |name| (name, Rule::of(profile)));
        let all: BTreeMap<String, Rule> = old(self.performance_apps, Profile::Performance)
            .chain(old(self.battery_apps, Profile::Battery))
            .chain(self.apps)
            .collect();
        Settings {
            apps: all
                .into_iter()
                .map(|(name, rule)| (name, rule.clean()))
                .filter(|(_, rule)| *rule != Rule::EMPTY)
                .filter_map(|(name, rule)| Some((clean_package(&name)?, rule)))
                .collect(),
            performance_apps: BTreeSet::new(),
            battery_apps: BTreeSet::new(),
            low_battery: zero_or(self.low_battery, 5..=50),
            thermal_limit: zero_or(self.thermal_limit, 36..=50),
            night_start: self.night_start.rem_euclid(DAY_MINUTES),
            night_end: self.night_end.rem_euclid(DAY_MINUTES),
            charging_profile: known(self.charging_profile),
            lasts_until: if (0..DAY_MINUTES).contains(&self.lasts_until) { self.lasts_until } else { -1 },
            ..self
        }
    }

    pub fn in_night(&self, minute: i32) -> bool {
        let (start, end) = (self.night_start, self.night_end);
        self.night
            && if start <= end { (start..end).contains(&minute) } else { minute >= start || minute < end }
    }

    /// Hours until the time that the battery should reach, or nothing once that has passed.
    fn hours_to_last(&self, minute: i32) -> Option<f32> {
        let left = (self.lasts_until - minute).rem_euclid(DAY_MINUTES);
        (self.lasts_until >= 0 && (1..=AHEAD_MINUTES).contains(&left)).then(|| left as f32 / 60.0)
    }
}

/// Why a profile was chosen.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum Reason {
    Thermal,
    LowBattery,
    App,
    Night,
    Charging,
    WontLast,
    Detected,
    Base,
}

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Inputs {
    level: i32,
    charging: bool,
    temp_c: Option<f32>,
    /// Nothing when unknown or while the screen is off.
    foreground: Option<String>,
    /// What was found out about that app.
    detected: Option<Found>,
    minute_of_day: i32,
    now: i64,
    /// Drain in percent per hour over a usual day, if it is known.
    pace: Option<f32>,
}

/// What is remembered between observations.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct State {
    /// What is on the device, as far as Automatic knows, and since when.
    tune: Option<Tune>,
    reason: Reason,
    since: i64,
    thermal_hold: bool,
    low_hold: bool,
    /// Found out that the battery won't last. This saves until the charger or the chosen time.
    last_hold: bool,
    /// A change that has to prove that it is not a blip.
    pending: Option<Tune>,
    pending_since: i64,
    /// The last apply didn't finish, so `tune` may be only partly on the device.
    unfinished: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Decision {
    /// Apply this now, or leave the device alone.
    apply: Option<Tune>,
    target: Tune,
    reason: Reason,
    state: State,
    /// When to look again even if nothing else changes.
    recheck_in_ms: Option<i64>,
}

pub fn decide(settings: Settings, base: Profile, at: &Inputs, state: State) -> Decision {
    let s = settings.clean();
    let below = if state.thermal_hold { THERMAL_RELEASE_C } else { 0 };
    let thermal_hold = s.thermal_limit > 0
        && at.temp_c.is_some_and(|temp| {
            temp >= s.thermal_limit as f32 || (below > 0 && temp > (s.thermal_limit - below) as f32)
        });
    let low_hold = s.low_battery > 0
        && !at.charging
        && (at.level <= s.low_battery || (state.low_hold && at.level < s.low_battery + LOW_RELEASE));
    let last_hold = !at.charging
        && s.hours_to_last(at.minute_of_day).is_some_and(|hours| {
            state.last_hold || at.pace.is_some_and(|pace| at.level as f32 - EMPTY < pace * hours)
        });
    let rule = at.foreground.as_ref().and_then(|name| s.apps.get(name));
    let (target, reason) = if thermal_hold {
        (Profile::Battery.into(), Reason::Thermal)
    } else if low_hold {
        (Profile::Battery.into(), Reason::LowBattery)
    } else if let Some(rule) = rule {
        let profile = Profile::from_code(rule.profile_code).unwrap_or(base);
        (Tune { profile, refresh_hz: rule.refresh_hz, cpu_ceiling: rule.cpu_ceiling }, Reason::App)
    } else if s.in_night(at.minute_of_day) {
        (Profile::Battery.into(), Reason::Night)
    } else if let Some(profile) = Profile::from_code(s.charging_profile).filter(|_| at.charging) {
        (profile.into(), Reason::Charging)
    } else if last_hold {
        (Profile::Battery.into(), Reason::WontLast)
    } else if let Some(profile) = at.detected.filter(|_| s.detect).and_then(|found| found.profile()) {
        // Last, because everything above is what the user asked for.
        (profile.into(), Reason::Detected)
    } else {
        (base.into(), Reason::Base)
    };
    let current = state.tune.unwrap_or(base.into());
    let held = State { thermal_hold, low_hold, last_hold, ..state };
    let wait = |state, recheck_in_ms| Decision { apply: None, target, reason, state, recheck_in_ms };

    if target == current && !state.unfinished {
        return wait(State { tune: Some(current), reason, pending: None, ..held }, None);
    }
    let pending_since = if state.pending == Some(target) { state.pending_since } else { at.now };
    let ready_at = match reason {
        Reason::Thermal => at.now,
        Reason::App => pending_since + APP_SETTLE_MS,
        _ => (pending_since + SETTLE_MS).max(state.since + DWELL_MS),
    };
    if at.now < ready_at {
        let state = State { tune: Some(current), pending: Some(target), pending_since, ..held };
        return wait(state, Some(ready_at - at.now));
    }
    let state = State {
        tune: Some(target),
        unfinished: false,
        reason,
        since: at.now,
        pending: None,
        pending_since: 0,
        ..held
    };
    Decision { apply: Some(target), target, reason, state, recheck_in_ms: None }
}
