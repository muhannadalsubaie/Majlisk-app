// نشر نسخة آبل اللي انقبلت وتنتظر النشر (بأمر صريح من صاحب التطبيق). RELEASE = رقم النسخة بالضبط
import { asc } from './store-lib.mjs';
const VER = process.env.RELEASE;
if (!VER) throw new Error('حدد رقم النسخة');
const api = asc();
const app = (await api('apps?filter[bundleId]=com.majlisk.app')).data[0];
const find = async () => (await api.all(`apps/${app.id}/appStoreVersions?filter[platform]=IOS&filter[versionString]=${VER}`))[0];
const ver = await find();
const state = ver?.attributes.appStoreState;
console.log(`- ${VER}: ${state}`);
if (state !== 'PENDING_DEVELOPER_RELEASE') throw new Error(`${VER} ما تنتظر النشر، ما سويت شي`);
await api('appStoreVersionReleaseRequests', 'POST', { data: { type: 'appStoreVersionReleaseRequests', relationships: { appStoreVersion: { data: { type: 'appStoreVersions', id: ver.id } } } } });
console.log('- ✅ انطلب النشر');
await new Promise((r) => setTimeout(r, 10000));
console.log(`- ${VER}: ${(await find())?.attributes.appStoreState}`);
