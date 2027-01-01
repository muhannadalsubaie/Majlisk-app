// يعبّي صفحة التطبيق في Google Play وApp Store من store-assets/listing.md وصور فرع screenshots.
// بدون PUBLISH: ما يرسل شي للمراجعة (Google Play يفحص التعديلات بس، وApp Store يبقى "جاهز للإرسال").
// مع PUBLISH=1 («انشر»): Google Play يحفظ الصفحة ويرفع آخر نسخة الاختبار المغلق للإنتاج، وApp Store يرسل النسخة والمشتريات للمراجعة.
import { createHash } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';
import { play, asc } from './store-lib.mjs';

const md = readFileSync('store-assets/listing.md', 'utf8');
const after = (label, from = 0) => { const i = md.indexOf(`**${label}`, from); if (i < 0) throw new Error(`ما لقيت ${label}`); return md.slice(md.indexOf('\n', i) + 1).split('\n')[0].trim(); };
const play0 = md.indexOf('## Google Play');
const en0 = md.indexOf('## English');
const block = (from) => { const a = md.indexOf('\n', from) + 1; return md.slice(a, md.indexOf('\n---', a)).trim(); };
const T = {
  ar: {
    name: after('الاسم'),
    subtitle: after('العنوان الفرعي'),
    promo: after('النص الترويجي'),
    keywords: after('كلمات البحث'),
    short: after('الوصف القصير', play0),
    full: block(md.indexOf('## الوصف الكامل')),
  },
  en: {
    name: after('Name:', en0),
    subtitle: after('Subtitle', en0),
    promo: after('Promotional text', en0),
    keywords: after('Keywords', en0),
    short: after('Short description', en0),
    full: block(md.indexOf('**Full description:**', en0)),
  },
};
const PLAY_LANG = { ar: 'ar', en: 'en-US' };
const ASC_LANG = { ar: 'ar-SA', en: 'en-US' };
const PUBLISH = process.env.PUBLISH === '1';
const NOTES = { ar: 'أول إصدار عام لمجلسك: بلوت ودومينو وجاكارو ولودو وطرنيب وتريكس وكنكان وشايب، مع محادثة صوتية ودعم كامل لقارئ الشاشة.', 'en-US': 'First public release of Majlisk: Baloot, Domino, Jackaroo, Ludo, Tarneeb, Trix, Konkan and Shayeb, with voice chat and full screen reader support.' };
const SITE = 'https://majlisk.app';
// نسخة App Store الحالية (لازم تطابق CFBundleShortVersionString في ios/project.yml)
const VER = '2.0.15';
const WHATS_NEW = { 'ar-SA': "جديد: الشطرنج بحجارة ورقعة جديدة، والحجر يتحرك أول ما تضغط. سرعة الروبوتات من الإعدادات: بطيء أو متوسط أو سريع. قائمة الطاولات: كل لعبة وعدد طاولاتها المفتوحة. البلوت بتصميم جديد مع الهدايا والنار، ومستوى لكل لاعب من مبتدئ إلى نابغة. البطولات: ألعاب أكثر وانتقال أسرع بين المباريات. للمشتركين: إطار للصورة ولون للاسم. وتحسينات لقارئ الشاشة، وإصلاحات عامة.", 'en-US': "New: Chess has a new board and pieces, and moves are instant. Choose the bots' speed in Settings: slow, medium or fast. The tables list shows each game with its open tables. Redesigned Baloot table with gifts and fire, and a level for every player, from Beginner to Genius. Tournaments: more games and faster moves between matches. Subscribers: a picture frame and a name colour. Screen reader improvements and general fixes." };
const limits = { name: 30, subtitle: 30, promo: 170, keywords: 100, short: 80, full: 4000 };
for (const L of Object.values(T)) for (const [k, n] of Object.entries(limits)) if (!L[k] || [...L[k]].length > n) throw new Error(`${k} فاضي أو أطول من ${n}`);
const SHOTS = 'shots/store';
const files = (dir) => readdirSync(`${SHOTS}/${dir}`).filter((f) => f.endsWith('.png')).sort().map((f) => `${SHOTS}/${dir}/${f}`);
const log = (...a) => console.log(...a);
let failed = false;
const step = async (name, fn) => { try { const r = await fn(); log(`- ✅ ${name}${typeof r === 'string' ? `: ${r}` : ''}`); } catch (e) { failed = true; log(`- ❌ ${name}: ${e.message}`); } };

// ───────── Google Play ─────────
if (process.env.ONLY !== 'apple') {
log('## Google Play');
  const api = await play();
  const edit = await api('/edits', 'POST');
  const e = `/edits/${edit.id}`;
  // only=website: يغيّر رابط الموقع بس ويحفظه (ما يلمس النصوص والصور والنسخ ولا App Store)
  if (process.env.ONLY === 'website') {
    await step('الموقع', () => api(`${e}/details`, 'PATCH', { contactWebsite: `${SITE}/` }).then((d) => d.contactWebsite));
    await step('حفظ', () => api(`${e}:commit`, 'POST'));
    process.exit(failed ? 1 : 0);
  }
  // only=play-replace: يحذف صور الجوال والتابلت القديمة ويرفع الجديدة ويحفظ، وما يلمس النصوص ولا النسخ
  if (process.env.ONLY === 'play-replace') {
    for (const [type, dir] of [['phoneScreenshots', 'google-play/phone'], ['sevenInchScreenshots', 'google-play/tablet-7'], ['tenInchScreenshots', 'google-play/tablet-10']]) await step(`صور ${type}`, async () => {
      const path = `${e}/listings/ar/${type}`;
      const list = files(dir);
      if (!list.length || list.length > 8) throw new Error(`عدد الصور ${list.length}`);
      await api(path, 'DELETE');
      for (const f of list) await api.upload(path, f, 'image/png');
      const got = (await api(path)).images ?? [];
      if (got.length !== list.length) throw new Error(`وصل ${got.length}`);
      return `${got.length}`;
    });
    if (!failed) await step('حفظ', () => api(`${e}:commit`, 'POST'));
    process.exit(failed ? 1 : 0);
  }
  // only=play-shots: يضيف الصور الجديدة بس (اللي مو موجودة في الصفحة) بعد الحالية، وما يلمس الحالية ولا النصوص ولا النسخ
  if (process.env.ONLY === 'play-shots') {
    for (const [type, dir] of [['phoneScreenshots', 'google-play/phone'], ['sevenInchScreenshots', 'google-play/tablet-7'], ['tenInchScreenshots', 'google-play/tablet-10']]) await step(`صور ${type}`, async () => {
      const path = `${e}/listings/ar/${type}`;
      const had = (await api(path)).images ?? [];
      const sha = (f) => createHash('sha256').update(readFileSync(f)).digest('hex');
      const list = files(dir).filter((f) => /\/\d+-2\d-[^/]+$/.test(f) && !had.some((x) => x.sha256 === sha(f)));
      if (had.length + list.length > 8) throw new Error(`فيه ${had.length} والجديدة ${list.length} (الحد 8)`);
      for (const f of list) await api.upload(path, f, 'image/png');
      const got = (await api(path)).images ?? [];
      if (got.length !== had.length + list.length || had.some((x, n) => got[n]?.id !== x.id)) throw new Error(`وصل ${got.length}`);
      return `كانت ${had.length} وصارت ${got.length}`;
    });
    if (!failed) await step('حفظ وإرسال للمراجعة', () => api(`${e}:commit`, 'POST'));
    process.exit(failed ? 1 : 0);
  }
  for (const [k, lang] of Object.entries(PLAY_LANG)) await step(`النصوص (${lang})`, () => api(`${e}/listings/${lang}`, 'PUT', { language: lang, title: T[k].name, shortDescription: T[k].short, fullDescription: T[k].full }).then(() => `«${T[k].name}»`));
  await step('الموقع', () => api(`${e}/details`, 'PATCH', { contactWebsite: `${SITE}/` }));
  for (const [type, dir] of [['phoneScreenshots', 'google-play/phone'], ['sevenInchScreenshots', 'google-play/tablet-7'], ['tenInchScreenshots', 'google-play/tablet-10']]) {
    await step(`صور ${type}`, async () => {
      await api(`${e}/listings/ar/${type}`, 'DELETE');
      const list = files(dir);
      for (const f of list) await api.upload(`${e}/listings/ar/${type}`, f, 'image/png');
      return `${list.length}`;
    });
  }
  await step('صورة الواجهة (Feature graphic)', async () => {
    await api(`${e}/listings/ar/featureGraphic`, 'DELETE');
    await api.upload(`${e}/listings/ar/featureGraphic`, `${SHOTS}/google-play/graphics/play-feature-1024x500.png`, 'image/png');
  });
  if (PUBLISH) {
    await step('نسخة الإنتاج', async () => {
      const alpha = await api(`${e}/tracks/alpha`);
      const codes = (alpha.releases ?? []).flatMap((r) => r.versionCodes ?? []).map(Number);
      if (!codes.length) throw new Error('ما فيه نسخة في الاختبار المغلق');
      const vc = String(Math.max(...codes));
      await api(`${e}/tracks/production`, 'PUT', { track: 'production', releases: [{ name: `2.0.${vc}`, versionCodes: [vc], status: 'completed', releaseNotes: Object.entries(NOTES).map(([language, text]) => ({ language, text })) }] });
      return vc;
    });
    await step('حفظ وإرسال للمراجعة', () => api(`${e}:commit`, 'POST'));
  } else {
    // Google Play يرسل أي تعديل محفوظ للمراجعة تلقائياً، فنتأكد إن التعديلات تنقبل (validate) ونخليها للنشر
    await step('فحص التعديلات عند قوقل (بدون حفظ ولا إرسال)', async () => { await api(`${e}:validate`, 'POST'); await api(e, 'DELETE'); return 'تنحفظ مع «انشر»'; });
  }
}

// ───────── App Store ─────────
log('\n## App Store');
const playFailed = failed; failed = false;
if (process.env.ONLY !== 'play') {
  const api = asc();
  const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
  let ver = (await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&filter[appStoreState]=PREPARE_FOR_SUBMISSION,DEVELOPER_REJECTED,REJECTED,METADATA_REJECTED`))[0];
  // REPLACE_REVIEW=1: نسحب النسخة اللي في المراجعة (لو بناء VER جاهز) وتصير قابلة للتعديل، فتنرسل بدالها VER بكل التعديلات
  if (!ver && process.env.REPLACE_REVIEW === '1') await step(`سحب النسخة اللي في المراجعة واستبدالها بـ ${VER}`, async () => {
    // آخر بناء مرفوع لازم يكون جاهز (ما نرسل بناء أقدم بالغلط)
    const ready = (await api(`builds?filter[app]=${app.id}&filter[preReleaseVersion.version]=${VER}&sort=-uploadedDate&limit=1`)).data[0];
    if (!ready || ready.attributes.processingState !== 'VALID') throw new Error(`آخر بناء لـ ${VER} مو جاهز عند آبل للحين — ما سحبت شيء`);
    const subs = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=WAITING_FOR_REVIEW,IN_REVIEW,UNRESOLVED_ISSUES`)).data;
    // نسخة انقبلت وتنتظر النشر: نسحبها (ترجع قابلة للتعديل وتاخذ الرقم الجديد)
    const pending = (await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&filter[appStoreState]=PENDING_DEVELOPER_RELEASE`))[0];
    if (pending) {
      const vs = (await api(`appStoreVersions/${pending.id}/appStoreVersionSubmission`)).data;
      if (!vs) throw new Error(`${pending.attributes.versionString} تنتظر النشر وما لقيت إرسالها`);
      await api(`appStoreVersionSubmissions/${vs.id}`, 'DELETE');
      log(`- سحب ${pending.attributes.versionString} (كانت تنتظر النشر)`);
    }
    if (!subs.length && !pending) return 'ما فيه نسخة في المراجعة';
    for (const sub of subs) await api(`reviewSubmissions/${sub.id}`, 'PATCH', { data: { type: 'reviewSubmissions', id: sub.id, attributes: { canceled: true } } });
    for (let i = 0; i < 40 && !ver; i++) {
      await new Promise((r) => setTimeout(r, 15000));
      ver = (await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&filter[appStoreState]=PREPARE_FOR_SUBMISSION,DEVELOPER_REJECTED,REJECTED,METADATA_REJECTED`))[0];
    }
    if (!ver) throw new Error('انلغى الإرسال بس النسخة ما صارت قابلة للتعديل للحين — أعد التشغيل بعد دقائق');
    return `انسحبت ${ver.attributes.versionString}`;
  });
  // تحديث: النسخة المنشورة ما تتعدل، فننشئ نسخة جديدة برقم VER (آبل تنسخ لها الوصف والصور، وتفتح «معلومات التطبيق» للتعديل)
  if (!ver) await step(`نسخة جديدة ${VER}`, async () => { ver = (await api('appStoreVersions', 'POST', { data: { type: 'appStoreVersions', attributes: { platform: 'IOS', versionString: VER }, relationships: { app: { data: { type: 'apps', id: app.id } } } } })).data; });
  const info = (await api.all(`apps/${app.id}/appInfos`)).find((i) => (i.attributes.appStoreState ?? i.attributes.state) !== 'READY_FOR_SALE');
  await step('حقوق المحتوى', () => api(`apps/${app.id}`, 'PATCH', { data: { type: 'apps', id: app.id, attributes: { contentRightsDeclaration: 'USES_THIRD_PARTY_CONTENT' } } }));
  await step('الفئة: ألعاب ← ورق + لوحية', () => api(`appInfos/${info.id}`, 'PATCH', { data: { type: 'appInfos', id: info.id, relationships: {
    primaryCategory: { data: { type: 'appCategories', id: 'GAMES' } },
    primarySubcategoryOne: { data: { type: 'appCategories', id: 'GAMES_CARD' } },
    primarySubcategoryTwo: { data: { type: 'appCategories', id: 'GAMES_BOARD' } },
  } } }));
  const infoLocs = await api.all(`appInfos/${info.id}/appInfoLocalizations`);
  for (const [k, locale] of Object.entries(ASC_LANG)) await step(`الاسم والعنوان الفرعي والخصوصية (${locale})`, async () => {
    const attributes = { name: T[k].name, subtitle: T[k].subtitle, privacyPolicyUrl: `${SITE}/privacy.html` };
    const cur = infoLocs.find((l) => l.attributes.locale === locale);
    if (cur) await api(`appInfoLocalizations/${cur.id}`, 'PATCH', { data: { type: 'appInfoLocalizations', id: cur.id, attributes } });
    else await api('appInfoLocalizations', 'POST', { data: { type: 'appInfoLocalizations', attributes: { locale, ...attributes }, relationships: { appInfo: { data: { type: 'appInfos', id: info.id } } } } });
    return `«${T[k].name}»`;
  });
  await step('التصنيف العمري', async () => {
    const ar = (await api(`appInfos/${info.id}/ageRatingDeclaration`)).data;
    const none = Object.fromEntries(['alcoholTobaccoOrDrugUseOrReferences', 'contests', 'gamblingSimulated', 'gunsOrOtherWeapons', 'horrorOrFearThemes', 'matureOrSuggestiveThemes', 'medicalOrTreatmentInformation', 'profanityOrCrudeHumor', 'sexualContentGraphicAndNudity', 'sexualContentOrNudity', 'violenceCartoonOrFantasy', 'violenceRealistic', 'violenceRealisticProlongedGraphicOrSadistic'].map((k) => [k, 'NONE']));
    const flags = { advertising: true, ageAssurance: false, gambling: false, healthOrWellnessTopics: false, lootBox: false, messagingAndChat: true, parentalControls: false, socialMedia: false, sharedLocation: false, datingAndRelationships: false, unrestrictedWebAccess: false, userGeneratedContent: true };
    await api(`ageRatingDeclarations/${ar.id}`, 'PATCH', { data: { type: 'ageRatingDeclarations', id: ar.id, attributes: { ...none, ...flags } } });
  });

  if (!ver) { failed = true; log('- ❌ ما فيه نسخة قابلة للتعديل'); }
  else {
    const newest = (await api(`builds?filter[app]=${app.id}&filter[preReleaseVersion.version]=${VER}&sort=-uploadedDate&limit=1`)).data[0];
    const fresh = newest && newest.attributes.processingState === 'VALID';
    if (newest && !fresh) { failed = true; log(`- ❌ آخر بناء (${newest.attributes.version}) للحين يتجهز عند آبل، أعد التشغيل بعد دقائق`); }
    const build = fresh ? newest : null;
    // النشر يدوي: بعد موافقة أبل النسخة تنتظر لين صاحب التطبيق يضغط «نشر» في App Store Connect
    await step(`رقم النسخة ${VER} وحقوق النشر`, () => api(`appStoreVersions/${ver.id}`, 'PATCH', { data: { type: 'appStoreVersions', id: ver.id, attributes: { versionString: VER, copyright: '© 2026 Majlisk', releaseType: process.env.AUTO_RELEASE === '1' ? 'AFTER_APPROVAL' : 'MANUAL' } } }));
    if (!build) { failed = true; log(`- ❌ ما فيه بناء جاهز للنسخة ${VER} (ارفعه من ios.yml وانتظر المعالجة)`); }
    if (build) await step(`ربط البناء ${build.attributes.version}`, async () => {
      if (build.attributes.usesNonExemptEncryption == null) await api(`builds/${build.id}`, 'PATCH', { data: { type: 'builds', id: build.id, attributes: { usesNonExemptEncryption: false } } });
      await api(`appStoreVersions/${ver.id}/relationships/build`, 'PATCH', { data: { type: 'builds', id: build.id } });
    });
    const locs = await api.all(`appStoreVersions/${ver.id}/appStoreVersionLocalizations`);
    const clean = (t) => t.replace(/\p{Extended_Pictographic}\uFE0F?\s?/gu, '');
    for (const [k, locale] of Object.entries(ASC_LANG)) await step(`الوصف وكلمات البحث والنص الترويجي والروابط (${locale})`, async () => {
      // آبل ترفض الرموز التعبيرية في الوصف
      const attributes = { description: clean(T[k].full), keywords: T[k].keywords, promotionalText: T[k].promo, supportUrl: `${SITE}/`, marketingUrl: `${SITE}/` };
      // «وش الجديد» مطلوب في التحديثات (أول نسخة ما تقبله)
      if (VER !== '2.0') attributes.whatsNew = WHATS_NEW[locale] ?? WHATS_NEW['en-US'];
      const cur = locs.find((l) => l.attributes.locale === locale);
      if (cur) await api(`appStoreVersionLocalizations/${cur.id}`, 'PATCH', { data: { type: 'appStoreVersionLocalizations', id: cur.id, attributes } });
      else await api('appStoreVersionLocalizations', 'POST', { data: { type: 'appStoreVersionLocalizations', attributes: { locale, ...attributes }, relationships: { appStoreVersion: { data: { type: 'appStoreVersions', id: ver.id } } } } });
    });
    const loc = locs.find((l) => l.attributes.locale === 'ar-SA');
    const sets = await api.all(`appStoreVersionLocalizations/${loc.id}/appScreenshotSets`);
    for (const [display, dir] of [['APP_IPHONE_67', 'app-store/iphone-6.9'], ['APP_IPAD_PRO_3GEN_129', 'app-store/ipad-13']]) {
      await step(`صور ${display}`, async () => {
        let set = sets.find((s) => s.attributes.screenshotDisplayType === display);
        if (set) for (const s of await api.all(`appScreenshotSets/${set.id}/appScreenshots`)) await api(`appScreenshots/${s.id}`, 'DELETE');
        else set = (await api('appScreenshotSets', 'POST', { data: { type: 'appScreenshotSets', attributes: { screenshotDisplayType: display }, relationships: { appStoreVersionLocalization: { data: { type: 'appStoreVersionLocalizations', id: loc.id } } } } })).data;
        const ids = [];
        for (const f of files(dir)) {
          const bytes = readFileSync(f);
          const name = f.split('/').pop();
          const r = (await api('appScreenshots', 'POST', { data: { type: 'appScreenshots', attributes: { fileName: name, fileSize: bytes.length }, relationships: { appScreenshotSet: { data: { type: 'appScreenshotSets', id: set.id } } } } })).data;
          for (const op of r.attributes.uploadOperations ?? []) {
            const res = await fetch(op.url, { method: op.method, headers: Object.fromEntries((op.requestHeaders ?? []).map((h) => [h.name, h.value])), body: bytes.subarray(op.offset, op.offset + op.length) });
            if (!res.ok) throw new Error(`رفع ${name} → ${res.status}`);
          }
          await api(`appScreenshots/${r.id}`, 'PATCH', { data: { type: 'appScreenshots', id: r.id, attributes: { uploaded: true, sourceFileChecksum: createHash('md5').update(bytes).digest('hex') } } });
          ids.push(r.id);
        }
        await api(`appScreenshotSets/${set.id}/relationships/appScreenshots`, 'PATCH', { data: ids.map((id) => ({ type: 'appScreenshots', id })) });
        return `${ids.length}`;
      });
    }
    await step('ملاحظات وبيانات تواصل المراجعة', async () => {
      const notes = [
        'Majlisk is a multiplayer card and board games app (Baloot, Domino, Jackaroo, Ludo, Tarneeb, Trix, Konkan, Shayeb) with in-table voice and text chat.',
        'Sign in with Apple (or Google) from the first screen; no demo account is needed.',
        'To try a game alone: open any game, create a table and fill the empty seats with robots.',
        'Coins are virtual and cannot be cashed out; there is no real-money gambling.',
        '"Pro" is an optional auto-renewable monthly subscription (pro_monthly). Coin packs and a Pro gift are consumables.',
        'The microphone permission is requested only when the user taps the mic in a table.',
        'Safety: profanity filter, report and block from any player profile, table owners can mute/kick/ban, and we review reports and remove abusive users. Account deletion: Settings > My account (حسابي) > Delete account.',
        `Terms: ${SITE}/terms.html · Privacy: ${SITE}/privacy.html`,
      ].join('\n');
      const cur = (await api(`appStoreVersions/${ver.id}/appStoreReviewDetail`).catch(() => ({}))).data;
      const attributes = { notes, demoAccountRequired: false };
      const c = process.env.CONTACT ? JSON.parse(process.env.CONTACT) : null;
      if (c) Object.assign(attributes, { contactFirstName: c.first, contactLastName: c.last, contactPhone: c.phone, contactEmail: c.email });
      if (cur && !cur.attributes.contactFirstName && !c) throw new Error('ناقص بيانات التواصل للمراجعة (الاسم والجوال والإيميل): تنكتب في App Store Connect ← App Review');
      if (cur) await api(`appStoreReviewDetails/${cur.id}`, 'PATCH', { data: { type: 'appStoreReviewDetails', id: cur.id, attributes } });
      else await api('appStoreReviewDetails', 'POST', { data: { type: 'appStoreReviewDetails', attributes, relationships: { appStoreVersion: { data: { type: 'appStoreVersions', id: ver.id } } } } });
    });
  }

  await step('السعر: مجاني', async () => {
    const pts = await api(`apps/${app.id}/appPricePoints?filter[territory]=USA&limit=200`);
    const free = pts.data.find((p) => Number(p.attributes.customerPrice) === 0);
    if (!free) throw new Error('ما لقيت نقطة السعر المجاني');
    await api('appPriceSchedules', 'POST', {
      data: { type: 'appPriceSchedules', relationships: { app: { data: { type: 'apps', id: app.id } }, baseTerritory: { data: { type: 'territories', id: 'USA' } }, manualPrices: { data: [{ type: 'appPrices', id: '${free}' }] } } },
      included: [{ type: 'appPrices', id: '${free}', attributes: { startDate: null }, relationships: { appPricePoint: { data: { type: 'appPricePoints', id: free.id } } } }],
    });
  });
  await step('التوفر: كل الدول', async () => {
    const cur = await api(`apps/${app.id}/appAvailabilityV2`).catch(() => ({}));
    if (cur.data) return 'موجود من قبل';
    const terr = await api.all('territories?limit=200');
    const ids = terr.map((t) => ({ type: 'territoryAvailabilities', id: `\${t-${t.id}}` }));
    try {
    await api('v2/appAvailabilities', 'POST', {
        data: { type: 'appAvailabilities', attributes: { availableInNewTerritories: true }, relationships: { app: { data: { type: 'apps', id: app.id } }, territoryAvailabilities: { data: ids } } },
        included: terr.map((t) => ({ type: 'territoryAvailabilities', id: `\${t-${t.id}}`, attributes: { available: true }, relationships: { territory: { data: { type: 'territories', id: t.id } } } })),
      });
    } catch (x) { if (/already exists/.test(x.message)) return 'موجود من قبل'; throw x; }
    return `${terr.length} دولة`;
  });
  // الصين تطلب ترخيص ألعاب حكومي ونماذج امتثال خاصة فيها، فالتطبيق ما ينزل هناك
  await step('التوفر: بدون الصين', async () => {
    const av = (await api(`apps/${app.id}/appAvailabilityV2`)).data;
    const list = await api.all(`v2/appAvailabilities/${av.id}/territoryAvailabilities?limit=200&include=territory`);
    const chn = list.find((t) => t.relationships?.territory?.data?.id === 'CHN');
    if (!chn) return 'الصين مو موجودة';
    if (!chn.attributes.available) return 'مشالة من قبل';
    await api(`territoryAvailabilities/${chn.id}`, 'PATCH', { data: { type: 'territoryAvailabilities', id: chn.id, attributes: { available: false } } });
    return 'انشالت الصين';
  });

  // التسهيلات في صفحة المتجر (Accessibility Nutrition Labels): بس اللي يدعمه التطبيق فعلاً —
  // VoiceOver (اللعب كامل بقارئ الشاشة) والواجهة الداكنة. (تكبير النص لين ١٫٦ ضعف بس، وآبل تطلب ٢٠٠٪، فما نعلنه)
  // ما يوقف الإرسال لو فشل
  try {
    const have = await api.all(`apps/${app.id}/accessibilityDeclarations?limit=50`).catch(() => []);
    for (const deviceFamily of ['IPHONE', 'IPAD']) {
      const attrs = { supportsVoiceover: true, supportsDarkInterface: true };
      const mine = have.filter((d) => d.attributes.deviceFamily === deviceFamily);
      const pub = mine.find((d) => d.attributes.state === 'PUBLISHED');
      if (pub && pub.attributes.supportsVoiceover && pub.attributes.supportsDarkInterface) { log(`- ✅ التسهيلات (${deviceFamily}): موجودة من قبل`); continue; }
      let d = mine.find((x) => x.attributes.state === 'DRAFT');
      if (d) await api(`accessibilityDeclarations/${d.id}`, 'PATCH', { data: { type: 'accessibilityDeclarations', id: d.id, attributes: attrs } });
      else d = (await api('accessibilityDeclarations', 'POST', { data: { type: 'accessibilityDeclarations', attributes: { deviceFamily, ...attrs }, relationships: { app: { data: { type: 'apps', id: app.id } } } } })).data;
      await api(`accessibilityDeclarations/${d.id}`, 'PATCH', { data: { type: 'accessibilityDeclarations', id: d.id, attributes: { publish: true } } });
      log(`- ✅ التسهيلات (${deviceFamily}): VoiceOver والواجهة الداكنة`);
    }
  } catch (e) { log(`- ⚠️ التسهيلات: ${e.message.slice(0, 300)}`); }

  if (PUBLISH && !failed) await step('إرسال النسخة والمشتريات للمراجعة', async () => {
    const ver = (await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&filter[appStoreState]=PREPARE_FOR_SUBMISSION,DEVELOPER_REJECTED,REJECTED,METADATA_REJECTED`))[0];
    if (!ver) throw new Error('ما فيه نسخة جاهزة');
    const open = (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&filter[state]=READY_FOR_REVIEW`)).data[0];
    const sub = open ?? (await api('reviewSubmissions', 'POST', { data: { type: 'reviewSubmissions', attributes: { platform: 'IOS' }, relationships: { app: { data: { type: 'apps', id: app.id } } } } })).data;
    await api('reviewSubmissionItems', 'POST', { data: { type: 'reviewSubmissionItems', relationships: { reviewSubmission: { data: { type: 'reviewSubmissions', id: sub.id } }, appStoreVersion: { data: { type: 'appStoreVersions', id: ver.id } } } } });
    const extra = [];
    for (const iap of await api.all(`apps/${app.id}/inAppPurchasesV2?limit=200`)) {
      if (iap.attributes.state !== 'READY_TO_SUBMIT') continue;
      await api('inAppPurchaseSubmissions', 'POST', { data: { type: 'inAppPurchaseSubmissions', relationships: { inAppPurchaseV2: { data: { type: 'inAppPurchases', id: iap.id } } } } }).then(() => extra.push(iap.attributes.productId)).catch((x) => log(`  - ${iap.attributes.productId}: ${x.message.slice(0, 200)}`));
    }
    for (const g of await api.all(`apps/${app.id}/subscriptionGroups?limit=50`)) for (const su of await api.all(`subscriptionGroups/${g.id}/subscriptions?limit=50`)) {
      if (su.attributes.state !== 'READY_TO_SUBMIT') continue;
      await api('subscriptionSubmissions', 'POST', { data: { type: 'subscriptionSubmissions', relationships: { subscription: { data: { type: 'subscriptions', id: su.id } } } } }).then(() => extra.push(su.attributes.productId)).catch((x) => log(`  - ${su.attributes.productId}: ${x.message.slice(0, 200)}`));
    }
    await api(`reviewSubmissions/${sub.id}`, 'PATCH', { data: { type: 'reviewSubmissions', id: sub.id, attributes: { submitted: true } } });
    return `النسخة ${VER} + ${extra.join('، ') || 'بدون مشتريات'}`;
  });
}
if (failed || playFailed) process.exit(1);
