//! Safe writes to kernel nodes, with a log, counters and a record of the old values.

use std::collections::HashMap;
use std::fs::{self, File, OpenOptions};
use std::io::{self, Write};
use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
use std::path::{Path, PathBuf};
use std::process::Child;

use crate::conf;

/// Groups that only work as root. Shizuku runs the engine as the shell user, so
/// these are skipped instead of failing on every write.
const ROOT_GROUPS: [&str; 12] =
    ["cpu", "gpu", "io", "sched", "stune", "thermal", "vm", "fs", "ksm", "renice", "kernel", "network"];

/// These start an action when written and hold no setting.
const TRIGGERS: [&str; 2] = ["/proc/sys/vm/drop_caches", "/proc/sys/vm/compact_memory"];

#[derive(Default)]
pub struct Engine {
    /// Comes before every kernel path. Empty on a phone.
    pub sys: String,
    pub dir: PathBuf,
    pub is_root: bool,
    pub dry_run: bool,
    pub features: HashMap<String, String>,
    pub custom: HashMap<String, String>,
    pub counts: Counts,
    snapshot: Option<Snapshot>,
    /// Lines for `tweaks.log` and for the app. Written together, not one by one.
    log: String,
    output: String,
    pub(crate) running: Vec<Child>,
    /// Someone watches: output goes out while a script still runs.
    pub live: bool,
    /// While a script of the user runs: what it changed, for its undo.
    pub touched: Option<Vec<String>>,
    /// In tests: what would have been run, instead of running it.
    pub trace: Option<Vec<String>>,
    /// In tests: the system properties.
    pub properties: HashMap<String, String>,
    /// In tests: Android's settings.
    pub settings: HashMap<String, String>,
    /// In tests: what a command line answers. Every other one succeeds without a word.
    pub answers: HashMap<String, (bool, String)>,
}

#[derive(Default, Debug, PartialEq)]
pub struct Counts {
    pub written: u32,
    pub unchanged: u32,
    pub missing: u32,
    pub failed: u32,
}

/// A node's text without the final newline. Kernels put tabs between numbers.
pub fn read(path: &str) -> io::Result<String> {
    let text = String::from_utf8_lossy(&fs::read(path)?).replace(['\t', '\0'], " ");
    Ok(text.trim_end().to_string())
}

fn same(a: &str, b: &str) -> bool {
    a.split_whitespace().eq(b.split_whitespace())
}

impl Engine {
    pub fn from_env() -> Self {
        let dir = PathBuf::from(std::env::var_os("MODDIR").unwrap_or_else(|| ".".into()));
        // Safety: always succeeds and touches no memory.
        let is_root = unsafe { libc::geteuid() } == 0;
        let mut e = Engine::new(std::env::var("SYSFS_ROOT").unwrap_or_default(), dir, is_root);
        e.dry_run = std::env::var_os("DRY_RUN").is_some_and(|v| v == "1");
        e.features = conf::load(&e.dir.join("custom/features.conf")).unwrap_or_default();
        e
    }

    pub fn new(sys: String, dir: PathBuf, is_root: bool) -> Self {
        Engine { sys, dir, is_root, ..Default::default() }
    }

    pub fn path(&self, node: &str) -> String {
        format!("{}{node}", self.sys)
    }

    pub fn exists(&self, node: &str) -> bool {
        Path::new(&self.path(node)).exists()
    }

    pub fn is_dir(&self, node: &str) -> bool {
        Path::new(&self.path(node)).is_dir()
    }

    pub fn read(&self, node: &str) -> Option<String> {
        read(&self.path(node)).ok().filter(|text| !text.is_empty())
    }

    /// Names in a folder that `wanted` accepts, with numbers in numeric order.
    pub fn list(&self, folder: &str, wanted: impl Fn(&str) -> bool) -> Vec<String> {
        let mut names: Vec<String> = fs::read_dir(self.path(folder))
            .into_iter()
            .flatten()
            .flatten()
            .filter_map(|entry| entry.file_name().into_string().ok())
            .filter(|name| wanted(name))
            .collect();
        names.sort_by_key(|name| {
            let digits = name.len() - name.trim_end_matches(|c: char| c.is_ascii_digit()).len();
            let (stem, number) = name.split_at(name.len() - digits);
            (stem.to_string(), number.parse::<u32>().unwrap_or(0))
        });
        names
    }

    /// A switch or list from `features.conf`; empty when unset.
    pub fn feature(&self, name: &str) -> String {
        self.features.get(name).cloned().unwrap_or_default()
    }

    // Output

    /// To the log and to the app.
    pub fn log(&mut self, line: &str) {
        self.note(line);
        self.print(line);
    }

    /// To the log only.
    pub fn note(&mut self, line: &str) {
        self.log.push_str(line);
        self.log.push('\n');
    }

    /// To the app only.
    pub fn print(&mut self, line: &str) {
        self.output.push_str(line);
        self.output.push('\n');
    }

    /// The app turns this line into "N changed, M already set".
    pub fn print_summary(&mut self) {
        let c = &self.counts;
        let line = format!(
            "summary: written={} unchanged={} missing={} failed={}",
            c.written, c.unchanged, c.missing, c.failed
        );
        self.print(&line);
    }

    pub fn flush(&mut self) {
        let output = std::mem::take(&mut self.output);
        if self.trace.is_none() {
            let _ = io::stdout().write_all(output.as_bytes());
        }
        let log = std::mem::take(&mut self.log);
        if log.is_empty() {
            return;
        }
        let path = self.dir.join("tweaks.log");
        let is_new = !path.exists();
        if let Ok(mut file) = OpenOptions::new().append(true).create(true).open(&path) {
            let _ = file.write_all(log.as_bytes());
            if is_new {
                // The app writes to it too, as another user.
                let _ = file.set_permissions(fs::Permissions::from_mode(0o666));
            }
        }
    }

    pub fn finish(&mut self) {
        self.wait_for_tools();
        self.flush();
    }

    #[cfg(test)]
    pub fn take_log(&mut self) -> String {
        std::mem::take(&mut self.log)
    }

    #[cfg(test)]
    pub fn take_output(&mut self) -> String {
        std::mem::take(&mut self.output)
    }

    // Groups

    /// Whether the profile being applied includes this group.
    pub fn includes(&self, group: &str) -> bool {
        let selected = self.custom.get("TWEAK_GROUPS");
        self.can_apply(group) && selected.is_none_or(|groups| groups.split_whitespace().any(|g| g == group))
    }

    fn can_apply(&self, group: &str) -> bool {
        self.is_root || !ROOT_GROUPS.contains(&group)
    }

    /// Like [`Engine::includes`], and logs why a group is left out.
    pub fn wants(&mut self, group: &str) -> bool {
        let included = self.includes(group);
        if !included {
            let reason = if self.can_apply(group) { "group off" } else { "group needs root" };
            self.log(&format!("{reason}: {group}"));
        }
        included
    }

    // Writes

    /// Writes a kernel node unless it already has this value. True if it changed.
    pub fn write(&mut self, node: &str, value: &str) -> bool {
        // An empty value means "no target", such as an unknown frequency table.
        if value.is_empty() {
            return false;
        }
        let path = self.path(node);
        let is_trigger = TRIGGERS.contains(&node);
        let old = if is_trigger {
            if !Path::new(&path).is_file() {
                return self.missing(&path);
            }
            String::new()
        } else {
            match read(&path) {
                Ok(old) if !old.is_empty() => old,
                Err(e) if is_absent(&e) => return self.missing(&path),
                _ => return self.failed(&format!("skip: {path} previous value unreadable")),
            }
        };
        if !is_trigger && same(&old, value) {
            self.counts.unchanged += 1;
            self.note(&format!("skip: {path} already {value}"));
            return false;
        }
        // Some kernels only show a setting. Root could open it, but not change it.
        if fs::metadata(&path).is_ok_and(|node| node.permissions().readonly()) {
            self.counts.missing += 1;
            self.log(&format!("skip: {path} is read-only"));
            return false;
        }
        if self.dry_run {
            self.log(&format!("dry-run: {path} {old} -> {value}"));
            return true;
        }
        if !is_trigger && !self.remember(&path, &old) {
            return self.failed(&format!("skip: {path} previous value could not be saved"));
        }
        let written = OpenOptions::new()
            .write(true)
            .truncate(true)
            .open(&path)
            .and_then(|mut file| file.write_all(format!("{value}\n").as_bytes()));
        if let Err(error) = written {
            // Kernels differ in the values they know, such as scheduler features.
            if is_unsupported(&error) {
                self.counts.missing += 1;
                self.log(&format!("skip: {path} doesn't accept {value} on this kernel"));
                return false;
            }
            return self.failed(&format!("fail: {path} -> {value}"));
        }
        // The CPU driver accepts a limit and may still choose another one.
        if path.ends_with("/scaling_min_freq") || path.ends_with("/scaling_max_freq") {
            let actual = read(&path).unwrap_or_else(|_| "unavailable".into());
            if actual != value {
                return self.failed(&format!("fail: {path} requested {value}, read back {actual}"));
            }
        }
        self.counts.written += 1;
        self.log(&format!("write: {path} {old} -> {value}"));
        if !is_trigger {
            self.touch(format!("node\t{node}"));
        }
        true
    }

    /// Notes a change of the script that runs.
    pub fn touch(&mut self, line: String) {
        if let Some(touched) = &mut self.touched {
            if !touched.contains(&line) {
                touched.push(line);
            }
        }
    }

    pub fn has_touched(&self, node: &str) -> bool {
        self.touched.iter().flatten().any(|line| line.strip_prefix("node\t") == Some(node))
    }

    /// A script changed this node by itself, so its old value is saved now.
    pub fn changed_outside(&mut self, node: &str, old: &str) {
        let path = self.path(node);
        let now = self.read(node).unwrap_or_default();
        self.counts.written += 1;
        self.log(&format!("write: {path} {old} -> {now}"));
        if self.remember(&path, old) {
            self.touch(format!("node\t{node}"));
        }
    }

    /// For nodes that only some phones have: no "missing" line in the log.
    pub fn write_if_present(&mut self, node: &str, value: &str) -> bool {
        self.exists(node) && self.write(node, value)
    }

    fn missing(&mut self, path: &str) -> bool {
        self.counts.missing += 1;
        self.log(&format!("skip: {path} missing"));
        false
    }

    fn failed(&mut self, line: &str) -> bool {
        self.counts.failed += 1;
        self.log(line);
        false
    }

    /// Saves the first value seen in this boot, before the first change.
    fn remember(&mut self, path: &str, value: &str) -> bool {
        if value.contains('\n') {
            return false;
        }
        self.snapshot().is_some_and(|s| s.add(path, value).is_ok())
    }

    fn snapshot(&mut self) -> Option<&mut Snapshot> {
        if self.snapshot.is_none() {
            let boot = self.read("/proc/sys/kernel/random/boot_id").unwrap_or_default();
            self.snapshot = Snapshot::open(&self.dir.join("custom/kernel.snapshot"), &boot).ok();
        }
        self.snapshot.as_mut()
    }

    /// The phone's own value: the one from before this boot's first change.
    pub fn original(&mut self, node: &str) -> Option<String> {
        let now = self.read(node)?;
        let path = self.path(node);
        // Opening the record can replace the file.
        let saved = if self.dry_run { None } else { self.snapshot() };
        Some(saved.and_then(|s| s.values.get(&path).cloned()).unwrap_or(now))
    }
}

fn is_absent(e: &io::Error) -> bool {
    matches!(e.raw_os_error(), Some(libc::ENOENT | libc::ENOTDIR | libc::EISDIR))
}

fn is_unsupported(e: &io::Error) -> bool {
    matches!(e.raw_os_error(), Some(libc::EINVAL | libc::EOPNOTSUPP | libc::ENODEV))
}

/// `kernel.snapshot`: a line with the boot ID, then one `path<TAB>value` per node.
struct Snapshot {
    file: File,
    values: HashMap<String, String>,
}

impl Snapshot {
    fn open(path: &Path, boot: &str) -> io::Result<Snapshot> {
        if boot.is_empty() {
            return Err(io::ErrorKind::InvalidData.into());
        }
        let header = format!("boot={boot}");
        let text = fs::read_to_string(path).unwrap_or_default();
        let mut lines = text.lines();
        if lines.next() != Some(&header) {
            // Values of an earlier boot are not this boot's originals.
            replace(path, &format!("{header}\n"))?;
            lines = "".lines();
        }
        // A script can run beside another command, and then both may note the same node.
        // Only the first value is the phone's own.
        let mut values = HashMap::new();
        for (path, value) in lines.filter_map(|line| line.split_once('\t')) {
            values.entry(path.to_string()).or_insert_with(|| value.to_string());
        }
        Ok(Snapshot { values, file: OpenOptions::new().append(true).open(path)? })
    }

    fn add(&mut self, path: &str, value: &str) -> io::Result<()> {
        if !self.values.contains_key(path) {
            self.file.write_all(format!("{path}\t{value}\n").as_bytes())?;
            self.values.insert(path.to_string(), value.to_string());
        }
        Ok(())
    }
}

/// Replaces a private file in one step, so that nobody sees half of it.
pub fn replace(path: &Path, text: &str) -> io::Result<()> {
    let mut next = path.as_os_str().to_owned();
    next.push(".next");
    let next = PathBuf::from(next);
    let mut file = OpenOptions::new().write(true).create(true).truncate(true).mode(0o600).open(&next)?;
    file.write_all(text.as_bytes())?;
    fs::rename(&next, path)
}
