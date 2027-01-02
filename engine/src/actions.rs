//! Everything outside the profiles: feature switches and one-time actions.

mod apps;
mod cleanup;
mod display;
mod memory;
mod network;
mod power;
mod settings;
mod sleep;

use crate::engine::Engine;
pub use apps::{app_modes, apps, apps_standard, apps_unscale, remove_bloat, restore_app};
use cleanup::cleanup;
pub use cleanup::{empty_folder, logs_restore, misc, phantom_reset};
#[cfg(test)]
pub use display::physical_size;
pub use display::{app_fps, double_tap, set_peak_fps, set_resolution};
pub use memory::low_memory_default;
use memory::set_low_memory;
use network::network;
pub use network::{scan_always, wifi_awake};
pub use power::{
    data_saver, doze, doze_force, doze_now, doze_unforce, doze_unlist, gaming_throttle, power_saver, throttle,
};
pub use settings::{hold_setting, release_setting};
pub use sleep::{deep_sleep, drain, sleep, wake};

/// The switches that go with every profile.
pub fn apply_features(e: &mut Engine) {
    doze(e);
    cleanup(e);
    network(e);
    let low_memory = e.feature("FEATURE_LOW_MEMORY");
    if !low_memory.is_empty() {
        set_low_memory(e, &low_memory);
    }
    apps(e);
    // A switch that is off leaves the phone alone. Turning it off runs its own undo command.
    if e.is_root && e.feature("FEATURE_THROTTLE_OFF") == "1" {
        throttle(e, false);
    }
    if e.feature("FEATURE_DOUBLE_TAP") == "1" {
        double_tap(e, true);
    }
    let resolution = e.feature("RESOLUTION");
    if !matches!(resolution.as_str(), "" | "default") {
        set_resolution(e, &resolution);
    }
    let fps = e.feature("PEAK_FPS");
    if !matches!(fps.as_str(), "" | "0") {
        set_peak_fps(e, &fps);
    }
}
