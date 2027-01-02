//! What the app measures and works out, loaded into its process as `libmeasure.so`.
//!
//! `jni` is the only border to Java; nothing else knows about it.

mod ask;
pub mod automatic;
pub mod battery;
pub mod detect;
pub mod device;
pub mod engine;
pub mod history;
mod jni;
pub mod live;
pub mod logs;
pub mod meter;
pub mod monitor;
pub mod nodes;
pub mod pattern;
pub mod scripts;
pub mod settings;
pub mod sleep;
pub mod units;
pub mod updates;
