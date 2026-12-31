use serde::{Deserialize, Serialize};
use std::cmp::Ordering;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SubtitleCue {
    pub index: usize,
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub is_ass: bool,
    pub alignment: Option<u8>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DualSubtitleFrame {
    pub primary: Vec<String>,
    pub secondary: Vec<String>,
    pub avoid_overlap: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct AutoChapter {
    pub title: String,
    pub start_ms: i64,
    pub end_ms: i64,
    pub kind: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct SubtitleAnalysis {
    pub intro_start_ms: Option<i64>,
    pub intro_end_ms: Option<i64>,
    pub outro_start_ms: Option<i64>,
    pub chapters: Vec<AutoChapter>,
}

#[derive(Debug, Default)]
pub struct SubtitleEngine {
    primary: Vec<SubtitleCue>,
    secondary: Vec<SubtitleCue>,
    primary_offset_ms: i64,
    secondary_offset_ms: i64,
}

impl SubtitleEngine {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn load_primary(&mut self, content: &str, format_hint: &str) -> usize {
        self.primary = parse_subtitles(content, format_hint);
        self.primary.len()
    }

    pub fn load_secondary(&mut self, content: &str, format_hint: &str) -> usize {
        self.secondary = parse_subtitles(content, format_hint);
        self.secondary.len()
    }

    pub fn clear_primary(&mut self) {
        self.primary.clear();
    }

    pub fn clear_secondary(&mut self) {
        self.secondary.clear();
    }

    pub fn set_primary_offset_ms(&mut self, offset_ms: i64) {
        self.primary_offset_ms = offset_ms.clamp(-60_000, 60_000);
    }

    pub fn set_secondary_offset_ms(&mut self, offset_ms: i64) {
        self.secondary_offset_ms = offset_ms.clamp(-60_000, 60_000);
    }

    pub fn primary_count(&self) -> usize {
        self.primary.len()
    }

    pub fn secondary_count(&self) -> usize {
        self.secondary.len()
    }

    /// Fast binary-search cue lookup for both tracks with automatic overlap avoidance.
    pub fn query_dual(&self, position_ms: i64) -> DualSubtitleFrame {
        let p_time = position_ms - self.primary_offset_ms;
        let s_time = position_ms - self.secondary_offset_ms;

        let primary = find_active_cues(&self.primary, p_time);
        let secondary = find_active_cues(&self.secondary, s_time);
        let avoid_overlap = !primary.is_empty() && !secondary.is_empty();

        DualSubtitleFrame {
            primary,
            secondary,
            avoid_overlap,
        }
    }

    /// Dialogue seek: jump to the start timestamp of the previous primary subtitle line.
    pub fn prev_dialogue_ms(&self, position_ms: i64) -> Option<i64> {
        let local = position_ms - self.primary_offset_ms;
        // If inside a cue, jump to the cue immediately before it; otherwise jump to the last ended cue.
        if let Some(active_idx) = self
            .primary
            .iter()
            .position(|c| local >= c.start_ms && local <= c.end_ms)
        {
            if active_idx > 0 {
                return Some((self.primary[active_idx - 1].start_ms + self.primary_offset_ms).max(0));
            }
            return Some((self.primary[0].start_ms + self.primary_offset_ms).max(0));
        }
        let target = local - 300;
        self.primary
            .iter()
            .rev()
            .find(|c| c.start_ms < target)
            .map(|c| (c.start_ms + self.primary_offset_ms).max(0))
    }

    /// Dialogue seek: jump to the start timestamp of the next primary subtitle line.
    pub fn next_dialogue_ms(&self, position_ms: i64) -> Option<i64> {
        let target = position_ms - self.primary_offset_ms + 150;
        self.primary
            .iter()
            .find(|c| c.start_ms > target)
            .map(|c| (c.start_ms + self.primary_offset_ms).max(0))
    }

    /// Analyze primary subtitle cues to detect intro/outro skip windows and scene chapters.
    pub fn analyze_structure(&self, duration_ms: i64) -> SubtitleAnalysis {
        analyze_cues_structure(&self.primary, self.primary_offset_ms, duration_ms)
    }

    /// Decode raw subtitle file bytes with UTF-8 BOM, UTF-16 LE/BE, and Latin-1 fallback.
    pub fn decode_bytes_lossy(bytes: &[u8]) -> String {
        if bytes.starts_with(&[0xEF, 0xBB, 0xBF]) {
            return String::from_utf8_lossy(&bytes[3..]).into_owned();
        }
        if bytes.starts_with(&[0xFF, 0xFE]) {
            let units: Vec<u16> = bytes[2..]
                .chunks_exact(2)
                .map(|c| u16::from_le_bytes([c[0], c[1]]))
                .collect();
            return String::from_utf16_lossy(&units);
        }
        if bytes.starts_with(&[0xFE, 0xFF]) {
            let units: Vec<u16> = bytes[2..]
                .chunks_exact(2)
                .map(|c| u16::from_be_bytes([c[0], c[1]]))
                .collect();
            return String::from_utf16_lossy(&units);
        }
        match std::str::from_utf8(bytes) {
            Ok(s) => s.to_string(),
            Err(_) => bytes.iter().map(|&b| b as char).collect(), // ISO-8859-1 fallback
        }
    }
}

fn contains_any(haystack: &str, needles: &[&str]) -> bool {
    needles.iter().any(|n| haystack.contains(n))
}

fn is_music_cue(text: &str) -> bool {
    let trimmed = text.trim();
    trimmed.contains('♪')
        || trimmed.contains('♫')
        || trimmed.contains("♬")
        || trimmed.to_ascii_lowercase().starts_with("[music]")
        || trimmed.to_ascii_lowercase().starts_with("(music)")
}

fn is_intro_keyword(text: &str) -> bool {
    let lower = text.to_ascii_lowercase();
    contains_any(
        &lower,
        &[
            "[opening]",
            "(opening)",
            "[intro]",
            "(intro)",
            "[op]",
            "(op)",
            "opening theme",
            "op theme",
            "opening song",
            "main title",
            "title sequence",
            "previously on",
            "recap",
        ],
    )
}

fn is_outro_keyword(text: &str) -> bool {
    let lower = text.to_ascii_lowercase();
    contains_any(
        &lower,
        &[
            "[ending]",
            "(ending)",
            "[outro]",
            "(outro)",
            "[ed]",
            "(ed)",
            "ending theme",
            "ed theme",
            "ending song",
            "end credits",
            "[credits]",
            "(credits)",
            "next episode",
            "next time on",
            "preview",
        ],
    )
}

fn shorten_chapter_label(raw: &str, fallback: &str) -> String {
    let line = raw
        .lines()
        .map(str::trim)
        .find(|l| !l.is_empty())
        .unwrap_or(fallback)
        .replace('♪', "")
        .replace('♫', "");
    let cleaned = line.trim().trim_matches(|c: char| matches!(c, '-' | '—' | ':' | '"' | '\''));
    if cleaned.is_empty() {
        return fallback.to_string();
    }
    let chars: Vec<char> = cleaned.chars().collect();
    if chars.len() <= 34 {
        cleaned.to_string()
    } else {
        let mut s: String = chars[..31].iter().collect();
        s.push_str("...");
        s
    }
}

pub fn analyze_cues_structure(
    cues: &[SubtitleCue],
    offset_ms: i64,
    duration_ms: i64,
) -> SubtitleAnalysis {
    if cues.is_empty() {
        return SubtitleAnalysis::default();
    }
    let shifted: Vec<(i64, i64, &str)> = cues
        .iter()
        .map(|c| {
            let s = (c.start_ms + offset_ms).max(0);
            let e = (c.end_ms + offset_ms).max(s);
            (s, e, c.text.as_str())
        })
        .collect();

    let total_ms = if duration_ms > 0 {
        duration_ms
    } else {
        shifted.last().map(|c| c.1).unwrap_or(0)
    };
    if total_ms <= 0 {
        return SubtitleAnalysis::default();
    }

    let intro_window_end = (total_ms / 4).clamp(120_000, 360_000);
    let outro_window_start = (total_ms - (total_ms / 4).clamp(90_000, 360_000)).max(intro_window_end / 2);

    // 1. Detect Intro: keyword -> music run -> early dialogue gap
    let mut intro_range: Option<(i64, i64)> = None;

    if let Some((idx, first)) = shifted
        .iter()
        .enumerate()
        .find(|(_, (s, _, t))| *s <= intro_window_end && is_intro_keyword(t))
    {
        let start = first.0;
        let mut end = first.1;
        for (_, next_e, next_t) in &shifted[idx + 1..] {
            if *next_e > intro_window_end + 120_000 {
                break;
            }
            if is_intro_keyword(next_t) || is_music_cue(next_t) || (*next_e - end) <= 12_000 {
                if is_intro_keyword(next_t) || is_music_cue(next_t) {
                    end = (*next_e).max(end);
                } else {
                    break;
                }
            } else {
                break;
            }
        }
        // If keyword was a single marker cue, extend up to the next gap or 85s max.
        if end - start < 12_000 {
            if let Some(after) = shifted[idx + 1..].iter().find(|(s, _, _)| *s - start >= 20_000) {
                end = after.0.min(start + 105_000);
            }
        }
        if end > start {
            intro_range = Some((start, end.min(total_ms)));
        }
    }

    if intro_range.is_none() {
        // Music cue sequence in opening window
        let mut run_start: Option<i64> = None;
        let mut run_end: i64 = 0;
        let mut music_count = 0usize;
        for &(s, e, t) in &shifted {
            if s > intro_window_end + 110_000 {
                break;
            }
            if is_music_cue(t) {
                if run_start.is_none() && s <= intro_window_end {
                    run_start = Some(s);
                    run_end = e;
                    music_count = 1;
                } else if run_start.is_some() && (s - run_end) <= 18_000 {
                    run_end = e.max(run_end);
                    music_count += 1;
                }
            } else if let Some(rs) = run_start {
                if music_count >= 2 && (run_end - rs) >= 20_000 && (run_end - rs) <= 165_000 {
                    intro_range = Some((rs, run_end));
                    break;
                }
                if s - run_end > 20_000 {
                    run_start = None;
                    music_count = 0;
                }
            }
        }
        if intro_range.is_none() {
            if let Some(rs) = run_start {
                if music_count >= 2 && (run_end - rs) >= 20_000 && (run_end - rs) <= 165_000 {
                    intro_range = Some((rs, run_end));
                }
            }
        }
    }

    if intro_range.is_none() && total_ms >= 300_000 {
        // First significant silent opening or unsubtitled OP gap (20s..150s)
        if let Some(first) = shifted.first() {
            if first.0 >= 25_000 && first.0 <= 150_000 {
                intro_range = Some((0, first.0));
            }
        }
        if intro_range.is_none() {
            for w in shifted.windows(2) {
                let (s1, e1, _) = w[0];
                let (s2, _, _) = w[1];
                let gap = s2 - e1;
                if s1 <= intro_window_end && gap >= 22_000 && gap <= 150_000 {
                    intro_range = Some((e1, s2));
                    break;
                }
            }
        }
    }

    // 2. Detect Outro: keyword -> trailing music run -> trailing gap
    let mut outro_start: Option<i64> = None;

    if let Some(&(s, _, _)) = shifted
        .iter()
        .find(|&&(s, _, t)| s >= outro_window_start && is_outro_keyword(t))
    {
        outro_start = Some(s);
    }

    if outro_start.is_none() {
        // Scan backwards for trailing music block near the end
        let mut run_start: Option<i64> = None;
        let mut run_end: Option<i64> = None;
        let mut music_count = 0usize;
        for &(s, e, t) in shifted.iter().rev() {
            if s < outro_window_start {
                break;
            }
            if is_music_cue(t) {
                if let Some(rs) = run_start {
                    if rs - e <= 18_000 {
                        run_start = Some(s);
                        music_count += 1;
                    } else {
                        break;
                    }
                } else {
                    run_start = Some(s);
                    run_end = Some(e);
                    music_count = 1;
                }
            } else if run_start.is_some() {
                break;
            }
        }
        if let (Some(rs), Some(re)) = (run_start, run_end) {
            if music_count >= 2 && (re - rs) >= 20_000 {
                outro_start = Some(rs);
            }
        }
    }

    if outro_start.is_none() && duration_ms >= 300_000 {
        if let Some(&(_, last_e, _)) = shifted.last() {
            let tail = duration_ms - last_e;
            if tail >= 25_000 && tail <= 240_000 {
                outro_start = Some(last_e);
            }
        }
    }

    // 3. Build scene chapters from intro, major dialogue gaps, and outro
    let mut raw_starts: Vec<(i64, String, String)> = Vec::new();
    raw_starts.push((0, "Start".to_string(), "scene".to_string()));

    if let Some((is, ie)) = intro_range {
        if is >= 10_000 {
            raw_starts.push((is, "Intro / Opening".to_string(), "intro".to_string()));
        } else {
            raw_starts[0] = (0, "Intro / Opening".to_string(), "intro".to_string());
        }
        if ie < total_ms - 5_000 {
            let main_label = shifted
                .iter()
                .find(|(s, _, t)| *s >= ie - 1_000 && !is_music_cue(t))
                .map(|(_, _, t)| shorten_chapter_label(t, "Main"))
                .unwrap_or_else(|| "Main".to_string());
            raw_starts.push((ie, main_label, "scene".to_string()));
        }
    }

    // Dialogue gap chapters (>= 15s-20s pause, spaced nicely based on total duration)
    let min_gap_ms = if total_ms >= 1_200_000 { 20_000 } else { 15_000 };
    let min_spacing_ms = if total_ms >= 1_800_000 { 60_000 } else { 30_000 };
    for w in shifted.windows(2) {
        let (_, e1, _) = w[0];
        let (s2, _, t2) = w[1];
        if s2 - e1 >= min_gap_ms {
            if let Some((is, ie)) = intro_range {
                if s2 >= is && s2 <= ie + 5_000 {
                    continue;
                }
            }
            if let Some(os) = outro_start {
                if s2 >= os - 15_000 {
                    continue;
                }
            }
            if raw_starts.iter().any(|(existing, _, _)| (s2 - *existing).abs() < min_spacing_ms) {
                continue;
            }
            if is_music_cue(t2) {
                continue;
            }
            let title = shorten_chapter_label(t2, "Scene");
            raw_starts.push((s2, title, "scene".to_string()));
        }
    }

    if let Some(os) = outro_start {
        if os > 15_000 && os < total_ms - 3_000 {
            raw_starts.push((os, "Outro / Credits".to_string(), "outro".to_string()));
        }
    }

    raw_starts.sort_by_key(|(s, _, _)| *s);
    raw_starts.dedup_by(|a, b| (a.0 - b.0).abs() < 5_000);

    // Keep at most 16 well-spaced chapters, always retaining intro & outro.
    if raw_starts.len() > 16 {
        let mut kept: Vec<(i64, String, String)> = Vec::new();
        let step = (raw_starts.len() as f32 / 14.0).ceil() as usize;
        for (i, item) in raw_starts.into_iter().enumerate() {
            if i == 0 || item.2 == "intro" || item.2 == "outro" || i % step.max(1) == 0 {
                kept.push(item);
            }
        }
        raw_starts = kept;
    }

    let mut chapters = Vec::with_capacity(raw_starts.len());
    for i in 0..raw_starts.len() {
        let (start, title, kind) = &raw_starts[i];
        let end = raw_starts
            .get(i + 1)
            .map(|(ns, _, _)| *ns)
            .unwrap_or(total_ms)
            .max(*start);
        chapters.push(AutoChapter {
            title: title.clone(),
            start_ms: *start,
            end_ms: end,
            kind: kind.clone(),
        });
    }

    SubtitleAnalysis {
        intro_start_ms: intro_range.map(|r| r.0),
        intro_end_ms: intro_range.map(|r| r.1),
        outro_start_ms: outro_start,
        chapters,
    }
}

fn find_active_cues(cues: &[SubtitleCue], t_ms: i64) -> Vec<String> {
    if cues.is_empty() {
        return Vec::new();
    }
    // Binary search for the first cue with start_ms > t_ms, then walk back a bounded window.
    let idx = cues.partition_point(|c| c.start_ms <= t_ms);
    let start_scan = idx.saturating_sub(24);
    let mut out = Vec::new();
    for cue in &cues[start_scan..idx] {
        if t_ms >= cue.start_ms && t_ms <= cue.end_ms && !cue.text.is_empty() {
            out.push(cue.text.clone());
        }
    }
    out
}

pub fn parse_subtitles(raw: &str, format_hint: &str) -> Vec<SubtitleCue> {
    let text = raw.strip_prefix('\u{feff}').unwrap_or(raw);
    let hint = format_hint.trim().to_ascii_lowercase();

    let mut cues = if hint == "ass" || hint == "ssa" || text.contains("[Events]") {
        parse_ass(text)
    } else if hint == "vtt" || text.trim_start().starts_with("WEBVTT") {
        parse_vtt(text)
    } else {
        parse_srt(text)
    };

    cues.sort_by(|a, b| match a.start_ms.cmp(&b.start_ms) {
        Ordering::Equal => a.end_ms.cmp(&b.end_ms),
        other => other,
    });
    for (i, c) in cues.iter_mut().enumerate() {
        c.index = i;
    }
    cues
}

fn parse_srt(input: &str) -> Vec<SubtitleCue> {
    let normalized = input.replace("\r\n", "\n").replace('\r', "\n");
    let mut cues = Vec::new();
    for block in normalized.split("\n\n") {
        let lines: Vec<&str> = block.lines().map(str::trim).filter(|l| !l.is_empty()).collect();
        if lines.is_empty() {
            continue;
        }
        let time_line_idx = lines.iter().position(|l| l.contains("-->"));
        let Some(tidx) = time_line_idx else { continue };
        let Some((start_ms, end_ms)) = parse_time_range(lines[tidx]) else { continue };
        let body = lines[tidx + 1..].join("\n");
        let cleaned = strip_html_and_ass_tags(&body);
        if cleaned.trim().is_empty() {
            continue;
        }
        cues.push(SubtitleCue {
            index: 0,
            start_ms,
            end_ms,
            text: cleaned,
            is_ass: false,
            alignment: None,
        });
    }
    cues
}

fn parse_vtt(input: &str) -> Vec<SubtitleCue> {
    let normalized = input.replace("\r\n", "\n").replace('\r', "\n");
    let body = normalized
        .strip_prefix("WEBVTT")
        .unwrap_or(&normalized);
    parse_srt(body)
}

fn parse_ass(input: &str) -> Vec<SubtitleCue> {
    let mut in_events = false;
    let mut start_col = 1usize;
    let mut end_col = 2usize;
    let mut text_col = 9usize;
    let mut col_count = 10usize;
    let mut cues = Vec::new();

    for raw_line in input.lines() {
        let line = raw_line.trim();
        if line.eq_ignore_ascii_case("[Events]") {
            in_events = true;
            continue;
        }
        if line.starts_with('[') && line.ends_with(']') {
            in_events = false;
            continue;
        }
        if !in_events {
            continue;
        }
        if let Some(fmt) = line.strip_prefix("Format:") {
            let fields: Vec<String> = fmt.split(',').map(|f| f.trim().to_ascii_lowercase()).collect();
            col_count = fields.len().max(1);
            for (i, name) in fields.iter().enumerate() {
                match name.as_str() {
                    "start" => start_col = i,
                    "end" => end_col = i,
                    "text" => text_col = i,
                    _ => {}
                }
            }
            continue;
        }
        if let Some(payload) = line.strip_prefix("Dialogue:") {
            let parts: Vec<&str> = payload.splitn(col_count, ',').collect();
            if parts.len() <= text_col.max(start_col).max(end_col) {
                continue;
            }
            let Some(start_ms) = parse_timestamp(parts[start_col].trim()) else { continue };
            let Some(end_ms) = parse_timestamp(parts[end_col].trim()) else { continue };
            let alignment = extract_ass_alignment(parts[text_col]);
            let text_raw = parts[text_col]
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ");
            let cleaned = strip_html_and_ass_tags(&text_raw);
            if cleaned.trim().is_empty() {
                continue;
            }
            cues.push(SubtitleCue {
                index: 0,
                start_ms,
                end_ms,
                text: cleaned,
                is_ass: true,
                alignment,
            });
        }
    }
    cues
}

fn parse_time_range(line: &str) -> Option<(i64, i64)> {
    let mut parts = line.split("-->");
    let start_s = parts.next()?.trim().split_whitespace().next()?;
    let end_s = parts.next()?.trim().split_whitespace().next()?;
    let start = parse_timestamp(start_s)?;
    let end = parse_timestamp(end_s)?;
    if end < start {
        None
    } else {
        Some((start, end))
    }
}

fn parse_timestamp(s: &str) -> Option<i64> {
    // Supports HH:MM:SS,mmm | HH:MM:SS.mmm | MM:SS.mmm | H:MM:SS.cc (ASS)
    let clean = s.trim().replace(',', ".");
    let mut main_and_frac = clean.split('.');
    let main = main_and_frac.next()?;
    let frac = main_and_frac.next().unwrap_or("0");

    let nums: Vec<i64> = main.split(':').filter_map(|p| p.parse::<i64>().ok()).collect();
    let (h, m, sec) = match nums.len() {
        3 => (nums[0], nums[1], nums[2]),
        2 => (0, nums[0], nums[1]),
        _ => return None,
    };

    let ms = match frac.len() {
        0 => 0,
        1 => frac.parse::<i64>().ok()? * 100,
        2 => frac.parse::<i64>().ok()? * 10,
        _ => frac[..3].parse::<i64>().ok()?,
    };

    Some(((h * 3600) + (m * 60) + sec) * 1000 + ms)
}

fn extract_ass_alignment(text: &str) -> Option<u8> {
    let idx = text.find("\\an")?;
    let ch = text.as_bytes().get(idx + 3)?;
    if (b'1'..=b'9').contains(ch) {
        Some(*ch - b'0')
    } else {
        None
    }
}

fn strip_html_and_ass_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_angle = false;
    let mut in_brace = false;
    for ch in input.chars() {
        match ch {
            '{' => in_brace = true,
            '}' => in_brace = false,
            '<' => in_angle = true,
            '>' => in_angle = false,
            _ if !in_brace && !in_angle => out.push(ch),
            _ => {}
        }
    }
    out.lines()
        .map(str::trim)
        .filter(|l| !l.is_empty())
        .collect::<Vec<_>>()
        .join("\n")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_srt_and_supports_dialogue_seek() {
        let srt = "1\n00:00:01,000 --> 00:00:03,500\n<i>Hello</i> world\n\n2\n00:00:05,200 --> 00:00:07,000\nSecond line\n";
        let mut eng = SubtitleEngine::new();
        assert_eq!(eng.load_primary(srt, "srt"), 2);

        let f = eng.query_dual(2000);
        assert_eq!(f.primary, vec!["Hello world"]);
        assert_eq!(eng.next_dialogue_ms(2000), Some(5200));
        assert_eq!(eng.prev_dialogue_ms(6000), Some(1000));
    }

    #[test]
    fn parses_ass_with_override_tags_and_dual_overlap() {
        let ass = "[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:02.00,0:00:05.00,Default,,0,0,0,,{\\an8\\pos(100,50)}Top line\\NLine two\n";
        let mut eng = SubtitleEngine::new();
        assert_eq!(eng.load_primary(ass, "ass"), 1);
        assert_eq!(eng.load_secondary("1\n00:00:02,500 --> 00:00:04,000\nSub 2\n", "srt"), 1);
        let frame = eng.query_dual(3000);
        assert_eq!(frame.primary, vec!["Top line\nLine two"]);
        assert_eq!(frame.secondary, vec!["Sub 2"]);
        assert!(frame.avoid_overlap);
    }

    #[test]
    fn analyzes_intro_outro_and_scene_chapters() {
        let srt = "\
1
00:00:05,000 --> 00:00:09,000
Wait, listen!

2
00:00:15,000 --> 00:00:40,000
[Opening] ♪ Running through the night ♪

3
00:00:40,500 --> 00:01:30,000
♪ Forever in the light ♪

4
00:01:32,000 --> 00:01:35,000
Let's begin the mission.

5
00:02:10,000 --> 00:02:14,000
We reached the harbor.

6
00:05:30,000 --> 00:05:50,000
[Ending] ♪ See you tomorrow ♪

7
00:05:51,000 --> 00:06:10,000
♪ Credits rolling ♪
";
        let mut eng = SubtitleEngine::new();
        eng.load_primary(srt, "srt");
        let a = eng.analyze_structure(380_000);
        assert_eq!(a.intro_start_ms, Some(15_000));
        assert_eq!(a.intro_end_ms, Some(90_000));
        assert_eq!(a.outro_start_ms, Some(330_000));
        assert!(a.chapters.iter().any(|c| c.kind == "intro"));
        assert!(a.chapters.iter().any(|c| c.kind == "outro"));
        assert!(a.chapters.iter().any(|c| c.title.contains("harbor")));
    }
}
