import http from 'node:http';
import { randomBytes, randomInt, createHash, timingSafeEqual } from 'node:crypto';
import { readFile, writeFile, mkdir, rename } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import { fail, text, email, amount, split, balances, debts } from './ledger.mjs';
const hash = value => createHash('sha256').update(value).digest('hex');
const id = () => randomBytes(16).toString('hex');
const now = () => Date.now();
const DAY = 86400000;
const empty = () => ({ users: [], challenges: [], sessions: [], groups: [], invites: [], expenses: [], activity: [] });
export async function sendEmail(to, subject, message) {
  if (!process.env.RESEND_API_KEY || !process.env.EMAIL_FROM) fail(503, 'Email delivery is not configured. Ask the app administrator to configure Resend.');
  const response = await fetch('https://api.resend.com/emails', {
    method: 'POST', signal: AbortSignal.timeout(15000),
    headers: { Authorization: `Bearer ${process.env.RESEND_API_KEY}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ from: process.env.EMAIL_FROM, to: [to], subject, text: message })
  });
  if (!response.ok) fail(502, 'Email could not be delivered. Check the sending domain and try again.');
}
export async function createApp({ file = process.env.DATA_FILE || './data/ledger.json', mail = sendEmail } = {}) {
  let db;
  try { db = JSON.parse(await readFile(file, 'utf8')); }
  catch (e) { if (e.code !== 'ENOENT') throw e; db = empty(); }
  async function save() { await mkdir(dirname(resolve(file)), { recursive: true }); await writeFile(`${file}.tmp`, JSON.stringify(db), { mode: 0o600 }); await rename(`${file}.tmp`, file); }
  function member(groupId, user) {
    const group = db.groups.find(g => g.id === groupId && g.memberIds.includes(user.id));
    if (!group) fail(404, 'Group not found.');
    return group;
  }
  function event(groupId, summary) { db.activity.unshift({ id: id(), groupId, summary, createdAt: new Date().toISOString() }); }
  const limits = new Map();
  function limit(key, count, duration) {
    const previous = limits.get(key);
    const entry = previous && previous.until > now() ? previous : { count: 0, until: now() + duration };
    if (++entry.count > count) fail(429, 'Too many attempts. Please try again later.');
    limits.set(key, entry);
    if (limits.size > 10000) for (const [k, v] of limits) if (v.until <= now()) limits.delete(k);
  }
  async function route(req, body) {
    const path = new URL(req.url, 'http://localhost').pathname;
    const method = req.method;
    const addressKey = process.env.TRUST_PROXY === '1' ? String(req.headers['x-forwarded-for'] || req.socket.remoteAddress).split(',')[0].trim() : req.socket.remoteAddress;
    if (method === 'GET' && path === '/health') return { status: 'ok' };
    if (method === 'POST' && path === '/auth/request') {
      limit(`auth:${addressKey}`, 20, 3600000);
      const address = email(body.email);
      limit(`mail:${address}`, 5, 3600000);
      const existing = db.users.find(u => u.email === address);
      const name = existing?.name || text(body.name, 'name', 60);
      const code = String(randomInt(100000, 1000000));
      await mail(address, 'Your SplitLedger sign-in code', `Your SplitLedger code is ${code}. It expires in 10 minutes. Do not share this code. If you did not request it, ignore this email.`);
      db.challenges = db.challenges.filter(c => c.email !== address && c.expiresAt > now());
      db.challenges.push({ email: address, name, codeHash: hash(`${address}:${code}`), expiresAt: now() + 600000, attempts: 0 });
      await save(); return { message: 'Check your email for a six-digit code.' };
    }
    if (method === 'POST' && path === '/auth/verify') {
      limit(`verify:${addressKey}`, 40, 3600000);
      const address = email(body.email);
      const challenge = db.challenges.find(c => c.email === address && c.expiresAt > now() && c.attempts < 5);
      if (!challenge) fail(400, 'Code expired or invalid. Request a new code.');
      challenge.attempts++;
      const candidate = hash(`${address}:${String(body.code)}`);
      if (!timingSafeEqual(Buffer.from(candidate), Buffer.from(challenge.codeHash))) { await save(); fail(400, 'Incorrect code. Please try again.'); }
      let user = db.users.find(u => u.email === address);
      if (!user) { user = { id: id(), name: challenge.name, email: address }; db.users.push(user); }
      db.challenges = db.challenges.filter(c => c !== challenge);
      db.sessions = db.sessions.filter(s => s.expiresAt > now());
      const token = randomBytes(32).toString('hex');
      db.sessions.push({ tokenHash: hash(token), userId: user.id, expiresAt: now() + 30 * DAY });
      await save(); return { token, user };
    }
    const token = req.headers.authorization?.replace(/^Bearer /, '') || '';
    const session = db.sessions.find(s => s.tokenHash === hash(token) && s.expiresAt > now());
    const user = session && db.users.find(u => u.id === session.userId);
    if (!user) fail(401, 'Your session has expired. Please sign in again.');
    limit(`user:${user.id}`, 240, 60000);
    if (method === 'POST' && path === '/auth/logout') { db.sessions = db.sessions.filter(s => s !== session); await save(); return {}; }
    if (method === 'GET' && path === '/state') {
      const groups = db.groups.filter(g => g.memberIds.includes(user.id));
      const visible = new Set(groups.map(g => g.id));
      const people = new Set(groups.flatMap(g => g.memberIds).concat(user.id));
      return {
        user, users: db.users.filter(u => people.has(u.id)),
        groups: groups.map(g => ({ ...g, balances: balances(g, db.expenses), debts: debts(balances(g, db.expenses)) })),
        expenses: db.expenses.filter(e => visible.has(e.groupId)),
        invites: db.invites.filter(i => i.email === user.email && i.status === 'pending' && i.expiresAt > now()).map(i => ({ ...i, groupName: db.groups.find(g => g.id === i.groupId)?.name })),
        sentInvites: db.invites.filter(i => i.createdBy === user.id).map(i => ({ ...i, status: i.status === 'pending' && i.expiresAt <= now() ? 'expired' : i.status })),
        activity: db.activity.filter(a => visible.has(a.groupId)).slice(0, 100)
      };
    }
    if (method === 'POST' && path === '/groups') {
      const currency = body.currency || 'INR';
      if (!['INR', 'USD', 'EUR', 'GBP', 'CAD', 'AUD', 'SGD'].includes(currency)) fail(400, 'Choose a supported currency.');
      const group = { id: id(), name: text(body.name, 'group name', 80), currency, ownerId: user.id, memberIds: [user.id] };
      db.groups.push(group); event(group.id, `${user.name} created ${group.name}`); await save(); return group;
    }
    const inviteRoute = path.match(/^\/groups\/([a-f0-9]+)\/invites$/);
    if (method === 'POST' && inviteRoute) {
      const group = member(inviteRoute[1], user);
      limit(`invite:${user.id}`, 20, 3600000);
      const address = email(body.email);
      if (db.users.some(u => u.email === address && group.memberIds.includes(u.id))) fail(409, 'This person is already a member.');
      const pending = db.invites.find(i => i.groupId === group.id && i.email === address && i.status === 'pending');
      if (pending && now() - pending.sentAt < 60000) fail(429, 'Invitation already sent. Wait a minute before resending.');
      await mail(address, `${user.name} invited you to SplitLedger`, `${user.name} invited you to join "${group.name}" on SplitLedger. Install SplitLedger and sign in with this email address (${address}). Your invitation will appear in Friends. It expires in 7 days. Server: ${process.env.PUBLIC_URL || 'Ask your friend for their server address.'}${process.env.APK_DOWNLOAD_URL ? '\nInstall: ' + process.env.APK_DOWNLOAD_URL : ''}\nNo membership or expenses are added until you accept.`);
      if (pending) { pending.sentAt = now(); pending.expiresAt = now() + 7 * DAY; }
      else db.invites.push({ id: id(), groupId: group.id, email: address, createdBy: user.id, status: 'pending', sentAt: now(), expiresAt: now() + 7 * DAY });
      event(group.id, `${user.name} sent a group invitation`); await save(); return { message: 'Invitation sent by email.' };
    }
    const respondRoute = path.match(/^\/invites\/([a-f0-9]+)\/(accept|decline|cancel)$/);
    if (method === 'POST' && respondRoute) {
      const invite = db.invites.find(i => i.id === respondRoute[1] && i.status === 'pending');
      if (!invite || invite.expiresAt <= now()) fail(404, 'Invitation expired or already handled.');
      const action = respondRoute[2];
      if (action === 'cancel') { if (invite.createdBy !== user.id) fail(403, 'Only the sender can cancel this invitation.'); invite.status = 'cancelled'; }
      else {
        if (invite.email !== user.email) fail(403, 'Sign in using the invited email address.');
        invite.status = action === 'accept' ? 'accepted' : 'declined';
        if (action === 'accept') { const group = db.groups.find(g => g.id === invite.groupId); if (!group.memberIds.includes(user.id)) group.memberIds.push(user.id); event(group.id, `${user.name} joined ${group.name}`); }
      }
      await save(); return {};
    }
    const expenseRoute = path.match(/^\/groups\/([a-f0-9]+)\/expenses$/);
    if (method === 'POST' && expenseRoute) {
      const group = member(expenseRoute[1], user);
      const description = text(body.description, 'description', 120);
      const cents = amount(body.amount);
      const participants = body.participants;
      if (!Array.isArray(participants) || !participants.length || participants.some(p => !group.memberIds.includes(p))) fail(400, 'Choose group members as participants.');
      if (!group.memberIds.includes(body.payerId)) fail(400, 'Choose a payer in this group.');
      const date = typeof body.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(body.date) ? new Date(body.date) : null;
      if (!date || !Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== body.date) fail(400, 'Enter a valid date (YYYY-MM-DD).');
      const owed = split(cents, participants, body.mode, body.values);
      const splits = participants.map((userId, i) => ({ userId, paid: userId === body.payerId ? cents : 0, owed: owed[i] }));
      if (!participants.includes(body.payerId)) splits.push({ userId: body.payerId, paid: cents, owed: 0 });
      const expense = { id: id(), groupId: group.id, createdBy: user.id, description, cents, currency: group.currency, date: body.date, mode: body.mode || 'equal', splits, createdAt: new Date().toISOString() };
      db.expenses.unshift(expense); event(group.id, `${user.name} added ${description}`); await save(); return expense;
    }
    const settleRoute = path.match(/^\/groups\/([a-f0-9]+)\/settle$/);
    if (method === 'POST' && settleRoute) {
      const group = member(settleRoute[1], user);
      const cents = amount(body.amount);
      const debt = debts(balances(group, db.expenses)).find(d => d.from === user.id && d.to === body.to);
      if (!debt || cents > debt.cents) fail(400, 'Payment exceeds the suggested debt. Refresh your balances.');
      const entry = { id: id(), groupId: group.id, createdBy: user.id, description: 'Settlement', cents, currency: group.currency, date: new Date().toISOString().slice(0, 10), mode: 'payment', splits: [{ userId: user.id, paid: cents, owed: 0 }, { userId: body.to, paid: 0, owed: cents }], createdAt: new Date().toISOString() };
      db.expenses.unshift(entry); event(group.id, `${user.name} recorded a settlement`); await save(); return entry;
    }
    const deleteRoute = path.match(/^\/expenses\/([a-f0-9]+)$/);
    if (method === 'DELETE' && deleteRoute) {
      const expense = db.expenses.find(e => e.id === deleteRoute[1]);
      if (!expense) fail(404, 'Expense not found.');
      const group = member(expense.groupId, user);
      if (expense.createdBy !== user.id && group.ownerId !== user.id) fail(403, 'Only the creator or group owner can delete this entry.');
      db.expenses = db.expenses.filter(e => e !== expense); event(group.id, `${user.name} deleted ${expense.description}`); await save(); return {};
    }
    fail(404, 'Endpoint not found.');
  }
  let queue = Promise.resolve();
  return http.createServer(async (req, res) => {
    res.setHeader('Content-Type', 'application/json'); res.setHeader('Cache-Control', 'no-store'); res.setHeader('X-Content-Type-Options', 'nosniff');
    let size = 0, raw = '';
    try {
      for await (const chunk of req) { size += chunk.length; if (size > 32768) fail(413, 'Request too large.'); raw += chunk; }
      let body; try { body = raw ? JSON.parse(raw) : {}; } catch { fail(400, 'Invalid JSON.'); }
      if (!body || typeof body !== 'object' || Array.isArray(body)) fail(400, 'Invalid request.');
      const operation = queue.then(async () => {
        const before = structuredClone(db);
        try { return await route(req, body); } catch (e) { if (!e.status || e.status >= 500) db = before; throw e; }
      });
      queue = operation.catch(() => {});
      const result = await operation; res.writeHead(200); res.end(JSON.stringify(result));
    } catch (e) { res.writeHead(e.status || 500); res.end(JSON.stringify({ error: e.status ? e.message : 'Server error. Please try again.' })); }
  });
}
if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  const server = await createApp();
  server.requestTimeout = 20000; server.headersTimeout = 10000;
  server.listen(Number(process.env.PORT || 8080), process.env.HOST || '127.0.0.1', () => console.log('SplitLedger API is listening.'));
}
