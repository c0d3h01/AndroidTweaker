//! Game modes, and apps that come with the phone.

use crate::engine::Engine;

/// How much of its width and height a game with a lower resolution keeps.
const SCALE: &str = "0.7";

/// Heavy apps get Android's performance game mode, light ones its battery mode.
pub fn apps(e: &mut Engine) -> bool {
    let heavy = e.feature("FEATURE_HEAVY");
    let mut ok = true;
    for package in heavy.split_whitespace() {
        ok &= if is_in(e, "FEATURE_SCALED", package) {
            lower_resolution(e, package)
        } else {
            game_mode(e, "performance", package)
        };
    }
    for package in e.feature("FEATURE_LIGHT").split_whitespace() {
        ok &= game_mode(e, "battery", package);
    }
    // Versions before 21 wrote the list here too, where it had no use.
    if !heavy.is_empty() && e.setting("system", "rt_pkg_black_list").as_ref() == Some(&heavy) {
        e.delete_setting("system", "rt_pkg_black_list");
    }
    ok
}

fn is_in(e: &Engine, list: &str, package: &str) -> bool {
    e.feature(list).split_whitespace().any(|name| name == package)
}

/// Android refuses a mode that the app doesn't support, which is most apps that aren't games.
fn set_mode(e: &mut Engine, mode: &str, package: &str) -> (bool, String) {
    let (set, text) = e.tool_output("cmd", &["game", "mode", mode, package]);
    (set, one_line(&text))
}

/// Logs the reason that Android gives, because a missing app or one that isn't a game is refused too.
fn game_mode(e: &mut Engine, mode: &str, package: &str) -> bool {
    let (set, answer) = set_mode(e, mode, package);
    let result = if set { format!("-> {mode}") } else { format!("not in {mode} mode: {answer}") };
    e.log(&format!("apps: {package} {result}"));
    set
}

fn one_line(text: &str) -> String {
    text.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// For games without a performance mode. Android 14 and newer let every game run in a mode with
/// values of our own.
fn lower_resolution(e: &mut Engine, package: &str) -> bool {
    let (set, answer) = e.tool_output("cmd", &["game", "set", "--downscale", SCALE, package]);
    if !set {
        e.log(&format!("apps: {package} no lower resolution: {}", one_line(&answer)));
        return false;
    }
    // Mode 4 is the custom one. Some phones say yes and keep the full resolution. Samsung's Android 17 does.
    let (_, configs) = e.tool_output("cmd", &["game", "list-configs", package]);
    if configs.contains(&format!("Game Mode:4,Scaling:{SCALE},")) {
        e.log(&format!("apps: {package} -> {SCALE} of the resolution"));
        return true;
    }
    e.log(&format!("apps: {package} no lower resolution: this phone ignores it"));
    game_mode(e, "standard", package);
    false
}

/// What Android says about every chosen app, for `appModes` in `measure/src/engine.rs`.
pub fn app_modes(e: &mut Engine) -> bool {
    for (list, mode) in [("FEATURE_HEAVY", "performance"), ("FEATURE_LIGHT", "battery")] {
        for package in e.feature(list).split_whitespace() {
            let (_, mut answer) = e.tool_output("cmd", &["game", "list-modes", package]);
            // Android 13 and older can't list them. There, only setting the chosen mode again tells.
            if answer.contains("Unknown command") {
                let (set, refusal) = set_mode(e, mode, package);
                answer = if set { format!("current mode: {mode}") } else { refusal };
            }
            e.print(&format!("mode {package} {}", one_line(&answer)));
        }
    }
    true
}

pub fn apps_standard(e: &mut Engine, packages: &[&str]) -> bool {
    for package in packages {
        game_mode(e, "standard", package);
    }
    if e.feature("FEATURE_HEAVY").is_empty() {
        e.delete_setting("system", "rt_pkg_black_list");
    }
    true
}

/// Back to the full resolution, and to the mode that the app is still chosen for.
pub fn apps_unscale(e: &mut Engine, packages: &[&str]) -> bool {
    for package in packages {
        let (undone, answer) = e.tool_output("cmd", &["game", "set", "--downscale", "disable", package]);
        if !undone {
            e.log(&format!("apps: {package} kept its lower resolution: {}", one_line(&answer)));
        }
        game_mode(e, "standard", package);
        for (list, mode) in [("FEATURE_HEAVY", "performance"), ("FEATURE_LIGHT", "battery")] {
            if is_in(e, list, package) {
                game_mode(e, mode, package);
            }
        }
    }
    true
}

pub fn remove_bloat(e: &mut Engine) -> bool {
    let mut all_removed = true;
    for package in e.feature("FEATURE_BLOAT").split_whitespace() {
        let (removed, output) = e.tool_output("cmd", &["package", "uninstall", "-k", "--user", "0", package]);
        e.print(output.trim_end());
        if removed {
            e.log(&format!("clean: removed {package} for user 0"));
        } else if output.contains("not installed for") {
            e.log(&format!("clean: {package} was already removed"));
        } else {
            e.log(&format!("clean: could not remove {package} for user 0"));
            all_removed = false;
        }
    }
    all_removed
}

pub fn restore_app(e: &mut Engine, package: &str) -> bool {
    let (restored, output) = e.tool_output("cmd", &["package", "install-existing", "--user", "0", package]);
    e.print(output.trim_end());
    if restored {
        e.log(&format!("clean: restored {package} for user 0"));
    }
    restored
}
