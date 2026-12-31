//! What the app reads from and writes into tweak scripts.

use std::collections::{BTreeMap, BTreeSet};

use serde::{Deserialize, Serialize};

use crate::settings::join;

const LONGEST_ID: usize = 40;
const HEADER_LINES: usize = 30;

/// The value of a `# <name>: value` line at the top of a script.
pub fn field(name: &str, text: &str) -> Option<String> {
    let header = text
        .lines()
        .take(HEADER_LINES)
        .map(str::trim)
        .take_while(|line| line.is_empty() || line.starts_with('#'));
    header.filter_map(|line| line.strip_prefix('#')?.split_once(':')).find_map(|(key, value)| {
        let value = value.trim();
        (key.trim_start().eq_ignore_ascii_case(name) && !value.is_empty()).then(|| value.to_string())
    })
}

/// A plain file name that none of the `taken` ones has. The engine accepts no other. The name
/// comes with its accents as letters of their own.
pub fn free_id(name: &str, taken: &BTreeSet<String>) -> String {
    let accent = |letter: &char| matches!(letter, '\u{300}'..='\u{36f}' | '\u{1ab0}'..='\u{1aff}' | '\u{1dc0}'..='\u{1dff}' | '\u{20d0}'..='\u{20ff}' | '\u{fe20}'..='\u{fe2f}');
    let lower: String = name.to_lowercase().chars().filter(|letter| !accent(letter)).collect();
    let words: Vec<&str> = lower
        .split(|letter: char| !letter.is_ascii_lowercase() && !letter.is_ascii_digit())
        .filter(|word| !word.is_empty())
        .collect();
    let plain = words.join("-");
    let plain = plain[..plain.len().min(LONGEST_ID)].trim_end_matches('-');
    let plain = if plain.is_empty() { "script" } else { plain };
    let numbered = (2..).map(|number| format!("{plain}-{number}"));
    std::iter::once(plain.to_string())
        .chain(numbered)
        .find(|id| !taken.contains(id))
        .expect("numbers don't end")
}

/// A program keeps its name, because scripts call it by that. Nothing for one that no shell
/// could call.
pub fn tool_name(file: &str) -> Option<String> {
    let name = file.trim();
    let letter = |byte: u8| byte.is_ascii_alphanumeric() || byte == b'_';
    let good = name.bytes().next().is_some_and(letter)
        && name.bytes().all(|byte| letter(byte) || b"._+-".contains(&byte));
    (good && name.len() <= 64).then(|| name.to_string())
}

/// Line ends of Windows would become part of every last word.
pub fn clean(text: &str) -> String {
    let mut text = text.strip_prefix('\u{feff}').unwrap_or(text).replace("\r\n", "\n");
    if !text.is_empty() && !text.ends_with('\n') {
        text.push('\n');
    }
    text
}

/// The start of a new script: how to change a value so that it can be undone.
pub fn template(name: &str, about: &str) -> String {
    header(name, about)
        + r#"# write FILE VALUE            changes a kernel setting and remembers the old value
# tune FILE a b c             one value each for battery, balanced and performance
# setting put global KEY 1    changes a setting of Android
# log "text"                  shows up in the output

log "Mode: $MODE"
"#
}

/// A script that only starts the program `tool`.
pub fn tool_template(tool: &str, about: &str) -> String {
    header(tool, about) + tool + "\n"
}

fn header(name: &str, about: &str) -> String {
    let line = |text: &str| join(text.split_whitespace());
    format!("#!/system/bin/sh\n# name: {}\n# about: {}\n\n", line(name), line(about))
}

/// What the user chose for one script: when it runs by itself.
#[derive(Clone, Debug, Deserialize)]
pub struct Choice {
    runs: BTreeSet<String>,
}

/// The scripts that run at a moment, such as `boot` or `gaming`.
pub fn at<'a>(choices: &'a BTreeMap<String, Choice>, moment: &str) -> Vec<&'a str> {
    let plain = |id: &str| {
        id.len() <= 64
            && !id.starts_with('-')
            && !id.is_empty()
            && id.bytes().all(|byte| byte.is_ascii_lowercase() || byte.is_ascii_digit() || byte == b'-')
    };
    choices
        .iter()
        .filter(|(id, choice)| choice.runs.contains(moment) && plain(id))
        .map(|(id, _)| id.as_str())
        .collect()
}

/// `SCRIPTS_<moment>="id id"` lines for the engine.
pub fn conf(choices: &BTreeMap<String, Choice>, moments: &[String]) -> String {
    moments
        .iter()
        .map(|moment| format!("SCRIPTS_{}=\"{}\"\n", moment.to_uppercase(), join(at(choices, moment))))
        .collect()
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "UPPERCASE")]
pub enum Kind {
    Shell,
    Script,
    Program,
    Data,
}

/// A risk and the first line that has it, named as Kotlin's `Pair` is.
#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Risk {
    first: String,
    second: i32,
}

/// What `check` of the engine found in a file.
#[derive(Clone, Debug, PartialEq, Serialize)]
pub struct Review {
    kind: Kind,
    program: Option<String>,
    machine: Option<String>,
    fits: bool,
    mistake: Option<String>,
    risks: Vec<Risk>,
    files: Vec<String>,
}

/// Nothing when the engine couldn't read the file.
pub fn review(output: &str) -> Option<Review> {
    const RISKS: [&str; 9] =
        ["partitions", "system", "deletes", "security", "heat", "restarts", "network", "apps", "hidden"];
    let all = |name| {
        let fields = output.lines().filter_map(|line| line.split_once(": "));
        fields.filter(move |(key, _)| *key == name).map(|(_, value)| value.trim())
    };
    let one = |name| all(name).next().map(str::to_string);
    let kind = match all("kind").next()? {
        "shell" => Kind::Shell,
        "script" => Kind::Script,
        "program" => Kind::Program,
        "data" => Kind::Data,
        _ => return None,
    };
    let risk = |value: &str| {
        let (name, line) = value.split_once(' ').filter(|(name, _)| RISKS.contains(name))?;
        Some(Risk { first: name.to_uppercase(), second: line.parse().ok()? })
    };
    Some(Review {
        kind,
        program: one("program"),
        machine: one("machine"),
        fits: all("fits").next() != Some("false"),
        mistake: one("mistake"),
        risks: all("risk").filter_map(risk).collect(),
        files: all("file").map(str::to_string).collect(),
    })
}
