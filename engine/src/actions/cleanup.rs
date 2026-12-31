//! Cleaning, and output for developers that costs time.

use std::fs;

use crate::engine::{replace, Engine};
use crate::tools::has_resetprop;

/// Debug output that costs CPU time.
const QUIET: [(&str, &str); 7] = [
    ("debug.hwui.skia_atrace_enabled", "false"),
    ("persist.traced.enable", "0"),
    ("persist.sys.watchdog_enhanced", "false"),
    ("persist.sys.oom_crash_on_watchdog", "false"),
    ("persist.vendor.ssr.enable_ramdumps", "0"),
    ("dalvik.vm.dex2oat-minidebuginfo", "false"),
    ("dalvik.vm.minidebuginfo", "false"),
];

pub(super) fn cleanup(e: &mut Engine) {
    let limit = e.feature("FEATURE_PHANTOM_LIMIT");
    if !limit.is_empty() {
        e.put_setting("global", "settings_enable_monitor_phantom_procs", "true");
        e.start("cmd", &["device_config", "put", "activity_manager", "max_phantom_processes", &limit]);
        e.log(&format!("clean: phantom process limit {limit}"));
    }
    if e.feature("FEATURE_DISABLE_LOGS") == "1" {
        if !save_quiet(e) {
            e.log("clean: logging properties could not be saved, left alone");
            return;
        }
        for (name, value) in QUIET {
            if e.property(name) != value {
                e.set_property(name, value);
            }
        }
        e.start("logcat", &["-G", "128K"]);
        e.log("clean: debug logging reduced");
    }
}

/// `custom/logs.restore` holds `name=value` for each property before the first change.
fn quiet_file(e: &Engine) -> std::path::PathBuf {
    e.dir.join("custom/logs.restore")
}

fn save_quiet(e: &Engine) -> bool {
    // Through Shizuku the folder is gone after this run, and so is the record.
    if e.dry_run || quiet_file(e).exists() {
        return true;
    }
    let text: String = QUIET.iter().map(|(name, _)| format!("{name}={}\n", e.property(name))).collect();
    replace(&quiet_file(e), &text).is_ok()
}

pub fn logs_restore(e: &mut Engine) -> bool {
    let record = fs::read_to_string(quiet_file(e)).unwrap_or_default();
    let before: Vec<(&str, &str)> = record.lines().filter_map(|line| line.split_once('=')).collect();
    for (name, quiet) in QUIET {
        let old = before.iter().find(|(key, _)| *key == name).map_or("", |(_, value)| *value);
        // Anything else was set by someone else in the meantime.
        if old != quiet && e.property(name) == quiet {
            e.set_property(name, old);
        }
    }
    e.tool("logcat", &["-G", "256K"]);
    let _ = fs::remove_file(quiet_file(e));
    e.log("clean: debug logging restored");
    true
}

pub fn phantom_reset(e: &mut Engine) -> bool {
    e.cmd(&["device_config", "delete", "activity_manager", "max_phantom_processes"]);
    e.log("clean: phantom process limit restored");
    true
}

/// Removes what is in a folder, but not the folder.
pub fn empty_folder(e: &mut Engine, folder: &str) {
    if e.dry_run {
        e.log(&format!("dry-run: empty {folder}"));
        return;
    }
    let entries = fs::read_dir(e.path(folder)).into_iter().flatten().flatten();
    // Hidden entries belong to running tools.
    for entry in entries.filter(|entry| !entry.file_name().as_encoded_bytes().starts_with(b".")) {
        // Links are removed, not followed.
        let _ = match entry.file_type() {
            Ok(kind) if kind.is_dir() => fs::remove_dir_all(entry.path()),
            _ => fs::remove_file(entry.path()),
        };
    }
}

/// Trims storage and lets Android compile everything while idle.
pub fn misc(e: &mut Engine) -> bool {
    for partition in ["/system", "/data", "/cache", "/vendor", "/product"] {
        e.tool("fstrim", &[partition]);
    }
    let resetprop = has_resetprop();
    let properties = [
        ("persist.bg.dexopt.enable", "true"),
        ("pm.dexopt.bg-dexopt", "everything"),
        ("pm.dexopt.forced-dexopt", "everything"),
    ];
    for (name, value) in properties {
        if resetprop {
            e.tool("resetprop", &[name, value]);
        } else {
            e.set_property(name, value);
        }
    }
    e.note("notify: Misc Tweaks successfully executed");
    true
}
