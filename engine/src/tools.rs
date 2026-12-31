//! Android's own tools and system properties.
//!
//! `settings`, `am` and `pm` are shell scripts that start `cmd`, so this calls
//! `cmd` directly. Commands that don't depend on each other run side by side.

use std::process::{Command, Stdio};

use crate::engine::Engine;

/// More at once would only queue up in the system server.
const MAX_RUNNING: usize = 6;

impl Engine {
    /// Runs a tool and waits for it. True if it succeeded.
    pub fn tool(&mut self, program: &str, args: &[&str]) -> bool {
        if self.pretend(program, args) {
            return true;
        }
        let status = Command::new(program)
            .args(args)
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .status();
        status.is_ok_and(|s| s.success())
    }

    /// Like [`Engine::tool`], and passes its output on to the app.
    pub fn tool_output(&mut self, program: &str, args: &[&str]) -> (bool, String) {
        if self.pretend(program, args) {
            let line = format!("{program} {}", args.join(" "));
            return self.answers.get(&line).cloned().unwrap_or((true, String::new()));
        }
        match Command::new(program).args(args).stdin(Stdio::null()).output() {
            Ok(result) => {
                let mut text = String::from_utf8_lossy(&result.stdout).into_owned();
                text.push_str(&String::from_utf8_lossy(&result.stderr));
                (result.status.success(), text)
            }
            Err(e) => (false, format!("{program}: {e}")),
        }
    }

    /// Starts a tool whose result nothing else needs. [`Engine::finish`] waits for it.
    pub fn start(&mut self, program: &str, args: &[&str]) {
        if self.pretend(program, args) {
            return;
        }
        if self.running.len() >= MAX_RUNNING {
            let _ = self.running.remove(0).wait();
        }
        let child = Command::new(program)
            .args(args)
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .spawn();
        self.running.extend(child);
    }

    pub fn wait_for_tools(&mut self) {
        for mut child in self.running.drain(..) {
            let _ = child.wait();
        }
    }

    pub fn cmd(&mut self, args: &[&str]) -> bool {
        self.tool("cmd", args)
    }

    /// An Android setting, `null` when it isn't set, or nothing when it can't be read.
    /// Tables of `settings` and namespaces of `device_config` work the same way.
    pub fn setting(&mut self, table: &str, key: &str) -> Option<String> {
        if self.trace.is_some() {
            return Some(self.settings.get(key).cloned().unwrap_or_else(|| "null".into()));
        }
        // Reading is harmless, so a dry run does it too.
        let result =
            Command::new("cmd").args([owner(table), "get", table, key]).stdin(Stdio::null()).output().ok()?;
        let text = String::from_utf8_lossy(&result.stdout).trim().to_string();
        (result.status.success() && !text.is_empty() && !text.contains(['|', '\n'])).then_some(text)
    }

    pub fn put_setting(&mut self, table: &str, key: &str, value: &str) {
        self.start("cmd", &[owner(table), "put", table, key, value]);
        if self.trace.is_some() {
            self.settings.insert(key.into(), value.into());
        }
    }

    pub fn delete_setting(&mut self, table: &str, key: &str) {
        self.start("cmd", &[owner(table), "delete", table, key]);
        if self.trace.is_some() {
            self.settings.remove(key);
        }
    }

    /// A system property, or an empty text when it isn't set.
    pub fn property(&self, name: &str) -> String {
        #[cfg(target_os = "android")]
        if self.trace.is_none() {
            let mut value = [0u8; libc::PROP_VALUE_MAX as usize];
            let Ok(name) = std::ffi::CString::new(name) else {
                return String::new();
            };
            // Safety: the name ends with a zero byte, and the buffer has the size that
            // the function may fill.
            let length = unsafe { libc::__system_property_get(name.as_ptr(), value.as_mut_ptr().cast()) };
            return String::from_utf8_lossy(&value[..length.max(0) as usize]).into_owned();
        }
        self.properties.get(name).cloned().unwrap_or_default()
    }

    /// What `setprop` does, without starting it.
    pub fn set_property(&mut self, name: &str, value: &str) {
        if self.pretend("setprop", &[name, value]) {
            self.properties.insert(name.into(), value.into());
        } else {
            #[cfg(target_os = "android")]
            if let (Ok(name), Ok(value)) = (std::ffi::CString::new(name), std::ffi::CString::new(value)) {
                // Safety: both strings end with a zero byte and outlive the call.
                unsafe { libc::__system_property_set(name.as_ptr(), value.as_ptr()) };
            }
        }
    }

    fn pretend(&mut self, program: &str, args: &[&str]) -> bool {
        let line = || format!("{program} {}", args.join(" "));
        if let Some(trace) = &mut self.trace {
            trace.push(line());
            return true;
        }
        if self.dry_run {
            self.log(&format!("dry-run: {}", line()));
            return true;
        }
        false
    }
}

/// The service that holds a table.
fn owner(table: &str) -> &'static str {
    match table {
        "global" | "secure" | "system" => "settings",
        _ => "device_config",
    }
}

/// Whether Magisk's `resetprop`, which can change read-only properties, is there.
pub fn has_resetprop() -> bool {
    std::env::var_os("PATH")
        .is_some_and(|path| std::env::split_paths(&path).any(|dir| dir.join("resetprop").is_file()))
}
