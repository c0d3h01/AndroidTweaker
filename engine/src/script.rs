//! Runs tweak scripts.
//!
//! The tweaks are plain shell scripts, and Android's own shell reads them. Everything
//! around that happens here: this starts the shell, answers the helpers that the
//! scripts call, passes their output on, ends them in time, and remembers the old values.
//!
//! A helper such as `write` is a shell function that sends its words through file
//! descriptor 3 and reads the answer from 4. So a script with a hundred of them starts
//! no other program, and all of them share the counters and the record of [`Engine`].

mod check;
mod session;
mod undo;

use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::sync::atomic::Ordering;
use std::time::Duration;

use crate::engine::Engine;
use crate::priority;
use crate::profile::Mode;
pub use check::check;
use check::mistake;
pub use session::{listen_for_stop, stop};
use session::{Session, STOP};
pub use undo::undo;
use undo::{compare, keep_touched, watch};

macro_rules! built_in {
    ($($name:literal),* $(,)?) => {
        [$(($name, include_str!(concat!("../scripts/tweaks/", $name, ".sh")))),*]
    };
}

/// The scripts that come with the app. A file of the same name in `custom/scripts` replaces one.
pub const BUILT_IN: [(&str, &str); 19] = built_in![
    "cpu",
    "gpu",
    "io",
    "sched",
    "stune",
    "thermal",
    "vm",
    "fs",
    "display",
    "ksm",
    "kernel",
    "network",
    "doze",
    "renice",
    "system",
    "clean-ram",
    "clean-cache",
    "clean-logs",
    "clean-trim",
];

/// How long a script may take when nobody watches it.
pub const UNWATCHED: Duration = Duration::from_secs(60);
/// How long a script may take that the user started.
pub const WATCHED: Duration = Duration::from_secs(10 * 60);

pub const TIMED_OUT: i32 = 124;
pub const NOT_FOUND: i32 = 127;
pub const STOPPED: i32 = 143;
/// What a shell answers to a script that it can't read.
pub const MISTAKE: i32 = 2;

const UNIT: char = '\u{1f}';
const END: &str = "\u{1e}";

/// What scripts can call. Each word goes to [`Session::answer`].
///
/// `print` and `printf` are the commands of the two shells that pass text on unchanged.
const HELPERS: &str = r#"
if [ -n "$KSH_VERSION" ]; then _say() { print -r -- "$1"; }; else _say() { printf '%s\n' "$1"; }; fi
_ask() { local IFS='<U>'; _say "$*<E>" >&3; IFS= read -r _r <&4 || return 125; _c=${_r%% *}; _r=${_r#* }; return $_c; }
_tell() { _ask "$@"; [ -z "$_r" ] || _say "$_r"; return $_c; }
write() { _ask write "$@"; }
write_if() { _ask write_if "$@"; }
write_max() { _ask write_max "$@"; }
tune() { _ask tune "$@"; }
tune_if() { _ask tune_if "$@"; }
gaming() { _ask gaming "$@"; }
restore() { _ask restore "$@"; }
get() { _tell get "$@"; }
own() { _tell own "$@"; }
has() { _ask has "$@"; }
list() { _tell list "$@"; }
log() { _ask log "$@"; }
run() { _ask run "$@"; }
later() { _ask later "$@"; }
setting() { _tell setting "$@"; }
priority() { _ask priority "$@"; }
empty_folder() { _ask empty_folder "$@"; }
group_on() { _ask group_on "$@"; }
clusters() { _tell clusters; }
governor_for() { _tell governor_for "$@"; }
cpu_step() { _tell cpu_step "$@"; }
cpu_limits() { _ask cpu_limits "$@"; }
boost_map() { _tell boost_map "$@"; }
gpu_folder() { _tell gpu_folder; }
gpu_limits() { _ask gpu_limits "$@"; }
gpu_lock() { _ask gpu_lock "$@"; }
gpu_unlock() { _ask gpu_unlock; }
"#;

/// Android's shell, or that of the computer in tests.
fn system_shell() -> String {
    std::env::var("TWEAKER_SHELL").unwrap_or_else(|_| {
        let android = "/system/bin/sh";
        if Path::new(android).exists() { android } else { "/bin/sh" }.into()
    })
}

/// One line, so that the shell counts the lines of the script itself right.
fn helpers() -> String {
    let lines = HELPERS.replace("<U>", &UNIT.to_string()).replace("<E>", END);
    lines.trim().replace('\n', "; ")
}

/// Only plain names, because they become the name of a file.
pub fn is_name(name: &str) -> bool {
    let plain = |b: u8| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-';
    (1..=64).contains(&name.len()) && !name.starts_with('-') && name.bytes().all(plain)
}

fn file_of(e: &Engine, name: &str) -> PathBuf {
    e.dir.join(format!("custom/scripts/{name}.sh"))
}

/// What reads a file: a shell that gets the helpers, or another program.
#[derive(Debug, PartialEq)]
pub enum Reader {
    Shell(String),
    Program(Vec<String>),
}

/// Goes by the first line. Android has no `/usr/bin/env` and no `/bin`, so a program that
/// is not where the script says is looked up by its name.
pub fn reader(text: &str, path: &[PathBuf]) -> Reader {
    let first = text.lines().next().and_then(|line| line.strip_prefix("#!")).unwrap_or_default();
    let mut words: Vec<String> = first.split_whitespace().map(String::from).collect();
    let base = |program: &str| program.rsplit('/').next().unwrap_or_default().to_string();
    if words.first().is_some_and(|program| base(program) == "env") {
        words.remove(0);
    }
    let Some(program) = words.first_mut() else {
        return Reader::Shell(system_shell());
    };
    let name = base(program);
    if name == "sh" {
        return Reader::Shell(system_shell());
    }
    if !Path::new(program).is_file() {
        if let Some(found) = path.iter().map(|folder| folder.join(&name)).find(|file| file.is_file()) {
            *program = found.to_string_lossy().into_owned();
        }
    }
    if ["bash", "mksh", "ash", "dash", "zsh", "ksh"].contains(&name.as_str()) {
        return Reader::Shell(program.clone());
    }
    Reader::Program(words)
}

/// Where scripts find programs: the user's own first, then the phone's, then those that
/// come with the root manager, such as `busybox`.
fn search_path(e: &Engine) -> Vec<PathBuf> {
    let mut folders = vec![e.dir.join("custom/bin")];
    folders.extend(std::env::var_os("PATH").iter().flat_map(std::env::split_paths));
    folders.extend(["/data/adb/magisk", "/data/adb/ksu/bin", "/data/adb/ap/bin"].map(PathBuf::from));
    folders
}

/// Runs a script by its name and logs how it ended. Returns its exit code.
pub fn run(e: &mut Engine, name: &str, mode: Option<Mode>, limit: Duration) -> i32 {
    let file = file_of(e, name);
    let own = is_name(name) && file.is_file();
    let built_in = BUILT_IN.iter().find(|(known, _)| *known == name).map(|(_, text)| *text);
    let text = match (own, built_in) {
        // Not only text can start with `#!`, and a stray byte is no reason to refuse it.
        (true, _) => fs::read(&file).map(|text| String::from_utf8_lossy(&text).into_owned()).ok(),
        (false, text) => text.map(String::from),
    };
    let Some(text) = text else {
        e.counts.failed += 1;
        e.log(&format!("fail: there is no script {name}"));
        return NOT_FOUND;
    };
    let path = search_path(e);
    let reader = reader(&text, &path);
    if let (true, Reader::Shell(shell)) = (own, &reader) {
        // A shell would run everything up to the mistake.
        if let Some(mistake) = mistake(shell, &file) {
            e.counts.failed += 1;
            e.log(&format!("fail: {name} has a mistake, so none of it ran: {mistake}"));
            return MISTAKE;
        }
    }
    let mut command = match &reader {
        Reader::Shell(shell) => {
            let mut command = Command::new(shell);
            if own {
                command.arg("-c").arg(format!("{}; . \"$0\"", helpers())).arg(&file);
            } else {
                command.arg("-c").arg(format!("{}\n{text}", helpers())).arg(name);
            }
            command
        }
        Reader::Program(words) => {
            let mut command = Command::new(&words[0]);
            command.args(&words[1..]).arg(&file);
            command
        }
    };
    let mode_name = mode.unwrap_or(Mode::Balanced).name();
    command
        .env("PATH", std::env::join_paths(&path).unwrap_or_default())
        .env("MODE", mode_name)
        .env("SCRIPT", name)
        .env("TWEAKER", std::env::current_exe().unwrap_or_default())
        .env("MODDIR", &e.dir)
        .envs(e.features.iter().filter(|(_, value)| !value.is_empty()))
        .envs(e.custom.iter().filter(|(_, value)| !value.is_empty()));

    // What it changes without the helpers can be undone too, where it names the file.
    let watched = if own && !e.dry_run { watch(e, &text) } else { BTreeMap::new() };
    if own {
        e.touched = Some(Vec::new());
    }
    let mut session = Session { mode: mode.unwrap_or(Mode::Balanced), device: None, priorities: Vec::new() };
    let code = match session.run(e, &mut command, limit) {
        Ok(code) => code,
        Err(error) => {
            let program = command.get_program().to_string_lossy().into_owned();
            e.log(&format!("fail: {name} could not start {program}: {error}"));
            NOT_FOUND
        }
    };
    if !session.priorities.is_empty() {
        priority::apply(e, &session.priorities);
    }
    if own {
        compare(e, watched);
        let touched = e.touched.take().unwrap_or_default();
        if !keep_touched(e, name, &touched) {
            e.log(&format!("undo: the changes of {name} could not be saved"));
        }
    }
    if code != 0 {
        e.counts.failed += 1;
        e.log(&match code {
            TIMED_OUT => format!("fail: {name} took longer than {} s and was stopped", limit.as_secs()),
            STOPPED => format!("fail: {name} was stopped"),
            _ => format!("fail: {name} ended with code {code}"),
        });
    }
    code
}

/// Runs the scripts that `features.conf` lists under `key`. One that fails doesn't stop the others.
pub fn run_list(e: &mut Engine, key: &str, mode: Option<Mode>) -> bool {
    let mut ok = true;
    for name in e.feature(key).split_whitespace() {
        e.log(&format!("script: {name}"));
        ok &= run(e, name, mode, UNWATCHED) == 0;
        e.flush();
        if STOP.load(Ordering::Relaxed) {
            return false;
        }
    }
    ok
}
