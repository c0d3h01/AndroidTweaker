//! Runs tweak scripts.
//!
//! The tweaks are plain shell scripts, and Android's own shell reads them. Everything
//! around that happens here: this starts the shell, answers the helpers that the
//! scripts call, passes their output on, ends them in time, and remembers the old values.
//!
//! A helper such as `write` is a shell function that sends its words through file
//! descriptor 3 and reads the answer from 4. So a script with a hundred of them starts
//! no other program, and all of them share the counters and the record of [`Engine`].

use std::collections::BTreeMap;
use std::fs::{self, File, OpenOptions};
use std::io::{self, BufRead, BufReader, Read, Write};
use std::os::fd::AsRawFd;
use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
use std::os::unix::process::{CommandExt, ExitStatusExt};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{self, RecvTimeoutError};
use std::time::{Duration, Instant};

use crate::actions;
use crate::device::Device;
use crate::engine::{replace, Engine};
use crate::priority;
use crate::profile::{self, Mode};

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

const MOST_OUTPUT: usize = 256 * 1024;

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

/// What the shell says about a script it can't read, without running it.
fn mistake(shell: &str, file: &Path) -> Option<String> {
    let result = Command::new(shell).arg("-n").arg(file).stdin(Stdio::null()).output().ok()?;
    if result.status.success() {
        return None;
    }
    let text = String::from_utf8_lossy(&result.stderr);
    let line = text.lines().find(|line| !line.trim().is_empty()).unwrap_or("it can't be read");
    // `<file>[3]: syntax error` or `<shell>: 3: <file>: Syntax error`
    let name = file.to_string_lossy();
    let line = line.replace(&format!("{name}: "), "").replace(&*name, "line ");
    Some(line.trim_start_matches(&format!("{shell}: ")).trim().to_string())
}

// The running script

static STOP: AtomicBool = AtomicBool::new(false);

extern "C" fn on_stop(_: libc::c_int) {
    STOP.store(true, Ordering::Relaxed);
}

/// Lets [`stop`] end a script and what it started, instead of only this program.
pub fn listen_for_stop() {
    let handler = on_stop as extern "C" fn(libc::c_int);
    // Safety: the handler only sets a flag.
    for signal in [libc::SIGTERM, libc::SIGHUP, libc::SIGINT] {
        unsafe { libc::signal(signal, handler as libc::sighandler_t) };
    }
}

enum Event {
    Ask(Vec<String>),
    Line(String),
}

struct Session {
    mode: Mode,
    device: Option<Device>,
    priorities: Vec<(String, i32)>,
}

impl Session {
    fn run(&mut self, e: &mut Engine, command: &mut Command, limit: Duration) -> io::Result<i32> {
        let (questions, ask) = io::pipe()?;
        let (answer, mut answers) = io::pipe()?;
        let (output, stdout) = io::pipe()?;
        command.stdin(Stdio::null()).stderr(stdout.try_clone()?).stdout(stdout);
        // A group of its own, so that what it started ends with it.
        command.process_group(0);
        let ends = (ask.as_raw_fd(), answer.as_raw_fd());
        // Safety: only calls functions that are allowed between fork and exec.
        unsafe {
            command.pre_exec(move || {
                // First out of the way: either end may itself be 3 or 4.
                let from = libc::fcntl(ends.0, libc::F_DUPFD_CLOEXEC, 10);
                let to = libc::fcntl(ends.1, libc::F_DUPFD_CLOEXEC, 10);
                if from < 0 || to < 0 || libc::dup2(from, 3) < 0 || libc::dup2(to, 4) < 0 {
                    return Err(io::Error::last_os_error());
                }
                Ok(())
            });
        }
        let mut child = command.spawn()?;
        drop((ask, answer));
        // The command still holds the other ends of the output.
        command.stdout(Stdio::null()).stderr(Stdio::null());

        let (send, events) = mpsc::channel();
        let asks = send.clone();
        std::thread::spawn(move || read_questions(questions, |words| asks.send(Event::Ask(words)).is_ok()));
        std::thread::spawn(move || read_lines(output, |line| send.send(Event::Line(line)).is_ok()));

        let start = Instant::now();
        let mut printed = 0;
        let mut ended: Option<Instant> = None;
        let mut cut = None;
        loop {
            match events.recv_timeout(Duration::from_millis(100)) {
                Ok(Event::Ask(words)) => {
                    let (code, text) = self.answer(e, &words);
                    // It may have ended without waiting for the answer.
                    let _ = answers.write_all(format!("{code} {}\n", text.replace('\n', " ")).as_bytes());
                }
                Ok(Event::Line(line)) => {
                    if printed < MOST_OUTPUT {
                        printed += line.len() + 1;
                        e.log(&line);
                        if printed >= MOST_OUTPUT {
                            e.log("(the rest of the output is left out)");
                        }
                    }
                }
                Err(RecvTimeoutError::Disconnected) => break,
                Err(RecvTimeoutError::Timeout) => {
                    if e.live {
                        e.flush();
                    }
                    if ended.is_none() && child.try_wait()?.is_some() {
                        ended = Some(Instant::now());
                    }
                }
            }
            // Something it left running in the background can hold the output open for ever.
            if ended.is_some_and(|at| at.elapsed() > Duration::from_millis(500)) {
                break;
            }
            if cut.is_none() && ended.is_none() {
                let stopped = STOP.load(Ordering::Relaxed);
                if stopped || start.elapsed() > limit {
                    cut = Some(if stopped { STOPPED } else { TIMED_OUT });
                    end(&mut child);
                }
            }
        }
        let status = wait(&mut child, limit.saturating_sub(start.elapsed()))?;
        Ok(cut.or(status).unwrap_or(TIMED_OUT))
    }

    fn device(&mut self, e: &Engine) -> &Device {
        self.device.get_or_insert_with(|| Device::detect(e))
    }

    /// The value for this mode out of `battery balanced performance [gaming]`. `-` leaves it alone.
    fn choose<'a>(&self, values: &[&'a str]) -> Option<&'a str> {
        let [battery, balanced, performance, rest @ ..] = values else {
            return None;
        };
        let value = match self.mode {
            Mode::Battery => battery,
            Mode::Balanced => balanced,
            Mode::Performance => performance,
            Mode::Gaming => rest.first().unwrap_or(performance),
        };
        (*value != "-").then_some(value)
    }

    /// Does what a helper asks for: an exit code, and what it prints.
    fn answer(&mut self, e: &mut Engine, words: &[String]) -> (i32, String) {
        let words: Vec<&str> = words.iter().map(String::as_str).collect();
        let failed = e.counts.failed;
        // Not changing a value that is right already is no failure.
        let written = |e: &Engine| (i32::from(e.counts.failed > failed), String::new());
        let code = |ok: bool| (i32::from(!ok), String::new());
        let found = |text: Option<String>| match text {
            Some(text) => (0, text),
            None => (1, String::new()),
        };
        match *words {
            ["write", node, value] => {
                e.write(node, value);
                written(e)
            }
            ["write_if", node, value] => {
                e.write_if_present(node, value);
                written(e)
            }
            ["write_max", node, value] => {
                let own = e.original(node).unwrap_or_default();
                e.write(node, &profile::larger(value, &own));
                written(e)
            }
            [how @ ("tune" | "tune_if"), node, ref values @ ..] if (3..=4).contains(&values.len()) => {
                if let Some(value) = self.choose(values) {
                    if how == "tune" {
                        e.write(node, value);
                    } else {
                        e.write_if_present(node, value);
                    }
                }
                written(e)
            }
            ["gaming", node, value] => {
                profile::while_gaming(e, self.mode == Mode::Gaming, node, value);
                written(e)
            }
            ["restore", node] => {
                profile::while_gaming(e, false, node, "");
                written(e)
            }
            ["get", node] => found(e.read(node)),
            ["own", node] => found(e.original(node)),
            ["has", node] => code(e.exists(node)),
            ["list", folder, ref patterns @ ..] => {
                let wanted = |name: &str| patterns.is_empty() || patterns.iter().any(|p| matches(p, name));
                let names = e.list(folder, wanted);
                let folder = folder.trim_end_matches('/');
                let paths: Vec<_> = names.iter().map(|name| format!("{folder}/{name}")).collect();
                (0, paths.join(" "))
            }
            ["log", ref text @ ..] => {
                e.log(&text.join(" "));
                code(true)
            }
            ["run", program, ref args @ ..] => {
                let (ok, output) = e.tool_output(program, args);
                output.lines().filter(|line| !line.is_empty()).for_each(|line| e.log(line));
                code(ok)
            }
            ["later", program, ref args @ ..] => {
                e.start(program, args);
                code(true)
            }
            ["setting", "get", table, key] => found(e.setting(table, key)),
            ["setting", "put", table, key, value] => {
                e.put_setting(table, key, value);
                code(true)
            }
            ["setting", "delete", table, key] => {
                e.delete_setting(table, key);
                code(true)
            }
            ["setting", "hold", table, key, value] => {
                let ok = actions::hold_setting(e, table, key, value);
                if ok {
                    e.touch(format!("setting\t{table}\t{key}\t{value}"));
                }
                code(ok)
            }
            ["priority", part, nice] => match nice.parse() {
                Ok(nice) if (-20..=19).contains(&nice) && !part.is_empty() => {
                    self.priorities.push((part.into(), nice));
                    code(true)
                }
                _ => {
                    e.log(&format!("priority: {part} needs a number from -20 to 19"));
                    code(false)
                }
            },
            ["empty_folder", folder] => {
                actions::empty_folder(e, folder);
                code(true)
            }
            ["group_on", group] => code(e.includes(group)),
            ["clusters"] => (0, self.device(e).clusters.join(" ")),
            ["governor_for", cluster] => found(profile::pick_governor(e, cluster)),
            ["cpu_step", cluster, percent, ref kind @ ..] => {
                let table = self.device(e).cpu_table(e, cluster);
                found(table.zip(percent.parse().ok()).map(|(table, percent)| {
                    let step = match kind {
                        ["floor"] => table.floor(percent),
                        _ if percent >= 100 => table.max,
                        _ => table.ceil(percent),
                    };
                    step.to_string()
                }))
            }
            ["cpu_limits", floor, ceiling] => match (floor.parse(), ceiling.parse()) {
                (Ok(floor), Ok(ceiling)) => {
                    self.device(e);
                    if let Some(device) = &self.device {
                        device.set_cpu_limits(e, floor, ceiling);
                    }
                    written(e)
                }
                _ => code(false),
            },
            ["boost_map", percent] => {
                let percent = percent.parse().unwrap_or(0);
                (0, self.device(e).boost_map(e, percent))
            }
            ["gpu_folder"] => found(self.device(e).gpu.clone()),
            ["gpu_limits", floor, ceiling] => match (floor.parse(), ceiling.parse()) {
                (Ok(floor), Ok(ceiling)) => {
                    self.device(e);
                    code(self.device.as_ref().is_some_and(|device| device.set_gpu_limits(e, floor, ceiling)))
                }
                _ => code(false),
            },
            ["gpu_lock", percent] => {
                profile::lock_gpu(e, percent.parse().unwrap_or(100));
                code(true)
            }
            ["gpu_unlock"] => {
                profile::release_gpu(e);
                code(true)
            }
            _ => {
                e.log(&format!("{}: not enough or too many words", words.join(" ")));
                code(false)
            }
        }
    }
}

fn read_questions(from: impl Read, mut send: impl FnMut(Vec<String>) -> bool) {
    let mut from = BufReader::new(from);
    let mut text = Vec::new();
    // A value can have several lines, so only the mark ends a question.
    while from.read_until(b'\n', &mut text).is_ok_and(|n| n > 0) {
        if let Some(words) = text.strip_suffix(b"\n").and_then(|line| line.strip_suffix(END.as_bytes())) {
            let words = String::from_utf8_lossy(words).split(UNIT).map(String::from).collect();
            text.clear();
            if !send(words) {
                return;
            }
        }
    }
}

fn read_lines(from: impl Read, mut send: impl FnMut(String) -> bool) {
    let mut from = BufReader::new(from);
    let mut line = Vec::new();
    // A line without an end must not fill the memory.
    while from.by_ref().take(4096).read_until(b'\n', &mut line).is_ok_and(|n| n > 0) {
        let text = String::from_utf8_lossy(&line).trim_end_matches(['\n', '\r']).to_string();
        line.clear();
        if !send(text) {
            return;
        }
    }
}

fn signal_group(child: &Child, signal: libc::c_int) {
    // Safety: takes plain numbers. The child is the first of its own group.
    unsafe { libc::kill(-(child.id() as libc::pid_t), signal) };
}

/// Asks the script and everything it started to end, then makes them.
fn end(child: &mut Child) {
    signal_group(child, libc::SIGTERM);
    let asked = Instant::now();
    while asked.elapsed() < Duration::from_secs(1) {
        if !matches!(child.try_wait(), Ok(None)) {
            break;
        }
        std::thread::sleep(Duration::from_millis(20));
    }
    signal_group(child, libc::SIGKILL);
}

/// Its exit code, as shells count it, or nothing if it is still there after `limit`.
fn wait(child: &mut Child, limit: Duration) -> io::Result<Option<i32>> {
    let start = Instant::now();
    loop {
        if let Some(status) = child.try_wait()? {
            return Ok(Some(status.code().unwrap_or(128 + status.signal().unwrap_or(0))));
        }
        if start.elapsed() >= limit || STOP.load(Ordering::Relaxed) {
            end(child);
            child.wait()?;
            return Ok(STOP.load(Ordering::Relaxed).then_some(STOPPED));
        }
        std::thread::sleep(Duration::from_millis(5));
    }
}

/// `*` stands for anything.
fn matches(pattern: &str, name: &str) -> bool {
    let Some((start, rest)) = pattern.split_once('*') else {
        return pattern == name;
    };
    let Some(name) = name.strip_prefix(start) else {
        return false;
    };
    (0..=name.len()).filter(|at| name.is_char_boundary(*at)).any(|at| matches(rest, &name[at..]))
}

/// Ends a script that another run of this program started with this `token`.
pub fn stop(token: &str) -> bool {
    let own = std::process::id();
    let pids = fs::read_dir("/proc").into_iter().flatten().flatten();
    let pids = pids.filter_map(|entry| entry.file_name().to_str()?.parse::<u32>().ok());
    let mut found = false;
    for pid in pids.filter(|pid| *pid != own) {
        let line = fs::read(format!("/proc/{pid}/cmdline")).unwrap_or_default();
        let words: Vec<&[u8]> = line.split(|b| *b == 0).collect();
        if words.get(1) == Some(&&b"run"[..]) && words.get(3) == Some(&token.as_bytes()) {
            // Safety: takes plain numbers.
            found |= unsafe { libc::kill(pid as libc::pid_t, libc::SIGTERM) } == 0;
        }
    }
    found
}

// Undo

/// The kernel files that a script names in full, with their values.
fn watch(e: &Engine, text: &str) -> BTreeMap<String, String> {
    let paths = kernel_paths(text).into_iter().take(200);
    paths.filter_map(|path| Some((quick(&e.path(&path))?, path))).map(|(value, path)| (path, value)).collect()
}

/// A setting that can be changed. Others, such as `/proc/kmsg`, may wait for ever.
fn quick(path: &str) -> Option<String> {
    let about = fs::metadata(path).ok()?;
    if !about.is_file() || about.permissions().mode() & 0o600 != 0o600 {
        return None;
    }
    let file: File = OpenOptions::new().read(true).custom_flags(libc::O_NONBLOCK).open(path).ok()?;
    let mut text = String::new();
    file.take(4096).read_to_string(&mut text).ok()?;
    let text = text.trim_end().replace('\t', " ");
    (!text.is_empty() && !text.contains('\n')).then_some(text)
}

fn compare(e: &mut Engine, before: BTreeMap<String, String>) {
    for (node, old) in before {
        let now = quick(&e.path(&node));
        if now.is_some_and(|now| now != old) && !e.has_touched(&node) {
            e.changed_outside(&node, &old);
        }
    }
}

fn undo_file(e: &Engine, name: &str) -> PathBuf {
    e.dir.join(format!("custom/undo/{name}"))
}

/// Adds to what earlier runs changed.
fn keep_touched(e: &Engine, name: &str, touched: &[String]) -> bool {
    if touched.is_empty() || e.dry_run {
        return true;
    }
    let file = undo_file(e, name);
    let mut text = fs::read_to_string(&file).unwrap_or_default();
    for line in touched {
        if !text.lines().any(|known| known == line) {
            text.push_str(line);
            text.push('\n');
        }
    }
    file.parent().is_some_and(|folder| fs::create_dir_all(folder).is_ok()) && replace(&file, &text).is_ok()
}

/// Puts back what a script of the user changed. After a restart the kernel has done that.
pub fn undo(e: &mut Engine, name: &str) -> bool {
    if !is_name(name) {
        return false;
    }
    let file = undo_file(e, name);
    let text = fs::read_to_string(&file).unwrap_or_default();
    if text.is_empty() {
        e.log(&format!("undo: nothing to undo for {name}"));
        return true;
    }
    let mut left = String::new();
    for line in text.lines() {
        let ok = match *line.split('\t').collect::<Vec<_>>() {
            ["node", node] => {
                let failed = e.counts.failed;
                profile::while_gaming(e, false, node, "");
                e.counts.failed == failed
            }
            ["setting", table, key, value] => actions::release_setting(e, table, key, value),
            _ => true,
        };
        if !ok {
            left.push_str(line);
            left.push('\n');
        }
    }
    if !e.dry_run {
        let _ = if left.is_empty() { fs::remove_file(&file) } else { replace(&file, &left) };
    }
    e.log(&if left.is_empty() {
        format!("undo: {name} undone")
    } else {
        format!("undo: part of {name} is left")
    });
    left.is_empty()
}

// Looking at a script before it runs

/// Paths under `/proc` and `/sys` without variables or patterns, and outside of comments.
fn kernel_paths(text: &str) -> Vec<String> {
    let mut paths = Vec::new();
    for line in text.lines().map(code) {
        for start in ["/proc/", "/sys/"] {
            for (at, _) in line.match_indices(start) {
                let before = line[..at].chars().next_back();
                if before.is_some_and(|c| c.is_alphanumeric() || "/}._-*$".contains(c)) {
                    continue;
                }
                let end = |c: char| c.is_whitespace() || "\"'`;|&()<>{}\\,".contains(c);
                let path = line[at..].split(end).next().unwrap_or_default().trim_end_matches('/');
                let plain = !path.contains(['$', '*', '?', '[']) && !path.contains("..");
                if plain && path.matches('/').count() > 1 && !paths.iter().any(|known| known == path) {
                    paths.push(path.to_string());
                }
            }
        }
    }
    paths
}

/// A line without its comment. A `#` inside of quotes can cut it too early, which only
/// matters for what is shown, so [`risks`] looks at whole lines instead.
fn code(line: &str) -> &str {
    if line.trim_start().starts_with('#') {
        return "";
    }
    line.split_once(" #").map_or(line, |(code, _)| code)
}

/// What deserves a look: the kind and the number of its first line. This reads words, so
/// it can't know what a script does that hides them.
fn risks(text: &str) -> Vec<(&'static str, usize)> {
    let mut found: Vec<(&'static str, usize)> = Vec::new();
    for (index, line) in text.lines().enumerate().filter(|(_, line)| !line.trim_start().starts_with('#')) {
        let split = |c: char| c.is_whitespace() || "\"'`;|&()<>{}=".contains(c);
        let words: Vec<&str> = line.split(split).filter(|word| !word.is_empty()).collect();
        // `/system/bin/rm` is `rm` too.
        let programs: Vec<&str> = words.iter().map(|word| word.rsplit('/').next().unwrap_or(word)).collect();
        let calls = |names: &[&str]| programs.iter().any(|word| names.contains(word));
        let mut add = |kind| {
            if !found.iter().any(|(known, _)| *known == kind) {
                found.push((kind, index + 1));
            }
        };
        let formats = programs.iter().any(|word| word.starts_with("mkfs"));
        if formats
            || calls(&["dd", "flash_image", "blkdiscard", "sgdisk", "parted", "make_ext4fs"])
            || line.contains("/dev/block")
        {
            add("partitions");
        }
        if calls(&["rm", "rmdir", "unlink", "shred", "empty_folder"]) || words.contains(&"-delete") {
            add("deletes");
        }
        if calls(&["reboot", "shutdown"]) || line.contains("sysrq") || line.contains("sys.powerctl") {
            add("restarts");
        }
        if calls(&["setenforce", "magiskpolicy", "supolicy", "ksud", "apd", "magisk"])
            || line.contains("/sys/fs/selinux")
        {
            add("security");
        }
        let system = ["/system", "/vendor", "/product", "/data/adb"];
        let mounts = calls(&["mount", "umount"]);
        let writes =
            line.contains('>') || calls(&["cp", "mv", "ln", "chmod", "chown", "tee", "touch", "sed"]);
        // Programs start with these paths as well, so only as something to change.
        let target = words.iter().skip(1).any(|w| {
            system.iter().any(|folder| {
                w.strip_prefix(folder).is_some_and(|rest| rest.is_empty() || rest.starts_with('/'))
            })
        });
        if mounts || writes && target {
            add("system");
        }
        if calls(&["curl", "wget", "nc", "ncat", "ssh", "scp", "ftpget", "telnet"])
            || line.contains("/dev/tcp/")
        {
            add("network");
        }
        let thermal = line.contains("thermal") || line.contains("throttl");
        if thermal && !line.trim_start().starts_with("log ") {
            add("heat");
        }
        let packages = calls(&["pm", "package"]);
        if packages && calls(&["uninstall", "clear", "disable", "disable-user", "hide", "suspend", "install"])
        {
            add("apps");
        }
        if calls(&["eval", "base64", "xxd", "openssl"]) || line.contains("sh -c") {
            add("hidden");
        }
    }
    found.sort_by_key(|(_, line)| *line);
    found
}

/// The computers that programs can be made for, as in the header of the file.
fn machine(head: &[u8]) -> Option<&'static str> {
    let number = u16::from_le_bytes([*head.get(18)?, *head.get(19)?]);
    head.starts_with(b"\x7fELF").then_some(match number {
        183 => "aarch64",
        40 => "arm",
        62 => "x86_64",
        3 => "x86",
        _ => "other",
    })
}

/// Tells the app about a file, as `name: value` lines. Runs nothing of it, and needs no root.
pub fn check(e: &mut Engine, file: &Path) -> bool {
    let Ok(bytes) = fs::read(file) else {
        e.print("kind: missing");
        return false;
    };
    if let Some(machine) = machine(&bytes) {
        // Phones with 64 bits often run programs for 32 bits, but not all still do.
        e.print("kind: program");
        e.print(&format!("machine: {machine}"));
        e.print(&format!("fits: {}", machine == std::env::consts::ARCH));
        return true;
    }
    if bytes.contains(&0) {
        e.print("kind: data");
        return true;
    }
    let text = String::from_utf8_lossy(&bytes).into_owned();
    match reader(&text, &search_path(e)) {
        Reader::Shell(shell) => {
            e.print("kind: shell");
            // A shell of the user's own may need rights that the app doesn't have.
            let shell = if Path::new(&shell).is_file() { shell } else { system_shell() };
            if let Some(mistake) = mistake(&shell, file) {
                e.print(&format!("mistake: {mistake}"));
            }
        }
        Reader::Program(words) => {
            e.print("kind: script");
            e.print(&format!("program: {}", words.join(" ")));
        }
    }
    for (kind, line) in risks(&text) {
        e.print(&format!("risk: {kind} {line}"));
    }
    for path in kernel_paths(&text) {
        e.print(&format!("file: {path}"));
    }
    true
}
