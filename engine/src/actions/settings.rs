//! Android settings that go back to the user's own value.

use crate::engine::Engine;

/// The user's own value is kept in Android's settings under this name: through Shizuku
/// the engine has no folder that lasts.
pub(super) fn before_key(key: &str) -> String {
    format!("androidtweaker_before_{key}")
}

/// Changes a setting, after saving the value to go back to.
pub fn hold_setting(e: &mut Engine, table: &str, key: &str, value: &str) -> bool {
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
pub fn release_setting(e: &mut Engine, table: &str, key: &str, value: &str) -> bool {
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
