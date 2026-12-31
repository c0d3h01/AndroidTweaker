//! What Android does when memory runs low.

use super::settings::{before_key, hold_setting, release_setting};
use crate::engine::Engine;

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

pub(super) fn set_low_memory(e: &mut Engine, choice: &str) {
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
