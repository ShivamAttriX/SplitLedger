use crate::math::{convert_cents, format_money};
use crate::models::{category_parent, AppData, SELF_USER_ID};
use crate::theme::{card_frame, Palette, CHART_PALETTE, ORANGE_OWE, TEAL_POSITIVE, TEAL_PRIMARY};
use egui::{Align2, Color32, CornerRadius, FontId, Pos2, Rect, Stroke, Vec2};
use std::collections::BTreeMap;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ChartScope {
    AllSpending,
    ByGroup(u64),
    ByFriend(u64),
}

pub fn render_charts_tab(
    ui: &mut egui::Ui,
    data: &AppData,
    pal: Palette,
    scope: &mut ChartScope,
) {
    ui.horizontal(|ui| {
        ui.heading("Charts & Spending Totals");
        ui.add_space(12.0);
        ui.label(
            egui::RichText::new("All analytics unlocked — no Pro paywall")
                .size(12.0)
                .color(TEAL_POSITIVE),
        );
    });
    ui.add_space(6.0);

    // Scope selector bar
    ui.horizontal_wrapped(|ui| {
        if ui
            .selectable_label(*scope == ChartScope::AllSpending, "All Spending")
            .clicked()
        {
            *scope = ChartScope::AllSpending;
        }
        for g in &data.groups {
            let active = *scope == ChartScope::ByGroup(g.id);
            if ui.selectable_label(active, format!("Group: {}", g.name)).clicked() {
                *scope = ChartScope::ByGroup(g.id);
            }
        }
        for p in data.people.iter().filter(|p| p.id != SELF_USER_ID) {
            let active = *scope == ChartScope::ByFriend(p.id);
            if ui.selectable_label(active, format!("Friend: {}", p.name)).clicked() {
                *scope = ChartScope::ByFriend(p.id);
            }
        }
    });

    ui.add_space(10.0);

    let filtered: Vec<_> = data
        .expenses
        .iter()
        .filter(|e| !e.is_payment)
        .filter(|e| match *scope {
            ChartScope::AllSpending => true,
            ChartScope::ByGroup(gid) => e.group_id == Some(gid),
            ChartScope::ByFriend(fid) => e.splits.iter().any(|s| s.person_id == fid),
        })
        .collect();

    let mut total_spend = 0i64;
    let mut your_share = 0i64;
    let mut you_paid = 0i64;
    let mut by_parent_cat: BTreeMap<String, i64> = BTreeMap::new();
    let mut by_month: BTreeMap<String, i64> = BTreeMap::new();
    let mut by_person_share: BTreeMap<u64, i64> = BTreeMap::new();

    for e in &filtered {
        let cost = convert_cents(
            e.cost_cents,
            &e.currency_code,
            &data.default_currency,
            &data.currencies,
        );
        total_spend += cost;
        let parent = category_parent(&e.category).to_string();
        *by_parent_cat.entry(parent).or_default() += cost;

        let month_key = if e.date.len() >= 7 {
            e.date[..7].to_string()
        } else {
            e.date.clone()
        };
        *by_month.entry(month_key).or_default() += cost;

        for s in &e.splits {
            let owed = convert_cents(
                s.owed_cents,
                &e.currency_code,
                &data.default_currency,
                &data.currencies,
            );
            let paid = convert_cents(
                s.paid_cents,
                &e.currency_code,
                &data.default_currency,
                &data.currencies,
            );
            *by_person_share.entry(s.person_id).or_default() += owed;
            if s.person_id == SELF_USER_ID {
                your_share += owed;
                you_paid += paid;
            }
        }
    }

    // KPI Summary Cards
    ui.columns(4, |cols| {
        kpi_card(
            &mut cols[0],
            pal,
            "Total Spending",
            &format_money(total_spend, &data.default_currency, &data.currencies),
            TEAL_PRIMARY,
        );
        kpi_card(
            &mut cols[1],
            pal,
            "Your Total Share",
            &format_money(your_share, &data.default_currency, &data.currencies),
            pal.text,
        );
        kpi_card(
            &mut cols[2],
            pal,
            "You Paid",
            &format_money(you_paid, &data.default_currency, &data.currencies),
            TEAL_POSITIVE,
        );
        let diff = you_paid - your_share;
        let diff_color = if diff >= 0 { TEAL_POSITIVE } else { ORANGE_OWE };
        kpi_card(
            &mut cols[3],
            pal,
            "Net Contribution",
            &format_money(diff, &data.default_currency, &data.currencies),
            diff_color,
        );
    });

    ui.add_space(12.0);

    // Category Donut + Horizontal Breakdown
    ui.columns(2, |cols| {
        card_frame(pal).show(&mut cols[0], |ui| {
            ui.strong("Spending by Category");
            ui.add_space(8.0);
            if by_parent_cat.is_empty() {
                ui.label(egui::RichText::new("No expenses in this view.").color(pal.muted));
            } else {
                let mut cats: Vec<(String, i64)> = by_parent_cat.into_iter().collect();
                cats.sort_by(|a, b| b.1.cmp(&a.1));
                draw_donut_and_legend(ui, pal, data, &cats, total_spend);
            }
        });

        card_frame(pal).show(&mut cols[1], |ui| {
            ui.strong("Monthly Spending Trend");
            ui.add_space(8.0);
            if by_month.is_empty() {
                ui.label(egui::RichText::new("No monthly data available.").color(pal.muted));
            } else {
                let months: Vec<(String, i64)> = by_month.into_iter().collect();
                draw_monthly_bars(ui, pal, data, &months);
            }
        });
    });

    ui.add_space(12.0);

    // Per-Member Share Breakdown
    card_frame(pal).show(ui, |ui| {
        ui.strong("Share Breakdown by Person");
        ui.add_space(8.0);
        if by_person_share.is_empty() {
            ui.label(egui::RichText::new("No member shares yet.").color(pal.muted));
        } else {
            let max_val = by_person_share.values().copied().max().unwrap_or(1).max(1);
            let mut entries: Vec<(u64, i64)> = by_person_share.into_iter().collect();
            entries.sort_by(|a, b| b.1.cmp(&a.1));
            for (idx, (pid, amt)) in entries.into_iter().enumerate() {
                let name = data
                    .people
                    .iter()
                    .find(|p| p.id == pid)
                    .map(|p| p.name.as_str())
                    .unwrap_or("Unknown");
                let pct = if total_spend > 0 {
                    (amt as f64 / total_spend as f64) * 100.0
                } else {
                    0.0
                };
                ui.horizontal(|ui| {
                    ui.allocate_ui_with_layout(
                        Vec2::new(130.0, 22.0),
                        egui::Layout::left_to_right(egui::Align::Center),
                        |ui| {
                            ui.label(name);
                        },
                    );
                    let bar_w = (ui.available_width() - 150.0).max(60.0);
                    let (rect, _) = ui.allocate_exact_size(Vec2::new(bar_w, 16.0), egui::Sense::hover());
                    ui.painter().rect_filled(rect, CornerRadius::same(4), pal.subtle);
                    let fill_w = ((amt as f32 / max_val as f32) * rect.width()).max(4.0);
                    let fill_rect = Rect::from_min_size(rect.min, Vec2::new(fill_w, rect.height()));
                    ui.painter().rect_filled(
                        fill_rect,
                        CornerRadius::same(4),
                        CHART_PALETTE[idx % CHART_PALETTE.len()],
                    );
                    ui.label(format!(
                        "{} ({:.1}%)",
                        format_money(amt, &data.default_currency, &data.currencies),
                        pct
                    ));
                });
            }
        }
    });
}

fn kpi_card(ui: &mut egui::Ui, pal: Palette, title: &str, value: &str, val_color: Color32) {
    card_frame(pal).show(ui, |ui| {
        ui.set_min_width(ui.available_width());
        ui.label(egui::RichText::new(title).size(12.0).color(pal.muted));
        ui.add_space(4.0);
        ui.label(egui::RichText::new(value).size(20.0).strong().color(val_color));
    });
}

fn draw_donut_and_legend(
    ui: &mut egui::Ui,
    pal: Palette,
    data: &AppData,
    cats: &[(String, i64)],
    total: i64,
) {
    ui.horizontal(|ui| {
        let size = 160.0;
        let (rect, _) = ui.allocate_exact_size(Vec2::splat(size), egui::Sense::hover());
        let center = rect.center();
        let outer_r = size * 0.45;
        let inner_r = size * 0.25;
        let painter = ui.painter();

        let denom = total.max(1) as f32;
        let mut start_angle = -std::f32::consts::FRAC_PI_2;
        for (idx, (_, amt)) in cats.iter().enumerate() {
            let sweep = (*amt as f32 / denom) * std::f32::consts::TAU;
            if sweep <= 0.001 {
                continue;
            }
            let color = CHART_PALETTE[idx % CHART_PALETTE.len()];
            draw_ring_sector(painter, center, inner_r, outer_r, start_angle, start_angle + sweep, color);
            start_angle += sweep;
        }
        painter.text(
            center,
            Align2::CENTER_CENTER,
            format_money(total, &data.default_currency, &data.currencies),
            FontId::proportional(13.0),
            pal.text,
        );

        ui.add_space(10.0);
        ui.vertical(|ui| {
            for (idx, (cat, amt)) in cats.iter().enumerate() {
                let color = CHART_PALETTE[idx % CHART_PALETTE.len()];
                let pct = if total > 0 {
                    (*amt as f64 / total as f64) * 100.0
                } else {
                    0.0
                };
                ui.horizontal(|ui| {
                    let (dot_rect, _) = ui.allocate_exact_size(Vec2::splat(10.0), egui::Sense::hover());
                    ui.painter().rect_filled(dot_rect, CornerRadius::same(3), color);
                    ui.label(format!(
                        "{}: {} ({:.0}%)",
                        cat,
                        format_money(*amt, &data.default_currency, &data.currencies),
                        pct
                    ));
                });
            }
        });
    });
}

fn draw_ring_sector(
    painter: &egui::Painter,
    center: Pos2,
    r_inner: f32,
    r_outer: f32,
    a0: f32,
    a1: f32,
    color: Color32,
) {
    let steps = (((a1 - a0).abs() * 24.0) as usize).clamp(4, 48);
    let mut pts = Vec::with_capacity((steps + 1) * 2);
    for i in 0..=steps {
        let t = i as f32 / steps as f32;
        let a = a0 + (a1 - a0) * t;
        pts.push(Pos2::new(center.x + a.cos() * r_outer, center.y + a.sin() * r_outer));
    }
    for i in (0..=steps).rev() {
        let t = i as f32 / steps as f32;
        let a = a0 + (a1 - a0) * t;
        pts.push(Pos2::new(center.x + a.cos() * r_inner, center.y + a.sin() * r_inner));
    }
    painter.add(egui::Shape::convex_polygon(pts, color, Stroke::NONE));
}

fn draw_monthly_bars(
    ui: &mut egui::Ui,
    pal: Palette,
    data: &AppData,
    months: &[(String, i64)],
) {
    let height = 160.0;
    let avail_w = ui.available_width().max(180.0);
    let (rect, _) = ui.allocate_exact_size(Vec2::new(avail_w, height), egui::Sense::hover());
    let painter = ui.painter();

    let max_val = months.iter().map(|m| m.1).max().unwrap_or(1).max(1) as f32;
    let n = months.len().max(1);
    let slot_w = rect.width() / (n as f32);
    let bar_w = (slot_w * 0.56).clamp(18.0, 56.0);
    let chart_bottom = rect.bottom() - 24.0;
    let chart_top = rect.top() + 18.0;
    let chart_h = (chart_bottom - chart_top).max(20.0);

    painter.line_segment(
        [Pos2::new(rect.left(), chart_bottom), Pos2::new(rect.right(), chart_bottom)],
        Stroke::new(1.0_f32, pal.border),
    );

    for (idx, (label, val)) in months.iter().enumerate() {
        let cx = rect.left() + slot_w * (idx as f32 + 0.5);
        let h = ((*val as f32 / max_val) * chart_h).max(4.0);
        let bar_rect = Rect::from_min_max(
            Pos2::new(cx - bar_w * 0.5, chart_bottom - h),
            Pos2::new(cx + bar_w * 0.5, chart_bottom),
        );
        painter.rect_filled(bar_rect, CornerRadius::same(4), TEAL_PRIMARY);
        painter.text(
            Pos2::new(cx, chart_bottom - h - 4.0),
            Align2::CENTER_BOTTOM,
            format_money(*val, &data.default_currency, &data.currencies),
            FontId::proportional(10.5),
            pal.text,
        );
        painter.text(
            Pos2::new(cx, chart_bottom + 6.0),
            Align2::CENTER_TOP,
            label,
            FontId::proportional(11.0),
            pal.muted,
        );
    }
}
