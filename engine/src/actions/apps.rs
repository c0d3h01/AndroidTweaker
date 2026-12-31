//! Game modes, and apps that come with the phone.

use crate::engine::Engine;

/// Heavy apps get Android's performance game mode, light ones its battery mode.
pub fn apps(e: &mut Engine) -> bool {
    let heavy = e.feature("FEATURE_HEAVY");
    let mut ok = game_mode(e, "performance", heavy.split_whitespace());
    let light = e.feature("FEATURE_LIGHT");
    ok &= game_mode(e, "battery", light.split_whitespace());
    // Versions before 21 wrote the list here too, where it had no use.
    if !heavy.is_empty() && e.setting("system", "rt_pkg_black_list").as_ref() == Some(&heavy) {
        e.delete_setting("system", "rt_pkg_black_list");
    }
    ok
}

/// Android refuses a mode that the app doesn't support, which is most apps that aren't games.
fn game_mode<'a>(e: &mut Engine, mode: &str, packages: impl Iterator<Item = &'a str>) -> bool {
    let mut ok = true;
    for package in packages {
        let (set, _) = e.tool_output("cmd", &["game", "mode", mode, package]);
        let result = if set { "->" } else { "doesn't support" };
        e.log(&format!("apps: {package} {result} {mode}"));
        ok &= set;
    }
    ok
}

pub fn apps_standard(e: &mut Engine, packages: &[&str]) -> bool {
    game_mode(e, "standard", packages.iter().copied());
    if e.feature("FEATURE_HEAVY").is_empty() {
        e.delete_setting("system", "rt_pkg_black_list");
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
