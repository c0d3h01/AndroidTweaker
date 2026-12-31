//! Touch, resolution and refresh rate.

use std::fs;

use super::settings::{hold_setting, release_setting};
use crate::engine::{replace, Engine};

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
