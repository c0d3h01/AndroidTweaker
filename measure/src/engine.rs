//! What the app says to the engine and hears from it, and what it still has to undo.
//!
//! A command is its text here, such as `doze unforce`. Kotlin has a type for each.

use std::collections::{BTreeMap, BTreeSet};

use serde::{Deserialize, Serialize};

use crate::automatic::Tune;
use crate::settings::{join, Tuning};

const EXIT_MARKER: &str = "__AT_EXIT:";

pub fn quote(text: &str) -> String {
    format!("'{}'", text.replace('\'', r"'\''"))
}

/// Runs the engine at `program` on the files in `dir` and prints an exit marker. With a `stamp`
/// it leaves a header in the log first.
pub fn invoke(program: &str, dir: &str, args: &str, stamp: Option<&str>) -> String {
    let words: Vec<String> = args.split(' ').filter(|word| !word.is_empty()).map(quote).collect();
    let title = stamp.map_or(String::new(), |stamp| {
        let log = quote(&format!("{dir}/tweaks.log"));
        format!(r"printf '\n=== %s %s ===\n' {} {} >> {log} 2>/dev/null; ", quote(stamp), quote(args))
    });
    let run = format!("MODDIR={} {} {} 2>&1", quote(dir), quote(program), words.join(" "));
    format!("{title}{run}; __at=$?; echo \"{EXIT_MARKER}$__at\"")
}

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Parsed {
    exit_code: i32,
    output: String,
}

/// Splits the output from its exit marker. Without one, the shell died.
pub fn result(raw: &str) -> Parsed {
    let (output, code) = raw.rsplit_once(EXIT_MARKER).unwrap_or((raw, ""));
    let exit_code = code.trim().lines().next().and_then(|code| code.parse().ok()).unwrap_or(-1);
    Parsed { exit_code, output: output.trim_end().to_string() }
}

/// What an apply measured on the phone.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
pub struct Report {
    written: i32,
    unchanged: i32,
    missing: i32,
    failed: i32,
}

/// Reads the last `summary: written=N unchanged=N missing=N failed=N` line.
pub fn report(output: &str) -> Option<Report> {
    output.rmatch_indices("summary: ").find_map(|(at, found)| {
        let mut parts = output[at + found.len()..].split_whitespace();
        let mut count = |name: &str| {
            let value = parts.next()?.strip_prefix(name)?.strip_prefix('=')?;
            value[..value.bytes().take_while(u8::is_ascii_digit).count()].parse().ok()
        };
        let (written, unchanged, missing) = (count("written")?, count("unchanged")?, count("missing")?);
        Some(Report { written, unchanged, missing, failed: count("failed")? })
    })
}

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct RootInfo {
    granted: bool,
    manager: Option<String>,
    manager_version: Option<String>,
    selinux: Option<String>,
    su_path: Option<String>,
}

/// What a chosen app got from Android.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ModeState {
    On,
    Lowered,
    /// The phone accepts a lower resolution and keeps the full one.
    NotLowered,
    Unsupported,
    NotAGame,
    NotInstalled,
    Off,
    /// Anything else, in Android's words.
    Unknown,
}

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct AppMode {
    state: ModeState,
    /// It has no performance mode, and Android lets it run with a lower resolution.
    can_lower: bool,
    answer: String,
}

/// Reads the `mode <package> <answer>` lines of the engine's `app-modes`.
pub fn app_modes(output: &str, tuning: &Tuning) -> BTreeMap<String, AppMode> {
    let lines = output.lines().filter_map(|line| line.strip_prefix("mode ")?.split_once(' '));
    lines.map(|(name, answer)| (name.to_string(), app_mode(name, answer, tuning))).collect()
}

fn app_mode(name: &str, answer: &str, tuning: &Tuning) -> AppMode {
    let wanted = if tuning.light_apps.contains(name) { "battery" } else { "performance" };
    let scaled = tuning.scaled_apps.contains(name);
    let current = answer.split_once("current mode: ").map(|(_, rest)| rest.split(',').next().unwrap_or(rest));
    let offers = answer.split_once("modes: [").and_then(|(_, rest)| rest.split(']').next());
    let offered = |mode: &str| offers.is_some_and(|list| list.split(',').any(|name| name.trim() == mode));
    let state = match current {
        Some("custom") if scaled => ModeState::Lowered,
        Some(_) if scaled => ModeState::NotLowered,
        Some(mode) if mode == wanted => ModeState::On,
        Some(_) if offered(wanted) => ModeState::Off,
        Some(_) => ModeState::Unsupported,
        None if answer.contains("not supported by") => ModeState::Unsupported,
        None if answer.contains("not of game type") => ModeState::NotAGame,
        None if answer.contains("is not found") => ModeState::NotInstalled,
        None => ModeState::Unknown,
    };
    let can_lower = wanted == "performance" && offered("custom") && !offered(wanted);
    AppMode { state, can_lower, answer: answer.to_string() }
}

/// Reads the output of the probe script that ran in the root shell.
pub fn root_info(output: &str) -> RootInfo {
    let field = |name: &str| {
        let value = output.lines().find_map(|line| line.trim().strip_prefix(name))?;
        Some(value.to_string()).filter(|value| !value.is_empty())
    };
    let named = |line: &&str| line.starts_with("selinux=") || line.starts_with("su=");
    let mut others =
        output.lines().map(str::trim).filter(|line| !line.is_empty() && !named(line)).map(str::to_string);
    RootInfo {
        granted: true,
        manager: others.next(),
        manager_version: others.next(),
        selinux: field("selinux="),
        su_path: field("su="),
    }
}

/// The engine only applies what is switched on, so turning a setting off would leave the phone
/// changed. These commands undo exactly what the user turned off or removed.
pub fn follow_ups(before: Tuning, after: Tuning) -> Vec<String> {
    let (b, a) = (before.clean(), after.clean());
    let mut commands = Vec::new();
    if a.resolution != b.resolution {
        commands.push(format!("resolution {}", a.resolution));
    }
    if a.peak_fps != b.peak_fps {
        commands.push(format!("fps {}", a.peak_fps));
    }
    let switches = [
        (b.throttle_off && !a.throttle_off, "throttle on"),
        (b.gpu_lock && !a.gpu_lock, "gpu-lock off"),
        (b.disable_logs && !a.disable_logs, "logs-restore"),
        (b.scan_always && !a.scan_always, "scan off"),
        (b.wifi_sleep && !a.wifi_sleep, "wifi-awake off"),
        (b.double_tap_wake && !a.double_tap_wake, "double-tap off"),
        (!b.low_memory.is_empty() && a.low_memory.is_empty(), "low-memory default"),
        (b.phantom_limit != 0 && a.phantom_limit == 0, "phantom-reset"),
        (b.force_doze && !a.force_doze, "doze unforce"),
    ];
    commands.extend(switches.into_iter().filter(|(off, _)| *off).map(|(_, command)| command.to_string()));
    let mut without = |command: &str, apps: BTreeSet<String>| {
        if !apps.is_empty() {
            commands.push(format!("{command} {}", join(apps)));
        }
    };
    without("doze unlist", &b.doze_whitelist - &a.doze_whitelist);
    without("apps-unscale", &b.scaled_apps - &a.scaled_apps);
    without("apps-standard", &(&b.heavy_apps | &b.light_apps) - &(&a.heavy_apps | &a.light_apps));
    commands
}

/// What the phone still has after the `failed` follow-ups, so that they come up again next time.
pub fn outstanding(before: &Tuning, after: Tuning, failed: &[String]) -> Option<Tuning> {
    let mut left = after;
    for command in failed {
        let (name, rest) = command.split_once(' ').unwrap_or((command, ""));
        match (name, rest) {
            ("resolution", _) => left.resolution = before.resolution.clone(),
            ("fps", _) => left.peak_fps = before.peak_fps,
            ("throttle", _) => left.throttle_off = before.throttle_off,
            ("gpu-lock", _) => left.gpu_lock = before.gpu_lock,
            ("logs-restore", _) => left.disable_logs = before.disable_logs,
            ("scan", _) => left.scan_always = before.scan_always,
            ("wifi-awake", _) => left.wifi_sleep = before.wifi_sleep,
            ("double-tap", _) => left.double_tap_wake = before.double_tap_wake,
            ("low-memory", _) => left.low_memory = before.low_memory.clone(),
            ("phantom-reset", _) => left.phantom_limit = before.phantom_limit,
            ("doze", "unforce") => left.force_doze = before.force_doze,
            ("doze", list) => left.doze_whitelist.extend(list.split(' ').skip(1).map(str::to_string)),
            ("apps-unscale", list) => {
                // Only heavy apps can be scaled, so without this the list would be emptied again.
                for name in list.split(' ') {
                    left.light_apps.remove(name);
                    left.heavy_apps.insert(name.to_string());
                    left.scaled_apps.insert(name.to_string());
                }
            }
            ("apps-standard", list) => left.heavy_apps.extend(list.split(' ').map(str::to_string)),
            _ => {}
        }
    }
    (!failed.is_empty()).then_some(left)
}

/// What the app changed on the phone and still has to undo.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Changes {
    boot: i32,
    /// The profile that Automatic put in place of the user's own, or -1.
    profile_code: i32,
    profile_unfinished: bool,
    app_refresh_hz: i32,
    app_cpu_ceiling: Option<i32>,
    doze_forced: bool,
    power_saver: bool,
    data_saver: bool,
    features_before: Option<Tuning>,
}

/// Save `changes` first, then run `commands`.
#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Plan {
    changes: Changes,
    commands: Vec<&'static str>,
}

impl Changes {
    /// A restart resets profiles and forced idle; Android keeps the two savers and the refresh rate.
    pub fn in_boot(self, boot: i32) -> Changes {
        if boot == self.boot {
            return self;
        }
        Changes {
            boot,
            profile_code: -1,
            profile_unfinished: false,
            app_cpu_ceiling: None,
            doze_forced: false,
            ..self
        }
    }

    pub fn applying(self, tune: Tune) -> Changes {
        Changes {
            profile_code: tune.profile.code(),
            profile_unfinished: true,
            app_refresh_hz: tune.refresh_hz,
            app_cpu_ceiling: tune.cpu_ceiling,
            ..self
        }
    }

    /// `own`: it is the user's profile, so nothing of it is left to undo. `sets_saver`: the
    /// profile chose the Battery Saver state, so that is no longer ours to undo.
    pub fn applied(self, tune: Tune, own: bool, sets_saver: bool) -> Changes {
        Changes {
            profile_code: if own { -1 } else { tune.profile.code() },
            profile_unfinished: false,
            app_refresh_hz: if own { 0 } else { tune.refresh_hz },
            app_cpu_ceiling: tune.cpu_ceiling.filter(|_| !own),
            power_saver: self.power_saver && !sets_saver,
            ..self
        }
    }

    pub fn undone(mut self, command: &str) -> Changes {
        match command {
            "doze unforce" => self.doze_forced = false,
            "app-fps-reset" => self.app_refresh_hz = 0,
            "power-save off" => self.power_saver = false,
            "datasaver off" => self.data_saver = false,
            _ => {}
        }
        self
    }

    /// What to run when the screen turns off. A saver that is already on belongs to the user or a
    /// profile, so it is left alone.
    pub fn screen_off(self, features: &Tuning, power_saver_on: bool, data_saver_on: bool) -> Plan {
        let power_saver = features.auto_power_save && !power_saver_on;
        let data_saver = features.auto_data_saver && !data_saver_on;
        let commands = [
            (features.force_doze, "doze force"),
            (features.kill_background, "bg-kill"),
            (power_saver, "power-save on"),
            (data_saver, "datasaver on"),
        ];
        Plan {
            changes: Changes {
                doze_forced: self.doze_forced || features.force_doze,
                power_saver: self.power_saver || power_saver,
                data_saver: self.data_saver || data_saver,
                ..self
            },
            commands: chosen(commands),
        }
    }

    pub fn undo(&self) -> Vec<&'static str> {
        chosen([
            (self.doze_forced, "doze unforce"),
            (self.power_saver, "power-save off"),
            (self.data_saver, "datasaver off"),
        ])
    }
}

fn chosen<const N: usize>(commands: [(bool, &'static str); N]) -> Vec<&'static str> {
    commands.into_iter().filter(|(chosen, _)| *chosen).map(|(_, command)| command).collect()
}
