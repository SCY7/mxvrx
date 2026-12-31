use serde::{Deserialize, Serialize};
use std::f32::consts::PI;

pub const EQ_BANDS_HZ: [f32; 10] = [
    31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EqPreset {
    Flat,
    BassBoost,
    Vocal,
    Cinema,
    NightMode,
    Rock,
    Treble,
    Classical,
    Custom,
}

impl EqPreset {
    pub fn gains_db(self) -> [f32; 10] {
        match self {
            EqPreset::Flat => [0.0; 10],
            EqPreset::BassBoost => [7.5, 6.0, 4.5, 2.0, 0.5, 0.0, 0.0, 0.5, 1.0, 1.0],
            EqPreset::Vocal => [-2.0, -1.5, 0.0, 2.5, 4.5, 5.0, 3.5, 1.5, 0.0, -1.0],
            EqPreset::Cinema => [4.5, 3.5, 2.0, 0.5, 1.5, 2.5, 1.5, 2.5, 3.5, 2.5],
            EqPreset::NightMode => [-3.0, -2.0, 0.0, 2.0, 3.5, 3.5, 2.0, 0.0, -2.0, -3.5],
            EqPreset::Rock => [4.5, 3.0, 1.5, -1.0, -0.5, 1.0, 3.0, 4.0, 4.5, 4.0],
            EqPreset::Treble => [-1.0, -0.5, 0.0, 0.0, 0.5, 1.5, 3.0, 4.5, 6.0, 6.5],
            EqPreset::Classical => [2.5, 1.5, 0.0, 0.0, 0.0, 0.5, 1.5, 2.5, 3.0, 2.5],
            EqPreset::Custom => [0.0; 10],
        }
    }

    pub fn from_name(name: &str) -> Self {
        match name.trim().to_ascii_lowercase().as_str() {
            "bass" | "bass_boost" | "bassboost" => EqPreset::BassBoost,
            "vocal" | "dialogue" => EqPreset::Vocal,
            "cinema" | "movie" => EqPreset::Cinema,
            "night" | "night_mode" | "nightmode" => EqPreset::NightMode,
            "rock" => EqPreset::Rock,
            "treble" => EqPreset::Treble,
            "classical" => EqPreset::Classical,
            "custom" => EqPreset::Custom,
            _ => EqPreset::Flat,
        }
    }
}

/// Direct Form II Transposed biquad filter for zero-allocation real-time EQ.
#[derive(Debug, Clone, Copy, Default)]
struct Biquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    z1: f32,
    z2: f32,
}

impl Biquad {
    fn set_peaking(&mut self, sample_rate: f32, freq_hz: f32, q: f32, gain_db: f32) {
        if gain_db.abs() < 0.05 || freq_hz >= sample_rate * 0.48 {
            self.b0 = 1.0;
            self.b1 = 0.0;
            self.b2 = 0.0;
            self.a1 = 0.0;
            self.a2 = 0.0;
            return;
        }
        let a = 10.0_f32.powf(gain_db / 40.0);
        let w0 = 2.0 * PI * freq_hz / sample_rate.max(8000.0);
        let alpha = w0.sin() / (2.0 * q.max(0.2));
        let cos_w0 = w0.cos();

        let b0 = 1.0 + alpha * a;
        let b1 = -2.0 * cos_w0;
        let b2 = 1.0 - alpha * a;
        let a0 = 1.0 + alpha / a;
        let a1 = -2.0 * cos_w0;
        let a2 = 1.0 - alpha / a;

        self.b0 = b0 / a0;
        self.b1 = b1 / a0;
        self.b2 = b2 / a0;
        self.a1 = a1 / a0;
        self.a2 = a2 / a0;
    }

    #[inline(always)]
    fn process(&mut self, x: f32) -> f32 {
        let y = self.b0 * x + self.z1;
        self.z1 = self.b1 * x - self.a1 * y + self.z2;
        self.z2 = self.b2 * x - self.a2 * y;
        y
    }

    fn reset(&mut self) {
        self.z1 = 0.0;
        self.z2 = 0.0;
    }
}

/// Real-time 10-band EQ + 0–200% volume boost with soft-knee limiter & pop-free gain ramping.
pub struct AudioDsp {
    sample_rate: f32,
    channels: usize,
    eq_enabled: bool,
    night_mode: bool,
    preset: EqPreset,
    gains_db: [f32; 10],
    target_gain: f32,
    current_gain: f32,
    balance: f32, // -1.0 (left) .. 0.0 (center) .. +1.0 (right)
    // Up to 8 channels (7.1 surround) x 10 bands
    filters: Vec<[Biquad; 10]>,
}

impl AudioDsp {
    pub fn new(sample_rate: f32, channels: usize) -> Self {
        let ch = channels.clamp(1, 8);
        let mut dsp = Self {
            sample_rate: sample_rate.max(8000.0),
            channels: ch,
            eq_enabled: false,
            night_mode: false,
            preset: EqPreset::Flat,
            gains_db: [0.0; 10],
            target_gain: 1.0,
            current_gain: 1.0,
            balance: 0.0,
            filters: vec![[Biquad::default(); 10]; ch],
        };
        dsp.recompute_filters();
        dsp
    }

    pub fn configure(&mut self, sample_rate: f32, channels: usize) {
        let ch = channels.clamp(1, 8);
        self.sample_rate = sample_rate.max(8000.0);
        if self.channels != ch {
            self.channels = ch;
            self.filters = vec![[Biquad::default(); 10]; ch];
        }
        self.recompute_filters();
    }

    pub fn set_volume_boost_percent(&mut self, percent: f32) {
        // 0% .. 200% (smooth linear-to-perceptual boost with limiter safety).
        self.target_gain = (percent / 100.0).clamp(0.0, 2.0);
    }

    pub fn volume_boost_percent(&self) -> f32 {
        self.target_gain * 100.0
    }

    pub fn set_balance(&mut self, balance: f32) {
        self.balance = balance.clamp(-1.0, 1.0);
    }

    pub fn set_eq_enabled(&mut self, enabled: bool) {
        self.eq_enabled = enabled;
    }

    pub fn set_night_mode(&mut self, enabled: bool) {
        self.night_mode = enabled;
        self.recompute_filters();
    }

    pub fn set_preset(&mut self, preset: EqPreset) {
        self.preset = preset;
        if preset != EqPreset::Custom {
            self.gains_db = preset.gains_db();
            self.eq_enabled = preset != EqPreset::Flat;
        }
        self.recompute_filters();
    }

    pub fn set_band_db(&mut self, band_index: usize, gain_db: f32) {
        if band_index < 10 {
            self.gains_db[band_index] = gain_db.clamp(-12.0, 12.0);
            self.preset = EqPreset::Custom;
            self.eq_enabled = true;
            self.recompute_filters();
        }
    }

    pub fn set_all_bands_db(&mut self, gains: [f32; 10]) {
        for (dst, src) in self.gains_db.iter_mut().zip(gains.iter()) {
            *dst = src.clamp(-12.0, 12.0);
        }
        self.preset = EqPreset::Custom;
        self.eq_enabled = self.gains_db.iter().any(|g| g.abs() >= 0.05);
        self.recompute_filters();
    }

    pub fn gains_db(&self) -> [f32; 10] {
        self.gains_db
    }

    pub fn reset_state(&mut self) {
        for bank in &mut self.filters {
            for f in bank.iter_mut() {
                f.reset();
            }
        }
        self.current_gain = self.target_gain;
    }

    fn recompute_filters(&mut self) {
        let night = if self.night_mode {
            EqPreset::NightMode.gains_db()
        } else {
            [0.0; 10]
        };
        for ch_filters in &mut self.filters {
            for (b, f) in ch_filters.iter_mut().enumerate() {
                let g = (if self.eq_enabled { self.gains_db[b] } else { 0.0 } + night[b])
                    .clamp(-12.0, 12.0);
                f.set_peaking(self.sample_rate, EQ_BANDS_HZ[b], 1.41, g);
            }
        }
    }

    /// Processes interleaved signed 16-bit PCM samples in place.
    pub fn process_i16_in_place(&mut self, samples: &mut [i16]) {
        let ch = self.channels;
        if ch == 0 {
            return;
        }
        let apply_eq = self.eq_enabled || self.night_mode;
        let apply_balance = self.balance.abs() > 0.01 && ch >= 2;
        let left_mul = if apply_balance && self.balance > 0.0 {
            1.0 - self.balance
        } else {
            1.0
        };
        let right_mul = if apply_balance && self.balance < 0.0 {
            1.0 + self.balance
        } else {
            1.0
        };

        // Fast bypass when completely neutral.
        if !apply_eq
            && !apply_balance
            && !self.night_mode
            && (self.target_gain - 1.0).abs() < 0.002
            && (self.current_gain - 1.0).abs() < 0.002
        {
            return;
        }

        let ramp = 0.005_f32;
        for frame in samples.chunks_mut(ch) {
            self.current_gain += (self.target_gain - self.current_gain) * ramp;
            let gain = self.current_gain;
            for (c, sample) in frame.iter_mut().enumerate() {
                let mut x = (*sample as f32) / 32768.0;
                if apply_eq {
                    for f in &mut self.filters[c] {
                        x = f.process(x);
                    }
                }
                if apply_balance {
                    if c == 0 {
                        x *= left_mul;
                    } else if c == 1 {
                        x *= right_mul;
                    }
                }
                x *= gain;
                // Night mode mild compression brings up quiet dialogue safely.
                if self.night_mode {
                    x = x * 1.25;
                }
                // Soft-knee limiter above 0.85 prevents ugly digital clipping at 200% boost.
                let limited = soft_limit(x);
                *sample = (limited * 32767.0).round().clamp(-32768.0, 32767.0) as i16;
            }
        }
    }
}

#[inline(always)]
fn soft_limit(x: f32) -> f32 {
    let abs = x.abs();
    if abs <= 0.85 {
        x
    } else {
        let sign = x.signum();
        let excess = abs - 0.85;
        sign * (0.85 + 0.15 * (excess / 0.15).tanh())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn boost_200_percent_never_clips_past_i16_bounds() {
        let mut dsp = AudioDsp::new(48000.0, 2);
        dsp.set_volume_boost_percent(200.0);
        let mut buf: Vec<i16> = (0..2048).map(|i| if i % 2 == 0 { 30000 } else { -30000 }).collect();
        dsp.process_i16_in_place(&mut buf);
        assert!(buf.iter().all(|&s| s >= -32767));
        assert!(buf[1000].abs() > 28000);
    }

    #[test]
    fn eq_presets_apply_cleanly() {
        let mut dsp = AudioDsp::new(48000.0, 2);
        dsp.set_preset(EqPreset::Vocal);
        assert_eq!(dsp.gains_db()[5], 5.0);
        dsp.set_band_db(0, 8.0);
        assert_eq!(dsp.gains_db()[0], 8.0);
    }
}
