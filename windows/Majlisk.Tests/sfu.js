// خدمة صوت وهمية للفحص: متصفح حقيقي (WebRTC) يقلّد Cloudflare Realtime، بنفس طلبات الخادم
const http = require('http'); const { chromium } = require('playwright'); const PORT = +process.argv[2] || 8791;
(async () => {
  const b = await chromium.launch({ args: ['--disable-features=WebRtcHideLocalIpsWithMdns', '--autoplay-policy=no-user-gesture-required', '--allow-loopback-in-peer-connection'] }); const page = await b.newPage();
  page.on('console', (m) => console.log('[page]', m.text())); await page.goto('about:blank');
  await page.evaluate((st) => { window.STOP = st; window.DUMP = st; }, process.argv[3] === 'stop'); await page.evaluate(() => {
    const S = {}; let n = 0; const ctx = new AudioContext(); const sink = ctx.createGain(); sink.gain.value = 0; sink.connect(ctx.destination); window.S = S; const expecting = {}; const lev = {};
    const gather = (pc) => new Promise((r) => { if (pc.iceGatheringState === 'complete') return r(); pc.onicegatheringstatechange = () => pc.iceGatheringState === 'complete' && r(); setTimeout(r, 1500); });
    const tone = (f) => { const o = ctx.createOscillator(); o.frequency.value = f; const g = ctx.createGain(); g.gain.value = .3; const d = ctx.createMediaStreamDestination(); o.connect(g).connect(d); o.start(); return d.stream.getAudioTracks()[0]; };
    const answer = async (pc, offer) => { await pc.setRemoteDescription(offer); await pc.setLocalDescription(await pc.createAnswer()); await gather(pc); return pc.localDescription.toJSON(); };
    window.op = async (q) => {
      if (q.op === 'session') { const id = 's' + ++n; const pc = S[id] = new RTCPeerConnection({ bundlePolicy: 'max-bundle' }); pc.onconnectionstatechange = () => console.log(id, pc.connectionState); pc.ontrack = (e) => { const a = new Audio(); a.srcObject = new MediaStream([e.track]); a.muted = true; a.play().catch(() => {}); const an = ctx.createAnalyser(); an.fftSize = 2048; ctx.createMediaStreamSource(a.srcObject).connect(an).connect(sink); const v = new Float32Array(2048); const L = (lev[id] ??= {}); setInterval(() => { an.getFloatTimeDomainData(v); L[e.transceiver.mid] = Math.max((L[e.transceiver.mid] || 0) * .97, Math.sqrt(v.reduce((x, y) => x + y * y, 0) / 2048)); }, 40); }; return { sessionId: id, answer: await answer(pc, q.offer) }; }
      const pc = S[q.sessionId]; if (q.op === 'leave') return { ok: true }; if (!pc) throw new Error('bad-session');
      if (['publish', 'pull'].includes(q.op) && pc.signalingState !== 'stable') throw new Error('expecting a remote answer');
      if (q.op === 'publish') return { sessionId: q.sessionId, answer: await answer(pc, q.offer) };
      if (q.op === 'pull') { const t = pc.addTransceiver(tone(300 + 200 * Object.keys(expecting).length), { direction: 'sendonly' }); expecting[q.uid + q.sessionId] = 1; await pc.setLocalDescription(await pc.createOffer()); await gather(pc); return { tracks: [{ mid: t.mid }], requiresImmediateRenegotiation: true, sessionDescription: pc.localDescription.toJSON() }; }
      if (q.op === 'renegotiate') { if (window.DUMP) console.log('OFFER', pc.localDescription.sdp, 'ANSWER', q.answer.sdp); await pc.setRemoteDescription(q.answer); return {}; }
      if (q.op === 'close') { for (const m of q.mids) { const t = pc.getTransceivers().find((x) => x.mid === m); if (t) { if (window.STOP) t.stop(); else { await t.sender.replaceTrack(null); t.direction = 'inactive'; } } } return { ok: true }; }
      return { ok: true };
    };
    window.stats = async () => { const o = {}; for (const id in S) { const r = { state: S[id].connectionState, in: [], out: [] }; (await S[id].getStats()).forEach((x) => { if (x.type === 'inbound-rtp') r.in.push([x.mid, x.packetsReceived, +((lev[id] || {})[x.mid] || 0).toFixed(3), x.packetsLost]); if (x.type === 'outbound-rtp') r.out.push([x.mid, x.packetsSent]); }); o[id] = r; } return o; };
  });
  http.createServer((req, res) => { let d = ''; req.on('data', (c) => (d += c)); req.on('end', async () => { res.setHeader('content-type', 'application/json'); try { const out = req.url === '/stats' ? await page.evaluate(() => stats()) : await page.evaluate((q) => op(q), JSON.parse(d)); if (req.url !== '/stats') console.log(JSON.parse(d).op, 'ok'); res.end(JSON.stringify(out)); } catch (e) { const m = e.message.split('\n')[0]; console.log(JSON.parse(d || '{}').op, 'FAIL', m); res.statusCode = 400; res.end(JSON.stringify({ error: m.slice(0, 200) })); } }); }).listen(PORT, '127.0.0.1', () => console.log('ready'));
})();
