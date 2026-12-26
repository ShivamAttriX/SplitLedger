use crate::math::{
    format_money, parse_money_to_cents, split_by_adjustment, split_by_exact, split_by_percent,
    split_by_shares, split_equally, split_itemized,
};
use crate::models::{
    all_categories, ActivityEntry, AppData, DefaultGroupSplit, Expense, ExpenseSplit, Group,
    GroupType, Person, ReceiptItem, RepeatInterval, SplitType, SELF_USER_ID,
};
use crate::theme::{Palette, RED_ERROR, TEAL_POSITIVE, TEAL_PRIMARY};
use chrono::Local;
use egui::{Color32, RichText};
use std::collections::{BTreeMap, BTreeSet};

#[derive(Debug, Clone)]
pub struct ReceiptItemDraft {
    pub name: String,
    pub price_str: String,
    pub assigned_to: BTreeSet<u64>,
}

#[derive(Debug, Clone)]
pub struct ExpenseDraft {
    pub editing_id: Option<u64>,
    pub description: String,
    pub amount_str: String,
    pub currency_code: String,
    pub date: String,
    pub category: String,
    pub group_id: Option<u64>,
    pub participants: BTreeSet<u64>,
    pub multi_payer: bool,
    pub single_payer_id: u64,
    pub paid_inputs: BTreeMap<u64, String>,
    pub split_type: SplitType,
    pub split_inputs: BTreeMap<u64, String>,
    pub items: Vec<ReceiptItemDraft>,
    pub tax_str: String,
    pub tip_str: String,
    pub repeat_interval: RepeatInterval,
    pub notes: String,
    pub receipt_path: Option<String>,
    pub error: Option<String>,
}

impl ExpenseDraft {
    pub fn new(data: &AppData, preselect_group: Option<u64>, preselect_friend: Option<u64>) -> Self {
        let mut participants = BTreeSet::new();
        participants.insert(SELF_USER_ID);
        let mut split_type = SplitType::Equal;
        let mut split_inputs = BTreeMap::new();

        if let Some(gid) = preselect_group {
            if let Some(g) = data.groups.iter().find(|g| g.id == gid) {
                for &mid in &g.member_ids {
                    participants.insert(mid);
                }
                if let Some(def) = &g.default_split {
                    split_type = def.split_type;
                    for (&pid, &w) in &def.weights {
                        split_inputs.insert(pid, format!("{:.2}", w));
                    }
                }
            }
        } else if let Some(fid) = preselect_friend {
            participants.insert(fid);
        } else if let Some(first_friend) = data.people.iter().find(|p| p.id != SELF_USER_ID) {
            participants.insert(first_friend.id);
        }

        let mut paid_inputs = BTreeMap::new();
        for &pid in &participants {
            paid_inputs.insert(pid, if pid == SELF_USER_ID { "0.00".into() } else { "0.00".into() });
            split_inputs.entry(pid).or_insert_with(|| match split_type {
                SplitType::Shares => "1".into(),
                _ => "0".into(),
            });
        }

        Self {
            editing_id: None,
            description: String::new(),
            amount_str: String::new(),
            currency_code: data.default_currency.clone(),
            date: Local::now().format("%Y-%m-%d").to_string(),
            category: "General".into(),
            group_id: preselect_group,
            participants,
            multi_payer: false,
            single_payer_id: SELF_USER_ID,
            paid_inputs,
            split_type,
            split_inputs,
            items: vec![ReceiptItemDraft {
                name: "Item 1".into(),
                price_str: "0.00".into(),
                assigned_to: BTreeSet::from([SELF_USER_ID]),
            }],
            tax_str: "0.00".into(),
            tip_str: "0.00".into(),
            repeat_interval: RepeatInterval::Never,
            notes: String::new(),
            receipt_path: None,
            error: None,
        }
    }

    pub fn from_expense(e: &Expense) -> Self {
        let mut participants = BTreeSet::new();
        let mut paid_inputs = BTreeMap::new();
        let mut split_inputs = BTreeMap::new();
        let mut payers = Vec::new();

        for s in &e.splits {
            participants.insert(s.person_id);
            paid_inputs.insert(s.person_id, format!("{:.2}", s.paid_cents as f64 / 100.0));
            if s.paid_cents > 0 {
                payers.push(s.person_id);
            }
            let val_str = match e.split_type {
                SplitType::Unequal => format!("{:.2}", s.owed_cents as f64 / 100.0),
                SplitType::Percent | SplitType::Shares => format!("{}", s.input_value),
                SplitType::Adjustment => format!("{:.2}", s.input_value / 100.0),
                SplitType::Equal | SplitType::Itemized => "0".into(),
            };
            split_inputs.insert(s.person_id, val_str);
        }

        let items = if e.receipt_items.is_empty() {
            vec![ReceiptItemDraft {
                name: "Item 1".into(),
                price_str: "0.00".into(),
                assigned_to: participants.clone(),
            }]
        } else {
            e.receipt_items
                .iter()
                .map(|it| ReceiptItemDraft {
                    name: it.name.clone(),
                    price_str: format!("{:.2}", it.price_cents as f64 / 100.0),
                    assigned_to: it.assigned_to.iter().copied().collect(),
                })
                .collect()
        };

        Self {
            editing_id: Some(e.id),
            description: e.description.clone(),
            amount_str: format!("{:.2}", e.cost_cents as f64 / 100.0),
            currency_code: e.currency_code.clone(),
            date: e.date.clone(),
            category: e.category.clone(),
            group_id: e.group_id,
            participants,
            multi_payer: payers.len() > 1,
            single_payer_id: payers.first().copied().unwrap_or(SELF_USER_ID),
            paid_inputs,
            split_type: e.split_type,
            split_inputs,
            items,
            tax_str: format!("{:.2}", e.tax_cents as f64 / 100.0),
            tip_str: format!("{:.2}", e.tip_cents as f64 / 100.0),
            repeat_interval: e.repeat_interval,
            notes: e.notes.clone(),
            receipt_path: e.receipt_path.clone(),
            error: None,
        }
    }

    fn apply_group_change(&mut self, data: &AppData, new_gid: Option<u64>) {
        self.group_id = new_gid;
        if let Some(gid) = new_gid {
            if let Some(g) = data.groups.iter().find(|g| g.id == gid) {
                self.participants.clear();
                for &mid in &g.member_ids {
                    self.participants.insert(mid);
                    self.paid_inputs.entry(mid).or_insert_with(|| "0.00".into());
                    self.split_inputs.entry(mid).or_insert_with(|| "1".into());
                }
                if self.editing_id.is_none() {
                    if let Some(def) = &g.default_split {
                        self.split_type = def.split_type;
                        for (&pid, &w) in &def.weights {
                            self.split_inputs.insert(pid, format!("{:.2}", w));
                        }
                    }
                }
            }
        }
    }
}

#[derive(Debug, Clone)]
pub struct SettleDraft {
    pub from_id: u64,
    pub to_id: u64,
    pub amount_str: String,
    pub currency_code: String,
    pub group_id: Option<u64>,
    pub date: String,
    pub notes: String,
    pub error: Option<String>,
}

impl SettleDraft {
    pub fn new(
        data: &AppData,
        from_id: u64,
        to_id: u64,
        amount_cents: i64,
        group_id: Option<u64>,
    ) -> Self {
        Self {
            from_id,
            to_id,
            amount_str: format!("{:.2}", amount_cents.max(0) as f64 / 100.0),
            currency_code: data.default_currency.clone(),
            group_id,
            date: Local::now().format("%Y-%m-%d").to_string(),
            notes: "Settled up".into(),
            error: None,
        }
    }
}

#[derive(Debug, Clone)]
pub struct GroupDraft {
    pub editing_id: Option<u64>,
    pub name: String,
    pub group_type: GroupType,
    pub member_ids: BTreeSet<u64>,
    pub simplify_debts: bool,
    pub use_default_split: bool,
    pub default_split_type: SplitType,
    pub default_weights: BTreeMap<u64, String>,
    pub new_placeholder_name: String,
    pub error: Option<String>,
}

impl GroupDraft {
    pub fn new() -> Self {
        Self {
            editing_id: None,
            name: String::new(),
            group_type: GroupType::Home,
            member_ids: BTreeSet::from([SELF_USER_ID]),
            simplify_debts: true,
            use_default_split: false,
            default_split_type: SplitType::Equal,
            default_weights: BTreeMap::new(),
            new_placeholder_name: String::new(),
            error: None,
        }
    }

    pub fn from_group(g: &Group) -> Self {
        let mut weights = BTreeMap::new();
        let (use_def, st) = if let Some(d) = &g.default_split {
            for (&pid, &w) in &d.weights {
                weights.insert(pid, format!("{}", w));
            }
            (true, d.split_type)
        } else {
            (false, SplitType::Equal)
        };
        Self {
            editing_id: Some(g.id),
            name: g.name.clone(),
            group_type: g.group_type,
            member_ids: g.member_ids.iter().copied().collect(),
            simplify_debts: g.simplify_debts,
            use_default_split: use_def,
            default_split_type: st,
            default_weights: weights,
            new_placeholder_name: String::new(),
            error: None,
        }
    }
}

#[derive(Debug, Clone)]
pub struct FriendDraft {
    pub name: String,
    pub email: String,
    pub is_placeholder: bool,
    pub error: Option<String>,
}

impl FriendDraft {
    pub fn new() -> Self {
        Self {
            name: String::new(),
            email: String::new(),
            is_placeholder: false,
            error: None,
        }
    }
}

pub enum ModalAction {
    None,
    Close,
    Changed,
}

pub fn render_expense_modal(
    ctx: &egui::Context,
    data: &mut AppData,
    pal: Palette,
    draft: &mut ExpenseDraft,
) -> ModalAction {
    let mut action = ModalAction::None;
    let title = if draft.editing_id.is_some() {
        "Edit Expense"
    } else {
        "Add an Expense"
    };

    egui::Window::new(title)
        .collapsible(false)
        .resizable(true)
        .default_width(620.0)
        .anchor(egui::Align2::CENTER_CENTER, [0.0, 0.0])
        .show(ctx, |ui| {
            egui::ScrollArea::vertical().max_height(560.0).show(ui, |ui| {
                // Group selector
                ui.horizontal(|ui| {
                    ui.label("With group:");
                    let current_gname = draft
                        .group_id
                        .and_then(|gid| data.groups.iter().find(|g| g.id == gid))
                        .map(|g| g.name.clone())
                        .unwrap_or_else(|| "Non-group (Friends)".into());
                    egui::ComboBox::from_id_salt("exp_group_combo")
                        .selected_text(current_gname)
                        .show_ui(ui, |ui| {
                            if ui
                                .selectable_label(draft.group_id.is_none(), "Non-group (Friends)")
                                .clicked()
                            {
                                draft.apply_group_change(data, None);
                            }
                            let groups_snap: Vec<(u64, String)> =
                                data.groups.iter().map(|g| (g.id, g.name.clone())).collect();
                            for (gid, gname) in groups_snap {
                                if ui
                                    .selectable_label(draft.group_id == Some(gid), gname)
                                    .clicked()
                                {
                                    draft.apply_group_change(data, Some(gid));
                                }
                            }
                        });

                    ui.add_space(12.0);
                    ui.label("Date:");
                    ui.add(egui::TextEdit::singleline(&mut draft.date).desired_width(95.0));
                });

                ui.add_space(6.0);

                // Description, Amount, Currency, Category
                ui.horizontal(|ui| {
                    ui.label("Description:");
                    ui.add(
                        egui::TextEdit::singleline(&mut draft.description)
                            .hint_text("e.g., Dinner, Groceries, Rent")
                            .desired_width(210.0),
                    );

                    ui.label("Currency:");
                    egui::ComboBox::from_id_salt("exp_curr_combo")
                        .selected_text(&draft.currency_code)
                        .width(75.0)
                        .show_ui(ui, |ui| {
                            for c in &data.currencies {
                                if ui
                                    .selectable_label(draft.currency_code == c.code, format!("{} ({})", c.code, c.symbol))
                                    .clicked()
                                {
                                    draft.currency_code = c.code.clone();
                                }
                            }
                        });

                    if draft.split_type != SplitType::Itemized {
                        ui.label("Amount:");
                        ui.add(
                            egui::TextEdit::singleline(&mut draft.amount_str)
                                .hint_text("0.00")
                                .desired_width(90.0),
                        );
                    }
                });

                ui.horizontal(|ui| {
                    ui.label("Category:");
                    egui::ComboBox::from_id_salt("exp_cat_combo")
                        .selected_text(&draft.category)
                        .show_ui(ui, |ui| {
                            for cat in all_categories() {
                                if ui.selectable_label(draft.category == cat, &cat).clicked() {
                                    draft.category = cat;
                                }
                            }
                        });

                    ui.add_space(12.0);
                    ui.label("Repeat:");
                    egui::ComboBox::from_id_salt("exp_repeat_combo")
                        .selected_text(draft.repeat_interval.label())
                        .show_ui(ui, |ui| {
                            for ri in RepeatInterval::ALL {
                                if ui
                                    .selectable_label(draft.repeat_interval == ri, ri.label())
                                    .clicked()
                                {
                                    draft.repeat_interval = ri;
                                }
                            }
                        });
                });

                ui.separator();

                // Participants selection
                ui.label(RichText::new("Participants").strong());
                let candidate_ids: Vec<u64> = if let Some(gid) = draft.group_id {
                    data.groups
                        .iter()
                        .find(|g| g.id == gid)
                        .map(|g| g.member_ids.clone())
                        .unwrap_or_else(|| data.people.iter().map(|p| p.id).collect())
                } else {
                    data.people.iter().map(|p| p.id).collect()
                };

                ui.horizontal_wrapped(|ui| {
                    for pid in &candidate_ids {
                        let name = data
                            .people
                            .iter()
                            .find(|p| p.id == *pid)
                            .map(|p| p.name.as_str())
                            .unwrap_or("?");
                        let mut checked = draft.participants.contains(pid);
                        if ui.checkbox(&mut checked, name).changed() {
                            if checked {
                                draft.participants.insert(*pid);
                                draft.paid_inputs.entry(*pid).or_insert_with(|| "0.00".into());
                                draft.split_inputs.entry(*pid).or_insert_with(|| match draft.split_type {
                                    SplitType::Shares => "1".into(),
                                    _ => "0".into(),
                                });
                            } else {
                                draft.participants.remove(pid);
                            }
                        }
                    }
                });

                ui.add_space(4.0);

                // Paid by
                ui.horizontal(|ui| {
                    ui.label(RichText::new("Paid by:").strong());
                    if !draft.multi_payer {
                        let payer_name = data
                            .people
                            .iter()
                            .find(|p| p.id == draft.single_payer_id)
                            .map(|p| p.name.as_str())
                            .unwrap_or("You");
                        egui::ComboBox::from_id_salt("exp_payer_combo")
                            .selected_text(payer_name)
                            .show_ui(ui, |ui| {
                                for &pid in &draft.participants {
                                    let pname = data
                                        .people
                                        .iter()
                                        .find(|p| p.id == pid)
                                        .map(|p| p.name.as_str())
                                        .unwrap_or("?");
                                    if ui.selectable_label(draft.single_payer_id == pid, pname).clicked() {
                                        draft.single_payer_id = pid;
                                    }
                                }
                            });
                    }
                    ui.checkbox(&mut draft.multi_payer, "Multiple people paid");
                });

                if draft.multi_payer {
                    ui.indent("multi_payer_box", |ui| {
                        let p_list: Vec<u64> = draft.participants.iter().copied().collect();
                        if ui.small_button("Each person paid for themselves").clicked() {
                            if let Ok((_, owed_vec)) = compute_draft_splits(draft, &p_list) {
                                for (&pid, &owed_c) in p_list.iter().zip(owed_vec.iter()) {
                                    draft
                                        .paid_inputs
                                        .insert(pid, format!("{:.2}", owed_c as f64 / 100.0));
                                }
                            }
                        }
                        for pid in p_list {
                            let pname = data
                                .people
                                .iter()
                                .find(|p| p.id == pid)
                                .map(|p| p.name.as_str())
                                .unwrap_or("?");
                            ui.horizontal(|ui| {
                                ui.label(format!("{}:", pname));
                                let entry = draft.paid_inputs.entry(pid).or_insert_with(|| "0.00".into());
                                ui.add(egui::TextEdit::singleline(entry).desired_width(80.0));
                            });
                        }
                    });
                }

                ui.separator();

                // Split Mode Tabs
                ui.label(RichText::new("Split Method").strong());
                ui.horizontal_wrapped(|ui| {
                    for st in SplitType::ALL {
                        let sel = draft.split_type == st;
                        if ui.selectable_label(sel, st.label()).clicked() {
                            draft.split_type = st;
                            for &pid in &draft.participants {
                                let v = draft.split_inputs.entry(pid).or_default();
                                if v.is_empty() || v == "0" || v == "0.00" {
                                    if st == SplitType::Shares {
                                        *v = "1".into();
                                    } else if st == SplitType::Percent && !draft.participants.is_empty() {
                                        *v = format!("{:.2}", 100.0 / draft.participants.len() as f64);
                                    }
                                }
                            }
                        }
                    }
                });

                ui.add_space(6.0);

                // Split Details & Live Preview
                let p_ids: Vec<u64> = draft.participants.iter().copied().collect();
                let preview = compute_draft_splits(draft, &p_ids);

                if draft.split_type == SplitType::Itemized {
                    ui.label(
                        RichText::new("Assign items to people. Tax & tip split proportionally to each person's subtotal.")
                            .size(12.0)
                            .color(pal.muted),
                    );
                    let mut remove_idx = None;
                    for (idx, item) in draft.items.iter_mut().enumerate() {
                        ui.group(|ui| {
                            ui.horizontal(|ui| {
                                ui.add(
                                    egui::TextEdit::singleline(&mut item.name)
                                        .hint_text("Item name")
                                        .desired_width(170.0),
                                );
                                ui.label("Price:");
                                ui.add(
                                    egui::TextEdit::singleline(&mut item.price_str)
                                        .desired_width(70.0),
                                );
                                if ui.small_button("Remove").clicked() {
                                    remove_idx = Some(idx);
                                }
                            });
                            ui.horizontal_wrapped(|ui| {
                                for &pid in &p_ids {
                                    let pname = data
                                        .people
                                        .iter()
                                        .find(|p| p.id == pid)
                                        .map(|p| p.name.as_str())
                                        .unwrap_or("?");
                                    let mut inc = item.assigned_to.contains(&pid);
                                    if ui.checkbox(&mut inc, pname).changed() {
                                        if inc {
                                            item.assigned_to.insert(pid);
                                        } else {
                                            item.assigned_to.remove(&pid);
                                        }
                                    }
                                }
                            });
                        });
                    }
                    if let Some(idx) = remove_idx {
                        if draft.items.len() > 1 {
                            draft.items.remove(idx);
                        }
                    }
                    ui.horizontal(|ui| {
                        if ui.button("+ Add Item").clicked() {
                            draft.items.push(ReceiptItemDraft {
                                name: format!("Item {}", draft.items.len() + 1),
                                price_str: "0.00".into(),
                                assigned_to: draft.participants.clone(),
                            });
                        }
                        ui.add_space(12.0);
                        ui.label("Tax:");
                        ui.add(egui::TextEdit::singleline(&mut draft.tax_str).desired_width(65.0));
                        ui.label("Tip:");
                        ui.add(egui::TextEdit::singleline(&mut draft.tip_str).desired_width(65.0));
                    });
                } else if draft.split_type != SplitType::Equal {
                    for &pid in &p_ids {
                        let pname = data
                            .people
                            .iter()
                            .find(|p| p.id == pid)
                            .map(|p| p.name.as_str())
                            .unwrap_or("?");
                        ui.horizontal(|ui| {
                            ui.allocate_ui_with_layout(
                                egui::vec2(120.0, 22.0),
                                egui::Layout::left_to_right(egui::Align::Center),
                                |ui| {
                                    ui.label(pname);
                                },
                            );
                            let val = draft.split_inputs.entry(pid).or_insert_with(|| "0".into());
                            ui.add(egui::TextEdit::singleline(val).desired_width(80.0));
                            let unit = match draft.split_type {
                                SplitType::Unequal => &draft.currency_code,
                                SplitType::Percent => "%",
                                SplitType::Shares => "shares",
                                SplitType::Adjustment => "+ adj",
                                _ => "",
                            };
                            ui.label(unit);
                        });
                    }
                }

                // Live summary of calculated shares
                match &preview {
                    Ok((total_c, owed_vec)) => {
                        ui.add_space(4.0);
                        ui.horizontal_wrapped(|ui| {
                            ui.label(
                                RichText::new(format!(
                                    "Total {} — Shares:",
                                    format_money(*total_c, &draft.currency_code, &data.currencies)
                                ))
                                .color(TEAL_POSITIVE)
                                .size(12.0),
                            );
                            for (&pid, &owed_c) in p_ids.iter().zip(owed_vec.iter()) {
                                let pname = data
                                    .people
                                    .iter()
                                    .find(|p| p.id == pid)
                                    .map(|p| p.name.as_str())
                                    .unwrap_or("?");
                                ui.label(
                                    RichText::new(format!(
                                        "{}: {}",
                                        pname,
                                        format_money(owed_c, &draft.currency_code, &data.currencies)
                                    ))
                                    .size(12.0),
                                );
                            }
                        });
                    }
                    Err(msg) => {
                        ui.label(RichText::new(msg).color(RED_ERROR).size(12.0));
                    }
                }

                ui.separator();

                // Notes & Receipt attachment (unlocked Pro feature)
                ui.horizontal(|ui| {
                    ui.label("Notes:");
                    ui.add(
                        egui::TextEdit::singleline(&mut draft.notes)
                            .hint_text("Optional note")
                            .desired_width(280.0),
                    );
                    if ui.button("Attach Receipt").clicked() {
                        if let Some(path) = rfd::FileDialog::new()
                            .add_filter("Images / PDF", &["png", "jpg", "jpeg", "pdf"])
                            .pick_file()
                        {
                            draft.receipt_path = Some(path.display().to_string());
                        }
                    }
                });
                if let Some(rpath) = draft.receipt_path.clone() {
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(format!("Receipt: {}", rpath)).size(11.5).color(pal.muted));
                        if ui.small_button("Clear").clicked() {
                            draft.receipt_path = None;
                        }
                    });
                }

                if let Some(err) = &draft.error {
                    ui.add_space(4.0);
                    ui.label(RichText::new(err).color(RED_ERROR));
                }

                ui.add_space(10.0);
                ui.horizontal(|ui| {
                    if ui.button("Cancel").clicked() {
                        action = ModalAction::Close;
                    }
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        let save_btn = egui::Button::new(
                            RichText::new("Save Expense").color(Color32::WHITE).strong(),
                        )
                        .fill(TEAL_PRIMARY);
                        if ui.add(save_btn).clicked() {
                            match save_expense_from_draft(data, draft, &p_ids) {
                                Ok(()) => action = ModalAction::Changed,
                                Err(e) => draft.error = Some(e),
                            }
                        }
                    });
                });
            });
        });
    action
}

fn compute_draft_splits(draft: &ExpenseDraft, p_ids: &[u64]) -> Result<(i64, Vec<i64>), String> {
    if draft.split_type == SplitType::Itemized {
        let mut items = Vec::new();
        for it in &draft.items {
            let price_cents = parse_money_to_cents(&it.price_str)?;
            items.push(ReceiptItem {
                name: it.name.clone(),
                price_cents,
                assigned_to: it.assigned_to.iter().copied().collect(),
            });
        }
        let tax = parse_money_to_cents(&draft.tax_str)?;
        let tip = parse_money_to_cents(&draft.tip_str)?;
        return split_itemized(p_ids, &items, tax, tip);
    }

    let total_cents = parse_money_to_cents(&draft.amount_str)?;
    if total_cents <= 0 {
        return Err("Enter an expense amount greater than 0.".into());
    }

    let owed = match draft.split_type {
        SplitType::Equal => split_equally(total_cents, p_ids.len())?,
        SplitType::Unequal => {
            let mut vals = Vec::with_capacity(p_ids.len());
            for &pid in p_ids {
                let s = draft.split_inputs.get(&pid).map(String::as_str).unwrap_or("0");
                vals.push(parse_money_to_cents(s)?);
            }
            split_by_exact(total_cents, &vals)?
        }
        SplitType::Percent => {
            let mut vals = Vec::with_capacity(p_ids.len());
            for &pid in p_ids {
                let s = draft.split_inputs.get(&pid).map(String::as_str).unwrap_or("0");
                let v: f64 = s.trim().parse().map_err(|_| "Invalid percentage value".to_string())?;
                vals.push(v);
            }
            split_by_percent(total_cents, &vals)?
        }
        SplitType::Shares => {
            let mut vals = Vec::with_capacity(p_ids.len());
            for &pid in p_ids {
                let s = draft.split_inputs.get(&pid).map(String::as_str).unwrap_or("0");
                let v: f64 = s.trim().parse().map_err(|_| "Invalid share value".to_string())?;
                vals.push(v);
            }
            split_by_shares(total_cents, &vals)?
        }
        SplitType::Adjustment => {
            let mut vals = Vec::with_capacity(p_ids.len());
            for &pid in p_ids {
                let s = draft.split_inputs.get(&pid).map(String::as_str).unwrap_or("0");
                vals.push(parse_money_to_cents(s)?);
            }
            split_by_adjustment(total_cents, &vals)?
        }
        SplitType::Itemized => unreachable!(),
    };
    Ok((total_cents, owed))
}

fn save_expense_from_draft(
    data: &mut AppData,
    draft: &ExpenseDraft,
    p_ids: &[u64],
) -> Result<(), String> {
    let desc = draft.description.trim();
    if desc.is_empty() {
        return Err("Please enter a description.".into());
    }
    let (total_cents, owed_vec) = compute_draft_splits(draft, p_ids)?;

    let mut paid_map: BTreeMap<u64, i64> = BTreeMap::new();
    if draft.multi_payer {
        let mut paid_sum = 0i64;
        for &pid in p_ids {
            let s = draft.paid_inputs.get(&pid).map(String::as_str).unwrap_or("0");
            let c = parse_money_to_cents(s)?;
            paid_map.insert(pid, c);
            paid_sum += c;
        }
        if paid_sum != total_cents {
            return Err(format!(
                "Paid amounts ({:.2}) must equal total ({:.2}).",
                paid_sum as f64 / 100.0,
                total_cents as f64 / 100.0
            ));
        }
    } else {
        if !p_ids.contains(&draft.single_payer_id) {
            return Err("Selected payer must be a participant.".into());
        }
        paid_map.insert(draft.single_payer_id, total_cents);
    }

    let mut splits = Vec::with_capacity(p_ids.len());
    for (&pid, &owed_c) in p_ids.iter().zip(owed_vec.iter()) {
        let input_value = match draft.split_type {
            SplitType::Percent | SplitType::Shares => draft
                .split_inputs
                .get(&pid)
                .and_then(|s| s.trim().parse::<f64>().ok())
                .unwrap_or(0.0),
            SplitType::Adjustment => draft
                .split_inputs
                .get(&pid)
                .and_then(|s| parse_money_to_cents(s).ok())
                .unwrap_or(0) as f64,
            _ => 0.0,
        };
        splits.push(ExpenseSplit {
            person_id: pid,
            paid_cents: *paid_map.get(&pid).unwrap_or(&0),
            owed_cents: owed_c,
            input_value,
        });
    }

    let (receipt_items, tax_cents, tip_cents) = if draft.split_type == SplitType::Itemized {
        let mut items = Vec::new();
        for it in &draft.items {
            items.push(ReceiptItem {
                name: it.name.clone(),
                price_cents: parse_money_to_cents(&it.price_str)?,
                assigned_to: it.assigned_to.iter().copied().collect(),
            });
        }
        (
            items,
            parse_money_to_cents(&draft.tax_str)?,
            parse_money_to_cents(&draft.tip_str)?,
        )
    } else {
        (Vec::new(), 0, 0)
    };

    if let Some(eid) = draft.editing_id {
        if let Some(existing) = data.expenses.iter_mut().find(|e| e.id == eid) {
            existing.description = desc.to_string();
            existing.cost_cents = total_cents;
            existing.currency_code = draft.currency_code.clone();
            existing.date = draft.date.clone();
            existing.category = draft.category.clone();
            existing.group_id = draft.group_id;
            existing.split_type = draft.split_type;
            existing.splits = splits;
            existing.receipt_items = receipt_items;
            existing.tax_cents = tax_cents;
            existing.tip_cents = tip_cents;
            existing.repeat_interval = draft.repeat_interval;
            existing.notes = draft.notes.clone();
            existing.receipt_path = draft.receipt_path.clone();
        }
        data.activity.insert(
            0,
            ActivityEntry {
                timestamp: draft.date.clone(),
                summary: format!(
                    "Updated \"{}\" ({})",
                    desc,
                    format_money(total_cents, &draft.currency_code, &data.currencies)
                ),
                expense_id: Some(eid),
                group_id: draft.group_id,
            },
        );
    } else {
        let new_id = data.next_id;
        data.next_id += 1;
        data.expenses.insert(
            0,
            Expense {
                id: new_id,
                description: desc.to_string(),
                cost_cents: total_cents,
                currency_code: draft.currency_code.clone(),
                date: draft.date.clone(),
                category: draft.category.clone(),
                group_id: draft.group_id,
                split_type: draft.split_type,
                splits,
                receipt_items,
                tax_cents,
                tip_cents,
                is_payment: false,
                repeat_interval: draft.repeat_interval,
                notes: draft.notes.clone(),
                receipt_path: draft.receipt_path.clone(),
                comments: Vec::new(),
            },
        );
        data.activity.insert(
            0,
            ActivityEntry {
                timestamp: draft.date.clone(),
                summary: format!(
                    "Added \"{}\" ({})",
                    desc,
                    format_money(total_cents, &draft.currency_code, &data.currencies)
                ),
                expense_id: Some(new_id),
                group_id: draft.group_id,
            },
        );
    }
    Ok(())
}

pub fn render_settle_modal(
    ctx: &egui::Context,
    data: &mut AppData,
    draft: &mut SettleDraft,
) -> ModalAction {
    let mut action = ModalAction::None;
    egui::Window::new("Settle Up")
        .collapsible(false)
        .resizable(false)
        .default_width(400.0)
        .anchor(egui::Align2::CENTER_CENTER, [0.0, 0.0])
        .show(ctx, |ui| {
            ui.horizontal(|ui| {
                ui.label("Payer:");
                let from_name = data
                    .people
                    .iter()
                    .find(|p| p.id == draft.from_id)
                    .map(|p| p.name.as_str())
                    .unwrap_or("?");
                egui::ComboBox::from_id_salt("settle_from")
                    .selected_text(from_name)
                    .show_ui(ui, |ui| {
                        for p in &data.people {
                            if ui.selectable_label(draft.from_id == p.id, &p.name).clicked() {
                                draft.from_id = p.id;
                            }
                        }
                    });
                ui.label("-> Paid to:");
                let to_name = data
                    .people
                    .iter()
                    .find(|p| p.id == draft.to_id)
                    .map(|p| p.name.as_str())
                    .unwrap_or("?");
                egui::ComboBox::from_id_salt("settle_to")
                    .selected_text(to_name)
                    .show_ui(ui, |ui| {
                        for p in &data.people {
                            if ui.selectable_label(draft.to_id == p.id, &p.name).clicked() {
                                draft.to_id = p.id;
                            }
                        }
                    });
            });

            ui.horizontal(|ui| {
                ui.label("Amount:");
                ui.add(egui::TextEdit::singleline(&mut draft.amount_str).desired_width(100.0));
                egui::ComboBox::from_id_salt("settle_curr")
                    .selected_text(&draft.currency_code)
                    .width(70.0)
                    .show_ui(ui, |ui| {
                        for c in &data.currencies {
                            if ui.selectable_label(draft.currency_code == c.code, &c.code).clicked() {
                                draft.currency_code = c.code.clone();
                            }
                        }
                    });
            });

            ui.horizontal(|ui| {
                ui.label("Group:");
                let gname = draft
                    .group_id
                    .and_then(|gid| data.groups.iter().find(|g| g.id == gid))
                    .map(|g| g.name.as_str())
                    .unwrap_or("Non-group");
                egui::ComboBox::from_id_salt("settle_group")
                    .selected_text(gname)
                    .show_ui(ui, |ui| {
                        if ui.selectable_label(draft.group_id.is_none(), "Non-group").clicked() {
                            draft.group_id = None;
                        }
                        for g in &data.groups {
                            if ui.selectable_label(draft.group_id == Some(g.id), &g.name).clicked() {
                                draft.group_id = Some(g.id);
                            }
                        }
                    });
                ui.label("Date:");
                ui.add(egui::TextEdit::singleline(&mut draft.date).desired_width(90.0));
            });

            ui.horizontal(|ui| {
                ui.label("Note:");
                ui.add(egui::TextEdit::singleline(&mut draft.notes).desired_width(240.0));
            });

            if let Some(err) = &draft.error {
                ui.label(RichText::new(err).color(RED_ERROR));
            }

            ui.add_space(8.0);
            ui.horizontal(|ui| {
                if ui.button("Cancel").clicked() {
                    action = ModalAction::Close;
                }
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let btn = egui::Button::new(
                        RichText::new("Record Payment").color(Color32::WHITE).strong(),
                    )
                    .fill(TEAL_PRIMARY);
                    if ui.add(btn).clicked() {
                        if draft.from_id == draft.to_id {
                            draft.error = Some("Payer and recipient must be different.".into());
                        } else {
                            match parse_money_to_cents(&draft.amount_str) {
                                Ok(cents) if cents > 0 => {
                                    let eid = data.next_id;
                                    data.next_id += 1;
                                    let from_name = data
                                        .people
                                        .iter()
                                        .find(|p| p.id == draft.from_id)
                                        .map(|p| p.name.clone())
                                        .unwrap_or_default();
                                    let to_name = data
                                        .people
                                        .iter()
                                        .find(|p| p.id == draft.to_id)
                                        .map(|p| p.name.clone())
                                        .unwrap_or_default();
                                    let desc = format!("{} paid {}", from_name, to_name);
                                    data.expenses.insert(
                                        0,
                                        Expense {
                                            id: eid,
                                            description: desc.clone(),
                                            cost_cents: cents,
                                            currency_code: draft.currency_code.clone(),
                                            date: draft.date.clone(),
                                            category: "General".into(),
                                            group_id: draft.group_id,
                                            split_type: SplitType::Equal,
                                            splits: vec![
                                                ExpenseSplit {
                                                    person_id: draft.from_id,
                                                    paid_cents: cents,
                                                    owed_cents: 0,
                                                    input_value: 0.0,
                                                },
                                                ExpenseSplit {
                                                    person_id: draft.to_id,
                                                    paid_cents: 0,
                                                    owed_cents: cents,
                                                    input_value: 0.0,
                                                },
                                            ],
                                            receipt_items: Vec::new(),
                                            tax_cents: 0,
                                            tip_cents: 0,
                                            is_payment: true,
                                            repeat_interval: RepeatInterval::Never,
                                            notes: draft.notes.clone(),
                                            receipt_path: None,
                                            comments: Vec::new(),
                                        },
                                    );
                                    data.activity.insert(
                                        0,
                                        ActivityEntry {
                                            timestamp: draft.date.clone(),
                                            summary: format!(
                                                "{} ({})",
                                                desc,
                                                format_money(cents, &draft.currency_code, &data.currencies)
                                            ),
                                            expense_id: Some(eid),
                                            group_id: draft.group_id,
                                        },
                                    );
                                    action = ModalAction::Changed;
                                }
                                Ok(_) => draft.error = Some("Amount must be greater than 0.".into()),
                                Err(e) => draft.error = Some(e),
                            }
                        }
                    }
                });
            });
        });
    action
}

pub fn render_group_modal(
    ctx: &egui::Context,
    data: &mut AppData,
    draft: &mut GroupDraft,
) -> ModalAction {
    let mut action = ModalAction::None;
    let title = if draft.editing_id.is_some() {
        "Group Settings"
    } else {
        "Create Group"
    };

    egui::Window::new(title)
        .collapsible(false)
        .resizable(false)
        .default_width(450.0)
        .anchor(egui::Align2::CENTER_CENTER, [0.0, 0.0])
        .show(ctx, |ui| {
            ui.horizontal(|ui| {
                ui.label("Group name:");
                ui.add(
                    egui::TextEdit::singleline(&mut draft.name)
                        .hint_text("e.g., Tokyo Trip")
                        .desired_width(240.0),
                );
            });

            ui.horizontal(|ui| {
                ui.label("Type:");
                for gt in GroupType::ALL {
                    if ui
                        .selectable_label(draft.group_type == gt, gt.label())
                        .clicked()
                    {
                        draft.group_type = gt;
                    }
                }
            });

            ui.checkbox(&mut draft.simplify_debts, "Simplify group debts");

            ui.separator();
            ui.label(RichText::new("Group Members").strong());
            ui.horizontal_wrapped(|ui| {
                for p in &data.people {
                    let mut inc = draft.member_ids.contains(&p.id);
                    let label = if p.is_placeholder {
                        format!("{} (Guest)", p.name)
                    } else {
                        p.name.clone()
                    };
                    if ui.checkbox(&mut inc, label).changed() {
                        if inc {
                            draft.member_ids.insert(p.id);
                        } else if p.id != SELF_USER_ID {
                            draft.member_ids.remove(&p.id);
                        }
                    }
                }
            });

            // Quick placeholder member creation (unlocked Pro feature)
            ui.horizontal(|ui| {
                ui.add(
                    egui::TextEdit::singleline(&mut draft.new_placeholder_name)
                        .hint_text("Add placeholder member...")
                        .desired_width(180.0),
                );
                if ui.button("+ Add Placeholder").clicked() {
                    let nm = draft.new_placeholder_name.trim();
                    if !nm.is_empty() {
                        let pid = data.next_id;
                        data.next_id += 1;
                        data.people.push(Person {
                            id: pid,
                            name: nm.to_string(),
                            email: String::new(),
                            is_placeholder: true,
                        });
                        draft.member_ids.insert(pid);
                        draft.new_placeholder_name.clear();
                    }
                }
            });

            ui.separator();
            ui.checkbox(
                &mut draft.use_default_split,
                "Save custom default split for this group (Pro unlocked)",
            );
            if draft.use_default_split {
                ui.horizontal(|ui| {
                    for st in [SplitType::Equal, SplitType::Percent, SplitType::Shares] {
                        if ui
                            .selectable_label(draft.default_split_type == st, st.label())
                            .clicked()
                        {
                            draft.default_split_type = st;
                        }
                    }
                });
                if draft.default_split_type != SplitType::Equal {
                    let mids: Vec<u64> = draft.member_ids.iter().copied().collect();
                    for mid in mids {
                        let mname = data
                            .people
                            .iter()
                            .find(|p| p.id == mid)
                            .map(|p| p.name.as_str())
                            .unwrap_or("?");
                        ui.horizontal(|ui| {
                            ui.label(format!("{}:", mname));
                            let w = draft
                                .default_weights
                                .entry(mid)
                                .or_insert_with(|| "1".into());
                            ui.add(egui::TextEdit::singleline(w).desired_width(60.0));
                        });
                    }
                }
            }

            if let Some(err) = &draft.error {
                ui.label(RichText::new(err).color(RED_ERROR));
            }

            ui.add_space(8.0);
            ui.horizontal(|ui| {
                if ui.button("Cancel").clicked() {
                    action = ModalAction::Close;
                }
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let btn = egui::Button::new(
                        RichText::new("Save Group").color(Color32::WHITE).strong(),
                    )
                    .fill(TEAL_PRIMARY);
                    if ui.add(btn).clicked() {
                        let nm = draft.name.trim();
                        if nm.is_empty() {
                            draft.error = Some("Group name cannot be empty.".into());
                        } else {
                            let def_split = if draft.use_default_split {
                                let mut wmap = BTreeMap::new();
                                for &mid in &draft.member_ids {
                                    let val = draft
                                        .default_weights
                                        .get(&mid)
                                        .and_then(|s| s.trim().parse::<f64>().ok())
                                        .unwrap_or(1.0);
                                    wmap.insert(mid, val);
                                }
                                Some(DefaultGroupSplit {
                                    split_type: draft.default_split_type,
                                    weights: wmap,
                                })
                            } else {
                                None
                            };

                            if let Some(gid) = draft.editing_id {
                                if let Some(g) = data.groups.iter_mut().find(|g| g.id == gid) {
                                    g.name = nm.to_string();
                                    g.group_type = draft.group_type;
                                    g.member_ids = draft.member_ids.iter().copied().collect();
                                    g.simplify_debts = draft.simplify_debts;
                                    g.default_split = def_split;
                                }
                            } else {
                                let gid = data.next_id;
                                data.next_id += 1;
                                data.groups.push(Group {
                                    id: gid,
                                    name: nm.to_string(),
                                    group_type: draft.group_type,
                                    member_ids: draft.member_ids.iter().copied().collect(),
                                    simplify_debts: draft.simplify_debts,
                                    default_split: def_split,
                                });
                                data.activity.insert(
                                    0,
                                    ActivityEntry {
                                        timestamp: Local::now().format("%Y-%m-%d").to_string(),
                                        summary: format!("Created group \"{}\"", nm),
                                        expense_id: None,
                                        group_id: Some(gid),
                                    },
                                );
                            }
                            action = ModalAction::Changed;
                        }
                    }
                });
            });
        });
    action
}

pub fn render_friend_modal(
    ctx: &egui::Context,
    data: &mut AppData,
    draft: &mut FriendDraft,
) -> ModalAction {
    let mut action = ModalAction::None;
    egui::Window::new("Add Friend")
        .collapsible(false)
        .resizable(false)
        .default_width(360.0)
        .anchor(egui::Align2::CENTER_CENTER, [0.0, 0.0])
        .show(ctx, |ui| {
            ui.horizontal(|ui| {
                ui.label("Name:");
                ui.add(egui::TextEdit::singleline(&mut draft.name).desired_width(220.0));
            });
            ui.horizontal(|ui| {
                ui.label("Email:");
                ui.add(
                    egui::TextEdit::singleline(&mut draft.email)
                        .hint_text("Optional")
                        .desired_width(220.0),
                );
            });
            ui.checkbox(&mut draft.is_placeholder, "Placeholder member (no email needed)");

            if let Some(err) = &draft.error {
                ui.label(RichText::new(err).color(RED_ERROR));
            }
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                if ui.button("Cancel").clicked() {
                    action = ModalAction::Close;
                }
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    let btn = egui::Button::new(
                        RichText::new("Add Friend").color(Color32::WHITE).strong(),
                    )
                    .fill(TEAL_PRIMARY);
                    if ui.add(btn).clicked() {
                        let nm = draft.name.trim();
                        if nm.is_empty() {
                            draft.error = Some("Enter a name.".into());
                        } else {
                            let pid = data.next_id;
                            data.next_id += 1;
                            data.people.push(Person {
                                id: pid,
                                name: nm.to_string(),
                                email: draft.email.trim().to_string(),
                                is_placeholder: draft.is_placeholder,
                            });
                            data.activity.insert(
                                0,
                                ActivityEntry {
                                    timestamp: Local::now().format("%Y-%m-%d").to_string(),
                                    summary: format!("Added friend \"{}\"", nm),
                                    expense_id: None,
                                    group_id: None,
                                },
                            );
                            action = ModalAction::Changed;
                        }
                    }
                });
            });
        });
    action
}
