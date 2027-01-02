using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>شاشة الطاولة: الشريط فوق، والطاولة وورقك وأزرارك، والصوت والدردشة على الجنب</summary>
public static class TablePage
{
    public const double PanelW = 278; static string _draft = ""; static string? _owner, _kind; static bool _ticking, _warned, _had, _netAsked; static Board? _b; static string _medals = "";
    static readonly Dictionary<string, Func<Board>> Boards = new() { ["baloot"] = () => new BalootBoard(), ["tarneeb"] = () => new CardsBoard(), ["trix"] = () => new CardsBoard(), ["konkan"] = () => new CardsBoard(), ["shayeb"] = () => new CardsBoard(), ["lono"] = () => new CardsBoard(), ["n99"] = () => new CardsBoard(), ["scopa"] = () => new CardsBoard(), ["farkle"] = () => new CardsBoard(), ["domino"] = () => new DominoBoard(), ["ludo"] = () => new LudoBoard(), ["jackaroo"] = () => new JackarooBoard(), ["chess"] = () => new ChessBoard(), ["pool"] = () => new PoolBoard() };
    public static string MyUid(TableConn c) => Auth.Uid ?? "local";
    static Board Of(TableView v) { if (_kind != v.Kind || _b == null) { _b?.Reset(); _b = Boards.GetValueOrDefault(v.Kind, () => new BalootBoard())(); _kind = v.Kind; } return _b; }
    public static string Title => Nav.Conn?.View is { } v ? $"{Head(v, Nav.Conn.Local)} - مجلسك" : "الطاولة - مجلسك";
    static string Head(TableView v, bool local) => v.Wait is { } w ? "🏆 " + w.Str("name") : v.Tour is { } t ? $"🏆 {t.Str("name")} — {t.Str("label")} · 👁 {t.Int("watchers")}" : v.Quick != null ? $"⚡ {Games.Title(v.Kind, v.Variant)} — اللعب السريع" : local ? $"{Games.Title(v.Kind, v.Variant)} — بدون نت" : $"{Games.Title(v.Kind, v.Variant)} — {(v.Title != "" ? v.Title : "المالك " + v.OwnerName)}";
    static string Lock(TableView v, bool local) => local || v.Wait != null || v.Tour != null || v.Quick != null ? "" : v.Pinned ? "مقفلة بكلمة مرور" : v.Private ? "طاولة خاصة" : "";

    public static N Build(TableConn c)
    {
        if (c.Kicked != null || c.Closed && c.ClosedHome) { App.Post(() => { if (Nav.Conn == c) { if (c.Kicked is { Length: > 1 } k) Toast.Show(k); Nav.CloseTable(); } }); return U.Col(0); }
        if (c.Closed) return Ui.Page("أُغلقت الطاولة", U.Col(16, Ui.Body("لم يبق أحد على الطاولة، فأُغلقت تلقائياً."), U.Btn("العودة للقائمة الرئيسية", Nav.CloseTable, gold: true).With(n => { n.Self = A.Start; n.Default = true; })));
        if (c.View is not { } v) return Ui.Page("الطاولة", U.Col(16, Ui.Body(c.Connected ? "جارٍ التحميل…" : "جارٍ الاتصال بالطاولة…").With(n => n.Live = true), U.Small("رجوع", Nav.Leave, key: "Esc").With(n => n.Self = A.Start)));
        var side = c.Local ? 0 : PanelW; double w = Frame.W - side, h = Frame.H - 62; var b = v.HasGame ? Of(v) : null; N body;
        if (b != null)
        {
            var hh = b.HandH(v); var bh = b.HasBar ? 68 : 0; var acts = b.Acts(c, v).Concat(Quick(c, v)).ToList(); var tt = b.TurnText(c, v); var hand = b.Hand(c, v); var sh = h - hh - bh; var stage = b.Stage(c, v, w, sh);
            body = U.Col(0, stage.Id("stage:" + v.Kind), hh > 0 ? Tbl.Hand(hand, w, hh, Math.Min(b.CardW, (hh - 40) / 1.42), v.MyTurn && hand.Any(x => x.Legal), tt, b.Fan).Id("hand") : null, bh > 0 ? Bar(v, tt, acts, b.Extra(c, v), w) : null);
        }
        else { body = (v.Wait != null ? TourRoom.Wait(c, v) : v.Tour != null ? TourRoom.Lobby(c, v) : v.Quick != null ? QuickWait(c, v) : Lobby.Build(c, v)).Fl(); body = U.Col(0, body).Id("lobby"); }
        var main = U.Col(0, Top(c, v, b, w), body.Fl()).Sz(w, null); var page = U.Row(0, main, side > 0 ? Panel(c, v) : null).With(n => n.Align = A.Stretch); var st = U.Stack(page); var bg = b != null ? Lk.Bg(v.Kind) : null; if (bg is { Length: > 1 }) st.Bg = "lin:" + bg[0] + "," + bg[1];
        if (!c.Connected && !c.Local) st.Add(Ban("انقطع الاتصال — جارٍ إعادة المحاولة…", 70)); else if (c.NoticeText != "") st.Add(Ban(c.NoticeText, 70)); if (c.TipText != "") st.Add(Ban(c.TipText, 118)); return st;
    }
    static N Ban(string t, double y) => U.Row(0, U.Txt(t, 16, "#ffffff", 700).With(n => n.Center = true)).P(18, 8).Look("#ee14202b", Th.Gold, 14, 1.5).Mg(0, y, 0, 0).With(n => { n.Self = A.Center; n.Z = 8; n.MaxW = 640; n.Hidden = true; n.Pop = true; }).Id("ban" + y);
    static N Top(TableConn c, TableView v, Board? b, double w)
    {
        var head = Head(v, c.Local); var lk = Lock(v, c.Local); var mid = b?.Top(c, v); var l = U.Row(10, U.Btn("القائمة", TableMenu.Open, "F10", icon: "⋯", size: 15), b?.HasLog == true ? U.Btn("السجل", Log, "L", size: 15) : U.Btn("كيفية اللعب", () => HowTo.Open(v.Kind), "F1", size: 15), U.Row(6, lk != "" ? U.Draw(18, 18, P.Str("🔒", 9, 9, 15, "#ffffff")) : null, U.Txt(head, 15, Th.Dim, 600).With(n => { n.Ellipsis = true; n.Hidden = true; }).Fl()).Say(head + (lk == "" ? "" : "، " + lk)).Fl().With(n => { n.Heading = true; n.Role = Role.Header; }));
        return U.Row(10, l.Fl(mid == null ? 1 : 2), mid, mid == null ? null : U.Space()).P(16, 0).Look(Th.Side, Th.Edge(.35)).Sz(null, 62).Id("top");
    }
    static N Bar(TableView v, string turn, List<Act> acts, N? extra, double w)
    {
        var mine = v.Turn == v.Me && v.Me != null; var l = U.Row(10).With(n => n.Justify = A.Center); var tight = acts.Sum(a => a.Label.Length * 10 + 70) > w - 360; foreach (var a in acts) l.Add(U.Btn(a.Label, a.Go, a.Key, a.Gold, a.Say, a.On, tight ? 15 : 17, danger: a.Danger).With(n => { n.H = 48; if (tight) n.P(10, 4); }).Id("act:" + a.Label));
        return U.Row(10, U.Row(6, turn == "" ? null : U.Txt("⏱", 17).Hide(), U.Txt(turn, 17, mine ? Th.Soft : Th.Dim, 700).With(n => n.Lines = 2)).Sz(extra == null && tight ? 130 : 170, null), l.Fl(), U.Row(8, extra).Sz(extra == null ? (tight ? 10 : 170) : 120, null).With(n => n.Justify = A.End)).P(18, 0).Look(Th.Side, Th.Edge(.35)).Sz(null, 68).Id("bar");
    }
    // ───── الصوت والدردشة ─────
    static N Panel(TableConn c, TableView v)
    {
        var col = U.Col(12).P(14, 14).Look(Th.Side, Th.Edge(.25)).Sz(PanelW, null).Id("panel"); var box = U.Col(9, U.Txt("المحادثة الصوتية", 16, null, 700).With(n => n.Heading = true)).P(13, 12).Look(Th.Panel, Th.Edge(.25), 16); var me = MyUid(c);
        if (!v.VoiceAllowed) box.Add(U.Dim("المنظّم قفل الصوت للاعبين."));
        else
        {
            var on = Voice.Joined; var t = Voice.Busy ? "جارٍ الاتصال…" : Voice.Reconnecting ? "جارٍ إرجاعك…" : !on ? "انضم للمحادثة" : Voice.Muted ? "المايك مغلق" : "المايك مفتوح"; var b = U.Row(8, U.Txt("🎙️", 18).Hide(), U.Txt(t, 16, "#ffffff", 700).Fl(), U.Kbd("M")).P(13, 0).Sz(null, 46).Look(!on ? "#33475a" : Voice.Muted ? "#a32222" : "#1f8a4c", null, 13).Id("mic"); b.Click = Voice.Toggle; b.Role = Role.Button; b.Name = on ? Voice.Muted ? "الميكروفون مغلق، افتحه" : "الميكروفون مفتوح، أغلقه" : t; b.Help = "M"; b.Enabled = !Voice.Busy; box.Add(b);
            var mem = U.Wrap(10); foreach (var m in v.Voice) { var mu = m.Muted || !m.Mic; var u = m.Uid; var n = U.Row(4, U.Txt(m.Blocked || v.VoiceBlocked.Contains(u) ? "⛔" : mu ? "🔇" : "🔊", 14), U.Txt(m.Name, 14, Voice.Talking.Contains(u) ? "#7fe0a0" : Th.Dim, 600)).P(4, 2).Say($"{m.Name}، {(mu ? "مايكه مغلق" : "مايكه مفتوح")}{(Mutes.All.ContainsKey(u) ? "، مكتوم عندك" : "")}").Id("v:" + u).With(x => x.Radius = 8); if (u != me) n.On(() => TableMenu.Member(u)); else n.Focusable = true; mem.Add(n); } if (mem.C.Count > 0) box.Add(mem); else box.Add(U.Dim("ما فيه أحد في المحادثة", 13)); if (on) box.Add(U.Small("مغادرة المحادثة", () => Voice.Leave()).With(n => n.Self = A.Start));
        }
        col.Add(box); if (!v.ChatAllowed || Prefs.ChatMode == "off") { col.Add(U.Dim(v.ChatAllowed ? "الدردشة مقفلة من إعداداتك." : "المنظّم قفل الكتابة للاعبين.")); return col; }
        c.ChatSeen = true; var list = U.Col(7).P(0, 2); var i = 0; foreach (var m in c.Chat.TakeLast(80)) { var sys = m.Uid == "system"; var who = sys ? "" : m.Mine ? "أنت" : m.Name; list.Add(U.Col(1, sys ? null : U.Txt(who, 13, m.Mine ? Th.Gold : ProLooks.NameColor(m.Uid) ?? Th.Soft, 700), U.Txt(m.Text, 15, sys ? Th.Dim : null)).P(11, 6).Look(m.Mine ? Th.Edge(.16) : Th.Btn, null, 11).Say(sys ? m.Text : $"{who}: {m.Text}").Id("m" + (c.Chat.Count > 80 ? c.Chat.Count - 80 + i : i)).With(n => n.Focusable = true)); i++; }
        if (i == 0) list.Add(U.Dim("ما فيه رسائل بعد", 14)); col.Add(U.Txt("الدردشة", 16, null, 700).With(n => n.Heading = true), U.Scroll(list).Fl().With(n => n.Stick = true).Id("chatlist"), U.Row(7, U.Input("chat", "اكتب رسالة", _draft, t => { _draft = t; App.Draw(); }, SendChat, 200, hint: "اكتب رسالة…").Fl().With(n => n.Help = "T"), _draft.Trim() == "" ? U.Kbd("T") : U.Small("إرسال", SendChat, true))); return col;
        void SendChat() { if (_draft.Trim() == "") return; c.SendChat(_draft); _draft = ""; App.Draw(); }
    }
    // ───── اللعب السريع ─────
    static string Count(JsonObject q) => q.Int("missing") switch { 0 => "اكتمل العدد", 1 => $"دخل {q.Int("humans")}، باقي لاعب واحد", 2 => $"دخل {q.Int("humans")}، باقي لاعبين", var m => $"دخل {q.Int("humans")}، باقي {m} لاعبين" };
    static long? Ends(TableView v) => v.Quick.LongN("left") is { } l ? v.At + l : null;
    static N QuickWait(TableConn c, TableView v)
    {
        var q = v.Quick!; var n = Ends(v) is { } e ? Tbl.Left(e) : 0; var seats = U.Grid(Math.Min(4, q.Int("size", 4)), 12); for (var i = 0; i < q.Int("size", 4); i++) { var s = v.Seats.GetOr(i); seats.Add(U.Col(7, s == null ? U.Draw(54, 54, P.Oval(27, 27, 26, 26, null, Th.Edge(.5), 1.4, new double[] { 4, 3 }), P.Str("+", 27, 26, 26, Th.Gold)) : Ui.Avatar(v.Uid(i), s.Name, 54), U.Txt(s == null ? "ننتظر لاعب…" : i == v.Me ? $"{s.Name} (أنت)" : s.Name, 15, s == null ? Th.Dim : Th.Text, 600).With(x => x.Center = true)).P(10, 14).Look(s == null ? null : Th.Panel, Th.Edge(s == null ? .25 : .5), 16).With(x => x.Align = A.Center)); }
        return U.Scroll(U.Col(18, Tbl.Ring(140, n / 60.0, n.ToString(), sw: 9).With(x => { x.Self = A.Center; x.Hidden = false; x.Focusable = true; x.Name = $"باقي {n} ثانية"; }), U.Txt(Count(q), 22, Th.Soft, 700).With(x => { x.Center = true; x.Live = true; }), U.Dim("إذا خلص الوقت تكمّل الروبوتات", 15).With(x => x.Center = true), seats, v.Me == null ? null : U.Btn(q.Bool("mine") ? "✓ وافقت، ننتظر الباقين" : "🤖 ابدأ الآن مع البوتات", () => c.Send("quickYes"), "Enter", true, q.Bool("mine") ? "وافقت، ننتظر الباقين" : "ابدأ الآن مع البوتات", !q.Bool("mine")).With(x => { x.Default = true; x.Help = null; }), q.Int("humans") > 1 ? U.Txt($"وافق {q.Arr("yes")?.Count ?? 0} من {q.Int("humans")}", 16).With(x => x.Center = true) : null, U.Btn("خروج", Nav.Leave, danger: true)).P(26, 18).With(x => x.MaxW = 760)).With(x => x.Align = A.Center);
    }
    static IEnumerable<Act> Quick(TableConn c, TableView v)
    {
        if (v.Quick is not { } q || q.Str("phase") != "over" || v.Me == null) yield break; var n = Ends(v) is { } e ? Tbl.Left(e) : 0; yield return new(q.Bool("mine") ? $"✓ وافقت ({q.Arr("yes")?.Count} من {q.Int("humans")})" + (n > 0 ? $" · {n}" : "") : Games.Priced("العب مرة ثانية", 1), () => c.Send("quickYes"), "N", true, q.Bool("mine") ? "وافقت، ننتظر الباقين" : Games.PricedSpoken("العب مرة ثانية"), On: !q.Bool("mine")); yield return new("خروج", Nav.Leave, "X", Danger: true);
    }
    /// <summary>زر «مباراة جديدة» لصاحب الطاولة بعد ما تخلص (اللعب السريع والبطولات لها طريقتها)</summary>
    public static IEnumerable<Act> Again(TableConn c, TableView v, string label = "مباراة جديدة") { if (v.Over && v.Owner == MyUid(c) && v.Quick == null && v.Tour == null) yield return new(label, () => Lobby.Start(c), "N", true); }
    // ───── الأحداث ─────
    public static void Menu() => TableMenu.Open(); public static bool HasLog(TableView v) => v.HasGame && Of(v).HasLog; public static void Log() { if (Nav.Conn?.View is { } v && v.HasGame) Of(v).Log(v); }
    public static void State(TableConn c, TableView v)
    {
        if (_owner != null && _owner != v.Owner && v.Owner != "") Sounds.OwnerChange(); if (v.Owner != "") _owner = v.Owner; if (_kind != null && _kind != v.Kind) Sounds.GameChange(); Mutes.Exempt = v.TourPlayer ? v.Tour.Strs("seats").ToHashSet() : new();
        if (v.HasGame) { Of(v).State(c, v); if (!_had && Nav.Dialogs.Count == 0) App.After(60, () => { if (Nav.Conn == c && v.Me != null && Of(v).Hand(c, v) is { Count: > 0 } l) App.P.Focus("h:" + l[0].Key); }); } else { _kind = v.Kind; _b = null; } if (_had != v.HasGame) { _had = v.HasGame; if (_had) Nav.Close("start"); }
        if (!_ticking) { _ticking = true; Tick(c); }
    }
    static void Tick(TableConn c) => App.After(1000, () =>
    {
        if (Nav.Conn != c) { _ticking = false; return; } var v = c.View; if (v != null)
        {
            if (v.Deadline is { } d && v.ClockLimit > 0) { var l = Tbl.Left(d); if (l > 5) _warned = false; else if (!_warned && l > 0 && v.ClockSeat == v.Me && v.Me != null) { _warned = true; Say.Game("باقي ٥ ثواني"); } App.Draw(); }
            else if (v.ChessClock.Int("mins") > 0 || v.Quick.Has("left") || v.Tour != null && !v.HasGame || v.Wait != null || v.Game.Obj("qaidPick") != null) App.Draw();
            if (Ends(v) is { } e && v.Quick.Str("phase") == "wait" && Tbl.Left(e) is 30 or 10 && v.Quick.Str("phase") == "wait") Say.It($"باقي {Tbl.Left(e)} ثانية");
            if (c.Local && Net.Online && !_netAsked) { _netAsked = true; Say.It("رجع الإنترنت"); Ui.Ask("رجع الإنترنت", "تبي تطلع من الطاولة وترجع للرئيسية عشان تلعب مع أخوياك؟", "نعم", Nav.Leave, false, "لا"); }
        }
        Tick(c);
    });
    public static void Reset() { _draft = ""; _owner = _kind = null; _b?.Reset(); _b = null; _had = _warned = _netAsked = false; _ticking = false; Lobby.Reset(); TourRoom.Reset(); Say.GameMuted = false; }
    public static void StartOffline() => _netAsked = Net.Online;
    public static void AskLeave(Action? then = null)
    {
        var v = Nav.Conn?.View; Nav.Dialogs.RemoveAll(d => d.key == "tmenu"); Ui.Ask("مغادرة الطاولة", v is { Playing: true, Me: not null } ? "المباراة جارية — سيحل روبوت مكانك. هل تريد المغادرة؟" : "هل تريد مغادرة الطاولة؟", "مغادرة", () => { Nav.Leave(); then?.Invoke(); });
    }
    public static bool Keys(Key k)
    {
        if (Nav.Conn is not { } c || Nav.Dialogs.Count > 0) return false; if (k.Name is "F10" or "Esc") { if (c.View == null) Nav.Leave(); else TableMenu.Open(); return true; } if (c.View is not { } v) return false; if (k.Name == "F1") { HowTo.Open(v.Kind); return true; }
        if (k.Ctrl) { if (k.Name is "Left" or "Right" or "Up" or "Down" && v.HasGame) { var b0 = Of(v); b0.Read(c, v, k.Name); return true; } return false; } if (k.Name == "M" && !k.Shift) { Voice.Toggle(); return true; } if (k.Name == "T") { if (!App.P.Focus("chat")) Say.Now(c.Local ? "الدردشة تحتاج إنترنت" : "الدردشة مقفلة"); return true; }
        if (!v.HasGame) { if (k.Name == "Enter" && v.Owner == MyUid(c) && v.Tour == null && v.Quick == null && v.Wait == null && v.StartCounts.Contains(v.Seats.Count(s => s != null))) { Lobby.Start(c); return true; } return false; }
        var b = Of(v); if (b.Key(c, v, k)) return true; if (k.Name == "L" && b.HasLog) { b.Log(v); return true; }
        foreach (var a in b.Acts(c, v).Concat(Quick(c, v))) if (a.Key == k.Name) { if (a.On) { Say.CutNext(); a.Go(); } return true; }
        if (k.Name.Length == 1 && k.Name[0] is >= '1' and <= '9') { var l = b.Hand(c, v); var i = k.Name[0] - '1'; if (i < l.Count) App.P.Focus("h:" + l[i].Key); else Say.Now("ما فيه ورقة بهالرقم"); return true; } return false;
    }
}
