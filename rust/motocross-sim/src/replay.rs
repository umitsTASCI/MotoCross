//! Seek-capable 400 Hz drive replay.
//!
//! [`ReplayPlayer`] plays a recorded slice of [`SimState`] frames at
//! `0.5x`, `1x`, `2x` or `4x`. Playback position is stored as an integer count
//! of half-frame ticks, so every speed step is exact and drift-free. A seek
//! ratio is clamped to `0.0..=1.0` and mapped onto the same ticks; `NaN` goes
//! to the start and infinities clamp to the ends.
//!
//! Construction is the only allocating operation: it boxes the recording once.
//! [`ReplayPlayer::step`], [`ReplayPlayer::frame`], seeking, pause and speed
//! changes touch only scalars and the boxed slice.

use crate::sim::SimState;
use crate::STEP_DT;

const TICKS_PER_FRAME: u64 = 2;

/// Playback rate for [`ReplayPlayer`]; codes are stable for the FFI bridge.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
#[repr(i32)]
pub enum ReplaySpeed {
    Half = 0,
    #[default]
    Normal = 1,
    Double = 2,
    Quadruple = 3,
}

impl ReplaySpeed {
    pub const ALL: [Self; 4] = [Self::Half, Self::Normal, Self::Double, Self::Quadruple];

    pub const fn code(self) -> i32 {
        self as i32
    }

    pub const fn from_code(code: i32) -> Option<Self> {
        match code {
            0 => Some(Self::Half),
            1 => Some(Self::Normal),
            2 => Some(Self::Double),
            3 => Some(Self::Quadruple),
            _ => None,
        }
    }

    pub const fn multiplier(self) -> f64 {
        match self {
            Self::Half => 0.5,
            Self::Normal => 1.0,
            Self::Double => 2.0,
            Self::Quadruple => 4.0,
        }
    }

    /// Half-frame ticks consumed by one 400 Hz step.
    const fn step_ticks(self) -> u64 {
        match self {
            Self::Half => 1,
            Self::Normal => 2,
            Self::Double => 4,
            Self::Quadruple => 8,
        }
    }
}

/// One played-back recording with play/pause, speed and seek state.
#[derive(Debug, Clone)]
pub struct ReplayPlayer {
    frames: Box<[SimState]>,
    position_ticks: u64,
    total_ticks: u64,
    speed: ReplaySpeed,
    playing: bool,
}

impl ReplayPlayer {
    /// Creates a player from a recording; a slice or `Vec` is boxed once.
    pub fn new(frames: impl Into<Box<[SimState]>>) -> Self {
        let frames = frames.into();
        let total_ticks = (frames.len() as u64).saturating_mul(TICKS_PER_FRAME);
        Self {
            frames,
            position_ticks: 0,
            total_ticks,
            speed: ReplaySpeed::Normal,
            playing: false,
        }
    }

    pub fn len(&self) -> usize {
        self.frames.len()
    }

    pub fn is_empty(&self) -> bool {
        self.frames.is_empty()
    }

    pub fn duration_s(&self) -> f64 {
        self.frames.len() as f64 * STEP_DT
    }

    /// Time covered by the current position, from `0` to [`Self::duration_s`].
    pub fn elapsed_s(&self) -> f64 {
        self.position_ticks as f64 * STEP_DT / TICKS_PER_FRAME as f64
    }

    /// Current position in `0.0..=1.0`; an empty recording reports `0.0`.
    pub fn progress(&self) -> f64 {
        if self.total_ticks == 0 {
            0.0
        } else {
            self.position_ticks as f64 / self.total_ticks as f64
        }
    }

    /// Frame under the playhead, clamped to the last frame at the end.
    pub fn frame(&self) -> Option<SimState> {
        let last = self.frames.len().checked_sub(1)?;
        let index = (self.position_ticks / TICKS_PER_FRAME) as usize;
        Some(self.frames[index.min(last)])
    }

    pub fn is_playing(&self) -> bool {
        self.playing
    }

    pub fn is_finished(&self) -> bool {
        self.frames.is_empty() || self.position_ticks >= self.total_ticks
    }

    pub fn speed(&self) -> ReplaySpeed {
        self.speed
    }

    pub fn set_speed(&mut self, speed: ReplaySpeed) {
        self.speed = speed;
    }

    /// Starts playback. Empty recordings stay stopped; playing from the end
    /// rewinds to the first frame.
    pub fn play(&mut self) {
        if self.frames.is_empty() {
            self.playing = false;
            return;
        }
        if self.position_ticks >= self.total_ticks {
            self.position_ticks = 0;
        }
        self.playing = true;
    }

    pub fn pause(&mut self) {
        self.playing = false;
    }

    pub fn set_playing(&mut self, playing: bool) {
        if playing {
            self.play();
        } else {
            self.pause();
        }
    }

    /// Seeks to `ratio` clamped to `0.0..=1.0`; returns the applied progress.
    ///
    /// `NaN` seeks to the start. Seeking to the end stops playback; seeking
    /// elsewhere keeps the current play/pause state.
    pub fn seek_ratio(&mut self, ratio: f64) -> f64 {
        if self.frames.is_empty() {
            self.position_ticks = 0;
            self.playing = false;
            return 0.0;
        }
        let ratio = if ratio.is_nan() {
            0.0
        } else {
            ratio.clamp(0.0, 1.0)
        };
        let ticks = (ratio * self.total_ticks as f64).round() as u64;
        self.position_ticks = ticks.min(self.total_ticks);
        if self.position_ticks >= self.total_ticks {
            self.playing = false;
        }
        self.progress()
    }

    /// Advances one 400 Hz step while playing and returns the current frame.
    ///
    /// Paused players and empty recordings hold position. Reaching the end
    /// clamps to the last frame and stops playback.
    pub fn step(&mut self) -> Option<SimState> {
        if self.frames.is_empty() {
            self.playing = false;
            return None;
        }
        if self.playing && self.position_ticks < self.total_ticks {
            self.position_ticks = self
                .position_ticks
                .saturating_add(self.speed.step_ticks())
                .min(self.total_ticks);
            if self.position_ticks >= self.total_ticks {
                self.playing = false;
            }
        }
        self.frame()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn recorded_frame(index: u16) -> SimState {
        let value = f64::from(index);
        SimState {
            time_s: value * STEP_DT,
            speed_ms: value,
            gear: (index % 6) as u8,
            ..SimState::default()
        }
    }

    fn recording(count: u16) -> Vec<SimState> {
        (0..count).map(recorded_frame).collect()
    }

    fn player(count: u16) -> ReplayPlayer {
        ReplayPlayer::new(recording(count))
    }

    fn frame_speed(player: &ReplayPlayer) -> f64 {
        player.frame().map_or(f64::NAN, |state| state.speed_ms)
    }

    fn assert_frame_speed(player: &ReplayPlayer, expected: f64) {
        assert_eq!(frame_speed(player).to_bits(), expected.to_bits());
    }

    fn assert_close(actual: f64, expected: f64) {
        assert!(
            (actual - expected).abs() < 1e-12,
            "expected {expected}, got {actual}"
        );
    }

    #[test]
    fn speed_codes_and_multipliers_round_trip() {
        assert_eq!(ReplaySpeed::default(), ReplaySpeed::Normal);
        assert_eq!(
            ReplaySpeed::ALL,
            [
                ReplaySpeed::Half,
                ReplaySpeed::Normal,
                ReplaySpeed::Double,
                ReplaySpeed::Quadruple,
            ]
        );
        let multipliers = [
            0.5_f64.to_bits(),
            1.0_f64.to_bits(),
            2.0_f64.to_bits(),
            4.0_f64.to_bits(),
        ];
        for (speed, bits) in ReplaySpeed::ALL.into_iter().zip(multipliers) {
            assert_eq!(ReplaySpeed::from_code(speed.code()), Some(speed));
            assert_eq!(speed.multiplier().to_bits(), bits);
        }
        assert_eq!(ReplaySpeed::Half.code(), 0);
        assert_eq!(ReplaySpeed::Normal.code(), 1);
        assert_eq!(ReplaySpeed::Double.code(), 2);
        assert_eq!(ReplaySpeed::Quadruple.code(), 3);
        assert_eq!(
            (ReplaySpeed::from_code(-1), ReplaySpeed::from_code(4)),
            (None, None)
        );
    }

    #[test]
    fn every_speed_advances_at_its_expected_rate() {
        let cases: [(ReplaySpeed, [f64; 4]); 4] = [
            (ReplaySpeed::Half, [0.0, 1.0, 1.0, 2.0]),
            (ReplaySpeed::Normal, [1.0, 2.0, 3.0, 4.0]),
            (ReplaySpeed::Double, [2.0, 4.0, 6.0, 8.0]),
            (ReplaySpeed::Quadruple, [4.0, 8.0, 12.0, 16.0]),
        ];
        for (speed, expected) in cases {
            let mut replay = player(20);
            replay.set_speed(speed);
            assert_eq!(replay.speed(), speed);
            replay.play();
            for value in expected {
                let state = replay.step().expect("frame should exist");
                assert_eq!(state.speed_ms.to_bits(), value.to_bits());
            }
        }
    }

    #[test]
    fn play_pause_and_resume_hold_position_without_stepping_while_paused() {
        let mut replay = player(8);
        assert!(!replay.is_playing());
        assert!(!replay.is_finished());
        assert_frame_speed(&replay, 0.0);

        replay.play();
        assert!(replay.is_playing());
        assert_frame_speed(&replay, 0.0);
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            1.0_f64.to_bits()
        );

        replay.pause();
        assert!(!replay.is_playing());
        for _ in 0..3 {
            assert_eq!(
                replay.step().expect("frame").speed_ms.to_bits(),
                1.0_f64.to_bits()
            );
        }
        assert_close(replay.progress(), 1.0 / 8.0);

        replay.set_playing(true);
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            2.0_f64.to_bits()
        );
        replay.set_playing(false);
        assert!(!replay.is_playing());
    }

    #[test]
    fn seek_ratio_clamps_non_finite_and_out_of_range_inputs() {
        let mut replay = player(80);
        assert_close(replay.duration_s(), 80.0 * STEP_DT);
        assert_eq!(replay.elapsed_s().to_bits(), 0.0_f64.to_bits());
        assert_eq!(replay.progress().to_bits(), 0.0_f64.to_bits());

        assert_eq!(replay.seek_ratio(0.25).to_bits(), 0.25_f64.to_bits());
        assert_frame_speed(&replay, 20.0);
        assert_close(replay.elapsed_s(), 0.25 * replay.duration_s());

        assert_eq!(replay.seek_ratio(f64::NAN).to_bits(), 0.0_f64.to_bits());
        assert_frame_speed(&replay, 0.0);
        assert_eq!(replay.seek_ratio(-0.25).to_bits(), 0.0_f64.to_bits());
        assert_eq!(
            replay.seek_ratio(f64::NEG_INFINITY).to_bits(),
            0.0_f64.to_bits()
        );

        assert_eq!(replay.seek_ratio(0.5).to_bits(), 0.5_f64.to_bits());
        assert_frame_speed(&replay, 40.0);
        assert_eq!(replay.seek_ratio(1.5).to_bits(), 1.0_f64.to_bits());
        assert_frame_speed(&replay, 79.0);
        assert!(replay.is_finished());
        assert!(!replay.is_playing());
        assert_eq!(
            replay.seek_ratio(f64::INFINITY).to_bits(),
            1.0_f64.to_bits()
        );
        assert_frame_speed(&replay, 79.0);
    }

    #[test]
    fn seek_keeps_play_state_except_at_the_end_and_rewind_clears_finished() {
        let mut replay = player(8);
        replay.play();
        replay.step();
        assert!(replay.is_playing());

        let applied = replay.seek_ratio(0.5);
        assert_close(applied, 0.5);
        assert!(replay.is_playing());
        assert!(!replay.is_finished());
        assert_frame_speed(&replay, 4.0);

        replay.seek_ratio(1.0);
        assert!(!replay.is_playing());
        assert!(replay.is_finished());
        assert_frame_speed(&replay, 7.0);

        replay.seek_ratio(0.0);
        assert!(!replay.is_playing());
        assert!(!replay.is_finished());
        assert_frame_speed(&replay, 0.0);
    }

    #[test]
    fn playback_stops_at_the_last_frame_and_play_rewinds_from_the_end() {
        let mut replay = player(5);
        replay.set_speed(ReplaySpeed::Double);
        replay.play();

        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            2.0_f64.to_bits()
        );
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            4.0_f64.to_bits()
        );
        assert!(replay.is_playing());
        assert_close(replay.progress(), 0.8);

        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            4.0_f64.to_bits()
        );
        assert!(!replay.is_playing());
        assert!(replay.is_finished());
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            4.0_f64.to_bits()
        );

        replay.play();
        assert!(replay.is_playing());
        assert!(!replay.is_finished());
        assert_eq!(replay.progress().to_bits(), 0.0_f64.to_bits());
        assert_frame_speed(&replay, 0.0);
    }

    #[test]
    fn empty_recording_is_inert() {
        let mut replay = ReplayPlayer::new(Vec::<SimState>::new());
        assert_eq!(replay.len(), 0);
        assert!(replay.is_empty());
        assert!(replay.is_finished());
        assert!(!replay.is_playing());
        assert_eq!(replay.frame(), None);
        assert_eq!(replay.step(), None);
        assert_eq!(replay.duration_s().to_bits(), 0.0_f64.to_bits());
        assert_eq!(replay.elapsed_s().to_bits(), 0.0_f64.to_bits());
        assert_eq!(replay.progress().to_bits(), 0.0_f64.to_bits());

        replay.play();
        assert!(!replay.is_playing());
        for ratio in [f64::NAN, -1.0, 0.0, 0.5, 1.0, 2.0, f64::INFINITY] {
            assert_eq!(replay.seek_ratio(ratio).to_bits(), 0.0_f64.to_bits());
        }
        assert_eq!(replay.frame(), None);
        assert_eq!(replay.step(), None);
    }

    #[test]
    fn single_frame_recording_seeks_plays_and_finishes() {
        let stored = [recorded_frame(7)];
        let mut replay = ReplayPlayer::new(stored.as_slice());
        assert_eq!(replay.len(), 1);
        assert!(!replay.is_finished());
        assert_frame_speed(&replay, 7.0);

        replay.play();
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            7.0_f64.to_bits()
        );
        assert!(!replay.is_playing());
        assert!(replay.is_finished());
        assert_eq!(replay.progress().to_bits(), 1.0_f64.to_bits());
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            7.0_f64.to_bits()
        );

        assert_eq!(replay.seek_ratio(0.5).to_bits(), 0.5_f64.to_bits());
        assert!(!replay.is_playing());
        assert!(!replay.is_finished());
        assert_frame_speed(&replay, 7.0);

        replay.play();
        assert!(replay.is_playing());
        assert_eq!(replay.progress().to_bits(), 0.5_f64.to_bits());
        assert_frame_speed(&replay, 7.0);
        assert_eq!(
            replay.step().expect("frame").speed_ms.to_bits(),
            7.0_f64.to_bits()
        );
        assert!(!replay.is_playing());
        assert!(replay.is_finished());
        assert_eq!(replay.progress().to_bits(), 1.0_f64.to_bits());
    }

    #[test]
    fn identical_inputs_produce_identical_frames() {
        let stored = recording(16);
        let mut first = ReplayPlayer::new(stored.as_slice());
        let mut second = ReplayPlayer::new(stored);
        for replay in [&mut first, &mut second] {
            replay.set_speed(ReplaySpeed::Double);
            replay.seek_ratio(0.25);
            replay.play();
            for _ in 0..3 {
                replay.step();
            }
        }
        assert_eq!(first.frame(), second.frame());
        assert_eq!(first.progress().to_bits(), second.progress().to_bits());
        assert_eq!(first.is_playing(), second.is_playing());
    }
}
