// أدوات مشتركة للدخول على Google Play وApp Store Connect بمفاتيح الأسرار (ما تنطبع المفاتيح أبداً)
import { createPrivateKey, createSign, sign } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { fixKey } from './play-key.mjs';

const b64u = (x) => Buffer.from(x).toString('base64url');

export async function play() {
  const sa = fixKey(process.env.SA || '{}');
  const now = Math.floor(Date.now() / 1000);
  const unsigned = `${b64u(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))}.${b64u(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/androidpublisher', aud: sa.token_uri, iat: now, exp: now + 3000 }))}`;
  const sig = createSign('RSA-SHA256').update(unsigned).sign(sa.private_key, 'base64url');
  const tok = await (await fetch(sa.token_uri, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=${unsigned}.${sig}` })).json();
  if (!tok.access_token) throw new Error('فشل الدخول على Google Play');
  const base = 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications/com.majlisk.app';
  const api = async (path, method = 'GET', data, raw) => {
    const url = path.startsWith('http') ? path : `${base}${path}`;
    const headers = { Authorization: `Bearer ${tok.access_token}` };
    let body;
    if (raw) { headers['Content-Type'] = raw.type; body = raw.bytes; } else if (data) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(data); }
    const r = await fetch(url, { method, headers, body });
    const t = await r.text();
    if (!r.ok) throw new Error(`${method} ${path.replace(base, '')} → ${r.status}: ${t.slice(0, 500)}`);
    return t ? JSON.parse(t) : {};
  };
  api.upload = (path, file, type) => api(`https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/com.majlisk.app${path}?uploadType=media`, 'POST', null, { type, bytes: readFileSync(file) });
  return api;
}

export function asc() {
  const now = Math.floor(Date.now() / 1000);
  const head = b64u(JSON.stringify({ alg: 'ES256', kid: process.env.KEY_ID, typ: 'JWT' }));
  const body = b64u(JSON.stringify({ iss: process.env.ISSUER, iat: now, exp: now + 1200, aud: 'appstoreconnect-v1' }));
  const s = sign('sha256', Buffer.from(`${head}.${body}`), { key: createPrivateKey(readFileSync(process.env.KEY)), dsaEncoding: 'ieee-p1363' });
  const jwt = `${head}.${body}.${b64u(s)}`;
  const api = async (path, method = 'GET', data) => {
    const url = path.startsWith('http') ? path : `https://api.appstoreconnect.apple.com/${path.startsWith('v2/') ? '' : 'v1/'}${path}`;
    const res = await fetch(url, { method, headers: { Authorization: `Bearer ${jwt}`, 'Content-Type': 'application/json' }, body: data ? JSON.stringify(data) : undefined });
    const t = await res.text();
    if (!res.ok) throw new Error(`${method} ${path} → ${res.status}: ${t.slice(0, 3000)}`);
    return t ? JSON.parse(t) : {};
  };
  api.all = async (path) => {
    const out = []; let next = path;
    while (next) { const r = await api(next); out.push(...(r.data ?? [])); next = r.links?.next ?? null; }
    return out;
  };
  return api;
}
