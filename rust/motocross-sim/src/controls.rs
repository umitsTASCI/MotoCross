#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
#[repr(i32)]
pub enum Surface {
    #[default]
    Road = 0,
    Ice = 1,
}

impl Surface {
    pub const ALL: [Surface; 2] = [Surface::Road, Surface::Ice];

    pub fn code(self) -> i32 {
        self as i32
    }

    pub fn from_code(code: i32) -> Option<Self> {
        match code {
            0 => Some(Self::Road),
            1 => Some(Self::Ice),
            _ => None,
        }
    }

    pub fn grip(self) -> f64 {
        match self {
            Self::Road => 1.0,
            Self::Ice => 0.25,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct Controls {
    pub throttle: f64,
    pub brake: f64,
    pub lean: f64,
    pub gear_up: bool,
    pub gear_down: bool,
}

impl Controls {
    pub fn sanitized(self) -> Self {
        let finite = |v: f64| if v.is_finite() { v } else { 0.0 };
        Self {
            throttle: finite(self.throttle).clamp(0.0, 1.0),
            brake: finite(self.brake).clamp(0.0, 1.0),
            lean: finite(self.lean).clamp(-1.0, 1.0),
            gear_up: self.gear_up,
            gear_down: self.gear_down,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn surface_codes_and_grips_round_trip() {
        assert_eq!(Surface::ALL, [Surface::Road, Surface::Ice]);
        assert_eq!(Surface::default(), Surface::Road);
        for surface in Surface::ALL {
            assert_eq!(Surface::from_code(surface.code()), Some(surface));
        }
        assert_eq!(
            (Surface::from_code(-1), Surface::from_code(2)),
            (None, None)
        );
        assert_eq!(Surface::Road.grip().to_bits(), 1.0_f64.to_bits());
        assert_eq!(Surface::Ice.grip().to_bits(), 0.25_f64.to_bits());
    }

    #[test]
    fn controls_sanitize_non_finite_and_out_of_range_values() {
        let dirty = Controls {
            throttle: f64::NAN,
            brake: 1.7,
            lean: -4.0,
            gear_up: true,
            ..Controls::default()
        };
        let clean = dirty.sanitized();
        assert_eq!(clean.throttle.to_bits(), 0.0_f64.to_bits());
        assert_eq!(clean.brake.to_bits(), 1.0_f64.to_bits());
        assert_eq!(clean.lean.to_bits(), (-1.0_f64).to_bits());
        assert!(clean.gear_up && !clean.gear_down);
        let negative = Controls {
            throttle: -0.5,
            lean: 9.0,
            ..Controls::default()
        }
        .sanitized();
        assert_eq!(negative.throttle.to_bits(), 0.0_f64.to_bits());
        assert_eq!(negative.lean.to_bits(), 1.0_f64.to_bits());
    }
}
