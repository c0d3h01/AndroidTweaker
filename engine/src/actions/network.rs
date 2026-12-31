//! Wi-Fi and Bluetooth.

use super::settings::{hold_setting, release_setting};
use crate::engine::Engine;

pub(super) fn network(e: &mut Engine) {
    if e.feature("FEATURE_SCAN_ALWAYS") == "1" {
        scan_always(e, true);
    }
    if e.feature("FEATURE_WIFI_SLEEP") == "1" {
        wifi_awake(e, true);
    }
}

pub fn scan_always(e: &mut Engine, on: bool) -> bool {
    let mut ok = true;
    for key in ["wifi_scan_always_enabled", "ble_scan_always_enabled"] {
        ok &= if on { hold_setting(e, "global", key, "1") } else { release_setting(e, "global", key, "1") };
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
