//! Questions from the app, by name. Question and answer are JSON, so that Kotlin only needs one
//! function for all of them.

use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};

use crate::battery::{self, HealthInput, Live, Rates, Reading, Sample, Session};
use crate::live;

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
        "liveSample" => with(question, |line: String| live::parse(&line)),
        "liveValues" => with(question, |q: Values| live::values(&q.sample, q.screen_hz)),
        _ => panic!("nobody answers {name}"),
    }
}

fn with<Q: DeserializeOwned, A: Serialize>(question: &[u8], answer: impl FnOnce(Q) -> A) -> Answer {
    serde_json::to_vec(&answer(serde_json::from_slice(question)?))
}
