//! Charging holds.

use std::fs;

use super::{Phone, BATTERY};
use crate::charging;

#[test]
fn charging_follows_heat_and_level() {
    let mut phone = Phone::empty("charging");
    let enabled = format!("{BATTERY}/charging_enabled");
    let suspend = format!("{BATTERY}/input_suspend");
    phone.set(&enabled, "1");
    phone.set(&suspend, "1");
    let tick = |phone: &mut Phone, temp: &str, level: &str| {
        phone.set(&format!("{BATTERY}/temp"), temp);
        phone.set(&format!("{BATTERY}/capacity"), level);
        assert!(charging::apply(&mut phone.e));
        (phone.get(&enabled), phone.get(&suspend))
    };
    let state = |a: &str, b: &str| (a.to_string(), b.to_string());
    assert_eq!(tick(&mut phone, "430", "78"), state("1", "1"));

    phone.feature("FEATURE_TEMP_FUSE", "42");
    assert_eq!(tick(&mut phone, "430", "78"), state("0", "1"));
    assert_eq!(tick(&mut phone, "410", "78"), state("0", "1"));
    assert_eq!(tick(&mut phone, "400", "78"), state("1", "1"));

    phone.feature("FEATURE_TEMP_FUSE", "");
    phone.feature("FEATURE_CHARGE_LIMIT", "80");
    assert_eq!(tick(&mut phone, "300", "80"), state("0", "1"));
    assert_eq!(tick(&mut phone, "300", "79"), state("0", "1"));
    assert!(charging::reset(&mut phone.e));
    assert_eq!((phone.get(&enabled), phone.get(&suspend)), state("1", "1"));

    // A reboot resets the kernel but not the record.
    phone.set(&suspend, "0");
    assert_eq!(tick(&mut phone, "300", "80"), state("0", "1"));
    phone.set(&enabled, "1");
    phone.set(&suspend, "0");
    assert_eq!(tick(&mut phone, "300", "81"), state("0", "1"));
    // This value is neither ours nor the old one, so it stays.
    phone.set(&suspend, "2");
    assert_eq!(tick(&mut phone, "300", "81"), state("0", "2"));
    assert_eq!(tick(&mut phone, "300", "77"), state("1", "2"));
    assert!(!phone.root.join("engine/custom/charge.restore").exists());
}

#[test]
fn vendor_controls_hold_and_release() {
    let cases = [
        ("/sys/devices/platform/google,charger/charge_stop_level", "100", "80"),
        ("/sys/class/qcom-battery/input_suspend", "0", "1"),
        ("/sys/devices/virtual/oplus_chg/battery/mmi_charging_enable", "1", "0"),
        ("/proc/mtk_battery_cmd/current_cmd", "0 0", "0 1"),
    ];
    for (index, (node, normal, held)) in cases.into_iter().enumerate() {
        let mut phone = Phone::empty(&format!("vendor-{index}"));
        phone.feature("FEATURE_CHARGE_LIMIT", "80");
        phone.set(node, normal);
        for (level, value) in [("79", normal), ("80", held), ("79", held), ("78", normal)] {
            phone.set(&format!("{BATTERY}/capacity"), level);
            assert!(charging::apply(&mut phone.e));
            assert_eq!(phone.get(node), value, "{node} at {level}");
        }
        // A standard control is enough on its own.
        phone.set(&format!("{BATTERY}/charging_enabled"), "1");
        phone.set(&format!("{BATTERY}/capacity"), "80");
        assert!(charging::apply(&mut phone.e));
        assert_eq!(phone.get(&format!("{BATTERY}/charging_enabled")), "0");
        assert_eq!(phone.get(node), normal);
    }
}

#[test]
fn a_vendor_control_with_another_value_is_left_alone() {
    let mut phone = Phone::empty("vendor-own");
    let node = "/sys/devices/platform/google,charger/charge_stop_level";
    phone.set(node, "80");
    phone.set(&format!("{BATTERY}/capacity"), "90");
    phone.feature("FEATURE_CHARGE_LIMIT", "85");
    assert!(!charging::apply(&mut phone.e));
    assert_eq!(phone.get(node), "80");
    assert!(!phone.root.join("engine/custom/charge.restore").exists());
}

#[test]
fn a_hold_record_cannot_point_elsewhere() {
    let mut phone = Phone::empty("record");
    phone.set("/proc/secret", "1");
    let outside = phone.at("/proc/secret");
    let sneaky = phone.at("/sys/class/power_supply/../../../proc/secret");
    let record = format!("{}|0|1\n{}|0|1\n", outside.display(), sneaky.display());
    fs::create_dir_all(phone.at("/sys/class/power_supply")).unwrap();
    fs::write(phone.root.join("engine/custom/charge.restore"), record).unwrap();
    assert!(charging::reset(&mut phone.e));
    assert_eq!(phone.get("/proc/secret"), "1");
}
