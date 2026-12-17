//! Master mixer: the live engine voice plus a bounded pool of one-shots,
//! steered by the lock-free command ring.
//!
//! The render thread calls [`Mixer::process`] with whatever frame count AAudio
//! hands it; every stage keeps its state per sample, so 240-frame and 4 800-frame
//! callbacks produce identical bits and a test pins that. Nothing here
//! allocates, locks or reads a clock.

use crate::command::{Command, CommandReceiver};
use crate::engine::{EngineParams, EngineVoice, Layout};
use crate::one_shot::{Transient, TransientKind};
use crate::{INV_SAMPLE_RATE, TWO_PI};

/// One-shots the mixer renders at the same time.
pub const MAX_TRANSIENTS: usize = 8;

/// Corner of the one-pole that smooths every master-gain change.
const GAIN_SMOOTHING_HZ: f32 = 60.0;

/// Below this the ramp snaps, so mute reaches exact digital silence.
const GAIN_SNAP: f32 = 1.0e-4;

/// A mixer with no transients playing and unity gain, at `layout`.
pub struct Mixer {
    engine: EngineVoice,
    transients: [Option<Transient>; MAX_TRANSIENTS],
    receiver: CommandReceiver,
    volume: f32,
    muted: bool,
    gain: f32,
    gain_a: f32,
    applied: u64,
    dropped_triggers: u64,
    frames: u64,
}

impl Mixer {
    pub fn new(layout: Layout, receiver: CommandReceiver) -> Self {
        // Const float arithmetic is still unstable in `const fn`, so the
        // smoothing coefficient is derived once here.
        let gain_a = 1.0 - (-TWO_PI * GAIN_SMOOTHING_HZ * INV_SAMPLE_RATE).exp();
        Self {
            engine: EngineVoice::new(layout),
            transients: std::array::from_fn(|_| None),
            receiver,
            volume: 1.0,
            muted: false,
            gain: 1.0,
            gain_a,
            applied: 0,
            dropped_triggers: 0,
            frames: 0,
        }
    }

    /// Applies one command immediately, bypassing the ring.
    pub fn apply(&mut self, command: Command) {
        self.applied = self.applied.saturating_add(1);
        match command {
            Command::SetParams(params) => self.engine.set_params(params),
            Command::SetVolume(volume) => self.volume = sanitize_volume(volume),
            Command::SetMuted(muted) => self.muted = muted,
            Command::Trigger(kind) => self.trigger(kind),
            Command::SetLayout(layout) => self.engine.set_layout(layout),
        }
    }

    /// Drains every queued command. Called once per block, before rendering.
    pub fn drain(&mut self) {
        while let Some(command) = self.receiver.pop() {
            self.apply(command);
        }
    }

    /// Starts `kind` in the first free pool slot, or counts a drop.
    pub fn trigger(&mut self, kind: TransientKind) {
        match self.transients.iter_mut().find(|slot| slot.is_none()) {
            Some(slot) => *slot = Some(Transient::new(kind)),
            None => self.dropped_triggers = self.dropped_triggers.saturating_add(1),
        }
    }

    /// Renders `out` in place and returns its length.
    pub fn process(&mut self, out: &mut [f32]) -> usize {
        self.drain();
        out.fill(0.0);
        self.engine.render_add(out);
        for slot in self.transients.iter_mut() {
            if let Some(voice) = slot.as_mut() {
                voice.render_add(out);
                if voice.is_finished() {
                    *slot = None;
                }
            }
        }
        let target = if self.muted { 0.0 } else { self.volume };
        for sample in out.iter_mut() {
            if (target - self.gain).abs() < GAIN_SNAP {
                self.gain = target;
            } else {
                self.gain += (target - self.gain) * self.gain_a;
            }
            *sample *= self.gain;
            if self.gain == 0.0 {
                // `x * 0.0` keeps the sign of `x`; digital silence is `+0.0`.
                *sample = 0.0;
            }
        }
        self.frames = self.frames.saturating_add(out.len() as u64);
        out.len()
    }

    /// Master gain actually applied to the last frame.
    pub fn gain(&self) -> f32 {
        self.gain
    }

    /// Stored volume, before mute.
    pub fn volume(&self) -> f32 {
        self.volume
    }

    pub fn is_muted(&self) -> bool {
        self.muted
    }

    /// One-shots still sounding.
    pub fn active_transients(&self) -> usize {
        self.transients.iter().filter(|slot| slot.is_some()).count()
    }

    /// Frames rendered since construction.
    pub fn frames_rendered(&self) -> u64 {
        self.frames
    }

    /// Commands applied through either [`apply`](Self::apply) or the ring.
    pub fn applied_commands(&self) -> u64 {
        self.applied
    }

    /// Triggers discarded because all pool slots were busy.
    pub fn dropped_triggers(&self) -> u64 {
        self.dropped_triggers
    }

    /// Engine parameters currently in force.
    pub fn params(&self) -> EngineParams {
        self.engine.params()
    }

    /// Firing layout currently in force.
    pub fn layout(&self) -> Layout {
        self.engine.layout()
    }
}

fn sanitize_volume(volume: f32) -> f32 {
    if volume.is_nan() {
        0.0
    } else {
        volume.clamp(0.0, 1.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::command::channel;
    use crate::engine::MAX_RPM;

    fn loud() -> EngineParams {
        EngineParams {
            rpm: 9_000.0,
            throttle: 1.0,
            load: 1.0,
            rev_limit_rpm: MAX_RPM,
        }
    }

    fn peak(buffer: &[f32]) -> f32 {
        buffer
            .iter()
            .fold(0.0_f32, |acc, sample| acc.max(sample.abs()))
    }

    fn silent(buffer: &[f32]) -> bool {
        buffer.iter().all(|sample| sample.to_bits() == 0)
    }

    #[test]
    fn a_stalled_engine_is_digital_silence() {
        let (_tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        mixer.apply(Command::SetParams(EngineParams::default()));
        let mut buffer = [0.5_f32; 480];
        mixer.process(&mut buffer);
        assert!(silent(&buffer));
        assert_eq!(mixer.frames_rendered(), 480);
    }

    #[test]
    fn mute_ramps_down_to_exact_silence() {
        let (_tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Inline4, rx);
        mixer.apply(Command::SetParams(loud()));
        let mut buffer = [0.0_f32; 4_800];
        mixer.process(&mut buffer);
        assert!(peak(&buffer) > 0.01);

        mixer.apply(Command::SetMuted(true));
        mixer.process(&mut buffer);
        // Fifty milliseconds is plenty for a 60 Hz one-pole to snap to zero.
        assert!(silent(&buffer[2_400..]));
        assert_eq!(mixer.gain().to_bits(), 0);
        assert!(mixer.is_muted());
    }

    #[test]
    fn volume_scales_the_mix_linearly() {
        let (_full_tx, full_rx) = channel();
        let (_quiet_tx, quiet_rx) = channel();
        let mut full = Mixer::new(Layout::VTwin, full_rx);
        let mut quiet = Mixer::new(Layout::VTwin, quiet_rx);
        full.apply(Command::SetParams(loud()));
        quiet.apply(Command::SetParams(loud()));
        quiet.apply(Command::SetVolume(0.25));

        let mut settle = [0.0_f32; 4_800];
        full.process(&mut settle);
        quiet.process(&mut settle);

        let mut full_block = [0.0_f32; 4_800];
        let mut quiet_block = [0.0_f32; 4_800];
        full.process(&mut full_block);
        quiet.process(&mut quiet_block);

        let ratio = peak(&quiet_block) / peak(&full_block);
        assert!((ratio - 0.25).abs() < 1.0e-3, "ratio {ratio}");
    }

    #[test]
    fn volume_is_sanitized() {
        let (_tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        mixer.apply(Command::SetVolume(f32::NAN));
        assert_eq!(mixer.volume().to_bits(), 0);
        mixer.apply(Command::SetVolume(-4.0));
        assert_eq!(mixer.volume().to_bits(), 0);
        mixer.apply(Command::SetVolume(9.0));
        assert_eq!(mixer.volume().to_bits(), 1.0_f32.to_bits());
    }

    #[test]
    fn a_trigger_adds_on_top_and_frees_its_slot() {
        let (_tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        mixer.apply(Command::SetParams(EngineParams::default()));
        mixer.apply(Command::Trigger(TransientKind::KeyClick));
        assert_eq!(mixer.active_transients(), 1);

        let mut buffer = [0.0_f32; 96];
        mixer.process(&mut buffer);
        assert!(peak(&buffer) > 0.0);

        let mut drain = [0.0_f32; 960];
        mixer.process(&mut drain);
        assert!(mixer.active_transients() == 0);
    }

    #[test]
    fn the_transient_pool_is_bounded() {
        let (_tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        for _ in 0..MAX_TRANSIENTS + 2 {
            mixer.apply(Command::Trigger(TransientKind::FuelPumpPrime));
        }
        assert_eq!(mixer.active_transients(), MAX_TRANSIENTS);
        assert_eq!(mixer.dropped_triggers(), 2);
    }

    #[test]
    fn the_ring_drives_the_mixer() {
        let (tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        assert!(tx.push(Command::SetParams(loud())));
        assert!(tx.push(Command::Trigger(TransientKind::KeyClick)));
        assert!(tx.push(Command::SetVolume(0.5)));
        let mut buffer = [0.0_f32; 480];
        mixer.process(&mut buffer);
        assert_eq!(mixer.applied_commands(), 3);
        assert_eq!(mixer.active_transients(), 1);
        assert!(peak(&buffer) > 0.0);
    }

    #[test]
    fn chunk_size_never_changes_the_bits() {
        let (_one_tx, one_rx) = channel();
        let (_many_tx, many_rx) = channel();
        let mut one = Mixer::new(Layout::Twin270, one_rx);
        let mut many = Mixer::new(Layout::Twin270, many_rx);
        for mixer in [&mut one, &mut many] {
            mixer.apply(Command::SetParams(loud()));
            mixer.apply(Command::Trigger(TransientKind::StarterCrank));
            mixer.apply(Command::Trigger(TransientKind::QuickShiftCut));
        }

        let mut whole = [0.0_f32; 4_800];
        one.process(&mut whole);

        let mut pieces = [0.0_f32; 4_800];
        let mut start = 0;
        while start < pieces.len() {
            let end = (start + 480).min(pieces.len());
            many.process(&mut pieces[start..end]);
            start = end;
        }

        for (index, (left, right)) in whole.iter().zip(pieces.iter()).enumerate() {
            assert_eq!(left.to_bits(), right.to_bits(), "frame {index}");
        }
    }

    #[test]
    fn a_ring_layout_switch_keeps_params_and_voice() {
        let (tx, rx) = channel();
        let mut mixer = Mixer::new(Layout::Single, rx);
        mixer.apply(Command::SetParams(loud()));
        assert!(tx.push(Command::SetLayout(Layout::Twin270)));
        let mut buffer = [0.0_f32; 2_048];
        mixer.process(&mut buffer);
        assert_eq!(mixer.layout(), Layout::Twin270);
        assert_eq!(mixer.params().rpm.to_bits(), 9_000.0_f64.to_bits());
        assert!(peak(&buffer) > 0.0);
    }

    #[test]
    fn switching_to_the_same_layout_is_a_no_op() {
        let (tx, rx) = channel();
        let (_quiet_tx, quiet_rx) = channel();
        let mut mixer = Mixer::new(Layout::VTwin, rx);
        let mut reference = Mixer::new(Layout::VTwin, quiet_rx);
        for other in [&mut mixer, &mut reference] {
            other.apply(Command::SetParams(loud()));
        }

        let mut first = [0.0_f32; 960];
        mixer.process(&mut first);
        assert!(tx.push(Command::SetLayout(Layout::VTwin)));
        let mut second = [0.0_f32; 960];
        mixer.process(&mut second);

        let mut reference_buffer = [0.0_f32; 1_920];
        reference.process(&mut reference_buffer);
        assert_eq!(mixer.layout(), Layout::VTwin);
        for (index, (left, right)) in first
            .iter()
            .chain(second.iter())
            .zip(reference_buffer.iter())
            .enumerate()
        {
            assert_eq!(left.to_bits(), right.to_bits(), "frame {index}");
        }
    }
}
