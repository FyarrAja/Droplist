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
}

pub fn default_backup_path() -> PathBuf {
    let base = std::env::var_os("USERPROFILE")
        .or_else(|| std::env::var_os("HOME"))
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."));
    base.join("Documents").join("Dropfast-backup.json")
}

pub fn export_backup_json(data: &BackupData) -> Result<String, String> {
    serde_json::to_string_pretty(data).map_err(|e| format!("Could not serialize backup: {e}"))
}

pub fn import_backup_json(raw: &str) -> Result<BackupData, String> {
    serde_json::from_str::<BackupData>(raw).map_err(|e| format!("Invalid backup file: {e}"))
}

pub fn parse_m3u(content: &str) -> Vec<String> {
    let mut queries = Vec::new();
    for line in content.lines() {
        let trimmed = line.trim();
        if let Some(meta) = trimmed.strip_prefix("#EXTINF:") {
            let title = meta.split_once(',').map(|(_, rest)| rest.trim()).unwrap_or("");
            if title.len() >= 2 && !queries.iter().any(|q: &String| q.eq_ignore_ascii_case(title)) {
                queries.push(title.to_owned());
            }
        } else if !trimmed.is_empty() && !trimmed.starts_with('#') && !trimmed.contains("://") {
            let stem = trimmed
                .rsplit(['/', '\\'])
                .next()
                .unwrap_or(trimmed)
                .rsplit_once('.')
                .map(|(a, _)| a)
                .unwrap_or(trimmed)
                .trim();
            if stem.len() >= 2 && !queries.iter().any(|q: &String| q.eq_ignore_ascii_case(stem)) {
                queries.push(stem.to_owned());
            }
        }
        if queries.len() >= 60 {
            break;
        }
    }
    queries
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
