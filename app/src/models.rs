use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::path::PathBuf;

pub const SELF_USER_ID: u64 = 1;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum GroupType {
    Home,
    Trip,
    Couple,
    Other,
}

impl GroupType {
    pub const ALL: [GroupType; 4] = [
        GroupType::Home,
        GroupType::Trip,
        GroupType::Couple,
        GroupType::Other,
    ];

    pub fn label(self) -> &'static str {
        match self {
            GroupType::Home => "Home",
            GroupType::Trip => "Trip",
            GroupType::Couple => "Couple",
            GroupType::Other => "Other",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum SplitType {
    Equal,
    Unequal,
    Percent,
    Shares,
    Adjustment,
    Itemized,
}

impl SplitType {
    pub const ALL: [SplitType; 6] = [
        SplitType::Equal,
        SplitType::Unequal,
        SplitType::Percent,
        SplitType::Shares,
        SplitType::Adjustment,
        SplitType::Itemized,
    ];

    pub fn label(self) -> &'static str {
        match self {
            SplitType::Equal => "Equally",
            SplitType::Unequal => "Exact amounts",
            SplitType::Percent => "Percentages",
            SplitType::Shares => "Shares",
            SplitType::Adjustment => "Adjustments",
            SplitType::Itemized => "Itemized",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RepeatInterval {
    Never,
    Weekly,
    Fortnightly,
    Monthly,
    Yearly,
}

impl RepeatInterval {
    pub const ALL: [RepeatInterval; 5] = [
        RepeatInterval::Never,
        RepeatInterval::Weekly,
        RepeatInterval::Fortnightly,
        RepeatInterval::Monthly,
        RepeatInterval::Yearly,
    ];

    pub fn label(self) -> &'static str {
        match self {
            RepeatInterval::Never => "Never",
            RepeatInterval::Weekly => "Weekly",
            RepeatInterval::Fortnightly => "Fortnightly",
            RepeatInterval::Monthly => "Monthly",
            RepeatInterval::Yearly => "Yearly",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Person {
    pub id: u64,
    pub name: String,
    pub email: String,
    pub is_placeholder: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DefaultGroupSplit {
    pub split_type: SplitType,
    /// Optional per-member weight (shares or percent*100 depending on split_type)
    pub weights: BTreeMap<u64, f64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Group {
    pub id: u64,
    pub name: String,
    pub group_type: GroupType,
    pub member_ids: Vec<u64>,
    pub simplify_debts: bool,
    pub default_split: Option<DefaultGroupSplit>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExpenseSplit {
    pub person_id: u64,
    pub paid_cents: i64,
    pub owed_cents: i64,
    /// Raw user input value for PERCENT (%), SHARES, or ADJUSTMENT (cents)
    pub input_value: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ReceiptItem {
    pub name: String,
    pub price_cents: i64,
    pub assigned_to: Vec<u64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ExpenseComment {
    pub author_id: u64,
    pub text: String,
    pub created_at: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Expense {
    pub id: u64,
    pub description: String,
    pub cost_cents: i64,
    pub currency_code: String,
    pub date: String,
    pub category: String,
    pub group_id: Option<u64>,
    pub split_type: SplitType,
    pub splits: Vec<ExpenseSplit>,
    pub receipt_items: Vec<ReceiptItem>,
    pub tax_cents: i64,
    pub tip_cents: i64,
    pub is_payment: bool,
    pub repeat_interval: RepeatInterval,
    pub notes: String,
    pub receipt_path: Option<String>,
    pub comments: Vec<ExpenseComment>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ActivityEntry {
    pub timestamp: String,
    pub summary: String,
    pub expense_id: Option<u64>,
    pub group_id: Option<u64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CurrencyInfo {
    pub code: String,
    pub symbol: String,
    pub name: String,
    /// Approximate units per 1 USD (offline editable)
    pub per_usd: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AppData {
    pub self_name: String,
    pub default_currency: String,
    pub dark_mode: bool,
    pub next_id: u64,
    pub people: Vec<Person>,
    pub groups: Vec<Group>,
    pub expenses: Vec<Expense>,
    pub activity: Vec<ActivityEntry>,
    pub currencies: Vec<CurrencyInfo>,
}

pub fn category_groups() -> Vec<(&'static str, Vec<&'static str>)> {
    vec![
        ("Food & Drink", vec!["Groceries", "Dining out", "Liquor", "Coffee & Tea"]),
        ("Home", vec!["Rent", "Mortgage", "Household supplies", "Furniture", "Pets", "Services"]),
        ("Utilities", vec!["Electricity", "Heat/gas", "Water", "TV/Phone/Internet", "Trash"]),
        ("Transportation", vec!["Car", "Parking", "Plane", "Taxi", "Gas/fuel", "Bus/train", "Bicycle", "Hotel"]),
        ("Entertainment", vec!["Movies", "Music", "Games", "Sports"]),
        ("Life", vec!["Clothing", "Gifts", "Insurance", "Medical expenses", "Taxes", "Education", "Childcare"]),
        ("Uncategorized", vec!["General"]),
    ]
}

pub fn all_categories() -> Vec<String> {
    let mut out = Vec::new();
    for (_group, items) in category_groups() {
        for item in items {
            out.push(item.to_string());
        }
    }
    out
}

pub fn category_parent(cat: &str) -> &'static str {
    for (grp, items) in category_groups() {
        if items.iter().any(|c| c.eq_ignore_ascii_case(cat)) {
            return grp;
        }
    }
    "Uncategorized"
}

pub fn default_currencies() -> Vec<CurrencyInfo> {
    vec![
        CurrencyInfo { code: "USD".into(), symbol: "$".into(), name: "US Dollar".into(), per_usd: 1.0 },
        CurrencyInfo { code: "EUR".into(), symbol: "€".into(), name: "Euro".into(), per_usd: 0.92 },
        CurrencyInfo { code: "GBP".into(), symbol: "£".into(), name: "British Pound".into(), per_usd: 0.79 },
        CurrencyInfo { code: "INR".into(), symbol: "₹".into(), name: "Indian Rupee".into(), per_usd: 84.50 },
        CurrencyInfo { code: "CAD".into(), symbol: "C$".into(), name: "Canadian Dollar".into(), per_usd: 1.39 },
        CurrencyInfo { code: "AUD".into(), symbol: "A$".into(), name: "Australian Dollar".into(), per_usd: 1.54 },
        CurrencyInfo { code: "JPY".into(), symbol: "¥".into(), name: "Japanese Yen".into(), per_usd: 151.0 },
        CurrencyInfo { code: "CHF".into(), symbol: "CHF".into(), name: "Swiss Franc".into(), per_usd: 0.88 },
        CurrencyInfo { code: "SGD".into(), symbol: "S$".into(), name: "Singapore Dollar".into(), per_usd: 1.34 },
        CurrencyInfo { code: "MXN".into(), symbol: "MX$".into(), name: "Mexican Peso".into(), per_usd: 20.20 },
    ]
}

pub fn sample_data() -> AppData {
    let people = vec![
        Person { id: 1, name: "You".into(), email: "you@example.com".into(), is_placeholder: false },
        Person { id: 2, name: "Maya".into(), email: "maya@example.com".into(), is_placeholder: false },
        Person { id: 3, name: "Liam".into(), email: "liam@example.com".into(), is_placeholder: false },
        Person { id: 4, name: "Noah".into(), email: "noah@example.com".into(), is_placeholder: false },
        Person { id: 5, name: "Elena (Guest)".into(), email: "".into(), is_placeholder: true },
    ];

    let groups = vec![
        Group {
            id: 101,
            name: "Maple Street Apt".into(),
            group_type: GroupType::Home,
            member_ids: vec![1, 2, 3],
            simplify_debts: true,
            default_split: None,
        },
        Group {
            id: 102,
            name: "Coastal Road Trip".into(),
            group_type: GroupType::Trip,
            member_ids: vec![1, 2, 3, 4, 5],
            simplify_debts: true,
            default_split: None,
        },
        Group {
            id: 103,
            name: "Weekend Dinners".into(),
            group_type: GroupType::Couple,
            member_ids: vec![1, 2],
            simplify_debts: false,
            default_split: None,
        },
    ];

    let expenses = vec![
        Expense {
            id: 201,
            description: "Monthly Apartment Rent".into(),
            cost_cents: 240000,
            currency_code: "USD".into(),
            date: "2026-12-01".into(),
            category: "Rent".into(),
            group_id: Some(101),
            split_type: SplitType::Equal,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 240000, owed_cents: 80000, input_value: 0.0 },
                ExpenseSplit { person_id: 2, paid_cents: 0, owed_cents: 80000, input_value: 0.0 },
                ExpenseSplit { person_id: 3, paid_cents: 0, owed_cents: 80000, input_value: 0.0 },
            ],
            receipt_items: vec![],
            tax_cents: 0,
            tip_cents: 0,
            is_payment: false,
            repeat_interval: RepeatInterval::Monthly,
            notes: "December apartment lease".into(),
            receipt_path: None,
            comments: vec![ExpenseComment {
                author_id: 2,
                text: "Thanks for covering the transfer!".into(),
                created_at: "2026-12-01".into(),
            }],
        },
        Expense {
            id: 202,
            description: "Electric & Fiber Internet".into(),
            cost_cents: 18600,
            currency_code: "USD".into(),
            date: "2026-12-02".into(),
            category: "Electricity".into(),
            group_id: Some(101),
            split_type: SplitType::Equal,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 0, owed_cents: 6200, input_value: 0.0 },
                ExpenseSplit { person_id: 2, paid_cents: 18600, owed_cents: 6200, input_value: 0.0 },
                ExpenseSplit { person_id: 3, paid_cents: 0, owed_cents: 6200, input_value: 0.0 },
            ],
            receipt_items: vec![],
            tax_cents: 0,
            tip_cents: 0,
            is_payment: false,
            repeat_interval: RepeatInterval::Monthly,
            notes: "".into(),
            receipt_path: None,
            comments: vec![],
        },
        Expense {
            id: 203,
            description: "Harbor Cabin Booking".into(),
            cost_cents: 54000,
            currency_code: "USD".into(),
            date: "2026-11-24".into(),
            category: "Hotel".into(),
            group_id: Some(102),
            split_type: SplitType::Shares,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 0, owed_cents: 18000, input_value: 2.0 },
                ExpenseSplit { person_id: 2, paid_cents: 0, owed_cents: 9000, input_value: 1.0 },
                ExpenseSplit { person_id: 3, paid_cents: 54000, owed_cents: 9000, input_value: 1.0 },
                ExpenseSplit { person_id: 4, paid_cents: 0, owed_cents: 9000, input_value: 1.0 },
                ExpenseSplit { person_id: 5, paid_cents: 0, owed_cents: 9000, input_value: 1.0 },
            ],
            receipt_items: vec![],
            tax_cents: 0,
            tip_cents: 0,
            is_payment: false,
            repeat_interval: RepeatInterval::Never,
            notes: "2 shares for main suite".into(),
            receipt_path: None,
            comments: vec![],
        },
        Expense {
            id: 204,
            description: "Seaside Bistro Dinner".into(),
            cost_cents: 13800,
            currency_code: "USD".into(),
            date: "2026-11-25".into(),
            category: "Dining out".into(),
            group_id: Some(102),
            split_type: SplitType::Itemized,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 13800, owed_cents: 4600, input_value: 0.0 },
                ExpenseSplit { person_id: 2, paid_cents: 0, owed_cents: 3450, input_value: 0.0 },
                ExpenseSplit { person_id: 3, paid_cents: 0, owed_cents: 2875, input_value: 0.0 },
                ExpenseSplit { person_id: 4, paid_cents: 0, owed_cents: 2875, input_value: 0.0 },
            ],
            receipt_items: vec![
                ReceiptItem { name: "Shared Appetizers".into(), price_cents: 3200, assigned_to: vec![1, 2, 3, 4] },
                ReceiptItem { name: "Seafood Pasta".into(), price_cents: 3200, assigned_to: vec![1] },
                ReceiptItem { name: "Grilled Salmon".into(), price_cents: 2200, assigned_to: vec![2] },
                ReceiptItem { name: "Veggie Bowl".into(), price_cents: 1700, assigned_to: vec![3] },
                ReceiptItem { name: "Tacos".into(), price_cents: 1700, assigned_to: vec![4] },
            ],
            tax_cents: 960,
            tip_cents: 840,
            is_payment: false,
            repeat_interval: RepeatInterval::Never,
            notes: "Tax & tip split proportionally".into(),
            receipt_path: None,
            comments: vec![],
        },
        Expense {
            id: 205,
            description: "Weekly Groceries".into(),
            cost_cents: 9450,
            currency_code: "USD".into(),
            date: "2026-11-29".into(),
            category: "Groceries".into(),
            group_id: None,
            split_type: SplitType::Equal,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 9450, owed_cents: 4725, input_value: 0.0 },
                ExpenseSplit { person_id: 4, paid_cents: 0, owed_cents: 4725, input_value: 0.0 },
            ],
            receipt_items: vec![],
            tax_cents: 0,
            tip_cents: 0,
            is_payment: false,
            repeat_interval: RepeatInterval::Weekly,
            notes: "Fresh market run".into(),
            receipt_path: None,
            comments: vec![],
        },
        Expense {
            id: 206,
            description: "Artisan Coffee & Pastries".into(),
            cost_cents: 3200,
            currency_code: "USD".into(),
            date: "2026-12-03".into(),
            category: "Coffee & Tea".into(),
            group_id: Some(103),
            split_type: SplitType::Percent,
            splits: vec![
                ExpenseSplit { person_id: 1, paid_cents: 0, owed_cents: 1920, input_value: 60.0 },
                ExpenseSplit { person_id: 2, paid_cents: 3200, owed_cents: 1280, input_value: 40.0 },
            ],
            receipt_items: vec![],
            tax_cents: 0,
            tip_cents: 0,
            is_payment: false,
            repeat_interval: RepeatInterval::Never,
            notes: "60% / 40% split".into(),
            receipt_path: None,
            comments: vec![],
        },
    ];

    let activity = vec![
        ActivityEntry {
            timestamp: "2026-12-03".into(),
            summary: "Maya added \"Artisan Coffee & Pastries\" ($32.00) in Weekend Dinners".into(),
            expense_id: Some(206),
            group_id: Some(103),
        },
        ActivityEntry {
            timestamp: "2026-12-02".into(),
            summary: "Maya added \"Electric & Fiber Internet\" ($186.00) in Maple Street Apt".into(),
            expense_id: Some(202),
            group_id: Some(101),
        },
        ActivityEntry {
            timestamp: "2026-12-01".into(),
            summary: "You added \"Monthly Apartment Rent\" ($2,400.00) in Maple Street Apt".into(),
            expense_id: Some(201),
            group_id: Some(101),
        },
        ActivityEntry {
            timestamp: "2026-11-29".into(),
            summary: "You added \"Weekly Groceries\" ($94.50) with Noah".into(),
            expense_id: Some(205),
            group_id: None,
        },
        ActivityEntry {
            timestamp: "2026-11-25".into(),
            summary: "You added \"Seaside Bistro Dinner\" ($138.00) in Coastal Road Trip".into(),
            expense_id: Some(204),
            group_id: Some(102),
        },
    ];

    AppData {
        self_name: "You".into(),
        default_currency: "USD".into(),
        dark_mode: false,
        next_id: 1000,
        people,
        groups,
        expenses,
        activity,
        currencies: default_currencies(),
    }
}

pub fn data_file_path() -> PathBuf {
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir) = exe.parent() {
            return dir.join("splitledger_data.json");
        }
    }
    PathBuf::from("splitledger_data.json")
}

pub fn load_data() -> AppData {
    let path = data_file_path();
    if let Ok(raw) = std::fs::read_to_string(&path) {
        if let Ok(parsed) = serde_json::from_str::<AppData>(&raw) {
            return parsed;
        }
    }
    sample_data()
}

pub fn save_data(data: &AppData) -> Result<(), String> {
    let path = data_file_path();
    let json = serde_json::to_string_pretty(data).map_err(|e| e.to_string())?;
    std::fs::write(&path, json).map_err(|e| e.to_string())
}

pub fn export_csv(data: &AppData, group_filter: Option<u64>) -> String {
    let mut out = String::from("Date,Description,Category,Group,Currency,Cost,Paid By,Split Mode,Payment,Notes\n");
    for e in &data.expenses {
        if let Some(gf) = group_filter {
            if e.group_id != Some(gf) {
                continue;
            }
        }
        let group_name = e
            .group_id
            .and_then(|gid| data.groups.iter().find(|g| g.id == gid))
            .map(|g| g.name.as_str())
            .unwrap_or("Non-group");
        let payers: Vec<String> = e
            .splits
            .iter()
            .filter(|s| s.paid_cents > 0)
            .filter_map(|s| {
                data.people
                    .iter()
                    .find(|p| p.id == s.person_id)
                    .map(|p| format!("{} ({:.2})", p.name, s.paid_cents as f64 / 100.0))
            })
            .collect();
        let line = format!(
            "{},{},{},{},{},{:.2},{},{},{},{}\n",
            csv_escape(&e.date),
            csv_escape(&e.description),
            csv_escape(&e.category),
            csv_escape(group_name),
            csv_escape(&e.currency_code),
            e.cost_cents as f64 / 100.0,
            csv_escape(&payers.join("; ")),
            e.split_type.label(),
            if e.is_payment { "Yes" } else { "No" },
            csv_escape(&e.notes)
        );
        out.push_str(&line);
    }
    out
}

fn csv_escape(s: &str) -> String {
    if s.contains(',') || s.contains('"') || s.contains('\n') {
        format!("\"{}\"", s.replace('"', "\"\""))
    } else {
        s.to_string()
    }
}
