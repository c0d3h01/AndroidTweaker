//! Reads the `KEY=value` files that the app writes.

use std::collections::HashMap;
use std::io;
use std::path::Path;

pub fn load(path: &Path) -> io::Result<HashMap<String, String>> {
    Ok(parse(&std::fs::read_to_string(path)?))
}

/// Accepts `KEY=value` and `KEY="value"`. Anything else is ignored, never run.
pub fn parse(text: &str) -> HashMap<String, String> {
    text.lines()
        .filter_map(|line| line.trim().split_once('='))
        .filter(|(key, _)| {
            !key.is_empty() && key.bytes().all(|b| b.is_ascii_uppercase() || b.is_ascii_digit() || b == b'_')
        })
        .map(|(key, value)| (key.to_string(), value.trim_matches('"').to_string()))
        .collect()
}
