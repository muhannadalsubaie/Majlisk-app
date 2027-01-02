using System.Collections.Concurrent;
using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>الاتصال الصوتي في محرك Chromium المخفي: البرنامج يرسل له أوامر (Page) وهو يرد. المايك والسماعة وإلغاء الصدى كلها عنده</summary>
public class WebPeer(Action<string> send) : IVoicePeer
{
    static int _ids; readonly ConcurrentDictionary<int, TaskCompletionSource<JsonObject>> _wait = new(); readonly int _me = Interlocked.Increment(ref _ids); bool _closed;
    public event Action<string>? State; public string Connection { get; private set; } = "new";
    /// <summary>رسالة من الصفحة: رد على أمر، أو تغيّر حالة الاتصال</summary>
    public void Receive(string json)
    {
        if (J.Parse(json) is not { } m || m.Int("pc") != _me) return;
        if (m.StrN("state") is { } s) { Connection = s; if (!_closed) State?.Invoke(s); return; }
        if (_wait.TryRemove(m.Int("id"), out var t)) { if (m.StrN("err") is { } e) t.TrySetException(m.Bool("mic") ? new NoMicException(e) : new Exception(e)); else t.TrySetResult(m); }
    }
    /// <summary>المحرك وقف فجأة</summary>
    public void Died() { Connection = "failed"; foreach (var k in _wait.Keys) if (_wait.TryRemove(k, out var t)) t.TrySetException(new Exception("engine")); if (!_closed) State?.Invoke("failed"); }
    async Task<JsonObject> Do(string op, params (string, object?)[] p)
    {
        if (_closed) throw new Exception("closed"); var id = Interlocked.Increment(ref _ids); var t = _wait[id] = new(TaskCreationOptions.RunContinuationsAsynchronously); send(J.Of(p.Prepend(("op", op)).Prepend(("id", id)).Prepend(("pc", _me)).ToArray()).Text());
        if (await Task.WhenAny(t.Task, Task.Delay(15_000)) != t.Task) { _wait.TryRemove(id, out _); throw new Exception("slow-" + op); } return await t.Task;
    }
    static (string, object?)[] Dev() => new (string, object?)[] { ("mic", Name(App.P.Audio.Mics(), Prefs.MicDevice)), ("out", Name(App.P.Audio.Speakers(), Prefs.SpeakerDevice)), ("echo", Prefs.GetBool("echoCancel", true)), ("vol", Prefs.VoiceVolume / 100.0) };
    static string? Name(List<(string id, string name)> l, string? id) => id == null ? null : l.FirstOrDefault(x => x.id == id).name;
    public async Task<string> Start() => (await Do("start", Dev().Append(("stun", Voice.Stun)).ToArray())).Str("sdp");
    public async Task Remote(string type, string sdp) => await Do("remote", ("type", type), ("sdp", sdp));
    public async Task<string> Answer() => (await Do("answer")).Str("sdp");
    public async Task<(string sdp, string mid)> Mic() { var r = await Do("mic", Dev()); return (r.Str("sdp"), r.Str("mid")); }
    public async Task Open(bool on) => await Do("open", Dev().Append(("on", on)).ToArray());
    public async Task Devices() => await Do("devices", Dev()); public void Speaker() { }
    public void Volume() { if (!_closed) App.Run(async () => { try { await Do("volume", Dev()); } catch { } }); }
    public void Close() { if (_closed) return; _closed = true; send(J.Of(("pc", _me), ("id", 0), ("op", "close")).Text()); }

    /// <summary>send(text) يعرّفها المضيف قبلها</summary>
    public const string Page = """
<!doctype html><meta charset="utf-8"><title>voice</title><script>
(() => {
  const P = {};
  const find = async (kind, name) => { if (!name) return null; const l = (await navigator.mediaDevices.enumerateDevices()).filter((d) => d.kind === kind && d.deviceId !== 'default' && d.deviceId !== 'communications'); return (l.find((d) => d.label === name) || l.find((d) => d.label.startsWith(name)) || {}).deviceId || null; };
  const grab = async (q) => {
    try {
      const id = await find('audioinput', q.mic); const base = { noiseSuppression: true, autoGainControl: true, channelCount: 1, ...(id ? { deviceId: { ideal: id } } : {}) };
      // all: يشيل صوت الكمبيوتر كله من المايك (اللعبة والناطق)، مو أصوات اللاعبين بس. المحرك الأقدم يعتبرها «نعم»
      let s = await navigator.mediaDevices.getUserMedia({ audio: { ...base, echoCancellation: q.echo ? { ideal: 'all' } : false } });
      if (q.echo && !s.getAudioTracks()[0].getSettings().echoCancellation) { s.getTracks().forEach((t) => t.stop()); s = await navigator.mediaDevices.getUserMedia({ audio: { ...base, echoCancellation: true } }); }
      return s.getAudioTracks()[0];
    } catch (e) { e.mic = true; throw e; }
  };
  const release = (c) => { if (c.track) { c.track.onended = null; c.track.stop(); c.track = null; } };
  const hold = (c, t) => { release(c); c.track = t; t.onended = async () => { if (c.track !== t) return; try { const n = await grab(c.q); if (c.track !== t) { n.stop(); return; } hold(c, n); await c.tx.sender.replaceTrack(n); } catch { } }; };
  const volume = (c) => { const v = c.q.vol; for (const a of c.outs) { if (v > 1 && !a.gain) { c.ctx ||= new AudioContext(); if (c.sink && c.ctx.setSinkId) c.ctx.setSinkId(c.sink).catch(() => {}); a.gain = c.ctx.createGain(); c.ctx.createMediaStreamSource(a.el.srcObject).connect(a.gain).connect(c.ctx.destination); } if (a.gain) a.gain.gain.value = v > 1 ? v : 0; a.el.muted = v > 1; a.el.volume = Math.min(1, v); } };
  const sink = async (c) => { const id = (await find('audiooutput', c.q.out)) || ''; c.sink = id; for (const a of c.outs) await a.el.setSinkId(id).catch(() => {}); if (c.ctx && c.ctx.setSinkId) await c.ctx.setSinkId(id).catch(() => {}); };
  const ops = {
    async start(c, q) {
      c.q = q; c.outs = []; const pc = c.pc = new RTCPeerConnection({ iceServers: q.stun ? [{ urls: q.stun }] : [], bundlePolicy: 'max-bundle' }); pc.createDataChannel('keep');
      pc.onconnectionstatechange = () => send({ pc: q.pc, state: pc.connectionState });
      pc.ontrack = (e) => { const el = new Audio(); el.srcObject = new MediaStream([e.track]); c.outs = c.outs.filter((a) => { if (a.el.srcObject.getTracks()[0].readyState !== 'ended') return true; a.el.srcObject = null; return false; }); c.outs.push({ el }); if (c.sink) el.setSinkId(c.sink).catch(() => {}); volume(c); el.play().catch(() => {}); };
      sink(c).catch(() => {}); await pc.setLocalDescription(); return { sdp: pc.localDescription.sdp };
    },
    // التوفير: صمت ما ينرسل، وتصحيح للحزم الضايعة (المرسل يمشي على طلب الطرف الثاني)
    async remote(c, q) { const sdp = q.type === 'answer' ? q.sdp.replace(/a=fmtp:(\d+) ([^\r\n]*minptime[^\r\n]*|[^\r\n]*useinbandfec[^\r\n]*)/g, (x, n, v) => 'a=fmtp:' + n + ' ' + v.split(';').filter((y) => !/^(usedtx|useinbandfec|maxaveragebitrate)=/.test(y.trim())).concat('useinbandfec=1', 'usedtx=1', 'maxaveragebitrate=24000').join(';')) : q.sdp; await c.pc.setRemoteDescription({ type: q.type, sdp }); },
    async answer(c) { await c.pc.setLocalDescription(); return { sdp: c.pc.localDescription.sdp }; },
    async mic(c, q) { c.q = { ...c.q, ...q }; hold(c, await grab(q)); c.tx = c.pc.addTransceiver(c.track, { direction: 'sendonly' }); await c.pc.setLocalDescription(); return { sdp: c.pc.localDescription.sdp, mid: c.tx.mid }; },
    async open(c, q) { c.q = { ...c.q, ...q }; c.on = q.on; if (!q.on) { release(c); if (c.tx) await c.tx.sender.replaceTrack(null); return; } const t = await grab(q); if (!c.on) { t.stop(); return; } hold(c, t); await c.tx.sender.replaceTrack(t); },
    async devices(c, q) { c.q = { ...c.q, ...q }; await sink(c); if (c.track) { hold(c, await grab(q)); await c.tx.sender.replaceTrack(c.track); } },
    async volume(c, q) { c.q = { ...c.q, ...q }; volume(c); },
  };
  window.take = async (q) => {
    if (q.op === 'close') { const c = P[q.pc]; delete P[q.pc]; if (c) { release(c); c.pc.onconnectionstatechange = null; c.pc.close(); for (const a of c.outs) a.el.srcObject = null; if (c.ctx) c.ctx.close(); } return; }
    try { const c = q.op === 'start' ? (P[q.pc] = {}) : P[q.pc]; if (!c) throw new Error('closed'); const r = await ops[q.op](c, q); if (P[q.pc] !== c) release(c); send({ pc: q.pc, id: q.id, ...(r || {}) }); }
    catch (e) { send({ pc: q.pc, id: q.id, err: (e.name || 'Error') + ' ' + String(e.message || '').slice(0, 160), mic: !!e.mic }); }
  };
  window.levels = async () => { const o = []; for (const k in P) (await P[k].pc.getStats()).forEach((x) => { if (x.type === 'inbound-rtp') o.push(['in', x.mid, x.packetsReceived, x.packetsLost, x.totalAudioEnergy]); if (x.type === 'outbound-rtp') o.push(['out', x.mid, x.packetsSent]); }); return o; };
})();
</script>
""";
}
