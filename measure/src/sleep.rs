//! Finds the apps that drain the battery in the background, and says which may sleep.
//!
//! Android counts what each app uses. Two readings of that, when the screen turns off and when
//! it turns on again, tell what an app used while nobody looked at the phone. An app may use
//! more the more often it is opened, so a chat app keeps its room and a forgotten game doesn't.

use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

const MINUTE: i64 = 60_000;
const DAY: i64 = 24 * 60 * MINUTE;
/// An app that wasn't opened for this long is ready for deep sleep.
const UNUSED_DAYS: i64 = 14;
/// Percent of the battery that an app may use in a day without being opened, and more for each
/// of the last seven days with the app.
const PERCENT: f32 = 1.0;
/// The same for the time in which an app alone keeps the phone awake.
const AWAKE_MS: i64 = 30 * MINUTE;
/// A foreground service that ran this long was music, navigation or a call.
const SERVICE_MS: i64 = MINUTE;
/// Putting an app to sleep can itself count as a use of it.
const SETTLE_MS: i64 = MINUTE;

/// The counters of each app at one moment.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Counters {
    capacity: f32,
    apps: BTreeMap<String, Counter>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Counter {
    mah: f32,
    awake_ms: i64,
    service_ms: i64,
}

/// Reads what the engine's `drain` command printed.
pub fn counters(text: &str) -> Option<Counters> {
    let mut counters = Counters::default();
    for line in text.lines() {
        match line.split_whitespace().collect::<Vec<_>>()[..] {
            ["capacity", mah] => counters.capacity = mah.parse().ok()?,
            ["drain", name, mah, awake, service] => {
                let counter = Counter {
                    mah: mah.parse().ok()?,
                    awake_ms: awake.parse().ok()?,
                    service_ms: service.parse().ok()?,
                };
                counters.apps.insert(name.into(), counter);
            }
            _ => {}
        }
    }
    (counters.capacity > 0.0).then_some(counters)
}

/// What an app used in the background.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Use {
    percent: f32,
    awake_ms: i64,
    /// It worked for the user, who could see that.
    service: bool,
}

/// One time with the screen off.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Period {
    at: i64,
    apps: BTreeMap<String, Use>,
}

/// Adds what happened between two readings, and forgets what is older than a day.
pub fn measured(mut periods: Vec<Period>, before: &Counters, after: &Counters, now: i64) -> Vec<Period> {
    periods.retain(|period| (0..DAY).contains(&(now - period.at)));
    // Android starts again from zero after a full charge. Nobody knows what came before that.
    let began_again = before.apps.iter().any(|(name, old)| {
        after.apps.get(name).is_some_and(|new| new.awake_ms < old.awake_ms || new.mah < old.mah * 0.5)
    });
    if !began_again {
        let apps = after.apps.iter().filter_map(|(name, new)| {
            let old = before.apps.get(name).copied().unwrap_or_default();
            let used = Use {
                // A refined estimate can be a little lower than the one before.
                percent: (new.mah - old.mah).max(0.0) / after.capacity * 100.0,
                awake_ms: new.awake_ms - old.awake_ms,
                service: new.service_ms - old.service_ms >= SERVICE_MS,
            };
            (used.percent >= 0.01 || used.awake_ms >= 1_000).then(|| (name.clone(), used))
        });
        periods.push(Period { at: now, apps: apps.collect() });
    }
    periods
}

/// An app that sleeps.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct Sleeper {
    since: i64,
    deep: bool,
    /// It was put to sleep for the user, not by the user.
    auto: bool,
}

/// What is known about an installed app.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct App {
    name: String,
    /// The user installed it.
    own: bool,
    /// It has to stay awake.
    kept: bool,
    /// When it was last opened, or installed if that is later. Nothing when Android doesn't tell.
    used_at: Option<i64>,
    /// On how many of the last seven days it was opened.
    days: i32,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum Group {
    Ready,
    Asleep,
    Awake,
    Other,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Judged {
    group: Group,
    /// Background use in the last 24 hours.
    percent: f32,
    awake_ms: i64,
    unused_days: Option<i64>,
    /// It sleeps, but the user opened it since.
    opened: bool,
    /// It uses more than it may and should sleep.
    drains: bool,
    /// What it did in the background was for the user.
    service: bool,
}

pub fn judge(
    apps: &[App],
    asleep: &BTreeMap<String, Sleeper>,
    periods: &[Period],
    now: i64,
) -> BTreeMap<String, Judged> {
    let recent: Vec<&Period> =
        periods.iter().filter(|period| (0..DAY).contains(&(now - period.at))).collect();
    let judge = |app: &App| {
        let used: Vec<&Use> = recent.iter().filter_map(|period| period.apps.get(&app.name)).collect();
        let (served, used): (Vec<&Use>, Vec<&Use>) = used.into_iter().partition(|used| used.service);
        let percent: f32 = used.iter().map(|used| used.percent).sum();
        let awake_ms: i64 = used.iter().map(|used| used.awake_ms).sum();
        let sleeper = asleep.get(&app.name);
        let opened = sleeper.zip(app.used_at).is_some_and(|(sleeper, at)| at > sleeper.since + SETTLE_MS);
        // A user's own "sleep" holds also while they open the app now and then.
        let sleeps = sleeper.is_some_and(|sleeper| !(opened && (sleeper.deep || sleeper.auto)));
        let unused_days = app.used_at.map(|at| (now - at).max(0) / DAY);
        let unused = app.own && unused_days.is_some_and(|days| days >= UNUSED_DAYS);
        let group = if app.kept {
            Group::Awake
        } else if unused && !sleeper.is_some_and(|sleeper| sleeper.deep) {
            Group::Ready
        } else if sleeps {
            Group::Asleep
        } else {
            Group::Other
        };
        // Without usage access nobody knows how often it is opened. It then may use the most.
        let days = if app.used_at.is_some() { app.days.clamp(0, 7) } else { 7 };
        let too_much = percent >= PERCENT * (1 + days) as f32 || awake_ms >= AWAKE_MS * i64::from(1 + days);
        Judged {
            group,
            percent,
            awake_ms,
            unused_days,
            opened,
            drains: app.own && !app.kept && !sleeps && too_much,
            service: !served.is_empty(),
        }
    };
    apps.iter().map(|app| (app.name.clone(), judge(app))).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    const NOW: i64 = 100 * DAY;

    fn read(lines: &str) -> Counters {
        counters(&format!("capacity 5000\n{lines}")).unwrap()
    }

    fn app(name: &str, days: i32) -> App {
        App { name: name.into(), own: true, kept: false, used_at: Some(NOW - 3_600_000), days }
    }

    fn one(app: App, asleep: Option<Sleeper>, periods: &[Period]) -> Judged {
        let asleep = asleep.map(|sleeper| (app.name.clone(), sleeper)).into_iter().collect();
        judge(&[app], &asleep, periods, NOW).into_values().next().unwrap()
    }

    /// The app `a.b` used this much with the screen off.
    fn night(mah: f32, awake_ms: i64, service_ms: i64) -> Vec<Period> {
        let before = read("drain a.b 10 1000 0");
        let after = read(&format!("drain a.b {} {} {service_ms}", mah + 10.0, awake_ms + 1000));
        measured(Vec::new(), &before, &after, NOW - 1000)
    }

    #[test]
    fn only_the_time_between_two_readings_counts() {
        let periods = night(150.0, 0, 0);
        assert!((periods[0].apps["a.b"].percent - 3.0).abs() < 0.01);
        // An app without an earlier reading started in between.
        let fresh = measured(Vec::new(), &read(""), &read("drain a.b 50 0 0"), NOW);
        assert_eq!(fresh[0].apps["a.b"].percent, 1.0);
        assert_eq!(counters("Permission Denial"), None);
    }

    #[test]
    fn a_reset_in_between_is_not_guessed() {
        let before = read("drain a.b 200 90000 0\ndrain c.d 1 0 0");
        assert!(measured(Vec::new(), &before, &read("drain a.b 3 10 0\ndrain c.d 90 0 0"), NOW).is_empty());
        // A slightly lower estimate is no reset.
        let periods = measured(Vec::new(), &before, &read("drain a.b 199 90000 0\ndrain c.d 51 0 0"), NOW);
        assert_eq!(periods[0].apps.keys().collect::<Vec<_>>(), ["c.d"]);
    }

    #[test]
    fn an_app_may_use_more_the_more_often_it_is_opened() {
        let used = night(150.0, 0, 0);
        assert!(one(app("a.b", 0), None, &used).drains);
        assert!(one(app("a.b", 2), None, &used).drains);
        assert!(!one(app("a.b", 3), None, &used).drains);
        // Keeping the phone awake counts even if it costs little.
        assert!(one(app("a.b", 0), None, &night(1.0, 31 * MINUTE, 0)).drains);
        assert!(!one(app("a.b", 7), None, &night(1.0, 31 * MINUTE, 0)).drains);
        // Without usage access the app gets the most room.
        assert!(!one(App { used_at: None, ..app("a.b", 0) }, None, &used).drains);
    }

    #[test]
    fn several_short_times_add_up_for_a_day() {
        let mut periods = night(40.0, 0, 0);
        assert!(!one(app("a.b", 0), None, &periods).drains);
        periods.extend(night(40.0, 0, 0));
        assert!(one(app("a.b", 0), None, &periods).drains);
        periods.iter_mut().for_each(|period| period.at = NOW - DAY);
        assert_eq!(one(app("a.b", 0), None, &periods).percent, 0.0);
        assert!(measured(periods, &read(""), &read(""), NOW).iter().all(|period| period.at == NOW));
    }

    #[test]
    fn music_and_what_must_stay_awake_never_sleep() {
        let music = one(app("a.b", 0), None, &night(400.0, 0, 30 * MINUTE));
        assert!(!music.drains && music.service);
        let used = night(400.0, 0, 0);
        let kept = one(App { kept: true, used_at: Some(0), ..app("a.b", 0) }, None, &used);
        assert!(!kept.drains);
        assert_eq!(kept.group, Group::Awake);
        // Android's own apps sleep only when the user asks.
        assert!(!one(App { own: false, ..app("a.b", 0) }, None, &used).drains);
    }

    #[test]
    fn a_forgotten_app_is_ready_for_deep_sleep_until_it_has_it() {
        let forgotten = || App { used_at: Some(NOW - 21 * DAY), ..app("a.b", 0) };
        let judged = one(forgotten(), None, &[]);
        assert_eq!((judged.group, judged.unused_days), (Group::Ready, Some(21)));
        let light = Sleeper { since: NOW - DAY, deep: false, auto: true };
        assert_eq!(one(forgotten(), Some(light), &[]).group, Group::Ready);
        assert_eq!(one(forgotten(), Some(Sleeper { deep: true, ..light }), &[]).group, Group::Asleep);
        assert_eq!(one(App { used_at: None, ..forgotten() }, None, &[]).group, Group::Other);
    }

    #[test]
    fn opening_an_app_wakes_it_unless_the_user_put_it_to_sleep() {
        let sleeper = Sleeper { since: NOW - DAY, deep: false, auto: true };
        let opened = one(app("a.b", 1), Some(sleeper), &[]);
        assert!(opened.opened);
        assert_eq!(opened.group, Group::Other);
        assert_eq!(
            one(app("a.b", 1), Some(Sleeper { deep: true, auto: false, ..sleeper }), &[]).group,
            Group::Other
        );
        assert_eq!(one(app("a.b", 1), Some(Sleeper { auto: false, ..sleeper }), &[]).group, Group::Asleep);
        // The moment it was put to sleep is not a use.
        let just_now = Sleeper { since: NOW - 3_600_000 - 1000, ..sleeper };
        assert!(!one(app("a.b", 1), Some(just_now), &[]).opened);
    }
}
