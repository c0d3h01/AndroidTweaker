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
    let low_memory = e.feature("FEATURE_LOW_MEMORY");
    if !low_memory.is_empty() {
        set_low_memory(e, &low_memory);
    }
    apps(e);
    // A switch that is off leaves the phone alone. Turning it off runs its own undo command.
    if e.is_root && e.feature("FEATURE_THROTTLE_OFF") == "1" {
        throttle(e, false);
    }
    if e.feature("FEATURE_DOUBLE_TAP") == "1" {
        double_tap(e, true);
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

/// `custom/thermal.restore` names the services and zones that were stopped, one per line.
/// Vendors leave some zones off, and those have to stay off.
fn thermal_file(e: &Engine) -> std::path::PathBuf {
    e.dir.join("custom/thermal.restore")
}

/// The vendor's thermal services and the kernel's thermal zones.
pub fn throttle(e: &mut Engine, on: bool) -> bool {
    set_throttle(e, on, true)
}

/// Gaming stops only the vendor's services, which slow a phone down when it feels warm.
/// The kernel's zones stay: they also shut an overheating phone down.
pub fn gaming_throttle(e: &mut Engine, on: bool) {
    // With the switch off, a record means that Gaming ran before.
    let is_ours = e.feature("FEATURE_THROTTLE_OFF") != "1" && thermal_file(e).exists();
    if !on {
        set_throttle(e, false, false);
    } else if is_ours {
        set_throttle(e, true, true);
    }
}

/// Only what differs is changed: this runs with every profile.
fn set_throttle(e: &mut Engine, on: bool, with_kernel: bool) -> bool {
    let record = fs::read_to_string(thermal_file(e)).ok();
    let mut stopped: Vec<String> = record.iter().flat_map(|text| text.lines()).map(String::from).collect();
    // Versions before 19 kept no record.
    let ours = |name: &str| record.as_ref().is_none_or(|text| text.lines().any(|line| line == name));
    let zones = "/sys/class/thermal";
    let zone_names = e.list(zones, |name| with_kernel && name.starts_with("thermal_zone"));
    if !on {
        let services = THERMAL_SERVICES
            .iter()
            .filter(|name| {
                matches!(e.property(&format!("init.svc.{name}")).as_str(), "running" | "restarting")
            })
            .map(|name| name.to_string());
        let enabled = zone_names
            .iter()
            .filter(|zone| e.read(&format!("{zones}/{zone}/mode")).is_some_and(|mode| mode == "enabled"))
            .cloned();
        for name in services.chain(enabled).collect::<Vec<_>>() {
            if !stopped.contains(&name) {
                stopped.push(name);
            }
        }
        // Saved first, so that it can always be undone.
        let text: String = stopped.iter().map(|name| format!("{name}\n")).collect();
        if !e.dry_run && replace(&thermal_file(e), &text).is_err() {
            e.log("thermal: state could not be saved, left alone");
            return false;
        }
    }
    let (from, to) = if on { ("false", "true") } else { ("true", "false") };
    let switches = ["sys.thermal.enable", "persist.sys.thermal.enable"];
    for name in switches.into_iter().filter(|_| with_kernel) {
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
            (true, "stopped") if ours(service) => e.set_property("ctl.start", service),
            (false, "running" | "restarting") => e.set_property("ctl.stop", service),
            _ => {}
        }
    }
    for zone in zone_names.iter().filter(|zone| !on || ours(zone)) {
        e.write_if_present(&format!("{zones}/{zone}/mode"), if on { "enabled" } else { "disabled" });
    }
    if on && !e.dry_run {
        let _ = fs::remove_file(thermal_file(e));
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
        for folder in ["/data/anr", "/data/tombstones", "/data/dropbox", "/data/system/dropbox"] {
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
    }
    e.log("clean: caches and crash logs trimmed");
    true
}

/// Tells the storage which blocks are free. Android does this too, when idle and charging.
pub fn trim(e: &mut Engine) -> bool {
    e.start("fstrim", &["/cache"]);
    let ok = e.tool("fstrim", &["/data"]);
    e.log(if ok { "clean: storage trimmed" } else { "clean: storage could not be trimmed" });
    ok
}

pub fn clean_logs(e: &mut Engine) -> bool {
    e.tool("logcat", &["-b", "all", "-c"]);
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
    let mut ok = game_mode(e, "performance", heavy.split_whitespace());
    let light = e.feature("FEATURE_LIGHT");
    ok &= game_mode(e, "battery", light.split_whitespace());
    // Versions before 21 wrote the list here too, where it had no use.
    if !heavy.is_empty() && e.setting("system", "rt_pkg_black_list").as_ref() == Some(&heavy) {
        e.delete_setting("system", "rt_pkg_black_list");
    }
    ok
}

/// Android refuses a mode that the app doesn't support, which is most apps that aren't games.
fn game_mode<'a>(e: &mut Engine, mode: &str, packages: impl Iterator<Item = &'a str>) -> bool {
    let mut ok = true;
    for package in packages {
        let (set, _) = e.tool_output("cmd", &["game", "mode", mode, package]);
        let result = if set { "->" } else { "doesn't support" };
        e.log(&format!("apps: {package} {result} {mode}"));
        ok &= set;
    }
    ok
}

pub fn apps_standard(e: &mut Engine, packages: &[&str]) -> bool {
    game_mode(e, "standard", packages.iter().copied());
    if e.feature("FEATURE_HEAVY").is_empty() {
        e.delete_setting("system", "rt_pkg_black_list");
    }
    true
}

pub fn remove_bloat(e: &mut Engine) -> bool {
    let mut all_removed = true;
    for package in e.feature("FEATURE_BLOAT").split_whitespace() {
        let (removed, output) = e.tool_output("cmd", &["package", "uninstall", "-k", "--user", "0", package]);
        e.print(output.trim_end());
        if removed {
            e.log(&format!("clean: removed {package} for user 0"));
        } else if output.contains("not installed for") {
            e.log(&format!("clean: {package} was already removed"));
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
    if e.feature("FEATURE_SCAN_ALWAYS") == "1" {
        scan_always(e, true);
    }
    if e.feature("FEATURE_WIFI_SLEEP") == "1" {
        wifi_awake(e, true);
    }
}

/// The user's own value is kept in Android's settings under this name: through Shizuku
/// the engine has no folder that lasts.
fn before_key(key: &str) -> String {
    format!("androidtweaker_before_{key}")
}

/// Changes a setting, after saving the value to go back to.
fn hold_setting(e: &mut Engine, table: &str, key: &str, value: &str) -> bool {
    let record = before_key(key);
    let saved = match e.setting("global", &record).as_deref() {
        Some("null") => e.setting(table, key).is_some_and(|before| {
            // "null" would read as no record.
            let before = if before == "null" { "unset" } else { before.as_str() };
            e.put_setting("global", &record, before);
            e.wait_for_tools();
            e.dry_run || e.setting("global", &record).as_deref() == Some(before)
        }),
        other => other.is_some(),
    };
    if !saved {
        e.log(&format!("settings: {key} could not be saved, left alone"));
        return false;
    }
    e.put_setting(table, key, value);
    true
}

/// Puts the user's value back, unless something else changed it in the meantime.
fn release_setting(e: &mut Engine, table: &str, key: &str, value: &str) -> bool {
    let record = before_key(key);
    let (Some(before), Some(now)) = (e.setting("global", &record), e.setting(table, key)) else {
        return false;
    };
    if now == value {
        match before.as_str() {
            "unset" => e.delete_setting(table, key),
            // Versions before 19 kept no record.
            "null" => e.put_setting(table, key, "0"),
            before => e.put_setting(table, key, before),
        }
        e.wait_for_tools();
        let wanted = match before.as_str() {
            "unset" => "null",
            "null" => "0",
            before => before,
        };
        // The record stays until the value is back, so that it can be tried again.
        if !e.dry_run && e.setting(table, key).as_deref() != Some(wanted) {
            return false;
        }
    }
    if before != "null" {
        e.delete_setting("global", &record);
    }
    true
}

pub fn scan_always(e: &mut Engine, on: bool) -> bool {
    let mut ok = true;
    for key in ["wifi_scan_always_enabled", "ble_scan_always_enabled"] {
        ok &= if on { hold_setting(e, "global", key, "1") } else { release_setting(e, "global", key, "1") };
    }
    ok
}

// Low memory

/// Android 12L and newer read these overrides for `lmkd`, which ends apps when memory runs
/// low, and use them at once. With them, Google's default.
///
/// `thrashing_limit`: how much apps may reload from storage before one is ended, in percent.
/// `swap_free_low_percentage`: how little free swap counts as low.
const LMKD: &str = "lmkd_native";
const LMKD_KEYS: [(&str, u32); 2] = [("thrashing_limit", 100), ("swap_free_low_percentage", 10)];

/// Twice or half the phone's own value, so that it suits its amount of memory.
fn low_memory_value(key: &str, own: u32, keep_apps: bool) -> String {
    let own = own.min(1000);
    let value = if keep_apps == (key == "thrashing_limit") { own * 2 } else { own.div_ceil(2) };
    // More than half would count healthy swap as low.
    if key == "thrashing_limit" { value } else { value.min(own.max(50)) }.to_string()
}

/// The value from before the first change.
fn own_low_memory(e: &mut Engine, key: &str, default: u32) -> Option<u32> {
    let mut own = e.setting("global", &before_key(key))?;
    if own == "null" {
        own = e.setting(LMKD, key)?;
    }
    let low_ram = key == "thrashing_limit" && e.property("ro.config.low_ram") == "true";
    let vendor = e.property(&format!("ro.lmk.{key}"));
    Some(own.parse().or_else(|_| vendor.parse()).unwrap_or(if low_ram { 30 } else { default }))
}

fn set_low_memory(e: &mut Engine, choice: &str) {
    let service = e.read("/system/etc/init/lmkd.rc").unwrap_or_default();
    let is_on = |value: String| matches!(value.as_str(), "true" | "1");
    // Phones that go by fixed levels of free memory ignore both values.
    let by_levels =
        is_on(e.property("ro.lmk.use_minfree_levels")) && !is_on(e.property("ro.lmk.use_new_strategy"));
    if by_levels || !LMKD_KEYS.iter().all(|(key, _)| service.contains(&format!("{LMKD}.{key}="))) {
        e.log("memory: this phone has no controls for low memory");
        return;
    }
    for (key, default) in LMKD_KEYS {
        if let Some(own) = own_low_memory(e, key, default) {
            hold_setting(e, LMKD, key, &low_memory_value(key, own, choice == "keep"));
        }
    }
    e.log(&format!("memory: when it runs low, {choice}"));
}

pub fn low_memory_default(e: &mut Engine) -> bool {
    let mut ok = true;
    for (key, default) in LMKD_KEYS {
        match e.setting("global", &before_key(key)).as_deref() {
            Some("null") => continue,
            Some(_) => {}
            None => {
                ok = false;
                continue;
            }
        }
        let (Some(own), Some(now)) = (own_low_memory(e, key, default), e.setting(LMKD, key)) else {
            ok = false;
            continue;
        };
        // Either choice may still be in place.
        let ours = [true, false].map(|keep| low_memory_value(key, own, keep)).contains(&now);
        ok &= release_setting(e, LMKD, key, if ours { &now } else { "" });
    }
    ok
}

/// 1 keeps Wi-Fi awake while charging.
pub fn wifi_awake(e: &mut Engine, on: bool) -> bool {
    if on {
        hold_setting(e, "global", "wifi_sleep_policy", "1")
    } else {
        release_setting(e, "global", "wifi_sleep_policy", "1")
    }
}

/// Through Android's own setting, and through the touch panel on kernels that Android
/// doesn't know about.
pub fn double_tap(e: &mut Engine, on: bool) -> bool {
    if e.is_root {
        for node in ["/sys/touchpanel/double_tap", "/proc/tp_gesture"] {
            let value = if on { Some("1".into()) } else { e.original(node) };
            e.write_if_present(node, &value.unwrap_or_default());
        }
    }
    let key = "double_tap_to_wake";
    if on {
        hold_setting(e, "secure", key, "1")
    } else {
        release_setting(e, "secure", key, "1")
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
