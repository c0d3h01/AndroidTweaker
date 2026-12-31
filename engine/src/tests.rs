//! Runs the engine on folders that stand in for a phone.

mod actions;
mod charging;
mod gaming;
mod limits;
mod live;
mod profiles;
mod refresh_rate;
mod scripts;
mod writes;

use std::fs;
use std::path::PathBuf;

use crate::engine::Engine;
use crate::run;

const CPU: &str = "/sys/devices/system/cpu";
const BATTERY: &str = "/sys/class/power_supply/battery";
const GPU_MAX: &str = "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq";
const GPU_MIN: &str = "/sys/class/kgsl/kgsl-3d0/devfreq/min_freq";

/// A folder that stands in for a phone. Tools are recorded, never run.
struct Phone {
    root: PathBuf,
    e: Engine,
}

impl Phone {
    fn empty(name: &str) -> Phone {
        let root = std::env::temp_dir().join(format!("tweaker-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&root);
        fs::create_dir_all(root.join("engine/custom")).unwrap();
        let mut e = Engine::new(root.to_str().unwrap().into(), root.join("engine"), true);
        e.trace = Some(Vec::new());
        let phone = Phone { root, e };
        phone.set("/proc/sys/kernel/random/boot_id", "00000000-0000-4000-8000-000000000000");
        phone
    }

    /// The phone in `tests/phone.txt`: three CPU clusters and an Adreno GPU.
    fn full(name: &str) -> Phone {
        let phone = Phone::empty(name);
        for line in include_str!("../tests/phone.txt").lines() {
            if let Some((link, target)) = line.split_once(" -> ") {
                let link = phone.at(link);
                fs::create_dir_all(link.parent().unwrap()).unwrap();
                std::os::unix::fs::symlink(target, link).unwrap();
            } else {
                let (node, value) = line.split_once(' ').unwrap();
                phone.set(node, value);
            }
        }
        phone
    }

    fn at(&self, node: &str) -> PathBuf {
        self.root.join(node.trim_start_matches('/'))
    }

    fn set(&self, node: &str, value: &str) {
        let path = self.at(node);
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, format!("{value}\n")).unwrap();
    }

    fn get(&self, node: &str) -> String {
        fs::read_to_string(self.at(node)).unwrap().trim_end().to_string()
    }

    fn feature(&mut self, name: &str, value: &str) {
        self.e.features.insert(name.into(), value.into());
    }

    fn run(&mut self, command: &str) -> i32 {
        run(&mut self.e, &command.split(' ').collect::<Vec<_>>())
    }

    fn calls(&mut self) -> Vec<String> {
        self.e.trace.replace(Vec::new()).unwrap()
    }

    fn log(&self) -> String {
        fs::read_to_string(self.root.join("engine/tweaks.log")).unwrap_or_default()
    }

    fn snapshot(&self) -> String {
        fs::read_to_string(self.root.join("engine/custom/kernel.snapshot")).unwrap_or_default()
    }
}

impl Drop for Phone {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.root);
    }
}

fn cluster_limits(phone: &Phone) -> Vec<(String, String)> {
    let policy = |n| format!("{CPU}/cpufreq/policy{n}");
    [0, 4, 7]
        .map(|n| {
            (
                phone.get(&format!("{}/scaling_min_freq", policy(n))),
                phone.get(&format!("{}/scaling_max_freq", policy(n))),
            )
        })
        .to_vec()
}
