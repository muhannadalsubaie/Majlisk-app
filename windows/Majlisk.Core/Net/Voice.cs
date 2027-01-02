using System.Collections.Concurrent;
using System.Net;
using System.Text.Json.Nodes;
using Concentus;
using Concentus.Enums;
using SIPSorcery.Net;
using SIPSorceryMedia.Abstractions;
namespace Majlisk;

/// <summary>المحادثة الصوتية: نفس طريقة الجوال (Cloudflare Realtime). تدخل تسمع بس، والمايك يفتح لما تفتحه بنفسك</summary>
public static class Voice
{
    public static bool Joined, Muted = true, Busy, Reconnecting; public static HashSet<string> Talking = new();
    static readonly SemaphoreSlim Lock = new(1, 1);
    static string? _table, _sid; static VoicePc? _pc; static MediaStreamTrack? _track; static uint _ts; static bool _mic, _wanted, _leaving, _rejoining, _banned, _recovered, _openAfter, _lostSaid; static int _auto, _pullTries, _missing; static long _lastPull;
    static List<VoiceMember> _members = new(); static readonly ConcurrentDictionary<string, string> Pulled = new(); static string Me => Auth.Uid ?? "";
    static VoiceMix? _mix;
    static Task<JsonObject> Req(string op, params (string, object?)[] p) => Api.Post($"/tables/{_table}/voice", p.Prepend(("op", op)).ToArray());
    static JsonObject Desc(string type, string sdp) => J.Of(("type", type), ("sdp", sdp));
    static void UI(Action a) => App.Post(() => { a(); App.Draw(); });
    public static void Join(string table, bool manual = true, bool re = false) => App.Run(() => JoinIn(table, manual, re));
    static async Task JoinIn(string table, bool manual, bool re)
    {
        await Lock.WaitAsync(); var ok = false;
        try
        {
            if (Joined || Busy) return; UI(() => Busy = true); _table = table;
            try
            {
                var pc = _pc = new VoicePc(new RTCConfiguration { iceServers = new() { new RTCIceServer { urls = "stun:stun.cloudflare.com:3478" } }, bundlePolicy = RTCBundlePolicy.max_bundle });
                _mix = new VoiceMix(); await pc.createDataChannel("keep");
                pc.onconnectionstatechange += s => { Log.Add("voice " + s); if (s == RTCPeerConnectionState.failed && _pc == pc && Joined && !_leaving) Rejoin(); };
                pc.OnRtpPacketReceivedByIndex += (i, _, kind, pkt) => { if (kind == SDPMediaTypesEnum.audio) _mix?.Packet(pkt.Header.SyncSource, pkt.Header.SequenceNumber, pkt.Payload); };
                var offer = pc.createOffer(); await Mine(pc, offer);
                var r = await Req("session", ("offer", Desc("offer", offer.sdp))); _sid = r.Str("sessionId"); _banned = r.StrN("micBanned") != null;
                if (r.Obj("answer") is { } a) Remote(pc, a);
                _members = _members.Where(m => m.Uid != Me).Append(new VoiceMember(Me, "", _sid, true, false, false)).ToList();
                _wanted = true; _auto = 0; ok = true; App.P.Audio.StartSpeaker(n => _mix?.Mix(n) ?? new short[n]);
                UI(() => { Joined = true; Muted = true; Busy = false; Reconnecting = false; });
                if (!re) Say.It("أنت في المحادثة الصوتية، والميكروفون مغلق"); else if (_lostSaid) Say.It("رجعت للمحادثة الصوتية، والميكروفون مغلق"); _lostSaid = false;
            }
            catch (Exception e)
            {
                Log.Add("voice join " + e.GetType().Name + " " + e.Message); Clean(); var code = (e as ApiError)?.Code; var back = re && _wanted;
                var retry = !manual && code is not ("voice-not-configured" or "voice-limit") && (_auto < 3 || back); UI(() => { Busy = false; if (!retry) Reconnecting = false; });
                if (retry) { _auto++; if (back && _auto == 2 && !_lostSaid) { _lostSaid = true; Say.It("انقطعت المحادثة الصوتية، جاري إرجاعك لها"); } var w = 5000 * Math.Min(_auto, 4); App.Post(() => App.After(w, () => { if (!Joined && _table == table && (!re || _wanted)) Join(table, manual, re); })); }
                if (manual) { var t = code switch { "voice-not-configured" => "المحادثة الصوتية غير مفعّلة بعد", "voice-limit" => "المحادثة الصوتية وصلت لحدها هذا الشهر، وترجع بداية الشهر الجاي", _ => "تعذّر الانضمام للمحادثة الصوتية، حاول مرة أخرى. رمز الخطأ: " + (code ?? e.GetType().Name) }; Say.It(t); Toast.Show(t); }
            }
        }
        finally { Lock.Release(); }
        if (!ok) return; App.Post(() => Resync()); if (re && _openAfter) { _openAfter = false; App.Post(() => SetMuted(false)); }
    }
    /// <summary>الوصف يتثبت مثل ما طلع بالحرف: لو تغيّر فيه حرف المكتبة ترفضه بدون ما توقف</summary>
    static async Task Mine(RTCPeerConnection pc, RTCSessionDescriptionInit d) { var r = await pc.setLocalDescription(d); if (r != SetDescriptionResultEnum.OK) throw new Exception("local-" + r); }
    static void Remote(RTCPeerConnection pc, JsonObject d)
    {
        var t = d.Str("type") == "offer" ? RTCSdpType.offer : RTCSdpType.answer; var r = pc.setRemoteDescription(new RTCSessionDescriptionInit { type = t, sdp = d.Str("sdp") }); if (r != SetDescriptionResultEnum.OK) throw new Exception("sdp-" + r);
    }
    public static void Leave(bool quiet = false)
    {
        _wanted = _lostSaid = false; Reconnecting = false; if (!Joined) { _table = Busy ? _table : null; if (!Busy) return; } _leaving = true;
        App.Run(async () =>
        {
            await Lock.WaitAsync();
            try { if (!Joined) return; try { await Req("leave"); } catch { } Clean(); if (!quiet) Say.It("أنت خارج المحادثة الصوتية"); } finally { _leaving = false; Lock.Release(); App.Post(App.Draw); }
        });
    }
    static void Notice(string t) { if (TableConn.Here is { } c) App.Post(() => c.Notice(t)); else Say.It(t); }
    public static void Toggle() { if (Joined) SetMuted(!Muted); else if (!Busy && TableConn.Here is { Local: false } c && c.View?.VoiceAllowed == true) Join(c.Id); else if (TableConn.Here?.Local == true) Say.It("المحادثة الصوتية تحتاج إنترنت"); }
    public static void SetMuted(bool m)
    {
        if (!Joined) return; if (!m && _members.Any(x => x.Uid == Me && x.Blocked)) { Say.It("مايكك مقفول، ما تقدر تفتحه الحين"); return; }
        if (!m && _banned) { Notice("أنت ممنوع من المحادثة الصوتية"); return; }
        if (_mic)
        {
            if (!m && !App.P.Audio.StartMic(MicFrame)) { NoMic(); return; }
            Muted = m; if (m) App.P.Audio.StopMic(); Sounds.Mic(!m); Say.It(m ? "الميكروفون مغلق" : "الميكروفون مفتوح"); App.Draw();
            App.Run(async () =>
            {
                try { await Req("mute", ("sessionId", _sid), ("muted", m)); if (!m) _recovered = false; }
                catch (ApiError e) when (!m)
                {
                    if (e.Code is "voice-banned" or "voice-blocked") { App.P.Audio.StopMic(); UI(() => Muted = true); if (e.Code == "voice-banned") { _banned = true; Notice("أنت ممنوع من المحادثة الصوتية"); } else Say.It("مايكك مقفول، ما تقدر تفتحه الحين"); }
                    else if (e.Code is "bad-session" or "not-a-member") Recover();
                }
            });
            return;
        }
        if (m) return;
        App.Run(async () =>
        {
            await Lock.WaitAsync(); var open = false;
            try
            {
                if (_pc is not { } pc || _sid == null || _mic) return; UI(() => Busy = true);
                if (!App.P.Audio.StartMic(MicFrame)) { UI(() => Busy = false); NoMic(); return; } open = true;
                _enc = OpusCodecFactory.CreateEncoder(48000, 1, OpusApplication.OPUS_APPLICATION_VOIP); _enc.Bitrate = 24000; _enc.UseDTX = true; _enc.UseInbandFEC = true; _enc.PacketLossPercent = 10;
                var track = _track = new MediaStreamTrack(new AudioFormat(AudioCodecsEnum.OPUS, 111, 48000, 2, "minptime=10;useinbandfec=1;usedtx=1;maxaveragebitrate=24000"), MediaStreamStatusEnum.SendOnly); pc.addTrack(track);
                var offer = pc.createOffer(); await Mine(pc, offer); var mid = SdpMids(offer.sdp).LastOrDefault(x => x.kind == "audio").mid;
                var r = await Req("publish", ("sessionId", _sid), ("offer", Desc("offer", offer.sdp)), ("mid", mid)); if (r.StrN("sessionId") is { } s) _sid = s; Remote(pc, r.Obj("answer")!);
                _mic = true; _recovered = false; UI(() => { Muted = false; Busy = false; }); Sounds.Mic(true); Say.It("الميكروفون مفتوح");
            }
            catch (Exception e)
            {
                Log.Add("voice mic " + e.GetType().Name + " " + e.Message); if (open) App.P.Audio.StopMic(); _mic = false; UI(() => { Busy = false; Muted = true; }); var code = (e as ApiError)?.Code;
                if (code == "voice-banned") { _banned = true; Notice("أنت ممنوع من المحادثة الصوتية"); } else if (code == "voice-blocked") Say.It("مايكك مقفول، ما تقدر تفتحه الحين"); else Recover();
            }
            finally { Lock.Release(); }
        });
    }
    static void NoMic() { var t = "ما قدرنا نفتح الميكروفون. تأكد إنه موصول، وإن ويندوز سامح للبرامج باستخدامه من إعدادات الخصوصية"; Say.It(t); Toast.Show(t, 6000); }
    static IOpusEncoder? _enc; static readonly byte[] Buf = new byte[1275];
    static void MicFrame(short[] f) { if (Muted || !_mic || _pc is not { } pc || _enc == null) return; _ts += (uint)f.Length; try { var n = _enc.Encode(f, f.Length, Buf, Buf.Length); if (n > 2) pc.AudioStreamList.FirstOrDefault(s => s.LocalTrack == _track)?.SendAudioAt(_ts, (uint)f.Length, Buf.AsSpan(0, n).ToArray()); } catch { } }
    public static List<(string kind, string mid)> SdpMids(string sdp) { var l = new List<(string, string)>(); var k = ""; foreach (var x in sdp.Split('\n')) { var s = x.Trim(); if (s.StartsWith("m=")) k = s[2..].Split(' ')[0]; else if (s.StartsWith("a=mid:")) l.Add((k, s[6..])); } return l; }
    static void Recover() { if (_recovered) { _recovered = false; Say.It("تعذّر فتح الميكروفون، حاول مرة أخرى"); return; } _recovered = true; _openAfter = true; Say.It("جاري إصلاح الاتصال الصوتي وفتح الميكروفون"); Rejoin(); }
    /// <summary>تغيّر جهاز الصوت من الإعدادات</summary>
    public static void DevicesChanged() { if (!Joined) return; App.P.Audio.StopSpeaker(); App.P.Audio.StartSpeaker(n => _mix?.Mix(n) ?? new short[n]); if (!Muted) { App.P.Audio.StopMic(); if (!App.P.Audio.StartMic(MicFrame)) { Muted = true; NoMic(); } } }
    public static void Resync() => Sync(_members, null);
    public static void Sync(List<VoiceMember> l, string? table)
    {
        if (table != null && table != _table) return; if (table != null && _pullTries == 0 && l.SequenceEqual(_members)) return; _members = l; if (!Joined || Busy) return;
        if (l.All(x => x.Uid != Me)) { if (!_leaving && _missing == 0) { var n = ++_missing; App.After(4000, () => { if (_missing == n) { _missing = 0; if (Joined && !Busy && !_leaving && _members.All(x => x.Uid != Me)) Rejoin(); } }); } return; }
        _missing = 0;
        if (_mic && !Muted && l.Any(x => x.Uid == Me && x.Blocked)) { App.P.Audio.StopMic(); Muted = true; Say.It("انقفل مايكك في المحادثة الصوتية"); }
        App.Run(PullAll);
    }
    static async Task PullAll()
    {
        await Lock.WaitAsync();
        try
        {
            if (_pc is not { } pc || _sid == null) return; var others = _members.Where(m => m.Uid != Me && m.Mic && !m.Blocked && !Mutes.IsMuted(m.Uid)).GroupBy(m => m.Uid + ":" + m.Session).ToDictionary(g => g.Key, g => g.First());
            var gone = Pulled.Keys.Where(k => !others.ContainsKey(k)).ToList(); if (gone.Count > 0) { var mids = gone.Select(k => Pulled.TryRemove(k, out var v) ? v : "").Where(x => x != "").ToList(); try { await Req("close", ("sessionId", _sid), ("mids", mids)); } catch { } }
            var todo = others.Where(x => !Pulled.ContainsKey(x.Key)).ToList(); if (todo.Count == 0) { _pullTries = 0; return; } var failed = false;
            for (var i = 0; i < 25 && pc.connectionState != RTCPeerConnectionState.connected; i++) await Task.Delay(200);
            foreach (var (key, m) in todo)
            {
                try
                {
                    var r = await Req("pull", ("sessionId", _sid), ("uid", m.Uid)); if (r.StrN("sessionId") is { } s) _sid = s; var mid = r.Objs("tracks").FirstOrDefault()?.StrN("mid"); if (mid == null) { failed = true; continue; }
                    if (r.Obj("sessionDescription") is { } d && d.Str("type") == "offer") { Remote(pc, d); var a = pc.createAnswer(); await Mine(pc, a); await Req("renegotiate", ("sessionId", _sid), ("answer", Desc("answer", a.sdp))); }
                    Pulled[key] = mid;
                }
                catch (Exception e) { Log.Add("voice pull " + e.Message); failed = true; }
            }
            if (failed && _pullTries < 5) { _pullTries++; App.Post(() => App.After(3000, () => { if (Joined) Resync(); })); }
            else if (!failed) _pullTries = 0;
            else if (App.Now - _lastPull > 120_000) { _lastPull = App.Now; _pullTries = 0; _openAfter = _mic && !Muted; Rejoin(); }
        }
        finally { Lock.Release(); }
    }
    static void Rejoin()
    {
        if (_rejoining || _leaving || _table is not { } id) return; _rejoining = true; UI(() => Reconnecting = true);
        App.Run(async () => { await Lock.WaitAsync(); try { Clean(); } finally { Lock.Release(); } await JoinIn(id, false, true); await Task.Delay(1000); _rejoining = false; });
    }
    static void Clean()
    {
        _missing = 0; Pulled.Clear(); App.P.Audio.StopMic(); App.P.Audio.StopSpeaker(); var pc = _pc; _pc = null; try { pc?.close(); } catch { } _mix = null; _track = null; _mic = false; _sid = null; UI(() => { Joined = false; Muted = true; Busy = false; });
    }
}

/// <summary>المايك ياخذ مكان خاص فيه. المكتبة كانت تحطه في مكان صوت لاعب نسمعه، فينقطع صوته عندنا ومايكنا ما يوصل لأحد</summary>
public class VoicePc(RTCConfiguration c) : RTCPeerConnection(c)
{
    static readonly System.Reflection.MethodInfo Ready = typeof(RTPSession).GetMethod("InitIPEndPointAndSecurityContext", System.Reflection.BindingFlags.NonPublic | System.Reflection.BindingFlags.Instance)!;
    protected override AudioStream GetNextAudioStreamByLocalTrack()
    {
        // الترتيب هو اللي يربط كل صوت بمكانه، فالمكان اللي ما انستخدم أبداً (تحجزه المكتبة أول ما تبدأ) ياخذه المايك قبل ما نزيد واحد
        if (AudioStreamList.FirstOrDefault(x => x.LocalTrack == null && x.RemoteTrack == null) is { } free) return free;
        var n = AudioStreamList.Count; var s = GetOrCreateAudioStream(n); s.AcceptRtpFromAny = AcceptRtpFromAny; if (n > 0) Ready.Invoke(this, new object[] { s }); return s;
    }
}

/// <summary>يجمع أصوات اللاعبين: لكل واحد مخزن صغير (60 جزء من الألف) يتحمل تقطيع النت</summary>
public class VoiceMix
{
    class Src { public readonly IOpusDecoder Dec = OpusCodecFactory.CreateDecoder(48000, 1); public readonly SortedDictionary<long, byte[]> Q = new(); public long Next = -1, Top; public bool On; public readonly Queue<short> Pcm = new(); public long Last; public int Lost; }
    readonly Dictionary<uint, Src> _s = new();
    public void Packet(uint ssrc, ushort seq, byte[] data)
    {
        if (data.Length < 1) return;
        lock (_s)
        {
            if (!_s.TryGetValue(ssrc, out var s)) { if (_s.Count > 40) foreach (var k in _s.Where(x => App.Now - x.Value.Last > 30_000).Select(x => x.Key).ToList()) _s.Remove(k); s = _s[ssrc] = new Src { Top = seq }; }
            var n = s.Top + (short)(seq - (ushort)s.Top); if (n > s.Top) s.Top = n; s.Last = App.Now; if (s.Next >= 0 && n < s.Next && s.On) return; s.Q[n] = data; while (s.Q.Count > 25) s.Q.Remove(s.Q.Keys.First());
        }
    }
    public short[] Mix(int n)
    {
        var sum = new int[n];
        lock (_s) foreach (var s in _s.Values)
        {
            if (!s.On) { if (s.Q.Count < 3) continue; s.On = true; s.Next = s.Q.Keys.First(); s.Lost = 0; }
            while (s.Pcm.Count < n)
            {
                if (s.Q.Count > 10) { while (s.Q.Count > 4) s.Q.Remove(s.Q.Keys.First()); s.Next = s.Q.Keys.First(); }
                var pcm = new short[5760]; int got;
                try
                {
                    if (s.Q.Remove(s.Next, out var d)) { got = s.Dec.Decode(d, pcm, 5760); s.Next++; s.Lost = 0; }
                    else if (s.Q.Count == 0 && ++s.Lost > 3) { s.On = false; break; }
                    else if (s.Q.Count > 0 && s.Q.Keys.First() - s.Next > 5) { s.Next = s.Q.Keys.First(); continue; }
                    else { got = s.Dec.Decode(ReadOnlySpan<byte>.Empty, pcm, 960); if (s.Q.Count > 0) s.Next++; }
                }
                catch { s.Next++; if (s.Q.Count == 0) { s.On = false; break; } continue; }
                for (var i = 0; i < got; i++) s.Pcm.Enqueue(pcm[i]);
            }
            for (var i = 0; i < n && s.Pcm.Count > 0; i++) sum[i] += s.Pcm.Dequeue();
        }
        var v = Prefs.VoiceVolume / 100.0; var o = new short[n]; for (var i = 0; i < n; i++) { var x = sum[i] * v / 32768; o[i] = (short)(32767 * (Math.Abs(x) < .7 ? x : Math.Sign(x) * (.7 + .3 * Math.Tanh((Math.Abs(x) - .7) / .3)))); } return o;
    }
}
