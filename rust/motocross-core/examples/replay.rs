//! Deterministic 400 Hz ride replay. Prints CSV to stdout so the Rust engine can
//! be diffed against the C++ engine and against an earlier golden file.
//!
//! `cargo run --release --example replay > golden/ride_400hz.csv`
//!
//! The scenario itself lives in `tests/support/replay_scenario.rs`, shared with
//! `tests/golden_replay.rs`, so the file this writes and the file `cargo test`
//! re-checks can never drift apart.

#[path = "../tests/support/replay_scenario.rs"]
mod replay_scenario;

fn main() {
    print!("{}", replay_scenario::replay_csv());
}
