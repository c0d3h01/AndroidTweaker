//! Reads the first line of many small kernel files at once.

use std::fs::{self, File};
use std::io::Read;

/// Kernel files give at most one memory page, and their first lines are far shorter.
const LONGEST: usize = 4096;

/// `<folder>/<file>=<value>` lines for every file that can be read and isn't blank. The last part
/// of a folder may hold `*` and `[0-9]`; its matches come in alphabetical order.
pub fn read(folders: &[&str], files: &[&str]) -> Vec<u8> {
    let mut found = Vec::with_capacity(LONGEST);
    let mut path = String::new();
    let mut buffer = [0; LONGEST];
    for folder in folders.iter().flat_map(|pattern| expand(pattern)) {
        for file in files {
            path.clear();
            path.push_str(&folder);
            path.push('/');
            path.push_str(file);
            if let Some(line) = first_line(&path, &mut buffer) {
                found.extend_from_slice(path.as_bytes());
                found.push(b'=');
                found.extend_from_slice(line);
                found.push(b'\n');
            }
        }
    }
    found
}

fn first_line<'a>(path: &str, buffer: &'a mut [u8]) -> Option<&'a [u8]> {
    let mut file = File::open(path).ok()?;
    let mut length = 0;
    while length < buffer.len() {
        // A file can open and still refuse to be read, such as a sensor that is switched off.
        let count = file.read(&mut buffer[length..]).ok()?;
        let done = count == 0 || buffer[length..length + count].contains(&b'\n');
        length += count;
        if done {
            break;
        }
    }
    let line = buffer[..length].split(|byte| matches!(byte, b'\n' | b'\r')).next()?.trim_ascii();
    (!line.is_empty()).then_some(line)
}

fn expand(pattern: &str) -> Vec<String> {
    let Some((parent, name)) = pattern.rsplit_once('/').filter(|_| pattern.contains('*')) else {
        return vec![pattern.to_owned()];
    };
    let entries = fs::read_dir(parent).into_iter().flatten().flatten();
    let mut names: Vec<String> = entries.filter_map(|entry| entry.file_name().into_string().ok()).collect();
    names.retain(|entry| matches(name.as_bytes(), entry.as_bytes()));
    names.sort_unstable();
    names.into_iter().map(|entry| format!("{parent}/{entry}")).collect()
}

fn matches(pattern: &[u8], name: &[u8]) -> bool {
    if let Some(rest) = pattern.strip_prefix(b"*") {
        return (0..=name.len()).any(|skip| matches(rest, &name[skip..]));
    }
    if let Some(rest) = pattern.strip_prefix(b"[0-9]") {
        return name.first().is_some_and(u8::is_ascii_digit) && matches(rest, &name[1..]);
    }
    match (pattern.split_first(), name.split_first()) {
        (None, None) => true,
        (Some((expected, pattern)), Some((actual, name))) => expected == actual && matches(pattern, name),
        _ => false,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn wildcards_match_like_the_shell() {
        let hit = |pattern: &str, name: &str| matches(pattern.as_bytes(), name.as_bytes());
        assert!(hit("cpu[0-9]*", "cpu0") && hit("cpu[0-9]*", "cpu12"));
        assert!(!hit("cpu[0-9]*", "cpufreq") && !hit("cpu[0-9]*", "cpu"));
        assert!(hit("*gpu*", "gpu") && hit("*gpu*", "3d00000.qcom,gpu-busmon"));
        assert!(!hit("*gpu*", "gp-u") && !hit("thermal_zone*", "xthermal_zone1"));
    }

    #[test]
    fn first_lines_come_in_order_and_unreadable_files_are_left_out() {
        let root = std::env::temp_dir().join(format!("measure-nodes-{}", std::process::id()));
        for (file, text) in [
            ("zone10/temp", "41000\n"),
            ("zone2/temp", "  42000 \r\nsecond line\n"),
            ("zone2/type", "\n"),
            ("other/temp", "1\n"),
            ("zone3/type", "a=b"),
            // Kernel files aren't always text.
            ("zone4/type", "\u{fffd}"),
        ] {
            let path = root.join(file);
            fs::create_dir_all(path.parent().unwrap()).unwrap();
            fs::write(path, text).unwrap();
        }
        // Opens, but can't be read.
        fs::create_dir_all(root.join("zone5/temp")).unwrap();

        let root_path = root.to_str().unwrap();
        let folders = [format!("{root_path}/zone*"), format!("{root_path}/missing")];
        let found = read(&[&folders[0], &folders[1]], &["type", "temp"]);
        fs::remove_dir_all(&root).unwrap();
        assert_eq!(
            String::from_utf8(found).unwrap().replace(root_path, ""),
            "/zone10/temp=41000\n/zone2/temp=42000\n/zone3/type=a=b\n/zone4/type=\u{fffd}\n",
        );
    }
}
