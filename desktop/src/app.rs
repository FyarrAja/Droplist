use crate::art::Art;
use crate::auth;
use crate::cache::Store;
use crate::discord::{Discord, Headline};
use crate::features::{self, AccentTheme, BackupData, QuizState, SettingsCategory};
use crate::hotkeys::{self, Combo, Command, Hotkeys};
use crate::library::{
    self, Catalog, DropTarget, ItemKind, LibrarySort, LibraryTab, LibraryView, SidebarLayout, SidebarMode, SidebarSlot,
    usable_sidebar_width,
};
use crate::links::{self, Link};
use crate::listen::{self, DEFAULT_RELAY_URL, ListenSession, RoomState};
use crate::media::Media;
use crate::playback::{self, Playback, Replaced, Signal, Sleep, SleepChoice};
use crate::player::{EqPreset, Player, SoundStyle, Status};
use crate::requests::{self, Ledger, SearchGate, Ticket, Typing};
use crate::translate::{self, Failure};
use crate::tray::{self, Closing, Tray};
use crate::ui;
use crate::update::{self, LATEST_RELEASE, Plan};
use crate::wake;
use crate::ytm::{
    Account, Client, FIRST_PUBLIC_ORDER, Item, LibraryParts, LibrarySource, Lyrics, Page, QUICK_PICKS, Section, Target, VIDEO_FRAME_HOST,
};
use crate::{APP_NAME, VERSION};
use eframe::egui::{self, Key, Modifiers, PointerButton};
use serde::{Deserialize, Serialize};
use std::cell::RefCell;
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};
use std::sync::mpsc::{self, Receiver, Sender};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

const RECENT_LIMIT: usize = 500;
const SEARCH_HISTORY_LIMIT: usize = 12;
const CACHED_PAGES: usize = 10;
const PAGES_KEPT_ON_TRIM: usize = 4;
const SEARCH_DEBOUNCE: Duration = Duration::from_millis(200);
const TRANSLATIONS_KEPT: usize = 10;
const NOTICE_TIME: Duration = Duration::from_secs(6);
const UPDATE_NOTICE_TIME: Duration = Duration::from_secs(20);
const RELEASE_NOTES: &str = include_str!("../RELEASE_NOTES.md");
const PROGRESS_TICK: Duration = Duration::from_millis(1000);
const LYRICS_TICK: Duration = Duration::from_millis(350);
const IDLE_TICK: Duration = Duration::from_millis(2000);
const HOME_SEEDS: usize = 3;
const COVER_LOOKUPS: usize = 2;
const QUEUED_COVERS: usize = 24;
const REMEMBERED_COVERS: usize = 500;
pub const OVERLAY_OPACITY_MIN: f32 = 0.3;
const OVERLAY_OPACITY_DEFAULT: f32 = 0.9;
pub const BACKDROP_DIM_MIN: f32 = 0.08;
pub const BACKDROP_DIM_MAX: f32 = 0.80;
pub const BACKDROP_DIM_DEFAULT: f32 = 0.24;
const BACKDROP_BLUR_PX: u32 = 160;
const BACKDROP_FULL_PX: u32 = 1920;
const BACKDROP_GIF_MAX_SIDE: u32 = 640;
const BACKDROP_GIF_MAX_FRAMES: usize = 48;
const BACKDROP_MAX_FILE_BYTES: u64 = 48 * 1024 * 1024;
const WALLPAPER_PAGE_LIMIT: usize = 12;
const WALLPAPER_JSON_LIMIT: u64 = 512 * 1024;
const WALLPAPER_THUMB_LIMIT: u64 = 1024 * 1024;
const WALLPAPER_FILE_LIMIT: u64 = 48 * 1024 * 1024;
const WALLPAPER_CACHE_PREFIX: &str = "backdrop-active";
const WINDOW_KEY: &str = "window";
pub const WINDOW_SIZE: [f32; 2] = [1360.0, 860.0];
pub const QUEUE_WIDTH_DEFAULT: f32 = 336.0;
pub const QUEUE_WIDTH_MIN: f32 = 280.0;
pub const QUEUE_WIDTH_MAX: f32 = 480.0;
pub const WINDOW_MIN: [f32; 2] = [940.0, 600.0];

#[derive(Clone, Debug, PartialEq, Eq, Hash)]
pub enum Route {
    Home,
    Library,
    Search(String),
    Browse(String),
    Liked,
    Recent,
    Settings,
    Updates,
    Together,
    Quiz,
}

pub enum Load {
    Loading,
    Ready(Box<Page>),
    Failed(String),
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
pub enum Backdrop {
    #[default]
    Artwork,
    Aurora,
    Ocean,
    Rose,
    Graphite,
    Image(String),
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
pub enum LyricStyle {
    #[default]
    Stacked,
    Classic,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct WallpaperHit {
    pub id: String,
    pub thumb_url: String,
    pub full_url: String,
    pub resolution: String,
}

#[derive(Default)]
pub struct WallpaperBrowser {
    pub open: bool,
    pub query: String,
    pub active_genre: &'static str,
    pub active_categories: &'static str,
    pub page: u32,
    pub last_page: u32,
    pub loading: bool,
    pub applying: Option<String>,
    pub error: Option<String>,
    pub request_id: u64,
    pub gallery_gen: Arc<std::sync::atomic::AtomicU64>,
    pub focus_input: bool,
    pub results: Vec<WallpaperHit>,
    pub thumbs: HashMap<String, egui::TextureHandle>,
}

#[derive(Clone, Copy, Default, PartialEq, Serialize, Deserialize)]
pub enum Repeat {
    #[default]
    Off,
    All,
    One,
}

fn default_one() -> f32 {
    1.0
}

#[derive(Serialize, Deserialize)]
#[serde(default)]
pub struct Saved {
    pub volume: f32,
    pub liked: Vec<Item>,
    pub signed_out_liked: Option<Vec<Item>>,
    pub recent: Vec<Item>,
    pub search_history: Vec<String>,
    pub pinned: Vec<Item>,
    pub sidebar: SidebarLayout,
    pub visitor: String,
    pub queue_open: bool,
    pub queue_width: f32,
    pub shuffle: bool,
    pub repeat: Repeat,
    pub account: Option<Account>,
    pub covers: Covers,
    pub queue: Vec<Item>,
    pub unshuffled: Vec<Item>,
    pub current: Option<usize>,
    pub position_ms: u64,
    pub lyrics_open: bool,
    pub lyrics_romanized: bool,
    pub lyrics_translated: bool,
    pub translation_language: String,
    pub discord: bool,
    pub discord_headline: Headline,
    pub discord_name: String,
    pub hotkeys: bool,
    pub hide_on_close: bool,
    #[serde(deserialize_with = "hotkeys::padded_combos")]
    pub hotkey_combos: [Option<Combo>; hotkeys::COUNT],
    pub overlay: bool,
    pub overlay_opacity: f32,
    pub overlay_position: Option<[f32; 2]>,
    pub overlay_controls: bool,
    pub overlay_next_up: bool,
    pub normalize_volume: bool,
    pub eq_preset: EqPreset,
    #[serde(default, deserialize_with = "deserialize_eq_gains")]
    pub custom_eq_gains: [f32; crate::player::EQ_BANDS],
    #[serde(default)]
    pub eq_low_shelf_db: f32,
    #[serde(default = "default_low_shelf_hz")]
    pub eq_low_shelf_hz: f32,
    #[serde(default)]
    pub eq_high_shelf_db: f32,
    #[serde(default = "default_high_shelf_hz")]
    pub eq_high_shelf_hz: f32,
    #[serde(default)]
    pub eq_preamp_trim_db: f32,
    #[serde(default)]
    pub stereo_balance: f32,
    #[serde(default)]
    pub saved_eq_presets: Vec<crate::player::SavedEqPreset>,
    pub bass_boost: bool,
    pub spatial_audio: bool,
    pub sound_style: SoundStyle,
    pub sound_speed: f32,
    pub sound_reverb: f32,
    #[serde(default = "default_one")]
    pub sound_filter: f32,
    pub sound_lofi: bool,
    pub sound_8d: bool,
    pub lyric_style: LyricStyle,
    pub accent_theme: AccentTheme,
    pub quiz_best_score: u32,
    pub quiz_total_points: u32,
    pub relay_url: String,
    pub listen_name: String,
    pub block_ai_music: bool,
    pub notes_seen: String,
    pub browser: String,
    pub beta_updates: bool,
    pub beta_stay: bool,
    pub ui_scale: Option<f32>,
    pub backdrop: Backdrop,
    pub backdrop_dim: f32,
    pub backdrop_blur: bool,
    pub backdrop_animate: bool,
    pub home_region: String,
    pub active_wallpaper_id: Option<String>,
    pub active_wallpaper_label: Option<String>,
}

fn default_low_shelf_hz() -> f32 {
    crate::player::DEFAULT_LOW_SHELF_HZ
}

fn default_high_shelf_hz() -> f32 {
    crate::player::DEFAULT_HIGH_SHELF_HZ
}

fn deserialize_eq_gains<'de, D>(deserializer: D) -> Result<[f32; crate::player::EQ_BANDS], D::Error>
where
    D: serde::Deserializer<'de>,
{
    struct EqGainsVisitor;

    impl<'de> serde::de::Visitor<'de> for EqGainsVisitor {
        type Value = [f32; crate::player::EQ_BANDS];

        fn expecting(&self, formatter: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
            formatter.write_str("a tuple or sequence of EQ gain values")
        }

        fn visit_seq<A>(self, mut seq: A) -> Result<Self::Value, A::Error>
        where
            A: serde::de::SeqAccess<'de>,
        {
            let mut raw = Vec::new();
            while let Some(v) = seq.next_element::<f32>()? {
                raw.push(v);
            }
            Ok(crate::player::migrate_eq_gains(&raw))
        }
    }

    deserializer.deserialize_any(EqGainsVisitor)
}

pub enum Words {
    Loading,
    Ready(Lyrics),
    Missing,
    Failed,
}

pub enum Translation {
    Loading,
    Ready(Vec<Option<String>>),
    Failed(Failure),
}

pub struct Notice {
    pub text: String,
    pub action: Option<(&'static str, Action)>,
    until: Instant,
}

#[derive(Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Covers {
    known: HashMap<String, String>,
    #[serde(skip)]
    wanted: RefCell<Vec<String>>,
}

impl Covers {
    pub fn of<'a>(&'a self, item: &'a Item) -> &'a str {
        if item.video_id.is_empty() || !item.thumb.contains(VIDEO_FRAME_HOST) {
            return &item.thumb;
        }
        match self.known.get(&item.video_id) {
            Some(cover) if !cover.is_empty() => cover,
            Some(_) => &item.thumb,
            None => {
                self.wanted.borrow_mut().push(item.video_id.clone());
                &item.thumb
            }
        }
    }
}

#[derive(Default)]
pub struct SignIn {
    pub cookie: String,
    pub busy: bool,
    pub status: String,
    pub browsers: Vec<auth::Installed>,
    pub chosen: usize,
    pub picking: bool,
}

pub struct FolderEditor {
    pub id: Option<String>,
    pub name: String,
    pub color: u8,
    pub focus: bool,
}

pub struct TagEditor {
    pub item: Item,
    pub draft: String,
    pub focus: bool,
}

impl Default for Saved {
    fn default() -> Self {
        Self {
            volume: 0.8,
            liked: Vec::new(),
            signed_out_liked: None,
            recent: Vec::new(),
            search_history: Vec::new(),
            pinned: Vec::new(),
            sidebar: SidebarLayout::default(),
            visitor: String::new(),
            queue_open: true,
            queue_width: QUEUE_WIDTH_DEFAULT,
            shuffle: false,
            repeat: Repeat::Off,
            account: None,
            covers: Covers::default(),
            queue: Vec::new(),
            unshuffled: Vec::new(),
            current: None,
            position_ms: 0,
            lyrics_open: false,
            lyrics_romanized: false,
            lyrics_translated: false,
            translation_language: translate::system_language(),
            discord: false,
            discord_headline: Headline::App,
            discord_name: String::new(),
            hotkeys: false,
            hide_on_close: false,
            hotkey_combos: hotkeys::standard_combos(),
            overlay: false,
            overlay_opacity: OVERLAY_OPACITY_DEFAULT,
            overlay_position: None,
            overlay_controls: true,
            overlay_next_up: true,
            normalize_volume: true,
            eq_preset: EqPreset::Flat,
            custom_eq_gains: [0.0; crate::player::EQ_BANDS],
            eq_low_shelf_db: 0.0,
            eq_low_shelf_hz: crate::player::DEFAULT_LOW_SHELF_HZ,
            eq_high_shelf_db: 0.0,
            eq_high_shelf_hz: crate::player::DEFAULT_HIGH_SHELF_HZ,
            eq_preamp_trim_db: 0.0,
            stereo_balance: 0.0,
            saved_eq_presets: Vec::new(),
            bass_boost: false,
            spatial_audio: false,
            sound_style: SoundStyle::Original,
            sound_speed: 1.0,
            sound_reverb: 0.0,
            sound_filter: 1.0,
            sound_lofi: false,
            sound_8d: false,
            lyric_style: LyricStyle::Stacked,
            accent_theme: AccentTheme::Pearl,
            quiz_best_score: 0,
            quiz_total_points: 0,
            relay_url: DEFAULT_RELAY_URL.to_owned(),
            listen_name: String::new(),
            block_ai_music: true,
            notes_seen: String::new(),
            browser: String::new(),
            beta_updates: false,
            beta_stay: false,
            ui_scale: None,
            backdrop: Backdrop::default(),
            backdrop_dim: BACKDROP_DIM_DEFAULT,
            backdrop_blur: true,
            backdrop_animate: true,
            home_region: "US".to_owned(),
            active_wallpaper_id: None,
            active_wallpaper_label: None,
        }
    }
}

impl Saved {
    fn leave_account(&mut self) {
        self.account = None;
        if let Some(liked) = self.signed_out_liked.take() {
            self.liked = liked;
        }
    }
}

fn submitted(route: Route) -> Route {
    let Route::Search(text) = &route else { return route };
    match links::parse(text) {
        Some(Link::Song(id)) => Route::Search(links::song_url(&id)),
        Some(Link::Page(id)) => Route::Browse(id),
        None => route,
    }
}

fn find(yt: &Client, query: &str) -> Result<Page, String> {
    match links::parse(query) {
        Some(Link::Song(id)) => yt.song(&id),
        _ => yt.search(query),
    }
}

fn share_link(item: &Item) -> String {
    if item.is_song() {
        return links::song_url(&item.video_id);
    }
    if !item.browse_id.is_empty() {
        return format!("https://music.youtube.com/browse/{}", item.browse_id);
    }
    if !item.artist_id.is_empty() {
        return format!("https://music.youtube.com/channel/{}", item.artist_id);
    }
    if !item.album_id.is_empty() {
        return format!("https://music.youtube.com/browse/{}", item.album_id);
    }
    String::new()
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum SearchFilter {
    #[default]
    All,
    Songs,
    Videos,
    Other,
}

#[derive(Clone)]
pub enum Action {
    Go(Route),
    SubmitSearch(String),
    RemoveSearchHistory(String),
    ClearSearchHistory,
    SearchFilter(SearchFilter),
    Back,
    Forward,
    Reload,
    ShowAll(usize),
    Play(Vec<Item>, usize),
    Jump(usize),
    PlayNext(Item),
    Enqueue(Item),
    Remove(usize),
    Toggle,
    Next,
    Previous,
    Seek(u64),
    Volume(f32),
    Like(Item),
    Share(Item),
    Pin(Item),
    ToggleSidebarPin(Item),
    SidebarMode(SidebarMode),
    SidebarCompact(bool),
    SidebarCollapsed(bool),
    SidebarWidth(f32),
    SidebarShowLiked(bool),
    SidebarShowRecent(bool),
    SidebarShowFilters(bool),
    SidebarKindFilter(Option<ItemKind>),
    SidebarToggleSearch,
    SidebarReorder(SidebarSlot, DropTarget),
    SidebarMoveStep(SidebarSlot, isize),
    SidebarReset,
    ToggleFolder(String),
    OpenFolderEditor(Option<String>),
    CloseFolderEditor,
    SaveFolder {
        id: Option<String>,
        name: String,
        color: u8,
    },
    SetFolderColor(String, u8),
    DeleteFolder(String),
    AddToFolder(String, Item),
    RemoveFromFolder(String, String),
    OpenTagEditor(Item),
    CloseTagEditor,
    AddTag(String, String),
    RemoveTag(String, String),
    LibraryTab(LibraryTab),
    LibraryView(LibraryView),
    LibrarySort(LibrarySort),
    LibraryTag(Option<String>),
    LibraryFolder(Option<String>),
    ToggleQueue,
    QueueWidth(f32),
    ToggleShuffle,
    CycleRepeat,
    OpenSignIn,
    CloseSignIn,
    BrowserSignIn,
    CookieSignIn,
    PickBrowser(usize),
    ClosePicker,
    SignOut,
    SwitchAccount(Account),
    Undo,
    CheckUpdate,
    GetUpdate,
    BetaUpdates(bool),
    StayOnBeta,
    LeaveBeta,
    OpenRelease,
    CloseNotes,
    #[cfg_attr(not(any(windows, unix)), allow(dead_code))]
    Pause(bool),
    Move(usize, usize),
    Expand(bool),
    ShowLyrics(bool),
    RomanizeLyrics(bool),
    TranslateLyrics(bool),
    TranslationLanguage(String),
    TranslationKeyTyped(String),
    TranslationKeyKept,
    ClearHistory,
    RestoreHistory(Vec<Item>),
    ShowOnDiscord(bool),
    DiscordHeadline(Headline),
    DiscordName(String),
    VolumeBy(f32),
    GlobalHotkeys(bool),
    HideOnClose(bool),
    UiScale(f32),
    ScaleStep(i8),
    Record(Option<Command>),
    ResetHotkeys,
    ToggleOverlay,
    OverlayEnabled(bool),
    OverlayOpacity(f32),
    OverlayMoved([f32; 2]),
    OverlayResetPosition,
    OverlaySnapped,
    OverlayControls(bool),
    OverlayNextUp(bool),
    EvenVolume(bool),
    EqPreset(EqPreset),
    SetCustomEqBand(usize, f32),
    SetLowShelf(f32, f32),
    SetHighShelf(f32, f32),
    SetPreampTrim(f32),
    SetStereoBalance(f32),
    SaveEqPreset(String),
    ApplyEqPreset(usize),
    DeleteEqPreset(usize),
    ResetCustomEq,
    BassBoost(bool),
    SpatialAudio(bool),
    SetSoundStyle(SoundStyle),
    ToggleSoundBypass,
    SetSoundSpeed(f32),
    SetSoundReverb(f32),
    SetSoundFilter(f32),
    SetSoundLoFi(bool),
    SetSound8D(bool),
    SetCrossfadeSecs(u8),
    SetLyricStyle(LyricStyle),
    ToggleFullscreenLyrics(bool),
    ToggleSleepClock(bool),
    DismissUpdateBanner,
    SetAccentTheme(AccentTheme),
    SetSettingsCategory(SettingsCategory),
    ExportBackup,
    ImportBackup,
    ExportPlaylistM3u8,
    ExportPlaylistCsv,
    ImportM3u,
    StartQuiz,
    AnswerQuiz(usize),
    NextQuizRound,
    ReplayQuizSnippet,
    ListenCreate,
    ListenJoin,
    ListenLeave,
    ListenSyncNow,
    ListenSendChat,
    ListenReact(String),
    ListenVoteSkip,
    ListenRequestCurrent,
    ListenHostPlayPause,
    ListenHostSetCurrent,
    ListenHostNext,
    BlockAiMusic(bool),
    Sleep(SleepChoice),
    SetBackdrop(Backdrop),
    BackdropDim(f32),
    BackdropBlur(bool),
    BackdropAnimate(bool),
    HomeRegion(String),
    PickBackdropImage,
    OpenWallpaperSearch,
    CloseWallpaperSearch,
    SearchWallpapers {
        query: String,
        categories: &'static str,
        genre: &'static str,
        page: u32,
    },
    ApplyWallpaper(WallpaperHit),
}

enum Event {
    BackdropPicked(String),
    BackdropLoaded(String, bool, Option<Vec<(egui::ColorImage, u32)>>),
    WallpapersFound(u64, Result<(Vec<WallpaperHit>, u32), String>),
    WallpaperThumb(u64, String, egui::ColorImage),
    WallpaperApplied(u64, String, String, String, bool, Result<egui::ColorImage, String>),
    Page(Route, Ticket, Result<Box<Page>, String>),
    Suggestions(String, Vec<String>),
    Part(Ticket, usize, Vec<Section>),
    CachedHome(Ticket, Vec<Section>),
    FullSection(Route, Ticket, usize, Target, Vec<Item>),
    KeptFailed(String),
    SignedIn(Result<(Account, String), String>),
    AccountRestored(String, Result<Account, String>),
    Library(Ticket, LibraryParts),
    Accounts(Ticket, Vec<Account>),
    Liked(Ticket, Vec<Item>),
    LikeRejected(u64, Item, String),
    Cover(String, Option<String>),
    #[allow(dead_code)]
    Release(String),
    UpdateChecked(Option<String>),
    Updated(Result<PathBuf, String>),
    Lyrics(String, Result<Option<Lyrics>, String>),
    Translation(String, String, Result<Vec<Option<String>>, Failure>),
    Discord(bool),
    Pressed(Action),
    ListenCreated(Result<(String, String, String, RoomState, String, Option<String>), String>),
    ListenJoined(Result<(String, String, RoomState), String>),
    ListenSynced(Result<RoomState, String>),
    PlaylistSyncBatch { title: String, source: &'static str, items: Vec<Item>, replace: bool },
    PlaylistSyncProgress { title: String, source: &'static str, done: usize, total: usize, matched: usize },
    PlaylistSynced(Result<(String, &'static str, usize, Option<String>), String>),
}

#[cfg(feature = "capture")]
#[path = "capture.rs"]
mod capture;

pub struct App {
    #[cfg(feature = "capture")]
    capture: Option<capture::Capture>,
    #[cfg(feature = "capture")]
    first_update_seen: bool,
    #[cfg(feature = "capture")]
    first_update_ended: bool,
    #[cfg(feature = "capture")]
    home_phase_seen: bool,
    ctx: egui::Context,
    yt: Arc<Client>,
    events: Receiver<Event>,
    sender: Sender<Event>,
    autoplay: Option<String>,
    home_parts: Vec<(usize, Vec<Section>)>,
    home_cached: Option<Vec<Section>>,
    public_home_epoch: Option<u64>,
    disk: Option<Arc<Store>>,
    ledger: Ledger<Route>,
    searches: SearchGate<Route>,
    pub stale_results: Option<Route>,
    saver: auth::Saver,
    geometry: Option<String>,
    cancel_sign_in: Arc<AtomicBool>,
    restoring_account: bool,
    cover_queue: Vec<String>,
    cover_tried: HashSet<String>,
    pub fetching_all: HashSet<(Route, usize)>,
    cover_lookups: usize,
    media: Option<Media>,
    discord: Option<Discord>,
    hotkeys: Option<Hotkeys>,
    tray: Option<Tray>,
    window: isize,
    fitted: Option<egui::Vec2>,
    native_pixels: Option<f32>,
    zoom_pending: Option<(f32, Instant)>,
    zoom_immediate: bool,
    sized_for_zoom: f32,
    monitor_fit: Option<f32>,
    replaced: Option<Replaced>,
    growing: Option<(Route, usize, usize)>,
    playback: Arc<Mutex<Playback>>,
    synced: u64,
    pub sleep: Sleep,
    pub sign_in: Option<SignIn>,
    pub folder_editor: Option<FolderEditor>,
    pub tag_editor: Option<TagEditor>,
    pub sidebar_filter: String,
    pub sidebar_search_open: bool,
    pub sidebar_search_focus: bool,
    pub sidebar_kind: Option<ItemKind>,
    pub library_tab: LibraryTab,
    pub library_filter: String,
    pub library_tag: Option<String>,
    pub library_folder: Option<String>,
    catalog: Arc<Catalog>,
    library_loaded: Vec<LibrarySource>,
    pub library: Vec<Item>,
    pub accounts: Vec<Account>,
    pub player: Status,
    pub art: Art,
    pub history: Vec<Route>,
    pub at: usize,
    pub pages: HashMap<Route, Load>,
    pub query: String,
    pub typed: Option<Instant>,
    pub focus_search: bool,
    pub search_history_open: bool,
    pub search_suggestions: Vec<String>,
    pub search_cursor: Option<usize>,
    pub search_filter: SearchFilter,
    pub suggest_query: String,
    pub expanded: bool,
    pub lyrics: Option<(String, Words)>,
    pub translation: Option<(String, String, Translation)>,
    pub translation_key: String,
    pub translation_draft: String,
    translations: HashMap<(String, String), Vec<Option<String>>>,
    pub title_bar: ui::TitleBar,
    pub custom_backdrop: Option<(String, bool, egui::TextureHandle)>,
    pub custom_backdrop_blurred: Option<(String, egui::TextureHandle)>,
    pub custom_backdrop_gif: Option<(String, Vec<(egui::TextureHandle, u32)>)>,
    pub custom_backdrop_tint: Option<egui::Color32>,
    pub wallpapers: WallpaperBrowser,
    pub saved: Saved,
    pub notice: Option<Notice>,
    pub update: Option<String>,
    pub updating: bool,
    pub update_checking: bool,
    pub update_status: String,
    pub updates_unread: bool,
    pub update_banner_dismissed: bool,
    pub installed_notes: Vec<String>,
    pub beta_supported: bool,
    pub discord_linked: Option<bool>,
    pub hotkey_taken: Vec<Command>,
    pub recording: Option<Command>,
    pub overlay_open: bool,
    pub overlay_origin: Option<[f32; 2]>,
    pub overlay_snapping: bool,
    pub queue_forced: bool,
    pub sound_bypass: bool,
    pub eq_preset_name: String,
    pub sleep_clock_open: bool,
    pub lyrics_fullscreen: bool,
    pub settings_category: SettingsCategory,
    pub settings_query: String,
    pub backup_path: String,
    pub backup_status: String,
    pub import_path: String,
    pub import_status: String,
    pub quiz: QuizState,
    pub listen: ListenSession,
    last_listen_poll: Instant,
    #[cfg(all(unix, not(target_os = "macos")))]
    pub layer_overlay: std::cell::OnceCell<Option<crate::overlay_wayland::Handle>>,
    pub notes: Vec<String>,
    restart: Option<PathBuf>,
    #[cfg(all(unix, not(target_os = "macos")))]
    parking: bool,
    #[cfg(all(unix, not(target_os = "macos")))]
    fresh_window: bool,
}

impl App {
    pub fn new(cc: &eframe::CreationContext<'_>, query: Option<String>, autoplay: bool, updated: bool) -> Self {
        #[cfg(feature = "capture")]
        crate::phase("creation callback");
        ui::install(&cc.egui_ctx);
        #[cfg(target_os = "macos")]
        cc.egui_ctx.send_viewport_cmd(egui::ViewportCommand::Transparent(false));
        #[cfg(feature = "capture")]
        crate::phase("ui::install done");
        cc.egui_ctx.options_mut(|options| options.zoom_with_keyboard = false);
        wake::point_at_window(cc.egui_ctx.clone());
        let mut saved = starting_state(cc);
        #[cfg(feature = "capture")]
        crate::phase("starting_state done");
        let translation_key = auth::load_translation_key().unwrap_or_default();
        let returning_user = saved.account.is_some() || !saved.pinned.is_empty() || !saved.recent.is_empty() || !saved.liked.is_empty();
        saved.sidebar.migrate(&saved.pinned, returning_user);
        saved.sidebar.width = usable_sidebar_width(saved.sidebar.width);
        saved.queue_width = usable_queue_width(saved.queue_width);
        saved.ui_scale = saved.ui_scale.and_then(crate::scale::sanitized);
        saved.backdrop_dim = usable_backdrop_dim(saved.backdrop_dim);
        let yt = Arc::new(Client::new(saved.visitor.clone()));
        yt.set_region(&saved.home_region);
        yt.set_session(auth::load());
        #[cfg(feature = "capture")]
        crate::phase("auth::load done");
        let signed_in = yt.signed_in();
        if !signed_in {
            saved.leave_account();
        }
        let cached = if signed_in { saved.sidebar.cached_items(&[]) } else { Vec::new() };
        let catalog = Arc::new(Catalog::with_cache(&saved.pinned, &[], &cached));
        yt.act_as(saved.account.as_ref().map_or("", |account| &account.page));
        saved.current = saved.current.filter(|current| *current < saved.queue.len());
        let fresh_version = saved.notes_seen != VERSION && (updated || !saved.notes_seen.is_empty());
        saved.notes_seen = VERSION.to_owned();
        let ctx = cc.egui_ctx.clone();
        let (signals, signaled) = mpsc::channel();
        let mut player = Player::new(yt.clone(), {
            let signals = signals.clone();
            move || {
                let _ = signals.send(Signal::Changed);
            }
        });
        player.set_volume(saved.volume);
        player.use_system_output();
        let status = player.status();
        let playback = Playback::new(player, yt.clone(), signals.clone(), &saved);
        let playback = playback::run(playback, signaled);
        #[cfg(all(unix, not(target_os = "macos")))]
        tray::save_before_forced_exit({
            let playback = playback.clone();
            move || crate::parked::write_playback_of(&playback)
        });
        let (sender, events) = mpsc::channel();
        let media = Media::new(cc, move |action| {
            let _ = signals.send(Signal::Pressed(Box::new(action)));
        });
        #[cfg(feature = "capture")]
        crate::phase("media done");
        let discord = saved.discord.then(|| link_discord(&sender));
        let disk = Store::open();
        let relay_url = saved.relay_url.clone();
        let listen_name = if saved.listen_name.is_empty() {
            saved.account.as_ref().map_or_else(|| "Listener".to_owned(), |a| a.name.clone())
        } else {
            saved.listen_name.clone()
        };
        let mut app = Self {
            #[cfg(feature = "capture")]
            capture: capture::Capture::from_environment(),
            #[cfg(feature = "capture")]
            first_update_seen: false,
            #[cfg(feature = "capture")]
            first_update_ended: false,
            #[cfg(feature = "capture")]
            home_phase_seen: false,
            art: Art::new(wake::wake, yt.agent.clone(), disk.clone()),
            ctx,
            yt,
            events,
            sender,
            autoplay: query.clone().filter(|_| autoplay),
            home_parts: Vec::new(),
            home_cached: None,
            public_home_epoch: None,
            disk,
            ledger: Ledger::new(),
            searches: SearchGate::new(),
            stale_results: None,
            saver: auth::Saver::new(),
            geometry: cc.storage.and_then(|storage| storage.get_string(WINDOW_KEY)),
            cancel_sign_in: Arc::default(),
            restoring_account: false,
            cover_queue: Vec::new(),
            cover_tried: HashSet::new(),
            fetching_all: HashSet::new(),
            cover_lookups: 0,
            media,
            discord,
            hotkeys: None,
            tray: None,
            window: tray::window_of(cc),
            fitted: None,
            native_pixels: None,
            zoom_pending: None,
            zoom_immediate: true,
            sized_for_zoom: 1.0,
            monitor_fit: None,
            replaced: None,
            growing: None,
            playback,
            synced: 0,
            sleep: Sleep::Off,
            sign_in: None,
            folder_editor: None,
            tag_editor: None,
            sidebar_filter: String::new(),
            sidebar_search_open: false,
            sidebar_search_focus: false,
            sidebar_kind: None,
            library_tab: LibraryTab::All,
            library_filter: String::new(),
            library_tag: None,
            library_folder: None,
            catalog,
            library_loaded: Vec::new(),
            library: Vec::new(),
            accounts: Vec::new(),
            player: status,
            history: vec![Route::Home],
            at: 0,
            pages: HashMap::new(),
            query: String::new(),
            typed: None,
            focus_search: false,
            search_history_open: false,
            search_suggestions: Vec::new(),
            search_cursor: None,
            search_filter: SearchFilter::All,
            suggest_query: String::new(),
            expanded: false,
            lyrics: None,
            translation: None,
            translation_draft: translation_key.clone(),
            translation_key,
            translations: HashMap::new(),
            title_bar: ui::TitleBar::new(cc),
            custom_backdrop: None,
            custom_backdrop_blurred: None,
            custom_backdrop_gif: None,
            custom_backdrop_tint: None,
            wallpapers: WallpaperBrowser {
                active_genre: "All",
                active_categories: "111",
                page: 1,
                ..WallpaperBrowser::default()
            },
            saved,
            notice: None,
            update: None,
            updating: false,
            update_checking: false,
            update_status: format!("On v{VERSION}. Check GitHub Releases for newer builds."),
            updates_unread: fresh_version,
            update_banner_dismissed: false,
            installed_notes: release_notes(RELEASE_NOTES),
            beta_supported: false,
            discord_linked: None,
            hotkey_taken: Vec::new(),
            recording: None,
            overlay_open: false,
            overlay_origin: None,
            overlay_snapping: false,
            queue_forced: false,
            sound_bypass: false,
            eq_preset_name: String::new(),
            sleep_clock_open: false,
            lyrics_fullscreen: false,
            settings_category: SettingsCategory::All,
            settings_query: String::new(),
            backup_path: features::default_backup_path().to_string_lossy().into_owned(),
            backup_status: "Export or restore liked songs, history, and sound settings as JSON.".to_owned(),
            import_path: String::new(),
            import_status: "Paste a path to an .m3u / .m3u8 playlist file to import.".to_owned(),
            quiz: QuizState::default(),
            listen: ListenSession::new(relay_url, listen_name),
            last_listen_poll: Instant::now(),
            #[cfg(all(unix, not(target_os = "macos")))]
            layer_overlay: std::cell::OnceCell::new(),
            notes: if fresh_version { release_notes(RELEASE_NOTES) } else { Vec::new() },
            restart: None,
            #[cfg(all(unix, not(target_os = "macos")))]
            parking: false,
            #[cfg(all(unix, not(target_os = "macos")))]
            fresh_window: false,
        };
        match query {
            Some(query) => {
                app.query = query.clone();
                app.go(Route::Search(query));
            }
            None => app.ensure(&Route::Home),
        }
        #[cfg(feature = "capture")]
        crate::phase("app built");
        app.restart_hotkeys();
        #[cfg(feature = "capture")]
        crate::phase("hotkeys done");
        app.restart_tray();
        #[cfg(feature = "capture")]
        crate::phase("tray done");
        app.load_library();
        auth::secure_session_storage();
        auth::remove_leftover_sign_in_profiles();
        app.restore_account();
        if let Backdrop::Image(path) = app.saved.backdrop.clone() {
            app.load_backdrop_image(path, app.saved.backdrop_blur);
        }
        #[cfg(feature = "capture")]
        crate::phase("App::new end");
        app
    }

    pub fn beta_choice(&self) -> bool {
        self.beta_supported && update::is_beta(VERSION) && !self.saved.beta_updates && !self.saved.beta_stay
    }

    fn check_for_update(&mut self, _refresh_clients: bool) {
        if self.update_checking || self.updating {
            return;
        }
        self.update_checking = true;
        self.update_status = "Checking GitHub Releases...".to_owned();
        let beta = self.saved.beta_updates;
        self.background(move |yt| Some(Event::UpdateChecked(update::latest(&yt.agent, beta, VERSION))));
    }

    fn collect_saved(&mut self) {
        self.saved.visitor = self.yt.visitor();
        let playback = self.playback.clone();
        let mut playback = playback.lock().unwrap();
        self.sync(&mut playback);
        self.saved.position_ms = playback.position_ms();
    }

    fn publish_presence(&mut self) {
        let hidden = self.quiz_hiding_track();
        let item = if hidden {
            None
        } else {
            self.saved.current.and_then(|current| self.saved.queue.get(current))
        };
        let playing = item.is_some() && !self.player.paused();
        let (position_ms, duration_ms) = (self.player.position_ms(), self.player.duration_ms());
        if let Some(media) = &mut self.media {
            #[cfg(all(unix, not(target_os = "macos")))]
            media.set_volume(self.saved.volume);
            media.show(item, playing, position_ms, duration_ms);
        }
        if let Some(discord) = self.discord.as_mut().filter(|_| !self.player.loading()) {
            let track = item.filter(|_| playing).map(|item| (item, self.saved.covers.of(item)));
            let (headline, name) = (self.saved.discord_headline, &self.saved.discord_name);
            discord.show(track, headline, name, position_ms, duration_ms);
        }
    }

    pub fn quiz_hiding_track(&self) -> bool {
        self.quiz.active && self.quiz.current.as_ref().is_some_and(|r| r.selected.is_none())
    }

    fn notify(&mut self, text: impl Into<String>) {
        self.offer(text, None, NOTICE_TIME);
    }

    fn offer(&mut self, text: impl Into<String>, action: Option<(&'static str, Action)>, lasts: Duration) {
        self.replaced = None;
        self.notice = Some(Notice {
            text: text.into(),
            action,
            until: Instant::now() + lasts,
        });
    }

    fn background(&self, work: impl FnOnce(&Client) -> Option<Event> + Send + 'static) {
        let (yt, sender) = (self.yt.clone(), self.sender.clone());
        std::thread::spawn(move || {
            if let Some(event) = work(&yt) {
                let _ = sender.send(event);
                wake::wake();
            }
        });
    }

    fn look_up_lyrics(&mut self) {
        let Some(song) = self.now_playing().cloned() else {
            self.lyrics = None;
            return;
        };
        let stale = self.lyrics.as_ref().is_some_and(|(known, _)| *known != song.video_id);
        if stale {
            self.lyrics = None;
        }
        let visible = self.saved.lyrics_open && (self.expanded || self.queue_shown());
        if !visible {
            return;
        }
        if self.lyrics.as_ref().is_some_and(|(known, _)| *known == song.video_id) {
            return;
        }
        if self.player.loading() {
            return;
        }
        let (song, seconds) = (song.clone(), self.player.duration_ms() / 1000);
        self.lyrics = Some((song.video_id.clone(), Words::Loading));
        self.background(move |yt| {
            let found = yt.lyrics(&song, seconds);
            Some(Event::Lyrics(song.video_id, found))
        });
    }

    fn look_up_translation(&mut self) {
        let visible = self.saved.lyrics_open && (self.expanded || self.queue_shown());
        let wanted = self.saved.lyrics_translated && visible && !self.translation_key.is_empty();
        if !wanted {
            return;
        }
        let (video_id, lines) = match &self.lyrics {
            Some((video_id, Words::Ready(lyrics))) => (
                video_id.clone(),
                lyrics.lines.iter().map(|(_, line)| line.clone()).collect::<Vec<_>>(),
            ),
            _ => return,
        };
        let target = self.saved.translation_language.clone();
        if self
            .translation
            .as_ref()
            .is_some_and(|(known, language, _)| *known == video_id && *language == target)
        {
            return;
        }
        if let Some(done) = self.translations.get(&(video_id.clone(), target.clone())) {
            self.translation = Some((video_id, target, Translation::Ready(done.clone())));
            return;
        }
        let key = self.translation_key.clone();
        self.translation = Some((video_id.clone(), target.clone(), Translation::Loading));
        self.background(move |yt| {
            let found = match translate::read_cache(&video_id, &target, lines.len()) {
                Some(stored) => Ok(stored),
                None => {
                    let texts: Vec<&str> = lines.iter().map(String::as_str).collect();
                    let fresh = translate::translate(&yt.agent, &key, &texts, &target);
                    if let Ok(done) = &fresh {
                        translate::write_cache(&video_id, &target, done);
                    }
                    fresh
                }
            };
            Some(Event::Translation(video_id, target, found))
        });
    }

    fn look_up_covers(&mut self) {
        for video_id in self.saved.covers.wanted.take() {
            if self.cover_tried.insert(video_id.clone()) {
                self.cover_queue.push(video_id);
            }
        }
        if self.cover_queue.len() > QUEUED_COVERS {
            let skipped = self.cover_queue.remove(0);
            self.cover_tried.remove(&skipped);
        }
        while self.cover_lookups < COVER_LOOKUPS {
            let Some(video_id) = self.cover_queue.pop() else { break };
            self.cover_lookups += 1;
            self.background(move |yt| {
                let cover = yt.cover(&video_id).ok();
                Some(Event::Cover(video_id, cover))
            });
        }
    }

    fn load_library(&mut self) {
        if self.yt.signed_in() {
            let batch = self.ledger.begin(Route::Library);
            self.background(move |yt| yt.library().ok().map(|parts| Event::Library(batch, parts)));
            self.background(move |yt| yt.liked().ok().map(|items| Event::Liked(batch, items)));
            self.background(move |yt| yt.accounts().ok().map(|accounts| Event::Accounts(batch, accounts)));
        }
    }

    fn restore_account(&mut self) {
        let Some(session) = self
            .yt
            .session()
            .filter(|_| self.saved.account.is_none() && !self.restoring_account)
        else {
            return;
        };
        self.restoring_account = true;
        self.background(move |yt| Some(Event::AccountRestored(session, yt.current_account())));
    }

    fn refresh(&mut self) {
        self.ledger.start_over();
        self.searches.drop_waiting();
        self.fetching_all.clear();
        self.stale_results = None;
        self.pages.clear();
        self.library.clear();
        self.library_loaded.clear();
        self.rebuild_catalog();
        self.ensure(&self.route().clone());
        self.load_library();
        self.restore_account();
    }

    fn start_sign_in(&mut self, status: &str, cookie: impl FnOnce() -> Result<String, String> + Send + 'static) {
        if let Some(sign_in) = &mut self.sign_in {
            sign_in.busy = true;
            sign_in.status = status.to_owned();
        }
        self.background(move |yt| {
            let signed = cookie().and_then(|cookie| Ok((yt.sign_in(cookie.clone())?, yt.session().unwrap_or(cookie))));
            Some(Event::SignedIn(signed))
        });
    }

    fn launch_browser_sign_in(&mut self) {
        self.cancel_sign_in.store(true, Relaxed);
        self.cancel_sign_in = Arc::default();
        let cancel = self.cancel_sign_in.clone();
        let browser = self
            .sign_in
            .as_ref()
            .and_then(|sign_in| sign_in.browsers.get(sign_in.chosen).cloned());
        self.start_sign_in("Finish signing in in the browser window. It closes by itself.", move || {
            auth::browser_sign_in(&cancel, &browser.ok_or(auth::NO_BROWSER)?)
        });
    }

    fn sign_out(&mut self) {
        self.saver.submit(auth::forget);
        self.leave_session();
    }

    fn leave_session(&mut self) {
        if let Some(disk) = self.disk.clone() {
            disk.invalidate();
            self.saver.submit(move || disk.wipe());
        }
        self.yt.set_session(None);
        self.yt.act_as("");
        self.accounts.clear();
        self.saved.leave_account();
        self.refresh();
    }

    fn rebuild_home(&mut self) {
        if self.yt.signed_in() {
            return;
        }
        self.pages.remove(&Route::Home);
        self.ledger.forget(&Route::Home);
        if *self.route() == Route::Home {
            self.ensure(&Route::Home);
        }
    }

    fn home_page(&self, partial: bool) -> Page {
        let sections = self
            .home_parts
            .iter()
            .flat_map(|(_, sections)| sections.iter().cloned())
            .filter_map(|mut section| {
                if self.saved.block_ai_music {
                    section.items.retain(|item| !crate::ytm::is_ai_generated(item));
                }
                (!section.items.is_empty()).then_some(section)
            })
            .collect();
        Self::home_page_of(sections, partial)
    }

    fn home_page_of(mut sections: Vec<Section>, partial: bool) -> Page {
        if let Some(at) = sections.iter().position(|section| section.title == QUICK_PICKS) {
            sections[..=at].rotate_right(1);
        }
        Page {
            header: None,
            sections,
            partial,
        }
    }

    pub fn route(&self) -> &Route {
        &self.history[self.at]
    }

    pub fn ui_scale(&self) -> Option<f32> {
        let native = self.native_pixels?;
        Some(crate::scale::compose(
            self.desktop_scale(native),
            self.saved.ui_scale,
            self.monitor_fit_or_unknown(),
        ))
    }

    pub fn relative_fit(&self) -> f32 {
        let absolute = crate::scale::largest_option_up_to(self.monitor_fit_or_unknown());
        (absolute / self.desktop_scale(self.native_pixels.unwrap_or(1.0))).clamp(crate::scale::RELATIVE_MIN, crate::scale::RELATIVE_MAX)
    }

    fn desktop_scale(&self, native: f32) -> f32 {
        if native > 1.0 { native } else { crate::scale::detected() }
    }

    fn monitor_fit_or_unknown(&self) -> f32 {
        self.monitor_fit.unwrap_or(crate::scale::UNKNOWN_FIT)
    }

    fn step_scale(&mut self, direction: i8) {
        let fit = self.relative_fit();
        let options: Vec<f32> = crate::scale::RELATIVE.into_iter().filter(|scale| *scale <= fit + 0.01).collect();
        let current = self.saved.ui_scale.unwrap_or(1.0);
        let next = if direction > 0 {
            options.into_iter().find(|scale| *scale > current + 0.01)
        } else {
            options.into_iter().rev().find(|scale| *scale < current - 0.01)
        };
        if let Some(scale) = next {
            self.saved.ui_scale = Some(scale);
            self.zoom_immediate = true;
            self.notify(format!("Interface scale {}", crate::scale::label(scale)));
        }
    }

    fn keep_window_on_screen(
        &mut self,
        ctx: &egui::Context,
        size: egui::Vec2,
        monitor: Option<egui::Vec2>,
        minimized: bool,
        resizable: bool,
    ) {
        let fit = |target: [f32; 2]| match monitor {
            Some(monitor) => egui::vec2(target[0].min(monitor.x * 0.95), target[1].min(monitor.y * 0.9)),
            None => egui::vec2(target[0], target[1]),
        };
        let (wanted, floor) = (fit(WINDOW_SIZE), fit(WINDOW_MIN));
        let overflows = monitor.is_some_and(|monitor| size.x > monitor.x + 1.0 || size.y > monitor.y + 1.0);
        if !overflows {
            self.fitted = None;
        }
        if !minimized && resizable && overflows {
            if self.fitted != Some(wanted) {
                self.fitted = Some(wanted);
                ctx.send_viewport_cmd(egui::ViewportCommand::MinInnerSize(floor));
                ctx.send_viewport_cmd(egui::ViewportCommand::InnerSize(wanted));
            }
        } else if !minimized && (size.x < floor.x - 1.0 || size.y < floor.y - 1.0) {
            ctx.send_viewport_cmd(egui::ViewportCommand::InnerSize(wanted));
        }
    }

    pub fn queue_shown(&self) -> bool {
        self.saved.queue_open && (self.queue_forced || self.now_playing().is_some())
    }

    pub fn now_playing(&self) -> Option<&Item> {
        self.saved.queue.get(self.saved.current?)
    }

    #[cfg(all(unix, not(target_os = "macos")))]
    pub fn http_agent(&self) -> ureq::Agent {
        self.yt.agent.clone()
    }

    #[cfg(all(unix, not(target_os = "macos")))]
    pub fn art_store(&self) -> Option<Arc<Store>> {
        self.disk.clone()
    }

    pub fn playing(&self) -> bool {
        self.saved.current.is_some() && !self.player.paused()
    }

    pub fn catalog(&self) -> Arc<Catalog> {
        Arc::clone(&self.catalog)
    }

    fn rebuild_catalog(&mut self) {
        let cached = if self.yt.signed_in() {
            self.saved.sidebar.cached_items(&self.library_loaded)
        } else {
            Vec::new()
        };
        self.catalog = Arc::new(Catalog::with_cache(&self.saved.pinned, &self.library, &cached));
    }

    fn ensure(&mut self, route: &Route) {
        if self.pages.contains_key(route) || matches!(route, Route::Library | Route::Liked | Route::Recent | Route::Settings) {
            return;
        }
        if self.pages.len() >= CACHED_PAGES {
            let kept = &self.history[self.history.len().saturating_sub(PAGES_KEPT_ON_TRIM)..];
            let evicted: Vec<Route> = self.pages.keys().filter(|cached| !kept.contains(cached)).cloned().collect();
            for gone in &evicted {
                self.pages.remove(gone);
                self.ledger.forget(gone);
                self.searches.withdraw(gone);
            }
        }
        self.pages.insert(route.clone(), Load::Loading);
        if *route == Route::Home {
            self.home_parts.clear();
            self.home_cached = None;
        }
        self.ledger.begin(route.clone());
        if *route == Route::Home {
            self.read_cached_home();
        }
        if matches!(route, Route::Search(_)) {
            let (start, displaced) = self.searches.admit(route.clone());
            if let Some(displaced) = displaced {
                self.pages.remove(&displaced);
                self.ledger.forget(&displaced);
            }
            if !start {
                return;
            }
        }
        self.start_load(route);
    }

    fn read_cached_home(&self) {
        let (Some(disk), Some(ticket)) = (self.disk.clone(), self.ledger.current(&Route::Home)) else {
            return;
        };
        if self.yt.signed_in() {
            return;
        }
        let sender = self.sender.clone();
        std::thread::spawn(move || {
            if let Some(sections) = disk.read_home() {
                let _ = sender.send(Event::CachedHome(ticket, sections));
                wake::wake();
            }
        });
    }

    fn write_public_home(&mut self) {
        let (Some(disk), Some(epoch)) = (self.disk.clone(), self.public_home_epoch.take()) else {
            return;
        };
        if self.yt.signed_in() {
            return;
        }
        let sections = public_sections(&self.home_parts);
        self.saver.submit(move || disk.write_home(epoch, sections));
    }

    fn start_load(&mut self, route: &Route) {
        let Some(ticket) = self.ledger.current(route) else { return };
        if *route == Route::Home {
            self.public_home_epoch = self.disk.as_ref().filter(|_| !self.yt.signed_in()).map(|disk| disk.epoch());
        }
        let mut seeds: Vec<Item> = Vec::new();
        let wanted = if self.yt.signed_in() { 0 } else { HOME_SEEDS };
        for item in self.saved.recent.iter().chain(&self.saved.liked) {
            if seeds.len() < wanted && !seeds.iter().any(|seed| seed.subtitle == item.subtitle) {
                seeds.push(item.clone());
            }
        }
        let (yt, sender, route) = (self.yt.clone(), self.sender.clone(), route.clone());
        std::thread::spawn(move || {
            let emit = |order: usize, sections: Vec<Section>| {
                let _ = sender.send(Event::Part(ticket, order, sections));
                wake::wake();
            };
            let result = match &route {
                Route::Home => yt.home(&seeds, &emit).map(|()| Page::default()),
                Route::Search(query) => std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| find(&yt, query)))
                    .unwrap_or_else(|_| Err("The search stopped unexpectedly.".to_owned())),
                Route::Browse(id) => yt.browse(id, &|page| {
                    let _ = sender.send(Event::Page(route.clone(), ticket, Ok(Box::new(page.clone()))));
                    wake::wake();
                }),
                Route::Library | Route::Liked | Route::Recent | Route::Settings | Route::Updates | Route::Together | Route::Quiz => return,
            };
            let _ = sender.send(Event::Page(route, ticket, result.map(Box::new)));
            wake::wake();
        });
    }

    fn go(&mut self, route: Route) {
        if *self.route() == route {
            return;
        }
        if matches!(route, Route::Updates) {
            self.updates_unread = false;
            self.notes.clear();
        }
        if matches!((self.route(), &route), (Route::Search(_), Route::Search(_))) {
            let leaving = self.route().clone();
            let has_results = matches!(self.pages.get(&leaving), Some(Load::Ready(_)));
            self.stale_results = requests::dimmed_results(&leaving, has_results, self.stale_results.take());
            self.history[self.at] = route;
        } else {
            self.stale_results = None;
            self.history.truncate(self.at + 1);
            self.history.push(route);
            self.at += 1;
        }
        self.ensure(&self.route().clone());
    }

    fn step(&mut self, at: usize) {
        self.at = at;
        self.stale_results = None;
        let route = self.route().clone();
        if let Route::Search(query) = &route {
            self.query = query.clone();
        }
        self.ensure(&route);
    }

    fn growing_list(&self, items: &[Item]) -> Option<(Route, usize, usize)> {
        let Some(Load::Ready(page)) = self.pages.get(self.route()) else {
            return None;
        };
        let first = items.first().map(|item| &item.video_id);
        let at = page
            .sections
            .iter()
            .position(|section| section.items.first().map(|item| &item.video_id) == first)?;
        page.partial.then(|| (self.route().clone(), at, page.sections[at].items.len()))
    }

    fn grow_queue(&mut self, route: &Route, page: &Page, playback: &mut Playback) {
        let Some((from, at, offered)) = &mut self.growing else { return };
        if from != route {
            return;
        }
        let Some(section) = page.sections.get(*at) else { return };
        let fresh = section.items.iter().skip(*offered).filter(|item| item.is_song()).cloned();
        *offered = section.items.len();
        playback.extend(fresh);
        if !page.partial {
            self.growing = None;
        }
    }

    fn play(&mut self, playback: &mut Playback, items: Vec<Item>, index: usize) {
        self.growing = None;
        if let Some(replaced) = playback.play(items, index) {
            self.offer("Queue replaced", Some(("Undo", Action::Undo)), NOTICE_TIME);
            self.replaced = Some(replaced);
        }
    }

    fn push_host_control(&mut self, action: &'static str, mut extra: serde_json::Value) {
        let Some(state) = &self.listen.state else { return };
        let Some(host_token) = &self.listen.host_token else { return };
        if let Some(obj) = extra.as_object_mut() {
            obj.insert("hostToken".to_owned(), serde_json::json!(host_token));
            obj.insert("action".to_owned(), serde_json::json!(action));
        }
        let (server, code) = (self.listen.server_url.clone(), state.code.clone());
        self.listen.last_host_push = Some(Instant::now());
        self.listen.busy = true;
        self.background(move |yt| Some(Event::ListenSynced(listen::post_action(&yt.agent, &server, &code, "control", extra))));
    }

    fn maybe_host_sync_cmd(&mut self, playback: &Playback) -> Option<(&'static str, serde_json::Value)> {
        if self.listen.last_host_push.is_some_and(|t| t.elapsed() < Duration::from_millis(1800)) {
            return None;
        }
        let item = self.now_playing()?.clone();
        let local_playing = !playback.player.wants_pause();
        let local_pos = playback.position_ms();
        let room_vid = self
            .listen
            .state
            .as_ref()
            .and_then(|s| s.now_playing.as_ref())
            .map(|t| t.video_id.clone())
            .unwrap_or_default();
        let state_playing = self.listen.state.as_ref()?.playing;
        let state_pos = self.listen.state.as_ref()?.position_ms;
        if item.video_id != self.listen.last_pushed_video && item.video_id != room_vid {
            self.listen.synced_video_id = item.video_id.clone();
            self.listen.last_pushed_video = item.video_id.clone();
            self.listen.last_pushed_playing = Some(local_playing);
            self.listen.sync_status = "Host controlling".to_owned();
            return Some((
                "set_track",
                serde_json::json!({
                    "track": {
                        "videoId": item.video_id,
                        "title": item.title,
                        "artist": item.subtitle,
                        "thumb": self.saved.covers.of(&item),
                        "durationMs": self.player.duration_ms(),
                        "requestedBy": self.listen.display_name,
                    }
                }),
            ));
        }
        if room_vid == item.video_id {
            if state_playing != local_playing {
                self.listen.last_pushed_playing = Some(local_playing);
                return Some((if local_playing { "play" } else { "pause" }, serde_json::json!({ "positionMs": local_pos })));
            }
            let drift = (local_pos as i64 - state_pos as i64).abs();
            if drift > 3000 && self.player.duration_ms() > 0 {
                return Some(("seek", serde_json::json!({ "positionMs": local_pos })));
            }
        }
        None
    }

    fn sync_room_playback(&mut self, state: &listen::RoomState, playback: &mut Playback) {
        if self.quiz_hiding_track() {
            return;
        }
        let local_vid = self.now_playing().map(|it| it.video_id.clone()).unwrap_or_default();
        if self.listen.is_host() {
            self.listen.sync_status = "Host controlling".to_owned();
            match &state.now_playing {
                Some(track) if track.video_id != self.listen.synced_video_id => {
                    self.listen.synced_video_id = track.video_id.clone();
                    self.listen.last_pushed_video = track.video_id.clone();
                    self.listen.last_pushed_playing = Some(state.playing);
                    if local_vid != track.video_id {
                        let _ = playback.play(vec![room_track_to_item(track)], 0);
                        playback.player.set_paused(!state.playing);
                    }
                }
                None if !self.listen.synced_video_id.is_empty() => {
                    self.listen.synced_video_id.clear();
                    self.listen.last_pushed_video.clear();
                    playback.player.set_paused(true);
                }
                _ => {}
            }
            return;
        }
        match &state.now_playing {
            None => {
                if !self.listen.synced_video_id.is_empty() {
                    self.listen.synced_video_id.clear();
                    self.listen.pending_seek_ms = None;
                    playback.player.set_paused(true);
                }
                self.listen.sync_status = "Waiting for host".to_owned();
            }
            Some(track) => {
                if local_vid != track.video_id || self.listen.synced_video_id != track.video_id {
                    self.listen.synced_video_id = track.video_id.clone();
                    self.listen.pending_seek_ms = (state.position_ms > 3500).then_some(state.position_ms);
                    let _ = playback.play(vec![room_track_to_item(track)], 0);
                    playback.player.set_paused(!state.playing);
                    self.listen.sync_status = if state.playing {
                        "Syncing track...".to_owned()
                    } else {
                        "Paused by host".to_owned()
                    };
                    return;
                }
                let want_paused = !state.playing;
                if playback.player.wants_pause() != want_paused {
                    playback.player.set_paused(want_paused);
                }
                if !state.playing {
                    self.listen.sync_status = "Paused by host".to_owned();
                    return;
                }
                let dur = self.player.duration_ms();
                if dur == 0 {
                    self.listen.sync_status = "Buffering track...".to_owned();
                    return;
                }
                if let Some(seek_to) = self.listen.pending_seek_ms.take() {
                    playback.player.seek(seek_to.min(dur.saturating_sub(1000)));
                    self.listen.last_seek_sync = Some(Instant::now());
                    self.listen.sync_status = "Synced · ±0.0s".to_owned();
                    return;
                }
                let local_pos = playback.position_ms();
                let diff = local_pos as i64 - state.position_ms as i64;
                let can_seek = self.listen.last_seek_sync.is_none_or(|t| t.elapsed() >= Duration::from_millis(2500));
                if diff.abs() > 3500 && can_seek {
                    playback.player.seek(state.position_ms.min(dur.saturating_sub(1000)));
                    self.listen.last_seek_sync = Some(Instant::now());
                    self.listen.sync_status = "Resyncing...".to_owned();
                } else {
                    self.listen.sync_status = format!("Synced · ±{:.1}s", diff.abs() as f32 / 1000.0);
                }
            }
        }
    }

    fn sync(&mut self, playback: &mut Playback) {
        self.saved.volume = playback.player.volume();
        self.sleep = playback.sleep();
        for item in playback.take_started() {
            self.saved.recent.retain(|recent| recent.video_id != item.video_id);
            self.saved.recent.insert(0, item);
        }
        self.saved.recent.truncate(RECENT_LIMIT);
        if let Some(message) = playback.take_problem() {
            self.notify(message);
        }
        if playback.version() != self.synced {
            self.synced = playback.version();
            self.saved.queue = playback.queue().to_vec();
            self.saved.unshuffled = playback.unshuffled().to_vec();
            self.saved.current = playback.current();
            self.saved.repeat = playback.repeat();
            self.saved.shuffle = playback.shuffle();
        }
    }

    fn drain(&mut self, playback: &mut Playback) -> Option<Duration> {
        while let Ok(event) = self.events.try_recv() {
            match event {
                Event::Part(ticket, order, sections) if self.ledger.is_current(&Route::Home, ticket) => {
                    self.home_parts.push((order, sections));
                    self.home_parts.sort_by_key(|(order, _)| *order);
                    if self.home_cached.is_none() {
                        self.pages.insert(Route::Home, Load::Ready(Box::new(self.home_page(true))));
                    }
                }
                Event::Part(..) => {}
                Event::Suggestions(asked, items) => {
                    if self.query.trim().eq_ignore_ascii_case(&asked) {
                        self.search_suggestions = items;
                        self.search_cursor = None;
                    }
                }
                Event::CachedHome(ticket, sections)
                    if self.ledger.is_current(&Route::Home, ticket)
                        && !self.yt.signed_in()
                        && self.home_parts.is_empty()
                        && matches!(self.pages.get(&Route::Home), Some(Load::Loading)) =>
                {
                    let filtered = if self.saved.block_ai_music {
                        sections
                            .iter()
                            .cloned()
                            .filter_map(|mut s| {
                                s.items.retain(|item| !crate::ytm::is_ai_generated(item));
                                (!s.items.is_empty()).then_some(s)
                            })
                            .collect()
                    } else {
                        sections.clone()
                    };
                    self.pages
                        .insert(Route::Home, Load::Ready(Box::new(Self::home_page_of(filtered, true))));
                    self.home_cached = Some(sections);
                }
                Event::CachedHome(..) => {}
                Event::FullSection(route, ticket, at, target, items) => {
                    if self.ledger.is_current(&route, ticket)
                        && let Some(Load::Ready(page)) = self.pages.get_mut(&route)
                    {
                        settle_section(page, at, &target, items);
                    }
                    self.fetching_all.remove(&(route, at));
                }
                Event::Page(route, ticket, result) => {
                    if matches!(route, Route::Search(_))
                        && let Some(next) = self.searches.finished()
                    {
                        self.start_load(&next);
                    }
                    if self.ledger.is_current(&route, ticket) {
                        self.settle_page(route, result, playback);
                    }
                }
                Event::KeptFailed(message) => self.notify(message),
                Event::Library(batch, _) if !self.ledger.is_current(&Route::Library, batch) => {}
                Event::Library(_, parts) => {
                    for (source, items) in &parts {
                        if items.is_some() && !self.library_loaded.contains(source) {
                            self.library_loaded.push(*source);
                        }
                    }
                    self.library = library::merge_library(&self.library, parts);
                    self.saved
                        .sidebar
                        .reconcile(&self.saved.pinned, &self.library, &self.library_loaded);
                    self.rebuild_catalog();
                }
                Event::Accounts(batch, accounts) if self.yt.signed_in() && self.ledger.is_current(&Route::Library, batch) => {
                    self.accounts = accounts;
                }
                Event::Accounts(..) => {}
                Event::Liked(batch, items) if self.yt.signed_in() && self.ledger.is_current(&Route::Library, batch) => {
                    let shown = std::mem::replace(&mut self.saved.liked, items);
                    self.saved.signed_out_liked.get_or_insert(shown);
                }
                Event::Liked(..) => {}
                Event::LikeRejected(session, item, message) => {
                    if self.yt.signed_in() && self.ledger.in_session(session) {
                        toggle(&mut self.saved.liked, item);
                    }
                    self.notify(message);
                }
                Event::Cover(video_id, cover) => {
                    self.cover_lookups -= 1;
                    if self.saved.covers.known.len() >= REMEMBERED_COVERS {
                        self.saved.covers.known.clear();
                    }
                    if let Some(cover) = cover {
                        self.saved.covers.known.insert(video_id, cover);
                    }
                }
                Event::SignedIn(Ok((account, cookie))) if self.sign_in.is_some() => {
                    self.saver.drain();
                    if let Err(message) = auth::store(&cookie) {
                        self.notify(message);
                    }
                    self.saved.account = Some(account);
                    self.sign_in = None;
                    self.refresh();
                }
                Event::AccountRestored(asked_with, restored) => {
                    self.restoring_account = false;
                    let same_session = self.yt.session().is_some_and(|now| auth::same_login(&now, &asked_with));
                    match restored {
                        Ok(account) if same_session && self.saved.account.is_none() => self.saved.account = Some(account),
                        Err(message) if same_session => eprintln!("Could not confirm the saved YouTube sign-in: {message}"),
                        _ => {}
                    }
                }
                Event::SignedIn(Ok(_)) => self.yt.set_session(None),
                Event::SignedIn(Err(message)) => {
                    if let Some(sign_in) = &mut self.sign_in {
                        sign_in.busy = false;
                        sign_in.status = message;
                    }
                }
                Event::Discord(linked) => self.discord_linked = Some(linked),
                Event::Pressed(action) => self.apply(action, playback),
                Event::Lyrics(video_id, found) => {
                    if let Some((_, words)) = self.lyrics.as_mut().filter(|(wanted, _)| *wanted == video_id) {
                        *words = match found {
                            Ok(Some(lyrics)) => Words::Ready(lyrics),
                            Ok(None) => Words::Missing,
                            Err(_) => Words::Failed,
                        };
                    }
                }
                Event::Translation(video_id, target, found) => {
                    let current = self
                        .translation
                        .as_ref()
                        .is_some_and(|(known, language, _)| *known == video_id && *language == target);
                    if current {
                        let state = match found {
                            Ok(lines) => {
                                if self.translations.len() > TRANSLATIONS_KEPT {
                                    self.translations.clear();
                                }
                                self.translations.insert((video_id.clone(), target.clone()), lines.clone());
                                Translation::Ready(lines)
                            }
                            Err(failure) => Translation::Failed(failure),
                        };
                        self.translation = Some((video_id, target, state));
                    }
                }
                Event::Release(version) if update::is_beta(&version) && !self.saved.beta_updates => {}
                Event::Release(version) => {
                    self.update_checking = false;
                    self.update_status = format!("v{version} is ready to install.");
                    self.updates_unread = true;
                    self.update = Some(version);
                }
                Event::UpdateChecked(found) => {
                    self.update_checking = false;
                    match found {
                        Some(version) if !update::is_beta(&version) || self.saved.beta_updates => {
                            self.update_status = format!("v{version} is ready to install.");
                            self.updates_unread = true;
                            self.update = Some(version);
                        }
                        _ => {
                            self.update = None;
                            self.update_status = format!("No newer release found for v{VERSION}.");
                        }
                    }
                }
                Event::Updated(Ok(program)) => {
                    self.restart = Some(program);
                    tray::begin_quit();
                    self.ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                }
                Event::Updated(Err(reason)) => {
                    self.updating = false;
                    self.update_status = format!("The update did not install: {reason}");
                }
                Event::PlaylistSyncBatch { title, source, items, replace } => {
                    if !items.is_empty() {
                        if replace {
                            let _ = playback.play(items, 0);
                        } else {
                            playback.extend(items);
                        }
                        self.import_status = format!("Loading \"{title}\" ({source})... {} tracks in queue.", playback.queue().len());
                    }
                }
                Event::PlaylistSyncProgress { title, source, done, total, matched } => {
                    self.import_status = format!("Syncing \"{title}\" ({source}): {done}/{total} ({matched} matched)...");
                }
                Event::PlaylistSynced(res) => match res {
                    Ok((title, src, count, note)) => {
                        if count == 0 {
                            self.import_status = format!("No matching songs found in \"{title}\" ({src}).");
                        } else if let Some(n) = note {
                            self.import_status = format!("Synced {count} songs from \"{title}\" ({src}). {n}");
                        } else {
                            self.import_status = format!("Synced {count} songs from \"{title}\" ({src}) with zero limit.");
                        }
                    }
                    Err(err) => self.import_status = err,
                },
                Event::ListenCreated(res) => {
                    self.listen.busy = false;
                    match res {
                        Ok((host_id, host_token, member_token, state, used_url, lan_url)) => {
                            self.listen.server_url = used_url;
                            self.listen.lan_url = lan_url;
                            self.listen.member_id = Some(host_id);
                            self.listen.member_token = Some(member_token);
                            self.listen.host_token = Some(host_token);
                            self.listen.status = format!("Hosting room {}", state.code);
                            self.listen.sync_status = "Host controlling".to_owned();
                            self.listen.synced_video_id = state.now_playing.as_ref().map(|t| t.video_id.clone()).unwrap_or_default();
                            self.listen.last_pushed_video = self.now_playing().map(|t| t.video_id.clone()).unwrap_or_default();
                            self.listen.last_pushed_playing = Some(!playback.player.wants_pause());
                            self.listen.pending_seek_ms = None;
                            self.listen.received_at = Some(Instant::now());
                            self.listen.state = Some(state);
                            self.last_listen_poll = Instant::now();
                        }
                        Err(err) => self.listen.status = err,
                    }
                }
                Event::ListenJoined(res) => {
                    self.listen.busy = false;
                    match res {
                        Ok((member_id, member_token, state)) => {
                            self.listen.member_id = Some(member_id);
                            self.listen.member_token = Some(member_token);
                            self.listen.host_token = None;
                            self.listen.status = format!("Joined room {}", state.code);
                            self.listen.synced_video_id.clear();
                            self.listen.pending_seek_ms = None;
                            self.listen.received_at = Some(Instant::now());
                            self.sync_room_playback(&state, playback);
                            self.listen.state = Some(state);
                            self.last_listen_poll = Instant::now();
                        }
                        Err(err) => self.listen.status = err,
                    }
                }
                Event::ListenSynced(res) => {
                    self.listen.busy = false;
                    match res {
                        Ok(state) => {
                            if let Some(id) = &self.listen.member_id
                                && state.host_id != *id
                            {
                                self.listen.host_token = None;
                            }
                            self.listen.received_at = Some(Instant::now());
                            self.sync_room_playback(&state, playback);
                            self.listen.state = Some(state);
                            self.last_listen_poll = Instant::now();
                        }
                        Err(err) => self.listen.status = err,
                    }
                }
                Event::BackdropPicked(path) => {
                    self.saved.backdrop = Backdrop::Image(path.clone());
                    self.saved.active_wallpaper_id = None;
                    self.saved.active_wallpaper_label = std::path::Path::new(&path)
                        .file_name()
                        .map(|name| name.to_string_lossy().into_owned());
                    self.load_backdrop_image(path, self.saved.backdrop_blur);
                }
                Event::BackdropLoaded(path, blur, frames) => {
                    if self.saved.backdrop == Backdrop::Image(path.clone()) && self.saved.backdrop_blur == blur {
                        match frames {
                            Some(mut frames) if frames.len() > 1 => {
                                let blurred = downscale_blur(&frames[0].0);
                                let loaded: Vec<(egui::TextureHandle, u32)> = frames
                                    .drain(..)
                                    .enumerate()
                                    .map(|(idx, (img, delay))| {
                                        (
                                            self.ctx
                                                .load_texture(format!("custom-bg-gif-{idx}"), img, egui::TextureOptions::LINEAR),
                                            delay,
                                        )
                                    })
                                    .collect();
                                self.custom_backdrop = None;
                                self.custom_backdrop_tint = Some(sample_backdrop_tint(&blurred));
                                self.custom_backdrop_blurred = Some((
                                    path.clone(),
                                    self.ctx
                                        .load_texture("custom-backdrop-blurred", blurred, egui::TextureOptions::LINEAR),
                                ));
                                self.custom_backdrop_gif = Some((path, loaded));
                            }
                            Some(mut frames) if frames.len() == 1 => {
                                let (image, _) = frames.remove(0);
                                let blurred = downscale_blur(&image);
                                let texture = self.ctx.load_texture("custom-backdrop", image, egui::TextureOptions::LINEAR);
                                self.custom_backdrop_gif = None;
                                self.custom_backdrop_tint = Some(sample_backdrop_tint(&blurred));
                                self.custom_backdrop_blurred = Some((
                                    path.clone(),
                                    self.ctx
                                        .load_texture("custom-backdrop-blurred", blurred, egui::TextureOptions::LINEAR),
                                ));
                                self.custom_backdrop = Some((path, blur, texture));
                            }
                            _ => {
                                self.custom_backdrop = None;
                                self.custom_backdrop_blurred = None;
                                self.custom_backdrop_gif = None;
                                self.custom_backdrop_tint = None;
                                self.notify("Could not load that background image.");
                            }
                        }
                    }
                }
                Event::WallpapersFound(request_id, outcome) => {
                    if self.wallpapers.request_id == request_id {
                        self.wallpapers.loading = false;
                        match outcome {
                            Ok((hits, last_page)) => {
                                if self.wallpapers.page > 1 {
                                    for hit in hits {
                                        if !self.wallpapers.results.iter().any(|existing| existing.id == hit.id) {
                                            self.wallpapers.results.push(hit);
                                        }
                                    }
                                } else {
                                    self.wallpapers.results = hits;
                                }
                                self.wallpapers.last_page = last_page.max(1);
                                self.wallpapers.error = None;
                            }
                            Err(reason) => {
                                if self.wallpapers.page <= 1 {
                                    self.wallpapers.results.clear();
                                }
                                self.wallpapers.error = Some(reason);
                            }
                        }
                    }
                }
                Event::WallpaperThumb(gallery_id, id, image) => {
                    if self.wallpapers.open && self.wallpapers.gallery_gen.load(Relaxed) == gallery_id {
                        let texture = self.ctx.load_texture(format!("wp-thumb-{id}"), image, egui::TextureOptions::LINEAR);
                        self.wallpapers.thumbs.insert(id, texture);
                    }
                }
                Event::WallpaperApplied(request_id, id, _resolution, path, blur, outcome) => {
                    if self.wallpapers.request_id == request_id {
                        self.wallpapers.applying = None;
                    }
                    match outcome {
                        Ok(image) => {
                            self.saved.backdrop = Backdrop::Image(path.clone());
                            self.saved.backdrop_blur = blur;
                            self.saved.active_wallpaper_id = Some(id);
                            self.saved.active_wallpaper_label = Some("Wallhaven".to_owned());
                            self.custom_backdrop_gif = None;
                            let blurred = downscale_blur(&image);
                            self.custom_backdrop_tint = Some(sample_backdrop_tint(&blurred));
                            let texture = self.ctx.load_texture("custom-backdrop", image, egui::TextureOptions::LINEAR);
                            self.custom_backdrop_blurred = Some((
                                path.clone(),
                                self.ctx
                                    .load_texture("custom-backdrop-blurred", blurred, egui::TextureOptions::LINEAR),
                            ));
                            self.custom_backdrop = Some((path, blur, texture));
                        }
                        Err(reason) => self.notify(format!("Wallpaper failed: {reason}")),
                    }
                }
            }
        }
        if let Some(rejected) = self.yt.take_expired() {
            self.saver.submit(move || auth::forget_if_stored(&rejected));
            self.leave_session();
            self.notify("Your YouTube session ended. Sign in again.");
        }
        let mut repaint_after = None;
        if let Some(typed) = self.typed {
            match requests::typing_state(Some(typed), Instant::now(), SEARCH_DEBOUNCE) {
                Typing::Search => {
                    self.typed = None;
                    let query = self.query.trim().to_owned();
                    if !query.is_empty() && links::parse(&query).is_none() {
                        self.go(Route::Search(query));
                    }
                }
                Typing::Wait(left) => repaint_after = Some(left),
                Typing::Idle => {}
            }
        }
        let suggest_target = self.query.trim().to_owned();
        if suggest_target.chars().count() < 2 || links::parse(&suggest_target).is_some() {
            if !self.search_suggestions.is_empty() || !self.suggest_query.is_empty() {
                self.search_suggestions.clear();
                self.suggest_query.clear();
                self.search_cursor = None;
            }
        } else if !self.suggest_query.eq_ignore_ascii_case(&suggest_target) && self.search_history_open {
            self.suggest_query = suggest_target.clone();
            self.background(move |yt| {
                let items = yt.suggest(&suggest_target).unwrap_or_default();
                Some(Event::Suggestions(suggest_target, items))
            });
        }
        if let Some(notice) = &self.notice {
            let left = notice.until.saturating_duration_since(Instant::now());
            if left.is_zero() {
                self.notice = None;
                self.replaced = None;
            } else {
                repaint_after = Some(repaint_after.map_or(left, |sooner| sooner.min(left)));
            }
        }
        repaint_after
    }

    fn settle_page(&mut self, route: Route, result: Result<Box<Page>, String>, playback: &mut Playback) {
        let current = route == *self.route();
        match (&route, result) {
            (Route::Home, result) => {
                let cached = self.home_cached.take().filter(|_| result.is_err() && self.home_parts.is_empty());
                let page = match cached {
                    Some(sections) => Self::home_page_of(sections, false),
                    None => self.home_page(false),
                };
                if result.is_ok() {
                    self.write_public_home();
                }
                let load = match result {
                    Err(message) if page.sections.is_empty() => Load::Failed(message),
                    _ => Load::Ready(Box::new(page)),
                };
                self.pages.insert(Route::Home, load);
            }
            (_, Ok(mut page)) => {
                let allow_ai = matches!(&route, Route::Search(q) if crate::ytm::query_allows_ai(q));
                if self.saved.block_ai_music && !allow_ai {
                    page.sections.retain_mut(|section| {
                        section.items.retain(|item| !crate::ytm::is_ai_generated(item));
                        !section.items.is_empty()
                    });
                }
                let wanted = matches!(&route, Route::Search(query) if self.autoplay.as_ref() == Some(query));
                let first = page.songs().into_iter().next().filter(|_| wanted);
                self.grow_queue(&route, &page, playback);
                self.pages.insert(route, Load::Ready(page));
                if let Some(song) = first {
                    self.autoplay = None;
                    self.play(playback, vec![song], 0);
                }
            }
            (_, Err(message)) => match self.pages.get_mut(&route) {
                Some(Load::Ready(page)) => page.partial = false,
                _ => drop(self.pages.insert(route, Load::Failed(message))),
            },
        }
        if current {
            self.stale_results = None;
        }
    }

    fn restart_hotkeys(&mut self) {
        self.hotkeys = None;
        self.hotkey_taken.clear();
        if !self.saved.hotkeys || self.recording.is_some() {
            return;
        }
        let bindings = Command::ALL
            .into_iter()
            .filter_map(|command| Some((command, self.saved.hotkey_combos[command as usize]?)))
            .collect();
        let sender = self.sender.clone();
        let press = move |command: Command| {
            let _ = sender.send(Event::Pressed(command.action()));
            wake::wake();
        };
        if let Some((hotkeys, taken)) = Hotkeys::start(bindings, press) {
            self.hotkeys = Some(hotkeys);
            self.hotkey_taken = taken;
        }
    }

    fn restart_tray(&mut self) {
        self.tray = None;
        if !self.saved.hide_on_close {
            return;
        }
        self.tray = Tray::start(self.window, self.ctx.clone());
    }

    fn set_recording(&mut self, command: Option<Command>) {
        if self.recording != command {
            self.recording = command;
            self.restart_hotkeys();
        }
    }

    fn bind(&mut self, command: Command, combo: Option<Combo>) {
        for other in &mut self.saved.hotkey_combos {
            if combo.is_some() && *other == combo {
                *other = None;
            }
        }
        self.saved.hotkey_combos[command as usize] = combo;
        self.restart_hotkeys();
    }

    fn record(&mut self, ctx: &egui::Context) -> bool {
        if *self.route() != Route::Settings {
            self.set_recording(None);
        }
        let Some(command) = self.recording else {
            return false;
        };
        let pressed = ctx.input_mut(|input| {
            let pressed = input.events.iter().find_map(|event| match event {
                egui::Event::Key {
                    key,
                    pressed: true,
                    modifiers,
                    ..
                } => Some((*key, *modifiers)),
                _ => None,
            });
            input
                .events
                .retain(|event| !matches!(event, egui::Event::Key { .. } | egui::Event::Text(_)));
            pressed
        });
        match pressed {
            Some((Key::Escape, _)) => self.set_recording(None),
            Some((Key::Backspace | Key::Delete, _)) => {
                self.set_recording(None);
                self.bind(command, None);
            }
            Some((key, modifiers)) => {
                if let Some(combo) = Combo::from_input(key, modifiers) {
                    self.set_recording(None);
                    self.bind(command, Some(combo));
                }
            }
            None => {}
        }
        true
    }

    fn shortcuts(&mut self, ctx: &egui::Context) -> Vec<Action> {
        let mut out = Vec::new();
        let ctx_wants_keyboard = ctx.wants_keyboard_input();
        let free = !ctx_wants_keyboard && ctx.memory(|memory| memory.focused().is_none());
        ctx.input_mut(|input| {
            if input.consume_key(Modifiers::COMMAND, Key::K) || (free && input.consume_key(Modifiers::NONE, Key::Slash)) {
                self.focus_search = true;
            }
            if !ctx_wants_keyboard && input.consume_key(Modifiers::COMMAND, Key::B) {
                out.push(Action::SidebarCollapsed(!self.saved.sidebar.collapsed));
            }
            if input.consume_key(Modifiers::ALT, Key::ArrowLeft) || input.pointer.button_pressed(PointerButton::Extra1) {
                out.push(Action::Back);
            }
            if input.consume_key(Modifiers::ALT, Key::ArrowRight) || input.pointer.button_pressed(PointerButton::Extra2) {
                out.push(Action::Forward);
            }
            if input.consume_key(Modifiers::COMMAND, Key::R) || input.consume_key(Modifiers::NONE, Key::F5) {
                out.push(Action::Reload);
            }
            if input.consume_key(Modifiers::COMMAND, Key::ArrowRight) {
                out.push(Action::Next);
            }
            if input.consume_key(Modifiers::COMMAND, Key::ArrowLeft) {
                out.push(Action::Previous);
            }
            if free && input.consume_key(Modifiers::NONE, Key::Space) {
                out.push(Action::Toggle);
            }
            if free && input.consume_key(Modifiers::COMMAND, Key::Z) {
                out.push(Action::Undo);
            }
            if self.expanded && free && input.consume_key(Modifiers::NONE, Key::Escape) {
                out.push(Action::Expand(false));
            }
            if input.consume_key(Modifiers::COMMAND, Key::Equals) || input.consume_key(Modifiers::COMMAND, Key::Plus) {
                out.push(Action::ScaleStep(1));
            }
            if input.consume_key(Modifiers::COMMAND, Key::Minus) {
                out.push(Action::ScaleStep(-1));
            }
            if input.consume_key(Modifiers::COMMAND, Key::Num0) {
                out.push(Action::UiScale(1.0));
            }
        });
        out
    }

    fn record_search(&mut self, query: &str) {
        let trimmed = query.trim();
        if trimmed.chars().count() < 2 || links::parse(trimmed).is_some() {
            return;
        }
        self.saved.search_history.retain(|entry| !entry.eq_ignore_ascii_case(trimmed));
        self.saved.search_history.insert(0, trimmed.to_owned());
        self.saved.search_history.truncate(SEARCH_HISTORY_LIMIT);
    }

    fn apply(&mut self, action: Action, playback: &mut Playback) {
        match action {
            Action::Go(route) => {
                self.expanded = false;
                self.go(submitted(route));
            }
            Action::SubmitSearch(raw) => {
                let trimmed = raw.trim().to_owned();
                if trimmed.is_empty() {
                    return;
                }
                self.query = trimmed.clone();
                self.typed = None;
                self.search_history_open = false;
                self.search_cursor = None;
                self.search_filter = SearchFilter::All;
                self.suggest_query = trimmed.clone();
                self.search_suggestions.clear();
                self.expanded = false;
                self.record_search(&trimmed);
                self.go(submitted(Route::Search(trimmed)));
            }
            Action::RemoveSearchHistory(term) => {
                self.saved.search_history.retain(|entry| !entry.eq_ignore_ascii_case(&term));
                self.search_cursor = None;
            }
            Action::ClearSearchHistory => {
                self.saved.search_history.clear();
                self.search_cursor = None;
                if self.search_suggestions.is_empty() {
                    self.search_history_open = false;
                }
            }
            Action::SearchFilter(filter) => {
                self.search_filter = filter;
            }
            Action::Back if self.expanded => self.expanded = false,
            Action::Back if self.at > 0 => self.step(self.at - 1),
            Action::Forward if self.at + 1 < self.history.len() => self.step(self.at + 1),
            Action::Back | Action::Forward => {}
            Action::ShowAll(at) => {
                let route = self.route().clone();
                let target = match self.pages.get(&route) {
                    Some(Load::Ready(page)) => page.sections.get(at).and_then(|section| section.all.clone()),
                    _ => None,
                };
                if let Some(target) = target
                    && let Some(ticket) = self.ledger.current(&route)
                    && self.fetching_all.insert((route.clone(), at))
                {
                    self.background(move |yt| {
                        let items = yt.full_section(&target).unwrap_or_default();
                        Some(Event::FullSection(route, ticket, at, target, items))
                    });
                }
            }
            Action::Reload => {
                let route = self.route().clone();
                if route == Route::Library {
                    self.load_library();
                } else {
                    self.pages.remove(&route);
                    self.ensure(&route);
                }
            }
            Action::Play(items, index) => {
                if let Route::Search(query) = self.route().clone() {
                    self.record_search(&query);
                }
                let growing = self.growing_list(&items);
                self.play(playback, items, index);
                self.growing = growing;
            }
            Action::Jump(index) => playback.jump(index),
            Action::PlayNext(item) => playback.play_next(item),
            Action::Enqueue(item) => playback.enqueue(item),
            Action::Remove(index) => playback.remove(index),
            Action::Toggle | Action::Next | Action::Previous | Action::Seek(_) | Action::Pause(_) => {
                let is_toggle_or_pause = matches!(action, Action::Toggle | Action::Pause(_));
                let seek_target = match action {
                    Action::Seek(ms) => Some(ms),
                    _ => None,
                };
                playback.press(action);
                if self.listen.is_host() && !self.quiz_hiding_track() {
                    if let Some(ms) = seek_target {
                        self.push_host_control("seek", serde_json::json!({ "positionMs": ms }));
                    } else if is_toggle_or_pause {
                        let playing = !playback.player.wants_pause();
                        let pos = playback.position_ms();
                        self.listen.last_pushed_playing = Some(playing);
                        self.push_host_control(if playing { "play" } else { "pause" }, serde_json::json!({ "positionMs": pos }));
                    }
                }
            }
            Action::Volume(volume) => {
                self.saved.volume = volume.clamp(0.0, 1.0);
                playback.player.set_volume(self.saved.volume);
            }
            Action::VolumeBy(step) => self.apply(Action::Volume(self.saved.volume + step), playback),
            Action::GlobalHotkeys(enabled) => {
                self.saved.hotkeys = enabled;
                self.recording = None;
                self.restart_hotkeys();
            }
            Action::HideOnClose(enabled) => {
                self.saved.hide_on_close = enabled;
                self.restart_tray();
            }
            Action::UiScale(scale) => {
                self.saved.ui_scale = crate::scale::sanitized(scale);
                self.zoom_immediate = true;
                let label = crate::scale::label(self.saved.ui_scale.unwrap_or(1.0));
                self.notify(format!("Interface scale {label}"));
            }
            Action::ScaleStep(direction) => self.step_scale(direction),
            Action::Record(command) => self.set_recording(command),
            Action::ResetHotkeys => {
                self.saved.hotkey_combos = hotkeys::standard_combos();
                self.recording = None;
                self.restart_hotkeys();
            }
            Action::ToggleOverlay => {
                self.overlay_open = overlay_after_toggle(self.saved.overlay, self.overlay_open);
                self.overlay_origin = self.saved.overlay_position;
            }
            Action::OverlayEnabled(enabled) => {
                self.saved.overlay = enabled;
                self.overlay_open = false;
            }
            Action::OverlayOpacity(opacity) => self.saved.overlay_opacity = usable_opacity(opacity),
            Action::OverlayMoved(position) => self.saved.overlay_position = Some(position),
            Action::OverlayResetPosition => {
                self.saved.overlay_position = None;
                self.overlay_origin = None;
                self.overlay_snapping = self.overlay_open;
            }
            Action::OverlaySnapped => self.overlay_snapping = false,
            Action::OverlayControls(shown) => self.saved.overlay_controls = shown,
            Action::OverlayNextUp(shown) => self.saved.overlay_next_up = shown,
            Action::EvenVolume(even) => {
                self.saved.normalize_volume = even;
                playback.player.set_even_volume(even);
            }
            Action::EqPreset(preset) => {
                self.saved.eq_preset = preset;
                playback.player.set_eq_preset(preset);
            }
            Action::BassBoost(enabled) => {
                self.saved.bass_boost = enabled;
                playback.player.set_bass_boost(enabled);
            }
            Action::SpatialAudio(enabled) => {
                self.saved.spatial_audio = enabled;
                playback.player.set_spatial_audio(enabled);
            }
            Action::SetSoundStyle(style) => {
                let (eq, bass, spatial, speed, reverb, lofi, orbit) = style.profile();
                let filter = style.default_filter();
                self.saved.sound_style = style;
                self.saved.eq_preset = eq;
                self.saved.bass_boost = bass;
                self.saved.spatial_audio = spatial;
                self.saved.sound_speed = speed;
                self.saved.sound_reverb = reverb;
                self.saved.sound_filter = filter;
                self.saved.sound_lofi = lofi;
                self.saved.sound_8d = orbit;
                self.sound_bypass = false;
                playback.player.set_sound_bypass(false);
                playback.player.set_sound_style(style);
            }
            Action::ToggleSoundBypass => {
                self.sound_bypass = !self.sound_bypass;
                playback.player.set_sound_bypass(self.sound_bypass);
            }
            Action::SetSoundSpeed(speed) => {
                let clamped = speed.clamp(0.75, 1.25);
                self.saved.sound_speed = clamped;
                playback.player.set_speed(clamped);
            }
            Action::SetSoundReverb(wet) => {
                let clamped = wet.clamp(0.0, 1.0);
                self.saved.sound_reverb = clamped;
                playback.player.set_reverb(clamped);
            }
            Action::SetSoundFilter(open) => {
                let clamped = open.clamp(0.0, 1.0);
                self.saved.sound_filter = clamped;
                playback.player.set_filter(clamped);
            }
            Action::SetSoundLoFi(enabled) => {
                self.saved.sound_lofi = enabled;
                playback.player.set_lofi(enabled);
            }
            Action::SetSound8D(enabled) => {
                self.saved.sound_8d = enabled;
                playback.player.set_orbit_8d(enabled);
            }
            Action::SetCrossfadeSecs(_) => {}
            Action::SetCustomEqBand(idx, db) => {
                if let Some(slot) = self.saved.custom_eq_gains.get_mut(idx) {
                    *slot = db.clamp(-12.0, 12.0);
                    self.saved.eq_preset = EqPreset::Custom;
                    playback.player.set_custom_band(idx, *slot);
                    playback.player.set_eq_preset(EqPreset::Custom);
                }
            }
            Action::SetLowShelf(db, hz) => {
                self.saved.eq_low_shelf_db = db.clamp(-12.0, 12.0);
                self.saved.eq_low_shelf_hz = hz.clamp(40.0, 250.0);
                playback.player.set_low_shelf(self.saved.eq_low_shelf_db, self.saved.eq_low_shelf_hz);
            }
            Action::SetHighShelf(db, hz) => {
                self.saved.eq_high_shelf_db = db.clamp(-12.0, 12.0);
                self.saved.eq_high_shelf_hz = hz.clamp(3500.0, 16000.0);
                playback.player.set_high_shelf(self.saved.eq_high_shelf_db, self.saved.eq_high_shelf_hz);
            }
            Action::SetPreampTrim(db) => {
                self.saved.eq_preamp_trim_db = db.clamp(-6.0, 6.0);
                playback.player.set_preamp_trim(self.saved.eq_preamp_trim_db);
            }
            Action::SetStereoBalance(bal) => {
                self.saved.stereo_balance = bal.clamp(-1.0, 1.0);
                playback.player.set_stereo_balance(self.saved.stereo_balance);
            }
            Action::SaveEqPreset(raw_name) => {
                let raw = raw_name.trim();
                let name = if raw.is_empty() {
                    format!("Preset {}", self.saved.saved_eq_presets.len() + 1)
                } else {
                    raw.chars().take(24).collect()
                };
                let gains = if self.saved.eq_preset == EqPreset::Custom {
                    self.saved.custom_eq_gains
                } else {
                    self.saved.eq_preset.band_gains(self.saved.bass_boost)
                };
                let entry = crate::player::SavedEqPreset {
                    name,
                    gains,
                    low_shelf_db: self.saved.eq_low_shelf_db,
                    low_shelf_hz: self.saved.eq_low_shelf_hz,
                    high_shelf_db: self.saved.eq_high_shelf_db,
                    high_shelf_hz: self.saved.eq_high_shelf_hz,
                    preamp_trim_db: self.saved.eq_preamp_trim_db,
                };
                self.saved.saved_eq_presets.retain(|p| !p.name.eq_ignore_ascii_case(&entry.name));
                self.saved.saved_eq_presets.insert(0, entry);
                self.saved.saved_eq_presets.truncate(8);
                self.eq_preset_name.clear();
            }
            Action::ApplyEqPreset(idx) => {
                if let Some(p) = self.saved.saved_eq_presets.get(idx).cloned() {
                    self.saved.eq_preset = EqPreset::Custom;
                    self.saved.custom_eq_gains = p.gains;
                    self.saved.eq_low_shelf_db = p.low_shelf_db.clamp(-12.0, 12.0);
                    self.saved.eq_low_shelf_hz = p.low_shelf_hz.clamp(40.0, 250.0);
                    self.saved.eq_high_shelf_db = p.high_shelf_db.clamp(-12.0, 12.0);
                    self.saved.eq_high_shelf_hz = p.high_shelf_hz.clamp(3500.0, 16000.0);
                    self.saved.eq_preamp_trim_db = p.preamp_trim_db.clamp(-6.0, 6.0);
                    playback.player.set_custom_bands(self.saved.custom_eq_gains);
                    playback.player.set_low_shelf(self.saved.eq_low_shelf_db, self.saved.eq_low_shelf_hz);
                    playback.player.set_high_shelf(self.saved.eq_high_shelf_db, self.saved.eq_high_shelf_hz);
                    playback.player.set_preamp_trim(self.saved.eq_preamp_trim_db);
                    playback.player.set_eq_preset(EqPreset::Custom);
                }
            }
            Action::DeleteEqPreset(idx) => {
                if idx < self.saved.saved_eq_presets.len() {
                    self.saved.saved_eq_presets.remove(idx);
                }
            }
            Action::ResetCustomEq => {
                self.saved.custom_eq_gains = [0.0; crate::player::EQ_BANDS];
                self.saved.eq_low_shelf_db = 0.0;
                self.saved.eq_low_shelf_hz = crate::player::DEFAULT_LOW_SHELF_HZ;
                self.saved.eq_high_shelf_db = 0.0;
                self.saved.eq_high_shelf_hz = crate::player::DEFAULT_HIGH_SHELF_HZ;
                self.saved.eq_preamp_trim_db = 0.0;
                self.saved.stereo_balance = 0.0;
                self.saved.eq_preset = EqPreset::Flat;
                playback.player.set_custom_bands([0.0; crate::player::EQ_BANDS]);
                playback.player.set_low_shelf(0.0, crate::player::DEFAULT_LOW_SHELF_HZ);
                playback.player.set_high_shelf(0.0, crate::player::DEFAULT_HIGH_SHELF_HZ);
                playback.player.set_preamp_trim(0.0);
                playback.player.set_stereo_balance(0.0);
                playback.player.set_eq_preset(EqPreset::Flat);
            }
            Action::SetLyricStyle(style) => self.saved.lyric_style = style,
            Action::ToggleFullscreenLyrics(open) => {
                self.lyrics_fullscreen = open && self.now_playing().is_some();
                if self.lyrics_fullscreen {
                    self.sleep_clock_open = false;
                    self.saved.lyrics_open = true;
                }
            }
            Action::DismissUpdateBanner => {
                self.update_banner_dismissed = true;
            }
            Action::ToggleSleepClock(open) => {
                self.sleep_clock_open = open;
                if self.sleep_clock_open {
                    self.lyrics_fullscreen = false;
                }
            }
            Action::SetAccentTheme(theme) => self.saved.accent_theme = theme,
            Action::SetSettingsCategory(cat) => self.settings_category = cat,
            Action::ExportBackup => {
                let data = BackupData {
                    version: 1,
                    liked: self.saved.liked.clone(),
                    recent: self.saved.recent.clone(),
                    search_history: self.saved.search_history.clone(),
                    sound_speed: self.saved.sound_speed,
                    sound_reverb: self.saved.sound_reverb,
                    sound_filter: self.saved.sound_filter,
                    sound_lofi: self.saved.sound_lofi,
                    sound_8d: self.saved.sound_8d,
                    crossfade_secs: 0,
                    accent_theme: self.saved.accent_theme,
                    quiz_best_score: self.saved.quiz_best_score,
                    quiz_total_points: self.saved.quiz_total_points,
                    eq_preamp_trim_db: self.saved.eq_preamp_trim_db,
                    stereo_balance: self.saved.stereo_balance,
                    saved_eq_presets: self.saved.saved_eq_presets.clone(),
                };
                let target = std::path::PathBuf::from(self.backup_path.trim());
                if let Some(parent) = target.parent() {
                    let _ = std::fs::create_dir_all(parent);
                }
                match features::export_backup_json(&data).and_then(|json| {
                    std::fs::write(&target, json).map_err(|e| format!("Could not write file: {e}"))
                }) {
                    Ok(()) => self.backup_status = format!("Saved backup to {}", target.display()),
                    Err(err) => self.backup_status = err,
                }
            }
            Action::ImportBackup => {
                let target = std::path::PathBuf::from(self.backup_path.trim());
                match std::fs::read_to_string(&target)
                    .map_err(|e| format!("Could not read file: {e}"))
                    .and_then(|raw| features::import_backup_json(&raw))
                {
                    Ok(data) => {
                        self.saved.liked = data.liked;
                        self.saved.recent = data.recent;
                        self.saved.search_history = data.search_history;
                        self.saved.sound_speed = data.sound_speed.clamp(0.75, 1.25);
                        self.saved.sound_reverb = data.sound_reverb.clamp(0.0, 1.0);
                        self.saved.sound_filter = data.sound_filter.clamp(0.0, 1.0);
                        self.saved.sound_lofi = data.sound_lofi;
                        self.saved.sound_8d = data.sound_8d;
                        self.saved.accent_theme = data.accent_theme;
                        self.saved.quiz_best_score = data.quiz_best_score.max(self.saved.quiz_best_score);
                        self.saved.quiz_total_points = data.quiz_total_points.max(self.saved.quiz_total_points);
                        self.saved.eq_preamp_trim_db = data.eq_preamp_trim_db.clamp(-6.0, 6.0);
                        self.saved.stereo_balance = data.stereo_balance.clamp(-1.0, 1.0);
                        if !data.saved_eq_presets.is_empty() {
                            self.saved.saved_eq_presets = data.saved_eq_presets.into_iter().take(8).collect();
                        }
                        playback.player.set_speed(self.saved.sound_speed);
                        playback.player.set_reverb(self.saved.sound_reverb);
                        playback.player.set_filter(self.saved.sound_filter);
                        playback.player.set_lofi(self.saved.sound_lofi);
                        playback.player.set_orbit_8d(self.saved.sound_8d);
                        playback.player.set_preamp_trim(self.saved.eq_preamp_trim_db);
                        playback.player.set_stereo_balance(self.saved.stereo_balance);
                        self.backup_status = format!("Restored {} liked & {} recent tracks.", self.saved.liked.len(), self.saved.recent.len());
                    }
                    Err(err) => self.backup_status = err,
                }
            }
            Action::ExportPlaylistM3u8 | Action::ExportPlaylistCsv => {
                let is_csv = matches!(action, Action::ExportPlaylistCsv);
                let ext = if is_csv { "csv" } else { "m3u8" };
                let mut pool: Vec<Item> = Vec::new();
                if let Some(Load::Ready(page)) = self.history.get(self.at).and_then(|r| if matches!(r, Route::Browse(_)) { self.pages.get(r) } else { None }) {
                    for sec in &page.sections {
                        pool.extend(sec.items.iter().cloned());
                    }
                }
                if pool.is_empty() {
                    pool.extend(self.saved.liked.iter().cloned());
                    pool.extend(self.saved.queue.iter().cloned());
                    pool.extend(self.saved.recent.iter().cloned());
                }
                let content = if is_csv { features::export_csv(&pool) } else { features::export_m3u8(&pool) };
                let count = content.lines().filter(|l| l.starts_with("https://") || l.contains("https://")).count();
                let target = features::default_export_path(ext);
                if let Some(parent) = target.parent() {
                    let _ = std::fs::create_dir_all(parent);
                }
                match std::fs::write(&target, content) {
                    Ok(()) => self.import_status = format!("Exported {count} tracks to {}", target.display()),
                    Err(e) => self.import_status = format!("Export failed: {e}"),
                }
            }
            Action::ImportM3u => {
                let path = self.import_path.trim().to_owned();
                if path.is_empty() {
                    self.import_status = "Paste a playlist link or path to an .m3u8 / .csv file.".to_owned();
                } else if path.starts_with("https://") || path.starts_with("http://") {
                    self.import_status = "Fetching playlist link...".to_owned();
                    let (yt, events) = (self.yt.clone(), self.sender.clone());
                    std::thread::spawn(move || {
                        let send_ev = |ev: Event| {
                            let _ = events.send(ev);
                            wake::wake();
                        };
                        let res = features::fetch_playlist_link(&yt.agent, &path).and_then(|(kind, remote)| match kind {
                            features::PlaylistLinkKind::YouTube(list_id) => {
                                let bid = if list_id.starts_with("VL") { list_id } else { format!("VL{list_id}") };
                                let page = yt.browse(&bid, &|_| {})?;
                                let title = page
                                    .header
                                    .as_ref()
                                    .map(|h| h.title.trim())
                                    .filter(|t| !t.is_empty())
                                    .unwrap_or("YouTube Playlist")
                                    .to_owned();
                                let songs = page.songs();
                                let total = songs.len();
                                if !songs.is_empty() {
                                    send_ev(Event::PlaylistSyncBatch { title: title.clone(), source: "YouTube", items: songs, replace: true });
                                }
                                Ok((title, "YouTube", total, None))
                            }
                            _ => {
                                let pl = remote.ok_or_else(|| "Empty playlist link response.".to_owned())?;
                                let total = pl.entries.len();
                                let mut seen = HashSet::new();
                                let mut batch = Vec::new();
                                let mut matched = 0usize;
                                let mut first_batch = true;
                                for (idx, entry) in pl.entries.into_iter().enumerate() {
                                    let resolved = if let Some(vid) = entry.video_id {
                                        Some(Item {
                                            title: if entry.title.is_empty() { entry.query.clone() } else { entry.title },
                                            subtitle: entry.artist,
                                            duration: entry.duration,
                                            video_id: vid,
                                            ..Default::default()
                                        })
                                    } else {
                                        let mut hit = yt
                                            .search(&entry.query)
                                            .ok()
                                            .and_then(|p| p.sections.into_iter().flat_map(|s| s.items).find(|it| it.is_song() && !it.video_id.is_empty()));
                                        if hit.is_none() {
                                            std::thread::sleep(Duration::from_millis(350));
                                            hit = yt
                                                .search(&entry.query)
                                                .ok()
                                                .and_then(|p| p.sections.into_iter().flat_map(|s| s.items).find(|it| it.is_song() && !it.video_id.is_empty()));
                                        }
                                        hit
                                    };
                                    if let Some(item) = resolved
                                        && seen.insert(item.video_id.clone())
                                    {
                                        matched += 1;
                                        batch.push(item);
                                        if (first_batch && batch.len() >= 15) || batch.len() >= 40 {
                                            send_ev(Event::PlaylistSyncBatch {
                                                title: pl.title.clone(),
                                                source: pl.source_label,
                                                items: std::mem::take(&mut batch),
                                                replace: first_batch,
                                            });
                                            first_batch = false;
                                        }
                                    }
                                    if (idx + 1) % 5 == 0 || idx + 1 == total {
                                        send_ev(Event::PlaylistSyncProgress {
                                            title: pl.title.clone(),
                                            source: pl.source_label,
                                            done: idx + 1,
                                            total,
                                            matched,
                                        });
                                    }
                                }
                                if !batch.is_empty() {
                                    send_ev(Event::PlaylistSyncBatch {
                                        title: pl.title.clone(),
                                        source: pl.source_label,
                                        items: batch,
                                        replace: first_batch,
                                    });
                                }
                                Ok((pl.title, pl.source_label, matched, pl.note))
                            }
                        });
                        send_ev(Event::PlaylistSynced(res));
                    });
                } else {
                    match std::fs::read_to_string(&path) {
                        Ok(raw) => {
                            let entries = features::parse_playlist_entries(&raw);
                            if entries.is_empty() {
                                self.import_status = "No tracks found in that playlist file.".to_owned();
                            } else {
                                let title = std::path::Path::new(&path)
                                    .file_stem()
                                    .and_then(|s| s.to_str())
                                    .unwrap_or("Imported File")
                                    .to_owned();
                                let total = entries.len();
                                self.import_status = format!("Importing {total} tracks from \"{title}\"...");
                                let (yt, events) = (self.yt.clone(), self.sender.clone());
                                std::thread::spawn(move || {
                                    let send_ev = |ev: Event| {
                                        let _ = events.send(ev);
                                        wake::wake();
                                    };
                                    let mut seen = HashSet::new();
                                    let mut batch = Vec::new();
                                    let mut matched = 0usize;
                                    let mut first_batch = true;
                                    for (idx, entry) in entries.into_iter().enumerate() {
                                        let resolved = if let Some(vid) = entry.video_id {
                                            Some(Item {
                                                title: if entry.title.is_empty() { entry.query.clone() } else { entry.title },
                                                subtitle: entry.artist,
                                                duration: entry.duration,
                                                video_id: vid,
                                                ..Default::default()
                                            })
                                        } else {
                                            let mut hit = yt
                                                .search(&entry.query)
                                                .ok()
                                                .and_then(|p| p.sections.into_iter().flat_map(|s| s.items).find(|it| it.is_song() && !it.video_id.is_empty()));
                                            if hit.is_none() {
                                                std::thread::sleep(Duration::from_millis(350));
                                                hit = yt
                                                    .search(&entry.query)
                                                    .ok()
                                                    .and_then(|p| p.sections.into_iter().flat_map(|s| s.items).find(|it| it.is_song() && !it.video_id.is_empty()));
                                            }
                                            hit
                                        };
                                        if let Some(item) = resolved
                                            && seen.insert(item.video_id.clone())
                                        {
                                            matched += 1;
                                            batch.push(item);
                                            if (first_batch && batch.len() >= 15) || batch.len() >= 40 {
                                                send_ev(Event::PlaylistSyncBatch {
                                                    title: title.clone(),
                                                    source: "File",
                                                    items: std::mem::take(&mut batch),
                                                    replace: first_batch,
                                                });
                                                first_batch = false;
                                            }
                                        }
                                        if (idx + 1) % 5 == 0 || idx + 1 == total {
                                            send_ev(Event::PlaylistSyncProgress {
                                                title: title.clone(),
                                                source: "File",
                                                done: idx + 1,
                                                total,
                                                matched,
                                            });
                                        }
                                    }
                                    if !batch.is_empty() {
                                        send_ev(Event::PlaylistSyncBatch {
                                            title: title.clone(),
                                            source: "File",
                                            items: batch,
                                            replace: first_batch,
                                        });
                                    }
                                    send_ev(Event::PlaylistSynced(Ok((title, "File", matched, None))));
                                });
                            }
                        }
                        Err(err) => self.import_status = format!("Could not read playlist: {err}"),
                    }
                }
            }
            Action::StartQuiz => {
                let mut pool: Vec<Item> = self.saved.liked.clone();
                pool.extend(self.saved.recent.iter().cloned());
                if let Some(Load::Ready(home)) = self.pages.get(&Route::Home) {
                    for sec in &home.sections {
                        pool.extend(sec.items.iter().cloned());
                    }
                }
                if let Some(song) = self.quiz.start(pool) {
                    self.expanded = false;
                    self.lyrics_fullscreen = false;
                    self.sleep_clock_open = false;
                    playback.play(vec![song], 0);
                    self.publish_presence();
                }
            }
            Action::AnswerQuiz(idx) => {
                if let Some((right, earned)) = self.quiz.answer(idx) && right {
                    self.saved.quiz_total_points = self.saved.quiz_total_points.saturating_add(earned);
                    if self.quiz.score > self.saved.quiz_best_score {
                        self.saved.quiz_best_score = self.quiz.score;
                    }
                }
                self.publish_presence();
            }
            Action::NextQuizRound => {
                if let Some(song) = self.quiz.next_round() {
                    self.expanded = false;
                    self.lyrics_fullscreen = false;
                    playback.play(vec![song], 0);
                } else if self.quiz.score > self.saved.quiz_best_score {
                    self.saved.quiz_best_score = self.quiz.score;
                }
                self.publish_presence();
            }
            Action::ReplayQuizSnippet => {
                if let Some(round) = &self.quiz.current {
                    playback.play(vec![round.answer.clone()], 0);
                }
            }
            Action::ListenCreate => {
                self.saved.relay_url = self.listen.server_url.trim().to_owned();
                self.saved.listen_name = self.listen.display_name.trim().to_owned();
                let (server, room_name, host_name) = (
                    self.listen.server_url.clone(),
                    self.listen.room_name_draft.clone(),
                    self.listen.display_name.clone(),
                );
                let host_avatar = self.saved.account.as_ref().map(|a| a.photo.clone()).unwrap_or_default();
                self.listen.busy = true;
                self.listen.status = "Creating room...".to_owned();
                self.background(move |yt| Some(Event::ListenCreated(listen::create_room(&yt.agent, &server, &room_name, &host_name, &host_avatar))));
            }
            Action::ListenJoin => {
                self.saved.relay_url = self.listen.server_url.trim().to_owned();
                self.saved.listen_name = self.listen.display_name.trim().to_owned();
                let (server, code, name) = (
                    self.listen.server_url.clone(),
                    self.listen.join_code_draft.clone(),
                    self.listen.display_name.clone(),
                );
                let avatar = self.saved.account.as_ref().map(|a| a.photo.clone()).unwrap_or_default();
                self.listen.busy = true;
                self.listen.status = "Joining room...".to_owned();
                self.background(move |yt| Some(Event::ListenJoined(listen::join_room(&yt.agent, &server, &code, &name, &avatar))));
            }
            Action::ListenLeave => {
                if let (Some(state), Some(member_id)) = (self.listen.state.take(), self.listen.member_id.take()) {
                    let member_token = self.listen.member_token.take().unwrap_or_default();
                    let server = self.listen.server_url.clone();
                    let code = state.code;
                    self.background(move |yt| {
                        let _ = listen::post_action(&yt.agent, &server, &code, "leave", serde_json::json!({ "memberId": member_id, "memberToken": member_token }));
                        None
                    });
                }
                self.listen.member_token = None;
                self.listen.host_token = None;
                self.listen.synced_video_id.clear();
                self.listen.last_pushed_video.clear();
                self.listen.last_pushed_playing = None;
                self.listen.pending_seek_ms = None;
                self.listen.received_at = None;
                self.listen.sync_status = "Ready".to_owned();
                self.listen.status = "Left the room.".to_owned();
            }
            Action::ListenSyncNow => {
                if let Some(state) = &self.listen.state && !self.listen.busy {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    self.listen.busy = true;
                    self.background(move |yt| Some(Event::ListenSynced(listen::fetch_state(&yt.agent, &server, &code))));
                }
            }
            Action::ListenSendChat => {
                let text = self.listen.chat_draft.trim().to_owned();
                if let Some(state) = &self.listen.state && !text.is_empty() {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    let payload = serde_json::json!({
                        "memberId": self.listen.member_id.clone().unwrap_or_default(),
                        "memberToken": self.listen.member_token.clone().unwrap_or_default(),
                        "memberName": self.listen.display_name.clone(),
                        "avatar": self.saved.account.as_ref().map(|a| a.photo.as_str()).unwrap_or(""),
                        "text": text,
                    });
                    self.listen.chat_draft.clear();
                    self.background(move |yt| Some(Event::ListenSynced(listen::post_action(&yt.agent, &server, &code, "chat", payload))));
                }
            }
            Action::ListenReact(kind) => {
                if let Some(state) = &self.listen.state {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    let payload = serde_json::json!({
                        "memberId": self.listen.member_id.clone().unwrap_or_default(),
                        "memberToken": self.listen.member_token.clone().unwrap_or_default(),
                        "kind": kind,
                    });
                    self.background(move |yt| Some(Event::ListenSynced(listen::post_action(&yt.agent, &server, &code, "react", payload))));
                }
            }
            Action::ListenVoteSkip => {
                if let Some(state) = &self.listen.state {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    let payload = serde_json::json!({
                        "memberId": self.listen.member_id.clone().unwrap_or_default(),
                        "memberToken": self.listen.member_token.clone().unwrap_or_default(),
                    });
                    self.background(move |yt| Some(Event::ListenSynced(listen::post_action(&yt.agent, &server, &code, "vote-skip", payload))));
                }
            }
            Action::ListenRequestCurrent => {
                if let (Some(state), Some(item)) = (&self.listen.state, self.now_playing().cloned()) {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    let payload = serde_json::json!({
                        "memberId": self.listen.member_id.clone().unwrap_or_default(),
                        "memberToken": self.listen.member_token.clone().unwrap_or_default(),
                        "memberName": self.listen.display_name.clone(),
                        "track": {
                            "videoId": item.video_id,
                            "title": item.title,
                            "artist": item.subtitle,
                            "thumb": self.saved.covers.of(&item),
                            "durationMs": self.player.duration_ms(),
                        }
                    });
                    self.background(move |yt| Some(Event::ListenSynced(listen::post_action(&yt.agent, &server, &code, "request", payload))));
                }
            }
            Action::ListenHostPlayPause => {
                if self.listen.is_host() && self.listen.state.as_ref().is_some_and(|s| s.now_playing.is_some()) {
                    let next_playing = playback.player.wants_pause();
                    playback.player.set_paused(!next_playing);
                    let pos = playback.position_ms();
                    self.listen.last_pushed_playing = Some(next_playing);
                    self.push_host_control(if next_playing { "play" } else { "pause" }, serde_json::json!({ "positionMs": pos }));
                }
            }
            Action::ListenHostSetCurrent => {
                if self.listen.is_host() && let Some(item) = self.now_playing().cloned() {
                    let track = serde_json::json!({
                        "videoId": item.video_id,
                        "title": item.title,
                        "artist": item.subtitle,
                        "thumb": self.saved.covers.of(&item),
                        "durationMs": self.player.duration_ms(),
                        "requestedBy": self.listen.display_name,
                    });
                    self.listen.synced_video_id = item.video_id.clone();
                    self.listen.last_pushed_video = item.video_id;
                    self.listen.last_pushed_playing = Some(!playback.player.wants_pause());
                    self.listen.sync_status = "Host controlling".to_owned();
                    self.push_host_control("set_track", serde_json::json!({ "track": track }));
                }
            }
            Action::ListenHostNext => {
                if self.listen.is_host() {
                    self.push_host_control("next", serde_json::json!({}));
                }
            }
            Action::BlockAiMusic(enabled) => {
                self.saved.block_ai_music = enabled;
                self.rebuild_home();
            }
            Action::Sleep(choice) => playback.set_sleep(choice),
            Action::Like(item) => {
                let liked = !self.saved.liked.iter().any(|known| known.key() == item.key());
                toggle(&mut self.saved.liked, item.clone());
                if self.yt.signed_in() && item.is_song() {
                    let session = self.ledger.session();
                    self.background(move |yt| {
                        let problem = yt.rate(&item.video_id, liked).err()?;
                        Some(Event::LikeRejected(session, item, format!("Like not saved. {problem}")))
                    });
                }
            }
            Action::Share(item) => {
                let link = share_link(&item);
                if link.is_empty() {
                    return;
                }
                self.ctx.copy_text(link);
                self.notify("Copied share link");
            }
            Action::Pin(item) => {
                let was_saved = self.saved.pinned.iter().any(|known| known.key() == item.key());
                toggle(&mut self.saved.pinned, item.clone());
                self.rebuild_catalog();
                if was_saved {
                    if !self.library.iter().any(|remote| remote.browse_id == item.browse_id) {
                        self.saved.sidebar.unpin_item(&item.browse_id);
                    }
                    self.notify("Removed from library");
                } else {
                    let action = (!self.saved.sidebar.shows_in_sidebar(&item.browse_id))
                        .then_some(("Add to sidebar", Action::ToggleSidebarPin(item)));
                    self.notice = Some(Notice {
                        text: "Saved to library".to_owned(),
                        action,
                        until: Instant::now() + NOTICE_TIME,
                    });
                }
            }
            Action::ToggleSidebarPin(item) => {
                if self.catalog.get(&item.browse_id).is_none() && !item.is_song() && !item.browse_id.is_empty() {
                    self.saved.pinned.push(item.clone());
                    self.rebuild_catalog();
                }
                let pinned = self.saved.sidebar.toggle_sidebar_item(&item);
                self.notify(if pinned { "Added to sidebar" } else { "Removed from sidebar" });
            }
            Action::SidebarMode(mode) => self.saved.sidebar.mode = mode,
            Action::SidebarCompact(compact) => self.saved.sidebar.compact = compact,
            Action::SidebarCollapsed(collapsed) => {
                self.saved.sidebar.collapsed = collapsed;
                if collapsed {
                    self.sidebar_search_open = false;
                    self.sidebar_filter.clear();
                }
            }
            Action::SidebarWidth(width) => self.saved.sidebar.width = usable_sidebar_width(width),
            Action::SidebarShowLiked(show) => self.saved.sidebar.show_liked = show,
            Action::SidebarShowRecent(show) => self.saved.sidebar.show_recent = show,
            Action::SidebarShowFilters(show) => {
                self.saved.sidebar.show_filters = show;
                if !show {
                    self.sidebar_kind = None;
                }
            }
            Action::SidebarKindFilter(kind) => self.sidebar_kind = kind,
            Action::SidebarToggleSearch => {
                self.sidebar_search_open ^= true;
                if self.sidebar_search_open {
                    self.sidebar_search_focus = true;
                } else {
                    self.sidebar_filter.clear();
                }
            }
            Action::SidebarReorder(slot, target) => {
                let all = self.catalog();
                self.saved.sidebar.reorder(&slot, target, &all);
            }
            Action::SidebarMoveStep(slot, delta) => {
                let all = self.catalog();
                self.saved.sidebar.move_step(&slot, delta, &all);
            }
            Action::SidebarReset => {
                self.saved.sidebar.reset_sidebar();
                self.sidebar_filter.clear();
                self.sidebar_search_open = false;
                self.sidebar_kind = None;
                self.library_folder = None;
                self.notify("Sidebar reset to defaults");
            }
            Action::ToggleFolder(folder_id) => self.saved.sidebar.toggle_folder_open(&folder_id),
            Action::OpenFolderEditor(id) => {
                let (name, color) = id
                    .as_deref()
                    .and_then(|folder_id| self.saved.sidebar.folder(folder_id))
                    .map_or((String::new(), 0), |folder| (folder.name.clone(), folder.color));
                self.folder_editor = Some(FolderEditor {
                    id,
                    name,
                    color,
                    focus: true,
                });
            }
            Action::CloseFolderEditor => self.folder_editor = None,
            Action::SaveFolder { id, name, color } => {
                match id {
                    Some(folder_id) => {
                        self.saved.sidebar.rename_folder(&folder_id, &name);
                        self.saved.sidebar.set_folder_color(&folder_id, color);
                    }
                    None => {
                        let created = self.saved.sidebar.create_folder(&name);
                        self.saved.sidebar.set_folder_color(&created, color);
                    }
                }
                self.folder_editor = None;
            }
            Action::SetFolderColor(folder_id, color) => self.saved.sidebar.set_folder_color(&folder_id, color),
            Action::DeleteFolder(folder_id) => {
                if self.library_folder.as_deref() == Some(folder_id.as_str()) {
                    self.library_folder = None;
                }
                self.saved.sidebar.delete_folder(&folder_id);
                self.notify("Deleted folder");
            }
            Action::AddToFolder(folder_id, item) => {
                self.saved.sidebar.add_to_folder(&folder_id, &item);
                if let Some(folder) = self.saved.sidebar.folder(&folder_id) {
                    let name = folder.name.clone();
                    self.notify(format!("Added to {name}"));
                }
            }
            Action::RemoveFromFolder(folder_id, browse_id) => {
                self.saved.sidebar.remove_from_folder(&folder_id, &browse_id);
            }
            Action::OpenTagEditor(item) => {
                self.tag_editor = Some(TagEditor {
                    item,
                    draft: String::new(),
                    focus: true,
                });
            }
            Action::CloseTagEditor => self.tag_editor = None,
            Action::AddTag(browse_id, tag) => {
                self.saved.sidebar.add_tag(&browse_id, &tag);
                if let Some(editor) = &mut self.tag_editor {
                    editor.draft.clear();
                    editor.focus = true;
                }
            }
            Action::RemoveTag(browse_id, tag) => {
                self.saved.sidebar.remove_tag(&browse_id, &tag);
                if self.library_tag.as_deref().is_some_and(|active| {
                    active.eq_ignore_ascii_case(&tag)
                        && !self
                            .saved
                            .sidebar
                            .all_tags()
                            .iter()
                            .any(|existing| existing.eq_ignore_ascii_case(active))
                }) {
                    self.library_tag = None;
                }
            }
            Action::LibraryTab(tab) => {
                self.library_tab = tab;
                if tab != LibraryTab::Folders {
                    self.library_folder = None;
                }
            }
            Action::LibraryView(view) => self.saved.sidebar.library_view = view,
            Action::LibrarySort(sort) => self.saved.sidebar.library_sort = sort,
            Action::LibraryTag(tag) => self.library_tag = tag,
            Action::LibraryFolder(folder_id) => {
                self.library_folder = folder_id;
                if self.library_folder.is_some() {
                    self.library_tab = LibraryTab::Folders;
                }
            }
            Action::ToggleQueue => {
                let opening = !self.queue_shown();
                self.saved.queue_open = opening;
                self.queue_forced = opening;
            }
            Action::QueueWidth(width) => self.saved.queue_width = usable_queue_width(width),
            Action::ToggleShuffle => playback.toggle_shuffle(),
            Action::CycleRepeat => playback.cycle_repeat(),
            Action::OpenSignIn => {
                let browsers = auth::installed_browsers();
                let preferred = if self.saved.browser.is_empty() {
                    auth::default_browser_name().unwrap_or_default()
                } else {
                    self.saved.browser.as_str()
                };
                let chosen = auth::chosen_index(&browsers, preferred);
                self.sign_in = Some(SignIn {
                    browsers,
                    chosen,
                    ..SignIn::default()
                });
            }
            Action::PickBrowser(at) => {
                if let Some(sign_in) = &mut self.sign_in
                    && let Some(browser) = sign_in.browsers.get(at)
                {
                    sign_in.chosen = at;
                    sign_in.picking = false;
                    self.saved.browser = browser.name.to_owned();
                    self.launch_browser_sign_in();
                }
            }
            Action::ClosePicker => {
                if let Some(sign_in) = &mut self.sign_in {
                    sign_in.picking = false;
                }
            }
            Action::CloseSignIn => {
                self.cancel_sign_in.store(true, Relaxed);
                self.sign_in = None;
            }
            Action::BrowserSignIn => self.launch_browser_sign_in(),
            Action::CookieSignIn => {
                let pasted = self.sign_in.as_ref().map(|sign_in| sign_in.cookie.clone()).unwrap_or_default();
                self.start_sign_in("Checking with YouTube.", move || auth::clean_cookie(&pasted));
            }
            Action::SignOut => self.sign_out(),
            Action::SwitchAccount(account) => {
                self.yt.act_as(&account.page);
                self.saved.account = Some(account);
                self.refresh();
            }
            Action::Undo => {
                if let Some(replaced) = self.replaced.take() {
                    self.notice = None;
                    playback.restore(replaced);
                }
            }
            Action::CheckUpdate => self.check_for_update(false),
            Action::GetUpdate => {
                let Some(version) = self.update.clone().filter(|_| !self.updating) else {
                    return;
                };
                match update::plan() {
                    Plan::InPlace => {
                        self.updating = true;
                        self.update_status = format!("Downloading {APP_NAME} {version}. It restarts automatically.");
                        self.background(move |yt| Some(Event::Updated(update::install(&yt.agent, &version))));
                    }
                    Plan::PackageManager(command) => {
                        self.update_status = format!("{APP_NAME} {version} is out. Update with: {command}");
                    }
                    Plan::DownloadPage => self.apply(Action::OpenRelease, playback),
                }
            }
            Action::BetaUpdates(enabled) => {
                self.saved.beta_updates = enabled;
                self.saved.beta_stay = false;
                if self.update.as_deref().is_some_and(update::is_beta) {
                    self.update = None;
                }
                self.check_for_update(false);
            }
            Action::StayOnBeta => self.saved.beta_stay = true,
            Action::LeaveBeta => {
                if self.updating {
                    return;
                }
                let Ok(live_state) = serde_json::to_vec(&self.saved) else {
                    self.notify("Your data could not be prepared for a backup, so nothing was changed.");
                    return;
                };
                self.updating = true;
                self.offer(
                    format!("Going back to the latest stable release. Your data is backed up first. {APP_NAME} restarts by itself."),
                    None,
                    UPDATE_NOTICE_TIME,
                );
                self.background(move |yt| Some(Event::Updated(update::downgrade_to_stable(&yt.agent, &live_state, VERSION))));
            }
            Action::OpenRelease => {
                self.notice = None;
                self.ctx.open_url(egui::OpenUrl::new_tab(LATEST_RELEASE));
            }
            Action::CloseNotes => {
                self.updates_unread = false;
                self.notes.clear();
            }
            Action::Move(from, gap) => playback.reorder(from, gap),
            Action::Expand(open) => self.expanded = open && self.saved.current.is_some(),
            Action::RomanizeLyrics(romanized) => self.saved.lyrics_romanized = romanized,
            Action::TranslateLyrics(on) => {
                self.saved.lyrics_translated = on;
                if matches!(self.translation, Some((_, _, Translation::Failed(_)))) {
                    self.translation = None;
                }
            }
            Action::TranslationLanguage(code) => self.saved.translation_language = code,
            Action::TranslationKeyTyped(text) => self.translation_draft = text,
            Action::TranslationKeyKept => {
                let key = self.translation_draft.trim().to_owned();
                if key != self.translation_key {
                    let (kept, sender) = (key.clone(), self.sender.clone());
                    self.saver.submit(move || {
                        if let Err(message) = auth::store_translation_key(&kept) {
                            let _ = sender.send(Event::KeptFailed(message));
                            wake::wake();
                        }
                    });
                    self.translation_key = key;
                    self.translation = None;
                }
            }
            Action::ShowLyrics(open) => {
                self.saved.lyrics_open = open;
                if matches!(self.lyrics, Some((_, Words::Failed))) {
                    self.lyrics = None;
                }
            }
            Action::ClearHistory => {
                let undo = Action::RestoreHistory(std::mem::take(&mut self.saved.recent));
                self.offer("History cleared", Some(("Undo", undo)), NOTICE_TIME);
                self.rebuild_home();
            }
            Action::RestoreHistory(recent) => {
                self.saved.recent = recent;
                self.notice = None;
                self.rebuild_home();
            }
            Action::ShowOnDiscord(shown) => {
                self.saved.discord = shown;
                self.discord_linked = None;
                self.discord = shown.then(|| link_discord(&self.sender));
            }
            Action::DiscordHeadline(headline) => self.saved.discord_headline = headline,
            Action::DiscordName(name) => {
                self.saved.discord_name = name;
                self.saved.discord_headline = Headline::Custom;
            }
            Action::SetBackdrop(backdrop) => {
                match &backdrop {
                    Backdrop::Image(path) => self.load_backdrop_image(path.clone(), self.saved.backdrop_blur),
                    _ => {
                        self.custom_backdrop = None;
                        self.custom_backdrop_blurred = None;
                        self.custom_backdrop_gif = None;
                        self.custom_backdrop_tint = None;
                        self.saved.active_wallpaper_id = None;
                        self.saved.active_wallpaper_label = None;
                    }
                }
                self.saved.backdrop = backdrop;
            }
            Action::BackdropDim(dim) => self.saved.backdrop_dim = usable_backdrop_dim(dim),
            Action::BackdropBlur(blur) => {
                self.saved.backdrop_blur = blur;
                if let Backdrop::Image(path) = self.saved.backdrop.clone() {
                    self.load_backdrop_image(path, blur);
                }
            }
            Action::BackdropAnimate(animate) => self.saved.backdrop_animate = animate,
            Action::HomeRegion(region) => {
                self.saved.home_region = region.clone();
                self.yt.set_region(&region);
                self.home_parts.clear();
                self.home_cached = None;
                self.ledger.forget(&Route::Home);
                if *self.route() == Route::Home {
                    self.ensure(&Route::Home);
                }
            }
            Action::PickBackdropImage => self.pick_backdrop_image(),
            Action::OpenWallpaperSearch => {
                self.wallpapers.open = true;
                self.wallpapers.focus_input = true;
                if self.wallpapers.results.is_empty() && !self.wallpapers.loading {
                    let query = self.wallpapers.query.clone();
                    let categories = self.wallpapers.active_categories;
                    let genre = self.wallpapers.active_genre;
                    self.start_wallpaper_search(query, categories, genre, 1);
                } else if !self.wallpapers.loading {
                    let missing: Vec<WallpaperHit> = self
                        .wallpapers
                        .results
                        .iter()
                        .filter(|hit| !self.wallpapers.thumbs.contains_key(&hit.id))
                        .cloned()
                        .collect();
                    if !missing.is_empty() {
                        let gallery_id = self.wallpapers.gallery_gen.load(Relaxed);
                        self.spawn_wallpaper_thumbs(gallery_id, missing);
                    }
                }
            }
            Action::CloseWallpaperSearch => {
                self.wallpapers.open = false;
                self.wallpapers.loading = false;
                self.wallpapers.applying = None;
                self.wallpapers.request_id = self.wallpapers.request_id.wrapping_add(1);
                self.wallpapers.gallery_gen.fetch_add(1, Relaxed);
                // Keep cached thumbs in memory so reopening the gallery renders instantly.
            }
            Action::SearchWallpapers {
                query,
                categories,
                genre,
                page,
            } => self.start_wallpaper_search(query, categories, genre, page),
            Action::ApplyWallpaper(hit) => self.apply_wallpaper(hit),
        }
    }

    fn start_wallpaper_search(&mut self, query: String, categories: &'static str, genre: &'static str, page: u32) {
        let same_search = self.wallpapers.query == query
            && self.wallpapers.active_categories == categories
            && self.wallpapers.active_genre == genre
            && page > 1;
        self.wallpapers.query = query.clone();
        self.wallpapers.active_categories = categories;
        self.wallpapers.active_genre = genre;
        self.wallpapers.page = page.max(1);
        self.wallpapers.loading = true;
        self.wallpapers.error = None;
        if !same_search {
            self.wallpapers.results.clear();
            self.wallpapers.thumbs.clear();
            self.wallpapers.gallery_gen.fetch_add(1, Relaxed);
        }
        self.wallpapers.request_id = self.wallpapers.request_id.wrapping_add(1);
        let request_id = self.wallpapers.request_id;
        let gallery_id = self.wallpapers.gallery_gen.load(Relaxed);
        let gallery_gen = self.wallpapers.gallery_gen.clone();
        let url = wallhaven_search_url(&query, categories, self.wallpapers.page);
        let sender = self.sender.clone();
        self.background(move |_| {
            let agent = wallpaper_agent();
            let outcome = fetch_wallhaven_results(&agent, &url);
            let thumbs = outcome.as_ref().ok().map(|(hits, _)| hits.clone());
            let _ = sender.send(Event::WallpapersFound(request_id, outcome));
            wake::wake();
            if let Some(hits) = thumbs
                && gallery_gen.load(Relaxed) == gallery_id
            {
                download_wallpaper_thumbs(&sender, &agent, gallery_id, &gallery_gen, &hits);
            }
            None
        });
    }

    fn spawn_wallpaper_thumbs(&self, gallery_id: u64, hits: Vec<WallpaperHit>) {
        let sender = self.sender.clone();
        let gallery_gen = self.wallpapers.gallery_gen.clone();
        self.background(move |_| {
            let agent = wallpaper_agent();
            download_wallpaper_thumbs(&sender, &agent, gallery_id, &gallery_gen, &hits);
            None
        });
    }

    fn apply_wallpaper(&mut self, hit: WallpaperHit) {
        if !is_safe_wallhaven_url(&hit.full_url) || !hit.id.chars().all(|ch| ch.is_ascii_alphanumeric()) {
            self.notify("Invalid wallpaper URL.");
            return;
        }
        let Some(cache_dir) = eframe::storage_dir(crate::app_id()).map(|dir| dir.join("cache")) else {
            self.notify("Could not open cache folder.");
            return;
        };
        let request_id = self.wallpapers.request_id;
        // Online wallpapers apply sharp by default so they never look muddy.
        let blur = false;
        let id = hit.id.clone();
        let resolution = hit.resolution.clone();
        self.wallpapers.applying = Some(hit.id.clone());
        self.background(move |_| {
            let outcome = (|| -> Result<egui::ColorImage, String> {
                let agent = wallpaper_agent();
                let bytes = fetch_limited(&agent, &hit.full_url, WALLPAPER_FILE_LIMIT)?;
                std::fs::create_dir_all(&cache_dir).map_err(|err| err.to_string())?;
                let ext = wallpaper_ext(&hit.full_url);
                let target = cache_dir.join(format!("{WALLPAPER_CACHE_PREFIX}.{ext}"));
                let path = target.to_string_lossy().into_owned();
                if let Ok(entries) = std::fs::read_dir(&cache_dir) {
                    for entry in entries.flatten() {
                        let name = entry.file_name().to_string_lossy().into_owned();
                        if name.starts_with(WALLPAPER_CACHE_PREFIX) && entry.path() != target {
                            let _ = std::fs::remove_file(entry.path());
                        }
                    }
                }
                image::load_from_memory(&bytes).map_err(|_| "Corrupt image".to_owned())?;
                std::fs::write(&target, &bytes).map_err(|err| err.to_string())?;
                read_backdrop_image(&path, blur).ok_or_else(|| "Could not resize wallpaper".to_owned())
            })();
            let ext = wallpaper_ext(&hit.full_url);
            let path = cache_dir
                .join(format!("{WALLPAPER_CACHE_PREFIX}.{ext}"))
                .to_string_lossy()
                .into_owned();
            Some(Event::WallpaperApplied(request_id, id, resolution, path, blur, outcome))
        });
    }

    fn load_backdrop_image(&self, path: String, blur: bool) {
        self.background(move |_| {
            let loaded = read_backdrop_frames(&path, blur);
            Some(Event::BackdropLoaded(path, blur, loaded))
        });
    }

    fn pick_backdrop_image(&self) {
        #[cfg(windows)]
        self.background(move |_| {
            use std::os::windows::process::CommandExt;
            let script = "Add-Type -AssemblyName System.Windows.Forms; $d = New-Object System.Windows.Forms.OpenFileDialog; $d.Filter = 'Images & GIF|*.png;*.jpg;*.jpeg;*.webp;*.gif'; if ($d.ShowDialog() -eq 'OK') { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8; [Console]::Write($d.FileName) }";
            let output = std::process::Command::new("powershell")
                .args(["-NoProfile", "-STA", "-Command", script])
                .creation_flags(0x0800_0000)
                .output()
                .ok()?;
            let path = String::from_utf8_lossy(&output.stdout).trim().to_owned();
            (!path.is_empty()).then_some(Event::BackdropPicked(path))
        });
    }
}

pub fn usable_backdrop_dim(dim: f32) -> f32 {
    if dim.is_nan() {
        BACKDROP_DIM_DEFAULT
    } else {
        dim.clamp(BACKDROP_DIM_MIN, BACKDROP_DIM_MAX)
    }
}

fn read_backdrop_frames(path: &str, blur: bool) -> Option<Vec<(egui::ColorImage, u32)>> {
    let meta = std::fs::metadata(path).ok()?;
    if !meta.is_file() || meta.len() > BACKDROP_MAX_FILE_BYTES {
        return None;
    }
    if path.to_ascii_lowercase().ends_with(".gif") {
        let bytes = std::fs::read(path).ok()?;
        let decoder = image::codecs::gif::GifDecoder::new(std::io::Cursor::new(&bytes)).ok()?;
        let mut out = Vec::new();
        for frame in image::AnimationDecoder::into_frames(decoder).take(BACKDROP_GIF_MAX_FRAMES) {
            let Ok(frame) = frame else { break };
            let (numer, denom) = frame.delay().numer_denom_ms();
            let delay_ms = if denom == 0 { 80 } else { (numer / denom).clamp(25, 1000) };
            let dyn_img = image::DynamicImage::ImageRgba8(frame.into_buffer());
            let target = if blur { BACKDROP_BLUR_PX } else { BACKDROP_GIF_MAX_SIDE };
            let resized = if dyn_img.width().max(dyn_img.height()) > target {
                dyn_img.resize(target, target, image::imageops::FilterType::Triangle)
            } else {
                dyn_img
            };
            let rgba = resized.to_rgba8();
            out.push((
                egui::ColorImage::from_rgba_unmultiplied([rgba.width() as usize, rgba.height() as usize], rgba.as_raw()),
                delay_ms,
            ));
        }
        if !out.is_empty() {
            return Some(out);
        }
    }
    read_backdrop_image(path, blur).map(|img| vec![(img, 0)])
}

fn downscale_blur(src: &egui::ColorImage) -> egui::ColorImage {
    let [sw, sh] = src.size;
    if sw == 0 || sh == 0 {
        return egui::ColorImage::filled([1, 1], egui::Color32::from_rgb(20, 20, 22));
    }
    let tw = 96usize.min(sw);
    let th = ((sh * tw) / sw).clamp(24, 96).min(sh);
    let mut grid = vec![[0u32; 3]; tw * th];
    let step_x = (sw / tw / 4).max(1);
    let step_y = (sh / th / 4).max(1);
    for ty in 0..th {
        let y0 = ty * sh / th;
        let y1 = ((ty + 1) * sh / th).max(y0 + 1).min(sh);
        for tx in 0..tw {
            let x0 = tx * sw / tw;
            let x1 = ((tx + 1) * sw / tw).max(x0 + 1).min(sw);
            let (mut r, mut g, mut b, mut count) = (0u32, 0u32, 0u32, 0u32);
            let mut y = y0;
            while y < y1 {
                let mut x = x0;
                while x < x1 {
                    let px = src.pixels[y * sw + x];
                    r += px.r() as u32;
                    g += px.g() as u32;
                    b += px.b() as u32;
                    count += 1;
                    x += step_x;
                }
                y += step_y;
            }
            let c = count.max(1);
            grid[ty * tw + tx] = [r / c, g / c, b / c];
        }
    }
    // Two separable 3-tap box passes turn bilinear upscale into soft frosted bokeh.
    let mut temp = vec![[0u32; 3]; tw * th];
    for _ in 0..2 {
        for y in 0..th {
            for x in 0..tw {
                let xl = x.saturating_sub(1);
                let xr = (x + 1).min(tw - 1);
                let [a, b, c] = [grid[y * tw + xl], grid[y * tw + x], grid[y * tw + xr]];
                temp[y * tw + x] = [
                    (a[0] + b[0] * 2 + c[0]) / 4,
                    (a[1] + b[1] * 2 + c[1]) / 4,
                    (a[2] + b[2] * 2 + c[2]) / 4,
                ];
            }
        }
        for y in 0..th {
            let yu = y.saturating_sub(1);
            let yd = (y + 1).min(th - 1);
            for x in 0..tw {
                let [a, b, c] = [temp[yu * tw + x], temp[y * tw + x], temp[yd * tw + x]];
                grid[y * tw + x] = [
                    (a[0] + b[0] * 2 + c[0]) / 4,
                    (a[1] + b[1] * 2 + c[1]) / 4,
                    (a[2] + b[2] * 2 + c[2]) / 4,
                ];
            }
        }
    }
    let pixels = grid
        .into_iter()
        .map(|[r, g, b]| egui::Color32::from_rgb(r as u8, g as u8, b as u8))
        .collect();
    egui::ColorImage {
        size: [tw, th],
        source_size: egui::vec2(tw as f32, th as f32),
        pixels,
    }
}

fn sample_backdrop_tint(image: &egui::ColorImage) -> egui::Color32 {
    let (mut r_sum, mut g_sum, mut b_sum, mut weight_sum) = (0.0f32, 0.0f32, 0.0f32, 0.0f32);
    for px in &image.pixels {
        let r = px.r() as f32 / 255.0;
        let g = px.g() as f32 / 255.0;
        let b = px.b() as f32 / 255.0;
        let max = r.max(g).max(b);
        let min = r.min(g).min(b);
        if max < 0.10 || min > 0.94 {
            continue;
        }
        let sat = if max > 0.0 { (max - min) / max } else { 0.0 };
        let weight = (0.35 + sat * 1.6) * (0.4 + max * 0.6);
        r_sum += r * weight;
        g_sum += g * weight;
        b_sum += b * weight;
        weight_sum += weight;
    }
    if weight_sum <= 0.001 {
        return egui::Color32::from_rgb(28, 28, 32);
    }
    let avg = |sum: f32| ((sum / weight_sum).clamp(0.0, 1.0) * 255.0).round() as u8;
    egui::Color32::from_rgb(avg(r_sum), avg(g_sum), avg(b_sum))
}

fn read_backdrop_image(path: &str, blur: bool) -> Option<egui::ColorImage> {
    let meta = std::fs::metadata(path).ok()?;
    if !meta.is_file() || meta.len() > BACKDROP_MAX_FILE_BYTES {
        return None;
    }
    let bytes = std::fs::read(path).ok()?;
    let decoded = image::load_from_memory(&bytes).ok()?;
    let target = if blur { BACKDROP_BLUR_PX } else { BACKDROP_FULL_PX };
    let resized = if decoded.width().max(decoded.height()) > target {
        let filter = if blur {
            image::imageops::FilterType::Triangle
        } else {
            image::imageops::FilterType::CatmullRom
        };
        decoded.resize(target, target, filter)
    } else {
        decoded
    };
    let rgba = resized.to_rgba8();
    Some(egui::ColorImage::from_rgba_unmultiplied(
        [rgba.width() as usize, rgba.height() as usize],
        rgba.as_raw(),
    ))
}

fn wallpaper_agent() -> ureq::Agent {
    static AGENT: std::sync::OnceLock<ureq::Agent> = std::sync::OnceLock::new();
    AGENT
        .get_or_init(|| {
            ureq::AgentBuilder::new()
                .timeout_connect(Duration::from_secs(5))
                .timeout_read(Duration::from_secs(8))
                .timeout(Duration::from_secs(10))
                .user_agent("tubefast/0.14.1")
                .build()
        })
        .clone()
}

fn is_safe_wallhaven_url(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else {
        return false;
    };
    let host = rest.split('/').next().unwrap_or("");
    matches!(host, "wallhaven.cc" | "w.wallhaven.cc" | "th.wallhaven.cc")
}

fn wallpaper_ext(url: &str) -> &'static str {
    let lower = url.to_ascii_lowercase();
    if lower.ends_with(".png") {
        "png"
    } else if lower.ends_with(".webp") {
        "webp"
    } else {
        "jpg"
    }
}

fn percent_encode_query(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    for byte in raw.trim().bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => out.push(byte as char),
            b' ' => out.push_str("%20"),
            other => out.push_str(&format!("%{other:02X}")),
        }
    }
    out
}

pub fn wallhaven_search_url(query: &str, categories: &str, page: u32) -> String {
    let encoded = percent_encode_query(query);
    let cats = if categories.len() == 3 && categories.bytes().all(|b| b == b'0' || b == b'1') {
        categories
    } else {
        "111"
    };
    let sorting = if encoded.is_empty() {
        "sorting=toplist&topRange=1M"
    } else {
        "sorting=relevance"
    };
    format!(
        "https://wallhaven.cc/api/v1/search?q={encoded}&categories={cats}&purity=100&atleast=1280x720&ratios=16x9,16x10&{sorting}&page={}",
        page.max(1)
    )
}

fn fetch_limited(agent: &ureq::Agent, url: &str, limit: u64) -> Result<Vec<u8>, String> {
    if !is_safe_wallhaven_url(url) {
        return Err("Blocked URL host".to_owned());
    }
    let response = agent
        .get(url)
        .set("Referer", "https://wallhaven.cc/")
        .set("Accept", "*/*")
        .call()
        .map_err(|err| err.to_string())?;
    let mut buf = Vec::new();
    std::io::Read::read_to_end(&mut std::io::Read::take(response.into_reader(), limit + 1), &mut buf).map_err(|err| err.to_string())?;
    if buf.len() as u64 > limit {
        return Err(format!("File too large (max {} MB)", limit / (1024 * 1024)));
    }
    Ok(buf)
}

fn fetch_wallhaven_results(agent: &ureq::Agent, url: &str) -> Result<(Vec<WallpaperHit>, u32), String> {
    let bytes = fetch_limited(agent, url, WALLPAPER_JSON_LIMIT)?;
    let parsed: serde_json::Value = serde_json::from_slice(&bytes).map_err(|err| err.to_string())?;
    let last_page = parsed.pointer("/meta/last_page").and_then(serde_json::Value::as_u64).unwrap_or(1) as u32;
    let hits = parsed
        .get("data")
        .and_then(serde_json::Value::as_array)
        .into_iter()
        .flatten()
        .filter_map(|item| {
            let id = item.get("id")?.as_str()?.to_owned();
            let thumb_url = item
                .pointer("/thumbs/large")
                .or_else(|| item.pointer("/thumbs/small"))?
                .as_str()?
                .to_owned();
            let full_url = item.get("path")?.as_str()?.to_owned();
            let resolution = item.get("resolution").and_then(serde_json::Value::as_str).unwrap_or("").to_owned();
            if !is_safe_wallhaven_url(&thumb_url) || !is_safe_wallhaven_url(&full_url) {
                return None;
            }
            Some(WallpaperHit {
                id,
                thumb_url,
                full_url,
                resolution,
            })
        })
        .take(WALLPAPER_PAGE_LIMIT)
        .collect();
    Ok((hits, last_page.max(1)))
}

fn download_wallpaper_thumbs(
    sender: &Sender<Event>,
    agent: &ureq::Agent,
    gallery_id: u64,
    gallery_gen: &std::sync::atomic::AtomicU64,
    hits: &[WallpaperHit],
) {
    use std::sync::atomic::{AtomicUsize, Ordering};
    if hits.is_empty() {
        return;
    }
    let next = AtomicUsize::new(0);
    let workers = hits.len().min(4);
    std::thread::scope(|scope| {
        for _ in 0..workers {
            let next = &next;
            scope.spawn(move || {
                loop {
                    if gallery_gen.load(Ordering::Relaxed) != gallery_id {
                        break;
                    }
                    let idx = next.fetch_add(1, Ordering::Relaxed);
                    let Some(hit) = hits.get(idx) else { break };
                    let mut fetched = fetch_limited(agent, &hit.thumb_url, WALLPAPER_THUMB_LIMIT);
                    if fetched.is_err() && gallery_gen.load(Ordering::Relaxed) == gallery_id {
                        std::thread::sleep(Duration::from_millis(250));
                        if gallery_gen.load(Ordering::Relaxed) == gallery_id {
                            fetched = fetch_limited(agent, &hit.thumb_url, WALLPAPER_THUMB_LIMIT);
                        }
                    }
                    if gallery_gen.load(Ordering::Relaxed) != gallery_id {
                        break;
                    }
                    if let Ok(bytes) = fetched
                        && let Some(image) = decode_wallpaper_thumb(&bytes)
                    {
                        if sender.send(Event::WallpaperThumb(gallery_id, hit.id.clone(), image)).is_err() {
                            break;
                        }
                        wake::wake();
                    }
                }
            });
        }
    });
}

fn decode_wallpaper_thumb(bytes: &[u8]) -> Option<egui::ColorImage> {
    let decoded = image::load_from_memory(bytes).ok()?;
    let resized = if decoded.width().max(decoded.height()) > 320 {
        decoded.resize(320, 320, image::imageops::FilterType::Triangle)
    } else {
        decoded
    };
    let rgba = resized.to_rgba8();
    Some(egui::ColorImage::from_rgba_unmultiplied(
        [rgba.width() as usize, rgba.height() as usize],
        rgba.as_raw(),
    ))
}

#[cfg(all(unix, not(target_os = "macos")))]
impl App {
    pub fn parking(&self) -> bool {
        self.parking
    }

    fn start_parking(&mut self) {
        self.parking = true;
        wake::point_at_parked();
    }

    fn let_go_of_the_window(&mut self) {
        self.art = Art::idle();
        self.ctx = egui::Context::default();
        self.set_recording(None);
        self.overlay_open &= hotkeys::layer_overlay();
        self.fitted = None;
    }

    pub fn attach(&mut self, cc: &eframe::CreationContext<'_>) {
        ui::install(&cc.egui_ctx);
        cc.egui_ctx.options_mut(|options| options.zoom_with_keyboard = false);
        self.ctx = cc.egui_ctx.clone();
        self.zoom_immediate = true;
        wake::point_at_window(self.ctx.clone());
        self.art = Art::new(wake::wake, self.yt.agent.clone(), self.disk.clone());
        self.title_bar = ui::TitleBar::new(cc);
        self.window = tray::window_of(cc);
        self.geometry = cc.storage.and_then(|storage| storage.get_string(WINDOW_KEY));
        self.parking = false;
        self.fresh_window = true;
    }

    pub fn step_unseen(&mut self) -> (bool, bool) {
        let playback = self.playback.clone();
        let mut playback = playback.lock().unwrap();
        self.sync(&mut playback);
        self.drain(&mut playback);
        let layered = hotkeys::layer_overlay();
        let shown = layered && self.saved.overlay && self.overlay_open;
        let actions = if layered { ui::layer_overlay(self, shown) } else { Vec::new() };
        for action in actions {
            self.apply(action, &mut playback);
        }
        self.sync(&mut playback);
        drop(playback);
        self.look_up_covers();
        self.publish_presence();
        (self.playing() || self.player.loading(), shown)
    }

    pub fn keep_state(&mut self) {
        self.collect_saved();
        if let Some(files) = crate::parked::Files::of_profile() {
            files.write_state(&self.saved);
        }
    }

    pub fn finish_unseen(&mut self) {
        self.keep_state();
        self.saver.finish();
        if let Some(program) = &self.restart {
            update::restart(program, &crate::profile_arguments());
        }
    }
}

impl eframe::App for App {
    fn clear_color(&self, _: &egui::Visuals) -> [f32; 4] {
        if cfg!(windows) {
            egui::Color32::from_rgba_unmultiplied(8, 10, 14, 72).to_normalized_gamma_f32()
        } else {
            egui::Color32::TRANSPARENT.to_normalized_gamma_f32()
        }
    }

    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        #[cfg(feature = "capture")]
        if let Some(capture) = &mut self.capture {
            capture.begin_update();
            if !self.first_update_seen {
                self.first_update_seen = true;
                crate::phase("first update begins");
            }
        }
        wake::frame_drawn();
        #[cfg(all(unix, not(target_os = "macos")))]
        if std::mem::take(&mut self.fresh_window) {
            tray::present_new_window(ctx);
        }
        if ctx.input(|input| input.viewport().close_requested()) {
            match tray::on_close_request(self.tray.is_some()) {
                Closing::Quit => {}
                Closing::Hide => {
                    ctx.send_viewport_cmd(egui::ViewportCommand::CancelClose);
                    if let Some(tray) = &self.tray {
                        tray.hide();
                    }
                }
                Closing::Park => {
                    #[cfg(all(unix, not(target_os = "macos")))]
                    self.start_parking();
                }
            }
        } else if cfg!(all(unix, not(target_os = "macos"))) && tray::quitting() {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
        }
        let (size, minimized, focused, monitor, resizable, native) = ctx.input(|input| {
            let viewport = input.viewport();
            (
                input.content_rect().size(),
                viewport.minimized == Some(true),
                viewport.focused != Some(false),
                viewport.monitor_size,
                viewport.maximized != Some(true) && viewport.fullscreen != Some(true),
                viewport.native_pixels_per_point,
            )
        });
        self.native_pixels = native;
        let zoom_settled = ctx.zoom_factor() == self.sized_for_zoom;
        if !zoom_settled {
            self.sized_for_zoom = ctx.zoom_factor();
            self.fitted = None;
            ctx.send_viewport_cmd(egui::ViewportCommand::MinInnerSize(WINDOW_MIN.into()));
        }
        if zoom_settled
            && let Some(monitor) = monitor
            && native.is_some()
        {
            let pixels = ctx.pixels_per_point();
            self.monitor_fit = Some(crate::scale::largest_fit((monitor.x * pixels, monitor.y * pixels)));
        }
        let wanted_zoom = self.ui_scale().zip(native).map(|(absolute, native)| absolute / native);
        if let Some(scale) = wanted_zoom
            && ctx.zoom_factor() != scale
        {
            let since = self
                .zoom_pending
                .filter(|(held, _)| *held == scale)
                .map_or(Instant::now(), |(_, since)| since);
            if self.zoom_immediate || since.elapsed() > Duration::from_millis(300) {
                self.zoom_immediate = false;
                ctx.set_zoom_factor(scale);
                self.zoom_pending = None;
            } else {
                ctx.request_repaint_after(Duration::from_millis(60));
                self.zoom_pending = Some((scale, since));
            }
        } else {
            self.zoom_pending = None;
        }
        if zoom_settled {
            self.keep_window_on_screen(ctx, size, monitor, minimized, resizable);
        }
        self.art.begin_frame(ctx);
        let playback = self.playback.clone();
        let mut playback = playback.lock().unwrap();
        self.sync(&mut playback);
        if let Some(after) = self.drain(&mut playback) {
            ctx.request_repaint_after(after);
        }
        if !self.listen.is_host()
            && let Some(seek_to) = self.listen.pending_seek_ms
            && self.player.duration_ms() > 0
        {
            let dur = self.player.duration_ms();
            playback.player.seek(seek_to.min(dur.saturating_sub(1000)));
            self.listen.pending_seek_ms = None;
            self.listen.last_seek_sync = Some(Instant::now());
            self.listen.sync_status = "Synced · ±0.0s".to_owned();
        }
        if self.listen.state.is_some() && !self.listen.busy && self.last_listen_poll.elapsed() >= Duration::from_secs(2) {
            if self.listen.is_host() && !self.quiz_hiding_track() {
                let maybe_push = self.maybe_host_sync_cmd(&playback);
                if let Some((cmd, extra)) = maybe_push {
                    self.last_listen_poll = Instant::now();
                    self.push_host_control(cmd, extra);
                } else if let Some(state) = &self.listen.state {
                    let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                    self.listen.busy = true;
                    self.last_listen_poll = Instant::now();
                    let (yt, sender) = (self.yt.clone(), self.sender.clone());
                    std::thread::spawn(move || {
                        let _ = sender.send(Event::ListenSynced(listen::fetch_state(&yt.agent, &server, &code)));
                        wake::wake();
                    });
                }
            } else if let Some(state) = &self.listen.state {
                let (server, code) = (self.listen.server_url.clone(), state.code.clone());
                self.listen.busy = true;
                self.last_listen_poll = Instant::now();
                let (yt, sender) = (self.yt.clone(), self.sender.clone());
                std::thread::spawn(move || {
                    let _ = sender.send(Event::ListenSynced(listen::fetch_state(&yt.agent, &server, &code)));
                    wake::wake();
                });
            }
            ctx.request_repaint_after(Duration::from_secs(2));
        }
        let mut actions = if self.record(ctx) { Vec::new() } else { self.shortcuts(ctx) };
        actions.extend(ui::draw(self, ctx));
        actions.extend(ui::overlay(self, ctx));
        for action in actions {
            self.apply(action, &mut playback);
        }
        self.sync(&mut playback);
        #[cfg(feature = "capture")]
        if let Some(mut capture) = self.capture.take() {
            capture.end_update(self, ctx, &mut playback);
            self.capture = Some(capture);
            if !self.first_update_ended {
                self.first_update_ended = true;
                crate::phase("first update ends");
            }
            if !self.home_phase_seen && !self.home_parts.is_empty() {
                self.home_phase_seen = true;
                crate::phase("first frame with home content");
            }
        }
        drop(playback);
        self.look_up_covers();
        self.look_up_lyrics();
        self.look_up_translation();
        if !minimized && (self.playing() || self.player.loading()) {
            let lyrics_active = self.saved.lyrics_open && (self.expanded || self.queue_shown());
            let tick = if !focused {
                IDLE_TICK
            } else if lyrics_active {
                LYRICS_TICK
            } else {
                PROGRESS_TICK
            };
            ctx.request_repaint_after(tick);
        }
        if !minimized && let Some(after) = self.sleep.next_label_change(Instant::now()) {
            ctx.request_repaint_after(after);
        }
        self.publish_presence();
    }

    #[cfg(feature = "capture")]
    fn raw_input_hook(&mut self, _ctx: &egui::Context, raw_input: &mut egui::RawInput) {
        if let Some(capture) = &mut self.capture {
            raw_input.events.extend(capture.take_events());
        }
    }

    fn on_exit(&mut self, _gl: Option<&eframe::glow::Context>) {
        #[cfg(all(unix, not(target_os = "macos")))]
        let used_again = self.parking;
        #[cfg(not(all(unix, not(target_os = "macos"))))]
        let used_again = false;
        self.saver.settle(used_again);
        tray::release_activation();
        #[cfg(all(unix, not(target_os = "macos")))]
        if self.parking {
            self.let_go_of_the_window();
        }
        if let Some(program) = &self.restart {
            update::restart(program, &crate::profile_arguments());
        }
    }

    fn save(&mut self, storage: &mut dyn eframe::Storage) {
        let minimized = self.ctx.input(|input| input.viewport().minimized == Some(true));
        match (&self.geometry, minimized) {
            (Some(geometry), true) => storage.set_string(WINDOW_KEY, geometry.clone()),
            (_, true) => {}
            (_, false) => self.geometry = storage.get_string(WINDOW_KEY),
        }
        self.collect_saved();
        eframe::set_value(storage, eframe::APP_KEY, &self.saved);
        #[cfg(all(unix, not(target_os = "macos")))]
        crate::parked::forget_superseded();
    }
}

#[cfg(all(unix, not(target_os = "macos")))]
fn starting_state(cc: &eframe::CreationContext<'_>) -> Saved {
    crate::parked::recover(stored_state(cc))
}

fn stored_state(cc: &eframe::CreationContext<'_>) -> Option<Saved> {
    let storage = cc.storage?;
    let state = eframe::get_value(storage, eframe::APP_KEY);
    if state.is_none()
        && let Some(raw) = storage.get_string(eframe::APP_KEY)
    {
        update::keep_unreadable_state(&raw);
    }
    state
}

#[cfg(not(all(unix, not(target_os = "macos"))))]
fn starting_state(cc: &eframe::CreationContext<'_>) -> Saved {
    stored_state(cc).unwrap_or_default()
}

impl Drop for App {
    fn drop(&mut self) {
        tray::release_activation();
    }
}

fn link_discord(sender: &Sender<Event>) -> Discord {
    let sender = sender.clone();
    Discord::start(move |linked| {
        let _ = sender.send(Event::Discord(linked));
        wake::wake();
    })
}

fn overlay_after_toggle(enabled: bool, open: bool) -> bool {
    enabled && !open
}

pub fn usable_queue_width(width: f32) -> f32 {
    if width.is_nan() {
        QUEUE_WIDTH_DEFAULT
    } else {
        width.clamp(QUEUE_WIDTH_MIN, QUEUE_WIDTH_MAX)
    }
}

pub fn usable_opacity(opacity: f32) -> f32 {
    if opacity.is_nan() {
        OVERLAY_OPACITY_DEFAULT
    } else {
        opacity.clamp(OVERLAY_OPACITY_MIN, 1.0)
    }
}

fn toggle(list: &mut Vec<Item>, item: Item) {
    match list.iter().position(|existing| existing.key() == item.key()) {
        Some(at) => drop(list.remove(at)),
        None => list.insert(0, item),
    }
}

fn release_notes(text: &str) -> Vec<String> {
    text.lines()
        .map(|line| line.trim().trim_start_matches(['-', '*']).trim())
        .filter(|line| !line.is_empty() && !line.starts_with('#'))
        .map(str::to_owned)
        .collect()
}

fn room_track_to_item(t: &listen::RoomTrack) -> Item {
    Item {
        title: t.title.clone(),
        subtitle: t.artist.clone(),
        extra: String::new(),
        duration: if t.duration_ms > 0 {
            let secs = t.duration_ms / 1000;
            format!("{}:{:02}", secs / 60, secs % 60)
        } else {
            String::new()
        },
        thumb: t.thumb.clone(),
        video_id: t.video_id.clone(),
        browse_id: String::new(),
        artist_id: String::new(),
        album_id: String::new(),
        is_artist: false,
        artists: Vec::new(),
    }
}

fn public_sections(parts: &[(usize, Vec<Section>)]) -> Vec<Section> {
    parts
        .iter()
        .filter(|(order, _)| *order >= FIRST_PUBLIC_ORDER)
        .flat_map(|(_, sections)| sections.iter().cloned())
        .collect()
}

fn settle_section(page: &mut Page, at: usize, target: &Target, items: Vec<Item>) {
    if let Some(section) = page.sections.get_mut(at).filter(|section| section.all.as_ref() == Some(target)) {
        section.all = None;
        if !items.is_empty() {
            section.brief = Some(section.items.len());
            section.items = items;
        }
    }
}

#[cfg(test)]
impl App {
    fn offline(saved: Saved, disk: Option<Arc<Store>>) -> Self {
        let mut client = Client::new(String::new());
        client.agent = ureq::AgentBuilder::new()
            .resolver(|_: &str| -> std::io::Result<Vec<std::net::SocketAddr>> {
                loop {
                    std::thread::park();
                }
            })
            .build();
        let yt = Arc::new(client);
        let (signals, _) = mpsc::channel();
        let player = Player::new(yt.clone(), || {});
        let status = player.status();
        let playback = Arc::new(Mutex::new(Playback::new(player, yt.clone(), signals, &saved)));
        let (sender, events) = mpsc::channel();
        let ctx = egui::Context::default();
        Self {
            #[cfg(feature = "capture")]
            capture: None,
            #[cfg(feature = "capture")]
            first_update_seen: false,
            #[cfg(feature = "capture")]
            first_update_ended: false,
            #[cfg(feature = "capture")]
            home_phase_seen: false,
            title_bar: ui::TitleBar::new(&eframe::CreationContext::_new_kittest(ctx.clone())),
            custom_backdrop: None,
            custom_backdrop_blurred: None,
            custom_backdrop_gif: None,
            custom_backdrop_tint: None,
            wallpapers: WallpaperBrowser::default(),
            ctx,
            yt,
            events,
            sender,
            autoplay: None,
            home_parts: Vec::new(),
            home_cached: None,
            public_home_epoch: None,
            disk,
            ledger: Ledger::new(),
            searches: SearchGate::new(),
            stale_results: None,
            saver: auth::Saver::new(),
            geometry: None,
            cancel_sign_in: Arc::default(),
            restoring_account: false,
            cover_queue: Vec::new(),
            cover_tried: HashSet::new(),
            fetching_all: HashSet::new(),
            cover_lookups: 0,
            media: None,
            discord: None,
            hotkeys: None,
            tray: None,
            window: 0,
            fitted: None,
            native_pixels: None,
            zoom_pending: None,
            zoom_immediate: true,
            sized_for_zoom: 1.0,
            monitor_fit: None,
            replaced: None,
            growing: None,
            playback,
            synced: 0,
            sleep: Sleep::Off,
            sign_in: None,
            folder_editor: None,
            tag_editor: None,
            sidebar_filter: String::new(),
            sidebar_search_open: false,
            sidebar_search_focus: false,
            sidebar_kind: None,
            library_tab: LibraryTab::All,
            library_filter: String::new(),
            library_tag: None,
            library_folder: None,
            catalog: Arc::new(Catalog::with_cache(&[], &[], &[])),
            library_loaded: Vec::new(),
            library: Vec::new(),
            accounts: Vec::new(),
            player: status,
            art: Art::idle(),
            history: vec![Route::Home],
            at: 0,
            pages: HashMap::new(),
            query: String::new(),
            typed: None,
            focus_search: false,
            search_history_open: false,
            search_suggestions: Vec::new(),
            search_cursor: None,
            search_filter: SearchFilter::All,
            suggest_query: String::new(),
            expanded: false,
            lyrics: None,
            translation: None,
            translation_key: String::new(),
            translation_draft: String::new(),
            translations: HashMap::new(),
            saved,
            notice: None,
            update: None,
            updating: false,
            update_checking: false,
            update_status: format!("On v{VERSION}."),
            updates_unread: false,
            update_banner_dismissed: false,
            installed_notes: Vec::new(),
            beta_supported: false,
            discord_linked: None,
            hotkey_taken: Vec::new(),
            recording: None,
            overlay_open: false,
            overlay_origin: None,
            overlay_snapping: false,
            queue_forced: false,
            sound_bypass: false,
            eq_preset_name: String::new(),
            sleep_clock_open: false,
            lyrics_fullscreen: false,
            settings_category: SettingsCategory::All,
            settings_query: String::new(),
            backup_path: String::new(),
            backup_status: String::new(),
            import_path: String::new(),
            import_status: String::new(),
            quiz: QuizState::default(),
            listen: ListenSession::new(DEFAULT_RELAY_URL.to_owned(), "Test".to_owned()),
            last_listen_poll: Instant::now(),
            #[cfg(all(unix, not(target_os = "macos")))]
            layer_overlay: std::cell::OnceCell::new(),
            notes: Vec::new(),
            restart: None,
            #[cfg(all(unix, not(target_os = "macos")))]
            parking: false,
            #[cfg(all(unix, not(target_os = "macos")))]
            fresh_window: false,
        }
    }

    fn deliver(&mut self, event: Event) {
        let _ = self.sender.send(event);
        let playback = self.playback.clone();
        self.drain(&mut playback.lock().unwrap());
    }

    fn act(&mut self, action: Action) {
        let playback = self.playback.clone();
        self.apply(action, &mut playback.lock().unwrap());
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::ytm::Layout;

    const SIGNED_IN_COOKIE: &str = "SAPISID=test";

    fn store(name: &str) -> Arc<Store> {
        let folder = std::env::temp_dir().join(format!("tubefast-app-test-{}-{name}", std::process::id()));
        let _ = std::fs::remove_dir_all(&folder);
        Store::in_folder_for_tests(&folder)
    }

    fn named(title: &str) -> Item {
        Item {
            title: title.into(),
            video_id: title.into(),
            subtitle: title.into(),
            ..Item::default()
        }
    }

    fn shelf(title: &str) -> Section {
        Section {
            title: title.into(),
            layout: Layout::Compact,
            items: vec![named("song")],
            all: None,
            brief: None,
        }
    }

    fn home_titles(app: &App) -> Vec<String> {
        match app.pages.get(&Route::Home) {
            Some(Load::Ready(page)) => page.sections.iter().map(|section| section.title.clone()).collect(),
            _ => Vec::new(),
        }
    }

    fn finish_home(app: &mut App, title: &str) {
        let ticket = app.ledger.current(&Route::Home).unwrap();
        app.deliver(Event::Part(ticket, FIRST_PUBLIC_ORDER, vec![shelf(title)]));
        app.deliver(Event::Page(Route::Home, ticket, Ok(Box::default())));
        app.saver.drain();
    }

    fn settle_typing(app: &mut App, text: &str) {
        app.query = text.into();
        app.typed = Instant::now().checked_sub(SEARCH_DEBOUNCE);
        assert!(app.typed.is_some());
        let playback = app.playback.clone();
        app.drain(&mut playback.lock().unwrap());
    }

    #[test]
    fn shared_links_open_what_they_were_copied_from() {
        let song = Item {
            video_id: "dQw4w9WgXcQ".into(),
            ..Item::default()
        };
        let link = share_link(&song);
        assert_eq!(submitted(Route::Search(link.clone())), Route::Search(link));
        assert_eq!(
            submitted(Route::Search("https://youtu.be/dQw4w9WgXcQ?si=x".into())),
            Route::Search(share_link(&song))
        );
        for id in ["VLPLabc", "MPREb_abc123", "UCuAXFkgsw1L7xaCfnd5JJOw"] {
            let page = Item {
                browse_id: id.into(),
                ..Item::default()
            };
            assert_eq!(submitted(Route::Search(share_link(&page))), Route::Browse(id.into()));
        }
        let artist = Item {
            artist_id: "UCuAXFkgsw1L7xaCfnd5JJOw".into(),
            ..Item::default()
        };
        assert_eq!(
            submitted(Route::Search(share_link(&artist))),
            Route::Browse(artist.artist_id.clone())
        );
        assert_eq!(submitted(Route::Search("daft punk".into())), Route::Search("daft punk".into()));
    }

    #[test]
    fn a_pasted_link_waits_for_enter() {
        let mut app = App::offline(Saved::default(), None);
        settle_typing(&mut app, "https://music.youtube.com/playlist?list=PLabc");
        assert!(app.typed.is_none());
        assert!(*app.route() == Route::Home);

        app.act(Action::Go(Route::Search(app.query.clone())));
        assert!(*app.route() == Route::Browse("VLPLabc".into()));

        settle_typing(&mut app, "daft punk");
        assert!(*app.route() == Route::Search("daft punk".into()));
    }

    #[test]
    fn search_history_dedupes_caps_and_skips_links() {
        let mut app = App::offline(Saved::default(), None);
        app.act(Action::SubmitSearch("https://youtu.be/dQw4w9WgXcQ".into()));
        app.act(Action::SubmitSearch("a".into()));
        assert!(app.saved.search_history.is_empty());

        app.act(Action::SubmitSearch("The Shade Remix".into()));
        app.act(Action::SubmitSearch("daniel caesar".into()));
        app.act(Action::SubmitSearch("the shade remix".into()));
        assert_eq!(app.saved.search_history, ["the shade remix", "daniel caesar"]);

        for i in 0..15 {
            app.act(Action::SubmitSearch(format!("lagu {i}")));
        }
        assert_eq!(app.saved.search_history.len(), SEARCH_HISTORY_LIMIT);
        assert_eq!(app.saved.search_history[0], "lagu 14");

        app.act(Action::RemoveSearchHistory("LAGU 14".into()));
        assert_eq!(app.saved.search_history[0], "lagu 13");
        app.act(Action::ClearSearchHistory);
        assert!(app.saved.search_history.is_empty());
    }

    #[test]
    fn a_linked_song_that_arrives_late_neither_plays_nor_takes_over() {
        let mut app = App::offline(Saved::default(), None);
        app.act(Action::Go(Route::Search("https://youtu.be/dQw4w9WgXcQ".into())));
        let linked = app.route().clone();
        let ticket = app.ledger.current(&linked).unwrap();
        app.act(Action::Go(Route::Liked));

        let page = Page {
            sections: vec![shelf("From your link")],
            ..Page::default()
        };
        app.deliver(Event::Page(linked.clone(), ticket, Ok(Box::new(page))));

        assert!(*app.route() == Route::Liked);
        assert!(app.now_playing().is_none());
        assert!(matches!(app.pages.get(&linked), Some(Load::Ready(_))));
    }

    #[test]
    fn reloading_a_search_that_waits_its_turn_still_loads_it() {
        let mut app = App::offline(Saved::default(), None);
        let [first, second, third] = ["a", "b", "c"].map(|query| Route::Search(query.into()));
        for route in [&first, &second, &third] {
            app.go(route.clone());
        }
        app.act(Action::Reload);

        let ticket = app.ledger.current(&first).unwrap();
        app.deliver(Event::Page(first, ticket, Ok(Box::default())));

        assert!(matches!(app.pages.get(&third), Some(Load::Loading)));
        assert!(app.ledger.current(&third).is_some());
    }

    #[test]
    fn clearing_history_drops_what_was_built_from_it_and_undo_brings_it_back() {
        let saved = Saved {
            recent: vec![named("Seed")],
            ..Saved::default()
        };
        let mut app = App::offline(saved, None);
        app.ensure(&Route::Home);
        let old = app.ledger.current(&Route::Home).unwrap();
        app.deliver(Event::Part(old, 0, vec![shelf("More like Seed")]));
        assert_eq!(home_titles(&app), ["More like Seed"]);

        app.act(Action::ClearHistory);
        app.deliver(Event::Part(old, 0, vec![shelf("More like Seed")]));

        assert!(home_titles(&app).is_empty());
        assert_ne!(app.ledger.current(&Route::Home), Some(old));
        assert!(matches!(app.pages.get(&Route::Home), Some(Load::Loading)));

        let cleared = app.ledger.current(&Route::Home).unwrap();
        app.act(Action::RestoreHistory(vec![named("Seed")]));

        assert_eq!(app.saved.recent.len(), 1);
        assert_ne!(app.ledger.current(&Route::Home), Some(cleared));
    }

    #[test]
    fn a_home_asked_for_while_signed_in_never_reaches_the_disk() {
        let disk = store("expired-home");
        let mut app = App::offline(Saved::default(), Some(disk.clone()));
        app.yt.set_session(Some(SIGNED_IN_COOKIE.into()));
        app.ensure(&Route::Home);
        app.yt.set_session(None);

        finish_home(&mut app, "Your mixes");

        assert!(disk.read_home().is_none());
    }

    #[test]
    fn a_home_asked_for_while_signed_out_is_kept_on_disk() {
        let disk = store("public-home");
        let mut app = App::offline(Saved::default(), Some(disk.clone()));
        app.ensure(&Route::Home);

        finish_home(&mut app, "Quick picks");

        assert_eq!(disk.read_home().unwrap()[0].title, "Quick picks");
    }

    #[test]
    fn an_older_library_reload_never_overwrites_a_newer_one() {
        let mut app = App::offline(Saved::default(), None);
        app.yt.set_session(Some(SIGNED_IN_COOKIE.into()));
        app.load_library();
        let older = app.ledger.current(&Route::Library).unwrap();
        app.load_library();
        let newer = app.ledger.current(&Route::Library).unwrap();

        app.deliver(Event::Liked(newer, vec![named("new")]));
        app.deliver(Event::Liked(older, vec![named("old")]));

        assert_eq!(app.saved.liked[0].title, "new");
    }

    #[test]
    fn a_like_rejected_for_the_previous_account_leaves_the_next_one_alone() {
        let mut app = App::offline(Saved::default(), None);
        app.yt.set_session(Some(SIGNED_IN_COOKIE.into()));
        let first_account = app.ledger.session();
        app.act(Action::SwitchAccount(Account {
            name: "second".into(),
            photo: String::new(),
            page: "2".into(),
        }));

        app.deliver(Event::LikeRejected(first_account, named("song"), "Like not saved.".into()));

        assert!(app.saved.liked.is_empty());
        let current = app.ledger.session();
        app.deliver(Event::LikeRejected(current, named("song"), "Like not saved.".into()));
        assert_eq!(app.saved.liked.len(), 1);
    }

    #[test]
    fn only_public_home_sections_are_kept_for_the_disk() {
        let section = |title: &str| Section {
            title: title.into(),
            layout: Layout::Compact,
            items: Vec::new(),
            all: None,
            brief: None,
        };
        let parts = vec![
            (0, vec![section("More like Seed")]),
            (2, vec![section("More like Other")]),
            (FIRST_PUBLIC_ORDER, vec![section("Explore")]),
            (FIRST_PUBLIC_ORDER + 100, vec![section("Quick picks")]),
        ];

        let titles: Vec<String> = public_sections(&parts).into_iter().map(|section| section.title).collect();

        assert_eq!(titles, ["Explore", "Quick picks"]);
    }

    #[test]
    fn full_list_replaces_only_its_own_section_and_failure_keeps_items() {
        let song = |title: &str| Item {
            title: title.into(),
            ..Item::default()
        };
        let target = Target {
            browse_id: "VLOLAK".into(),
            params: String::new(),
        };
        let section = |title: &str| Section {
            title: title.into(),
            layout: Layout::Tracks,
            items: vec![song("shown")],
            all: Some(target.clone()),
            brief: None,
        };
        let mut page = Page {
            sections: vec![section("Songs"), section("Albums")],
            ..Page::default()
        };
        let moved = Target {
            browse_id: "MPAD".into(),
            params: "x".into(),
        };
        settle_section(&mut page, 1, &moved, vec![song("a")]);
        assert_eq!(page.sections[1].items.len(), 1);
        assert!(page.sections[1].all.is_some());
        settle_section(&mut page, 1, &target, vec![song("a"), song("b")]);
        assert_eq!(page.sections[1].items.len(), 2);
        assert_eq!(page.sections[1].brief, Some(1));
        assert!(page.sections[1].all.is_none());
        assert_eq!(page.sections[0].items.len(), 1);
        assert!(page.sections[0].all.is_some());
        settle_section(&mut page, 0, &target, Vec::new());
        assert_eq!(page.sections[0].items.len(), 1);
        assert_eq!(page.sections[0].brief, None);
        assert!(page.sections[0].all.is_none());
    }

    #[test]
    fn old_saves_show_every_overlay_part() {
        let saved: Saved = serde_json::from_str(r#"{"volume":0.5,"overlay":true}"#).unwrap();
        assert!(saved.overlay_controls && saved.overlay_next_up);
        let saved: Saved = serde_json::from_str(r#"{"overlay_controls":false}"#).unwrap();
        assert!(!saved.overlay_controls && saved.overlay_next_up);
    }

    #[test]
    fn old_saves_get_default_sidebar_layout() {
        let saved: Saved = serde_json::from_str(r#"{"volume":0.5}"#).unwrap();
        assert_eq!(saved.sidebar.mode, SidebarMode::Pinned);
        assert!(saved.sidebar.show_liked && saved.sidebar.show_recent);
        assert!(!saved.sidebar.collapsed && !saved.sidebar.compact);
    }

    #[test]
    fn a_save_from_before_the_sidebar_work_migrates_to_the_view_the_user_had() {
        let mut saved: Saved = serde_json::from_str(r#"{"volume":0.5,"account":{"name":"A","photo":"","page":""}}"#).unwrap();
        saved.sidebar.migrate(&saved.pinned, true);
        assert_eq!(saved.sidebar.mode, SidebarMode::All);
        assert!(saved.sidebar.migrated);
        let reloaded: Saved = serde_json::from_str(&serde_json::to_string(&saved).unwrap()).unwrap();
        assert_eq!(reloaded.sidebar.mode, SidebarMode::All);
        assert!(reloaded.sidebar.migrated);
    }

    #[test]
    fn an_unknown_sidebar_value_does_not_reset_the_rest_of_the_save() {
        let saved: Saved = serde_json::from_str(r#"{"volume":0.5,"overlay":true,"sidebar":{"mode":"Sideways","compact":true}}"#).unwrap();
        assert_eq!(saved.volume, 0.5);
        assert!(saved.overlay);
        assert_eq!(saved.sidebar.mode, SidebarMode::Pinned);
        assert!(saved.sidebar.compact);
    }

    #[test]
    fn an_old_save_opens_the_now_playing_panel_at_its_default_width() {
        let saved: Saved = serde_json::from_str(r#"{"volume":0.5}"#).unwrap();
        assert!(saved.queue_open);
        assert_eq!(saved.queue_width, QUEUE_WIDTH_DEFAULT);
    }

    #[test]
    fn the_now_playing_panel_state_round_trips_and_its_width_stays_in_bounds() {
        let saved = Saved {
            queue_open: false,
            queue_width: 400.0,
            ..Saved::default()
        };
        let back: Saved = serde_json::from_str(&serde_json::to_string(&saved).unwrap()).unwrap();
        assert!(!back.queue_open);
        assert_eq!(back.queue_width, 400.0);
        assert_eq!(usable_queue_width(f32::NAN), QUEUE_WIDTH_DEFAULT);
        assert_eq!(usable_queue_width(10.0), QUEUE_WIDTH_MIN);
        assert_eq!(usable_queue_width(9000.0), QUEUE_WIDTH_MAX);
    }

    #[test]
    fn the_overlay_only_opens_when_enabled() {
        assert!(!overlay_after_toggle(false, false));
        assert!(overlay_after_toggle(true, false));
        assert!(!overlay_after_toggle(true, true));
        assert!(!overlay_after_toggle(false, true));
    }

    #[test]
    fn broken_opacity_falls_back_into_range() {
        assert_eq!(usable_opacity(f32::NAN), OVERLAY_OPACITY_DEFAULT);
        assert_eq!(usable_opacity(-4.0), OVERLAY_OPACITY_MIN);
        assert_eq!(usable_opacity(7.0), 1.0);
        assert_eq!(usable_opacity(f32::INFINITY), 1.0);
        assert_eq!(usable_opacity(0.5), 0.5);
    }

    #[test]
    fn wallhaven_url_encodes_query_and_validates_categories_and_hosts() {
        let url = wallhaven_search_url("cyber punk!", "010", 0);
        assert!(url.contains("q=cyber%20punk%21"));
        assert!(url.contains("categories=010"));
        assert!(url.contains("purity=100"));
        assert!(url.contains("sorting=relevance"));
        assert!(url.ends_with("&page=1"));
        assert!(wallhaven_search_url("", "bad", 2).contains("categories=111"));
        assert!(wallhaven_search_url("", "111", 2).contains("sorting=toplist"));
        assert!(is_safe_wallhaven_url("https://w.wallhaven.cc/full/ab/wallhaven-ab.jpg"));
        assert!(!is_safe_wallhaven_url("http://w.wallhaven.cc/full/ab.jpg"));
        assert!(!is_safe_wallhaven_url("https://evil.example/a.jpg"));
    }

    #[test]
    fn old_saves_default_to_artwork_backdrop_and_clamp_dim() {
        let saved: Saved = serde_json::from_str(r#"{"volume":0.5}"#).unwrap();
        assert_eq!(saved.backdrop, Backdrop::Artwork);
        assert!(saved.backdrop_blur);
        assert_eq!(saved.backdrop_dim, BACKDROP_DIM_DEFAULT);
        assert_eq!(usable_backdrop_dim(f32::NAN), BACKDROP_DIM_DEFAULT);
        assert_eq!(usable_backdrop_dim(0.0), BACKDROP_DIM_MIN);
        assert_eq!(usable_backdrop_dim(2.0), BACKDROP_DIM_MAX);
    }

    #[test]
    fn reads_release_notes_as_plain_lines() {
        let notes = release_notes("# 0.7.2\n\n- Faster search\n* Lyrics stay in sync\n   \n");
        assert_eq!(notes, ["Faster search", "Lyrics stay in sync"]);
    }

    #[derive(Default)]
    struct MemoryStorage(HashMap<String, String>);

    impl eframe::Storage for MemoryStorage {
        fn get_string(&self, key: &str) -> Option<String> {
            self.0.get(key).cloned()
        }

        fn set_string(&mut self, key: &str, value: String) {
            self.0.insert(key.to_owned(), value);
        }

        fn flush(&mut self) {}
    }

    fn stored(ron: &str) -> MemoryStorage {
        let mut storage = MemoryStorage::default();
        eframe::Storage::set_string(&mut storage, eframe::APP_KEY, ron.to_owned());
        storage
    }

    #[test]
    fn a_save_from_a_newer_build_with_extra_fields_still_loads() {
        let storage = stored("(volume: 0.25, shuffle: true, a_setting_from_the_future: 7, beta_updates: true)");
        let saved: Saved = eframe::get_value(&storage, eframe::APP_KEY).unwrap();
        assert_eq!((saved.volume, saved.shuffle, saved.beta_updates), (0.25, true, true));
    }

    #[test]
    fn a_save_from_before_beta_updates_loads_with_them_off() {
        let storage = stored("(volume: 0.25)");
        let saved: Saved = eframe::get_value(&storage, eframe::APP_KEY).unwrap();
        assert!(!saved.beta_updates);
    }

    #[test]
    fn saved_state_roundtrips_ron_tuples_and_migrates_legacy_eq_bands() {
        let mut storage = MemoryStorage::default();
        let mut original = Saved::default();
        original.volume = 0.42;
        original.eq_preset = EqPreset::Custom;
        original.custom_eq_gains = [1.0, 2.0, -1.0, 0.0, 0.5, 1.5, 2.5, 1.0, 0.0, -0.5];
        original.eq_low_shelf_db = 3.0;
        original.saved_eq_presets.push(crate::player::SavedEqPreset {
            name: "TWS".to_owned(),
            gains: original.custom_eq_gains,
            low_shelf_db: 3.0,
            low_shelf_hz: 100.0,
            high_shelf_db: -1.0,
            high_shelf_hz: 8000.0,
            preamp_trim_db: 0.5,
        });
        eframe::set_value(&mut storage, eframe::APP_KEY, &original);
        let loaded: Saved = eframe::get_value(&storage, eframe::APP_KEY).expect("Saved RON roundtrip must succeed");
        assert_eq!(loaded.volume, 0.42);
        assert_eq!(loaded.custom_eq_gains, original.custom_eq_gains);
        assert_eq!(loaded.saved_eq_presets.len(), 1);
        assert_eq!(loaded.saved_eq_presets[0].name, "TWS");

        let legacy7 = stored("(volume:0.35,custom_eq_gains:(2.0,1.0,-1.0,0.0,1.0,2.0,3.0))");
        let loaded7: Saved = eframe::get_value(&legacy7, eframe::APP_KEY).expect("7-band RON tuple must migrate");
        assert_eq!(loaded7.volume, 0.35);
        assert!((loaded7.custom_eq_gains[0] - 2.0).abs() < 0.01 && (loaded7.custom_eq_gains[9] - 3.0).abs() < 0.01);

        let seq_style = stored("(volume:0.55,custom_eq_gains:[1.0,2.0,3.0])");
        let loaded_seq: Saved = eframe::get_value(&seq_style, eframe::APP_KEY).expect("RON seq must migrate");
        assert_eq!(loaded_seq.volume, 0.55);
        assert!((loaded_seq.custom_eq_gains[0] - 1.0).abs() < 0.01 && (loaded_seq.custom_eq_gains[9] - 3.0).abs() < 0.01);
    }

    #[test]
    fn an_unreadable_save_is_reported_as_unreadable_instead_of_empty() {
        let storage = stored("(volume: not_a_number");
        assert!(eframe::get_value::<Saved>(&storage, eframe::APP_KEY).is_none());
        assert!(eframe::Storage::get_string(&storage, eframe::APP_KEY).is_some());
    }

    #[test]
    fn sample_backdrop_tint_tracks_warm_images_and_falls_back_when_blank() {
        let warm = egui::ColorImage::filled([4, 4], egui::Color32::from_rgb(168, 140, 92));
        let tinted = sample_backdrop_tint(&warm);
        assert!(tinted.r() > tinted.b() && tinted.g() > tinted.b());
        let dark = egui::ColorImage::filled([4, 4], egui::Color32::BLACK);
        assert_eq!(sample_backdrop_tint(&dark), egui::Color32::from_rgb(28, 28, 32));
    }
}
