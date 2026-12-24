// قراءة فقط: يطبع حالة صفحتي المتجرين (Google Play وApp Store) — ما يغيّر شي
import { play, asc } from './store-lib.mjs';
const log = (...a) => console.log(...a);
const short = (s, n = 70) => (s ?? '').replace(/\s+/g, ' ').slice(0, n);

if (process.env.SA) {
  log('## Google Play');
  try {
    const api = await play();
    const edit = await api('/edits', 'POST');
    const e = `/edits/${edit.id}`;
    const d = await api(`${e}/details`);
    log(`- details: lang=${d.defaultLanguage} email=${d.contactEmail ? 'موجود' : '—'} web=${d.contactWebsite ?? '—'} phone=${d.contactPhone ? 'موجود' : '—'}`);
    for (const l of (await api(`${e}/listings`)).listings ?? []) {
      log(`- listing ${l.language}: title="${l.title}" short="${short(l.shortDescription)}" full=${(l.fullDescription ?? '').length}ch`);
      for (const t of ['icon', 'featureGraphic', 'phoneScreenshots', 'sevenInchScreenshots', 'tenInchScreenshots']) {
        const imgs = (await api(`${e}/listings/${l.language}/${t}`)).images ?? [];
        log(`  - ${t}: ${imgs.length}`);
      }
    }
    for (const t of (await api(`${e}/tracks`)).tracks ?? []) log(`- track ${t.track}: ${(t.releases ?? []).map((r) => `${r.status} ${r.name ?? ''} [${(r.versionCodes ?? []).join(',')}]`).join(' | ') || '—'}`);
    try { const c = await api(`${e}/countryAvailability/production`); log(`- production countries: ${(c.countries ?? []).length} restOfWorld=${c.restOfWorld}`); } catch (x) { log(`- production countries: ${x.message.slice(0, 160)}`); }
    await api(e, 'DELETE');
  } catch (x) { log(`- ❌ ${x.message}`); }
}

if (process.env.KEY) {
  log('\n## App Store');
  try {
    const api = asc();
    const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
    log(`- app ${app.id}: primaryLocale=${app.attributes.primaryLocale} contentRights=${app.attributes.contentRightsDeclaration ?? '—'} name="${app.attributes.name}"`);
    for (const inf of await api.all(`apps/${app.id}/appInfos?include=primaryCategory,secondaryCategory`)) {
      const r = inf.relationships;
      log(`- appInfo ${inf.attributes.appStoreState ?? inf.attributes.state}: cat=${r.primaryCategory?.data?.id ?? '—'} / ${r.secondaryCategory?.data?.id ?? '—'}`);
      for (const l of await api.all(`appInfos/${inf.id}/appInfoLocalizations`)) log(`  - ${l.attributes.locale}: name="${l.attributes.name}" sub="${l.attributes.subtitle ?? ''}" privacy=${l.attributes.privacyPolicyUrl ?? '—'}`);
      try { const ar = (await api(`appInfos/${inf.id}/ageRatingDeclaration`)).data; log(`  - age: ${JSON.stringify(ar.attributes)}`); } catch (x) { log(`  - age: ${x.message.slice(0, 120)}`); }
    }
    for (const x of (await api(`reviewSubmissions?filter[app]=${app.id}&filter[platform]=IOS&limit=5&include=items`)).data) log(`- submission ${x.id.slice(0, 8)}: ${x.attributes.state} submitted=${x.attributes.submittedDate}`);
    for (const v of await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&limit=5`)) {
      log(`- version ${v.attributes.versionString}: ${v.attributes.appStoreState}/${v.attributes.appVersionState ?? '—'} release=${v.attributes.releaseType} copyright=${v.attributes.copyright ?? '—'}`);
      try { const b = await api(`appStoreVersions/${v.id}/build`); log(`  - build: ${b.data ? b.data.attributes.version : '—'}`); } catch {}
      try { const rd = await api(`appStoreVersions/${v.id}/appStoreReviewDetail`); const a = rd.data?.attributes ?? {}; log(`  - review: name=${a.contactFirstName ? 'موجود' : '—'} phone=${a.contactPhone ? 'موجود' : '—'} email=${a.contactEmail ? 'موجود' : '—'} demo=${a.demoAccountRequired} notes=${(a.notes ?? '').length}ch`); } catch (x) { log(`  - review: —`); }
      for (const l of await api.all(`appStoreVersions/${v.id}/appStoreVersionLocalizations`)) {
        const a = l.attributes;
        log(`  - ${a.locale}: desc=${(a.description ?? '').length}ch kw=${(a.keywords ?? '').length}ch promo=${(a.promotionalText ?? '').length}ch new=${(a.whatsNew ?? '').length}ch support=${a.supportUrl ?? '—'} market=${a.marketingUrl ?? '—'}`);
        for (const s of await api.all(`appStoreVersionLocalizations/${l.id}/appScreenshotSets`)) {
          const n = (await api.all(`appScreenshotSets/${s.id}/appScreenshots`)).length;
          log(`    - ${s.attributes.screenshotDisplayType}: ${n}`);
        }
      }
    }
    // لكل منتج: حالته، والبلدان المتاح فيها (هل فيها السعودية)، وهل له سعر
    const terr = async (path) => { try { const t = await api.all(path); return `${t.length} بلد، السعودية: ${t.some((x) => x.id === 'SAU') ? 'نعم' : 'لا'}`; } catch (x) { return `؟ ${x.message.slice(0, 80)}`; } };
    for (const i of await api.all(`apps/${app.id}/inAppPurchasesV2?limit=200`)) {
      log(`- iap ${i.attributes.productId}: ${i.attributes.state} type=${i.attributes.inAppPurchaseType}`);
      try { const av = await api(`inAppPurchasesV2/${i.id}/inAppPurchaseAvailability`); log(`  - التوفر: ${av.data ? `جديدة=${av.data.attributes.availableInNewTerritories} · ${await terr(`inAppPurchaseAvailabilities/${av.data.id}/availableTerritories?limit=200`)}` : 'ما فيه (مو متاح للبيع)'}`); } catch (x) { log(`  - التوفر: ${x.message.slice(0, 100)}`); }
      try { const ps = await api(`inAppPurchasesV2/${i.id}/iapPriceSchedule?include=manualPrices`); log(`  - السعر: ${ps.data ? `أسعار=${(ps.included ?? []).length}` : 'ما فيه'}`); } catch (x) { log(`  - السعر: ${x.message.slice(0, 100)}`); }
    }
    for (const g of await api.all(`apps/${app.id}/subscriptionGroups?limit=50`)) for (const su of await api.all(`subscriptionGroups/${g.id}/subscriptions?limit=50`)) {
      log(`- sub ${su.attributes.productId}: ${su.attributes.state}`);
      try { const av = await api(`subscriptions/${su.id}/subscriptionAvailability`); log(`  - التوفر: ${av.data ? `جديدة=${av.data.attributes.availableInNewTerritories} · ${await terr(`subscriptionAvailabilities/${av.data.id}/availableTerritories?limit=200`)}` : 'ما فيه (مو متاح للبيع)'}`); } catch (x) { log(`  - التوفر: ${x.message.slice(0, 100)}`); }
      try { const pr = await api.all(`subscriptions/${su.id}/prices?limit=200`); log(`  - الأسعار: ${pr.length}`); } catch (x) { log(`  - الأسعار: ${x.message.slice(0, 100)}`); }
    }
    try { const t = await api.all(`apps/${app.id}/availableTerritories?limit=200`); log(`- التطبيق متاح في: ${t.length} بلد، السعودية: ${t.some((x) => x.id === 'SAU') ? 'نعم' : 'لا'}`); } catch (x) { log(`- بلدان التطبيق: ${x.message.slice(0, 100)}`); }
    const builds = (await api(`builds?filter[app]=${app.id}&sort=-uploadedDate&limit=3`)).data;
    for (const b of builds) log(`- build ${b.attributes.version}: ${b.attributes.processingState} ${b.attributes.uploadedDate}`);
    try { const p = await api(`apps/${app.id}/appPriceSchedule?include=manualPrices`); log(`- price schedule: ${p.data ? 'موجود' : '—'} prices=${(p.included ?? []).length}`); } catch (x) { log(`- price schedule: ${x.message.slice(0, 120)}`); }
    try { const av = await api(`apps/${app.id}/appAvailabilityV2`); log(`- availability: ${av.data ? JSON.stringify(av.data.attributes) : '—'}`); } catch (x) { log(`- availability: ${x.message.slice(0, 120)}`); }
  } catch (x) { log(`- ❌ ${x.message}`); }
}
