use serde::{Deserialize, Serialize};

pub const SPEED_PRESETS: [f32; 11] = [
    0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 4.0,
];

#[derive(Debug, Clone, Copy, Default, Serialize, Deserialize)]
pub struct AbLoop {
    pub a_ms: Option<i64>,
    pub b_ms: Option<i64>,
}

impl AbLoop {
    pub fn set_a(&mut self, pos_ms: i64) {
        self.a_ms = Some(pos_ms.max(0));
        if let Some(b) = self.b_ms {
            if b <= pos_ms {
                self.b_ms = None;
            }
        }
    }

    pub fn set_b(&mut self, pos_ms: i64) {
        if let Some(a) = self.a_ms {
            if pos_ms > a + 200 {
                self.b_ms = Some(pos_ms);
            }
        } else {
            self.a_ms = Some(0);
            self.b_ms = Some(pos_ms.max(200));
        }
    }

    pub fn clear(&mut self) {
        self.a_ms = None;
        self.b_ms = None;
    }

    /// Returns Some(seek_target_ms) when playback has passed point B.
    pub fn check_wrap(&self, pos_ms: i64) -> Option<i64> {
        match (self.a_ms, self.b_ms) {
            (Some(a), Some(b)) if pos_ms >= b => Some(a),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ShaderBudget {
    Full,
    Reduced,
    Minimal,
    Off,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ThermalAdvice {
    pub headroom: f32,
    pub drop_ratio: f32,
    pub shader_budget: ShaderBudget,
    pub poll_interval_ms: u64,
    pub recommend_disable_filters: bool,
    pub note: String,
}

/// Thermal & battery governor inspired by mpvRx's adaptive throttling.
#[derive(Debug)]
pub struct ThermalGovernor {
    enabled: bool,
    last_headroom: f32,
    last_drop_ratio: f32,
}

impl Default for ThermalGovernor {
    fn default() -> Self {
        Self {
            enabled: true,
            last_headroom: 1.0,
            last_drop_ratio: 0.0,
        }
    }
}

impl ThermalGovernor {
    pub fn set_enabled(&mut self, enabled: bool) {
        self.enabled = enabled;
    }

    pub fn evaluate(
        &mut self,
        thermal_headroom: f32,
        dropped_frames: u64,
        rendered_frames: u64,
        controls_visible: bool,
    ) -> ThermalAdvice {
        let headroom = thermal_headroom.clamp(0.0, 1.0);
        let total = dropped_frames.saturating_add(rendered_frames).max(1) as f32;
        let drop_ratio = (dropped_frames as f32 / total).clamp(0.0, 1.0);
        self.last_headroom = headroom;
        self.last_drop_ratio = drop_ratio;

        // Cut JNI wake-ups in half when controls are hidden.
        let poll_interval_ms = if controls_visible { 160 } else { 400 };

        if !self.enabled {
            return ThermalAdvice {
                headroom,
                drop_ratio,
                shader_budget: ShaderBudget::Full,
                poll_interval_ms,
                recommend_disable_filters: false,
                note: "Thermal guard off".to_string(),
            };
        }

        let (budget, disable_filters, note) = if headroom < 0.25 || drop_ratio > 0.12 {
            (
                ShaderBudget::Off,
                true,
                "Thermal/frame-drop protection active: shaders disabled".to_string(),
            )
        } else if headroom < 0.45 || drop_ratio > 0.05 {
            (
                ShaderBudget::Minimal,
                true,
                "Warm device: throttling ambient & post-processing".to_string(),
            )
        } else if headroom < 0.65 {
            (
                ShaderBudget::Reduced,
                false,
                "Balanced thermal budget".to_string(),
            )
        } else {
            (ShaderBudget::Full, false, "Cool & smooth".to_string())
        };

        ThermalAdvice {
            headroom,
            drop_ratio,
            shader_budget: budget,
            poll_interval_ms,
            recommend_disable_filters: disable_filters,
            note,
        }
    }
}

/// Extracted format badges rendered beneath the player title (mpvRx style).
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FormatBadges {
    pub container: Option<String>,
    pub resolution: Option<String>,
    pub video_codec: Option<String>,
    pub hdr: Option<String>,
    pub bit_depth: Option<String>,
    pub audio_codec: Option<String>,
    pub channels: Option<String>,
    pub source: Option<String>,
}

pub fn detect_format_badges(
    filename: &str,
    container_hint: &str,
    width: u32,
    height: u32,
    vcodec_hint: &str,
    acodec_hint: &str,
    channels_hint: u8,
) -> FormatBadges {
    let lower = filename.to_ascii_lowercase();

    let container = if !container_hint.is_empty() {
        Some(container_hint.to_ascii_uppercase())
    } else if let Some(ext) = filename.rsplit('.').next() {
        let e = ext.to_ascii_uppercase();
        if ["MKV", "MP4", "WEBM", "AVI", "MOV", "TS", "M2TS", "FLV", "WMV", "M3U8"].contains(&e.as_str()) {
            Some(e)
        } else {
            None
        }
    } else {
        None
    };

    let resolution = if height >= 4000 || width >= 7000 {
        Some("8K".to_string())
    } else if height >= 2000 || width >= 3500 {
        Some("4K".to_string())
    } else if height >= 1000 || width >= 1800 {
        Some("1080p".to_string())
    } else if height >= 700 || width >= 1200 {
        Some("720p".to_string())
    } else if height >= 450 {
        Some("480p".to_string())
    } else if lower.contains("2160p") || lower.contains("4k") || lower.contains("uhd") {
        Some("4K".to_string())
    } else if lower.contains("1080p") {
        Some("1080p".to_string())
    } else if lower.contains("720p") {
        Some("720p".to_string())
    } else {
        None
    };

    let video_codec = if !vcodec_hint.is_empty() {
        Some(normalize_codec(vcodec_hint))
    } else if lower.contains("av1") {
        Some("AV1".to_string())
    } else if lower.contains("hevc") || lower.contains("x265") || lower.contains("h265") || lower.contains("h.265") {
        Some("HEVC".to_string())
    } else if lower.contains("avc") || lower.contains("x264") || lower.contains("h264") || lower.contains("h.264") {
        Some("H.264".to_string())
    } else if lower.contains("vp9") {
        Some("VP9".to_string())
    } else {
        None
    };

    let hdr = if lower.contains("dovi") || lower.contains("dolby.vision") || lower.contains(".dv.") {
        Some("DV".to_string())
    } else if lower.contains("hdr10+") || lower.contains("hdr10plus") {
        Some("HDR10+".to_string())
    } else if lower.contains("hdr10") || lower.contains("hdr") {
        Some("HDR10".to_string())
    } else if lower.contains("hlg") {
        Some("HLG".to_string())
    } else {
        None
    };

    let bit_depth = if lower.contains("10bit") || lower.contains("10-bit") || lower.contains("hi10p") || hdr.is_some() {
        Some("10-bit".to_string())
    } else if lower.contains("12bit") || lower.contains("12-bit") {
        Some("12-bit".to_string())
    } else {
        None
    };

    let audio_codec = if !acodec_hint.is_empty() {
        Some(normalize_codec(acodec_hint))
    } else if lower.contains("atmos") {
        Some("ATMOS".to_string())
    } else if lower.contains("truehd") {
        Some("TrueHD".to_string())
    } else if lower.contains("dts-hd") || lower.contains("dtshd") {
        Some("DTS-HD".to_string())
    } else if lower.contains("dts") {
        Some("DTS".to_string())
    } else if lower.contains("eac3") || lower.contains("ec-3") || lower.contains("ddp") || lower.contains("dd+") {
        Some("EAC3".to_string())
    } else if lower.contains("ac3") || lower.contains("dd5") {
        Some("AC3".to_string())
    } else if lower.contains("flac") {
        Some("FLAC".to_string())
    } else if lower.contains("opus") {
        Some("OPUS".to_string())
    } else if lower.contains("aac") {
        Some("AAC".to_string())
    } else {
        None
    };

    let channels = match channels_hint {
        8 => Some("7.1".to_string()),
        6 => Some("5.1".to_string()),
        2 => Some("2.0".to_string()),
        1 => Some("1.0".to_string()),
        _ => {
            if lower.contains("7.1") {
                Some("7.1".to_string())
            } else if lower.contains("5.1") {
                Some("5.1".to_string())
            } else if lower.contains("2.0") {
                Some("2.0".to_string())
            } else {
                None
            }
        }
    };

    let source = if lower.contains("remux") {
        Some("REMUX".to_string())
    } else if lower.contains("bluray") || lower.contains("blu-ray") || lower.contains("bdrip") {
        Some("BluRay".to_string())
    } else if lower.contains("web-dl") || lower.contains("webdl") {
        Some("WEB-DL".to_string())
    } else if lower.contains("webrip") {
        Some("WEBRip".to_string())
    } else {
        None
    };

    FormatBadges {
        container,
        resolution,
        video_codec,
        hdr,
        bit_depth,
        audio_codec,
        channels,
        source,
    }
}

fn normalize_codec(raw: &str) -> String {
    let l = raw.to_ascii_lowercase();
    if l.contains("hevc") || l.contains("h265") || l.contains("hev1") || l.contains("hvc1") {
        "HEVC".to_string()
    } else if l.contains("avc") || l.contains("h264") {
        "H.264".to_string()
    } else if l.contains("av01") || l.contains("av1") {
        "AV1".to_string()
    } else if l.contains("vp9") || l.contains("vp09") {
        "VP9".to_string()
    } else if l.contains("eac3") || l.contains("ec-3") {
        "EAC3".to_string()
    } else if l.contains("ac3") || l.contains("ac-3") {
        "AC3".to_string()
    } else if l.contains("dts") {
        "DTS".to_string()
    } else if l.contains("truehd") || l.contains("mlp") {
        "TrueHD".to_string()
    } else if l.contains("opus") {
        "OPUS".to_string()
    } else if l.contains("flac") {
        "FLAC".to_string()
    } else if l.contains("aac") || l.contains("mp4a") {
        "AAC".to_string()
    } else {
        raw.to_ascii_uppercase()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ab_loop_wraps_cleanly() {
        let mut ab = AbLoop::default();
        ab.set_a(10_000);
        ab.set_b(20_000);
        assert_eq!(ab.check_wrap(19_999), None);
        assert_eq!(ab.check_wrap(20_000), Some(10_000));
        ab.clear();
        assert_eq!(ab.check_wrap(25_000), None);
    }

    #[test]
    fn detects_rich_format_badges() {
        let b = detect_format_badges(
            "Interstellar.2014.2160p.UHD.BluRay.REMUX.HDR10.10bit.HEVC.TrueHD.7.1.mkv",
            "",
            0,
            0,
            "",
            "",
            0,
        );
        assert_eq!(b.container.as_deref(), Some("MKV"));
        assert_eq!(b.resolution.as_deref(), Some("4K"));
        assert_eq!(b.video_codec.as_deref(), Some("HEVC"));
        assert_eq!(b.hdr.as_deref(), Some("HDR10"));
        assert_eq!(b.audio_codec.as_deref(), Some("TrueHD"));
        assert_eq!(b.channels.as_deref(), Some("7.1"));
        assert_eq!(b.source.as_deref(), Some("REMUX"));
    }
}
