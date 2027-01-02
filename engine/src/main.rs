//! The tweak engine: a short-lived program that the app starts through root or
//! Shizuku for each command.
//!
//! It writes kernel settings, priorities and system properties itself. Only what
//! belongs to an Android service goes through that service's own `cmd` tool.
//!
//! Environment: `MODDIR` is the folder with `custom/*.conf` and `tweaks.log`.
//! `SYSFS_ROOT` puts every kernel path under another folder, for tests.
//! `DRY_RUN=1` reports changes without making them.

mod actions;
mod charging;
mod conf;
mod device;
mod engine;
mod priority;
mod profile;
mod script;
mod tools;
mod watch;

use std::time::Duration;

use engine::Engine;
use profile::Mode;

const USAGE: &str = "usage: tweaker <command>
  apply <battery|balanced|performance|gaming>
  feature                     apply the global feature switches
  charge [reset]              enforce or release the monitor's charging hold
  doze [force|unforce|now]
  doze unlist <pkg>...        remove packages from the doze whitelist
  throttle <on|off>           thermal throttling
  clean <ram|cache|logs|trim>      one-shot maintenance
  apps                        per-app game-mode profiles
  app-modes                   what Android says about the chosen apps
  apps-standard <pkg>...      return packages to the standard game mode
  apps-unscale <pkg>...       return packages to the full resolution
  logs-restore                undo less debug logging
  scan <on|off>               Wi-Fi and Bluetooth scanning
  wifi-awake <on|off>         Wi-Fi awake while charging
  double-tap <on|off>         double tap to wake the screen
  gpu-lock off                let a MediaTek GPU choose its speed again
  low-memory default          let Android decide again when to end apps
  phantom-reset               restore the stock phantom process limit
  bloat                       remove the selected bloatware for user 0
  drain                       what each app used in the background
  sleep <pkg>...              let apps work rarely in the background
  deep-sleep <pkg>...         stop apps until the user opens them
  wake <pkg>...               end both
  bg-kill | power-save on|off | datasaver on|off
  restore <pkg>               reinstall an app removed for the user
  resolution <default|low|high|16:9>
  fps <n|0>                   refresh-rate cap
  app-fps-reset               undo the refresh rate of an app rule
  misc
  run <script> [token] [profile]   run a script of the user and show what it says
  stop <token>                end a script that was started with this token
  undo <script>               put back what a script changed
  boot-scripts [profile]      the scripts that the user wants after a restart
  check <file>                tell what a file is and what in it deserves a look
  write <node> <value>        for scripts in other languages: what `write` does in a shell
  watch <ms> <count> [pid]    live values, one line each <ms>, while the app <pid> runs";

const FAILED: i32 = 1;
const REFUSED: i32 = 2;
/// `EngineResult.EXIT_ROOT_REQUIRED` in the app.
const ROOT_REQUIRED: i32 = 126;

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let args: Vec<&str> = args.iter().map(String::as_str).collect();
    let mut engine = Engine::from_env();
    let code = run(&mut engine, &args);
    engine.finish();
    std::process::exit(code);
}

fn run(e: &mut Engine, args: &[&str]) -> i32 {
    let needs_root =
        matches!(args, ["apply" | "charge" | "misc" | "gpu-lock", ..] | ["clean", "ram" | "cache" | "trim"]);
    if needs_root && !e.is_root {
        e.print("Root access required");
        return ROOT_REQUIRED;
    }
    let ok = match *args {
        ["apply", name] => match Mode::from_name(name) {
            Some(mode) => profile::apply(e, mode),
            None => return usage(e),
        },
        ["feature"] => {
            actions::apply_features(e);
            e.print_summary();
            e.note("notify: Features applied");
            true
        }
        ["charge"] => charging::apply(e),
        ["charge", "reset"] => charging::reset(e),
        ["doze"] => actions::doze(e),
        ["doze", "force"] => actions::doze_force(e),
        ["doze", "now"] => actions::doze_now(e),
        ["doze", "unforce"] => actions::doze_unforce(e),
        ["doze", "unlist", ref packages @ ..] => actions::doze_unlist(e, packages),
        ["throttle", "on"] => actions::throttle(e, true),
        ["throttle", "off"] => actions::throttle(e, false),
        ["clean", target @ ("ram" | "cache" | "trim" | "logs")] => {
            script::run(e, &format!("clean-{target}"), None, script::WATCHED) == 0
        }
        ["run", name, ref rest @ ..] => {
            script::listen_for_stop();
            e.live = true;
            let mode = rest.get(1).and_then(|name| Mode::from_name(name));
            let code = script::run(e, name, mode, script::WATCHED);
            e.print_summary();
            return code;
        }
        ["stop", token] => script::stop(token),
        ["undo", name] => script::undo(e, name),
        ["boot-scripts", ref rest @ ..] => {
            let mode = rest.first().and_then(|name| Mode::from_name(name));
            script::run_list(e, "SCRIPTS_BOOT", mode)
        }
        ["check", file] => script::check(e, file.as_ref()),
        ["write", node, value] => {
            e.write(node, value);
            e.counts.failed == 0
        }
        ["watch", ms, count, ref app @ ..] => match (ms.parse(), count.parse()) {
            (Ok(ms), Ok(count)) => watch::watch(e, Duration::from_millis(ms), count, app.first().copied()),
            _ => return usage(e),
        },
        ["apps"] => actions::apps(e),
        ["apps-standard", ref packages @ ..] => actions::apps_standard(e, packages),
        ["apps-unscale", ref packages @ ..] => actions::apps_unscale(e, packages),
        ["app-modes"] => actions::app_modes(e),
        ["logs-restore"] => actions::logs_restore(e),
        ["scan", state @ ("on" | "off")] => actions::scan_always(e, state == "on"),
        ["wifi-awake", state @ ("on" | "off")] => actions::wifi_awake(e, state == "on"),
        ["double-tap", state @ ("on" | "off")] => actions::double_tap(e, state == "on"),
        ["gpu-lock", "off"] => {
            profile::release_gpu(e);
            true
        }
        ["low-memory", "default"] => actions::low_memory_default(e),
        ["phantom-reset"] => actions::phantom_reset(e),
        ["bloat"] => actions::remove_bloat(e),
        ["drain"] => actions::drain(e),
        ["sleep", ref packages @ ..] => actions::sleep(e, packages),
        ["deep-sleep", ref packages @ ..] => actions::deep_sleep(e, packages),
        ["wake", ref packages @ ..] => actions::wake(e, packages),
        ["bg-kill"] => e.cmd(&["activity", "kill-all"]),
        ["power-save", state @ ("on" | "off")] => actions::power_saver(e, state == "on"),
        ["datasaver", state @ ("on" | "off")] => actions::data_saver(e, state == "on"),
        ["restore", package] => actions::restore_app(e, package),
        ["resolution", name] => actions::set_resolution(e, name),
        ["fps", hz] => actions::set_peak_fps(e, hz),
        ["app-fps-reset"] => actions::app_fps(e, None),
        ["misc"] => actions::misc(e),
        ["stock", ..] => {
            e.print("Live stock restore is disabled. Turn off Reapply on boot and restart.");
            return REFUSED;
        }
        _ => return usage(e),
    };
    if ok {
        0
    } else {
        FAILED
    }
}

fn usage(e: &mut Engine) -> i32 {
    e.print(USAGE);
    FAILED
}

#[cfg(test)]
mod tests;
