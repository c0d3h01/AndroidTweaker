//! Looks at a script before it runs.

use std::fs;
use std::path::Path;
use std::process::{Command, Stdio};

use super::{reader, search_path, system_shell, Reader};
use crate::engine::Engine;

/// What the shell says about a script it can't read, without running it.
pub(super) fn mistake(shell: &str, file: &Path) -> Option<String> {
    let result = Command::new(shell).arg("-n").arg(file).stdin(Stdio::null()).output().ok()?;
    if result.status.success() {
        return None;
    }
    let text = String::from_utf8_lossy(&result.stderr);
    let line = text.lines().find(|line| !line.trim().is_empty()).unwrap_or("it can't be read");
    // `<file>[3]: syntax error` or `<shell>: 3: <file>: Syntax error`
    let name = file.to_string_lossy();
    let line = line.replace(&format!("{name}: "), "").replace(&*name, "line ");
    Some(line.trim_start_matches(&format!("{shell}: ")).trim().to_string())
}

/// Paths under `/proc` and `/sys` without variables or patterns, and outside of comments.
pub(super) fn kernel_paths(text: &str) -> Vec<String> {
    let mut paths = Vec::new();
    for line in text.lines().map(code) {
        for start in ["/proc/", "/sys/"] {
            for (at, _) in line.match_indices(start) {
                let before = line[..at].chars().next_back();
                if before.is_some_and(|c| c.is_alphanumeric() || "/}._-*$".contains(c)) {
                    continue;
                }
                let end = |c: char| c.is_whitespace() || "\"'`;|&()<>{}\\,".contains(c);
                let path = line[at..].split(end).next().unwrap_or_default().trim_end_matches('/');
                let plain = !path.contains(['$', '*', '?', '[']) && !path.contains("..");
                if plain && path.matches('/').count() > 1 && !paths.iter().any(|known| known == path) {
                    paths.push(path.to_string());
                }
            }
        }
    }
    paths
}

/// A line without its comment. A `#` inside of quotes can cut it too early, which only
/// matters for what is shown, so [`risks`] looks at whole lines instead.
pub(super) fn code(line: &str) -> &str {
    if line.trim_start().starts_with('#') {
        return "";
    }
    line.split_once(" #").map_or(line, |(code, _)| code)
}

/// What deserves a look: the kind and the number of its first line. This reads words, so
/// it can't know what a script does that hides them.
fn risks(text: &str) -> Vec<(&'static str, usize)> {
    let mut found: Vec<(&'static str, usize)> = Vec::new();
    for (index, line) in text.lines().enumerate().filter(|(_, line)| !line.trim_start().starts_with('#')) {
        let split = |c: char| c.is_whitespace() || "\"'`;|&()<>{}=".contains(c);
        let words: Vec<&str> = line.split(split).filter(|word| !word.is_empty()).collect();
        // `/system/bin/rm` is `rm` too.
        let programs: Vec<&str> = words.iter().map(|word| word.rsplit('/').next().unwrap_or(word)).collect();
        let calls = |names: &[&str]| programs.iter().any(|word| names.contains(word));
        let mut add = |kind| {
            if !found.iter().any(|(known, _)| *known == kind) {
                found.push((kind, index + 1));
            }
        };
        let formats = programs.iter().any(|word| word.starts_with("mkfs"));
        if formats
            || calls(&["dd", "flash_image", "blkdiscard", "sgdisk", "parted", "make_ext4fs"])
            || line.contains("/dev/block")
        {
            add("partitions");
        }
        if calls(&["rm", "rmdir", "unlink", "shred", "empty_folder"]) || words.contains(&"-delete") {
            add("deletes");
        }
        if calls(&["reboot", "shutdown"]) || line.contains("sysrq") || line.contains("sys.powerctl") {
            add("restarts");
        }
        if calls(&["setenforce", "magiskpolicy", "supolicy", "ksud", "apd", "magisk"])
            || line.contains("/sys/fs/selinux")
        {
            add("security");
        }
        let system = ["/system", "/vendor", "/product", "/data/adb"];
        let mounts = calls(&["mount", "umount"]);
        let writes =
            line.contains('>') || calls(&["cp", "mv", "ln", "chmod", "chown", "tee", "touch", "sed"]);
        // Programs start with these paths as well, so only as something to change.
        let target = words.iter().skip(1).any(|w| {
            system.iter().any(|folder| {
                w.strip_prefix(folder).is_some_and(|rest| rest.is_empty() || rest.starts_with('/'))
            })
        });
        if mounts || writes && target {
            add("system");
        }
        if calls(&["curl", "wget", "nc", "ncat", "ssh", "scp", "ftpget", "telnet"])
            || line.contains("/dev/tcp/")
        {
            add("network");
        }
        let thermal = line.contains("thermal") || line.contains("throttl");
        if thermal && !line.trim_start().starts_with("log ") {
            add("heat");
        }
        let packages = calls(&["pm", "package"]);
        if packages && calls(&["uninstall", "clear", "disable", "disable-user", "hide", "suspend", "install"])
        {
            add("apps");
        }
        if calls(&["eval", "base64", "xxd", "openssl"]) || line.contains("sh -c") {
            add("hidden");
        }
    }
    found.sort_by_key(|(_, line)| *line);
    found
}

/// The computers that programs can be made for, as in the header of the file.
fn machine(head: &[u8]) -> Option<&'static str> {
    let number = u16::from_le_bytes([*head.get(18)?, *head.get(19)?]);
    head.starts_with(b"\x7fELF").then_some(match number {
        183 => "aarch64",
        40 => "arm",
        62 => "x86_64",
        3 => "x86",
        _ => "other",
    })
}

/// Tells the app about a file, as `name: value` lines. Runs nothing of it, and needs no root.
pub fn check(e: &mut Engine, file: &Path) -> bool {
    let Ok(bytes) = fs::read(file) else {
        e.print("kind: missing");
        return false;
    };
    if let Some(machine) = machine(&bytes) {
        // Phones with 64 bits often run programs for 32 bits, but not all still do.
        e.print("kind: program");
        e.print(&format!("machine: {machine}"));
        e.print(&format!("fits: {}", machine == std::env::consts::ARCH));
        return true;
    }
    if bytes.contains(&0) {
        e.print("kind: data");
        return true;
    }
    let text = String::from_utf8_lossy(&bytes).into_owned();
    match reader(&text, &search_path(e)) {
        Reader::Shell(shell) => {
            e.print("kind: shell");
            // A shell of the user's own may need rights that the app doesn't have.
            let shell = if Path::new(&shell).is_file() { shell } else { system_shell() };
            if let Some(mistake) = mistake(&shell, file) {
                e.print(&format!("mistake: {mistake}"));
            }
        }
        Reader::Program(words) => {
            e.print("kind: script");
            e.print(&format!("program: {}", words.join(" ")));
        }
    }
    for (kind, line) in risks(&text) {
        e.print(&format!("risk: {kind} {line}"));
    }
    for path in kernel_paths(&text) {
        e.print(&format!("file: {path}"));
    }
    true
}
