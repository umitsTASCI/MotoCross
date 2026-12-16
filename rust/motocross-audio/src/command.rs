//! Lock-free single-producer/single-consumer ring from the control side to the
//! render thread.
//!
//! Nobody on the audio thread may block: the JNI and FFI layers push values here
//! and the 48 kHz callback drains the ring once per buffer. Ownership is the
//! contract — [`channel`] hands out one sender and one receiver and neither
//! handle is `Clone`, so a second producer or consumer cannot exist without
//! `unsafe`. Each slot is five 64-bit words held in ten `AtomicU32` lanes so the
//! crate still builds on 32-bit Android; publishing is the usual release/acquire
//! handshake around the `head`/`tail` counters.

use std::sync::atomic::{AtomicU32, AtomicU64, AtomicUsize, Ordering};
use std::sync::Arc;

use crate::engine::{EngineParams, Layout};
use crate::one_shot::TransientKind;

/// Words per command: one tag plus four arguments.
const WORDS: usize = 5;

/// 32-bit lanes per command, two per word.
const LANES: usize = WORDS * 2;

/// Slots in a default ring.
pub const DEFAULT_CAPACITY: usize = 64;

/// Hard upper bound on ring capacity, so a bad caller cannot ask for gigabytes.
pub const MAX_CAPACITY: usize = 4_096;

const TAG_PARAMS: u32 = 1;
const TAG_VOLUME: u32 = 2;
const TAG_MUTED: u32 = 3;
const TAG_TRIGGER: u32 = 4;
const TAG_LAYOUT: u32 = 5;

/// One message from the control side to the render thread.
#[derive(Debug, Clone, Copy)]
pub enum Command {
    /// Live engine inputs: rpm, throttle, load and rev limiter.
    SetParams(EngineParams),
    /// Master volume in `0.0..=1.0`.
    SetVolume(f32),
    /// Master mute, independent of the stored volume.
    SetMuted(bool),
    /// Play a cockpit one-shot.
    Trigger(TransientKind),
    /// Swap the firing layout; phase and parameters are kept.
    SetLayout(Layout),
}

struct RingInner {
    mask: usize,
    lanes: Box<[AtomicU32]>,
    head: AtomicUsize,
    tail: AtomicUsize,
    dropped: AtomicU64,
}

impl RingInner {
    fn capacity(&self) -> usize {
        self.mask + 1
    }

    fn slot(&self, index: usize) -> &[AtomicU32] {
        let base = (index & self.mask) * LANES;
        &self.lanes[base..base + LANES]
    }

    fn store_word(slot: &[AtomicU32], word: usize, value: u64) {
        let base = word * 2;
        slot[base].store((value >> 32) as u32, Ordering::Relaxed);
        slot[base + 1].store(value as u32, Ordering::Relaxed);
    }

    fn load_word(slot: &[AtomicU32], word: usize) -> u64 {
        let base = word * 2;
        let high = u64::from(slot[base].load(Ordering::Relaxed));
        let low = u64::from(slot[base + 1].load(Ordering::Relaxed));
        (high << 32) | low
    }
}

/// The single producer side of a command ring.
pub struct CommandSender {
    inner: Arc<RingInner>,
}

/// The single consumer side of a command ring.
pub struct CommandReceiver {
    inner: Arc<RingInner>,
}

/// Creates a ring with [`DEFAULT_CAPACITY`] slots.
pub fn channel() -> (CommandSender, CommandReceiver) {
    channel_with_capacity(DEFAULT_CAPACITY)
}

/// Creates a ring holding at least `requested` commands, rounded up to a power
/// of two so slot addressing is a mask instead of a modulo.
pub fn channel_with_capacity(requested: usize) -> (CommandSender, CommandReceiver) {
    let slots = requested.clamp(1, MAX_CAPACITY).next_power_of_two();
    let lanes = (0..slots * LANES)
        .map(|_| AtomicU32::new(0))
        .collect::<Vec<_>>()
        .into_boxed_slice();
    let inner = Arc::new(RingInner {
        mask: slots - 1,
        lanes,
        head: AtomicUsize::new(0),
        tail: AtomicUsize::new(0),
        dropped: AtomicU64::new(0),
    });
    let receiver = CommandReceiver {
        inner: Arc::clone(&inner),
    };
    (CommandSender { inner }, receiver)
}

impl CommandSender {
    /// Queues `command` without waiting. Returns `false` when the ring is full;
    /// the command is then dropped and [`dropped`](Self::dropped) grows.
    pub fn push(&self, command: Command) -> bool {
        let ring = &*self.inner;
        let head = ring.head.load(Ordering::Relaxed);
        let tail = ring.tail.load(Ordering::Acquire);
        if head.wrapping_sub(tail) >= ring.capacity() {
            ring.dropped.fetch_add(1, Ordering::Relaxed);
            return false;
        }
        let words = encode(command);
        let slot = ring.slot(head);
        for (word, value) in words.iter().enumerate() {
            RingInner::store_word(slot, word, *value);
        }
        ring.head.store(head.wrapping_add(1), Ordering::Release);
        true
    }

    /// Commands dropped because the ring was full.
    pub fn dropped(&self) -> u64 {
        self.inner.dropped.load(Ordering::Relaxed)
    }

    /// Commands the ring holds while empty.
    pub fn capacity(&self) -> usize {
        self.inner.capacity()
    }
}

impl CommandReceiver {
    /// Takes the oldest command, or `None` when the ring is empty.
    pub fn pop(&self) -> Option<Command> {
        let ring = &*self.inner;
        let tail = ring.tail.load(Ordering::Relaxed);
        let head = ring.head.load(Ordering::Acquire);
        if tail == head {
            return None;
        }
        let slot = ring.slot(tail);
        let mut words = [0_u64; WORDS];
        for (word, value) in words.iter_mut().enumerate() {
            *value = RingInner::load_word(slot, word);
        }
        ring.tail.store(tail.wrapping_add(1), Ordering::Release);
        // A corrupt tag consumes its slot instead of wedging the ring.
        decode(words)
    }

    /// Commands waiting to be drained.
    pub fn len(&self) -> usize {
        let ring = &*self.inner;
        let tail = ring.tail.load(Ordering::Relaxed);
        let head = ring.head.load(Ordering::Acquire);
        head.wrapping_sub(tail).min(ring.capacity())
    }

    pub fn is_empty(&self) -> bool {
        self.len() == 0
    }

    /// Commands dropped by the producer because the ring was full.
    pub fn dropped(&self) -> u64 {
        self.inner.dropped.load(Ordering::Relaxed)
    }
}

fn encode(command: Command) -> [u64; WORDS] {
    match command {
        Command::SetParams(params) => [
            u64::from(TAG_PARAMS),
            params.rpm.to_bits(),
            params.throttle.to_bits(),
            params.load.to_bits(),
            params.rev_limit_rpm.to_bits(),
        ],
        Command::SetVolume(volume) => [u64::from(TAG_VOLUME), u64::from(volume.to_bits()), 0, 0, 0],
        Command::SetMuted(muted) => [u64::from(TAG_MUTED), if muted { 1 } else { 0 }, 0, 0, 0],
        Command::Trigger(kind) => [u64::from(TAG_TRIGGER), kind.code() as u64, 0, 0, 0],
        Command::SetLayout(layout) => [u64::from(TAG_LAYOUT), layout.code() as u64, 0, 0, 0],
    }
}

fn decode(words: [u64; WORDS]) -> Option<Command> {
    match words[0] as u32 {
        TAG_PARAMS => Some(Command::SetParams(EngineParams {
            rpm: f64::from_bits(words[1]),
            throttle: f64::from_bits(words[2]),
            load: f64::from_bits(words[3]),
            rev_limit_rpm: f64::from_bits(words[4]),
        })),
        TAG_VOLUME => Some(Command::SetVolume(f32::from_bits(words[1] as u32))),
        TAG_MUTED => Some(Command::SetMuted(words[1] != 0)),
        TAG_TRIGGER => TransientKind::from_code(words[1] as i32).map(Command::Trigger),
        TAG_LAYOUT => Layout::from_code(words[1] as i32).map(Command::SetLayout),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const TRANSIENTS: [TransientKind; 5] = [
        TransientKind::KeyClick,
        TransientKind::FuelPumpPrime,
        TransientKind::StarterCrank,
        TransientKind::EngineBark,
        TransientKind::QuickShiftCut,
    ];

    fn params(rpm: f64) -> EngineParams {
        EngineParams {
            rpm,
            throttle: 0.42,
            load: 0.17,
            rev_limit_rpm: 9_800.0,
        }
    }

    #[test]
    fn commands_come_out_in_order() {
        let (tx, rx) = channel_with_capacity(8);
        for step in 0..5_u32 {
            assert!(tx.push(Command::SetVolume(step as f32 * 0.25)));
        }
        assert_eq!(rx.len(), 5);
        for step in 0..5_u32 {
            match rx.pop() {
                Some(Command::SetVolume(volume)) => {
                    assert_eq!(volume.to_bits(), (step as f32 * 0.25).to_bits());
                }
                other => panic!("expected a volume command, got {other:?}"),
            }
        }
        assert!(rx.pop().is_none());
        assert!(rx.is_empty());
    }

    #[test]
    fn params_keep_every_bit() {
        let (tx, rx) = channel();
        let odd = params(f64::from_bits(0x7FF8_0000_DEAD_BEEF));
        assert!(tx.push(Command::SetParams(odd)));
        match rx.pop() {
            Some(Command::SetParams(back)) => {
                assert_eq!(back.rpm.to_bits(), odd.rpm.to_bits());
                assert_eq!(back.throttle.to_bits(), odd.throttle.to_bits());
                assert_eq!(back.load.to_bits(), odd.load.to_bits());
                assert_eq!(back.rev_limit_rpm.to_bits(), odd.rev_limit_rpm.to_bits());
            }
            other => panic!("expected a params command, got {other:?}"),
        }
    }

    #[test]
    fn every_transient_code_round_trips() {
        let (tx, rx) = channel();
        for kind in TRANSIENTS {
            assert!(tx.push(Command::Trigger(kind)));
        }
        assert!(tx.push(Command::SetMuted(true)));
        for kind in TRANSIENTS {
            match rx.pop() {
                Some(Command::Trigger(back)) => assert_eq!(back.code(), kind.code()),
                other => panic!("expected a trigger command, got {other:?}"),
            }
        }
        assert!(matches!(rx.pop(), Some(Command::SetMuted(true))));
        assert!(rx.is_empty());
    }

    #[test]
    fn wrap_around_keeps_the_order() {
        let (tx, rx) = channel_with_capacity(4);
        let mut written = 0_u32;
        let mut read = 0_u32;
        for _ in 0..50 {
            for _ in 0..4 {
                assert!(tx.push(Command::SetVolume(written as f32)));
                written += 1;
            }
            assert!(!tx.push(Command::SetVolume(1_000.0)));
            for _ in 0..4 {
                match rx.pop() {
                    Some(Command::SetVolume(volume)) => {
                        assert_eq!(volume.to_bits(), (read as f32).to_bits());
                        read += 1;
                    }
                    other => panic!("expected a volume command, got {other:?}"),
                }
            }
        }
        assert_eq!(read, written);
        assert_eq!(tx.dropped(), 50);
        assert_eq!(rx.dropped(), 50);
    }

    #[test]
    fn a_full_ring_drops_the_newest_command() {
        let (tx, rx) = channel_with_capacity(4);
        for _ in 0..4 {
            assert!(tx.push(Command::SetMuted(true)));
        }
        assert!(!tx.push(Command::SetMuted(false)));
        assert_eq!(tx.dropped(), 1);
        assert_eq!(rx.len(), 4);
        assert!(matches!(rx.pop(), Some(Command::SetMuted(true))));
        assert!(tx.push(Command::SetMuted(false)));
        assert_eq!(tx.dropped(), 1);
    }

    #[test]
    fn capacity_is_rounded_and_bounded() {
        let (tx, _rx) = channel_with_capacity(3);
        assert_eq!(tx.capacity(), 4);
        let (tx, _rx) = channel_with_capacity(0);
        assert_eq!(tx.capacity(), 1);
        let (tx, _rx) = channel_with_capacity(100_000);
        assert_eq!(tx.capacity(), MAX_CAPACITY);
    }

    #[test]
    fn a_producer_thread_keeps_order() {
        let (tx, rx) = channel_with_capacity(4);
        let producer = std::thread::spawn(move || {
            for step in 0..1_000_u32 {
                while !tx.push(Command::SetVolume(step as f32)) {
                    std::thread::yield_now();
                }
            }
        });
        let mut expected = 0_u32;
        let mut idle = 0_u32;
        while expected < 1_000 {
            match rx.pop() {
                Some(Command::SetVolume(volume)) => {
                    assert_eq!(volume.to_bits(), (expected as f32).to_bits());
                    expected += 1;
                }
                Some(other) => panic!("expected a volume command, got {other:?}"),
                None => {
                    idle += 1;
                    assert!(idle < 50_000_000, "producer stalled");
                    std::thread::yield_now();
                }
            }
        }
        producer.join().unwrap();
    }

    #[test]
    fn every_layout_survives_the_ring() {
        let (tx, rx) = channel_with_capacity(Layout::ALL.len());
        for layout in Layout::ALL {
            assert!(tx.push(Command::SetLayout(layout)));
        }
        assert_eq!(rx.len(), Layout::ALL.len());
        for expected in Layout::ALL {
            match rx.pop() {
                Some(Command::SetLayout(back)) => assert_eq!(back.code(), expected.code()),
                other => panic!("expected a layout command, got {other:?}"),
            }
        }
        assert!(rx.pop().is_none());
        assert!(Layout::from_code(8).is_none());
        assert!(Layout::from_code(-1).is_none());
    }
}
