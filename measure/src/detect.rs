//! Finds out what an app needs from how hard it makes the phone work.
//!
//! An app is measured while it is on the screen, for five minutes at most and only once in a
//! while. A small model, a Gaussian naive Bayes classifier, then says what kind of app it is.
//! It starts from [`START`] and goes on learning on the phone from the apps that tell Android
//! what they are. How hard the app works is measured and never guessed.

use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

use crate::live::Sample;
use crate::settings::Profile;

/// Samples in one minute: the app asks for one every five seconds.
const MINUTE: usize = 12;
const MINUTES: usize = 5;
/// Work in percent of what the phone can do. From here on the phone's own pace may not be enough.
const HARD_GPU: f32 = 30.0;
const HARD_CPU: f32 = 35.0;
/// Below this the model says nothing, and the app counts as an everyday one.
const SURE: f32 = 0.8;
/// How many learned apps weigh as much as the values to start from.
const START_WEIGHT: f32 = 6.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Kind {
    Game,
    Video,
    Everyday,
}

/// Mean and spread.
type Usual = (f32, f32);

/// How common each kind is, then what is usual for each value in [`Work::values`]. They are
/// estimates, not measurements, so learning from the phone's own apps soon outweighs them.
const START: [(Kind, f32, [Usual; 4]); 3] = [
    (Kind::Game, 0.2, [(45.0, 20.0), (30.0, 12.0), (52.0, 14.0), (5.0, 4.0)]),
    (Kind::Video, 0.2, [(6.0, 5.0), (8.0, 5.0), (32.0, 10.0), (4.0, 4.0)]),
    (Kind::Everyday, 0.6, [(8.0, 8.0), (12.0, 8.0), (15.0, 13.0), (18.0, 10.0)]),
];

/// Average work over a minute or more. What the phone hides is missing.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Work {
    pub gpu: Option<f32>,
    pub cpu: Option<f32>,
    pub fps: Option<f32>,
    /// How much the frame rate moves: a video is steady, reading and scrolling are not.
    pub swing: Option<f32>,
}

impl Work {
    fn of(samples: &[Work]) -> Work {
        let fps = mean(samples, |s| s.fps);
        Work {
            gpu: mean(samples, |s| s.gpu),
            cpu: mean(samples, |s| s.cpu),
            fps,
            swing: fps.and_then(|fps| mean(samples, |s| Some((s.fps? - fps).powi(2)))).map(f32::sqrt),
        }
    }

    fn average(minutes: &[Work]) -> Work {
        Work {
            gpu: mean(minutes, |m| m.gpu),
            cpu: mean(minutes, |m| m.cpu),
            fps: mean(minutes, |m| m.fps),
            swing: mean(minutes, |m| m.swing),
        }
    }

    fn values(&self) -> [Option<f32>; 4] {
        [self.gpu, self.cpu, self.fps, self.swing]
    }

    fn is_hard(&self) -> bool {
        self.gpu.is_some_and(|gpu| gpu >= HARD_GPU) || self.cpu.is_some_and(|cpu| cpu >= HARD_CPU)
    }
}

fn mean(of: &[Work], value: impl Fn(&Work) -> Option<f32>) -> Option<f32> {
    let known: Vec<f32> = of.iter().filter_map(value).collect();
    (!known.is_empty()).then(|| known.iter().sum::<f32>() / known.len() as f32)
}

/// A load alone says little: at its lowest clock a GPU is half busy with a menu. So it counts
/// together with the clock, and then it is also the same in every mode.
fn work(sample: &Sample) -> Work {
    let share = |load: Option<f32>, clock: Option<i64>, top: Option<i64>| {
        let top = top.filter(|top| *top > 0)?;
        Some((load? * clock? as f32 / top as f32).clamp(0.0, 100.0))
    };
    Work {
        gpu: share(sample.gpu, sample.gpu_hz, sample.gpu_top_hz),
        cpu: share(sample.cpu, sample.cpu_khz, sample.cpu_top_khz),
        fps: sample.fps,
        swing: None,
    }
}

/// What the learned apps of one kind had in common for one value.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Stat {
    count: f32,
    mean: f32,
    /// Sum of the squared distances from the mean.
    squares: f32,
}

impl Stat {
    fn add(&mut self, value: f32) {
        self.count += 1.0;
        let before = value - self.mean;
        self.mean += before / self.count;
        self.squares += before * (value - self.mean);
    }

    /// Mean and spread, together with the values to start from.
    fn with(&self, (mean, spread): Usual) -> Usual {
        let count = START_WEIGHT + self.count;
        let apart = (self.mean - mean).powi(2) * START_WEIGHT * self.count / count;
        let variance = (START_WEIGHT * spread * spread + self.squares + apart) / count;
        ((START_WEIGHT * mean + self.count * self.mean) / count, variance.sqrt().max(spread / 2.0))
    }
}

/// What this phone taught the model. Empty on a new install.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Model(BTreeMap<Kind, [Stat; 4]>);

impl Model {
    fn learn(&mut self, kind: Kind, work: &Work) {
        let stats = self.0.entry(kind).or_default();
        for (stat, value) in stats.iter_mut().zip(work.values()) {
            if let Some(value) = value {
                stat.add(value);
            }
        }
    }

    /// The most likely kind and how sure that is, from 0 to 1. Values that the phone hides don't count.
    fn guess(&self, work: &Work) -> (Kind, f32) {
        let scores = START.map(|(kind, common, start)| {
            let learned = self.0.get(&kind).copied().unwrap_or_default();
            let likely =
                work.values().into_iter().zip(start).zip(learned).filter_map(|((value, start), stat)| {
                    let (mean, spread) = stat.with(start);
                    Some(-((value? - mean) / spread).powi(2) / 2.0 - spread.ln())
                });
            (kind, common.ln() + likely.sum::<f32>())
        });
        let best = scores.iter().copied().reduce(|a, b| if b.1 > a.1 { b } else { a }).expect("three kinds");
        let all: f32 = scores.iter().map(|(_, score)| (score - best.1).exp()).sum();
        (best.0, 1.0 / all)
    }
}

/// A measurement that goes on. It may be spread over several visits to the app.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Progress {
    samples: Vec<Work>,
    minutes: Vec<Work>,
}

/// What was found out about an app.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct Found {
    pub kind: Kind,
    /// It makes the phone work hard, also if it is no game.
    pub hard: bool,
    /// Whether the app itself told its kind. Otherwise the model guessed it.
    pub declared: bool,
    pub work: Work,
}

impl Found {
    /// The mode that fits, or nothing to stay with the user's own. Never Gaming, which stops the
    /// phone's own heat limits: that is for the user to choose.
    pub fn profile(&self) -> Option<Profile> {
        match self.kind {
            _ if self.hard => Some(Profile::Performance),
            Kind::Video => Some(Profile::Battery),
            _ => None,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Step {
    progress: Progress,
    model: Model,
    /// There when the measurement is complete.
    found: Option<Found>,
}

/// Adds a sample. `declared` is the kind that the app told Android, if it did.
pub fn step(mut model: Model, mut progress: Progress, declared: Option<Kind>, sample: &Sample) -> Step {
    let now = work(sample);
    // Frames alone don't tell how hard the phone works.
    if now.gpu.is_some() || now.cpu.is_some() {
        progress.samples.push(now);
    }
    if progress.samples.len() < MINUTE {
        return Step { progress, model, found: None };
    }
    progress.minutes.push(Work::of(&progress.samples));
    progress.samples.clear();

    let hard = progress.minutes.iter().filter(|minute| minute.is_hard()).count();
    // One hard minute is enough for a game. In any other app it can be an update in the background.
    let is_hard = hard >= if declared == Some(Kind::Game) { 1 } else { 2 };
    // The first minutes of a game are often its menus, so only a hard app is done early.
    if !is_hard && progress.minutes.len() < MINUTES {
        return Step { progress, model, found: None };
    }
    let work = Work::average(&progress.minutes);
    let kind = declared.unwrap_or_else(|| match model.guess(&work) {
        (kind, sure) if sure >= SURE => kind,
        _ => Kind::Everyday,
    });
    if let Some(kind) = declared {
        model.learn(kind, &work);
    }
    let found = Found { kind, hard: is_hard, declared: declared.is_some(), work };
    Step { progress: Progress::default(), model, found: Some(found) }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample(gpu: f32, cpu: f32, fps: f32) -> Sample {
        Sample {
            gpu: Some(gpu),
            gpu_hz: Some(800),
            gpu_top_hz: Some(800),
            cpu: Some(cpu),
            cpu_khz: Some(3000),
            cpu_top_khz: Some(3000),
            fps: Some(fps),
            ..Sample::default()
        }
    }

    /// Measures until something is found. Returns it with the number of samples.
    fn measure(
        model: &mut Model,
        declared: Option<Kind>,
        samples: impl Fn(usize) -> Sample,
    ) -> (Found, usize) {
        let mut progress = Progress::default();
        for count in 1..=MINUTE * MINUTES {
            let step = step(model.clone(), progress, declared, &samples(count));
            (progress, *model) = (step.progress, step.model);
            if let Some(found) = step.found {
                return (found, count);
            }
        }
        panic!("nothing found after five minutes");
    }

    fn scrolling(count: usize) -> Sample {
        sample(8.0, 12.0, if count.is_multiple_of(3) { 45.0 } else { 2.0 })
    }

    #[test]
    fn a_heavy_game_gets_performance_after_a_minute() {
        let (found, count) = measure(&mut Model::default(), Some(Kind::Game), |_| sample(70.0, 30.0, 58.0));
        assert_eq!((found.profile(), count), (Some(Profile::Performance), MINUTE));
    }

    #[test]
    fn a_light_game_keeps_the_own_mode() {
        let (found, _) = measure(&mut Model::default(), Some(Kind::Game), |_| sample(9.0, 8.0, 60.0));
        assert_eq!((found.kind, found.hard, found.profile()), (Kind::Game, false, None));
    }

    #[test]
    fn a_game_with_a_long_menu_is_still_found() {
        let (found, count) = measure(&mut Model::default(), Some(Kind::Game), |count| {
            if count <= 3 * MINUTE {
                sample(5.0, 9.0, 30.0)
            } else {
                sample(65.0, 30.0, 58.0)
            }
        });
        assert_eq!((found.hard, count), (true, 4 * MINUTE));
    }

    #[test]
    fn a_video_app_is_recognised_and_gets_battery() {
        let (found, _) = measure(&mut Model::default(), None, |_| sample(4.0, 6.0, 30.0));
        assert_eq!(
            (found.kind, found.declared, found.profile()),
            (Kind::Video, false, Some(Profile::Battery))
        );
    }

    #[test]
    fn scrolling_keeps_the_own_mode() {
        let (found, _) = measure(&mut Model::default(), None, scrolling);
        assert_eq!((found.kind, found.profile()), (Kind::Everyday, None));
    }

    #[test]
    fn an_update_in_the_background_does_not_make_an_app_heavy() {
        let busy = |count: usize| if count <= MINUTE { sample(8.0, 60.0, 10.0) } else { scrolling(count) };
        assert!(!measure(&mut Model::default(), None, busy).0.hard);
    }

    #[test]
    fn a_busy_gpu_at_its_lowest_clock_is_not_work() {
        let slow = Sample { gpu_hz: Some(200), gpu_top_hz: Some(1000), ..sample(50.0, 10.0, 60.0) };
        assert_eq!(work(&slow).gpu, Some(10.0));
        assert_eq!(work(&Sample { gpu_top_hz: None, ..slow }).gpu, None);
    }

    #[test]
    fn a_phone_that_hides_gpu_and_frames_still_finds_heavy_apps() {
        let hidden = |cpu| Sample { gpu: None, fps: None, ..sample(0.0, cpu, 0.0) };
        assert!(measure(&mut Model::default(), None, |_| hidden(50.0)).0.hard);
        // The CPU alone can't tell a video from reading, so nothing changes.
        assert_eq!(measure(&mut Model::default(), None, |_| hidden(8.0)).0.profile(), None);
    }

    #[test]
    fn samples_without_any_load_do_not_count() {
        let fps = Sample { fps: Some(60.0), ..Sample::default() };
        assert_eq!(step(Model::default(), Progress::default(), None, &fps).progress, Progress::default());
    }

    #[test]
    fn the_model_learns_what_video_looks_like_on_this_phone() {
        // This phone draws videos with its GPU, which looks like everyday use at first.
        let video = |_| sample(22.0, 20.0, 29.0);
        let mut model = Model::default();
        assert_eq!(measure(&mut model.clone(), None, video).0.kind, Kind::Everyday);
        for _ in 0..6 {
            measure(&mut model, Some(Kind::Video), video);
        }
        assert_eq!(measure(&mut model.clone(), None, video).0.kind, Kind::Video);
        assert_eq!(measure(&mut model, None, scrolling).0.kind, Kind::Everyday);
    }

    #[test]
    fn a_guess_teaches_nothing() {
        let mut model = Model::default();
        measure(&mut model, None, |_| sample(4.0, 6.0, 30.0));
        assert_eq!(model, Model::default());
    }
}
