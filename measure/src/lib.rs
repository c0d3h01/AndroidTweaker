//! What the app measures itself, loaded into its process as `libmeasure.so`.
//!
//! `meter` and `nodes` know nothing about Java; `jni` is the only border.

mod jni;
pub mod meter;
pub mod nodes;
