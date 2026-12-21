// سحب النسخة الحالية من مراجعة Apple فقط (طلب صاحب التطبيق 2026-12-20؛ Google رفضت التحديث أصلاً)
import { asc } from './store-lib.mjs';
const api = asc();
const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
const versions = await api(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&limit=5`);
for (const v of versions.data) console.log('APPLE version', v.attributes.versionString, v.attributes.appStoreState ?? v.attributes.state);
const subs = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=WAITING_FOR_REVIEW,IN_REVIEW,UNRESOLVED_ISSUES`)).data;
console.log('APPLE open submissions', subs.length, subs.map(s => s.attributes.state).join(','));
for (const sub of subs) {
  await api(`reviewSubmissions/${sub.id}`, 'PATCH', { data: { type: 'reviewSubmissions', id: sub.id, attributes: { canceled: true } } });
  console.log('APPLE canceled submission', sub.id);
}
const after = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=WAITING_FOR_REVIEW,IN_REVIEW`)).data;
console.log('APPLE submissions still in review:', after.length);
console.log(after.length ? 'RESULT: INCOMPLETE' : 'RESULT: WITHDRAWN');
process.exit(after.length ? 1 : 0);
