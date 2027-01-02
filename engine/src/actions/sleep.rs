//! Apps that sleep: what each one uses in the background, and putting them to sleep.

use std::collections::BTreeMap;

use crate::engine::Engine;

/// Apps of the first user. Everything below belongs to Android itself.
const APP_UIDS: std::ops::RangeInclusive<u32> = 10_000..=19_999;

/// What each app used since Android last reset its battery statistics, one line each:
/// `drain <package> <mAh> <ms it kept the phone awake> <ms with a foreground service>`.
pub fn drain(e: &mut Engine) -> bool {
    // Not `--checkin`: that hands out saved statistics once and then deletes them.
    let (ok, text) = e.tool_output("dumpsys", &["batterystats", "-c"]);
    let lines = drain_lines(&text);
    for line in &lines {
        e.print(line);
    }
    ok && !lines.is_empty()
}

#[derive(Default)]
struct App<'a> {
    packages: Vec<&'a str>,
    mah: f32,
    awake_ms: i64,
    service_ms: i64,
}

fn drain_lines(text: &str) -> Vec<String> {
    let mut capacity = None;
    let mut apps: BTreeMap<u32, App> = BTreeMap::new();
    for line in text.lines() {
        let fields: Vec<&str> = line.trim().split(',').collect();
        let [_, uid, category, kind, ref values @ ..] = fields[..] else { continue };
        if let ("i", "uid", [uid, package]) = (category, kind, values) {
            if let Some(uid) = app_uid(uid) {
                apps.entry(uid).or_default().packages.push(package);
            }
        } else if let ("l", "pws", [mah, ..]) = (category, kind, values) {
            capacity = mah.parse::<f32>().ok().filter(|mah| *mah > 0.0);
        } else if let Some(uid) = app_uid(uid).filter(|_| category == "l") {
            let app = apps.entry(uid).or_default();
            match (kind, values) {
                ("pwi", ["uid", mah, ..]) => app.mah += mah.parse().unwrap_or(0.0),
                ("awl", [ms, ..]) => app.awake_ms = ms.parse().unwrap_or(0),
                ("fgs", [ms, ..]) => app.service_ms = ms.parse().unwrap_or(0),
                _ => {}
            }
        }
    }
    let Some(capacity) = capacity else { return Vec::new() };
    let mut lines = vec![format!("capacity {capacity}")];
    for app in apps.values() {
        // Packages that share a uid can't be told apart.
        if let [package] = app.packages[..] {
            lines.push(format!("drain {package} {} {} {}", app.mah, app.awake_ms, app.service_ms));
        }
    }
    lines
}

fn app_uid(text: &str) -> Option<u32> {
    text.parse().ok().filter(|uid| APP_UIDS.contains(uid))
}

/// A sleeping app works rarely in the background, until the user opens it.
pub fn sleep(e: &mut Engine, packages: &[&str]) -> bool {
    set_all(e, packages, "rare")
}

/// A deep sleeping app does nothing until the user opens it: Android starts no part of an app
/// that was stopped.
pub fn deep_sleep(e: &mut Engine, packages: &[&str]) -> bool {
    let bucket = if sdk(e) >= 30 { "restricted" } else { "rare" };
    let is_set = set_all(e, packages, bucket);
    packages
        .iter()
        .fold(is_set, |ok, package| e.cmd(&["activity", "force-stop", "--user", "0", package]) && ok)
}

pub fn wake(e: &mut Engine, packages: &[&str]) -> bool {
    set_all(e, packages, "working_set")
}

/// One call for each app: a call for several ends at the first one that is no longer installed.
fn set_all(e: &mut Engine, packages: &[&str], bucket: &str) -> bool {
    // Android 8 knows only these two states.
    let is_old = sdk(e) < 28;
    let inactive = if bucket == "working_set" { "false" } else { "true" };
    let mut ok = true;
    for package in packages {
        ok &= if is_old {
            e.cmd(&["activity", "set-inactive", "--user", "0", package, inactive])
        } else {
            e.cmd(&["activity", "set-standby-bucket", "--user", "0", package, bucket])
        };
        e.log(&format!("sleep: {package} -> {bucket}"));
    }
    ok
}

fn sdk(e: &Engine) -> i32 {
    e.property("ro.build.version.sdk").parse().unwrap_or(0)
}
