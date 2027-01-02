// محرك الصوت في متصفح حقيقي بمايك وهمي (بدل WebView2 في ويندوز): الأوامر من stdin والردود على stdout
const { chromium } = require('playwright'); const html = require('fs').readFileSync(process.argv[2], 'utf8');
(async () => {
  const b = await chromium.launch({ args: ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', '--disable-features=WebRtcHideLocalIpsWithMdns', '--autoplay-policy=no-user-gesture-required', '--allow-loopback-in-peer-connection'] }); const c = await b.newContext(); const p = await c.newPage();
  await p.exposeFunction('send0', (s) => console.log(s)); await p.addInitScript(() => { window.send = (o) => send0(JSON.stringify(o)); }); p.on('pageerror', (e) => console.error(e.message)); p.on('console', (m) => console.error(m.text()));
  await p.route('https://voice.majlisk.app/', (r) => r.fulfill({ contentType: 'text/html', body: html })); await p.goto('https://voice.majlisk.app/'); console.log('ready');
  let buf = ''; process.stdin.on('data', (d) => { buf += d; let i; while ((i = buf.indexOf('\n')) >= 0) { const l = buf.slice(0, i); buf = buf.slice(i + 1); if (l === 'levels') p.evaluate(() => levels()).then((x) => console.log('L' + JSON.stringify(x))); else p.evaluate((q) => { take(q); }, JSON.parse(l)); } }); process.stdin.on('end', () => process.exit());
})();
