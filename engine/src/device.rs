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
    /// `None` if nothing tells the highest frequency.
    fn new(min: Option<u64>, max: Option<u64>, steps: Vec<u64>) -> Option<Table> {
        // The kernel's own limits can be narrower than its table.
        let lowest = min.into_iter().chain(steps.iter().copied()).min();
        let highest = max.into_iter().chain(steps.iter().copied()).max();
        Some(Table { min: lowest.unwrap_or(0), max: highest?, steps })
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

pub struct GpuLimits {
    pub table: Table,
    pub min_node: String,
    pub max_node: String,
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
        let text = |file: &str| e.read(&format!("{folder}/{file}")).unwrap_or_default();
        let max = text("cpuinfo_max_freq").parse().ok();
        let mut steps = numbers(&text("scaling_available_frequencies"));
        if steps.is_empty() {
            // Some drivers show their steps only in the statistics, as `frequency time`.
            let times = text("stats/time_in_state");
            steps = times.lines().filter_map(|line| line.split_whitespace().next()?.parse().ok()).collect();
        } else {
            // Boost steps are not in the list. Without the top one, the fastest cores
            // would stop below their stock maximum.
            steps.extend(max);
        }
        let known_max = if steps.is_empty() { max.or(self.cpu_max) } else { max };
        Table::new(text("cpuinfo_min_freq").parse().ok(), known_max, steps)
    }

    /// Each driver has its own unit; targets are steps of its own table.
    pub fn gpu_limits(&self, e: &mut Engine) -> Option<GpuLimits> {
        let devfreq = ["min_freq", "max_freq", "available_frequencies"];
        let mut places: Vec<(String, [&str; 3])> = Vec::new();
        places.extend(self.gpu.iter().map(|gpu| (format!("{gpu}/devfreq"), devfreq)));
        // Not the GPU's memory bus, such as `soc:qcom,gpubw`.
        let is_gpu = |name: &str| ["mali", "kgsl-3d0", "gpu"].iter().any(|end| name.ends_with(end));
        let class = "/sys/class/devfreq";
        places.extend(e.list(class, is_gpu).iter().map(|name| (format!("{class}/{name}"), devfreq)));
        // Google Tensor
        let platform = "/sys/devices/platform";
        let tensor = ["scaling_min_freq", "scaling_max_freq", "available_frequencies"];
        let names = e.list(platform, |name| name.ends_with(".mali"));
        places.extend(names.iter().map(|name| (format!("{platform}/{name}"), tensor)));
        // Samsung Exynos
        places.push(("/sys/kernel/gpu".into(), ["gpu_min_clock", "gpu_max_clock", "gpu_freq_table"]));

        places.into_iter().find_map(|(folder, files)| {
            let [min_node, max_node, steps] = files.map(|file| format!("{folder}/{file}"));
            let steps = numbers(&e.read(&steps).unwrap_or_default());
            let mut number = |node: &str| e.original(node)?.parse().ok();
            let (min, max) = (number(&min_node), Some(number(&max_node)?));
            // Without a table, the limits before the first change tell the range.
            let (min, max) = if steps.is_empty() { (min, max) } else { (None, None) };
            let table = Table::new(min, max, steps)?;
            Some(GpuLimits { table, min_node, max_node })
        })
    }

    /// Sets the GPU's limits, as shares of its range. False if it has no known ones.
    pub fn set_gpu_limits(&self, e: &mut Engine, floor: u64, ceiling: u64) -> bool {
        let Some(gpu) = self.gpu_limits(e) else {
            return false;
        };
        let max = gpu.table.ceil(ceiling);
        let min = gpu.table.floor(floor).min(max);
        let mut nodes = [(&gpu.max_node, max), (&gpu.min_node, min)];
        // Older kernels refuse a maximum below the current minimum.
        if e.read(&gpu.min_node).and_then(|now| now.parse().ok()).is_some_and(|now: u64| now > max) {
            nodes.reverse();
        }
        for (node, value) in nodes {
            e.write(node, &value.to_string());
        }
        true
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

fn numbers(text: &str) -> Vec<u64> {
    text.split_whitespace().filter_map(|step| step.parse().ok()).collect()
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
