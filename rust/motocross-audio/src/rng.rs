//! Deterministic noise for the audio thread.
//!
//! XorShift32 (Marsaglia 2003) is the smallest generator that still passes the
//! ear test for cockpit noise: a 2^32−1 period, no lookup table, and three
//! shifts plus three XORs per sample. A voice seeds it from its kind, so the
//! same click sounds the same on every launch without ever reading a clock.

/// XorShift32 state. `Clone` is deliberate: a voice copies the generator, so a
/// retrigger can restart from the same word instead of inventing a new seed.
#[derive(Debug, Clone)]
pub struct XorShift32 {
    state: u32,
}

impl XorShift32 {
    /// Used when a caller passes zero, which would lock the generator at zero.
    pub const ZERO_SEED: u32 = 0x9E37_79B9;

    pub fn new(seed: u32) -> Self {
        Self {
            state: if seed == 0 { Self::ZERO_SEED } else { seed },
        }
    }

    pub fn next_u32(&mut self) -> u32 {
        let mut x = self.state;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        self.state = x;
        x
    }

    /// Uniform in `[0, 1)`: the top 24 bits are enough for an `f32` mantissa.
    pub fn next_f32(&mut self) -> f32 {
        (self.next_u32() >> 8) as f32 * (1.0 / 16_777_216.0)
    }

    /// Uniform in `[-1, 1)` — the shape noise wants in a mixer.
    pub fn bipolar(&mut self) -> f32 {
        self.next_f32() * 2.0 - 1.0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn seeded_stream_is_reproducible() {
        let mut a = XorShift32::new(0x1234_5678);
        let mut b = XorShift32::new(0x1234_5678);
        for _ in 0..1_024 {
            assert_eq!(a.next_u32(), b.next_u32());
        }
    }

    #[test]
    fn different_seeds_diverge() {
        let mut a = XorShift32::new(7);
        let mut b = XorShift32::new(11);
        let mut equal = 0;
        for _ in 0..256 {
            if a.next_u32() == b.next_u32() {
                equal += 1;
            }
        }
        assert!(equal < 3, "{equal} collisions in 256 draws");
    }

    #[test]
    fn zero_seed_is_remapped() {
        let mut rng = XorShift32::new(0);
        let first = rng.next_u32();
        assert_ne!(first, 0);
        assert_ne!(rng.next_u32(), first);
    }

    #[test]
    fn floats_stay_in_range() {
        let mut rng = XorShift32::new(0xDEAD_BEEF);
        for _ in 0..10_000 {
            let x = rng.next_f32();
            assert!((0.0..1.0).contains(&x));
            let y = rng.bipolar();
            assert!((-1.0..1.0).contains(&y));
        }
    }
}
