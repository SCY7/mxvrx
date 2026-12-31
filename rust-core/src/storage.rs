use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::fs::{self, File};
use std::io::Write;
use std::path::Path;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Bookmark {
    pub id: String,
    pub label: String,
    pub position_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VideoState {
    pub uri: String,
    pub title: String,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub last_played_epoch_ms: i64,
    pub preferred_decoder: Option<String>,
    pub orientation_mode: Option<String>,
    pub playback_speed: f32,
    pub bookmarks: Vec<Bookmark>,
}

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct HistoryStore {
    pub videos: HashMap<String, VideoState>,
}

impl HistoryStore {
    pub fn load_from_path(path: &Path) -> Self {
        match fs::read_to_string(path) {
            Ok(data) => serde_json::from_str(&data).unwrap_or_default(),
            Err(_) => Self::default(),
        }
    }

    /// Atomic write (temp file -> fsync -> rename) prevents corruption on crash or battery pull.
    pub fn save_atomic(&self, path: &Path) -> std::io::Result<()> {
        if let Some(parent) = path.parent() {
            fs::create_dir_all(parent)?;
        }
        let tmp = path.with_extension("json.tmp");
        let json = serde_json::to_vec_pretty(self)
            .map_err(|e| std::io::Error::new(std::io::ErrorKind::InvalidData, e))?;
        {
            let mut file = File::create(&tmp)?;
            file.write_all(&json)?;
            file.sync_all()?;
        }
        fs::rename(&tmp, path)?;
        Ok(())
    }

    pub fn upsert_progress(
        &mut self,
        uri: String,
        title: String,
        position_ms: i64,
        duration_ms: i64,
        now_epoch_ms: i64,
    ) {
        let entry = self.videos.entry(uri.clone()).or_insert_with(|| VideoState {
            uri,
            title: title.clone(),
            position_ms: 0,
            duration_ms,
            last_played_epoch_ms: now_epoch_ms,
            preferred_decoder: None,
            orientation_mode: None,
            playback_speed: 1.0,
            bookmarks: Vec::new(),
        });
        entry.title = title;
        entry.position_ms = position_ms.max(0);
        entry.duration_ms = duration_ms.max(0);
        entry.last_played_epoch_ms = now_epoch_ms;
    }

    pub fn add_bookmark(&mut self, uri: &str, label: String, position_ms: i64) -> Option<Bookmark> {
        let entry = self.videos.get_mut(uri)?;
        let bm = Bookmark {
            id: format!("bm_{}_{}", entry.bookmarks.len() + 1, position_ms),
            label,
            position_ms: position_ms.max(0),
        };
        entry.bookmarks.push(bm.clone());
        entry.bookmarks.sort_by_key(|b| b.position_ms);
        Some(bm)
    }

    pub fn recent(&self, limit: usize) -> Vec<VideoState> {
        let mut list: Vec<VideoState> = self.videos.values().cloned().collect();
        list.sort_by(|a, b| b.last_played_epoch_ms.cmp(&a.last_played_epoch_ms));
        list.truncate(limit);
        list
    }
}
