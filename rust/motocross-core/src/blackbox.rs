//! The 60 s black box tape: the last minute of a ride, kept in memory.
//!
//! Spec §4.1 asks for a ring buffer that outlives a crash: the platform layer
//! reads it on confirmation and writes it to disk. The write itself is not
//! here, because a file system call does not belong on the 400 Hz path and this
//! crate never touches a clock, a path or a device. This module owns the tape;
//! the platform owns the file.
//!
//! The tape is sized once, at construction, so `push`, `at` and `snapshot`
//! never allocate, lock or block. 60 s at 400 Hz is 24 000 frames of 36 bytes,
//! 864 KB, which is too much for a test-thread stack and exactly right for one
//! heap block. Frames carry `f32` because the tape is plotted and replayed by a
//! person, not bit-replayed by the engine.
//!
//! `tick` is the engine's own frame counter. The tape stores no clock: a gap
//! between two ticks is a gap in the recording, and a reader sees it without a
//! timestamp. A frame is rejected only for being not-a-number, never for being
//! late, and the tape always records: a black box that can be switched off is
//! not a black box.

use core::fmt;

/// Recording rate of the tape, in frames per second.
pub const FRAME_HZ: u32 = 400;

/// Length of the tape, in seconds.
pub const WINDOW_S: u32 = 60;

/// Frames held by one tape: [`FRAME_HZ`] × [`WINDOW_S`].
pub const FRAME_CAPACITY: usize = 24_000;

const _: () = assert!(FRAME_CAPACITY as u64 == FRAME_HZ as u64 * WINDOW_S as u64);

/// One frame of the tape, as it is plotted after a crash.
///
/// `accel_ms2` is specific force in the bike frame: `x` forward, `y` left,
/// `z` up, in m/s². `pitch_rad` is positive nose up, `lean_rad` positive to the
/// right. `gear` is the engaged gear, or 0 when neutral or unknown.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct BlackBoxFrame {
    /// Engine frame counter at the moment the frame was recorded.
    pub tick: u32,
    /// Ground speed, m/s.
    pub speed_ms: f32,
    /// Engine speed, rpm.
    pub rpm: f32,
    /// Lean angle, rad, positive to the right.
    pub lean_rad: f32,
    /// Pitch angle, rad, positive nose up.
    pub pitch_rad: f32,
    /// Specific force in the bike frame, m/s².
    pub accel_ms2: [f32; 3],
    /// Engaged gear, or 0 when neutral or unknown.
    pub gear: u8,
}

// The tape size is part of the contract: 864 KB for a full window, and a
// snapshot can be sized by a caller without guessing.
const _: () = assert!(core::mem::size_of::<BlackBoxFrame>() == 36);

impl BlackBoxFrame {
    fn is_finite(&self) -> bool {
        self.speed_ms.is_finite()
            && self.rpm.is_finite()
            && self.lean_rad.is_finite()
            && self.pitch_rad.is_finite()
            && self.accel_ms2.iter().all(|axis| axis.is_finite())
    }
}

/// A fixed-capacity ring of the newest frames, newest at age zero.
///
/// One allocation happens in [`BlackBox::new`]; everything after it is a plain
/// write into the ring. The tape keeps its block across [`BlackBox::clear`], so
/// a cleared tape starts a new recording without touching the allocator.
pub struct BlackBox {
    frames: Box<[BlackBoxFrame]>,
    /// Index the next frame will be written to.
    next: usize,
    /// Frames currently held, saturating at [`FRAME_CAPACITY`].
    len: usize,
    /// Frames accepted since the tape was created or cleared.
    written: u64,
    /// Frames refused for a non-finite field since creation or clearing.
    rejected: u64,
}

impl BlackBox {
    /// Builds an empty tape with its 864 KB block already allocated.
    ///
    /// This is the only allocation in the type's life; the platform constructs
    /// it once at start-up, off the hot path.
    pub fn new() -> Self {
        let frames = vec![BlackBoxFrame::default(); FRAME_CAPACITY].into_boxed_slice();
        Self {
            frames,
            next: 0,
            len: 0,
            written: 0,
            rejected: 0,
        }
    }

    /// Frames currently held, at most [`FRAME_CAPACITY`].
    pub fn len(&self) -> usize {
        self.len
    }

    /// True when nothing has been recorded since creation or the last clear.
    pub fn is_empty(&self) -> bool {
        self.len == 0
    }

    /// True once a full window is held.
    pub fn is_full(&self) -> bool {
        self.len == FRAME_CAPACITY
    }

    /// Frames accepted since creation or the last clear.
    pub fn written(&self) -> u64 {
        self.written
    }

    /// Frames refused for a non-finite field since creation or the last clear.
    pub fn rejected(&self) -> u64 {
        self.rejected
    }

    /// Records one frame, overwriting the oldest when the tape is full.
    ///
    /// Returns `false` and counts the frame as rejected when any float field is
    /// NaN or infinite; a frame with a non-finite field is never plotted.
    pub fn push(&mut self, frame: BlackBoxFrame) -> bool {
        if !frame.is_finite() {
            self.rejected = self.rejected.saturating_add(1);
            return false;
        }
        self.frames[self.next] = frame;
        self.next = (self.next + 1) % FRAME_CAPACITY;
        self.len = (self.len + 1).min(FRAME_CAPACITY);
        self.written = self.written.saturating_add(1);
        true
    }

    /// The frame `age` steps back from the newest, or `None` past the tape.
    pub fn at(&self, age: usize) -> Option<&BlackBoxFrame> {
        self.index_of(age).map(|index| &self.frames[index])
    }

    /// Copies the newest frames into `out`, oldest first, and returns the count.
    ///
    /// The count is `min(out.len(), len())`, so a short slice receives the tail
    /// of the window and a long slice is left untouched beyond the count.
    pub fn snapshot(&self, out: &mut [BlackBoxFrame]) -> usize {
        let count = out.len().min(self.len);
        for (slot, age) in out.iter_mut().zip((0..count).rev()) {
            if let Some(index) = self.index_of(age) {
                *slot = self.frames[index];
            }
        }
        count
    }

    /// Empties the tape, keeping the block and starting a new recording.
    pub fn clear(&mut self) {
        self.next = 0;
        self.len = 0;
        self.written = 0;
        self.rejected = 0;
    }

    fn index_of(&self, age: usize) -> Option<usize> {
        if age >= self.len {
            None
        } else {
            Some((self.next + FRAME_CAPACITY - 1 - age) % FRAME_CAPACITY)
        }
    }
}

impl Default for BlackBox {
    fn default() -> Self {
        Self::new()
    }
}

impl fmt::Debug for BlackBox {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.debug_struct("BlackBox")
            .field("len", &self.len)
            .field("written", &self.written)
            .field("rejected", &self.rejected)
            .finish_non_exhaustive()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn frame(tick: u32) -> BlackBoxFrame {
        BlackBoxFrame {
            tick,
            speed_ms: 12.5,
            rpm: 6_000.0,
            lean_rad: 0.2,
            pitch_rad: -0.03,
            accel_ms2: [1.5, -0.4, 9.81],
            gear: 3,
        }
    }

    fn ticks(out: &[BlackBoxFrame]) -> Vec<u32> {
        out.iter().map(|frame| frame.tick).collect()
    }

    #[test]
    fn frames_come_back_newest_first() {
        let mut tape = BlackBox::new();
        for tick in 1..=3 {
            assert!(tape.push(frame(tick)));
        }

        assert_eq!(tape.len(), 3);
        assert_eq!(tape.at(0).map(|f| f.tick), Some(3));
        assert_eq!(tape.at(1).map(|f| f.tick), Some(2));
        assert_eq!(tape.at(2).map(|f| f.tick), Some(1));
        assert!(tape.at(3).is_none());
        assert_eq!(tape.written(), 3);
        assert_eq!(tape.rejected(), 0);
    }

    #[test]
    fn snapshot_writes_the_window_oldest_first() {
        let mut tape = BlackBox::new();
        for tick in 1..=5 {
            tape.push(frame(tick));
        }

        let mut out = [BlackBoxFrame::default(); 3];
        assert_eq!(tape.snapshot(&mut out), 3);
        assert_eq!(ticks(&out), vec![3, 4, 5]);
    }

    #[test]
    fn a_sixty_second_tape_holds_24_000_frames() {
        let mut tape = BlackBox::new();
        for tick in 0..FRAME_CAPACITY {
            assert!(tape.push(frame(tick as u32)));
        }

        assert!(tape.is_full());
        assert_eq!(tape.len(), FRAME_CAPACITY);
        assert_eq!(tape.at(0).map(|f| f.tick), Some(FRAME_CAPACITY as u32 - 1));
        assert_eq!(tape.at(FRAME_CAPACITY - 1).map(|f| f.tick), Some(0));
        assert!(tape.at(FRAME_CAPACITY).is_none());
    }

    #[test]
    fn overwriting_keeps_the_newest_tape() {
        let mut tape = BlackBox::new();
        let total = FRAME_CAPACITY + 5;
        for tick in 0..total {
            tape.push(frame(tick as u32));
        }

        assert!(tape.is_full());
        assert_eq!(tape.len(), FRAME_CAPACITY);
        assert_eq!(tape.written(), total as u64);
        assert_eq!(tape.at(0).map(|f| f.tick), Some(total as u32 - 1));
        assert_eq!(tape.at(FRAME_CAPACITY - 1).map(|f| f.tick), Some(5));
    }

    #[test]
    fn an_empty_tape_snapshots_nothing() {
        let tape = BlackBox::new();
        assert!(tape.is_empty());
        assert_eq!(tape.len(), 0);
        assert!(tape.at(0).is_none());

        let mut out = [BlackBoxFrame::default(); 4];
        assert_eq!(tape.snapshot(&mut out), 0);
        assert_eq!(out[0].tick, 0);
    }

    #[test]
    fn bad_frames_are_rejected() {
        let mut tape = BlackBox::new();

        let nan_speed = BlackBoxFrame {
            speed_ms: f32::NAN,
            ..frame(1)
        };
        let nan_rpm = BlackBoxFrame {
            rpm: f32::NAN,
            ..frame(2)
        };
        let nan_accel = BlackBoxFrame {
            accel_ms2: [0.0, f32::NAN, 9.81],
            ..frame(3)
        };
        let inf_lean = BlackBoxFrame {
            lean_rad: f32::INFINITY,
            ..frame(4)
        };
        let inf_pitch = BlackBoxFrame {
            pitch_rad: f32::NEG_INFINITY,
            ..frame(5)
        };

        assert!(!tape.push(nan_speed));
        assert!(!tape.push(nan_rpm));
        assert!(!tape.push(nan_accel));
        assert!(!tape.push(inf_lean));
        assert!(!tape.push(inf_pitch));

        assert!(tape.is_empty());
        assert_eq!(tape.written(), 0);
        assert_eq!(tape.rejected(), 5);

        assert!(tape.push(frame(6)));
        assert_eq!(tape.len(), 1);
        assert_eq!(tape.at(0).map(|f| f.tick), Some(6));
    }

    #[test]
    fn clear_starts_a_new_tape() {
        let mut tape = BlackBox::new();
        for tick in 0..10 {
            tape.push(frame(tick));
        }
        tape.push(BlackBoxFrame {
            rpm: f32::NAN,
            ..frame(11)
        });

        tape.clear();

        assert!(tape.is_empty());
        assert_eq!(tape.len(), 0);
        assert_eq!(tape.written(), 0);
        assert_eq!(tape.rejected(), 0);
        assert!(tape.at(0).is_none());

        assert!(tape.push(frame(20)));
        assert_eq!(tape.at(0).map(|f| f.tick), Some(20));
    }

    #[test]
    fn snapshot_after_the_wrap_is_still_ordered() {
        let mut tape = BlackBox::new();
        let total = FRAME_CAPACITY + 3;
        for tick in 0..total {
            tape.push(frame(tick as u32));
        }

        let mut out = [BlackBoxFrame::default(); 4];
        assert_eq!(tape.snapshot(&mut out), 4);
        assert_eq!(
            ticks(&out),
            vec![
                total as u32 - 4,
                total as u32 - 3,
                total as u32 - 2,
                total as u32 - 1
            ]
        );
    }
}
