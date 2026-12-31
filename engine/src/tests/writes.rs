//! Safe writes, conf files and priorities.

use std::fs;

use super::Phone;
use crate::conf;
use crate::engine::Counts;
use crate::engine::Engine;
use crate::profile::Mode;
use crate::script;

#[test]
fn the_first_value_of_a_boot_is_kept() {
    let mut phone = Phone::empty("snapshot");
    let file = phone.root.join("engine/custom/kernel.snapshot");
    fs::write(&file, "boot=old\nobsolete\tvalue\n").unwrap();
    phone.set("/proc/a", "1");
    assert!(phone.e.write("/proc/a", "2"));
    assert!(phone.e.write("/proc/a", "3"));
    let expected =
        format!("boot=00000000-0000-4000-8000-000000000000\n{}\t1\n", phone.at("/proc/a").display());
    assert_eq!(phone.snapshot(), expected);

    // The next command of the same boot continues with it.
    let mut next = Engine::new(phone.e.sys.clone(), phone.e.dir.clone(), true);
    assert!(next.write("/proc/a", "4"));
    assert_eq!(phone.snapshot(), expected);
}

#[test]
fn nothing_changes_unless_the_old_value_is_saved() {
    let mut phone = Phone::empty("unsaved");
    phone.set("/proc/a", "1");
    phone.set("/proc/empty", "");
    fs::remove_dir_all(phone.root.join("engine/custom")).unwrap();
    assert!(!phone.e.write("/proc/a", "2"));
    assert!(!phone.e.write("/proc/empty", "2"));
    assert!(!phone.e.write("/proc/absent", "2"));
    assert_eq!(phone.get("/proc/a"), "1");
    assert_eq!(phone.e.counts, Counts { missing: 1, failed: 2, ..Default::default() });
}

#[test]
fn read_only_nodes_are_not_failures() {
    let mut phone = Phone::empty("read-only");
    phone.set("/proc/a", "1");
    let path = phone.at("/proc/a");
    let mut mode = fs::metadata(&path).unwrap().permissions();
    mode.set_readonly(true);
    fs::set_permissions(&path, mode).unwrap();
    assert!(!phone.e.write("/proc/a", "2"));
    assert_eq!(phone.e.counts, Counts { missing: 1, ..Default::default() });
}

#[test]
fn a_locked_console_setting_is_left_alone() {
    let mut phone = Phone::full("console");
    phone.set("/proc/cmdline", "quiet printk.devkmsg=on");
    phone.run("apply balanced");
    assert_eq!(phone.get("/proc/sys/kernel/printk_devkmsg"), "7");
}

#[test]
fn tabs_from_the_kernel_are_spaces() {
    let mut phone = Phone::empty("tabs");
    phone.set("/proc/rmem", "4096\t87380\t6291456");
    assert!(!phone.e.write("/proc/rmem", "4096 87380 6291456"));
    assert!(phone.e.write("/proc/rmem", "4096 87380 4194304"));
    assert!(phone.snapshot().ends_with("\t4096 87380 6291456\n"));
}

#[test]
fn dry_run_changes_nothing() {
    let mut phone = Phone::full("dry");
    phone.e.dry_run = true;
    phone.run("apply performance");
    assert_eq!(phone.get("/proc/sys/vm/swappiness"), "7");
    assert_eq!(phone.snapshot(), "");
}

#[test]
fn conf_files_are_data_not_code() {
    let conf = conf::parse("# note\nA_1=2\nB=\"x y\"\nC=\n[ -n \"${D:-}\" ] && D=1\nrm -rf x\n");
    let expected = [("A_1", "2"), ("B", "x y"), ("C", "")].map(|(k, v)| (k.to_string(), v.to_string()));
    assert_eq!(conf, expected.into());
}

#[test]
fn priorities_are_set_once_and_never_weakened() {
    let mut phone = Phone::empty("priority");
    let process = |pid: u32, name: &str, full: &str, nice: i32| {
        let stat = format!("{pid} ({name}) S 1 1 1 0 -1 0 0 0 0 0 1 2 3 4 20 {nice} 5 0 777 0");
        phone.set(&format!("/proc/{pid}/stat"), &stat);
        phone.set(&format!("/proc/{pid}/cmdline"), &format!("{full}\0"));
    };
    process(10, "surfaceflinger", "/system/bin/surfaceflinger", 0);
    process(11, "surfaceflinger", "/system/bin/surfaceflinger", -20);
    process(12, "le.android.gms", "com.google.android.gms", 0);
    process(13, "d.process.gapps", "com.google.android.gms.persistent", 0);
    process(14, "a) b (c", "", 0);
    process(15, "ksmd", "", 5);
    process(16, "ndroid.launcher", "com.android.launcher", 0);
    process(17, "stant.companion", "io.homeassistant.companion.android", 0);
    script::run(&mut phone.e, "renice", Some(Mode::Balanced), script::UNWATCHED);
    assert_eq!(phone.calls(), ["nice 10 -10", "nice 12 6", "nice 13 6", "nice 16 -5"]);
}
