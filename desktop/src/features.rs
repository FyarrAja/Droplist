use crate::ytm::Item;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::PathBuf;
use std::time::{Instant, SystemTime, UNIX_EPOCH};

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
pub enum AccentTheme {
    #[default]
    Pearl,
    Cover,
    Ocean,
    Emerald,
    Amber,
    Rose,
    Violet,
    Coral,
    Sky,
}

impl AccentTheme {
    pub const ALL: [Self; 9] = [
        Self::Pearl,
        Self::Cover,
        Self::Ocean,
        Self::Emerald,
        Self::Amber,
        Self::Rose,
        Self::Violet,
        Self::Coral,
        Self::Sky,
    ];

    pub fn label(self) -> &'static str {
        match self {
            Self::Pearl => "Pearl",
            Self::Cover => "Cover",
            Self::Ocean => "Ocean",
            Self::Emerald => "Emerald",
            Self::Amber => "Amber",
            Self::Rose => "Rose",
            Self::Violet => "Violet",
            Self::Coral => "Coral",
            Self::Sky => "Sky",
        }
    }

    pub fn hex(self) -> u32 {
        match self {
            Self::Pearl => 0xEEEEF0,
            Self::Cover => 0xC8D4FF,
            Self::Ocean => 0x5BA8F7,
            Self::Emerald => 0x52C992,
            Self::Amber => 0xF0BA58,
            Self::Rose => 0xEC7BA2,
            Self::Violet => 0xB38BFF,
            Self::Coral => 0xF2846E,
            Self::Sky => 0x66D2E6,
        }
    }
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum SettingsCategory {
    #[default]
    All,
    Appearance,
    Sound,
    Playback,
    Desktop,
    Backup,
}

impl SettingsCategory {
    pub const ALL: [Self; 6] = [
        Self::All,
        Self::Appearance,
        Self::Sound,
        Self::Playback,
        Self::Desktop,
        Self::Backup,
    ];

    pub fn label(self) -> &'static str {
        match self {
            Self::All => "All",
            Self::Appearance => "Appearance",
            Self::Sound => "Sound",
            Self::Playback => "Playback",
            Self::Desktop => "Desktop",
            Self::Backup => "Backup",
        }
    }
}

fn default_one() -> f32 {
    1.0
}

#[derive(Clone, Debug, Serialize, Deserialize)]
pub struct BackupData {
    pub version: u32,
    pub liked: Vec<Item>,
    pub recent: Vec<Item>,
    pub search_history: Vec<String>,
    pub sound_speed: f32,
    pub sound_reverb: f32,
    #[serde(default = "default_one")]
    pub sound_filter: f32,
    pub sound_lofi: bool,
    pub sound_8d: bool,
    pub crossfade_secs: u8,
    pub accent_theme: AccentTheme,
    pub quiz_best_score: u32,
    pub quiz_total_points: u32,
    #[serde(default)]
    pub eq_preamp_trim_db: f32,
    #[serde(default)]
    pub stereo_balance: f32,
    #[serde(default)]
    pub saved_eq_presets: Vec<crate::player::SavedEqPreset>,
}

pub fn default_backup_path() -> PathBuf {
    let base = std::env::var_os("USERPROFILE")
        .or_else(|| std::env::var_os("HOME"))
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."));
    base.join("Documents").join("Dropfast-backup.json")
}

pub fn default_export_path(ext: &str) -> PathBuf {
    let base = std::env::var_os("USERPROFILE")
        .or_else(|| std::env::var_os("HOME"))
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."));
    base.join("Documents").join(format!("Dropfast-playlist.{ext}"))
}

pub fn export_backup_json(data: &BackupData) -> Result<String, String> {
    serde_json::to_string_pretty(data).map_err(|e| format!("Could not serialize backup: {e}"))
}

pub fn import_backup_json(raw: &str) -> Result<BackupData, String> {
    serde_json::from_str::<BackupData>(raw).map_err(|e| format!("Invalid backup file: {e}"))
}

fn parse_duration_secs(raw: &str) -> u64 {
    let parts: Vec<u64> = raw.trim().split(':').filter_map(|p| p.parse().ok()).collect();
    match parts.as_slice() {
        [m, s] => m * 60 + s,
        [h, m, s] => h * 3600 + m * 60 + s,
        _ => 0,
    }
}

fn csv_cell(raw: &str) -> String {
    let clean = raw.replace(['\r', '\n'], " ");
    let trimmed = clean.trim();
    if trimmed.contains(',') || trimmed.contains('"') {
        format!("\"{}\"", trimmed.replace('"', "\"\""))
    } else {
        trimmed.to_owned()
    }
}

pub fn export_m3u8(items: &[Item]) -> String {
    let mut out = String::from("#EXTM3U\n");
    let mut seen = std::collections::HashSet::new();
    for it in items {
        if !it.is_song() || !seen.insert(it.video_id.as_str()) {
            continue;
        }
        let sec = parse_duration_secs(&it.duration);
        let artist = it.subtitle.split(" • ").next().unwrap_or("").trim();
        let label = if !artist.is_empty() {
            format!("{artist} - {}", it.title)
        } else {
            it.title.clone()
        };
        let label = label.replace(['\r', '\n'], " ");
        out.push_str(&format!("#EXTINF:{sec},{}\n", label.trim()));
        out.push_str(&format!("https://music.youtube.com/watch?v={}\n", it.video_id));
    }
    out
}

pub fn export_csv(items: &[Item]) -> String {
    let mut out = String::from("Title,Artist,Duration,URL\n");
    let mut seen = std::collections::HashSet::new();
    for it in items {
        if !it.is_song() || !seen.insert(it.video_id.as_str()) {
            continue;
        }
        let artist = it.subtitle.split(" • ").next().unwrap_or("").trim();
        let url = format!("https://music.youtube.com/watch?v={}", it.video_id);
        out.push_str(&format!(
            "{},{},{},{}\n",
            csv_cell(&it.title),
            csv_cell(artist),
            csv_cell(&it.duration),
            csv_cell(&url)
        ));
    }
    out
}

fn parse_csv_fields(line: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut cur = String::new();
    let mut in_quotes = false;
    let mut chars = line.chars().peekable();
    while let Some(ch) = chars.next() {
        if ch == '"' && in_quotes && chars.peek() == Some(&'"') {
            cur.push('"');
            chars.next();
        } else if ch == '"' {
            in_quotes = !in_quotes;
        } else if ch == ',' && !in_quotes {
            out.push(cur.trim().to_owned());
            cur.clear();
        } else {
            cur.push(ch);
        }
    }
    out.push(cur.trim().to_owned());
    out
}

pub fn parse_m3u(content: &str) -> Vec<String> {
    let mut queries = Vec::new();
    let mut title_col: Option<usize> = None;
    let mut artist_col: Option<usize> = None;
    let mut csv_header_seen = false;
    for line in content.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }
        if let Some(meta) = trimmed.strip_prefix("#EXTINF:") {
            let title = meta.split_once(',').map(|(_, rest)| rest.trim()).unwrap_or("");
            if title.len() >= 2 && !queries.iter().any(|q: &String| q.eq_ignore_ascii_case(title)) {
                queries.push(title.to_owned());
            }
        } else if !trimmed.starts_with('#') && !trimmed.contains("://") && trimmed.contains(',') {
            let cols = parse_csv_fields(trimmed);
            if !csv_header_seen {
                let t_idx = cols.iter().position(|c| {
                    let l = c.to_ascii_lowercase();
                    matches!(l.as_str(), "title" | "track name" | "track" | "song")
                });
                let a_idx = cols.iter().position(|c| {
                    let l = c.to_ascii_lowercase();
                    matches!(l.as_str(), "artist" | "artist name(s)" | "artist name" | "artists")
                });
                if t_idx.is_some() {
                    title_col = t_idx;
                    artist_col = a_idx;
                    csv_header_seen = true;
                    continue;
                }
            }
            let q = if let Some(ti) = title_col.filter(|i| csv_header_seen && *i < cols.len()) {
                let t = &cols[ti];
                let a = artist_col.and_then(|ai| cols.get(ai)).map(String::as_str).unwrap_or("");
                if !a.is_empty() { format!("{a} - {t}") } else { t.clone() }
            } else {
                cols.iter().take(2).filter(|c| !c.is_empty()).cloned().collect::<Vec<_>>().join(" - ")
            };
            let q = q.trim();
            if q.len() >= 2 && !queries.iter().any(|existing: &String| existing.eq_ignore_ascii_case(q)) {
                queries.push(q.to_owned());
            }
        } else if !trimmed.starts_with('#') && !trimmed.contains("://") {
            let stem = trimmed
                .rsplit(['/', '\\'])
                .next()
                .unwrap_or(trimmed)
                .rsplit_once('.')
                .map(|(a, _)| a)
                .unwrap_or(trimmed)
                .replace('_', " ")
                .trim()
                .to_owned();
            if stem.len() >= 2 && !queries.iter().any(|q: &String| q.eq_ignore_ascii_case(&stem)) {
                queries.push(stem);
            }
        }
        if queries.len() >= 60 {
            break;
        }
    }
    queries
}

pub enum PlaylistLinkKind {
    YouTube(String),
    Spotify(String),
    Deezer(String),
    AppleMusic(String),
    DirectFile(String),
}

pub struct RemotePlaylist {
    pub title: String,
    pub queries: Vec<String>,
    pub source_label: &'static str,
}

fn extract_after<'a>(hay: &'a str, marker: &str, take_fn: impl Fn(char) -> bool) -> Option<String> {
    let rest = hay.split_once(marker)?.1;
    let val: String = rest.chars().take_while(|c| take_fn(*c)).collect();
    if val.len() >= 4 { Some(val) } else { None }
}

pub fn classify_playlist_link(raw: &str) -> Option<PlaylistLinkKind> {
    let url = raw.trim();
    let lower = url.to_ascii_lowercase();
    let without_scheme = lower.strip_prefix("https://").or_else(|| lower.strip_prefix("http://"))?;
    let host = without_scheme.split('/').next()?.split('?').next()?.trim_start_matches("www.");
    let path_only = url.split('?').next().unwrap_or(url).to_ascii_lowercase();
    if host == "youtube.com" || host == "music.youtube.com" {
        let id = extract_after(url, "list=", |c| c.is_ascii_alphanumeric() || c == '_' || c == '-')?;
        (id.len() >= 8).then_some(PlaylistLinkKind::YouTube(id))
    } else if host == "open.spotify.com" || host == "spotify.com" {
        let id = extract_after(url, "/playlist/", |c| c.is_ascii_alphanumeric())?;
        (id.len() >= 10).then_some(PlaylistLinkKind::Spotify(id))
    } else if host == "deezer.com" || host == "api.deezer.com" {
        let id = extract_after(url, "/playlist/", |c| c.is_ascii_digit())?;
        Some(PlaylistLinkKind::Deezer(id))
    } else if host == "music.apple.com" && path_only.contains("/playlist/") && lower.starts_with("https://") {
        Some(PlaylistLinkKind::AppleMusic(url.to_owned()))
    } else if lower.starts_with("https://")
        && (path_only.ends_with(".m3u")
            || path_only.ends_with(".m3u8")
            || path_only.ends_with(".csv")
            || path_only.ends_with(".txt"))
    {
        Some(PlaylistLinkKind::DirectFile(url.to_owned()))
    } else {
        None
    }
}

pub fn parse_spotify_embed_html(html: &str) -> Option<RemotePlaylist> {
    let start = html.find("<script id=\"__NEXT_DATA__\"")?;
    let after_tag = html[start..].find('>')? + start + 1;
    let end = html[after_tag..].find("</script>")? + after_tag;
    let root: serde_json::Value = serde_json::from_str(&html[after_tag..end]).ok()?;
    let entity = root.pointer("/props/pageProps/state/data/entity")?;
    let title = entity.get("name").and_then(|v| v.as_str()).unwrap_or("Spotify Playlist").trim().to_owned();
    let mut queries = Vec::new();
    for item in entity.get("trackList").and_then(|v| v.as_array())? {
        let name = item.get("title").and_then(|v| v.as_str()).unwrap_or("").replace('\u{00A0}', " ");
        let artist = item.get("subtitle").and_then(|v| v.as_str()).unwrap_or("").replace('\u{00A0}', " ");
        let (n, a) = (name.trim(), artist.trim());
        if n.is_empty() {
            continue;
        }
        let q = if a.is_empty() { n.to_owned() } else { format!("{a} - {n}") };
        if !queries.contains(&q) {
            queries.push(q);
        }
        if queries.len() >= 50 {
            break;
        }
    }
    (!queries.is_empty()).then_some(RemotePlaylist { title, queries, source_label: "Spotify" })
}

pub fn parse_deezer_playlist_json(raw: &str) -> Option<RemotePlaylist> {
    let root: serde_json::Value = serde_json::from_str(raw).ok()?;
    let title = root.get("title").and_then(|v| v.as_str()).unwrap_or("Deezer Playlist").trim().to_owned();
    let mut queries = Vec::new();
    for item in root.pointer("/tracks/data").and_then(|v| v.as_array())? {
        let name = item.get("title").and_then(|v| v.as_str()).unwrap_or("").trim();
        let artist = item.pointer("/artist/name").and_then(|v| v.as_str()).unwrap_or("").trim();
        if name.is_empty() {
            continue;
        }
        let q = if artist.is_empty() { name.to_owned() } else { format!("{artist} - {name}") };
        if !queries.contains(&q) {
            queries.push(q);
        }
        if queries.len() >= 50 {
            break;
        }
    }
    (!queries.is_empty()).then_some(RemotePlaylist { title, queries, source_label: "Deezer" })
}

pub fn parse_apple_music_html(html: &str) -> Option<RemotePlaylist> {
    let mut rest = html;
    while let Some(pos) = rest.find("application/ld+json") {
        let after = &rest[pos..];
        let Some(gt) = after.find('>') else { break };
        let body = &after[gt + 1..];
        let Some(end) = body.find("</script>") else { break };
        let json_str = body[..end].trim();
        rest = &body[end + 9..];
        let Ok(root) = serde_json::from_str::<serde_json::Value>(json_str) else { continue };
        let Some(tracks) = root.get("track").and_then(|v| v.as_array()) else { continue };
        let title = root.get("name").and_then(|v| v.as_str()).unwrap_or("Apple Music Playlist").trim().to_owned();
        let mut queries = Vec::new();
        for t in tracks {
            let name = t.get("name").and_then(|v| v.as_str()).unwrap_or("").trim();
            let by = match t.get("byArtist") {
                Some(serde_json::Value::Array(arr)) => arr.first().and_then(|v| v.get("name")).and_then(|v| v.as_str()).unwrap_or(""),
                Some(serde_json::Value::Object(obj)) => obj.get("name").and_then(|v| v.as_str()).unwrap_or(""),
                _ => "",
            }.trim();
            if name.is_empty() {
                continue;
            }
            let q = if by.is_empty() { name.to_owned() } else { format!("{by} - {name}") };
            if !queries.contains(&q) {
                queries.push(q);
            }
            if queries.len() >= 50 {
                break;
            }
        }
        if !queries.is_empty() {
            return Some(RemotePlaylist { title, queries, source_label: "Apple Music" });
        }
    }
    None
}

fn fetch_url_text(agent: &ureq::Agent, url: &str) -> Result<String, String> {
    use std::io::Read;
    let resp = agent
        .get(url)
        .set("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36")
        .timeout(std::time::Duration::from_secs(14))
        .call()
        .map_err(|e| format!("Failed to fetch link: {e}"))?;
    let mut buf = Vec::new();
    resp.into_reader()
        .take(2 * 1024 * 1024)
        .read_to_end(&mut buf)
        .map_err(|e| format!("Failed reading link response: {e}"))?;
    Ok(String::from_utf8_lossy(&buf).into_owned())
}

pub fn fetch_playlist_link(agent: &ureq::Agent, raw_url: &str) -> Result<(PlaylistLinkKind, Option<RemotePlaylist>), String> {
    let kind = classify_playlist_link(raw_url)
        .ok_or_else(|| "Unsupported link. Use YouTube Music, Spotify, Deezer, Apple Music, or HTTPS .m3u8/.csv URL.".to_owned())?;
    match &kind {
        PlaylistLinkKind::YouTube(_) => Ok((kind, None)),
        PlaylistLinkKind::Spotify(id) => {
            let html = fetch_url_text(agent, &format!("https://open.spotify.com/embed/playlist/{id}"))?;
            let parsed = parse_spotify_embed_html(&html)
                .ok_or_else(|| "Could not read Spotify playlist (make sure it is public).".to_owned())?;
            Ok((kind, Some(parsed)))
        }
        PlaylistLinkKind::Deezer(id) => {
            let raw = fetch_url_text(agent, &format!("https://api.deezer.com/playlist/{id}"))?;
            let parsed = parse_deezer_playlist_json(&raw)
                .ok_or_else(|| "Deezer playlist is empty or private.".to_owned())?;
            Ok((kind, Some(parsed)))
        }
        PlaylistLinkKind::AppleMusic(url) => {
            let html = fetch_url_text(agent, url)?;
            let parsed = parse_apple_music_html(&html)
                .ok_or_else(|| "Could not read Apple Music playlist (try exporting .csv).".to_owned())?;
            Ok((kind, Some(parsed)))
        }
        PlaylistLinkKind::DirectFile(url) => {
            let text = fetch_url_text(agent, url)?;
            let queries = parse_m3u(&text);
            if queries.is_empty() {
                return Err("No tracks found in that playlist URL.".to_owned());
            }
            Ok((kind, Some(RemotePlaylist { title: "Playlist URL".to_owned(), queries, source_label: "Link" })))
        }
    }
}

#[derive(Clone, Debug, Default)]
pub struct ListeningStats {
    pub liked_count: usize,
    pub recent_count: usize,
    pub search_count: usize,
    pub top_artists: Vec<(String, usize)>,
}

pub fn compute_stats(liked: &[Item], recent: &[Item], searches: &[String]) -> ListeningStats {
    let mut counts: HashMap<String, usize> = HashMap::new();
    for item in liked.iter().chain(recent.iter()) {
        let artist = item
            .subtitle
            .split(['•', '·', ','])
            .next()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        if let Some(name) = artist {
            *counts.entry(name.to_owned()).or_insert(0) += 1;
        }
    }
    let mut top_artists: Vec<(String, usize)> = counts.into_iter().collect();
    top_artists.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));
    top_artists.truncate(5);
    ListeningStats {
        liked_count: liked.len(),
        recent_count: recent.len(),
        search_count: searches.len(),
        top_artists,
    }
}

pub const QUIZ_ROUNDS: usize = 10;
pub const QUIZ_SECONDS: u64 = 15;

#[derive(Clone, Debug)]
pub struct QuizRound {
    pub answer: Item,
    pub choices: Vec<Item>,
    pub selected: Option<usize>,
    pub started_at: Instant,
}

#[derive(Clone, Debug, Default)]
pub struct QuizState {
    pub active: bool,
    pub finished: bool,
    pub round_index: usize,
    pub total_rounds: usize,
    pub score: u32,
    pub streak: u32,
    pub correct: u32,
    pub pool: Vec<Item>,
    pub current: Option<QuizRound>,
    pub error: Option<String>,
}

impl QuizState {
    pub fn start(&mut self, pool: Vec<Item>) -> Option<Item> {
        let mut unique: Vec<Item> = Vec::new();
        for item in pool {
            if item.is_song() && !unique.iter().any(|u| u.video_id == item.video_id) {
                unique.push(item);
            }
        }
        if unique.len() < 4 {
            self.active = false;
            self.finished = false;
            self.current = None;
            self.error = Some("Play or like at least 4 songs to start Guess the Song.".to_owned());
            return None;
        }
        self.error = None;
        self.active = true;
        self.finished = false;
        self.round_index = 0;
        self.total_rounds = QUIZ_ROUNDS.min(unique.len());
        self.score = 0;
        self.streak = 0;
        self.correct = 0;
        shuffle_slice(&mut unique, seed_now());
        self.pool = unique;
        self.build_round()
    }

    pub fn build_round(&mut self) -> Option<Item> {
        if self.round_index >= self.total_rounds || self.round_index >= self.pool.len() {
            self.active = false;
            self.finished = true;
            self.current = None;
            return None;
        }
        let answer = self.pool[self.round_index].clone();
        let mut distractors: Vec<Item> = self
            .pool
            .iter()
            .filter(|i| i.video_id != answer.video_id)
            .cloned()
            .collect();
        shuffle_slice(&mut distractors, seed_now().wrapping_add(self.round_index as u64 + 17));
        let mut choices = vec![answer.clone()];
        choices.extend(distractors.into_iter().take(3));
        shuffle_slice(&mut choices, seed_now().wrapping_add(self.round_index as u64 * 31 + 7));
        let song = answer.clone();
        self.current = Some(QuizRound {
            answer,
            choices,
            selected: None,
            started_at: Instant::now(),
        });
        Some(song)
    }

    pub fn answer(&mut self, choice_idx: usize) -> Option<(bool, u32)> {
        let round = self.current.as_mut()?;
        if round.selected.is_some() || choice_idx >= round.choices.len() {
            return None;
        }
        round.selected = Some(choice_idx);
        let right = round.choices[choice_idx].video_id == round.answer.video_id;
        let earned = if right {
            let elapsed = round.started_at.elapsed().as_secs().min(QUIZ_SECONDS);
            let pts = 100 + (QUIZ_SECONDS - elapsed) as u32 * 5;
            self.score += pts;
            self.streak += 1;
            self.correct += 1;
            pts
        } else {
            self.streak = 0;
            0
        };
        Some((right, earned))
    }

    pub fn next_round(&mut self) -> Option<Item> {
        self.round_index += 1;
        self.build_round()
    }

    pub fn seconds_left(&self) -> u64 {
        let Some(round) = &self.current else { return 0 };
        if round.selected.is_some() {
            return 0;
        }
        QUIZ_SECONDS.saturating_sub(round.started_at.elapsed().as_secs())
    }
}

fn seed_now() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos() as u64).unwrap_or(42)
}

fn shuffle_slice<T>(items: &mut [T], mut seed: u64) {
    for i in (1..items.len()).rev() {
        seed = seed.wrapping_mul(6364136223846793005).wrapping_add(1442695040888963407);
        let j = (seed as usize) % (i + 1);
        items.swap(i, j);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn song(id: &str, title: &str, artist: &str) -> Item {
        Item {
            title: title.to_owned(),
            subtitle: artist.to_owned(),
            extra: String::new(),
            duration: "3:00".to_owned(),
            thumb: String::new(),
            video_id: id.to_owned(),
            browse_id: String::new(),
            artist_id: String::new(),
            album_id: String::new(),
            is_artist: false,
            artists: Vec::new(),
        }
    }

    #[test]
    fn backup_roundtrips_json_and_rejects_bad_input() {
        let data = BackupData {
            version: 1,
            liked: vec![song("v1", "Always", "Daniel Caesar")],
            recent: Vec::new(),
            search_history: vec!["always".to_owned()],
            sound_speed: 0.86,
            sound_reverb: 0.4,
            sound_filter: 0.72,
            sound_lofi: true,
            sound_8d: false,
            crossfade_secs: 4,
            accent_theme: AccentTheme::Ocean,
            quiz_best_score: 420,
            quiz_total_points: 900,
            eq_preamp_trim_db: 0.0,
            stereo_balance: 0.0,
            saved_eq_presets: Vec::new(),
        };
        let encoded = export_backup_json(&data).unwrap();
        let decoded = import_backup_json(&encoded).unwrap();
        assert_eq!(decoded.liked[0].video_id, "v1");
        assert_eq!(decoded.accent_theme, AccentTheme::Ocean);
        assert!(import_backup_json("{not valid").is_err());
    }

    #[test]
    fn parse_m3u_extracts_unique_queries() {
        let text = "#EXTM3U\n#EXTINF:200,Daniel Caesar - Always\nhttps://example.com/a\n#EXTINF:200,daniel caesar - always\nC:\\Music\\Rex Orange County - Best Friend.mp3\n";
        let got = parse_m3u(text);
        assert_eq!(got, vec!["Daniel Caesar - Always", "Rex Orange County - Best Friend"]);
        let items = vec![
            song("a1", "Always, Live", "Daniel Caesar • NEVER ENOUGH"),
            song("b2", "Best Friend", "Rex Orange County"),
        ];
        let m3u = export_m3u8(&items);
        assert!(m3u.starts_with("#EXTM3U"));
        assert!(m3u.contains("https://music.youtube.com/watch?v=a1"));
        let csv = export_csv(&items);
        assert!(csv.starts_with("Title,Artist,Duration,URL"));
        assert!(csv.contains("\"Always, Live\",Daniel Caesar"));
        let spotify = "Track Name,Artist Name(s),Album\n\"Always, Live\",Daniel Caesar,Case Study\nBest Friend,Rex Orange County,Apricot\n";
        assert_eq!(parse_m3u(spotify), vec!["Daniel Caesar - Always, Live", "Rex Orange County - Best Friend"]);
        assert!(matches!(classify_playlist_link("https://music.youtube.com/playlist?list=PL1234567890"), Some(PlaylistLinkKind::YouTube(_))));
        assert!(matches!(classify_playlist_link("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"), Some(PlaylistLinkKind::Spotify(_))));
        assert!(matches!(classify_playlist_link("https://www.deezer.com/playlist/908622995"), Some(PlaylistLinkKind::Deezer(_))));
        let sp_html = r#"<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Vibe","trackList":[{"title":"Always","subtitle":"Daniel\u00a0Caesar"}]}}}}}}</script>"#;
        let sp = parse_spotify_embed_html(sp_html).unwrap();
        assert_eq!(sp.title, "Vibe");
        assert_eq!(sp.queries, vec!["Daniel Caesar - Always"]);
        let dz_json = r#"{"title":"Chill","tracks":{"data":[{"title":"Snooze","artist":{"name":"SZA"}}]}}"#;
        let dz = parse_deezer_playlist_json(dz_json).unwrap();
        assert_eq!(dz.queries, vec!["SZA - Snooze"]);
    }

    #[test]
    fn stats_ranks_real_artists_and_quiz_plays_rounds() {
        let pool = vec![
            song("a", "Always", "Daniel Caesar • NEVER ENOUGH"),
            song("b", "Best Part", "Daniel Caesar, H.E.R."),
            song("c", "Snooze", "SZA"),
            song("d", "Best Friend", "Rex Orange County"),
        ];
        let stats = compute_stats(&pool[..2], &pool[2..], &["sza".to_owned()]);
        assert_eq!(stats.top_artists[0], ("Daniel Caesar".to_owned(), 2));
        let mut quiz = QuizState::default();
        assert!(quiz.start(pool[..2].to_vec()).is_none());
        assert!(quiz.error.is_some());
        let target = quiz.start(pool).unwrap();
        let idx = quiz.current.as_ref().unwrap().choices.iter().position(|c| c.video_id == target.video_id).unwrap();
        assert_eq!(quiz.answer(idx).map(|(ok, _)| ok), Some(true));
        assert!(quiz.score >= 100);
    }
}
