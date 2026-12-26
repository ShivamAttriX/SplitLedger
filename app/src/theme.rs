use egui::{Color32, CornerRadius, Margin, Stroke, Visuals};

// Exact colors extracted from Splitwise.apk resources.arsc
pub const TEAL_PRIMARY: Color32 = Color32::from_rgb(0x1C, 0xC2, 0x9F); // palette_teal_50 (#1CC29F)
pub const TEAL_POSITIVE: Color32 = Color32::from_rgb(0x18, 0xA5, 0x82); // palette_teal_40 (#18A582)
pub const TEAL_DARK: Color32 = Color32::from_rgb(0x1D, 0x85, 0x6C); // palette_teal_30 (#1D856C)
#[allow(dead_code)]
pub const TEAL_DEEP: Color32 = Color32::from_rgb(0x16, 0x71, 0x5E); // palette_teal_20 (#16715E)
pub const TEAL_TINT_LIGHT: Color32 = Color32::from_rgb(0xEB, 0xF7, 0xF4); // palette_teal_95 (#EBF7F4)
pub const TEAL_TINT_DARK: Color32 = Color32::from_rgb(0x12, 0x35, 0x2E);

pub const ORANGE_OWE: Color32 = Color32::from_rgb(0xF9, 0x68, 0x17); // palette_orange_50 (#F96817)
#[allow(dead_code)]
pub const ORANGE_DARK: Color32 = Color32::from_rgb(0xED, 0x56, 0x01); // palette_orange_40 (#ED5601)
pub const ORANGE_TINT_LIGHT: Color32 = Color32::from_rgb(0xFF, 0xF3, 0xEF); // palette_orange_99 (#FFF3EF)
pub const ORANGE_TINT_DARK: Color32 = Color32::from_rgb(0x3B, 0x20, 0x12);

pub const RED_ERROR: Color32 = Color32::from_rgb(0xC9, 0x21, 0x49); // palette_red_50 (#C92149)

pub const LIGHT_BG: Color32 = Color32::from_rgb(0xF8, 0xF8, 0xFA); // palette_gray_99 (#F8F8FA)
pub const LIGHT_SURFACE: Color32 = Color32::WHITE;
pub const LIGHT_SUBTLE: Color32 = Color32::from_rgb(0xF3, 0xF4, 0xF8); // palette_gray_95 (#F3F4F8)
pub const LIGHT_BORDER: Color32 = Color32::from_rgb(0xE6, 0xE8, 0xEE); // palette_gray_90 (#E6E8EE)

pub const DARK_BG: Color32 = Color32::from_rgb(0x20, 0x22, 0x24); // palette_gray_10 (#202224)
pub const DARK_SURFACE: Color32 = Color32::from_rgb(0x2E, 0x30, 0x33); // palette_gray_20 (#2E3033)
pub const DARK_SUBTLE: Color32 = Color32::from_rgb(0x37, 0x3B, 0x3F); // palette_gray_30 (#373B3F)
pub const DARK_BORDER: Color32 = Color32::from_rgb(0x46, 0x4B, 0x51);

pub const TEXT_DARK: Color32 = Color32::from_rgb(0x20, 0x22, 0x24); // palette_gray_10
pub const TEXT_MUTED_LIGHT: Color32 = Color32::from_rgb(0x52, 0x59, 0x5F); // palette_gray_40
#[allow(dead_code)]
pub const TEXT_MUTED_GRAY: Color32 = Color32::from_rgb(0x6D, 0x76, 0x7E); // palette_gray_50
pub const TEXT_LIGHT: Color32 = Color32::from_rgb(0xF3, 0xF4, 0xF8);
pub const TEXT_MUTED_DARK: Color32 = Color32::from_rgb(0x95, 0xA0, 0xAA); // palette_gray_60

// Distinct chart palette harmonizing with Splitwise teal/orange/slate
pub const CHART_PALETTE: [Color32; 8] = [
    Color32::from_rgb(0x1C, 0xC2, 0x9F), // Teal
    Color32::from_rgb(0xF9, 0x68, 0x17), // Orange
    Color32::from_rgb(0x3B, 0x82, 0xF6), // Blue
    Color32::from_rgb(0xA8, 0x55, 0xF7), // Purple
    Color32::from_rgb(0xEC, 0x48, 0x99), // Rose
    Color32::from_rgb(0xEA, 0xB3, 0x08), // Amber (#EAB308)
    Color32::from_rgb(0x14, 0xB8, 0xA6), // Cyan-Teal
    Color32::from_rgb(0x6D, 0x76, 0x7E), // Slate
];

#[derive(Clone, Copy)]
pub struct Palette {
    pub dark_mode: bool,
    pub bg: Color32,
    pub surface: Color32,
    pub subtle: Color32,
    pub border: Color32,
    pub text: Color32,
    pub muted: Color32,
    pub teal_tint: Color32,
    pub orange_tint: Color32,
}

impl Palette {
    pub fn from_mode(dark_mode: bool) -> Self {
        if dark_mode {
            Self {
                dark_mode: true,
                bg: DARK_BG,
                surface: DARK_SURFACE,
                subtle: DARK_SUBTLE,
                border: DARK_BORDER,
                text: TEXT_LIGHT,
                muted: TEXT_MUTED_DARK,
                teal_tint: TEAL_TINT_DARK,
                orange_tint: ORANGE_TINT_DARK,
            }
        } else {
            Self {
                dark_mode: false,
                bg: LIGHT_BG,
                surface: LIGHT_SURFACE,
                subtle: LIGHT_SUBTLE,
                border: LIGHT_BORDER,
                text: TEXT_DARK,
                muted: TEXT_MUTED_LIGHT,
                teal_tint: TEAL_TINT_LIGHT,
                orange_tint: ORANGE_TINT_LIGHT,
            }
        }
    }
}

pub fn apply_theme(ctx: &egui::Context, dark_mode: bool) {
    let pal = Palette::from_mode(dark_mode);
    let mut visuals = if dark_mode {
        Visuals::dark()
    } else {
        Visuals::light()
    };

    visuals.panel_fill = pal.bg;
    visuals.window_fill = pal.surface;
    visuals.extreme_bg_color = pal.subtle;
    visuals.faint_bg_color = pal.subtle;
    visuals.window_stroke = Stroke::new(1.0_f32, pal.border);
    visuals.window_corner_radius = CornerRadius::same(12);
    visuals.menu_corner_radius = CornerRadius::same(8);

    visuals.widgets.noninteractive.bg_fill = pal.surface;
    visuals.widgets.noninteractive.weak_bg_fill = pal.subtle;
    visuals.widgets.noninteractive.bg_stroke = Stroke::new(1.0_f32, pal.border);
    visuals.widgets.noninteractive.fg_stroke = Stroke::new(1.0_f32, pal.text);
    visuals.widgets.noninteractive.corner_radius = CornerRadius::same(8);

    visuals.widgets.inactive.bg_fill = pal.subtle;
    visuals.widgets.inactive.weak_bg_fill = pal.subtle;
    visuals.widgets.inactive.bg_stroke = Stroke::new(1.0_f32, pal.border);
    visuals.widgets.inactive.fg_stroke = Stroke::new(1.0_f32, pal.text);
    visuals.widgets.inactive.corner_radius = CornerRadius::same(8);

    visuals.widgets.hovered.bg_fill = if dark_mode {
        Color32::from_rgb(0x41, 0x46, 0x4C)
    } else {
        Color32::from_rgb(0xEA, 0xEE, 0xF3)
    };
    visuals.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, TEAL_PRIMARY);
    visuals.widgets.hovered.fg_stroke = Stroke::new(1.0_f32, pal.text);
    visuals.widgets.hovered.corner_radius = CornerRadius::same(8);

    visuals.widgets.active.bg_fill = TEAL_PRIMARY;
    visuals.widgets.active.bg_stroke = Stroke::new(1.0_f32, TEAL_DARK);
    visuals.widgets.active.fg_stroke = Stroke::new(1.5_f32, Color32::WHITE);
    visuals.widgets.active.corner_radius = CornerRadius::same(8);

    visuals.selection.bg_fill = TEAL_PRIMARY.linear_multiply(0.28);
    visuals.selection.stroke = Stroke::new(1.0_f32, TEAL_PRIMARY);

    ctx.set_visuals(visuals);

    let mut style = (*ctx.style()).clone();
    style.spacing.item_spacing = egui::vec2(8.0, 8.0);
    style.spacing.button_padding = egui::vec2(12.0, 7.0);
    style.spacing.window_margin = Margin::same(16);
    ctx.set_style(style);
}

pub fn card_frame(pal: Palette) -> egui::Frame {
    egui::Frame::new()
        .fill(pal.surface)
        .stroke(Stroke::new(1.0_f32, pal.border))
        .corner_radius(CornerRadius::same(10))
        .inner_margin(Margin::same(14))
}

pub fn badge_color(seed: u64) -> Color32 {
    CHART_PALETTE[(seed as usize) % CHART_PALETTE.len()]
}
