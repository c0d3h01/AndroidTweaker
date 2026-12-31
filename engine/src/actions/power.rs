//! Doze, battery and data saver, and the phone's heat limits.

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
