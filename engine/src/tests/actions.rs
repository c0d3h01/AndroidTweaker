//! The feature switches and Android's own commands.

use std::fs;

use super::Phone;
use crate::engine::Counts;

fn calls_of(command: &str, features: &[(&str, &str)]) -> Vec<String> {
    let mut phone = Phone::empty(&command.replace([' ', ':'], "-"));
    for (name, value) in features {
        phone.feature(name, value);
    }
    assert_eq!(phone.run(command), 0, "{command}");
    phone.calls()
}

#[test]
fn actions_call_the_right_tools() {
    let cases: [(&str, &[&str]); 12] = [
        ("clean trim", &["fstrim /cache", "fstrim /data"]),
        ("doze now", &["dumpsys deviceidle force-idle"]),
        ("doze force", &[]),
        ("doze unlist a.b c.d", &["dumpsys deviceidle whitelist -a.b -c.d"]),
        (
            "apps-standard a.b",
            &["cmd game mode standard a.b", "cmd settings delete system rt_pkg_black_list"],
        ),
        ("phantom-reset", &["cmd device_config delete activity_manager max_phantom_processes"]),
        ("bg-kill", &["cmd activity kill-all"]),
        ("power-save on", &["cmd settings put global low_power 1"]),
        ("datasaver off", &["cmd netpolicy set restrict-background false"]),
        ("restore a.b", &["cmd package install-existing --user 0 a.b"]),
        (
            "fps 0",
            &["cmd settings delete system peak_refresh_rate", "cmd settings delete system min_refresh_rate"],
        ),
        ("resolution default", &["wm size reset"]),
    ];
    for (command, expected) in cases {
        assert_eq!(calls_of(command, &[]), expected, "{command}");
    }
    let bloat = calls_of("bloat", &[("FEATURE_BLOAT", "a.b c.d")]);
    assert_eq!(bloat, ["cmd package uninstall -k --user 0 a.b", "cmd package uninstall -k --user 0 c.d"]);
}

#[test]
fn features_become_settings() {
    let features = [
        ("FEATURE_DOZE_WHITELIST", "a.b c.d"),
        ("FEATURE_PHANTOM_LIMIT", "64"),
        ("FEATURE_WIFI_SLEEP", "1"),
        ("FEATURE_SCAN_ALWAYS", "1"),
        ("FEATURE_DOUBLE_TAP", "1"),
        ("FEATURE_HEAVY", "g.one g.two"),
        ("FEATURE_LIGHT", "l.one"),
        ("PEAK_FPS", "90"),
    ];
    let expected = [
        "dumpsys deviceidle whitelist +a.b +c.d",
        "cmd settings put global settings_enable_monitor_phantom_procs true",
        "cmd device_config put activity_manager max_phantom_processes 64",
        "cmd settings put global androidtweaker_before_wifi_scan_always_enabled unset",
        "cmd settings put global wifi_scan_always_enabled 1",
        "cmd settings put global androidtweaker_before_ble_scan_always_enabled unset",
        "cmd settings put global ble_scan_always_enabled 1",
        "cmd settings put global androidtweaker_before_wifi_sleep_policy unset",
        "cmd settings put global wifi_sleep_policy 1",
        "cmd game mode performance g.one",
        "cmd game mode performance g.two",
        "cmd game mode battery l.one",
        "cmd settings put global androidtweaker_before_double_tap_to_wake unset",
        "cmd settings put secure double_tap_to_wake 1",
        "cmd settings put system peak_refresh_rate 90",
        "cmd settings put system min_refresh_rate 90",
    ];
    assert_eq!(calls_of("feature", &features), expected);
}

const LMKD_RC: &str = "on property:persist.device_config.lmkd_native.thrashing_limit=*
on property:persist.device_config.lmkd_native.swap_free_low_percentage=*";

#[test]
fn low_memory_choices_start_from_the_phones_own_values() {
    let mut phone = Phone::empty("lmkd");
    phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
    phone.e.properties.insert("ro.lmk.thrashing_limit".into(), "60".into());
    phone.e.settings.insert("swap_free_low_percentage".into(), "20".into());
    let before = phone.e.settings.clone();
    // Applied again and switched over, it must not build on its own numbers.
    for (choice, thrashing, swap) in [("keep", "120", "10"), ("keep", "120", "10"), ("free", "30", "40")] {
        phone.feature("FEATURE_LOW_MEMORY", choice);
        phone.run("feature");
        assert_eq!(phone.e.settings["thrashing_limit"], thrashing, "{choice}");
        assert_eq!(phone.e.settings["swap_free_low_percentage"], swap, "{choice}");
    }
    assert!(phone.calls().contains(&"cmd device_config put lmkd_native thrashing_limit 30".to_string()));
    assert_eq!(phone.run("low-memory default"), 0);
    assert_eq!(phone.e.settings, before);
    assert!(phone.calls().contains(&"cmd device_config delete lmkd_native thrashing_limit".to_string()));

    // Nothing is held any more, so there is nothing to undo.
    assert_eq!(phone.run("low-memory default"), 0);
    assert_eq!(phone.calls(), [""; 0]);
}

#[test]
fn a_low_memory_value_that_android_changed_since_stays() {
    let mut phone = Phone::empty("lmkd-changed");
    phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
    phone.feature("FEATURE_LOW_MEMORY", "free");
    phone.run("feature");
    phone.e.settings.insert("thrashing_limit".into(), "77".into());
    phone.run("low-memory default");
    let left: Vec<_> = phone.e.settings.iter().map(|(key, value)| format!("{key}={value}")).collect();
    assert_eq!(left, ["thrashing_limit=77"]);
}

#[test]
fn phones_without_these_low_memory_controls_are_left_alone() {
    let old = Phone::empty("lmkd-old");
    let levels = |property: &str| {
        let mut phone = Phone::empty("lmkd-levels");
        phone.set("/system/etc/init/lmkd.rc", LMKD_RC);
        phone.e.properties.insert("ro.lmk.use_minfree_levels".into(), property.into());
        phone
    };
    for mut phone in [old, levels("true"), levels("1")] {
        phone.feature("FEATURE_LOW_MEMORY", "keep");
        assert_eq!(phone.run("feature"), 0);
        assert_eq!(phone.calls(), [""; 0]);
    }
}

#[test]
fn throttling_goes_off_and_comes_back() {
    let mut phone = Phone::empty("throttle");
    let zone = "/sys/class/thermal/thermal_zone0/mode";
    phone.set(zone, "enabled");
    phone.e.properties.insert("init.svc.mi_thermald".into(), "running".into());

    // Nothing is off, so there is nothing to undo.
    phone.e.properties.insert("init.svc.thermald".into(), "running".into());
    phone.run("throttle on");
    assert_eq!(phone.calls(), [""; 0]);

    phone.run("throttle off");
    let off = [
        "setprop sys.thermal.enable false",
        "setprop persist.sys.thermal.enable false",
        "setprop ctl.stop thermald",
        "setprop ctl.stop mi_thermald",
    ];
    assert_eq!(phone.calls(), off);
    assert_eq!(phone.get(zone), "disabled");

    phone.e.properties.insert("init.svc.mi_thermald".into(), "stopped".into());
    phone.run("throttle on");
    let on = [
        "setprop sys.thermal.enable true",
        "setprop persist.sys.thermal.enable true",
        "setprop ctl.start mi_thermald",
    ];
    assert_eq!(phone.calls(), on);
    assert_eq!(phone.get(zone), "enabled");
}

#[test]
fn switches_that_are_off_change_nothing() {
    let mut phone = Phone::empty("off");
    phone.set("/sys/class/thermal/thermal_zone0/mode", "disabled");
    phone.e.properties.insert("init.svc.thermald".into(), "stopped".into());
    for name in ["FEATURE_SCAN_ALWAYS", "FEATURE_WIFI_SLEEP", "FEATURE_THROTTLE_OFF", "FEATURE_DISABLE_LOGS"]
    {
        phone.feature(name, "0");
    }
    assert_eq!(phone.run("feature"), 0);
    assert_eq!(phone.calls(), [""; 0]);
    assert_eq!(phone.get("/sys/class/thermal/thermal_zone0/mode"), "disabled");
}

#[test]
fn network_settings_return_to_the_users_own() {
    let mut phone = Phone::empty("network");
    phone.e.settings.insert("wifi_scan_always_enabled".into(), "1".into());
    phone.e.settings.insert("wifi_sleep_policy".into(), "2".into());
    let before = phone.e.settings.clone();
    phone.feature("FEATURE_SCAN_ALWAYS", "1");
    phone.feature("FEATURE_WIFI_SLEEP", "1");
    // Every profile repeats it, and the record has to survive that.
    phone.run("feature");
    phone.run("feature");
    assert_eq!(phone.e.settings["ble_scan_always_enabled"], "1");
    assert_eq!(phone.e.settings["wifi_sleep_policy"], "1");
    assert_eq!((phone.run("scan off"), phone.run("wifi-awake off")), (0, 0));
    assert_eq!(phone.e.settings, before);

    // Chosen by the user while the switch was on.
    phone.run("feature");
    phone.e.settings.insert("wifi_sleep_policy".into(), "0".into());
    phone.run("scan off");
    phone.run("wifi-awake off");
    assert_eq!(phone.e.settings["wifi_sleep_policy"], "0");

    // Turned on by a version that kept no record.
    phone.e.settings.insert("ble_scan_always_enabled".into(), "1".into());
    phone.run("scan off");
    assert_eq!(phone.e.settings["ble_scan_always_enabled"], "0");
}

#[test]
fn double_tap_returns_to_the_users_own() {
    let mut phone = Phone::empty("double-tap");
    let node = "/sys/touchpanel/double_tap";
    phone.set(node, "0");
    phone.e.settings.insert("double_tap_to_wake".into(), "0".into());
    let before = phone.e.settings.clone();
    phone.feature("FEATURE_DOUBLE_TAP", "1");
    phone.run("feature");
    phone.run("feature");
    assert_eq!((phone.get(node), phone.e.settings["double_tap_to_wake"].as_str()), ("1".into(), "1"));
    assert_eq!(phone.run("double-tap off"), 0);
    assert_eq!((phone.get(node), &phone.e.settings), ("0".into(), &before));
}

#[test]
fn a_refused_mode_is_logged_with_androids_reason() {
    let mut phone = Phone::empty("refused-mode");
    phone.feature("FEATURE_HEAVY", "g.one g.two");
    let reason = "Game mode: performance not supported by g.one\n";
    phone.e.answers.insert("cmd game mode performance g.one".into(), (false, reason.into()));
    assert_eq!(phone.run("apps"), 1);
    let log = phone.e.take_log();
    assert!(log.contains(&format!("apps: g.one not in performance mode: {reason}")), "{log}");
    assert!(log.contains("apps: g.two -> performance"), "{log}");
}

#[test]
fn a_lower_resolution_counts_only_when_the_phone_keeps_it() {
    // The battery mode is the game's own, and doesn't count.
    let configs = |scale: &str| {
        let modes = format!("3=[Game Mode:3,Scaling:0.7,Fps:], 4=[Game Mode:4,Scaling:{scale},Fps:]");
        (true, format!("[Name:g.one Modes: {{{modes}}}]"))
    };
    for (scale, code, last) in [("0.7", 0, "list-configs g.one"), ("-1.0", 1, "mode standard g.one")] {
        let mut phone = Phone::empty(&format!("scaled{scale}"));
        phone.feature("FEATURE_HEAVY", "g.one");
        phone.feature("FEATURE_SCALED", "g.one");
        phone.e.answers.insert("cmd game list-configs g.one".into(), configs(scale));
        assert_eq!(phone.run("apps"), code, "{scale}");
        let calls = phone.calls();
        assert_eq!(calls[0], "cmd game set --downscale 0.7 g.one");
        assert_eq!(calls.last().unwrap(), &format!("cmd game {last}"));
    }
}

#[test]
fn the_full_resolution_comes_back_with_the_chosen_mode() {
    let calls =
        calls_of("apps-unscale g.one l.one x.one", &[("FEATURE_HEAVY", "g.one"), ("FEATURE_LIGHT", "l.one")]);
    let expected = [
        "set --downscale disable g.one",
        "mode standard g.one",
        "mode performance g.one",
        "set --downscale disable l.one",
        "mode standard l.one",
        "mode battery l.one",
        "set --downscale disable x.one",
        "mode standard x.one",
    ];
    assert_eq!(calls, expected.map(|call| format!("cmd game {call}")));
}

#[test]
fn app_modes_ask_android_and_older_versions_too() {
    let mut phone = Phone::empty("app-modes");
    phone.feature("FEATURE_HEAVY", "g.new g.old");
    let listed = "g.new current mode: standard, available game modes: [standard,custom]";
    phone.e.answers.insert("cmd game list-modes g.new".into(), (true, format!("{listed}\n")));
    phone.e.answers.insert("cmd game list-modes g.old".into(), (false, "Unknown command: list-modes".into()));
    phone.run("app-modes");
    assert_eq!(phone.e.take_output(), format!("mode g.new {listed}\nmode g.old current mode: performance\n"));
    assert_eq!(phone.e.take_log(), "");
}

#[test]
fn an_unused_app_list_is_cleaned_up() {
    let mut phone = Phone::empty("old-list");
    phone.feature("FEATURE_HEAVY", "g.one");
    phone.e.settings.insert("rt_pkg_black_list".into(), "g.one".into());
    phone.run("apps");
    assert!(!phone.e.settings.contains_key("rt_pkg_black_list"));
    phone.e.settings.insert("rt_pkg_black_list".into(), "other".into());
    phone.run("apps");
    assert_eq!(phone.e.settings["rt_pkg_black_list"], "other");
}

#[test]
fn only_what_was_stopped_comes_back() {
    let mut phone = Phone::empty("thermal-record");
    let mode = |zone: u8| format!("/sys/class/thermal/thermal_zone{zone}/mode");
    phone.set(&mode(0), "enabled");
    phone.set(&mode(1), "disabled");
    phone.e.properties.insert("init.svc.thermald".into(), "stopped".into());
    phone.e.properties.insert("init.svc.thermal".into(), "running".into());
    // Every profile repeats it, and the record has to survive that.
    phone.run("throttle off");
    phone.e.properties.insert("init.svc.thermal".into(), "stopped".into());
    phone.run("throttle off");
    phone.calls();
    phone.run("throttle on");
    assert_eq!((phone.get(&mode(0)), phone.get(&mode(1))), ("enabled".into(), "disabled".into()));
    let calls = phone.calls();
    assert!(calls.contains(&"setprop ctl.start thermal".to_string()));
    assert!(!calls.contains(&"setprop ctl.start thermald".to_string()));
}

#[test]
fn debug_logging_comes_back() {
    let mut phone = Phone::empty("logs");
    phone.e.properties.insert("persist.traced.enable".into(), "1".into());
    phone.e.properties.insert("dalvik.vm.minidebuginfo".into(), "false".into());
    phone.feature("FEATURE_DISABLE_LOGS", "1");
    phone.run("feature");
    phone.run("feature");
    assert_eq!(phone.e.property("persist.traced.enable"), "0");
    phone.run("logs-restore");
    assert_eq!(phone.e.property("persist.traced.enable"), "1");
    assert_eq!(phone.e.property("persist.vendor.ssr.enable_ramdumps"), "");
    // It was already off before.
    assert_eq!(phone.e.property("dalvik.vm.minidebuginfo"), "false");
}

#[test]
fn cleaning_keeps_folders_and_hidden_files() {
    let mut phone = Phone::empty("clean");
    phone.set("/data/anr/trace", "x");
    phone.set("/data/anr/.hidden", "x");
    phone.set("/data/local/tmp/folder/file", "x");
    phone.set("/data/local/tmp/.shizuku", "x");
    phone.set("/data/important", "x");
    std::os::unix::fs::symlink(phone.at("/data"), phone.at("/data/anr/link")).unwrap();
    assert_eq!(phone.run("clean cache"), 0);
    let left = |folder: &str| fs::read_dir(phone.at(folder)).unwrap().count();
    assert_eq!((left("/data/anr"), left("/data/local/tmp")), (1, 2));
    assert!(phone.at("/data/important").exists());
}

#[test]
fn unknown_commands_change_nothing() {
    let mut phone = Phone::full("unknown");
    for command in ["", "apply", "apply turbo", "throttle", "power-save maybe", "charge now"] {
        assert_eq!(phone.run(command), 1, "{command}");
    }
    assert_eq!(phone.run("stock restore"), 2);
    assert_eq!(phone.e.counts, Counts::default());
    assert_eq!(phone.calls(), [""; 0]);
}

#[test]
fn display_sizes() {
    let size = crate::actions::physical_size("Physical size: 1080x2400\nOverride size: 810x1800\n");
    assert_eq!(size, Some((1080, 2400)));
    assert_eq!(crate::actions::physical_size("error"), None);
}

#[test]
fn the_app_and_the_log_get_the_result() {
    let mut phone = Phone::full("output");
    phone.run("apply balanced");
    phone.e.finish();
    let log = phone.log();
    assert!(log.starts_with("notify: applying : balanced\n"), "{log}");
    assert!(log.ends_with("notify: Applied : balanced\n"));
    assert!(log.contains("/proc/sys/vm/swappiness 7 -> 100\n"));
}

#[test]
fn drain_lists_apps_with_a_uid_of_their_own() {
    let mut phone = Phone::empty("drain");
    let statistics = "9,0,i,vers,36,221,A,B
9,0,i,uid,1000,android
9,0,i,uid,10123,com.browser
9,0,i,uid,10124,com.shared.one
9,0,i,uid,10124,com.shared.two
9,0,i,uid,10125,com.quiet
9,0,l,pws,4610,812,700,900
9,0,l,pwi,scrn,310,0,0,0
9,1000,l,pwi,uid,55.1,1,0,0
9,10123,l,awl,61000,60000
9,10123,l,fgs,5000,2
9,10123,l,pwi,uid,1.5E2,0,0,0
9,1010123,l,pwi,uid,99,0,0,0
9,10124,l,pwi,uid,12.5,0,0,0";
    phone.e.answers.insert("dumpsys batterystats -c".into(), (true, statistics.into()));
    assert_eq!(phone.run("drain"), 0);
    let output = phone.e.take_output();
    assert_eq!(output.trim(), "capacity 4610\ndrain com.browser 150 61000 5000\ndrain com.quiet 0 0 0");

    // A phone that refuses says so, instead of "nothing uses the battery".
    phone.e.answers.insert("dumpsys batterystats -c".into(), (true, "Permission Denial".into()));
    assert_ne!(phone.run("drain"), 0);
}

#[test]
fn apps_sleep_as_deep_as_android_lets_them() {
    let calls = |sdk: &str, command: &str| {
        let mut phone = Phone::empty(&format!("sleep-{sdk}-{}", command.replace(' ', "-")));
        phone.e.properties.insert("ro.build.version.sdk".into(), sdk.into());
        assert_eq!(phone.run(command), 0);
        phone.calls()
    };
    let bucket =
        |name: &str, bucket: &str| format!("cmd activity set-standby-bucket --user 0 {name} {bucket}");
    assert_eq!(calls("36", "sleep a.b c.d"), [bucket("a.b", "rare"), bucket("c.d", "rare")]);
    assert_eq!(calls("36", "wake a.b"), [bucket("a.b", "working_set")]);
    let stop = "cmd activity force-stop --user 0 a.b".to_string();
    assert_eq!(calls("36", "deep-sleep a.b"), [bucket("a.b", "restricted"), stop.clone()]);
    assert_eq!(calls("29", "deep-sleep a.b"), [bucket("a.b", "rare"), stop]);
    assert_eq!(calls("26", "sleep a.b"), ["cmd activity set-inactive --user 0 a.b true"]);
    assert_eq!(calls("26", "wake a.b"), ["cmd activity set-inactive --user 0 a.b false"]);
}
