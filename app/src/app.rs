use crate::math::{
    compute_group_debts, convert_cents, format_money, net_balance_for_person,
    pairwise_balance_with_self,
};
use crate::models::{
    export_csv, load_data, sample_data, save_data, ActivityEntry, AppData, ExpenseComment,
    RepeatInterval, SplitType, SELF_USER_ID,
};
use crate::theme::{
    apply_theme, badge_color, card_frame, Palette, ORANGE_OWE, RED_ERROR, TEAL_POSITIVE,
    TEAL_PRIMARY,
};
use crate::ui_charts::{render_charts_tab, ChartScope};
use crate::ui_modals::{
    render_expense_modal, render_friend_modal, render_group_modal, render_settle_modal,
    ExpenseDraft, FriendDraft, GroupDraft, ModalAction, SettleDraft,
};
use chrono::Local;
use egui::{Align2, Color32, CornerRadius, FontId, Pos2, RichText, Stroke, Vec2};
use std::path::PathBuf;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MainTab {
    Groups,
    Friends,
    Activity,
    Charts,
    Account,
}

pub struct SplitLedgerApp {
    data: AppData,
    tab: MainTab,
    selected_group_id: Option<u64>,
    selected_friend_id: Option<u64>,
    selected_expense_id: Option<u64>,
    search_query: String,
    chart_scope: ChartScope,
    comment_draft: String,
    status_msg: Option<String>,

    expense_modal: Option<ExpenseDraft>,
    settle_modal: Option<SettleDraft>,
    group_modal: Option<GroupDraft>,
    friend_modal: Option<FriendDraft>,

    // Screenshot automation mode
    screenshot_path: Option<PathBuf>,
    frame_count: u32,
    screenshot_requested: bool,
    screenshot_saved: bool,
    theme_applied_dark: Option<bool>,
}

impl SplitLedgerApp {
    pub fn new(cc: &eframe::CreationContext<'_>, screenshot_path: Option<PathBuf>) -> Self {
        let data = if screenshot_path.is_some() {
            sample_data()
        } else {
            load_data()
        };
        apply_theme(&cc.egui_ctx, data.dark_mode);
        let first_group = data.groups.first().map(|g| g.id);
        let first_friend = data
            .people
            .iter()
            .find(|p| p.id != SELF_USER_ID)
            .map(|p| p.id);

        Self {
            theme_applied_dark: Some(data.dark_mode),
            data,
            tab: MainTab::Groups,
            selected_group_id: first_group,
            selected_friend_id: first_friend,
            selected_expense_id: None,
            search_query: String::new(),
            chart_scope: ChartScope::AllSpending,
            comment_draft: String::new(),
            status_msg: None,
            expense_modal: None,
            settle_modal: None,
            group_modal: None,
            friend_modal: None,
            screenshot_path,
            frame_count: 0,
            screenshot_requested: false,
            screenshot_saved: false,
        }
    }

    fn persist(&mut self) {
        if self.screenshot_path.is_some() {
            return;
        }
        if let Err(e) = save_data(&self.data) {
            self.status_msg = Some(format!("Save warning: {}", e));
        }
    }

    fn person_name(&self, pid: u64) -> &str {
        if pid == SELF_USER_ID {
            return &self.data.self_name;
        }
        self.data
            .people
            .iter()
            .find(|p| p.id == pid)
            .map(|p| p.name.as_str())
            .unwrap_or("Unknown")
    }

    fn handle_screenshot(&mut self, ctx: &egui::Context) {
        let Some(ref target_path) = self.screenshot_path.clone() else {
            return;
        };

        self.frame_count = self.frame_count.saturating_add(1);

        // Check if screenshot event arrived
        let captured = ctx.input(|i| {
            i.raw.events.iter().find_map(|ev| match ev {
                egui::Event::Screenshot { image, .. } => Some(image.clone()),
                _ => None,
            })
        });

        if let Some(img) = captured {
            if !self.screenshot_saved {
                if let Some(parent) = target_path.parent() {
                    let _ = std::fs::create_dir_all(parent);
                }
                let rgba: Vec<u8> = img.pixels.iter().flat_map(|c| c.to_array()).collect();
                let _ = image::save_buffer(
                    target_path,
                    &rgba,
                    img.width() as u32,
                    img.height() as u32,
                    image::ColorType::Rgba8,
                );
                self.screenshot_saved = true;
                ctx.send_viewport_cmd(egui::ViewportCommand::Close);
            }
            return;
        }

        if self.frame_count >= 120 && !self.screenshot_requested {
            self.screenshot_requested = true;
            ctx.send_viewport_cmd(egui::ViewportCommand::Screenshot(egui::UserData::default()));
        }

        // Keep rendering continuously even when unfocused
        ctx.request_repaint();
    }
}

impl eframe::App for SplitLedgerApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        if self.theme_applied_dark != Some(self.data.dark_mode) {
            apply_theme(ctx, self.data.dark_mode);
            self.theme_applied_dark = Some(self.data.dark_mode);
        }

        let pal = Palette::from_mode(self.data.dark_mode);

        // Top Bar
        egui::TopBottomPanel::top("top_bar")
            .frame(
                egui::Frame::new()
                    .fill(pal.surface)
                    .stroke(Stroke::new(1.0_f32, pal.border))
                    .inner_margin(egui::Margin::symmetric(16, 10)),
            )
            .show(ctx, |ui| {
                ui.horizontal(|ui| {
                    // Geometric brand badge + SplitLedger title
                    let (logo_rect, _) =
                        ui.allocate_exact_size(Vec2::splat(28.0), egui::Sense::hover());
                    draw_splitledger_logo(ui.painter(), logo_rect);
                    ui.label(RichText::new("SplitLedger").size(18.0).strong().color(pal.text));
                    ui.add_space(14.0);

                    // Primary Navigation Tabs
                    for (t, label) in [
                        (MainTab::Groups, "Groups"),
                        (MainTab::Friends, "Friends"),
                        (MainTab::Activity, "Activity"),
                        (MainTab::Charts, "Charts"),
                        (MainTab::Account, "Account"),
                    ] {
                        let active = self.tab == t;
                        let btn = egui::Button::new(
                            RichText::new(label)
                                .strong()
                                .color(if active { Color32::WHITE } else { pal.text }),
                        )
                        .fill(if active { TEAL_PRIMARY } else { pal.subtle });
                        if ui.add(btn).clicked() {
                            self.tab = t;
                        }
                    }

                    ui.add_space(10.0);

                    // Global Search (Pro unlocked)
                    ui.add(
                        egui::TextEdit::singleline(&mut self.search_query)
                            .hint_text("Search expenses, friends, groups...")
                            .desired_width(210.0),
                    );
                    if !self.search_query.is_empty() && ui.small_button("×").clicked() {
                        self.search_query.clear();
                    }

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        let theme_label = if self.data.dark_mode { "Light" } else { "Dark" };
                        if ui.button(theme_label).clicked() {
                            self.data.dark_mode = !self.data.dark_mode;
                            self.persist();
                        }

                        if ui.button("Settle Up").clicked() {
                            let friend = self
                                .selected_friend_id
                                .or_else(|| {
                                    self.data
                                        .people
                                        .iter()
                                        .find(|p| p.id != SELF_USER_ID)
                                        .map(|p| p.id)
                                })
                                .unwrap_or(SELF_USER_ID);
                            let bal = pairwise_balance_with_self(&self.data, friend);
                            let (from_id, to_id, amt) = if bal < 0 {
                                (SELF_USER_ID, friend, -bal)
                            } else {
                                (friend, SELF_USER_ID, bal)
                            };
                            self.settle_modal = Some(SettleDraft::new(
                                &self.data,
                                from_id,
                                to_id,
                                amt,
                                if self.tab == MainTab::Groups {
                                    self.selected_group_id
                                } else {
                                    None
                                },
                            ));
                        }

                        let add_btn = egui::Button::new(
                            RichText::new("+ Add Expense").color(Color32::WHITE).strong(),
                        )
                        .fill(TEAL_PRIMARY);
                        if ui.add(add_btn).clicked() {
                            let pre_g = if self.tab == MainTab::Groups {
                                self.selected_group_id
                            } else {
                                None
                            };
                            let pre_f = if self.tab == MainTab::Friends {
                                self.selected_friend_id
                            } else {
                                None
                            };
                            self.expense_modal = Some(ExpenseDraft::new(&self.data, pre_g, pre_f));
                        }
                    });
                });
            });

        // Left Sidebar
        egui::SidePanel::left("left_sidebar")
            .resizable(true)
            .default_width(250.0)
            .min_width(210.0)
            .frame(
                egui::Frame::new()
                    .fill(pal.surface)
                    .stroke(Stroke::new(1.0_f32, pal.border))
                    .inner_margin(egui::Margin::same(12)),
            )
            .show(ctx, |ui| {
                self.render_sidebar(ui, pal);
            });

        // Main Workspace
        egui::CentralPanel::default()
            .frame(
                egui::Frame::new()
                    .fill(pal.bg)
                    .inner_margin(egui::Margin::same(16)),
            )
            .show(ctx, |ui| {
                if let Some(msg) = &self.status_msg.clone() {
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(msg).color(TEAL_POSITIVE));
                        if ui.small_button("Dismiss").clicked() {
                            self.status_msg = None;
                        }
                    });
                    ui.add_space(6.0);
                }

                egui::ScrollArea::vertical().show(ui, |ui| match self.tab {
                    MainTab::Groups => self.render_groups_tab(ui, pal),
                    MainTab::Friends => self.render_friends_tab(ui, pal),
                    MainTab::Activity => self.render_activity_tab(ui, pal),
                    MainTab::Charts => render_charts_tab(ui, &self.data, pal, &mut self.chart_scope),
                    MainTab::Account => self.render_account_tab(ui, pal),
                });
            });

        // Render Modals
        if let Some(mut draft) = self.expense_modal.take() {
            match render_expense_modal(ctx, &mut self.data, pal, &mut draft) {
                ModalAction::None => self.expense_modal = Some(draft),
                ModalAction::Close => {}
                ModalAction::Changed => {
                    self.persist();
                    self.status_msg = Some("Expense saved.".into());
                }
            }
        }
        if let Some(mut draft) = self.settle_modal.take() {
            match render_settle_modal(ctx, &mut self.data, &mut draft) {
                ModalAction::None => self.settle_modal = Some(draft),
                ModalAction::Close => {}
                ModalAction::Changed => {
                    self.persist();
                    self.status_msg = Some("Payment recorded.".into());
                }
            }
        }
        if let Some(mut draft) = self.group_modal.take() {
            match render_group_modal(ctx, &mut self.data, &mut draft) {
                ModalAction::None => self.group_modal = Some(draft),
                ModalAction::Close => {}
                ModalAction::Changed => {
                    if draft.editing_id.is_none() {
                        self.selected_group_id = self.data.groups.last().map(|g| g.id);
                    }
                    self.persist();
                    self.status_msg = Some("Group saved.".into());
                }
            }
        }
        if let Some(mut draft) = self.friend_modal.take() {
            match render_friend_modal(ctx, &mut self.data, &mut draft) {
                ModalAction::None => self.friend_modal = Some(draft),
                ModalAction::Close => {}
                ModalAction::Changed => {
                    self.selected_friend_id = self.data.people.last().map(|p| p.id);
                    self.persist();
                    self.status_msg = Some("Friend added.".into());
                }
            }
        }

        self.handle_screenshot(ctx);
    }
}

impl SplitLedgerApp {
    fn render_sidebar(&mut self, ui: &mut egui::Ui, pal: Palette) {
        let overall = net_balance_for_person(&self.data, SELF_USER_ID, None);
        let (owed_to_you, you_owe) = self.compute_total_owed_split();

        let (box_bg, headline, val_color) = if overall > 0 {
            (
                pal.teal_tint,
                format!(
                    "Overall, you are owed {}",
                    format_money(overall, &self.data.default_currency, &self.data.currencies)
                ),
                TEAL_POSITIVE,
            )
        } else if overall < 0 {
            (
                pal.orange_tint,
                format!(
                    "Overall, you owe {}",
                    format_money(-overall, &self.data.default_currency, &self.data.currencies)
                ),
                ORANGE_OWE,
            )
        } else {
            (pal.subtle, "All settled up".into(), pal.muted)
        };

        egui::Frame::new()
            .fill(box_bg)
            .corner_radius(CornerRadius::same(10))
            .inner_margin(egui::Margin::same(12))
            .show(ui, |ui| {
                ui.set_min_width(ui.available_width());
                ui.label(RichText::new(headline).strong().size(14.0).color(val_color));
                ui.add_space(4.0);
                ui.horizontal(|ui| {
                    ui.label(
                        RichText::new(format!(
                            "+{}",
                            format_money(owed_to_you, &self.data.default_currency, &self.data.currencies)
                        ))
                        .size(11.5)
                        .color(TEAL_POSITIVE),
                    );
                    ui.label(RichText::new("|").color(pal.muted));
                    ui.label(
                        RichText::new(format!(
                            "-{}",
                            format_money(you_owe, &self.data.default_currency, &self.data.currencies)
                        ))
                        .size(11.5)
                        .color(ORANGE_OWE),
                    );
                });
            });

        ui.add_space(12.0);
        egui::ScrollArea::vertical().show(ui, |ui| {
            // Groups section
            ui.horizontal(|ui| {
                ui.label(RichText::new("GROUPS").size(11.5).strong().color(pal.muted));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui.small_button("+ New").clicked() {
                        self.group_modal = Some(GroupDraft::new());
                    }
                });
            });
            ui.add_space(4.0);

            let groups_snap: Vec<(u64, String, i64)> = self
                .data
                .groups
                .iter()
                .map(|g| {
                    let net = net_balance_for_person(&self.data, SELF_USER_ID, Some(g.id));
                    (g.id, g.name.clone(), net)
                })
                .collect();

            for (gid, gname, net) in groups_snap {
                let selected = self.tab == MainTab::Groups && self.selected_group_id == Some(gid);
                let resp = ui.selectable_label(selected, gname);
                if resp.clicked() {
                    self.selected_group_id = Some(gid);
                    self.selected_expense_id = None;
                    self.tab = MainTab::Groups;
                }
                if net != 0 {
                    let (txt, col) = if net > 0 {
                        (
                            format!("  owed {}", format_money(net, &self.data.default_currency, &self.data.currencies)),
                            TEAL_POSITIVE,
                        )
                    } else {
                        (
                            format!("  owe {}", format_money(-net, &self.data.default_currency, &self.data.currencies)),
                            ORANGE_OWE,
                        )
                    };
                    ui.label(RichText::new(txt).size(11.0).color(col));
                }
            }

            ui.add_space(12.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new("FRIENDS").size(11.5).strong().color(pal.muted));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    if ui.small_button("+ Add").clicked() {
                        self.friend_modal = Some(FriendDraft::new());
                    }
                });
            });
            ui.add_space(4.0);

            let friends_snap: Vec<(u64, String, i64)> = self
                .data
                .people
                .iter()
                .filter(|p| p.id != SELF_USER_ID)
                .map(|p| (p.id, p.name.clone(), pairwise_balance_with_self(&self.data, p.id)))
                .collect();

            for (fid, fname, bal) in friends_snap {
                let selected = self.tab == MainTab::Friends && self.selected_friend_id == Some(fid);
                if ui.selectable_label(selected, fname).clicked() {
                    self.selected_friend_id = Some(fid);
                    self.selected_expense_id = None;
                    self.tab = MainTab::Friends;
                }
                if bal != 0 {
                    let (txt, col) = if bal > 0 {
                        (
                            format!("  owes you {}", format_money(bal, &self.data.default_currency, &self.data.currencies)),
                            TEAL_POSITIVE,
                        )
                    } else {
                        (
                            format!("  you owe {}", format_money(-bal, &self.data.default_currency, &self.data.currencies)),
                            ORANGE_OWE,
                        )
                    };
                    ui.label(RichText::new(txt).size(11.0).color(col));
                }
            }
        });
    }

    fn compute_total_owed_split(&self) -> (i64, i64) {
        let mut owed_to_you = 0i64;
        let mut you_owe = 0i64;
        for p in self.data.people.iter().filter(|p| p.id != SELF_USER_ID) {
            let bal = pairwise_balance_with_self(&self.data, p.id);
            if bal > 0 {
                owed_to_you += bal;
            } else if bal < 0 {
                you_owe += -bal;
            }
        }
        (owed_to_you, you_owe)
    }

    fn render_groups_tab(&mut self, ui: &mut egui::Ui, pal: Palette) {
        let Some(gid) = self.selected_group_id else {
            card_frame(pal).show(ui, |ui| {
                ui.heading("No Group Selected");
                ui.label("Create or select a group from the sidebar to split expenses.");
                if ui.button("+ Create Group").clicked() {
                    self.group_modal = Some(GroupDraft::new());
                }
            });
            return;
        };

        let Some(group) = self.data.groups.iter().find(|g| g.id == gid).cloned() else {
            return;
        };

        let group_expenses: Vec<_> = self
            .data
            .expenses
            .iter()
            .filter(|e| e.group_id == Some(gid))
            .filter(|e| self.matches_search(e))
            .cloned()
            .collect();

        let total_group_spend: i64 = self
            .data
            .expenses
            .iter()
            .filter(|e| e.group_id == Some(gid) && !e.is_payment)
            .map(|e| {
                convert_cents(
                    e.cost_cents,
                    &e.currency_code,
                    &self.data.default_currency,
                    &self.data.currencies,
                )
            })
            .sum();

        // Group Header Card
        card_frame(pal).show(ui, |ui| {
            ui.horizontal(|ui| {
                let (badge_rect, _) =
                    ui.allocate_exact_size(Vec2::splat(40.0), egui::Sense::hover());
                ui.painter().rect_filled(badge_rect, CornerRadius::same(10), badge_color(gid));
                ui.painter().text(
                    badge_rect.center(),
                    Align2::CENTER_CENTER,
                    group.name.chars().next().unwrap_or('G').to_uppercase().to_string(),
                    FontId::proportional(18.0),
                    Color32::WHITE,
                );
                ui.add_space(6.0);
                ui.vertical(|ui| {
                    ui.horizontal(|ui| {
                        ui.heading(&group.name);
                        ui.label(
                            RichText::new(format!("• {} • {} members", group.group_type.label(), group.member_ids.len()))
                                .size(12.5)
                                .color(pal.muted),
                        );
                    });
                    let your_net = net_balance_for_person(&self.data, SELF_USER_ID, Some(gid));
                    let net_str = if your_net > 0 {
                        format!(
                            "You are owed {}",
                            format_money(your_net, &self.data.default_currency, &self.data.currencies)
                        )
                    } else if your_net < 0 {
                        format!(
                            "You owe {}",
                            format_money(-your_net, &self.data.default_currency, &self.data.currencies)
                        )
                    } else {
                        "You are settled up in this group".into()
                    };
                    let net_col = if your_net > 0 {
                        TEAL_POSITIVE
                    } else if your_net < 0 {
                        ORANGE_OWE
                    } else {
                        pal.muted
                    };
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(net_str).strong().color(net_col));
                        ui.label(
                            RichText::new(format!(
                                "  |  Total group spending: {}",
                                format_money(total_group_spend, &self.data.default_currency, &self.data.currencies)
                            ))
                            .size(12.5)
                            .color(pal.muted),
                        );
                    });
                });

                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let del_g = egui::Button::new(RichText::new("Delete").color(RED_ERROR));
                    if ui.add(del_g).clicked() {
                        let gname = group.name.clone();
                        self.data.groups.retain(|g| g.id != gid);
                        self.data.expenses.retain(|e| e.group_id != Some(gid));
                        self.selected_group_id = self.data.groups.first().map(|g| g.id);
                        self.selected_expense_id = None;
                        if self.chart_scope == ChartScope::ByGroup(gid) {
                            self.chart_scope = ChartScope::AllSpending;
                        }
                        self.data.activity.insert(
                            0,
                            ActivityEntry {
                                timestamp: Local::now().format("%Y-%m-%d").to_string(),
                                summary: format!("Deleted group \"{}\"", gname),
                                expense_id: None,
                                group_id: None,
                            },
                        );
                        self.persist();
                        self.status_msg = Some(format!("Deleted group \"{}\".", gname));
                    }
                    if ui.button("Settings").clicked() {
                        self.group_modal = Some(GroupDraft::from_group(&group));
                    }
                    if ui.button("Charts").clicked() {
                        self.chart_scope = ChartScope::ByGroup(gid);
                        self.tab = MainTab::Charts;
                    }
                    if ui.button("Export CSV").clicked() {
                        if let Some(path) = rfd::FileDialog::new()
                            .set_file_name(&format!("{}.csv", group.name.replace(' ', "_")))
                            .save_file()
                        {
                            let csv = export_csv(&self.data, Some(gid));
                            match std::fs::write(&path, csv) {
                                Ok(()) => {
                                    self.status_msg =
                                        Some(format!("Exported CSV to {}", path.display()))
                                }
                                Err(e) => self.status_msg = Some(format!("Export failed: {}", e)),
                            }
                        }
                    }
                });
            });

            ui.add_space(6.0);
            ui.horizontal(|ui| {
                let mut simplify = group.simplify_debts;
                if ui.checkbox(&mut simplify, "Simplify debts").changed() {
                    if let Some(g_mut) = self.data.groups.iter_mut().find(|g| g.id == gid) {
                        g_mut.simplify_debts = simplify;
                    }
                    self.persist();
                }

                // Unlocked Pro feature: Convert all group expenses to default currency
                let has_foreign = self.data.expenses.iter().any(|e| {
                    e.group_id == Some(gid)
                        && !e.currency_code.eq_ignore_ascii_case(&self.data.default_currency)
                });
                if has_foreign {
                    if ui
                        .button(format!("Convert all to {}", self.data.default_currency))
                        .clicked()
                    {
                        self.convert_expenses_to_default(Some(gid), None);
                    }
                }
            });
        });

        ui.add_space(10.0);

        // Group Debts & Repayments Card
        let debt_summary = compute_group_debts(&self.data, gid);
        card_frame(pal).show(ui, |ui| {
            ui.set_min_width(ui.available_width());
            ui.horizontal(|ui| {
                ui.strong("Balances & Suggested Repayments");
                if group.simplify_debts && debt_summary.repayments_saved > 0 {
                    ui.label(
                        RichText::new(format!(
                            "Simplify debts is on, saving {} repayment(s)",
                            debt_summary.repayments_saved
                        ))
                        .size(12.0)
                        .color(TEAL_POSITIVE),
                    );
                } else if !group.simplify_debts && debt_summary.repayments_saved > 0 {
                    ui.label(
                        RichText::new(format!(
                            "Turning on simplify debts would save {} repayment(s)",
                            debt_summary.repayments_saved
                        ))
                        .size(12.0)
                        .color(pal.muted),
                    );
                }
            });
            ui.add_space(4.0);
            if debt_summary.active.is_empty() {
                ui.label(RichText::new("Everyone is settled up in this group!").color(TEAL_POSITIVE));
            } else {
                for edge in &debt_summary.active {
                    let from_name = self.person_name(edge.from_id).to_string();
                    let to_name = self.person_name(edge.to_id).to_string();
                    let amt_str = format_money(
                        edge.amount_cents,
                        &self.data.default_currency,
                        &self.data.currencies,
                    );
                    ui.horizontal(|ui| {
                        let col = if edge.from_id == SELF_USER_ID {
                            ORANGE_OWE
                        } else if edge.to_id == SELF_USER_ID {
                            TEAL_POSITIVE
                        } else {
                            pal.text
                        };
                        ui.label(
                            RichText::new(format!("{} owes {} {}", from_name, to_name, amt_str))
                                .color(col),
                        );
                        if ui.small_button("Settle").clicked() {
                            self.settle_modal = Some(SettleDraft::new(
                                &self.data,
                                edge.from_id,
                                edge.to_id,
                                edge.amount_cents,
                                Some(gid),
                            ));
                        }
                    });
                }
            }
        });

        ui.add_space(10.0);

        // Expenses list + optional detail panel
        self.render_expense_list(ui, pal, &group_expenses);
    }

    fn render_friends_tab(&mut self, ui: &mut egui::Ui, pal: Palette) {
        let Some(fid) = self.selected_friend_id else {
            card_frame(pal).show(ui, |ui| {
                ui.heading("No Friend Selected");
                if ui.button("+ Add Friend").clicked() {
                    self.friend_modal = Some(FriendDraft::new());
                }
            });
            return;
        };
        let Some(friend) = self.data.people.iter().find(|p| p.id == fid).cloned() else {
            return;
        };

        let bal = pairwise_balance_with_self(&self.data, fid);
        card_frame(pal).show(ui, |ui| {
            ui.horizontal(|ui| {
                let (badge_rect, _) =
                    ui.allocate_exact_size(Vec2::splat(40.0), egui::Sense::hover());
                ui.painter()
                    .circle_filled(badge_rect.center(), 20.0, badge_color(fid));
                ui.painter().text(
                    badge_rect.center(),
                    Align2::CENTER_CENTER,
                    friend.name.chars().next().unwrap_or('F').to_uppercase().to_string(),
                    FontId::proportional(17.0),
                    Color32::WHITE,
                );
                ui.add_space(6.0);
                ui.vertical(|ui| {
                    ui.heading(&friend.name);
                    let (msg, col) = if bal > 0 {
                        (
                            format!(
                                "{} owes you {}",
                                friend.name,
                                format_money(bal, &self.data.default_currency, &self.data.currencies)
                            ),
                            TEAL_POSITIVE,
                        )
                    } else if bal < 0 {
                        (
                            format!(
                                "You owe {} {}",
                                friend.name,
                                format_money(-bal, &self.data.default_currency, &self.data.currencies)
                            ),
                            ORANGE_OWE,
                        )
                    } else {
                        ("You are all settled up".into(), pal.muted)
                    };
                    ui.label(RichText::new(msg).strong().color(col));
                });

                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let remove_btn = egui::Button::new(RichText::new("Remove").color(RED_ERROR));
                    if ui.add(remove_btn).clicked() {
                        let fname = friend.name.clone();
                        self.data.people.retain(|p| p.id != fid);
                        for g in &mut self.data.groups {
                            g.member_ids.retain(|&id| id != fid);
                        }
                        self.data
                            .expenses
                            .retain(|e| e.group_id.is_some() || !e.splits.iter().any(|s| s.person_id == fid));
                        self.selected_friend_id = self
                            .data
                            .people
                            .iter()
                            .find(|p| p.id != SELF_USER_ID)
                            .map(|p| p.id);
                        if self.chart_scope == ChartScope::ByFriend(fid) {
                            self.chart_scope = ChartScope::AllSpending;
                        }
                        self.persist();
                        self.status_msg = Some(format!("Removed friend \"{}\".", fname));
                    }
                    if ui.button("Charts").clicked() {
                        self.chart_scope = ChartScope::ByFriend(fid);
                        self.tab = MainTab::Charts;
                    }
                    let settle_btn = egui::Button::new(
                        RichText::new("Settle Up").color(Color32::WHITE).strong(),
                    )
                    .fill(TEAL_PRIMARY);
                    if ui.add(settle_btn).clicked() {
                        let (from_id, to_id, amt) = if bal < 0 {
                            (SELF_USER_ID, fid, -bal)
                        } else {
                            (fid, SELF_USER_ID, bal)
                        };
                        self.settle_modal =
                            Some(SettleDraft::new(&self.data, from_id, to_id, amt, None));
                    }
                    if ui.button("Add Expense").clicked() {
                        self.expense_modal = Some(ExpenseDraft::new(&self.data, None, Some(fid)));
                    }
                    let has_foreign = self.data.expenses.iter().any(|e| {
                        e.group_id.is_none()
                            && e.splits.iter().any(|s| s.person_id == fid)
                            && !e.currency_code.eq_ignore_ascii_case(&self.data.default_currency)
                    });
                    if has_foreign
                        && ui
                            .button(format!("Convert to {}", self.data.default_currency))
                            .clicked()
                    {
                        self.convert_expenses_to_default(None, Some(fid));
                    }
                });
            });
        });

        ui.add_space(10.0);

        let shared_expenses: Vec<_> = self
            .data
            .expenses
            .iter()
            .filter(|e| e.splits.iter().any(|s| s.person_id == fid))
            .filter(|e| self.matches_search(e))
            .cloned()
            .collect();

        self.render_expense_list(ui, pal, &shared_expenses);
    }

    fn render_expense_list(&mut self, ui: &mut egui::Ui, pal: Palette, expenses: &[crate::models::Expense]) {
        if expenses.is_empty() {
            card_frame(pal).show(ui, |ui| {
                ui.label(RichText::new("No matching expenses.").color(pal.muted));
            });
            return;
        }

        let mut delete_id = None;
        let mut repeat_clone_id = None;

        for e in expenses {
            let is_selected = self.selected_expense_id == Some(e.id);
            card_frame(pal).show(ui, |ui| {
                ui.horizontal(|ui| {
                    // Date + category pill
                    ui.vertical(|ui| {
                        ui.set_min_width(82.0);
                        ui.label(RichText::new(&e.date).size(11.5).color(pal.muted));
                        ui.label(
                            RichText::new(if e.is_payment { "Payment" } else { &e.category })
                                .size(11.0)
                                .color(TEAL_DARK_OR_LIGHT(&pal)),
                        );
                    });

                    ui.vertical(|ui| {
                        ui.horizontal(|ui| {
                            if ui
                                .selectable_label(is_selected, RichText::new(&e.description).strong().size(14.5))
                                .clicked()
                            {
                                self.selected_expense_id = if is_selected { None } else { Some(e.id) };
                            }
                            if e.repeat_interval != RepeatInterval::Never {
                                ui.label(
                                    RichText::new(format!("[Repeats {}]", e.repeat_interval.label()))
                                        .size(11.0)
                                        .color(TEAL_POSITIVE),
                                );
                            }
                            if e.split_type != SplitType::Equal && !e.is_payment {
                                ui.label(
                                    RichText::new(format!("[{}]", e.split_type.label()))
                                        .size(11.0)
                                        .color(pal.muted),
                                );
                            }
                        });
                        let payers: Vec<String> = e
                            .splits
                            .iter()
                            .filter(|s| s.paid_cents > 0)
                            .map(|s| {
                                format!(
                                    "{} paid {}",
                                    self.person_name(s.person_id),
                                    format_money(s.paid_cents, &e.currency_code, &self.data.currencies)
                                )
                            })
                            .collect();
                        ui.label(RichText::new(payers.join(", ")).size(12.0).color(pal.muted));
                    });

                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.small_button("Delete").clicked() {
                            delete_id = Some(e.id);
                        }
                        if !e.is_payment && ui.small_button("Edit").clicked() {
                            self.expense_modal = Some(ExpenseDraft::from_expense(e));
                        }
                        if e.repeat_interval != RepeatInterval::Never
                            && ui.small_button("Repeat Now").clicked()
                        {
                            repeat_clone_id = Some(e.id);
                        }

                        // Your net on this expense
                        let self_net = e
                            .splits
                            .iter()
                            .find(|s| s.person_id == SELF_USER_ID)
                            .map(|s| s.paid_cents - s.owed_cents)
                            .unwrap_or(0);
                        ui.add_space(12.0);
                        ui.allocate_ui_with_layout(
                            Vec2::new(115.0, 34.0),
                            egui::Layout::top_down(egui::Align::Max),
                            |ui| {
                                if self_net > 0 {
                                    ui.label(
                                        RichText::new(if e.is_payment { "you paid" } else { "you lent" })
                                            .size(10.5)
                                            .color(TEAL_POSITIVE),
                                    );
                                    ui.label(
                                        RichText::new(format_money(
                                            self_net,
                                            &e.currency_code,
                                            &self.data.currencies,
                                        ))
                                        .strong()
                                        .color(TEAL_POSITIVE),
                                    );
                                } else if self_net < 0 {
                                    ui.label(
                                        RichText::new(if e.is_payment { "you received" } else { "you borrowed" })
                                            .size(10.5)
                                            .color(ORANGE_OWE),
                                    );
                                    ui.label(
                                        RichText::new(format_money(
                                            -self_net,
                                            &e.currency_code,
                                            &self.data.currencies,
                                        ))
                                        .strong()
                                        .color(ORANGE_OWE),
                                    );
                                } else {
                                    ui.label(RichText::new("not involved").size(11.0).color(pal.muted));
                                }
                            },
                        );
                    });
                });

                // Expanded details & comments
                if is_selected {
                    ui.separator();
                    ui.label(
                        RichText::new(format!(
                            "Total: {} • Split: {}",
                            format_money(e.cost_cents, &e.currency_code, &self.data.currencies),
                            e.split_type.label()
                        ))
                        .strong(),
                    );
                    if !e.notes.is_empty() {
                        ui.label(RichText::new(format!("Notes: {}", e.notes)).color(pal.muted));
                    }
                    if let Some(rp) = &e.receipt_path {
                        ui.label(RichText::new(format!("Receipt file: {}", rp)).color(pal.muted));
                    }

                    ui.add_space(4.0);
                    for s in &e.splits {
                        ui.label(format!(
                            "  • {} paid {}, owes {}",
                            self.person_name(s.person_id),
                            format_money(s.paid_cents, &e.currency_code, &self.data.currencies),
                            format_money(s.owed_cents, &e.currency_code, &self.data.currencies)
                        ));
                    }

                    if !e.receipt_items.is_empty() {
                        ui.add_space(4.0);
                        ui.label(RichText::new("Itemized Receipt:").strong().size(12.5));
                        for it in &e.receipt_items {
                            let names: Vec<&str> =
                                it.assigned_to.iter().map(|&pid| self.person_name(pid)).collect();
                            ui.label(
                                RichText::new(format!(
                                    "  - {} ({}) -> {}",
                                    it.name,
                                    format_money(it.price_cents, &e.currency_code, &self.data.currencies),
                                    names.join(", ")
                                ))
                                .size(12.0),
                            );
                        }
                        ui.label(
                            RichText::new(format!(
                                "  Tax: {} | Tip: {}",
                                format_money(e.tax_cents, &e.currency_code, &self.data.currencies),
                                format_money(e.tip_cents, &e.currency_code, &self.data.currencies)
                            ))
                            .size(12.0)
                            .color(pal.muted),
                        );
                    }

                    // Comments section
                    ui.add_space(6.0);
                    ui.label(RichText::new(format!("Comments ({})", e.comments.len())).strong().size(12.5));
                    for c in &e.comments {
                        ui.label(
                            RichText::new(format!(
                                "  {} ({}): {}",
                                self.person_name(c.author_id),
                                c.created_at,
                                c.text
                            ))
                            .size(12.0),
                        );
                    }
                    ui.horizontal(|ui| {
                        ui.add(
                            egui::TextEdit::singleline(&mut self.comment_draft)
                                .hint_text("Add a comment...")
                                .desired_width(260.0),
                        );
                        if ui.button("Post").clicked() && !self.comment_draft.trim().is_empty() {
                            let text = self.comment_draft.trim().to_string();
                            self.comment_draft.clear();
                            if let Some(exp_mut) = self.data.expenses.iter_mut().find(|x| x.id == e.id) {
                                exp_mut.comments.push(ExpenseComment {
                                    author_id: SELF_USER_ID,
                                    text,
                                    created_at: Local::now().format("%Y-%m-%d").to_string(),
                                });
                            }
                            self.persist();
                        }
                    });
                }
            });
            ui.add_space(6.0);
        }

        if let Some(did) = delete_id {
            if let Some(pos) = self.data.expenses.iter().position(|e| e.id == did) {
                let removed = self.data.expenses.remove(pos);
                self.data.activity.insert(
                    0,
                    ActivityEntry {
                        timestamp: Local::now().format("%Y-%m-%d").to_string(),
                        summary: format!("Deleted \"{}\"", removed.description),
                        expense_id: None,
                        group_id: removed.group_id,
                    },
                );
                if self.selected_expense_id == Some(did) {
                    self.selected_expense_id = None;
                }
                self.persist();
                self.status_msg = Some("Expense deleted.".into());
            }
        }

        if let Some(cid) = repeat_clone_id {
            if let Some(orig) = self.data.expenses.iter().find(|e| e.id == cid).cloned() {
                let new_id = self.data.next_id;
                self.data.next_id += 1;
                let mut cloned = orig.clone();
                cloned.id = new_id;
                cloned.date = Local::now().format("%Y-%m-%d").to_string();
                cloned.comments.clear();
                self.data.expenses.insert(0, cloned);
                self.data.activity.insert(
                    0,
                    ActivityEntry {
                        timestamp: Local::now().format("%Y-%m-%d").to_string(),
                        summary: format!("Repeated \"{}\"", orig.description),
                        expense_id: Some(new_id),
                        group_id: orig.group_id,
                    },
                );
                self.persist();
                self.status_msg = Some("Created next recurring occurrence.".into());
            }
        }
    }

    fn render_activity_tab(&mut self, ui: &mut egui::Ui, pal: Palette) {
        ui.heading("Recent Activity");
        ui.add_space(8.0);
        let q = self.search_query.trim().to_lowercase();
        let items: Vec<_> = self
            .data
            .activity
            .iter()
            .filter(|a| q.is_empty() || a.summary.to_lowercase().contains(&q))
            .cloned()
            .collect();

        if items.is_empty() {
            card_frame(pal).show(ui, |ui| {
                ui.label(RichText::new("No matching activity.").color(pal.muted));
            });
            return;
        }
        for act in items {
            card_frame(pal).show(ui, |ui| {
                ui.horizontal(|ui| {
                    ui.label(RichText::new(&act.timestamp).size(12.0).color(pal.muted));
                    ui.add_space(8.0);
                    ui.label(&act.summary);
                    if let Some(gid) = act.group_id {
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if ui.small_button("View Group").clicked() {
                                self.selected_group_id = Some(gid);
                                self.selected_expense_id = act.expense_id;
                                self.tab = MainTab::Groups;
                            }
                        });
                    }
                });
            });
            ui.add_space(6.0);
        }
    }

    fn render_account_tab(&mut self, ui: &mut egui::Ui, pal: Palette) {
        ui.heading("Account & Preferences");
        ui.add_space(8.0);

        card_frame(pal).show(ui, |ui| {
            ui.strong("Profile & Currency");
            ui.add_space(6.0);
            ui.horizontal(|ui| {
                ui.label("Your display name:");
                if ui
                    .add(egui::TextEdit::singleline(&mut self.data.self_name).desired_width(180.0))
                    .changed()
                {
                    if let Some(me) = self.data.people.iter_mut().find(|p| p.id == SELF_USER_ID) {
                        me.name = self.data.self_name.clone();
                    }
                    self.persist();
                }
            });
            ui.horizontal(|ui| {
                ui.label("Default currency:");
                egui::ComboBox::from_id_salt("acct_curr")
                    .selected_text(&self.data.default_currency)
                    .show_ui(ui, |ui| {
                        let codes: Vec<(String, String)> = self
                            .data
                            .currencies
                            .iter()
                            .map(|c| (c.code.clone(), format!("{} — {} ({})", c.code, c.name, c.symbol)))
                            .collect();
                        for (code, label) in codes {
                            if ui
                                .selectable_label(self.data.default_currency == code, label)
                                .clicked()
                            {
                                self.data.default_currency = code;
                                self.persist();
                            }
                        }
                    });
            });
            ui.checkbox(&mut self.data.dark_mode, "Dark mode");
        });

        ui.add_space(10.0);

        card_frame(pal).show(ui, |ui| {
            ui.strong("Offline Currency Exchange Rates (Editable Estimates, per 1 USD)");
            ui.label(
                RichText::new("Used when converting foreign-currency expenses to your default currency offline.")
                    .size(12.0)
                    .color(pal.muted),
            );
            ui.add_space(6.0);
            egui::Grid::new("fx_grid").num_columns(3).spacing([14.0, 6.0]).show(ui, |ui| {
                for c in &mut self.data.currencies {
                    ui.label(format!("{} ({})", c.code, c.symbol));
                    ui.label(&c.name);
                    let mut rate = c.per_usd;
                    if ui
                        .add(egui::DragValue::new(&mut rate).speed(0.05).range(0.001..=100000.0))
                        .changed()
                    {
                        c.per_usd = rate;
                    }
                    ui.end_row();
                }
            });
            if ui.button("Save FX Rates").clicked() {
                self.persist();
                self.status_msg = Some("Exchange rates saved.".into());
            }
        });

        ui.add_space(10.0);

        card_frame(pal).show(ui, |ui| {
            ui.strong("Data Export, Import & Storage");
            ui.add_space(6.0);
            ui.horizontal_wrapped(|ui| {
                if ui.button("Export All Expenses (CSV)").clicked() {
                    if let Some(path) = rfd::FileDialog::new()
                        .set_file_name("splitledger_export.csv")
                        .save_file()
                    {
                        let csv = export_csv(&self.data, None);
                        match std::fs::write(&path, csv) {
                            Ok(()) => {
                                self.status_msg = Some(format!("Exported CSV to {}", path.display()))
                            }
                            Err(e) => self.status_msg = Some(format!("Export failed: {}", e)),
                        }
                    }
                }
                if ui.button("Export Backup (JSON)").clicked() {
                    if let Some(path) = rfd::FileDialog::new()
                        .set_file_name("splitledger_backup.json")
                        .save_file()
                    {
                        if let Ok(json) = serde_json::to_string_pretty(&self.data) {
                            let _ = std::fs::write(&path, json);
                            self.status_msg = Some(format!("Exported JSON to {}", path.display()));
                        }
                    }
                }
                if ui.button("Import Backup (JSON)").clicked() {
                    if let Some(path) = rfd::FileDialog::new()
                        .add_filter("JSON", &["json"])
                        .pick_file()
                    {
                        if let Ok(raw) = std::fs::read_to_string(&path) {
                            if let Ok(imported) = serde_json::from_str::<AppData>(&raw) {
                                self.data = imported;
                                self.selected_group_id = self.data.groups.first().map(|g| g.id);
                                self.persist();
                                self.status_msg = Some("Imported backup.".into());
                            } else {
                                self.status_msg = Some("Invalid JSON backup file.".into());
                            }
                        }
                    }
                }
                if ui.button("Reset to Sample Data").clicked() {
                    self.data = sample_data();
                    self.selected_group_id = self.data.groups.first().map(|g| g.id);
                    self.selected_friend_id = self
                        .data
                        .people
                        .iter()
                        .find(|p| p.id != SELF_USER_ID)
                        .map(|p| p.id);
                    self.persist();
                    self.status_msg = Some("Sample data restored.".into());
                }
                let clear_btn =
                    egui::Button::new(RichText::new("Clear All Data").color(Color32::WHITE))
                        .fill(RED_ERROR);
                if ui.add(clear_btn).clicked() {
                    self.data.groups.clear();
                    self.data.expenses.clear();
                    self.data.activity.clear();
                    self.data.people.retain(|p| p.id == SELF_USER_ID);
                    self.selected_group_id = None;
                    self.selected_friend_id = None;
                    self.persist();
                    self.status_msg = Some("All data cleared.".into());
                }
            });
        });

        ui.add_space(10.0);
        card_frame(pal).show(ui, |ui| {
            ui.label(
                RichText::new("All features included free: Unlimited expenses, Charts, Search, Currency Conversion, Itemized Receipts, Default Splits, Placeholder Members — zero ads and zero paywalls.")
                    .color(TEAL_POSITIVE),
            );
        });
    }

    fn matches_search(&self, e: &crate::models::Expense) -> bool {
        let q = self.search_query.trim().to_lowercase();
        if q.is_empty() {
            return true;
        }
        e.description.to_lowercase().contains(&q)
            || e.category.to_lowercase().contains(&q)
            || e.notes.to_lowercase().contains(&q)
            || e.splits
                .iter()
                .any(|s| self.person_name(s.person_id).to_lowercase().contains(&q))
    }

    fn convert_expenses_to_default(&mut self, group_id: Option<u64>, friend_id: Option<u64>) {
        let target = self.data.default_currency.clone();
        let currencies = self.data.currencies.clone();
        let mut count = 0usize;
        for e in &mut self.data.expenses {
            let matches = match (group_id, friend_id) {
                (Some(gid), _) => e.group_id == Some(gid),
                (None, Some(fid)) => {
                    e.group_id.is_none() && e.splits.iter().any(|s| s.person_id == fid)
                }
                (None, None) => true,
            };
            if matches && !e.currency_code.eq_ignore_ascii_case(&target) {
                e.cost_cents = convert_cents(e.cost_cents, &e.currency_code, &target, &currencies);
                e.tax_cents = convert_cents(e.tax_cents, &e.currency_code, &target, &currencies);
                e.tip_cents = convert_cents(e.tip_cents, &e.currency_code, &target, &currencies);
                for s in &mut e.splits {
                    s.paid_cents = convert_cents(s.paid_cents, &e.currency_code, &target, &currencies);
                    s.owed_cents = convert_cents(s.owed_cents, &e.currency_code, &target, &currencies);
                }
                for it in &mut e.receipt_items {
                    it.price_cents =
                        convert_cents(it.price_cents, &e.currency_code, &target, &currencies);
                }
                e.currency_code = target.clone();
                count += 1;
            }
        }
        self.persist();
        self.status_msg = Some(format!("Converted {} expense(s) to {}.", count, target));
    }
}

#[allow(non_snake_case)]
fn TEAL_DARK_OR_LIGHT(pal: &Palette) -> Color32 {
    if pal.dark_mode {
        TEAL_PRIMARY
    } else {
        crate::theme::TEAL_DARK
    }
}

fn draw_splitledger_logo(painter: &egui::Painter, rect: egui::Rect) {
    let center = rect.center();
    let r = rect.width().min(rect.height()) * 0.46;
    painter.circle_filled(center, r, TEAL_PRIMARY);
    // Clean geometric split divider
    painter.line_segment(
        [
            Pos2::new(center.x - r * 0.45, center.y + r * 0.35),
            Pos2::new(center.x + r * 0.45, center.y - r * 0.35),
        ],
        Stroke::new(2.2_f32, Color32::WHITE),
    );
    painter.circle_filled(Pos2::new(center.x - r * 0.28, center.y - r * 0.25), 2.3, Color32::WHITE);
    painter.circle_filled(Pos2::new(center.x + r * 0.28, center.y + r * 0.25), 2.3, Color32::WHITE);
}
