//! CPU limits as steps of the phone's own tables.

use super::{cluster_limits, Phone, CPU};
use crate::device::Device;

#[test]
fn limits_are_steps_of_each_clusters_own_table() {
    let mut phone = Phone::full("limits-cpu");
    let device = Device::detect(&phone.e);
    assert_eq!(device.cpu_max, Some(3000000));
    let limits = |min: [&str; 3], max: [&str; 3]| -> Vec<(String, String)> {
        min.iter().zip(max).map(|(a, b)| (a.to_string(), b.to_string())).collect()
    };
    let stock_max = ["1800000", "2400000", "3000000"];
    device.set_cpu_limits(&mut phone.e, 30, 100);
    assert_eq!(cluster_limits(&phone), limits(["600000", "800000", "1200000"], stock_max));
    device.set_cpu_limits(&mut phone.e, 0, 70);
    let (low, high) = (["300000", "400000", "600000"], ["1200000", "1600000", "1800000"]);
    assert_eq!(cluster_limits(&phone), limits(low, high));

    // The minimum goes above the old maximum here, so the maximum has to go first.
    phone.e.take_log();
    device.set_cpu_limits(&mut phone.e, 90, 100);
    assert_eq!(cluster_limits(&phone), limits(["1500000", "2000000", "2400000"], stock_max));
    let log = phone.e.take_log();
    let position = |node: &str| log.find(&format!("policy7/{node}")).unwrap();
    assert!(position("scaling_max_freq") < position("scaling_min_freq"));

    let map = "0:1200000 1:1200000 2:1200000 3:1200000 4:1600000 5:1600000 6:1600000 7:1800000";
    assert_eq!(device.boost_map(&phone.e, 60), map);
}

#[test]
fn old_kernels_have_limits_per_core() {
    let mut phone = Phone::empty("per-core");
    for core in 0..2 {
        phone.set(&format!("{CPU}/cpu{core}/cpufreq/scaling_min_freq"), "300000");
        phone.set(&format!("{CPU}/cpu{core}/cpufreq/scaling_max_freq"), "1000000");
    }
    let device = Device::detect(&phone.e);
    assert_eq!(device.clusters.len(), 2);
    // Without a table and a known minimum, only the maximum can be set.
    device.set_cpu_limits(&mut phone.e, 30, 70);
    assert_eq!(phone.get(&format!("{CPU}/cpu1/cpufreq/scaling_max_freq")), "700000");
    assert_eq!(phone.get(&format!("{CPU}/cpu1/cpufreq/scaling_min_freq")), "300000");
}

#[test]
fn boost_steps_and_statistics_complete_the_table() {
    let mut phone = Phone::empty("steps");
    let policy = |n: u8, file: &str| format!("{CPU}/cpufreq/policy{n}/{file}");
    for n in [0, 7] {
        phone.set(&policy(n, "cpuinfo_min_freq"), "500000");
        phone.set(&policy(n, "cpuinfo_max_freq"), "2840000");
        phone.set(&policy(n, "scaling_min_freq"), "500000");
        phone.set(&policy(n, "scaling_max_freq"), "2840000");
    }
    phone.set(&policy(0, "stats/time_in_state"), "500000 12\n1900000 7\n2840000 0");
    phone.set(&policy(7, "scaling_available_frequencies"), "500000 1900000 2400000");
    let device = Device::detect(&phone.e);
    for (ceiling, max) in [(70, "1900000"), (100, "2840000")] {
        device.set_cpu_limits(&mut phone.e, 0, ceiling);
        assert_eq!(phone.get(&policy(0, "scaling_max_freq")), max);
        assert_eq!(phone.get(&policy(7, "scaling_max_freq")), max);
    }
}
