// يشيل مجموعات جوجل من كل مسارات الاختبار (الداخلي والمغلق والمفتوح)، عشان المختبرين يرجعون للنسخة العامة.
// MODE=read يقرأ بس. MODE=remove يشيلها ويحفظ. الأسماء ما تنطبع (المستودع عام): العدد بس.
import { createSign } from 'node:crypto';
import { fixKey } from './play-key.mjs';
const sa = fixKey(process.env.SA || '{}');
const MODE = process.env.MODE === 'remove' ? 'off' : 'read';
const b64u = (x) => Buffer.from(x).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const unsigned = `${b64u(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))}.${b64u(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/androidpublisher', aud: sa.token_uri, iat: now, exp: now + 600 }))}`;
const sig = createSign('RSA-SHA256').update(unsigned).sign(sa.private_key, 'base64url');
const tok = await (await fetch(sa.token_uri, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=${unsigned}.${sig}` })).json();
const base = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications/com.majlisk.app';
const api = async (path, method = 'GET', body) => {
  const r = await fetch(`${base}${path}`, { method, headers: { Authorization: `Bearer ${tok.access_token}`, 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined });
  const t = await r.text();
  if (!r.ok) throw new Error(`${method} ${path.replace(/edits\/[^/:]+/, 'edits/…')} → ${r.status}: ${t.slice(0, 300)}`);
  return t ? JSON.parse(t) : {};
};
const show = async (id, title) => {
  console.log(`### ${title}`);
  const tracks = (await api(`/edits/${id}/tracks`)).tracks ?? [];
  const out = [];
  for (const t of tracks) {
    const rel = (t.releases ?? []).map((r) => `${r.status} [${(r.versionCodes ?? []).join(',')}]`).join(' | ') || '—';
    let groups = 0;
    if (t.track !== 'production') groups = ((await api(`/edits/${id}/testers/${encodeURIComponent(t.track)}`).catch(() => ({}))).googleGroups ?? []).length;
    console.log(`- ${t.track}: ${rel}${t.track === 'production' ? '' : ` — مجموعات المختبرين: ${groups}`}`);
    out.push({ track: t.track, groups });
  }
  return out;
};
const edit = await api('/edits', 'POST');
let saved = false;
try {
  const before = await show(edit.id, 'قبل');
  if (MODE === 'off') {
    for (const t of before) if (t.track !== 'production' && t.groups > 0) {
      await api(`/edits/${edit.id}/testers/${encodeURIComponent(t.track)}`, 'PUT', { googleGroups: [] });
      console.log(`✓ ${t.track}: انشالت المجموعات`);
    }
    await api(`/edits/${edit.id}:commit`, 'POST');
    saved = true;
    console.log('### ✅ انحفظ');
  }
} catch (e) {
  console.log(`### ❌ ${e.message}`);
  process.exitCode = 1;
} finally {
  if (!saved) await api(`/edits/${edit.id}`, 'DELETE').catch(() => {});
}
if (saved) { const e2 = await api('/edits', 'POST'); try { await show(e2.id, 'بعد'); } finally { await api(`/edits/${e2.id}`, 'DELETE').catch(() => {}); } }
