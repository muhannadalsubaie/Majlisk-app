using System.Collections.Concurrent;
using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>الاتصال الصوتي نفسه: محرك Chromium المخفي (نفس محرك الجوال)، أو مكتبة داخل البرنامج احتياط</summary>
public interface IVoicePeer
{
    event Action<string>? State; string Connection { get; }
    Task<string> Start(); Task Remote(string type, string sdp); Task<string> Answer(); void Speaker();
    /// <summary>أول فتح للمايك: عرض جديد فيه مكان المايك</summary>
    Task<(string sdp, string mid)> Mic();
    Task Open(bool on); Task Devices(); void Volume(); void Close();
}
public class NoMicException(string m) : Exception(m);

/// <summary>المحادثة الصوتية: نفس طريقة الجوال (Cloudflare Realtime). تدخل تسمع بس، والمايك يفتح لما تفتحه بنفسك</summary>
public static class Voice
{
    public static bool Joined, Muted = true, Busy, Reconnecting; public static HashSet<string> Talking = new();
    static readonly SemaphoreSlim Lock = new(1, 1);
    static string? _table, _sid; static IVoicePeer? _pc; static bool _mic, _wanted, _leaving, _rejoining, _banned, _recovered, _openAfter, _lostSaid, _want; static int _auto, _pullTries, _missing; static long _lastPull;
    static List<VoiceMember> _members = new(); static readonly ConcurrentDictionary<string, string> Pulled = new(); static string Me => Auth.Uid ?? "";
    public const string Stun = "stun:stun.cloudflare.com:3478";
    static Task<JsonObject> Req(string op, params (string, object?)[] p) => Api.Post($"/tables/{_table}/voice", p.Prepend(("op", op)).ToArray());
    static JsonObject Desc(string type, string sdp) => J.Of(("type", type), ("sdp", sdp));
    /// <summary>الحالة تتغيّر على طول. كانت تنتظر دورها في خيط الواجهة، فالرجوع بعد الانقطاع يشوف «منضم» القديمة ويوقف، ويبقى «جارٍ إرجاعك» معلّق</summary>
    static void UI(Action a) { a(); App.Draw(); }
    public static void Join(string table, bool manual = true, bool re = false) => App.Run(() => JoinIn(table, manual, re));
    static async Task JoinIn(string table, bool manual, bool re)
    {
        await Lock.WaitAsync(); var ok = false;
        try
        {
            if (Joined || Busy) return; UI(() => Busy = true); _table = table;
            try
            {
                var pc = _pc = await App.P.Audio.Engine() ?? new SipPeer(); var kind = pc.GetType().Name;
                pc.State += s => { Log.Add($"voice {kind} {s}"); if (s == "failed" && _pc == pc && Joined && !_leaving) Rejoin("link"); };
                var offer = await pc.Start(); var r = await Req("session", ("offer", Desc("offer", offer))); _sid = r.Str("sessionId"); _banned = r.StrN("micBanned") != null;
                if (r.Obj("answer") is { } a) await pc.Remote("answer", a.Str("sdp"));
                _members = _members.Where(m => m.Uid != Me).Append(new VoiceMember(Me, "", _sid, true, false, false)).ToList();
                _wanted = true; _auto = 0; ok = true; pc.Speaker();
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
    public static void Leave(bool quiet = false)
    {
        _wanted = _lostSaid = _openAfter = false; Reconnecting = false; if (!Joined) { _table = Busy ? _table : null; if (!Busy) return; } _leaving = true;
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
            if (!m && _want) return; _want = !m; if (m) { Muted = true; Sounds.Mic(false); Say.It("الميكروفون مغلق"); App.Draw(); }
            App.Run(async () =>
            {
                try { if (_pc is not { } p) return; await p.Open(!m); } catch (Exception e) { Log.Add("voice mic " + e.GetType().Name + " " + e.Message); if (!m) { _want = false; App.Post(NoMic); return; } }
                if (!m) { if (!_want) return; App.Post(() => { if (!Joined || !_want) return; Muted = false; Sounds.Mic(true); Say.It("الميكروفون مفتوح"); App.Draw(); }); }
                try { await Req("mute", ("sessionId", _sid), ("muted", m)); if (!m) _recovered = false; }
                catch (ApiError e) when (!m)
                {
                    if (e.Code is "voice-banned" or "voice-blocked") { Shut(); UI(() => Muted = true); if (e.Code == "voice-banned") { _banned = true; Notice("أنت ممنوع من المحادثة الصوتية"); } else Say.It("مايكك مقفول، ما تقدر تفتحه الحين"); }
                    else if (e.Code is "bad-session" or "not-a-member") Recover();
                }
            });
            return;
        }
        if (m) return;
        App.Run(async () =>
        {
            await Lock.WaitAsync();
            try
            {
                if (_pc is not { } pc || _sid == null || _mic) return; UI(() => Busy = true);
                var (offer, mid) = await pc.Mic();
                var r = await Req("publish", ("sessionId", _sid), ("offer", Desc("offer", offer)), ("mid", mid)); if (r.StrN("sessionId") is { } s && s != _sid) throw new Exception("new-session"); await pc.Remote("answer", r.Obj("answer")!.Str("sdp"));
                _mic = _want = true; _recovered = false; UI(() => { Muted = false; Busy = false; }); Sounds.Mic(true); Say.It("الميكروفون مفتوح");
            }
            catch (NoMicException e) { Log.Add("voice mic " + e.Message); UI(() => { Busy = false; Muted = true; }); App.Post(NoMic); }
            catch (Exception e)
            {
                Log.Add("voice mic " + e.GetType().Name + " " + e.Message); Shut(); _mic = false; UI(() => { Busy = false; Muted = true; }); var code = (e as ApiError)?.Code;
                if (code == "voice-banned") { _banned = true; Notice("أنت ممنوع من المحادثة الصوتية"); } else if (code == "voice-blocked") Say.It("مايكك مقفول، ما تقدر تفتحه الحين"); else Recover();
            }
            finally { Lock.Release(); }
        });
    }
    static void NoMic() { var t = "ما قدرنا نفتح الميكروفون. تأكد إنه موصول، وإن ويندوز سامح للبرامج باستخدامه من إعدادات الخصوصية"; Say.It(t); Toast.Show(t, 6000); }
    static void Shut() { _want = false; if (_pc is { } p) App.Run(async () => { try { await p.Open(false); } catch { } }); }
    public static List<(string kind, string mid)> SdpMids(string sdp) { var l = new List<(string, string)>(); var k = ""; foreach (var x in sdp.Split('\n')) { var s = x.Trim(); if (s.StartsWith("m=")) k = s[2..].Split(' ')[0]; else if (s.StartsWith("a=mid:")) l.Add((k, s[6..])); } return l; }
    static void Recover() { if (_recovered) { _recovered = false; Say.It("تعذّر فتح الميكروفون، حاول مرة أخرى"); return; } _recovered = true; _openAfter = true; Say.It("جاري إصلاح الاتصال الصوتي وفتح الميكروفون"); Rejoin("mic"); }
    /// <summary>تغيّر جهاز الصوت من الإعدادات</summary>
    public static void DevicesChanged() { if (Joined && _pc is { } p) App.Run(async () => { try { await p.Devices(); } catch (Exception e) { Log.Add("voice device " + e.Message); if (!Muted) UI(() => { Muted = true; NoMic(); }); } }); }
    public static void VolumeChanged() => _pc?.Volume();
    public static void Resync() => Sync(_members, null);
    public static void Sync(List<VoiceMember> l, string? table)
    {
        if (table != null && table != _table) return; if (table != null && _pullTries == 0 && l.SequenceEqual(_members)) return; _members = l; if (!Joined || Busy) return;
        if (l.All(x => x.Uid != Me)) { if (!_leaving && _missing == 0) { var n = ++_missing; App.After(4000, () => { if (_missing == n) { _missing = 0; if (Joined && !Busy && !_leaving && _members.All(x => x.Uid != Me)) Rejoin("list"); } }); } return; }
        _missing = 0;
        if (_mic && !Muted && l.Any(x => x.Uid == Me && x.Blocked)) { Shut(); Muted = true; Say.It("انقفل مايكك في المحادثة الصوتية"); }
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
            for (var i = 0; i < 25 && pc.Connection != "connected"; i++) await Task.Delay(200);
            foreach (var (key, m) in todo)
            {
                try
                {
                    var r = await Req("pull", ("sessionId", _sid), ("uid", m.Uid)); if (r.StrN("sessionId") is { } s && s != _sid) { Log.Add("voice pull new-session"); _pullTries = 5; failed = true; break; } var mid = r.Objs("tracks").FirstOrDefault()?.StrN("mid"); if (mid == null) { failed = true; continue; }
                    if (r.Obj("sessionDescription") is { } d && d.Str("type") == "offer") { await pc.Remote("offer", d.Str("sdp")); var a = await pc.Answer(); await Req("renegotiate", ("sessionId", _sid), ("answer", Desc("answer", a))); }
                    Pulled[key] = mid;
                }
                catch (Exception e) { Log.Add("voice pull " + e.Message); failed = true; }
            }
            if (failed && _pullTries < 5) { _pullTries++; App.Post(() => App.After(3000, () => { if (Joined) Resync(); })); }
            else if (!failed) _pullTries = 0;
            else if (App.Now - _lastPull > 120_000) { _lastPull = App.Now; _pullTries = 0; _openAfter = _mic && !Muted; Rejoin("pull"); }
        }
        finally { Lock.Release(); }
    }
    static void Rejoin(string why)
    {
        if (_rejoining || _leaving || _table is not { } id) return; _rejoining = true; if (_mic && !Muted) _openAfter = true; Log.Add("voice rejoin " + why); // مايكه كان مفتوح: يرجع مفتوح
        UI(() => Reconnecting = true);
        App.Run(async () => { await Lock.WaitAsync(); try { Clean(); } finally { Lock.Release(); } await JoinIn(id, false, true); await Task.Delay(1000); _rejoining = false; });
    }
    static void Clean()
    {
        _missing = 0; Pulled.Clear(); var pc = _pc; _pc = null; try { pc?.Close(); } catch { } _mic = _want = false; _sid = null; UI(() => { Joined = false; Muted = true; Busy = false; });
    }
}
