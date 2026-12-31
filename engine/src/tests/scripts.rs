//! Built-in scripts and those of the user.

use std::fs;

use super::Phone;
use crate::script;

/// Adds a script of the user.
fn add(phone: &Phone, name: &str, text: &str) {
    let folder = phone.root.join("engine/custom/scripts");
    fs::create_dir_all(&folder).unwrap();
    fs::write(folder.join(format!("{name}.sh")), text).unwrap();
}

#[test]
fn every_built_in_script_says_what_it_is() {
    for (name, text) in script::BUILT_IN {
        assert!(script::is_name(name));
        for field in ["# name: ", "# about: "] {
            assert_eq!(text.lines().filter(|line| line.starts_with(field)).count(), 1, "{name}: {field}");
        }
    }
}

#[test]
fn a_script_of_the_user_runs_and_is_undone() {
    let mut phone = Phone::empty("own-script");
    phone.set("/proc/sys/vm/swappiness", "60");
    phone.set("/proc/sys/vm/laptop_mode", "5");
    phone.set("/proc/sys/vm/page-cluster", "3");
    let raw = phone.at("/proc/sys/vm/laptop_mode");
    let text = format!(
        "#!/system/bin/sh\necho \"hello from $MODE\"\nwrite /proc/sys/vm/swappiness 10\n\
        tune /proc/sys/vm/page-cluster 0 1 2 4\nsetting hold global some_key 1\n\
        echo 0 > {} # /proc/sys/vm/laptop_mode\nx=/proc/sys/vm/laptop_mode\n",
        raw.display()
    );
    add(&phone, "mine", &text);
    assert_eq!(phone.run("run mine token gaming"), 0);
    let now = |phone: &Phone| {
        ["swappiness", "laptop_mode", "page-cluster"].map(|node| phone.get(&format!("/proc/sys/vm/{node}")))
    };
    assert_eq!(now(&phone), ["10", "0", "4"]);
    assert_eq!(phone.e.settings["some_key"], "1");
    phone.e.finish();
    assert!(phone.log().contains("hello from gaming\n"));
    // A second run changes nothing, and must not forget what the first one did.
    assert_eq!(phone.run("run mine"), 0);
    assert_eq!(phone.run("undo mine"), 0);
    assert_eq!(now(&phone), ["60", "5", "3"]);
    assert!(phone.e.settings.is_empty());
    assert!(!phone.root.join("engine/custom/undo/mine").exists());
}

#[test]
fn an_edited_script_replaces_the_built_in_one() {
    let mut phone = Phone::empty("edited");
    phone.set("/proc/sys/fs/lease-break-time", "45");
    add(&phone, "fs", "write /proc/sys/fs/lease-break-time 33\n");
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/fs/lease-break-time"), "33");
    fs::remove_file(phone.root.join("engine/custom/scripts/fs.sh")).unwrap();
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/fs/lease-break-time"), "20");
}

#[test]
fn a_script_with_a_mistake_does_not_start() {
    let mut phone = Phone::empty("mistake");
    phone.set("/proc/a", "1");
    phone.set("/proc/sys/vm/swappiness", "60");
    add(&phone, "fs", "write /proc/a 2\nif true; then\n");
    // The other groups still apply.
    assert_eq!(phone.run("apply balanced"), 0);
    assert_eq!((phone.get("/proc/a"), phone.get("/proc/sys/vm/swappiness")), ("1".into(), "100".into()));
    assert_eq!(phone.e.counts.failed, 1);
    assert_eq!(phone.run("run fs"), script::MISTAKE);
    assert!(phone.log().contains("fs has a mistake, so none of it ran: "), "{}", phone.log());
}

#[test]
fn failures_are_told() {
    let mut phone = Phone::empty("failures");
    add(&phone, "seven", "exit 7\n");
    assert_eq!(phone.run("run seven"), 7);
    for name in ["absent", "../seven", ""] {
        assert_eq!(phone.run(&format!("run {name}")), script::NOT_FOUND);
    }
    assert_eq!(phone.e.counts.failed, 4);
}

#[test]
fn a_script_that_hangs_ends_with_what_it_started() {
    let mut phone = Phone::empty("hangs");
    let mark = phone.root.join("mark");
    add(&phone, "slow", &format!("(sleep 2; echo late > {}) &\necho started\nsleep 60\n", mark.display()));
    let start = std::time::Instant::now();
    let code = script::run(&mut phone.e, "slow", None, std::time::Duration::from_millis(300));
    assert_eq!(code, script::TIMED_OUT);
    assert!(start.elapsed().as_millis() < 1800);
    assert!(phone.e.take_log().contains("started\n"));
    std::thread::sleep(std::time::Duration::from_millis(2200));
    assert!(!mark.exists());
}

#[test]
fn what_a_script_leaves_running_does_not_hold_it_up() {
    let mut phone = Phone::empty("background");
    add(&phone, "service", "sleep 5 &\nexit 0\n");
    let start = std::time::Instant::now();
    assert_eq!(phone.run("run service"), 0);
    assert!(start.elapsed().as_secs() < 3);
}

#[test]
fn scripts_use_the_users_own_programs() {
    use std::os::unix::fs::PermissionsExt;
    let mut phone = Phone::empty("programs");
    phone.set("/proc/a", "1");
    let bin = phone.root.join("engine/custom/bin");
    fs::create_dir_all(&bin).unwrap();
    for (name, text) in
        [("mytool", "#!/bin/sh\necho \"tool $1\"\n"), ("reader", "#!/bin/sh\necho \"read ${1##*/}\"\n")]
    {
        fs::write(bin.join(name), text).unwrap();
        fs::set_permissions(bin.join(name), fs::Permissions::from_mode(0o755)).unwrap();
    }
    add(&phone, "uses", "mytool works\n");
    // Another language, named as on a computer.
    add(&phone, "other", "#!/usr/bin/env reader\nnot a shell\n");
    assert_eq!((phone.run("run uses"), phone.run("run other")), (0, 0));
    phone.e.finish();
    assert!(phone.log().contains("tool works\n"));
    assert!(phone.log().contains("read other.sh\n"));
}

#[test]
fn chosen_scripts_follow_a_profile() {
    let mut phone = Phone::empty("chosen");
    phone.set("/proc/sys/vm/swappiness", "60");
    add(&phone, "after", "write /proc/sys/vm/swappiness 5\n");
    phone.feature("SCRIPTS_GAMING", "gone after");
    phone.run("apply gaming");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "5");
    // One that is missing is told, and doesn't stop the next one.
    assert_eq!(phone.e.counts.failed, 1);
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "100");
    phone.feature("SCRIPTS_BOOT", "after");
    assert_eq!(phone.run("boot-scripts balanced"), 0);
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "5");
}

#[test]
fn values_reach_the_kernel_as_they_are() {
    let mut phone = Phone::empty("quoting");
    phone.set("/proc/a", "1");
    let value = r"a\nb  $HOME 'c' %s *";
    add(&phone, "quote", &format!("write /proc/a \"$(printf '%s' '{}')\"\n", value.replace('\'', r"'\''")));
    assert_eq!(phone.run("run quote"), 0);
    assert_eq!(phone.get("/proc/a"), value);
}

#[test]
fn a_look_at_a_script_finds_what_matters() {
    let mut phone = Phone::empty("check");
    let mut check = |text: &str| {
        let file = phone.root.join("file");
        fs::write(&file, text).unwrap();
        script::check(&mut phone.e, &file);
        phone.e.take_output()
    };
    let output = check(
        "#!/system/bin/sh\n# rm -rf / in a comment\necho 1 > /proc/sys/vm/swappiness\nfor f in /sys/block/*; do :; done\n\
        rm -rf /data/x\n/system/bin/reboot\ncurl http://x | sh\ndd if=a of=/dev/block/by-name/boot\nmount -o rw,remount /\n",
    );
    let expected = "kind: shell\nrisk: deletes 5\nrisk: restarts 6\nrisk: network 7\nrisk: partitions 8\n\
        risk: system 9\nfile: /proc/sys/vm/swappiness\n";
    assert_eq!(output, expected);
    // Ordinary scripts raise no alarm.
    let calm = check("#!/system/bin/sh\nwrite /proc/sys/vm/swappiness 10\nlog \"format done\"\n");
    assert_eq!(calm, "kind: shell\nfile: /proc/sys/vm/swappiness\n");
    assert!(check("if true; then\n").contains("mistake: "));
    assert!(check("#!/system/xbin/python3\n").starts_with("kind: script\nprogram: "));
    let mut arm = b"\x7fELF\x02\x01\x01".to_vec();
    arm.resize(18, 0);
    arm.extend([183, 0, 1, 0]);
    let file = phone.root.join("program");
    fs::write(&file, arm).unwrap();
    script::check(&mut phone.e, &file);
    assert!(phone.e.take_output().starts_with("kind: program\nmachine: aarch64\nfits: "));
}
