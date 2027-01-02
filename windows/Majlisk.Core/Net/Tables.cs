using System.Text.Json.Nodes;
using Google.Cloud.Firestore;
namespace Majlisk;

public static class Tables
{
    public static async Task<string> Create(bool priv, string kind, string variant, string? password, string? title) => (await Api.Post("/tables", ("isPrivate", priv), ("kind", kind), ("variant", variant), ("password", password), ("title", title))).Str("id");
    public static async Task<string> Quick(string kind) => (await Api.Post("/tables/quick", ("kind", kind))).Str("id");
    public static Task Join(string id, string? password = null) => Api.Post($"/tables/{id}/join", ("password", password));
    static List<TableRow> _fire = new(), _hidden = new(); static bool _fresh; static IDisposable? _sub; static int _gen; static int _users;
    public static List<TableRow>? Rows;
    /// <summary>القائمة تتحدث ما دام فيه صفحة تعرضها</summary>
    public static void Watch(bool on)
    {
        _users += on ? 1 : -1;
        if (on && _users == 1)
        {
            var g = ++_gen; Rows = null; _fresh = false; _fire = new(); _hidden = new();
            if (!Prefs.Staging) _sub = Fire.Listen<QuerySnapshot>(f => Fire.Db.Collection("tables").OrderByDescending("updatedAt").Limit(200).Listen(f), s =>
            {
                _fire = s.Documents.Select(d => { var m = d.ToDictionary(); return TableRow.Of(d.Id, k => m.GetValueOrDefault(k)); }).ToList(); _fresh = true; Emit();
            });
            App.Run(async () =>
            {
                while (g == _gen)
                {
                    try
                    {
                        if (Prefs.Staging) { var r = await Api.Get("/tables/list"); App.Post(() => { if (g != _gen) return; _fire = r.Objs("tables").Select(TableRow.Of).ToList(); _fresh = true; Emit(); }); }
                        else { var r = await Api.Post("/tables/visible"); App.Post(() => { if (g != _gen) return; _hidden = r.Objs("tables").Select(TableRow.Of).ToList(); Emit(); }); }
                    }
                    catch { }
                    await Task.Delay(Prefs.Staging ? 3000 : 6000);
                }
            });
        }
        else if (!on && _users == 0) { _gen++; _sub?.Dispose(); _sub = null; }
    }
    static void Emit()
    {
        if (!_fresh) return;
        var all = _fire.Where(r => !r.Locked).Concat(_hidden).Where(r => !r.IsTour).DistinctBy(r => r.Id).ToList();
        var pos = (Rows ?? new()).Select((r, i) => (r.Id, i)).ToDictionary(x => x.Id, x => x.i);
        Rows = all.OrderBy(r => r.Status == "playing").ThenBy(r => pos.GetValueOrDefault(r.Id, -1)).ToList(); App.Draw();
    }
    static string Minutes(int m) => m <= 1 ? "دقيقة" : m == 2 ? "دقيقتين" : m <= 10 ? m + " دقايق" : m + " دقيقة";
    /// <summary>طلب انضمام لطاولة خاصة: ننتظر رد مالكها</summary>
    public static async Task AskPrivate(string id, Action<string> say)
    {
        void Tell(string t) { Say.It(t); App.Post(() => { say(t); App.Draw(); }); }
        var r = await Api.Post($"/tables/{id}/join-request"); var st = r.Str("status"); var mins = r.Int("minutes");
        if (st == "pending") Tell("أُرسل طلب الانضمام لمالك الطاولة، ننتظر موافقته");
        for (var n = 0; st == "pending" && n < 155; n++) { await Task.Delay(2000); try { r = await Api.Post($"/tables/{id}/join-request/status"); st = r.Str("status"); mins = r.Int("minutes"); } catch { } }
        switch (st)
        {
            case "accepted": await Join(id); App.Post(() => Nav.Open(id)); break;
            case "rejected": Tell($"رفض مالك الطاولة طلب الانضمام، تقدر تدخل بدعوة منه أو تحاول بعد {Minutes(mins)}"); break;
            case "waiting": Tell("أرسلت نفس الطلب لهالطاولة قبل، ننتظر رد مالكها"); break;
            default: Tell("انتهى طلب الانضمام بدون رد من مالك الطاولة"); break;
        }
    }
    /// <summary>الدخول لطاولة: العامة على طول، والخاصة بطلب</summary>
    public static void Enter(string id, bool priv, string? password = null, Action<string>? fail = null) => App.Run(async () =>
    {
        try { if (priv) await AskPrivate(id, fail ?? (_ => { })); else { await Join(id, password); App.Post(() => Nav.Open(id)); } }
        catch (Exception e) { if ((e as ApiError)?.Code == "tour-wait") return; var t = Games.Error(e, priv ? "تعذّر إرسال طلب الانضمام" : "تعذّر الانضمام"); Say.It(t); App.Post(() => { if (fail != null) fail(t); else Toast.Show(t); App.Draw(); }); }
    });
}

public record ChatMessage(string Uid, string Name, string Text, bool Mine);

/// <summary>اتصال حي بالطاولة: يستقبل الحالة والإعلانات، ويرجع يتصل لحاله. وبدون نت: المحرك المحلي بنفس الرسائل</summary>
public class TableConn
{
    public static TableConn? Here;
    public readonly string Id; public readonly bool Local;
    public TableView? View; public bool Connected, Closed, ClosedHome; public string? Kicked; public (string uid, string name)? JoinRequest;
    public readonly List<ChatMessage> Chat = new(); public bool ChatSeen; public int Unread;
    public JsonObject? Cue; public long CueAt; public string TipText = "", NoticeText = ""; IDisposable? _tip, _notice;
    public Action<TableView>? OnState;
    Ws? _ws; bool _stopped; TaskCompletionSource _wake = new(); long _heard, _data, _sync; readonly string _uid = Auth.Uid ?? "local";
    record Out(string Mid, string Text, long At);
    readonly List<Out> _out = new(); bool _acks, _resent; TableView? _server; Func<TableView, TableView?>? _opt; string? _optMid; int _seq;
    IDisposable? _tick; LocalEngine? _engine;
    public TableConn(string id) { Id = id; Local = LocalEngine.IsLocal(id); }
    /// <summary>للتصوير والفحص: طاولة بمشهد جاهز بدون اتصال</summary>
    public void Demo(TableView v) { Connected = true; Show(v); }
    bool MyTurn => View?.MyTurn == true;
    static string Caps() => $"{{\"type\":\"caps\",\"voice\":true,\"z\":true,\"lock\":true,\"pace\":\"{Prefs.BotPace}\"}}";
    static string ChatPref() => J.Of(("type", "chatPref"), ("off", Prefs.ChatMode == "off")).Text();
    public void PaceChanged() { if (Local) _engine?.Message(Caps(), LocalOut); else if (Connected) _ws?.Send(Caps()); }
    public void ChatModeChanged() { if (!Local && Connected) _ws?.Send(ChatPref()); if (Prefs.ChatMode == "off") { Chat.Clear(); Unread = 0; } App.Draw(); }
    public void Start()
    {
        Here = this;
        if (Local)
        {
            Connected = true; var (kind, variant, quick) = LocalEngine.Parse(Id); _engine = new LocalEngine();
            _engine.Create(J.Of(("uid", _uid), ("username", Session.P?.Username ?? I18n.Tr("أنت")), ("pro", Session.IsPro), ("pace", Prefs.BotPace)), kind, variant, quick, LocalOut); return;
        }
        App.Run(Loop);
    }
    void LocalOut(List<string> msgs, long next)
    {
        if (_stopped) return;
        foreach (var m in msgs) Handle(m);
        _tick?.Dispose(); _tick = null; if (next >= 0 && !_stopped) _tick = App.After(Math.Max(10, next), () => { if (!_stopped) _engine?.Tick(LocalOut); });
    }
    async Task Loop()
    {
        var retry = 0;
        while (!_stopped)
        {
            string? token = null; try { token = await Auth.Token(); } catch { }
            if (token != null)
            {
                using var ws = new Ws(); _ws = ws; _heard = _data = App.Now; _sync = 0; var open = false; var on = true;
                async Task Beat()
                {
                    while (on)
                    {
                        await Task.Delay(MyTurn ? 2000 : 3000); if (!on) return;
                        var now = App.Now;
                        if (now - _heard > (MyTurn ? 6000 : 12_000) || _sync > 0 && _data < _sync && now - _sync > 4000) { ws.Cancel(); return; }
                        if (!open) continue;
                        if (MyTurn && now - _data > 20_000 && (_sync == 0 || _data >= _sync)) Resync();
                        ws.Send("ping");
                    }
                }
                _ = Beat();
                await ws.Run($"/tables/{Id}/ws", token, "", () =>
                {
                    open = true; Connected = true; retry = 0; ws.Send(ChatPref()); ws.Send(Caps());
                    _out.RemoveAll(x => App.Now - x.At > 20_000); foreach (var x in _out) { _resent = true; ws.Send(x.Text); }
                    App.Draw();
                }, t => { _heard = App.Now; if (t != "pong") { _data = _heard; Handle(t); } });
                on = false; if (Connected && !_stopped) { Connected = false; App.Draw(); }
            }
            if (_stopped) return;
            retry = Math.Min(retry + 1, 6);
            if (retry >= 3)
            {
                bool? member = null; try { member = (await Api.Get($"/tables/{Id}/member")).Bool("member"); } catch { }
                if (member == false)
                {
                    try { await Tables.Join(Id); Say.It("رجعت للطاولة"); retry = 0; continue; } catch { }
                    _stopped = true; App.Post(() => CloseNow()); return;
                }
            }
            _wake = new(); await Task.WhenAny(Task.Delay(1000 * (retry - 1)), _wake.Task);
        }
    }
    void CloseNow()
    {
        var tour = View?.Tour.StrN("id") ?? View?.Wait.StrN("id") ?? Tours.TableTour.GetValueOrDefault(Id);
        if (string.IsNullOrEmpty(tour)) { Closed = true; App.Draw(); return; }
        ClosedHome = true;
        App.Run(async () => { var room = await Tours.RoomOf(tour); App.Post(() => { if (room != null && room != Id) Tours.GoRoom(room); else { Closed = true; App.Draw(); } }); });
    }
    public void ReconnectNow() { if (Local) _engine?.Tick(LocalOut); else if (!Connected) _wake.TrySetResult(); else { if (App.Now - _heard > 3500) _ws?.Cancel(); else Resync(); } }
    public void Resync() { if (Local) _engine?.Message("{\"type\":\"sync\"}", LocalOut); else if (Connected) { _sync = App.Now; _ws?.Send("{\"type\":\"sync\"}"); } }
    void Show(TableView v) { View = v; OnState?.Invoke(v); App.Draw(); }
    void Rollback() { _opt = null; _optMid = null; Sounds.ClearLocal(); if (_server != null) Show(_server); }

    static bool Presence(string e) => e.StartsWith("انضم ") || e.StartsWith("غادر ") || e.StartsWith("خرج ") && e.Contains("من الطاولة") || e.EndsWith("انضم للمحادثة الصوتية") || e.EndsWith("غادر المحادثة الصوتية");
    static readonly System.Text.RegularExpressions.Regex BidLine = new("^(.* اشترى .*|.* (بس|ولا)|.*أكد الحكم.*|.* قال قبلك|.* دبّل|(.*: )?(مقفل|مفتوح))$");
    void Handle(string text)
    {
        if (J.Parse(text) is not { } m) return;
        switch (m.Str("type"))
        {
            case "voice":
                _server = _server?.With(o => o["voice"] = J.Node(m.Arr("voice"))); if (View != null) Show(View.With(o => o["voice"] = J.Node(m.Arr("voice"))));
                Voice.Sync(TableView.ParseVoice(m.Arr("voice")), Id); break;
            case "state":
            {
                if (m.Obj("view") is not { } vo) break;
                if (!_acks) _out.Clear();
                var sv = _server = new TableView(vo); TableView? shown = null;
                if (_opt != null && (shown = _opt(sv)) == null) _opt = null;
                Show(shown ?? sv); if (!Local) Voice.Sync(sv.Voice, Id); break;
            }
            case "ack": { _acks = true; var mid = m.Str("mid"); _out.RemoveAll(x => x.Mid == mid); if (_optMid == mid && _opt != null) Rollback(); break; }
            case "events":
            {
                var ev = m.Strs("events"); var vs = m.Strs("voices"); if (vs.Count > 0) Sounds.Voices(vs);
                if (ev.Any(e => e.StartsWith("انضم ") || e.StartsWith("دخل ") && !e.EndsWith("منطقة الأمان") || e.StartsWith("عاد اتصال"))) Sounds.TableJoin();
                else if (ev.Any(e => e.StartsWith("غادر ") || e.StartsWith("انقطع اتصال") || e.StartsWith("خرج ") && e.Contains("من الطاولة"))) Sounds.TableLeave();
                else if (ev.Any(e => e.EndsWith("انضم للمحادثة الصوتية"))) Sounds.VoiceJoin(); else if (ev.Any(e => e.EndsWith("غادر المحادثة الصوتية"))) Sounds.VoiceLeave();
                if (ev.LastOrDefault(Presence) is { } p) Toast.Show(p);
                var spoken = vs.Count == 0 ? ev : ev.Where(e => !BidLine.IsMatch(e)).ToList();
                if (spoken.Count > 0) { if (View?.Ludo != null) Say.Now(spoken.Join()); else Say.Event(spoken.Join()); }
                break;
            }
            case "joinRequest": JoinRequest = (m.Str("uid"), m.Str("name")); Sounds.JoinRequest(); Say.Now($"{m.Str("name")} طلب الانضمام"); App.P.Notify("مجلسك", $"{m.Str("name")} طلب الانضمام"); App.Draw(); break;
            case "cue": Cue = m; CueAt = App.Now; App.Draw(); break;
            case "chat":
            {
                if (Prefs.ChatMode == "off" || Mutes.IsMuted(m.Str("uid"))) break;
                var c = new ChatMessage(m.Str("uid"), m.Str("name"), m.Str("text"), m.Str("uid") == _uid); Chat.Add(c); if (Chat.Count > 100) Chat.RemoveAt(0);
                if (c.Uid != "system") { Sounds.Chat(); if (!c.Mine) { if (!ChatSeen) Unread++; if (Prefs.ChatMode == "read") Say.It($"{c.Name}: {c.Text}"); } }
                App.Draw(); break;
            }
            case "error":
            {
                var mid = m.StrN("mid"); if (mid != null) _out.RemoveAll(x => x.Mid == mid); else if (!_acks) _out.Clear();
                if (_opt != null && (mid == null || mid == _optMid)) Rollback();
                if (_resent) _resent = false; else { Say.It(m.Str("message")); Toast.Show(m.Str("message")); }
                break;
            }
            case "notice": Notice(m.Str("message")); break;
            case "tip": { var t = m.Str("message"); if (t == "") break; TipText = t; _tip?.Dispose(); _tip = App.After(2200, () => { TipText = ""; App.Draw(); }); App.After(350, () => Say.Now(t)); App.Draw(); break; }
            case "kicked": { _stopped = true; var b = m.Bool("banned"); Kicked = b ? "banned" : "kicked"; Say.It(b ? "حظرك مالك الطاولة" : "أخرجك مالك الطاولة"); Toast.Show(b ? "حظرك مالك الطاولة" : "أخرجك مالك الطاولة"); App.Draw(); break; }
            case "closed":
                _stopped = true; ClosedHome = m.Bool("home"); if (m.StrN("say") is { } say) App.After(900, () => { Toast.Show(say, 5000); Say.It(say); });
                if (ClosedHome && View?.Tour != null) CloseNow(); else { Closed = true; if (!ClosedHome) Say.It("أُغلقت الطاولة"); App.Draw(); }
                break;
        }
    }
    public void Notice(string t) { if (t == "") return; NoticeText = t; _notice?.Dispose(); _notice = App.After(4000, () => { NoticeText = ""; App.Draw(); }); Say.It(t); App.Draw(); }
    public void SendChat(string t) { t = t.Trim(); if (t != "" && !Local) _ws?.Send(J.Of(("type", "chat"), ("text", t.Take(200))).Text()); }
    public void SendRaw(string t) { if (!Local && Connected) _ws?.Send(t); }
    public void Send(string type, params (string, object?)[] p) { var o = J.Of(p); o["type"] = type; Send(o); }
    public void Act(JsonObject action) => Send("action", ("action", action));
    /// <summary>حركة ورق: زر أو ورقة</summary>
    public void Op(string op, object id) => Send("cards", ("action", J.Of(("op", op), ("id", id))));
    public void Send(JsonObject msg)
    {
        var at = App.Now;
        if (!msg.ContainsKey("action")) { if (Local) _engine?.Message(msg.Text(), LocalOut); else if (Connected) _ws?.Send(msg.Text()); else Say.It("جارٍ إعادة الاتصال بالطاولة…"); return; }
        var mid = $"{at:x}-{++_seq}"; msg["mid"] = mid; var text = msg.Text(); _out.Add(new(mid, text, at)); _resent = false;
        if (View != null && Optimistic.Patch(View, msg) is { } f && f(View) is { } shown) { _opt = f; _optMid = mid; Show(shown); }
        if (Local) { _engine?.Message(text, LocalOut); return; }
        if (!Connected) { Say.It("جارٍ إعادة الاتصال بالطاولة…"); return; }
        _ws?.Send(text); App.After(5000, () => { if (_out.Any(x => x.Mid == mid) && _heard < at) _ws?.Cancel(); });
    }
    public void Stop() { _stopped = true; if (Here == this) Here = null; _tick?.Dispose(); _engine?.Close(); _wake.TrySetResult(); _ws?.Close(); }
}

/// <summary>اللعب الفوري: ورقتك تطلع من يدك على طول، والخادم يأكدها</summary>
public static class Optimistic
{
    static JsonArray Without(JsonArray a, Func<JsonObject, bool> f) => new(a.Objs().Where(x => !f(x)).Select(x => (JsonNode?)x.DeepClone()).ToArray());
    static void Less(JsonArray? a, int seat) { if (a != null && seat < a.Count && J.AsNum(a[seat]) is { } n) a[seat] = Math.Max(0, (int)n - 1); }
    public static Func<TableView, TableView?>? Patch(TableView v0, JsonObject msg)
    {
        if (v0.Me is not { } seat || msg.Obj("action") is not { } a) return null;
        var type = msg.Str("type");
        if (type == "cards") return Chess(v0, a);
        if (a.Str("type") != "play") return null;
        if (type == "action" && Card.From(a.Obj("card")) is { } card) return v =>
        {
            var g = v.Game;
            if (g == null || g.Str("phase") != "playing" || !Card.List(g.Arr("myHand")).Contains(card) || !Card.List(g.Obj("actions").Arr("legal")).Contains(card) || (g.Arr("trick")?.Count ?? 0) >= 4) return null;
            return v.With(o => { var x = o.Obj("game")!; x["myHand"] = Without(x.Arr("myHand")!, c => Card.From(c) == card); (x["trick"] as JsonArray)!.Add(J.Of(("seat", seat), ("card", card.Json))); Less(x.Arr("handCounts"), seat); var ac = x.Obj("actions")!; ac["legal"] = new JsonArray(); ac["canSawa"] = false; });
        };
        if (type == "domino" && a.Obj("tile") is { } t)
        {
            bool Same(JsonObject x) => x.Obj("tile").Int("a") == t.Int("a") && x.Obj("tile").Int("b") == t.Int("b");
            TableView? F(TableView v) => v.Domino == null || !v.Ui.Bool("myTurn") || !v.Ui.Objs("hand").Any(x => Same(x) && x.Bool("legal")) ? null : v.With(o => { var u = o.Obj("ui")!; u["hand"] = Without(u.Arr("hand")!, Same); u["myTurn"] = false; u["canDraw"] = false; u["canPass"] = false; u["prompt"] = ""; if (o.Obj("domino").Arr("hands")?[seat] is JsonArray h && h.Count > 0) h.RemoveAt(0); });
            if (F(v0) == null) return null; Sounds.DominoTile(); Sounds.MarkLocal("domino"); return F;
        }
        return null;
    }
    static Func<TableView, TableView?>? Chess(TableView v0, JsonObject a)
    {
        var id = a.Str("id"); if (a.Str("op") != "button" || !id.StartsWith("m:")) return null;
        TableView? F(TableView v)
        {
            var ch = v.Ui.Obj("chess"); var m = ch.Objs("moves").FirstOrDefault(x => x.Str("id") == id); if (ch == null || m == null || ch.IntN("color") is not { } me || !v.Ui.Bool("myTurn")) return null;
            return v.With(o =>
            {
                var u = o.Obj("cards")!.Obj("ui")!; var c = u.Obj("chess")!; var b = ChessLogic.After(ChessLogic.Board(c), m.Int("from"), m.Int("to"), m.StrN("promo"));
                c["board"] = new JsonArray(b.Select(x => (JsonNode?)x).ToArray()); c["moves"] = new JsonArray(); c["last"] = J.Of(("from", m.Int("from")), ("to", m.Int("to"))); c["check"] = null; c["side"] = 1 - c.Int("side");
                var who = u.Objs("scores").GetOr(1 - me)?.Str("name") ?? ""; u["myTurn"] = false; u["prompt"] = ""; u["status"] = who == "" ? "" : "دور " + who;
                foreach (var s in u.Objs("seats")) s["turn"] = s.Int("seat") == 1 - me;
                if (o.Obj("chessClock") is { } k && k.IntN("side") == me) k["side"] = 1 - me;
            });
        }
        if (F(v0) == null) return null;
        var c0 = v0.Ui.Obj("chess")!; var m0 = c0.Objs("moves").First(x => x.Str("id") == id); Sounds.CardsFx(new[] { ChessLogic.Sound(ChessLogic.Board(c0), m0) }, null); Sounds.MarkLocal("chess"); return F;
    }
}
public static class ChessLogic
{
    public static List<string?> Board(JsonObject c) => Enumerable.Range(0, 64).Select(i => c.Arr("board")?[i] is { } n && J.AsStr(n) is { Length: > 0 } s ? s : null).ToList();
    static bool Castle(List<string?> b, int f, int t) => b[f]?.EndsWith('K') == true && Math.Abs(t - f) == 2;
    static bool Passant(List<string?> b, int f, int t) => b[f]?.EndsWith('P') == true && f % 8 != t % 8 && b[t] == null;
    public static bool Capture(List<string?> b, int f, int t) => b[t] != null || Passant(b, f, t);
    public static string Sound(List<string?> b, JsonObject m) => Castle(b, m.Int("from"), m.Int("to")) ? "ch-castle" : m.StrN("promo") != null ? "ch-promote" : Capture(b, m.Int("from"), m.Int("to")) ? "ch-capture" : "ch-move";
    public static List<string?> After(List<string?> b0, int f, int t, string? promo)
    {
        var b = b0.ToList(); var p = b[f]; if (p == null) return b;
        var castle = Castle(b, f, t); if (Passant(b, f, t)) b[f / 8 * 8 + t % 8] = null;
        b[t] = promo != null ? p[0] + promo : p; b[f] = null;
        if (castle) { var (rf, rt) = t > f ? (t + 1, t - 1) : (t - 2, t + 1); b[rt] = b[rf]; b[rf] = null; }
        return b;
    }
}
