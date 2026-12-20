// سحب النسخة الحالية من مراجعة Apple وGoogle Play (طلب صاحب التطبيق 2026-12-20)
// Apple: إلغاء طلب المراجعة المفتوح. Google: إلغاء التغييرات اللي في المراجعة بدون نشر أي شي جديد.
import { asc, play } from './store-lib.mjs';

let failed = false;

// --- Apple ---
try {
  const api = asc();
  const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
  const versions = await api(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&limit=5`);
  for (const v of versions.data) console.log('APPLE version', v.attributes.versionString, v.attributes.appStoreState ?? v.attributes.state);
  const subs = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=WAITING_FOR_REVIEW,IN_REVIEW,UNRESOLVED_ISSUES,READY_FOR_REVIEW`)).data;
  console.log('APPLE open submissions', subs.length, subs.map(s => s.attributes.state).join(','));
  for (const sub of subs) {
    if (sub.attributes.state === 'READY_FOR_REVIEW') { console.log('APPLE draft submission left as-is', sub.id); continue; }
    await api(`reviewSubmissions/${sub.id}`, 'PATCH', { data: { type: 'reviewSubmissions', id: sub.id, attributes: { canceled: true } } });
    console.log('APPLE canceled submission', sub.id);
  }
  const after = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=WAITING_FOR_REVIEW,IN_REVIEW`)).data;
  console.log('APPLE submissions still in review:', after.length);
  if (after.length) failed = true;
} catch (e) { failed = true; console.log('APPLE ERROR', e.message); }

// --- Google Play ---
try {
  const api = await play();
  const edit = await api('/edits', 'POST');
  const e = `/edits/${edit.id}`;
  const prod = await api(`${e}/tracks/production`);
  console.log('PLAY production releases', JSON.stringify((prod.releases ?? []).map(r => ({ name: r.name, codes: r.versionCodes, status: r.status }))));
  // تعديل فاضي + إلغاء ما في المراجعة: يسحب النسخة المعلّقة بدون ما ينشر شي
  try {
    await api(`${e}:commit?changesInReviewBehavior=CANCEL_IN_REVIEW_AND_SUBMIT`, 'POST');
    console.log('PLAY committed empty edit with CANCEL_IN_REVIEW_AND_SUBMIT');
  } catch (err) {
    console.log('PLAY empty commit failed:', err.message.slice(0, 400));
    await api(e, 'DELETE').catch(() => {});
    // بديل: إرجاع مسار الإنتاج لأقدم نسخة موجودة فيه (المنشورة) وإلغاء المعلّقة
    const rels = (prod.releases ?? []).filter(r => (r.versionCodes ?? []).length);
    if (rels.length < 2) throw new Error('ما قدرت أميّز النسخة المنشورة من المعلّقة في مسار الإنتاج');
    const live = rels.reduce((a, b) => Math.max(...a.versionCodes.map(Number)) < Math.max(...b.versionCodes.map(Number)) ? a : b);
    const edit2 = await api('/edits', 'POST');
    const e2 = `/edits/${edit2.id}`;
    await api(`${e2}/tracks/production`, 'PUT', { track: 'production', releases: [{ name: live.name, versionCodes: live.versionCodes, status: 'completed', releaseNotes: live.releaseNotes ?? [] }] });
    await api(`${e2}:commit?changesInReviewBehavior=CANCEL_IN_REVIEW_AND_SUBMIT`, 'POST');
    console.log('PLAY rolled production track back to', live.name, live.versionCodes);
  }
} catch (e) { failed = true; console.log('PLAY ERROR', e.message); }

console.log(failed ? 'RESULT: INCOMPLETE' : 'RESULT: WITHDRAWN');
process.exit(failed ? 1 : 0);
