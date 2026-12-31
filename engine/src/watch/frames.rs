//! Frames per second, from whatever this phone and this user can read.

use std::collections::HashMap;
use std::process::{Command, Stdio};
use std::time::Instant;

use super::first_line;
use crate::engine::Engine;

/// The title of the app's own overlay. Its frames are not the game's.
const OVERLAY: &str = "TweakerOverlay";
/// SurfaceFlinger lists the layers with the most frames first, so this is far more than one app has.
const LAYERS: &str = "48";

enum Source {
    /// The counters of each app's own layers, since Android 9.
    Layers(HashMap<String, u64>),
    /// What Qualcomm's display driver measured.
    Panel(&'static str),
    /// How many pictures the screen got, up to Android 8.1.
    Flips(Option<u64>),
    None,
}

pub struct Frames {
    source: Source,
    at: Instant,
}

const PANELS: [&str; 3] = [
    "/sys/class/drm/sde-crtc-0/measured_fps",
    "/sys/class/graphics/fb0/measured_fps",
    "/sys/class/drm/card0/sde-crtc-0/measured_fps",
];

impl Frames {
    pub fn new(e: &mut Engine) -> Frames {
        // Safety: always succeeds and touches no memory.
        let user = unsafe { libc::geteuid() };
        // Only root and the ADB shell may ask SurfaceFlinger.
        let may_ask = user == 0 || user == 2000;
        let panel = PANELS
            .into_iter()
            .find(|node| first_line(e, node).is_some_and(|line| panel_rate(&line).is_some()));
        let source = if !may_ask || e.trace.is_some() {
            panel.map_or(Source::None, Source::Panel)
        } else if dump(&["-clear", "-enable"]).is_some()
            && dump(&["-dump", "-maxlayers", "1"]).is_some_and(|text| text.contains("statsStart"))
        {
            Source::Layers(HashMap::new())
        } else if let Some(node) = panel {
            Source::Panel(node)
        } else {
            flips().map_or(Source::None, |count| Source::Flips(Some(count)))
        };
        Frames { source, at: Instant::now() }
    }

    pub fn rate(&mut self, e: &Engine) -> Option<f64> {
        match &mut self.source {
            Source::None => None,
            Source::Panel(node) => panel_rate(&first_line(e, node)?),
            Source::Layers(before) => {
                let now = layers(&dump(&["-dump", "-maxlayers", LAYERS])?);
                let seconds = self.at.elapsed().as_secs_f64();
                self.at = Instant::now();
                Some(most_new(before, &now) as f64 / seconds.max(0.05)).inspect(|_| *before = now)
            }
            Source::Flips(before) => {
                let now = flips()?;
                let seconds = self.at.elapsed().as_secs_f64();
                self.at = Instant::now();
                let count = before.replace(now).and_then(|before| now.checked_sub(before))?;
                Some(count as f64 / seconds.max(0.05))
            }
        }
    }
}

fn output(program: &str, args: &[&str]) -> Option<String> {
    let result = Command::new(program).args(args).stdin(Stdio::null()).stderr(Stdio::null()).output().ok()?;
    result.status.success().then(|| String::from_utf8_lossy(&result.stdout).into_owned())
}

fn dump(args: &[&str]) -> Option<String> {
    output("dumpsys", &[&["SurfaceFlinger", "--timestats"], args].concat())
}

/// Frames that each layer has shown. Layers of one name add up.
fn layers(text: &str) -> HashMap<String, u64> {
    let mut found = HashMap::new();
    let mut layer = None;
    for line in text.lines() {
        let Some((name, value)) = line.split_once('=') else {
            continue;
        };
        match name.trim() {
            "layerName" => layer = Some(value.trim()).filter(|name| !name.contains(OVERLAY)),
            "totalFrames" => {
                // The first one, above all layers, counts for the whole screen.
                if let Some(layer) = layer.take() {
                    *found.entry(layer.to_string()).or_default() += value.trim().parse().unwrap_or(0);
                }
            }
            _ => {}
        }
    }
    found
}

/// The layer that got the most new frames is what moves on the screen.
fn most_new(before: &HashMap<String, u64>, now: &HashMap<String, u64>) -> u64 {
    let new = now.iter().map(|(layer, count)| {
        // Android itself starts the counters again when it collects statistics.
        count.checked_sub(*before.get(layer).unwrap_or(&0)).unwrap_or(*count)
    });
    new.max().unwrap_or(0)
}

/// `fps: 59.9 duration:500000 frame_count:30`
fn panel_rate(line: &str) -> Option<f64> {
    let line = line.trim_start_matches("fps:").trim();
    line.split_whitespace().next()?.parse().ok().filter(|rate| (0.0..=500.0).contains(rate))
}

/// `Result: Parcel(0001a2b3    '....')`
fn flips() -> Option<u64> {
    parcel_number(&output("service", &["call", "SurfaceFlinger", "1013"])?)
}

fn parcel_number(text: &str) -> Option<u64> {
    let number = text.split_once("Parcel(")?.1.split_whitespace().next()?;
    u64::from_str_radix(number, 16).ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frames_are_those_of_the_busiest_layer() {
        let dump = |game: u32, overlay: u32| {
            format!(
                "SurfaceFlinger TimeStats:\nstatsStart = 1\ntotalFrames = 900\n\n\
                 layerName = SurfaceView[com.game/.Main](BLAST)#91\npackageName = \ntotalFrames = {game}\naverageFPS = 62.5\n\n\
                 layerName = TweakerOverlay#7\ntotalFrames = {overlay}\n\nlayerName = StatusBar#5\ntotalFrames = 12\n"
            )
        };
        let before = layers(&dump(100, 5));
        assert_eq!(before.len(), 2);
        assert_eq!(most_new(&before, &layers(&dump(160, 500))), 60);
        // The counters started again.
        assert_eq!(most_new(&before, &layers(&dump(30, 1))), 30);
        assert_eq!(panel_rate("fps: 119.8 duration:500000 frame_count:60"), Some(119.8));
        assert_eq!(panel_rate("fps"), None);
        assert_eq!(parcel_number("Result: Parcel(0001a2b3    '....')"), Some(0x1a2b3));
    }
}
