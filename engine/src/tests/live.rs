//! Live values.

use super::Phone;
use crate::watch::Watch;

#[test]
fn a_live_line_has_what_the_phone_shows() {
    let mut phone = Phone::full("watch");
    phone.set("/proc/stat", "cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 1 1 1");
    phone.set(
        "/proc/meminfo",
        "MemTotal:        8000000 kB\nMemFree:          500000 kB\nMemAvailable:    3000000 kB",
    );
    phone.set("/sys/devices/system/cpu/cpufreq/policy0/scaling_cur_freq", "900000");
    phone.set("/sys/devices/system/cpu/cpufreq/policy7/scaling_cur_freq", "2841600");
    for (zone, kind, temp) in [
        (0, "cpu-0-0-usr", "61200"),
        (1, "cpu-1-0-usr", "-274000"),
        (2, "gpuss-0-usr", "55"),
        (3, "cpu-virt-max-step", "99000"),
    ] {
        phone.set(&format!("/sys/class/thermal/thermal_zone{zone}/type"), kind);
        phone.set(&format!("/sys/class/thermal/thermal_zone{zone}/temp"), temp);
    }
    phone.set("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage", "42 %");
    phone.set("/sys/class/kgsl/kgsl-3d0/gpuclk", "587000000");
    phone.set("/sys/class/drm/sde-crtc-0/measured_fps", "fps: 59.9 duration:500000 frame_count:30");
    let mut watch = Watch::new(&mut phone.e);
    phone.set("/proc/stat", "cpu  130 0 120 850 0 0 0 0 0 0");
    assert_eq!(
        watch.sample(&mut phone.e),
        "cpu=50.0 clock=2841600 top=3000000 heat=61.2 gpu=42.0 gpuclock=587000000 gputop=840000000 gpuheat=55.0 ram=8000000 free=3000000 fps=59.9",
    );
}

#[test]
fn a_live_line_leaves_out_what_is_hidden() {
    let mut phone = Phone::empty("watch-hidden");
    phone.set("/proc/meminfo", "MemTotal: 10 kB\nMemAvailable: 4 kB");
    assert_eq!(Watch::new(&mut phone.e).sample(&mut phone.e), "ram=10 free=4");
}
