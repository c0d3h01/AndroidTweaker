//! Which logs the app shows, and how serious each line is.

use serde::{Deserialize, Serialize};

use crate::engine::quote;

const MISSING: &str = "@MISSING@";

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Source {
    Tweaks,
    Kernel,
    System,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Level {
    Error,
    Warn,
    Ok,
    Info,
}

#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Line {
    text: String,
    level: Level,
}

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(tag = "type", rename_all = "camelCase")]
pub enum Found {
    Lines { source: Source, lines: Vec<Line> },
    Missing { source: Source },
    Failed { source: Source, reason: String },
}

pub fn command(source: Source, path: &str, max_lines: usize) -> String {
    let path = quote(path);
    match source {
        Source::Tweaks => {
            format!("if [ -f {path} ]; then tail -n {max_lines} {path}; else echo {MISSING}; fi")
        }
        Source::Kernel => format!("dmesg 2>&1 | tail -n {max_lines}"),
        Source::System => format!("logcat -d -v threadtime -t {max_lines} 2>&1"),
    }
}

pub fn parse(source: Source, raw: &str, max_lines: usize) -> Found {
    if raw.contains(MISSING) {
        return Found::Missing { source };
    }
    let lines: Vec<&str> = raw.lines().map(str::trim_end).filter(|line| !line.is_empty()).collect();
    let lines = &lines[lines.len().saturating_sub(max_lines)..];
    let denied = |line: &&&str| {
        let line = line.to_lowercase();
        line.contains("operation not permitted")
            || line.contains("permission denied")
            || (line.contains("not found") && line.contains("dmesg"))
    };
    if let Some(reason) = lines.iter().find(denied).filter(|_| lines.len() <= 2) {
        return Found::Failed { source, reason: reason.to_string() };
    }
    let level = if source == Source::System { rate_system } else { rate };
    let line = |line: &&str| Line { text: line.to_string(), level: level(line) };
    Found::Lines { source, lines: lines.iter().map(line).collect() }
}

/// Android already rates its own lines; words in them say little.
fn rate_system(line: &str) -> Level {
    let mut fields = line.split_whitespace().skip(2);
    let mut number = || fields.next().is_some_and(|id| id.bytes().all(|byte| byte.is_ascii_digit()));
    if !(number() && number()) {
        return Level::Info;
    }
    match fields.next() {
        Some("E" | "F" | "A") => Level::Error,
        Some("W") => Level::Warn,
        _ => Level::Info,
    }
}

/// Rates lines of the engine or a script.
pub fn rate_lines(lines: Vec<String>) -> Vec<Line> {
    lines.into_iter().map(|text| Line { level: rate(&text), text }).collect()
}

fn rate(line: &str) -> Level {
    const ERROR: [&str; 8] = ["error", "fail", "denied", "panic", "oops", "fatal", "exception", "segfault"];
    const WARN: [&str; 6] = ["warn", "throttl", "timeout", "retry", "deprecated", "slow"];
    const OK: [&str; 7] = ["success", "granted", "mounted", "started", "enabled", " applied", " ok"];
    // The summary of a run without failures is good news.
    let line = line.to_lowercase().replace("failed=0", "");
    let has = |words: &[&str]| words.iter().any(|word| line.contains(word));
    if has(&ERROR) {
        Level::Error
    } else if has(&WARN) {
        Level::Warn
    } else if has(&OK) {
        Level::Ok
    } else {
        Level::Info
    }
}
