//! Questions from the app, by name. Question and answer are JSON, so that Kotlin only needs one
//! function for all of them.

use std::collections::{BTreeMap, BTreeSet};

use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};

use crate::automatic;
use crate::battery::{self, Live, Plugged, Rates, Reading, Sample, Session};
use crate::detect;
use crate::device::{self, Ticks};
use crate::engine::{self, Changes};
use crate::history;
use crate::live;
use crate::logs::{self, Source};
use crate::monitor::{self, Alarms, Charging, Clock, Today, Tracker};
use crate::pattern;
use crate::scripts::{self, Choice};
use crate::settings::{self, Limits, Profile, Tuning};
use crate::sleep;
use crate::units;
use crate::updates::{self, Release, Version};

type Answer = serde_json::Result<Vec<u8>>;

/// Answers a question that has these fields.
macro_rules! fields {
    ($question:ident, |$($field:ident: $type:ty),+| $answer:expr) => {{
        #[derive(Deserialize)]
        #[serde(rename_all = "camelCase")]
        struct Question {
            $($field: $type,)+
        }
        let Question { $($field),+ } = serde_json::from_slice($question)?;
        serde_json::to_vec(&$answer)
    }};
}

pub fn ask(name: &str, q: &[u8]) -> Answer {
    match name {
        // Battery
        "drainRates" => fields!(q, |samples: Vec<Sample>, now: i64| battery::rates(&samples, now)),
        "refineDrain" => fields!(q, |rates: Rates, live: Option<Live>| rates.refined_by(live.as_ref())),
        "remaining" => fields!(q, |rates: Rates, reading: Reading| battery::remaining(rates, &reading)),
        "toFull" => whole(q, |reading: Reading| battery::to_full(&reading)),
        "overnight" => fields!(q, |samples: Vec<Sample>, now: i64| battery::overnight(&samples, now)),
        "health" => whole(q, |input| battery::health(&input)),
        "chargeQuality" => whole(q, |charge| battery::quality(&charge)),
        "chargeSpeed" => fields!(q, |current_ma: Option<i32>, power_w: Option<f32>, plugged: Plugged| {
            battery::charge_speed(current_ma, power_w, plugged)
        }),
        "screenStats" => whole(q, |sessions: Vec<Session>| battery::screen_stats(&sessions)),
        "summary" => fields!(q, |sessions: Vec<Session>, since: i64| battery::summary(&sessions, since)),
        "screenTime" => {
            fields!(q, |events: Vec<battery::Event>, since: i64, now: i64| battery::screen_time(
                &events, since, now
            ))
        }
        "power" => whole(q, |(ma, mv)| units::power(ma, mv)),
        "voltage" => fields!(q, |told: Option<i32>, sysfs: Vec<i64>| units::voltage_mv(told, &sysfs)),
        "celsius" => whole(q, units::celsius),
        "batteryCelsius" => whole(q, units::battery_celsius),
        "chargeMah" => whole(q, units::charge_mah),
        "energyMah" => fields!(q, |raw: i64, voltage_mv: Option<i32>| units::energy_mah(raw, voltage_mv)),

        // Monitor
        "track" => fields!(q, |state: Tracker, reading: Reading, clock: Clock| state.add(&reading, clock)),
        "currentSession" => fields!(q, |state: Tracker, reading: Reading| state.current(&reading)),
        "alarmsCharge" => whole(q, Alarms::charge_started),
        "alarmsLevel" => {
            fields!(q, |state: Alarms, level: Option<i32>, before: Option<i32>| state
                .level_changed(level, before))
        }
        "alarms" => {
            fields!(q, |state: Alarms,
                        reading: Reading,
                        before: Option<i32>,
                        settings: monitor::Settings,
                        now: i64| { state.check(&reading, before, &settings, now) })
        }
        "refreshDelay" => whole(q, monitor::refresh_delay),
        "mayHold" => fields!(q, |rules: Charging, level: Option<i32>, temp_c: Option<f32>| {
            monitor::may_hold(rules, level, temp_c)
        }),
        "reportsDue" => {
            fields!(q, |settings: monitor::Settings, today: Today| monitor::reports_due(&settings, &today))
        }
        "cleanBattery" => whole(q, history::Settings::clean),
        "decodeSettings" => whole(q, |text: String| history::settings(&text)),
        "decodeSamples" => whole(q, |text: String| history::samples(&text)),
        "decodeSessions" => whole(q, |text: String| history::sessions(&text)),
        "backup" => fields!(q, |settings: history::Settings,
                                samples: Vec<history::Sample>,
                                sessions: Vec<Session>,
                                created: i64| {
            history::backup(&settings, &samples, &sessions, created)
        }),
        "csv" => fields!(q, |sessions: Vec<Session>, samples: Vec<history::Sample>| history::csv(
            &sessions, &samples
        )),

        // Device
        "liveSample" => whole(q, |line: String| live::parse(&line)),
        "liveValues" => fields!(q, |sample: live::Sample, screen_hz: f32| live::values(&sample, screen_hz)),
        "nodeValues" => whole(q, |output: String| device::values(&output)),
        "cores" => whole(q, |values: BTreeMap<String, String>| device::cores(&values)),
        "clusters" => whole(q, device::clusters),
        "zones" => whole(q, |values: BTreeMap<String, String>| device::zones(&values)),
        "gpu" => fields!(q, |dir: String, files: BTreeMap<String, String>| device::gpu(&dir, &files)),
        "gpuName" => whole(q, |gles: String| device::gpu_name(&gles)),
        "governors" => whole(q, |lines: Vec<String>| device::governors(&lines)),
        "memory" => whole(q, |text: String| device::memory(&text)),
        "ticks" => whole(q, |line: String| device::ticks(&line)),
        "usage" => fields!(q, |now: Ticks, before: Ticks| now.usage_since(before)),
        "warmth" => whole(q, |(battery, cpu)| device::warmth(battery, cpu)),

        // Settings and engine
        "automatic" => {
            fields!(q, |settings: automatic::Settings,
                        base: Profile,
                        inputs: automatic::Inputs,
                        state: automatic::State| {
                automatic::decide(settings, base, &inputs, state)
            })
        }
        "detect" => {
            fields!(q, |model: detect::Model,
                        progress: detect::Progress,
                        declared: Option<detect::Kind>,
                        sample: live::Sample| {
                detect::step(model, progress, declared, &sample)
            })
        }
        "pace" => fields!(q, |rates: Rates, sessions: Vec<Session>| battery::pace(rates, &sessions)),
        "sleepCounters" => whole(q, |text: String| sleep::counters(&text)),
        "sleepMeasured" => {
            fields!(q, |periods: Vec<sleep::Period>,
                        before: sleep::Counters,
                        after: sleep::Counters,
                        now: i64| { sleep::measured(periods, &before, &after, now) })
        }
        "sleepJudge" => {
            fields!(q, |apps: Vec<sleep::App>,
                        asleep: BTreeMap<String, sleep::Sleeper>,
                        periods: Vec<sleep::Period>,
                        now: i64| { sleep::judge(&apps, &asleep, &periods, now) })
        }
        "cleanAutomatic" => whole(q, automatic::Settings::clean),
        "cleanTuning" => whole(q, Tuning::clean),
        "tuningConf" => whole(q, |tuning: Tuning| tuning.clean().conf()),
        "allowedTuning" => fields!(q, |current: Tuning, requested: Tuning, shell: bool, root: bool| {
            settings::allowed(current, requested, shell, root)
        }),
        "cleanLimits" => whole(q, Limits::clean),
        "limitsConf" => fields!(q, |limits: Limits, refresh_hz: i32| limits.clean().conf(refresh_hz)),
        "speedRange" => fields!(q, |profile: Profile, limits: Limits| limits.speeds(profile)),
        "followUps" => fields!(q, |before: Tuning, after: Tuning| engine::follow_ups(before, after)),
        "outstanding" => fields!(q, |before: Tuning, after: Tuning, failed: Vec<String>| {
            engine::outstanding(&before, after, &failed)
        }),
        "changesInBoot" => fields!(q, |changes: Changes, boot: i32| changes.in_boot(boot)),
        "changesApplying" => fields!(q, |changes: Changes, tune: automatic::Tune| changes.applying(tune)),
        "changesApplied" => {
            fields!(q, |changes: Changes, tune: automatic::Tune, own: bool, sets_saver: bool| {
                changes.applied(tune, own, sets_saver)
            })
        }
        "changesUndone" => fields!(q, |changes: Changes, command: String| changes.undone(&command)),
        "changesUndo" => whole(q, |changes: Changes| changes.undo()),
        "screenOff" => {
            fields!(q, |features: Tuning, changes: Changes, power_saver_on: bool, data_saver_on: bool| {
                changes.screen_off(&features, power_saver_on, data_saver_on)
            })
        }
        "invoke" => fields!(q, |program: String, dir: String, args: String, stamp: Option<String>| {
            engine::invoke(&program, &dir, &args, stamp.as_deref())
        }),
        "quote" => whole(q, |text: String| engine::quote(&text)),
        "engineResult" => whole(q, |raw: String| engine::result(&raw)),
        "applyReport" => whole(q, |output: String| engine::report(&output)),
        "appModes" => fields!(q, |output: String, tuning: Tuning| engine::app_modes(&output, &tuning)),
        "rootInfo" => whole(q, |output: String| engine::root_info(&output)),

        // Scripts and logs
        "scriptReview" => whole(q, |output: String| scripts::review(&output)),
        "scriptField" => fields!(q, |field: String, text: String| scripts::field(&field, &text)),
        "scriptId" => fields!(q, |name: String, taken: BTreeSet<String>| scripts::free_id(&name, &taken)),
        "toolName" => whole(q, |file: String| scripts::tool_name(&file)),
        "cleanScript" => whole(q, |text: String| scripts::clean(&text)),
        "scriptTemplate" => fields!(q, |name: String, about: String| scripts::template(&name, &about)),
        "toolTemplate" => fields!(q, |name: String, about: String| scripts::tool_template(&name, &about)),
        "scriptsAt" => {
            fields!(q, |choices: BTreeMap<String, Choice>, moment: String| scripts::at(&choices, &moment))
        }
        "scriptsConf" => fields!(q, |choices: BTreeMap<String, Choice>, moments: Vec<String>| {
            scripts::conf(&choices, &moments)
        }),
        "logCommand" => fields!(q, |source: Source, path: String, max_lines: usize| {
            logs::command(source, &path, max_lines)
        }),
        "logLines" => {
            fields!(q, |source: Source, raw: String, max_lines: usize| logs::parse(source, &raw, max_lines))
        }
        "rateLines" => whole(q, logs::rate_lines),

        // Updates
        "version" => whole(q, |text: String| Version::parse(&text)),
        "compareVersions" => whole(q, |(a, b): (Version, Version)| a.cmp(&b) as i32),
        "newestRelease" => {
            fields!(q, |current: Version,
                        releases: Vec<Release>,
                        skipped: Option<String>,
                        version_code: i32,
                        abis: Vec<String>| {
                updates::newest(&current, releases, skipped.as_deref(), version_code, &abis)
            })
        }
        "buildNumber" => whole(q, |name: String| updates::build_number(&name)),
        "plainNotes" => whole(q, |notes: String| updates::plain_notes(&notes)),
        "updateWaits" => {
            fields!(q, |current: Version, available: Option<String>, skipped: Option<String>| {
                updates::is_waiting(&current, available.as_deref(), skipped.as_deref())
            })
        }
        "checksum" => whole(q, |text: String| updates::checksum(&text)),

        // Patterns
        "trait" => whole(q, pattern::Trait::of),
        _ => panic!("nobody answers {name}"),
    }
}

/// Answers a question that is a single value.
fn whole<Q: DeserializeOwned, A: Serialize>(question: &[u8], answer: impl FnOnce(Q) -> A) -> Answer {
    serde_json::to_vec(&answer(serde_json::from_slice(question)?))
}
