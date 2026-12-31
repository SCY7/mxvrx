use serde::{Deserialize, Serialize};
use std::cmp::Ordering;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ParsedEpisode {
    pub series: String,
    pub season: Option<u32>,
    pub episode: Option<u32>,
    pub display_title: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct PlaylistItem {
    pub title: String,
    pub uri: String,
    pub duration_sec: Option<i64>,
    pub logo_url: Option<String>,
    pub group_title: Option<String>,
}

/// Natural human comparator: "Ep 2.mkv" < "Ep 10.mkv".
pub fn natural_cmp(a: &str, b: &str) -> Ordering {
    let mut ai = a.chars().peekable();
    let mut bi = b.chars().peekable();

    loop {
        match (ai.peek(), bi.peek()) {
            (None, None) => return Ordering::Equal,
            (None, Some(_)) => return Ordering::Less,
            (Some(_), None) => return Ordering::Greater,
            (Some(ac), Some(bc)) if ac.is_ascii_digit() && bc.is_ascii_digit() => {
                let mut an = String::new();
                while let Some(&c) = ai.peek() {
                    if c.is_ascii_digit() {
                        an.push(c);
                        ai.next();
                    } else {
                        break;
                    }
                }
                let mut bn = String::new();
                while let Some(&c) = bi.peek() {
                    if c.is_ascii_digit() {
                        bn.push(c);
                        bi.next();
                    } else {
                        break;
                    }
                }
                let at = an.trim_start_matches('0');
                let bt = bn.trim_start_matches('0');
                match at.len().cmp(&bt.len()).then_with(|| at.cmp(bt)).then_with(|| an.len().cmp(&bn.len())) {
                    Ordering::Equal => continue,
                    other => return other,
                }
            }
            (Some(ac), Some(bc)) => {
                let al = ac.to_ascii_lowercase();
                let bl = bc.to_ascii_lowercase();
                if al != bl {
                    return al.cmp(&bl);
                }
                ai.next();
                bi.next();
            }
        }
    }
}

/// Parses TV/anime episode naming conventions like S01E02, 1x02, or "Show - 04".
pub fn parse_episode_title(filename: &str) -> ParsedEpisode {
    let stem = filename
        .rsplit_once('.')
        .map(|(s, _)| s)
        .unwrap_or(filename)
        .replace(['.', '_'], " ");

    // Match SxxEyy
    let bytes = stem.as_bytes();
    for i in 0..bytes.len().saturating_sub(4) {
        if (bytes[i] == b'S' || bytes[i] == b's') && bytes[i + 1].is_ascii_digit() {
            let mut j = i + 1;
            while j < bytes.len() && bytes[j].is_ascii_digit() {
                j += 1;
            }
            if j < bytes.len() && (bytes[j] == b'E' || bytes[j] == b'e') {
                let mut k = j + 1;
                while k < bytes.len() && bytes[k].is_ascii_digit() {
                    k += 1;
                }
                if k > j + 1 {
                    let season = stem[i + 1..j].parse::<u32>().ok();
                    let episode = stem[j + 1..k].parse::<u32>().ok();
                    let series = stem[..i].trim_matches(|c: char| c == ' ' || c == '-').to_string();
                    let display = if !series.is_empty() {
                        format!("{} • S{:02}E{:02}", series, season.unwrap_or(0), episode.unwrap_or(0))
                    } else {
                        stem.trim().to_string()
                    };
                    return ParsedEpisode {
                        series,
                        season,
                        episode,
                        display_title: display,
                    };
                }
            }
        }
    }

    // Match " - NN" anime style
    if let Some((left, right)) = stem.rsplit_once(" - ") {
        let ep_tok = right.split_whitespace().next().unwrap_or("");
        if !ep_tok.is_empty() && ep_tok.chars().all(|c| c.is_ascii_digit()) {
            let ep = ep_tok.parse::<u32>().ok();
            let series = left.trim().to_string();
            return ParsedEpisode {
                series: series.clone(),
                season: Some(1),
                episode: ep,
                display_title: format!("{} • Ep {}", series, ep.unwrap_or(0)),
            };
        }
    }

    ParsedEpisode {
        series: String::new(),
        season: None,
        episode: None,
        display_title: stem.trim().to_string(),
    }
}

/// Parses M3U/M3U8 playlists while rejecting HLS media segment manifests.
pub fn parse_m3u_playlist(content: &str) -> Vec<PlaylistItem> {
    if content.contains("#EXT-X-TARGETDURATION") || content.contains("#EXT-X-MEDIA-SEQUENCE") {
        // HLS streaming manifest, not a channel/video playlist.
        return Vec::new();
    }
    let mut items = Vec::new();
    let mut pending_title: Option<String> = None;
    let mut pending_duration: Option<i64> = None;
    let mut pending_logo: Option<String> = None;
    let mut pending_group: Option<String> = None;

    for raw in content.lines() {
        let line = raw.trim();
        if line.is_empty() {
            continue;
        }
        if let Some(info) = line.strip_prefix("#EXTINF:") {
            let (meta, title) = info.split_once(',').unwrap_or((info, ""));
            pending_duration = meta
                .split_whitespace()
                .next()
                .and_then(|d| d.parse::<f64>().ok())
                .map(|d| d as i64)
                .filter(|&d| d > 0);
            pending_logo = extract_attr(meta, "tvg-logo");
            pending_group = extract_attr(meta, "group-title");
            pending_title = if title.trim().is_empty() {
                None
            } else {
                Some(title.trim().to_string())
            };
            continue;
        }
        if line.starts_with('#') {
            continue;
        }
        let fallback_title = line
            .rsplit(['/', '\\'])
            .next()
            .unwrap_or(line)
            .to_string();
        items.push(PlaylistItem {
            title: pending_title.take().unwrap_or(fallback_title),
            uri: line.to_string(),
            duration_sec: pending_duration.take(),
            logo_url: pending_logo.take(),
            group_title: pending_group.take(),
        });
    }
    items
}

fn extract_attr(meta: &str, key: &str) -> Option<String> {
    let needle = format!("{}=\"", key);
    let idx = meta.find(&needle)?;
    let rest = &meta[idx + needle.len()..];
    let end = rest.find('"')?;
    let val = rest[..end].trim();
    if val.is_empty() {
        None
    } else {
        Some(val.to_string())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn natural_sort_orders_numbers_correctly() {
        let mut names = vec!["Ep 10.mkv", "Ep 2.mkv", "Ep 1.mkv"];
        names.sort_by(|a, b| natural_cmp(a, b));
        assert_eq!(names, vec!["Ep 1.mkv", "Ep 2.mkv", "Ep 10.mkv"]);
    }

    #[test]
    fn skips_hls_manifests_and_parses_m3u() {
        let hls = "#EXTM3U\n#EXT-X-TARGETDURATION:6\nseg0.ts\n";
        assert!(parse_m3u_playlist(hls).is_empty());

        let m3u = "#EXTM3U\n#EXTINF:120 tvg-logo=\"https://x/y.png\" group-title=\"News\",Channel 1\nhttps://stream/1.m3u8\n";
        let items = parse_m3u_playlist(m3u);
        assert_eq!(items.len(), 1);
        assert_eq!(items[0].title, "Channel 1");
        assert_eq!(items[0].group_title.as_deref(), Some("News"));
    }

    #[test]
    fn parses_episode_names() {
        let p = parse_episode_title("Severance.S02E05.1080p.WEB-DL.mkv");
        assert_eq!(p.season, Some(2));
        assert_eq!(p.episode, Some(5));
        assert_eq!(p.series, "Severance");
    }
}
