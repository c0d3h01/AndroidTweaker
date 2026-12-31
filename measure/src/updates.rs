//! Finds the release to offer.

use std::cmp::Ordering;

use serde::{Deserialize, Serialize};

/// A version as in release tags, such as `v3.1.0` or `3.1.0-beta.2`.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Version {
    major: i32,
    minor: i32,
    patch: i32,
    pre_release: Vec<String>,
}

impl Version {
    pub fn parse(text: &str) -> Option<Version> {
        let text = text.trim();
        let text = text.strip_prefix(['v', 'V']).unwrap_or(text);
        let word = |part: &str| {
            !part.is_empty() && part.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
        };
        let (text, build) = text.split_once('+').map_or((text, None), |(text, build)| (text, Some(build)));
        let (numbers, pre) = text.split_once('-').map_or((text, None), |(numbers, pre)| (numbers, Some(pre)));
        if !build.is_none_or(word) || !pre.is_none_or(word) {
            return None;
        }
        let digits = |part: &str| part.bytes().all(|b| b.is_ascii_digit()).then(|| part.parse().ok())?;
        let numbers: Vec<i32> = numbers.split('.').map(digits).collect::<Option<_>>()?;
        let (major, minor, patch) = match numbers[..] {
            [major, minor] => (major, minor, 0),
            [major, minor, patch] => (major, minor, patch),
            _ => return None,
        };
        let pre_release = pre.map_or(Vec::new(), |pre| pre.split('.').map(str::to_string).collect());
        Some(Version { major, minor, patch, pre_release })
    }

    fn stable(&self) -> bool {
        self.pre_release.is_empty()
    }

    fn name(&self) -> String {
        let numbers = format!("{}.{}.{}", self.major, self.minor, self.patch);
        if self.stable() {
            numbers
        } else {
            format!("{numbers}-{}", self.pre_release.join("."))
        }
    }
}

impl Ord for Version {
    /// As semver.org says: a pre-release comes before its release, and numbers before words.
    fn cmp(&self, other: &Version) -> Ordering {
        let part = |a: &String, b: &String| match (a.parse::<i32>(), b.parse::<i32>()) {
            (Ok(a), Ok(b)) => a.cmp(&b),
            (Ok(_), Err(_)) => Ordering::Less,
            (Err(_), Ok(_)) => Ordering::Greater,
            _ => a.cmp(b),
        };
        let parts = || {
            let mut pairs = self.pre_release.iter().zip(&other.pre_release);
            let first = pairs.find_map(|(a, b)| Some(part(a, b)).filter(|order| order.is_ne()));
            first.unwrap_or(self.pre_release.len().cmp(&other.pre_release.len()))
        };
        (self.major, self.minor, self.patch, self.stable())
            .cmp(&(other.major, other.minor, other.patch, other.stable()))
            .then_with(parts)
    }
}

impl PartialOrd for Version {
    fn partial_cmp(&self, other: &Version) -> Option<Ordering> {
        Some(self.cmp(other))
    }
}

/// The parts of a GitHub release that matter here.
#[derive(Clone, Debug, Deserialize)]
pub struct Release {
    tag_name: String,
    name: Option<String>,
    body: Option<String>,
    draft: bool,
    prerelease: bool,
    html_url: String,
    published_at: Option<String>,
    assets: Vec<Asset>,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct Asset {
    name: String,
    browser_download_url: String,
    size: i64,
    /// `sha256:<hex>` when GitHub computed it.
    digest: Option<String>,
    content_type: Option<String>,
}

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Update {
    version: Version,
    tag: String,
    title: String,
    notes: String,
    page_url: String,
    published_at: Option<String>,
    apk: Asset,
    sha256: Option<String>,
    checksum_asset: Option<Asset>,
}

/// The newest stable release above `current` with an APK. An APK that names its build number
/// must have a higher one than `version_code`, because Android would refuse it.
pub fn newest(
    current: &Version,
    releases: Vec<Release>,
    skipped: Option<&str>,
    version_code: i32,
) -> Option<Update> {
    let mut newer: Vec<(Version, Release)> = releases
        .into_iter()
        // It must be stable by both its tag and its GitHub flag, so one mistake can't ship a prerelease.
        .filter(|release| !release.draft && !release.prerelease)
        .filter_map(|release| Some((Version::parse(&release.tag_name)?, release)))
        .filter(|(version, _)| {
            version.stable() && version > current && Some(version.name().as_str()) != skipped
        })
        .collect();
    newer.sort_by(|(a, _), (b, _)| b.cmp(a));
    newer.into_iter().find_map(|(version, release)| update(version, release, version_code))
}

fn update(version: Version, release: Release, version_code: i32) -> Option<Update> {
    let prefix = format!("androidtweaker-{}-build.", version.name());
    let apks = || release.assets.iter().filter(|asset| asset.name.to_lowercase().ends_with(".apk"));
    let apk = apks()
        .find(|asset| asset.name.starts_with(&prefix) && build_number(&asset.name).is_some())
        .or_else(|| apks().find(|asset| asset.name.to_lowercase().contains("androidtweaker")))
        .or_else(|| apks().next())?
        .clone();
    if build_number(&apk.name).is_some_and(|code| code <= version_code) {
        return None;
    }
    let checksum = format!("{}.sha256", apk.name);
    Some(Update {
        title: release
            .name
            .filter(|name| !name.trim().is_empty())
            .unwrap_or_else(|| release.tag_name.clone()),
        notes: plain_notes(&release.body.unwrap_or_default()),
        page_url: release.html_url,
        published_at: release.published_at,
        sha256: apk
            .digest
            .as_deref()
            .and_then(|digest| digest.strip_prefix("sha256:"))
            .map(str::to_lowercase),
        checksum_asset: release
            .assets
            .iter()
            .find(|asset| asset.name.eq_ignore_ascii_case(&checksum))
            .cloned(),
        apk,
        tag: release.tag_name,
        version,
    })
}

/// The number in a name that ends in `-build.<number>.apk`.
pub fn build_number(name: &str) -> Option<i32> {
    let (_, number) = name.strip_suffix(".apk")?.rsplit_once("-build.")?;
    let plain = number.bytes().all(|byte| byte.is_ascii_digit()) && !number.starts_with('0');
    plain.then(|| number.parse().ok())?
}

/// Release notes are Markdown, and the app shows plain text.
pub fn plain_notes(markdown: &str) -> String {
    let lines: Vec<String> = markdown.lines().map(plain_line).collect();
    lines.join("\n").trim().to_string()
}

fn plain_line(line: &str) -> String {
    let after_marks = line.trim_start_matches('#');
    let marks = line.len() - after_marks.len();
    let heading = (1..=6).contains(&marks) && after_marks.starts_with(char::is_whitespace);
    let line = if heading { after_marks.trim_start() } else { line };
    let text = line.trim_start();
    let item = text.strip_prefix(['-', '*']).filter(|rest| rest.starts_with(char::is_whitespace));
    let line = match item {
        Some(item) => format!("{}• {}", &line[..line.len() - text.len()], item.trim_start()),
        None => line.to_string(),
    };
    without_links(&line).replace("**", "").replace('`', "").trim_end().to_string()
}

/// Leaves only the text of `[text](address)`.
fn without_links(line: &str) -> String {
    let mut plain = String::new();
    let mut rest = line;
    while let Some(at) = rest.find('[') {
        plain.push_str(&rest[..at]);
        rest = &rest[at + 1..];
        let link = rest.split_once("](").and_then(|(text, after)| Some((text, after.split_once(')')?)));
        match link
            .filter(|(text, (address, _))| !text.is_empty() && !text.contains(']') && !address.is_empty())
        {
            Some((text, (_, after))) => {
                plain.push_str(text);
                rest = after;
            }
            None => plain.push('['),
        }
    }
    plain + rest
}

/// Whether an update that was found earlier still has to be offered.
pub fn is_waiting(current: &Version, available: Option<&str>, skipped: Option<&str>) -> bool {
    available != skipped && available.and_then(Version::parse).is_some_and(|version| version > *current)
}

/// The hash at the start of a file from `sha256sum`.
pub fn checksum(text: &str) -> Option<String> {
    let hash = text.split_whitespace().next()?.to_lowercase();
    (hash.len() == 64 && hash.bytes().all(|byte| byte.is_ascii_hexdigit())).then_some(hash)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_versions_are_versions() {
        for text in ["", "3", "3.", "3.1.0.0", "3.1.0-", "3.1.0+", "3.x", "+3.1", "3.1.0-a b"] {
            assert_eq!(Version::parse(text), None, "{text}");
        }
        assert_eq!(Version::parse(" V3.1-rc.1+7 ").unwrap().name(), "3.1.0-rc.1");
    }

    #[test]
    fn brackets_without_an_address_stay() {
        assert_eq!(plain_notes("a [b] [c](d) [](e) [f"), "a [b] c [](e) [f");
        assert_eq!(plain_notes("  - x\n####### y"), "• x\n####### y");
    }
}
