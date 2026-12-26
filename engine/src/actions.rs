//! Everything outside the profiles: feature switches and one-time actions.

use std::fs;

use crate::engine::{replace, Engine};
use crate::tools::has_resetprop;

const THERMAL_SERVICES: [&str; 12] = [
    "thermald",
    "vendor.thermald",
    "mi_thermald",
    "thermal",
    "vendor.thermal",
    "thermal-engine",
    "vendor.thermal-engine",
    "thermal_manager",
    "vendor.thermal_manager",
    "thermalserviced",
    "vendor.thermalserviced",
    "thermalloadalgod",
];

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

/// The switches that go with every profile.
pub fn apply_features(e: &mut Engine) {
    doze(e);
    cleanup(e);
    network(e);
    apps(e);
    if e.is_root {
        let on = e.feature("FEATURE_THROTTLE_OFF") != "1";
        throttle(e, on);
    }
    let resolution = e.feature("RESOLUTION");
    if !matches!(resolution.as_str(), "" | "default") {
        set_resolution(e, &resolution);
    }
    let fps = e.feature("PEAK_FPS");
    if !matches!(fps.as_str(), "" | "0") {
        set_peak_fps(e, &fps);
    }
}

// Doze

pub fn doze(e: &mut Engine) -> bool {
    let packages = e.feature("FEATURE_DOZE_WHITELIST");
    whitelist(e, '+', packages.split_whitespace());
    if e.feature("FEATURE_FORCE_DOZE") == "1" {
        e.log("doze: force idle armed (applies on screen off)");
    }
    true
}

/// One call takes any number of packages.
fn whitelist<'a>(e: &mut Engine, sign: char, packages: impl Iterator<Item = &'a str>) {
    let packages: Vec<String> = packages.map(|package| format!("{sign}{package}")).collect();
    if !packages.is_empty() {
        let args = ["deviceidle", "whitelist"].into_iter().chain(packages.iter().map(String::as_str));
        e.start("dumpsys", &args.collect::<Vec<_>>());
    }
}

pub fn doze_force(e: &mut Engine) -> bool {
    e.feature("FEATURE_FORCE_DOZE") != "1" || doze_now(e)
}

pub fn doze_now(e: &mut Engine) -> bool {
    e.tool("dumpsys", &["deviceidle", "force-idle"]);
    e.log("doze: forced idle");
    true
}

pub fn doze_unforce(e: &mut Engine) -> bool {
    e.tool("dumpsys", &["deviceidle", "unforce"])
}

pub fn doze_unlist(e: &mut Engine, packages: &[&str]) -> bool {
    whitelist(e, '-', packages.iter().copied());
    for package in packages {
        e.log(&format!("doze: whitelist -{package}"));
    }
    true
}

pub fn doze_restore(e: &mut Engine) -> bool {
    e.delete_setting("global", "device_idle_constants");
    e.start("dumpsys", &["deviceidle", "unforce"]);
    e.log("doze: restored stock timings");
    true
}

// Power

pub fn set_saver(e: &mut Engine, on: bool) {
    e.put_setting("global", "low_power", if on { "1" } else { "0" });
}

pub fn power_saver(e: &mut Engine, on: bool) -> bool {
    e.cmd(&["settings", "put", "global", "low_power", if on { "1" } else { "0" }])
}

pub fn data_saver(e: &mut Engine, on: bool) -> bool {
    e.cmd(&["netpolicy", "set", "restrict-background", if on { "true" } else { "false" }])
}

/// The vendor's thermal services and the kernel's thermal zones. Only what differs
/// is changed: this runs with every profile.
pub fn throttle(e: &mut Engine, on: bool) -> bool {
    let (from, to) = if on { ("false", "true") } else { ("true", "false") };
    for name in ["sys.thermal.enable", "persist.sys.thermal.enable"] {
        let now = e.property(name);
        // An unset property already means "on".
        if now == from || (!on && now.is_empty()) {
            e.set_property(name, to);
            if e.property(name) != to && has_resetprop() {
                e.tool("resetprop", &[name, to]);
            }
        }
    }
    for service in THERMAL_SERVICES {
        let state = e.property(&format!("init.svc.{service}"));
        match (on, state.as_str()) {
            (true, "stopped") => e.set_property("ctl.start", service),
            (false, "running" | "restarting") => e.set_property("ctl.stop", service),
            _ => {}
        }
    }
    let zones = "/sys/class/thermal";
    for zone in e.list(zones, |name| name.starts_with("thermal_zone")) {
        e.write_if_present(&format!("{zones}/{zone}/mode"), if on { "enabled" } else { "disabled" });
    }
    e.log(if on { "thermal: throttling enabled" } else { "thermal: throttling disabled" });
    true
}

// Cleaning

fn cleanup(e: &mut Engine) {
    let limit = e.feature("FEATURE_PHANTOM_LIMIT");
    if !limit.is_empty() {
        e.put_setting("global", "settings_enable_monitor_phantom_procs", "true");
        e.start("cmd", &["device_config", "put", "activity_manager", "max_phantom_processes", &limit]);
        e.log(&format!("clean: phantom process limit {limit}"));
    }
    if e.feature("FEATURE_DISABLE_LOGS") == "1" {
        for (name, value) in QUIET {
            if e.property(name) != value {
                e.set_property(name, value);
            }
        }
        e.start("logcat", &["-G", "128K"]);
        e.log("clean: debug logging reduced");
    }
}

pub fn phantom_reset(e: &mut Engine) -> bool {
    e.cmd(&["device_config", "delete", "activity_manager", "max_phantom_processes"]);
    e.log("clean: phantom process limit restored");
    true
}

pub fn clean_ram(e: &mut Engine) -> bool {
    e.cmd(&["activity", "kill-all"]);
    e.write("/proc/sys/vm/drop_caches", "3");
    e.write("/proc/sys/vm/compact_memory", "1");
    e.log("clean: RAM reclaimed");
    true
}

pub fn clean_cache(e: &mut Engine) -> bool {
    // `cmd package` can't do this on Android 8.
    e.tool("pm", &["trim-caches", "999G"]);
    if !e.dry_run {
        for folder in
            ["/data/local/tmp", "/data/anr", "/data/tombstones", "/data/dropbox", "/data/system/dropbox"]
        {
            let entries = fs::read_dir(e.path(folder)).into_iter().flatten().flatten();
            // Hidden entries belong to running tools, such as Shizuku's.
            for entry in entries.filter(|entry| !entry.file_name().as_encoded_bytes().starts_with(b".")) {
                // Links are removed, not followed.
                let _ = match entry.file_type() {
                    Ok(kind) if kind.is_dir() => fs::remove_dir_all(entry.path()),
                    _ => fs::remove_file(entry.path()),
                };
            }
        }
    }
    e.log("clean: caches and crash logs trimmed");
    true
}

pub fn clean_logs(e: &mut Engine) -> bool {
    e.tool("logcat", &["-b", "all", "-c"]);
    e.tool("logcat", &["-G", "128K"]);
    e.log("clean: log buffers cleared");
    true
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

// Apps

/// Heavy apps get Android's performance game mode, light ones its battery mode.
pub fn apps(e: &mut Engine) -> bool {
    let heavy = e.feature("FEATURE_HEAVY");
    game_mode(e, "performance", heavy.split_whitespace());
    let light = e.feature("FEATURE_LIGHT");
    game_mode(e, "battery", light.split_whitespace());
    if !heavy.is_empty() {
        e.put_setting("system", "rt_pkg_black_list", &heavy);
    }
    true
}

fn game_mode<'a>(e: &mut Engine, mode: &str, packages: impl Iterator<Item = &'a str>) {
    for package in packages {
        e.start("cmd", &["game", "mode", mode, package]);
        e.log(&format!("apps: {package} -> {mode}"));
    }
}

pub fn apps_standard(e: &mut Engine, packages: &[&str]) -> bool {
    game_mode(e, "standard", packages.iter().copied());
    true
}

pub fn apps_reset(e: &mut Engine) -> bool {
    let packages = format!("{} {}", e.feature("FEATURE_HEAVY"), e.feature("FEATURE_LIGHT"));
    game_mode(e, "standard", packages.split_whitespace());
    e.delete_setting("system", "rt_pkg_black_list");
    e.log("apps: per-app profiles reset");
    true
}

pub fn remove_bloat(e: &mut Engine) -> bool {
    let mut all_removed = true;
    for package in e.feature("FEATURE_BLOAT").split_whitespace() {
        let (removed, output) = e.tool_output("cmd", &["package", "uninstall", "-k", "--user", "0", package]);
        e.print(output.trim_end());
        if removed {
            e.log(&format!("clean: removed {package} for user 0"));
        } else {
            e.log(&format!("clean: could not remove {package} for user 0"));
            all_removed = false;
        }
    }
    all_removed
}

pub fn restore_app(e: &mut Engine, package: &str) -> bool {
    let (restored, output) = e.tool_output("cmd", &["package", "install-existing", "--user", "0", package]);
    e.print(output.trim_end());
    if restored {
        e.log(&format!("clean: restored {package} for user 0"));
    }
    restored
}

// Network and display

fn network(e: &mut Engine) {
    let scan = e.feature("FEATURE_SCAN_ALWAYS");
    if !scan.is_empty() {
        e.put_setting("global", "wifi_scan_always_enabled", &scan);
        e.put_setting("global", "ble_scan_always_enabled", &scan);
    }
    match e.feature("FEATURE_WIFI_SLEEP").as_str() {
        "" => {}
        // Awake while charging.
        "1" => e.put_setting("global", "wifi_sleep_policy", "2"),
        _ => e.put_setting("global", "wifi_sleep_policy", "0"),
    }
}

pub fn set_resolution(e: &mut Engine, name: &str) -> bool {
    let size = match name {
        "default" => {
            e.tool("wm", &["size", "reset"]);
            None
        }
        "low" | "high" | "max" | "16:9" => {
            let (_, output) = e.tool_output("wm", &["size"]);
            let Some((width, height)) = physical_size(&output) else {
                return false;
            };
            Some(match name {
                "low" => (width * 3 / 4, height * 3 / 4),
                "16:9" => (height * 9 / 16, height),
                _ => (width, height),
            })
        }
        _ => return false,
    };
    if let Some((width, height)) = size {
        e.tool("wm", &["size", &format!("{width}x{height}")]);
    }
    if matches!(name, "default" | "high" | "max") {
        e.tool("wm", &["density", "reset"]);
    }
    e.log(&format!("display: resolution {name}"));
    true
}

pub fn physical_size(output: &str) -> Option<(u32, u32)> {
    let size = output.lines().find_map(|line| line.strip_prefix("Physical size: "))?;
    let (width, height) = size.trim().split_once('x')?;
    Some((width.parse().ok()?, height.parse().ok()?))
}

pub fn set_peak_fps(e: &mut Engine, hz: &str) -> bool {
    // While an app rule holds the rate, this is what comes back after it.
    if let Some(held) = held_fps(e) {
        let value = if hz == "0" { UNSET } else { hz };
        return e.dry_run || save_fps(e, &held.hz, [value, value]);
    }
    let value = if hz == "0" { UNSET } else { hz };
    put_fps(e, [value, value]);
    if hz == "0" {
        e.log("display: refresh rate restored");
    } else {
        e.log(&format!("display: refresh capped at {hz} Hz"));
    }
    true
}

// The refresh rate of an app rule

const FPS_KEYS: [&str; 2] = ["peak_refresh_rate", "min_refresh_rate"];
/// What `settings get` prints for a setting that doesn't exist.
const UNSET: &str = "null";

struct HeldFps {
    hz: String,
    before: [String; 2],
}

/// `custom/fps.restore` holds `hz|peak|min`: the rule's rate and the values before it.
/// Android keeps these settings across a reboot, so the file has to last as long.
fn fps_file(e: &Engine) -> std::path::PathBuf {
    e.dir.join("custom/fps.restore")
}

fn held_fps(e: &Engine) -> Option<HeldFps> {
    let text = fs::read_to_string(fps_file(e)).ok()?;
    let mut parts = text.trim().split('|').map(String::from);
    Some(HeldFps { hz: parts.next()?, before: [parts.next()?, parts.next()?] })
}

fn save_fps(e: &Engine, hz: &str, before: [&str; 2]) -> bool {
    replace(&fps_file(e), &format!("{hz}|{}|{}\n", before[0], before[1])).is_ok()
}

fn put_fps(e: &mut Engine, values: [&str; 2]) {
    for (key, value) in FPS_KEYS.into_iter().zip(values) {
        if value == UNSET {
            e.delete_setting("system", key);
        } else {
            e.put_setting("system", key, value);
        }
    }
}

/// Holds the refresh rate that an app rule asks for, or lets go of an earlier one.
pub fn app_fps(e: &mut Engine, hz: Option<u32>) -> bool {
    let Some(hz) = hz.filter(|hz| (30..=240).contains(hz)).map(|hz| hz.to_string()) else {
        return release_fps(e);
    };
    // The features before this may still be setting the user's own rate.
    e.wait_for_tools();
    let Some(before) = users_fps(e) else {
        e.log("display: refresh rate unknown, left alone");
        return false;
    };
    // Saved first, so that it can always be undone.
    if !e.dry_run && !save_fps(e, &hz, [&before[0], &before[1]]) {
        return false;
    }
    put_fps(e, [&hz, &hz]);
    e.log(&format!("display: {hz} Hz for this app"));
    true
}

fn release_fps(e: &mut Engine) -> bool {
    if held_fps(e).is_none() {
        return true;
    }
    let Some(before) = users_fps(e) else {
        return false;
    };
    put_fps(e, [&before[0], &before[1]]);
    e.log("display: refresh rate restored after the app");
    e.dry_run || fs::remove_file(fps_file(e)).is_ok()
}

/// The user's own values: those from before the rule, unless a setting no longer has
/// the rule's rate. Then it was changed in Android's settings, and that choice stays.
fn users_fps(e: &mut Engine) -> Option<[String; 2]> {
    let [peak, min] = FPS_KEYS.map(|key| e.setting("system", key));
    let now = [peak?, min?];
    let Some(HeldFps { hz, before }) = held_fps(e) else {
        return Some(now);
    };
    let is_ours = |value: &String| value.parse::<f32>().ok() == hz.parse().ok();
    let mut own = now.into_iter().zip(before).map(|(now, before)| if is_ours(&now) { before } else { now });
    Some([own.next()?, own.next()?])
}
