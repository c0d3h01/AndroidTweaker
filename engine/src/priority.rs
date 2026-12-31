//! Process priorities ("nice" values).
//!
//! The value is set, not added to, so applying a profile again changes nothing.
//! A process that already has a stronger value keeps it.

use std::fs;

use crate::engine::Engine;

/// Each rule is a part of the name and the priority. `scripts/tweaks/renice.sh` lists them.
type Rules = [(String, i32)];

pub fn apply(e: &mut Engine, rules: &Rules) {
    for pid in e.list("/proc", |name| name.bytes().all(|b| b.is_ascii_digit())) {
        let Some((name, nice)) = process(e, &pid) else {
            continue;
        };
        let target = target(rules, &name, nice);
        if target != nice {
            set(e, &pid, target);
        }
    }
}

fn target(rules: &Rules, name: &str, nice: i32) -> i32 {
    rules.iter().filter(|(part, _)| name.contains(part.as_str())).fold(nice, |nice, &(_, wanted)| {
        if wanted < 0 {
            nice.min(wanted)
        } else {
            nice.max(wanted)
        }
    })
}

/// The name and nice value of a process, or `None` if it has ended.
fn process(e: &Engine, pid: &str) -> Option<(String, i32)> {
    let stat = fs::read(e.path(&format!("/proc/{pid}/stat"))).ok()?;
    let stat = String::from_utf8_lossy(&stat);
    // The name is in parentheses and can contain spaces and parentheses itself.
    let (start, rest) = stat.rsplit_once(") ")?;
    let name = start.split_once('(')?.1;
    let nice = rest.split(' ').nth(16)?.parse().ok()?;
    // The kernel keeps 15 characters. The full name of an app is in its command line.
    let full = (name.len() >= 15)
        .then(|| fs::read(e.path(&format!("/proc/{pid}/cmdline"))).ok())
        .flatten()
        .and_then(|line| Some(String::from_utf8_lossy(line.split(|b| *b == 0).next()?).into_owned()))
        .filter(|line| !line.is_empty());
    Some((full.unwrap_or_else(|| name.to_string()), nice))
}

fn set(e: &mut Engine, pid: &str, nice: i32) {
    if let Some(trace) = &mut e.trace {
        trace.push(format!("nice {pid} {nice}"));
    } else if e.dry_run || !e.sys.is_empty() {
        e.log(&format!("dry-run: nice {pid} {nice}"));
    } else if let Ok(pid) = pid.parse::<libc::id_t>() {
        // Safety: takes plain numbers. It fails harmlessly if the process has ended.
        unsafe { libc::setpriority(libc::PRIO_PROCESS as _, pid, nice) };
    }
}
