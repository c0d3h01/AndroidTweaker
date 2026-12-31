//! Questions from the app, by name. Question and answer are JSON, so that Kotlin only needs one
//! function for all of them.

use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};

use crate::battery::{self, HealthInput, Live, Rates, Reading, Sample, Session};
use crate::live;
use crate::monitor::{self, Alarms, Charging, Clock, Today, Tracker};
use crate::settings::Profile;
use crate::{automatic, units};

type Answer = serde_json::Result<Vec<u8>>;

#[derive(Deserialize)]
struct History {
    samples: Vec<Sample>,
    now: i64,
}

#[derive(Deserialize)]
struct Refine {
    rates: Rates,
    live: Option<Live>,
}

#[derive(Deserialize)]
struct Remaining {
    rates: Rates,
    reading: Reading,
}

#[derive(Deserialize)]
struct Since {
    sessions: Vec<Session>,
    since: i64,
}

#[derive(Deserialize)]
struct Screen {
    events: Vec<battery::Event>,
    since: i64,
    now: i64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Values {
    sample: live::Sample,
    screen_hz: f32,
}

#[derive(Deserialize)]
struct Track {
    state: Tracker,
    reading: Reading,
    clock: Clock,
}

#[derive(Deserialize)]
struct Current {
    state: Tracker,
    reading: Reading,
}

#[derive(Deserialize)]
struct LevelChange {
    state: Alarms,
    level: Option<i32>,
    before: Option<i32>,
}

#[derive(Deserialize)]
struct Alerts {
    state: Alarms,
    reading: Reading,
    before: Option<i32>,
    settings: monitor::Settings,
    now: i64,
}

#[derive(Deserialize)]
struct Reports {
    settings: monitor::Settings,
    today: Today,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Hold {
    rules: Charging,
    level: Option<i32>,
    temp_c: Option<f32>,
}

#[derive(Deserialize)]
struct Decide {
    settings: automatic::Settings,
    base: Profile,
    inputs: automatic::Inputs,
    state: automatic::State,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Speed {
    current_ma: Option<i32>,
    power_w: Option<f32>,
    plugged: battery::Plugged,
}

#[derive(Deserialize)]
struct Voltage {
    told: Option<i32>,
    sysfs: Vec<i64>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Energy {
    raw: i64,
    voltage_mv: Option<i32>,
}

pub fn ask(name: &str, question: &[u8]) -> Answer {
    match name {
        "drainRates" => with(question, |q: History| battery::rates(&q.samples, q.now)),
        "refineDrain" => with(question, |q: Refine| q.rates.refined_by(q.live.as_ref())),
        "remaining" => with(question, |q: Remaining| battery::remaining(q.rates, &q.reading)),
        "toFull" => with(question, |q: Reading| battery::to_full(&q)),
        "overnight" => with(question, |q: History| battery::overnight(&q.samples, q.now)),
        "health" => with(question, |q: HealthInput| battery::health(&q)),
        "chargeQuality" => with(question, |q: battery::Charge| battery::quality(&q)),
        "screenStats" => with(question, |q: Vec<Session>| battery::screen_stats(&q)),
        "summary" => with(question, |q: Since| battery::summary(&q.sessions, q.since)),
        "screenTime" => {
            let q: Screen = serde_json::from_slice(question)?;
            serde_json::to_vec(&battery::screen_time(&q.events, q.since, q.now))
        }
        "chargeSpeed" => with(question, |q: Speed| battery::charge_speed(q.current_ma, q.power_w, q.plugged)),
        "track" => with(question, |q: Track| q.state.add(&q.reading, q.clock)),
        "currentSession" => with(question, |q: Current| q.state.current(&q.reading)),
        "alarmsCharge" => with(question, Alarms::charge_started),
        "alarmsLevel" => with(question, |q: LevelChange| q.state.level_changed(q.level, q.before)),
        "alarms" => with(question, |q: Alerts| q.state.check(&q.reading, q.before, &q.settings, q.now)),
        "refreshDelay" => with(question, monitor::refresh_delay),
        "mayHold" => with(question, |q: Hold| monitor::may_hold(q.rules, q.level, q.temp_c)),
        "reportsDue" => with(question, |q: Reports| monitor::reports_due(&q.settings, &q.today)),
        "automatic" => with(question, |q: Decide| automatic::decide(q.settings, q.base, &q.inputs, q.state)),
        "cleanAutomatic" => with(question, automatic::Settings::clean),
        "power" => with(question, |(ma, mv)| units::power(ma, mv)),
        "voltage" => with(question, |q: Voltage| units::voltage_mv(q.told, &q.sysfs)),
        "celsius" => with(question, units::celsius),
        "batteryCelsius" => with(question, units::battery_celsius),
        "chargeMah" => with(question, units::charge_mah),
        "energyMah" => with(question, |q: Energy| units::energy_mah(q.raw, q.voltage_mv)),
        "liveSample" => with(question, |line: String| live::parse(&line)),
        "liveValues" => with(question, |q: Values| live::values(&q.sample, q.screen_hz)),
        _ => panic!("nobody answers {name}"),
    }
}

fn with<Q: DeserializeOwned, A: Serialize>(question: &[u8], answer: impl FnOnce(Q) -> A) -> Answer {
    serde_json::to_vec(&answer(serde_json::from_slice(question)?))
}
