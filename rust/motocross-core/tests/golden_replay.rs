//! Golden replay gate, inside `cargo test`.
//!
//! `golden/ride_400hz.csv` is the reviewed 400 Hz ride. Every test run re-rides
//! the identical scenario and fails on a single drifted byte, and the artifact
//! itself is pinned by size, line endings and SHA-256 so a re-baseline cannot be
//! silent: it takes an explicit edit of the constants below, in its own reviewed
//! commit.

#[path = "support/replay_scenario.rs"]
mod replay_scenario;

use std::path::PathBuf;

use sha2::{Digest, Sha256};

/// Size and SHA-256 of `golden/ride_400hz.csv`, as reviewed and approved.
const GOLDEN_BYTES: usize = 42_819;
const GOLDEN_SHA256: &str = "6349840315D9BDF262413A5224288E94A35CCCC21597AD6C98747022914A6882";

fn golden_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("golden")
        .join("ride_400hz.csv")
}

fn golden() -> Vec<u8> {
    let path = golden_path();
    match std::fs::read(&path) {
        Ok(bytes) => bytes,
        Err(error) => panic!("golden replay is unreadable at {}: {error}", path.display()),
    }
}

fn sha256_hex(bytes: &[u8]) -> String {
    use std::fmt::Write as _;

    let mut hex = String::with_capacity(64);
    for byte in Sha256::digest(bytes) {
        let _ = write!(hex, "{byte:02X}");
    }
    hex
}

fn nth_line(bytes: &[u8], line: usize) -> String {
    bytes
        .split(|byte| *byte == b'\n')
        .nth(line - 1)
        .map_or_else(
            || "<no such line>".to_string(),
            |text| String::from_utf8_lossy(text).into_owned(),
        )
}

/// Byte offset of the first drift, plus the line that carries it.
fn first_drift(expected: &[u8], actual: &[u8]) -> String {
    let at = expected
        .iter()
        .zip(actual)
        .position(|(want, got)| want != got)
        .unwrap_or_else(|| expected.len().min(actual.len()));
    let line = 1 + expected[..at.min(expected.len())]
        .iter()
        .filter(|byte| **byte == b'\n')
        .count();
    format!(
        "first drift at byte {at}, line {line}\n  golden: {:?}\n  replay: {:?}",
        nth_line(expected, line),
        nth_line(actual, line)
    )
}

#[test]
fn golden_artifact_is_the_reviewed_bytes() {
    let bytes = golden();
    assert_eq!(
        bytes.len(),
        GOLDEN_BYTES,
        "golden/ride_400hz.csv changed size; re-baselining it is its own approved commit"
    );
    assert_eq!(
        sha256_hex(&bytes),
        GOLDEN_SHA256,
        "golden/ride_400hz.csv changed content; re-baselining it is its own approved commit"
    );
    assert_eq!(
        bytes.iter().filter(|byte| **byte == b'\r').count(),
        0,
        "golden/ride_400hz.csv must keep LF endings; a converted checkout silently breaks the byte gate"
    );
    assert_eq!(
        bytes.last(),
        Some(&b'\n'),
        "golden/ride_400hz.csv must end with a newline"
    );
}

#[test]
fn replay_reproduces_the_golden_csv() {
    let expected = golden();
    let actual = replay_scenario::replay_csv().into_bytes();
    assert!(
        actual == expected,
        "the 400 Hz replay no longer reproduces golden/ride_400hz.csv ({} bytes vs {}):\n{}\n\
         A drift is a fidelity regression unless it is deliberate, and a deliberate one \
         re-baselines the golden and the constants in this file in a separate reviewed commit.",
        actual.len(),
        expected.len(),
        first_drift(&expected, &actual)
    );
}
