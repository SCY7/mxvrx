//! Panic-safe JNI boundary for `com.mxvrx.player.core.MxvRxNative`.
//! Every entry point wraps execution in `std::panic::catch_unwind` so a Rust panic
//! can never abort or crash the Android app process.

use crate::audio_dsp::EqPreset;
use crate::decoder::{DecoderMode, MediaProbe};
use crate::media_meta::{parse_episode_title, parse_m3u_playlist};
use crate::playback::detect_format_badges;
use crate::storage::HistoryStore;
use crate::{engine_info, ENGINE};
use jni::objects::{JClass, JFloatArray, JShortArray, JString};
use jni::sys::{jboolean, jint, jlong, jfloat, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::path::PathBuf;

fn jstr_to_string(env: &mut JNIEnv, s: &JString) -> String {
    if s.is_null() {
        return String::new();
    }
    catch_unwind(AssertUnwindSafe(|| {
        env.get_string(s)
            .map(|js| js.into())
            .unwrap_or_default()
    }))
    .unwrap_or_default()
}

fn string_to_jstr(env: &JNIEnv, s: &str) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        env.new_string(s)
            .map(|js| js.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }))
    .unwrap_or(std::ptr::null_mut())
}

fn safe_json<F>(env: &JNIEnv, fallback: &str, f: F) -> jstring
where
    F: FnOnce() -> String,
{
    let result = catch_unwind(AssertUnwindSafe(f)).unwrap_or_else(|_| fallback.to_string());
    string_to_jstr(env, &result)
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    history_file_path: JString,
) -> jboolean {
    let ok = catch_unwind(AssertUnwindSafe(|| {
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::LevelFilter::Info)
                .with_tag("MxvRxCore"),
        );
        let path_str = jstr_to_string(&mut env, &history_file_path);
        let mut engine = ENGINE.lock();
        if !path_str.is_empty() {
            let p = PathBuf::from(path_str);
            engine.history = HistoryStore::load_from_path(&p);
            engine.history_path = Some(p);
        }
        true
    }))
    .unwrap_or(false);
    if ok { JNI_TRUE } else { JNI_FALSE }
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeGetEngineInfoJson(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    safe_json(&env, "{}", || {
        serde_json::to_string(&engine_info()).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetPreferredDecoder(
    mut env: JNIEnv,
    _class: JClass,
    mode: JString,
    auto_failover: jboolean,
) {
    let m = jstr_to_string(&mut env, &mode);
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.decoder.set_preferred_mode(DecoderMode::from_str_lossy(&m));
        engine.decoder.set_auto_failover(auto_failover == JNI_TRUE);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSelectDecoderJson(
    mut env: JNIEnv,
    _class: JClass,
    probe_json: JString,
) -> jstring {
    let raw = jstr_to_string(&mut env, &probe_json);
    safe_json(&env, "{}", || {
        let probe: MediaProbe = match serde_json::from_str(&raw) {
            Ok(p) => p,
            Err(_) => MediaProbe {
                uri: String::new(),
                container: "mp4".to_string(),
                video_codec: "h264".to_string(),
                audio_codec: "aac".to_string(),
                width: 1920,
                height: 1080,
                bit_depth: 8,
                fps: 30.0,
                hdr_format: None,
                has_ass_subtitles: false,
                audio_channels: 2,
            },
        };
        let mut engine = ENGINE.lock();
        let decision = engine.decoder.select_for_media(&probe);
        serde_json::to_string(&decision).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeReportDecoderErrorJson(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
    mode: JString,
    reason: JString,
    fatal: jboolean,
) -> jstring {
    let u = jstr_to_string(&mut env, &uri);
    let m = jstr_to_string(&mut env, &mode);
    let r = jstr_to_string(&mut env, &reason);
    safe_json(&env, "", || {
        let mut engine = ENGINE.lock();
        match engine
            .decoder
            .report_error(&u, DecoderMode::from_str_lossy(&m), &r, fatal == JNI_TRUE)
        {
            Some(ev) => serde_json::to_string(&ev).unwrap_or_default(),
            None => String::new(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeForceDecoderSwitch(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
    mode: JString,
) -> jstring {
    let u = jstr_to_string(&mut env, &uri);
    let m = jstr_to_string(&mut env, &mode);
    safe_json(&env, "HW", || {
        let mut engine = ENGINE.lock();
        engine
            .decoder
            .force_switch(&u, DecoderMode::from_str_lossy(&m))
            .label()
            .to_string()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeLoadSubtitle(
    mut env: JNIEnv,
    _class: JClass,
    is_primary: jboolean,
    content: JString,
    format_hint: JString,
) -> jint {
    let text = jstr_to_string(&mut env, &content);
    let fmt = jstr_to_string(&mut env, &format_hint);
    catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        let count = if is_primary == JNI_TRUE {
            engine.subtitles.load_primary(&text, &fmt)
        } else {
            engine.subtitles.load_secondary(&text, &fmt)
        };
        count as jint
    }))
    .unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeClearSubtitle(
    _env: JNIEnv,
    _class: JClass,
    is_primary: jboolean,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        if is_primary == JNI_TRUE {
            engine.subtitles.clear_primary();
        } else {
            engine.subtitles.clear_secondary();
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetSubtitleOffset(
    _env: JNIEnv,
    _class: JClass,
    is_primary: jboolean,
    offset_ms: jlong,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        if is_primary == JNI_TRUE {
            engine.subtitles.set_primary_offset_ms(offset_ms);
        } else {
            engine.subtitles.set_secondary_offset_ms(offset_ms);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeQueryDualSubtitlesJson(
    env: JNIEnv,
    _class: JClass,
    position_ms: jlong,
) -> jstring {
    safe_json(&env, "{\"primary\":[],\"secondary\":[],\"avoid_overlap\":false}", || {
        let engine = ENGINE.lock();
        let frame = engine.subtitles.query_dual(position_ms);
        serde_json::to_string(&frame).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSeekDialogueMs(
    _env: JNIEnv,
    _class: JClass,
    position_ms: jlong,
    forward: jboolean,
) -> jlong {
    catch_unwind(AssertUnwindSafe(|| {
        let engine = ENGINE.lock();
        let res = if forward == JNI_TRUE {
            engine.subtitles.next_dialogue_ms(position_ms)
        } else {
            engine.subtitles.prev_dialogue_ms(position_ms)
        };
        res.unwrap_or(-1)
    }))
    .unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeAnalyzeSubtitleStructureJson(
    env: JNIEnv,
    _class: JClass,
    duration_ms: jlong,
) -> jstring {
    safe_json(
        &env,
        "{\"intro_start_ms\":null,\"intro_end_ms\":null,\"outro_start_ms\":null,\"chapters\":[]}",
        || {
            let engine = ENGINE.lock();
            let analysis = engine.subtitles.analyze_structure(duration_ms);
            serde_json::to_string(&analysis).unwrap_or_else(|_| {
                "{\"intro_start_ms\":null,\"intro_end_ms\":null,\"outro_start_ms\":null,\"chapters\":[]}"
                    .to_string()
            })
        },
    )
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeConfigureAudioDsp(
    _env: JNIEnv,
    _class: JClass,
    sample_rate: jint,
    channels: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.dsp.configure(sample_rate.max(8000) as f32, channels.max(1) as usize);
        engine.dsp.reset_state();
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetVolumeBoostPercent(
    _env: JNIEnv,
    _class: JClass,
    percent: jfloat,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.dsp.set_volume_boost_percent(percent);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetEqPreset(
    mut env: JNIEnv,
    _class: JClass,
    preset_name: JString,
) {
    let p = jstr_to_string(&mut env, &preset_name);
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.dsp.set_preset(EqPreset::from_name(&p));
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetEqBands(
    env: JNIEnv,
    _class: JClass,
    bands: JFloatArray,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut buf = [0.0f32; 10];
        if env.get_float_array_region(&bands, 0, &mut buf).is_ok() {
            let mut engine = ENGINE.lock();
            engine.dsp.set_all_bands_db(buf);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetNightMode(
    _env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.dsp.set_night_mode(enabled == JNI_TRUE);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSetAudioBalance(
    _env: JNIEnv,
    _class: JClass,
    balance: jfloat,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine.dsp.set_balance(balance);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeProcessPcm16(
    env: JNIEnv,
    _class: JClass,
    pcm: JShortArray,
    length: jint,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let n = (length.max(0) as usize).min(65_536);
        if n == 0 {
            return;
        }
        let mut buf = vec![0i16; n];
        if env.get_short_array_region(&pcm, 0, &mut buf).is_ok() {
            {
                let mut engine = ENGINE.lock();
                engine.dsp.process_i16_in_place(&mut buf);
            }
            let _ = env.set_short_array_region(&pcm, 0, &buf);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeEvaluateThermalJson(
    env: JNIEnv,
    _class: JClass,
    headroom: jfloat,
    dropped_frames: jlong,
    rendered_frames: jlong,
    controls_visible: jboolean,
) -> jstring {
    safe_json(&env, "{}", || {
        let mut engine = ENGINE.lock();
        let advice = engine.thermal.evaluate(
            headroom,
            dropped_frames.max(0) as u64,
            rendered_frames.max(0) as u64,
            controls_visible == JNI_TRUE,
        );
        serde_json::to_string(&advice).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeDetectFormatBadgesJson(
    mut env: JNIEnv,
    _class: JClass,
    filename: JString,
    container_hint: JString,
    width: jint,
    height: jint,
    vcodec_hint: JString,
    acodec_hint: JString,
    channels_hint: jint,
) -> jstring {
    let f = jstr_to_string(&mut env, &filename);
    let c = jstr_to_string(&mut env, &container_hint);
    let v = jstr_to_string(&mut env, &vcodec_hint);
    let a = jstr_to_string(&mut env, &acodec_hint);
    safe_json(&env, "{}", || {
        let badges = detect_format_badges(
            &f,
            &c,
            width.max(0) as u32,
            height.max(0) as u32,
            &v,
            &a,
            channels_hint.max(0) as u8,
        );
        serde_json::to_string(&badges).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeParseEpisodeJson(
    mut env: JNIEnv,
    _class: JClass,
    filename: JString,
) -> jstring {
    let f = jstr_to_string(&mut env, &filename);
    safe_json(&env, "{}", || {
        serde_json::to_string(&parse_episode_title(&f)).unwrap_or_else(|_| "{}".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeParseM3uJson(
    mut env: JNIEnv,
    _class: JClass,
    content: JString,
) -> jstring {
    let c = jstr_to_string(&mut env, &content);
    safe_json(&env, "[]", || {
        serde_json::to_string(&parse_m3u_playlist(&c)).unwrap_or_else(|_| "[]".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeSaveProgress(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
    title: JString,
    position_ms: jlong,
    duration_ms: jlong,
    now_epoch_ms: jlong,
) {
    let u = jstr_to_string(&mut env, &uri);
    let t = jstr_to_string(&mut env, &title);
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        engine
            .history
            .upsert_progress(u, t, position_ms, duration_ms, now_epoch_ms);
        if let Some(ref path) = engine.history_path.clone() {
            let _ = engine.history.save_atomic(path);
        }
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeAddBookmarkJson(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
    label: JString,
    position_ms: jlong,
) -> jstring {
    let u = jstr_to_string(&mut env, &uri);
    let l = jstr_to_string(&mut env, &label);
    safe_json(&env, "", || {
        let mut engine = ENGINE.lock();
        let bm = engine.history.add_bookmark(&u, l, position_ms);
        if let Some(ref path) = engine.history_path.clone() {
            let _ = engine.history.save_atomic(path);
        }
        bm.map(|b| serde_json::to_string(&b).unwrap_or_default())
            .unwrap_or_default()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeGetRecentHistoryJson(
    env: JNIEnv,
    _class: JClass,
    limit: jint,
) -> jstring {
    safe_json(&env, "[]", || {
        let engine = ENGINE.lock();
        serde_json::to_string(&engine.history.recent(limit.max(1) as usize))
            .unwrap_or_else(|_| "[]".to_string())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeGetVideoStateJson(
    mut env: JNIEnv,
    _class: JClass,
    uri: JString,
) -> jstring {
    let u = jstr_to_string(&mut env, &uri);
    safe_json(&env, "", || {
        let engine = ENGINE.lock();
        engine
            .history
            .videos
            .get(&u)
            .map(|v| serde_json::to_string(v).unwrap_or_default())
            .unwrap_or_default()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_mxvrx_player_core_MxvRxNative_nativeAbLoopAction(
    _env: JNIEnv,
    _class: JClass,
    action: jint,
    pos_ms: jlong,
) -> jlong {
    // action: 0 = clear, 1 = set A, 2 = set B, 3 = check wrap
    catch_unwind(AssertUnwindSafe(|| {
        let mut engine = ENGINE.lock();
        match action {
            0 => {
                engine.ab_loop.clear();
                -1
            }
            1 => {
                engine.ab_loop.set_a(pos_ms);
                engine.ab_loop.a_ms.unwrap_or(-1)
            }
            2 => {
                engine.ab_loop.set_b(pos_ms);
                engine.ab_loop.b_ms.unwrap_or(-1)
            }
            3 => engine.ab_loop.check_wrap(pos_ms).unwrap_or(-1),
            _ => -1,
        }
    }))
    .unwrap_or(-1)
}
