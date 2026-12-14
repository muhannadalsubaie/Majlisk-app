// بلاغات الانهيار من TestFlight (قراءة فقط): آخر الانهيارات وسجلاتها
import { createPrivateKey, sign } from 'node:crypto';
import { readFileSync } from 'node:fs';
const b64u = (x) => Buffer.from(x).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const head = b64u(JSON.stringify({ alg: 'ES256', kid: process.env.KEY_ID, typ: 'JWT' }));
const body = b64u(JSON.stringify({ iss: process.env.ISSUER, iat: now, exp: now + 900, aud: 'appstoreconnect-v1' }));
const sig = sign('sha256', Buffer.from(`${head}.${body}`), { key: createPrivateKey(readFileSync(process.env.KEY)), dsaEncoding: 'ieee-p1363' });
const jwt = `${head}.${body}.${b64u(sig)}`;
const api = async (path) => {
  const res = await fetch(`https://api.appstoreconnect.apple.com/v1/${path}`, { headers: { Authorization: `Bearer ${jwt}` } });
  const t = await res.text();
  if (!res.ok) throw new Error(`${path} → ${res.status}: ${t.slice(0, 400)}`);
  return JSON.parse(t);
};
const apps = await api('apps?filter[bundleId]=com.majlisk.app');
const app = apps.data[0];
const subs = await api(`apps/${app.id}/betaFeedbackCrashSubmissions?sort=-createdDate&limit=8`);
console.log('crash submissions:', subs.data.length);
let n = 0;
for (const c of subs.data) {
  const a = c.attributes;
  console.log(`\n=== ${a.createdDate} · ${a.deviceModel} · iOS ${a.osVersion} · comment: ${a.comment ?? ''}`);
  if (n++ >= 4) continue;
  try {
    const log = await api(`betaFeedbackCrashSubmissions/${c.id}/crashLog`);
    const t = log.data?.attributes?.logText ?? '';
    const lines = t.split('\n');
    // الرأس ونوع الاستثناء وخيط الانهيار
    const crashed = lines.findIndex((l) => /Crashed:|Triggered by Thread|Exception Type/.test(l));
    console.log(lines.slice(0, 40).join('\n'));
    if (crashed > 40) console.log('...\n' + lines.slice(crashed - 5, crashed + 60).join('\n'));
    const th = lines.findIndex((l) => /^Thread \d+ Crashed/.test(l));
    if (th > 0) console.log('--- crashed thread ---\n' + lines.slice(th, th + 45).join('\n'));
  } catch (e) { console.log('no log:', e.message.slice(0, 200)); }
}
