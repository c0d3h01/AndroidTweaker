//! What the app measures and works out, loaded into its process as `libmeasure.so`.
//!
//! `jni` is the only border to Java; nothing else knows about it.

mod ask;
pub mod battery;
mod jni;
pub mod live;
pub mod meter;
pub mod nodes;
