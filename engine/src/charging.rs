//! Charging holds. Only the app's battery monitor asks for them.
//!
//! `custom/charge.restore` lists the held nodes as `path|old|held`, and
//! `custom/charge.reason` says why they are held. Both outlive a reboot; the
//! kernel's values don't.

use std::fs;
use std::io;
use std::path::PathBuf;

use crate::engine::{read, replace, Engine};

const SUPPLY: &str = "/sys/class/power_supply";
/// Nodes that stop charging with 0, on any supply.
const ENABLE: [&str; 4] =
    ["charging_enabled", "charge_enabled", "battery_charging_enabled", "charging_enable"];
/// Nodes that stop charging with 1, on any supply.
const DISABLE: [&str; 2] = ["charge_disable", "input_suspend"];
/// The same, on the supply called `battery`.
const BATTERY_DISABLE: [&str; 2] = ["batt_slate_mode", "battery_input_suspend"];

/// Controls outside the power supplies, as `(node, normal, held)`. Used only when the
/// ones above change nothing. The list follows the module "Advanced Charging Controller";
/// a node with any other value than its normal one is left alone.
const VENDOR: [(&str, &str, &str); 19] = [
    // Xiaomi and other Qualcomm phones
    ("/sys/class/qcom-battery/input_suspend", "0", "1"),
    ("/sys/class/qcom-battery/charging_enabled", "1", "0"),
    ("/sys/class/battchg_ext/input_suspend", "0", "1"),
    ("/sys/class/battchg_ext/charge_disable", "0", "1"),
    // OnePlus, Oppo and Realme
    ("/sys/devices/virtual/oplus_chg/battery/mmi_charging_enable", "1", "0"),
    ("/sys/devices/platform/soc/soc:oplus,chg_intf/oplus_chg/battery/mmi_charging_enable", "1", "0"),
    // Google Pixel. At the current level it stops charging and keeps the charger's
    // power; at a lower one it would run the battery down to that level.
    ("/sys/devices/platform/google,charger/charge_stop_level", "100", LEVEL),
    ("/sys/devices/platform/soc/soc:google,charger/charge_stop_level", "100", LEVEL),
    ("/sys/devices/platform/soc/soc:google,charger/charge_disable", "0", "1"),
    // MediaTek
    ("/proc/mtk_battery_cmd/current_cmd", "0 0", "0 1"),
    ("/sys/devices/platform/mt-battery/disable_charger", "0", "1"),
    // Huawei and Honor
    ("/sys/class/hw_power/charger/charge_data/enable_charger", "1", "0"),
    ("/sys/devices/platform/huawei_charger/enable_charger", "1", "0"),
    // LG
    ("/sys/devices/platform/lge-unified-nodes/charging_enable", "1", "0"),
    ("/sys/devices/platform/lge-unified-nodes/charging_completed", "0", "1"),
    // Asus, Nubia and others
    ("/sys/class/asuslib/charging_suspend_en", "0", "1"),
    ("/sys/kernel/nubia_charge/charger_bypass", "off", "on"),
    ("/sys/class/power_supply/battery/mmi_charging_enable", "1", "0"),
    ("/sys/class/power_supply/battery/op_disable_charge", "0", "1"),
];
/// Stands for the battery's level.
const LEVEL: &str = "level";

struct Held {
    path: String,
    old: String,
    held: String,
}

fn restore_file(e: &Engine) -> PathBuf {
    e.dir.join("custom/charge.restore")
}

fn reason_file(e: &Engine) -> PathBuf {
    e.dir.join("custom/charge.reason")
}

fn held_nodes(e: &Engine) -> Vec<Held> {
    let folder = format!("{}/", e.path(SUPPLY));
    fs::read_to_string(restore_file(e))
        .unwrap_or_default()
        .lines()
        .filter_map(|line| {
            let mut parts = line.split('|');
            let (path, old, held) = (parts.next()?, parts.next()?, parts.next()?);
            // The file is in the app's folder; it must not lead to any other node.
            let is_supply = path.starts_with(&folder) && !path.contains("/../");
            let is_vendor = || VENDOR.iter().any(|(node, ..)| e.path(node) == path);
            (is_supply || is_vendor()).then(|| Held { path: path.into(), old: old.into(), held: held.into() })
        })
        .collect()
}

fn save(e: &Engine, nodes: &[Held]) -> io::Result<()> {
    let text: String = nodes.iter().map(|n| format!("{}|{}|{}\n", n.path, n.old, n.held)).collect();
    replace(&restore_file(e), &text)
}

/// The node without the test prefix, as [`Engine::write`] expects it.
fn node<'a>(e: &Engine, path: &'a str) -> &'a str {
    &path[e.sys.len()..]
}

pub fn apply(e: &mut Engine) -> bool {
    let previous = fs::read_to_string(reason_file(e)).unwrap_or_default();
    let previous = previous.trim();
    let limit: Option<i32> = e.feature("FEATURE_CHARGE_LIMIT").parse().ok();
    let fuse: Option<i32> = e.feature("FEATURE_TEMP_FUSE").parse().ok();
    let number = |name: &str| e.read(&format!("{SUPPLY}/battery/{name}")).and_then(|v| v.parse::<i32>().ok());

    let mut reason = None;
    if let Some(fuse) = fuse {
        // Tenths of a degree. Charging resumes 2 degrees below the limit.
        match number("temp").filter(|t| *t >= 0) {
            Some(t) if t >= fuse * 10 || (previous == "fuse" && t > fuse * 10 - 20) => reason = Some("fuse"),
            None if previous == "fuse" => return true,
            _ => {}
        }
    }
    if reason.is_none() && e.feature("FEATURE_CHARGE_BYPASS") == "1" {
        reason = Some("bypass");
    }
    if let (None, Some(limit)) = (reason, limit) {
        match number("capacity") {
            Some(level) if level >= limit || (previous == "limit" && level > limit - 2) => {
                reason = Some("limit")
            }
            Some(_) => {}
            None => return true,
        }
    }

    let Some(reason) = reason else {
        return reset(e);
    };
    if !hold(e) {
        return false;
    }
    if reason != previous && !e.dry_run {
        if replace(&reason_file(e), &format!("{reason}\n")).is_err() {
            return false;
        }
        e.log(&format!("charge: held by {reason}"));
    }
    true
}

fn hold(e: &mut Engine) -> bool {
    let nodes = held_nodes(e);
    if !nodes.is_empty() {
        return renew(e, &nodes);
    }
    let mut found = Vec::new();
    for supply in e.list(SUPPLY, |_| true) {
        let stops = ENABLE.iter().map(|n| (n, "0")).chain(DISABLE.iter().map(|n| (n, "1")));
        let battery = BATTERY_DISABLE.iter().map(|n| (n, "1")).filter(|_| supply == "battery");
        for (name, held) in stops.chain(battery) {
            let path = e.path(&format!("{SUPPLY}/{supply}/{name}"));
            if let Some(old) = read(&path).ok().filter(|old| (old == "0" || old == "1") && old != held) {
                found.push(Held { path, old, held: held.into() });
            }
        }
    }
    if start(e, &found) || start(e, &vendor_nodes(e)) {
        return true;
    }
    let _ = fs::remove_file(restore_file(e));
    e.log("charge: no supported charging control changed");
    false
}

fn vendor_nodes(e: &Engine) -> Vec<Held> {
    let level = e.read(&format!("{SUPPLY}/battery/capacity")).and_then(|level| level.parse::<u32>().ok());
    let found = VENDOR.iter().filter_map(|&(node, old, held)| {
        // 100 is the normal value and would hold nothing.
        let held = if held == LEVEL { level?.clamp(1, 99).to_string() } else { held.into() };
        (e.read(node)? == old).then(|| Held { path: e.path(node), old: old.into(), held })
    });
    found.collect()
}

/// True if at least one node changed.
fn start(e: &mut Engine, nodes: &[Held]) -> bool {
    // Saved first, so that a hold can always be undone.
    if nodes.is_empty() || (!e.dry_run && save(e, nodes).is_err()) {
        return false;
    }
    let mut any = false;
    for n in nodes {
        any |= e.write(node(e, &n.path), &n.held);
    }
    any
}

/// A reboot or a driver can put a held node back. Values that are neither ours nor
/// the old one belong to something else.
fn renew(e: &mut Engine, nodes: &[Held]) -> bool {
    let mut ok = true;
    for n in nodes {
        if read(&n.path).is_ok_and(|now| now == n.old) {
            ok &= e.write(node(e, &n.path), &n.held);
        }
    }
    ok
}

pub fn reset(e: &mut Engine) -> bool {
    if e.dry_run {
        return true;
    }
    let mut left = Vec::new();
    for n in held_nodes(e) {
        let undone = match read(&n.path) {
            Ok(now) => now != n.held || e.write(node(e, &n.path), &n.old),
            Err(error) => error.kind() == io::ErrorKind::NotFound,
        };
        if !undone {
            left.push(n);
        }
    }
    if !left.is_empty() {
        // Tried again on the next tick.
        let _ = save(e, &left);
        return false;
    }
    let _ = fs::remove_file(restore_file(e));
    let _ = fs::remove_file(reason_file(e));
    true
}
