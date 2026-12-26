use crate::models::{AppData, CurrencyInfo, ExpenseSplit, ReceiptItem, SELF_USER_ID};
use std::collections::BTreeMap;

/// Exact zero/equality tolerance from `CurrencyModel$Companion.isEqualToZero`
/// (`classes5.dex`, `method_id=16127`, `code_off=0x227d44`).
pub const AMOUNT_EPSILON: f64 = 1e-5;

#[derive(Debug, Clone)]
pub struct DebtEdge {
    pub from_id: u64,
    pub to_id: u64,
    pub amount_cents: i64,
}

#[derive(Debug, Clone)]
#[allow(dead_code)]
pub struct GroupDebtSummary {
    pub pairwise: Vec<DebtEdge>,
    pub simplified: Vec<DebtEdge>,
    pub active: Vec<DebtEdge>,
    pub repayments_saved: usize,
}

pub fn find_currency<'a>(currencies: &'a [CurrencyInfo], code: &str) -> &'a CurrencyInfo {
    currencies
        .iter()
        .find(|c| c.code.eq_ignore_ascii_case(code))
        .unwrap_or(&currencies[0])
}

pub fn convert_cents(cents: i64, from_code: &str, to_code: &str, currencies: &[CurrencyInfo]) -> i64 {
    if from_code.eq_ignore_ascii_case(to_code) {
        return cents;
    }
    let from = find_currency(currencies, from_code);
    let to = find_currency(currencies, to_code);
    if from.per_usd <= 0.0 {
        return cents;
    }
    let usd = (cents as f64) / from.per_usd;
    (usd * to.per_usd).round() as i64
}

pub fn format_money(cents: i64, code: &str, currencies: &[CurrencyInfo]) -> String {
    let info = find_currency(currencies, code);
    let abs = cents.abs();
    let sign = if cents < 0 { "-" } else { "" };
    if info.code == "JPY" {
        let whole = (abs as f64 / 100.0).round() as i64;
        format!("{}{}{}", sign, info.symbol, format_with_commas(whole))
    } else {
        let dollars = abs / 100;
        let rem = abs % 100;
        format!("{}{}{}.{:02}", sign, info.symbol, format_with_commas(dollars), rem)
    }
}

fn format_with_commas(n: i64) -> String {
    let s = n.to_string();
    let bytes = s.as_bytes();
    let mut out = String::with_capacity(s.len() + 4);
    for (i, &b) in bytes.iter().enumerate() {
        if i > 0 && (bytes.len() - i) % 3 == 0 {
            out.push(',');
        }
        out.push(b as char);
    }
    out
}

pub fn parse_money_to_cents(input: &str) -> Result<i64, String> {
    let trimmed = input.trim().replace(',', "");
    if trimmed.is_empty() {
        return Ok(0);
    }
    let val: f64 = trimmed
        .parse()
        .map_err(|_| format!("Invalid amount: '{}'", input))?;
    if !val.is_finite() || val < 0.0 {
        return Err("Amount must be a non-negative number".into());
    }
    Ok((val * 100.0).round() as i64)
}

/// Distribute `total_cents` proportionally according to `weights` using Hamilton's
/// largest-remainder method so the output sums strictly to `total_cents`.
pub fn allocate_proportional(total_cents: i64, weights: &[f64]) -> Result<Vec<i64>, String> {
    if weights.is_empty() {
        return Err("Select at least one person.".into());
    }
    let sum_w: f64 = weights.iter().copied().sum();
    if sum_w <= 0.0 {
        return Err("Total weight must be greater than 0.".into());
    }
    let mut floors = Vec::with_capacity(weights.len());
    let mut rems = Vec::with_capacity(weights.len());
    let mut allocated: i64 = 0;

    for (idx, &w) in weights.iter().enumerate() {
        let exact = (total_cents as f64) * (w.max(0.0) / sum_w);
        let fl = exact.floor() as i64;
        floors.push(fl);
        allocated += fl;
        rems.push((idx, exact - (fl as f64)));
    }

    let mut diff = total_cents - allocated;
    rems.sort_by(|a, b| b.1.partial_cmp(&a.1).unwrap_or(std::cmp::Ordering::Equal));
    let mut k = 0;
    while diff > 0 {
        floors[rems[k % rems.len()].0] += 1;
        diff -= 1;
        k += 1;
    }
    Ok(floors)
}

pub fn split_equally(total_cents: i64, n: usize) -> Result<Vec<i64>, String> {
    if n == 0 {
        return Err("Select at least one person to split equally.".into());
    }
    let base = total_cents / (n as i64);
    let rem = (total_cents % (n as i64)) as usize;
    let mut out = vec![base; n];
    for item in out.iter_mut().take(rem) {
        *item += 1;
    }
    Ok(out)
}

pub fn split_by_exact(total_cents: i64, exact_cents: &[i64]) -> Result<Vec<i64>, String> {
    let sum: i64 = exact_cents.iter().sum();
    if sum != total_cents {
        let diff = total_cents - sum;
        if diff > 0 {
            return Err(format!(
                "Exact amounts are short by {:.2}.",
                diff as f64 / 100.0
            ));
        } else {
            return Err(format!(
                "Exact amounts exceed total by {:.2}.",
                (-diff) as f64 / 100.0
            ));
        }
    }
    Ok(exact_cents.to_vec())
}

pub fn split_by_percent(total_cents: i64, percents: &[f64]) -> Result<Vec<i64>, String> {
    let sum: f64 = percents.iter().sum();
    if (sum - 100.0).abs() > AMOUNT_EPSILON {
        if sum < 100.0 {
            return Err(format!("Percentages total {:.2}% (under 100%).", sum));
        } else {
            return Err(format!("Percentages total {:.2}% (over 100%).", sum));
        }
    }
    allocate_proportional(total_cents, percents)
}

pub fn split_by_shares(total_cents: i64, shares: &[f64]) -> Result<Vec<i64>, String> {
    let sum: f64 = shares.iter().sum();
    if sum < 1.0 - 1e-6 {
        return Err("Please assign at least 1 share.".into());
    }
    allocate_proportional(total_cents, shares)
}

pub fn split_by_adjustment(total_cents: i64, adjustments_cents: &[i64]) -> Result<Vec<i64>, String> {
    if adjustments_cents.is_empty() {
        return Err("Select at least one person.".into());
    }
    let adj_sum: i64 = adjustments_cents.iter().sum();
    if adj_sum > total_cents {
        return Err(format!(
            "Adjustments ({:.2}) exceed total cost ({:.2}).",
            adj_sum as f64 / 100.0,
            total_cents as f64 / 100.0
        ));
    }
    let remainder = total_cents - adj_sum;
    let eq = split_equally(remainder, adjustments_cents.len())?;
    Ok(adjustments_cents
        .iter()
        .zip(eq.iter())
        .map(|(a, b)| a + b)
        .collect())
}

/// Computes per-person owed cents for itemized receipts, splitting each item equally
/// among its assignees and splitting tax + tip proportionally to each person's subtotal.
pub fn split_itemized(
    participant_ids: &[u64],
    items: &[ReceiptItem],
    tax_cents: i64,
    tip_cents: i64,
) -> Result<(i64, Vec<i64>), String> {
    if participant_ids.is_empty() {
        return Err("Select at least one participant.".into());
    }
    if items.is_empty() {
        return Err("Add at least one receipt item.".into());
    }

    let mut subtotals = vec![0i64; participant_ids.len()];
    let mut subtotal_sum: i64 = 0;

    for item in items {
        if item.assigned_to.is_empty() {
            return Err(format!(
                "Item '{}' must be assigned to at least one person.",
                item.name
            ));
        }
        let assigned_indices: Vec<usize> = item
            .assigned_to
            .iter()
            .filter_map(|pid| participant_ids.iter().position(|id| id == pid))
            .collect();
        if assigned_indices.is_empty() {
            return Err(format!(
                "Item '{}' has no valid selected participants.",
                item.name
            ));
        }
        let parts = split_equally(item.price_cents, assigned_indices.len())?;
        for (idx, p_cents) in assigned_indices.into_iter().zip(parts.into_iter()) {
            subtotals[idx] += p_cents;
        }
        subtotal_sum += item.price_cents;
    }

    let extra = tax_cents + tip_cents;
    let grand_total = subtotal_sum + extra;
    let mut owed = subtotals.clone();
    if extra > 0 && subtotal_sum > 0 {
        let weights: Vec<f64> = subtotals.iter().map(|&c| c as f64).collect();
        let extra_alloc = allocate_proportional(extra, &weights)?;
        for i in 0..owed.len() {
            owed[i] += extra_alloc[i];
        }
    } else if extra > 0 {
        let eq = split_equally(extra, owed.len())?;
        for i in 0..owed.len() {
            owed[i] += eq[i];
        }
    }

    Ok((grand_total, owed))
}

/// Computes net balance for `person_id` in `default_currency` across all expenses
/// (positive = owed to person, negative = person owes).
pub fn net_balance_for_person(data: &AppData, person_id: u64, group_filter: Option<u64>) -> i64 {
    let mut net = 0i64;
    for e in &data.expenses {
        if let Some(gf) = group_filter {
            if e.group_id != Some(gf) {
                continue;
            }
        }
        for s in &e.splits {
            if s.person_id == person_id {
                let raw = s.paid_cents - s.owed_cents;
                net += convert_cents(raw, &e.currency_code, &data.default_currency, &data.currencies);
            }
        }
    }
    net
}

/// Computes net pairwise balance between `SELF_USER_ID` and `friend_id` in default currency:
/// positive => friend owes you; negative => you owe friend.
pub fn pairwise_balance_with_self(data: &AppData, friend_id: u64) -> i64 {
    if friend_id == SELF_USER_ID {
        return 0;
    }
    let mut total = 0i64;
    // Non-group expenses
    for e in data.expenses.iter().filter(|e| e.group_id.is_none()) {
        let edges = expense_pairwise_edges(&e.splits);
        for edge in edges {
            let amt = convert_cents(
                edge.amount_cents,
                &e.currency_code,
                &data.default_currency,
                &data.currencies,
            );
            if edge.from_id == friend_id && edge.to_id == SELF_USER_ID {
                total += amt;
            } else if edge.from_id == SELF_USER_ID && edge.to_id == friend_id {
                total -= amt;
            }
        }
    }
    // Group expenses (respecting each group's simplify_debts setting)
    for g in &data.groups {
        let summary = compute_group_debts(data, g.id);
        for edge in summary.active {
            if edge.from_id == friend_id && edge.to_id == SELF_USER_ID {
                total += edge.amount_cents;
            } else if edge.from_id == SELF_USER_ID && edge.to_id == friend_id {
                total -= edge.amount_cents;
            }
        }
    }
    total
}

fn expense_pairwise_edges(splits: &[ExpenseSplit]) -> Vec<DebtEdge> {
    let mut creditors: Vec<(u64, i64)> = Vec::new();
    let mut debtors: Vec<(u64, i64)> = Vec::new();
    for s in splits {
        let net = s.paid_cents - s.owed_cents;
        if net > 0 {
            creditors.push((s.person_id, net));
        } else if net < 0 {
            debtors.push((s.person_id, -net));
        }
    }
    greedy_match(&mut debtors, &mut creditors)
}

fn greedy_match(debtors: &mut [(u64, i64)], creditors: &mut [(u64, i64)]) -> Vec<DebtEdge> {
    debtors.sort_by(|a, b| b.1.cmp(&a.1));
    creditors.sort_by(|a, b| b.1.cmp(&a.1));
    let mut out = Vec::new();
    let (mut di, mut ci) = (0usize, 0usize);
    while di < debtors.len() && ci < creditors.len() {
        let d_amt = debtors[di].1;
        let c_amt = creditors[ci].1;
        if d_amt == 0 {
            di += 1;
            continue;
        }
        if c_amt == 0 {
            ci += 1;
            continue;
        }
        let transfer = d_amt.min(c_amt);
        out.push(DebtEdge {
            from_id: debtors[di].0,
            to_id: creditors[ci].0,
            amount_cents: transfer,
        });
        debtors[di].1 -= transfer;
        creditors[ci].1 -= transfer;
    }
    out
}

pub fn compute_group_debts(data: &AppData, group_id: u64) -> GroupDebtSummary {
    let simplify = data
        .groups
        .iter()
        .find(|g| g.id == group_id)
        .map(|g| g.simplify_debts)
        .unwrap_or(true);

    // Pairwise aggregation across all expenses in the group (in default currency)
    let mut pair_net: BTreeMap<(u64, u64), i64> = BTreeMap::new();
    let mut person_net: BTreeMap<u64, i64> = BTreeMap::new();

    for e in data.expenses.iter().filter(|e| e.group_id == Some(group_id)) {
        for s in &e.splits {
            let net = convert_cents(
                s.paid_cents - s.owed_cents,
                &e.currency_code,
                &data.default_currency,
                &data.currencies,
            );
            *person_net.entry(s.person_id).or_default() += net;
        }
        for edge in expense_pairwise_edges(&e.splits) {
            let amt = convert_cents(
                edge.amount_cents,
                &e.currency_code,
                &data.default_currency,
                &data.currencies,
            );
            let (a, b, signed) = if edge.from_id < edge.to_id {
                (edge.from_id, edge.to_id, amt)
            } else {
                (edge.to_id, edge.from_id, -amt)
            };
            *pair_net.entry((a, b)).or_default() += signed;
        }
    }

    let mut pairwise = Vec::new();
    for ((a, b), val) in pair_net {
        if val > 0 {
            pairwise.push(DebtEdge { from_id: a, to_id: b, amount_cents: val });
        } else if val < 0 {
            pairwise.push(DebtEdge { from_id: b, to_id: a, amount_cents: -val });
        }
    }

    let mut debtors: Vec<(u64, i64)> = person_net
        .iter()
        .filter(|(_, &v)| v < 0)
        .map(|(&id, &v)| (id, -v))
        .collect();
    let mut creditors: Vec<(u64, i64)> = person_net
        .iter()
        .filter(|(_, &v)| v > 0)
        .map(|(&id, &v)| (id, v))
        .collect();
    let simplified = greedy_match(&mut debtors, &mut creditors);

    let saved = pairwise.len().saturating_sub(simplified.len());
    let active = if simplify {
        simplified.clone()
    } else {
        pairwise.clone()
    };

    GroupDebtSummary {
        pairwise,
        simplified,
        active,
        repayments_saved: saved,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::{sample_data, ReceiptItem};

    #[test]
    fn test_equal_split_exact_sum() {
        let parts = split_equally(1000, 3).unwrap();
        assert_eq!(parts, vec![334, 333, 333]);
        assert_eq!(parts.iter().sum::<i64>(), 1000);
    }

    #[test]
    fn test_percent_split_valid_and_invalid() {
        let parts = split_by_percent(10000, &[33.33, 33.33, 33.34]).unwrap();
        assert_eq!(parts.iter().sum::<i64>(), 10000);
        assert!(split_by_percent(10000, &[50.0, 40.0]).is_err());
        assert!(split_by_percent(10000, &[33.33, 33.33, 33.33]).is_err());
    }

    #[test]
    fn test_shares_split() {
        let parts = split_by_shares(6000, &[2.0, 1.0, 1.0]).unwrap();
        assert_eq!(parts, vec![3000, 1500, 1500]);
        assert!(split_by_shares(6000, &[0.0, 0.0]).is_err());
    }

    #[test]
    fn test_adjustment_split() {
        let parts = split_by_adjustment(10000, &[2000, 0]).unwrap();
        assert_eq!(parts, vec![6000, 4000]);
        assert!(split_by_adjustment(1000, &[1200, 0]).is_err());
    }

    #[test]
    fn test_itemized_proportional_tax_tip() {
        let items = vec![
            ReceiptItem { name: "Pizza".into(), price_cents: 2000, assigned_to: vec![1, 2] },
            ReceiptItem { name: "Steak".into(), price_cents: 3000, assigned_to: vec![1] },
        ];
        // Subtotals: #1 = 4000, #2 = 1000 (sum = 5000). Tax+Tip = 1000 -> #1 gets 800, #2 gets 200.
        let (total, owed) = split_itemized(&[1, 2], &items, 500, 500).unwrap();
        assert_eq!(total, 6000);
        assert_eq!(owed, vec![4800, 1200]);
    }

    #[test]
    fn test_simplify_debts_reduces_edges() {
        let data = sample_data();
        let summary = compute_group_debts(&data, 102);
        assert!(summary.simplified.len() <= summary.pairwise.len());
    }
}
