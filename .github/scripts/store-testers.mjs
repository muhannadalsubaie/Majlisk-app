// حالة المختبرين والنسخ التجريبية في المتجرين (قراءة فقط، أعداد بدون أسماء)
import { play, asc } from './store-lib.mjs';
const api = asc();
const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
console.log('## TestFlight');
for (const g of (await api.all(`apps/${app.id}/betaGroups`))) {
  const a = g.attributes;
  let n = '?'; try { n = (await api.all(`betaGroups/${g.id}/betaTesters`)).length; } catch {}
  let bs = []; try { bs = (await api.all(`betaGroups/${g.id}/builds`)).filter((b) => !b.attributes.expired).map((b) => b.attributes.version); } catch {}
  console.log(`- group ${a.isInternalGroup ? 'internal' : 'external'} link=${a.publicLinkEnabled ?? false} testers=${n} live builds=${bs.length} [${bs.slice(0, 60).join(',')}]`);
}
const live = (await api.all(`builds?filter[app]=${app.id}&filter[expired]=false`));
console.log(`- كل البناءات غير المنتهية: ${live.length}: ${live.map((b) => b.attributes.version).join(',')}`);
console.log('## Google Play');
try {
  const p = await play();
  const e = `/edits/${(await p('/edits', 'POST')).id}`;
  const t = await p(`${e}/tracks`);
  for (const x of t.tracks ?? []) console.log(`- ${x.track}: ${(x.releases ?? []).map((r) => `${r.status} ${(r.versionCodes ?? []).join('/')}${r.userFraction ? ` ${r.userFraction}` : ''}`).join(' | ') || 'فاضي'}`);
  await p(e, 'DELETE').catch(() => {});
} catch (x) { console.log('play:', String(x.message).slice(0, 300)); }
