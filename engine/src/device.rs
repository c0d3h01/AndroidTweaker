//! What this phone's CPU clusters and GPU offer.
//!
//! Every cluster and the GPU has its own frequency table, so targets are computed
//! per table and rounded down to a step the hardware has.

use crate::engine::Engine;

const CPU: &str = "/sys/devices/system/cpu";

#[derive(Debug, Default, PartialEq)]
pub struct Table {
    pub min: u64,
    pub max: u64,
    steps: Vec<u64>,
}

impl Table {
    /// The table in `folder`. `None` if nothing there tells the highest frequency.
    fn read(e: &Engine, folder: &str, files: [&str; 3], known_max: Option<u64>) -> Option<Table> {
        let [min, max, steps] = files.map(|file| e.read(&format!("{folder}/{file}")).unwrap_or_default());
        let steps: Vec<u64> = steps.split_whitespace().filter_map(|step| step.parse().ok()).collect();
        // The kernel's own limits can be narrower than its table.
        let min = min.parse().ok().into_iter().chain(steps.iter().copied()).min();
        let max = max.parse().ok().into_iter().chain(steps.iter().copied()).max();
        Some(Table { min: min.unwrap_or(0), max: max.or(known_max)?, steps })
    }

    /// The highest step up to `target`, else the lowest step.
    fn snap(&self, target: u64) -> u64 {
        let below = self.steps.iter().filter(|step| **step <= target).max();
        *below.or(self.steps.iter().min()).unwrap_or(&target)
    }

    /// A share of the range above the minimum. 0 is the stock minimum.
    pub fn floor(&self, percent: u64) -> u64 {
        self.snap(self.min + self.max.saturating_sub(self.min) * percent / 100)
    }

    /// A share of the maximum. 100 is the stock maximum.
    pub fn ceil(&self, percent: u64) -> u64 {
        self.snap((self.max * percent / 100).max(self.min))
    }
}

pub struct Device {
    /// Folders with the CPU controls, one per cluster, from slow to fast.
    pub clusters: Vec<String>,
    /// The fastest cluster's maximum, in kHz.
    pub cpu_max: Option<u64>,
    pub gpu: Option<String>,
}

impl Device {
    pub fn detect(e: &Engine) -> Device {
        let clusters = clusters(e);
        let cpu_max = clusters.last().and_then(|folder| {
            let number = |file: &str| e.read(&format!("{folder}/{file}"))?.parse::<u64>().ok();
            number("cpuinfo_max_freq").max(number("scaling_max_freq"))
        });
        Device { clusters, cpu_max, gpu: gpu(e) }
    }

    pub fn cpu_table(&self, e: &Engine, folder: &str) -> Option<Table> {
        let files = ["cpuinfo_min_freq", "cpuinfo_max_freq", "scaling_available_frequencies"];
        Table::read(e, folder, files, self.cpu_max)
    }

    /// In Hz.
    pub fn gpu_table(&self, e: &Engine, gpu: &str) -> Option<Table> {
        let known_max = e.read(&format!("{gpu}/max_gpuclk")).and_then(|v| v.parse().ok());
        Table::read(
            e,
            &format!("{gpu}/devfreq"),
            ["min_freq", "max_freq", "available_frequencies"],
            known_max,
        )
    }

    /// Sets each cluster's limits, as shares of its own range.
    pub fn set_cpu_limits(&self, e: &mut Engine, floor: u64, ceiling: u64) {
        for folder in &self.clusters {
            let Some(table) = self.cpu_table(e, folder) else {
                continue;
            };
            let high = table.ceil(ceiling);
            let low = table.floor(floor).min(high).to_string();
            let (min, max) = (format!("{folder}/scaling_min_freq"), format!("{folder}/scaling_max_freq"));
            // The kernel rejects a minimum above the maximum, so make room first.
            let now: Option<u64> = e.read(&max).and_then(|v| v.parse().ok());
            let max_first = now.is_some_and(|now| low.parse().is_ok_and(|low: u64| low > now));
            if max_first {
                e.write(&max, &high.to_string());
            }
            if table.min > 0 {
                e.write(&min, &low);
            }
            if !max_first {
                e.write(&max, &high.to_string());
            }
        }
    }

    /// `cpu:frequency` for every core, as the `cpu_boost` driver wants it.
    pub fn boost_map(&self, e: &Engine, floor: u64) -> String {
        let pairs = cores(e).into_iter().filter_map(|core| {
            let table = self.cpu_table(e, &format!("{CPU}/{core}/cpufreq"))?;
            Some(format!("{}:{}", &core[3..], table.floor(floor)))
        });
        pairs.collect::<Vec<_>>().join(" ")
    }
}

fn is_numbered(name: &str, stem: &str) -> bool {
    name.strip_prefix(stem).is_some_and(|n| !n.is_empty() && n.bytes().all(|b| b.is_ascii_digit()))
}

/// `cpu0`, `cpu1` and so on, those that have frequency controls.
pub fn cores(e: &Engine) -> Vec<String> {
    let mut cores = e.list(CPU, |name| is_numbered(name, "cpu"));
    cores.retain(|core| e.is_dir(&format!("{CPU}/{core}/cpufreq")));
    cores
}

/// Cores of a cluster share their controls, so writing once per cluster is enough.
fn clusters(e: &Engine) -> Vec<String> {
    let policies = e.list(&format!("{CPU}/cpufreq"), |name| is_numbered(name, "policy"));
    let by_policy = policies.iter().map(|policy| format!("{CPU}/cpufreq/{policy}"));
    let by_core = cores(e).into_iter().map(|core| format!("{CPU}/{core}/cpufreq"));
    let usable = |folder: &String| e.exists(&format!("{folder}/scaling_max_freq"));
    let found: Vec<String> = by_policy.filter(usable).collect();
    if found.is_empty() {
        by_core.filter(usable).collect()
    } else {
        found
    }
}

fn gpu(e: &Engine) -> Option<String> {
    let fixed = [
        "/sys/class/kgsl/kgsl-3d0",
        "/sys/devices/platform/kgsl-3d0.0/kgsl/kgsl-3d0",
        "/sys/devices/platform/gpusysfs",
        "/sys/devices/platform/mali.0",
    ];
    if let Some(folder) = fixed.iter().find(|folder| e.is_dir(folder)) {
        return Some(folder.to_string());
    }
    // Folder, start and end of the name, and the folder inside.
    let named = [
        ("/sys/devices/platform", "mali-", ".0", ""),
        ("/sys/devices/platform", "", ".gpu", ""),
        ("/sys/devices", "", ".mali", ""),
        ("/sys/devices/soc.0", "", ".qcom,kgsl-3d0", "/kgsl/kgsl-3d0"),
        ("/sys/devices/soc", "", ".qcom,kgsl-3d0", "/kgsl/kgsl-3d0"),
    ];
    named.iter().find_map(|(parent, start, end, inside)| {
        let names = e.list(parent, |name| name.starts_with(start) && name.ends_with(end));
        let folders = names.iter().rev().map(|name| format!("{parent}/{name}{inside}"));
        folders.into_iter().find(|folder| e.is_dir(folder))
    })
}
