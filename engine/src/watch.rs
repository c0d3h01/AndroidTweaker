//! `watch`: live values for the overlay and the widgets, one line per moment.
//!
//! It runs as root, as the ADB shell or as the app itself. What the user it runs as may not
//! read is left out of the line, so the app can tell "hidden" from "zero".

use std::collections::HashMap;
use std::fs::File;
use std::io::{self, Read, Write};
use std::process::{Command, Stdio};
use std::time::{Duration, Instant};

use crate::device::Device;
use crate::engine::Engine;

const THERMAL: &str = "/sys/class/thermal";
/// The title of the app's own overlay. Its frames are not the game's.
const OVERLAY: &str = "TweakerOverlay";
/// SurfaceFlinger lists the layers with the most frames first, so this is far more than one app has.
const LAYERS: &str = "48";

/// Prints `count` lines, one each `interval`. Ends early when nobody reads them, or the app is gone.
pub fn watch(e: &mut Engine, interval: Duration, count: u32, app: Option<&str>) -> bool {
    let mut watch = Watch::new(e);
    let mut next = Instant::now();
    for _ in 0..count {
        next += interval;
        std::thread::sleep(next.saturating_duration_since(Instant::now()));
        // After the phone slept there is no point in catching up.
        next = next.max(Instant::now());
        if app.is_some_and(is_gone) {
            break;
        }
        let line = watch.sample(e);
        let mut out = io::stdout().lock();
        if writeln!(out, "{line}").and_then(|()| out.flush()).is_err() {
            break;
        }
    }
    true
}

/// Asks the kernel, because since Android 17 `/proc` hides the app even from the programs it starts.
fn is_gone(pid: &str) -> bool {
    let Ok(pid) = pid.parse::<libc::pid_t>() else {
        return false;
    };
    // Safety: signal 0 is never sent. Any error but "no such process" means that it is there.
    let answer = unsafe { libc::kill(pid, 0) };
    answer != 0 && io::Error::last_os_error().raw_os_error() == Some(libc::ESRCH)
}

pub struct Watch {
    ticks: Option<Ticks>,
    clusters: Vec<String>,
    cpu_zones: Vec<String>,
    gpu_zones: Vec<String>,
    gpu_load: Option<String>,
    gpu_clock: Option<String>,
    frames: Frames,
}

impl Watch {
    pub fn new(e: &mut Engine) -> Watch {
        let device = Device::detect(e);
        let zones: Vec<(String, String)> = e
            .list(THERMAL, |name| name.starts_with("thermal_zone"))
            .into_iter()
            .filter_map(|zone| Some((first_line(e, &format!("{THERMAL}/{zone}/type"))?.to_lowercase(), zone)))
            .collect();
        let pick = |choices: &[&[&str]]| {
            // The first kind of name that this phone has, and all sensors of that kind.
            let found = choices.iter().map(|names| {
                let fits = |kind: &str| names.iter().any(|name| kind.contains(name)) && !is_virtual(kind);
                let zones = zones.iter().filter(|(kind, _)| fits(kind));
                zones.map(|(_, zone)| format!("{THERMAL}/{zone}/temp")).collect::<Vec<_>>()
            });
            found
                .into_iter()
                .find(|zones| zones.iter().any(|zone| celsius(e, zone).is_some()))
                .unwrap_or_default()
        };
        let cpu_zones = pick(&[&["cpu"], &["big", "little", "mid"], &["soc"], &["tsens_tz"]]);
        let gpu_zones = pick(&[&["gpu"], &["g3d"]]);
        let folders = gpu_folders(e, &device);
        let loads = [
            "gpu_busy_percentage",
            "gpu_utilization",
            "utilization",
            "gpu_busy",
            "gpu_loading",
            "gpubusy",
            "load",
        ];
        let clocks = [
            "gpuclk",
            "devfreq/cur_freq",
            "cur_freq",
            "scaling_cur_freq",
            "gpu_clock",
            "current_freqency",
            "clock",
        ];
        let first = |files: &[&str], usable: &dyn Fn(&str) -> bool| {
            let paths =
                folders.iter().flat_map(|folder| files.iter().map(move |file| format!("{folder}/{file}")));
            paths.into_iter().find(|path| first_line(e, path).is_some_and(|line| usable(&line)))
        };
        Watch {
            gpu_load: first(&loads, &|line| percent(line).is_some()),
            // A GPU that sleeps right now tells 0, and wakes up later.
            gpu_clock: first(&clocks, &|line| hertz(line).is_some())
                .or_else(|| first(&clocks, &|line| line == "0")),
            ticks: ticks(e),
            clusters: device.clusters,
            cpu_zones,
            gpu_zones,
            frames: Frames::new(e),
        }
    }

    pub fn sample(&mut self, e: &mut Engine) -> String {
        let mut line = Vec::new();
        let mut put =
            |name: &str, value: Option<String>| line.extend(value.map(|value| format!("{name}={value}")));

        let now = ticks(e);
        put(
            "cpu",
            now.as_ref()
                .zip(self.ticks.as_ref())
                .and_then(|(now, before)| now.usage_since(before))
                .map(tenth),
        );
        self.ticks = now;
        let clock =
            |folder: &String| first_line(e, &format!("{folder}/scaling_cur_freq"))?.parse::<u64>().ok();
        put(
            "clock",
            self.clusters.iter().filter_map(clock).max().filter(|khz| *khz > 0).map(|khz| khz.to_string()),
        );
        let most =
            |folder: &String| first_line(e, &format!("{folder}/cpuinfo_max_freq"))?.parse::<u64>().ok();
        put("top", self.clusters.iter().filter_map(most).max().map(|khz| khz.to_string()));
        put("heat", hottest(e, &self.cpu_zones).map(tenth));
        put("gpu", self.gpu_load.as_ref().and_then(|path| percent(&first_line(e, path)?)).map(tenth));
        put(
            "gpuclock",
            self.gpu_clock.as_ref().and_then(|path| hertz(&first_line(e, path)?)).map(|hz| hz.to_string()),
        );
        put("gpuheat", hottest(e, &self.gpu_zones).map(tenth));
        if let Some((total, free)) = e.read("/proc/meminfo").as_deref().and_then(memory) {
            put("ram", Some(total.to_string()));
            put("free", Some(free.to_string()));
        }
        let fps = self.frames.rate(e);
        put("fps", fps.map(tenth));
        line.join(" ")
    }
}

fn tenth(value: f64) -> String {
    format!("{value:.1}")
}

fn first_line(e: &Engine, node: &str) -> Option<String> {
    let mut file = File::open(e.path(node)).ok()?;
    let mut buffer = [0; 512];
    let count = file.read(&mut buffer).ok()?;
    let text = String::from_utf8_lossy(&buffer[..count]);
    let line = text.lines().next()?.trim();
    (!line.is_empty()).then(|| line.to_string())
}

// CPU

struct Ticks {
    busy: u64,
    idle: u64,
}

fn ticks(e: &Engine) -> Option<Ticks> {
    let line = first_line(e, "/proc/stat")?;
    // Guest time, after the first eight, is part of user time already.
    let counts: Vec<u64> =
        line.strip_prefix("cpu ")?.split_whitespace().take(8).map_while(|n| n.parse().ok()).collect();
    if counts.len() < 4 {
        return None;
    }
    let idle = counts[3] + counts.get(4).unwrap_or(&0);
    Some(Ticks { busy: counts.iter().sum::<u64>() - idle, idle })
}

impl Ticks {
    fn usage_since(&self, before: &Ticks) -> Option<f64> {
        // Waiting for storage can count backwards.
        let busy = self.busy.checked_sub(before.busy)? as f64;
        let idle = self.idle.saturating_sub(before.idle) as f64;
        (busy + idle > 0.0).then_some(100.0 * busy / (busy + idle))
    }
}

/// Total and available memory in kB.
fn memory(text: &str) -> Option<(u64, u64)> {
    let find = |name: &str| {
        let line = text.lines().find_map(|line| line.strip_prefix(name))?;
        line.split_whitespace().next()?.parse().ok()
    };
    Some((find("MemTotal:")?, find("MemAvailable:")?))
}

// Heat

/// Zones that follow a rule instead of a sensor.
fn is_virtual(kind: &str) -> bool {
    ["step", "virt", "max", "avg", "trip", "bcl", "pause"].iter().any(|word| kind.contains(word))
}

/// Kernels tell thousandths, tenths or whole degrees. A sensor that sleeps tells nonsense.
fn celsius(e: &Engine, node: &str) -> Option<f64> {
    let raw: f64 = first_line(e, node)?.parse().ok()?;
    let value = if raw.abs() >= 1000.0 {
        raw / 1000.0
    } else if raw.abs() > 150.0 {
        raw / 10.0
    } else {
        raw
    };
    (5.0..=130.0).contains(&value).then_some(value)
}

fn hottest(e: &Engine, zones: &[String]) -> Option<f64> {
    zones.iter().filter_map(|zone| celsius(e, zone)).reduce(f64::max)
}

// GPU

fn gpu_folders(e: &Engine, device: &Device) -> Vec<String> {
    let mut folders: Vec<String> = device.gpu.iter().cloned().collect();
    // Exynos, any Mali, then MediaTek's own driver.
    folders.push("/sys/kernel/gpu".into());
    folders.push("/sys/class/misc/mali0/device".into());
    folders.push("/sys/kernel/ged/hal".into());
    folders.push("/sys/module/ged/parameters".into());
    // Not the GPU's memory bus, such as `soc:qcom,gpubw`.
    let is_gpu = |name: &str| ["mali", "kgsl-3d0", "gpu"].iter().any(|end| name.ends_with(end));
    for parent in ["/sys/class/devfreq", "/sys/devices/platform"] {
        folders.extend(e.list(parent, is_gpu).iter().map(|name| format!("{parent}/{name}")));
    }
    folders
}

/// `34 %`, `34`, `34@600000000`, `34 0 66` or, of two large numbers, busy and total time.
fn percent(line: &str) -> Option<f64> {
    let numbers: Vec<f64> = line
        .split(|c: char| !c.is_ascii_digit() && c != '.')
        .filter(|part| !part.is_empty())
        .map_while(|part| part.parse().ok())
        .collect();
    let value = match numbers[..] {
        [0.0, 0.0] => 0.0,
        // `34@600000000` has the clock second.
        [busy, total] if !line.contains('@') && total > 100.0 => 100.0 * busy / total,
        [first, ..] => first,
        [] => return None,
    };
    (0.0..=100.0).contains(&value).then_some(value)
}

/// Drivers tell Hz, kHz or MHz. MediaTek's puts the number of the step first.
fn hertz(line: &str) -> Option<u64> {
    let raw: u64 = line.split_whitespace().last()?.parse().ok()?;
    match raw {
        0 => None,
        1..=9_999 => Some(raw * 1_000_000),
        10_000..=9_999_999 => Some(raw * 1_000),
        _ => Some(raw),
    }
}

// Frames

enum Source {
    /// The counters of each app's own layers, since Android 9.
    Layers(HashMap<String, u64>),
    /// What Qualcomm's display driver measured.
    Panel(&'static str),
    /// How many pictures the screen got, up to Android 8.1.
    Flips(Option<u64>),
    None,
}

struct Frames {
    source: Source,
    at: Instant,
}

const PANELS: [&str; 3] = [
    "/sys/class/drm/sde-crtc-0/measured_fps",
    "/sys/class/graphics/fb0/measured_fps",
    "/sys/class/drm/card0/sde-crtc-0/measured_fps",
];

impl Frames {
    fn new(e: &mut Engine) -> Frames {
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

    fn rate(&mut self, e: &Engine) -> Option<f64> {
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
    fn loads_and_clocks_come_in_many_forms() {
        for (line, expected) in [
            ("34 %", Some(34.0)),
            ("34", Some(34.0)),
            ("34%", Some(34.0)),
            ("34@600000000Hz", Some(34.0)),
            ("34 0 66", Some(34.0)),
            ("250000 1000000", Some(25.0)),
            ("0 0", Some(0.0)),
            ("busy", None),
            ("900", None),
        ] {
            assert_eq!(percent(line), expected, "{line}");
        }
        assert_eq!(hertz("585000000"), Some(585_000_000));
        assert_eq!(hertz("3 836000"), Some(836_000_000));
        assert_eq!(hertz("702"), Some(702_000_000));
        assert_eq!(hertz("0"), None);
    }

    #[test]
    fn only_an_ended_app_is_gone() {
        let mut child = Command::new("true").spawn().unwrap();
        let ended = child.id().to_string();
        child.wait().unwrap();
        assert!(is_gone(&ended));
        assert!(!is_gone(&std::process::id().to_string()));
        // Belongs to another user, so the signal is refused.
        assert!(!is_gone("1"));
        assert!(!is_gone("nonsense"));
    }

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
