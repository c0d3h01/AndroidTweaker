//! The user's settings: what is allowed.

use std::ops::RangeInclusive;

use serde::{Deserialize, Serialize};

pub const FPS: RangeInclusive<i32> = 30..=240;
pub const CEILING: RangeInclusive<i32> = 20..=100;

/// The codes are stored on phones, so they never change. 3 was retired.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Profile {
    Battery,
    Balanced,
    Performance,
    Gaming,
}

impl Profile {
    pub fn code(self) -> i32 {
        match self {
            Profile::Battery => 1,
            Profile::Balanced => 2,
            Profile::Performance => 4,
            Profile::Gaming => 5,
        }
    }

    pub fn from_code(code: i32) -> Option<Profile> {
        [Profile::Battery, Profile::Balanced, Profile::Performance, Profile::Gaming]
            .into_iter()
            .find(|profile| profile.code() == code)
    }
}

/// Zero turns a setting off; anything else has to be in `range`.
pub fn zero_or(value: i32, range: RangeInclusive<i32>) -> i32 {
    if value == 0 {
        0
    } else {
        value.clamp(*range.start(), *range.end())
    }
}

/// A name like `com.example.app`, or nothing for text that could be anything else.
pub fn clean_package(name: &str) -> Option<String> {
    let name = name.trim();
    let word = |part: &str| {
        !part.is_empty() && part.bytes().all(|byte| byte.is_ascii_alphanumeric() || byte == b'_')
    };
    (name.contains('.') && name.split('.').all(word)).then(|| name.to_string())
}
