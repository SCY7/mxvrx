pub mod audio_dsp;
pub mod decoder;
pub mod media_meta;
pub mod playback;
pub mod storage;
pub mod subtitle;

#[cfg(target_os = "android")]
pub mod jni_bridge;

use audio_dsp::AudioDsp;
use decoder::DecoderSupervisor;
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use playback::{AbLoop, ThermalGovernor};
use serde::Serialize;
use storage::HistoryStore;
use subtitle::SubtitleEngine;

pub const ENGINE_VERSION: &str = "0.1.0";

/// Unified thread-safe runtime state held inside the native library.
pub struct EngineState {
    pub decoder: DecoderSupervisor,
    pub subtitles: SubtitleEngine,
    pub dsp: AudioDsp,
    pub ab_loop: AbLoop,
    pub thermal: ThermalGovernor,
    pub history: HistoryStore,
    pub history_path: Option<std::path::PathBuf>,
}

impl Default for EngineState {
    fn default() -> Self {
        Self {
            decoder: DecoderSupervisor::new(),
            subtitles: SubtitleEngine::new(),
            dsp: AudioDsp::new(48_000.0, 2),
            ab_loop: AbLoop::default(),
            thermal: ThermalGovernor::default(),
            history: HistoryStore::default(),
            history_path: None,
        }
    }
}

pub static ENGINE: Lazy<Mutex<EngineState>> = Lazy::new(|| Mutex::new(EngineState::default()));

#[derive(Debug, Serialize)]
pub struct EngineInfo {
    pub name: &'static str,
    pub version: &'static str,
    pub architecture: &'static str,
    pub ffmpeg_feature_enabled: bool,
    pub decoder_tiers: [&'static str; 4],
    pub eq_bands: usize,
    pub max_volume_boost_percent: u32,
}

pub fn engine_info() -> EngineInfo {
    EngineInfo {
        name: "mxvrx_core",
        version: ENGINE_VERSION,
        architecture: std::env::consts::ARCH,
        ffmpeg_feature_enabled: cfg!(feature = "ffmpeg"),
        decoder_tiers: ["AUTO", "HW", "HW+", "SW"],
        eq_bands: 10,
        max_volume_boost_percent: 200,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn engine_info_reports_capabilities() {
        let info = engine_info();
        assert_eq!(info.eq_bands, 10);
        assert_eq!(info.max_volume_boost_percent, 200);
        assert_eq!(info.decoder_tiers, ["AUTO", "HW", "HW+", "SW"]);
    }
}
