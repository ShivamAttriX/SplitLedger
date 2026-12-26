export function fail(status, message) { throw Object.assign(new Error(message), { status }); }
export function text(value, label, max = 100) {
  if (typeof value !== 'string' || !value.trim() || value.trim().length > max) fail(400, `Enter a valid ${label}.`);
  return value.trim();
}
export function email(value) {
  const result = text(value, 'email address', 254).toLowerCase();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(result)) fail(400, 'Enter a valid email address.');
  return result;
}
export function amount(value) {
  if (typeof value !== 'string' || !/^\d{1,8}(\.\d{1,2})?$/.test(value)) fail(400, 'Enter an amount with at most two decimal places.');
  const [whole, fraction = ''] = value.split('.');
  const cents = Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
  if (cents <= 0) fail(400, 'Amount must be greater than zero.');
  return cents;
}
export function split(total, members, mode = 'equal', values = []) {
  if (!Array.isArray(values)) fail(400, 'Enter a list of split values.');
  if (!members.length || new Set(members).size !== members.length) fail(400, 'Choose distinct participants.');
  if (mode === 'exact') {
    if (values.length !== members.length) fail(400, 'Enter each participant’s amount.');
    const cents = values.map(v => v === '0' || v === '0.00' ? 0 : amount(v));
    if (cents.reduce((a, b) => a + b, 0) !== total) fail(400, 'Exact amounts must add up to the expense.');
    return cents;
  }
  let weights = members.map(() => 1);
  if (mode !== 'equal') {
    if (!['percent', 'shares'].includes(mode) || values.length !== members.length) fail(400, 'Choose a valid split.');
    weights = values.map(v => {
      if (typeof v !== 'string' || !/^\d{1,5}(\.\d{1,2})?$/.test(v)) fail(400, 'Enter nonnegative weights with at most two decimals.');
      return Math.round(Number(v) * 100);
    });
    if (mode === 'percent' && weights.reduce((a, b) => a + b, 0) !== 10000) fail(400, 'Percentages must add up to 100.');
  }
  const sum = weights.reduce((a, b) => a + b, 0);
  if (!sum) fail(400, 'At least one share must be positive.');
  const parts = weights.map((w, i) => ({ i, value: Number(BigInt(total) * BigInt(w) / BigInt(sum)), remainder: Number(BigInt(total) * BigInt(w) % BigInt(sum)) }));
  const remaining = total - parts.reduce((a, p) => a + p.value, 0);
  const ordered = [...parts].sort((a, b) => b.remainder - a.remainder || a.i - b.i);
  for (let i = 0; i < remaining; i++) ordered[i].value++;
  return parts.map(p => p.value);
}
export function balances(group, expenses) {
  const result = Object.fromEntries(group.memberIds.map(id => [id, 0]));
  for (const e of expenses.filter(e => e.groupId === group.id)) for (const p of e.splits) result[p.userId] += p.paid - p.owed;
  return result;
}
export function debts(balance) {
  const positive = Object.entries(balance).filter(([, v]) => v > 0).map(([userId, cents]) => ({ userId, cents }));
  const negative = Object.entries(balance).filter(([, v]) => v < 0).map(([userId, cents]) => ({ userId, cents: -cents }));
  const result = [];
  for (const d of negative) for (const c of positive) {
    const cents = Math.min(d.cents, c.cents);
    if (cents) { result.push({ from: d.userId, to: c.userId, cents }); d.cents -= cents; c.cents -= cents; }
  }
  return result;
}
