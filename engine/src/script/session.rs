//! One running script: starts its shell, answers the helpers, and ends it in time.

use std::fs;
use std::io::{self, BufRead, BufReader, Read, Write};
use std::os::fd::AsRawFd;
use std::os::unix::process::{CommandExt, ExitStatusExt};
use std::process::{Child, Command, Stdio};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{self, RecvTimeoutError};
use std::time::{Duration, Instant};

use super::{END, STOPPED, TIMED_OUT, UNIT};
use crate::actions;
use crate::device::Device;
use crate::engine::Engine;
use crate::profile::{self, Mode};

const MOST_OUTPUT: usize = 256 * 1024;

pub(super) static STOP: AtomicBool = AtomicBool::new(false);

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

pub(super) struct Session {
    pub(super) mode: Mode,
    pub(super) device: Option<Device>,
    pub(super) priorities: Vec<(String, i32)>,
}

impl Session {
    pub(super) fn run(&mut self, e: &mut Engine, command: &mut Command, limit: Duration) -> io::Result<i32> {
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
pub(super) fn end(child: &mut Child) {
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
