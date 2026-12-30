use crate::app::{
    Action, App, BACKDROP_DIM_MAX, BACKDROP_DIM_MIN, Backdrop, Covers, Load, LyricStyle, OVERLAY_OPACITY_MIN, QUEUE_WIDTH_DEFAULT,
    Repeat, Route, SearchFilter, Words, usable_backdrop_dim, usable_opacity,
};
use crate::art::Art;
use crate::discord::Headline;
use crate::features::{self, AccentTheme, QUIZ_SECONDS, SettingsCategory};
use crate::hotkeys::{self, Command};
use crate::library::{
    Catalog, DropTarget, FOLDER_COLORS, Folder, ItemKind, LibrarySort, LibraryTab, LibraryView, SIDEBAR_WIDTH_DEFAULT, SidebarMode,
    SidebarSlot,
};
#[cfg(all(unix, not(target_os = "macos")))]
use crate::overlay_wayland;
use crate::playback::{Sleep, SleepChoice};
use crate::player::{EqPreset, SoundStyle};
use crate::scale;
use crate::ytm::{Item, Layout, Section};
use crate::{APP_NAME, VERSION};
use eframe::egui::ecolor::Hsva;
use eframe::egui::epaint::{RectShape, Shadow};
use eframe::egui::style::ScrollStyle;
use eframe::egui::text::{CCursor, LayoutJob, TextWrapping};
use eframe::egui::{
    self, Align, Align2, Color32, CornerRadius, FontData, FontDefinitions, FontFamily, FontId, Frame, Galley, Id, Key, Margin, Pos2, Rect,
    Response, RichText, Sense, Shape, Stroke, StrokeKind, TextStyle, Ui, UiBuilder, Vec2, WidgetInfo, WidgetType, pos2, vec2,
};
use egui_phosphor::regular as icon;
use std::ops::Range;
use std::sync::{Arc, LazyLock};
use std::time::{Duration, Instant};

const DIMMED_RESULTS: f32 = 0.45;
const BASE: Color32 = rgb(0x111112);
const PANEL: Color32 = rgb(0x0B0B0C);
const RAISED: Color32 = rgb(0x1C1C1E);
const TEXT: Color32 = rgb(0xF5F2EE);
const MUTED: Color32 = Color32::from_rgba_premultiplied(210, 210, 212, 212);
const FAINT: Color32 = Color32::from_rgba_premultiplied(178, 178, 180, 178);
const ACCENT: Color32 = rgb(0xEEEEF0);
const ON_ACCENT: Color32 = rgb(0x121214);
const FLOATING: Color32 = rgb(0x1E1E20);
const DISC: Color32 = rgb(0x080809);
const VINYL: Color32 = rgb(0x161618);
const BAR_SURFACE: Color32 = rgb(0x121214);
const GLASS_BASE: Color32 = glass(14, 14, 16, 36);
const GLASS_PANEL: Color32 = glass(28, 28, 30, 62);
const GLASS_BAR: Color32 = glass(24, 24, 26, 86);
const GLASS_STICKY: Color32 = glass(26, 26, 28, 148);
const GLASS_CARD: Color32 = glass(255, 255, 255, 20);
const GLASS_CONTROL: Color32 = glass(255, 255, 255, 28);
const GLASS_MODAL: Color32 = glass(42, 42, 46, 156);
const GLASS_OVERLAY: Color32 = glass(34, 34, 38, 140);
const GLASS_EDGE: Color32 = Color32::from_rgba_premultiplied(84, 84, 88, 78);
const GLASS_RIM: Color32 = Color32::from_rgba_premultiplied(128, 128, 134, 118);
const ISLAND_RADIUS: f32 = 20.0;
const DOCK_RADIUS: f32 = 24.0;
const SMOOTH_SCROLL_DAMPING: f32 = 10.0;
const SMOOTH_SCROLL_GAIN: f32 = 1.20;
const SMOOTH_SCROLL_EPS: f32 = 0.35;
const SCRUB_INSET: f32 = 26.0;
const FOLDER_PALETTE: [Color32; FOLDER_COLORS] = [MUTED, ACCENT, rgb(0xE8B949), rgb(0x4EC286), rgb(0x5A9CF8), rgb(0xB383F5)];

const HEADING_GAP: f32 = 5.0;
const TEXT_OPTICAL_LIFT: f32 = 0.04;
const SIDEBAR_CHIP_INSET: f32 = 14.0;
const SIDEBAR_CHIP_PAD: f32 = 7.0;
const SIDEBAR_CHIP_GAP: f32 = 5.0;
const SIDEBAR_CHIP_PAD_TIGHT: f32 = 4.0;
const SIDEBAR_CHIP_GAP_TIGHT: f32 = 3.0;
const LIBRARY_TAB_PADDING: f32 = 13.0;
const SIDEBAR_ITEM_ROW: f32 = 52.0;
const SIDEBAR_COMPACT_ROW: f32 = 36.0;
const SIDEBAR_FOLDER_ROW: f32 = 38.0;
const SIDEBAR_FOLDER_COMPACT_ROW: f32 = 34.0;
const QUEUE_ROOM: f32 = 804.0;
const QUEUE_DISMISSED: &str = "queue-dismissed";
const PANEL_TOGGLE_TOP: f32 = 36.0;
const PANEL_TOGGLE_INSET: f32 = 30.0;
const PANEL_TOGGLE_SIDE: f32 = 40.0;
const RAIL_BRAND_HEIGHT: f32 = 66.0;
const RAIL_GROUP_GAP: f32 = 18.0;
const BAR_HEIGHT: f32 = 86.0;
const DOCK_ART: f32 = 52.0;
const HEADER_HEIGHT: f32 = 56.0;
const ACCOUNT_HEIGHT: f32 = 68.0;
const UPDATE_HEIGHT: f32 = 50.0;
const NOTES_WIDTH: f32 = 268.0;
const TOPBAR_HEIGHT: f32 = 2.0 * PANEL_TOGGLE_TOP;
const HERO_ART: f32 = 216.0;
const HERO_TOP: f32 = 24.0;
const HERO_RECORD: f32 = 34.0;
const HERO_RECORD_ROOM: f32 = 620.0;
const BAR_ART: f32 = 56.0;
const BAR_MARGIN: f32 = 20.0;
const VOLUME_WIDTH: f32 = 86.0;
const VOLUME_STEP: f32 = 0.05;
const SEEK_STEP_MS: i64 = 5_000;
const PLAYHEAD: Vec2 = vec2(3.0, 11.0);
const PLAYHEAD_HELD: f32 = 13.0;
const NAV_GROUP: usize = 2;
const NAV_GROUP_GAP: f32 = 8.0;
const NAV_GLIDE: f32 = 0.14;
const SHELF_SLOT: f32 = 60.0;
const SHELF_SLEEVE: f32 = 40.0;
const ROW_HEIGHT: f32 = 56.0;
const ROW_RADIUS: f32 = 8.0;
const ART_RADIUS: f32 = 6.0;
const RECORD_PEEK: f32 = 12.0;
const RECORD_SHARE: f32 = 0.47;
const HEADLINE_MIN: f32 = 30.0;
const HEADLINE_STEP: f32 = 6.0;
const HEADLINE_KERNING_SLACK: f32 = 0.95;
const SPREAD_RADIUS: u8 = 14;
const SPREAD_FADE: f32 = 0.75;
const SPREAD_TITLE_OVERLAP: f32 = 0.22;
const SPREAD_LINE_OVERLAP: f32 = 0.04;
const PILL_HEIGHT: f32 = 42.0;
const SEARCH_WIDTH: f32 = 560.0;
const SEARCH_CLEARANCE: f32 = PANEL_TOGGLE_INSET + PANEL_TOGGLE_SIDE + 58.0;
const CARD_MIN: f32 = 186.0;
const CARD_GAP: f32 = 22.0;
const CARD_TEXT: f32 = 62.0;
const COMPACT_MIN: f32 = 380.0;
const COMPACT_ROWS: usize = 3;
const PAGE_MARGIN: i8 = 32;
const HOVER_TIME: f32 = 0.1;
const MENU_WIDTH: f32 = 248.0;
const SLEEP_MINUTES: [u64; 4] = [15, 30, 45, 60];
const BAR_CENTER_CLEARANCE: f32 = 132.0;
const QUEUE_ROW: f32 = 52.0;
const QUEUE_ART: f32 = 96.0;
const STICKY_HEIGHT: f32 = 60.0;
const STAGE_ART: f32 = 512.0;
const STAGE_LUMINANCE: f32 = 0.045;
const WASH_LUMINANCE: f32 = 0.055;
const AMBIENT_LUMINANCE: f32 = 0.05;
#[cfg(test)]
const SIDE_LUMINANCE: f32 = 0.025;
const PRESS_SCALE: f32 = 0.96;
const PRESS_IN: f32 = 0.07;
const PRESS_OUT: f32 = 0.12;
const LYRIC_SIZE: f32 = 24.0;
const LYRIC_DIM: f32 = 0.5;
const LYRIC_FADE: f32 = 64.0;
const PAGE_FADE: f64 = 0.12;
const SETTINGS_WIDTH: f32 = 860.0;
const SETTING_ROW: f32 = 48.0;
const HOTKEY_ROW: f32 = 56.0;
const STATUS_ROW: f32 = 26.0;
const SECTION_GAP: f32 = 32.0;
const HOME_SECTION_GAP: f32 = 38.0;
const HOME_CARD_GAP: f32 = 18.0;
const HOME_COMPACT_ROW: f32 = 68.0;
const HOME_COMPACT_ART: f32 = 52.0;
const CONTINUE_ART: f32 = 88.0;
const CONTINUE_HEIGHT: f32 = 120.0;
const CONTINUE_WIDTH: f32 = 560.0;
const OVERLAY_TITLE: &str = "Dropfast overlay";
const OVERLAY_CLOSE_DIM: f32 = 0.22;
pub const OVERLAY_WIDTH: f32 = 340.0;
const OVERLAY_HOME: [f32; 2] = [24.0, 24.0];
const OVERLAY_ROWS: usize = 4;
const OVERLAY_ROW: f32 = 48.0;
const OVERLAY_PAD: f32 = 14.0;
const OVERLAY_ART: f32 = 56.0;
const SLIDER_WIDTH: f32 = 160.0;
const CARD_PAD: f32 = 6.0;
const CARD_RADIUS: f32 = 12.0;

const fn rgb(hex: u32) -> Color32 {
    Color32::from_rgb((hex >> 16) as u8, (hex >> 8) as u8, hex as u8)
}

const fn glass(r: u8, g: u8, b: u8, a: u8) -> Color32 {
    Color32::from_rgba_premultiplied(
        ((r as u16 * a as u16 + 127) / 255) as u8,
        ((g as u16 * a as u16 + 127) / 255) as u8,
        ((b as u16 * a as u16 + 127) / 255) as u8,
        a,
    )
}

fn veil(opacity: f32) -> Color32 {
    Color32::from_white_alpha((opacity.clamp(0.0, 1.0) * 255.0) as u8)
}

fn shade(opacity: f32) -> Color32 {
    Color32::from_black_alpha((opacity.clamp(0.0, 1.0) * 255.0) as u8)
}

fn glass_circle(painter: &egui::Painter, center: Pos2, radius: f32, fill: Color32) {
    let rect = Rect::from_center_size(center, Vec2::splat(radius * 2.0));
    painter.add(
        Shadow {
            offset: [0, 4],
            blur: 14,
            spread: 0,
            color: shade(0.20),
        }
        .as_shape(rect, radius),
    );
    painter.circle_filled(center, radius, fill);
    painter.circle_stroke(center, radius - 1.5, Stroke::new(2.5, veil(0.05)));
    painter.circle_stroke(center, radius + 0.5, Stroke::new(1.0, shade(0.18)));
    painter.circle_stroke(center, radius - 0.5, Stroke::new(1.0, veil(0.24)));
}

fn card_hovered(ui: &Ui, rect: Rect, response: &Response) -> bool {
    if response.hovered() {
        return true;
    }
    let visible = rect.intersect(ui.clip_rect());
    ui.input(|i| i.pointer.hover_pos())
        .is_some_and(|pos| visible.contains(pos) && ui.ctx().layer_id_at(pos) == Some(ui.layer_id()))
}

fn glass_pane(painter: &egui::Painter, rect: Rect, radius: f32, fill: Color32, hover: f32) {
    painter.rect_filled(rect, radius, fill);
    painter.rect_filled(rect, radius, veil(0.03 + 0.03 * hover));
    painter.rect_stroke(rect, radius, Stroke::new(1.0, veil(0.16 + 0.10 * hover)), StrokeKind::Inside);
}

fn backdrop_tint(app: &App, ctx: &egui::Context) -> Color32 {
    match &app.saved.backdrop {
        Backdrop::Aurora => rgb(0x1E5660),
        Backdrop::Ocean => rgb(0x184266),
        Backdrop::Rose => rgb(0x582842),
        Backdrop::Graphite => rgb(0x202024),
        Backdrop::Image(path) => app
            .custom_backdrop_tint
            .filter(|_| {
                app.custom_backdrop.as_ref().is_some_and(|(p, _, _)| p == path)
                    || app.custom_backdrop_gif.as_ref().is_some_and(|(p, _)| p == path)
            })
            .unwrap_or_else(|| rgb(0x1E1E22)),
        Backdrop::Artwork => liquid_backdrop_cover(app)
            .and_then(|cover| app.art.get(ctx, cover, 1.0).map(|picture| picture.tint))
            .unwrap_or_else(|| rgb(0x1E1E22)),
    }
}

fn smoked_surface_rgb(tint: Color32) -> Color32 {
    let mut hsv = Hsva::from(tint);
    if hsv.s > 0.08 && hsv.v > 0.08 {
        hsv.s = hsv.s.min(0.55);
        hsv.v = hsv.v.max(0.36);
    } else {
        return rgb(0x161619);
    }
    let linear = egui::Rgba::from(Color32::from(hsv));
    let lum = luminance_of(linear).max(0.001);
    let scale = (0.032 / lum).min(1.0);
    let dark = Color32::from(egui::Rgba::from_rgb(
        (linear.r() * scale).min(1.0),
        (linear.g() * scale).min(1.0),
        (linear.b() * scale).min(1.0),
    ));
    rgb(0x121215).lerp_to_gamma(dark, 0.88)
}

fn surface_tint(app: &App, ctx: &egui::Context, opacity: f32) -> Color32 {
    let target = smoked_surface_rgb(backdrop_tint(app, ctx));
    let ch = |i: usize, v: u8| ctx.animate_value_with_time(Id::new(("surface-tint", i)), v as f32, 0.35) as u8;
    let base = Color32::from_rgb(ch(0, target.r()), ch(1, target.g()), ch(2, target.b()));
    glass(base.r(), base.g(), base.b(), (opacity.clamp(0.0, 1.0) * 255.0) as u8)
}

fn glass_card_fill(app: &App, ctx: &egui::Context) -> Color32 {
    let base = surface_tint(app, ctx, 1.0);
    let frosted = base.lerp_to_gamma(Color32::WHITE, 0.045);
    glass(frosted.r(), frosted.g(), frosted.b(), 94)
}

fn glass_pill_fill(app: &App, ctx: &egui::Context) -> Color32 {
    let base = surface_tint(app, ctx, 1.0);
    let frosted = base.lerp_to_gamma(Color32::WHITE, 0.06);
    glass(frosted.r(), frosted.g(), frosted.b(), 116)
}

fn glass_modal_fill(app: &App, ctx: &egui::Context) -> Color32 {
    let base = surface_tint(app, ctx, 1.0);
    let frosted = base.lerp_to_gamma(Color32::WHITE, 0.055);
    glass(frosted.r(), frosted.g(), frosted.b(), 156)
}

fn top_edge_highlight(painter: &egui::Painter, rect: Rect, radius: f32) {
    let inset = radius.max(12.0).min(rect.width() * 0.45);
    painter.hline(
        (rect.left() + inset)..=(rect.right() - inset),
        rect.top() + 1.0,
        Stroke::new(1.0_f32, veil(0.32)),
    );
    painter.hline(
        (rect.left() + inset)..=(rect.right() - inset),
        rect.bottom() - 1.0,
        Stroke::new(1.0_f32, shade(0.24)),
    );
}

fn accent_color(app: &App, ctx: &egui::Context) -> Color32 {
    match app.saved.accent_theme {
        AccentTheme::Pearl => ACCENT,
        AccentTheme::Cover => liquid_backdrop_cover(app)
            .and_then(|cover| app.art.get(ctx, cover, 1.0).map(|pic| {
                let mut hsv = Hsva::from(pic.tint);
                if hsv.s < 0.12 {
                    return ACCENT;
                }
                hsv.s = hsv.s.clamp(0.24, 0.56);
                hsv.v = hsv.v.max(0.86);
                Color32::from(hsv)
            }))
            .unwrap_or(ACCENT),
        other => rgb(other.hex()),
    }
}

#[derive(Clone, Copy, Default)]
struct SmoothScroll {
    current: f32,
    target: f32,
    last_max: f32,
    rect: Option<Rect>,
}

fn step_smooth_scroll(current: f32, target: f32, dt: f32, damping: f32) -> (f32, bool) {
    let dt = dt.clamp(0.0, 0.05);
    let alpha = 1.0 - (-damping * dt).exp();
    let next = current + (target - current) * alpha;
    if (target - next).abs() < SMOOTH_SCROLL_EPS {
        (target, false)
    } else {
        (next, true)
    }
}

fn smooth_scroll<R>(
    ui: &mut Ui,
    key: Id,
    scroll: egui::ScrollArea,
    add_contents: impl FnOnce(&mut Ui) -> R,
) -> egui::scroll_area::ScrollAreaOutput<R> {
    let mut state = ui.data(|data| data.get_temp::<SmoothScroll>(key)).unwrap_or_default();
    let (wheel_y, dt, hover_pos, ctrl) = ui.input(|input| {
        (
            input.raw_scroll_delta.y,
            input.unstable_dt,
            input.pointer.hover_pos(),
            input.modifiers.ctrl,
        )
    });
    let over_here = state
        .rect
        .zip(hover_pos)
        .is_some_and(|(rect, pos)| rect.contains(pos) && ui.ctx().layer_id_at(pos).is_none_or(|layer| layer == ui.layer_id()));
    let scrolled_input = over_here && !ctrl && wheel_y.abs() > 0.01;
    if scrolled_input {
        state.target = (state.target - wheel_y * SMOOTH_SCROLL_GAIN).clamp(0.0, state.last_max);
    }
    let (next, moving) = step_smooth_scroll(state.current, state.target, dt, SMOOTH_SCROLL_DAMPING);
    state.current = next;
    let output = scroll
        .scroll_source(egui::scroll_area::ScrollSource {
            scroll_bar: true,
            drag: true,
            mouse_wheel: false,
        })
        .vertical_scroll_offset(state.current)
        .show(ui, add_contents);
    let max_scroll = (output.content_size.y - output.inner_rect.height()).max(0.0);
    let actual = output.state.offset.y.clamp(0.0, max_scroll);
    state.last_max = max_scroll;
    state.rect = Some(output.inner_rect);
    if !scrolled_input && (actual - state.current).abs() > 1.5 {
        state.current = actual;
        state.target = actual;
    } else {
        state.current = state.current.clamp(0.0, max_scroll);
        state.target = state.target.clamp(0.0, max_scroll);
    }
    let still_moving = moving && (state.target - state.current).abs() >= SMOOTH_SCROLL_EPS;
    ui.data_mut(|data| data.insert_temp(key, state));
    if still_moving {
        ui.ctx().request_repaint();
    }
    output
}

fn liquid_backdrop_cover(app: &App) -> Option<&str> {
    if let Some(item) = app.now_playing() {
        let cover = app.saved.covers.of(item);
        if !cover.is_empty() {
            return Some(cover);
        }
    }
    let route = app.route();
    let Some(Load::Ready(page)) = app.pages.get(route) else {
        return None;
    };
    if let Some(header) = &page.header
        && !header.thumb.is_empty()
    {
        return Some(header.thumb.as_str());
    }
    page.sections
        .first()
        .and_then(|section| section.items.first())
        .map(|item| app.saved.covers.of(item))
        .filter(|cover| !cover.is_empty())
}

const WALLPAPER_GENRES: [(&str, &str, &str); 10] = [
    ("All", "", "111"),
    ("Anime", "", "010"),
    ("Cyberpunk", "cyberpunk", "111"),
    ("Dark", "dark aesthetic", "111"),
    ("Nature", "nature landscape", "100"),
    ("Minimal", "minimalist", "111"),
    ("Space", "space nebula", "100"),
    ("City", "city night neon", "100"),
    ("Lofi", "lofi", "111"),
    ("Abstract", "abstract", "100"),
];

fn backdrop_label(backdrop: &Backdrop) -> &'static str {
    match backdrop {
        Backdrop::Artwork => "Artwork blur",
        Backdrop::Aurora => "Aurora",
        Backdrop::Ocean => "Ocean",
        Backdrop::Rose => "Rose dusk",
        Backdrop::Graphite => "Graphite glass",
        Backdrop::Image(_) => "Custom image",
    }
}

#[derive(Clone, Default)]
struct TrackTransition {
    track_id: String,
    cover: String,
    prev_cover: String,
    started_at: f64,
}

fn track_transition(ctx: &egui::Context, track_id: &str, cover: &str, duration: f64) -> (f32, Option<String>) {
    let key = Id::new("track-transition");
    let now = ctx.input(|input| input.time);
    let mut state = ctx.data(|data| data.get_temp::<TrackTransition>(key)).unwrap_or_default();
    if state.track_id != track_id {
        if !state.track_id.is_empty() {
            state.prev_cover = state.cover;
            state.started_at = now;
        } else {
            state.started_at = now - duration;
        }
        state.track_id = track_id.to_owned();
        state.cover = cover.to_owned();
        ctx.data_mut(|data| data.insert_temp(key, state.clone()));
    } else if state.cover != cover && !cover.is_empty() {
        state.cover = cover.to_owned();
        ctx.data_mut(|data| data.insert_temp(key, state.clone()));
    }
    let raw = ((now - state.started_at) / duration).clamp(0.0, 1.0) as f32;
    let eased = 1.0 - (1.0 - raw).powi(3);
    if raw < 1.0 {
        ctx.request_repaint();
    }
    let prev = (!state.prev_cover.is_empty() && raw < 1.0).then_some(state.prev_cover);
    (eased, prev)
}

fn play_pulse(ctx: &egui::Context, playing: bool) -> (f32, f32) {
    let key = Id::new("play-pulse");
    let now = ctx.input(|input| input.time);
    let mut state = ctx.data(|data| data.get_temp::<(bool, f64)>(key)).unwrap_or((playing, now - 1.0));
    if state.0 != playing {
        state = (playing, now);
        ctx.data_mut(|data| data.insert_temp(key, state));
    }
    let raw = ((now - state.1) / 0.42).clamp(0.0, 1.0) as f32;
    if raw < 1.0 {
        ctx.request_repaint();
    }
    let ripple = 1.0 - (1.0 - raw).powi(3);
    let pop = (raw * std::f32::consts::PI).sin() * 0.09 * (1.0 - raw * 0.3);
    (if raw < 1.0 { ripple } else { 1.0 }, pop)
}

fn animated_orbs(painter: &egui::Painter, ctx: &egui::Context, rect: Rect, colors: [Color32; 2], animate: bool) {
    let t = if animate && ctx.input(|i| i.focused) {
        ctx.request_repaint_after(Duration::from_millis(80));
        ctx.input(|i| i.time) as f32
    } else {
        0.0
    };
    let clipped = painter.with_clip_rect(rect);
    let r = rect.width().max(rect.height()) * 0.42;
    let p1 = pos2(
        rect.left() + rect.width() * (0.28 + 0.14 * (t * 0.28).sin()),
        rect.top() + rect.height() * (0.34 + 0.14 * (t * 0.22).cos()),
    );
    let p2 = pos2(
        rect.left() + rect.width() * (0.72 + 0.14 * (t * 0.21).cos()),
        rect.top() + rect.height() * (0.64 + 0.14 * (t * 0.30).sin()),
    );
    clipped.circle_filled(p1, r, colors[0].gamma_multiply(0.24));
    clipped.circle_filled(p2, r * 0.85, colors[1].gamma_multiply(0.20));
}

fn breathe_uv(base: Rect, ctx: &egui::Context, animate: bool) -> Rect {
    if !animate || !ctx.input(|i| i.focused) {
        return base;
    }
    ctx.request_repaint_after(Duration::from_millis(80));
    let t = ctx.input(|i| i.time) as f32;
    let inset = 0.015 + 0.015 * (t * 0.24).sin();
    base.shrink2(vec2(base.width() * inset, base.height() * inset))
}

fn paint_liquid_backdrop(app: &App, ctx: &egui::Context) {
    let rect = ctx.content_rect();
    let painter = ctx.layer_painter(egui::LayerId::background());
    let expanded = app.expanded && app.now_playing().is_some();
    let modal_open = app.wallpapers.open || app.sign_in.is_some() || app.folder_editor.is_some() || app.tag_editor.is_some();
    let dim = usable_backdrop_dim(app.saved.backdrop_dim);
    let glaze = |boost: f32| ((dim + boost).clamp(0.04, 0.88) * 255.0) as u8;
    let animate = app.saved.backdrop_animate && !modal_open;
    let ambient_move = animate && app.playing();
    match &app.saved.backdrop {
        Backdrop::Artwork => {
            if let Some(cover) = liquid_backdrop_cover(app) {
                let id = app.now_playing().map_or(cover, |item| item.video_id.as_str());
                let (fade, prev) = track_transition(ctx, id, cover, 0.55);
                let alpha = if expanded { 242.0 } else { 225.0 };
                let uv = breathe_uv(Rect::from_min_max(pos2(0.06, 0.06), pos2(0.94, 0.94)), ctx, ambient_move);
                if let Some(prev_url) = prev
                    && let Some(old_pic) = app.art.get(ctx, &prev_url, 1.0)
                {
                    let mut mesh = egui::Mesh::with_texture(old_pic.id);
                    mesh.add_rect_with_uv(rect, uv, Color32::from_white_alpha((alpha * (1.0 - fade)) as u8));
                    painter.add(Shape::mesh(mesh));
                }
                if let Some(picture) = app.art.get(ctx, cover, 1.0) {
                    let mut mesh = egui::Mesh::with_texture(picture.id);
                    mesh.add_rect_with_uv(rect, uv, Color32::from_white_alpha((alpha * fade) as u8));
                    painter.add(Shape::mesh(mesh));
                }
            }
            gradient(
                &painter,
                rect,
                [
                    glass(14, 14, 16, glaze(-0.06)),
                    glass(16, 16, 18, glaze(-0.02)),
                    glass(10, 10, 12, glaze(0.06)),
                    glass(10, 10, 12, glaze(0.10)),
                ],
            );
        }
        Backdrop::Aurora => {
            gradient(
                &painter,
                rect,
                [
                    glass(18, 78, 86, 238),
                    glass(30, 88, 108, 232),
                    glass(14, 30, 48, 240),
                    glass(78, 56, 40, 232),
                ],
            );
            animated_orbs(&painter, ctx, rect, [rgb(0x28D4B8), rgb(0xE89B54)], ambient_move);
            gradient(
                &painter,
                rect,
                [
                    glass(12, 12, 14, glaze(-0.18)),
                    glass(12, 12, 14, glaze(-0.12)),
                    glass(10, 10, 12, glaze(-0.04)),
                    glass(10, 10, 12, glaze(0.0)),
                ],
            );
        }
        Backdrop::Ocean => {
            gradient(
                &painter,
                rect,
                [
                    glass(16, 56, 104, 238),
                    glass(28, 96, 138, 232),
                    glass(10, 26, 48, 240),
                    glass(18, 66, 92, 232),
                ],
            );
            animated_orbs(&painter, ctx, rect, [rgb(0x3CA4F0), rgb(0x28D8E0)], ambient_move);
            gradient(
                &painter,
                rect,
                [
                    glass(12, 12, 14, glaze(-0.18)),
                    glass(12, 12, 14, glaze(-0.12)),
                    glass(10, 10, 12, glaze(-0.04)),
                    glass(10, 10, 12, glaze(0.0)),
                ],
            );
        }
        Backdrop::Rose => {
            gradient(
                &painter,
                rect,
                [
                    glass(104, 36, 62, 236),
                    glass(76, 44, 84, 232),
                    glass(22, 18, 36, 240),
                    glass(98, 58, 38, 232),
                ],
            );
            animated_orbs(&painter, ctx, rect, [rgb(0xD85A88), rgb(0xE8925C)], ambient_move);
            gradient(
                &painter,
                rect,
                [
                    glass(12, 12, 14, glaze(-0.18)),
                    glass(12, 12, 14, glaze(-0.12)),
                    glass(10, 10, 12, glaze(-0.04)),
                    glass(10, 10, 12, glaze(0.0)),
                ],
            );
        }
        Backdrop::Graphite => {
            gradient(
                &painter,
                rect,
                [
                    glass(32, 32, 34, glaze(-0.16)),
                    glass(26, 26, 28, glaze(-0.12)),
                    glass(16, 16, 18, glaze(-0.04)),
                    glass(20, 20, 22, glaze(-0.02)),
                ],
            );
        }
        Backdrop::Image(path) => {
            if modal_open
                && let Some((cached, blurred)) = &app.custom_backdrop_blurred
                && cached == path
            {
                let mut mesh = egui::Mesh::with_texture(blurred.id());
                let uv = cover_uv(blurred.size_vec2(), rect.size());
                mesh.add_rect_with_uv(rect, uv, Color32::from_white_alpha(245));
                painter.add(Shape::mesh(mesh));
            } else if let Some((cached, frames)) = &app.custom_backdrop_gif
                && cached == path
                && !frames.is_empty()
            {
                let total_ms: u32 = frames.iter().map(|(_, d)| *d).sum::<u32>().max(1);
                let now_ms = if animate && ctx.input(|i| i.focused) {
                    (ctx.input(|i| i.time) * 1000.0) as u32 % total_ms
                } else {
                    0
                };
                let mut acc = 0u32;
                let mut chosen = &frames[0];
                for pair in frames {
                    acc += pair.1;
                    if now_ms < acc {
                        chosen = pair;
                        break;
                    }
                }
                if animate && ctx.input(|i| i.focused) {
                    ctx.request_repaint_after(Duration::from_millis(chosen.1 as u64));
                }
                let mut mesh = egui::Mesh::with_texture(chosen.0.id());
                let uv = cover_uv(chosen.0.size_vec2(), rect.size());
                mesh.add_rect_with_uv(rect, uv, Color32::from_white_alpha(245));
                painter.add(Shape::mesh(mesh));
            } else if let Some((cached, _, texture)) = &app.custom_backdrop
                && cached == path
            {
                let mut mesh = egui::Mesh::with_texture(texture.id());
                let base_uv = if app.saved.backdrop_blur {
                    Rect::from_min_max(pos2(0.04, 0.04), pos2(0.96, 0.96))
                } else {
                    cover_uv(texture.size_vec2(), rect.size())
                };
                let uv = breathe_uv(base_uv, ctx, ambient_move && !app.saved.backdrop_blur);
                mesh.add_rect_with_uv(rect, uv, Color32::from_white_alpha(245));
                painter.add(Shape::mesh(mesh));
            }
            gradient(
                &painter,
                rect,
                [
                    glass(12, 12, 14, glaze(-0.14)),
                    glass(14, 14, 16, glaze(-0.10)),
                    glass(10, 10, 12, glaze(-0.02)),
                    glass(10, 10, 12, glaze(0.04)),
                ],
            );
        }
    }
    gradient(
        &painter,
        rect,
        [veil(0.065), Color32::TRANSPARENT, Color32::TRANSPARENT, veil(0.025)],
    );
}

fn cover_uv(image: Vec2, frame: Vec2) -> Rect {
    if image.x <= 0.0 || image.y <= 0.0 || frame.x <= 0.0 || frame.y <= 0.0 {
        return Rect::from_min_max(Pos2::ZERO, pos2(1.0, 1.0));
    }
    let image_aspect = image.x / image.y;
    let frame_aspect = frame.x / frame.y;
    if image_aspect > frame_aspect {
        let kept = frame_aspect / image_aspect;
        let pad = (1.0 - kept) * 0.5;
        Rect::from_min_max(pos2(pad, 0.0), pos2(1.0 - pad, 1.0))
    } else {
        let kept = image_aspect / frame_aspect;
        let pad = (1.0 - kept) * 0.5;
        Rect::from_min_max(pos2(0.0, pad), pos2(1.0, 1.0 - pad))
    }
}

fn active_backdrop_texture(app: &App) -> Option<(&egui::TextureHandle, bool)> {
    let Backdrop::Image(path) = &app.saved.backdrop else {
        return None;
    };
    if let Some((cached, frames)) = &app.custom_backdrop_gif
        && cached == path
        && let Some((first, _)) = frames.first()
    {
        return Some((first, true));
    }
    if let Some((cached, _, tex)) = &app.custom_backdrop
        && cached == path
    {
        return Some((tex, false));
    }
    None
}

fn active_wallpaper_title(app: &App) -> String {
    if let Some(label) = &app.saved.active_wallpaper_label
        && !label.is_empty()
    {
        return label.split(" · ").next().unwrap_or(label).to_owned();
    }
    if let Backdrop::Image(path) = &app.saved.backdrop
        && let Some(name) = std::path::Path::new(path).file_name()
    {
        return name.to_string_lossy().into_owned();
    }
    "Custom wallpaper".to_owned()
}

fn backdrop_controls(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let size = vec2(ui.available_width(), 34.0);
    if let Backdrop::Image(_) = &app.saved.backdrop {
        let (card, _) = ui.allocate_exact_size(vec2(size.x, 48.0), Sense::hover());
        let thumb = Rect::from_min_size(pos2(card.left() + 6.0, card.top() + 6.0), vec2(64.0, 36.0));
        ui.painter().rect(
            card,
            10.0,
            glass(255, 255, 255, 16),
            Stroke::new(1.0_f32, veil(0.14)),
            StrokeKind::Inside,
        );
        if let Some((tex, is_gif)) = active_backdrop_texture(app) {
            let uv = cover_uv(tex.size_vec2(), thumb.size());
            egui::Image::from_texture((tex.id(), thumb.size()))
                .uv(uv)
                .corner_radius(7.0)
                .paint_at(ui, thumb);
            if is_gif {
                let tag = Rect::from_min_size(pos2(thumb.left() + 3.0, thumb.bottom() - 13.0), vec2(26.0, 10.0));
                ui.painter().rect_filled(tag, 5.0, shade(0.72));
                ui.painter().text(tag.center(), Align2::CENTER_CENTER, "GIF", bold(8.0), TEXT);
            }
        } else {
            ui.painter().rect_filled(thumb, 7.0, glass(255, 255, 255, 18));
        }
        let text_x = thumb.right() + 10.0;
        let max_w = (card.right() - text_x - 8.0).max(20.0);
        label(
            ui,
            pos2(text_x, card.top() + 16.0),
            Align2::LEFT_CENTER,
            "Active wallpaper",
            medium(10.5),
            ACCENT,
            max_w,
        );
        label(
            ui,
            pos2(text_x, card.top() + 32.0),
            Align2::LEFT_CENTER,
            &active_wallpaper_title(app),
            medium(12.0),
            TEXT,
            max_w,
        );
        ui.add_space(6.0);
    }
    let custom_active = matches!(app.saved.backdrop, Backdrop::Image(_));
    let search_online = wide_row(ui, size, icon::MAGNIFYING_GLASS, glyph(15.0), ACCENT, "Search wallpapers…");
    if search_online.clicked() {
        out.push(Action::OpenWallpaperSearch);
        ui.close();
    }
    let pick = wide_row(
        ui,
        size,
        icon::FOLDER_OPEN,
        glyph(15.0),
        if custom_active { ACCENT } else { MUTED },
        if custom_active { "Change image…" } else { "Choose image…" },
    );
    if pick.clicked() {
        out.push(Action::PickBackdropImage);
        ui.close();
    }
    if custom_active && wide_row(ui, size, icon::ARROW_COUNTER_CLOCKWISE, glyph(14.0), MUTED, "Reset to artwork").clicked() {
        out.push(Action::SetBackdrop(Backdrop::Artwork));
    }
}

fn glass_wash(painter: &egui::Painter, rect: Rect, tint: Color32, alpha: f32) {
    gradient(
        painter,
        rect,
        [
            tint.gamma_multiply(alpha),
            tint.gamma_multiply(alpha),
            Color32::TRANSPARENT,
            Color32::TRANSPARENT,
        ],
    );
}

static FAMILIES: LazyLock<[FontFamily; 5]> =
    LazyLock::new(|| ["medium", "bold", "display", "icons", "icons-fill"].map(|name| FontFamily::Name(name.into())));

fn sans(size: f32) -> FontId {
    FontId::new(size, FontFamily::Proportional)
}

fn medium(size: f32) -> FontId {
    FontId::new(size, FAMILIES[0].clone())
}

fn bold(size: f32) -> FontId {
    FontId::new(size, FAMILIES[1].clone())
}

fn display(size: f32) -> FontId {
    FontId::new(size, FAMILIES[2].clone())
}

fn glyph(size: f32) -> FontId {
    FontId::new(size, FAMILIES[3].clone())
}

fn solid(size: f32) -> FontId {
    FontId::new(size, FAMILIES[4].clone())
}

fn system_font(file: &str) -> Option<&'static [u8]> {
    let fonts = if cfg!(target_os = "macos") {
        std::path::PathBuf::from("/System/Library/Fonts")
    } else {
        std::path::Path::new(&std::env::var_os("WINDIR")?).join("Fonts")
    };
    mapped(&fonts.join(file))
}

fn mapped(path: &std::path::Path) -> Option<&'static [u8]> {
    let file = std::fs::File::open(path).ok()?;
    let map = unsafe { memmap2::Mmap::map(&file) }.ok()?;
    Some(&Box::leak(Box::new(map))[..])
}

/// Fonts each system ships for the scripts the fonts above lack, in fallback order. Every Noto font follows them, the sans ones first.
const FALLBACK_FONTS: [&str; 45] = [
    // Linux
    "NotoSansCJK-Regular.ttc",
    "NotoSansCJK-VF.ttc",
    "DroidSansFallbackFull.ttf",
    "wqy-microhei.ttc",
    "NanumGothic.ttf",
    "Loma.ttf",
    "Lohit-Devanagari.ttf",
    "DejaVuSans.ttf",
    "FreeSans.ttf",
    // macOS
    "SFArabic.ttf",
    "GeezaPro.ttc",
    "SFHebrew.ttf",
    "SFArmenian.ttf",
    "SFGeorgian.ttf",
    "KohinoorBangla.ttc",
    "KohinoorGujarati.ttc",
    "KohinoorTelugu.ttc",
    "MuktaMahee.ttc",
    "Tamil Sangam MN.ttc",
    "Kannada Sangam MN.ttc",
    "Malayalam Sangam MN.ttc",
    "Oriya Sangam MN.ttc",
    "Sinhala Sangam MN.ttc",
    "Khmer Sangam MN.ttf",
    "Lao Sangam MN.ttf",
    "Myanmar Sangam MN.ttc",
    "KefaIII.ttf",
    "Kailasa.ttc",
    "Arial Unicode.ttf",
    "STIXTwoMath.otf",
    // Windows
    "msjh.ttc",
    "YuGothR.ttc",
    "ebrima.ttf",
    "mmrtext.ttf",
    "himalaya.ttf",
    "monbaiti.ttf",
    "gadugi.ttf",
    "javatext.ttf",
    "msyi.ttf",
    "taile.ttf",
    "ntailu.ttf",
    "phagspa.ttf",
    "seguihis.ttf",
    "simsunb.ttf",
    "seguisym.ttf",
];

fn fallback_fonts() -> Vec<(String, &'static [u8])> {
    let mut dirs: Vec<std::path::PathBuf> = [
        "/usr/share/fonts",
        "/usr/local/share/fonts",
        "/System/Library/Fonts",
        "/Library/Fonts",
    ]
    .map(Into::into)
    .into();
    for (var, below) in [
        ("HOME", ".local/share/fonts"),
        ("HOME", ".fonts"),
        ("HOME", "Library/Fonts"),
        ("WINDIR", "Fonts"),
    ] {
        dirs.extend(std::env::var_os(var).map(|root| std::path::Path::new(&root).join(below)));
    }
    let mut found = Vec::new();
    while let Some(dir) = dirs.pop() {
        for entry in std::fs::read_dir(dir).into_iter().flatten().flatten() {
            let name = entry.file_name().to_string_lossy().into_owned();
            let noto = name.starts_with("Noto")
                && !name.contains("Italic")
                && ["-Regular.ttf", "-Regular.otf", "[wght].ttf"].iter().any(|end| name.ends_with(end));
            let listed = FALLBACK_FONTS.iter().position(|font| name.eq_ignore_ascii_case(font));
            if entry.file_type().is_ok_and(|kind| kind.is_dir()) {
                dirs.push(entry.path());
            } else if listed.is_some() || noto {
                let rank = listed.unwrap_or(FALLBACK_FONTS.len() + usize::from(!name.starts_with("NotoSans")));
                found.push((rank, name.to_lowercase(), entry.path()));
            }
        }
    }
    found.sort();
    found.dedup_by(|a, b| a.1 == b.1);
    found
        .into_iter()
        .filter_map(|(_, name, path)| Some((name, mapped(&path)?)))
        .collect()
}

const FONT_ATLAS_SIDE: usize = 1024;

struct SameFontAtlasInEveryWindow;

impl egui::Plugin for SameFontAtlasInEveryWindow {
    fn debug_name(&self) -> &'static str {
        "same font atlas in every window"
    }

    fn input_hook(&mut self, input: &mut egui::RawInput) {
        input.max_texture_side = input.max_texture_side.map(|side| side.min(FONT_ATLAS_SIDE));
    }
}

pub fn install(ctx: &egui::Context) {
    ctx.add_plugin(SameFontAtlasInEveryWindow);
    let mut fonts = FontDefinitions::default();
    let embedded: [(&str, &'static [u8]); 8] = [
        ("onest-400", include_bytes!("../assets/fonts/onest-latin-400.ttf")),
        ("onest-400-ext", include_bytes!("../assets/fonts/onest-latin-ext-400.ttf")),
        ("onest-500", include_bytes!("../assets/fonts/onest-latin-500.ttf")),
        ("onest-500-ext", include_bytes!("../assets/fonts/onest-latin-ext-500.ttf")),
        ("onest-600", include_bytes!("../assets/fonts/onest-latin-600.ttf")),
        ("onest-600-ext", include_bytes!("../assets/fonts/onest-latin-ext-600.ttf")),
        (
            "shoulders-800",
            include_bytes!("../assets/fonts/big-shoulders-display-latin-800.ttf"),
        ),
        (
            "shoulders-800-ext",
            include_bytes!("../assets/fonts/big-shoulders-display-latin-ext-800.ttf"),
        ),
    ];
    for (name, bytes) in embedded {
        fonts.font_data.insert(name.to_owned(), Arc::new(FontData::from_static(bytes)));
    }
    fonts
        .font_data
        .insert("phosphor".to_owned(), Arc::new(egui_phosphor::Variant::Regular.font_data()));
    fonts
        .font_data
        .insert("phosphor-fill".to_owned(), Arc::new(egui_phosphor::Variant::Fill.font_data()));
    let system: &[_] = if cfg!(target_os = "macos") {
        &[
            ("segoe", "SFNS.ttf"),
            ("segoe-bold", "SFNS.ttf"),
            ("yahei", "Hiragino Sans GB.ttc"),
            ("malgun", "AppleSDGothicNeo.ttc"),
            ("thai", "ThonburiUI.ttc"),
            ("indic", "Kohinoor.ttc"),
            ("symbols", "Apple Symbols.ttf"),
        ]
    } else {
        &[
            ("segoe", "segoeui.ttf"),
            ("segoe-bold", "segoeuib.ttf"),
            ("yahei", "msyh.ttc"),
            ("malgun", "malgun.ttf"),
            ("thai", "leelawui.ttf"),
            ("indic", "Nirmala.ttc"),
            ("indic-legacy", "Nirmala.ttf"),
            ("symbols", "seguisym.ttf"),
        ]
    };
    for &(name, file) in system {
        if let Some(bytes) = system_font(file) {
            fonts.font_data.insert(name.to_owned(), Arc::new(FontData::from_static(bytes)));
        }
    }
    let fallback = fallback_fonts();
    for (name, bytes) in &fallback {
        fonts.font_data.insert(name.clone(), Arc::new(FontData::from_static(bytes)));
    }
    let known = fonts.font_data.clone();
    let stack = |own: [&str; 2], system: &str| -> Vec<String> {
        let fallbacks = [
            system,
            "NotoEmoji-Regular",
            "emoji-icon-font",
            "yahei",
            "malgun",
            "thai",
            "indic",
            "indic-legacy",
            "symbols",
            "Ubuntu-Light",
        ];
        own.into_iter()
            .chain(fallbacks)
            .chain(fallback.iter().map(|(name, _)| name.as_str()))
            .filter(|name| known.contains_key(*name))
            .map(str::to_owned)
            .collect()
    };
    fonts
        .families
        .insert(FontFamily::Proportional, stack(["onest-400", "onest-400-ext"], "segoe"));
    fonts
        .families
        .insert(FAMILIES[0].clone(), stack(["onest-500", "onest-500-ext"], "segoe"));
    fonts
        .families
        .insert(FAMILIES[1].clone(), stack(["onest-600", "onest-600-ext"], "segoe-bold"));
    fonts
        .families
        .insert(FAMILIES[2].clone(), stack(["shoulders-800", "shoulders-800-ext"], "segoe-bold"));
    fonts.families.insert(FAMILIES[3].clone(), vec!["phosphor".to_owned()]);
    fonts.families.insert(FAMILIES[4].clone(), vec!["phosphor-fill".to_owned()]);
    ctx.set_fonts(fonts);

    ctx.style_mut(|style| {
        let visuals = &mut style.visuals;
        *visuals = egui::Visuals::dark();
        visuals.panel_fill = GLASS_BASE;
        visuals.window_fill = GLASS_MODAL;
        visuals.extreme_bg_color = GLASS_PANEL;
        visuals.override_text_color = Some(TEXT);
        visuals.window_stroke = Stroke::new(1.0, GLASS_RIM);
        visuals.window_corner_radius = 16.into();
        visuals.menu_corner_radius = 16.into();
        visuals.window_shadow = Shadow::NONE;
        visuals.popup_shadow = Shadow::NONE;
        visuals.selection.bg_fill = ACCENT.gamma_multiply(0.45);
        visuals.selection.stroke = Stroke::new(1.0, TEXT);
        visuals.text_cursor.stroke = Stroke::new(1.5, ACCENT);
        visuals.interact_cursor = Some(egui::CursorIcon::PointingHand);
        for (widget, fill) in [
            (&mut visuals.widgets.inactive, Color32::TRANSPARENT),
            (&mut visuals.widgets.hovered, veil(0.10)),
            (&mut visuals.widgets.active, veil(0.15)),
            (&mut visuals.widgets.open, veil(0.10)),
        ] {
            widget.bg_fill = fill;
            widget.weak_bg_fill = fill;
            widget.bg_stroke = Stroke::NONE;
            widget.fg_stroke = Stroke::new(1.0, TEXT);
            widget.corner_radius = 6.into();
            widget.expansion = 0.0;
        }
        style.spacing.item_spacing = Vec2::ZERO;
        style.spacing.button_padding = vec2(12.0, 8.0);
        style.spacing.menu_margin = Margin::same(6);
        style.spacing.scroll = ScrollStyle {
            bar_width: 6.0,
            floating_width: 3.0,
            dormant_handle_opacity: 0.0,
            active_handle_opacity: 0.28,
            interact_handle_opacity: 0.48,
            ..ScrollStyle::floating()
        };
        style.interaction.selectable_labels = false;
        style.animation_time = HOVER_TIME;
        style.text_styles = [
            (TextStyle::Body, sans(14.0)),
            (TextStyle::Button, medium(13.5)),
            (TextStyle::Small, sans(12.0)),
            (TextStyle::Heading, bold(20.0)),
            (TextStyle::Monospace, FontId::monospace(13.0)),
        ]
        .into();
    });
}

const APP_ICON_PNG: &[u8] = include_bytes!("../assets/icon.png");
const APP_MARK_PNG: &[u8] = include_bytes!("../assets/icon-mark.png");

pub fn app_icon() -> egui::IconData {
    let decoded = image::load_from_memory(APP_ICON_PNG).expect("embedded Dropfast icon must decode");
    let rgba = decoded.to_rgba8();
    egui::IconData {
        width: rgba.width(),
        height: rgba.height(),
        rgba: rgba.into_raw(),
    }
}

struct Cx<'a> {
    art: &'a Art,
    covers: &'a Covers,
    playing: &'a str,
    paused: bool,
    liked: &'a [Item],
    single: bool,
    loading_sections: Vec<usize>,
    out: &'a mut Vec<Action>,
}

impl Cx<'_> {
    fn is_liked(&self, item: &Item) -> bool {
        item.is_song() && self.liked.iter().any(|liked| liked.video_id == item.video_id)
    }

    fn is_playing(&self, item: &Item) -> bool {
        item.is_song() && item.video_id == self.playing
    }

    fn activate(&mut self, items: &[Item], index: usize) {
        let item = &items[index];
        if self.is_playing(item) {
            self.out.push(Action::Toggle);
        } else if item.is_song() {
            let (queue, at) = if self.single {
                (vec![item.clone()], 0)
            } else {
                (items.to_vec(), index)
            };
            self.out.push(Action::Play(queue, at));
        } else if !item.browse_id.is_empty() {
            self.out.push(Action::Go(Route::Browse(item.browse_id.clone())));
        }
    }
}

struct Scrub {
    idle: bool,
    bar: Rect,
    played: f32,
    buffered: f32,
    hover: f32,
    aim: Option<(f32, u64)>,
}

#[cfg(windows)]
pub struct TitleBar {
    window: isize,
    backdrop_set: bool,
}

#[cfg(windows)]
impl TitleBar {
    pub fn new(cc: &eframe::CreationContext<'_>) -> Self {
        use raw_window_handle::{HasWindowHandle, RawWindowHandle};
        let window = match cc.window_handle().map(|handle| handle.as_raw()) {
            Ok(RawWindowHandle::Win32(window)) => window.hwnd.get(),
            _ => 0,
        };
        Self {
            window,
            backdrop_set: false,
        }
    }

    fn paint(&mut self, _color: Color32) {
        use windows_sys::Win32::Graphics::Dwm::{
            DWMSBT_MAINWINDOW, DWMWA_BORDER_COLOR, DWMWA_CAPTION_COLOR, DWMWA_SYSTEMBACKDROP_TYPE, DWMWA_TEXT_COLOR,
            DWMWA_USE_IMMERSIVE_DARK_MODE, DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND, DwmExtendFrameIntoClientArea,
            DwmSetWindowAttribute,
        };
        use windows_sys::Win32::UI::Controls::MARGINS;
        if self.window == 0 || self.backdrop_set {
            return;
        }
        self.backdrop_set = true;
        let packed = |color: Color32| color.r() as u32 | (color.g() as u32) << 8 | (color.b() as u32) << 16;
        let margins = MARGINS {
            cxLeftWidth: -1,
            cxRightWidth: -1,
            cyTopHeight: -1,
            cyBottomHeight: -1,
        };
        unsafe {
            DwmExtendFrameIntoClientArea(self.window as _, &margins);
        }
        let attributes: [(i32, u32); 6] = [
            (DWMWA_USE_IMMERSIVE_DARK_MODE, 1),
            (DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND as u32),
            (DWMWA_SYSTEMBACKDROP_TYPE, DWMSBT_MAINWINDOW as u32),
            (DWMWA_CAPTION_COLOR, packed(rgb(0x121214))),
            (DWMWA_TEXT_COLOR, packed(TEXT)),
            (DWMWA_BORDER_COLOR, packed(rgb(0x2E2E30))),
        ];
        for (attribute, value) in attributes {
            unsafe { DwmSetWindowAttribute(self.window as _, attribute as u32, (&raw const value).cast(), 4) };
        }
        // Apply exact DPI-matched mips from the embedded 9-size icon.ico so Windows never falls back to eframe's "e" or downscales a single 256px bitmap.
        use windows_sys::Win32::System::LibraryLoader::GetModuleHandleW;
        use windows_sys::Win32::UI::WindowsAndMessaging::{
            GetSystemMetrics, ICON_BIG, ICON_SMALL, IMAGE_ICON, LoadImageW, SM_CXICON, SM_CXSMICON, SM_CYICON, SM_CYSMICON, SendMessageW,
            WM_SETICON,
        };
        unsafe {
            let module = GetModuleHandleW(std::ptr::null());
            let small = LoadImageW(
                module,
                1 as *const u16,
                IMAGE_ICON,
                GetSystemMetrics(SM_CXSMICON),
                GetSystemMetrics(SM_CYSMICON),
                0,
            );
            if !small.is_null() {
                SendMessageW(self.window as _, WM_SETICON, ICON_SMALL as usize, small as isize);
            }
            let big = LoadImageW(
                module,
                1 as *const u16,
                IMAGE_ICON,
                GetSystemMetrics(SM_CXICON),
                GetSystemMetrics(SM_CYICON),
                0,
            );
            if !big.is_null() {
                SendMessageW(self.window as _, WM_SETICON, ICON_BIG as usize, big as isize);
            }
        }
    }
}

#[cfg(not(windows))]
pub struct TitleBar;

#[cfg(not(windows))]
impl TitleBar {
    pub fn new(_cc: &eframe::CreationContext<'_>) -> Self {
        Self
    }

    fn paint(&mut self, _color: Color32) {}
}

fn queue_dismissed(ctx: &egui::Context) -> bool {
    ctx.data(|data| data.get_temp::<bool>(Id::new(QUEUE_DISMISSED)).unwrap_or(false))
}

fn toggle_queue(ctx: &egui::Context, out: &mut Vec<Action>) {
    if queue_dismissed(ctx) {
        ctx.data_mut(|data| data.remove_temp::<bool>(Id::new(QUEUE_DISMISSED)));
    } else {
        out.push(Action::ToggleQueue);
    }
}

pub fn draw(app: &mut App, ctx: &egui::Context) -> Vec<Action> {
    let mut out = Vec::new();
    paint_liquid_backdrop(app, ctx);
    let mut frame = PANEL;
    let forget_scroll = |heading: bool| ctx.data_mut(|data| data.remove_temp::<String>(Id::new(("queue-scrolled", heading))));
    let dock_frame = Frame::NONE.inner_margin(Margin {
        left: 10,
        right: 10,
        top: 6,
        bottom: 10,
    });
    egui::TopBottomPanel::bottom("player")
        .exact_height(BAR_HEIGHT + 16.0)
        .show_separator_line(false)
        .frame(dock_frame)
        .show(ctx, |ui| player_bar(app, ui, &mut out));
    if app.expanded && app.now_playing().is_some() {
        forget_scroll(true);
        if app.saved.lyrics_open {
            forget_scroll(false);
        }
        frame = egui::CentralPanel::default()
            .frame(Frame::NONE)
            .show(ctx, |ui| now_playing(app, ui, &mut out))
            .inner;
    } else {
        let header_frame = Frame::NONE.inner_margin(Margin {
            left: 10,
            right: 10,
            top: 10,
            bottom: 4,
        });
        egui::TopBottomPanel::top("header")
            .exact_height(HEADER_HEIGHT + 14.0)
            .show_separator_line(false)
            .frame(header_frame)
            .show(ctx, |ui| header_bar(app, ui, &mut out));

        let sidebar_open = !app.saved.sidebar.collapsed && ctx.content_rect().width() >= 1120.0;
        let sidebar_width = SIDEBAR_WIDTH_DEFAULT;
        let sidebar_frame = Frame::NONE.inner_margin(Margin {
            left: 10,
            right: 6,
            top: 6,
            bottom: 2,
        });
        egui::SidePanel::left("sidebar")
            .exact_width(sidebar_width)
            .resizable(false)
            .show_separator_line(false)
            .frame(sidebar_frame)
            .show_animated(ctx, sidebar_open, |ui| sidebar(app, ui, &mut out));

        let queue_wanted = app.queue_shown();
        let queue_width = QUEUE_WIDTH_DEFAULT;
        let queue_fits = queue_wanted && ctx.content_rect().width() >= QUEUE_ROOM + queue_width;
        let route_seen = Id::new("queue-route");
        let route_now = Id::new(app.route());
        let moved = ctx.data_mut(|data| data.get_temp::<Id>(route_seen).is_some_and(|seen| seen != route_now));
        ctx.data_mut(|data| data.insert_temp(route_seen, route_now));
        if queue_fits || !queue_wanted {
            ctx.data_mut(|data| data.remove_temp::<bool>(Id::new(QUEUE_DISMISSED)));
        } else if moved {
            ctx.data_mut(|data| data.insert_temp(Id::new(QUEUE_DISMISSED), true));
        }
        let queue_instead = queue_wanted && !queue_fits && !queue_dismissed(ctx);
        forget_scroll(false);
        let beside = Id::new("queue-beside");
        if !queue_wanted || ctx.data(|data| data.get_temp::<bool>(beside)) != Some(queue_fits) {
            ctx.data_mut(|data| data.insert_temp(beside, queue_fits));
            forget_scroll(true);
        }
        let queue_frame = Frame::NONE.inner_margin(Margin {
            left: 6,
            right: 10,
            top: 6,
            bottom: 2,
        });
        egui::SidePanel::right("queue")
            .exact_width(queue_width)
            .resizable(false)
            .show_separator_line(false)
            .frame(queue_frame)
            .show_animated(ctx, queue_fits, |ui| queue_panel(app, ui, true, &mut out));
        egui::CentralPanel::default().frame(Frame::NONE).show(ctx, |ui| {
            if queue_instead {
                queue_panel(app, ui, false, &mut out);
            } else {
                content(app, ui, &mut out);
            }
        });
    }
    app.title_bar.paint(frame);
    if cfg!(windows) {
        window_resize_edges(ctx);
    }
    sign_in_dialog(app, ctx, &mut out);
    folder_dialog(app, ctx, &mut out);
    tag_dialog(app, ctx, &mut out);
    wallpaper_dialog(app, ctx, &mut out);
    fullscreen_lyrics_overlay(app, ctx, &mut out);
    sleep_clock_overlay(app, ctx, &mut out);
    update_banner(app, ctx, &mut out);
    notice(app, ctx, &mut out);
    out
}

#[derive(Clone, PartialEq)]
pub struct OverlayEntry {
    pub index: usize,
    pub title: String,
    pub subtitle: String,
    pub cover: String,
}

#[derive(Clone, PartialEq)]
pub struct OverlayView {
    pub controls: bool,
    pub playing: bool,
    pub position_ms: u64,
    pub duration_ms: u64,
    pub track: Option<OverlayEntry>,
    pub next_up: Vec<OverlayEntry>,
}

impl OverlayView {
    fn of(app: &App) -> Self {
        if app.quiz_hiding_track() {
            return Self {
                controls: app.saved.overlay_controls,
                playing: app.playing(),
                position_ms: 0,
                duration_ms: 0,
                track: app.saved.current.map(|index| OverlayEntry {
                    index,
                    title: "Mystery track".to_owned(),
                    subtitle: "Answer the quiz to reveal".to_owned(),
                    cover: String::new(),
                }),
                next_up: Vec::new(),
            };
        }
        let entry = |index: usize, item: &Item| OverlayEntry {
            index,
            title: item.title.clone(),
            subtitle: item.subtitle.clone(),
            cover: app.saved.covers.of(item).to_owned(),
        };
        let upcoming = overlay_upcoming(app);
        let rows = if app.saved.overlay_next_up {
            app.saved.queue.len().saturating_sub(upcoming).min(OVERLAY_ROWS)
        } else {
            0
        };
        Self {
            controls: app.saved.overlay_controls,
            playing: app.playing(),
            position_ms: app.player.position_ms(),
            duration_ms: app.player.duration_ms(),
            track: app
                .saved
                .current
                .and_then(|current| Some(entry(current, app.saved.queue.get(current)?))),
            next_up: (upcoming..upcoming + rows)
                .map(|index| entry(index, &app.saved.queue[index]))
                .collect(),
        }
    }

    pub fn height(&self) -> f32 {
        overlay_height(self.next_up.len(), self.controls)
    }
}

#[cfg(all(unix, not(target_os = "macos")))]
pub fn draw_overlay_card(ctx: &egui::Context, view: &OverlayView, art: &Art, opacity: f32) -> Vec<Action> {
    let mut out = Vec::new();
    egui::CentralPanel::default().frame(Frame::NONE).show(ctx, |ui| {
        ui.multiply_opacity(opacity);
        overlay_card(view, art, ui, &mut out);
    });
    out
}

pub fn overlay(app: &App, ctx: &egui::Context) -> Vec<Action> {
    let mut out = Vec::new();
    let open = app.saved.overlay && app.overlay_open;
    #[cfg(all(unix, not(target_os = "macos")))]
    if hotkeys::layer_overlay() {
        return layer_overlay(app, open);
    }
    if !open {
        forget_overlay_window();
        return out;
    }
    let home = app.overlay_origin.unwrap_or(OVERLAY_HOME);
    let saved = app.saved.overlay_position.unwrap_or(OVERLAY_HOME);
    let builder = egui::ViewportBuilder::default()
        .with_title(OVERLAY_TITLE)
        .with_inner_size([OVERLAY_WIDTH, OverlayView::of(app).height()])
        .with_position(home)
        .with_decorations(false)
        .with_always_on_top()
        .with_transparent(!cfg!(windows))
        .with_taskbar(false)
        .with_resizable(false)
        .with_active(false);
    ctx.show_viewport_immediate(egui::ViewportId::from_hash_of("overlay"), builder, |ctx, _| {
        style_overlay_window(ctx, usable_opacity(app.saved.overlay_opacity));
        egui::CentralPanel::default().frame(Frame::NONE).show(ctx, |ui| {
            if !cfg!(windows) {
                ui.multiply_opacity(usable_opacity(app.saved.overlay_opacity));
            }
            overlay_card(&OverlayView::of(app), &app.art, ui, &mut out);
        });
        let (outer, closing) = ctx.input(|input| (input.viewport().outer_rect, input.viewport().close_requested()));
        let near = |target: [f32; 2]| outer.is_some_and(|outer| (outer.min - pos2(target[0], target[1])).length() <= 1.0);
        if app.overlay_snapping {
            ctx.send_viewport_cmd(egui::ViewportCommand::OuterPosition(pos2(OVERLAY_HOME[0], OVERLAY_HOME[1])));
            ctx.request_repaint();
            if near(OVERLAY_HOME) {
                out.push(Action::OverlaySnapped);
            }
        } else if let (Some(outer), false) = (outer, near(saved)) {
            out.push(Action::OverlayMoved([outer.min.x, outer.min.y]));
        }
        if closing {
            out.push(Action::ToggleOverlay);
        }
    });
    out
}

#[cfg(all(unix, not(target_os = "macos")))]
pub fn layer_overlay(app: &App, open: bool) -> Vec<Action> {
    if !open {
        if let Some(Some(handle)) = app.layer_overlay.get() {
            handle.hide();
        }
        return Vec::new();
    }
    let started = app
        .layer_overlay
        .get_or_init(|| overlay_wayland::Handle::start(app.http_agent(), app.art_store()));
    let Some(handle) = started else {
        return vec![Action::ToggleOverlay];
    };
    handle.show(overlay_wayland::Frame {
        view: OverlayView::of(app),
        opacity: usable_opacity(app.saved.overlay_opacity),
        position: app.saved.overlay_position.unwrap_or(OVERLAY_HOME),
    });
    let mut out = handle.actions();
    if app.overlay_snapping {
        out.push(Action::OverlaySnapped);
    }
    out
}

#[cfg(windows)]
static OVERLAY_WINDOW: std::sync::Mutex<(isize, u8)> = std::sync::Mutex::new((0, 0));

#[cfg(windows)]
fn own_overlay_window() -> Option<windows_sys::Win32::Foundation::HWND> {
    use windows_sys::Win32::System::Threading::GetCurrentProcessId;
    use windows_sys::Win32::UI::WindowsAndMessaging::{FindWindowExW, GetWindowThreadProcessId};
    let title: Vec<u16> = OVERLAY_TITLE.encode_utf16().chain([0]).collect();
    let mut window = std::ptr::null_mut();
    loop {
        window = unsafe { FindWindowExW(std::ptr::null_mut(), window, std::ptr::null(), title.as_ptr()) };
        if window.is_null() {
            return None;
        }
        let mut owner = 0;
        unsafe { GetWindowThreadProcessId(window, &mut owner) };
        if owner == unsafe { GetCurrentProcessId() } {
            return Some(window);
        }
    }
}

#[cfg(windows)]
fn style_overlay_window(ctx: &egui::Context, opacity: f32) {
    use windows_sys::Win32::Graphics::Dwm::{DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND, DwmSetWindowAttribute};
    use windows_sys::Win32::UI::WindowsAndMessaging::{
        GWL_EXSTYLE, GetWindowLongPtrW, LWA_ALPHA, SetLayeredWindowAttributes, SetWindowLongPtrW, WS_EX_LAYERED, WS_EX_NOACTIVATE,
    };
    let alpha = (opacity * 255.0) as u8;
    let mut styled = OVERLAY_WINDOW.lock().unwrap();
    if styled.0 != 0 && styled.1 == alpha {
        return;
    }
    let window = if styled.0 != 0 { Some(styled.0 as _) } else { own_overlay_window() };
    let Some(window) = window else {
        ctx.request_repaint();
        return;
    };
    unsafe {
        if styled.0 == 0 {
            let style = GetWindowLongPtrW(window, GWL_EXSTYLE);
            SetWindowLongPtrW(window, GWL_EXSTYLE, style | (WS_EX_NOACTIVATE | WS_EX_LAYERED) as isize);
            let corners = DWMWCP_ROUND;
            DwmSetWindowAttribute(window, DWMWA_WINDOW_CORNER_PREFERENCE as u32, (&raw const corners).cast(), 4);
        }
        SetLayeredWindowAttributes(window, 0, alpha, LWA_ALPHA);
    }
    *styled = (window as isize, alpha);
}

#[cfg(windows)]
fn forget_overlay_window() {
    *OVERLAY_WINDOW.lock().unwrap() = (0, 0);
}

#[cfg(not(windows))]
fn style_overlay_window(_: &egui::Context, _: f32) {}

#[cfg(not(windows))]
fn forget_overlay_window() {}

#[cfg(windows)]
fn cursor_in_points(ctx: &egui::Context) -> Option<Pos2> {
    use windows_sys::Win32::Foundation::POINT;
    use windows_sys::Win32::UI::WindowsAndMessaging::GetCursorPos;
    let mut cursor = POINT { x: 0, y: 0 };
    (unsafe { GetCursorPos(&mut cursor) } != 0).then(|| pos2(cursor.x as f32, cursor.y as f32) / ctx.pixels_per_point())
}

#[cfg(not(windows))]
fn cursor_in_points(_: &egui::Context) -> Option<Pos2> {
    None
}

fn overlay_upcoming(app: &App) -> usize {
    app.saved.current.map_or(0, |current| current + 1)
}

fn overlay_base_height(controls: bool) -> f32 {
    2.0 * OVERLAY_PAD + OVERLAY_ART + 38.0 + if controls { 28.0 } else { 0.0 }
}

fn overlay_height(rows: usize, controls: bool) -> f32 {
    let queue_height = if rows > 0 { 28.0 + rows as f32 * OVERLAY_ROW } else { 0.0 };
    overlay_base_height(controls) + queue_height
}

fn overlay_card(view: &OverlayView, art: &Art, ui: &mut Ui, out: &mut Vec<Action>) {
    let rows = view.next_up.len();
    let controls = view.controls;
    let height = overlay_height(rows, controls);
    let area = ui.max_rect();
    let card = Rect::from_min_size(area.min, vec2(area.width(), height));
    glass_pane(ui.painter(), card, 12.0, GLASS_OVERLAY, 0.0);
    let drag = ui.interact(card, Id::new("overlay-drag"), Sense::drag());
    let grip = Id::new("overlay-grip");
    let outer = ui.ctx().input(|input| input.viewport().outer_rect);
    if drag.drag_started() && !cfg!(windows) {
        ui.ctx().send_viewport_cmd(egui::ViewportCommand::StartDrag);
    }
    if let (true, Some(cursor), Some(outer)) = (drag.drag_started(), cursor_in_points(ui.ctx()), outer) {
        ui.data_mut(|data| data.insert_temp(grip, cursor - outer.min));
    }
    if let (true, Some(cursor), Some(offset)) = (
        drag.dragged(),
        cursor_in_points(ui.ctx()),
        ui.data(|data| data.get_temp::<Vec2>(grip)),
    ) {
        ui.ctx().send_viewport_cmd(egui::ViewportCommand::OuterPosition(cursor - offset));
    }
    let inner = card.shrink(OVERLAY_PAD);
    let close = Rect::from_center_size(pos2(inner.right() - 12.0, inner.top() + 12.0), Vec2::splat(28.0));
    let over_card = ui
        .ctx()
        .input(|input| input.pointer.hover_pos())
        .is_some_and(|pointer| card.contains(pointer));
    let seen = ui.ctx().animate_bool_with_time(Id::new("overlay-hover"), over_card, HOVER_TIME);
    let close_tone = MUTED.gamma_multiply(egui::lerp(OVERLAY_CLOSE_DIM..=1.0, seen));
    if icon_button(
        ui,
        close,
        Id::new("overlay-close"),
        icon::X,
        glyph(14.0),
        close_tone,
        "Hide overlay",
    )
    .clicked()
    {
        out.push(Action::ToggleOverlay);
    }
    let cover = Rect::from_min_size(inner.min, Vec2::splat(OVERLAY_ART));
    let (left, width) = (cover.right() + 12.0, inner.right() - cover.right() - 52.0);
    match &view.track {
        Some(track) => {
            artwork(ui, art, &track.cover, cover, 8.0);
            let (title, byline) = (pos2(left, cover.center().y - 10.0), pos2(left, cover.center().y + 10.0));
            label(ui, title, Align2::LEFT_CENTER, &track.title, medium(14.0), TEXT, width);
            label(ui, byline, Align2::LEFT_CENTER, &track.subtitle, sans(12.5), MUTED, width);
        }
        None => {
            ui.painter().rect_filled(cover, 8.0, RAISED);
            let at = pos2(left, cover.center().y);
            label(ui, at, Align2::LEFT_CENTER, "Nothing playing", medium(14.0), MUTED, width);
        }
    }

    let (duration, position) = (view.duration_ms, view.position_ms);
    let played = if duration > 0 {
        (position as f32 / duration as f32).min(1.0)
    } else {
        0.0
    };
    let bar = Rect::from_min_size(pos2(inner.left(), cover.bottom() + 14.0), vec2(inner.width(), 4.0));
    ui.painter().rect_filled(bar, 2.0, veil(0.16));
    ui.painter()
        .rect_filled(Rect::from_min_size(bar.min, vec2(bar.width() * played, bar.height())), 2.0, ACCENT);
    let (start, end) = (pos2(bar.left(), bar.bottom() + 10.0), pos2(bar.right(), bar.bottom() + 10.0));
    label(ui, start, Align2::LEFT_CENTER, &clock(position), sans(11.5), FAINT, 60.0);
    label(ui, end, Align2::RIGHT_CENTER, &clock(duration), sans(11.5), FAINT, 60.0);

    if controls {
        overlay_controls(view, ui, out, pos2(bar.center().x, bar.bottom() + 40.0));
    }

    if rows == 0 {
        return;
    }
    let heading = pos2(inner.left(), card.top() + overlay_base_height(controls) + 14.0);
    label(ui, heading, Align2::LEFT_CENTER, "Next up", bold(12.0), FAINT, inner.width());
    for (at, entry) in view.next_up.iter().enumerate() {
        let top = heading.y + 14.0 + at as f32 * OVERLAY_ROW;
        let slot = Rect::from_min_size(pos2(inner.left(), top), vec2(inner.width(), OVERLAY_ROW));
        let response = ui.interact(slot, Id::new(("overlay-row", entry.index)), Sense::click());
        let hover = hover_of(ui, &response);
        let (below, width) = queue_row(ui, art, &entry.cover, &entry.title, slot.shrink2(vec2(0.0, 4.0)), hover, TEXT);
        label(ui, below, Align2::LEFT_CENTER, &entry.subtitle, sans(12.5), MUTED, width);
        describe(&response, &entry.title);
        if response.clicked() {
            out.push(Action::Jump(entry.index));
        }
    }
}

fn overlay_controls(view: &OverlayView, ui: &Ui, out: &mut Vec<Action>, middle: Pos2) {
    let around = |offset: f32, size: f32| Rect::from_center_size(middle + vec2(offset, 0.0), Vec2::splat(size));
    let tone = if view.track.is_some() { TEXT } else { FAINT };
    if icon_button(
        ui,
        around(-52.0, 36.0),
        Id::new("overlay-previous"),
        icon::SKIP_BACK,
        solid(18.0),
        tone,
        "Previous",
    )
    .clicked()
    {
        out.push(Action::Previous);
    }
    let (symbol, hint) = if view.playing {
        (icon::PAUSE, "Pause")
    } else {
        (icon::PLAY, "Play")
    };
    if icon_button(ui, around(0.0, 40.0), Id::new("overlay-toggle"), symbol, solid(22.0), tone, hint).clicked() {
        out.push(Action::Toggle);
    }
    if icon_button(
        ui,
        around(52.0, 36.0),
        Id::new("overlay-next"),
        icon::SKIP_FORWARD,
        solid(18.0),
        tone,
        "Next",
    )
    .clicked()
    {
        out.push(Action::Next);
    }
}

fn fit(ui: &Ui, text: &str, font: FontId, color: Color32, width: f32, rows: usize) -> Arc<Galley> {
    let mut job = LayoutJob::simple_singleline(text.to_owned(), font, color);
    job.wrap = TextWrapping {
        max_width: width.max(1.0),
        max_rows: rows,
        break_anywhere: rows == 1,
        overflow_character: Some('…'),
    };
    ui.painter().layout_job(job)
}

fn label(ui: &Ui, at: Pos2, anchor: Align2, text: &str, font: FontId, color: Color32, width: f32) -> Rect {
    let galley = fit(ui, text, font, color, width, 1);
    let rect = anchor.anchor_size(at, galley.size());
    ui.painter().galley(rect.min, galley, color);
    rect
}

fn centered_text_origin(center: Pos2, size: Vec2, scale: f32) -> Pos2 {
    let at = center - size / 2.0 - vec2(0.0, size.y * TEXT_OPTICAL_LIFT);
    pos2((at.x * scale).round() / scale, (at.y * scale).round() / scale)
}

fn centered_galley(ui: &Ui, rect: Rect, galley: Arc<Galley>, color: Color32) {
    let origin = centered_text_origin(rect.center(), galley.size(), ui.ctx().pixels_per_point());
    ui.painter().galley_with_override_text_color(origin, galley, color);
}

fn artist_spans<'a>(item: &'a Item, subtitle: &str) -> Vec<(Range<usize>, &'a str)> {
    if item.artists.is_empty() && !item.artist_id.is_empty() {
        return vec![(0..subtitle.chars().count(), &item.artist_id)];
    }
    let mut searched = 0;
    let mut spans = Vec::new();
    for (name, browse_id) in &item.artists {
        let later = subtitle[searched..].find(name.as_str()).map(|at| searched + at);
        let Some(start) = later.or_else(|| subtitle.find(name.as_str())) else {
            continue;
        };
        searched = start + name.len();
        let first = subtitle[..start].chars().count();
        spans.push((first..first + name.chars().count(), browse_id.as_str()));
    }
    spans
}

fn text_link(ui: &Ui, id: Id, rect: Rect, origin: Pos2, galley: &Arc<Galley>, hint: &str) -> bool {
    let response = ui.interact(rect, id, Sense::click());
    let hover = hover_of(ui, &response);
    if hover > 0.0 {
        ui.painter()
            .with_clip_rect(rect)
            .galley_with_override_text_color(origin, galley.clone(), MUTED.lerp_to_gamma(TEXT, hover));
        let line = Stroke::new(1.0, TEXT.gamma_multiply(hover));
        ui.painter().hline(rect.x_range(), rect.bottom() - 1.0, line);
    }
    describe(&response, hint);
    response.clicked()
}

fn span_rect(galley: &Galley, origin: Pos2, chars: Range<usize>) -> Rect {
    let edge = |at: usize| galley.pos_from_cursor(CCursor::new(at));
    Rect::from_min_max(edge(chars.start).min, edge(chars.end).max).translate(origin.to_vec2() + galley.rect.min.to_vec2())
}

fn album_span(extra: &str, shown: usize) -> Option<Range<usize>> {
    let total = extra.chars().count();
    let start = extra.rfind(" • ").map_or(0, |at| extra[..at + " • ".len()].chars().count());
    let visible = if shown < total { shown.saturating_sub(1) } else { total };
    (start < visible).then_some(start..visible)
}

fn artist_targets(item: &Item, subtitle: &str) -> Vec<(Range<usize>, Action, &'static str)> {
    let linked = artist_spans(item, subtitle);
    let mut targets: Vec<(Range<usize>, Action, &'static str)> = linked
        .iter()
        .map(|(range, id)| (range.clone(), Action::Go(Route::Browse((*id).to_owned())), "Go to artist"))
        .collect();
    if item.is_song() && !item.is_artist && !item.artists.is_empty() {
        let mut base = 0;
        let mut section = subtitle;
        for prefix in ["Video • ", "Song • "] {
            if let Some(rest) = section.strip_prefix(prefix) {
                base += prefix.len();
                section = rest;
            }
        }
        let artist_part = section.split(" • ").next().unwrap_or(section);
        let mut cursor = 0;
        while cursor < artist_part.len() {
            let rest = &artist_part[cursor..];
            let next_sep = [", ", " & "]
                .into_iter()
                .filter_map(|sep| rest.find(sep).map(|at| (at, sep.len())))
                .min_by_key(|(at, _)| *at);
            let (seg_end, sep_len) = next_sep.unwrap_or((rest.len(), 0));
            let raw = &rest[..seg_end];
            let trimmed = raw.trim();
            if !trimmed.is_empty() && !matches!(trimmed, "Video" | "Song" | "null") {
                let lead = raw.len() - raw.trim_start().len();
                let byte_start = base + cursor + lead;
                let char_start = subtitle[..byte_start].chars().count();
                let char_end = char_start + trimmed.chars().count();
                let overlaps = linked
                    .iter()
                    .any(|(existing, _)| char_start < existing.end && char_end > existing.start);
                if !overlaps {
                    targets.push((char_start..char_end, Action::Go(Route::Search(trimmed.to_owned())), "Search artist"));
                }
            }
            if sep_len == 0 {
                break;
            }
            cursor += seg_end + sep_len;
        }
    }
    targets
}

fn artist_links(ui: &Ui, out: &mut Vec<Action>, item: &Item, id: Id, origin: Pos2, galley: &Arc<Galley>, text: &str) {
    if item.is_artist {
        return;
    }
    for (index, (chars, action, hint)) in artist_targets(item, text).into_iter().enumerate() {
        let rect = span_rect(galley, origin, chars);
        if rect.width() < 1.0 {
            continue;
        }
        if text_link(ui, id.with(index), rect, origin, galley, hint) {
            out.push(action);
        }
    }
}

fn byline(ui: &Ui, out: &mut Vec<Action>, item: &Item, id: Id, at: Pos2, font: FontId, width: f32) -> Rect {
    let galley = fit(ui, &item.subtitle, font, MUTED, width, 1);
    let rect = Align2::LEFT_CENTER.anchor_size(at, galley.size());
    ui.painter().galley(rect.min, galley.clone(), MUTED);
    artist_links(ui, out, item, id, rect.min, &galley, &item.subtitle);
    rect
}

fn paragraph(ui: &mut Ui, text: &str, font: FontId, color: Color32, rows: usize) {
    let galley = fit(ui, text, font, color, ui.available_width(), rows);
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), galley.size().y), Sense::hover());
    ui.painter().galley(rect.min, galley, color);
}

fn eyebrow(ui: &mut Ui, text: &str, inset: f32) {
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 30.0), Sense::hover());
    let at = pos2(rect.left() + inset, rect.center().y);
    label(ui, at, Align2::LEFT_CENTER, text, display(18.0), MUTED, rect.width() - inset);
}

fn hover_of(ui: &Ui, response: &Response) -> f32 {
    ui.ctx()
        .animate_bool_with_time(response.id, response.hovered() || response.has_focus(), HOVER_TIME)
}

fn press(ui: &Ui, response: &Response) -> f32 {
    let down = response.is_pointer_button_down_on();
    let time = if down { PRESS_IN } else { PRESS_OUT };
    ui.ctx()
        .animate_value_with_time(response.id.with("press"), if down { PRESS_SCALE } else { 1.0 }, time)
}

fn scaled(rect: Rect, scale: f32) -> Rect {
    Rect::from_center_size(rect.center(), rect.size() * scale)
}

fn pressed_symbol(ui: &Ui, center: Pos2, symbol: &str, font: FontId, color: Color32, squeeze: f32) {
    let galley = ui.painter().layout_no_wrap(symbol.to_owned(), font, color);
    let origin = Align2::CENTER_CENTER.anchor_size(center, galley.size()).min;
    let mut shape = Shape::galley(origin, galley, color);
    if squeeze != 1.0 {
        let about_center = egui::emath::TSTransform::new(center.to_vec2() * (1.0 - squeeze), squeeze);
        shape.transform(about_center);
    }
    ui.painter().add(shape);
}

fn focus_ring(ui: &Ui, response: &Response, rect: Rect, radius: f32) {
    if response.has_focus() {
        ui.painter().rect_stroke(rect, radius, Stroke::new(1.5, ACCENT), StrokeKind::Inside);
    }
}

fn arrow_steps(ui: &Ui, response: &Response) -> i64 {
    if !response.has_focus() {
        return 0;
    }
    let filter = egui::EventFilter {
        horizontal_arrows: true,
        ..Default::default()
    };
    ui.memory_mut(|memory| memory.set_focus_lock_filter(response.id, filter));
    ui.input(|input| {
        let pressed = |key: Key| {
            if input.modifiers.is_none() {
                input.num_presses(key) as i64
            } else {
                0
            }
        };
        pressed(Key::ArrowRight) - pressed(Key::ArrowLeft)
    })
}

fn selection(rect: Rect, hover: f32) -> Shape {
    let needle = Rect::from_center_size(pos2(rect.left() + 7.5, rect.center().y), vec2(3.0, 16.0));
    Shape::Vec(vec![
        Shape::rect_filled(rect, ROW_RADIUS + 2.0, glass(255, 255, 255, (24.0 + 18.0 * hover) as u8)),
        Shape::rect_stroke(
            rect,
            ROW_RADIUS + 2.0,
            Stroke::new(1.0, veil(0.22 + 0.10 * hover)),
            StrokeKind::Inside,
        ),
        Shape::rect_filled(needle, 1.5, ACCENT),
    ])
}

fn playhead(painter: &egui::Painter, at: Pos2, held: f32, color: Color32) {
    let size = PLAYHEAD + (Vec2::splat(PLAYHEAD_HELD) - PLAYHEAD) * held;
    let rect = Rect::from_center_size(at, size);
    painter.rect_filled(rect.expand(1.5), size.x / 2.0 + 1.5, shade(0.45));
    painter.rect_filled(rect, size.x / 2.0, color);
}

fn value_bubble(ctx: &egui::Context, id: Id, tip: Pos2, text: String, opacity: f32) {
    if opacity <= 0.0 {
        return;
    }
    let mut painter = ctx.layer_painter(egui::LayerId::new(egui::Order::Tooltip, id));
    painter.set_opacity(opacity);
    let galley = painter.layout_no_wrap(text, medium(11.5), TEXT);
    let size = galley.size() + vec2(16.0, 8.0);
    let radius = size.y * 0.5;
    let room = ctx.content_rect().x_range().shrink(size.x / 2.0 + 8.0);
    let bubble = Rect::from_center_size(pos2(room.clamp(tip.x), tip.y - size.y / 2.0), size);
    painter.rect(
        bubble,
        radius,
        glass(30, 30, 34, 176),
        Stroke::new(1.0, veil(0.18)),
        StrokeKind::Inside,
    );
    let origin = centered_text_origin(bubble.center(), galley.size(), ctx.pixels_per_point());
    painter.galley(origin, galley, TEXT);
}

fn describe(response: &Response, name: &str) {
    response.widget_info(|| WidgetInfo::labeled(WidgetType::Button, true, name));
    point_at(response);
}

fn point_at(response: &Response) {
    if response.hovered() {
        response.ctx.set_cursor_icon(egui::CursorIcon::PointingHand);
    }
}

fn icon_button(ui: &Ui, rect: Rect, id: Id, symbol: &str, font: FontId, color: Color32, hint: &str) -> Response {
    let response = ui.interact(rect, id, Sense::click());
    let hover = hover_of(ui, &response);
    let squeeze = press(ui, &response);
    ui.painter()
        .circle_filled(rect.center(), rect.width() / 2.0 * squeeze, veil(0.09 * hover));
    let tone = if color == MUTED || color == FAINT {
        color.lerp_to_gamma(TEXT, hover)
    } else {
        color
    };
    pressed_symbol(ui, rect.center(), symbol, font, tone, squeeze);
    focus_ring(ui, &response, rect, rect.width() / 2.0);
    describe(&response, hint);
    response.on_hover_text(hint)
}

fn text_button(ui: &Ui, right_center: Pos2, id: Id, text: &str) -> Response {
    let galley = fit(ui, text, medium(13.0), MUTED, 120.0, 1);
    let slot = Align2::RIGHT_CENTER
        .anchor_size(right_center, galley.size())
        .expand2(vec2(10.0, 6.0));
    let response = ui.interact(slot, id, Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(slot, 14.0, veil(0.07 * hover));
    ui.painter()
        .galley_with_override_text_color(slot.shrink2(vec2(10.0, 6.0)).min, galley, MUTED.lerp_to_gamma(TEXT, hover));
    describe(&response, text);
    response
}

fn pill(ui: &Ui, at: Pos2, id: Id, symbol: &str, text: &str, primary: bool) -> Response {
    let galley = fit(ui, text, bold(14.0), if primary { ON_ACCENT } else { TEXT }, 240.0, 1);
    let rect = Rect::from_min_size(at, vec2(galley.size().x + 62.0, PILL_HEIGHT));
    let response = ui.interact(rect, id, Sense::click());
    let hover = hover_of(ui, &response);
    let body = if response.is_pointer_button_down_on() {
        rect.shrink(1.0)
    } else {
        rect
    };
    let fill = if primary {
        ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * hover)
    } else {
        GLASS_CONTROL.lerp_to_gamma(Color32::WHITE, 0.08 * hover)
    };
    let ink = if primary { ON_ACCENT } else { TEXT };
    if primary {
        ui.painter().rect_filled(body, 21.0, fill);
    } else {
        glass_pane(ui.painter(), body, 21.0, fill, hover);
    }
    ui.painter().text(
        pos2(rect.left() + 28.0, rect.center().y),
        Align2::CENTER_CENTER,
        symbol,
        solid(16.0),
        ink,
    );
    ui.painter()
        .galley(pos2(rect.left() + 42.0, rect.center().y - galley.size().y / 2.0), galley, ink);
    describe(&response, text);
    response
}

fn record(ui: &Ui, center: Pos2, radius: f32, symbol: &str, hover: f32, shown: f32) {
    let body = ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * hover).gamma_multiply(shown);
    let groove = Stroke::new(1.0, ON_ACCENT.gamma_multiply(0.3 * shown));
    ui.painter().circle_filled(center, radius, body);
    ui.painter().circle_stroke(center, radius * 0.84, groove);
    let ink = ON_ACCENT.gamma_multiply(shown);
    ui.painter()
        .text(center, Align2::CENTER_CENTER, symbol, solid((radius * 0.86).round()), ink);
}

fn record_frame(sleeve: Rect, out: f32) -> (Pos2, f32) {
    let radius = sleeve.height() * RECORD_SHARE;
    (pos2(sleeve.right() - radius + out, sleeve.center().y), radius)
}

fn sleeved_record(ui: &Ui, sleeve: Rect, out: f32) {
    if out < 0.5 {
        return;
    }
    let (center, radius) = record_frame(sleeve, out);
    ui.painter().circle(center, radius, DISC, Stroke::new(1.0, veil(0.22)));
    for groove in 1..=3 {
        let inner = radius - out * groove as f32 / 4.0;
        ui.painter().circle_stroke(center, inner, Stroke::new(1.0, veil(0.08)));
    }
}

fn vinyl(ui: &Ui, center: Pos2, radius: f32, label: Color32) {
    let painter = ui.painter();
    painter.circle(center, radius, VINYL, Stroke::new(1.0, veil(0.16)));
    for groove in [0.88, 0.76, 0.64, 0.52] {
        painter.circle_stroke(center, radius * groove, Stroke::new(1.0, shade(0.34)));
    }
    let mut sheen = egui::Mesh::default();
    for middle in [-0.9_f32, -0.9 + std::f32::consts::PI] {
        let hub = sheen.vertices.len() as u32;
        sheen.colored_vertex(center, veil(0.04));
        for step in 0..=8_u32 {
            let across = step as f32 / 4.0 - 1.0;
            let edge = center + Vec2::angled(middle + across * 0.42) * (radius - 1.0);
            sheen.colored_vertex(edge, veil(0.2 * (1.0 - across * across)));
            if step > 0 {
                sheen.add_triangle(hub, hub + step, hub + step + 1);
            }
        }
    }
    painter.add(Shape::mesh(sheen));
    painter.circle_filled(center, radius * 0.37, label);
    painter.circle_stroke(center, radius * 0.27, Stroke::new(1.0, shade(0.22)));
    painter.circle_filled(center, radius * 0.07, PANEL);
}

fn cue(ui: &Ui, cover: Rect, hover: f32) {
    if hover <= 0.0 {
        return;
    }
    ui.painter().rect_filled(cover, 5.0, shade(0.55 * hover));
    let ink = TEXT.gamma_multiply(hover);
    ui.painter()
        .text(cover.center(), Align2::CENTER_CENTER, icon::PLAY, solid(17.0), ink);
}

fn headline_size(title: &str) -> f32 {
    match title.chars().count() {
        0..=16 => 76.0,
        17..=34 => 58.0,
        _ => 44.0,
    }
}

fn headline_surely_overflows(ui: &Ui, title: &str, size: f32, width: f32, room: f32) -> bool {
    let font = display(size);
    let (natural, row) = ui.fonts_mut(|fonts| {
        let natural: f32 = title.chars().map(|letter| fonts.glyph_width(&font, letter)).sum();
        (natural * HEADLINE_KERNING_SLACK, fonts.row_height(&font))
    });
    let rows = if natural > width { 2.0 } else { 1.0 };
    natural > 2.0 * width || rows * row > room + 1.0
}

fn headline(ui: &Ui, title: &str, width: f32, room: f32, lay: impl Fn(f32) -> Arc<Galley>) -> Arc<Galley> {
    let mut size = headline_size(title);
    while size > HEADLINE_MIN && headline_surely_overflows(ui, title, size, width, room) {
        size = (size - HEADLINE_STEP).max(HEADLINE_MIN);
    }
    let mut galley = lay(size);
    while (galley.size().y > room || galley.elided) && size > HEADLINE_MIN {
        size = (size - HEADLINE_STEP).max(HEADLINE_MIN);
        galley = lay(size);
    }
    galley
}

fn artwork(ui: &Ui, art: &Art, url: &str, rect: Rect, radius: impl Into<CornerRadius>) {
    match art.get(ui.ctx(), url, rect.width()) {
        Some(picture) => egui::Image::from_texture((picture.id, rect.size()))
            .corner_radius(radius)
            .paint_at(ui, rect),
        None => drop(ui.painter().rect_filled(rect, radius, RAISED)),
    }
}

fn bars(ui: &Ui, center: Pos2, moving: bool) {
    let time = if moving { ui.input(|input| input.time) } else { 0.9 };
    for bar in 0..3 {
        let wave = (time * (5.2 + bar as f64 * 1.9) + bar as f64 * 2.1).sin() as f32;
        let x = center.x + (bar as f32 - 1.0) * 5.0;
        let top = center.y + 7.0 - (4.0 + 5.0 * (1.0 + wave));
        ui.painter()
            .rect_filled(Rect::from_min_max(pos2(x - 1.5, top), pos2(x + 1.5, center.y + 7.0)), 1.0, ACCENT);
    }
    if moving && ui.input(|input| input.focused) {
        ui.ctx().request_repaint_after(Duration::from_millis(250));
    }
}

fn clock(ms: u64) -> String {
    format!("{}:{:02}", ms / 60_000, ms / 1000 % 60)
}

fn menu_row(ui: &mut Ui, symbol: &str, font: FontId, tint: Color32, text: &str) -> Response {
    wide_row(ui, vec2(MENU_WIDTH, 38.0), symbol, font, tint, text)
}

fn wide_row(ui: &mut Ui, size: Vec2, symbol: &str, font: FontId, tint: Color32, text: &str) -> Response {
    let (rect, response) = ui.allocate_exact_size(size, Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(rect, 7.0, veil(0.08 * hover));
    let tone = if tint == ACCENT { tint } else { tint.lerp_to_gamma(TEXT, hover) };
    ui.painter()
        .text(pos2(rect.left() + 22.0, rect.center().y), Align2::CENTER_CENTER, symbol, font, tone);
    label(
        ui,
        pos2(rect.left() + 46.0, rect.center().y),
        Align2::LEFT_CENTER,
        text,
        medium(13.5),
        TEXT,
        rect.width() - 58.0,
    );
    describe(&response, text);
    response
}

fn switch_row(ui: &mut Ui, size: Vec2, symbol: &str, text: &str, on: bool) -> bool {
    let response = wide_row(ui, size, symbol, glyph(17.0), MUTED, text);
    let lit = ui.ctx().animate_bool_with_time(response.id.with("switch"), on, HOVER_TIME);
    let track = Rect::from_center_size(pos2(response.rect.right() - 27.0, response.rect.center().y), vec2(30.0, 18.0));
    ui.painter().rect_filled(track, 9.0, veil(0.16).lerp_to_gamma(ACCENT, lit));
    let knob = pos2(egui::lerp(track.left() + 9.0..=track.right() - 9.0, lit), track.center().y);
    ui.painter().circle_filled(knob, 6.0, TEXT.lerp_to_gamma(ON_ACCENT, lit));
    response.widget_info(|| WidgetInfo::selected(WidgetType::Checkbox, true, on, text));
    response.clicked()
}

fn menu_divider(ui: &mut Ui) {
    let (rect, _) = ui.allocate_exact_size(vec2(MENU_WIDTH, 11.0), Sense::hover());
    ui.painter().hline(
        rect.shrink2(vec2(8.0, 0.0)).x_range(),
        rect.center().y,
        Stroke::new(1.0, veil(0.08)),
    );
}

fn song_actions(ui: &mut Ui, cx: &mut Cx, item: &Item) {
    ui.set_width(MENU_WIDTH);
    let (head, _) = ui.allocate_exact_size(vec2(MENU_WIDTH, 56.0), Sense::hover());
    let art = Rect::from_min_size(pos2(head.left() + 8.0, head.center().y - 20.0), Vec2::splat(40.0));
    artwork(ui, cx.art, cx.covers.of(item), art, 5.0);
    let (left, width) = (art.right() + 12.0, head.right() - art.right() - 20.0);
    label(
        ui,
        pos2(left, head.center().y - 9.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(13.5),
        TEXT,
        width,
    );
    label(
        ui,
        pos2(left, head.center().y + 9.0),
        Align2::LEFT_CENTER,
        &item.subtitle,
        sans(12.5),
        MUTED,
        width,
    );
    menu_divider(ui);

    let mut choice = None;
    if menu_row(ui, icon::ARROW_BEND_DOWN_RIGHT, glyph(17.0), MUTED, "Play next").clicked() {
        choice = Some(Action::PlayNext(item.clone()));
    }
    if menu_row(ui, icon::LIST_PLUS, glyph(17.0), MUTED, "Add to queue").clicked() {
        choice = Some(Action::Enqueue(item.clone()));
    }
    let (font, tint, text) = if cx.is_liked(item) {
        (solid(17.0), ACCENT, "Remove from Liked songs")
    } else {
        (glyph(17.0), MUTED, "Add to Liked songs")
    };
    if menu_row(ui, icon::HEART, font, tint, text).clicked() {
        choice = Some(Action::Like(item.clone()));
    }
    if menu_row(ui, icon::SHARE_NETWORK, glyph(17.0), MUTED, "Share").clicked() {
        choice = Some(Action::Share(item.clone()));
    }
    if !item.artist_id.is_empty() || !item.album_id.is_empty() {
        menu_divider(ui);
    }
    if !item.artist_id.is_empty() && menu_row(ui, icon::MICROPHONE_STAGE, glyph(17.0), MUTED, "Go to artist").clicked() {
        choice = Some(Action::Go(Route::Browse(item.artist_id.clone())));
    }
    if !item.album_id.is_empty() && menu_row(ui, icon::VINYL_RECORD, glyph(17.0), MUTED, "Go to album").clicked() {
        choice = Some(Action::Go(Route::Browse(item.album_id.clone())));
    }
    if let Some(action) = choice {
        cx.out.push(action);
        ui.close();
    }
}

fn song_menu(response: &Response, cx: &mut Cx, item: &Item) {
    if item.is_song() {
        response.context_menu(|ui| song_actions(ui, cx, item));
    }
}

fn track_row(ui: &mut Ui, cx: &mut Cx, items: &[Item], index: usize, number: Option<usize>) {
    let item = &items[index];
    let (rect, response) = ui.allocate_exact_size(vec2(ui.available_width(), ROW_HEIGHT), Sense::click());
    if !ui.is_rect_visible(rect) {
        return;
    }
    let more_slot = Rect::from_center_size(pos2(rect.right() - 24.0, rect.center().y), Vec2::splat(30.0));
    let more = item
        .is_song()
        .then(|| ui.interact(more_slot, response.id.with("more"), Sense::click()));
    let more_open = more.as_ref().is_some_and(|more| egui::Popup::menu(more).is_open());
    let engaged = card_hovered(ui, rect, &response) || response.context_menu_opened() || more_open;
    let hover = ui.ctx().animate_bool_with_time(response.id, engaged, HOVER_TIME);
    let playing = cx.is_playing(item);
    let mid = rect.center().y;
    let squeeze = press(ui, &response);
    let fill = if playing {
        ACCENT.gamma_multiply(0.1 + 0.05 * hover)
    } else {
        veil(0.06 * hover)
    };
    ui.painter().rect_filled(scaled(rect, squeeze), ROW_RADIUS, fill);
    if response.has_focus() {
        ui.painter()
            .rect_stroke(rect, ROW_RADIUS, Stroke::new(1.0, MUTED), StrokeKind::Inside);
    }

    let mut left = rect.left() + 12.0;
    match number {
        Some(number) => {
            let slot = pos2(left + 12.0, mid);
            if playing {
                bars(ui, slot, !cx.paused);
            } else {
                let resting = if item.is_song() { 1.0 - hover } else { 1.0 };
                let (count, ink) = (number.to_string(), FAINT.gamma_multiply(resting));
                ui.painter().text(slot, Align2::CENTER_CENTER, count, display(19.0), ink);
                if resting < 1.0 {
                    let ink = TEXT.gamma_multiply(hover);
                    ui.painter().text(slot, Align2::CENTER_CENTER, icon::PLAY, solid(15.0), ink);
                }
            }
            left += 40.0;
        }
        None => {
            let art = scaled(Rect::from_min_size(pos2(left, mid - 20.0), Vec2::splat(40.0)), squeeze);
            artwork(ui, cx.art, cx.covers.of(item), art, if item.is_artist { 20.0 } else { 5.0 });
            if playing {
                ui.painter().rect_filled(art, 5.0, shade(0.6));
                bars(ui, art.center(), !cx.paused);
            } else if item.is_song() {
                cue(ui, art, hover);
            }
            left += 54.0;
        }
    }

    let mut right = rect.right() - 14.0;
    if let Some(more) = &more {
        if hover > 0.0 {
            let lift = hover_of(ui, more);
            ui.painter().circle_filled(more_slot.center(), 15.0, veil(0.09 * lift));
            ui.painter().text(
                more_slot.center(),
                Align2::CENTER_CENTER,
                icon::DOTS_THREE,
                glyph(19.0),
                MUTED.gamma_multiply(hover).lerp_to_gamma(TEXT, lift),
            );
        }
        describe(more, "More");
        egui::Popup::menu(more).gap(4.0).show(|ui| song_actions(ui, cx, item));
        right -= 36.0;
        label(ui, pos2(right, mid), Align2::RIGHT_CENTER, &item.duration, sans(13.0), MUTED, 60.0);
        right -= 52.0;
        let liked = cx.is_liked(item);
        if liked || hover > 0.0 {
            let slot = Rect::from_center_size(pos2(right - 14.0, mid), Vec2::splat(30.0));
            let (font, color) = if liked {
                (solid(16.0), ACCENT)
            } else {
                (glyph(16.0), MUTED.gamma_multiply(hover))
            };
            let hint = if liked { "Remove from Liked songs" } else { "Add to Liked songs" };
            if icon_button(ui, slot, response.id.with("like"), icon::HEART, font, color, hint).clicked() {
                cx.out.push(Action::Like(item.clone()));
            }
        }
        right -= 40.0;
    } else {
        ui.painter()
            .text(pos2(right - 6.0, mid), Align2::CENTER_CENTER, icon::CARET_RIGHT, glyph(14.0), FAINT);
        right -= 28.0;
    }
    if rect.width() > 700.0 && !item.extra.is_empty() {
        let column = rect.width() * 0.26;
        let galley = fit(ui, &item.extra, sans(13.0), MUTED, column - 12.0, 1);
        let album = Align2::LEFT_CENTER.anchor_size(pos2(right - column, mid), galley.size());
        ui.painter().galley(album.min, galley.clone(), MUTED);
        let shown = galley.rows.iter().map(|row| row.char_count_excluding_newline()).sum();
        let span = album_span(&item.extra, shown).filter(|_| !item.album_id.is_empty() && !item.is_artist);
        if let Some(span) = span {
            let name = span_rect(&galley, album.min, span);
            if text_link(ui, response.id.with("album"), name, album.min, &galley, "Go to album") {
                cx.out.push(Action::Go(Route::Browse(item.album_id.clone())));
            }
        }
        right -= column + 20.0;
    }

    let title = if playing { playing_ink() } else { TEXT };
    label(
        ui,
        pos2(left, mid - 10.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(14.0),
        title,
        right - left,
    );
    let artist = response.id.with("artist");
    byline(ui, cx.out, item, artist, pos2(left, mid + 10.0), sans(13.0), right - left);

    describe(&response, &item.title);
    if response.clicked() {
        cx.activate(items, index);
    }
    song_menu(&response, cx, item);
}

fn shortcut_text(key: &str) -> String {
    if cfg!(target_os = "macos") {
        format!("\u{2318}{key}")
    } else {
        format!("Ctrl+{key}")
    }
}

fn playing_ink() -> Color32 {
    ACCENT.lerp_to_gamma(TEXT, 0.18)
}

fn card(ui: &Ui, cx: &mut Cx, items: &[Item], index: usize, cell: Rect, id: Id) {
    let item = &items[index];
    let response = ui.interact(cell, id, Sense::click());
    let hover = ui.ctx().animate_bool_with_time(
        id,
        card_hovered(ui, cell, &response) || response.has_focus() || response.context_menu_opened(),
        0.14,
    );
    let playing = cx.is_playing(item);
    let flat = Rect::from_min_size(cell.min, Vec2::splat(cell.width()));
    let art = scaled(flat, press(ui, &response));
    let radius = if item.is_artist { art.width() / 2.0 } else { ART_RADIUS + 4.0 };
    let lit = if playing { 1.0 } else { hover };
    if !item.is_artist {
        sleeved_record(ui, art, RECORD_PEEK * lit);
    }
    ui.painter().add(
        Shadow {
            offset: [0, 8],
            blur: 18,
            spread: 0,
            color: shade(0.32),
        }
        .as_shape(art, radius),
    );
    artwork(ui, cx.art, cx.covers.of(item), art, radius);
    if !item.is_artist {
        ui.painter()
            .rect_stroke(art, radius, Stroke::new(1.0, veil(0.14 + 0.14 * lit)), StrokeKind::Inside);
    }
    if lit > 0.0 {
        ui.painter().rect_filled(art, radius, shade(0.28 * lit));
        if item.is_song() {
            let badge = pos2(art.right() - 32.0, art.bottom() - 26.0 - 6.0 * lit);
            let symbol = if playing && !cx.paused { icon::PAUSE } else { icon::PLAY };
            record(ui, badge, 22.0, symbol, 0.0, lit);
        }
    }
    if response.has_focus() {
        ui.painter().rect_stroke(art, radius, Stroke::new(1.5, TEXT), StrokeKind::Inside);
    }
    let title = if playing { playing_ink() } else { TEXT };
    label(
        ui,
        pos2(cell.left(), flat.bottom() + 22.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(14.0),
        title,
        cell.width(),
    );
    let below = pos2(cell.left(), flat.bottom() + 42.0);
    byline(ui, cx.out, item, id.with("artist"), below, sans(13.0), cell.width());
    describe(&response, &item.title);
    if response.clicked() {
        cx.activate(items, index);
    }
    song_menu(&response, cx, item);
}

fn compact(ui: &Ui, cx: &mut Cx, items: &[Item], index: usize, cell: Rect, id: Id, large: bool) {
    let item = &items[index];
    let response = ui.interact(cell, id, Sense::click());
    let hover = ui.ctx().animate_bool_with_time(
        id,
        card_hovered(ui, cell, &response) || response.has_focus() || response.context_menu_opened(),
        HOVER_TIME,
    );
    let playing = cx.is_playing(item);
    let squeeze = press(ui, &response);
    let body = scaled(cell, squeeze);
    let radius = ROW_RADIUS + 4.0;
    if hover > 0.005 || playing {
        let shadow_alpha = if playing { 0.16 } else { 0.14 * hover };
        ui.painter().add(
            Shadow {
                offset: [0, 3],
                blur: 12,
                spread: 0,
                color: shade(shadow_alpha),
            }
            .as_shape(body, radius),
        );
    }
    ui.painter()
        .rect_filled(body, radius, glass(22, 22, 26, (78.0 + 34.0 * hover) as u8));
    if playing {
        ui.painter().rect_filled(body, radius, ACCENT.gamma_multiply(0.14 + 0.06 * hover));
    } else {
        ui.painter().rect_filled(body, radius, veil(0.03 + 0.045 * hover));
    }
    let rim = if playing {
        ACCENT.gamma_multiply(0.45 + 0.15 * hover)
    } else {
        veil(0.10 + 0.14 * hover)
    };
    ui.painter().rect_stroke(body, radius, Stroke::new(1.0, rim), StrokeKind::Inside);
    let side = if large { HOME_COMPACT_ART } else { 48.0 };
    let art = scaled(
        Rect::from_min_size(pos2(cell.left() + 8.0, cell.center().y - side / 2.0), Vec2::splat(side)),
        squeeze,
    );
    artwork(ui, cx.art, cx.covers.of(item), art, if item.is_artist { side / 2.0 } else { 6.0 });
    if playing {
        ui.painter().rect_filled(art, 6.0, shade(0.6));
        bars(ui, art.center(), !cx.paused);
    } else if item.is_song() {
        cue(ui, art, hover);
    }
    let (left, width) = (art.right() + 14.0, cell.right() - art.right() - 26.0);
    let title = if playing { playing_ink() } else { TEXT };
    label(
        ui,
        pos2(left, cell.center().y - 10.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(14.0),
        title,
        width,
    );
    let below = pos2(left, cell.center().y + 10.0);
    byline(ui, cx.out, item, id.with("artist"), below, sans(13.0), width);
    describe(&response, &item.title);
    if response.clicked() {
        cx.activate(items, index);
    }
    song_menu(&response, cx, item);
}

fn columns(width: f32, minimum: f32, gap: f32) -> (usize, f32) {
    let count = (((width + gap) / (minimum + gap)).floor() as usize).max(1);
    (count, ((width - gap * (count - 1) as f32) / count as f32).floor())
}

fn grid(ui: &mut Ui, count: usize, columns: usize, cell: Vec2, gap: Vec2, mut paint: impl FnMut(&Ui, usize, Rect)) {
    let rows = count.div_ceil(columns);
    let height = rows as f32 * cell.y + rows.saturating_sub(1) as f32 * gap.y;
    let (area, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
    for index in 0..count {
        let offset = vec2(
            (index % columns) as f32 * (cell.x + gap.x),
            (index / columns) as f32 * (cell.y + gap.y),
        );
        let rect = Rect::from_min_size(area.min + offset, cell);
        if ui.is_rect_visible(rect) {
            paint(ui, index, rect);
        }
    }
}

#[derive(Clone, Copy)]
struct SectionState {
    numbered: bool,
    fetchable: bool,
    loading: bool,
}

#[derive(Clone, Copy)]
struct SectionLook {
    title: f32,
    home: bool,
    lead: bool,
}

impl SectionLook {
    const PLAIN: Self = Self {
        title: 26.0,
        home: false,
        lead: false,
    };

    fn gap(self) -> f32 {
        if self.home { HOME_CARD_GAP } else { CARD_GAP }
    }
}

fn continue_card(ui: &Ui, cx: &mut Cx, items: &[Item], cell: Rect, id: Id) {
    let item = &items[0];
    let response = ui.interact(cell, id, Sense::click());
    let hover = ui
        .ctx()
        .animate_bool_with_time(id, card_hovered(ui, cell, &response) || response.has_focus(), HOVER_TIME);
    let playing = cx.is_playing(item);
    glass_pane(ui.painter(), cell, CARD_RADIUS + 2.0, veil(0.06 + 0.04 * hover), hover);
    let art = Rect::from_min_size(cell.min + vec2(16.0, 16.0), Vec2::splat(CONTINUE_ART));
    artwork(
        ui,
        cx.art,
        cx.covers.of(item),
        art,
        if item.is_artist { CONTINUE_ART / 2.0 } else { ART_RADIUS },
    );
    let button = Rect::from_center_size(pos2(cell.right() - 16.0 - 20.0, cell.center().y), Vec2::splat(40.0));
    let left = art.right() + 18.0;
    let width = (button.left() - left - 14.0).max(60.0);
    let title = if playing { playing_ink() } else { TEXT };
    label(
        ui,
        pos2(left, cell.center().y - 12.0),
        Align2::LEFT_CENTER,
        &item.title,
        display(30.0),
        title,
        width,
    );
    byline(
        ui,
        cx.out,
        item,
        id.with("artist"),
        pos2(left, cell.center().y + 14.0),
        sans(14.0),
        width,
    );
    let symbol = if playing && !cx.paused { icon::PAUSE } else { icon::PLAY };
    record(ui, button.center(), 20.0, symbol, hover, 1.0);
    describe(&response, &item.title);
    if response.clicked() {
        cx.activate(items, 0);
    }
    song_menu(&response, cx, &items[0]);
}

fn section_view(ui: &mut Ui, cx: &mut Cx, section: &Section, id: Id, state: SectionState, look: SectionLook) -> bool {
    let SectionState {
        numbered,
        fetchable,
        loading,
    } = state;
    let (title, layout, items) = (section.title.as_str(), section.layout, section.items.as_slice());
    let width = ui.available_width();
    let (cards, card_width) = columns(width, CARD_MIN, look.gap());
    let (cells, cell_width) = columns(width, COMPACT_MIN, 12.0);
    let visible = match layout {
        Layout::Cards => cards,
        Layout::Compact => cells * COMPACT_ROWS,
        Layout::Tracks | Layout::Top => section.brief.unwrap_or(usize::MAX),
    };
    let lead = look.lead && layout != Layout::Top && !items.is_empty();
    let skip = usize::from(lead);
    let rest = items.len() - skip;
    let remote = fetchable && section.all.is_some();
    let foldable = remote || rest > visible;
    let mut open = ui.data(|data| data.get_temp::<bool>(id)).unwrap_or(false);
    if !title.is_empty() || foldable {
        let (row, _) = ui.allocate_exact_size(vec2(width, look.title + 12.0), Sense::hover());
        label(
            ui,
            row.left_center(),
            Align2::LEFT_CENTER,
            title,
            display(look.title),
            TEXT,
            width - 120.0,
        );
        if loading {
            egui::Spinner::new()
                .color(ACCENT)
                .paint_at(ui, Rect::from_center_size(row.right_center() - vec2(16.0, 0.0), Vec2::splat(16.0)));
        } else if foldable {
            let text = if open { "Show less" } else { "Show all" };
            if text_button(ui, row.right_center(), id.with("fold"), text).clicked() {
                open = !open;
                ui.data_mut(|data| data.insert_temp(id, open));
            }
        }
        ui.add_space(12.0);
    }
    let shown = if open { rest } else { rest.min(visible) };
    if lead {
        let height = lead_height(width);
        spread(ui, cx, items, id.with("lead"), height);
        ui.add_space(if shown > 0 { 20.0 } else { 0.0 });
    }
    match layout {
        Layout::Cards if look.home && !lead && items.len() == 1 => {
            let (cell, _) = ui.allocate_exact_size(vec2(width.min(CONTINUE_WIDTH), CONTINUE_HEIGHT), Sense::hover());
            continue_card(ui, cx, items, cell, id.with(0));
        }
        Layout::Cards => {
            let cell = vec2(card_width, card_width + CARD_TEXT);
            grid(ui, shown, cards, cell, vec2(look.gap(), 14.0), |ui, index, rect| {
                card(ui, cx, items, index + skip, rect, id.with(index + skip))
            });
        }
        Layout::Compact => {
            let cell = vec2(cell_width, if look.home { HOME_COMPACT_ROW } else { 64.0 });
            grid(ui, shown, cells, cell, vec2(12.0, 2.0), |ui, index, rect| {
                compact(ui, cx, items, index + skip, rect, id.with(index + skip), look.home)
            });
        }
        Layout::Tracks => {
            for index in skip..skip + shown {
                track_row(ui, cx, items, index, numbered.then_some(index + 1));
            }
        }
        Layout::Top => {
            let height = top_result_height(width);
            spread(ui, cx, items, id.with("top"), height);
            ui.add_space(8.0);
            for index in 1..shown {
                track_row(ui, cx, items, index, None);
            }
        }
    }
    remote && open
}

struct Spread {
    art: Rect,
    left: f32,
    top: f32,
    bottom: f32,
    title_width: f32,
    line_width: f32,
}

impl Spread {
    fn of(panel: Rect) -> Self {
        let pad = if panel.height() < 230.0 { 20.0 } else { 28.0 };
        let side = panel.height();
        let art = Rect::from_min_max(pos2(panel.right() - side, panel.top()), panel.max);
        let left = panel.left() + pad;
        Self {
            art,
            left,
            top: panel.top() + pad,
            bottom: panel.bottom() - pad,
            title_width: art.left() + side * SPREAD_TITLE_OVERLAP - left,
            line_width: art.left() + side * SPREAD_LINE_OVERLAP - left,
        }
    }
}

fn lead_height(width: f32) -> f32 {
    (width * 0.41).clamp(216.0, 320.0).round()
}

fn top_result_height(width: f32) -> f32 {
    (width * 0.3).clamp(196.0, 232.0).round()
}

fn spread(ui: &mut Ui, cx: &mut Cx, items: &[Item], id: Id, height: f32) {
    let item = &items[0];
    let (panel, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
    if !ui.is_rect_visible(panel) {
        return;
    }
    let response = ui.interact(panel, id, Sense::click());
    let engaged = card_hovered(ui, panel, &response) || response.has_focus() || response.context_menu_opened();
    let hover = ui.ctx().animate_bool_with_time(id, engaged, HOVER_TIME);
    let place = Spread::of(panel);
    let cover = cx.covers.of(item);
    let picture = cx.art.get(ui.ctx(), cover, place.art.width());
    glass_pane(ui.painter(), panel, SPREAD_RADIUS as f32, glass(24, 24, 28, 72), hover);
    if let Some(picture) = picture {
        let inset = 18.0;
        let framed = place.art.shrink(inset);
        ui.painter().add(
            Shadow {
                offset: [0, 10],
                blur: 24,
                spread: 0,
                color: shade(0.38),
            }
            .as_shape(framed, 14.0),
        );
        egui::Image::from_texture((picture.id, framed.size()))
            .corner_radius(14.0)
            .paint_at(ui, framed);
        ui.painter()
            .rect_stroke(framed, 14.0, Stroke::new(1.0, veil(0.18)), StrokeKind::Inside);
    }
    ui.painter().rect_filled(panel, SPREAD_RADIUS, veil(0.04 * hover));
    if response.has_focus() {
        ui.painter()
            .rect_stroke(panel, SPREAD_RADIUS, Stroke::new(1.5, TEXT), StrokeKind::Inside);
    }

    let (symbol, text) = if !item.is_song() {
        (icon::CARET_RIGHT, "Open")
    } else if cx.is_playing(item) && !cx.paused {
        (icon::PAUSE, "Pause")
    } else {
        (icon::PLAY, "Play")
    };
    let button_top = place.bottom - PILL_HEIGHT;
    let button = pill(ui, pos2(place.left, button_top), id.with("open"), symbol, text, item.is_song());
    if item.is_song() {
        let slot = Rect::from_center_size(button.rect.right_center() + vec2(30.0, 0.0), Vec2::splat(PILL_HEIGHT));
        ui.painter().circle_filled(slot.center(), PILL_HEIGHT / 2.0, veil(0.09));
        let more = icon_button(ui, slot, id.with("more"), icon::DOTS_THREE, glyph(21.0), TEXT, "More");
        egui::Popup::menu(&more).gap(4.0).show(|ui| song_actions(ui, cx, item));
        song_menu(&button, cx, item);
    }
    let line = pos2(place.left, button_top - 26.0);
    byline(ui, cx.out, item, id.with("artist"), line, sans(14.5), place.line_width);
    let title_bottom = line.y - 14.0;
    let title = headline(ui, &item.title, place.title_width, title_bottom - place.top, |size| {
        fit(ui, &item.title, display(size), TEXT, place.title_width, 2)
    });
    ui.painter().galley(pos2(place.left, title_bottom - title.size().y), title, TEXT);
    describe(&response, &item.title);
    if response.clicked() || button.clicked() {
        cx.activate(items, 0);
    }
    song_menu(&response, cx, item);
}

fn hero(ui: &mut Ui, cx: &mut Cx, item: &Item, symbol: Option<&str>, playable: bool, saved: Option<(bool, bool)>) -> bool {
    ui.add_space(HERO_TOP);
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), HERO_ART), Sense::hover());
    let art = Rect::from_min_size(rect.min, Vec2::splat(HERO_ART));
    let out = if item.is_artist || rect.width() < HERO_RECORD_ROOM {
        0.0
    } else {
        HERO_RECORD
    };
    sleeved_record(ui, art, out);
    match symbol {
        Some(symbol) => {
            ui.painter().rect_filled(art, 10.0, ACCENT);
            for share in [0.46, 0.39, 0.32] {
                let groove = Stroke::new(1.5, ON_ACCENT.gamma_multiply(0.18));
                ui.painter().circle_stroke(art.center(), HERO_ART * share, groove);
            }
            ui.painter()
                .text(art.center(), Align2::CENTER_CENTER, symbol, solid(80.0), ON_ACCENT);
        }
        None => artwork(ui, cx.art, &item.thumb, art, if item.is_artist { HERO_ART / 2.0 } else { 10.0 }),
    }
    let left = art.right() + out + 30.0;
    let width = (rect.right() - left).max(120.0);
    let mut bottom = rect.bottom();

    let mut at = pos2(left, bottom - 42.0);
    let mut play_clicked = false;
    if playable {
        let play = pill(ui, at, ui.id().with("hero-play"), icon::PLAY, "Play", true);
        at.x = play.rect.right() + 10.0;
        play_clicked = play.clicked();
    }
    if let Some((in_library, in_sidebar)) = saved {
        let slot = Rect::from_min_size(at, Vec2::splat(42.0));
        let (font, color, hint) = if in_library {
            (solid(19.0), ACCENT, "Remove from library")
        } else {
            (glyph(19.0), MUTED, "Save to library")
        };
        if icon_button(ui, slot, ui.id().with("hero-pin"), icon::BOOKMARK_SIMPLE, font, color, hint).clicked() {
            cx.out.push(Action::Pin(item.clone()));
        }
        at.x = slot.right() + 10.0;
        let pin_slot = Rect::from_min_size(at, Vec2::splat(42.0));
        let (pin_font, pin_color, pin_hint) = if in_sidebar {
            (solid(18.0), ACCENT, "Remove from sidebar")
        } else {
            (glyph(18.0), MUTED, "Add to sidebar")
        };
        if icon_button(
            ui,
            pin_slot,
            ui.id().with("hero-sidebar-pin"),
            icon::PUSH_PIN,
            pin_font,
            pin_color,
            pin_hint,
        )
        .clicked()
        {
            cx.out.push(Action::ToggleSidebarPin(item.clone()));
        }
        at.x = pin_slot.right() + 10.0;
    }
    let share = Rect::from_min_size(at, Vec2::splat(42.0));
    if symbol.is_none()
        && icon_button(
            ui,
            share,
            ui.id().with("hero-share"),
            icon::SHARE_NETWORK,
            glyph(19.0),
            MUTED,
            "Copy link",
        )
        .clicked()
    {
        cx.out.push(Action::Share(item.clone()));
    }
    bottom -= 60.0;

    for (text, font, color, linked) in [(&item.subtitle, sans(14.0), MUTED, false), (&item.extra, medium(15.0), TEXT, true)] {
        if !text.is_empty() {
            let galley = fit(ui, text, font, color, width, 1);
            let line = Align2::LEFT_BOTTOM.anchor_size(pos2(left, bottom), galley.size());
            ui.painter().galley(line.min, galley.clone(), color);
            if linked {
                artist_links(ui, cx.out, item, ui.id().with("hero-artist"), line.min, &galley, text);
            }
            bottom = line.top() - 5.0;
        }
    }
    let room = bottom - rect.top();
    let title = headline(ui, &item.title, width, room, |size| {
        fit(ui, &item.title, display(size), TEXT, width, 2)
    });
    ui.painter().galley(pos2(left, bottom - title.size().y), title, TEXT);
    play_clicked
}

fn skeleton(ui: &mut Ui, lead: bool) {
    let pulse = veil(0.05 + 0.025 * (ui.input(|input| input.time) * 3.2).sin() as f32);
    if ui.input(|input| input.focused) {
        ui.ctx().request_repaint_after(Duration::from_millis(200));
    }
    let (count, side) = columns(ui.available_width(), CARD_MIN, CARD_GAP);
    for block in 0..2 {
        let (heading, _) = ui.allocate_exact_size(vec2(ui.available_width(), 32.0), Sense::hover());
        ui.painter()
            .rect_filled(Rect::from_min_size(heading.min + vec2(0.0, 5.0), vec2(190.0, 22.0)), 6.0, pulse);
        ui.add_space(12.0);
        if lead && block == 0 {
            let height = lead_height(ui.available_width());
            let (panel, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
            ui.painter().rect_filled(panel, SPREAD_RADIUS, pulse);
            ui.add_space(HOME_SECTION_GAP);
            continue;
        }
        grid(
            ui,
            count,
            count,
            vec2(side, side + CARD_TEXT),
            vec2(CARD_GAP, 0.0),
            |ui, _, cell| {
                ui.painter()
                    .rect_filled(Rect::from_min_size(cell.min, Vec2::splat(side)), ART_RADIUS, pulse);
                ui.painter().rect_filled(
                    Rect::from_min_size(cell.min + vec2(0.0, side + 14.0), vec2(side * 0.7, 13.0)),
                    4.0,
                    pulse,
                );
                ui.painter().rect_filled(
                    Rect::from_min_size(cell.min + vec2(0.0, side + 35.0), vec2(side * 0.45, 12.0)),
                    4.0,
                    pulse,
                );
            },
        );
        ui.add_space(32.0);
    }
}

fn message(ui: &mut Ui, symbol: &str, title: &str, hint: &str) -> Rect {
    ui.add_space(72.0);
    let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 132.0), Sense::hover());
    let center = rect.center_top();
    ui.painter().circle_filled(center + vec2(0.0, 34.0), 34.0, veil(0.06));
    ui.painter()
        .circle_stroke(center + vec2(0.0, 34.0), 28.0, Stroke::new(1.0, veil(0.08)));
    ui.painter()
        .text(center + vec2(0.0, 34.0), Align2::CENTER_CENTER, symbol, glyph(30.0), MUTED);
    label(
        ui,
        center + vec2(0.0, 92.0),
        Align2::CENTER_CENTER,
        title,
        display(28.0),
        TEXT,
        rect.width(),
    );
    label(
        ui,
        center + vec2(0.0, 121.0),
        Align2::CENTER_CENTER,
        hint,
        sans(14.0),
        MUTED,
        rect.width(),
    );
    rect
}

fn local(ui: &mut Ui, cx: &mut Cx, title: &str, symbol: &str, items: &[Item], empty: [&str; 2], clearable: bool) {
    let count = if items.len() == 1 {
        "1 song".to_owned()
    } else {
        format!("{} songs", items.len())
    };
    let header = Item {
        title: title.to_owned(),
        subtitle: count,
        ..Item::default()
    };
    let play_row_end = pos2(ui.max_rect().right(), ui.cursor().top() + HERO_TOP + HERO_ART - 21.0);
    if hero(ui, cx, &header, Some(symbol), !items.is_empty(), None) {
        cx.out.push(Action::Play(items.to_vec(), 0));
    }
    if clearable && !items.is_empty() && text_button(ui, play_row_end, ui.id().with("clear"), "Clear history").clicked() {
        cx.out.push(Action::ClearHistory);
    }
    ui.add_space(28.0);
    if items.is_empty() {
        message(ui, symbol, empty[0], empty[1]);
    }
    for index in 0..items.len() {
        track_row(ui, cx, items, index, None);
    }
}

fn page(
    ui: &mut Ui,
    cx: &mut Cx,
    load: Option<&Load>,
    pinned: &[Item],
    sidebar: &crate::library::SidebarLayout,
    query: Option<&str>,
    filter: Option<SearchFilter>,
) {
    match load {
        Some(Load::Ready(page)) => {
            if let Some(header) = &page.header {
                let saved = pinned.iter().any(|item| item.browse_id == header.browse_id);
                let in_sidebar = sidebar.shows_in_sidebar(&header.browse_id);
                let playable = page.sections.iter().flat_map(|section| &section.items).any(Item::is_song);
                if hero(ui, cx, header, None, playable, Some((saved, in_sidebar))) {
                    cx.out.push(Action::Play(page.songs(), 0));
                }
                ui.add_space(8.0);
            }
            if let (true, Some(query)) = (page.sections.is_empty(), query) {
                message(
                    ui,
                    icon::MAGNIFYING_GLASS,
                    &format!("Nothing found for \"{query}\""),
                    "Check the spelling or try fewer words.",
                );
            }
            let active_filter = filter.unwrap_or(SearchFilter::All);
            if let Some(cur) = filter
                && page.sections.len() > 1
            {
                ui.add_space(4.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    for (kind, text) in [
                        (SearchFilter::All, "All"),
                        (SearchFilter::Songs, "Songs"),
                        (SearchFilter::Videos, "Videos & remixes"),
                        (SearchFilter::Other, "Albums & more"),
                    ] {
                        let active = cur == kind;
                        let g = ui.painter().layout_no_wrap(text.to_owned(), medium(12.0), if active { ON_ACCENT } else { MUTED });
                        let size = vec2(g.size().x + 24.0, 28.0);
                        let (r, resp) = ui.allocate_exact_size(size, Sense::click());
                        let hov = hover_of(ui, &resp);
                        ui.painter().rect_filled(
                            r,
                            14.0,
                            if active { ACCENT } else { veil(0.08 + 0.06 * hov) },
                        );
                        centered_galley(ui, r, g, if active { ON_ACCENT } else if hov > 0.1 { TEXT } else { MUTED });
                        if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                            cx.out.push(Action::SearchFilter(kind));
                        }
                    }
                });
                ui.add_space(12.0);
            }
            let shown_sections: Vec<(usize, &Section)> = page
                .sections
                .iter()
                .enumerate()
                .filter(|(_, s)| match active_filter {
                    SearchFilter::All => true,
                    SearchFilter::Songs => s.title.eq_ignore_ascii_case("Songs") || s.title.eq_ignore_ascii_case("Top result"),
                    SearchFilter::Videos => s.title.eq_ignore_ascii_case("Videos & remixes") || s.title.eq_ignore_ascii_case("Top result"),
                    SearchFilter::Other => {
                        s.title.eq_ignore_ascii_case("Albums, playlists & artists") || s.title.eq_ignore_ascii_case("Top result")
                    }
                })
                .collect();
            for (shown_idx, (index, section)) in shown_sections.into_iter().enumerate() {
                let home = page.header.is_none() && query.is_none();
                ui.add_space(match (shown_idx == 0 && page.header.is_none(), home) {
                    (true, _) => 4.0,
                    (false, true) => HOME_SECTION_GAP,
                    _ => 36.0,
                });
                let look = if home {
                    SectionLook {
                        title: if index == 0 { 38.0 } else { 30.0 },
                        home: true,
                        lead: index == 0 && cx.single,
                    }
                } else {
                    SectionLook::PLAIN
                };
                let numbered = section.layout == Layout::Tracks
                    && page
                        .header
                        .as_ref()
                        .is_some_and(|header| !header.is_artist && section.items.iter().all(|item| item.thumb == header.thumb));
                let id = ui.id().with(index);
                let loading = cx.loading_sections.contains(&index);
                if section_view(
                    ui,
                    cx,
                    section,
                    id,
                    SectionState {
                        numbered,
                        fetchable: page.header.as_ref().is_some_and(|header| header.is_artist),
                        loading,
                    },
                    look,
                ) {
                    cx.out.push(Action::ShowAll(index));
                }
            }
            if page.partial {
                ui.add_space(30.0);
                skeleton(ui, false);
            }
        }
        Some(Load::Failed(error)) => {
            let rect = message(ui, icon::WARNING_CIRCLE, "This page did not load", error);
            ui.add_space(12.0);
            let (row, _) = ui.allocate_exact_size(vec2(rect.width(), 42.0), Sense::hover());
            if pill(
                ui,
                pos2(row.center().x - 70.0, row.top()),
                ui.id().with("retry"),
                icon::ARROW_CLOCKWISE,
                "Try again",
                false,
            )
            .clicked()
            {
                cx.out.push(Action::Reload);
            }
        }
        _ => skeleton(ui, cx.single && query.is_none()),
    }
}

fn mood_target(tint: Option<Color32>, floor: Color32, luminance: f32) -> Color32 {
    let target = tint.map_or(floor, |tint| {
        let mut color = Hsva::from(tint);
        if color.v < 0.2 || color.s < 0.08 {
            return floor.lerp_to_gamma(tint, 0.6);
        }
        color.s = color.s.clamp(0.55, 0.8);
        color.v = 1.0;
        let linear = egui::Rgba::from(Color32::from(color));
        let scale = luminance.min(WASH_LUMINANCE) / luminance_of(linear);
        Color32::from(egui::Rgba::from_rgb(
            (linear.r() * scale).min(1.0),
            (linear.g() * scale).min(1.0),
            (linear.b() * scale).min(1.0),
        ))
    });
    dimmed(target, WASH_LUMINANCE)
}

fn mood(ui: &Ui, name: &str, tint: Option<Color32>, floor: Color32, brightness: f32) -> Color32 {
    let target = mood_target(tint, floor, brightness);
    let channel = |index: usize, value: u8| ui.ctx().animate_value_with_time(Id::new((name, index)), value as f32, 0.6) as u8;
    Color32::from_rgb(channel(0, target.r()), channel(1, target.g()), channel(2, target.b()))
}

fn luminance_of(linear: egui::Rgba) -> f32 {
    0.2126 * linear.r() + 0.7152 * linear.g() + 0.0722 * linear.b()
}

fn luminance(color: Color32) -> f32 {
    luminance_of(egui::Rgba::from(color))
}

fn dimmed(color: Color32, limit: f32) -> Color32 {
    let scale = limit / luminance(color);
    if scale >= 1.0 {
        return color;
    }
    let linear = egui::Rgba::from(color);
    Color32::from(egui::Rgba::from_rgb(linear.r() * scale, linear.g() * scale, linear.b() * scale))
}

fn wash(painter: &egui::Painter, rect: Rect, top: Color32, bottom: Color32) {
    if top != bottom {
        gradient(painter, rect, [top, top, bottom, bottom]);
    }
}

fn fade_across(painter: &egui::Painter, rect: Rect, left: Color32, right: Color32) {
    gradient(painter, rect, [left, right, left, right]);
}

fn gradient(painter: &egui::Painter, rect: Rect, corners: [Color32; 4]) {
    let mut mesh = egui::Mesh::default();
    let places = [rect.left_top(), rect.right_top(), rect.left_bottom(), rect.right_bottom()];
    for (place, color) in places.into_iter().zip(corners) {
        mesh.colored_vertex(place, color);
    }
    mesh.add_triangle(0, 1, 2);
    mesh.add_triangle(1, 2, 3);
    painter.add(Shape::mesh(mesh));
}

fn entrance(ui: &Ui, scene: Id) -> f32 {
    let now = ui.input(|input| input.time);
    let started = ui.data_mut(|data| {
        let shown = data.get_temp_mut_or_insert_with(Id::new("entrance"), || (scene, f64::NEG_INFINITY));
        if shown.0 != scene {
            *shown = (scene, now);
        }
        shown.1
    });
    let progress = ((now - started) / PAGE_FADE).min(1.0) as f32;
    if progress < 1.0 {
        ui.ctx().request_repaint();
    }
    progress * (2.0 - progress)
}

fn sticky(ui: &Ui, strip: Rect, title: &str, playable: bool) -> bool {
    ui.interact(strip, Id::new("sticky"), Sense::click());
    let mid = strip.bottom() - STICKY_HEIGHT / 2.0;
    let mut left = strip.left() + PAGE_MARGIN as f32;
    let mut clicked = false;
    if playable {
        let slot = Rect::from_center_size(pos2(left + 20.0, mid), Vec2::splat(40.0));
        let play = ui.interact(slot, Id::new("sticky-play"), Sense::click());
        let hover = hover_of(ui, &play);
        let pressed = if play.is_pointer_button_down_on() { 1.0 } else { 0.0 };
        record(ui, slot.center(), 19.0 + hover - pressed, icon::PLAY, hover, 1.0);
        describe(&play, "Play");
        clicked = play.clicked();
        left = slot.right() + 16.0;
    }
    let width = strip.right() - left - PAGE_MARGIN as f32;
    label(ui, pos2(left, mid), Align2::LEFT_CENTER, title, display(28.0), TEXT, width);
    ui.painter()
        .hline(strip.x_range(), strip.bottom() - 0.5, Stroke::new(1.0, veil(0.07)));
    clicked
}

fn window_resize_edges(ctx: &egui::Context) {
    if ctx.input(|input| input.viewport().maximized.unwrap_or(false)) {
        return;
    }
    let Some(pos) = ctx.input(|input| input.pointer.hover_pos()) else {
        return;
    };
    let rect = ctx.content_rect();
    let edge = 6.0;
    let left = pos.x <= rect.left() + edge;
    let right = pos.x >= rect.right() - edge;
    let top = pos.y <= rect.top() + edge;
    let bottom = pos.y >= rect.bottom() - edge;
    let (dir, cursor) = match (left, right, top, bottom) {
        (true, _, true, _) => (egui::ResizeDirection::NorthWest, egui::CursorIcon::ResizeNwSe),
        (_, true, true, _) => (egui::ResizeDirection::NorthEast, egui::CursorIcon::ResizeNeSw),
        (true, _, _, true) => (egui::ResizeDirection::SouthWest, egui::CursorIcon::ResizeNeSw),
        (_, true, _, true) => (egui::ResizeDirection::SouthEast, egui::CursorIcon::ResizeNwSe),
        (true, _, _, _) => (egui::ResizeDirection::West, egui::CursorIcon::ResizeHorizontal),
        (_, true, _, _) => (egui::ResizeDirection::East, egui::CursorIcon::ResizeHorizontal),
        (_, _, true, _) => (egui::ResizeDirection::North, egui::CursorIcon::ResizeVertical),
        (_, _, _, true) => (egui::ResizeDirection::South, egui::CursorIcon::ResizeVertical),
        _ => return,
    };
    ctx.set_cursor_icon(cursor);
    if ctx.input(|input| input.pointer.primary_pressed()) {
        ctx.send_viewport_cmd(egui::ViewportCommand::BeginResize(dir));
    }
}

fn header_bar(app: &mut App, ui: &mut Ui, out: &mut Vec<Action>) {
    let bar = ui.max_rect();
    let unclipped = ui.painter().with_clip_rect(ui.ctx().content_rect());
    glass_pane(&unclipped, bar, ISLAND_RADIUS, GLASS_PANEL, 0.0);
    if cfg!(windows) {
        let drag = ui.interact(bar, Id::new("header-drag"), Sense::click_and_drag());
        if drag.double_clicked() {
            let maximized = ui.input(|input| input.viewport().maximized.unwrap_or(false));
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Maximized(!maximized));
        } else if drag.drag_started_by(egui::PointerButton::Primary) {
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::StartDrag);
        }
    }
    let mid = bar.center().y;
    let mut left = bar.left() + 18.0;

    mark(ui, pos2(left + 11.0, mid), 11.5);
    left += 30.0;
    if bar.width() >= 1060.0 {
        let title = ui.painter().layout_no_wrap(APP_NAME.to_owned(), display(22.0), TEXT);
        let title_w = title.size().x;
        ui.painter().galley(pos2(left, mid - title.size().y * 0.5), title, TEXT);
        left += title_w + 16.0;
    } else {
        left += 6.0;
    }

    let hist_capsule = Rect::from_min_size(pos2(left, mid - 16.0), vec2(62.0, 32.0));
    ui.painter().rect(
        hist_capsule,
        16.0,
        glass(255, 255, 255, 16),
        Stroke::new(1.0_f32, veil(0.14)),
        StrokeKind::Inside,
    );
    left += 4.0;
    for (symbol, enabled, action, hint) in [
        (icon::CARET_LEFT, app.at > 0, Action::Back, "Back"),
        (icon::CARET_RIGHT, app.at + 1 < app.history.len(), Action::Forward, "Forward"),
    ] {
        let slot = Rect::from_center_size(pos2(left + 13.0, mid), Vec2::splat(26.0));
        if !enabled {
            ui.painter().text(
                slot.center(),
                Align2::CENTER_CENTER,
                symbol,
                glyph(13.5),
                FAINT.gamma_multiply(0.45),
            );
        } else if icon_button(ui, slot, Id::new(hint), symbol, glyph(13.5), MUTED, hint).clicked() {
            out.push(action);
        }
        left += 28.0;
    }
    left = hist_capsule.right() + 12.0;

    let nav_items = [
        (icon::HOUSE, "Home", Route::Home),
        (icon::BOOKS, "Library", Route::Library),
        (icon::HEART, "Liked", Route::Liked),
        (icon::CLOCK_COUNTER_CLOCKWISE, "Recent", Route::Recent),
        (icon::USERS_THREE, "Together", Route::Together),
        (icon::GAME_CONTROLLER, "Quiz", Route::Quiz),
        (icon::ARROW_CIRCLE_UP, "Updates", Route::Updates),
    ];
    let nav_bg = ui.painter().add(Shape::Noop);
    let nav_start = left;
    left += 4.0;
    let active_accent = accent_color(app, ui.ctx());
    for (symbol, text, route) in nav_items {
        let active = *app.route() == route;
        let icon_only = matches!(route, Route::Together | Route::Quiz | Route::Updates) && bar.width() < 1340.0;
        let galley = (!icon_only).then(|| {
            fit(
                ui,
                text,
                if active { bold(13.0) } else { medium(13.0) },
                if active { TEXT } else { MUTED },
                80.0,
                1,
            )
        });
        let pill_w = galley.as_ref().map_or(32.0, |g| g.size().x + 42.0);
        let pill = Rect::from_min_size(pos2(left, mid - 15.0), vec2(pill_w, 30.0));
        let response = ui.interact(pill, Id::new(("hdr-nav", text)), Sense::click());
        let hover = hover_of(ui, &response);
        if active {
            ui.painter().rect_filled(pill, 15.0, glass(255, 255, 255, 40));
            ui.painter()
                .rect_stroke(pill, 15.0, Stroke::new(1.0_f32, veil(0.28)), StrokeKind::Inside);
        } else if hover > 0.01 {
            ui.painter().rect_filled(pill, 15.0, veil(0.08 * hover));
        }
        let icon_color = if active { ACCENT } else { MUTED.lerp_to_gamma(TEXT, hover) };
        let icon_font = if active { solid(14.0) } else { glyph(14.0) };
        let icon_pos = if icon_only { pill.center() } else { pos2(pill.left() + 17.0, mid) };
        ui.painter().text(icon_pos, Align2::CENTER_CENTER, symbol, icon_font, icon_color);
        if let Some(galley) = galley {
            let ink = if active { TEXT } else { MUTED.lerp_to_gamma(TEXT, hover) };
            ui.painter()
                .galley(pos2(pill.left() + 30.0, mid - galley.size().y * 0.5), galley, ink);
        }
        if route == Route::Updates && (app.update.is_some() || app.updates_unread) {
            ui.painter().circle_filled(pos2(icon_pos.x + 8.0, mid - 7.0), 3.0, active_accent);
        }
        if route == Route::Together && app.listen.state.is_some() {
            ui.painter().circle_filled(pos2(icon_pos.x + 8.0, mid - 7.0), 3.0, rgb(0x4EC286));
        }
        describe(&response, text);
        if response.clicked() {
            out.push(Action::Go(route));
        }
        left += pill_w + 2.0;
    }
    let nav_rect = Rect::from_min_max(pos2(nav_start, mid - 19.0), pos2(left + 2.0, mid + 19.0));
    ui.painter().set(
        nav_bg,
        RectShape::new(
            nav_rect,
            19.0,
            glass(255, 255, 255, 14),
            Stroke::new(1.0_f32, veil(0.14)),
            StrokeKind::Inside,
        ),
    );
    left = nav_rect.right();

    let mut right = bar.right() - 14.0;
    if cfg!(windows) {
        let win_bg = ui.painter().add(Shape::Noop);
        let win_right = right;
        let maximized = ui.input(|input| input.viewport().maximized.unwrap_or(false));
        right -= 4.0;
        let close_slot = Rect::from_center_size(pos2(right - 15.0, mid), Vec2::splat(28.0));
        let close_resp = ui.interact(close_slot, Id::new("win-close"), Sense::click());
        let close_hover = hover_of(ui, &close_resp);
        if close_hover > 0.01 {
            ui.painter()
                .rect_filled(close_slot, 14.0, glass(232, 75, 75, (210.0 * close_hover) as u8));
        }
        ui.painter().text(
            close_slot.center(),
            Align2::CENTER_CENTER,
            icon::X,
            glyph(13.5),
            MUTED.lerp_to_gamma(Color32::WHITE, close_hover),
        );
        if close_resp.clicked() {
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Close);
        }
        right = close_slot.left() - 2.0;

        let max_slot = Rect::from_center_size(pos2(right - 15.0, mid), Vec2::splat(28.0));
        let max_icon = if maximized { icon::COPY } else { icon::SQUARE };
        if icon_button(
            ui,
            max_slot,
            Id::new("win-maximize"),
            max_icon,
            glyph(12.5),
            MUTED,
            if maximized { "Restore" } else { "Maximize" },
        )
        .clicked()
        {
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Maximized(!maximized));
        }
        right = max_slot.left() - 2.0;

        let min_slot = Rect::from_center_size(pos2(right - 15.0, mid), Vec2::splat(28.0));
        if icon_button(ui, min_slot, Id::new("win-minimize"), icon::MINUS, glyph(13.5), MUTED, "Minimize").clicked() {
            ui.ctx().send_viewport_cmd(egui::ViewportCommand::Minimized(true));
        }
        let win_rect = Rect::from_min_max(pos2(min_slot.left() - 4.0, mid - 18.0), pos2(win_right, mid + 18.0));
        ui.painter().set(
            win_bg,
            RectShape::new(
                win_rect,
                18.0,
                glass(255, 255, 255, 16),
                Stroke::new(1.0_f32, veil(0.14)),
                StrokeKind::Inside,
            ),
        );
        right = win_rect.left() - 8.0;
    }
    let util_bg = ui.painter().add(Shape::Noop);
    let util_right = right;
    right -= 4.0;
    let settings_slot = Rect::from_center_size(pos2(right - 16.0, mid), Vec2::splat(30.0));
    let settings_tone = if *app.route() == Route::Settings { ACCENT } else { MUTED };
    if icon_button(
        ui,
        settings_slot,
        Id::new("hdr-settings"),
        icon::GEAR_SIX,
        glyph(16.0),
        settings_tone,
        "Settings",
    )
    .clicked()
    {
        out.push(Action::Go(Route::Settings));
    }
    right = settings_slot.left() - 2.0;

    let avatar_slot = Rect::from_center_size(pos2(right - 16.0, mid), Vec2::splat(30.0));
    match &app.saved.account {
        Some(account) => {
            let response = ui.interact(avatar_slot, Id::new("hdr-account"), Sense::click());
            artwork(
                ui,
                &app.art,
                &account.photo,
                Rect::from_center_size(avatar_slot.center(), Vec2::splat(24.0)),
                12.0,
            );
            describe(&response, &account.name);
            let response = response.on_hover_text(&account.name);
            egui::Popup::menu(&response).gap(8.0).align(egui::RectAlign::BOTTOM_END).show(|ui| {
                ui.set_width(MENU_WIDTH);
                if app.accounts.len() > 1 {
                    for channel in &app.accounts {
                        let chosen = channel.page == account.page;
                        let symbol = if chosen { icon::CHECK } else { "" };
                        let row = menu_row(ui, symbol, glyph(15.0), ACCENT, &channel.name);
                        row.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, true, chosen, &channel.name));
                        if row.clicked() && !chosen {
                            out.push(Action::SwitchAccount(channel.clone()));
                            ui.close();
                        }
                    }
                    menu_divider(ui);
                }
                if menu_row(ui, icon::SIGN_OUT, glyph(16.0), MUTED, "Sign out").clicked() {
                    out.push(Action::SignOut);
                    ui.close();
                }
            });
        }
        None => {
            if icon_button(
                ui,
                avatar_slot,
                Id::new("hdr-sign-in"),
                icon::USER_CIRCLE,
                glyph(19.0),
                MUTED,
                "Sign in",
            )
            .clicked()
            {
                out.push(Action::OpenSignIn);
            }
        }
    }
    right = avatar_slot.left() - 2.0;

    let queue_open = app.queue_shown() && !queue_dismissed(ui.ctx());
    let queue_slot = Rect::from_center_size(pos2(right - 16.0, mid), Vec2::splat(30.0));
    if icon_button(
        ui,
        queue_slot,
        Id::new("hdr-queue"),
        icon::QUEUE,
        glyph(16.0),
        if queue_open { ACCENT } else { MUTED },
        "Now playing panel",
    )
    .clicked()
    {
        toggle_queue(ui.ctx(), out);
    }
    right = queue_slot.left() - 2.0;

    let sidebar_open = !app.saved.sidebar.collapsed;
    let sidebar_slot = Rect::from_center_size(pos2(right - 16.0, mid), Vec2::splat(30.0));
    if icon_button(
        ui,
        sidebar_slot,
        Id::new("hdr-sidebar"),
        icon::SIDEBAR_SIMPLE,
        glyph(16.0),
        if sidebar_open { TEXT } else { MUTED },
        &format!("Pinned sidebar ({})", shortcut_text("B")),
    )
    .clicked()
    {
        out.push(Action::SidebarCollapsed(sidebar_open));
    }
    let util_rect = Rect::from_min_max(pos2(sidebar_slot.left() - 4.0, mid - 18.0), pos2(util_right, mid + 18.0));
    ui.painter().set(
        util_bg,
        RectShape::new(
            util_rect,
            18.0,
            glass(255, 255, 255, 16),
            Stroke::new(1.0_f32, veil(0.14)),
            StrokeKind::Inside,
        ),
    );
    right = util_rect.left() - 10.0;

    let bg_label = if bar.width() >= 1140.0 {
        Some(ui.painter().layout_no_wrap("Theme".to_owned(), medium(12.5), TEXT))
    } else {
        None
    };
    let bg_w = match &bg_label {
        Some(g) => g.size().x + 42.0,
        None => 36.0,
    };
    let bg_slot = Rect::from_min_size(pos2(right - bg_w, mid - 18.0), vec2(bg_w, 36.0));
    let bg_button = ui.interact(bg_slot, Id::new("backdrop-picker"), Sense::click());
    let bg_hover = hover_of(ui, &bg_button);
    ui.painter().rect(
        bg_slot,
        18.0,
        glass(255, 255, 255, (20.0 + 18.0 * bg_hover) as u8),
        Stroke::new(1.0, veil(0.18 + 0.10 * bg_hover)),
        StrokeKind::Inside,
    );
    if let Some(galley) = bg_label {
        ui.painter().text(
            pos2(bg_slot.left() + 17.0, mid),
            Align2::CENTER_CENTER,
            icon::IMAGES,
            glyph(15.0),
            ACCENT,
        );
        ui.painter()
            .galley(pos2(bg_slot.left() + 30.0, mid - galley.size().y * 0.5), galley, TEXT);
    } else {
        ui.painter()
            .text(bg_slot.center(), Align2::CENTER_CENTER, icon::IMAGES, glyph(15.0), ACCENT);
    }
    describe(&bg_button, "Background & wallpapers");
    let bg_button = bg_button.on_hover_text("Background & wallpapers");
    egui::Popup::menu(&bg_button)
        .gap(8.0)
        .align(egui::RectAlign::BOTTOM_END)
        .show(|ui| {
            ui.set_width(MENU_WIDTH + 20.0);
            backdrop_controls(ui, app, out);
        });
    right = bg_slot.left() - 14.0;

    let avail = (right - left - 16.0).max(160.0);
    let width = avail.min(520.0);
    let field_left = (bar.center().x - width * 0.5).clamp(left + 8.0, (right - 8.0 - width).max(left + 8.0));
    let field = Rect::from_min_size(pos2(field_left, mid - 18.0), vec2(width, 36.0));
    let background = ui.painter().add(Shape::Noop);
    ui.painter().text(
        pos2(field.left() + 18.0, mid),
        Align2::CENTER_CENTER,
        icon::MAGNIFYING_GLASS,
        glyph(15.0),
        MUTED,
    );
    let show_hint = field.width() >= 260.0;
    let input_right = if !app.query.is_empty() {
        field.right() - 36.0
    } else if show_hint {
        field.right() - 56.0
    } else {
        field.right() - 14.0
    };
    let input = Rect::from_min_max(pos2(field.left() + 36.0, field.top()), pos2(input_right, field.bottom()));
    let layout = egui::Layout::left_to_right(Align::Center);
    let response = ui
        .scope_builder(UiBuilder::new().max_rect(input).layout(layout), |ui| {
            let edit = egui::TextEdit::singleline(&mut app.query)
                .id(Id::new("search"))
                .frame(false)
                .margin(Margin::ZERO)
                .desired_width(input.width())
                .font(sans(13.5))
                .text_color(TEXT)
                .hint_text(RichText::new("Search music, lyrics, or paste a link").color(FAINT));
            ui.add(edit)
        })
        .inner;
    if std::mem::take(&mut app.focus_search) {
        response.request_focus();
        let id = response.id;
        if let Some(mut state) = egui::TextEdit::load_state(ui.ctx(), id) {
            let end = egui::text::CCursor::new(app.query.chars().count());
            state
                .cursor
                .set_char_range(Some(egui::text::CCursorRange::two(egui::text::CCursor::new(0), end)));
            state.store(ui.ctx(), id);
        }
    }
    if response.changed() {
        app.typed = Some(Instant::now());
        app.search_history_open = true;
        app.search_cursor = None;
    }
    if response.gained_focus() {
        app.search_history_open = true;
    }
    if ui.input(|input| input.key_pressed(Key::Escape)) {
        app.search_history_open = false;
        app.search_cursor = None;
    }
    let query = app.query.trim().to_owned();
    let needle = query.to_ascii_lowercase();
    let mut rows: Vec<(String, bool)> = Vec::new();
    let hist_limit = if needle.is_empty() { 8 } else { 3 };
    for entry in &app.saved.search_history {
        if rows.len() >= hist_limit {
            break;
        }
        if needle.is_empty() || entry.to_ascii_lowercase().contains(&needle) {
            rows.push((entry.clone(), true));
        }
    }
    if !needle.is_empty() {
        for s in &app.search_suggestions {
            if rows.len() >= 8 {
                break;
            }
            if !rows.iter().any(|(r, _)| r.eq_ignore_ascii_case(s)) {
                rows.push((s.clone(), false));
            }
        }
    }
    if app.search_history_open && !rows.is_empty() {
        if ui.input(|i| i.key_pressed(Key::ArrowDown)) {
            let next = app.search_cursor.map_or(0, |c| (c + 1) % rows.len());
            app.search_cursor = Some(next);
        } else if ui.input(|i| i.key_pressed(Key::ArrowUp)) {
            let prev = app.search_cursor.map_or(rows.len() - 1, |c| (c + rows.len() - 1) % rows.len());
            app.search_cursor = Some(prev);
        }
    }
    if response.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter)) {
        let chosen = app
            .search_cursor
            .and_then(|c| rows.get(c))
            .map(|(text, _)| text.clone())
            .filter(|_| app.search_history_open)
            .unwrap_or_else(|| query.clone());
        if !chosen.is_empty() {
            app.typed = None;
            app.search_history_open = false;
            app.search_cursor = None;
            out.push(Action::SubmitSearch(chosen));
        }
    }
    let focus = ui.ctx().animate_bool_with_time(Id::new("search-focus"), response.has_focus(), 0.12);
    let stroke = Stroke::new(1.0 + 0.5 * focus, veil(0.14 + 0.30 * focus));
    ui.painter().set(
        background,
        RectShape::new(
            field,
            18.0,
            glass(255, 255, 255, (20.0 + 20.0 * focus) as u8),
            stroke,
            StrokeKind::Inside,
        ),
    );
    if response.has_focus() && crate::links::parse(&query).is_some() {
        let key = pos2(field.right() - 44.0, mid);
        ui.painter()
            .text(key, Align2::CENTER_CENTER, icon::ARROW_ELBOW_DOWN_LEFT, glyph(14.0), ACCENT);
    }
    let trailing = pos2(field.right() - 20.0, mid);
    if app.query.is_empty() {
        if show_hint {
            let hint = ui.painter().layout_no_wrap(shortcut_text("K"), medium(11.0), FAINT);
            let slot = pos2(field.right() - 10.0, mid);
            let cap = Align2::RIGHT_CENTER.anchor_size(slot, vec2(hint.size().x + 12.0, 20.0));
            ui.painter().rect_filled(cap, 6.0, veil(0.08));
            centered_galley(ui, cap, hint, FAINT);
        }
    } else if icon_button(
        ui,
        Rect::from_center_size(trailing, Vec2::splat(26.0)),
        Id::new("search-clear"),
        icon::X,
        glyph(13.0),
        MUTED,
        "Clear",
    )
    .clicked()
    {
        app.query.clear();
        app.typed = None;
        app.search_suggestions.clear();
        app.suggest_query.clear();
        app.search_cursor = None;
        app.search_history_open = true;
        response.request_focus();
    }
    if app.search_history_open && !rows.is_empty() {
        let has_history = rows.iter().any(|(_, is_hist)| *is_hist);
        let popup_fill = glass_modal_fill(app, ui.ctx());
        let popup = egui::Area::new(Id::new("search-history-popup"))
            .fixed_pos(pos2(field.left(), field.bottom() + 6.0))
            .order(egui::Order::Foreground)
            .show(ui.ctx(), |ui| {
                let frame = Frame::NONE
                    .fill(popup_fill)
                    .stroke(Stroke::new(1.0, veil(0.18)))
                    .corner_radius(CornerRadius::same(16))
                    .shadow(Shadow {
                        offset: [0, 12],
                        blur: 32,
                        spread: 0,
                        color: Color32::from_rgba_unmultiplied(0, 0, 0, 155),
                    })
                    .inner_margin(Margin::symmetric(8, 8))
                    .show(ui, |ui| {
                        let inner_w = (field.width() - 16.0).max(140.0);
                        ui.set_width(inner_w);
                        if has_history {
                            let (hdr, _) = ui.allocate_exact_size(vec2(inner_w, 24.0), Sense::hover());
                            ui.painter().text(
                                pos2(hdr.left() + 8.0, hdr.center().y),
                                Align2::LEFT_CENTER,
                                if needle.is_empty() { "Recent searches" } else { "Recent & suggestions" },
                                medium(11.0),
                                FAINT,
                            );
                            let clear_rect = Rect::from_min_max(pos2(hdr.right() - 56.0, hdr.top()), hdr.max);
                            let clear_resp = ui.interact(clear_rect, Id::new("search-history-clear"), Sense::click());
                            let clear_hover = hover_of(ui, &clear_resp);
                            ui.painter().text(
                                pos2(clear_rect.right() - 8.0, clear_rect.center().y),
                                Align2::RIGHT_CENTER,
                                "Clear",
                                medium(11.0),
                                MUTED.lerp_to_gamma(TEXT, clear_hover),
                            );
                            if clear_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                out.push(Action::ClearSearchHistory);
                            }
                            ui.add_space(2.0);
                        }
                        for (idx, (term, is_hist)) in rows.into_iter().enumerate() {
                            let (row, _) = ui.allocate_exact_size(vec2(inner_w, 32.0), Sense::hover());
                            let open_right = if is_hist { row.right() - 30.0 } else { row.right() };
                            let open_rect = Rect::from_min_max(row.min, pos2(open_right, row.bottom()));
                            let row_resp = ui.interact(open_rect, Id::new(("sh-row", idx)), Sense::click());
                            let row_hover = hover_of(ui, &row_resp);
                            let selected = app.search_cursor == Some(idx);
                            if selected || row_hover > 0.01 {
                                let alpha = if selected { 0.14 } else { 0.09 * row_hover };
                                ui.painter().rect_filled(row, 8.0, veil(alpha));
                            }
                            ui.painter().text(
                                pos2(row.left() + 14.0, row.center().y),
                                Align2::CENTER_CENTER,
                                if is_hist {
                                    icon::CLOCK_COUNTER_CLOCKWISE
                                } else {
                                    icon::MAGNIFYING_GLASS
                                },
                                glyph(13.0),
                                if selected || row_hover > 0.1 { TEXT } else { MUTED },
                            );
                            let text_w = if is_hist { inner_w - 64.0 } else { inner_w - 40.0 };
                            let galley = fit(ui, &term, sans(13.0), TEXT, text_w.max(60.0), 1);
                            ui.painter().galley(
                                pos2(row.left() + 30.0, row.center().y - galley.size().y * 0.5),
                                galley,
                                TEXT,
                            );
                            if row_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                out.push(Action::SubmitSearch(term.clone()));
                            }
                            if is_hist
                                && icon_button(
                                    ui,
                                    Rect::from_center_size(pos2(row.right() - 15.0, row.center().y), Vec2::splat(24.0)),
                                    Id::new(("sh-del", idx)),
                                    icon::X,
                                    glyph(12.0),
                                    FAINT,
                                    "Remove",
                                )
                                .clicked()
                            {
                                out.push(Action::RemoveSearchHistory(term));
                            }
                        }
                    });
                top_edge_highlight(ui.painter(), frame.response.rect, 16.0);
            });
        if ui.input(|i| i.pointer.primary_pressed())
            && ui
                .input(|i| i.pointer.interact_pos())
                .is_some_and(|p| !field.contains(p) && !popup.response.rect.contains(p))
        {
            app.search_history_open = false;
            app.search_cursor = None;
        }
    }
    ui.allocate_rect(bar, Sense::hover());
}

fn content(app: &mut App, ui: &mut Ui, out: &mut Vec<Action>) {
    let area = ui.max_rect();
    let route = app.route().clone();
    let loading = matches!(app.pages.get(&route), Some(Load::Loading));
    let dimmed = match &route {
        Route::Search(_) if loading => app
            .stale_results
            .clone()
            .filter(|earlier| matches!(app.pages.get(earlier), Some(Load::Ready(_)))),
        _ => None,
    };
    let scene = if matches!(route, Route::Search(_)) && (dimmed.is_some() || !loading) {
        Id::new("search-results")
    } else {
        Id::new((&route, loading))
    };
    let shown = entrance(ui, scene);
    let headline = match (&route, app.pages.get(&route)) {
        (Route::Liked, _) => Some(("Liked songs".to_owned(), !app.saved.liked.is_empty())),
        (Route::Recent, _) => Some(("Recently played".to_owned(), !app.saved.recent.is_empty())),
        (Route::Browse(_), Some(Load::Ready(page))) => page.header.as_ref().map(|header| {
            let playable = page.sections.iter().flat_map(|section| &section.items).any(Item::is_song);
            (header.title.clone(), playable)
        }),
        _ => None,
    };
    let margin = Margin {
        left: PAGE_MARGIN,
        right: PAGE_MARGIN,
        top: 10,
        bottom: 32,
    };
    let scrolled = smooth_scroll(
        ui,
        Id::new(("smooth-content", &route)),
        egui::ScrollArea::vertical().id_salt(&route).auto_shrink(false),
        |ui| {
            Frame::new().inner_margin(margin).show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.set_opacity(shown);
                if route == Route::Library {
                    library_page(app, ui, out);
                    return;
                }
                if route == Route::Settings {
                    settings(ui, app, out);
                    return;
                }
                if route == Route::Together {
                    together_view(ui, app, out);
                    return;
                }
                if route == Route::Quiz {
                    quiz_view(ui, app, out);
                    return;
                }
                let mut cx = Cx {
                    art: &app.art,
                    covers: &app.saved.covers,
                    playing: app.now_playing().map_or("", |item| item.video_id.as_str()),
                    paused: app.player.paused(),
                    liked: &app.saved.liked,
                    single: matches!(route, Route::Search(_) | Route::Home),
                    loading_sections: app
                        .fetching_all
                        .iter()
                        .filter(|(fetching, _)| *fetching == route)
                        .map(|(_, at)| *at)
                        .collect(),
                    out: &mut *out,
                };
                match &route {
                    Route::Library => {}
                    Route::Liked => {
                        let empty = ["No liked songs yet", "Tap the heart on any track to keep it here."];
                        local(ui, &mut cx, "Liked songs", icon::HEART, &app.saved.liked, empty, false);
                    }
                    Route::Recent => {
                        let empty = ["Nothing played yet", "Tracks you listen to are remembered here."];
                        local(
                            ui,
                            &mut cx,
                            "Recently played",
                            icon::CLOCK_COUNTER_CLOCKWISE,
                            &app.saved.recent,
                            empty,
                            true,
                        );
                    }
                    Route::Settings => {}
                    Route::Together => {}
                    Route::Quiz => {}
                    Route::Updates => updates_view(ui, app, cx.out),
                    Route::Search(_) if dimmed.is_some() => {
                        let earlier = dimmed.as_ref().unwrap_or(&route);
                        let query = match earlier {
                            Route::Search(query) => Some(query.as_str()),
                            _ => None,
                        };
                        ui.set_opacity(shown * DIMMED_RESULTS);
                        page(
                            ui,
                            &mut cx,
                            app.pages.get(earlier),
                            &app.saved.pinned,
                            &app.saved.sidebar,
                            query,
                            Some(app.search_filter),
                        );
                    }
                    Route::Search(query) => page(
                        ui,
                        &mut cx,
                        app.pages.get(&route),
                        &app.saved.pinned,
                        &app.saved.sidebar,
                        Some(query),
                        Some(app.search_filter),
                    ),
                    Route::Home | Route::Browse(_) => {
                        page(ui, &mut cx, app.pages.get(&route), &app.saved.pinned, &app.saved.sidebar, None, None);
                    }
                }
            });
        },
    );

    let past_hero = scrolled.state.offset.y > HERO_TOP + HERO_ART - 36.0;
    let stuck = ui
        .ctx()
        .animate_bool_with_time(Id::new("sticky"), headline.is_some() && past_hero, 0.16);
    let Some((title, playable)) = headline.filter(|_| stuck > 0.0) else {
        return;
    };
    let strip = Rect::from_min_size(
        pos2(area.left() + PAGE_MARGIN as f32, area.top() + 8.0),
        vec2((area.width() - 2.0 * PAGE_MARGIN as f32).max(120.0), STICKY_HEIGHT),
    );
    let mut pane = ui.new_child(UiBuilder::new().id_salt("sticky").max_rect(strip));
    pane.set_clip_rect(strip.expand(6.0));
    pane.set_opacity(stuck);
    glass_pane(pane.painter(), strip, 16.0, GLASS_STICKY, 0.0);
    if sticky(&pane, strip, &title, playable) {
        let songs = match (&route, app.pages.get(&route)) {
            (Route::Liked, _) => app.saved.liked.clone(),
            (Route::Recent, _) => app.saved.recent.clone(),
            (_, Some(Load::Ready(page))) => page.songs(),
            _ => Vec::new(),
        };
        out.push(Action::Play(songs, 0));
    }
}

fn section(ui: &mut Ui, title: &str, height: f32, body: impl FnOnce(&mut Ui)) -> Rect {
    let full = ui.available_width();
    let width = full.min(SETTINGS_WIDTH);
    eyebrow(ui, title, (full - width) / 2.0 + 4.0);
    let (slot, _) = ui.allocate_exact_size(vec2(full, height), Sense::hover());
    let card = Rect::from_center_size(slot.center(), vec2(width, height));
    glass_pane(ui.painter(), card, CARD_RADIUS, GLASS_CARD, 0.0);
    let mut inner = ui.new_child(UiBuilder::new().id_salt(title).max_rect(card.shrink(CARD_PAD)));
    inner.set_clip_rect(card.intersect(ui.clip_rect()));
    body(&mut inner);
    ui.add_space(SECTION_GAP);
    card
}

fn keycaps(ui: &Ui, right_center: Pos2, parts: &[String], tint: Color32) -> f32 {
    let mut right = right_center.x;
    for part in parts.iter().rev() {
        let galley = ui.painter().layout_no_wrap(part.clone(), bold(12.0), tint);
        let size = vec2((galley.size().x + 18.0).max(30.0), 28.0);
        let cap = Rect::from_min_size(pos2(right - size.x, right_center.y - size.y / 2.0), size);
        let (fill, edge) = if tint == ACCENT {
            (ACCENT.gamma_multiply(0.14), ACCENT.gamma_multiply(0.6))
        } else {
            (veil(0.09), veil(0.13))
        };
        ui.painter().rect(cap, 7.0, fill, Stroke::new(1.0, edge), StrokeKind::Inside);
        ui.painter().galley(cap.center() - galley.size() / 2.0, galley, tint);
        right = cap.left() - 6.0;
    }
    right + 6.0
}

fn hotkey_row(ui: &mut Ui, app: &App, command: Command, enabled: bool, out: &mut Vec<Action>) {
    let portal = hotkeys::through_portal();
    let sense = if enabled && !portal { Sense::click() } else { Sense::hover() };
    let (rect, response) = ui.allocate_exact_size(vec2(ui.available_width(), HOTKEY_ROW), sense);
    let recording = app.recording == Some(command);
    let taken = app.hotkey_taken.contains(&command);
    let hover = if enabled && !portal { hover_of(ui, &response) } else { 0.0 };
    let lit = ui
        .ctx()
        .animate_bool_with_time(response.id.with("recording"), recording, HOVER_TIME);
    ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.06 * hover.max(lit)));
    let middle = rect.center().y;
    let symbol = match command {
        Command::PlayPause => icon::PLAY_PAUSE,
        Command::Next => icon::SKIP_FORWARD,
        Command::Previous => icon::SKIP_BACK,
        Command::VolumeUp => icon::SPEAKER_HIGH,
        Command::VolumeDown => icon::SPEAKER_LOW,
        Command::Overlay => icon::PICTURE_IN_PICTURE,
    };
    let tone = MUTED.lerp_to_gamma(TEXT, hover);
    ui.painter()
        .text(pos2(rect.left() + 22.0, middle), Align2::CENTER_CENTER, symbol, glyph(17.0), tone);
    let edge = pos2(rect.right() - 14.0, middle);
    let caps_left = match (recording, app.saved.hotkey_combos[command as usize]) {
        _ if portal => match hotkeys::portal_trigger(command) {
            Some(trigger) => keycaps(ui, edge, &trigger.split('+').map(str::to_owned).collect::<Vec<_>>(), TEXT),
            None => label(ui, edge, Align2::RIGHT_CENTER, "Set in system settings", sans(13.0), FAINT, 160.0).left(),
        },
        (true, _) => keycaps(ui, edge, &["Press keys\u{2026}".to_owned()], ACCENT),
        (false, Some(combo)) => keycaps(ui, edge, &combo.parts(), TEXT),
        (false, None) => label(ui, edge, Align2::RIGHT_CENTER, "Not set", sans(13.0), FAINT, 120.0).left(),
    };
    let note = match (recording, taken) {
        (true, _) => "Hold Ctrl, Alt or Shift with a key. Esc cancels, Backspace clears.",
        (false, true) => "In use by another app",
        (false, false) => "",
    };
    let shown = ui
        .ctx()
        .animate_bool_with_time(response.id.with("note"), !note.is_empty(), HOVER_TIME);
    let (left, width) = (rect.left() + 46.0, caps_left - rect.left() - 58.0);
    let name = pos2(left, middle - 9.0 * shown);
    label(ui, name, Align2::LEFT_CENTER, command.name(), medium(13.5), TEXT, width);
    if shown > 0.0 {
        let color = if taken && !recording { ACCENT } else { MUTED };
        let at = pos2(left, middle + 11.0);
        label(ui, at, Align2::LEFT_CENTER, note, sans(12.0), color.gamma_multiply(shown), width);
    }
    if enabled {
        describe(&response, command.name());
        if response.clicked() {
            out.push(Action::Record((!recording).then_some(command)));
        }
    }
}

fn discord_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let open = ui.ctx().animate_bool_with_time(Id::new("discord-open"), app.saved.discord, 0.16);
    let extra = STATUS_ROW + 4.0 * SETTING_ROW;
    let height = 2.0 * CARD_PAD + SETTING_ROW + extra * open;
    section(ui, "Discord", height, |ui| {
        let size = vec2(ui.available_width(), SETTING_ROW);
        if switch_row(ui, size, icon::DISCORD_LOGO, "Show on Discord", app.saved.discord) {
            out.push(Action::ShowOnDiscord(!app.saved.discord));
        }
        if open == 0.0 {
            return;
        }
        ui.multiply_opacity(open);
        let status = match app.discord_linked {
            Some(true) if app.playing() => "Connected to Discord",
            Some(true) => "Shows while a song is playing",
            Some(false) => "Discord is not running",
            None => "",
        };
        let (line, response) = ui.allocate_exact_size(vec2(size.x, STATUS_ROW), Sense::hover());
        let at = pos2(line.left() + 46.0, line.center().y);
        label(ui, at, Align2::LEFT_CENTER, status, sans(12.0), MUTED, size.x - 58.0);
        response.widget_info(|| WidgetInfo::labeled(WidgetType::Label, true, status));
        for (headline, text) in [
            (Headline::App, "Listening to Dropfast"),
            (Headline::Artist, "Listening to the artist"),
            (Headline::Song, "Listening to the song"),
        ] {
            let chosen = app.saved.discord_headline == headline;
            let symbol = if chosen { icon::CHECK } else { "" };
            let row = wide_row(ui, size, symbol, glyph(15.0), ACCENT, text);
            row.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, true, chosen, text));
            if row.clicked() {
                out.push(Action::DiscordHeadline(headline));
            }
        }
        let (row, _) = ui.allocate_exact_size(size, Sense::hover());
        if app.saved.discord_headline == Headline::Custom {
            let at = pos2(row.left() + 22.0, row.center().y);
            ui.painter().text(at, Align2::CENTER_CENTER, icon::CHECK, glyph(15.0), ACCENT);
        }
        let field = Rect::from_min_max(
            pos2(row.left() + 38.0, row.top() + 5.0),
            pos2(row.right() - 8.0, row.bottom() - 5.0),
        );
        ui.painter().rect_filled(field, 7.0, veil(0.07));
        let mut name = app.saved.discord_name.clone();
        let edit = egui::TextEdit::singleline(&mut name)
            .id(Id::new("discord-name"))
            .frame(false)
            .margin(Margin::ZERO)
            .font(medium(13.5))
            .text_color(TEXT)
            .vertical_align(Align::Center)
            .hint_text(RichText::new("Your own text").color(FAINT));
        let typed = ui.put(field.shrink2(vec2(10.0, 0.0)), edit);
        typed.widget_info(|| WidgetInfo::labeled(WidgetType::TextEdit, true, "Your own text"));
        if typed.changed() || typed.gained_focus() {
            out.push(Action::DiscordName(name));
        }
    });
}

fn notice_section(ui: &mut Ui, title: &str, symbol: &str, reason: &str) {
    let text_width = ui.available_width().min(SETTINGS_WIDTH) - 2.0 * CARD_PAD - 58.0;
    let galley = fit(ui, reason, medium(13.5), MUTED, text_width, 8);
    let row_height = SETTING_ROW.max(galley.size().y + 24.0);
    section(ui, title, 2.0 * CARD_PAD + row_height, |ui| {
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), row_height), Sense::hover());
        let at = pos2(row.left() + 22.0, row.center().y);
        ui.painter().text(at, Align2::CENTER_CENTER, symbol, glyph(17.0), MUTED);
        let at = pos2(row.left() + 46.0, row.center().y - galley.size().y / 2.0);
        ui.painter().galley(at, galley, MUTED);
    });
}

fn hotkey_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    if let Some(reason) = hotkeys::unavailable() {
        notice_section(ui, "Global hotkeys", icon::KEYBOARD, reason);
        return;
    }
    let height = 2.0 * CARD_PAD + SETTING_ROW + hotkeys::listed().len() as f32 * HOTKEY_ROW;
    let card = section(ui, "Global hotkeys", height, |ui| {
        let size = vec2(ui.available_width(), SETTING_ROW);
        if switch_row(ui, size, icon::KEYBOARD, "Enable global hotkeys", app.saved.hotkeys) {
            out.push(Action::GlobalHotkeys(!app.saved.hotkeys));
        }
        let on = ui.ctx().animate_bool_with_time(Id::new("hotkeys-on"), app.saved.hotkeys, 0.16);
        ui.multiply_opacity(egui::lerp(0.4..=1.0, on));
        for command in hotkeys::listed() {
            hotkey_row(ui, app, command, app.saved.hotkeys, out);
        }
    });
    let reset_at = pos2(card.right() - 10.0, card.top() - 15.0);
    if !hotkeys::through_portal()
        && app.saved.hotkey_combos != hotkeys::standard_combos()
        && text_button(ui, reset_at, Id::new("hotkeys-reset"), "Reset to defaults").clicked()
    {
        out.push(Action::ResetHotkeys);
    }
    let text = if hotkeys::through_portal() {
        "The keys are chosen in your desktop's system settings, under Shortcuts. Hotkeys keep working while Dropfast is minimized."
    } else {
        "Hotkeys keep working while Dropfast is minimized. Each one needs Ctrl, Alt or Shift."
    };
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, text, sans(12.0), FAINT, card.width());
}

fn filter_readout(open: f32) -> String {
    let hz = 900.0 * (20_000.0_f32 / 900.0).powf(open.clamp(0.0, 1.0));
    if hz >= 1000.0 {
        format!("{:.1}kHz", hz / 1000.0)
    } else {
        format!("{:.0}Hz", hz)
    }
}

fn dj_pad(ui: &mut Ui, rect: Rect, id: Id, text: &str, active: bool, accent: Color32) -> bool {
    let resp = ui.interact(rect, id, Sense::click());
    let hov = hover_of(ui, &resp);
    let fill = if active {
        accent.gamma_multiply(0.22)
    } else {
        glass(255, 255, 255, (10.0 + 12.0 * hov) as u8)
    };
    let border = if active { accent } else { veil(0.14 + 0.08 * hov) };
    ui.painter().rect(rect, 11.0, fill, Stroke::new(1.0_f32, border), StrokeKind::Inside);
    ui.painter().circle_filled(
        pos2(rect.left() + 13.0, rect.center().y),
        3.5,
        if active { accent } else { veil(0.24) },
    );
    label(
        ui,
        pos2(rect.left() + 24.0, rect.center().y),
        Align2::LEFT_CENTER,
        text,
        if active { bold(11.5) } else { medium(11.5) },
        if active { TEXT } else { MUTED },
        rect.width() - 32.0,
    );
    resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
}

fn compact_mix_slider(
    ui: &mut Ui,
    rect: Rect,
    id: Id,
    title: &str,
    readout: &str,
    value: f32,
    min: f32,
    max: f32,
    default_val: f32,
    accent: Color32,
) -> Option<f32> {
    let mid = rect.center().y;
    label(ui, pos2(rect.left() + 8.0, mid), Align2::LEFT_CENTER, title, medium(12.0), TEXT, 130.0);
    label(ui, pos2(rect.right() - 8.0, mid), Align2::RIGHT_CENTER, readout, bold(11.5), accent, 64.0);
    let track = Rect::from_min_max(pos2(rect.left() + 136.0, mid - 10.0), pos2(rect.right() - 78.0, mid + 10.0));
    let resp = ui.interact(track, id, Sense::click_and_drag());
    point_at(&resp);
    let norm = ((value - min) / (max - min).max(0.0001)).clamp(0.0, 1.0);
    let line = Rect::from_center_size(track.center(), vec2(track.width(), 5.0));
    ui.painter().rect_filled(line, 2.5, veil(0.16));
    ui.painter().rect_filled(Rect::from_min_size(line.min, vec2(line.width() * norm, 5.0)), 2.5, accent);
    let thumb_x = line.left() + line.width() * norm;
    ui.painter().circle_filled(pos2(thumb_x, mid), 6.5, TEXT);
    ui.painter().circle_filled(pos2(thumb_x, mid), 2.8, accent);
    if resp.double_clicked() {
        return Some(default_val);
    }
    if (resp.dragged() || resp.clicked())
        && let Some(ptr) = resp.interact_pointer_pos()
    {
        let frac = ((ptr.x - track.left()) / track.width()).clamp(0.0, 1.0);
        return Some(min + frac * (max - min));
    }
    None
}

fn audio_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let is_auto = app.saved.eq_preset == EqPreset::Auto;
    let accent = accent_color(app, ui.ctx());
    let cur_item = app.now_playing();
    let cur_vid = cur_item.map(|it| it.video_id.as_str()).unwrap_or("");
    let cur_rule = cur_item.and_then(|it| app.saved.mix_rules.get(&it.video_id));
    let mut pool: Vec<Item> = Vec::new();
    let next_start = app.saved.current.map_or(0, |i| i + 1);
    for it in app.saved.queue.iter().skip(next_start).chain(app.saved.liked.iter()).chain(app.saved.recent.iter()) {
        if it.is_song() && it.video_id != cur_vid {
            pool.push(it.clone());
        }
    }
    let recommendations = crate::playback::recommend_mix_targets(cur_item, &pool, 8);
    let showing_search = app.mix_search_query.trim().len() >= 2;
    let picker_rows: Vec<(Item, &'static str)> = if showing_search {
        app.mix_search_results
            .iter()
            .filter(|it| it.is_song() && it.video_id != cur_vid)
            .take(8)
            .map(|it| (it.clone(), crate::playback::detect_track_vibe(it).label()))
            .collect()
    } else {
        recommendations.clone()
    };
    let selected_b = app
        .mix_target
        .clone()
        .filter(|it| it.video_id != cur_vid)
        .or_else(|| cur_rule.and_then(|r| r.target_track.clone()).filter(|it| it.video_id != cur_vid))
        .or_else(|| recommendations.first().map(|(it, _)| it.clone()));
    let active_plan = cur_item.zip(selected_b.as_ref()).map(|(a, b)| {
        crate::playback::plan_smart_mix(
            a,
            b,
            app.saved.auto_mix_smart,
            app.saved.transition_mode,
            app.saved.crossfade_secs,
            app.saved.mix_cue_in_secs,
            app.saved.mix_outro_offset_secs,
            cur_rule,
        )
    });
    let displayed_secs = active_plan.as_ref().map_or(app.saved.crossfade_secs, |p| p.duration_secs);
    let displayed_cue = cur_rule.map_or(app.saved.mix_cue_in_secs, |r| r.cue_in_secs);
    let displayed_outro = cur_rule.map_or(app.saved.mix_outro_offset_secs, |r| r.outro_offset_secs);

    let rules_h = if app.saved.mix_rules.is_empty() { 0.0 } else { 28.0 };
    let mash_saved_h = if app.saved.saved_mashups.is_empty() { 0.0 } else { 28.0 };
    let picker_row_count = picker_rows.len().min(4);
    let picker_h = if picker_row_count == 0 { 22.0 } else { picker_row_count as f32 * 26.0 + 4.0 };
    let tab_body_h = if app.mix_tab == 0 {
        244.0 + mash_saved_h
    } else {
        70.0 + rules_h
    };
    let mix_card_h = 134.0 + picker_h + tab_body_h + 12.0;
    let curve_h = 152.0;
    let sliders_h = 6.0 * 36.0;
    let pads_h = 84.0;
    let macros_h = 86.0;
    let total_h = 2.0 * CARD_PAD + 36.0 + 8.0 + mix_card_h + 10.0 + SETTING_ROW + 4.0 + curve_h + 10.0 + sliders_h + 8.0 + pads_h + 10.0 + macros_h + 12.0;
    let card = section(ui, "Mix & EQ Studio", total_h, |ui| {
        let width = ui.available_width();
        let size = vec2(width, SETTING_ROW);

        let (top_row, _) = ui.allocate_exact_size(vec2(width, 36.0), Sense::hover());
        let top_note = if app.sound_bypass {
            "A/B bypass active: dry original audio".to_owned()
        } else if let Some(m) = &app.mashup_active {
            format!("Live Mashup: {} ({})", m.title, m.blend_mode.label())
        } else if app.mix_tab == 0 {
            "Layer 2 songs together at once (like A × B overlapped remix)".to_owned()
        } else if let Some(plan) = &active_plan {
            plan.reason.clone()
        } else {
            "Smart Auto-Mix, search any Deck B, drag EQ dots".to_owned()
        };
        label(
            ui,
            pos2(top_row.left() + 12.0, top_row.center().y),
            Align2::LEFT_CENTER,
            &top_note,
            medium(12.0),
            if app.sound_bypass || app.mashup_active.is_some() { accent } else { MUTED },
            width - 280.0,
        );
        let auto_rect = Rect::from_min_size(pos2(top_row.right() - 266.0, top_row.center().y - 14.0), vec2(118.0, 28.0));
        let auto_resp = ui.interact(auto_rect, Id::new("mix-auto-toggle"), Sense::click());
        ui.painter().rect(
            auto_rect,
            14.0,
            if app.saved.auto_mix_enabled { accent } else { veil(0.08 + 0.06 * hover_of(ui, &auto_resp)) },
            Stroke::new(1.0_f32, if app.saved.auto_mix_enabled { accent } else { veil(0.18) }),
            StrokeKind::Inside,
        );
        ui.painter().text(
            auto_rect.center(),
            Align2::CENTER_CENTER,
            if app.saved.auto_mix_enabled { "Auto-Mix ON" } else { "Auto-Mix OFF" },
            medium(11.0),
            if app.saved.auto_mix_enabled { ON_ACCENT } else { TEXT },
        );
        if auto_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            out.push(Action::SetAutoMixEnabled(!app.saved.auto_mix_enabled));
        }
        let ab_rect = Rect::from_min_size(pos2(top_row.right() - 142.0, top_row.center().y - 14.0), vec2(132.0, 28.0));
        let ab_resp = ui.interact(ab_rect, Id::new("sound-ab-bypass"), Sense::click());
        ui.painter().rect(
            ab_rect,
            14.0,
            if app.sound_bypass { accent } else { veil(0.08 + 0.06 * hover_of(ui, &ab_resp)) },
            Stroke::new(1.0_f32, if app.sound_bypass { accent } else { veil(0.18) }),
            StrokeKind::Inside,
        );
        ui.painter().text(
            ab_rect.center(),
            Align2::CENTER_CENTER,
            if app.sound_bypass { "Original active" } else { "A/B original" },
            medium(11.5),
            if app.sound_bypass { ON_ACCENT } else { TEXT },
        );
        if ab_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            out.push(Action::ToggleSoundBypass);
        }

        ui.add_space(8.0);
        let (mslot, _) = ui.allocate_exact_size(vec2(width, mix_card_h), Sense::hover());
        let mrect = mslot.shrink2(vec2(10.0, 0.0));
        ui.painter().rect(mrect, 16.0, glass(255, 255, 255, 10), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
        let half_w = (mrect.width() - 32.0) * 0.5;
        let tab_y = mrect.top() + 12.0;
        for (idx, lbl) in [(0u8, "Mashup (2 in 1)"), (1u8, "Auto Transition")] {
            let tr = Rect::from_min_size(pos2(mrect.left() + 12.0 + idx as f32 * (half_w + 8.0), tab_y), vec2(half_w, 26.0));
            let tresp = ui.interact(tr, Id::new(("mix-tab", idx)), Sense::click());
            let active = app.mix_tab == idx;
            ui.painter().rect(tr, 13.0, if active { accent } else { veil(0.08) }, Stroke::new(1.0_f32, if active { accent } else { veil(0.14) }), StrokeKind::Inside);
            ui.painter().text(tr.center(), Align2::CENTER_CENTER, lbl, if active { bold(11.0) } else { medium(11.0) }, if active { ON_ACCENT } else { TEXT });
            if tresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                out.push(Action::SetMixTab(idx));
            }
        }
        let deck_a = Rect::from_min_size(pos2(mrect.left() + 12.0, tab_y + 34.0), vec2(half_w, 46.0));
        let deck_b = Rect::from_min_size(pos2(deck_a.right() + 8.0, tab_y + 34.0), vec2(half_w, 46.0));
        let vibe_a = cur_item.map_or("-", |it| crate::playback::detect_track_vibe(it).label());
        ui.painter().rect(deck_a, 10.0, glass(255, 255, 255, 10), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
        label(ui, pos2(deck_a.left() + 10.0, deck_a.top() + 13.0), Align2::LEFT_CENTER, &format!("DECK A · {vibe_a}"), bold(9.0), accent, half_w - 20.0);
        label(ui, pos2(deck_a.left() + 10.0, deck_a.top() + 31.0), Align2::LEFT_CENTER, cur_item.map_or("No track playing", |it| it.title.as_str()), medium(12.0), TEXT, half_w - 20.0);

        let tag_b = if app.mix_target.is_some() {
            "DECK B · SELECTED"
        } else if cur_rule.and_then(|r| r.target_track.as_ref()).is_some() {
            "DECK B · CUSTOM"
        } else {
            "DECK B · SMART PICK"
        };
        ui.painter().rect(deck_b, 10.0, accent.gamma_multiply(0.12), Stroke::new(1.0_f32, accent.gamma_multiply(0.35)), StrokeKind::Inside);
        label(ui, pos2(deck_b.left() + 10.0, deck_b.top() + 13.0), Align2::LEFT_CENTER, tag_b, bold(9.0), accent, half_w - 20.0);
        label(ui, pos2(deck_b.left() + 10.0, deck_b.top() + 31.0), Align2::LEFT_CENTER, selected_b.as_ref().map_or("Search any song below", |it| it.title.as_str()), medium(12.0), TEXT, half_w - 20.0);

        let search_r = Rect::from_min_size(pos2(mrect.left() + 12.0, deck_a.bottom() + 8.0), vec2(mrect.width() - 24.0, 28.0));
        ui.painter().rect(search_r, 10.0, veil(0.08), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
        let mut q_draft = app.mix_search_query.clone();
        let edit_r = search_r.shrink2(vec2(10.0, 2.0));
        let mut search_changed = false;
        ui.scope_builder(
            UiBuilder::new()
                .id_salt("mix-search-scope")
                .max_rect(edit_r)
                .layout(egui::Layout::left_to_right(egui::Align::Center)),
            |ui| {
                let edit = ui.add_sized(
                    edit_r.size(),
                    egui::TextEdit::singleline(&mut q_draft)
                        .frame(false)
                        .font(sans(11.5))
                        .text_color(TEXT)
                        .hint_text(if app.mix_search_busy {
                            "Searching YouTube..."
                        } else {
                            "Search any YouTube song / remix for Deck B..."
                        }),
                );
                search_changed = edit.changed();
            },
        );
        if search_changed {
            out.push(Action::SetMixSearchQuery(q_draft));
        }

        let mut py = search_r.bottom() + 6.0;
        if picker_rows.is_empty() {
            label(
                ui,
                pos2(mrect.left() + 16.0, py + 9.0),
                Align2::LEFT_CENTER,
                if showing_search && !app.mix_search_busy { "No matching songs found" } else { "Type a title to search any song for Deck B" },
                sans(10.5),
                FAINT,
                mrect.width() - 32.0,
            );
            py += 22.0;
        } else {
            for (cand, tag) in picker_rows.iter().take(4) {
                let cr = Rect::from_min_size(pos2(mrect.left() + 12.0, py), vec2(mrect.width() - 24.0, 24.0));
                let resp = ui.interact(cr, Id::new(("mix-pick", &cand.video_id)), Sense::click());
                let active = selected_b.as_ref().is_some_and(|s| s.video_id == cand.video_id);
                ui.painter().rect(cr, 8.0, if active { accent.gamma_multiply(0.24) } else { veil(0.05) }, Stroke::new(1.0_f32, if active { accent } else { veil(0.10) }), StrokeKind::Inside);
                label(ui, pos2(cr.left() + 10.0, cr.center().y), Align2::LEFT_CENTER, &format!("{} · {}", cand.title, cand.subtitle), sans(10.5), if active { TEXT } else { MUTED }, cr.width() - 96.0);
                label(ui, pos2(cr.right() - 10.0, cr.center().y), Align2::RIGHT_CENTER, tag, bold(9.5), if active { accent } else { FAINT }, 80.0);
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    out.push(Action::MixSelectTarget(Some(cand.clone())));
                }
                py += 26.0;
            }
            py += 4.0;
        }

        if app.mix_tab == 0 {
            let mode_y = py + 4.0;
            let mw3 = (mrect.width() - 24.0 - 12.0) / 3.0;
            for (i, mode) in crate::playback::MashupBlendMode::ALL.into_iter().enumerate() {
                let mr = Rect::from_min_size(pos2(mrect.left() + 12.0 + i as f32 * (mw3 + 6.0), mode_y), vec2(mw3, 26.0));
                let resp = ui.interact(mr, Id::new(("mash-mode", mode.label())), Sense::click());
                let active = app.mashup_mode == mode;
                ui.painter().rect(mr, 13.0, if active { accent } else { veil(0.08) }, Stroke::new(1.0_f32, if active { accent } else { veil(0.14) }), StrokeKind::Inside);
                ui.painter().text(mr.center(), Align2::CENTER_CENTER, mode.label(), if active { bold(10.5) } else { medium(10.5) }, if active { ON_ACCENT } else { TEXT });
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    out.push(Action::SetMashupMode(mode));
                }
            }
            let fmt_sec = |s: u16| if s == 0 { "Start (0s)".to_owned() } else { format!("{}:{:02}", s / 60, s % 60) };
            let msl: [(&str, String, f32, f32, f32, f32); 5] = [
                ("Balance A ↔ B", format!("{:.0}% A · {:.0}% B", (1.0 - app.mashup_balance) * 100.0, app.mashup_balance * 100.0), app.mashup_balance, 0.0, 1.0, 0.5),
                ("Start Deck A (Best Part)", fmt_sec(app.mashup_offset_a), app.mashup_offset_a as f32, 0.0, 180.0, 0.0),
                ("Start Deck B (Best Part)", fmt_sec(app.mashup_offset_b), app.mashup_offset_b as f32, 0.0, 180.0, 0.0),
                ("Tempo Deck A", format!("{:.2}x", app.mashup_speed_a), app.mashup_speed_a, 0.80, 1.25, 1.0),
                ("Tempo Deck B", format!("{:.2}x", app.mashup_speed_b), app.mashup_speed_b, 0.80, 1.25, 1.0),
            ];
            let mut sy = mode_y + 32.0;
            for (idx, (lbl, readout, val, mn, mx, def)) in msl.into_iter().enumerate() {
                let r = Rect::from_min_size(pos2(mrect.left() + 12.0, sy), vec2(mrect.width() - 24.0, 34.0));
                if let Some(next) = compact_mix_slider(ui, r, Id::new(("mash-sl", lbl)), lbl, &readout, val, mn, mx, def, accent) {
                    match idx {
                        0 => out.push(Action::SetMashupBalance(next)),
                        1 => out.push(Action::SetMashupOffsetA(next.round() as u16)),
                        2 => out.push(Action::SetMashupOffsetB(next.round() as u16)),
                        3 => out.push(Action::SetMashupSpeedA(next)),
                        _ => out.push(Action::SetMashupSpeedB(next)),
                    }
                }
                sy += 34.0;
            }
            let btn_y = sy + 6.0;
            let mash_on = app.mashup_active.is_some();
            let can_pair = cur_item.is_some() && selected_b.is_some();
            let extra_w = if can_pair { 72.0 + 6.0 + 88.0 + 6.0 } else { 0.0 };
            let play_w = mrect.width() - 24.0 - extra_w;
            let play_r = Rect::from_min_size(pos2(mrect.left() + 12.0, btn_y), vec2(play_w, 32.0));
            let presp = ui.interact(play_r, Id::new("mash-play-btn"), Sense::click());
            ui.painter().rect_filled(play_r, 16.0, if mash_on { rgb(0xE06B6B) } else { accent });
            ui.painter().text(play_r.center(), Align2::CENTER_CENTER, if mash_on { "Stop Mashup" } else { "Play A × B Merged" }, bold(12.0), if mash_on { TEXT } else { ON_ACCENT });
            if presp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                if mash_on {
                    out.push(Action::MashupStop);
                } else if let (Some(a), Some(b)) = (cur_item, selected_b.clone()) {
                    let short = |s: &str| s.split(" (").next().unwrap_or(s).chars().take(18).collect::<String>().trim().to_owned();
                    out.push(Action::MashupStart(crate::playback::SavedMashup {
                        id: format!("{}__{}", a.video_id, b.video_id),
                        title: format!("{} × {}", short(&a.title), short(&b.title)),
                        track_a: a.clone(),
                        track_b: b,
                        offset_a_secs: app.mashup_offset_a,
                        offset_b_secs: app.mashup_offset_b,
                        speed_a: app.mashup_speed_a,
                        speed_b: app.mashup_speed_b,
                        balance: app.mashup_balance,
                        blend_mode: app.mashup_mode,
                    }));
                }
            }
            if can_pair {
                let ar = Rect::from_min_size(pos2(play_r.right() + 6.0, btn_y), vec2(72.0, 32.0));
                let aresp = ui.interact(ar, Id::new("mash-auto-btn"), Sense::click());
                ui.painter().rect(ar, 16.0, veil(0.09 + 0.05 * hover_of(ui, &aresp)), Stroke::new(1.0_f32, veil(0.18)), StrokeKind::Inside);
                ui.painter().text(ar.center(), Align2::CENTER_CENTER, "Align", medium(11.5), TEXT);
                if aresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
                    && let (Some(a), Some(b)) = (cur_item, selected_b.clone())
                {
                    out.push(Action::MashupAutoAlign(a.clone(), b));
                }
                let sv = Rect::from_min_size(pos2(ar.right() + 6.0, btn_y), vec2(88.0, 32.0));
                let svresp = ui.interact(sv, Id::new("mash-save-btn"), Sense::click());
                ui.painter().rect(sv, 16.0, accent.gamma_multiply(0.20), Stroke::new(1.0_f32, accent.gamma_multiply(0.45)), StrokeKind::Inside);
                ui.painter().text(sv.center(), Align2::CENTER_CENTER, "Save Mix", medium(11.5), TEXT);
                if svresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
                    && let (Some(a), Some(b)) = (cur_item, selected_b.clone())
                {
                    let short = |s: &str| s.split(" (").next().unwrap_or(s).chars().take(18).collect::<String>().trim().to_owned();
                    out.push(Action::SaveMashup(crate::playback::SavedMashup {
                        id: format!("{}__{}", a.video_id, b.video_id),
                        title: format!("{} × {}", short(&a.title), short(&b.title)),
                        track_a: a.clone(),
                        track_b: b,
                        offset_a_secs: app.mashup_offset_a,
                        offset_b_secs: app.mashup_offset_b,
                        speed_a: app.mashup_speed_a,
                        speed_b: app.mashup_speed_b,
                        balance: app.mashup_balance,
                        blend_mode: app.mashup_mode,
                    }));
                }
            }
            if !app.saved.saved_mashups.is_empty() {
                let mut rx = mrect.left() + 12.0;
                let ry = btn_y + 38.0;
                for m in app.saved.saved_mashups.iter().take(4) {
                    let chip_txt = format!("{}  ×", m.title);
                    let cw = (chip_txt.chars().count() as f32 * 5.8 + 18.0).min(210.0);
                    if rx + cw > mrect.right() - 12.0 {
                        break;
                    }
                    let rr = Rect::from_min_size(pos2(rx, ry), vec2(cw, 22.0));
                    let del_r = Rect::from_min_size(pos2(rr.right() - 22.0, ry), vec2(22.0, 22.0));
                    let del_resp = ui.interact(del_r, Id::new(("mash-del", &m.id)), Sense::click());
                    let play_chip = ui.interact(Rect::from_min_max(rr.min, pos2(del_r.left(), rr.bottom())), Id::new(("mash-load", &m.id)), Sense::click());
                    let active = app.mashup_active.as_ref().is_some_and(|a| a.id == m.id);
                    ui.painter().rect(rr, 11.0, if active { accent.gamma_multiply(0.28) } else { veil(0.08 + 0.05 * hover_of(ui, &play_chip)) }, Stroke::new(1.0_f32, if active { accent } else { veil(0.16) }), StrokeKind::Inside);
                    label(ui, rr.center(), Align2::CENTER_CENTER, &chip_txt, sans(10.0), TEXT, cw - 10.0);
                    if del_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        out.push(Action::RemoveMashup(m.id.clone()));
                    } else if play_chip.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        out.push(Action::MashupStart(m.clone()));
                    }
                    rx += cw + 6.0;
                }
            }
        } else {
        let my = py + 4.0;
        let mw = (mrect.width() - 24.0 - 24.0) / 5.0;
        let smart_on = app.saved.auto_mix_smart && cur_rule.is_none();
        let sr = Rect::from_min_size(pos2(mrect.left() + 12.0, my), vec2(mw, 26.0));
        let sresp = ui.interact(sr, Id::new("mix-mode-smart"), Sense::click());
        ui.painter().rect(sr, 13.0, if smart_on { accent } else { veil(0.08) }, Stroke::new(1.0_f32, if smart_on { accent } else { veil(0.14) }), StrokeKind::Inside);
        ui.painter().text(sr.center(), Align2::CENTER_CENTER, "Smart", if smart_on { bold(11.0) } else { medium(11.0) }, if smart_on { ON_ACCENT } else { TEXT });
        if sresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            out.push(Action::SetAutoMixSmart(true));
            if let (Some(cur), Some(r)) = (cur_item, cur_rule)
                && !r.auto_mode
            {
                let mut next_r = r.clone();
                next_r.auto_mode = true;
                out.push(Action::SaveMixRule(cur.video_id.clone(), next_r));
            }
        }
        for (i, mode) in crate::app::TransitionMode::ALL.into_iter().enumerate() {
            let mr = Rect::from_min_size(pos2(mrect.left() + 12.0 + (i + 1) as f32 * (mw + 6.0), my), vec2(mw, 26.0));
            let resp = ui.interact(mr, Id::new(("mix-mode", mode.label())), Sense::click());
            let active = (!app.saved.auto_mix_smart || cur_rule.is_some_and(|r| !r.auto_mode))
                && cur_rule.filter(|r| !r.auto_mode).map_or(app.saved.transition_mode, |r| r.mode) == mode;
            ui.painter().rect(mr, 13.0, if active { accent } else { veil(0.08) }, Stroke::new(1.0_f32, if active { accent } else { veil(0.14) }), StrokeKind::Inside);
            ui.painter().text(mr.center(), Align2::CENTER_CENTER, mode.label(), if active { bold(11.0) } else { medium(11.0) }, if active { ON_ACCENT } else { TEXT });
            if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                out.push(Action::SetMixMode(mode));
                if let (Some(cur), Some(r)) = (cur_item, cur_rule) {
                    let mut next_r = r.clone();
                    next_r.auto_mode = false;
                    next_r.mode = mode;
                    next_r.duration_secs = mode.default_secs();
                    out.push(Action::SaveMixRule(cur.video_id.clone(), next_r));
                }
            }
        }

        let btn_y = my + 34.0;
        let can_save = cur_item.is_some() && selected_b.is_some();
        let save_w = if can_save { 126.0 } else { 0.0 };
        let btn_w = mrect.width() - 24.0 - if can_save { save_w + 8.0 } else { 0.0 };
        let btn_r = Rect::from_min_size(pos2(mrect.left() + 12.0, btn_y), vec2(btn_w, 32.0));
        let is_mixing = app.mix_active.is_some();
        let progress = app
            .mix_active
            .as_ref()
            .map_or(0.0, |a| (a.started_at.elapsed().as_millis() as f32 / a.total_ms.max(1) as f32).clamp(0.0, 1.0));
        let btn_resp = ui.interact(btn_r, Id::new("mix-start-btn"), Sense::click());
        let btn_fill = if is_mixing { rgb(0xE06B6B) } else { accent };
        ui.painter().rect_filled(btn_r, 16.0, if is_mixing { veil(0.14) } else { btn_fill });
        if is_mixing && progress > 0.0 {
            ui.painter().rect_filled(Rect::from_min_size(btn_r.min, vec2(btn_r.width() * progress, btn_r.height())), 16.0, btn_fill);
        }
        let btn_txt = if is_mixing {
            format!("Cancel mix ({:.0}%)", progress * 100.0)
        } else {
            format!("Mix now ({}s · {})", displayed_secs, active_plan.as_ref().map_or(app.saved.transition_mode.label(), |p| p.mode.label()))
        };
        ui.painter().text(btn_r.center(), Align2::CENTER_CENTER, btn_txt, bold(12.0), if is_mixing { TEXT } else { ON_ACCENT });
        if btn_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            if is_mixing {
                out.push(Action::MixCancel);
            } else if let Some(b) = selected_b.clone() {
                out.push(Action::MixStart(b));
            }
        }
        if can_save {
            let sr_btn = Rect::from_min_size(pos2(btn_r.right() + 8.0, btn_y), vec2(save_w, 32.0));
            let sbr = ui.interact(sr_btn, Id::new("mix-save-rule"), Sense::click());
            ui.painter().rect(sr_btn, 16.0, if cur_rule.is_some() { accent.gamma_multiply(0.24) } else { veil(0.10) }, Stroke::new(1.0_f32, if cur_rule.is_some() { accent } else { veil(0.20) }), StrokeKind::Inside);
            ui.painter().text(sr_btn.center(), Align2::CENTER_CENTER, if cur_rule.is_some() { "Update rule" } else { "Save rule" }, medium(11.5), TEXT);
            if sbr.on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
                && let (Some(cur), Some(b)) = (cur_item, selected_b.clone())
            {
                out.push(Action::SaveMixRule(
                    cur.video_id.clone(),
                    crate::app::CustomMixRule {
                        auto_mode: app.saved.auto_mix_smart,
                        mode: active_plan.as_ref().map_or(app.saved.transition_mode, |p| p.mode),
                        duration_secs: displayed_secs,
                        cue_in_secs: displayed_cue,
                        outro_offset_secs: displayed_outro,
                        target_track: Some(b),
                    },
                ));
            }
        }

        if !app.saved.mix_rules.is_empty() {
            let mut rx = mrect.left() + 12.0;
            let ry = btn_y + 38.0;
            for (from_id, r) in app.saved.mix_rules.iter().take(4) {
                let name = r.target_track.as_ref().map_or("Queue", |t| t.title.as_str());
                let short: String = name.chars().take(12).collect();
                let mode_tag = if r.auto_mode { "Auto".to_owned() } else { format!("{} {}s", r.mode.label(), r.duration_secs) };
                let chip_txt = format!("-> {short} · {mode_tag}  ×");
                let cw = (chip_txt.len() as f32 * 5.8 + 18.0).min(180.0);
                if rx + cw > mrect.right() - 12.0 {
                    break;
                }
                let rr = Rect::from_min_size(pos2(rx, ry), vec2(cw, 22.0));
                let rresp = ui.interact(rr, Id::new(("mix-rule-del", from_id)), Sense::click());
                ui.painter().rect(rr, 11.0, veil(0.08 + 0.05 * hover_of(ui, &rresp)), Stroke::new(1.0_f32, veil(0.16)), StrokeKind::Inside);
                label(ui, rr.center(), Align2::CENTER_CENTER, &chip_txt, sans(10.0), TEXT, cw - 10.0);
                if rresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    out.push(Action::RemoveMixRule(from_id.clone()));
                }
                rx += cw + 6.0;
            }
        }
        }

        ui.add_space(10.0);
        eq_preset_row(ui, size, app.saved.eq_preset, out);
        ui.add_space(4.0);
        eq_curve_row(
            ui,
            vec2(width, curve_h),
            app.saved.eq_preset,
            app.saved.custom_eq_gains,
            !is_auto && app.saved.bass_boost,
            out,
        );

        ui.add_space(10.0);
        let slider_w = width - 20.0;
        let sl_rows: [(&str, String, f32, f32, f32, f32); 6] = [
            ("Speed & pitch", format!("{:.2}x", app.saved.sound_speed), app.saved.sound_speed, 0.75, 1.25, 1.0),
            ("Filter low-pass", filter_readout(app.saved.sound_filter), app.saved.sound_filter, 0.0, 1.0, 1.0),
            ("Reverb hall", format!("{:.0}%", app.saved.sound_reverb * 100.0), app.saved.sound_reverb, 0.0, 1.0, 0.0),
            ("Transition length", format!("{displayed_secs}s"), displayed_secs as f32, 2.0, 12.0, 6.0),
            ("Deck B Cue-In", if displayed_cue == 0 { "Start (0s)".to_owned() } else { format!("{displayed_cue}s") }, displayed_cue as f32, 0.0, 45.0, 0.0),
            ("Outro trim (A)", if displayed_outro == 0 { "Auto".to_owned() } else { format!("-{displayed_outro}s") }, displayed_outro as f32, 0.0, 20.0, 0.0),
        ];
        for (idx, (lbl, readout, val, mn, mx, def)) in sl_rows.into_iter().enumerate() {
            let (sr, _) = ui.allocate_exact_size(vec2(width, 36.0), Sense::hover());
            let r = Rect::from_min_size(pos2(sr.left() + 10.0, sr.top()), vec2(slider_w, 36.0));
            if let Some(next) = compact_mix_slider(ui, r, Id::new(("mix-sl", lbl)), lbl, &readout, val, mn, mx, def, accent) {
                match idx {
                    0 => out.push(Action::SetSoundSpeed(next)),
                    1 => out.push(Action::SetSoundFilter(next)),
                    2 => out.push(Action::SetSoundReverb(next)),
                    3 => {
                        let sec = next.round().clamp(2.0, 12.0) as u8;
                        out.push(Action::SetCrossfadeSecs(sec));
                        if let (Some(cur), Some(rl)) = (cur_item, cur_rule) {
                            let mut next_r = rl.clone();
                            next_r.auto_mode = false;
                            next_r.duration_secs = sec;
                            out.push(Action::SaveMixRule(cur.video_id.clone(), next_r));
                        }
                    }
                    4 => {
                        let sec = next.round().clamp(0.0, 45.0) as u8;
                        if let (Some(cur), Some(rl)) = (cur_item, cur_rule) {
                            let mut next_r = rl.clone();
                            next_r.cue_in_secs = sec;
                            out.push(Action::SaveMixRule(cur.video_id.clone(), next_r));
                        } else {
                            out.push(Action::SetMixCueIn(sec));
                        }
                    }
                    _ => {
                        let sec = next.round().clamp(0.0, 20.0) as u8;
                        if let (Some(cur), Some(rl)) = (cur_item, cur_rule) {
                            let mut next_r = rl.clone();
                            next_r.outro_offset_secs = sec;
                            out.push(Action::SaveMixRule(cur.video_id.clone(), next_r));
                        } else {
                            out.push(Action::SetMixOutroOffset(sec));
                        }
                    }
                }
            }
        }

        ui.add_space(8.0);
        let pad_gap = 8.0_f32;
        let pad_w = (width - 20.0 - pad_gap * 2.0) / 3.0;
        let pad_h = 38.0_f32;
        let pads: [(&str, bool, Action); 6] = [
            ("Bass boost", app.saved.bass_boost, Action::BassBoost(!app.saved.bass_boost)),
            ("Lo-fi tape", app.saved.sound_lofi, Action::SetSoundLoFi(!app.saved.sound_lofi)),
            ("Spatial wide", app.saved.spatial_audio, Action::SpatialAudio(!app.saved.spatial_audio)),
            ("8D orbit", app.saved.sound_8d, Action::SetSound8D(!app.saved.sound_8d)),
            ("Even volume", app.saved.normalize_volume, Action::EvenVolume(!app.saved.normalize_volume)),
            ("Block AI songs", app.saved.block_ai_music, Action::BlockAiMusic(!app.saved.block_ai_music)),
        ];
        for row_idx in 0..2 {
            let (pr, _) = ui.allocate_exact_size(vec2(width, pad_h), Sense::hover());
            for col in 0..3 {
                let (name, active, act) = pads[row_idx * 3 + col].clone();
                let x = pr.left() + 10.0 + col as f32 * (pad_w + pad_gap);
                let rect = Rect::from_min_size(pos2(x, pr.top()), vec2(pad_w, pad_h));
                if dj_pad(ui, rect, Id::new(("dj-pad", name)), name, active, accent) {
                    out.push(act);
                }
            }
            if row_idx == 0 {
                ui.add_space(pad_gap);
            }
        }

        ui.add_space(10.0);
        let (ml, _) = ui.allocate_exact_size(vec2(width, 18.0), Sense::hover());
        label(ui, pos2(ml.left() + 12.0, ml.center().y), Align2::LEFT_CENTER, "QUICK MACROS (SET SLIDERS & PADS)", bold(10.0), FAINT, width - 24.0);
        ui.add_space(4.0);
        let cols = 5usize;
        let gap = 6.0_f32;
        let chip_w = ((width - 20.0 - gap * (cols - 1) as f32) / cols as f32).max(86.0);
        let chip_h = 28.0_f32;
        for row_idx in 0..2 {
            let (row_rect, _) = ui.allocate_exact_size(vec2(width, chip_h), Sense::hover());
            for col in 0..cols {
                let style = SoundStyle::ALL[row_idx * cols + col];
                let x = row_rect.left() + 10.0 + col as f32 * (chip_w + gap);
                let chip = Rect::from_min_size(pos2(x, row_rect.top()), vec2(chip_w, chip_h));
                let resp = ui.interact(chip, Id::new(("sound-macro", style.label())), Sense::click());
                let hov = hover_of(ui, &resp);
                let active = app.saved.sound_style == style && !app.sound_bypass;
                ui.painter().rect(
                    chip,
                    14.0,
                    if active { accent } else { glass(255, 255, 255, (12.0 + 12.0 * hov) as u8) },
                    Stroke::new(1.0_f32, if active { accent } else { veil(0.12 + 0.08 * hov) }),
                    StrokeKind::Inside,
                );
                ui.painter().text(
                    chip.center(),
                    Align2::CENTER_CENTER,
                    style.label(),
                    if active { bold(10.5) } else { medium(10.5) },
                    if active { ON_ACCENT } else { TEXT },
                );
                if resp.on_hover_text(style.hint()).on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    out.push(Action::SetSoundStyle(style));
                }
            }
            if row_idx == 0 {
                ui.add_space(gap);
            }
        }
    });
    let text = "Drag any dot on the 7-band EQ curve (-9 to +9 dB), double-click sliders to reset, and blend songs seamlessly with Mix A to B.";
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, text, sans(12.0), FAINT, card.width());
}

fn eq_curve_row(ui: &mut Ui, size: Vec2, preset: EqPreset, custom_gains: [f32; 7], bass_boost: bool, out: &mut Vec<Action>) {
    let (slot, _) = ui.allocate_exact_size(size, Sense::hover());
    let panel = slot.shrink2(vec2(12.0, 2.0));
    ui.painter().rect(
        panel,
        14.0,
        glass(255, 255, 255, 10),
        Stroke::new(1.0_f32, veil(0.11)),
        StrokeKind::Inside,
    );
    ui.painter().hline(
        (panel.left() + 14.0)..=(panel.right() - 14.0),
        panel.top() + 1.0,
        Stroke::new(1.0_f32, veil(0.10)),
    );
    let gains = if preset == EqPreset::Custom {
        let mut g = custom_gains;
        if bass_boost {
            g[0] += 2.6;
            g[1] += 1.4;
            g[2] -= 0.8;
        }
        g
    } else {
        preset.band_gains(bass_boost)
    };
    let max_db = 9.0_f32;
    let tick_db = 6.0_f32;
    let left_pad = 44.0;
    let right_pad = 24.0;
    let x_start = panel.left() + left_pad;
    let x_end = panel.right() - right_pad;
    let plot_w = (x_end - x_start).max(1.0);
    let top = panel.top() + 44.0;
    let bottom = panel.bottom() - 28.0;
    let mid_y = (top + bottom) * 0.5;
    let half_h = (bottom - top) * 0.5;

    let title = if preset == EqPreset::Auto {
        "Adaptive 7-band EQ"
    } else {
        "7-band EQ response"
    };
    let subtitle = if preset == EqPreset::Auto {
        "Baseline curve · shifts live per song"
    } else if bass_boost {
        "Custom curve · Deep bass active"
    } else {
        "Studio curve · dB gain"
    };
    label(
        ui,
        pos2(panel.left() + 16.0, panel.top() + 16.0),
        Align2::LEFT_CENTER,
        title,
        medium(11.5),
        TEXT,
        panel.width() * 0.5,
    );
    label(
        ui,
        pos2(panel.right() - 16.0, panel.top() + 16.0),
        Align2::RIGHT_CENTER,
        subtitle,
        sans(10.5),
        FAINT,
        panel.width() * 0.5,
    );

    for (db, alpha, lbl_color) in [(tick_db, 0.06, FAINT), (0.0, 0.16, MUTED), (-tick_db, 0.06, FAINT)] {
        let y = (mid_y - (db / max_db) * half_h).clamp(top, bottom);
        ui.painter().hline(x_start..=x_end, y, Stroke::new(1.0, veil(alpha)));
        let txt = if db > 0.0 {
            format!("+{db:.0}")
        } else if db < 0.0 {
            format!("{db:.0}")
        } else {
            "0 dB".to_owned()
        };
        ui.painter()
            .text(pos2(x_start - 8.0, y), Align2::RIGHT_CENTER, txt, sans(9.5), lbl_color);
    }

    let n = gains.len();
    let knot_inset = 20.0;
    let knot_span = (plot_w - 2.0 * knot_inset).max(1.0);
    let mut knots = Vec::with_capacity(n);
    let mut shown_gains = Vec::with_capacity(n);
    ui.painter().text(
        pos2(x_start - 8.0, panel.bottom() - 12.0),
        Align2::RIGHT_CENTER,
        "Hz",
        sans(9.0),
        FAINT,
    );
    for (idx, (&db, hz)) in gains.iter().zip(crate::player::EQ_LABELS).enumerate() {
        let shown = ui
            .ctx()
            .animate_value_with_time(Id::new(("eq-bar", idx)), db.clamp(-8.2, 8.2), 0.24);
        let t = if n > 1 { idx as f32 / (n - 1) as f32 } else { 0.5 };
        let cx = x_start + knot_inset + knot_span * t;
        let tip_y = (mid_y - (shown / max_db) * half_h).clamp(top, bottom);
        ui.painter().vline(cx, top..=bottom, Stroke::new(1.0, veil(0.05)));
        ui.painter()
            .text(pos2(cx, panel.bottom() - 12.0), Align2::CENTER_CENTER, hz, sans(10.0), FAINT);
        knots.push(pos2(cx, tip_y));
        shown_gains.push(shown);
    }

    let mut spline = Vec::with_capacity(n * 12 + 2);
    spline.push(pos2(x_start, knots[0].y));
    const STEPS: usize = 12;
    for i in 0..n.saturating_sub(1) {
        let p0 = knots[i.saturating_sub(1)];
        let p1 = knots[i];
        let p2 = knots[i + 1];
        let p3 = knots[(i + 2).min(n - 1)];
        for s in 0..STEPS {
            let t = s as f32 / STEPS as f32;
            let t2 = t * t;
            let t3 = t2 * t;
            let x = 0.5
                * ((2.0 * p1.x)
                    + (-p0.x + p2.x) * t
                    + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2
                    + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
            let y = 0.5
                * ((2.0 * p1.y)
                    + (-p0.y + p2.y) * t
                    + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2
                    + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
            spline.push(pos2(x, y.clamp(top, bottom)));
        }
    }
    spline.push(knots[n - 1]);
    spline.push(pos2(x_end, knots[n - 1].y));

    let mut fill_mesh = egui::Mesh::default();
    let bot_col = ACCENT.gamma_multiply(0.0);
    for (i, &pt) in spline.iter().enumerate() {
        let height_ratio = ((bottom - pt.y) / (bottom - top).max(1.0)).clamp(0.0, 1.0);
        let top_col = ACCENT.gamma_multiply(0.08 + 0.18 * height_ratio);
        fill_mesh.colored_vertex(pt, top_col);
        fill_mesh.colored_vertex(pos2(pt.x, bottom), bot_col);
        if i > 0 {
            let base = (i as u32 - 1) * 2;
            fill_mesh.add_triangle(base, base + 1, base + 2);
            fill_mesh.add_triangle(base + 1, base + 3, base + 2);
        }
    }
    ui.painter().add(Shape::mesh(fill_mesh));
    ui.painter()
        .add(Shape::line(spline.clone(), Stroke::new(5.5, ACCENT.gamma_multiply(0.16))));
    ui.painter().add(Shape::line(spline, Stroke::new(2.2, ACCENT)));

    for (idx, (pt, shown)) in knots.into_iter().zip(shown_gains).enumerate() {
        let hit = Rect::from_center_size(pos2(pt.x, mid_y), vec2(32.0, (bottom - top).max(40.0) + 16.0));
        let resp = ui.interact(hit, Id::new(("eq-drag-band", idx)), Sense::click_and_drag());
        point_at(&resp);
        if resp.double_clicked() {
            out.push(Action::SetCustomEqBand(idx, 0.0));
        } else if (resp.dragged() || resp.clicked())
            && let Some(ptr) = resp.interact_pointer_pos()
        {
            let norm = ((mid_y - ptr.y) / half_h.max(1.0)).clamp(-1.0, 1.0);
            out.push(Action::SetCustomEqBand(idx, norm * 9.0));
        }
        let active = resp.hovered() || resp.dragged();
        ui.painter().circle_filled(pt, if active { 8.0 } else { 6.0 }, ACCENT.gamma_multiply(0.24));
        ui.painter().circle_filled(pt, if active { 4.8 } else { 3.8 }, ACCENT);
        ui.painter().circle_filled(pt, 1.8, ON_ACCENT);
        let db_text = if shown.abs() < 0.05 {
            "0".to_owned()
        } else if shown > 0.0 {
            format!("+{shown:.1}")
        } else {
            format!("{shown:.1}")
        };
        let label_y = if shown >= 0.0 {
            (pt.y - 13.0).max(panel.top() + 31.0)
        } else {
            (pt.y + 13.0).min(bottom - 4.0)
        };
        ui.painter().text(
            pos2(pt.x, label_y),
            Align2::CENTER_CENTER,
            db_text,
            medium(9.5),
            if shown.abs() < 0.05 { FAINT } else { TEXT },
        );
    }
}

fn eq_preset_row(ui: &mut Ui, size: Vec2, chosen: EqPreset, out: &mut Vec<Action>) {
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    let middle = rect.center().y;
    ui.painter().text(
        pos2(rect.left() + 22.0, middle),
        Align2::CENTER_CENTER,
        icon::WAVEFORM,
        glyph(17.0),
        MUTED,
    );
    let each = 46.0;
    let gap = 4.0;
    let total = EqPreset::ALL.len() as f32 * each + (EqPreset::ALL.len() - 1) as f32 * gap;
    let name_width = (rect.right() - total - 62.0 - rect.left()).max(80.0);
    label(
        ui,
        pos2(rect.left() + 46.0, middle),
        Align2::LEFT_CENTER,
        "Sound profile",
        medium(14.0),
        TEXT,
        name_width,
    );
    let mut x = rect.right() - total - 12.0;
    for preset in EqPreset::ALL {
        let active = preset == chosen;
        let pill = Rect::from_min_size(pos2(x, middle - 14.0), vec2(each, 28.0));
        let resp = ui.interact(pill, Id::new(("eq-set", preset.label())), Sense::click());
        let hover = hover_of(ui, &resp);
        ui.painter().rect(
            pill,
            14.0,
            if active {
                ACCENT
            } else {
                glass(255, 255, 255, (18.0 + 18.0 * hover) as u8)
            },
            Stroke::new(1.0, if active { ACCENT } else { veil(0.18 + 0.10 * hover) }),
            StrokeKind::Inside,
        );
        ui.painter().text(
            pill.center(),
            Align2::CENTER_CENTER,
            preset.label(),
            if active { bold(11.5) } else { medium(11.5) },
            if active { ON_ACCENT } else { TEXT },
        );
        if resp.clicked() && !active {
            out.push(Action::EqPreset(preset));
        }
        x += each + gap;
    }
}

fn eq_popover(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let accent = accent_color(app, ui.ctx());
    let w = ui.available_width();
    let (hdr, _) = ui.allocate_exact_size(vec2(w, 24.0), Sense::hover());
    label(ui, hdr.left_center(), Align2::LEFT_CENTER, "Mix & EQ", bold(12.0), TEXT, w - 104.0);
    let ab = Rect::from_min_size(pos2(hdr.right() - 88.0, hdr.center().y - 11.0), vec2(88.0, 22.0));
    let abr = ui.interact(ab, Id::new("pop-ab"), Sense::click());
    ui.painter().rect(
        ab,
        11.0,
        if app.sound_bypass { accent } else { veil(0.10) },
        Stroke::new(1.0_f32, if app.sound_bypass { accent } else { veil(0.18) }),
        StrokeKind::Inside,
    );
    ui.painter().text(
        ab.center(),
        Align2::CENTER_CENTER,
        if app.sound_bypass { "Dry on" } else { "Bypass" },
        medium(10.5),
        if app.sound_bypass { ON_ACCENT } else { MUTED },
    );
    if abr.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
        out.push(Action::ToggleSoundBypass);
    }
    ui.add_space(6.0);
    let pop_sliders: [(&str, String, f32, f32, f32, f32); 3] = [
        ("Speed", format!("{:.2}x", app.saved.sound_speed), app.saved.sound_speed, 0.75, 1.25, 1.0),
        ("Filter", filter_readout(app.saved.sound_filter), app.saved.sound_filter, 0.0, 1.0, 1.0),
        ("Reverb", format!("{:.0}%", app.saved.sound_reverb * 100.0), app.saved.sound_reverb, 0.0, 1.0, 0.0),
    ];
    for (idx, (lbl, readout, val, mn, mx, def)) in pop_sliders.into_iter().enumerate() {
        let (sr, _) = ui.allocate_exact_size(vec2(w, 28.0), Sense::hover());
        if let Some(next) = compact_mix_slider(ui, sr, Id::new(("pop-sl", lbl)), lbl, &readout, val, mn, mx, def, accent) {
            match idx {
                0 => out.push(Action::SetSoundSpeed(next)),
                1 => out.push(Action::SetSoundFilter(next)),
                _ => out.push(Action::SetSoundReverb(next)),
            }
        }
    }
    ui.add_space(8.0);
    let pg = 6.0_f32;
    let pw = (w - pg) * 0.5;
    let mini_pads: [(&str, bool, Action); 4] = [
        ("Bass boost", app.saved.bass_boost, Action::BassBoost(!app.saved.bass_boost)),
        ("Lo-fi", app.saved.sound_lofi, Action::SetSoundLoFi(!app.saved.sound_lofi)),
        ("Spatial", app.saved.spatial_audio, Action::SpatialAudio(!app.saved.spatial_audio)),
        ("8D orbit", app.saved.sound_8d, Action::SetSound8D(!app.saved.sound_8d)),
    ];
    for r in 0..2 {
        let (pr, _) = ui.allocate_exact_size(vec2(w, 30.0), Sense::hover());
        for c in 0..2 {
            let (lbl, active, act) = mini_pads[r * 2 + c].clone();
            let rect = Rect::from_min_size(pos2(pr.left() + c as f32 * (pw + pg), pr.top()), vec2(pw, 30.0));
            if dj_pad(ui, rect, Id::new(("pop-pad", lbl)), lbl, active, accent) {
                out.push(act);
            }
        }
        if r == 0 {
            ui.add_space(pg);
        }
    }
    ui.add_space(8.0);
    menu_divider(ui);
    ui.add_space(6.0);
    ui.horizontal_wrapped(|ui| {
        ui.spacing_mut().item_spacing = vec2(5.0, 5.0);
        for preset in EqPreset::ALL {
            let active = app.saved.eq_preset == preset;
            let (pill, resp) = ui.allocate_exact_size(vec2(52.0, 26.0), Sense::click());
            let hover = hover_of(ui, &resp);
            ui.painter().rect(
                pill,
                13.0,
                if active {
                    accent
                } else {
                    glass(255, 255, 255, (18.0 + 16.0 * hover) as u8)
                },
                Stroke::new(1.0_f32, if active { accent } else { veil(0.18) }),
                StrokeKind::Inside,
            );
            ui.painter().text(
                pill.center(),
                Align2::CENTER_CENTER,
                preset.label(),
                if active { bold(11.0) } else { medium(11.0) },
                if active { ON_ACCENT } else { TEXT },
            );
            if resp.clicked() && !active {
                out.push(Action::EqPreset(preset));
            }
        }
    });
}

fn window_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let card = section(ui, "Window", 2.0 * CARD_PAD + 2.0 * SETTING_ROW, |ui| {
        let size = vec2(ui.available_width(), SETTING_ROW);
        if switch_row(ui, size, icon::APP_WINDOW, "Minimize to tray on close", app.saved.hide_on_close) {
            out.push(Action::HideOnClose(!app.saved.hide_on_close));
        }
        if let Some(scale) = scale_row(ui, size, app.saved.ui_scale.unwrap_or(1.0), app.relative_fit()) {
            out.push(Action::UiScale(scale));
        }
    });
    let text = "Window scale is relative to your desktop's scaling.";
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, text, sans(12.0), FAINT, card.width());
}

fn scale_row(ui: &mut Ui, size: Vec2, chosen: f32, fit: f32) -> Option<f32> {
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    let middle = rect.center().y;
    ui.painter().text(
        pos2(rect.left() + 22.0, middle),
        Align2::CENTER_CENTER,
        icon::TEXT_AA,
        glyph(17.0),
        MUTED,
    );
    let options: Vec<(String, f32)> = scale::RELATIVE.map(|value| (scale::label(value), value)).into();
    let each = 54.0;
    let row_width = each * options.len() as f32;
    let name_width = rect.right() - row_width - 70.0 - rect.left();
    label(
        ui,
        pos2(rect.left() + 46.0, middle),
        Align2::LEFT_CENTER,
        "Scale",
        medium(13.5),
        TEXT,
        name_width.max(0.0),
    );
    let right = rect.right() - 12.0;
    for (index, (text, value)) in options.iter().enumerate() {
        let segment =
            Rect::from_min_size(pos2(right - row_width + each * index as f32, middle - 14.0), vec2(each, 28.0)).shrink2(vec2(2.0, 0.0));
        let allowed = *value <= fit + 0.01;
        let lit = allowed && (chosen - value).abs() < 0.01;
        let response = ui.interact(
            segment,
            Id::new(("scale", index)),
            if allowed { Sense::click() } else { Sense::hover() },
        );
        let hover = hover_of(ui, &response);
        let fill = match (allowed, lit) {
            (false, _) => veil(0.03),
            (_, true) => ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * hover),
            (_, false) => veil(0.09 + 0.05 * hover),
        };
        ui.painter().rect_filled(segment, 8.0, fill);
        let ink = match (allowed, lit) {
            (false, _) => FAINT,
            (_, true) => ON_ACCENT,
            (_, false) => TEXT,
        };
        ui.painter().text(segment.center(), Align2::CENTER_CENTER, text, sans(12.5), ink);
        if allowed {
            response.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, true, lit, text));
            if response.clicked() {
                return Some(*value);
            }
        } else {
            let reason = format!("{text}, not enough room on this screen");
            response.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, false, false, &reason));
        }
    }
    None
}

fn updates_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    if !app.beta_supported {
        return;
    }
    let choice = if app.beta_choice() { SETTING_ROW } else { 0.0 };
    let card = section(ui, "Updates", 2.0 * CARD_PAD + SETTING_ROW + choice, |ui| {
        let size = vec2(ui.available_width(), SETTING_ROW);
        if switch_row(ui, size, icon::FLASK, "Beta updates", app.saved.beta_updates) {
            out.push(Action::BetaUpdates(!app.saved.beta_updates));
        }
        if app.beta_choice() {
            let (row, _) = ui.allocate_exact_size(size, Sense::hover());
            let middle = row.center().y;
            let stay = text_button(ui, pos2(row.right() - 14.0, middle), Id::new("beta-stay"), "Stay on this build");
            let leave = text_button(ui, pos2(row.right() - 154.0, middle), Id::new("beta-leave"), "Go back to stable");
            if stay.clicked() {
                out.push(Action::StayOnBeta);
            }
            if leave.clicked() {
                out.push(Action::LeaveBeta);
            }
            let text = "This is a beta build. Stay on it, or go back now?";
            label(
                ui,
                pos2(row.left() + 46.0, middle),
                Align2::LEFT_CENTER,
                text,
                medium(13.5),
                MUTED,
                row.width() - 340.0,
            );
        }
    });
    let text = if app.beta_choice() {
        "Staying waits for the next stable release. Going back installs the latest stable now, after backing up your data.".to_owned()
    } else {
        format!("Also offers early builds of every change, which can be rough. You are on {VERSION}.")
    };
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, &text, sans(12.0), FAINT, card.width());
}

fn slider_row(ui: &mut Ui, size: Vec2, symbol: &str, text: &str, value: f32, min: f32, enabled: bool) -> Option<f32> {
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    let middle = rect.center().y;
    ui.painter()
        .text(pos2(rect.left() + 22.0, middle), Align2::CENTER_CENTER, symbol, glyph(17.0), MUTED);
    let percent_w = 44.0;
    let right_pad = 16.0;
    let preferred = if rect.width() > 420.0 { 220.0 } else { SLIDER_WIDTH };
    let track_w = preferred.min((rect.width() - 170.0 - percent_w).max(64.0));
    let track_right = rect.right() - right_pad - percent_w;
    let track = Rect::from_min_max(pos2(track_right - track_w, middle - 2.0), pos2(track_right, middle + 2.0));
    let name_width = (track.left() - rect.left() - 60.0).max(52.0);
    label(
        ui,
        pos2(rect.left() + 46.0, middle),
        Align2::LEFT_CENTER,
        text,
        medium(13.5),
        TEXT,
        name_width,
    );
    let span = (1.0 - min).max(1e-4);
    let fraction = ((value - min) / span).clamp(0.0, 1.0);
    let reach = pos2(track.left() + track.width() * fraction, middle);
    ui.painter().rect_filled(track, 2.0, veil(0.18));
    ui.painter()
        .rect_filled(Rect::from_min_max(track.min, pos2(reach.x, track.bottom())), 2.0, ACCENT);
    ui.painter().circle_filled(reach, 7.0, TEXT);
    let percent = format!("{}%", (value.clamp(0.0, 1.0) * 100.0).round());
    label(
        ui,
        pos2(rect.right() - right_pad, middle),
        Align2::RIGHT_CENTER,
        &percent,
        sans(12.5),
        MUTED,
        percent_w,
    );
    if !enabled {
        return None;
    }
    let grab = ui.interact(track.expand2(vec2(10.0, 12.0)), Id::new(("slider", text)), Sense::click_and_drag());
    describe(&grab, text);
    let pointer = grab.interact_pointer_pos().filter(|_| grab.dragged() || grab.clicked())?;
    let fraction = ((pointer.x - track.left()) / track.width()).clamp(0.0, 1.0);
    Some(egui::lerp(min..=1.0, fraction))
}

fn overlay_unavailable() -> Option<&'static str> {
    let forced_x11 = std::env::var("WINIT_UNIX_BACKEND").is_ok_and(|backend| backend == "x11");
    let on_wayland = cfg!(all(unix, not(target_os = "macos"))) && std::env::var_os("WAYLAND_DISPLAY").is_some() && !forced_x11;
    (on_wayland && !hotkeys::layer_overlay())
        .then_some("This desktop does not let apps stay on top of other windows on Wayland, so the overlay is not available here")
}

fn overlay_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    if let Some(reason) = overlay_unavailable() {
        notice_section(ui, "Overlay", icon::PICTURE_IN_PICTURE, reason);
        return;
    }
    let height = 2.0 * CARD_PAD + 4.0 * SETTING_ROW;
    let card = section(ui, "Overlay", height, |ui| {
        let size = vec2(ui.available_width(), SETTING_ROW);
        if switch_row(ui, size, icon::PICTURE_IN_PICTURE, "Enable overlay", app.saved.overlay) {
            out.push(Action::OverlayEnabled(!app.saved.overlay));
        }
        let on = ui.ctx().animate_bool_with_time(Id::new("overlay-on"), app.saved.overlay, 0.16);
        ui.multiply_opacity(egui::lerp(0.4..=1.0, on));
        if let Some(opacity) = slider_row(
            ui,
            size,
            icon::CIRCLE_HALF,
            "Opacity",
            usable_opacity(app.saved.overlay_opacity),
            OVERLAY_OPACITY_MIN,
            app.saved.overlay,
        ) {
            out.push(Action::OverlayOpacity(opacity));
        }
        if switch_row(ui, size, icon::PLAY_CIRCLE, "Show playback controls", app.saved.overlay_controls) {
            out.push(Action::OverlayControls(!app.saved.overlay_controls));
        }
        if switch_row(ui, size, icon::LIST_BULLETS, "Show next up", app.saved.overlay_next_up) {
            out.push(Action::OverlayNextUp(!app.saved.overlay_next_up));
        }
    });
    let reset_at = pos2(card.right() - 10.0, card.top() - 15.0);
    if app.saved.overlay_position.is_some() && text_button(ui, reset_at, Id::new("overlay-reset"), "Reset position").clicked() {
        out.push(Action::OverlayResetPosition);
    }
    let text = "Opens with the Show / hide overlay hotkey, which needs global hotkeys on. Drag it to move it.";
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, text, sans(12.0), FAINT, card.width());
}

fn library_card(ui: &Ui, app: &App, item: &Item, cell: Rect, id: Id, out: &mut Vec<Action>) {
    let art = Rect::from_min_size(cell.min, Vec2::splat(cell.width()));
    let radius = if item.is_artist { art.width() / 2.0 } else { ART_RADIUS };
    let pinned = app.saved.sidebar.shows_in_sidebar(&item.browse_id);
    let pin_rect = Rect::from_center_size(pos2(art.right() - 22.0, art.top() + 22.0), Vec2::splat(32.0));
    let response = ui.interact(cell, id, Sense::click());
    let pin_hover = ui.rect_contains_pointer(pin_rect);
    let hover = ui.ctx().animate_bool_with_time(
        id,
        response.hovered() || response.has_focus() || response.context_menu_opened() || pin_hover,
        0.14,
    );

    if !item.is_artist {
        sleeved_record(ui, art, RECORD_PEEK * hover);
    }
    artwork(ui, &app.art, &item.thumb, art, radius);
    if hover > 0.0 {
        ui.painter().rect_filled(art, radius, shade(0.24 * hover));
    }
    if response.has_focus() {
        ui.painter().rect_stroke(art, radius, Stroke::new(1.5, TEXT), StrokeKind::Inside);
    }

    let badge_alpha = if pinned { 1.0 } else { hover };
    let mut pin_clicked = false;
    if badge_alpha > 0.01 {
        let pin_resp = ui.interact(pin_rect, id.with("pin"), Sense::click());
        let p_hover = hover_of(ui, &pin_resp);
        let bg = if pinned {
            ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * p_hover)
        } else {
            shade(0.68).lerp_to_gamma(FLOATING, 0.25 * p_hover)
        };
        ui.painter().circle_filled(pin_rect.center(), 15.0, bg.gamma_multiply(badge_alpha));
        let (font, ink, hint) = if pinned {
            (solid(14.0), ON_ACCENT, "Remove from sidebar")
        } else {
            (glyph(14.0), TEXT, "Add to sidebar")
        };
        ui.painter().text(
            pin_rect.center(),
            Align2::CENTER_CENTER,
            icon::PUSH_PIN,
            font,
            ink.gamma_multiply(badge_alpha),
        );
        describe(&pin_resp, hint);
        if pin_resp.on_hover_text(hint).clicked() {
            pin_clicked = true;
            out.push(Action::ToggleSidebarPin(item.clone()));
        }
    }

    label(
        ui,
        pos2(cell.left(), art.bottom() + 20.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(14.0),
        TEXT,
        cell.width(),
    );
    let kind_text = if item.is_artist {
        "Artist"
    } else if item.subtitle.is_empty() {
        ItemKind::of(item).label()
    } else {
        item.subtitle.as_str()
    };
    let tags = app.saved.sidebar.tags_of(&item.browse_id);
    let sub_line = if tags.is_empty() {
        kind_text.to_owned()
    } else {
        let joined: Vec<String> = tags.iter().take(2).map(|tag| format!("#{tag}")).collect();
        format!("{kind_text} · {}", joined.join(" "))
    };
    label(
        ui,
        pos2(cell.left(), art.bottom() + 40.0),
        Align2::LEFT_CENTER,
        &sub_line,
        sans(12.5),
        MUTED,
        cell.width(),
    );
    describe(&response, &item.title);
    if response.clicked() && !pin_clicked {
        out.push(Action::Go(Route::Browse(item.browse_id.clone())));
    }
    response.context_menu(|ui| sidebar_item_menu(ui, app, item, None, out));
}

fn library_row(ui: &mut Ui, app: &App, item: &Item, id: Id, out: &mut Vec<Action>) {
    let (rect, response) = ui.allocate_exact_size(vec2(ui.available_width(), ROW_HEIGHT), Sense::click());
    if !ui.is_rect_visible(rect) {
        return;
    }
    let pin_slot = Rect::from_center_size(pos2(rect.right() - 22.0, rect.center().y), Vec2::splat(32.0));
    let tag_slot = Rect::from_center_size(pos2(rect.right() - 58.0, rect.center().y), Vec2::splat(32.0));
    let buttons_hot = ui.rect_contains_pointer(pin_slot) || ui.rect_contains_pointer(tag_slot);
    let hover = ui.ctx().animate_bool_with_time(
        id,
        response.hovered() || response.has_focus() || response.context_menu_opened() || buttons_hot,
        HOVER_TIME,
    );
    ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.055 * hover));
    let art = Rect::from_min_size(pos2(rect.left() + 10.0, rect.center().y - 20.0), Vec2::splat(40.0));
    artwork(ui, &app.art, &item.thumb, art, if item.is_artist { 20.0 } else { 5.0 });

    let mut right_bound = tag_slot.left() - 10.0;
    let tags = app.saved.sidebar.tags_of(&item.browse_id);
    for tag in tags.iter().rev().take(3) {
        let text = format!("#{tag}");
        let galley = fit(ui, &text, sans(11.5), MUTED, 100.0, 1);
        let pill_w = galley.size().x + 14.0;
        if right_bound - pill_w < art.right() + 180.0 {
            break;
        }
        let pill_rect = Rect::from_min_size(pos2(right_bound - pill_w, rect.center().y - 11.0), vec2(pill_w, 22.0));
        ui.painter().rect_filled(pill_rect, 11.0, veil(0.07));
        centered_galley(ui, pill_rect, galley, MUTED);
        right_bound = pill_rect.left() - 6.0;
    }
    if let Some(folder_id) = app.saved.sidebar.folder_of(&item.browse_id)
        && let Some(folder) = app.saved.sidebar.folder(folder_id)
    {
        let tint = folder_color(folder.color);
        let galley = fit(ui, &folder.name, medium(11.5), tint, 110.0, 1);
        let pill_w = galley.size().x + 26.0;
        if right_bound - pill_w >= art.right() + 140.0 {
            let pill_rect = Rect::from_min_size(pos2(right_bound - pill_w, rect.center().y - 11.0), vec2(pill_w, 22.0));
            ui.painter().rect_filled(pill_rect, 11.0, tint.gamma_multiply(0.14));
            ui.painter().text(
                pos2(pill_rect.left() + 11.0, pill_rect.center().y),
                Align2::CENTER_CENTER,
                icon::FOLDER_SIMPLE,
                solid(11.0),
                tint,
            );
            ui.painter().galley(
                pos2(pill_rect.left() + 20.0, pill_rect.center().y - galley.size().y / 2.0),
                galley,
                tint,
            );
            right_bound = pill_rect.left() - 8.0;
        }
    }

    let left = art.right() + 14.0;
    let width = (right_bound - left).max(60.0);
    label(
        ui,
        pos2(left, rect.center().y - 9.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(14.0),
        TEXT,
        width,
    );
    let kind = ItemKind::of(item).label();
    let sub = if item.subtitle.is_empty() || item.subtitle.eq_ignore_ascii_case(kind) {
        kind.to_owned()
    } else {
        format!("{kind} · {}", item.subtitle)
    };
    label(
        ui,
        pos2(left, rect.center().y + 9.0),
        Align2::LEFT_CENTER,
        &sub,
        sans(12.5),
        MUTED,
        width,
    );

    let mut action_clicked = false;
    if hover > 0.05 || !tags.is_empty() {
        let tag_alpha = if tags.is_empty() { hover } else { 0.65 + 0.35 * hover };
        let tag_tone = if tags.is_empty() { MUTED } else { TEXT }.gamma_multiply(tag_alpha);
        if icon_button(ui, tag_slot, id.with("tag"), icon::TAG, glyph(15.0), tag_tone, "Edit tags").clicked() {
            action_clicked = true;
            out.push(Action::OpenTagEditor(item.clone()));
        }
    }
    let pinned = app.saved.sidebar.shows_in_sidebar(&item.browse_id);
    if pinned || hover > 0.05 {
        let (font, tone, hint) = if pinned {
            (solid(16.0), ACCENT, "Remove from sidebar")
        } else {
            (glyph(16.0), MUTED.gamma_multiply(hover), "Add to sidebar")
        };
        if icon_button(ui, pin_slot, id.with("pin"), icon::PUSH_PIN, font, tone, hint).clicked() {
            action_clicked = true;
            out.push(Action::ToggleSidebarPin(item.clone()));
        }
    }

    describe(&response, &item.title);
    if response.clicked() && !action_clicked {
        out.push(Action::Go(Route::Browse(item.browse_id.clone())));
    }
    response.context_menu(|ui| sidebar_item_menu(ui, app, item, None, out));
}

fn library_items_view(ui: &mut Ui, app: &App, items: &[&Item], salt: &str, out: &mut Vec<Action>) {
    match app.saved.sidebar.library_view {
        LibraryView::Grid => {
            let (cols, card_w) = columns(ui.available_width(), CARD_MIN, CARD_GAP);
            grid(
                ui,
                items.len(),
                cols,
                vec2(card_w, card_w + CARD_TEXT),
                vec2(CARD_GAP, 26.0),
                |ui, index, cell| {
                    library_card(
                        ui,
                        app,
                        items[index],
                        cell,
                        Id::new(("lib-card", salt, index, &items[index].browse_id)),
                        out,
                    );
                },
            );
        }
        LibraryView::List => {
            for (index, item) in items.iter().copied().enumerate() {
                library_row(ui, app, item, Id::new(("lib-row", salt, index, &item.browse_id)), out);
            }
        }
    }
}

fn library_section_header(ui: &mut Ui, title: &str, count: usize, action_text: Option<&str>, id: Id) -> bool {
    let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 38.0), Sense::hover());
    let title_galley = fit(ui, title, display(28.0), TEXT, row.width() - 120.0, 1);
    let title_width = title_galley.size().x;
    ui.painter()
        .galley(pos2(row.left(), row.center().y - title_galley.size().y / 2.0), title_galley, TEXT);
    label(
        ui,
        pos2(row.left() + title_width + 10.0, row.center().y + 1.0),
        Align2::LEFT_CENTER,
        &count.to_string(),
        sans(14.0),
        FAINT,
        48.0,
    );
    action_text.is_some_and(|text| text_button(ui, row.right_center(), id, text).clicked())
}

fn quick_tile(ui: &Ui, rect: Rect, id: Id, symbol: &str, tint: Color32, title: &str, subtitle: &str) -> Response {
    let response = ui.interact(rect, id, Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(rect, 10.0, veil(0.05 + 0.04 * hover));
    ui.painter()
        .rect_stroke(rect, 10.0, Stroke::new(1.0, veil(0.06 + 0.06 * hover)), StrokeKind::Inside);
    let badge = Rect::from_min_size(pos2(rect.left() + 12.0, rect.center().y - 20.0), Vec2::splat(40.0));
    ui.painter().rect_filled(badge, 8.0, tint.gamma_multiply(0.16));
    ui.painter().text(badge.center(), Align2::CENTER_CENTER, symbol, solid(19.0), tint);
    let (left, width) = (badge.right() + 12.0, (rect.right() - badge.right() - 22.0).max(40.0));
    label(
        ui,
        pos2(left, rect.center().y - 9.0),
        Align2::LEFT_CENTER,
        title,
        medium(14.0),
        TEXT,
        width,
    );
    label(
        ui,
        pos2(left, rect.center().y + 9.0),
        Align2::LEFT_CENTER,
        subtitle,
        sans(12.5),
        MUTED,
        width,
    );
    describe(&response, title);
    response
}

fn library_page(app: &mut App, ui: &mut Ui, out: &mut Vec<Action>) {
    let catalog = app.catalog();
    let filter = app.library_filter.clone();
    let active_tag = app.library_tag.clone();
    let mut playlists: Vec<&Item> = Vec::new();
    let mut albums: Vec<&Item> = Vec::new();
    let mut artists: Vec<&Item> = Vec::new();
    for item in catalog.iter() {
        if !app.saved.sidebar.matches_item(item, &filter, None, active_tag.as_deref()) {
            continue;
        }
        match ItemKind::of(item) {
            ItemKind::Playlist => playlists.push(item),
            ItemKind::Album => albums.push(item),
            ItemKind::Artist => artists.push(item),
        }
    }
    app.saved.sidebar.sort_items(&mut playlists);
    app.saved.sidebar.sort_items(&mut albums);
    app.saved.sidebar.sort_items(&mut artists);

    let total_playlists = catalog.iter().filter(|item| ItemKind::of(item) == ItemKind::Playlist).count();
    let total_albums = catalog.iter().filter(|item| ItemKind::of(item) == ItemKind::Album).count();
    let total_artists = catalog.iter().filter(|item| ItemKind::of(item) == ItemKind::Artist).count();

    ui.add_space(6.0);
    let mut parts = Vec::new();
    if total_playlists > 0 {
        parts.push(if total_playlists == 1 {
            "1 playlist".to_owned()
        } else {
            format!("{total_playlists} playlists")
        });
    }
    if total_albums > 0 {
        parts.push(if total_albums == 1 {
            "1 album".to_owned()
        } else {
            format!("{total_albums} albums")
        });
    }
    if total_artists > 0 {
        parts.push(if total_artists == 1 {
            "1 artist".to_owned()
        } else {
            format!("{total_artists} artists")
        });
    }
    let stats = if parts.is_empty() {
        "Your saved playlists, albums & artists".to_owned()
    } else {
        parts.join(" · ")
    };
    let title_galley = fit(ui, "Library", display(56.0), TEXT, 240.0, 1);
    let stats_galley = fit(ui, &stats, sans(13.5), MUTED, (ui.available_width() - 320.0).max(120.0), 1);
    let head_height = title_galley.size().y + HEADING_GAP + stats_galley.size().y;
    let (head, _) = ui.allocate_exact_size(vec2(ui.available_width(), head_height), Sense::hover());
    let stats_top = head.top() + title_galley.size().y + HEADING_GAP;
    ui.painter().galley(head.left_top(), title_galley, TEXT);
    ui.painter().galley(pos2(head.left(), stats_top), stats_galley, MUTED);

    let mut right = head.right();
    let toggle_rect = Rect::from_min_size(pos2(right - 72.0, head.center().y - 18.0), vec2(72.0, 36.0));
    ui.painter().rect_filled(toggle_rect, 18.0, veil(0.06));
    let views = [
        (LibraryView::Grid, icon::SQUARES_FOUR, "Grid view", toggle_rect.left() + 18.0),
        (LibraryView::List, icon::LIST_BULLETS, "List view", toggle_rect.right() - 18.0),
    ];
    for (view, symbol, hint, cx_pos) in views {
        let active = app.saved.sidebar.library_view == view;
        let slot = Rect::from_center_size(pos2(cx_pos, toggle_rect.center().y), Vec2::splat(30.0));
        if active {
            ui.painter().circle_filled(slot.center(), 14.0, veil(0.14));
        }
        let tone = if active { TEXT } else { MUTED };
        if icon_button(ui, slot, Id::new(("lib-view", hint)), symbol, glyph(16.0), tone, hint).clicked() {
            out.push(Action::LibraryView(view));
        }
    }
    right = toggle_rect.left() - 10.0;

    let sort_label = app.saved.sidebar.library_sort.label();
    let sort_galley = fit(ui, sort_label, medium(13.0), TEXT, 140.0, 1);
    let sort_w = sort_galley.size().x + 42.0;
    let sort_rect = Rect::from_min_size(pos2(right - sort_w, head.center().y - 18.0), vec2(sort_w, 36.0));
    let sort_btn = ui.interact(sort_rect, Id::new("lib-sort"), Sense::click());
    let sort_hover = hover_of(ui, &sort_btn);
    ui.painter().rect_filled(sort_rect, 18.0, veil(0.06 + 0.05 * sort_hover));
    ui.painter().text(
        pos2(sort_rect.left() + 18.0, sort_rect.center().y),
        Align2::CENTER_CENTER,
        icon::ARROWS_DOWN_UP,
        glyph(14.0),
        MUTED.lerp_to_gamma(TEXT, sort_hover),
    );
    ui.painter().galley(
        pos2(sort_rect.left() + 30.0, sort_rect.center().y - sort_galley.size().y / 2.0),
        sort_galley,
        TEXT,
    );
    describe(&sort_btn, "Sort library");
    egui::Popup::menu(&sort_btn).gap(4.0).align(egui::RectAlign::BOTTOM_END).show(|ui| {
        ui.set_width(MENU_WIDTH);
        for option in LibrarySort::EVERY {
            let active = app.saved.sidebar.library_sort == option;
            if menu_row(ui, if active { icon::CHECK } else { "" }, glyph(15.0), ACCENT, option.label()).clicked() {
                out.push(Action::LibrarySort(option));
                ui.close();
            }
        }
    });
    right = sort_rect.left() - 10.0;

    let folder_galley = fit(ui, "New folder", medium(13.0), TEXT, 110.0, 1);
    let folder_w = folder_galley.size().x + 42.0;
    let folder_rect = Rect::from_min_size(pos2(right - folder_w, head.center().y - 18.0), vec2(folder_w, 36.0));
    let folder_btn = ui.interact(folder_rect, Id::new("lib-new-folder"), Sense::click());
    let folder_hover = hover_of(ui, &folder_btn);
    ui.painter().rect_filled(folder_rect, 18.0, veil(0.08 + 0.05 * folder_hover));
    ui.painter().text(
        pos2(folder_rect.left() + 18.0, folder_rect.center().y),
        Align2::CENTER_CENTER,
        icon::FOLDER_SIMPLE_PLUS,
        glyph(15.0),
        ACCENT,
    );
    ui.painter().galley(
        pos2(folder_rect.left() + 30.0, folder_rect.center().y - folder_galley.size().y / 2.0),
        folder_galley,
        TEXT,
    );
    describe(&folder_btn, "New folder");
    if folder_btn.clicked() {
        out.push(Action::OpenFolderEditor(None));
    }

    ui.add_space(16.0);
    let (tabs_row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 38.0), Sense::hover());
    let mut tx = tabs_row.left() - LIBRARY_TAB_PADDING;
    let captions: Vec<(LibraryTab, String)> = [
        LibraryTab::All,
        LibraryTab::Playlists,
        LibraryTab::Albums,
        LibraryTab::Artists,
        LibraryTab::Folders,
    ]
    .into_iter()
    .map(|kind| {
        let badge = match kind {
            LibraryTab::All | LibraryTab::Liked => None,
            LibraryTab::Playlists => Some(total_playlists),
            LibraryTab::Albums => Some(total_albums),
            LibraryTab::Artists => Some(total_artists),
            LibraryTab::Folders => Some(app.saved.sidebar.folders.len()),
        };
        let caption = match badge {
            Some(n) if n > 0 => format!("{}  {n}", kind.label()),
            _ => kind.label().to_owned(),
        };
        (kind, caption)
    })
    .collect();
    let galleys: Vec<_> = captions
        .iter()
        .map(|(_, caption)| fit(ui, caption, medium(13.5), TEXT, 170.0, 1))
        .collect();
    let tabs_width: f32 = galleys.iter().map(|galley| galley.size().x + 2.0 * LIBRARY_TAB_PADDING + 6.0).sum();
    let wanted_filter_w = 210.0_f32.min((tabs_row.width() * 0.28).max(140.0));
    let filter_beside = tabs_row.width() - tabs_width - 14.0 >= wanted_filter_w.min(160.0);
    let field = if filter_beside {
        let filter_w = wanted_filter_w.min(tabs_row.width() - tabs_width - 14.0);
        Rect::from_min_size(pos2(tabs_row.right() - filter_w, tabs_row.center().y - 17.0), vec2(filter_w, 34.0))
    } else {
        ui.add_space(8.0);
        let (filter_row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 38.0), Sense::hover());
        Rect::from_min_size(
            pos2(filter_row.left(), filter_row.center().y - 17.0),
            vec2(260.0_f32.min(filter_row.width()), 34.0),
        )
    };
    for ((kind, caption), galley) in captions.iter().zip(galleys) {
        let kind = *kind;
        let active = app.library_tab == kind;
        let pill_w = galley.size().x + 2.0 * LIBRARY_TAB_PADDING;
        let rect = Rect::from_min_size(pos2(tx, tabs_row.center().y - 16.0), vec2(pill_w, 32.0));
        let response = ui.interact(rect, Id::new(("lib-tab", kind)), Sense::click());
        let hover = hover_of(ui, &response);
        let fill = if active { ACCENT.gamma_multiply(0.18) } else { veil(0.06 * hover) };
        let ink = if active { ACCENT } else { MUTED.lerp_to_gamma(TEXT, hover) };
        ui.painter().rect_filled(rect, 16.0, fill);
        centered_galley(ui, rect, galley, ink);
        describe(&response, caption);
        if response.clicked() {
            out.push(Action::LibraryTab(kind));
        }
        tx += pill_w + 6.0;
    }

    let bg = ui.painter().add(Shape::Noop);
    ui.painter().text(
        pos2(field.left() + 16.0, field.center().y),
        Align2::CENTER_CENTER,
        icon::MAGNIFYING_GLASS,
        glyph(14.0),
        FAINT,
    );
    let input = Rect::from_min_max(pos2(field.left() + 32.0, field.top()), pos2(field.right() - 28.0, field.bottom()));
    let filter_resp = ui
        .scope_builder(
            UiBuilder::new().max_rect(input).layout(egui::Layout::left_to_right(Align::Center)),
            |ui| {
                ui.add(
                    egui::TextEdit::singleline(&mut app.library_filter)
                        .id(Id::new("library-filter"))
                        .frame(false)
                        .margin(Margin::ZERO)
                        .desired_width(input.width())
                        .font(sans(13.5))
                        .text_color(TEXT)
                        .hint_text(RichText::new("Filter library...").color(FAINT)),
                )
            },
        )
        .inner;
    let focus = ui
        .ctx()
        .animate_bool_with_time(Id::new("library-filter-focus"), filter_resp.has_focus(), 0.12);
    ui.painter().set(
        bg,
        RectShape::new(
            field,
            17.0,
            veil(0.06 + 0.02 * focus),
            Stroke::new(1.0, veil(0.08 + 0.32 * focus)),
            StrokeKind::Inside,
        ),
    );
    if !app.library_filter.is_empty() {
        let clear = Rect::from_center_size(pos2(field.right() - 14.0, field.center().y), Vec2::splat(24.0));
        if icon_button(
            ui,
            clear,
            Id::new("library-filter-clear"),
            icon::X,
            glyph(12.0),
            MUTED,
            "Clear filter",
        )
        .clicked()
        {
            app.library_filter.clear();
        }
    }

    let all_tags = app.saved.sidebar.all_tags();
    if !all_tags.is_empty() && app.library_tab != LibraryTab::Liked {
        ui.add_space(10.0);
        let mut chips: Vec<(String, bool, Action, String)> = vec![(
            "All tags".to_owned(),
            app.library_tag.is_none(),
            Action::LibraryTag(None),
            "all".to_owned(),
        )];
        for tag in &all_tags {
            let selected = app.library_tag.as_deref().is_some_and(|current| current.eq_ignore_ascii_case(tag));
            let next = if selected { None } else { Some(tag.clone()) };
            chips.push((format!("#{tag}"), selected, Action::LibraryTag(next), tag.clone()));
        }
        let galleys: Vec<_> = chips.iter().map(|(text, ..)| fit(ui, text, medium(12.0), TEXT, 140.0, 1)).collect();
        let bar_width = ui.available_width();
        let (mut x, mut line) = (0.0_f32, 0_usize);
        let mut places = Vec::with_capacity(chips.len());
        for galley in &galleys {
            let w = galley.size().x + 20.0;
            if x > 0.0 && x + w > bar_width {
                x = 0.0;
                line += 1;
            }
            places.push((x, line, w));
            x += w + 6.0;
        }
        let (tag_bar, _) = ui.allocate_exact_size(vec2(bar_width, 30.0 * (line + 1) as f32 - 2.0), Sense::hover());
        for (((text, selected, action, key), galley), (x, line, w)) in chips.into_iter().zip(galleys).zip(places) {
            let rect = Rect::from_min_size(pos2(tag_bar.left() + x, tag_bar.top() + 30.0 * line as f32 + 2.0), vec2(w, 24.0));
            let resp = ui.interact(rect, Id::new(("lib-tag-chip", key)), Sense::click());
            let hover = hover_of(ui, &resp);
            let fill = if selected {
                ACCENT.gamma_multiply(0.2)
            } else {
                veil(0.05 + 0.04 * hover)
            };
            let ink = if selected { ACCENT } else { MUTED.lerp_to_gamma(TEXT, hover) };
            ui.painter().rect_filled(rect, 12.0, fill);
            centered_galley(ui, rect, galley, ink);
            describe(&resp, &text);
            if resp.clicked() {
                out.push(action);
            }
        }
    }

    ui.add_space(16.0);
    match app.library_tab {
        LibraryTab::All => {
            if !app.saved.sidebar.folders.is_empty() {
                let (cols, tile_w) = columns(ui.available_width(), 220.0, 14.0);
                grid(
                    ui,
                    app.saved.sidebar.folders.len(),
                    cols,
                    vec2(tile_w, 64.0),
                    vec2(14.0, 12.0),
                    |ui, index, cell| {
                        if let Some(folder) = app.saved.sidebar.folders.get(index) {
                            let sub = if folder.items.len() == 1 {
                                "1 item".to_owned()
                            } else {
                                format!("{} items", folder.items.len())
                            };
                            let resp = quick_tile(
                                ui,
                                cell,
                                Id::new(("lib-quick-folder", &folder.id)),
                                icon::FOLDER_SIMPLE,
                                folder_color(folder.color),
                                &folder.name,
                                &sub,
                            );
                            if resp.clicked() {
                                out.push(Action::LibraryFolder(Some(folder.id.clone())));
                            }
                            resp.context_menu(|ui| folder_menu(ui, folder, None, out));
                        }
                    },
                );
                ui.add_space(20.0);
            }

            if playlists.is_empty() && albums.is_empty() && artists.is_empty() {
                ui.add_space(20.0);
                if filter.trim().is_empty() && active_tag.is_none() {
                    let hint = if app.saved.account.is_some() {
                        "Bookmark any playlist, album, or artist to save it here. Liked songs and Recent live in the top bar."
                    } else {
                        "Sign in to sync your YouTube Music library, or bookmark playlists and albums locally. Liked and Recent stay in the top bar."
                    };
                    message(ui, icon::BOOKS, "No saved collections yet", hint);
                    ui.add_space(16.0);
                    let cta_w = 152.0;
                    let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 38.0), Sense::hover());
                    let origin = pos2(row.center().x - cta_w * 0.5, row.top());
                    if app.saved.account.is_some() {
                        if pill(ui, origin, Id::new("lib-browse-home"), icon::HOUSE, "Browse Home", true).clicked() {
                            out.push(Action::Go(Route::Home));
                        }
                    } else if pill(ui, origin, Id::new("lib-sign-in"), icon::USER, "Sign in", true).clicked() {
                        out.push(Action::OpenSignIn);
                    }
                } else {
                    message(
                        ui,
                        icon::MAGNIFYING_GLASS,
                        "Nothing matches this filter",
                        "Try another keyword or clear active tags.",
                    );
                }
                return;
            }

            let sections = [
                ("Playlists", &playlists, LibraryTab::Playlists, "playlists"),
                ("Albums", &albums, LibraryTab::Albums, "albums"),
                ("Artists", &artists, LibraryTab::Artists, "artists"),
            ];
            for (title, items, target_tab, salt) in sections {
                if items.is_empty() {
                    continue;
                }
                ui.add_space(28.0);
                let show_more = (items.len() > 12).then_some("See all");
                if library_section_header(ui, title, items.len(), show_more, Id::new(("lib-more", salt))) {
                    out.push(Action::LibraryTab(target_tab));
                }
                ui.add_space(10.0);
                let preview = &items[..items.len().min(12)];
                library_items_view(ui, app, preview, salt, out);
            }
        }
        LibraryTab::Playlists => {
            if playlists.is_empty() {
                message(
                    ui,
                    icon::PLAYLIST,
                    "No playlists here",
                    "Save playlists or adjust your filters to see them.",
                );
            } else {
                library_items_view(ui, app, &playlists, "tab-playlists", out);
            }
        }
        LibraryTab::Albums => {
            if albums.is_empty() {
                message(
                    ui,
                    icon::VINYL_RECORD,
                    "No albums here",
                    "Save albums or adjust your filters to see them.",
                );
            } else {
                library_items_view(ui, app, &albums, "tab-albums", out);
            }
        }
        LibraryTab::Artists => {
            if artists.is_empty() {
                message(
                    ui,
                    icon::MICROPHONE_STAGE,
                    "No artists here",
                    "Save artists or adjust your filters to see them.",
                );
            } else {
                library_items_view(ui, app, &artists, "tab-artists", out);
            }
        }
        LibraryTab::Liked => {
            let q = filter.trim().to_ascii_lowercase();
            let songs: Vec<Item> = app
                .saved
                .liked
                .iter()
                .filter(|song| {
                    q.is_empty() || song.title.to_ascii_lowercase().contains(&q) || song.subtitle.to_ascii_lowercase().contains(&q)
                })
                .cloned()
                .collect();
            if songs.is_empty() {
                let (title, hint) = if app.saved.liked.is_empty() {
                    ("No liked songs yet", "Tap the heart on any track to keep it here.")
                } else {
                    ("No matching liked songs", "Try another search word.")
                };
                message(ui, icon::HEART, title, hint);
            } else {
                let (bar, _) = ui.allocate_exact_size(vec2(ui.available_width(), 44.0), Sense::hover());
                if pill(ui, bar.min, Id::new("lib-liked-play"), icon::PLAY, "Play", true).clicked() {
                    out.push(Action::Play(songs.clone(), 0));
                }
                label(
                    ui,
                    pos2(bar.left() + 124.0, bar.center().y),
                    Align2::LEFT_CENTER,
                    &format!("{} songs", songs.len()),
                    sans(13.5),
                    MUTED,
                    160.0,
                );
                ui.add_space(12.0);
                let mut cx = Cx {
                    art: &app.art,
                    covers: &app.saved.covers,
                    playing: app.now_playing().map_or("", |item| item.video_id.as_str()),
                    paused: app.player.paused(),
                    liked: &app.saved.liked,
                    single: false,
                    loading_sections: Vec::new(),
                    out,
                };
                for index in 0..songs.len() {
                    track_row(ui, &mut cx, &songs, index, None);
                }
            }
        }
        LibraryTab::Folders => {
            if let Some(folder_id) = app.library_folder.clone()
                && let Some(folder) = app.saved.sidebar.folder(&folder_id).cloned()
            {
                let (bar, _) = ui.allocate_exact_size(vec2(ui.available_width(), 44.0), Sense::hover());
                let back_rect = Rect::from_min_size(pos2(bar.left(), bar.center().y - 16.0), vec2(118.0, 32.0));
                let back = ui.interact(back_rect, Id::new("folder-back"), Sense::click());
                let back_hover = hover_of(ui, &back);
                ui.painter().rect_filled(back_rect, 16.0, veil(0.06 * back_hover));
                ui.painter().text(
                    pos2(back_rect.left() + 14.0, back_rect.center().y),
                    Align2::CENTER_CENTER,
                    icon::CARET_LEFT,
                    glyph(14.0),
                    MUTED.lerp_to_gamma(TEXT, back_hover),
                );
                label(
                    ui,
                    pos2(back_rect.left() + 26.0, back_rect.center().y),
                    Align2::LEFT_CENTER,
                    "All folders",
                    medium(13.0),
                    MUTED.lerp_to_gamma(TEXT, back_hover),
                    88.0,
                );
                describe(&back, "All folders");
                if back.clicked() {
                    out.push(Action::LibraryFolder(None));
                }

                ui.add_space(8.0);
                let (fhead, _) = ui.allocate_exact_size(vec2(ui.available_width(), 56.0), Sense::hover());
                let tint = folder_color(folder.color);
                let badge = Rect::from_min_size(pos2(fhead.left(), fhead.center().y - 24.0), Vec2::splat(48.0));
                ui.painter().rect_filled(badge, 10.0, tint.gamma_multiply(0.16));
                ui.painter()
                    .text(badge.center(), Align2::CENTER_CENTER, icon::FOLDER_OPEN, solid(24.0), tint);
                label(
                    ui,
                    pos2(badge.right() + 16.0, fhead.center().y - 9.0),
                    Align2::LEFT_CENTER,
                    &folder.name,
                    bold(22.0),
                    TEXT,
                    (fhead.width() - 320.0).max(120.0),
                );
                label(
                    ui,
                    pos2(badge.right() + 16.0, fhead.center().y + 12.0),
                    Align2::LEFT_CENTER,
                    &format!("{} items in this folder", folder.items.len()),
                    sans(13.0),
                    MUTED,
                    240.0,
                );

                let del_slot = Rect::from_center_size(pos2(fhead.right() - 18.0, fhead.center().y), Vec2::splat(34.0));
                if icon_button(
                    ui,
                    del_slot,
                    Id::new("folder-del"),
                    icon::TRASH,
                    glyph(16.0),
                    MUTED,
                    "Delete folder",
                )
                .clicked()
                {
                    out.push(Action::DeleteFolder(folder.id.clone()));
                }
                let edit_slot = Rect::from_center_size(pos2(del_slot.left() - 22.0, fhead.center().y), Vec2::splat(34.0));
                if icon_button(
                    ui,
                    edit_slot,
                    Id::new("folder-edit"),
                    icon::PENCIL_SIMPLE,
                    glyph(16.0),
                    MUTED,
                    "Rename / color",
                )
                .clicked()
                {
                    out.push(Action::OpenFolderEditor(Some(folder.id.clone())));
                }
                let add_rect = Rect::from_min_size(pos2(edit_slot.left() - 122.0, fhead.center().y - 17.0), vec2(110.0, 34.0));
                let add_btn = ui.interact(add_rect, Id::new("folder-add-item"), Sense::click());
                let add_hover = hover_of(ui, &add_btn);
                ui.painter()
                    .rect_filled(add_rect, 17.0, ACCENT.gamma_multiply(0.16 + 0.08 * add_hover));
                ui.painter().text(
                    pos2(add_rect.left() + 18.0, add_rect.center().y),
                    Align2::CENTER_CENTER,
                    icon::PLUS,
                    glyph(14.0),
                    ACCENT,
                );
                label(
                    ui,
                    pos2(add_rect.left() + 30.0, add_rect.center().y),
                    Align2::LEFT_CENTER,
                    "Add item",
                    medium(13.0),
                    ACCENT,
                    72.0,
                );
                describe(&add_btn, "Add item to folder");
                egui::Popup::menu(&add_btn).gap(4.0).align(egui::RectAlign::BOTTOM_END).show(|ui| {
                    ui.set_width(MENU_WIDTH);
                    let available: Vec<&Item> = catalog
                        .iter()
                        .filter(|item| !folder.items.iter().any(|id| id == &item.browse_id))
                        .collect();
                    if available.is_empty() {
                        Frame::new().inner_margin(Margin::same(10)).show(ui, |ui| {
                            paragraph(ui, "Every library item is already in this folder.", sans(12.5), FAINT, 2);
                        });
                        return;
                    }
                    egui::ScrollArea::vertical().max_height(300.0).show(ui, |ui| {
                        for candidate in available {
                            let symbol = match ItemKind::of(candidate) {
                                ItemKind::Playlist => icon::PLAYLIST,
                                ItemKind::Album => icon::VINYL_RECORD,
                                ItemKind::Artist => icon::MICROPHONE_STAGE,
                            };
                            if menu_row(ui, symbol, glyph(15.0), MUTED, &candidate.title).clicked() {
                                out.push(Action::AddToFolder(folder.id.clone(), candidate.clone()));
                                ui.close();
                            }
                        }
                    });
                });

                ui.add_space(18.0);
                let mut folder_items: Vec<&Item> = folder
                    .items
                    .iter()
                    .filter_map(|id| app.saved.sidebar.resolve(id, &catalog))
                    .filter(|item| app.saved.sidebar.matches_item(item, &filter, None, active_tag.as_deref()))
                    .collect();
                app.saved.sidebar.sort_items(&mut folder_items);
                if folder_items.is_empty() {
                    message(
                        ui,
                        icon::FOLDER_SIMPLE,
                        "This folder is empty",
                        "Drag items onto it in the sidebar or click Add item above.",
                    );
                } else {
                    library_items_view(ui, app, &folder_items, &folder.id, out);
                }
                return;
            }

            if app.saved.sidebar.folders.is_empty() {
                message(
                    ui,
                    icon::FOLDER_SIMPLE_PLUS,
                    "No folders yet",
                    "Group playlists, albums, and artists into folders to keep your sidebar organized.",
                );
            } else {
                let folders = app.saved.sidebar.folders.clone();
                let (cols, tile_w) = columns(ui.available_width(), 240.0, 16.0);
                grid(
                    ui,
                    folders.len() + 1,
                    cols,
                    vec2(tile_w, 76.0),
                    vec2(16.0, 14.0),
                    |ui, index, cell| {
                        if let Some(folder) = folders.get(index) {
                            let sub = if folder.items.len() == 1 {
                                "1 item".to_owned()
                            } else {
                                format!("{} items", folder.items.len())
                            };
                            let resp = quick_tile(
                                ui,
                                cell,
                                Id::new(("lib-folder-card", &folder.id)),
                                icon::FOLDER_SIMPLE,
                                folder_color(folder.color),
                                &folder.name,
                                &sub,
                            );
                            if resp.clicked() {
                                out.push(Action::LibraryFolder(Some(folder.id.clone())));
                            }
                            resp.context_menu(|ui| folder_menu(ui, folder, None, out));
                        } else if quick_tile(
                            ui,
                            cell,
                            Id::new("lib-folder-create-tile"),
                            icon::FOLDER_SIMPLE_PLUS,
                            ACCENT,
                            "New folder",
                            "Create a sidebar group",
                        )
                        .clicked()
                        {
                            out.push(Action::OpenFolderEditor(None));
                        }
                    },
                );
            }
        }
    }
}

fn folder_dialog(app: &mut App, ctx: &egui::Context, out: &mut Vec<Action>) {
    let modal_fill = glass_modal_fill(app, ctx);
    let Some(editor) = &mut app.folder_editor else { return };
    let frame = Frame::new()
        .fill(modal_fill)
        .stroke(Stroke::new(1.0, GLASS_RIM))
        .corner_radius(18)
        .inner_margin(Margin::same(28));
    let title = if editor.id.is_some() { "Edit folder" } else { "New folder" };
    let modal = egui::Modal::new(Id::new("folder-dialog"))
        .frame(frame)
        .backdrop_color(glass(16, 16, 20, 112))
        .show(ctx, |ui| {
            ui.set_width(360.0);
            let width = ui.available_width();
            let (head, _) = ui.allocate_exact_size(vec2(width, 36.0), Sense::hover());
            ui.painter().text(head.left_center(), Align2::LEFT_CENTER, title, bold(20.0), TEXT);
            let close_slot = Rect::from_center_size(pos2(head.right() - 14.0, head.center().y), Vec2::splat(30.0));
            let closed = icon_button(ui, close_slot, Id::new("folder-close"), icon::X, glyph(15.0), MUTED, "Close").clicked();
            ui.add_space(16.0);

            let (field_rect, _) = ui.allocate_exact_size(vec2(width, 40.0), Sense::hover());
            let bg = ui.painter().add(Shape::Noop);
            let input_rect = field_rect.shrink2(vec2(14.0, 0.0));
            let response = ui
                .scope_builder(
                    UiBuilder::new()
                        .max_rect(input_rect)
                        .layout(egui::Layout::left_to_right(Align::Center)),
                    |ui| {
                        ui.add(
                            egui::TextEdit::singleline(&mut editor.name)
                                .id(Id::new("folder-name-input"))
                                .frame(false)
                                .margin(Margin::ZERO)
                                .desired_width(input_rect.width())
                                .font(sans(14.0))
                                .text_color(TEXT)
                                .hint_text(RichText::new("Folder name (e.g. Chill, Workout)").color(FAINT)),
                        )
                    },
                )
                .inner;
            if std::mem::take(&mut editor.focus) {
                response.request_focus();
            }
            let focus = ui
                .ctx()
                .animate_bool_with_time(Id::new("folder-input-focus"), response.has_focus(), 0.12);
            ui.painter().set(
                bg,
                RectShape::new(
                    field_rect,
                    10.0,
                    veil(0.06),
                    Stroke::new(1.0, veil(0.08 + 0.35 * focus)),
                    StrokeKind::Inside,
                ),
            );
            let submitted = response.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter));

            ui.add_space(16.0);
            eyebrow(ui, "Color", 0.0);
            if let Some(color) = color_swatches(ui, width, editor.color, Id::new("folder-dialog-color")) {
                editor.color = color;
            }
            ui.add_space(20.0);
            let (actions, _) = ui.allocate_exact_size(vec2(width, 42.0), Sense::hover());
            let save = pill(ui, actions.min, Id::new("folder-save"), icon::CHECK, "Save", true);
            let cancel = pill(
                ui,
                pos2(save.rect.right() + 10.0, actions.top()),
                Id::new("folder-cancel"),
                icon::X,
                "Cancel",
                false,
            );
            (closed || cancel.clicked(), save.clicked() || submitted)
        });
    let (closed, saved) = modal.inner;
    if saved {
        out.push(Action::SaveFolder {
            id: editor.id.clone(),
            name: editor.name.clone(),
            color: editor.color,
        });
    } else if closed || modal.should_close() {
        out.push(Action::CloseFolderEditor);
    }
}

fn tag_dialog(app: &mut App, ctx: &egui::Context, out: &mut Vec<Action>) {
    let modal_fill = glass_modal_fill(app, ctx);
    let Some(editor) = &mut app.tag_editor else { return };
    let browse_id = editor.item.browse_id.clone();
    let title = editor.item.title.clone();
    let current_tags = app.saved.sidebar.tags_of(&browse_id).to_vec();
    let suggestions: Vec<String> = app
        .saved
        .sidebar
        .all_tags()
        .into_iter()
        .filter(|tag| !current_tags.iter().any(|existing| existing.eq_ignore_ascii_case(tag)))
        .collect();

    let frame = Frame::new()
        .fill(modal_fill)
        .stroke(Stroke::new(1.0, GLASS_RIM))
        .corner_radius(18)
        .inner_margin(Margin::same(28));
    let modal = egui::Modal::new(Id::new("tag-dialog"))
        .frame(frame)
        .backdrop_color(glass(16, 16, 20, 112))
        .show(ctx, |ui| {
            ui.set_width(380.0);
            let width = ui.available_width();
            let (head, _) = ui.allocate_exact_size(vec2(width, 36.0), Sense::hover());
            ui.painter().text(head.left_center(), Align2::LEFT_CENTER, "Tags", bold(20.0), TEXT);
            let close_slot = Rect::from_center_size(pos2(head.right() - 14.0, head.center().y), Vec2::splat(30.0));
            let closed = icon_button(ui, close_slot, Id::new("tag-close"), icon::X, glyph(15.0), MUTED, "Close").clicked();
            paragraph(ui, &title, sans(13.5), MUTED, 1);
            ui.add_space(14.0);

            let (row, _) = ui.allocate_exact_size(vec2(width, 38.0), Sense::hover());
            let field = Rect::from_min_max(row.min, pos2(row.right() - 78.0, row.bottom()));
            let bg = ui.painter().add(Shape::Noop);
            let input_rect = field.shrink2(vec2(12.0, 0.0));
            let response = ui
                .scope_builder(
                    UiBuilder::new()
                        .max_rect(input_rect)
                        .layout(egui::Layout::left_to_right(Align::Center)),
                    |ui| {
                        ui.add(
                            egui::TextEdit::singleline(&mut editor.draft)
                                .id(Id::new("tag-input"))
                                .frame(false)
                                .margin(Margin::ZERO)
                                .desired_width(input_rect.width())
                                .font(sans(13.5))
                                .text_color(TEXT)
                                .hint_text(RichText::new("Add a tag (e.g. focus, chill)").color(FAINT)),
                        )
                    },
                )
                .inner;
            if std::mem::take(&mut editor.focus) {
                response.request_focus();
            }
            let focus = ui
                .ctx()
                .animate_bool_with_time(Id::new("tag-input-focus"), response.has_focus(), 0.12);
            ui.painter().set(
                bg,
                RectShape::new(
                    field,
                    10.0,
                    veil(0.06),
                    Stroke::new(1.0, veil(0.08 + 0.35 * focus)),
                    StrokeKind::Inside,
                ),
            );
            let add_rect = Rect::from_min_max(pos2(field.right() + 8.0, row.top()), row.max);
            let add_btn = ui.interact(add_rect, Id::new("tag-add-btn"), Sense::click());
            let add_hover = hover_of(ui, &add_btn);
            ui.painter()
                .rect_filled(add_rect, 10.0, ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * add_hover));
            label(
                ui,
                add_rect.center(),
                Align2::CENTER_CENTER,
                "Add",
                bold(13.0),
                ON_ACCENT,
                add_rect.width(),
            );
            describe(&add_btn, "Add tag");
            let enter = response.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter));
            let has_draft = !editor.draft.trim().is_empty();
            if enter && !has_draft {
                response.request_focus();
            }
            if (add_btn.clicked() || enter) && has_draft {
                out.push(Action::AddTag(browse_id.clone(), editor.draft.clone()));
            }

            if !current_tags.is_empty() {
                ui.add_space(16.0);
                eyebrow(ui, "Applied tags", 0.0);
                ui.horizontal_wrapped(|ui| {
                    ui.spacing_mut().item_spacing = vec2(6.0, 6.0);
                    for tag in &current_tags {
                        let text = format!("#{tag}  ×");
                        let galley = fit(ui, &text, medium(12.5), ACCENT, 160.0, 1);
                        let (rect, resp) = ui.allocate_exact_size(vec2(galley.size().x + 20.0, 28.0), Sense::click());
                        let hover = hover_of(ui, &resp);
                        ui.painter().rect_filled(rect, 14.0, ACCENT.gamma_multiply(0.16 + 0.08 * hover));
                        centered_galley(ui, rect, galley, ACCENT);
                        describe(&resp, &format!("Remove tag {tag}"));
                        if resp.clicked() {
                            out.push(Action::RemoveTag(browse_id.clone(), tag.clone()));
                        }
                    }
                });
            }

            if !suggestions.is_empty() {
                ui.add_space(14.0);
                eyebrow(ui, "Quick add", 0.0);
                ui.horizontal_wrapped(|ui| {
                    ui.spacing_mut().item_spacing = vec2(6.0, 6.0);
                    for tag in suggestions.iter().take(12) {
                        let text = format!("+ #{tag}");
                        let galley = fit(ui, &text, sans(12.0), MUTED, 150.0, 1);
                        let (rect, resp) = ui.allocate_exact_size(vec2(galley.size().x + 18.0, 26.0), Sense::click());
                        let hover = hover_of(ui, &resp);
                        ui.painter().rect_filled(rect, 13.0, veil(0.06 + 0.05 * hover));
                        centered_galley(ui, rect, galley, MUTED.lerp_to_gamma(TEXT, hover));
                        describe(&resp, &format!("Add tag {tag}"));
                        if resp.clicked() {
                            out.push(Action::AddTag(browse_id.clone(), tag.clone()));
                        }
                    }
                });
            }
            closed
        });
    if modal.inner || modal.should_close() {
        out.push(Action::CloseTagEditor);
    }
}

fn backdrop_section(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let is_custom = matches!(app.saved.backdrop, Backdrop::Image(_));
    let active_card_h = if is_custom { 100.0 } else { 0.0 };
    let action_h = if is_custom { 0.0 } else { 46.0 };
    let control_rows = if is_custom { 4.0 } else { 3.0 };
    let height = if is_custom {
        2.0 * CARD_PAD + active_card_h + 18.0 + control_rows * SETTING_ROW
    } else {
        2.0 * CARD_PAD + action_h + 14.0 + control_rows * SETTING_ROW
    };
    let card = section(ui, "Background", height, |ui| {
        let w = ui.available_width();
        if is_custom {
            let (banner, _) = ui.allocate_exact_size(vec2(w, active_card_h), Sense::hover());
            ui.painter().rect(
                banner,
                14.0,
                glass(255, 255, 255, 16),
                Stroke::new(1.0, veil(0.18)),
                StrokeKind::Inside,
            );
            let thumb = Rect::from_min_size(pos2(banner.left() + 10.0, banner.top() + 10.0), vec2(142.0, 80.0));
            let mut is_gif = false;
            if let Some((tex, gif)) = active_backdrop_texture(app) {
                is_gif = gif;
                let uv = cover_uv(tex.size_vec2(), thumb.size());
                egui::Image::from_texture((tex.id(), thumb.size()))
                    .uv(uv)
                    .corner_radius(10.0)
                    .paint_at(ui, thumb);
            } else {
                skeleton_tile(ui, thumb, 10.0, 0);
            }
            ui.painter()
                .rect_stroke(thumb, 10.0, Stroke::new(1.0, veil(0.22)), StrokeKind::Inside);
            if is_gif {
                let tag = Rect::from_min_size(pos2(thumb.left() + 6.0, thumb.bottom() - 22.0), vec2(34.0, 16.0));
                ui.painter().rect_filled(tag, 8.0, shade(0.72));
                ui.painter().text(tag.center(), Align2::CENTER_CENTER, "GIF", bold(9.5), TEXT);
            }
            let info_x = thumb.right() + 16.0;
            let info_w = (banner.right() - info_x - 14.0).max(80.0);
            ui.painter().text(
                pos2(info_x + 7.0, banner.top() + 21.0),
                Align2::CENTER_CENTER,
                icon::CHECK_CIRCLE,
                solid(13.0),
                ACCENT,
            );
            label(
                ui,
                pos2(info_x + 19.0, banner.top() + 21.0),
                Align2::LEFT_CENTER,
                "Active wallpaper",
                medium(11.5),
                ACCENT,
                info_w - 20.0,
            );
            let meta_line = if is_gif {
                format!("{} · Animated GIF", active_wallpaper_title(app))
            } else {
                active_wallpaper_title(app)
            };
            label(
                ui,
                pos2(info_x, banner.top() + 41.0),
                Align2::LEFT_CENTER,
                &meta_line,
                bold(14.0),
                TEXT,
                info_w,
            );
            let btn_y = banner.bottom() - 40.0;
            let search_rect = Rect::from_min_size(pos2(info_x, btn_y), vec2(150.0_f32.min(info_w), 30.0));
            let s_resp = ui.interact(search_rect, Id::new("set-wp-search"), Sense::click());
            let s_hover = hover_of(ui, &s_resp);
            ui.painter()
                .rect_filled(search_rect, 15.0, ACCENT.gamma_multiply(0.88 + 0.12 * s_hover));
            ui.painter().text(
                pos2(search_rect.left() + 16.0, search_rect.center().y),
                Align2::CENTER_CENTER,
                icon::MAGNIFYING_GLASS,
                glyph(13.0),
                ON_ACCENT,
            );
            label(
                ui,
                pos2(search_rect.left() + 29.0, search_rect.center().y),
                Align2::LEFT_CENTER,
                "Search online",
                bold(12.0),
                ON_ACCENT,
                search_rect.width() - 36.0,
            );
            if s_resp.clicked() {
                out.push(Action::OpenWallpaperSearch);
            }
            let pick_rect = Rect::from_min_size(pos2(search_rect.right() + 8.0, btn_y), vec2(124.0, 30.0));
            if pick_rect.right() <= banner.right() - 10.0 {
                let p_resp = ui.interact(pick_rect, Id::new("set-wp-pick"), Sense::click());
                let p_hover = hover_of(ui, &p_resp);
                ui.painter().rect(
                    pick_rect,
                    15.0,
                    glass(255, 255, 255, (20.0 + 18.0 * p_hover) as u8),
                    Stroke::new(1.0, veil(0.20 + 0.10 * p_hover)),
                    StrokeKind::Inside,
                );
                ui.painter()
                    .text(pick_rect.center(), Align2::CENTER_CENTER, "Change image", medium(12.0), TEXT);
                if p_resp.clicked() {
                    out.push(Action::PickBackdropImage);
                }
            }
            let reset_rect = Rect::from_min_size(pos2(pick_rect.right() + 8.0, btn_y), vec2(74.0, 30.0));
            if reset_rect.right() <= banner.right() - 10.0 {
                let r_resp = ui.interact(reset_rect, Id::new("set-wp-reset"), Sense::click());
                let r_hover = hover_of(ui, &r_resp);
                ui.painter().rect(
                    reset_rect,
                    15.0,
                    glass(255, 255, 255, (14.0 + 16.0 * r_hover) as u8),
                    Stroke::new(1.0, veil(0.16)),
                    StrokeKind::Inside,
                );
                ui.painter().text(
                    reset_rect.center(),
                    Align2::CENTER_CENTER,
                    "Reset",
                    medium(12.0),
                    MUTED.lerp_to_gamma(TEXT, r_hover),
                );
                if r_resp.clicked() {
                    out.push(Action::SetBackdrop(Backdrop::Artwork));
                }
            }
        } else {
            let (actions_rect, _) = ui.allocate_exact_size(vec2(w, action_h), Sense::hover());
            let mid_y = actions_rect.center().y;
            let search_w = 216.0_f32.min(w * 0.45);
            let search_rect = Rect::from_min_size(pos2(actions_rect.left(), mid_y - 18.0), vec2(search_w, 36.0));
            let s_resp = ui.interact(search_rect, Id::new("set-wp-search"), Sense::click());
            let s_hover = hover_of(ui, &s_resp);
            ui.painter().rect(
                search_rect,
                18.0,
                ACCENT.gamma_multiply(0.88 + 0.12 * s_hover),
                Stroke::new(1.0, veil(0.20)),
                StrokeKind::Inside,
            );
            ui.painter().text(
                pos2(search_rect.left() + 20.0, mid_y),
                Align2::CENTER_CENTER,
                icon::MAGNIFYING_GLASS,
                glyph(14.0),
                ON_ACCENT,
            );
            label(
                ui,
                pos2(search_rect.left() + 34.0, mid_y),
                Align2::LEFT_CENTER,
                "Search online wallpapers",
                bold(12.5),
                ON_ACCENT,
                search_rect.width() - 42.0,
            );
            if s_resp.clicked() {
                out.push(Action::OpenWallpaperSearch);
            }

            let pick_w: f32 = 218.0;
            let pick_rect = Rect::from_min_size(
                pos2(search_rect.right() + 10.0, mid_y - 18.0),
                vec2(pick_w.min(w - search_w - 10.0), 36.0),
            );
            let p_resp = ui.interact(pick_rect, Id::new("set-wp-pick"), Sense::click());
            let p_hover = hover_of(ui, &p_resp);
            ui.painter().rect(
                pick_rect,
                18.0,
                glass(255, 255, 255, (20.0 + 18.0 * p_hover) as u8),
                Stroke::new(1.0, veil(0.20 + 0.10 * p_hover)),
                StrokeKind::Inside,
            );
            ui.painter().text(
                pos2(pick_rect.left() + 18.0, mid_y),
                Align2::CENTER_CENTER,
                icon::FOLDER_OPEN,
                glyph(15.0),
                TEXT,
            );
            label(
                ui,
                pos2(pick_rect.left() + 34.0, mid_y),
                Align2::LEFT_CENTER,
                "Choose local image / GIF",
                medium(12.5),
                TEXT,
                pick_rect.width() - 42.0,
            );
            if p_resp.clicked() {
                out.push(Action::PickBackdropImage);
            }
        }

        ui.add_space(6.0);
        let (div2, _) = ui.allocate_exact_size(vec2(w, 8.0), Sense::hover());
        ui.painter().hline(div2.x_range(), div2.center().y, Stroke::new(1.0, veil(0.09)));

        let size = vec2(w, SETTING_ROW);
        if is_custom && switch_row(ui, size, icon::DROP, "Soft blur on custom image", app.saved.backdrop_blur) {
            out.push(Action::BackdropBlur(!app.saved.backdrop_blur));
        }
        if switch_row(
            ui,
            size,
            icon::PLAY_CIRCLE,
            "Animate background (GIF & live motion)",
            app.saved.backdrop_animate,
        ) {
            out.push(Action::BackdropAnimate(!app.saved.backdrop_animate));
        }
        let (reg_rect, _) = ui.allocate_exact_size(size, Sense::hover());
        let reg_mid = reg_rect.center().y;
        ui.painter().text(
            pos2(reg_rect.left() + 22.0, reg_mid),
            Align2::CENTER_CENTER,
            icon::GLOBE,
            glyph(17.0),
            MUTED,
        );
        label(
            ui,
            pos2(reg_rect.left() + 46.0, reg_mid),
            Align2::LEFT_CENTER,
            "Home hits region",
            medium(14.0),
            TEXT,
            180.0,
        );
        let regions = [("Pop & R&B", "US"), ("ID", "ID"), ("JP", "JP"), ("KR", "KR")];
        let mut rx = reg_rect.right() - 12.0;
        for (lbl, code) in regions.into_iter().rev() {
            let rw = if code == "US" { 86.0 } else { 42.0 };
            rx -= rw;
            let pill = Rect::from_min_size(pos2(rx, reg_mid - 14.0), vec2(rw, 28.0));
            let active = app.saved.home_region == code;
            let resp = ui.interact(pill, Id::new(("region", code)), Sense::click());
            let hover = hover_of(ui, &resp);
            ui.painter().rect(
                pill,
                14.0,
                if active {
                    ACCENT
                } else {
                    glass(255, 255, 255, (18.0 + 16.0 * hover) as u8)
                },
                Stroke::new(1.0, if active { ACCENT } else { veil(0.16 + 0.10 * hover) }),
                StrokeKind::Inside,
            );
            ui.painter().text(
                pill.center(),
                Align2::CENTER_CENTER,
                lbl,
                if active { bold(11.5) } else { medium(11.5) },
                if active { ON_ACCENT } else { TEXT },
            );
            if resp.clicked() && !active {
                out.push(Action::HomeRegion(code.to_owned()));
            }
            rx -= 5.0;
        }
        let normalized = (usable_backdrop_dim(app.saved.backdrop_dim) - BACKDROP_DIM_MIN) / (BACKDROP_DIM_MAX - BACKDROP_DIM_MIN);
        if let Some(next) = slider_row(ui, size, icon::MOON, "Glass darkness", normalized, 0.0, true) {
            out.push(Action::BackdropDim(BACKDROP_DIM_MIN + next * (BACKDROP_DIM_MAX - BACKDROP_DIM_MIN)));
        }
    });
    let text = format!(
        "Current: {}. Quick switch anytime via Theme in the top bar.",
        backdrop_label(&app.saved.backdrop)
    );
    let at = pos2(card.left() + 4.0, card.bottom() + SECTION_GAP / 2.0);
    label(ui, at, Align2::LEFT_CENTER, &text, sans(12.0), FAINT, card.width());
}

fn settings(ui: &mut Ui, app: &mut App, out: &mut Vec<Action>) {
    let full = ui.available_width();
    let width = full.min(SETTINGS_WIDTH);
    let pad_x = ((full - width) * 0.5).max(0.0);
    let accent = accent_color(app, ui.ctx());
    ui.add_space(6.0);
    let (title, _) = ui.allocate_exact_size(vec2(full, 88.0), Sense::hover());
    label(
        ui,
        pos2(title.left() + pad_x, title.top() + 8.0),
        Align2::LEFT_TOP,
        "Settings",
        display(46.0),
        TEXT,
        width,
    );
    label(
        ui,
        pos2(title.left() + pad_x + 2.0, title.bottom() - 8.0),
        Align2::LEFT_BOTTOM,
        "Search or pick a category to customize appearance, audio, and backups.",
        sans(13.5),
        MUTED,
        width,
    );

    ui.horizontal(|ui| {
        if pad_x > 0.0 {
            ui.add_space(pad_x);
        }
        ui.vertical(|ui| {
            ui.set_width(width);
            let bg = ui.painter().add(Shape::Noop);
            let search_resp = ui.scope(|ui| {
                ui.add(
                    egui::TextEdit::singleline(&mut app.settings_query)
                        .id(Id::new("settings-search"))
                        .frame(false)
                        .margin(Margin::symmetric(14, 10))
                        .desired_width(width - 28.0)
                        .font(sans(13.5))
                        .text_color(TEXT)
                        .hint_text(RichText::new("Search settings (eq, speed, backup, wallpaper...)").color(FAINT)),
                )
            });
            ui.painter().set(
                bg,
                RectShape::new(
                    search_resp.response.rect,
                    14.0,
                    glass(255, 255, 255, 18),
                    Stroke::new(1.0_f32, veil(0.16)),
                    StrokeKind::Inside,
                ),
            );
            ui.add_space(10.0);
            ui.horizontal(|ui| {
                for cat in SettingsCategory::ALL {
                    let active = app.settings_category == cat;
                    let g = ui.painter().layout_no_wrap(cat.label().to_owned(), medium(12.0), TEXT);
                    let w = g.size().x + 24.0;
                    let (r, resp) = ui.allocate_exact_size(vec2(w, 30.0), Sense::click());
                    let hov = hover_of(ui, &resp);
                    ui.painter().rect(
                        r,
                        15.0,
                        if active { accent } else { veil(0.06 + 0.06 * hov) },
                        Stroke::new(1.0_f32, if active { accent } else { veil(0.12) }),
                        StrokeKind::Inside,
                    );
                    centered_galley(ui, r, g, if active { ON_ACCENT } else { TEXT });
                    if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        out.push(Action::SetSettingsCategory(cat));
                    }
                    ui.add_space(6.0);
                }
            });
            ui.add_space(12.0);
            accent_swatch_row(ui, width, app.saved.accent_theme, out);
        });
    });

    ui.add_space(8.0);
    let cur_cat = app.settings_category;
    let q = app.settings_query.trim().to_ascii_lowercase();
    let show = |cat: SettingsCategory, keywords: &str| {
        let cat_ok = cur_cat == SettingsCategory::All || cur_cat == cat;
        let q_ok = q.is_empty() || keywords.contains(&q);
        cat_ok && q_ok
    };
    if show(SettingsCategory::Appearance, "theme wallpaper backdrop blur dim gif accent color glass appearance") {
        backdrop_section(ui, app, out);
    }
    if show(SettingsCategory::Sound, "sound audio eq bass spatial reverb speed pitch lofi 8d crossfade slowed nightcore ai") {
        audio_section(ui, app, out);
    }
    if show(SettingsCategory::Playback, "discord presence status activity playback") {
        discord_section(ui, app, out);
    }
    if show(SettingsCategory::Desktop, "hotkey shortcut keyboard keybind") {
        hotkey_section(ui, app, out);
    }
    if show(SettingsCategory::Desktop, "window tray close scale zoom size desktop") {
        window_section(ui, app, out);
    }
    if show(SettingsCategory::Desktop, "overlay mini player floating opacity") {
        overlay_section(ui, app, out);
    }
    if show(SettingsCategory::Backup, "backup export import restore json m3u playlist library") {
        backup_section(ui, app, out);
    }
    if show(SettingsCategory::Playback, "update beta release version") {
        updates_section(ui, app, out);
    }
}

fn accent_swatch_row(ui: &mut Ui, width: f32, active: AccentTheme, out: &mut Vec<Action>) {
    let (row, _) = ui.allocate_exact_size(vec2(width, 40.0), Sense::hover());
    label(ui, pos2(row.left() + 4.0, row.center().y), Align2::LEFT_CENTER, "Accent color", medium(12.5), MUTED, 110.0);
    let mut x = row.left() + 108.0;
    for theme in AccentTheme::ALL {
        let swatch = Rect::from_center_size(pos2(x + 14.0, row.center().y), Vec2::splat(24.0));
        let resp = ui.interact(swatch, Id::new(("accent-swatch", theme.label())), Sense::click());
        let is_on = active == theme;
        ui.painter().circle_filled(swatch.center(), if is_on { 10.5 } else { 8.5 }, rgb(theme.hex()));
        if is_on {
            ui.painter().circle_stroke(swatch.center(), 13.0, Stroke::new(1.5_f32, TEXT));
        }
        if resp.on_hover_text(theme.label()).on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            out.push(Action::SetAccentTheme(theme));
        }
        x += 34.0;
    }
}

fn backup_section(ui: &mut Ui, app: &mut App, out: &mut Vec<Action>) {
    let full = ui.available_width();
    let width = full.min(SETTINGS_WIDTH);
    let pad_x = ((full - width) * 0.5).max(0.0);
    let card_fill = glass_card_fill(app, ui.ctx());
    ui.horizontal(|ui| {
        if pad_x > 0.0 {
            ui.add_space(pad_x);
        }
        ui.vertical(|ui| {
            ui.set_width(width);
            let inner_w = width - 48.0;
            let frame = Frame::new()
                .fill(card_fill)
                .stroke(Stroke::new(1.0_f32, veil(0.18)))
                .corner_radius(CornerRadius::same(18))
                .inner_margin(Margin::same(24))
                .show(ui, |ui| {
                    ui.set_width(inner_w);
                    ui.painter().text(ui.cursor().min, Align2::LEFT_TOP, "Backup & Playlist Import", bold(17.0), TEXT);
                    ui.add_space(28.0);
                    let bg1 = ui.painter().add(Shape::Noop);
                    let bp = ui.add(
                        egui::TextEdit::singleline(&mut app.backup_path)
                            .id(Id::new("backup-path"))
                            .frame(false)
                            .margin(Margin::symmetric(12, 8))
                            .desired_width(inner_w - 24.0)
                            .font(sans(12.5))
                            .text_color(TEXT),
                    );
                    ui.painter().set(bg1, RectShape::new(bp.rect, 10.0, veil(0.06), Stroke::new(1.0_f32, veil(0.12)), StrokeKind::Inside));
                    ui.add_space(8.0);
                    let (brow, _) = ui.allocate_exact_size(vec2(inner_w, 38.0), Sense::hover());
                    if pill(ui, brow.min, Id::new("btn-export-bk"), icon::FLOPPY_DISK, "Export backup", true).clicked() {
                        out.push(Action::ExportBackup);
                    }
                    if pill(ui, pos2(brow.min.x + 170.0, brow.min.y), Id::new("btn-import-bk"), icon::UPLOAD_SIMPLE, "Restore backup", false).clicked() {
                        out.push(Action::ImportBackup);
                    }
                    ui.add_space(6.0);
                    paragraph(ui, &app.backup_status, sans(12.0), FAINT, 2);

                    ui.add_space(14.0);
                    let (div, _) = ui.allocate_exact_size(vec2(inner_w, 1.0), Sense::hover());
                    ui.painter().rect_filled(div, 0.0, veil(0.10));
                    ui.add_space(14.0);

                    let bg2 = ui.painter().add(Shape::Noop);
                    let ip = ui.add(
                        egui::TextEdit::singleline(&mut app.import_path)
                            .id(Id::new("import-m3u-path"))
                            .frame(false)
                            .margin(Margin::symmetric(12, 8))
                            .desired_width(inner_w - 24.0)
                            .font(sans(12.5))
                            .text_color(TEXT)
                            .hint_text(RichText::new("C:\\path\\to\\playlist.m3u8").color(FAINT)),
                    );
                    ui.painter().set(bg2, RectShape::new(ip.rect, 10.0, veil(0.06), Stroke::new(1.0_f32, veil(0.12)), StrokeKind::Inside));
                    ui.add_space(8.0);
                    let (irow, _) = ui.allocate_exact_size(vec2(inner_w, 38.0), Sense::hover());
                    if pill(ui, irow.min, Id::new("btn-import-m3u"), icon::DOWNLOAD_SIMPLE, "Import .m3u playlist", false).clicked() {
                        out.push(Action::ImportM3u);
                    }
                    ui.add_space(6.0);
                    paragraph(ui, &app.import_status, sans(12.0), FAINT, 2);
                });
            top_edge_highlight(ui.painter(), frame.response.rect, 18.0);
        });
    });
    ui.add_space(18.0);
}

fn nav_item(ui: &mut Ui, symbol: &str, text: &str, active: bool, trailing: &str) -> Response {
    let (slot, response) = ui.allocate_exact_size(vec2(ui.available_width(), 42.0), Sense::click());
    let rect = nav_plate(slot);
    let hover = hover_of(ui, &response);
    if !active {
        ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.045 * hover));
    }
    let tone = if active { TEXT } else { MUTED.lerp_to_gamma(TEXT, hover) };
    let font = if active { solid(19.0) } else { glyph(19.0) };
    ui.painter()
        .text(pos2(rect.left() + 24.0, rect.center().y), Align2::CENTER_CENTER, symbol, font, tone);
    label(
        ui,
        pos2(rect.left() + 48.0, rect.center().y),
        Align2::LEFT_CENTER,
        text,
        if active { bold(14.0) } else { medium(14.0) },
        tone,
        rect.width() - 96.0,
    );
    label(
        ui,
        pos2(rect.right() - 11.0, rect.center().y),
        Align2::RIGHT_CENTER,
        trailing,
        sans(12.0),
        FAINT.lerp_to_gamma(MUTED, hover),
        40.0,
    );
    focus_ring(ui, &response, rect, ROW_RADIUS);
    describe(&response, text);
    response
}

fn nav_plate(slot: Rect) -> Rect {
    slot.shrink2(vec2(12.0, 2.0))
}

fn mark(ui: &Ui, center: Pos2, radius: f32) {
    let id = Id::new("dropfast-mark-tex-v2");
    let tex = ui.ctx().data(|data| data.get_temp::<egui::TextureHandle>(id)).unwrap_or_else(|| {
        let decoded = image::load_from_memory(APP_MARK_PNG).expect("embedded Dropfast mark must decode");
        let rgba = decoded.to_rgba8();
        let image = egui::ColorImage::from_rgba_unmultiplied([rgba.width() as usize, rgba.height() as usize], rgba.as_raw());
        let handle = ui.ctx().load_texture("dropfast-mark-v2", image, egui::TextureOptions::LINEAR);
        ui.ctx().data_mut(|data| data.insert_temp(id, handle.clone()));
        handle
    });
    let rect = Rect::from_center_size(center, Vec2::splat(radius * 2.2));
    egui::Image::from_texture((tex.id(), rect.size())).paint_at(ui, rect);
}

fn folder_color(index: u8) -> Color32 {
    FOLDER_PALETTE[(index as usize) % FOLDER_PALETTE.len()]
}

fn sidebar_drop_target(
    slots: &[SidebarSlot],
    rects: &[Rect],
    from: usize,
    pointer_y: f32,
) -> (DropTarget, Option<(f32, bool)>, Option<usize>) {
    let dragging_folder = slots[from].is_folder();
    if !dragging_folder {
        for (index, slot) in slots.iter().enumerate() {
            if let SidebarSlot::Folder { folder_id, .. } = slot {
                let rect = rects[index];
                let pad = rect.height() * 0.22;
                if pointer_y >= rect.top() + pad && pointer_y <= rect.bottom() - pad {
                    return (DropTarget::IntoFolder(folder_id.clone()), None, Some(index));
                }
            }
        }
    }
    let gap = rects.iter().position(|rect| pointer_y < rect.center().y).unwrap_or(slots.len());
    let line_y = if gap == 0 {
        rects[0].top()
    } else if gap == slots.len() {
        rects[slots.len() - 1].bottom()
    } else {
        (rects[gap - 1].bottom() + rects[gap].top()) / 2.0
    };
    if !dragging_folder {
        if let Some(SidebarSlot::FolderItem { folder_id, item_index, .. }) = slots.get(gap) {
            return (DropTarget::InFolder(folder_id.clone(), *item_index), Some((line_y, true)), None);
        }
        if gap > 0
            && let SidebarSlot::FolderItem { folder_id, item_index, .. } = &slots[gap - 1]
            && pointer_y <= rects[gap - 1].bottom() - 2.0
        {
            return (DropTarget::InFolder(folder_id.clone(), item_index + 1), Some((line_y, true)), None);
        }
    }
    let next_root = slots[gap..].iter().enumerate().find_map(|(offset, slot)| match slot {
        SidebarSlot::Folder { root_index, .. } | SidebarSlot::RootItem { root_index, .. } => Some((gap + offset, *root_index)),
        SidebarSlot::FolderItem { .. } => None,
    });
    let dest = next_root.map(|(_, root)| root).unwrap_or_else(|| {
        slots[..gap]
            .iter()
            .rev()
            .find_map(|slot| match slot {
                SidebarSlot::Folder { root_index, .. } | SidebarSlot::RootItem { root_index, .. } => Some(*root_index + 1),
                SidebarSlot::FolderItem { .. } => None,
            })
            .unwrap_or(0)
    });
    let root_line_y = if dragging_folder && matches!(slots.get(gap), Some(SidebarSlot::FolderItem { .. })) {
        match next_root {
            Some((slot_idx, _)) => (rects[slot_idx - 1].bottom() + rects[slot_idx].top()) / 2.0,
            None => rects[slots.len() - 1].bottom(),
        }
    } else {
        line_y
    };
    (DropTarget::Root(dest), Some((root_line_y, false)), None)
}

fn panel_toggle_slot(top: f32, right: f32) -> Rect {
    Rect::from_center_size(
        pos2(right - PANEL_TOGGLE_INSET, top + PANEL_TOGGLE_TOP),
        Vec2::splat(PANEL_TOGGLE_SIDE),
    )
}

fn panel_toggle(ui: &Ui, rect: Rect, id: Id, symbol: &str, hint: &str) -> Response {
    let response = ui.interact(rect, id, Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(rect, 10.0, veil(0.06 * hover));
    let tone = MUTED.lerp_to_gamma(TEXT, hover);
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, symbol, glyph(20.0), tone);
    focus_ring(ui, &response, rect, 10.0);
    describe(&response, hint);
    response.on_hover_text(hint)
}

fn nav_rail_item(ui: &mut Ui, symbol: &str, text: &str, active: bool) -> Response {
    let (slot, response) = ui.allocate_exact_size(vec2(ui.available_width(), 44.0), Sense::click());
    let rect = Rect::from_center_size(slot.center(), Vec2::splat(40.0));
    let hover = hover_of(ui, &response);
    if active {
        ui.painter().add(selection(rect, hover));
    } else {
        ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.06 * hover));
    }
    let tone = if active { TEXT } else { MUTED.lerp_to_gamma(TEXT, hover) };
    let font = if active { solid(20.0) } else { glyph(20.0) };
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, symbol, font, tone);
    focus_ring(ui, &response, rect, ROW_RADIUS);
    describe(&response, text);
    response.on_hover_text(text)
}

fn sidebar_item_menu(ui: &mut Ui, app: &App, item: &Item, slot: Option<&SidebarSlot>, out: &mut Vec<Action>) {
    ui.set_width(MENU_WIDTH);
    let (head, _) = ui.allocate_exact_size(vec2(MENU_WIDTH, 52.0), Sense::hover());
    let art = Rect::from_min_size(pos2(head.left() + 8.0, head.center().y - 18.0), Vec2::splat(36.0));
    artwork(ui, &app.art, &item.thumb, art, if item.is_artist { 18.0 } else { 5.0 });
    let (left, width) = (art.right() + 10.0, head.right() - art.right() - 18.0);
    label(
        ui,
        pos2(left, head.center().y - 8.0),
        Align2::LEFT_CENTER,
        &item.title,
        medium(13.5),
        TEXT,
        width,
    );
    let kind = ItemKind::of(item).label();
    label(
        ui,
        pos2(left, head.center().y + 9.0),
        Align2::LEFT_CENTER,
        if item.subtitle.is_empty() { kind } else { &item.subtitle },
        sans(12.0),
        MUTED,
        width,
    );
    menu_divider(ui);

    let mut action = None;
    if menu_row(ui, icon::ARROW_UP_RIGHT, glyph(16.0), MUTED, "Open").clicked() {
        action = Some(Action::Go(Route::Browse(item.browse_id.clone())));
    }
    let in_sidebar = app.saved.sidebar.shows_in_sidebar(&item.browse_id);
    let (pin_symbol, pin_tint, pin_text) = if in_sidebar {
        (icon::PUSH_PIN_SLASH, ACCENT, "Remove from sidebar")
    } else {
        (icon::PUSH_PIN, MUTED, "Add to sidebar")
    };
    if menu_row(ui, pin_symbol, glyph(16.0), pin_tint, pin_text).clicked() {
        action = Some(Action::ToggleSidebarPin(item.clone()));
    }
    if let Some(slot) = slot {
        if menu_row(ui, icon::ARROW_UP, glyph(16.0), MUTED, "Move up").clicked() {
            action = Some(Action::SidebarMoveStep(slot.clone(), -1));
        }
        if menu_row(ui, icon::ARROW_DOWN, glyph(16.0), MUTED, "Move down").clicked() {
            action = Some(Action::SidebarMoveStep(slot.clone(), 1));
        }
    }
    let current_folder = app.saved.sidebar.folder_of(&item.browse_id);
    if let Some(folder_id) = current_folder
        && menu_row(ui, icon::FOLDER_SIMPLE_MINUS, glyph(16.0), MUTED, "Remove from folder").clicked()
    {
        action = Some(Action::RemoveFromFolder(folder_id.to_owned(), item.browse_id.clone()));
    }
    if !app.saved.sidebar.folders.is_empty() {
        menu_divider(ui);
        for folder in &app.saved.sidebar.folders {
            let inside = current_folder == Some(folder.id.as_str());
            let symbol = if inside { icon::CHECK } else { icon::FOLDER_SIMPLE };
            let tint = if inside { ACCENT } else { folder_color(folder.color) };
            let text = format!("Folder: {}", folder.name);
            if menu_row(ui, symbol, glyph(16.0), tint, &text).clicked() && !inside {
                action = Some(Action::AddToFolder(folder.id.clone(), item.clone()));
            }
        }
    }
    menu_divider(ui);
    if menu_row(ui, icon::TAG, glyph(16.0), MUTED, "Edit tags").clicked() {
        action = Some(Action::OpenTagEditor(item.clone()));
    }
    if menu_row(ui, icon::SHARE_NETWORK, glyph(16.0), MUTED, "Share").clicked() {
        action = Some(Action::Share(item.clone()));
    }
    let saved_locally = app.saved.pinned.iter().any(|saved| saved.browse_id == item.browse_id);
    if saved_locally && menu_row(ui, icon::BOOKMARK_SIMPLE, solid(16.0), ACCENT, "Remove from library").clicked() {
        action = Some(Action::Pin(item.clone()));
    }
    if let Some(chosen) = action {
        out.push(chosen);
        ui.close();
    }
}

fn color_swatches(ui: &mut Ui, width: f32, active: u8, id: Id) -> Option<u8> {
    let (row, _) = ui.allocate_exact_size(vec2(width, 32.0), Sense::hover());
    let mut picked = None;
    let step = 30.0;
    let start = row.left() + 20.0;
    for index in 0..FOLDER_COLORS {
        let center = pos2(start + index as f32 * step, row.center().y);
        let hit = Rect::from_center_size(center, Vec2::splat(24.0));
        let response = ui.interact(hit, id.with(index), Sense::click());
        let hover = hover_of(ui, &response);
        let swatch = folder_color(index as u8);
        if active as usize == index {
            ui.painter().circle_stroke(center, 10.5, Stroke::new(1.5, TEXT));
        }
        ui.painter().circle_filled(center, 7.0 + 1.0 * hover, swatch);
        point_at(&response);
        if response.clicked() {
            picked = Some(index as u8);
        }
    }
    picked
}

fn folder_menu(ui: &mut Ui, folder: &Folder, slot: Option<&SidebarSlot>, out: &mut Vec<Action>) {
    ui.set_width(MENU_WIDTH);
    let mut action = None;
    let toggle_text = if folder.open { "Collapse folder" } else { "Expand folder" };
    let toggle_icon = if folder.open { icon::CARET_UP } else { icon::CARET_DOWN };
    if menu_row(ui, toggle_icon, glyph(16.0), MUTED, toggle_text).clicked() {
        action = Some(Action::ToggleFolder(folder.id.clone()));
    }
    if menu_row(ui, icon::FOLDER_OPEN, glyph(16.0), folder_color(folder.color), "Open in Library").clicked() {
        out.push(Action::LibraryFolder(Some(folder.id.clone())));
        action = Some(Action::Go(Route::Library));
    }
    if menu_row(ui, icon::PENCIL_SIMPLE, glyph(16.0), MUTED, "Rename / customize").clicked() {
        action = Some(Action::OpenFolderEditor(Some(folder.id.clone())));
    }
    if let Some(slot) = slot {
        if menu_row(ui, icon::ARROW_UP, glyph(16.0), MUTED, "Move up").clicked() {
            action = Some(Action::SidebarMoveStep(slot.clone(), -1));
        }
        if menu_row(ui, icon::ARROW_DOWN, glyph(16.0), MUTED, "Move down").clicked() {
            action = Some(Action::SidebarMoveStep(slot.clone(), 1));
        }
    }
    menu_divider(ui);
    if let Some(color) = color_swatches(ui, MENU_WIDTH, folder.color, Id::new(("folder-color", &folder.id))) {
        action = Some(Action::SetFolderColor(folder.id.clone(), color));
    }
    menu_divider(ui);
    if menu_row(ui, icon::TRASH, glyph(16.0), ACCENT, "Delete folder").clicked() {
        action = Some(Action::DeleteFolder(folder.id.clone()));
    }
    if let Some(chosen) = action {
        out.push(chosen);
        ui.close();
    }
}

struct SidebarRowStyle {
    active: bool,
    compact: bool,
    indented: bool,
    hover: f32,
    folder_tint: Option<Color32>,
    ghost: bool,
}

fn paint_sidebar_row(ui: &Ui, art: &Art, rect: Rect, item: &Item, style: SidebarRowStyle) {
    let shift = if style.indented { 14.0 } else { 0.0 };
    if style.indented
        && let Some(tint) = style.folder_tint
    {
        ui.painter()
            .vline(rect.left() + 10.0, rect.y_range(), Stroke::new(1.5, tint.gamma_multiply(0.35)));
    }
    let body = Rect::from_min_max(pos2(rect.left() + shift, rect.top()), rect.max);
    if !style.ghost {
        if style.active {
            ui.painter().add(selection(body, style.hover));
        } else {
            ui.painter().rect_filled(body, ROW_RADIUS, veil(0.045 * style.hover));
        }
    }
    let art_side = if style.compact { 24.0 } else { 38.0 };
    let frame = Rect::from_min_size(pos2(body.left() + 8.0, body.center().y - art_side / 2.0), Vec2::splat(art_side));
    let radius = if item.is_artist {
        art_side / 2.0
    } else if style.compact {
        4.0
    } else {
        5.0
    };
    artwork(ui, art, &item.thumb, frame, radius);
    let grip_space = if style.hover > 0.05 && !style.ghost { 22.0 } else { 10.0 };
    let (left, width) = (frame.right() + 10.0, (body.right() - frame.right() - 10.0 - grip_space).max(20.0));
    if style.compact {
        label(
            ui,
            pos2(left, body.center().y),
            Align2::LEFT_CENTER,
            &item.title,
            medium(13.0),
            TEXT,
            width,
        );
    } else {
        label(
            ui,
            pos2(left, body.center().y - 8.5),
            Align2::LEFT_CENTER,
            &item.title,
            medium(13.5),
            TEXT,
            width,
        );
        let subtitle = if item.is_artist {
            "Artist"
        } else if item.subtitle.is_empty() {
            ItemKind::of(item).label()
        } else {
            item.subtitle.as_str()
        };
        label(
            ui,
            pos2(left, body.center().y + 8.5),
            Align2::LEFT_CENTER,
            subtitle,
            sans(12.0),
            MUTED,
            width,
        );
    }
    if style.hover > 0.05 && !style.ghost {
        ui.painter().text(
            pos2(body.right() - 12.0, body.center().y),
            Align2::CENTER_CENTER,
            icon::DOTS_SIX_VERTICAL,
            glyph(13.0),
            FAINT.gamma_multiply(style.hover),
        );
    }
}

fn paint_sidebar_folder(ui: &Ui, rect: Rect, folder: &Folder, hover: f32, drop_highlight: bool, ghost: bool) {
    let tint = folder_color(folder.color);
    if !ghost {
        let fill = if drop_highlight {
            ACCENT.gamma_multiply(0.16)
        } else {
            veil(0.05 * hover)
        };
        ui.painter().rect_filled(rect, ROW_RADIUS, fill);
        if drop_highlight {
            ui.painter()
                .rect_stroke(rect, ROW_RADIUS, Stroke::new(1.5, ACCENT), StrokeKind::Inside);
        }
    }
    let caret = if folder.open { icon::CARET_DOWN } else { icon::CARET_RIGHT };
    ui.painter().text(
        pos2(rect.left() + 12.0, rect.center().y),
        Align2::CENTER_CENTER,
        caret,
        glyph(12.0),
        FAINT.lerp_to_gamma(TEXT, hover),
    );
    let icon_glyph = if folder.open { icon::FOLDER_OPEN } else { icon::FOLDER_SIMPLE };
    ui.painter().text(
        pos2(rect.left() + 30.0, rect.center().y),
        Align2::CENTER_CENTER,
        icon_glyph,
        solid(17.0),
        tint,
    );
    let right_space = if drop_highlight { 56.0 } else { 36.0 };
    let (left, width) = (rect.left() + 46.0, (rect.right() - rect.left() - 46.0 - right_space).max(20.0));
    label(
        ui,
        pos2(left, rect.center().y),
        Align2::LEFT_CENTER,
        &folder.name,
        medium(13.5),
        TEXT,
        width,
    );
    if drop_highlight {
        label(
            ui,
            pos2(rect.right() - 10.0, rect.center().y),
            Align2::RIGHT_CENTER,
            "Drop in",
            bold(11.0),
            ACCENT,
            48.0,
        );
    } else if hover > 0.35 && !ghost {
        ui.painter().text(
            pos2(rect.right() - 12.0, rect.center().y),
            Align2::CENTER_CENTER,
            icon::DOTS_SIX_VERTICAL,
            glyph(13.0),
            FAINT.gamma_multiply(hover),
        );
    } else if !folder.items.is_empty() {
        label(
            ui,
            pos2(rect.right() - 12.0, rect.center().y),
            Align2::RIGHT_CENTER,
            &folder.items.len().to_string(),
            sans(12.0),
            FAINT,
            26.0,
        );
    }
}

fn sidebar_collapsed(app: &App, ui: &mut Ui, area: Rect, catalog: &Catalog, out: &mut Vec<Action>) {
    let (brand, _) = ui.allocate_exact_size(vec2(area.width(), RAIL_BRAND_HEIGHT), Sense::hover());
    mark(ui, pos2(brand.center().x, brand.top() + PANEL_TOGGLE_TOP), 13.0);
    if nav_rail_item(ui, icon::SIDEBAR_SIMPLE, &format!("Expand sidebar ({})", shortcut_text("B")), false).clicked() {
        out.push(Action::SidebarCollapsed(false));
    }
    ui.add_space(RAIL_GROUP_GAP);

    let mut links = vec![(icon::HOUSE, "Home", Route::Home), (icon::BOOKS, "Library", Route::Library)];
    if app.saved.sidebar.show_liked {
        links.push((icon::HEART, "Liked songs", Route::Liked));
    }
    if app.saved.sidebar.show_recent {
        links.push((icon::CLOCK_COUNTER_CLOCKWISE, "Recently played", Route::Recent));
    }
    for (symbol, text, route) in links {
        if nav_rail_item(ui, symbol, text, *app.route() == route).clicked() {
            out.push(Action::Go(route));
        }
    }

    let (sep, _) = ui.allocate_exact_size(vec2(area.width(), 14.0), Sense::hover());
    ui.painter().hline(
        (sep.left() + 18.0)..=(sep.right() - 18.0),
        sep.center().y,
        Stroke::new(1.0, veil(0.08)),
    );

    let foot_height = 96.0;
    let foot = Rect::from_min_max(pos2(area.left(), area.bottom() - foot_height), area.max);
    ui.painter().hline(foot.x_range(), foot.top(), Stroke::new(1.0, veil(0.06)));
    let avatar_slot = Rect::from_center_size(pos2(foot.center().x, foot.top() + 26.0), Vec2::splat(36.0));
    match &app.saved.account {
        Some(account) => {
            let response = ui.interact(avatar_slot, Id::new("rail-account"), Sense::click());
            artwork(
                ui,
                &app.art,
                &account.photo,
                Rect::from_center_size(avatar_slot.center(), Vec2::splat(30.0)),
                15.0,
            );
            describe(&response, &account.name);
            let response = response.on_hover_text(&account.name);
            egui::Popup::menu(&response).gap(4.0).align(egui::RectAlign::TOP_START).show(|ui| {
                ui.set_width(MENU_WIDTH);
                if app.accounts.len() > 1 {
                    for channel in &app.accounts {
                        let chosen = channel.page == account.page;
                        let symbol = if chosen { icon::CHECK } else { "" };
                        let row = menu_row(ui, symbol, glyph(15.0), ACCENT, &channel.name);
                        row.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, true, chosen, &channel.name));
                        if row.clicked() && !chosen {
                            out.push(Action::SwitchAccount(channel.clone()));
                            ui.close();
                        }
                    }
                    menu_divider(ui);
                }
                if menu_row(ui, icon::SIGN_OUT, glyph(16.0), MUTED, "Sign out").clicked() {
                    out.push(Action::SignOut);
                    ui.close();
                }
            });
        }
        None => {
            if icon_button(
                ui,
                avatar_slot,
                Id::new("rail-sign-in"),
                icon::USER_CIRCLE,
                glyph(24.0),
                MUTED,
                "Sign in",
            )
            .clicked()
            {
                out.push(Action::OpenSignIn);
            }
        }
    }
    let settings_slot = Rect::from_center_size(pos2(foot.center().x, foot.bottom() - 26.0), Vec2::splat(36.0));
    let settings_tone = if *app.route() == Route::Settings { ACCENT } else { MUTED };
    if icon_button(
        ui,
        settings_slot,
        Id::new("rail-settings"),
        icon::GEAR_SIX,
        glyph(18.0),
        settings_tone,
        "Settings",
    )
    .clicked()
    {
        out.push(Action::Go(Route::Settings));
    }

    let slots = app.saved.sidebar.visible_slots(catalog, "", None);
    let height = (foot.top() - ui.cursor().top()).max(0.0);
    egui::ScrollArea::vertical()
        .id_salt("sidebar-rail")
        .max_height(height)
        .auto_shrink(false)
        .show(ui, |ui| {
            for slot in &slots {
                match slot {
                    SidebarSlot::Folder { folder_id, .. } => {
                        let Some(folder) = app.saved.sidebar.folder(folder_id) else {
                            continue;
                        };
                        let (row, response) = ui.allocate_exact_size(vec2(area.width(), 46.0), Sense::click());
                        let box_rect = Rect::from_center_size(row.center(), Vec2::splat(38.0));
                        let hover = hover_of(ui, &response);
                        let tint = folder_color(folder.color);
                        ui.painter().rect_filled(box_rect, 8.0, tint.gamma_multiply(0.14 + 0.08 * hover));
                        ui.painter()
                            .text(box_rect.center(), Align2::CENTER_CENTER, icon::FOLDER_SIMPLE, solid(19.0), tint);
                        describe(&response, &folder.name);
                        let response = response.on_hover_text(format!("{} ({})", folder.name, folder.items.len()));
                        if response.clicked() {
                            out.push(Action::LibraryFolder(Some(folder.id.clone())));
                            out.push(Action::Go(Route::Library));
                        }
                        response.context_menu(|ui| folder_menu(ui, folder, Some(slot), out));
                    }
                    SidebarSlot::RootItem { browse_id, .. } | SidebarSlot::FolderItem { browse_id, .. } => {
                        let Some(item) = app.saved.sidebar.resolve(browse_id, catalog) else {
                            continue;
                        };
                        let (row, response) = ui.allocate_exact_size(vec2(area.width(), 46.0), Sense::click());
                        let active = matches!(app.route(), Route::Browse(id) if *id == item.browse_id);
                        let hover = hover_of(ui, &response);
                        let art = Rect::from_center_size(row.center(), Vec2::splat(38.0));
                        let radius = if item.is_artist { 19.0 } else { 7.0 };
                        if active || hover > 0.0 {
                            let stroke = if active { ACCENT } else { veil(0.25 * hover) };
                            ui.painter()
                                .rect_stroke(art.expand(2.5), radius + 2.0, Stroke::new(1.5, stroke), StrokeKind::Outside);
                        }
                        artwork(ui, &app.art, &item.thumb, art, radius);
                        describe(&response, &item.title);
                        let hint = if item.subtitle.is_empty() {
                            item.title.clone()
                        } else {
                            format!("{}\n{}", item.title, item.subtitle)
                        };
                        let response = response.on_hover_text(hint);
                        if response.clicked() {
                            out.push(Action::Go(Route::Browse(item.browse_id.clone())));
                        }
                        response.context_menu(|ui| sidebar_item_menu(ui, app, item, Some(slot), out));
                    }
                }
            }
            ui.add_space(10.0);
        });
}

fn sidebar(app: &mut App, ui: &mut Ui, out: &mut Vec<Action>) {
    let area = ui.max_rect();
    let catalog = app.catalog();
    let unclipped = ui.painter().with_clip_rect(ui.ctx().content_rect());
    glass_pane(&unclipped, area, ISLAND_RADIUS, GLASS_PANEL, 0.0);

    ui.add_space(14.0);
    let (header_row, _) = ui.allocate_exact_size(vec2(area.width(), 32.0), Sense::hover());
    let section_title = match app.saved.sidebar.mode {
        SidebarMode::Pinned => "Pinned",
        SidebarMode::All => "Library",
    };
    let title_hit = Rect::from_min_max(
        pos2(header_row.left() + 18.0, header_row.top()),
        pos2(header_row.right() - 102.0, header_row.bottom()),
    );
    let title_resp = ui.interact(title_hit, Id::new("sidebar-section-link"), Sense::click());
    let title_hover = hover_of(ui, &title_resp);
    let title_tone = MUTED.lerp_to_gamma(TEXT, title_hover);
    label(
        ui,
        pos2(header_row.left() + 24.0, header_row.center().y),
        Align2::LEFT_CENTER,
        section_title,
        display(18.0),
        title_tone,
        title_hit.width() - 6.0,
    );
    describe(&title_resp, "Open Library");
    if title_resp.on_hover_text("Open Library").clicked() {
        out.push(Action::Go(Route::Library));
    }

    let mut btn_x = header_row.right() - PANEL_TOGGLE_INSET;
    let customize_slot = Rect::from_center_size(pos2(btn_x, header_row.center().y), Vec2::splat(26.0));
    let customize_btn = icon_button(
        ui,
        customize_slot,
        Id::new("sidebar-customize"),
        icon::SLIDERS_HORIZONTAL,
        glyph(14.0),
        MUTED,
        "Customize sidebar",
    );
    egui::Popup::menu(&customize_btn)
        .gap(4.0)
        .align(egui::RectAlign::BOTTOM_END)
        .show(|ui| {
            ui.set_width(MENU_WIDTH);
            let pinned_mode = app.saved.sidebar.mode == SidebarMode::Pinned;
            if menu_row(
                ui,
                if pinned_mode { icon::CHECK } else { "" },
                glyph(15.0),
                ACCENT,
                "Pinned only (whitelist)",
            )
            .clicked()
            {
                out.push(Action::SidebarMode(SidebarMode::Pinned));
                ui.close();
            }
            if menu_row(
                ui,
                if !pinned_mode { icon::CHECK } else { "" },
                glyph(15.0),
                ACCENT,
                "All library items",
            )
            .clicked()
            {
                out.push(Action::SidebarMode(SidebarMode::All));
                ui.close();
            }
            menu_divider(ui);
            if switch_row(
                ui,
                vec2(MENU_WIDTH, 38.0),
                icon::LIST_BULLETS,
                "Compact rows",
                app.saved.sidebar.compact,
            ) {
                out.push(Action::SidebarCompact(!app.saved.sidebar.compact));
            }
            if switch_row(
                ui,
                vec2(MENU_WIDTH, 38.0),
                icon::FUNNEL_SIMPLE,
                "Type filter bar",
                app.saved.sidebar.show_filters,
            ) {
                out.push(Action::SidebarShowFilters(!app.saved.sidebar.show_filters));
            }
            if switch_row(
                ui,
                vec2(MENU_WIDTH, 38.0),
                icon::SIDEBAR_SIMPLE,
                "Collapse to rail",
                app.saved.sidebar.collapsed,
            ) {
                out.push(Action::SidebarCollapsed(!app.saved.sidebar.collapsed));
                ui.close();
            }
            menu_divider(ui);
            if switch_row(
                ui,
                vec2(MENU_WIDTH, 38.0),
                icon::HEART,
                "Show Liked songs",
                app.saved.sidebar.show_liked,
            ) {
                out.push(Action::SidebarShowLiked(!app.saved.sidebar.show_liked));
            }
            if switch_row(
                ui,
                vec2(MENU_WIDTH, 38.0),
                icon::CLOCK_COUNTER_CLOCKWISE,
                "Show Recently played",
                app.saved.sidebar.show_recent,
            ) {
                out.push(Action::SidebarShowRecent(!app.saved.sidebar.show_recent));
            }
            menu_divider(ui);
            if menu_row(ui, icon::BOOKS, glyph(16.0), MUTED, "Manage library").clicked() {
                out.push(Action::Go(Route::Library));
                ui.close();
            }
            if menu_row(ui, icon::ARROWS_COUNTER_CLOCKWISE, glyph(16.0), MUTED, "Reset sidebar").clicked() {
                out.push(Action::SidebarReset);
                ui.close();
            }
        });

    btn_x -= 28.0;
    let folder_slot = Rect::from_center_size(pos2(btn_x, header_row.center().y), Vec2::splat(26.0));
    if icon_button(
        ui,
        folder_slot,
        Id::new("sidebar-new-folder"),
        icon::FOLDER_SIMPLE_PLUS,
        glyph(15.0),
        MUTED,
        "New folder",
    )
    .clicked()
    {
        out.push(Action::OpenFolderEditor(None));
    }

    btn_x -= 28.0;
    let search_active = app.sidebar_search_open || !app.sidebar_filter.is_empty();
    let search_slot = Rect::from_center_size(pos2(btn_x, header_row.center().y), Vec2::splat(26.0));
    if icon_button(
        ui,
        search_slot,
        Id::new("sidebar-search-toggle"),
        icon::MAGNIFYING_GLASS,
        glyph(14.0),
        if search_active { ACCENT } else { MUTED },
        "Filter sidebar",
    )
    .clicked()
    {
        out.push(Action::SidebarToggleSearch);
    }

    if app.sidebar_search_open {
        let (bar, _) = ui.allocate_exact_size(vec2(area.width(), 36.0), Sense::hover());
        let field = bar.shrink2(vec2(14.0, 3.0));
        let background = ui.painter().add(Shape::Noop);
        ui.painter().text(
            pos2(field.left() + 14.0, field.center().y),
            Align2::CENTER_CENTER,
            icon::MAGNIFYING_GLASS,
            glyph(13.0),
            FAINT,
        );
        let input = Rect::from_min_max(pos2(field.left() + 28.0, field.top()), pos2(field.right() - 28.0, field.bottom()));
        let response = ui
            .scope_builder(
                UiBuilder::new().max_rect(input).layout(egui::Layout::left_to_right(Align::Center)),
                |ui| {
                    ui.add(
                        egui::TextEdit::singleline(&mut app.sidebar_filter)
                            .id(Id::new("sidebar-filter"))
                            .frame(false)
                            .margin(Margin::ZERO)
                            .desired_width(input.width())
                            .font(sans(13.0))
                            .text_color(TEXT)
                            .hint_text(RichText::new("Filter sidebar...").color(FAINT)),
                    )
                },
            )
            .inner;
        if std::mem::take(&mut app.sidebar_search_focus) {
            response.request_focus();
        }
        if response.has_focus() && ui.input(|input| input.key_pressed(Key::Escape)) {
            app.sidebar_filter.clear();
            app.sidebar_search_open = false;
        }
        let focus = ui
            .ctx()
            .animate_bool_with_time(Id::new("sidebar-filter-focus"), response.has_focus(), 0.12);
        ui.painter().set(
            background,
            RectShape::new(
                field,
                15.0,
                veil(0.06 + 0.02 * focus),
                Stroke::new(1.0, veil(0.08 + 0.32 * focus)),
                StrokeKind::Inside,
            ),
        );
        let clear = Rect::from_center_size(pos2(field.right() - 14.0, field.center().y), Vec2::splat(22.0));
        if icon_button(
            ui,
            clear,
            Id::new("sidebar-filter-clear"),
            icon::X,
            glyph(11.0),
            MUTED,
            "Close filter",
        )
        .clicked()
        {
            app.sidebar_filter.clear();
            app.sidebar_search_open = false;
        }
    }

    if app.saved.sidebar.show_filters {
        let (bar, _) = ui.allocate_exact_size(vec2(area.width(), 32.0), Sense::hover());
        let choices = [
            (None, "All"),
            (Some(ItemKind::Playlist), "Playlists"),
            (Some(ItemKind::Album), "Albums"),
            (Some(ItemKind::Artist), "Artists"),
        ];
        let galleys: Vec<_> = choices.iter().map(|(_, text)| fit(ui, text, medium(11.5), TEXT, 80.0, 1)).collect();
        let room = bar.width() - 2.0 * SIDEBAR_CHIP_INSET;
        let roomy =
            |pad: f32, gap: f32| galleys.iter().map(|galley| galley.size().x + 2.0 * pad).sum::<f32>() + gap * (galleys.len() - 1) as f32;
        let (pad, gap) = if roomy(SIDEBAR_CHIP_PAD, SIDEBAR_CHIP_GAP) <= room {
            (SIDEBAR_CHIP_PAD, SIDEBAR_CHIP_GAP)
        } else {
            (SIDEBAR_CHIP_PAD_TIGHT, SIDEBAR_CHIP_GAP_TIGHT)
        };
        let mut x = bar.left() + SIDEBAR_CHIP_INSET;
        for ((kind, text), galley) in choices.into_iter().zip(galleys) {
            let active = app.sidebar_kind == kind;
            let width = galley.size().x + 2.0 * pad;
            let chip = Rect::from_min_size(pos2(x, bar.center().y - 12.0), vec2(width, 24.0));
            let response = ui.interact(chip, Id::new(("sidebar-kind", text)), Sense::click());
            let hover = hover_of(ui, &response);
            let fill = if active {
                ACCENT.gamma_multiply(0.2)
            } else {
                veil(0.05 + 0.04 * hover)
            };
            let ink = if active { ACCENT } else { MUTED.lerp_to_gamma(TEXT, hover) };
            ui.painter().rect_filled(chip, 12.0, fill);
            centered_galley(ui, chip, galley, ink);
            describe(&response, text);
            if response.clicked() {
                out.push(Action::SidebarKindFilter(kind));
            }
            x += width + gap;
        }
    }

    let foot = Rect::from_min_max(pos2(area.left(), area.bottom() - 12.0), area.max);
    let offer = Rect::from_min_max(pos2(area.left(), foot.top()), foot.right_top());

    let slots = app.saved.sidebar.visible_slots(&catalog, &app.sidebar_filter, app.sidebar_kind);
    let filtering = !app.sidebar_filter.trim().is_empty() || app.sidebar_kind.is_some();

    if slots.is_empty() {
        empty_shelf(app, ui, filtering, !catalog.is_empty(), out);
        return;
    }

    let compact = app.saved.sidebar.compact;
    let item_height = if compact { SIDEBAR_COMPACT_ROW } else { SIDEBAR_ITEM_ROW };
    let folder_height = if compact { SIDEBAR_FOLDER_COMPACT_ROW } else { SIDEBAR_FOLDER_ROW };
    let height = (offer.top() - ui.cursor().top()).max(0.0);
    let can_drag = !filtering;

    smooth_scroll(
        ui,
        Id::new("smooth-sidebar"),
        egui::ScrollArea::vertical()
            .id_salt("sidebar-list")
            .max_height(height)
            .auto_shrink(false),
        |ui| {
            let pointer = ui.ctx().pointer_interact_pos();
            let grab_id = Id::new("sidebar-drag-grab");
            let sense = if can_drag { Sense::click_and_drag() } else { Sense::click() };
            let rows: Vec<(Rect, Response)> = slots
                .iter()
                .map(|slot| {
                    let h = if slot.is_folder() { folder_height } else { item_height };
                    ui.allocate_exact_size(vec2(ui.available_width(), h), sense)
                })
                .collect();
            let rects: Vec<Rect> = rows.iter().map(|(rect, _)| *rect).collect();

            let carried = can_drag
                .then(|| rows.iter().position(|(_, response)| response.dragged() || response.drag_stopped()))
                .flatten();
            if let (Some((slot_rect, _)), Some(pointer)) = (rows.iter().find(|(_, response)| response.drag_started()), pointer) {
                ui.data_mut(|data| data.insert_temp(grab_id, pointer.y - slot_rect.top()));
            }
            let held = ui.data(|data| data.get_temp::<f32>(grab_id)).unwrap_or(item_height / 2.0);
            let drag = carried.zip(pointer).map(|(from, pointer)| {
                let lifted_top = pointer.y - held;
                let lifted_mid = lifted_top + rects[from].height() / 2.0;
                let (target, line, folder_hit) = sidebar_drop_target(&slots, &rects, from, lifted_mid);
                (from, lifted_top, target, line, folder_hit)
            });

            let drop_folder = drag.as_ref().and_then(|(_, _, _, _, hit)| *hit);
            for (index, (slot_rect, response)) in rows.iter().enumerate() {
                if !ui.is_rect_visible(*slot_rect) {
                    continue;
                }
                let is_dragged = drag.as_ref().is_some_and(|(from, ..)| *from == index);
                let rect = slot_rect.shrink2(vec2(10.0, 1.0));
                let hover = if drag.is_some() { 0.0 } else { hover_of(ui, response) };
                match &slots[index] {
                    SidebarSlot::Folder { folder_id, .. } => {
                        let Some(folder) = app.saved.sidebar.folder(folder_id) else {
                            continue;
                        };
                        let highlight = drop_folder == Some(index);
                        if is_dragged {
                            ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.03));
                        } else {
                            paint_sidebar_folder(ui, rect, folder, hover, highlight, false);
                        }
                        describe(response, &folder.name);
                        if response.clicked() {
                            out.push(Action::ToggleFolder(folder.id.clone()));
                        }
                        response.context_menu(|ui| folder_menu(ui, folder, Some(&slots[index]), out));
                    }
                    SidebarSlot::RootItem { browse_id, .. } => {
                        let Some(item) = app.saved.sidebar.resolve(browse_id, &catalog) else {
                            continue;
                        };
                        let active = matches!(app.route(), Route::Browse(id) if *id == item.browse_id);
                        if is_dragged {
                            ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.03));
                        } else {
                            paint_sidebar_row(
                                ui,
                                &app.art,
                                rect,
                                item,
                                SidebarRowStyle {
                                    active,
                                    compact,
                                    indented: false,
                                    hover,
                                    folder_tint: None,
                                    ghost: false,
                                },
                            );
                        }
                        describe(response, &item.title);
                        if response.clicked() {
                            out.push(Action::Go(Route::Browse(item.browse_id.clone())));
                        }
                        response.context_menu(|ui| sidebar_item_menu(ui, app, item, Some(&slots[index]), out));
                    }
                    SidebarSlot::FolderItem { folder_id, browse_id, .. } => {
                        let Some(item) = app.saved.sidebar.resolve(browse_id, &catalog) else {
                            continue;
                        };
                        let tint = app.saved.sidebar.folder(folder_id).map(|folder| folder_color(folder.color));
                        let active = matches!(app.route(), Route::Browse(id) if *id == item.browse_id);
                        if is_dragged {
                            ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.03));
                        } else {
                            paint_sidebar_row(
                                ui,
                                &app.art,
                                rect,
                                item,
                                SidebarRowStyle {
                                    active,
                                    compact,
                                    indented: true,
                                    hover,
                                    folder_tint: tint,
                                    ghost: false,
                                },
                            );
                        }
                        describe(response, &item.title);
                        if response.clicked() {
                            out.push(Action::Go(Route::Browse(item.browse_id.clone())));
                        }
                        response.context_menu(|ui| sidebar_item_menu(ui, app, item, Some(&slots[index]), out));
                    }
                }
            }

            if let Some((from, lifted_top, target, line, _)) = drag {
                let (slot_rect, response) = &rows[from];
                if response.drag_stopped() {
                    out.push(Action::SidebarReorder(slots[from].clone(), target));
                    return;
                }
                if let Some((line_y, indented)) = line {
                    let left = slot_rect.left() + if indented { 28.0 } else { 14.0 };
                    let right = slot_rect.right() - 14.0;
                    ui.painter().hline(left..=right, line_y, Stroke::new(2.0, ACCENT));
                    ui.painter().circle_filled(pos2(left, line_y), 3.0, ACCENT);
                }
                ui.ctx().set_cursor_icon(egui::CursorIcon::Grabbing);
                let lifted = slot_rect
                    .translate(vec2(0.0, lifted_top - slot_rect.top()))
                    .shrink2(vec2(10.0, 1.0));
                let layer = egui::LayerId::new(egui::Order::Tooltip, grab_id);
                let ghost = ui.new_child(UiBuilder::new().layer_id(layer).max_rect(lifted));
                let shadow = Shadow {
                    offset: [0, 8],
                    blur: 22,
                    spread: 0,
                    color: shade(0.55),
                };
                ghost.painter().add(shadow.as_shape(lifted, ROW_RADIUS));
                ghost.painter().rect_filled(lifted, ROW_RADIUS, FLOATING);
                ghost
                    .painter()
                    .rect_stroke(lifted, ROW_RADIUS, Stroke::new(1.0, veil(0.12)), StrokeKind::Inside);
                match &slots[from] {
                    SidebarSlot::Folder { folder_id, .. } => {
                        if let Some(folder) = app.saved.sidebar.folder(folder_id) {
                            paint_sidebar_folder(&ghost, lifted, folder, 0.0, false, true);
                        }
                    }
                    SidebarSlot::RootItem { browse_id, .. } | SidebarSlot::FolderItem { browse_id, .. } => {
                        if let Some(item) = app.saved.sidebar.resolve(browse_id, &catalog) {
                            paint_sidebar_row(
                                &ghost,
                                &app.art,
                                lifted,
                                item,
                                SidebarRowStyle {
                                    active: false,
                                    compact,
                                    indented: false,
                                    hover: 0.0,
                                    folder_tint: None,
                                    ghost: true,
                                },
                            );
                        }
                    }
                }
            }
            ui.add_space(12.0);
        },
    );
}

fn empty_shelf(app: &App, ui: &mut Ui, filtering: bool, has_items: bool, out: &mut Vec<Action>) {
    let pinned = app.saved.sidebar.mode == SidebarMode::Pinned;
    if filtering || !pinned {
        let text = if filtering {
            "No matches"
        } else {
            "Albums, playlists and artists you save line up here."
        };
        Frame::new()
            .inner_margin(Margin::symmetric(24, 8))
            .show(ui, |ui| paragraph(ui, text, sans(12.5), FAINT, 3));
        return;
    }

    let (slot, response) = ui.allocate_exact_size(vec2(ui.available_width(), SHELF_SLOT), Sense::click());
    let row = slot.shrink2(vec2(12.0, 2.0));
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(row, ROW_RADIUS, veil(0.045 * hover));
    let sleeve = Rect::from_center_size(
        pos2(row.left() + 8.0 + SHELF_SLEEVE / 2.0, row.center().y),
        Vec2::splat(SHELF_SLEEVE),
    );
    sleeved_record(ui, sleeve, 8.0 + 6.0 * hover);
    ui.painter().rect_filled(sleeve, ART_RADIUS, RAISED);
    ui.painter().text(
        sleeve.center(),
        Align2::CENTER_CENTER,
        icon::PUSH_PIN,
        glyph(17.0),
        MUTED.lerp_to_gamma(ACCENT, hover),
    );
    let left = sleeve.right() + 24.0;
    let width = row.right() - left - 6.0;
    let mid = row.center().y;
    label(
        ui,
        pos2(left, mid - 9.0),
        Align2::LEFT_CENTER,
        "Pin a favourite",
        medium(13.5),
        TEXT,
        width,
    );
    label(
        ui,
        pos2(left, mid + 9.0),
        Align2::LEFT_CENTER,
        "From your Library",
        sans(12.0),
        MUTED,
        width,
    );
    focus_ring(ui, &response, row, ROW_RADIUS);
    describe(&response, "Pin a favourite from your Library");
    if response.clicked() {
        out.push(Action::Go(Route::Library));
    }

    if has_items {
        let (slot, response) = ui.allocate_exact_size(vec2(ui.available_width(), 30.0), Sense::click());
        let hover = hover_of(ui, &response);
        label(
            ui,
            pos2(left, slot.center().y),
            Align2::LEFT_CENTER,
            "Show all saved",
            sans(12.0),
            FAINT.lerp_to_gamma(TEXT, hover),
            width,
        );
        focus_ring(ui, &response, slot.shrink2(vec2(12.0, 1.0)), ROW_RADIUS);
        describe(&response, "Show all saved");
        if response.clicked() {
            out.push(Action::SidebarMode(SidebarMode::All));
        }
    }
}

fn update_offer(app: &App, ui: &Ui, slot: Rect, out: &mut Vec<Action>) {
    let Some(version) = &app.update else { return };
    let row = slot.shrink2(vec2(12.0, 4.0));
    let response = ui.interact(row, Id::new("update-offer"), Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter()
        .rect_filled(row, ROW_RADIUS, ACCENT.gamma_multiply(0.14 + 0.08 * hover));
    let mark = pos2(row.left() + 24.0, row.center().y);
    if app.updating {
        egui::Spinner::new()
            .color(ACCENT)
            .paint_at(ui, Rect::from_center_size(mark, Vec2::splat(16.0)));
    } else {
        ui.painter()
            .text(mark, Align2::CENTER_CENTER, icon::ARROW_CIRCLE_UP, solid(19.0), ACCENT);
    }
    let text = if app.updating {
        "Updating".to_owned()
    } else {
        format!("Update to {version}")
    };
    label(
        ui,
        pos2(row.left() + 48.0, row.center().y),
        Align2::LEFT_CENTER,
        &text,
        medium(13.5),
        TEXT,
        row.width() - 60.0,
    );
    describe(&response, &text);
    if response.clicked() {
        out.push(Action::GetUpdate);
    }
}

fn account(app: &App, ui: &Ui, foot: Rect, out: &mut Vec<Action>) {
    let rule = foot.x_range().shrink(BAR_MARGIN);
    ui.painter().hline(rule, foot.top(), Stroke::new(1.0, veil(0.07)));
    let mut row = foot.shrink2(vec2(12.0, 8.0));
    let slot = Rect::from_center_size(pos2(foot.right() - PANEL_TOGGLE_INSET, row.center().y), Vec2::splat(34.0));
    let tone = if *app.route() == Route::Settings { ACCENT } else { MUTED };
    if icon_button(ui, slot, Id::new("settings"), icon::GEAR_SIX, glyph(17.0), tone, "Settings").clicked() {
        out.push(Action::Go(Route::Settings));
    }
    row.max.x -= 38.0;
    let avatar = Rect::from_center_size(pos2(row.left() + 25.0, row.center().y), Vec2::splat(34.0));
    let (left, mid) = (avatar.right() + 12.0, row.center().y);
    match &app.saved.account {
        Some(account) => {
            let width = row.right() - left - 44.0;
            let switchable = app.accounts.len() > 1;
            if switchable {
                let area = Rect::from_min_max(row.min, pos2(row.right() - 40.0, row.bottom()));
                let response = ui.interact(area, Id::new("switch-account"), Sense::click());
                let hover = hover_of(ui, &response);
                ui.painter().rect_filled(area, ROW_RADIUS, veil(0.05 * hover));
                describe(&response, "Switch channel");
                egui::Popup::menu(&response).gap(4.0).align(egui::RectAlign::TOP_START).show(|ui| {
                    ui.set_width(MENU_WIDTH);
                    for channel in &app.accounts {
                        let chosen = channel.page == account.page;
                        let symbol = if chosen { icon::CHECK } else { "" };
                        let row = menu_row(ui, symbol, glyph(15.0), ACCENT, &channel.name);
                        row.widget_info(|| WidgetInfo::selected(WidgetType::RadioButton, true, chosen, &channel.name));
                        if row.clicked() && !chosen {
                            out.push(Action::SwitchAccount(channel.clone()));
                        }
                    }
                });
            }
            artwork(ui, &app.art, &account.photo, avatar, 17.0);
            label(
                ui,
                pos2(left, mid - 9.0),
                Align2::LEFT_CENTER,
                &account.name,
                medium(13.5),
                TEXT,
                width,
            );
            label(
                ui,
                pos2(left, mid + 9.0),
                Align2::LEFT_CENTER,
                if switchable { "Switch channel" } else { "Signed in" },
                sans(12.0),
                MUTED,
                width,
            );
            let slot = Rect::from_center_size(pos2(row.right() - 20.0, mid), Vec2::splat(34.0));
            if icon_button(ui, slot, Id::new("sign-out"), icon::SIGN_OUT, glyph(17.0), MUTED, "Sign out").clicked() {
                out.push(Action::SignOut);
            }
        }
        None => {
            let response = ui.interact(row, Id::new("sign-in"), Sense::click());
            let hover = hover_of(ui, &response);
            let width = row.right() - left - 8.0;
            ui.painter().rect_filled(row, ROW_RADIUS, veil(0.05 * hover));
            ui.painter()
                .circle_filled(avatar.center(), avatar.width() / 2.0, veil(0.08 + 0.04 * hover));
            ui.painter().text(
                avatar.center(),
                Align2::CENTER_CENTER,
                icon::USER,
                solid(17.0),
                MUTED.lerp_to_gamma(TEXT, hover),
            );
            focus_ring(ui, &response, row, ROW_RADIUS);
            label(ui, pos2(left, mid - 9.0), Align2::LEFT_CENTER, "Sign in", medium(13.5), TEXT, width);
            label(
                ui,
                pos2(left, mid + 9.0),
                Align2::LEFT_CENTER,
                "Mixes and playlists",
                sans(12.0),
                MUTED,
                width,
            );
            describe(&response, "Sign in");
            if response.clicked() {
                out.push(Action::OpenSignIn);
            }
        }
    }
}

fn skeleton_shimmer_texture(ctx: &egui::Context) -> egui::TextureHandle {
    let id = Id::new("skel-shimmer-tex");
    if let Some(tex) = ctx.data(|data| data.get_temp::<egui::TextureHandle>(id)) {
        return tex;
    }
    let width = 192usize;
    let pixels = (0..width)
        .map(|i| {
            let u = i as f32 / (width - 1) as f32;
            let wave = if (0.33..=0.67).contains(&u) {
                (((u - 0.33) / 0.34) * std::f32::consts::PI).sin().powi(2)
            } else {
                0.0
            };
            Color32::from_white_alpha((wave * 32.0) as u8)
        })
        .collect();
    let img = egui::ColorImage {
        size: [width, 1],
        source_size: vec2(width as f32, 1.0),
        pixels,
    };
    let tex = ctx.load_texture("skel-shimmer", img, egui::TextureOptions::LINEAR);
    ctx.data_mut(|data| data.insert_temp(id, tex.clone()));
    tex
}

fn skeleton_tile(ui: &Ui, rect: Rect, radius: f32, index: usize) {
    let time = ui.input(|input| input.time);
    let phase = ((time * 0.9 - index as f64 * 0.12).rem_euclid(1.5) as f32) / 1.5;
    ui.painter().rect_filled(rect, radius, glass(46, 46, 48, 210));
    let tex = skeleton_shimmer_texture(ui.ctx());
    let u0 = (1.0 - phase) * 0.66;
    egui::Image::from_texture((tex.id(), rect.size()))
        .uv(Rect::from_min_max(pos2(u0, 0.0), pos2(u0 + 0.34, 1.0)))
        .corner_radius(radius)
        .paint_at(ui, rect);
    let pill = Rect::from_min_size(pos2(rect.left() + 10.0, rect.bottom() - 22.0), vec2(52.0, 12.0));
    ui.painter().rect_filled(pill, 6.0, veil(0.08));
    ui.painter()
        .rect_stroke(rect, radius, Stroke::new(1.0, veil(0.10)), StrokeKind::Inside);
    ui.ctx().request_repaint_after(Duration::from_millis(45));
}

fn wallpaper_dialog(app: &mut App, ctx: &egui::Context, out: &mut Vec<Action>) {
    if !app.wallpapers.open {
        return;
    }
    let mut trigger: Option<(String, &'static str, &'static str, u32)> = None;
    let mut closed = false;
    let frame = Frame::new()
        .fill(glass_modal_fill(app, ctx))
        .stroke(Stroke::new(1.0, GLASS_RIM))
        .corner_radius(22)
        .inner_margin(Margin::same(24));
    let modal = egui::Modal::new(Id::new("wallpaper-dialog"))
        .frame(frame)
        .backdrop_color(glass(16, 16, 20, 112))
        .show(ctx, |ui| {
            let width = (ctx.content_rect().width() - 80.0).clamp(560.0, 820.0);
            ui.set_width(width);
            let (head, _) = ui.allocate_exact_size(vec2(width, 38.0), Sense::hover());
            ui.painter()
                .text(head.left_center(), Align2::LEFT_CENTER, "Wallpaper gallery", display(28.0), TEXT);
            let close_slot = Rect::from_center_size(pos2(head.right() - 16.0, head.center().y), Vec2::splat(32.0));
            if icon_button(ui, close_slot, Id::new("wp-close"), icon::X, glyph(16.0), MUTED, "Close").clicked() {
                closed = true;
            }
            ui.add_space(12.0);

            let (search_row, _) = ui.allocate_exact_size(vec2(width, 40.0), Sense::hover());
            let btn_w = 92.0;
            let field = Rect::from_min_size(search_row.min, vec2(width - btn_w - 10.0, 40.0));
            ui.painter().rect(
                field,
                20.0,
                glass(255, 255, 255, 18),
                Stroke::new(1.0, veil(0.18)),
                StrokeKind::Inside,
            );
            ui.painter().text(
                pos2(field.left() + 18.0, field.center().y),
                Align2::CENTER_CENTER,
                icon::MAGNIFYING_GLASS,
                glyph(15.0),
                MUTED,
            );
            let input_rect = Rect::from_min_max(pos2(field.left() + 38.0, field.top()), pos2(field.right() - 14.0, field.bottom()));
            let edit_resp = ui
                .scope_builder(
                    UiBuilder::new()
                        .max_rect(input_rect)
                        .layout(egui::Layout::left_to_right(Align::Center)),
                    |ui| {
                        ui.add(
                            egui::TextEdit::singleline(&mut app.wallpapers.query)
                                .id(Id::new("wp-query"))
                                .frame(false)
                                .margin(Margin::ZERO)
                                .desired_width(input_rect.width())
                                .font(sans(13.5))
                                .text_color(TEXT)
                                .hint_text(RichText::new("Search anime, cyberpunk, dark, rain, nature, space…").color(FAINT)),
                        )
                    },
                )
                .inner;
            if std::mem::take(&mut app.wallpapers.focus_input) {
                edit_resp.request_focus();
            }
            let enter = edit_resp.lost_focus() && ui.input(|input| input.key_pressed(Key::Enter));
            let go_rect = Rect::from_min_size(pos2(field.right() + 10.0, field.top()), vec2(btn_w, 40.0));
            let go = ui.interact(go_rect, Id::new("wp-go"), Sense::click());
            let go_hover = hover_of(ui, &go);
            ui.painter()
                .rect_filled(go_rect, 20.0, ACCENT.lerp_to_gamma(Color32::WHITE, 0.10 * go_hover));
            ui.painter()
                .text(go_rect.center(), Align2::CENTER_CENTER, "Search", bold(13.0), ON_ACCENT);
            if go.clicked() || enter {
                let q = app.wallpapers.query.trim().to_owned();
                trigger = Some((q, "111", "Custom", 1));
            }

            ui.add_space(12.0);
            ui.horizontal_wrapped(|ui| {
                ui.spacing_mut().item_spacing = vec2(6.0, 6.0);
                for (name, preset_query, cats) in WALLPAPER_GENRES {
                    let active = app.wallpapers.active_genre == name;
                    let galley = ui
                        .painter()
                        .layout_no_wrap(name.to_owned(), medium(12.0), if active { ON_ACCENT } else { TEXT });
                    let size = vec2(galley.size().x + 22.0, 28.0);
                    let (chip, resp) = ui.allocate_exact_size(size, Sense::click());
                    let hover = hover_of(ui, &resp);
                    let fill = if active {
                        ACCENT
                    } else {
                        glass(255, 255, 255, (14.0 + 16.0 * hover) as u8)
                    };
                    ui.painter().rect(
                        chip,
                        14.0,
                        fill,
                        Stroke::new(1.0, if active { ACCENT } else { veil(0.12 + 0.10 * hover) }),
                        StrokeKind::Inside,
                    );
                    centered_galley(ui, chip, galley, if active { ON_ACCENT } else { TEXT });
                    if resp.clicked() {
                        trigger = Some((preset_query.to_owned(), cats, name, 1));
                    }
                }
            });

            ui.add_space(14.0);
            let grid_height = (ctx.content_rect().height() - 320.0).clamp(180.0, 388.0);
            let gap = 12.0;
            let cols = 3usize;
            let cell_w = ((width - 10.0 - gap * (cols - 1) as f32) / cols as f32).floor();
            let cell_h = (cell_w * 0.56).round();
            if app.wallpapers.loading && app.wallpapers.results.is_empty() {
                let (box_rect, _) = ui.allocate_exact_size(vec2(width, grid_height), Sense::hover());
                let rows = ((grid_height + gap) / (cell_h + gap)).floor().max(1.0) as usize;
                ui.scope_builder(UiBuilder::new().max_rect(box_rect), |ui| {
                    ui.set_clip_rect(box_rect);
                    for i in 0..(rows * cols) {
                        let col = (i % cols) as f32;
                        let row = (i / cols) as f32;
                        let rect = Rect::from_min_size(
                            pos2(box_rect.left() + col * (cell_w + gap), box_rect.top() + row * (cell_h + gap)),
                            vec2(cell_w, cell_h),
                        );
                        skeleton_tile(ui, rect, 12.0, i);
                    }
                });
            } else if let Some(err) = &app.wallpapers.error
                && app.wallpapers.results.is_empty()
            {
                let (box_rect, _) = ui.allocate_exact_size(vec2(width, grid_height), Sense::hover());
                label(ui, box_rect.center(), Align2::CENTER_CENTER, err, sans(13.0), MUTED, width - 32.0);
            } else if app.wallpapers.results.is_empty() {
                let (box_rect, _) = ui.allocate_exact_size(vec2(width, grid_height), Sense::hover());
                label(
                    ui,
                    box_rect.center(),
                    Align2::CENTER_CENTER,
                    "No wallpapers found. Try another keyword or genre.",
                    sans(13.0),
                    MUTED,
                    width - 32.0,
                );
            } else {
                let scrolled = smooth_scroll(
                    ui,
                    Id::new("smooth-wp-grid"),
                    egui::ScrollArea::vertical().id_salt("wp-grid").max_height(grid_height),
                    |ui| {
                        let hits = app.wallpapers.results.clone();
                        grid(ui, hits.len(), cols, vec2(cell_w, cell_h), vec2(gap, gap), |ui, index, cell| {
                            let hit = &hits[index];
                            let is_active = matches!(app.saved.backdrop, Backdrop::Image(_))
                                && app.saved.active_wallpaper_id.as_deref() == Some(hit.id.as_str());
                            let resp = ui.interact(cell, Id::new(("wp-tile", &hit.id)), Sense::click());
                            let hover = hover_of(ui, &resp);
                            if let Some(texture) = app.wallpapers.thumbs.get(&hit.id) {
                                let uv = cover_uv(texture.size_vec2(), cell.size());
                                egui::Image::from_texture((texture.id(), cell.size()))
                                    .uv(uv)
                                    .corner_radius(12.0)
                                    .paint_at(ui, cell);
                            } else {
                                skeleton_tile(ui, cell, 12.0, index);
                            }
                            if app.wallpapers.applying.as_deref() == Some(hit.id.as_str()) {
                                ui.painter().rect_filled(cell, 12.0, shade(0.55));
                                egui::Spinner::new()
                                    .color(ACCENT)
                                    .paint_at(ui, Rect::from_center_size(cell.center(), Vec2::splat(24.0)));
                            } else if hover > 0.01 {
                                ui.painter().rect_filled(cell, 12.0, shade(0.28 * hover));
                                let badge = Rect::from_min_size(pos2(cell.left() + 8.0, cell.bottom() - 28.0), vec2(84.0, 20.0));
                                ui.painter().rect_filled(badge, 10.0, shade(0.68 * hover));
                                label(
                                    ui,
                                    badge.center(),
                                    Align2::CENTER_CENTER,
                                    &hit.resolution,
                                    medium(11.0),
                                    TEXT.gamma_multiply(hover),
                                    badge.width() - 8.0,
                                );
                            }
                            if is_active {
                                let tag = Rect::from_min_size(pos2(cell.right() - 72.0, cell.top() + 8.0), vec2(64.0, 20.0));
                                ui.painter().rect_filled(tag, 10.0, ACCENT);
                                ui.painter().text(
                                    pos2(tag.left() + 12.0, tag.center().y),
                                    Align2::CENTER_CENTER,
                                    icon::CHECK,
                                    solid(10.0),
                                    ON_ACCENT,
                                );
                                ui.painter().text(
                                    pos2(tag.left() + 22.0, tag.center().y),
                                    Align2::LEFT_CENTER,
                                    "Active",
                                    bold(10.5),
                                    ON_ACCENT,
                                );
                            }
                            ui.painter().rect_stroke(
                                cell,
                                12.0,
                                Stroke::new(
                                    if is_active {
                                        2.0
                                    } else if hover > 0.01 {
                                        1.5
                                    } else {
                                        1.0
                                    },
                                    if is_active {
                                        ACCENT
                                    } else {
                                        veil(0.12).lerp_to_gamma(ACCENT, hover)
                                    },
                                ),
                                StrokeKind::Inside,
                            );
                            if resp.clicked() && app.wallpapers.applying.is_none() {
                                out.push(Action::ApplyWallpaper(hit.clone()));
                            }
                        });
                        if app.wallpapers.loading {
                            ui.add_space(gap);
                            let (more_rect, _) = ui.allocate_exact_size(vec2(width - 10.0, cell_h), Sense::hover());
                            for i in 0..cols {
                                let rect = Rect::from_min_size(
                                    pos2(more_rect.left() + i as f32 * (cell_w + gap), more_rect.top()),
                                    vec2(cell_w, cell_h),
                                );
                                skeleton_tile(ui, rect, 12.0, i + 10);
                            }
                        }
                    },
                );
                let max_scroll = (scrolled.content_size.y - scrolled.inner_rect.height()).max(0.0);
                if !app.wallpapers.loading
                    && app.wallpapers.page < app.wallpapers.last_page
                    && app.wallpapers.results.len() >= 12
                    && max_scroll > 0.0
                    && scrolled.state.offset.y >= max_scroll - 120.0
                {
                    trigger = Some((
                        app.wallpapers.query.clone(),
                        app.wallpapers.active_categories,
                        app.wallpapers.active_genre,
                        app.wallpapers.page + 1,
                    ));
                }
            }

            ui.add_space(10.0);
            let (foot, _) = ui.allocate_exact_size(vec2(width, 22.0), Sense::hover());
            let page_text = if app.wallpapers.loading && app.wallpapers.results.is_empty() {
                "Loading wallpapers…".to_owned()
            } else {
                let tail = if app.wallpapers.page < app.wallpapers.last_page {
                    "Scroll down to load more"
                } else {
                    "End of results"
                };
                format!("{} wallpapers loaded · {} · SFW via Wallhaven", app.wallpapers.results.len(), tail)
            };
            label(ui, foot.left_center(), Align2::LEFT_CENTER, &page_text, sans(12.0), FAINT, width);
        });
    if let Some((query, categories, genre, page)) = trigger {
        if page <= 1 {
            ctx.data_mut(|data| data.remove_temp::<SmoothScroll>(Id::new("smooth-wp-grid")));
        }
        out.push(Action::SearchWallpapers {
            query,
            categories,
            genre,
            page,
        });
    }
    if closed || modal.should_close() {
        out.push(Action::CloseWallpaperSearch);
    }
}

fn sign_in_dialog(app: &mut App, ctx: &egui::Context, out: &mut Vec<Action>) {
    let modal_fill = glass_modal_fill(app, ctx);
    let Some(sign_in) = &mut app.sign_in else { return };
    let browser_label = sign_in
        .browsers
        .get(sign_in.chosen)
        .map(|browser| format!("Continue with {}", browser.name))
        .unwrap_or_else(|| "Continue in browser".to_owned());
    let has_other_browsers = sign_in.browsers.len() > 1;
    let manual_id = Id::new("sign-in-manual-open");
    let mut show_manual = ctx.data(|data| data.get_temp::<bool>(manual_id).unwrap_or(false));
    let frame = Frame::new()
        .fill(modal_fill)
        .stroke(Stroke::new(1.0, veil(0.18)))
        .corner_radius(20)
        .shadow(Shadow {
            offset: [0, 16],
            blur: 40,
            spread: 0,
            color: Color32::from_rgba_unmultiplied(0, 0, 0, 195),
        })
        .inner_margin(Margin::same(28));
    let modal = egui::Modal::new(Id::new("sign-in-dialog"))
        .frame(frame)
        .backdrop_color(glass(16, 16, 20, 112))
        .show(ctx, |ui| {
            ui.set_width(436.0);
            let width = ui.available_width();
            let (head, _) = ui.allocate_exact_size(vec2(width, 40.0), Sense::hover());
            ui.painter()
                .text(head.left_center(), Align2::LEFT_CENTER, "Sign in", display(34.0), TEXT);
            let slot = Rect::from_center_size(pos2(head.right() - 16.0, head.center().y), Vec2::splat(32.0));
            let closed = icon_button(ui, slot, Id::new("sign-in-close"), icon::X, glyph(16.0), MUTED, "Close").clicked();
            ui.add_space(6.0);
            paragraph(
                ui,
                "Sync your YouTube Music feed and playlists without pasting cookies.",
                sans(13.5),
                MUTED,
                2,
            );
            ui.add_space(20.0);

            let (row, _) = ui.allocate_exact_size(vec2(width, 42.0), Sense::hover());
            if pill(ui, row.min, Id::new("sign-in-browser"), icon::GLOBE, &browser_label, true).clicked() && !sign_in.busy {
                out.push(Action::BrowserSignIn);
            }
            ui.add_space(10.0);
            paragraph(
                ui,
                "Opens your real browser window on accounts.google.com. Dropfast never sees your password, and the window closes automatically once signed in.",
                sans(12.5),
                FAINT,
                3,
            );

            if has_other_browsers {
                ui.add_space(10.0);
                let (pick_row, pick_resp) = ui.allocate_exact_size(vec2(width, 24.0), Sense::click());
                let hover = hover_of(ui, &pick_resp);
                label(
                    ui,
                    pick_row.left_center(),
                    Align2::LEFT_CENTER,
                    "Choose another browser",
                    medium(12.5),
                    MUTED.lerp_to_gamma(TEXT, hover),
                    width,
                );
                if pick_resp.clicked() && !sign_in.busy {
                    sign_in.picking = true;
                }
            }

            if !sign_in.status.is_empty() {
                ui.add_space(14.0);
                let indent = if sign_in.busy { 26.0 } else { 0.0 };
                let status = fit(ui, &sign_in.status, medium(13.0), TEXT, width - indent, 3);
                let (row, _) = ui.allocate_exact_size(vec2(width, status.size().y.max(18.0)), Sense::hover());
                if sign_in.busy {
                    egui::Spinner::new()
                        .color(ACCENT)
                        .paint_at(ui, Rect::from_min_size(row.min + vec2(0.0, 1.0), Vec2::splat(16.0)));
                }
                ui.painter().galley(row.min + vec2(indent, 0.0), status, TEXT);
            }

            ui.add_space(16.0);
            let (div, _) = ui.allocate_exact_size(vec2(width, 8.0), Sense::hover());
            ui.painter().hline(div.x_range(), div.center().y, Stroke::new(1.0, veil(0.09)));

            let (toggle_rect, toggle_resp) = ui.allocate_exact_size(vec2(width, 28.0), Sense::click());
            let toggle_hover = hover_of(ui, &toggle_resp);
            let caret = if show_manual { icon::CARET_DOWN } else { icon::CARET_RIGHT };
            ui.painter().text(
                pos2(toggle_rect.left() + 8.0, toggle_rect.center().y),
                Align2::CENTER_CENTER,
                caret,
                glyph(12.0),
                MUTED.lerp_to_gamma(TEXT, toggle_hover),
            );
            label(
                ui,
                pos2(toggle_rect.left() + 20.0, toggle_rect.center().y),
                Align2::LEFT_CENTER,
                "Manual cookie (advanced)",
                medium(12.0),
                MUTED.lerp_to_gamma(TEXT, toggle_hover),
                width - 24.0,
            );
            if toggle_resp.clicked() {
                show_manual = !show_manual;
                ctx.data_mut(|data| data.insert_temp(manual_id, show_manual));
            }

            if show_manual {
                ui.add_space(8.0);
                paragraph(
                    ui,
                    "Only needed if browser sign-in fails: F12 -> Network -> copy Cookie header from music.youtube.com.",
                    sans(12.0),
                    FAINT,
                    2,
                );
                ui.add_space(8.0);
                let background = ui.painter().add(Shape::Noop);
                let field = egui::ScrollArea::vertical().max_height(66.0).auto_shrink(false).show(ui, |ui| {
                    let edit = egui::TextEdit::multiline(&mut sign_in.cookie)
                        .frame(false)
                        .margin(Margin::same(10))
                        .desired_width(f32::INFINITY)
                        .desired_rows(2)
                        .font(FontId::monospace(11.5))
                        .text_color(TEXT)
                        .hint_text(RichText::new("SID=...; SAPISID=...; LOGIN_INFO=...").color(FAINT));
                    ui.add(edit);
                });
                ui.painter().set(
                    background,
                    RectShape::new(field.inner_rect, 10.0, veil(0.06), Stroke::new(1.0, veil(0.10)), StrokeKind::Inside),
                );
                ui.add_space(10.0);
                let (row, _) = ui.allocate_exact_size(vec2(width, 38.0), Sense::hover());
                if pill(
                    ui,
                    row.min,
                    Id::new("sign-in-cookie"),
                    icon::CLIPBOARD_TEXT,
                    "Use this cookie",
                    false,
                )
                .clicked()
                    && !sign_in.busy
                {
                    out.push(Action::CookieSignIn);
                }
            }

            ui.add_space(14.0);
            paragraph(ui, crate::auth::SESSION_KEPT, sans(11.5), FAINT, 2);
            ui.add_space(8.0);
            closed
        });
    if modal.inner || modal.should_close() {
        out.push(Action::CloseSignIn);
    }
    browser_picker(app, ctx, out);
}

fn browser_picker(app: &App, ctx: &egui::Context, out: &mut Vec<Action>) {
    let Some(sign_in) = app.sign_in.as_ref().filter(|sign_in| sign_in.picking) else {
        return;
    };
    let frame = Frame::new()
        .fill(glass_modal_fill(app, ctx))
        .stroke(Stroke::new(1.0, GLASS_RIM))
        .corner_radius(18)
        .inner_margin(Margin::same(26));
    let modal = egui::Modal::new(Id::new("browser-picker"))
        .frame(frame)
        .backdrop_color(glass(16, 16, 20, 104))
        .show(ctx, |ui| {
            ui.set_width(340.0);
            let width = ui.available_width();
            let (head, _) = ui.allocate_exact_size(vec2(width, 40.0), Sense::hover());
            ui.painter()
                .text(head.left_center(), Align2::LEFT_CENTER, "Choose a browser", display(30.0), TEXT);
            let slot = Rect::from_center_size(pos2(head.right() - 16.0, head.center().y), Vec2::splat(34.0));
            let closed = icon_button(ui, slot, Id::new("browser-picker-close"), icon::X, glyph(16.0), MUTED, "Close").clicked();
            ui.add_space(16.0);
            for (index, browser) in sign_in.browsers.iter().enumerate() {
                let (row, _) = ui.allocate_exact_size(vec2(width, 56.0), Sense::hover());
                let last_used = browser.name == app.saved.browser;
                if browser_tile(ui, row.min, width, browser.name, last_used).clicked() {
                    out.push(Action::PickBrowser(index));
                }
                ui.add_space(8.0);
            }
            closed
        });
    if modal.inner || modal.should_close() {
        out.push(Action::ClosePicker);
    }
}

fn browser_tile(ui: &Ui, at: Pos2, width: f32, name: &str, last_used: bool) -> Response {
    let rect = Rect::from_min_size(at, vec2(width, 56.0));
    let response = ui.interact(rect, Id::new(("browser-tile", name)), Sense::click());
    let hover = hover_of(ui, &response);
    let body = if response.is_pointer_button_down_on() {
        rect.shrink(1.0)
    } else {
        rect
    };
    ui.painter().rect_filled(body, 14.0, veil(0.06 + 0.06 * hover));
    let logo = Rect::from_center_size(pos2(rect.left() + 32.0, rect.center().y), Vec2::splat(28.0));
    browser_logo(ui, name, logo, TEXT);
    label(
        ui,
        pos2(rect.left() + 62.0, rect.center().y),
        Align2::LEFT_CENTER,
        name,
        medium(14.5),
        TEXT,
        width - 170.0,
    );
    if last_used {
        label(
            ui,
            pos2(rect.right() - 18.0, rect.center().y),
            Align2::RIGHT_CENTER,
            "Last used",
            sans(12.0),
            MUTED,
            90.0,
        );
    }
    describe(&response, name);
    response
}

fn logo_bytes(name: &str) -> Option<&'static [u8]> {
    Some(match name {
        "Chrome" => include_bytes!("../assets/browsers/chrome.png"),
        "Brave" | "Brave Origin" => include_bytes!("../assets/browsers/brave.png"),
        "Opera GX" => include_bytes!("../assets/browsers/operagx.png"),
        "Firefox" => include_bytes!("../assets/browsers/firefox.png"),
        "LibreWolf" => include_bytes!("../assets/browsers/librewolf.png"),
        "Zen" => include_bytes!("../assets/browsers/zen.png"),
        "Floorp" => include_bytes!("../assets/browsers/floorp.png"),
        _ => return None,
    })
}

fn browser_logo(ui: &Ui, name: &str, rect: Rect, ink: Color32) {
    let key = Id::new(("browser-logo", name));
    let cached = ui.ctx().data(|data| data.get_temp::<egui::TextureHandle>(key));
    let texture = cached.or_else(|| {
        let decoded = image::load_from_memory(logo_bytes(name)?).ok()?.to_rgba8();
        let size = [decoded.width() as usize, decoded.height() as usize];
        let handle = ui.ctx().load_texture(
            name,
            egui::ColorImage::from_rgba_unmultiplied(size, decoded.as_raw()),
            egui::TextureOptions::LINEAR,
        );
        ui.ctx().data_mut(|data| data.insert_temp(key, handle.clone()));
        Some(handle)
    });
    match texture {
        Some(texture) => egui::Image::from_texture((texture.id(), rect.size())).tint(ink).paint_at(ui, rect),
        None => drop(
            ui.painter()
                .text(rect.center(), Align2::CENTER_CENTER, icon::GLOBE, solid(24.0), ink),
        ),
    }
}

fn queue_panel(app: &App, ui: &mut Ui, resizable: bool, out: &mut Vec<Action>) {
    let area = ui.max_rect();
    queue_contents(app, ui, if resizable { PANEL } else { BASE }, out);
    let collapse_slot = Rect::from_center_size(pos2(area.right() - 28.0, area.top() + 26.0), Vec2::splat(30.0));
    if panel_toggle(
        ui,
        collapse_slot,
        Id::new("queue-collapse"),
        icon::CARET_LINE_RIGHT,
        "Hide now playing panel",
    )
    .clicked()
    {
        out.push(Action::ToggleQueue);
    }
}

fn queue_contents(app: &App, ui: &mut Ui, _floor: Color32, out: &mut Vec<Action>) {
    let area = ui.max_rect();
    let unclipped = ui.painter().with_clip_rect(ui.ctx().content_rect());
    glass_pane(&unclipped, area, ISLAND_RADIUS, GLASS_PANEL, 0.0);
    let Some(item) = app.now_playing() else {
        Frame::new().inner_margin(Margin::same(20)).show(ui, |ui| {
            ui.set_width(ui.available_width());
            message(
                ui,
                icon::VINYL_RECORD,
                "Nothing playing",
                "Pick a song and the queue lines up here.",
            );
        });
        return;
    };
    let show_lyrics = app.saved.lyrics_open;
    let header = Margin {
        left: 18,
        right: 18,
        top: 16,
        bottom: 0,
    };
    Frame::new().inner_margin(header).show(ui, |ui| {
        ui.set_width(ui.available_width());
        eyebrow(ui, "Now playing", 0.0);
        let (switch_row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 34.0), Sense::hover());
        ui.painter().rect_filled(switch_row, 17.0, glass(255, 255, 255, 16));
        ui.painter()
            .rect_stroke(switch_row, 17.0, Stroke::new(1.0, veil(0.14)), StrokeKind::Inside);
        let half = switch_row.width() * 0.5;
        for (idx, (label_text, is_lyrics)) in [("Queue", false), ("Lyrics", true)].into_iter().enumerate() {
            let active = show_lyrics == is_lyrics;
            let seg = Rect::from_min_size(
                pos2(switch_row.left() + idx as f32 * half, switch_row.top()),
                vec2(half, switch_row.height()),
            )
            .shrink(3.0);
            let resp = ui.interact(seg, Id::new(("deck-tab", label_text)), Sense::click());
            let hover = hover_of(ui, &resp);
            if active {
                ui.painter().rect_filled(seg, 14.0, glass(255, 255, 255, 42));
                ui.painter()
                    .rect_stroke(seg, 14.0, Stroke::new(1.0, veil(0.28)), StrokeKind::Inside);
            } else if hover > 0.01 {
                ui.painter().rect_filled(seg, 14.0, veil(0.06 * hover));
            }
            let galley = fit(
                ui,
                label_text,
                if active { bold(12.5) } else { medium(12.5) },
                if active { TEXT } else { MUTED.lerp_to_gamma(TEXT, hover) },
                half - 12.0,
                1,
            );
            centered_galley(ui, seg, galley, if active { TEXT } else { MUTED });
            describe(&resp, label_text);
            if resp.clicked() {
                out.push(Action::ShowLyrics(is_lyrics));
            }
        }
        if !show_lyrics {
            let (ease, _) = track_transition(ui.ctx(), &item.video_id, app.saved.covers.of(item), 0.40);
            ui.add_space(16.0);
            let side = (ui.available_width() - 40.0).clamp(112.0, 196.0);
            let (head, cover) = ui.allocate_exact_size(vec2(ui.available_width(), side), Sense::click());
            let art_scale = 0.90 + 0.10 * ease;
            let art = Rect::from_center_size(head.center() + vec2(0.0, 8.0 * (1.0 - ease)), Vec2::splat(side * art_scale));
            ui.painter().add(
                Shadow {
                    offset: [0, 10],
                    blur: 24,
                    spread: 0,
                    color: shade(0.42 * ease),
                }
                .as_shape(art, 14.0),
            );
            let old_op = ui.opacity();
            ui.set_opacity(old_op * ease);
            artwork(ui, &app.art, app.saved.covers.of(item), art, 14.0);
            ui.set_opacity(old_op);
            ui.painter()
                .rect_stroke(art, 14.0, Stroke::new(1.0, veil(0.16 * ease)), StrokeKind::Inside);
            let lift = hover_of(ui, &cover);
            ui.painter().rect_filled(art, 14.0, shade(0.42 * lift));
            ui.painter().text(
                art.center(),
                Align2::CENTER_CENTER,
                icon::ARROWS_OUT_SIMPLE,
                glyph(22.0),
                TEXT.gamma_multiply(lift),
            );
            describe(&cover, "Expand now playing");
            if cover.clicked() {
                out.push(Action::Expand(true));
            }
            ui.add_space(12.0);
            let w = ui.available_width();
            let title = fit(ui, &item.title, display(24.0), TEXT, w, 1);
            let (t_row, _) = ui.allocate_exact_size(vec2(w, title.size().y), Sense::hover());
            centered_galley(ui, t_row.translate(vec2(0.0, 6.0 * (1.0 - ease))), title, TEXT.gamma_multiply(ease));
            let sub = fit(ui, &item.subtitle, sans(12.5), MUTED, w, 1);
            let (s_row, _) = ui.allocate_exact_size(vec2(w, sub.size().y + 4.0), Sense::hover());
            centered_galley(ui, s_row.translate(vec2(0.0, 6.0 * (1.0 - ease))), sub, MUTED.gamma_multiply(ease));
        }
    });
    ui.add_space(14.0);
    let rows = Margin {
        left: 18,
        right: 18,
        top: 0,
        bottom: 22,
    };
    smooth_scroll(
        ui,
        Id::new(("smooth-queue", show_lyrics)),
        egui::ScrollArea::vertical().id_salt(("queue-deck", show_lyrics)).auto_shrink(false),
        |ui| {
            Frame::new().inner_margin(rows).show(ui, |ui| {
                ui.set_width(ui.available_width());
                if show_lyrics {
                    lyrics_view(app, ui, out);
                } else {
                    queue_rows(app, ui, true, out);
                }
            });
        },
    );
}

fn tab(ui: &Ui, at: Pos2, text: &str, active: bool) -> Response {
    let galley = fit(ui, text, display(23.0), TEXT, 160.0, 1);
    let rect = Rect::from_min_size(at, vec2(galley.size().x + 24.0, 36.0));
    let response = ui.interact(rect, Id::new(("tab", text)), Sense::click());
    let hover = hover_of(ui, &response);
    ui.painter().rect_filled(rect, ROW_RADIUS, veil(0.06 * hover));
    let ink = if active { TEXT } else { MUTED.lerp_to_gamma(TEXT, hover) };
    centered_galley(ui, rect, galley, ink);
    if active {
        let line = Rect::from_min_max(rect.left_bottom() + vec2(12.0, -2.0), rect.right_bottom() - vec2(12.0, 0.0));
        ui.painter().rect_filled(line, 1.0, ACCENT);
    }
    describe(&response, text);
    response
}

fn lyric_heights_key(track: Option<&str>, width: i32, romanized: bool, translated_into: Option<&str>, lines: usize) -> Id {
    Id::new(("lyrics-heights", track, width, romanized, translated_into, lines))
}

fn hsv_editorial(hue: f32, sat: f32, value: f32) -> Color32 {
    let h = (hue.rem_euclid(360.0)) / 360.0;
    let s = if (78.0..=168.0).contains(&(h * 360.0)) {
        sat.min(0.18)
    } else {
        sat.clamp(0.10, 0.34)
    };
    Color32::from(Hsva::new(h, s, value.clamp(0.88, 1.0), 1.0))
}

fn art_vibe_palette(tint: Color32) -> Option<[Color32; 4]> {
    let hsv = Hsva::from(tint);
    if hsv.s < 0.08 || hsv.v < 0.14 {
        return None;
    }
    let hue = hsv.h * 360.0;
    Some([
        hsv_editorial(hue, 0.30, 1.0),
        hsv_editorial(hue + 28.0, 0.24, 0.98),
        hsv_editorial(hue - 24.0, 0.14, 0.99),
        hsv_editorial(hue + 180.0, 0.16, 0.98),
    ])
}

fn song_vibe_palette(item: Option<&Item>, cover_tint: Option<Color32>) -> [Color32; 4] {
    if let Some(palette) = cover_tint.and_then(art_vibe_palette) {
        return palette;
    }
    let text = item
        .map(|it| format!("{} {}", it.title, it.subtitle).to_ascii_lowercase())
        .unwrap_or_default();
    let has = |words: &[&str]| words.iter().any(|w| text.contains(w));
    if has(&["shade", "night", "dark", "rain", "blue", "sad", "moon", "midnight", "alone", "cry", "cold"]) {
        [rgb(0xB4C6FF), rgb(0xE3DCFF), rgb(0xF2F5FA), rgb(0xC2E2F0)]
    } else if has(&["love", "rose", "heart", "pink", "crush", "kiss", "sweet", "darling", "baby", "valentine"]) {
        [rgb(0xFFB8CC), rgb(0xFFDFC7), rgb(0xFFF2F6), rgb(0xDDC8FF)]
    } else if has(&["golden", "sun", "summer", "fire", "warm", "orange", "happy", "bright", "dance", "party"]) {
        [rgb(0xFFDC96), rgb(0xFFC8B0), rgb(0xFFF7EC), rgb(0xD8DDF0)]
    } else if has(&["chill", "lofi", "green", "forest", "mint", "ocean", "wave", "calm", "sleep", "breeze"]) {
        [rgb(0xC4E0DE), rgb(0xDDE6F5), rgb(0xF4F7F6), rgb(0xEBDFCC)]
    } else if has(&["phonk", "bass", "drift", "blood", "hell", "rage", "hard", "red"]) {
        [rgb(0xFFB0AC), rgb(0xFFD8C8), rgb(0xF6F2F2), rgb(0xCBD4EC)]
    } else {
        [rgb(0xC8D2F2), rgb(0xE6DCF4), rgb(0xF5F4F2), rgb(0xEBDCCB)]
    }
}

fn paint_feathered_galley(
    painter: &egui::Painter,
    outer_clip: Rect,
    origin: Pos2,
    galley: &Arc<Galley>,
    color: Color32,
    progress: f32,
    edge_fade: f32,
) {
    let feather = 20.0_f32;
    let total_w: f32 = galley.rows.iter().map(|row| row.size.x.max(1.0)).sum::<f32>().max(1.0);
    let mut target_px = (total_w + feather) * progress.clamp(0.0, 1.0);
    for row in &galley.rows {
        let row_w = row.size.x.max(1.0);
        let fill_w = target_px.clamp(0.0, row_w + feather);
        if fill_w > 0.5 {
            let row_top = origin.y + row.rect().min.y - 2.0;
            let row_h = row.rect().height() + 4.0;
            let row_left = origin.x + row.rect().min.x - 1.0;
            let solid_end = (fill_w - feather).clamp(0.0, row_w + 2.0);
            if solid_end > 0.5 {
                let solid_rect = Rect::from_min_size(pos2(row_left, row_top), vec2(solid_end, row_h));
                painter
                    .with_clip_rect(outer_clip.intersect(solid_rect))
                    .galley_with_override_text_color(origin, galley.clone(), color.gamma_multiply(edge_fade));
            }
            for (step, alpha) in [(0.0, 0.86), (5.0, 0.66), (10.0, 0.46), (15.0, 0.24)] {
                let x0 = (fill_w - feather + step).max(0.0);
                let x1 = (x0 + 5.0).min(row_w + 2.0);
                if x1 > x0 + 0.2 && x0 < row_w + 2.0 {
                    let band = Rect::from_min_size(pos2(row_left + x0, row_top), vec2(x1 - x0, row_h));
                    painter
                        .with_clip_rect(outer_clip.intersect(band))
                        .galley_with_override_text_color(origin, galley.clone(), color.gamma_multiply(alpha * edge_fade));
                }
            }
        }
        target_px -= row_w;
        if target_px <= 0.0 {
            break;
        }
    }
}

fn lyrics_view(app: &App, ui: &mut Ui, out: &mut Vec<Action>) {
    if app.quiz_hiding_track() {
        message(
            ui,
            icon::LOCK_KEY,
            "Hidden during quiz",
            "Answer the current round to reveal lyrics.",
        );
        return;
    }
    let current_item = app.now_playing();
    let current_id = current_item.map(|item| item.video_id.as_str());
    let cover_tint = current_item.and_then(|item| app.art.get(ui.ctx(), app.saved.covers.of(item), 1.0).map(|picture| picture.tint));
    let palette = song_vibe_palette(current_item, cover_tint);
    let matched = app.lyrics.as_ref().filter(|(id, _)| Some(id.as_str()) == current_id);
    let lyrics = match matched.map(|(_, words)| words) {
        Some(Words::Ready(lyrics)) => lyrics,
        Some(Words::Missing) => {
            message(
                ui,
                icon::SUBTITLES,
                "No lyrics for this song",
                "YouTube Music and lrclib do not have them yet.",
            );
            return;
        }
        Some(Words::Failed) => {
            message(ui, icon::WARNING_CIRCLE, "Lyrics did not load", "Open this tab again to retry.");
            return;
        }
        Some(Words::Loading) | None => {
            let pulse = veil(0.05 + 0.025 * (ui.input(|input| input.time) * 3.2).sin() as f32);
            if ui.input(|input| input.focused) {
                ui.ctx().request_repaint_after(Duration::from_millis(100));
            }
            for share in [0.7, 0.9, 0.55, 0.8, 0.65, 0.4] {
                let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
                let bar = Rect::from_min_size(row.min + vec2(0.0, 10.0), vec2(row.width() * share, 20.0));
                ui.painter().rect_filled(bar, 6.0, pulse);
            }
            return;
        }
    };
    let position = app.player.position_ms();
    let sung = lyrics
        .synced
        .then(|| lyrics.lines.iter().rposition(|(start, _)| *start <= position))
        .flatten();
    let follow = Id::new("lyrics-follow");
    let moved = ui.data(|data| data.get_temp::<Option<usize>>(follow)) != Some(sung);
    ui.data_mut(|data| data.insert_temp(follow, sung));
    let width = ui.available_width();
    let track_key = Id::new(app.lyrics.as_ref().map(|(track, _)| track.as_str()));
    let manual_id = Id::new("lyrics-manual");
    let view = ui
        .data(|data| data.get_temp::<Rect>(Id::new("lyrics-body")))
        .unwrap_or_else(|| ui.clip_rect());
    let scrolling = ui.rect_contains_pointer(view) && ui.input(|input| input.raw_scroll_delta.y != 0.0);
    let on_scrollbar = ui.input(|input| {
        input.pointer.primary_down()
            && input
                .pointer
                .interact_pos()
                .is_some_and(|at| view.contains(at) && at.x > view.right() - 16.0)
    });
    if (scrolling || on_scrollbar) && lyrics.synced {
        ui.data_mut(|data| data.insert_temp(manual_id, Some(track_key)));
    }
    let manual = ui.data(|data| data.get_temp::<Option<Id>>(manual_id)) == Some(Some(track_key));
    let romanized = app.saved.lyrics_romanized;
    if lyrics.romanized.iter().any(Option::is_some) && switch_row(ui, vec2(width, 38.0), icon::TRANSLATE, "Show romanization", romanized) {
        out.push(Action::RomanizeLyrics(!romanized));
    }
    let (language, translations): (Option<&str>, Option<&Vec<Option<String>>>) = (None, None);
    let sense = if lyrics.synced { Sense::click() } else { Sense::hover() };
    let heights_key = lyric_heights_key(
        app.lyrics.as_ref().map(|(track, _)| track.as_str()),
        width as i32,
        romanized,
        language,
        lyrics.lines.len(),
    );
    let known: Option<Vec<f32>> = ui.data(|data| data.get_temp(heights_key));
    let mut measured = Vec::with_capacity(lyrics.lines.len());
    for (index, (start, line)) in lyrics.lines.iter().enumerate() {
        if line.is_empty() {
            ui.add_space(18.0);
            measured.push(0.0);
            continue;
        }
        let current = sung == Some(index);
        let lead_tone = palette[index % palette.len()];
        let tail_tone = palette[(index + 1) % palette.len()];
        let layout = |ui: &Ui, is_active: bool| {
            let text_w = (width - 24.0).max(40.0);
            let words: Vec<&str> = line.split_whitespace().collect();
            let (galley, tail_galley, lead_ratio) = if is_active && lyrics.synced {
                match index % 4 {
                    0 if words.len() >= 3 => {
                        let lead_text = words[..words.len() - 1].join(" ").to_uppercase();
                        let tail_text = words[words.len() - 1].to_lowercase();
                        let lg = fit(ui, &lead_text, display(33.0), lead_tone, text_w, 4);
                        let tg = fit(ui, &tail_text, bold(24.0), tail_tone, text_w, 2);
                        let ratio = (words.len() - 1) as f32 / words.len() as f32;
                        (lg, Some(tg), ratio)
                    }
                    1 => (fit(ui, line, medium(22.0), lead_tone, text_w, 4), None, 1.0),
                    2 => (fit(ui, line, bold(21.5), tail_tone, text_w, 4), None, 1.0),
                    _ => (fit(ui, &line.to_uppercase(), display(32.0), lead_tone, text_w, 4), None, 1.0),
                }
            } else {
                let inactive_font = if lyrics.synced { medium(15.5) } else { medium(17.5) };
                (fit(ui, line, inactive_font, TEXT, text_w, 4), None, 1.0)
            };
            let reading = lyrics
                .romanized
                .get(index)
                .and_then(Option::as_deref)
                .filter(|_| romanized)
                .map(|reading| fit(ui, reading, sans(14.0), TEXT, text_w, 3));
            let meaning = translations
                .and_then(|lines| lines.get(index))
                .and_then(Option::as_deref)
                .map(|meaning| fit(ui, meaning, sans(14.0), TEXT, text_w, 3));
            let tail_h = tail_galley.as_ref().map_or(0.0, |tg| tg.size().y + 1.0);
            let height = galley.size().y
                + tail_h
                + reading.as_ref().map_or(0.0, |reading| reading.size().y + 2.0)
                + meaning.as_ref().map_or(0.0, |meaning| meaning.size().y + 2.0)
                + if is_active && lyrics.synced { 22.0 } else { 14.0 };
            (galley, tail_galley, lead_ratio, reading, meaning, height)
        };
        let remembered = (!current).then(|| known.as_ref().and_then(|heights| heights.get(index)).copied()).flatten();
        let (rect, response, parts) = match remembered {
            Some(height) => {
                let (rect, response) = ui.allocate_exact_size(vec2(width, height), sense);
                let parts = ui.is_rect_visible(rect).then(|| layout(ui, false));
                (rect, response, parts)
            }
            None => {
                let parts = layout(ui, current);
                let (rect, response) = ui.allocate_exact_size(vec2(width, parts.5), sense);
                (rect, response, Some(parts))
            }
        };
        if !current {
            measured.push(rect.height());
        } else {
            measured.push(known.as_ref().and_then(|h| h.get(index)).copied().unwrap_or(rect.height()));
        }
        if current && moved && !manual {
            let lower = Rect::from_min_max(rect.min, pos2(rect.max.x, rect.max.y + view.height() * 0.24));
            ui.scroll_to_rect(lower, Some(Align::Center));
        }
        let Some((galley, tail_galley, lead_ratio, reading, meaning, _)) = parts else { continue };
        let tail_height = tail_galley.as_ref().map_or(0.0, |tg| tg.size().y + 1.0);
        let line_height = galley.size().y + tail_height;
        let reading_height = reading.as_ref().map_or(0.0, |reading| reading.size().y + 2.0);
        let lit = ui
            .ctx()
            .animate_bool_with_time(response.id.with("lit"), current || !lyrics.synced, 0.28);
        let hover = hover_of(ui, &response);
        let edge = ((rect.center().y - view.top()) / LYRIC_FADE).min((view.bottom() - rect.center().y) / LYRIC_FADE);
        let edge_fade = edge.clamp(0.0, 1.0);
        let depth = match sung.filter(|_| lyrics.synced) {
            Some(active_idx) => match index.abs_diff(active_idx) {
                0 => 1.0,
                1 => 0.54,
                2 => 0.30,
                _ => 0.16,
            },
            None => 0.86,
        };
        let shift_x = 4.0 * lit + 3.0 * hover * (1.0 - lit);
        let pill_rect = rect.shrink2(vec2(2.0, 2.0));
        let active_tone = if index % 4 == 2 { tail_tone } else { lead_tone };
        if hover > 0.01 && !current {
            ui.painter().rect_filled(pill_rect, 10.0, veil(0.04 * hover * edge_fade));
        } else if lit > 0.01 && lyrics.synced {
            ui.painter()
                .rect_filled(pill_rect, 12.0, active_tone.gamma_multiply(0.075 * lit * edge_fade));
        }
        let text_origin = rect.min + vec2(shift_x + 8.0, if current && lyrics.synced { 10.0 } else { 7.0 });
        let base_alpha = (depth + (1.0 - depth) * lit.max(0.45 * hover)) * edge_fade;
        if current && lyrics.synced {
            let next_start = lyrics.lines.get(index + 1).map_or(start.saturating_add(4500), |(t, _)| *t);
            let span = next_start.saturating_sub(*start).max(500) as f32;
            let progress = ((position.saturating_sub(*start)) as f32 / span).clamp(0.0, 1.0);
            let outer_clip = ui.clip_rect().intersect(rect.expand2(vec2(4.0, 4.0)));
            let lead_dim = active_tone.gamma_multiply(0.34 * edge_fade);
            ui.painter().galley_with_override_text_color(text_origin, galley.clone(), lead_dim);
            let lead_prog = (progress / lead_ratio.max(0.01)).clamp(0.0, 1.0);
            paint_feathered_galley(ui.painter(), outer_clip, text_origin, &galley, active_tone, lead_prog, edge_fade);
            if let Some(tg) = tail_galley {
                let tail_origin = text_origin + vec2(0.0, galley.size().y + 1.0);
                ui.painter().galley_with_override_text_color(tail_origin, tg.clone(), tail_tone.gamma_multiply(0.36 * edge_fade));
                let tail_prog = ((progress - lead_ratio) / (1.0 - lead_ratio).max(0.01)).clamp(0.0, 1.0);
                paint_feathered_galley(ui.painter(), outer_clip, tail_origin, &tg, tail_tone, tail_prog, edge_fade);
            }
            if app.playing() {
                ui.ctx().request_repaint_after(Duration::from_millis(33));
            }
        } else {
            ui.painter().galley_with_override_text_color(text_origin, galley.clone(), TEXT.gamma_multiply(base_alpha));
        }
        let ink = TEXT.gamma_multiply(base_alpha);
        if let Some(reading) = reading {
            let tone = ink.gamma_multiply(0.72);
            ui.painter()
                .galley_with_override_text_color(text_origin + vec2(0.0, 2.0 + line_height), reading, tone);
        }
        if let Some(meaning) = meaning {
            let tone = ink.gamma_multiply(0.72);
            let below = 2.0 + line_height + reading_height;
            ui.painter()
                .galley_with_override_text_color(text_origin + vec2(0.0, below), meaning, tone);
        }
        if lyrics.synced {
            point_at(&response);
        }
        if response.clicked() {
            ui.data_mut(|data| data.insert_temp(manual_id, None::<Id>));
            out.push(Action::Seek(*start));
        }
    }
    if known.is_none() {
        ui.data_mut(|data| data.insert_temp(heights_key, measured));
    }
    if manual && lyrics.synced && sung.is_some() {
        let size = vec2(156.0, 36.0);
        let pill = Rect::from_center_size(pos2(view.center().x, view.bottom() - 16.0 - size.y / 2.0), size);
        let response = ui.interact(pill, Id::new("lyrics-resume"), Sense::click());
        let hover = hover_of(ui, &response);
        let painter = ui.painter();
        painter.add(
            Shadow {
                offset: [0, 4],
                blur: 14,
                spread: 0,
                color: shade(0.5),
            }
            .as_shape(pill, 18.0),
        );
        painter.rect_filled(
            pill,
            18.0,
            glass_pill_fill(app, ui.ctx()).lerp_to_gamma(Color32::WHITE, 0.08 * hover),
        );
        painter.rect_stroke(pill, 18.0, Stroke::new(1.0, veil(0.18)), StrokeKind::Inside);
        painter.text(
            pill.center() + vec2(8.0, 0.0),
            Align2::CENTER_CENTER,
            "Follow lyrics",
            medium(13.5),
            TEXT,
        );
        painter.text(
            pill.left_center() + vec2(18.0, 0.0),
            Align2::CENTER_CENTER,
            icon::CARET_DOWN,
            glyph(14.0),
            ACCENT,
        );
        point_at(&response);
        describe(&response, "Follow lyrics");
        if response.clicked() {
            ui.data_mut(|data| {
                data.insert_temp(manual_id, None::<Id>);
                data.remove_temp::<Option<usize>>(follow);
            });
            ui.ctx().request_repaint();
        }
    }
    let next = sung.map_or(0, |index| index + 1);
    if let (true, Some((start, _))) = (lyrics.synced && app.playing(), lyrics.lines.get(next)) {
        let wait = start.saturating_sub(position).max(30);
        ui.ctx().request_repaint_after(Duration::from_millis(wait));
    }
}

fn queue_cover(slot: Rect) -> Rect {
    Rect::from_min_size(pos2(slot.left(), slot.center().y - 20.0), Vec2::splat(40.0))
}

fn queue_row(ui: &Ui, art: &Art, cover: &str, title: &str, slot: Rect, hover: f32, ink: Color32) -> (Pos2, f32) {
    ui.painter()
        .rect_filled(slot.expand2(vec2(8.0, 0.0)), ROW_RADIUS, veil(0.06 * hover));
    let frame = queue_cover(slot);
    artwork(ui, art, cover, frame, 5.0);
    let (left, width) = (frame.right() + 12.0, slot.right() - frame.right() - 44.0);
    label(
        ui,
        pos2(left, slot.center().y - 9.0),
        Align2::LEFT_CENTER,
        title,
        medium(13.5),
        ink,
        width,
    );
    (pos2(left, slot.center().y + 9.0), width)
}

fn queue_rows(app: &App, ui: &mut Ui, heading: bool, out: &mut Vec<Action>) -> bool {
    let queue = &app.saved.queue;
    if queue.is_empty() {
        return false;
    }
    let current = app.saved.current.filter(|current| *current < queue.len());
    let upcoming = current.map_or(0, |current| current + 1);
    if heading {
        eyebrow(ui, "Queue", 0.0);
    }
    let pointer = ui.ctx().pointer_interact_pos();
    let grab = Id::new("queue-grab");
    let carrying = Id::new(("queue-carrying", heading));
    let count = queue.len();
    let (area, _) = ui.allocate_exact_size(vec2(ui.available_width(), count as f32 * QUEUE_ROW), Sense::hover());
    let slot_of = |index: usize| Rect::from_min_size(area.min + vec2(0.0, index as f32 * QUEUE_ROW), vec2(area.width(), QUEUE_ROW));
    let clip = ui.clip_rect();
    let first = (((clip.top() - area.top()) / QUEUE_ROW).floor().max(0.0) as usize).min(count);
    let last = (((clip.bottom() - area.top()) / QUEUE_ROW).ceil().max(0.0) as usize).min(count);
    let held_index = ui.data(|data| data.get_temp::<usize>(carrying)).filter(|index| *index < count);
    let visible = first.saturating_sub(1)..(last + 1).min(count);
    let rows: Vec<(usize, Rect, Response)> = visible
        .clone()
        .chain(held_index.filter(|index| !visible.contains(index)))
        .map(|index| {
            let sense = if index >= upcoming {
                Sense::click_and_drag()
            } else {
                Sense::click()
            };
            let slot = slot_of(index);
            (index, slot, ui.interact(slot, ui.id().with(("queue-row", index)), sense))
        })
        .collect();
    if let Some(current) = current {
        let seen = Id::new(("queue-scrolled", heading));
        let playing = &queue[current].video_id;
        if ui.data(|data| data.get_temp::<String>(seen)).as_ref() != Some(playing) {
            ui.data_mut(|data| data.insert_temp(seen, playing.clone()));
            ui.scroll_to_rect(slot_of(current), Some(Align::TOP));
        }
    }
    let carried = rows
        .iter()
        .find(|(.., row)| row.dragged() || row.drag_stopped())
        .map(|(index, ..)| *index);
    if let Some((index, slot, _)) = rows.iter().find(|(.., row)| row.drag_started())
        && let Some(pointer) = pointer
    {
        ui.data_mut(|data| {
            data.insert_temp(grab, pointer.y - slot.top());
            data.insert_temp(carrying, *index);
        });
    }
    if rows.iter().any(|(.., row)| row.drag_stopped()) || (held_index.is_some() && carried.is_none()) {
        ui.data_mut(|data| data.remove_temp::<usize>(carrying));
    }
    let held = ui.data(|data| data.get_temp::<f32>(grab)).unwrap_or(QUEUE_ROW / 2.0);
    let moving = carried.zip(pointer).filter(|_| upcoming < count).map(|(from, pointer)| {
        let lifted = pointer.y - held;
        let first = slot_of(upcoming).top();
        let over = ((lifted + QUEUE_ROW / 2.0 - first) / QUEUE_ROW).floor().max(0.0) as usize;
        (from, (upcoming + over).min(count - 1), lifted)
    });
    let glide = if moving.is_some() { 0.12 } else { 0.0 };
    for (index, slot, response) in &rows {
        let (index, slot) = (*index, *slot);
        let item = &queue[index];
        let aside = match moving {
            Some((from, to, _)) if from < index && index <= to => -QUEUE_ROW,
            Some((from, to, _)) if to <= index && index < from => QUEUE_ROW,
            _ => 0.0,
        };
        let aside = ui.ctx().animate_value_with_time(response.id.with("aside"), aside, glide);
        let slot = slot.translate(vec2(0.0, aside));
        if moving.is_some_and(|(from, ..)| from == index) || !ui.is_rect_visible(slot) {
            continue;
        }
        let hover = hover_of(ui, response);
        let is_current = current == Some(index);
        let hidden = app.quiz_hiding_track();
        let mut row = ui.new_child(UiBuilder::new().id_salt(index).max_rect(slot));
        if index < upcoming && !is_current {
            row.set_opacity(0.55);
        }
        if is_current {
            ui.painter()
                .rect_filled(slot.expand2(vec2(8.0, 0.0)), ROW_RADIUS, ACCENT.gamma_multiply(0.14 + 0.08 * hover));
        }
        let ink = if is_current { playing_ink() } else { TEXT };
        if hidden {
            let frame = queue_cover(slot);
            ui.painter().rect(frame, 5.0, veil(0.08), Stroke::new(1.0_f32, veil(0.12)), StrokeKind::Inside);
            ui.painter().text(frame.center(), Align2::CENTER_CENTER, icon::QUESTION, glyph(16.0), MUTED);
            let (left, width) = (frame.right() + 12.0, slot.right() - frame.right() - 24.0);
            label(ui, pos2(left, slot.center().y - 9.0), Align2::LEFT_CENTER, "Hidden during quiz", medium(13.5), MUTED, width);
            label(ui, pos2(left, slot.center().y + 9.0), Align2::LEFT_CENTER, "Answer to reveal track", sans(12.5), FAINT, width);
            describe(response, "Hidden during quiz");
            continue;
        }
        let (below, width) = queue_row(&row, &app.art, app.saved.covers.of(item), &item.title, slot, hover, ink);
        if is_current {
            ui.painter().rect_filled(queue_cover(slot), 5.0, shade(0.6));
            bars(ui, queue_cover(slot).center(), false);
        } else {
            cue(&row, queue_cover(slot), hover);
        }
        byline(&row, out, item, response.id.with("artist"), below, sans(12.5), width);
        describe(response, &item.title);
        if hover > 0.0 && !is_current {
            let close = Rect::from_center_size(pos2(slot.right() - 12.0, slot.center().y), Vec2::splat(28.0));
            let tone = MUTED.gamma_multiply(hover);
            if icon_button(
                ui,
                close,
                response.id.with("remove"),
                icon::X,
                glyph(13.0),
                tone,
                "Remove from queue",
            )
            .clicked()
            {
                out.push(Action::Remove(index));
            }
        }
        if response.clicked() && !is_current {
            out.push(Action::Jump(index));
        }
    }

    let Some((from, to, lifted)) = moving else { return true };
    let slot = slot_of(from);
    let Some((.., response)) = rows.iter().find(|(index, ..)| *index == from) else {
        return true;
    };
    if response.drag_stopped() {
        let gap = if to > from { to + 1 } else { to };
        out.push(Action::Move(from, gap));
        return true;
    }
    ui.ctx().set_cursor_icon(egui::CursorIcon::Grabbing);
    let lifted = slot.translate(vec2(0.0, lifted - slot.top()));
    let plate = lifted.expand2(vec2(8.0, 0.0));
    let layer = egui::LayerId::new(egui::Order::Tooltip, grab);
    let ghost = ui.new_child(UiBuilder::new().layer_id(layer).max_rect(lifted));
    let shadow = Shadow {
        offset: [0, 8],
        blur: 24,
        spread: 0,
        color: shade(0.5),
    };
    ghost.painter().add(shadow.as_shape(plate, ROW_RADIUS));
    ghost.painter().rect_filled(plate, ROW_RADIUS, FLOATING);
    let item = &queue[from];
    let (below, width) = queue_row(&ghost, &app.art, app.saved.covers.of(item), &item.title, lifted, 0.0, TEXT);
    label(&ghost, below, Align2::LEFT_CENTER, &item.subtitle, sans(12.5), MUTED, width);
    true
}

fn now_playing(app: &App, ui: &mut Ui, out: &mut Vec<Action>) -> Color32 {
    if app.quiz_hiding_track() {
        return PANEL;
    }
    let area = ui.max_rect();
    let Some(item) = app.now_playing() else { return PANEL };
    let shown = entrance(ui, Id::new("now-playing"));
    ui.set_opacity(shown);
    let cover = app.saved.covers.of(item);
    let column = (area.width() * 0.32).clamp(320.0, 420.0);
    let stage = Rect::from_min_max(area.min, pos2(area.right() - column - 24.0, area.bottom()));
    let side = (stage.width() - 96.0).min(stage.height() - 230.0).clamp(120.0, STAGE_ART);
    let tint = |size: f32| app.art.get(ui.ctx(), cover, size).map(|picture| picture.tint);
    let stage_tint = tint(side).or_else(|| tint(BAR_ART));
    let glow = mood(ui, "stage", stage_tint, PANEL, STAGE_LUMINANCE);
    let halo = mood(ui, "stage-halo", stage_tint, PANEL, WASH_LUMINANCE);
    glass_wash(ui.painter(), area, glow, 0.48);

    let close = Rect::from_center_size(area.min + vec2(44.0, 42.0), Vec2::splat(38.0));
    if icon_button(ui, close, Id::new("stage-close"), icon::CARET_DOWN, glyph(19.0), MUTED, "Collapse").clicked() {
        out.push(Action::Expand(false));
    }

    let text_width = (stage.width() - 64.0).min(side.max(440.0));
    let centered = |text: &str, font: FontId, color: Color32, rows: usize| {
        let mut job = LayoutJob::simple_singleline(text.to_owned(), font, color);
        job.halign = Align::Center;
        job.wrap = TextWrapping {
            max_width: text_width,
            max_rows: rows,
            break_anywhere: false,
            overflow_character: Some('…'),
        };
        ui.painter().layout_job(job)
    };
    let artist = centered(&item.subtitle, sans(16.0), MUTED, 1);
    let room = stage.height() - side - artist.size().y - 110.0;
    let title = headline(ui, &item.title, text_width, room, |size| {
        centered(&item.title, display(size), TEXT, 2)
    });
    let liked = app.saved.liked.iter().any(|saved| saved.video_id == item.video_id);
    let actions_h = 44.0;
    let block = side + 26.0 + title.size().y + 8.0 + artist.size().y + 18.0 + actions_h;
    let top = (stage.center().y - block / 2.0).max(stage.top() + 52.0);
    let art = Rect::from_min_size(pos2(stage.center().x - side / 2.0, top), Vec2::splat(side));
    let shadow = Shadow {
        offset: [0, 10],
        blur: 40,
        spread: 0,
        color: shade(0.42),
    };
    let aura = Shadow {
        offset: [0, 0],
        blur: 255,
        spread: 60,
        color: halo,
    };
    ui.painter().add(aura.as_shape(art, 14.0));
    ui.painter().add(shadow.as_shape(art, 14.0));
    let spinning = ui.ctx().animate_bool_with_time(Id::new("stage-record"), app.playing(), 0.3);
    sleeved_record(ui, art, (side * 0.09).min(40.0) * spinning);
    artwork(ui, &app.art, cover, art, 14.0);
    let below = art.bottom() + 26.0;
    let lower = below + title.size().y + 8.0;
    ui.painter().galley(pos2(stage.center().x, below), title, TEXT);
    let origin = pos2(stage.center().x, lower);
    ui.painter().galley(origin, artist.clone(), MUTED);
    artist_links(ui, out, item, Id::new("stage-artist"), origin, &artist, &item.subtitle);

    let act_y = lower + artist.size().y + 20.0;
    let like_w = if liked { 104.0 } else { 96.0 };
    let total_w = like_w + 10.0 + 38.0;
    let like_rect = Rect::from_min_size(pos2(stage.center().x - total_w * 0.5, act_y), vec2(like_w, 36.0));
    let like_resp = ui.interact(like_rect, Id::new("stage-like"), Sense::click());
    let like_hover = hover_of(ui, &like_resp);
    ui.painter().rect(
        like_rect,
        18.0,
        if liked {
            ACCENT.gamma_multiply(0.9 + 0.1 * like_hover)
        } else {
            glass(255, 255, 255, (18.0 + 16.0 * like_hover) as u8)
        },
        Stroke::new(1.0, if liked { ACCENT } else { veil(0.18 + 0.10 * like_hover) }),
        StrokeKind::Inside,
    );
    ui.painter().text(
        pos2(like_rect.left() + 20.0, like_rect.center().y),
        Align2::CENTER_CENTER,
        icon::HEART,
        if liked { solid(15.0) } else { glyph(15.0) },
        if liked { ON_ACCENT } else { TEXT },
    );
    ui.painter().text(
        pos2(like_rect.left() + 34.0, like_rect.center().y),
        Align2::LEFT_CENTER,
        if liked { "Liked" } else { "Like" },
        medium(12.5),
        if liked { ON_ACCENT } else { TEXT },
    );
    describe(&like_resp, if liked { "Remove from Liked songs" } else { "Add to Liked songs" });
    if like_resp.clicked() {
        out.push(Action::Like(item.clone()));
    }
    let share_rect = Rect::from_min_size(pos2(like_rect.right() + 10.0, act_y), vec2(38.0, 36.0));
    ui.painter().rect(
        share_rect,
        18.0,
        glass(255, 255, 255, 16),
        Stroke::new(1.0, veil(0.16)),
        StrokeKind::Inside,
    );
    if icon_button(
        ui,
        share_rect,
        Id::new("stage-share"),
        icon::SHARE_NETWORK,
        glyph(15.0),
        TEXT,
        "Copy playback URL",
    )
    .clicked()
    {
        out.push(Action::Share(item.clone()));
    }

    let card = Rect::from_min_max(
        pos2(stage.right(), area.top() + 24.0),
        pos2(area.right() - 24.0, area.bottom() - 12.0),
    );
    glass_pane(ui.painter(), card, SPREAD_RADIUS as f32, glass(24, 24, 26, 138), 0.0);
    let tab_id = Id::new("stage-panel-tab");
    let lyrics_pref_id = Id::new("stage-lyrics-pref");
    let last_pref = ui.data(|data| data.get_temp::<bool>(lyrics_pref_id));
    let mut active_tab = ui
        .data(|data| data.get_temp::<u8>(tab_id))
        .unwrap_or(if app.saved.lyrics_open { 1 } else { 0 });
    if last_pref != Some(app.saved.lyrics_open) {
        active_tab = if app.saved.lyrics_open { 1 } else { active_tab.min(3) };
        if last_pref.is_some() && !app.saved.lyrics_open && active_tab == 1 {
            active_tab = 0;
        }
        ui.data_mut(|data| {
            data.insert_temp(lyrics_pref_id, app.saved.lyrics_open);
            data.insert_temp(tab_id, active_tab);
        });
    }
    let mut at = card.min + vec2(14.0, 14.0);
    for (idx, text) in [(0u8, "Queue"), (1, "Lyrics"), (2, "Liked"), (3, "History")] {
        let resp = tab(ui, at, text, active_tab == idx);
        if resp.clicked() {
            active_tab = idx;
            ui.data_mut(|data| data.insert_temp(tab_id, idx));
            if idx == 1 && !app.saved.lyrics_open {
                ui.data_mut(|data| data.insert_temp(lyrics_pref_id, true));
                out.push(Action::ShowLyrics(true));
            } else if idx == 0 && app.saved.lyrics_open {
                ui.data_mut(|data| data.insert_temp(lyrics_pref_id, false));
                out.push(Action::ShowLyrics(false));
            }
        }
        at.x = resp.rect.right() + 4.0;
    }
    let body = Rect::from_min_max(pos2(card.left(), card.top() + 56.0), card.max);
    let pad_side = if active_tab == 1 { 24 } else { 18 };
    let margin = Margin {
        left: pad_side,
        right: pad_side,
        top: 6,
        bottom: 14,
    };
    ui.data_mut(|data| data.insert_temp(Id::new("lyrics-body"), body));
    let mut list = ui.new_child(UiBuilder::new().id_salt("stage-card").max_rect(body));
    smooth_scroll(
        &mut list,
        Id::new(("smooth-stage-card", active_tab)),
        egui::ScrollArea::vertical()
            .id_salt(("stage-scroll", active_tab))
            .auto_shrink(false),
        |ui| {
            Frame::new().inner_margin(margin).show(ui, |ui| {
                ui.set_width(ui.available_width());
                match active_tab {
                    1 => lyrics_view(app, ui, out),
                    2 => {
                        if app.saved.liked.is_empty() {
                            message(ui, icon::HEART, "No liked songs yet", "Tap Like on any song to save it here.");
                        } else {
                            stage_song_list(app, ui, &app.saved.liked, out);
                        }
                    }
                    3 => {
                        if app.saved.recent.is_empty() {
                            message(
                                ui,
                                icon::CLOCK_COUNTER_CLOCKWISE,
                                "No listening history yet",
                                "Songs you play show up here.",
                            );
                        } else {
                            stage_song_list(app, ui, &app.saved.recent, out);
                        }
                    }
                    _ => {
                        if !queue_rows(app, ui, false, out) {
                            message(ui, icon::QUEUE, "Nothing queued", "Songs you add line up here.");
                        }
                    }
                }
            });
        },
    );
    PANEL.lerp_to_gamma(glow, shown)
}

fn stage_song_list(app: &App, ui: &mut Ui, songs: &[Item], out: &mut Vec<Action>) {
    let width = ui.available_width();
    for (index, song) in songs.iter().take(60).enumerate() {
        let (slot, response) = ui.allocate_exact_size(vec2(width, 54.0), Sense::click());
        let hover = hover_of(ui, &response);
        let active = app.now_playing().is_some_and(|now| now.video_id == song.video_id);
        let ink = if active { ACCENT } else { TEXT };
        let (pos, max_w) = queue_row(ui, &app.art, app.saved.covers.of(song), &song.title, slot, hover, ink);
        label(ui, pos, Align2::LEFT_CENTER, &song.subtitle, sans(12.0), MUTED, max_w);
        if response.clicked() {
            out.push(Action::Play(songs.to_vec(), index));
        }
        describe(&response, &song.title);
    }
}

fn player_bar(app: &App, ui: &mut Ui, out: &mut Vec<Action>) {
    let bar = ui.max_rect();
    let mid = bar.center().y;
    let item = app.now_playing();
    let hidden = app.quiz_hiding_track();
    let duration = if hidden { 0 } else { app.player.duration_ms() };
    let position_raw = if hidden { 0 } else { app.player.position_ms().min(duration) };
    let unclipped = ui.painter().with_clip_rect(ui.ctx().content_rect());
    glass_pane(&unclipped, bar, DOCK_RADIUS, GLASS_BAR, 0.0);

    let left_pad = bar.left() + BAR_MARGIN;
    let center_x = bar.center().x;
    let cluster_w = if bar.width() < 1120.0 {
        (bar.width() * 0.34).clamp(260.0, 420.0)
    } else {
        (bar.width() * 0.42).clamp(360.0, 620.0)
    };
    let left_limit = center_x - cluster_w * 0.5 - 20.0;

    match item {
        Some(_) if hidden => {
            let art = Rect::from_min_size(pos2(left_pad, mid - DOCK_ART * 0.5), Vec2::splat(DOCK_ART));
            let accent = accent_color(app, ui.ctx());
            ui.painter().rect(art, 12.0, accent.gamma_multiply(0.14), Stroke::new(1.0_f32, accent.gamma_multiply(0.42)), StrokeKind::Inside);
            ui.painter().text(art.center(), Align2::CENTER_CENTER, icon::LOCK_KEY, glyph(20.0), accent);
            let text_left = art.right() + 12.0;
            let text_max = (left_limit - text_left).max(60.0);
            label(ui, pos2(text_left, mid - 10.0), Align2::LEFT_CENTER, "Mystery track", bold(14.0), TEXT, text_max);
            label(ui, pos2(text_left, mid + 10.0), Align2::LEFT_CENTER, "Answer the quiz to reveal", sans(12.0), MUTED, text_max);
        }
        Some(item) => {
            let (ease, _) = track_transition(ui.ctx(), &item.video_id, app.saved.covers.of(item), 0.38);
            let art_base = Rect::from_min_size(pos2(left_pad, mid - DOCK_ART * 0.5), Vec2::splat(DOCK_ART));
            let art = Rect::from_center_size(art_base.center(), Vec2::splat(DOCK_ART * (0.86 + 0.14 * ease)));
            let old_op = ui.opacity();
            ui.set_opacity(old_op * ease);
            artwork(ui, &app.art, app.saved.covers.of(item), art, 10.0);
            ui.set_opacity(old_op);
            ui.painter()
                .rect_stroke(art, 10.0, Stroke::new(1.0, veil(0.14 * ease)), StrokeKind::Inside);
            let slide_y = 7.0 * (1.0 - ease);
            let text_left = art_base.right() + 12.0;
            let text_max = (left_limit - text_left - 66.0).max(56.0);
            let title = label(
                ui,
                pos2(text_left, mid - 10.0 + slide_y),
                Align2::LEFT_CENTER,
                &item.title,
                bold(14.0),
                TEXT.gamma_multiply(ease),
                text_max,
            );
            let reach = text_left + fit(ui, &item.subtitle, sans(12.0), MUTED, text_max, 1).size().x;
            let zone = Rect::from_min_max(art_base.min, pos2(title.right().max(reach), art_base.bottom()));
            let open = ui.interact(zone, Id::new("bar-now-playing"), Sense::click());
            let lift = hover_of(ui, &open);
            let symbol = if app.expanded { icon::CARET_DOWN } else { icon::CARET_UP };
            ui.painter().rect_filled(art, 10.0, shade(0.50 * lift));
            ui.painter()
                .text(art.center(), Align2::CENTER_CENTER, symbol, glyph(18.0), TEXT.gamma_multiply(lift));
            focus_ring(ui, &open, art, 10.0);
            describe(&open, "Expand now playing");
            if open.clicked() {
                out.push(Action::Expand(!app.expanded));
            }
            let artist = byline(
                ui,
                out,
                item,
                Id::new("bar-artist"),
                pos2(text_left, mid + 10.0 + slide_y),
                sans(12.0),
                text_max,
            );
            let liked = app.saved.liked.iter().any(|liked| liked.video_id == item.video_id);
            let slot = Rect::from_center_size(
                pos2((title.right().max(artist.right()) + 22.0).min(left_limit - 36.0), mid),
                Vec2::splat(30.0),
            );
            let (font, color, hint) = if liked {
                (solid(16.0), ACCENT, "Remove from Liked songs")
            } else {
                (glyph(16.0), MUTED, "Add to Liked songs")
            };
            if icon_button(ui, slot, Id::new("bar-like"), icon::HEART, font, color, hint).clicked() {
                out.push(Action::Like(item.clone()));
            }
            let share = Rect::from_center_size(pos2(slot.center().x + 30.0, mid), Vec2::splat(30.0));
            if icon_button(
                ui,
                share,
                Id::new("bar-share"),
                icon::SHARE_NETWORK,
                glyph(15.0),
                MUTED,
                "Copy playback URL",
            )
            .clicked()
            {
                out.push(Action::Share(item.clone()));
            }
        }
        None => {
            let middle = pos2(left_pad + DOCK_ART * 0.5, mid);
            vinyl(ui, middle, DOCK_ART * 0.5, ACCENT.lerp_to_gamma(PANEL, 0.3));
            let text_left = middle.x + DOCK_ART * 0.5 + 12.0;
            let text_max = (left_limit - text_left).max(60.0);
            label(
                ui,
                pos2(text_left, mid - 10.0),
                Align2::LEFT_CENTER,
                "Nothing playing",
                bold(14.0),
                MUTED,
                text_max,
            );
            label(
                ui,
                pos2(text_left, mid + 10.0),
                Align2::LEFT_CENTER,
                "Pick a song to start",
                sans(12.0),
                FAINT,
                text_max,
            );
        }
    }

    let ctrl_y = mid - 13.0;
    let center = pos2(center_x, ctrl_y);
    let deck_rect = Rect::from_center_size(center, vec2(226.0, 42.0));
    ui.painter().rect(
        deck_rect,
        21.0,
        glass(255, 255, 255, 16),
        Stroke::new(1.0_f32, veil(0.14)),
        StrokeKind::Inside,
    );
    let active = item.is_some();
    let play = Rect::from_center_size(center, Vec2::splat(40.0));
    let sense = if active { Sense::click() } else { Sense::hover() };
    let toggle = ui.interact(play, Id::new("bar-play"), sense);
    let lift = if active { hover_of(ui, &toggle) } else { 0.0 };
    let failed = app.player.failed() && !app.player.loading();
    let busy = app.player.loading() && app.playing();
    let symbol = if busy {
        ""
    } else if failed {
        icon::ARROW_CLOCKWISE
    } else if app.playing() {
        icon::PAUSE
    } else {
        icon::PLAY
    };
    if active {
        let (ripple, pop) = play_pulse(ui.ctx(), app.playing());
        let radius = (18.5 + lift) * press(ui, &toggle) * (1.0 + pop);
        if ripple < 1.0 {
            ui.painter().circle_stroke(
                center,
                radius + 12.0 * ripple,
                Stroke::new(2.0 * (1.0 - ripple), ACCENT.gamma_multiply(0.45 * (1.0 - ripple))),
            );
        }
        let plate = Rect::from_center_size(center, Vec2::splat(2.0 * radius));
        ui.painter().add(
            Shadow {
                offset: [0, 0],
                blur: 10,
                spread: 0,
                color: ACCENT.gamma_multiply(if app.playing() { 0.26 } else { 0.12 }),
            }
            .as_shape(plate, radius),
        );
        record(ui, center, radius, symbol, lift, 1.0);
        focus_ring(ui, &toggle, plate.expand(3.0), radius + 3.0);
    } else {
        ui.painter().circle(center, 18.5, veil(0.05), Stroke::new(1.0, veil(0.14)));
        ui.painter()
            .text(center, Align2::CENTER_CENTER, symbol, solid(16.0), FAINT.gamma_multiply(0.75));
    }
    if busy {
        egui::Spinner::new()
            .color(ON_ACCENT)
            .paint_at(ui, Rect::from_center_size(center, Vec2::splat(16.0)));
    }
    let name = if failed {
        "Could not play. Try again"
    } else if app.playing() {
        "Pause"
    } else {
        "Play"
    };
    if active {
        describe(&toggle, name);
        if toggle.on_hover_text(name).clicked() {
            out.push(Action::Toggle);
        }
    }
    let around = |offset: f32, size: f32| Rect::from_center_size(pos2(center_x + offset, ctrl_y), Vec2::splat(size));
    for (offset, id, symbol, hint, action) in [
        (-46.0, "bar-previous", icon::SKIP_BACK, "Previous", Action::Previous),
        (46.0, "bar-next", icon::SKIP_FORWARD, "Next", Action::Next),
    ] {
        let slot = around(offset, 32.0);
        if !active {
            ui.painter().text(
                slot.center(),
                Align2::CENTER_CENTER,
                symbol,
                solid(16.0),
                FAINT.gamma_multiply(0.75),
            );
        } else if icon_button(ui, slot, Id::new(id), symbol, solid(16.0), TEXT, hint).clicked() {
            out.push(action);
        }
    }
    let shuffle = if app.saved.shuffle { ACCENT } else { MUTED };
    if icon_button(
        ui,
        around(-86.0, 30.0),
        Id::new("bar-shuffle"),
        icon::SHUFFLE,
        glyph(15.0),
        shuffle,
        "Shuffle",
    )
    .clicked()
    {
        out.push(Action::ToggleShuffle);
    }
    engaged(ui, around(-86.0, 30.0), app.saved.shuffle);
    let (symbol, repeat, hint) = match app.saved.repeat {
        Repeat::Off => (icon::REPEAT, MUTED, "Repeat"),
        Repeat::All => (icon::REPEAT, ACCENT, "Repeat one"),
        Repeat::One => (icon::REPEAT_ONCE, ACCENT, "Stop repeating"),
    };
    if icon_button(ui, around(86.0, 30.0), Id::new("bar-repeat"), symbol, glyph(15.0), repeat, hint).clicked() {
        out.push(Action::CycleRepeat);
    }
    engaged(ui, around(86.0, 30.0), app.saved.repeat != Repeat::Off);

    let scrub_y = mid + 21.0;
    let time_w = 40.0;
    let bar_left = center_x - cluster_w * 0.5 + time_w + 8.0;
    let bar_right = center_x + cluster_w * 0.5 - time_w - 8.0;
    let scrub_w = (bar_right - bar_left).max(80.0);
    let zone = Rect::from_min_max(pos2(bar_left, scrub_y - 9.0), pos2(bar_right, scrub_y + 9.0));
    let sense = if duration > 0 { Sense::click_and_drag() } else { Sense::hover() };
    let scrubber = ui.interact(zone, Id::new("scrubber"), sense);
    if duration > 0 {
        point_at(&scrubber);
    }
    let fraction_at = |pointer: Pos2| ((pointer.x - bar_left) / scrub_w).clamp(0.0, 1.0);
    let pointed = scrubber.interact_pointer_pos().map(fraction_at);
    let aimed = pointed.or(scrubber.hover_pos().map(fraction_at)).filter(|_| duration > 0);
    let mut position = position_raw;
    if let (true, Some(fraction)) = (scrubber.dragged() || scrubber.is_pointer_button_down_on(), pointed) {
        position = (fraction * duration as f32) as u64;
    }
    if let (true, Some(fraction)) = (scrubber.clicked() || scrubber.drag_stopped(), pointed) {
        out.push(Action::Seek((fraction * duration as f32) as u64));
    }
    let steps = arrow_steps(ui, &scrubber);
    if steps != 0 && duration > 0 {
        out.push(Action::Seek(position.saturating_add_signed(steps * SEEK_STEP_MS).min(duration)));
    }
    scrubber.widget_info(|| WidgetInfo::slider(duration > 0, position as f64 / 1000.0, "Seek"));
    let hover = ui.ctx().animate_bool_with_time(
        scrubber.id,
        duration > 0 && (scrubber.hovered() || scrubber.dragged() || scrubber.has_focus()),
        HOVER_TIME,
    );
    let height = 4.5 + 2.5 * hover;
    let played = if duration > 0 { position as f32 / duration as f32 } else { 0.0 };
    let buffered = if item.is_some() { app.player.buffered() } else { 0.0 };
    let across = |fraction: f32| bar_left + scrub_w * fraction;
    let span =
        |from: f32, to: f32| Rect::from_min_max(pos2(across(from), scrub_y - height * 0.5), pos2(across(to), scrub_y + height * 0.5));
    ui.painter().rect_filled(span(0.0, 1.0), height * 0.5, veil(0.18));
    if item.is_some() && !hidden {
        ui.painter().rect_filled(span(0.0, buffered), height * 0.5, veil(0.28));
        if let Some(aim) = aimed.filter(|aim| *aim > played) {
            ui.painter().rect_filled(span(played, aim), height * 0.5, veil(0.24 * hover));
        }
        ui.painter().rect_filled(span(0.0, played), height * 0.5, ACCENT);
        playhead(ui.painter(), pos2(across(played), scrub_y), hover, TEXT);
    }
    if item.is_some() && !hidden {
        let total = if duration > 0 { clock(duration) } else { "--:--".to_owned() };
        label(
            ui,
            pos2(bar_left - 8.0, scrub_y),
            Align2::RIGHT_CENTER,
            &clock(position),
            sans(11.0),
            MUTED,
            time_w,
        );
        label(
            ui,
            pos2(bar_right + 8.0, scrub_y),
            Align2::LEFT_CENTER,
            &total,
            sans(11.0),
            FAINT,
            time_w,
        );
    } else if hidden {
        label(ui, pos2(bar_left - 8.0, scrub_y), Align2::RIGHT_CENTER, "??:??", sans(11.0), FAINT, time_w);
        label(ui, pos2(bar_right + 8.0, scrub_y), Align2::LEFT_CENTER, "??:??", sans(11.0), FAINT, time_w);
    }
    if let Some(fraction) = aimed {
        let ms = (fraction * duration as f32) as u64;
        value_bubble(
            ui.ctx(),
            Id::new("scrub-time"),
            pos2(across(fraction), scrub_y - 16.0),
            clock(ms),
            hover,
        );
    }

    let mut right = bar.right() - BAR_MARGIN;
    let vol_bg = ui.painter().add(Shape::Noop);
    let vol_right = right;
    right -= 12.0;
    let volume = app.saved.volume;
    let percent_text = format!("{:.0}%", volume * 100.0);
    label(ui, pos2(right, mid), Align2::RIGHT_CENTER, &percent_text, sans(11.5), MUTED, 34.0);
    right -= 38.0;
    let vol_width = if bar.width() >= 1200.0 { 108.0 } else { VOLUME_WIDTH };
    let track = Rect::from_min_max(pos2(right - vol_width, mid - 10.0), pos2(right, mid + 10.0));
    let slider = ui.interact(track, Id::new("bar-volume"), Sense::click_and_drag());
    point_at(&slider);
    let grip = ui
        .ctx()
        .animate_bool_with_time(slider.id, slider.hovered() || slider.dragged() || slider.has_focus(), HOVER_TIME);
    let steps = arrow_steps(ui, &slider);
    if steps != 0 {
        out.push(Action::Volume(volume + steps as f32 * VOLUME_STEP));
    }
    if let (true, Some(pointer)) = (
        slider.dragged() || slider.is_pointer_button_down_on(),
        slider.interact_pointer_pos(),
    ) {
        out.push(Action::Volume((pointer.x - track.left()) / track.width()));
    }
    let wheel = ui.input(|input| input.smooth_scroll_delta.y);
    if slider.hovered() && wheel != 0.0 {
        out.push(Action::Volume(volume + wheel * 0.002));
    }
    let line = Rect::from_center_size(track.center(), vec2(track.width(), 3.5 + grip));
    let level = Rect::from_min_size(line.min, vec2(line.width() * volume, line.height()));
    ui.painter().rect_filled(line, 2.0, veil(0.18));
    ui.painter().rect_filled(level, 2.0, MUTED.lerp_to_gamma(ACCENT, grip));
    playhead(ui.painter(), pos2(level.right(), mid), grip, TEXT);
    slider.widget_info(|| WidgetInfo::slider(true, volume as f64, "Volume"));
    right -= vol_width + 20.0;

    let symbol = if volume == 0.0 {
        icon::SPEAKER_X
    } else if volume < 0.5 {
        icon::SPEAKER_LOW
    } else {
        icon::SPEAKER_HIGH
    };
    let memory = Id::new("volume-before-mute");
    let mute_slot = Rect::from_center_size(pos2(right, mid), Vec2::splat(30.0));
    if icon_button(ui, mute_slot, Id::new("bar-mute"), symbol, glyph(17.0), MUTED, "Mute").clicked() {
        let restored = ui.data(|data| data.get_temp::<f32>(memory)).unwrap_or(0.8);
        ui.data_mut(|data| data.insert_temp(memory, if volume > 0.0 { volume } else { 0.8 }));
        out.push(Action::Volume(if volume > 0.0 { 0.0 } else { restored }));
    }
    let vol_rect = Rect::from_min_max(pos2(mute_slot.left() - 6.0, mid - 19.0), pos2(vol_right, mid + 19.0));
    ui.painter().set(
        vol_bg,
        RectShape::new(
            vol_rect,
            19.0,
            glass(255, 255, 255, 16),
            Stroke::new(1.0_f32, veil(0.14)),
            StrokeKind::Inside,
        ),
    );
    right = vol_rect.left() - 28.0;

    let util_bg = ui.painter().add(Shape::Noop);
    let util_right = right + 18.0;
    let expand_slot = Rect::from_center_size(pos2(right, mid), Vec2::splat(30.0));
    if icon_button(
        ui,
        expand_slot,
        Id::new("bar-expand"),
        if app.expanded {
            icon::ARROWS_IN_SIMPLE
        } else {
            icon::ARROWS_OUT_SIMPLE
        },
        glyph(16.0),
        if app.expanded { ACCENT } else { MUTED },
        if app.expanded { "Close player" } else { "Expand player" },
    )
    .clicked()
        && item.is_some()
        && !hidden
    {
        out.push(Action::Expand(!app.expanded));
    }
    right -= 34.0;
    let queue_open = app.queue_shown() && !queue_dismissed(ui.ctx());
    let queue_slot = Rect::from_center_size(pos2(right, mid), Vec2::splat(30.0));
    if icon_button(
        ui,
        queue_slot,
        Id::new("bar-queue"),
        icon::QUEUE,
        glyph(16.5),
        if queue_open { ACCENT } else { MUTED },
        "Queue",
    )
    .clicked()
    {
        toggle_queue(ui.ctx(), out);
    }
    engaged(ui, queue_slot, queue_open);
    right -= 34.0;
    let singing = app.lyrics_fullscreen;
    let lyrics_slot = Rect::from_center_size(pos2(right, mid), Vec2::splat(30.0));
    if icon_button(
        ui,
        lyrics_slot,
        Id::new("bar-lyrics"),
        icon::SUBTITLES,
        glyph(16.5),
        if singing { ACCENT } else { MUTED },
        "Fullscreen lyrics",
    )
    .clicked()
        && !hidden
    {
        out.push(Action::ToggleFullscreenLyrics(!singing));
    }
    engaged(ui, lyrics_slot, singing);
    right -= 34.0;
    let eq_active = app.saved.eq_preset != EqPreset::Flat
        || app.saved.spatial_audio
        || app.saved.bass_boost
        || app.saved.sound_lofi
        || app.saved.sound_8d
        || app.saved.sound_reverb > 0.01
        || app.saved.sound_filter < 0.99
        || (app.saved.sound_speed - 1.0).abs() > 0.005;
    let eq_slot = Rect::from_center_size(pos2(right, mid), Vec2::splat(30.0));
    let eq_button = icon_button(
        ui,
        eq_slot,
        Id::new("bar-eq"),
        icon::WAVEFORM,
        glyph(16.5),
        if eq_active { ACCENT } else { MUTED },
        "DJ Sound Mixer",
    );
    egui::Popup::menu(&eq_button).gap(8.0).align(egui::RectAlign::TOP_END).show(|ui| {
        ui.set_width(384.0);
        eq_popover(ui, app, out);
    });
    engaged(ui, eq_slot, eq_active);
    let sleep_left = sleep_button(app, ui, right - 18.0, mid, out);
    let util_rect = Rect::from_min_max(pos2(sleep_left, mid - 19.0), pos2(util_right, mid + 19.0));
    ui.painter().set(
        util_bg,
        RectShape::new(
            util_rect,
            19.0,
            glass(255, 255, 255, 16),
            Stroke::new(1.0_f32, veil(0.14)),
            StrokeKind::Inside,
        ),
    );
}

fn engaged(ui: &Ui, slot: Rect, on: bool) {
    if on {
        ui.painter().circle_filled(slot.center_bottom() - vec2(0.0, 3.5), 1.5, ACCENT);
    }
}

fn sleep_button(app: &App, ui: &mut Ui, edge: f32, mid: f32, out: &mut Vec<Action>) -> f32 {
    let minutes = app.sleep.minutes_left(Instant::now());
    let armed = app.sleep != Sleep::Off;
    let badge = minutes.map(|minutes| ui.painter().layout_no_wrap(minutes.to_string(), medium(12.5), ACCENT));
    let width = 34.0 + badge.as_ref().map_or(0.0, |badge| badge.size().x + 2.0);
    let slot = Rect::from_min_size(pos2(edge - width, mid - 17.0), vec2(width, 34.0));
    let response = ui.interact(slot, Id::new("bar-sleep"), Sense::click());
    let hover = hover_of(ui, &response);
    let squeeze = press(ui, &response);
    ui.painter().rect_filled(scaled(slot, squeeze), 17.0, veil(0.09 * hover));
    let tint = if armed { ACCENT } else { MUTED.lerp_to_gamma(TEXT, hover) };
    let symbol = if armed { icon::MOON_STARS } else { icon::MOON };
    pressed_symbol(ui, pos2(slot.left() + 17.0, mid), symbol, glyph(18.0), tint, squeeze);
    if let Some(badge) = badge {
        ui.painter()
            .galley(pos2(slot.left() + 31.0, mid - badge.size().y / 2.0), badge, ACCENT);
    }
    focus_ring(ui, &response, slot, 17.0);
    describe(&response, "Sleep timer");
    let response = response.on_hover_text("Sleep timer");
    egui::Popup::menu(&response).gap(8.0).align(egui::RectAlign::TOP_END).show(|ui| {
        ui.set_width(MENU_WIDTH);
        let mut choice = None;
        for minutes in SLEEP_MINUTES {
            if menu_row(ui, icon::TIMER, glyph(16.0), MUTED, &format!("{minutes} minutes")).clicked() {
                choice = Some(SleepChoice::Minutes(minutes));
            }
        }
        let at_end = app.sleep == Sleep::EndOfSong;
        let symbol = if at_end { icon::CHECK } else { icon::MUSIC_NOTE };
        if menu_row(ui, symbol, glyph(16.0), if at_end { ACCENT } else { MUTED }, "End of this song").clicked() {
            choice = Some(SleepChoice::EndOfSong);
        }
        menu_divider(ui);
        if menu_row(ui, icon::MOON_STARS, glyph(16.0), MUTED, "Ambient sleep clock").clicked() {
            out.push(Action::ToggleSleepClock(true));
            ui.close();
        }
        if armed {
            menu_divider(ui);
            if menu_row(ui, icon::X, glyph(16.0), MUTED, "Turn off").clicked() {
                choice = Some(SleepChoice::Off);
            }
        }
        if let Some(choice) = choice {
            out.push(Action::Sleep(choice));
            ui.close();
        }
    });
    slot.left() - 4.0
}

fn paint_scrubber(ctx: &egui::Context, scrub: &Scrub) {
    let painter = ctx.layer_painter(egui::LayerId::background());
    let range = scrub.bar.x_range().shrink(SCRUB_INSET);
    let width = (range.max - range.min).max(1.0);
    let y = scrub.bar.top() + 0.75;
    if scrub.idle {
        return;
    }
    let height = 3.0 + 3.0 * scrub.hover;
    let across = |fraction: f32| range.min + width * fraction;
    let span = |from: f32, to: f32| Rect::from_min_max(pos2(across(from), y - height / 2.0), pos2(across(to), y + height / 2.0));
    painter.rect_filled(span(0.0, 1.0), height / 2.0, veil(0.14));
    painter.rect_filled(span(0.0, scrub.buffered), height / 2.0, veil(0.28));
    if let Some((aim, _)) = scrub.aim.filter(|(aim, _)| *aim > scrub.played) {
        painter.rect_filled(span(scrub.played, aim), height / 2.0, veil(0.24 * scrub.hover));
    }
    painter.rect_filled(span(0.0, scrub.played), height / 2.0, ACCENT);
    let room = range.shrink(PLAYHEAD_HELD / 2.0);
    playhead(&painter, pos2(room.clamp(across(scrub.played)), y), scrub.hover, TEXT);

    let Some((fraction, ms)) = scrub.aim else { return };
    let tip = pos2(across(fraction), y - 14.0);
    value_bubble(ctx, Id::new("scrub-time"), tip, clock(ms), scrub.hover);
}

fn update_banner(app: &App, ctx: &egui::Context, out: &mut Vec<Action>) {
    if app.update_banner_dismissed || app.quiz_hiding_track() || *app.route() == Route::Updates {
        return;
    }
    let ver = app.update.clone().unwrap_or_default();
    if ver.is_empty() && !app.updating {
        return;
    }
    let vw = ctx.content_rect().width();
    let width = (vw - 48.0).clamp(360.0, 620.0);
    let accent = accent_color(app, ctx);
    let fill = glass_modal_fill(app, ctx);
    egui::Area::new(Id::new("update-banner"))
        .order(egui::Order::Foreground)
        .anchor(Align2::CENTER_BOTTOM, vec2(0.0, -(BAR_HEIGHT + 24.0)))
        .show(ctx, |ui| {
            let card = Frame::new()
                .fill(fill)
                .stroke(Stroke::new(1.0_f32, veil(0.28)))
                .corner_radius(CornerRadius::same(22))
                .inner_margin(Margin::symmetric(20, 16))
                .shadow(Shadow {
                    offset: [0, 12],
                    blur: 30,
                    spread: 0,
                    color: shade(0.36),
                })
                .show(ui, |ui| {
                    let inner_w = width - 40.0;
                    ui.set_width(inner_w);
                    ui.horizontal(|ui| {
                        let (ic, _) = ui.allocate_exact_size(Vec2::splat(46.0), Sense::hover());
                        ui.painter().circle(ic.center(), 23.0, accent.gamma_multiply(0.20), Stroke::new(1.0_f32, accent.gamma_multiply(0.45)));
                        ui.painter().text(ic.center(), Align2::CENTER_CENTER, icon::ARROW_CIRCLE_UP, glyph(23.0), accent);
                        ui.add_space(12.0);
                        let text_w = (inner_w - 306.0).max(120.0);
                        ui.vertical(|ui| {
                            ui.set_width(text_w);
                            let heading = if app.updating {
                                "Downloading update...".to_owned()
                            } else {
                                format!("Update available · v{ver}")
                            };
                            let sub = if app.updating {
                                app.update_status.clone()
                            } else {
                                "Glassmorphism polish, online Listen Together & fixes.".to_owned()
                            };
                            ui.add_space(2.0);
                            label(ui, ui.cursor().min, Align2::LEFT_TOP, &heading, bold(15.5), TEXT, text_w);
                            ui.add_space(21.0);
                            label(ui, ui.cursor().min, Align2::LEFT_TOP, &sub, sans(12.0), MUTED, text_w);
                            ui.add_space(16.0);
                        });
                        ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                            let (cr, cresp) = ui.allocate_exact_size(Vec2::splat(28.0), Sense::click());
                            let ch = hover_of(ui, &cresp);
                            if ch > 0.01 {
                                ui.painter().circle_filled(cr.center(), 14.0, veil(0.10 * ch));
                            }
                            ui.painter().text(cr.center(), Align2::CENTER_CENTER, icon::X, glyph(13.5), MUTED.lerp_to_gamma(TEXT, ch));
                            if cresp.on_hover_text("Dismiss").on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                out.push(Action::DismissUpdateBanner);
                            }
                            ui.add_space(4.0);
                            let (dr, dresp) = ui.allocate_exact_size(vec2(76.0, 36.0), Sense::click());
                            let dh = hover_of(ui, &dresp);
                            ui.painter().rect(dr, 18.0, glass_pill_fill(app, ctx).lerp_to_gamma(Color32::WHITE, 0.08 * dh), Stroke::new(1.0_f32, veil(0.22)), StrokeKind::Inside);
                            ui.painter().text(dr.center(), Align2::CENTER_CENTER, "Details", medium(12.5), TEXT);
                            if dresp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                out.push(Action::Go(Route::Updates));
                            }
                            ui.add_space(6.0);
                            let (pr, presp) = ui.allocate_exact_size(vec2(120.0, 36.0), Sense::click());
                            let ph = hover_of(ui, &presp);
                            let pfill = if app.updating {
                                accent.gamma_multiply(0.45)
                            } else {
                                accent.lerp_to_gamma(Color32::WHITE, 0.12 * ph)
                            };
                            ui.painter().rect_filled(pr, 18.0, pfill);
                            let plabel = if app.updating { "Installing..." } else { "Update now" };
                            ui.painter().text(pr.center(), Align2::CENTER_CENTER, plabel, bold(12.5), ON_ACCENT);
                            if !app.updating && presp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                match crate::update::plan() {
                                    crate::update::Plan::InPlace => out.push(Action::GetUpdate),
                                    _ => out.push(Action::OpenRelease),
                                }
                            }
                        });
                    });
                });
            top_edge_highlight(ui.painter(), card.response.rect, 22.0);
        });
}

fn notice(app: &App, ctx: &egui::Context, out: &mut Vec<Action>) {
    let Some(notice) = &app.notice else { return };
    let banner_up = !app.update_banner_dismissed
        && !app.quiz_hiding_track()
        && *app.route() != Route::Updates
        && (app.update.is_some() || app.updating);
    let offset_y = if banner_up { -(BAR_HEIGHT + 124.0) } else { -(BAR_HEIGHT + 30.0) };
    let fill = glass_modal_fill(app, ctx);
    egui::Area::new(Id::new("notice"))
        .order(egui::Order::Foreground)
        .anchor(Align2::CENTER_BOTTOM, vec2(0.0, offset_y))
        .interactable(notice.action.is_some())
        .show(ctx, |ui| {
            let text = fit(ui, &notice.text, medium(13.5), TEXT, 420.0, 2);
            let button = notice.action.as_ref().map(|(name, _)| fit(ui, name, bold(13.0), ON_ACCENT, 160.0, 1));
            let button_width = button.as_ref().map_or(0.0, |name| name.size().x + 28.0 + 14.0);
            let height = (text.size().y + 24.0).max(44.0);
            let (toast, _) = ui.allocate_exact_size(vec2(20.0 + text.size().x + button_width + 20.0, height), Sense::hover());
            ui.painter().rect(toast, 22.0, fill, Stroke::new(1.0_f32, veil(0.26)), StrokeKind::Inside);
            top_edge_highlight(ui.painter(), toast, 22.0);
            ui.painter()
                .galley(pos2(toast.left() + 20.0, toast.center().y - text.size().y / 2.0), text, TEXT);
            let (Some(name), Some((hint, action))) = (button, &notice.action) else {
                return;
            };
            let slot = Rect::from_min_max(
                pos2(toast.right() - 8.0 - name.size().x - 28.0, toast.center().y - 15.0),
                pos2(toast.right() - 8.0, toast.center().y + 15.0),
            );
            let response = ui.interact(slot, Id::new("notice-action"), Sense::click());
            let hover = hover_of(ui, &response);
            ui.painter().rect_filled(slot, 15.0, ACCENT.lerp_to_gamma(Color32::WHITE, 0.12 * hover));
            ui.painter()
                .galley_with_override_text_color(slot.center() - name.size() / 2.0, name, ON_ACCENT);
            describe(&response, hint);
            if response.clicked() {
                out.push(action.clone());
            }
        });
}

fn split_release_notes(notes: &[String]) -> (Vec<String>, Vec<String>) {
    let cap_first = |s: &str| {
        let mut chars = s.chars();
        match chars.next() {
            Some(c) => c.to_uppercase().collect::<String>() + chars.as_str(),
            None => String::new(),
        }
    };
    let mut general = Vec::new();
    let mut android = Vec::new();
    for note in notes {
        if let Some(rest) = note.strip_prefix("Android:").map(str::trim) {
            android.push(cap_first(rest));
        } else {
            general.push(cap_first(note.trim()));
        }
    }
    (general, android)
}

fn note_icon(text: &str) -> &'static str {
    let low = text.to_ascii_lowercase();
    if low.contains("filter") {
        icon::FUNNEL_SIMPLE
    } else if low.contains("history") || low.contains("autocomplete") {
        icon::CLOCK_COUNTER_CLOCKWISE
    } else if low.contains("radio") || low.contains("queue") || low.contains("contrast") {
        icon::QUEUE
    } else if low.contains("https") || low.contains("sign-in") || low.contains("privacy") {
        icon::SHIELD_CHECK
    } else if low.contains("lyric") || low.contains("font") || low.contains("vibe") {
        icon::TEXT_AA
    } else if low.contains("backdrop") || low.contains("wallpaper") || low.contains("glass") || low.contains("tint") || low.contains("theme") {
        icon::DROP
    } else if low.contains("fix") || low.contains("bug") || low.contains("overlap") {
        icon::CHECK_CIRCLE
    } else if low.contains("redesign") || low.contains("what's new") || low.contains("layout") {
        icon::SLIDERS_HORIZONTAL
    } else if low.contains("post-login") || low.contains("playback") || low.contains("login") {
        icon::PLAY_CIRCLE
    } else if low.contains("search") || low.contains("youtube") {
        icon::MAGNIFYING_GLASS
    } else {
        icon::CHECK_CIRCLE
    }
}

fn updates_view(ui: &mut Ui, app: &App, out: &mut Vec<Action>) {
    let full = ui.available_width();
    let width = full.min(SETTINGS_WIDTH);
    let pad_x = ((full - width) * 0.5).max(0.0);
    let card_fill = glass_card_fill(app, ui.ctx());
    let (general, android) = split_release_notes(&app.installed_notes);

    ui.add_space(6.0);
    let (title, _) = ui.allocate_exact_size(vec2(full, 88.0), Sense::hover());
    label(ui, pos2(title.left() + pad_x, title.top() + 8.0), Align2::LEFT_TOP, "Updates", display(46.0), TEXT, width);
    label(
        ui,
        pos2(title.left() + pad_x + 2.0, title.bottom() - 8.0),
        Align2::LEFT_BOTTOM,
        "Manage desktop updates and review release highlights without popups.",
        sans(13.5),
        MUTED,
        width,
    );
    ui.add_space(14.0);

    ui.horizontal(|ui| {
        if pad_x > 0.0 {
            ui.add_space(pad_x);
        }
        ui.vertical(|ui| {
            ui.set_width(width);
            let inner_w = width - 48.0;
            let status_card = Frame::new()
                .fill(card_fill)
                .stroke(Stroke::new(1.0_f32, veil(0.18)))
                .corner_radius(CornerRadius::same(18))
                .inner_margin(Margin::same(24))
                .show(ui, |ui| {
                    ui.set_width(inner_w);
                    let (head, _) = ui.allocate_exact_size(vec2(inner_w, 34.0), Sense::hover());
                    let badge_txt = format!("v{VERSION}");
                    let badge_g = ui.painter().layout_no_wrap(badge_txt, medium(11.0), ON_ACCENT);
                    let badge_r = Rect::from_min_size(pos2(head.left(), head.center().y - 11.0), vec2(badge_g.size().x + 16.0, 22.0));
                    ui.painter().rect_filled(badge_r, 11.0, ACCENT);
                    centered_galley(ui, badge_r, badge_g, ON_ACCENT);

                    let state_label = if app.updating {
                        "Downloading".to_owned()
                    } else if let Some(ver) = &app.update {
                        format!("Update available · v{ver}")
                    } else if app.update_checking {
                        "Checking".to_owned()
                    } else {
                        "Installed".to_owned()
                    };
                    let state_g = ui.painter().layout_no_wrap(state_label, medium(11.0), TEXT);
                    let state_r = Rect::from_min_size(
                        pos2(badge_r.right() + 10.0, head.center().y - 11.0),
                        vec2(state_g.size().x + 18.0, 22.0),
                    );
                    ui.painter().rect(
                        state_r,
                        11.0,
                        veil(0.08),
                        Stroke::new(1.0_f32, veil(0.14)),
                        StrokeKind::Inside,
                    );
                    centered_galley(ui, state_r, state_g, TEXT);

                    ui.add_space(10.0);
                    let heading_txt = if let Some(ver) = &app.update {
                        format!("Dropfast v{ver} is ready")
                    } else {
                        "Dropfast Desktop".to_owned()
                    };
                    label(ui, ui.cursor().min, Align2::LEFT_TOP, &heading_txt, bold(20.0), TEXT, inner_w);
                    ui.add_space(28.0);
                    paragraph(ui, &app.update_status, sans(13.0), MUTED, 3);
                    ui.add_space(16.0);

                    let (actions, _) = ui.allocate_exact_size(vec2(inner_w, 40.0), Sense::hover());
                    let primary_at = actions.min;
                    let (primary_icon, primary_text, primary_action, enabled) = if app.updating {
                        (icon::ARROW_CIRCLE_UP, "Downloading...".to_owned(), None, false)
                    } else if let Some(ver) = &app.update {
                        match crate::update::plan() {
                            crate::update::Plan::InPlace => (
                                icon::ARROW_CIRCLE_UP,
                                format!("Install v{ver}"),
                                Some(Action::GetUpdate),
                                true,
                            ),
                            _ => (
                                icon::ARROW_SQUARE_OUT,
                                format!("Download v{ver}"),
                                Some(Action::OpenRelease),
                                true,
                            ),
                        }
                    } else if app.update_checking {
                        (icon::CLOCK_COUNTER_CLOCKWISE, "Checking...".to_owned(), None, false)
                    } else {
                        (icon::ARROW_CIRCLE_UP, "Check for updates".to_owned(), Some(Action::CheckUpdate), true)
                    };
                    if pill(ui, primary_at, Id::new("updates-primary"), primary_icon, &primary_text, true).clicked()
                        && enabled
                        && let Some(action) = primary_action
                    {
                        out.push(action);
                    }
                    let secondary_at = pos2(primary_at.x + 196.0, primary_at.y);
                    if pill(ui, secondary_at, Id::new("updates-github"), icon::ARROW_SQUARE_OUT, "GitHub releases", false).clicked() {
                        out.push(Action::OpenRelease);
                    }
                });
            top_edge_highlight(ui.painter(), status_card.response.rect, 18.0);

            ui.add_space(20.0);
            let render_group = |ui: &mut Ui, heading: &str, items: &[String]| {
                if items.is_empty() {
                    return;
                }
                let (hr, _) = ui.allocate_exact_size(vec2(inner_w, 20.0), Sense::hover());
                ui.painter().text(hr.left_center(), Align2::LEFT_CENTER, heading, medium(10.5), FAINT);
                ui.add_space(6.0);
                for item in items {
                    let text_w = inner_w - 58.0;
                    let mut job = LayoutJob::default();
                    job.wrap = TextWrapping::wrap_at_width(text_w);
                    job.append(
                        item.as_str(),
                        0.0,
                        egui::TextFormat {
                            font_id: sans(13.0),
                            color: Color32::from_rgb(228, 229, 234),
                            line_height: Some(18.5),
                            ..Default::default()
                        },
                    );
                    let galley = ui.painter().layout_job(job);
                    let row_h = (galley.size().y + 18.0).max(44.0);
                    let (row, _) = ui.allocate_exact_size(vec2(inner_w, row_h), Sense::hover());
                    ui.painter().rect(
                        row,
                        12.0,
                        veil(0.055),
                        Stroke::new(1.0_f32, veil(0.08)),
                        StrokeKind::Inside,
                    );
                    let badge = pos2(row.left() + 24.0, row.center().y);
                    ui.painter().circle_filled(badge, 13.0, veil(0.10));
                    ui.painter().text(badge, Align2::CENTER_CENTER, note_icon(item), glyph(13.0), ACCENT);
                    ui.painter().galley(
                        pos2(row.left() + 48.0, row.center().y - galley.size().y * 0.5),
                        galley,
                        TEXT,
                    );
                    ui.add_space(8.0);
                }
            };

            let notes_card = Frame::new()
                .fill(card_fill)
                .stroke(Stroke::new(1.0_f32, veil(0.18)))
                .corner_radius(CornerRadius::same(18))
                .inner_margin(Margin::same(24))
                .show(ui, |ui| {
                    ui.set_width(inner_w);
                    let (hr, _) = ui.allocate_exact_size(vec2(inner_w, 28.0), Sense::hover());
                    ui.painter().text(
                        hr.left_center(),
                        Align2::LEFT_CENTER,
                        format!("What's new in v{VERSION}"),
                        bold(18.0),
                        TEXT,
                    );
                    ui.add_space(12.0);
                    render_group(ui, "SEARCH & DESKTOP", &general);
                    if !general.is_empty() && !android.is_empty() {
                        ui.add_space(8.0);
                    }
                    render_group(ui, "ANDROID", &android);
                });
            top_edge_highlight(ui.painter(), notes_card.response.rect, 18.0);

            if app.beta_supported {
                ui.add_space(20.0);
                updates_section(ui, app, out);
            }
        });
    });
}

fn local_clock_pair() -> (String, String) {
    #[cfg(windows)]
    {
        #[repr(C)]
        struct SystemTime {
            year: u16,
            month: u16,
            day_of_week: u16,
            day: u16,
            hour: u16,
            minute: u16,
            second: u16,
            milliseconds: u16,
        }
        unsafe extern "system" {
            fn GetLocalTime(lp: *mut SystemTime);
        }
        let mut st = SystemTime {
            year: 0,
            month: 0,
            day_of_week: 0,
            day: 0,
            hour: 0,
            minute: 0,
            second: 0,
            milliseconds: 0,
        };
        unsafe { GetLocalTime(&mut st) };
        let months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
        let days = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
        let m = months.get(st.month.saturating_sub(1) as usize).copied().unwrap_or("");
        let d = days.get(st.day_of_week as usize).copied().unwrap_or("");
        return (format!("{:02}:{:02}", st.hour, st.minute), format!("{d}, {} {m}", st.day));
    }
    #[cfg(not(windows))]
    {
        let secs = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0);
        let h = (secs / 3600) % 24;
        let m = (secs / 60) % 60;
        (format!("{h:02}:{m:02}"), "UTC".to_owned())
    }
}

fn fullscreen_lyrics_overlay(app: &App, ctx: &egui::Context, out: &mut Vec<Action>) {
    if !app.lyrics_fullscreen || app.quiz_hiding_track() {
        return;
    }
    let Some(item) = app.now_playing() else { return };
    if ctx.input(|i| i.key_pressed(Key::Escape)) {
        out.push(Action::ToggleFullscreenLyrics(false));
        return;
    }
    let cover = app.saved.covers.of(item);
    let cover_tint = app.art.get(ctx, cover, 1.0).map(|picture| picture.tint);
    let palette = song_vibe_palette(Some(item), cover_tint);
    let bg_fill = smoked_surface_rgb(backdrop_tint(app, ctx));
    let (time_txt, date_txt) = local_clock_pair();
    let position = app.player.position_ms();
    let duration = app.player.duration_ms().max(1);
    let frac = (position as f32 / duration as f32).clamp(0.0, 1.0);
    let lyrics = app
        .lyrics
        .as_ref()
        .filter(|(id, _)| id == &item.video_id)
        .and_then(|(_, words)| match words {
            Words::Ready(l) => Some(l),
            _ => None,
        });
    let sung = lyrics
        .filter(|l| l.synced)
        .and_then(|l| l.lines.iter().rposition(|(start, _)| *start <= position));

    egui::Area::new(Id::new("fullscreen-lyrics"))
        .order(egui::Order::Foreground)
        .fixed_pos(ctx.content_rect().min)
        .show(ctx, |ui| {
            let rect = ctx.content_rect();
            ui.set_min_size(rect.size());
            let painter = ui.painter();
            painter.rect_filled(rect, 0.0, bg_fill);
            if let Some(pic) = app.art.get(ctx, cover, 1.0) {
                let mut mesh = egui::Mesh::with_texture(pic.id);
                mesh.add_rect_with_uv(
                    rect,
                    Rect::from_min_max(pos2(0.08, 0.08), pos2(0.92, 0.92)),
                    Color32::from_white_alpha(68),
                );
                painter.add(Shape::mesh(mesh));
            }
            gradient(
                painter,
                rect,
                [
                    bg_fill.gamma_multiply(0.55),
                    bg_fill.gamma_multiply(0.45),
                    bg_fill.gamma_multiply(0.82),
                    bg_fill.gamma_multiply(0.90),
                ],
            );

            let close_r = Rect::from_center_size(pos2(rect.right() - 36.0, rect.top() + 34.0), Vec2::splat(36.0));
            if icon_button(ui, close_r, Id::new("fs-lyrics-close"), icon::X, glyph(18.0), TEXT, "Close").clicked() {
                out.push(Action::ToggleFullscreenLyrics(false));
            }
            let style_txt = match app.saved.lyric_style {
                LyricStyle::Stacked => "Stacked",
                LyricStyle::Classic => "Classic",
            };
            let sw_r = Rect::from_min_size(pos2(close_r.left() - 114.0, close_r.center().y - 16.0), vec2(102.0, 32.0));
            let sw_resp = ui.interact(sw_r, Id::new("fs-lyric-style"), Sense::click());
            let sw_hov = hover_of(ui, &sw_resp);
            painter.rect(sw_r, 16.0, veil(0.10 + 0.08 * sw_hov), Stroke::new(1.0_f32, veil(0.20)), StrokeKind::Inside);
            painter.text(sw_r.center(), Align2::CENTER_CENTER, style_txt, medium(12.0), TEXT);
            if sw_resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                let next = match app.saved.lyric_style {
                    LyricStyle::Stacked => LyricStyle::Classic,
                    LyricStyle::Classic => LyricStyle::Stacked,
                };
                out.push(Action::SetLyricStyle(next));
            }
            painter.text(
                pos2(rect.center().x, rect.top() + 32.0),
                Align2::CENTER_CENTER,
                format!("{date_txt}  {time_txt}"),
                medium(12.0),
                MUTED,
            );

            let center_w = (rect.width() * 0.78).clamp(380.0, 1040.0);
            match (lyrics, app.saved.lyric_style) {
                (Some(l), LyricStyle::Stacked) if !l.lines.is_empty() => {
                    let active_idx = sung.unwrap_or(0);
                    let prev_txt = active_idx.checked_sub(1).and_then(|i| l.lines.get(i)).map(|(_, t)| t.as_str()).unwrap_or("");
                    let (start_ms, cur_txt) = &l.lines[active_idx];
                    let next_txt = l.lines.get(active_idx + 1).map(|(_, t)| t.as_str()).unwrap_or("");
                    let accent = palette[active_idx % palette.len()];
                    let secondary = palette[(active_idx + 1) % palette.len()];
                    let words: Vec<&str> = cur_txt.split_whitespace().collect();
                    let next_start = l.lines.get(active_idx + 1).map_or(start_ms.saturating_add(4500), |(t, _)| *t);
                    let span = next_start.saturating_sub(*start_ms).max(500) as f32;
                    let line_prog = ((position.saturating_sub(*start_ms)) as f32 / span).clamp(0.0, 1.0);
                    let mid_y = rect.center().y - 36.0;
                    if !prev_txt.is_empty() {
                        let pg = fit(ui, prev_txt, medium(26.0), TEXT.gamma_multiply(0.32), center_w, 1);
                        painter.galley(pos2(rect.center().x - pg.size().x * 0.5, mid_y - 122.0), pg, TEXT.gamma_multiply(0.32));
                    }
                    if words.len() >= 3 {
                        let cut = (words.len() * 2 / 3).max(1);
                        let top = words[..cut].join(" ").to_uppercase();
                        let bot = words[cut..].join(" ").to_uppercase();
                        let tg = fit(ui, &top, display(72.0), TEXT, center_w, 2);
                        let bg = fit(ui, &bot, display(82.0), accent, center_w, 2);
                        let t_origin = pos2(rect.center().x - tg.size().x * 0.5, mid_y - tg.size().y + 6.0);
                        let b_origin = pos2(rect.center().x - bg.size().x * 0.5, mid_y + 6.0);
                        let clip = rect.expand(8.0);
                        painter.galley_with_override_text_color(t_origin, tg.clone(), TEXT.gamma_multiply(0.38));
                        paint_feathered_galley(painter, clip, t_origin, &tg, TEXT, (line_prog * 1.45).clamp(0.0, 1.0), 1.0);
                        painter.galley_with_override_text_color(b_origin, bg.clone(), accent.gamma_multiply(0.36));
                        paint_feathered_galley(painter, clip, b_origin, &bg, accent, ((line_prog - 0.35) / 0.65).clamp(0.0, 1.0), 1.0);
                    } else {
                        let main_g = fit(ui, &cur_txt.to_uppercase(), display(78.0), secondary, center_w, 2);
                        let orig = pos2(rect.center().x - main_g.size().x * 0.5, mid_y - main_g.size().y * 0.5);
                        painter.galley_with_override_text_color(orig, main_g.clone(), secondary.gamma_multiply(0.36));
                        paint_feathered_galley(painter, rect.expand(8.0), orig, &main_g, secondary, line_prog, 1.0);
                    }
                    if !next_txt.is_empty() {
                        let ng = fit(ui, next_txt, medium(24.0), TEXT.gamma_multiply(0.42), center_w, 1);
                        painter.galley(pos2(rect.center().x - ng.size().x * 0.5, mid_y + 114.0), ng, TEXT.gamma_multiply(0.42));
                    }
                }
                (Some(l), LyricStyle::Classic) if !l.lines.is_empty() => {
                    let active_idx = sung.unwrap_or(0);
                    let start = active_idx.saturating_sub(3);
                    let end = (active_idx + 4).min(l.lines.len());
                    let base_y = rect.center().y - ((end - start) as f32 * 44.0) * 0.5 - 20.0;
                    for (slot, i) in (start..end).enumerate() {
                        let txt = &l.lines[i].1;
                        if txt.is_empty() {
                            continue;
                        }
                        let is_cur = i == active_idx;
                        let col = if is_cur { palette[i % palette.len()] } else { TEXT.gamma_multiply(0.38) };
                        let g = fit(ui, txt, if is_cur { bold(32.0) } else { medium(21.0) }, col, center_w, 1);
                        painter.galley(pos2(rect.center().x - g.size().x * 0.5, base_y + slot as f32 * 44.0), g, col);
                    }
                }
                _ => {
                    let g = fit(ui, "No synced lyrics for this track", medium(24.0), MUTED, center_w, 1);
                    painter.galley(pos2(rect.center().x - g.size().x * 0.5, rect.center().y - 30.0), g, MUTED);
                }
            }

            let arc_w = (rect.width() * 0.44).clamp(280.0, 560.0);
            let arc_y = rect.bottom() - 122.0;
            let arc_steps = 40usize;
            let mut full_arc = Vec::with_capacity(arc_steps + 1);
            let mut done_arc = Vec::new();
            for s in 0..=arc_steps {
                let t = s as f32 / arc_steps as f32;
                let x = rect.center().x - arc_w * 0.5 + t * arc_w;
                let curve = (t - 0.5) * 2.0;
                let y = arc_y - curve * curve * 14.0;
                let pt = pos2(x, y);
                full_arc.push(pt);
                if t <= frac {
                    done_arc.push(pt);
                }
            }
            painter.add(Shape::line(full_arc, Stroke::new(2.0_f32, veil(0.22))));
            if done_arc.len() >= 2 {
                let last = *done_arc.last().unwrap();
                painter.add(Shape::line(done_arc, Stroke::new(2.5_f32, ACCENT)));
                painter.circle_filled(last, 4.5, TEXT);
            }
            let seek_r = Rect::from_center_size(pos2(rect.center().x, arc_y - 6.0), vec2(arc_w, 28.0));
            let seek_resp = ui.interact(seek_r, Id::new("fs-lyrics-seek"), Sense::click_and_drag());
            if (seek_resp.clicked() || seek_resp.dragged())
                && let Some(ptr) = seek_resp.interact_pointer_pos()
            {
                let f = ((ptr.x - seek_r.left()) / seek_r.width()).clamp(0.0, 1.0);
                out.push(Action::Seek((f * duration as f32) as u64));
            }
            painter.text(pos2(rect.center().x - arc_w * 0.5, arc_y + 10.0), Align2::LEFT_CENTER, clock(position), sans(11.5), MUTED);
            painter.text(pos2(rect.center().x + arc_w * 0.5, arc_y + 10.0), Align2::RIGHT_CENTER, clock(duration), sans(11.5), MUTED);
            painter.text(pos2(rect.center().x, arc_y + 30.0), Align2::CENTER_CENTER, &item.title, bold(15.0), TEXT);
            painter.text(pos2(rect.center().x, arc_y + 49.0), Align2::CENTER_CENTER, &item.subtitle, sans(12.5), MUTED);

            let cy = rect.bottom() - 42.0;
            let play_r = Rect::from_center_size(pos2(rect.center().x, cy), Vec2::splat(42.0));
            if icon_button(
                ui,
                play_r,
                Id::new("fs-lyrics-play"),
                if app.playing() { icon::PAUSE } else { icon::PLAY },
                solid(20.0),
                TEXT,
                "Play / Pause",
            )
            .clicked()
            {
                out.push(Action::Toggle);
            }
            if icon_button(ui, Rect::from_center_size(pos2(rect.center().x - 52.0, cy), Vec2::splat(34.0)), Id::new("fs-prev"), icon::SKIP_BACK, solid(16.0), MUTED, "Previous").clicked() {
                out.push(Action::Previous);
            }
            if icon_button(ui, Rect::from_center_size(pos2(rect.center().x + 52.0, cy), Vec2::splat(34.0)), Id::new("fs-next"), icon::SKIP_FORWARD, solid(16.0), MUTED, "Next").clicked() {
                out.push(Action::Next);
            }
            if app.playing() {
                ctx.request_repaint_after(Duration::from_millis(50));
            }
        });
}

fn sleep_clock_overlay(app: &App, ctx: &egui::Context, out: &mut Vec<Action>) {
    if !app.sleep_clock_open {
        return;
    }
    if ctx.input(|i| i.key_pressed(Key::Escape)) {
        out.push(Action::ToggleSleepClock(false));
        return;
    }
    let (time_txt, date_txt) = local_clock_pair();
    let bg_fill = smoked_surface_rgb(backdrop_tint(app, ctx));
    egui::Area::new(Id::new("sleep-clock"))
        .order(egui::Order::Foreground)
        .fixed_pos(ctx.content_rect().min)
        .show(ctx, |ui| {
            let rect = ctx.content_rect();
            ui.set_min_size(rect.size());
            let painter = ui.painter();
            painter.rect_filled(rect, 0.0, bg_fill);
            if let Some(cover) = liquid_backdrop_cover(app)
                && let Some(pic) = app.art.get(ctx, cover, 1.0)
            {
                let mut mesh = egui::Mesh::with_texture(pic.id);
                mesh.add_rect_with_uv(
                    rect,
                    Rect::from_min_max(pos2(0.08, 0.08), pos2(0.92, 0.92)),
                    Color32::from_white_alpha(86),
                );
                painter.add(Shape::mesh(mesh));
            }
            gradient(
                painter,
                rect,
                [
                    bg_fill.gamma_multiply(0.45),
                    bg_fill.gamma_multiply(0.35),
                    bg_fill.gamma_multiply(0.75),
                    bg_fill.gamma_multiply(0.85),
                ],
            );
            let close_r = Rect::from_center_size(pos2(rect.right() - 36.0, rect.top() + 34.0), Vec2::splat(36.0));
            if icon_button(ui, close_r, Id::new("sleep-clock-close"), icon::X, glyph(18.0), MUTED, "Close clock").clicked() {
                out.push(Action::ToggleSleepClock(false));
            }
            painter.text(pos2(rect.center().x, rect.center().y - 108.0), Align2::CENTER_CENTER, &date_txt, medium(18.0), MUTED);
            painter.text(pos2(rect.center().x, rect.center().y), Align2::CENTER_CENTER, &time_txt, display(180.0), TEXT.gamma_multiply(0.94));
            if let Some(item) = app.now_playing() {
                painter.text(pos2(rect.center().x, rect.center().y + 102.0), Align2::CENTER_CENTER, format!("{} · {}", item.title, item.subtitle), medium(14.5), MUTED);
            }
            if let Some(mins) = app.sleep.minutes_left(Instant::now()) {
                painter.text(pos2(rect.center().x, rect.center().y + 128.0), Align2::CENTER_CENTER, format!("Sleep timer · {mins}m remaining"), sans(12.5), ACCENT);
            }
            ctx.request_repaint_after(Duration::from_secs(5));
        });
}

fn initial_of(name: &str) -> String {
    name.trim()
        .chars()
        .next()
        .map(|c| c.to_ascii_uppercase().to_string())
        .unwrap_or_else(|| "D".to_owned())
}

fn avatar_color(seed: &str) -> Color32 {
    const PALETTE: [u32; 7] = [0x5BA8F7, 0x52C992, 0xF0BA58, 0xEC7BA2, 0xB38BFF, 0xF2846E, 0x66D2E6];
    let hash = seed.bytes().fold(2166136261u32, |h, b| (h ^ b as u32).wrapping_mul(16777619));
    rgb(PALETTE[(hash as usize) % PALETTE.len()])
}

fn draw_user_avatar(ui: &Ui, art: &Art, rect: Rect, name: &str, avatar_url: &str, tint: Color32) {
    let radius = rect.width() * 0.5;
    if (avatar_url.starts_with("https://") || avatar_url.starts_with("http://"))
        && let Some(picture) = art.get(ui.ctx(), avatar_url, rect.width())
    {
        egui::Image::from_texture((picture.id, rect.size()))
            .corner_radius(CornerRadius::same(radius.round().clamp(1.0, 255.0) as u8))
            .paint_at(ui, rect);
        ui.painter().circle_stroke(rect.center(), radius, Stroke::new(1.0_f32, veil(0.22)));
        return;
    }
    ui.painter().circle(rect.center(), radius, tint.gamma_multiply(0.24), Stroke::new(1.0_f32, tint.gamma_multiply(0.45)));
    ui.painter().text(rect.center(), Align2::CENTER_CENTER, initial_of(name), bold((rect.width() * 0.43).clamp(9.5, 18.0)), tint);
}

fn reaction_icon(kind: &str) -> &'static str {
    match kind {
        "heart" => icon::HEART,
        "fire" => icon::FIRE,
        "star" | "clap" => icon::STAR,
        "music" => icon::MUSIC_NOTES,
        _ => icon::SPARKLE,
    }
}

fn draw_countdown_ring(
    painter: &egui::Painter,
    center: Pos2,
    radius: f32,
    frac: f32,
    color: Color32,
    revealed: bool,
) {
    let ticks = 48usize;
    let tick_inner = radius + 9.0;
    let tick_outer = radius + 15.0;
    for i in 0..ticks {
        let angle = -std::f32::consts::FRAC_PI_2 + (i as f32 / ticks as f32) * std::f32::consts::TAU;
        let dir = vec2(angle.cos(), angle.sin());
        let lit = (i as f32 / ticks as f32) <= frac.clamp(0.0, 1.0);
        let stroke_col = if revealed {
            color.gamma_multiply(0.55)
        } else if lit {
            color.gamma_multiply(0.85)
        } else {
            veil(0.14)
        };
        let len_boost = if i % 4 == 0 { 2.0 } else { 0.0 };
        painter.line_segment(
            [center + dir * tick_inner, center + dir * (tick_outer + len_boost)],
            Stroke::new(if i % 4 == 0 { 2.2_f32 } else { 1.4_f32 }, stroke_col),
        );
    }

    let segs = 72usize;
    let track_pts: Vec<Pos2> = (0..=segs)
        .map(|i| {
            let a = (i as f32 / segs as f32) * std::f32::consts::TAU;
            center + vec2(a.cos(), a.sin()) * radius
        })
        .collect();
    painter.add(Shape::line(track_pts, Stroke::new(7.0_f32, veil(0.12))));

    let clamped = frac.clamp(0.0, 1.0);
    if clamped > 0.005 {
        let arc_segs = ((segs as f32 * clamped).ceil() as usize).max(2);
        let arc_pts: Vec<Pos2> = (0..=arc_segs)
            .map(|i| {
                let t = i as f32 / arc_segs as f32;
                let a = -std::f32::consts::FRAC_PI_2 + t * clamped * std::f32::consts::TAU;
                center + vec2(a.cos(), a.sin()) * radius
            })
            .collect();
        painter.add(Shape::line(arc_pts, Stroke::new(7.0_f32, color)));
    }
    painter.circle_filled(center, radius - 14.0, veil(0.04));
}

fn together_view(ui: &mut Ui, app: &mut App, out: &mut Vec<Action>) {
    let full = ui.available_width();
    let width = full.min(1040.0);
    let pad_x = ((full - width) * 0.5).max(0.0);
    let card_fill = glass_card_fill(app, ui.ctx());
    let pill_fill = glass_pill_fill(app, ui.ctx());
    let accent = accent_color(app, ui.ctx());
    let copied_at = Id::new("listen-copied-badge");

    ui.horizontal(|ui| {
        if pad_x > 0.0 {
            ui.add_space(pad_x);
        }
        ui.vertical(|ui| {
            ui.set_width(width);
            ui.add_space(8.0);
            if let Some(room) = app.listen.state.clone() {
                let is_copied = ui
                    .data(|d| d.get_temp::<f64>(copied_at))
                    .is_some_and(|t| ui.input(|i| i.time) - t < 1.6);

                let (hr, _) = ui.allocate_exact_size(vec2(width, 52.0), Sense::hover());
                label(ui, hr.left_center() + vec2(0.0, 2.0), Align2::LEFT_CENTER, &room.name, display(42.0), shade(0.55), width - 120.0);
                label(ui, hr.left_center(), Align2::LEFT_CENTER, &room.name, display(42.0), TEXT, width - 120.0);
                let sync_slot = Rect::from_center_size(pos2(hr.right() - 56.0, hr.center().y), Vec2::splat(36.0));
                ui.painter().circle(sync_slot.center(), 18.0, pill_fill, Stroke::new(1.0_f32, veil(0.24)));
                if icon_button(ui, sync_slot, Id::new("room-sync"), icon::ARROWS_CLOCKWISE, glyph(15.5), TEXT, "Sync room").clicked() {
                    out.push(Action::ListenSyncNow);
                }
                let leave_slot = Rect::from_center_size(pos2(hr.right() - 14.0, hr.center().y), Vec2::splat(36.0));
                ui.painter().circle(leave_slot.center(), 18.0, pill_fill, Stroke::new(1.0_f32, veil(0.24)));
                if icon_button(ui, leave_slot, Id::new("room-leave"), icon::SIGN_OUT, glyph(15.5), rgb(0xF07B7B), "Leave room").clicked() {
                    out.push(Action::ListenLeave);
                }

                ui.add_space(6.0);
                let (mr, _) = ui.allocate_exact_size(vec2(width, 30.0), Sense::hover());
                let mut mx = mr.left();
                let my = mr.center().y;
                let listen_txt = format!("{} listening", room.members.len());
                let lg = ui.painter().layout_no_wrap(listen_txt, medium(12.5), TEXT);
                let lp_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2(lg.size().x + 36.0, 26.0));
                ui.painter().rect(lp_r, 13.0, pill_fill, Stroke::new(1.0_f32, veil(0.20)), StrokeKind::Inside);
                ui.painter().circle_filled(pos2(lp_r.left() + 14.0, my), 4.0, rgb(0x4AD48F));
                ui.painter().galley(pos2(lp_r.left() + 24.0, my - lg.size().y * 0.5), lg, TEXT);
                mx = lp_r.right() + 8.0;

                if app.listen.is_host() {
                    let hg = ui.painter().layout_no_wrap("Host".to_owned(), medium(12.5), rgb(0xF0BA58));
                    let hp_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2(hg.size().x + 38.0, 26.0));
                    ui.painter().rect(hp_r, 13.0, pill_fill, Stroke::new(1.0_f32, rgb(0xF0BA58).gamma_multiply(0.35)), StrokeKind::Inside);
                    ui.painter().text(pos2(hp_r.left() + 14.0, my), Align2::CENTER_CENTER, icon::CROWN, glyph(13.0), rgb(0xF0BA58));
                    ui.painter().galley(pos2(hp_r.left() + 25.0, my - hg.size().y * 0.5), hg, rgb(0xF0BA58));
                    mx = hp_r.right() + 8.0;
                } else {
                    let mg = ui.painter().layout_no_wrap("Member".to_owned(), sans(12.5), MUTED);
                    let mp_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2(mg.size().x + 24.0, 26.0));
                    ui.painter().rect(mp_r, 13.0, pill_fill, Stroke::new(1.0_f32, veil(0.20)), StrokeKind::Inside);
                    centered_galley(ui, mp_r, mg, MUTED);
                    mx = mp_r.right() + 8.0;
                }

                let sync_txt = if app.listen.sync_status.is_empty() {
                    if app.listen.is_host() { "Host controlling".to_owned() } else { "Auto-synced".to_owned() }
                } else {
                    app.listen.sync_status.clone()
                };
                let sync_color = if sync_txt.contains("Synced") || sync_txt.contains("Host") {
                    rgb(0x4AD48F)
                } else {
                    rgb(0xF0BA58)
                };
                let sg = ui.painter().layout_no_wrap(sync_txt, medium(12.0), TEXT);
                let sp_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2(sg.size().x + 34.0, 26.0));
                if sp_r.right() < mr.right() - 120.0 {
                    ui.painter().rect(sp_r, 13.0, pill_fill, Stroke::new(1.0_f32, sync_color.gamma_multiply(0.32)), StrokeKind::Inside);
                    ui.painter().circle_filled(pos2(sp_r.left() + 13.0, my), 3.8, sync_color);
                    ui.painter().galley(pos2(sp_r.left() + 23.0, my - sg.size().y * 0.5), sg, TEXT);
                    mx = sp_r.right() + 8.0;
                }

                let code_lbl = if is_copied { "Copied!".to_owned() } else { room.code.clone() };
                let cg = ui.painter().layout_no_wrap(code_lbl, bold(12.5), if is_copied { ON_ACCENT } else { TEXT });
                let code_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2(cg.size().x + 36.0, 26.0));
                let code_resp = ui.interact(code_r, Id::new("room-copy"), Sense::click());
                let code_fill = if is_copied { accent } else { pill_fill };
                ui.painter().rect(code_r, 13.0, code_fill, Stroke::new(1.0_f32, veil(0.22)), StrokeKind::Inside);
                ui.painter().galley(pos2(code_r.left() + 12.0, my - cg.size().y * 0.5), cg, if is_copied { ON_ACCENT } else { TEXT });
                ui.painter().text(pos2(code_r.right() - 14.0, my), Align2::CENTER_CENTER, if is_copied { icon::CHECK } else { icon::COPY }, glyph(12.0), if is_copied { ON_ACCENT } else { MUTED });
                if code_resp.on_hover_text("Copy room code").on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    ui.ctx().copy_text(room.code.clone());
                    let now = ui.input(|i| i.time);
                    ui.data_mut(|d| d.insert_temp(copied_at, now));
                }
                mx = code_r.right() + 8.0;

                if let Some(lan) = &app.listen.lan_url {
                    let lan_g = ui.painter().layout_no_wrap(lan.clone(), sans(11.5), MUTED);
                    let lan_r = Rect::from_min_size(pos2(mx, my - 13.0), vec2((lan_g.size().x + 48.0).min(mr.right() - mx), 26.0));
                    if lan_r.width() > 90.0 {
                        let lan_resp = ui.interact(lan_r, Id::new("room-copy-lan"), Sense::click());
                        ui.painter().rect(lan_r, 13.0, pill_fill, Stroke::new(1.0_f32, veil(0.18)), StrokeKind::Inside);
                        ui.painter().text(pos2(lan_r.left() + 12.0, my), Align2::CENTER_CENTER, icon::WIFI_HIGH, glyph(12.0), accent);
                        label(ui, pos2(lan_r.left() + 24.0, my), Align2::LEFT_CENTER, lan, sans(11.5), MUTED, lan_r.width() - 44.0);
                        ui.painter().text(pos2(lan_r.right() - 12.0, my), Align2::CENTER_CENTER, icon::COPY, glyph(11.5), FAINT);
                        if lan_resp.on_hover_text("Copy Wi-Fi host URL for friends").on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                            ui.ctx().copy_text(lan.clone());
                            let now = ui.input(|i| i.time);
                            ui.data_mut(|d| d.insert_temp(copied_at, now));
                        }
                    }
                }

                ui.add_space(18.0);
                let hero_inner = width - 48.0;
                let hero = Frame::new()
                    .fill(card_fill)
                    .stroke(Stroke::new(1.0_f32, veil(0.22)))
                    .corner_radius(CornerRadius::same(22))
                    .inner_margin(Margin::same(24))
                    .show(ui, |ui| {
                        ui.set_width(hero_inner);
                        ui.horizontal(|ui| {
                            let art_sz = 148.0;
                            let (art_r, _) = ui.allocate_exact_size(Vec2::splat(art_sz), Sense::hover());
                            ui.painter().add(
                                Shadow { offset: [0, 8], blur: 28, spread: 0, color: shade(0.38) }
                                    .as_shape(art_r, 18.0),
                            );
                            if let Some(track) = &room.now_playing {
                                if !track.thumb.is_empty() {
                                    artwork(ui, &app.art, &track.thumb, art_r, 18.0);
                                } else {
                                    ui.painter().rect_filled(art_r, 18.0, accent.gamma_multiply(0.14));
                                    ui.painter().text(art_r.center(), Align2::CENTER_CENTER, icon::MUSIC_NOTES, glyph(40.0), accent);
                                }
                            } else {
                                ui.painter().rect(art_r, 18.0, veil(0.05), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
                                ui.painter().text(art_r.center(), Align2::CENTER_CENTER, icon::BROADCAST, glyph(40.0), MUTED);
                            }
                            ui.painter().rect_stroke(art_r, 18.0, Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);

                            ui.add_space(24.0);
                            let col_w = (hero_inner - art_sz - 24.0).max(200.0);
                            ui.vertical(|ui| {
                                ui.set_width(col_w);
                                ui.add_space(2.0);
                                if let Some(track) = &room.now_playing {
                                    label(ui, ui.cursor().min, Align2::LEFT_TOP, "Now playing", medium(12.0), accent, col_w);
                                    ui.add_space(18.0);
                                    label(ui, ui.cursor().min, Align2::LEFT_TOP, &track.title, display(30.0), TEXT, col_w);
                                    ui.add_space(36.0);
                                    label(ui, ui.cursor().min, Align2::LEFT_TOP, &track.artist, sans(14.5), MUTED, col_w);
                                    ui.add_space(22.0);
                                    let (rr, _) = ui.allocate_exact_size(vec2(col_w, 24.0), Sense::hover());
                                    let av = Rect::from_min_size(rr.min, Vec2::splat(22.0));
                                    let req_member = room.members.iter().find(|m| m.name == track.requested_by);
                                    let req_avatar = req_member.map_or("", |m| m.avatar.as_str());
                                    let req_tint = req_member.map_or_else(|| avatar_color(&track.requested_by), |m| if m.is_host { rgb(0xF0BA58) } else { avatar_color(&m.id) });
                                    draw_user_avatar(ui, &app.art, av, &track.requested_by, req_avatar, req_tint);
                                    label(ui, pos2(av.right() + 8.0, rr.center().y), Align2::LEFT_CENTER, &format!("Requested by {}", track.requested_by), sans(12.5), FAINT, col_w - 36.0);
                                } else {
                                    label(ui, ui.cursor().min, Align2::LEFT_TOP, "Room ready", medium(12.0), accent, col_w);
                                    ui.add_space(18.0);
                                    label(ui, ui.cursor().min, Align2::LEFT_TOP, "No track playing yet", display(26.0), TEXT, col_w);
                                    ui.add_space(34.0);
                                    paragraph(ui, "Play any song in Dropfast, then press Queue current song to start listening together.", sans(13.5), MUTED, 2);
                                }

                                ui.add_space(14.0);
                                let (arow, _) = ui.allocate_exact_size(vec2(col_w, 42.0), Sense::hover());
                                let mut ax = arow.left();
                                if app.listen.is_host() {
                                    if room.now_playing.is_some() {
                                        let pp_icon = if room.playing { icon::PAUSE } else { icon::PLAY };
                                        let pp_lbl = if room.playing { "Pause all" } else { "Play all" };
                                        let pp_btn = pill(ui, pos2(ax, arow.top()), Id::new("room-host-pp"), pp_icon, pp_lbl, true);
                                        if pp_btn.clicked() {
                                            out.push(Action::ListenHostPlayPause);
                                        }
                                        ax = pp_btn.rect.right() + 8.0;
                                    }
                                    if app.now_playing().is_some() {
                                        let cast_btn = pill(ui, pos2(ax, arow.top()), Id::new("room-host-cast"), icon::BROADCAST, "Play now", room.now_playing.is_none());
                                        if cast_btn.clicked() {
                                            out.push(Action::ListenHostSetCurrent);
                                        }
                                        ax = cast_btn.rect.right() + 8.0;
                                    }
                                    if room.now_playing.is_some() {
                                        let next_btn = pill(ui, pos2(ax, arow.top()), Id::new("room-host-next"), icon::SKIP_FORWARD, "Skip", false);
                                        if next_btn.clicked() {
                                            out.push(Action::ListenHostNext);
                                        }
                                        ax = next_btn.rect.right() + 8.0;
                                    }
                                }
                                let queue_btn = pill(ui, pos2(ax, arow.top()), Id::new("room-req-cur"), icon::MUSIC_NOTES, "Queue current", !app.listen.is_host());
                                if queue_btn.clicked() {
                                    out.push(Action::ListenRequestCurrent);
                                }
                                let bar_x = queue_btn.rect.right() + 12.0;
                                if room.now_playing.is_some() && !app.listen.is_host() && arow.right() - bar_x > 180.0 {
                                    let skip_strip = Rect::from_min_max(pos2(bar_x, arow.top()), pos2(arow.right(), arow.bottom()));
                                    ui.painter().rect(skip_strip, 21.0, veil(0.06), Stroke::new(1.0_f32, veil(0.12)), StrokeKind::Inside);
                                    label(ui, pos2(skip_strip.left() + 16.0, skip_strip.center().y), Align2::LEFT_CENTER, "Vote skip", medium(12.5), MUTED, 70.0);
                                    let needed = room.skip_needed.max(1);
                                    let frac = (room.skip_votes as f32 / needed as f32).clamp(0.0, 1.0);
                                    let prog_l = skip_strip.left() + 86.0;
                                    let prog_r = (skip_strip.right() - 102.0).max(prog_l + 30.0);
                                    let prog = Rect::from_min_max(pos2(prog_l, skip_strip.center().y - 3.0), pos2(prog_r, skip_strip.center().y + 3.0));
                                    ui.painter().rect_filled(prog, 3.0, veil(0.16));
                                    if frac > 0.0 {
                                        ui.painter().rect_filled(Rect::from_min_size(prog.min, vec2(prog.width() * frac, 6.0)), 3.0, accent);
                                    }
                                    label(ui, pos2(prog_r + 8.0, skip_strip.center().y), Align2::LEFT_CENTER, &format!("{}/{}", room.skip_votes, needed), medium(12.0), TEXT, 32.0);
                                    let vbtn = Rect::from_min_size(pos2(skip_strip.right() - 52.0, skip_strip.center().y - 14.0), vec2(44.0, 28.0));
                                    let vr = ui.interact(vbtn, Id::new("room-skip"), Sense::click());
                                    ui.painter().rect_filled(vbtn, 14.0, TEXT.lerp_to_gamma(accent, hover_of(ui, &vr) * 0.25));
                                    ui.painter().text(vbtn.center(), Align2::CENTER_CENTER, icon::SKIP_FORWARD, solid(13.0), ON_ACCENT);
                                    if vr.on_hover_text("Vote to skip current track").on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        out.push(Action::ListenVoteSkip);
                                    }
                                }
                            });
                        });
                    });
                top_edge_highlight(ui.painter(), hero.response.rect, 22.0);
                ui.add_space(16.0);

                ui.horizontal(|ui| {
                    let gap = 16.0;
                    let left_w = ((width - gap) * 0.52).floor();
                    let right_w = width - gap - left_w;
                    ui.vertical(|ui| {
                        ui.set_width(left_w);
                        let qcard = Frame::new()
                            .fill(card_fill)
                            .stroke(Stroke::new(1.0_f32, veil(0.22)))
                            .corner_radius(CornerRadius::same(18))
                            .inner_margin(Margin::same(20))
                            .show(ui, |ui| {
                                let qw = left_w - 40.0;
                                ui.set_width(qw);
                                let (qh, _) = ui.allocate_exact_size(vec2(qw, 26.0), Sense::hover());
                                label(ui, qh.left_center(), Align2::LEFT_CENTER, "Up next", bold(16.0), TEXT, qw - 80.0);
                                label(ui, qh.right_center(), Align2::RIGHT_CENTER, &format!("{} tracks", room.queue.len()), sans(12.0), FAINT, 72.0);
                                ui.add_space(10.0);
                                if room.queue.is_empty() {
                                    let (er, _) = ui.allocate_exact_size(vec2(qw, 72.0), Sense::hover());
                                    ui.painter().text(pos2(er.center().x, er.top() + 20.0), Align2::CENTER_CENTER, icon::MUSIC_NOTES, glyph(20.0), FAINT);
                                    ui.painter().text(pos2(er.center().x, er.top() + 48.0), Align2::CENTER_CENTER, "Queue is empty. Add your current song.", sans(12.5), FAINT);
                                } else {
                                    for (i, t) in room.queue.iter().take(10).enumerate() {
                                        let (r, _) = ui.allocate_exact_size(vec2(qw, 52.0), Sense::hover());
                                        ui.painter().rect_filled(r, 12.0, veil(0.04));
                                        label(ui, pos2(r.left() + 14.0, r.center().y), Align2::CENTER_CENTER, &format!("{}", i + 1), medium(12.0), FAINT, 20.0);
                                        let tr = Rect::from_min_size(pos2(r.left() + 30.0, r.center().y - 18.0), Vec2::splat(36.0));
                                        if !t.thumb.is_empty() {
                                            artwork(ui, &app.art, &t.thumb, tr, 8.0);
                                        } else {
                                            ui.painter().rect_filled(tr, 8.0, veil(0.08));
                                            ui.painter().text(tr.center(), Align2::CENTER_CENTER, icon::MUSIC_NOTE, glyph(14.0), MUTED);
                                        }
                                        let tw = qw - 126.0;
                                        label(ui, pos2(tr.right() + 12.0, r.center().y - 8.0), Align2::LEFT_CENTER, &t.title, medium(13.0), TEXT, tw);
                                        label(ui, pos2(tr.right() + 12.0, r.center().y + 9.0), Align2::LEFT_CENTER, &format!("{} · by {}", t.artist, t.requested_by), sans(11.5), FAINT, tw);
                                        if t.duration_ms > 0 {
                                            label(ui, pos2(r.right() - 12.0, r.center().y), Align2::RIGHT_CENTER, &clock(t.duration_ms), sans(11.5), FAINT, 44.0);
                                        }
                                        ui.add_space(6.0);
                                    }
                                }
                            });
                        top_edge_highlight(ui.painter(), qcard.response.rect, 18.0);
                        ui.add_space(14.0);

                        let mcard = Frame::new()
                            .fill(card_fill)
                            .stroke(Stroke::new(1.0_f32, veil(0.22)))
                            .corner_radius(CornerRadius::same(18))
                            .inner_margin(Margin::same(20))
                            .show(ui, |ui| {
                                let mw = left_w - 40.0;
                                ui.set_width(mw);
                                let (mh, _) = ui.allocate_exact_size(vec2(mw, 24.0), Sense::hover());
                                label(ui, mh.left_center(), Align2::LEFT_CENTER, "Members", bold(16.0), TEXT, mw - 60.0);
                                label(ui, mh.right_center(), Align2::RIGHT_CENTER, &format!("{}", room.members.len()), sans(12.0), FAINT, 40.0);
                                ui.add_space(10.0);
                                for m in &room.members {
                                    let (mr, _) = ui.allocate_exact_size(vec2(mw, 38.0), Sense::hover());
                                    let av = Rect::from_min_size(pos2(mr.left(), mr.center().y - 14.0), Vec2::splat(28.0));
                                    let tint = if m.is_host { rgb(0xF0BA58) } else { avatar_color(&m.id) };
                                    draw_user_avatar(ui, &app.art, av, &m.name, &m.avatar, tint);
                                    let is_you = app.listen.member_id.as_deref() == Some(m.id.as_str());
                                    let sub = if m.is_host && is_you {
                                        "Host · You"
                                    } else if m.is_host {
                                        "Host"
                                    } else if is_you {
                                        "You"
                                    } else {
                                        "Listening"
                                    };
                                    label(ui, pos2(av.right() + 10.0, mr.center().y - 6.5), Align2::LEFT_CENTER, &m.name, medium(13.0), TEXT, mw - 80.0);
                                    label(ui, pos2(av.right() + 10.0, mr.center().y + 8.5), Align2::LEFT_CENTER, sub, sans(11.0), if m.is_host { rgb(0xF0BA58) } else { FAINT }, mw - 80.0);
                                    if m.is_host {
                                        ui.painter().text(pos2(mr.right() - 8.0, mr.center().y), Align2::CENTER_CENTER, icon::CROWN, glyph(14.0), rgb(0xF0BA58));
                                    }
                                    ui.add_space(4.0);
                                }
                            });
                        top_edge_highlight(ui.painter(), mcard.response.rect, 18.0);
                    });

                    ui.add_space(gap);

                    ui.vertical(|ui| {
                        ui.set_width(right_w);
                        let ccard = Frame::new()
                            .fill(card_fill)
                            .stroke(Stroke::new(1.0_f32, veil(0.22)))
                            .corner_radius(CornerRadius::same(18))
                            .inner_margin(Margin::same(20))
                            .show(ui, |ui| {
                                let cw = right_w - 40.0;
                                ui.set_width(cw);
                                let (ch, _) = ui.allocate_exact_size(vec2(cw, 26.0), Sense::hover());
                                label(ui, ch.left_center(), Align2::LEFT_CENTER, "Live chat", bold(16.0), TEXT, cw - 80.0);
                                label(ui, ch.right_center(), Align2::RIGHT_CENTER, &format!("{} msgs", room.chat.len()), sans(12.0), FAINT, 72.0);
                                ui.add_space(10.0);
                                let me = app.listen.member_id.as_deref();
                                egui::ScrollArea::vertical()
                                    .id_salt("room-chat-scroll")
                                    .max_height(248.0)
                                    .min_scrolled_height(180.0)
                                    .auto_shrink(false)
                                    .show(ui, |ui| {
                                        ui.set_width(cw - 8.0);
                                        for msg in room.chat.iter().rev().take(36).rev() {
                                            if msg.member_id == "system" {
                                                let g = ui.painter().layout(msg.text.clone(), sans(11.5), FAINT, cw - 36.0);
                                                let (sr, _) = ui.allocate_exact_size(vec2(cw - 8.0, g.size().y + 10.0), Sense::hover());
                                                let pr = Rect::from_center_size(sr.center(), vec2(g.size().x + 20.0, g.size().y + 8.0));
                                                ui.painter().rect_filled(pr, 10.0, veil(0.05));
                                                centered_galley(ui, pr, g, FAINT);
                                            } else {
                                                let mine = me == Some(msg.member_id.as_str());
                                                let sender = room.members.iter().find(|m| m.id == msg.member_id);
                                                let is_sender_host = sender.is_some_and(|m| m.is_host);
                                                let sender_avatar = if !msg.avatar.is_empty() {
                                                    msg.avatar.as_str()
                                                } else if mine {
                                                    app.saved.account.as_ref().map_or("", |a| a.photo.as_str())
                                                } else {
                                                    sender.map_or("", |m| m.avatar.as_str())
                                                };
                                                let sender_tint = if is_sender_host {
                                                    rgb(0xF0BA58)
                                                } else if mine {
                                                    accent
                                                } else {
                                                    avatar_color(if msg.member_id.is_empty() { &msg.name } else { &msg.member_id })
                                                };
                                                let av_sz = 28.0;
                                                let av_gap = 8.0;
                                                let max_b = (cw - 44.0 - av_sz - av_gap) * 0.88;
                                                let text_g = ui.painter().layout(msg.text.clone(), sans(12.5), TEXT, (max_b - 22.0).max(40.0));
                                                let name_h = 15.0;
                                                let crown_w = if is_sender_host { 14.0 } else { 0.0 };
                                                let display_sender = if mine {
                                                    format!("{} · You", msg.name)
                                                } else {
                                                    msg.name.clone()
                                                };
                                                let name_g = ui.painter().layout_no_wrap(display_sender.clone(), bold(10.5), sender_tint);
                                                let bw = (text_g.size().x + 22.0).max(name_g.size().x + crown_w + 24.0).min(max_b.max(110.0));
                                                let bh = (text_g.size().y + 14.0 + name_h).max(av_sz + 8.0);
                                                let (rr, _) = ui.allocate_exact_size(vec2(cw - 8.0, bh), Sense::hover());
                                                let (av_r, br) = if mine {
                                                    let av_r = Rect::from_min_size(pos2(rr.right() - av_sz, rr.top() + 2.0), Vec2::splat(av_sz));
                                                    let br = Rect::from_min_size(pos2(av_r.left() - av_gap - bw, rr.top()), vec2(bw, bh));
                                                    (av_r, br)
                                                } else {
                                                    let av_r = Rect::from_min_size(pos2(rr.left(), rr.top() + 2.0), Vec2::splat(av_sz));
                                                    let br = Rect::from_min_size(pos2(av_r.right() + av_gap, rr.top()), vec2(bw, bh));
                                                    (av_r, br)
                                                };
                                                draw_user_avatar(ui, &app.art, av_r, &msg.name, sender_avatar, sender_tint);
                                                let bfill = if mine { accent.gamma_multiply(0.24) } else { glass(255, 255, 255, 22) };
                                                let bstroke = if mine { accent.gamma_multiply(0.42) } else { veil(0.18) };
                                                ui.painter().rect(br, 12.0, bfill, Stroke::new(1.0_f32, bstroke), StrokeKind::Inside);
                                                let mut nx = br.left() + 11.0;
                                                if is_sender_host {
                                                    ui.painter().text(pos2(nx + 5.0, br.top() + 10.0), Align2::CENTER_CENTER, icon::CROWN, glyph(10.0), rgb(0xF0BA58));
                                                    nx += 13.0;
                                                }
                                                let nw = (br.right() - 11.0 - nx).max(16.0);
                                                label(ui, pos2(nx, br.top() + 10.0), Align2::LEFT_CENTER, &display_sender, bold(10.5), sender_tint, nw);
                                                ui.painter().galley(pos2(br.left() + 11.0, br.top() + 7.0 + name_h), text_g, TEXT);
                                            }
                                            ui.add_space(6.0);
                                        }
                                    });

                                ui.add_space(10.0);
                                let last_react_id = Id::new("room-last-react-id");
                                let last_react_at = Id::new("room-last-react-at");
                                let last_react_kind = Id::new("room-last-react-kind");
                                if let Some(last) = room.reactions.last() {
                                    let prev_id = ui.data(|d| d.get_temp::<String>(last_react_id));
                                    if prev_id.as_deref() != Some(last.id.as_str()) {
                                        let now = ui.input(|i| i.time);
                                        ui.data_mut(|d| {
                                            d.insert_temp(last_react_id, last.id.clone());
                                            d.insert_temp(last_react_at, now);
                                            d.insert_temp(last_react_kind, last.kind.clone());
                                        });
                                    }
                                }
                                let burst_t = ui
                                    .data(|d| d.get_temp::<f64>(last_react_at))
                                    .map(|t| (ui.input(|i| i.time) - t) as f32)
                                    .filter(|dt| *dt >= 0.0 && *dt < 1.5);
                                ui.horizontal(|ui| {
                                    ui.spacing_mut().item_spacing.x = 6.0;
                                    for kind in ["heart", "fire", "star", "music", "sparkle"] {
                                        let count = room.reactions.iter().filter(|r| r.kind == kind).count();
                                        let (rr, rresp) = ui.allocate_exact_size(Vec2::splat(32.0), Sense::click());
                                        let hv = hover_of(ui, &rresp);
                                        let active_col = if count > 0 || hv > 0.2 { accent } else { MUTED };
                                        ui.painter().circle(rr.center(), 16.0, pill_fill.lerp_to_gamma(Color32::WHITE, 0.08 * hv), Stroke::new(1.0_f32, veil(0.18 + 0.12 * hv)));
                                        ui.painter().text(rr.center(), Align2::CENTER_CENTER, reaction_icon(kind), glyph(14.5), active_col);
                                        if count > 0 {
                                            let badge = pos2(rr.right() - 4.0, rr.top() + 5.0);
                                            ui.painter().circle_filled(badge, 7.0, accent);
                                            ui.painter().text(badge, Align2::CENTER_CENTER, format!("{}", count.min(99)), bold(8.5), ON_ACCENT);
                                        }
                                        if let Some(dt) = burst_t {
                                            let same = ui.data(|d| d.get_temp::<String>(last_react_kind)).as_deref() == Some(kind);
                                            if same {
                                                let p = (dt / 1.5).clamp(0.0, 1.0);
                                                let drift = (dt * 6.0).sin() * 7.0;
                                                let pos = pos2(rr.center().x + drift, rr.top() - 8.0 - p * 86.0);
                                                let fade = 1.0 - p;
                                                ui.painter().text(pos, Align2::CENTER_CENTER, reaction_icon(kind), glyph(20.0 + 6.0 * fade), accent.gamma_multiply(fade));
                                                ui.ctx().request_repaint_after(Duration::from_millis(16));
                                            }
                                        }
                                        if rresp.on_hover_text(kind).on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                            out.push(Action::ListenReact(kind.to_owned()));
                                        }
                                    }
                                    if let Some(last) = room.reactions.last() {
                                        ui.add_space(4.0);
                                        let (cr, _) = ui.allocate_exact_size(vec2((cw - 204.0).max(60.0), 28.0), Sense::hover());
                                        ui.painter().text(pos2(cr.left() + 8.0, cr.center().y), Align2::LEFT_CENTER, reaction_icon(&last.kind), glyph(13.0), accent);
                                        label(ui, pos2(cr.left() + 24.0, cr.center().y), Align2::LEFT_CENTER, &last.member_name, sans(11.5), FAINT, cr.width() - 28.0);
                                    }
                                });

                                ui.add_space(10.0);
                                ui.horizontal(|ui| {
                                    ui.spacing_mut().item_spacing.x = 8.0;
                                    let bg = ui.painter().add(Shape::Noop);
                                    let edit = ui.add(
                                        egui::TextEdit::singleline(&mut app.listen.chat_draft)
                                            .id(Id::new("room-chat-input"))
                                            .frame(false)
                                            .margin(Margin::symmetric(12, 9))
                                            .desired_width(cw - 70.0)
                                            .font(sans(12.5))
                                            .text_color(TEXT)
                                            .hint_text(RichText::new("Write a message...").color(FAINT)),
                                    );
                                    let focus = if edit.has_focus() { accent.gamma_multiply(0.6) } else { veil(0.20) };
                                    ui.painter().set(bg, RectShape::new(edit.rect, 18.0, shade(0.24), Stroke::new(1.0_f32, focus), StrokeKind::Inside));
                                    if edit.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) {
                                        out.push(Action::ListenSendChat);
                                    }
                                    let (sr, sresp) = ui.allocate_exact_size(Vec2::splat(36.0), Sense::click());
                                    let hv = hover_of(ui, &sresp);
                                    ui.painter().circle_filled(sr.center(), 18.0, accent.lerp_to_gamma(Color32::WHITE, 0.12 * hv));
                                    ui.painter().text(sr.center(), Align2::CENTER_CENTER, icon::PAPER_PLANE_RIGHT, solid(15.0), ON_ACCENT);
                                    if sresp.on_hover_text("Send message").on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        out.push(Action::ListenSendChat);
                                    }
                                });
                            });
                        top_edge_highlight(ui.painter(), ccard.response.rect, 18.0);
                    });
                });
            } else {
                let (title, _) = ui.allocate_exact_size(vec2(width, 80.0), Sense::hover());
                label(ui, pos2(title.left(), title.top() + 6.0), Align2::LEFT_TOP, "Listen Together", display(44.0), shade(0.55), width);
                label(ui, pos2(title.left(), title.top() + 4.0), Align2::LEFT_TOP, "Listen Together", display(44.0), TEXT, width);
                label(
                    ui,
                    pos2(title.left() + 2.0, title.bottom() - 4.0),
                    Align2::LEFT_BOTTOM,
                    "Share a live queue, vote-skip, chat, and reactions with friends anywhere over HTTPS.",
                    sans(13.5),
                    MUTED,
                    width,
                );
                ui.add_space(18.0);

                let identity = Frame::new()
                    .fill(card_fill)
                    .stroke(Stroke::new(1.0_f32, veil(0.16)))
                    .corner_radius(CornerRadius::same(18))
                    .inner_margin(Margin::symmetric(20, 14))
                    .show(ui, |ui| {
                        let iw = width - 40.0;
                        ui.set_width(iw);
                        ui.horizontal(|ui| {
                            let (av, _) = ui.allocate_exact_size(Vec2::splat(36.0), Sense::hover());
                            let my_photo = app.saved.account.as_ref().map_or("", |a| a.photo.as_str());
                            draw_user_avatar(ui, &app.art, av, &app.listen.display_name, my_photo, accent);
                            ui.add_space(10.0);
                            ui.label(RichText::new("Your name").font(medium(12.5)).color(MUTED));
                            ui.add_space(8.0);
                            let bg = ui.painter().add(Shape::Noop);
                            let name_edit = ui.add(
                                egui::TextEdit::singleline(&mut app.listen.display_name)
                                    .id(Id::new("listen-name"))
                                    .frame(false)
                                    .margin(Margin::symmetric(12, 7))
                                    .desired_width(210.0)
                                    .font(medium(13.0))
                                    .text_color(TEXT),
                            );
                            let st = if name_edit.has_focus() { accent.gamma_multiply(0.6) } else { veil(0.14) };
                            ui.painter().set(bg, RectShape::new(name_edit.rect, 10.0, veil(0.06), Stroke::new(1.0_f32, st), StrokeKind::Inside));
                            ui.with_layout(egui::Layout::right_to_left(Align::Center), |ui| {
                                let (ar, _) = ui.allocate_exact_size(vec2(146.0, 28.0), Sense::hover());
                                ui.painter().rect(ar, 14.0, veil(0.06), Stroke::new(1.0_f32, rgb(0x4EC286).gamma_multiply(0.32)), StrokeKind::Inside);
                                ui.painter().text(pos2(ar.left() + 15.0, ar.center().y), Align2::CENTER_CENTER, icon::LOCK_KEY, glyph(12.5), rgb(0x4EC286));
                                ui.painter().text(pos2(ar.left() + 28.0, ar.center().y), Align2::LEFT_CENTER, "Secure HTTPS relay", medium(11.5), MUTED);
                            });
                        });
                    });
                top_edge_highlight(ui.painter(), identity.response.rect, 18.0);
                ui.add_space(16.0);

                let gap = 16.0;
                let hw = (width - gap) * 0.5;
                ui.horizontal(|ui| {
                    ui.vertical(|ui| {
                        ui.set_width(hw);
                        let host_card = Frame::new()
                            .fill(card_fill)
                            .stroke(Stroke::new(1.0_f32, veil(0.18)))
                            .corner_radius(CornerRadius::same(20))
                            .inner_margin(Margin::same(24))
                            .show(ui, |ui| {
                                let inner = hw - 48.0;
                                ui.set_width(inner);
                                let (ic, _) = ui.allocate_exact_size(Vec2::splat(44.0), Sense::hover());
                                ui.painter().circle(ic.center(), 22.0, accent.gamma_multiply(0.16), Stroke::new(1.0_f32, accent.gamma_multiply(0.35)));
                                ui.painter().text(ic.center(), Align2::CENTER_CENTER, icon::BROADCAST, glyph(20.0), accent);
                                ui.add_space(14.0);
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Host a room", bold(22.0), TEXT, inner);
                                ui.add_space(28.0);
                                paragraph(ui, "Creates a protected room online via HTTPS. Share the 8-character code with friends anywhere.", sans(13.0), MUTED, 2);
                                ui.add_space(18.0);
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Room name", medium(11.5), FAINT, inner);
                                ui.add_space(18.0);
                                let bg2 = ui.painter().add(Shape::Noop);
                                let s2 = ui.add(
                                    egui::TextEdit::singleline(&mut app.listen.room_name_draft)
                                        .id(Id::new("listen-room-name"))
                                        .frame(false)
                                        .margin(Margin::symmetric(14, 11))
                                        .desired_width(inner - 28.0)
                                        .font(medium(13.5))
                                        .text_color(TEXT),
                                );
                                let st2 = if s2.has_focus() { accent.gamma_multiply(0.65) } else { veil(0.14) };
                                ui.painter().set(bg2, RectShape::new(s2.rect, 12.0, veil(0.06), Stroke::new(1.0_f32, st2), StrokeKind::Inside));
                                ui.add_space(16.0);
                                let (br, _) = ui.allocate_exact_size(vec2(inner, 42.0), Sense::hover());
                                let lbl = if app.listen.busy { "Starting room..." } else { "Create room" };
                                if pill(ui, br.min, Id::new("listen-create"), icon::USERS_THREE, lbl, true).clicked() && !app.listen.busy {
                                    out.push(Action::ListenCreate);
                                }
                            });
                        top_edge_highlight(ui.painter(), host_card.response.rect, 20.0);
                    });

                    ui.add_space(gap);

                    ui.vertical(|ui| {
                        ui.set_width(hw);
                        let join_card = Frame::new()
                            .fill(card_fill)
                            .stroke(Stroke::new(1.0_f32, veil(0.18)))
                            .corner_radius(CornerRadius::same(20))
                            .inner_margin(Margin::same(24))
                            .show(ui, |ui| {
                                let inner = hw - 48.0;
                                ui.set_width(inner);
                                let (ic, _) = ui.allocate_exact_size(Vec2::splat(44.0), Sense::hover());
                                ui.painter().circle(ic.center(), 22.0, veil(0.08), Stroke::new(1.0_f32, veil(0.18)));
                                ui.painter().text(ic.center(), Align2::CENTER_CENTER, icon::USERS_THREE, glyph(20.0), TEXT);
                                ui.add_space(14.0);
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Join a room", bold(22.0), TEXT, inner);
                                ui.add_space(28.0);
                                paragraph(ui, "Enter the 8-character code shared by your host to sync queue, chat, and reactions.", sans(13.0), MUTED, 2);
                                ui.add_space(18.0);
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Room code", medium(11.5), FAINT, inner);
                                ui.add_space(18.0);
                                let bg3 = ui.painter().add(Shape::Noop);
                                let s3 = ui.add(
                                    egui::TextEdit::singleline(&mut app.listen.join_code_draft)
                                        .id(Id::new("listen-join-code"))
                                        .frame(false)
                                        .horizontal_align(Align::Center)
                                        .margin(Margin::symmetric(14, 11))
                                        .desired_width(inner - 28.0)
                                        .font(bold(14.0))
                                        .text_color(TEXT)
                                        .hint_text(RichText::new("K7P2-QX9M").color(FAINT)),
                                );
                                let st3 = if s3.has_focus() { accent.gamma_multiply(0.65) } else { veil(0.14) };
                                ui.painter().set(bg3, RectShape::new(s3.rect, 12.0, veil(0.06), Stroke::new(1.0_f32, st3), StrokeKind::Inside));
                                if s3.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter)) && !app.listen.busy {
                                    out.push(Action::ListenJoin);
                                }
                                ui.add_space(16.0);
                                let (br, _) = ui.allocate_exact_size(vec2(inner, 42.0), Sense::hover());
                                if pill(ui, br.min, Id::new("listen-join"), icon::CHAT_CIRCLE, "Join room", false).clicked() && !app.listen.busy {
                                    out.push(Action::ListenJoin);
                                }
                            });
                        top_edge_highlight(ui.painter(), join_card.response.rect, 20.0);
                    });
                });

                let status = app.listen.status.trim();
                if !status.is_empty() {
                    let is_err = status.starts_with("Could not")
                        || status.starts_with("Enter ")
                        || status.starts_with("Server URL")
                        || status.starts_with("Bad relay")
                        || status.contains("rejected")
                        || status.contains("not found");
                    ui.add_space(14.0);
                    let stroke_col = if is_err { rgb(0xF0BA58).gamma_multiply(0.45) } else { veil(0.12) };
                    let icon_col = if is_err { rgb(0xF0BA58) } else { rgb(0x4AD48F) };
                    let glyph_sym = if is_err { icon::WARNING_CIRCLE } else { icon::CHECK_CIRCLE };
                    let msg_bar = Frame::new()
                        .fill(card_fill)
                        .stroke(Stroke::new(1.0_f32, stroke_col))
                        .corner_radius(CornerRadius::same(14))
                        .inner_margin(Margin::symmetric(16, 12))
                        .show(ui, |ui| {
                            ui.set_width(width - 32.0);
                            ui.horizontal(|ui| {
                                ui.label(RichText::new(glyph_sym).font(glyph(15.0)).color(icon_col));
                                ui.add_space(6.0);
                                ui.label(RichText::new(status).font(sans(12.5)).color(if is_err { TEXT } else { MUTED }));
                            });
                        });
                    top_edge_highlight(ui.painter(), msg_bar.response.rect, 14.0);
                }
            }
        });
    });
}

fn quiz_view(ui: &mut Ui, app: &mut App, out: &mut Vec<Action>) {
    let full = ui.available_width();
    let width = full.min(980.0);
    let pad_x = ((full - width) * 0.5).max(0.0);
    let card_fill = glass_card_fill(app, ui.ctx());
    let accent = accent_color(app, ui.ctx());
    let stats = features::compute_stats(&app.saved.liked, &app.saved.recent, &app.saved.search_history);

    if app.quiz.active
        && !ui.ctx().wants_keyboard_input()
        && let Some(round) = &app.quiz.current
    {
        if round.selected.is_none() {
            for (k, idx) in [(Key::Num1, 0), (Key::Num2, 1), (Key::Num3, 2), (Key::Num4, 3)] {
                if ui.input(|i| i.key_pressed(k)) && idx < round.choices.len() {
                    out.push(Action::AnswerQuiz(idx));
                }
            }
        } else if ui.input(|i| i.key_pressed(Key::Enter)) {
            out.push(Action::NextQuizRound);
        }
    }

    ui.horizontal(|ui| {
        if pad_x > 0.0 {
            ui.add_space(pad_x);
        }
        ui.vertical(|ui| {
            ui.set_width(width);
            ui.add_space(8.0);
            let (title, _) = ui.allocate_exact_size(vec2(width, 80.0), Sense::hover());
            label(ui, pos2(title.left(), title.top() + 6.0), Align2::LEFT_TOP, "Guess the Song", display(44.0), shade(0.55), width);
            label(ui, pos2(title.left(), title.top() + 4.0), Align2::LEFT_TOP, "Guess the Song", display(44.0), TEXT, width);
            label(
                ui,
                pos2(title.left() + 2.0, title.bottom() - 4.0),
                Align2::LEFT_BOTTOM,
                "Real listening stats and a 10-round audio quiz. Track details stay hidden while guessing.",
                sans(13.5),
                MUTED,
                width,
            );
            ui.add_space(16.0);

            let inner_w = width - 44.0;
            let stats_card = Frame::new()
                .fill(card_fill)
                .stroke(Stroke::new(1.0_f32, veil(0.16)))
                .corner_radius(CornerRadius::same(18))
                .inner_margin(Margin::same(22))
                .show(ui, |ui| {
                    ui.set_width(inner_w);
                    let (row, _) = ui.allocate_exact_size(vec2(inner_w, 56.0), Sense::hover());
                    let profile_w = 186.0;
                    let av = Rect::from_min_size(pos2(row.left(), row.center().y - 22.0), Vec2::splat(44.0));
                    ui.painter().circle(av.center(), 22.0, accent.gamma_multiply(0.2), Stroke::new(1.0_f32, accent.gamma_multiply(0.45)));
                    ui.painter().text(av.center(), Align2::CENTER_CENTER, initial_of(&app.listen.display_name), bold(17.0), accent);
                    label(ui, pos2(av.right() + 12.0, row.center().y - 9.0), Align2::LEFT_CENTER, &app.listen.display_name, bold(15.0), TEXT, profile_w - 62.0);
                    label(ui, pos2(av.right() + 12.0, row.center().y + 10.0), Align2::LEFT_CENTER, "Local profile", sans(11.5), FAINT, profile_w - 62.0);

                    let stats_left = row.left() + profile_w;
                    let metrics_w = (inner_w - profile_w).max(260.0);
                    let items = [
                        (stats.liked_count.to_string(), "Liked"),
                        (stats.recent_count.to_string(), "Recent"),
                        (stats.search_count.to_string(), "Searches"),
                        (app.saved.quiz_best_score.to_string(), "Best quiz"),
                        (app.saved.quiz_total_points.to_string(), "Points"),
                    ];
                    let col_w = metrics_w / items.len() as f32;
                    for (i, (val, lbl)) in items.iter().enumerate() {
                        let div_x = stats_left + col_w * i as f32;
                        ui.painter().line_segment([pos2(div_x, row.top() + 8.0), pos2(div_x, row.bottom() - 8.0)], Stroke::new(1.0_f32, veil(0.08)));
                        let cx = div_x + col_w * 0.5;
                        ui.painter().text(pos2(cx, row.top() + 19.0), Align2::CENTER_CENTER, val, display(27.0), TEXT);
                        ui.painter().text(pos2(cx, row.bottom() - 8.0), Align2::CENTER_CENTER, *lbl, sans(11.0), FAINT);
                    }
                    if !stats.top_artists.is_empty() {
                        ui.add_space(12.0);
                        ui.painter().line_segment([pos2(row.left(), ui.cursor().min.y), pos2(row.right(), ui.cursor().min.y)], Stroke::new(1.0_f32, veil(0.07)));
                        ui.add_space(12.0);
                        ui.horizontal_wrapped(|ui| {
                            ui.spacing_mut().item_spacing = vec2(8.0, 6.0);
                            ui.label(RichText::new("Top artists").font(medium(11.5)).color(FAINT));
                            for (name, count) in &stats.top_artists {
                                let chip_txt = format!("{name} · {count}");
                                let cg = ui.painter().layout_no_wrap(chip_txt, sans(11.5), MUTED);
                                let (cr, _) = ui.allocate_exact_size(vec2(cg.size().x + 20.0, 24.0), Sense::hover());
                                ui.painter().rect(cr, 12.0, veil(0.05), Stroke::new(1.0_f32, veil(0.10)), StrokeKind::Inside);
                                centered_galley(ui, cr, cg, MUTED);
                            }
                        });
                    }
                });
            top_edge_highlight(ui.painter(), stats_card.response.rect, 18.0);
            ui.add_space(18.0);

            let stage_inner = width - 56.0;
            let qcard = Frame::new()
                .fill(card_fill)
                .stroke(Stroke::new(1.0_f32, veil(0.18)))
                .corner_radius(CornerRadius::same(22))
                .inner_margin(Margin::same(28))
                .show(ui, |ui| {
                    ui.set_width(stage_inner);
                    if app.quiz.active && let Some(round) = app.quiz.current.clone() {
                        let revealed = round.selected.is_some();
                        let picked_right = round.selected.is_some_and(|idx| round.choices.get(idx).is_some_and(|c| c.video_id == round.answer.video_id));
                        let elapsed = round.started_at.elapsed().as_secs_f32().min(QUIZ_SECONDS as f32);
                        let frac = if revealed { 1.0 } else { ((QUIZ_SECONDS as f32 - elapsed) / QUIZ_SECONDS as f32).clamp(0.0, 1.0) };
                        let left_s = if revealed { 0 } else { app.quiz.seconds_left() };
                        let ring_color = if revealed {
                            if picked_right { rgb(0x3CD08A) } else { rgb(0xF06464) }
                        } else if left_s <= 3 {
                            rgb(0xF06464)
                        } else if left_s <= 6 {
                            rgb(0xF0BA58)
                        } else {
                            accent
                        };

                        ui.horizontal(|ui| {
                            let left_col = 232.0;
                            ui.vertical(|ui| {
                                ui.set_width(left_col);
                                ui.add_space(6.0);
                                let (ring_box, _) = ui.allocate_exact_size(vec2(left_col, 224.0), Sense::hover());
                                let center = ring_box.center();
                                draw_countdown_ring(ui.painter(), center, 86.0, frac, ring_color, revealed);
                                if revealed {
                                    let sym = if picked_right { icon::CHECK } else { icon::X };
                                    ui.painter().text(pos2(center.x, center.y - 8.0), Align2::CENTER_CENTER, sym, bold(48.0), ring_color);
                                    let sub = if picked_right { "Correct!" } else { "Missed" };
                                    ui.painter().text(pos2(center.x, center.y + 34.0), Align2::CENTER_CENTER, sub, medium(13.0), ring_color);
                                } else {
                                    ui.painter().text(pos2(center.x, center.y - 8.0), Align2::CENTER_CENTER, format!("{left_s}"), display(56.0), TEXT);
                                    let sub = if left_s == 0 { "time's up" } else { "seconds left" };
                                    ui.painter().text(pos2(center.x, center.y + 32.0), Align2::CENTER_CENTER, sub, sans(12.0), if left_s == 0 { rgb(0xF06464) } else { FAINT });
                                }
                                ui.add_space(16.0);
                                ui.horizontal(|ui| {
                                    let bw = 104.0;
                                    let (r1, resp1) = ui.allocate_exact_size(vec2(bw, 36.0), Sense::click());
                                    let h1 = hover_of(ui, &resp1);
                                    ui.painter().rect(r1, 18.0, veil(0.06 + 0.06 * h1), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
                                    ui.painter().text(pos2(r1.left() + 26.0, r1.center().y), Align2::CENTER_CENTER, icon::PLAY, solid(12.0), TEXT);
                                    ui.painter().text(pos2(r1.left() + 40.0, r1.center().y), Align2::LEFT_CENTER, "Replay", medium(12.5), TEXT);
                                    if resp1.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        out.push(Action::ReplayQuizSnippet);
                                    }
                                    ui.add_space(8.0);
                                    let (r2, resp2) = ui.allocate_exact_size(vec2(bw, 36.0), Sense::click());
                                    let h2 = hover_of(ui, &resp2);
                                    let nxt_fill = if revealed { accent.lerp_to_gamma(Color32::WHITE, 0.1 * h2) } else { veil(0.06 + 0.06 * h2) };
                                    let nxt_ink = if revealed { ON_ACCENT } else { TEXT };
                                    ui.painter().rect(r2, 18.0, nxt_fill, Stroke::new(1.0_f32, veil(if revealed { 0.0 } else { 0.14 })), StrokeKind::Inside);
                                    ui.painter().text(pos2(r2.left() + 26.0, r2.center().y), Align2::CENTER_CENTER, icon::SKIP_FORWARD, solid(12.5), nxt_ink);
                                    ui.painter().text(pos2(r2.left() + 40.0, r2.center().y), Align2::LEFT_CENTER, if revealed { "Next" } else { "Skip" }, medium(12.5), nxt_ink);
                                    if resp2.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        out.push(Action::NextQuizRound);
                                    }
                                });
                            });

                            ui.add_space(32.0);
                            let right_w = (stage_inner - left_col - 32.0).max(240.0);
                            ui.vertical(|ui| {
                                ui.set_width(right_w);
                                let (top, _) = ui.allocate_exact_size(vec2(right_w, 26.0), Sense::hover());
                                label(ui, top.left_center(), Align2::LEFT_CENTER, &format!("Round {} of {}", app.quiz.round_index + 1, app.quiz.total_rounds), medium(12.5), MUTED, right_w - 200.0);
                                let score_txt = format!("{} pts", app.quiz.score);
                                let sg = ui.painter().layout_no_wrap(score_txt, bold(12.0), accent);
                                let sr = Rect::from_min_size(pos2(top.right() - sg.size().x - 22.0, top.center().y - 12.0), vec2(sg.size().x + 22.0, 24.0));
                                ui.painter().rect(sr, 12.0, accent.gamma_multiply(0.14), Stroke::new(1.0_f32, accent.gamma_multiply(0.32)), StrokeKind::Inside);
                                centered_galley(ui, sr, sg, accent);
                                if app.quiz.streak >= 2 {
                                    let stk_txt = format!("{}", app.quiz.streak);
                                    let kg = ui.painter().layout_no_wrap(stk_txt, bold(12.0), rgb(0xF0BA58));
                                    let kr = Rect::from_min_size(pos2(sr.left() - kg.size().x - 42.0, top.center().y - 12.0), vec2(kg.size().x + 34.0, 24.0));
                                    ui.painter().rect(kr, 12.0, rgb(0xF0BA58).gamma_multiply(0.16), Stroke::new(1.0_f32, rgb(0xF0BA58).gamma_multiply(0.38)), StrokeKind::Inside);
                                    ui.painter().text(pos2(kr.left() + 12.0, kr.center().y), Align2::CENTER_CENTER, icon::FIRE, glyph(12.0), rgb(0xF0BA58));
                                    ui.painter().galley(pos2(kr.left() + 22.0, kr.center().y - kg.size().y * 0.5), kg, rgb(0xF0BA58));
                                }

                                ui.add_space(4.0);
                                let heading = if revealed {
                                    if picked_right { "Spot on!" } else { "Not quite" }
                                } else {
                                    "Which song is playing?"
                                };
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, heading, display(28.0), TEXT, right_w);
                                ui.add_space(40.0);

                                for (idx, choice) in round.choices.iter().enumerate() {
                                    let (cr, resp) = ui.allocate_exact_size(vec2(right_w, 56.0), Sense::click());
                                    let hv = if revealed { 0.0 } else { hover_of(ui, &resp) };
                                    let is_correct = choice.video_id == round.answer.video_id;
                                    let is_chosen = round.selected == Some(idx);
                                    let (fill, rim, badge_bg, badge_ink) = match round.selected {
                                        Some(_) if is_correct => (rgb(0x3CD08A).gamma_multiply(0.18), rgb(0x3CD08A).gamma_multiply(0.75), rgb(0x3CD08A), ON_ACCENT),
                                        Some(_) if is_chosen => (rgb(0xF06464).gamma_multiply(0.18), rgb(0xF06464).gamma_multiply(0.75), rgb(0xF06464), Color32::WHITE),
                                        _ => (veil(0.05 + 0.06 * hv), veil(0.13 + 0.14 * hv), veil(0.08 + 0.08 * hv), if hv > 0.2 { TEXT } else { MUTED }),
                                    };
                                    ui.painter().rect(cr, 14.0, fill, Stroke::new(1.0_f32, rim), StrokeKind::Inside);
                                    let num_r = Rect::from_center_size(pos2(cr.left() + 26.0, cr.center().y), Vec2::splat(26.0));
                                    ui.painter().circle_filled(num_r.center(), 13.0, badge_bg);
                                    ui.painter().text(num_r.center(), Align2::CENTER_CENTER, format!("{}", idx + 1), bold(12.0), badge_ink);

                                    let tw = right_w - 92.0;
                                    label(ui, pos2(num_r.right() + 14.0, cr.center().y - 9.0), Align2::LEFT_CENTER, &choice.title, bold(14.0), TEXT, tw);
                                    label(ui, pos2(num_r.right() + 14.0, cr.center().y + 10.0), Align2::LEFT_CENTER, &choice.subtitle, sans(12.0), MUTED, tw);
                                    if revealed && (is_correct || is_chosen) {
                                        let sym = if is_correct { icon::CHECK_CIRCLE } else { icon::X_CIRCLE };
                                        let col = if is_correct { rgb(0x3CD08A) } else { rgb(0xF06464) };
                                        ui.painter().text(pos2(cr.right() - 22.0, cr.center().y), Align2::CENTER_CENTER, sym, glyph(20.0), col);
                                    }
                                    if !revealed && resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                                        out.push(Action::AnswerQuiz(idx));
                                    }
                                    ui.add_space(9.0);
                                }

                                ui.add_space(6.0);
                                if revealed {
                                    let (rev, _) = ui.allocate_exact_size(vec2(right_w, 60.0), Sense::hover());
                                    ui.painter().rect(rev, 14.0, veil(0.05), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
                                    let art_r = Rect::from_min_size(pos2(rev.left() + 8.0, rev.center().y - 22.0), Vec2::splat(44.0));
                                    artwork(ui, &app.art, app.saved.covers.of(&round.answer), art_r, 8.0);
                                    let info_w = right_w - 220.0;
                                    label(ui, pos2(art_r.right() + 12.0, rev.center().y - 8.5), Align2::LEFT_CENTER, &round.answer.title, bold(13.5), TEXT, info_w);
                                    label(ui, pos2(art_r.right() + 12.0, rev.center().y + 9.5), Align2::LEFT_CENTER, &round.answer.subtitle, sans(11.5), MUTED, info_w);
                                    let nxt = pill(ui, pos2(rev.right() - 154.0, rev.center().y - 21.0), Id::new("quiz-next"), icon::SKIP_FORWARD, "Next round", true);
                                    if nxt.clicked() {
                                        out.push(Action::NextQuizRound);
                                    }
                                } else {
                                    ui.horizontal(|ui| {
                                        ui.label(RichText::new(icon::LOCK_KEY).font(glyph(12.5)).color(FAINT));
                                        ui.add_space(4.0);
                                        ui.label(RichText::new("Player bar, queue, lyrics, and desktop status stay hidden until you pick. Keys 1-4 work too.").font(sans(11.5)).color(FAINT));
                                    });
                                }
                            });
                        });
                        if !revealed {
                            ui.ctx().request_repaint_after(Duration::from_millis(60));
                        }
                    } else if app.quiz.finished {
                        ui.horizontal(|ui| {
                            let (ic_box, _) = ui.allocate_exact_size(Vec2::splat(118.0), Sense::hover());
                            draw_countdown_ring(ui.painter(), ic_box.center(), 42.0, 1.0, rgb(0x3CD08A), true);
                            ui.painter().text(ic_box.center(), Align2::CENTER_CENTER, icon::TROPHY, glyph(30.0), rgb(0xF0BA58));
                            ui.add_space(24.0);
                            ui.vertical(|ui| {
                                ui.set_width((stage_inner - 142.0).max(200.0));
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Game complete", display(30.0), TEXT, stage_inner - 142.0);
                                ui.add_space(38.0);
                                ui.horizontal(|ui| {
                                    ui.spacing_mut().item_spacing.x = 10.0;
                                    for (k, v) in [
                                        ("Score", format!("{} pts", app.quiz.score)),
                                        ("Correct", format!("{}/{}", app.quiz.correct, app.quiz.total_rounds)),
                                        ("Best", app.saved.quiz_best_score.to_string()),
                                    ] {
                                        let txt = format!("{k}  {v}");
                                        let g = ui.painter().layout_no_wrap(txt, medium(12.5), TEXT);
                                        let (pr, _) = ui.allocate_exact_size(vec2(g.size().x + 24.0, 32.0), Sense::hover());
                                        ui.painter().rect(pr, 16.0, veil(0.06), Stroke::new(1.0_f32, veil(0.14)), StrokeKind::Inside);
                                        centered_galley(ui, pr, g, TEXT);
                                    }
                                });
                                ui.add_space(18.0);
                                let (br, _) = ui.allocate_exact_size(vec2(220.0, 42.0), Sense::hover());
                                if pill(ui, br.min, Id::new("quiz-again"), icon::TROPHY, "Play again", true).clicked() {
                                    out.push(Action::StartQuiz);
                                }
                            });
                        });
                    } else {
                        ui.horizontal(|ui| {
                            let (ic_box, _) = ui.allocate_exact_size(Vec2::splat(124.0), Sense::hover());
                            draw_countdown_ring(ui.painter(), ic_box.center(), 44.0, 0.72, accent, false);
                            ui.painter().text(ic_box.center(), Align2::CENTER_CENTER, icon::MUSIC_NOTES, glyph(28.0), accent);
                            ui.add_space(26.0);
                            let rw = (stage_inner - 150.0).max(200.0);
                            ui.vertical(|ui| {
                                ui.set_width(rw);
                                label(ui, ui.cursor().min, Align2::LEFT_TOP, "Ready to test your ear?", display(28.0), TEXT, rw);
                                ui.add_space(36.0);
                                paragraph(ui, "Listen to songs from your liked, recent, and home tracks across 10 rounds. The player bar, queue, lyrics, and desktop status stay hidden until you answer.", sans(13.5), MUTED, 3);
                                if let Some(err) = &app.quiz.error {
                                    ui.add_space(10.0);
                                    paragraph(ui, err, sans(12.5), rgb(0xF0BA58), 2);
                                }
                                ui.add_space(18.0);
                                let (br, _) = ui.allocate_exact_size(vec2(240.0, 42.0), Sense::hover());
                                if pill(ui, br.min, Id::new("quiz-start"), icon::GAME_CONTROLLER, "Start 10-round game", true).clicked() {
                                    out.push(Action::StartQuiz);
                                }
                            });
                        });
                    }
                });
            top_edge_highlight(ui.painter(), qcard.response.rect, 22.0);
        });
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_second_window_keeps_the_font_atlas_of_the_first() {
        let ctx = egui::Context::default();
        install(&ctx);
        let input = || egui::RawInput {
            max_texture_side: Some(16384),
            ..Default::default()
        };
        let _ = ctx.run(input(), |_| {});
        let mut second = input();
        second.viewport_id = egui::ViewportId::from_hash_of("second");
        second.viewports.insert(second.viewport_id, Default::default());
        let _ = ctx.run(second, |ctx| assert_eq!(ctx.input(|input| input.max_texture_side), FONT_ATLAS_SIDE));
        assert_eq!(ctx.fonts(|fonts| fonts.font_image_size()[0]), FONT_ATLAS_SIDE);
    }

    #[test]
    fn lyric_heights_are_measured_again_for_another_translation_language() {
        let turkish = lyric_heights_key(Some("song"), 320, false, Some("TR"), 40);
        assert_ne!(turkish, lyric_heights_key(Some("song"), 320, false, Some("DE"), 40));
        assert_ne!(turkish, lyric_heights_key(Some("song"), 320, false, None, 40));
    }

    #[test]
    fn the_overlay_shrinks_with_what_it_hides() {
        let full = overlay_height(OVERLAY_ROWS, true);
        let no_controls = overlay_height(OVERLAY_ROWS, false);
        let no_queue = overlay_height(0, true);
        let compact = overlay_height(0, false);
        assert!(compact < no_controls && compact < no_queue);
        assert!(no_controls < full && no_queue < full);
        assert_eq!(compact, overlay_base_height(false));
    }

    #[test]
    fn links_only_the_album_name_at_the_end_of_the_extra_column() {
        assert_eq!(album_span("458M plays • Ölürüm Sana", 24), Some(13..24));
        assert_eq!(album_span("Adımı Kalbine Yaz", 17), Some(0..17));
        assert_eq!(album_span("458M plays • Ölürüm Sana", 18), Some(13..17));
        assert_eq!(album_span("458M plays • Ölürüm Sana", 13), None);
        assert_eq!(album_span("458M plays • Ölürüm Sana", 8), None);
        assert_eq!(album_span("", 0), None);
    }

    #[test]
    fn links_each_artist_name_to_its_own_page() {
        let credit = |name: &str, id: &str| (name.to_owned(), id.to_owned());
        let mut song = Item {
            subtitle: "Çağrı Sinci, Şehinşah & Çağrı Sinci Jr • 4.9M plays".to_owned(),
            artists: vec![
                credit("Çağrı Sinci", "UC1"),
                credit("Şehinşah", "UC2"),
                credit("Çağrı Sinci Jr", "UC3"),
            ],
            ..Item::default()
        };
        let line = song.subtitle.clone();
        assert_eq!(artist_spans(&song, &line), [(0..11, "UC1"), (13..21, "UC2"), (24..38, "UC3")]);

        song.artists = vec![credit("Çağrı Sinci Jr", "UC3"), credit("Şehinşah", "UC2"), credit("Nobody", "UC9")];
        assert_eq!(artist_spans(&song, &line), [(24..38, "UC3"), (13..21, "UC2")]);

        song.artists.clear();
        assert!(artist_spans(&song, &line).is_empty());
        song.artist_id = "UC1".to_owned();
        assert_eq!(artist_spans(&song, &line), [(0..51, "UC1")]);

        let feat = Item {
            video_id: "vid".to_owned(),
            subtitle: "Justin Bieber, Rascal Flatts • Never Say Never".to_owned(),
            artists: vec![credit("Justin Bieber", "UCjb")],
            ..Item::default()
        };
        let found = artist_targets(&feat, &feat.subtitle);
        assert_eq!(found.len(), 2);
        assert_eq!(found[0].0, 0..13);
        assert!(matches!(&found[0].1, Action::Go(Route::Browse(id)) if id == "UCjb"));
        assert_eq!(found[1].0, 15..28);
        assert!(matches!(&found[1].1, Action::Go(Route::Search(q)) if q == "Rascal Flatts"));

        let tyler = Item {
            video_id: "t".to_owned(),
            subtitle: "Tyler, The Creator • IGOR".to_owned(),
            artists: vec![credit("Tyler, The Creator", "UCty")],
            ..Item::default()
        };
        assert_eq!(artist_targets(&tyler, &tyler.subtitle).len(), 1);
    }

    #[test]
    fn a_drop_among_filtered_rows_targets_the_real_root_position() {
        let make = |id: &str, title: &str| crate::ytm::Item {
            browse_id: id.to_owned(),
            title: title.to_owned(),
            subtitle: "Playlist".to_owned(),
            ..crate::ytm::Item::default()
        };
        let items = [
            make("VL0", "red"),
            make("VL1", "blue one"),
            make("VL2", "green"),
            make("VL3", "blue two"),
        ];
        let mut layout = crate::library::SidebarLayout::default();
        for item in &items {
            layout.pin_item(item);
        }
        let catalog = Catalog::build(&items, &[]);
        let slots = layout.visible_slots(&catalog, "blue", None);
        assert_eq!(slots.len(), 2);
        let rects = vec![
            Rect::from_min_size(pos2(0.0, 0.0), vec2(220.0, 50.0)),
            Rect::from_min_size(pos2(0.0, 50.0), vec2(220.0, 50.0)),
        ];
        let (target, ..) = sidebar_drop_target(&slots, &rects, 1, 10.0);
        assert_eq!(target, DropTarget::Root(1));
        layout.reorder(&slots[1], target, &catalog);
        let order: Vec<String> = layout
            .visible_slots(&catalog, "", None)
            .into_iter()
            .filter_map(|slot| match slot {
                SidebarSlot::RootItem { browse_id, .. } => Some(browse_id),
                _ => None,
            })
            .collect();
        assert_eq!(order, ["VL0", "VL3", "VL1", "VL2"]);
    }

    fn folder_drop_fixture(open: bool) -> (crate::library::SidebarLayout, Catalog, String) {
        let make = |id: &str| crate::ytm::Item {
            browse_id: id.to_owned(),
            title: id.to_owned(),
            subtitle: "Playlist".to_owned(),
            ..crate::ytm::Item::default()
        };
        let items = [make("VLa"), make("VLb"), make("VLc")];
        let mut layout = crate::library::SidebarLayout::default();
        let folder = layout.create_folder("Mix");
        layout.add_to_folder(&folder, &items[0]);
        layout.add_to_folder(&folder, &items[1]);
        layout.pin_item(&items[2]);
        layout.folders[0].open = open;
        (layout, Catalog::build(&items, &[]), folder)
    }

    fn drop_at(pointer_y: f32, open: bool) -> (Vec<String>, DropTarget, bool) {
        let (mut layout, catalog, folder) = folder_drop_fixture(open);
        let slots = layout.visible_slots(&catalog, "", None);
        let rects: Vec<Rect> = (0..slots.len())
            .map(|index| Rect::from_min_size(pos2(0.0, 36.0 * index as f32), vec2(220.0, 36.0)))
            .collect();
        let from = slots.len() - 1;
        let (target, ..) = sidebar_drop_target(&slots, &rects, from, pointer_y);
        layout.reorder(&slots[from], target.clone(), &catalog);
        let folder = layout.folder(&folder).unwrap();
        (folder.items.clone(), target, folder.open)
    }

    #[test]
    fn dropping_on_the_folder_header_appends_and_dropping_on_an_indicator_inserts_there() {
        let (items, target, _) = drop_at(18.0, true);
        assert!(matches!(target, DropTarget::IntoFolder(_)));
        assert_eq!(items, ["VLa", "VLb", "VLc"]);

        let (items, target, _) = drop_at(34.0, true);
        assert!(matches!(target, DropTarget::InFolder(_, 0)));
        assert_eq!(items, ["VLc", "VLa", "VLb"]);

        let (items, target, _) = drop_at(70.0, true);
        assert!(matches!(target, DropTarget::InFolder(_, 1)));
        assert_eq!(items, ["VLa", "VLc", "VLb"]);

        let (items, target, _) = drop_at(106.0, true);
        assert!(matches!(target, DropTarget::InFolder(_, 2)));
        assert_eq!(items, ["VLa", "VLb", "VLc"]);
    }

    #[test]
    fn dropping_on_a_collapsed_folder_appends_and_opens_it_while_its_lower_edge_stays_outside() {
        let (items, target, open) = drop_at(18.0, false);
        assert!(matches!(target, DropTarget::IntoFolder(_)));
        assert_eq!(items, ["VLa", "VLb", "VLc"]);
        assert!(open);

        let (items, target, open) = drop_at(34.0, false);
        assert!(matches!(target, DropTarget::Root(_)));
        assert_eq!(items, ["VLa", "VLb"]);
        assert!(!open);
    }

    #[test]
    fn chip_text_is_centered_on_whole_pixels_and_sits_a_hair_above_the_row_middle() {
        for scale in [1.0_f32, 1.25, 1.5, 2.0] {
            let origin = centered_text_origin(pos2(100.3, 50.6), vec2(41.7, 15.0), scale);
            assert!(((origin.x * scale).fract()).abs() < 1e-3 || ((origin.x * scale).fract() - 1.0).abs() < 1e-3);
            assert!(((origin.y * scale).fract()).abs() < 1e-3 || ((origin.y * scale).fract() - 1.0).abs() < 1e-3);
            let middle = origin.y + 7.5;
            assert!(middle <= 50.6 + 0.5 / scale && middle >= 50.6 - 1.0 - 0.5 / scale);
            assert!((origin.x + 41.7 / 2.0 - 100.3).abs() <= 0.5 / scale + 1e-3);
        }
    }

    #[test]
    fn keeps_the_now_playing_tint_dark_enough_for_white_text() {
        let contrast = |ink: Color32, paper: Color32| (luminance(ink) + 0.05) / (luminance(paper) + 0.05);
        let pale = rgb(0x86917F);
        assert!(contrast(TEXT, pale) < 3.0);
        let tint = dimmed(pale, STAGE_LUMINANCE);
        assert!(contrast(TEXT, tint) > 4.5);
        assert!(tint.g() > tint.r() && tint.r() > tint.b());
        assert_eq!(dimmed(PANEL, STAGE_LUMINANCE), PANEL);
    }

    #[test]
    fn every_wash_keeps_text_and_accent_readable() {
        let contrast = |ink: Color32, paper: Color32| (luminance(ink) + 0.05) / (luminance(paper) + 0.05);
        let over = |ink: Color32, paper: Color32| {
            let alpha = ink.a() as f32 / 255.0;
            let mix = |front: u8, back: u8| {
                (front as f32 / alpha.max(0.01) * alpha + back as f32 * (1.0 - alpha))
                    .round()
                    .min(255.0) as u8
            };
            Color32::from_rgb(mix(ink.r(), paper.r()), mix(ink.g(), paper.g()), mix(ink.b(), paper.b()))
        };
        let tints = [
            None,
            Some(rgb(0xFFFFFF)),
            Some(rgb(0xFFF200)),
            Some(rgb(0x00FFFF)),
            Some(rgb(0xFF00FF)),
            Some(rgb(0x2040FF)),
            Some(rgb(0xE6AA28)),
            Some(rgb(0x141518)),
        ];
        for tint in tints {
            for (floor, brightness) in [
                (BASE, AMBIENT_LUMINANCE),
                (PANEL, SIDE_LUMINANCE),
                (PANEL, WASH_LUMINANCE),
                (BAR_SURFACE, SIDE_LUMINANCE),
                (BAR_SURFACE, WASH_LUMINANCE),
                (RAISED, WASH_LUMINANCE),
            ] {
                let paper = mood_target(tint, floor, brightness);
                assert!(contrast(TEXT, paper) >= 7.0, "{tint:?} text");
                assert!(contrast(over(MUTED, paper), paper) >= 4.5, "{tint:?} muted");
                assert!(contrast(ACCENT, paper) >= 3.0, "{tint:?} accent");
            }
        }
    }

    #[test]
    fn the_lead_keeps_its_text_inside_and_off_the_clear_part_of_the_cover() {
        for width in [380.0, 516.0, 716.0, 1052.0, 1800.0] {
            for height in [lead_height(width), top_result_height(width)] {
                let panel = Rect::from_min_size(pos2(32.0, 80.0), vec2(width, height));
                let place = Spread::of(panel);
                assert_eq!(place.art.width(), place.art.height());
                assert!(panel.contains_rect(place.art));
                assert!(place.left > panel.left() && place.top > panel.top() && place.bottom < panel.bottom());
                assert!(place.line_width >= 120.0 && place.title_width > place.line_width);
                assert!(place.left + place.title_width < place.art.left() + place.art.width() * SPREAD_FADE);
                assert!(place.bottom - PILL_HEIGHT - 40.0 - place.top >= 2.0 * HEADLINE_MIN * 1.2);
            }
        }
    }

    #[test]
    fn lead_text_stays_readable_over_a_white_cover() {
        let paper = mood_target(Some(Color32::WHITE), RAISED, WASH_LUMINANCE);
        let behind = |overlap: f32| Color32::WHITE.lerp_to_gamma(paper, 1.0 - overlap / SPREAD_FADE);
        let contrast = |ink: Color32, paper: Color32| (luminance(ink) + 0.05) / (luminance(paper) + 0.05);
        let line = behind(SPREAD_LINE_OVERLAP);
        let muted = line.lerp_to_gamma(Color32::WHITE, MUTED.a() as f32 / 255.0);
        assert!(contrast(TEXT, behind(SPREAD_TITLE_OVERLAP)) >= 3.0);
        assert!(contrast(muted, line) >= 4.5);
    }

    #[test]
    fn a_record_slides_out_sideways_only() {
        let sleeve = Rect::from_min_size(pos2(40.0, 60.0), Vec2::splat(164.0));
        for out in [0.0, RECORD_PEEK] {
            let (center, radius) = record_frame(sleeve, out);
            assert!((center.x + radius - sleeve.right() - out).abs() < 1e-3);
            assert!(center.y - radius > sleeve.top() && center.y + radius < sleeve.bottom());
            assert!(center.x - radius > sleeve.left());
        }
        const { assert!(RECORD_PEEK < HOME_CARD_GAP && RECORD_PEEK < CARD_GAP) };
    }

    #[test]
    fn draws_text_with_every_system_font_it_finds() {
        for (name, bytes) in fallback_fonts() {
            let mut fonts = FontDefinitions::empty();
            fonts.font_data.insert(name.clone(), Arc::new(FontData::from_static(bytes)));
            fonts.families.insert(FontFamily::Proportional, vec![name.clone()]);
            fonts.families.insert(FontFamily::Monospace, vec![name.clone()]);
            let ctx = egui::Context::default();
            ctx.set_fonts(fonts);
            let _ = ctx.run(Default::default(), |_| {});
            let text: String = "A1中한กकبאঅத"
                .chars()
                .filter(|c| ctx.fonts_mut(|fonts| fonts.has_glyph(&sans(16.0), *c)))
                .collect();
            let galley = ctx.fonts_mut(|fonts| fonts.layout_no_wrap(text.clone(), sans(16.0), TEXT));
            let blank = galley
                .rows
                .iter()
                .flat_map(|row| &row.glyphs)
                .any(|glyph| glyph.uv_rect.size == Vec2::ZERO);
            assert!(!blank, "{name} cannot draw {text:?}");
        }
    }

    #[test]
    fn smooth_scroll_step_damps_clamps_and_snaps_to_rest() {
        let (mid, moving) = step_smooth_scroll(0.0, 200.0, 0.016, SMOOTH_SCROLL_DAMPING);
        assert!(moving && mid > 20.0 && mid < 200.0);
        let (capped, _) = step_smooth_scroll(0.0, 200.0, 10.0, SMOOTH_SCROLL_DAMPING);
        assert!(capped < 100.0, "dt clamp must prevent huge jumps after stall");
        let (settled, moving) = step_smooth_scroll(199.8, 200.0, 0.016, SMOOTH_SCROLL_DAMPING);
        assert!(!moving && settled == 200.0);
    }

    #[test]
    fn sidebar_drop_target_resolves_root_and_folder_drops() {
        let slots = vec![
            SidebarSlot::Folder {
                root_index: 0,
                folder_id: "f1".to_owned(),
            },
            SidebarSlot::FolderItem {
                folder_id: "f1".to_owned(),
                item_index: 0,
                browse_id: "a".to_owned(),
            },
            SidebarSlot::RootItem {
                root_index: 1,
                browse_id: "b".to_owned(),
            },
        ];
        let rects = vec![
            Rect::from_min_size(pos2(0.0, 0.0), vec2(220.0, 40.0)),
            Rect::from_min_size(pos2(0.0, 40.0), vec2(220.0, 50.0)),
            Rect::from_min_size(pos2(0.0, 90.0), vec2(220.0, 50.0)),
        ];

        let (target, line, hit) = sidebar_drop_target(&slots, &rects, 2, 20.0);
        assert_eq!(target, DropTarget::IntoFolder("f1".to_owned()));
        assert_eq!(line, None);
        assert_eq!(hit, Some(0));

        let (target, line, hit) = sidebar_drop_target(&slots, &rects, 2, 50.0);
        assert_eq!(target, DropTarget::InFolder("f1".to_owned(), 0));
        assert_eq!(line, Some((40.0, true)));
        assert_eq!(hit, None);

        let (target, line, hit) = sidebar_drop_target(&slots, &rects, 1, 130.0);
        assert_eq!(target, DropTarget::Root(2));
        assert_eq!(line, Some((140.0, false)));
        assert_eq!(hit, None);

        let (target, line, hit) = sidebar_drop_target(&slots, &rects, 0, 50.0);
        assert_eq!(target, DropTarget::Root(1));
        assert_eq!(line, Some((90.0, false)));
        assert_eq!(hit, None);
    }

    #[test]
    fn smoked_surface_keeps_backdrop_hue_and_stays_dark() {
        let warm = smoked_surface_rgb(Color32::from_rgb(160, 138, 92));
        assert!(warm.r() > warm.b() && warm.g() > warm.b());
        assert!(luminance(warm) <= 0.050);

        let blue = smoked_surface_rgb(Color32::from_rgb(42, 56, 176));
        assert!(blue.b() > blue.r());
        assert!(luminance(blue) <= 0.050);

        assert_eq!(smoked_surface_rgb(Color32::from_rgb(120, 120, 120)), rgb(0x161619));
    }

    #[test]
    fn art_vibe_palette_softens_neon_green_and_skips_neutrals() {
        assert!(art_vibe_palette(Color32::from_rgb(40, 40, 42)).is_none());
        let green = art_vibe_palette(Color32::from_rgb(0, 255, 60)).unwrap();
        assert!(Hsva::from(green[0]).s <= 0.19);
        assert_ne!(green[0], green[1]);
    }

    #[test]
    fn split_release_notes_groups_android_and_capitalizes() {
        let notes = vec![
            "redesigned desktop updates tab".to_owned(),
            "Android: added dedicated update tab".to_owned(),
        ];
        let (general, android) = split_release_notes(&notes);
        assert_eq!(general, vec!["Redesigned desktop updates tab"]);
        assert_eq!(android, vec!["Added dedicated update tab"]);
    }
}
