use serde::{Deserialize, Serialize};
use std::collections::HashMap;

/// MX Player-style decoder tiers plus smart Auto selection.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum DecoderMode {
    Auto,
    Hw,
    HwPlus,
    Sw,
}

impl DecoderMode {
    pub fn label(&self) -> &'static str {
        match self {
            DecoderMode::Auto => "AUTO",
            DecoderMode::Hw => "HW",
            DecoderMode::HwPlus => "HW+",
            DecoderMode::Sw => "SW",
        }
    }

    pub fn from_str_lossy(s: &str) -> Self {
        match s.trim().to_ascii_lowercase().as_str() {
            "hw" => DecoderMode::Hw,
            "hw+" | "hw_plus" | "hwplus" => DecoderMode::HwPlus,
            "sw" => DecoderMode::Sw,
            _ => DecoderMode::Auto,
        }
    }

    /// Next fallback tier when a decoder fails or black-screens.
    pub fn next_fallback(self) -> Option<Self> {
        match self {
            DecoderMode::Auto => Some(DecoderMode::Hw),
            DecoderMode::Hw => Some(DecoderMode::HwPlus),
            DecoderMode::HwPlus => Some(DecoderMode::Sw),
            DecoderMode::Sw => None,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MediaProbe {
    pub uri: String,
    pub container: String,
    pub video_codec: String,
    pub audio_codec: String,
    pub width: u32,
    pub height: u32,
    pub bit_depth: u8,
    pub fps: f32,
    pub hdr_format: Option<String>,
    pub has_ass_subtitles: bool,
    pub audio_channels: u8,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DecoderDecision {
    pub active_mode: DecoderMode,
    pub requested_mode: DecoderMode,
    pub use_custom_demuxer: bool,
    pub prefer_software_audio: bool,
    pub prefer_software_video: bool,
    pub reason: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FailoverEvent {
    pub previous_mode: DecoderMode,
    pub new_mode: DecoderMode,
    pub error_count: u32,
    pub reason: String,
}

/// Manages MX-style HW -> HW+ -> SW selection, per-file error memory, and crash-safe failover.
#[derive(Debug, Default)]
pub struct DecoderSupervisor {
    preferred_mode: DecoderMode,
    auto_failover: bool,
    current_uri: String,
    active_mode: DecoderMode,
    error_counts: HashMap<(String, DecoderMode), u32>,
    blacklisted: HashMap<String, Vec<DecoderMode>>,
    last_decision_reason: String,
    total_failovers: u64,
}

impl Default for DecoderMode {
    fn default() -> Self {
        DecoderMode::Auto
    }
}

impl DecoderSupervisor {
    pub fn new() -> Self {
        Self {
            preferred_mode: DecoderMode::Auto,
            auto_failover: true,
            active_mode: DecoderMode::Hw,
            last_decision_reason: "Default zero-copy hardware acceleration".to_string(),
            ..Default::default()
        }
    }

    pub fn set_preferred_mode(&mut self, mode: DecoderMode) {
        self.preferred_mode = mode;
    }

    pub fn preferred_mode(&self) -> DecoderMode {
        self.preferred_mode
    }

    pub fn set_auto_failover(&mut self, enabled: bool) {
        self.auto_failover = enabled;
    }

    pub fn auto_failover(&self) -> bool {
        self.auto_failover
    }

    pub fn active_mode(&self) -> DecoderMode {
        self.active_mode
    }

    pub fn total_failovers(&self) -> u64 {
        self.total_failovers
    }

    /// Selects the fastest, safest starting decoder for a media item.
    pub fn select_for_media(&mut self, probe: &MediaProbe) -> DecoderDecision {
        self.current_uri = probe.uri.clone();
        let blocked = self.blacklisted.get(&probe.uri).cloned().unwrap_or_default();

        let (initial, reason) = if self.preferred_mode != DecoderMode::Auto {
            let m = self.preferred_mode;
            (m, format!("User selected {}", m.label()))
        } else {
            self.score_auto_mode(probe)
        };

        let mut chosen = initial;
        let mut final_reason = reason;
        if self.auto_failover {
            while blocked.contains(&chosen) {
                if let Some(next) = chosen.next_fallback() {
                    final_reason = format!("{} (skipped {} due to prior error)", next.label(), chosen.label());
                    chosen = next;
                } else {
                    break;
                }
            }
        }

        self.active_mode = chosen;
        self.last_decision_reason = final_reason.clone();

        Self::build_decision(chosen, self.preferred_mode, probe, final_reason)
    }

    fn score_auto_mode(&self, probe: &MediaProbe) -> (DecoderMode, String) {
        let container = probe.container.to_ascii_lowercase();
        let vcodec = probe.video_codec.to_ascii_lowercase();
        let acodec = probe.audio_codec.to_ascii_lowercase();

        let complex_container = matches!(
            container.as_str(),
            "avi" | "flv" | "wmv" | "asf" | "rmvb" | "rm" | "ogm" | "vob" | "m2ts"
        );
        let mkv_with_special_audio = (container == "mkv" || container == "matroska")
            && (acodec.contains("dts")
                || acodec.contains("truehd")
                || acodec.contains("mlp")
                || acodec.contains("ac3")
                || acodec.contains("eac3")
                || acodec.contains("ec-3")
                || acodec.contains("opus")
                || acodec.contains("flac"));
        let is_hevc = vcodec.contains("hevc")
            || vcodec.contains("h265")
            || vcodec.contains("h.265")
            || vcodec.contains("x265");
        let hi10p_h264 = (vcodec.contains("h264") || vcodec.contains("avc")) && probe.bit_depth >= 10;
        let legacy_video = matches!(
            vcodec.as_str(),
            "xvid" | "divx" | "mpeg4" | "msmpeg4" | "wmv3" | "vc1" | "rv40" | "flv1" | "vp6"
        );

        if hi10p_h264 || legacy_video {
            return (
                DecoderMode::Sw,
                format!(
                    "SW selected: {} {}-bit is unreliable on hardware MediaCodec",
                    probe.video_codec, probe.bit_depth
                ),
            );
        }

        if complex_container || mkv_with_special_audio || probe.has_ass_subtitles || (is_hevc && (container == "mkv" || probe.bit_depth >= 10)) {
            return (
                DecoderMode::HwPlus,
                if is_hevc {
                    "HW+ selected: hybrid HW HEVC video + FFmpeg audio for reliable x265/MKV playback"
                        .to_string()
                } else {
                    "HW+ selected: hybrid HW video + FFmpeg audio/subtitles for full compatibility"
                        .to_string()
                },
            );
        }

        (
            DecoderMode::Hw,
            "HW selected: zero-copy MediaCodec surface rendering (with FFmpeg audio fallback)"
                .to_string(),
        )
    }

    fn build_decision(
        active: DecoderMode,
        requested: DecoderMode,
        probe: &MediaProbe,
        reason: String,
    ) -> DecoderDecision {
        let acodec = probe.audio_codec.to_ascii_lowercase();
        let needs_sw_audio = acodec.contains("dts")
            || acodec.contains("truehd")
            || acodec.contains("mlp")
            || acodec.contains("ac3")
            || acodec.contains("eac3")
            || acodec.contains("opus")
            || acodec.contains("vorbis");

        match active {
            DecoderMode::Hw => DecoderDecision {
                active_mode: DecoderMode::Hw,
                requested_mode: requested,
                use_custom_demuxer: false,
                prefer_software_audio: needs_sw_audio,
                prefer_software_video: false,
                reason,
            },
            DecoderMode::HwPlus => DecoderDecision {
                active_mode: DecoderMode::HwPlus,
                requested_mode: requested,
                use_custom_demuxer: true,
                prefer_software_audio: true,
                prefer_software_video: false,
                reason,
            },
            DecoderMode::Sw | DecoderMode::Auto => DecoderDecision {
                active_mode: DecoderMode::Sw,
                requested_mode: requested,
                use_custom_demuxer: true,
                prefer_software_audio: true,
                prefer_software_video: true,
                reason,
            },
        }
    }

    /// Reports a decode error or frame stall. Returns a failover event when switching modes.
    pub fn report_error(&mut self, uri: &str, mode: DecoderMode, err_reason: &str, fatal: bool) -> Option<FailoverEvent> {
        let key = (uri.to_string(), mode);
        let count = self.error_counts.entry(key).or_insert(0);
        *count += 1;
        let current_count = *count;

        if !self.auto_failover {
            return None;
        }

        // Immediate failover on fatal codec/surface errors, or after 2 transient stalls.
        if !fatal && current_count < 2 {
            return None;
        }

        let next = mode.next_fallback()?;
        self.blacklisted
            .entry(uri.to_string())
            .or_default()
            .push(mode);
        self.active_mode = next;
        self.total_failovers += 1;
        self.last_decision_reason = format!("Failover {} -> {}: {}", mode.label(), next.label(), err_reason);

        Some(FailoverEvent {
            previous_mode: mode,
            new_mode: next,
            error_count: current_count,
            reason: err_reason.to_string(),
        })
    }

    /// User manually switches decoder mode mid-playback; clears blacklist for that URI.
    pub fn force_switch(&mut self, uri: &str, mode: DecoderMode) -> DecoderMode {
        let resolved = if mode == DecoderMode::Auto {
            DecoderMode::Hw
        } else {
            mode
        };
        self.blacklisted.remove(uri);
        self.error_counts.retain(|(u, _), _| u != uri);
        self.active_mode = resolved;
        self.last_decision_reason = format!("Manual switch to {}", resolved.label());
        resolved
    }

    pub fn last_reason(&self) -> &str {
        &self.last_decision_reason
    }
}

/// Bounded ring queue metrics used to monitor buffering without unbounded memory growth.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct QueueLimits {
    pub max_video_packets: usize,
    pub max_audio_packets: usize,
    pub max_bytes: usize,
}

impl QueueLimits {
    pub fn for_resolution(width: u32, height: u32) -> Self {
        let pixels = width.saturating_mul(height);
        if pixels >= 3840 * 2160 {
            // 4K/8K: tighter byte budget to avoid OOM on mobile devices.
            Self {
                max_video_packets: 120,
                max_audio_packets: 256,
                max_bytes: 96 * 1024 * 1024,
            }
        } else if pixels >= 1920 * 1080 {
            Self {
                max_video_packets: 180,
                max_audio_packets: 320,
                max_bytes: 64 * 1024 * 1024,
            }
        } else {
            Self {
                max_video_packets: 240,
                max_audio_packets: 384,
                max_bytes: 32 * 1024 * 1024,
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mkv_dts_probe() -> MediaProbe {
        MediaProbe {
            uri: "file:///Movies/film.mkv".to_string(),
            container: "mkv".to_string(),
            video_codec: "hevc".to_string(),
            audio_codec: "dts".to_string(),
            width: 3840,
            height: 2160,
            bit_depth: 10,
            fps: 23.976,
            hdr_format: Some("HDR10".to_string()),
            has_ass_subtitles: false,
            audio_channels: 6,
        }
    }

    #[test]
    fn auto_picks_hw_plus_for_mkv_dts() {
        let mut sup = DecoderSupervisor::new();
        let d = sup.select_for_media(&mkv_dts_probe());
        assert_eq!(d.active_mode, DecoderMode::HwPlus);
        assert!(d.use_custom_demuxer);
        assert!(d.prefer_software_audio);
    }

    #[test]
    fn auto_picks_sw_for_hi10p_h264() {
        let mut sup = DecoderSupervisor::new();
        let mut probe = mkv_dts_probe();
        probe.video_codec = "h264".to_string();
        probe.bit_depth = 10;
        let d = sup.select_for_media(&probe);
        assert_eq!(d.active_mode, DecoderMode::Sw);
        assert!(d.prefer_software_video);
    }

    #[test]
    fn failover_cascades_hw_to_hw_plus_to_sw() {
        let mut sup = DecoderSupervisor::new();
        let ev1 = sup.report_error("u1", DecoderMode::Hw, "codec crash", true).unwrap();
        assert_eq!(ev1.new_mode, DecoderMode::HwPlus);
        let ev2 = sup.report_error("u1", DecoderMode::HwPlus, "timeout", false);
        assert!(ev2.is_none()); // first transient error tolerated
        let ev3 = sup.report_error("u1", DecoderMode::HwPlus, "timeout", false).unwrap();
        assert_eq!(ev3.new_mode, DecoderMode::Sw);
        let ev4 = sup.report_error("u1", DecoderMode::Sw, "still bad", true);
        assert!(ev4.is_none()); // terminal tier
    }
}
