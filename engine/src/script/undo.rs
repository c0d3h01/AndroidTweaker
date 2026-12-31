//! What a script of the user changed, and how that is put back.

use std::collections::BTreeMap;
use std::fs::{self, File, OpenOptions};
use std::io::Read;
use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
use std::path::PathBuf;

use super::check::kernel_paths;
use super::is_name;
use crate::actions;
use crate::engine::{replace, Engine};
use crate::profile;

/// The kernel files that a script names in full, with their values.
pub(super) fn watch(e: &Engine, text: &str) -> BTreeMap<String, String> {
    let paths = kernel_paths(text).into_iter().take(200);
    paths.filter_map(|path| Some((quick(&e.path(&path))?, path))).map(|(value, path)| (path, value)).collect()
}

/// A setting that can be changed. Others, such as `/proc/kmsg`, may wait for ever.
fn quick(path: &str) -> Option<String> {
    let about = fs::metadata(path).ok()?;
    if !about.is_file() || about.permissions().mode() & 0o600 != 0o600 {
        return None;
    }
    let file: File = OpenOptions::new().read(true).custom_flags(libc::O_NONBLOCK).open(path).ok()?;
    let mut text = String::new();
    file.take(4096).read_to_string(&mut text).ok()?;
    let text = text.trim_end().replace('\t', " ");
    (!text.is_empty() && !text.contains('\n')).then_some(text)
}

pub(super) fn compare(e: &mut Engine, before: BTreeMap<String, String>) {
    for (node, old) in before {
        let now = quick(&e.path(&node));
        if now.is_some_and(|now| now != old) && !e.has_touched(&node) {
            e.changed_outside(&node, &old);
        }
    }
}

fn undo_file(e: &Engine, name: &str) -> PathBuf {
    e.dir.join(format!("custom/undo/{name}"))
}

/// Adds to what earlier runs changed.
pub(super) fn keep_touched(e: &Engine, name: &str, touched: &[String]) -> bool {
    if touched.is_empty() || e.dry_run {
        return true;
    }
    let file = undo_file(e, name);
    let mut text = fs::read_to_string(&file).unwrap_or_default();
    for line in touched {
        if !text.lines().any(|known| known == line) {
            text.push_str(line);
            text.push('\n');
        }
    }
    file.parent().is_some_and(|folder| fs::create_dir_all(folder).is_ok()) && replace(&file, &text).is_ok()
}

/// Puts back what a script of the user changed. After a restart the kernel has done that.
pub fn undo(e: &mut Engine, name: &str) -> bool {
    if !is_name(name) {
        return false;
    }
    let file = undo_file(e, name);
    let text = fs::read_to_string(&file).unwrap_or_default();
    if text.is_empty() {
        e.log(&format!("undo: nothing to undo for {name}"));
        return true;
    }
    let mut left = String::new();
    for line in text.lines() {
        let ok = match *line.split('\t').collect::<Vec<_>>() {
            ["node", node] => {
                let failed = e.counts.failed;
                profile::while_gaming(e, false, node, "");
                e.counts.failed == failed
            }
            ["setting", table, key, value] => actions::release_setting(e, table, key, value),
            _ => true,
        };
        if !ok {
            left.push_str(line);
            left.push('\n');
        }
    }
    if !e.dry_run {
        let _ = if left.is_empty() { fs::remove_file(&file) } else { replace(&file, &left) };
    }
    e.log(&if left.is_empty() {
        format!("undo: {name} undone")
    } else {
        format!("undo: part of {name} is left")
    });
    left.is_empty()
}
