//! The refresh rate of an app rule.

use std::fs;

use super::Phone;

const PEAK: &str = "peak_refresh_rate";
const MIN: &str = "min_refresh_rate";

/// Applies a profile with the refresh rate of an app rule, or without one.
fn apply_with_fps(phone: &mut Phone, hz: &str) {
    let conf = format!("TWEAK_GROUPS=\"\"\nAPP_FPS={hz}\n");
    fs::write(phone.root.join("engine/custom/balanced.conf"), conf).unwrap();
    assert_eq!(phone.run("apply balanced"), 0);
}

fn rates(phone: &Phone) -> (Option<&str>, Option<&str>) {
    let get = |key: &str| phone.e.settings.get(key).map(String::as_str);
    (get(PEAK), get(MIN))
}

#[test]
fn an_app_rule_gives_back_the_users_refresh_rate() {
    let mut phone = Phone::empty("fps");
    phone.e.settings = [(PEAK.into(), "120.0".into())].into();
    apply_with_fps(&mut phone, "60");
    assert_eq!(rates(&phone), (Some("60"), Some("60")));
    // From one app with a rule to the next.
    apply_with_fps(&mut phone, "90");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
    apply_with_fps(&mut phone, "");
    assert_eq!(rates(&phone), (Some("120.0"), None));
    // Nothing is left to undo.
    phone.calls();
    assert_eq!(phone.run("app-fps-reset"), 0);
    assert!(phone.calls().is_empty());
}

#[test]
fn a_refresh_rate_chosen_in_the_meantime_stays() {
    let mut phone = Phone::empty("fps-user");
    apply_with_fps(&mut phone, "60");
    phone.e.settings.insert(PEAK.into(), "144.0".into());
    // Also when another app with a rule comes in between.
    apply_with_fps(&mut phone, "90");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
    assert_eq!(phone.run("app-fps-reset"), 0);
    assert_eq!(rates(&phone), (Some("144.0"), None));
    assert!(!phone.root.join("engine/custom/fps.restore").exists());
}

#[test]
fn the_apps_own_cap_waits_for_the_rule_to_end() {
    let mut phone = Phone::empty("fps-cap");
    apply_with_fps(&mut phone, "60");
    phone.feature("PEAK_FPS", "90");
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(rates(&phone).0, Some("60"));
    apply_with_fps(&mut phone, "");
    assert_eq!(rates(&phone), (Some("90"), Some("90")));
}

#[test]
fn an_impossible_refresh_rate_is_ignored() {
    let mut phone = Phone::empty("fps-bad");
    for hz in ["1", "9999", "-5", "x"] {
        apply_with_fps(&mut phone, hz);
        assert_eq!(rates(&phone), (None, None));
    }
}
