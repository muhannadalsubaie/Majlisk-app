using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>طاولة البلوت</summary>
public class BalootBoard : Board
{
    int _released = -1; bool _fire; static readonly HashSet<string> Seen = new(); readonly List<(string title, List<Card> cards)> _spots = new(); IDisposable? _spotT; string? _round, _qaid; bool _showRound, _showQaid, _first = true; int _shake; double _sx, _sy; bool _pickOpen;
    public override bool HasLog => true;
    static List<Card> F(JsonObject? o, string k) => Card.List(o.Arr(k)); static List<List<Card>>? Hands(JsonObject? o) => o.Arr("hands")?.Select(x => Card.List(x as JsonArray)).ToList();
    List<(int seat, Card card)> Shown(JsonObject g) { var t = Baloot.Played(g.Arr("trick")); return t.Count == 0 && g.Int("trickNo") > 0 && _released != g.Int("trickNo") && g.Obj("qaidResult") == null ? Baloot.Played(g.Obj("lastTrick").Arr("cards")) : t; }
    Baloot.Text T(TableView v) => new(v, v.Game!, Shown(v.Game!));
    static void Do(TableConn c, string type, params (string, object?)[] p) { var o = J.Of(p); o["type"] = type; c.Act(o); }
    public override void Reset() { _released = -1; _fire = false; _spots.Clear(); _first = true; _round = _qaid = null; _showRound = _showQaid = false; }
    public override void State(TableConn c, TableView v)
    {
        var g = v.Game!; var n = g.Int("trickNo"); if (_first) _released = n; else if (_released != n) App.After(Tracker.TrickHold, () => { _released = n; App.Draw(); });
        var rr = g.Str("phase") == "matchOver" ? null : g.Obj("roundResult")?.Text(); if (rr != _round) { _round = rr; _showRound = false; if (rr != null && !_first) App.After(g.Obj("qaidResult").Bool("free") ? 1700 : g.Obj("qaidResult") != null ? 400 : 1500, () => { _showRound = _round != null; App.Draw(); App.After(3000, () => { _showRound = false; App.Draw(); }); }); }
        var q = g.Obj("qaidResult") is { } z && z.Bool("free") ? z.Text() : null; if (q != _qaid) { _qaid = q; _showQaid = q != null && !_first; if (_showQaid) App.After(1500, () => { _showQaid = false; App.Draw(); }); }
        var pk = g.Obj("qaidPick"); var mine = pk != null && v.Me != null && pk.Int("seat") == v.Me; if (mine && !_pickOpen) { _pickOpen = true; QaidPick.Open(c); } else if (!mine && _pickOpen) { _pickOpen = false; Nav.Close("qaidpick"); }
        if (Session.IsPro && g.Str("phase") == "playing" && n == 1) foreach (var d in g.Objs("declared").Where(d => d.Arr("faces")?.Count > 0)) if (Seen.Add($"{v.Id}|{g.Int("dealer")}|{string.Join(",", g.Ints("scores"))}|{d.Int("seat")}")) { _spots.Add(($"مشروع {v.Name(d.Int("seat"))}: {d.Strs("kinds").Join(" و")}", F(d, "faces"))); if (_spots.Count == 1) Spot(); }
        if (_shake != Tracker.ShakeNo) { _shake = Tracker.ShakeNo; if (!_first) Shake(0); } if (!(g.Obj("actions").Arr("legal")?.Count > 0) && g.Str("phase") != "playing") _fire = false; _first = false;
    }
    void Spot() { _spotT?.Dispose(); _spotT = App.After(4500, () => { if (_spots.Count > 0) _spots.RemoveAt(0); App.Draw(); if (_spots.Count > 0) Spot(); }); }
    void Shake(int i) { var k = Math.Exp(-i * .42) * 15; _sx = i >= 11 ? 0 : k * Math.Sin(i * 2.4 + 1); _sy = i >= 11 ? 0 : k * .6 * Math.Sin(i * 2.9 + 1.3); App.Draw(); if (i < 11) App.After(50, () => Shake(i + 1)); }

    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        var g = v.Game!; var t = T(v); var me = v.Me ?? 0; var shown = Shown(g); var phase = g.Str("phase"); var cx = w / 2; var cy = 62 + (h - 66) / 2 + 22; var cw = Math.Clamp(h * .2, 62, 100); var k = cw / 74; var mid = new List<N?>();
        var sawa = Hands(g.Obj("sawaReveal")); var hc = g.Ints("handCounts"); var q = Card.From(g.Obj("qaba"));
        if (phase is "bidding" or "doubling" or "waraq" && q is { } qb) { mid.Add(U.Txt("ورقة الأرض", 15, "#dfe8df", 600).Hide().Sz(160, 24).With(n => n.Center = true).At(cx - 80, cy - cw * .71 - 26, 2)); mid.Add(Tbl.Card("baloot", qb, cw * 1.05).At(cx - cw * .525, cy - cw * .71, 3).Id("qaba").With(n => n.Pop = true)); }
        var no = (g.Arr("trick")?.Count ?? 0) == 0 && shown.Count > 0 ? g.Int("trickNo") - 1 : g.Int("trickNo"); foreach (var (s, card) in shown) { var (dx, dy, rot) = ((s - me + 4) % 4) switch { 0 => (0.0, 34.0, 3.0), 1 => (62, 0, 9), 2 => (0, -34, -4), _ => (-62, 0, -9) }; mid.Add(Tbl.Card("baloot", card, cw, rot).At(cx + dx * k - cw / 2, cy + dy * k - cw * .71, 3 + shown.FindIndex(x => x.seat == s)).Id($"t{no}:{s}").With(n => n.Pop = true)); }
        var mf = t.Faces(me); if (v.Me != null && mf.Count > 0) { var m = Tbl.Mini("baloot", mf, 40); mid.Add(U.Col(3, U.Txt("مشروعك", 13, Th.Soft, 700).With(n => n.Center = true), m).Hide().At(cx + w * .17, h - 92, 4)); } if (sawa != null && v.Me != null && sawa.GetOr(me) is { Count: > 0 } sm) mid.Add(Tbl.Mini("baloot", sm, 46).At(cx - 46 * (1 + .62 * (sm.Count - 1)) / 2, h - 78, 6));
        if (v.Me != null && Baloot.Notes(g, me) is { Count: > 0 } mn) mid.Add(U.Row(5).Add(mn.Select(x => (N?)U.Row(4, U.Txt(x.text, 14, x.pill ? Th.Ink : "#e8e2d0", 700), x.suit == null ? null : U.Txt(Card.Symbols[x.suit], 15, x.suit is "H" or "D" ? "#b3121d" : "#111111")).P(10, 2).Look(x.pill ? Th.Soft : "#99000000", null, 9))).With(n => { n.Flow = true; n.Justify = A.Center; }).Sz(300, 28).Say("عليك: " + mn.Select(x => x.text).Join()).At(cx - 150, h - 36, 7));
        // ───── لوحات فوق الطاولة
        var won = g.Obj("outcome").Str("status") == "won"; var team = me % 2; string Tn(int a) => $"{v.Name(a)} و{v.Name(a + 2)}";
        if (phase == "matchOver" && won) { var wn = g.Obj("outcome").Int("winner"); var txt = v.Me == null ? $"فاز فريق {Tn(wn)}" : wn == team ? "🎉 فاز فريقك!" : "فاز الفريق الآخر"; mid.Add(Over(txt, 420, cx, cy)); }
        if (g.Obj("qaidPick") is { } pk && pk.Int("seat") != v.Me) mid.Add(Panel(cx, cy, 380, QaidPick.Clock(v, pk), U.Txt($"{v.Name(pk.Int("seat"))} يسجّل على {v.Name(pk.Int("target"))}", 19, null, 700), U.Dim("اللعب متوقف لين يختار", 15))); else if (_showQaid && g.Obj("qaidResult") is { } qr) { var ok = qr.Bool("correct"); mid.Add(Panel(cx, cy, 400, U.Txt(ok ? "تسجيلة صحيحة" : "تسجيلة غلط", 21, ok ? "#7fe0a0" : "#ff7a70", 800), U.Txt($"{v.Name(qr.Int("by"))} سجّل على {v.Name(qr.Int("target"))}: {qr.Str("kind")}", 16), Card.From(qr.Obj("card")) is { } qc ? Tbl.Card("baloot", qc, 84, 0, true) : null).Hide()); }
        else if (_showRound && g.Obj("roundResult") is { } rr) mid.Add(Round(v, rr, team).At(cx - 270, Math.Max(4, cy - 130), 20)); else if (_spots.Count > 0) { var (title, cards) = _spots[0]; mid.Add(Panel(cx, cy, Math.Min(w - 60, cards.Count * 78 + 60), U.Txt(title, 18, Th.Soft, 700), Tbl.Mini("baloot", cards, 70, 1.08)).Hide().Id("spot").With(n => n.Pop = true)); }
        var st = Tbl.Stage(v, w, h, s => Tbl.Seat(c, v, s, sawa != null ? 0 : Math.Min(3, hc.GetOr(s)), Baloot.Notes(g, s), t.Kinds(s) is { Length: > 0 } kk ? "مشروع " + kk : "", sawa?.GetOr(s) ?? t.Faces(s)), mid, "وسط الطاولة: " + t.Trick(), () => Say.Now(t.Trick()), mine: v.Me == null); return U.Canvas(w, h, st.At(_sx, _sy));
    }
    public static N Over(string text, double w, double cx, double cy) => U.Col(8, U.Txt(text, 26, Th.Soft, 800).With(n => n.Center = true)).P(24, 18).Look("#f20b1a14", Th.Gold, 20, 2).Sz(w, null).With(n => { n.Flow = true; n.Shadow = true; n.Pop = true; n.Focusable = true; n.Name = text; }).At(cx - w / 2, cy - 45, 20).Id("over");
    public static N Panel(double cx, double cy, double w, params N?[] c) => U.Col(11, c).P(20, 16).Look("#f50f161d", Th.Gold, 22, 1.5).Sz(w, null).With(n => { n.Align = A.Center; n.Flow = true; n.Shadow = true; }).At(cx - w / 2, Math.Max(4, cy - 105), 20);
    static N Round(TableView v, JsonObject r, int team)
    {
        var pts = r.Ints("points"); var cards = r.Ints("cards"); var tot = r.Ints("total"); List<JsonObject> Pr(int t) => (r.Arr("projects")?.GetAt2(t) as JsonArray).Objs(); var rows = Math.Max(Pr(0).Count, Pr(1).Count); string Nm(int a) => $"{v.Name(a)} و{v.Name(a + 2)}"; var us = pts.GetOr(team); var them = pts.GetOr(1 - team);
        N Half(int t, string lb, bool win) { N It(string a, string b, bool sum = false) => U.Row(6, U.Txt(a, sum ? 17 : 15, sum ? Th.Soft : Th.Text, 700).Fl(), U.Txt(b, sum ? 21 : 17, sum ? "#ffe09a" : "#ffffff", 800).With(n => n.Ltr = true)); var c = U.Col(5, U.Row(8, U.Txt(lb, 19, null, 700).Fl(), U.Txt(pts.GetOr(t).ToString(), 40, "#ffe09a", 800)), new N { Kind = K.Space }.Sz(null, 1).Look(Th.Edge(.5))); var p = Pr(t); for (var i = 0; i < rows; i++) c.Add(i < p.Count ? It(p[i].Str("name"), "+" + p[i].Int("abnat")) : It(" ", " ")); return c.Add(It("الأبناط", cards.GetOr(t).ToString()), new N { Kind = K.Space }.Sz(null, 1).Look(Th.Edge(.5)), It("المجموع", tot.GetOr(t).ToString(), true)).P(18, 12).Look(win ? "diag:#23694a,#0c2a1d" : "diag:#23313f,#0f161d", null, 16).Fl(); }
        return U.Row(4, Half(team, v.Me == null ? Nm(0) : "لنا", us >= them), Half(1 - team, v.Me == null ? Nm(1) : "لهم", them > us)).P(4).Look("#0f161d", "#ffe09a", 20, 2).Sz(540, null).With(n => { n.Flow = true; n.Align = A.Stretch; n.Shadow = true; n.Pop = true; }).Hide().Id("round");
    }
    public override N? Top(TableConn c, TableView v)
    {
        var g = v.Game!; var team = (v.Me ?? 0) % 2; var s = g.Ints("scores"); var r = g.Str("phase") == "matchOver" ? null : g.Obj("roundResult")?.Ints("points"); string Nm(int a) => $"{v.Name(a)} و{v.Name(a + 2)}"; var (a, b) = v.Me == null ? (Nm(0), Nm(1)) : ("لنا", "لهم"); var (us, them) = (s.GetOr(team), s.GetOr(1 - team));
        N Half(string l, int p, int? plus) => U.Row(7, U.Txt(l, 14, Th.Dim, 600), U.Txt(p.ToString(), 25, Th.Gold, 800), plus is { } x ? U.Txt("+" + x, 13, "#80e0a0", 700).With(n => n.Ltr = true) : null); var n = U.Row(16, Half(a, us, r?.GetOr(team)), U.Txt("152", 13, Th.Dim, 700), Half(b, them, r?.GetOr(1 - team))).P(20, 3).Look("#40000000", Th.Gold, 14, 1.6).Sz(null, 52).Say($"النقاط: {a} {us}، {b} {them}. الفوز عند 152").Id("score"); n.Focusable = true; return n;
    }
    static List<(Card c, int i)> Mine(TableView v) { var l = Card.Sort(F(v.Game, "myHand")); l.Reverse(); return l.Select((c, i) => (c, i)).ToList(); }
    public override List<HandItem> Hand(TableConn c, TableView v)
    {
        if (v.Me == null) return new(); var g = v.Game!; var a = g.Obj("actions"); var legal = F(a, "legal").ToHashSet(); var acts = Acts(c, v).Select(x => (x.Label, x.Go)).ToList(); return Mine(v).Select(x => new HandItem(x.c.Suit + x.c.Rank, w => Tbl.Card("baloot", x.c, w), x.c.Label, legal.Contains(x.c), () => Play(c, v, x.c), Actions: acts)).ToList();
    }
    void Play(TableConn c, TableView v, Card k)
    {
        var g = v.Game!; if (!F(g.Obj("actions"), "legal").Contains(k)) { Say.Now(T(v).Turn()); return; } var ct = g.Obj("contract");
        void Send() { Tracker.MineSlam = _fire; if (_fire) { _fire = false; Do(c, "play", ("card", k.Json), ("fire", true)); } else Do(c, "play", ("card", k.Json)); }
        if (g.Obj("actions").Bool("canBaloot") && ct.Str("mode") == "hokm" && ct.Str("trump") == k.Suit && k.Rank is "K" or "Q" && g.Obj("actions").Bool("canBaloot")) Nav.Dialog("bal", () => Ui.Dlg("إعلان مشروع بلوت؟", new N?[] { U.Row(12, U.Btn("نعم", () => { Nav.Close("bal"); Do(c, "declareBaloot"); Send(); }, gold: true).Fl().With(n => n.Default = true), U.Btn("لا", () => { Nav.Close("bal"); Send(); }).Fl()) }, 420)); else Send();
    }
    static readonly string[] HokmKeys = { "H", "J", "K", "U" };
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); if (v.Me == null) { l.AddRange(TablePage.Again(c, v)); return l; } var g = v.Game!; var a = g.Obj("actions"); var hk = 0; var round = g.Int("bidRound", 1);
        foreach (var b in a.Objs("bids")) { var t = b.Str("type"); var key = t switch { "pass" => "B", "sun" => "S", "ashkal" => "A", "qablak" => "Q", "double" => "D", _ => HokmKeys.GetOr(hk++) }; var lb = Baloot.BidLabel(b, round); l.Add(new(lb, () => Do(c, "bid", ("bid", b.DeepClone())), key, t != "pass", t == "hokm" ? "حكم " + Card.Suits.GetValueOrDefault(b.Str("suit"), "") : lb)); }
        if (a.Bool("canPassDouble")) l.Add(new("بس", () => Do(c, "doublePass"), "B")); if (a.Obj("double") is { } d) l.Add(new(d.Str("label"), () => Do(c, "double"), "D", true));
        if (a.Bool("waraqDecision")) { l.Add(new("بس", () => Do(c, "waraq", ("call", false)), "B")); l.Add(new("ورق", () => Do(c, "waraq", ("call", true)), "W", true)); } else if (a.Bool("canWaraq")) l.Add(new("ورق", () => Do(c, "waraq", ("call", true)), "W", true)); if (a.Bool("chooseLock")) { l.Add(new("مقفل", () => Do(c, "doubleLock", ("locked", true)), "K", true)); l.Add(new("مفتوح", () => Do(c, "doubleLock", ("locked", false)), "O", true)); }
        var kinds = a.Strs("declareKinds"); void Show() { if (v.O.Bool("pickProject")) QaidPick.Project(c); else Do(c, "showProject"); } if (kinds.Count > 0) l.Add(new("إعلان مشروع", () => Nav.Dialog("proj", () => Ui.Dlg("نوع مشروعك", kinds.Select(k => (N?)U.Btn(Baloot.ProjectKinds.GetValueOrDefault(k, k), () => { Nav.Close("proj"); Do(c, "declareKind", ("kind", k)); }, gold: true)).Append(Ui.Note(v.O.Bool("pickProject") ? "في اللفة اللي بعدها اضغط «فرش المشروع» وحدد أوراقه بنفسك." : "في اللفة اللي بعدها اضغط «فرش المشروع» وينفرش لحاله.")), 440)), "P", true)); else if (a.Bool("canShowProject")) l.Add(new("فرش المشروع", Show, "P", true)); else if (a.Bool("canProject") && v.O.Bool("manualProjects")) l.Add(new("إعلان مشروع", () => Do(c, "declareProject"), "P", true));
        var qt = a.Ints("qaidTargets"); if (qt.Count > 0) l.Add(new("تسجيلة", () => Nav.Dialog("qt", () => Ui.Dlg("تسجيلة على مين؟", qt.Select(s => (N?)U.Btn(v.Name(s), () => { Nav.Close("qt"); Do(c, "qaidOpen", ("target", s)); }, gold: true)), 420)), "R")); if (a.Bool("canSawa")) l.Add(new("سوا", () => Do(c, "sawa"), "W", true));
        if (g.Obj("qaidPick") is { } pk && pk.Int("seat") == v.Me) l.Add(new("اختر التسجيلة", () => QaidPick.Open(c), "R", true)); l.AddRange(TablePage.Again(c, v)); return l;
    }
    public override string TurnText(TableConn c, TableView v) { var g = v.Game!; return g.Str("phase") == "matchOver" ? "انتهت المباراة" : T(v).Turn(); }
    public override N? Extra(TableConn c, TableView v) => v.Me == null ? null : U.Row(8, Icon("🎁", false, "هدية", "G", () => Gift(c)), Icon("🔥", _fire, _fire ? "النار شغّالة، اضغط لإلغائها" : "النار، ٣٠ عملة", "F", Fire));
    static N Icon(string e, bool on, string say, string key, Action go) => U.Row(0, U.Txt(e, 22)).Sz(50, 44).Look(on ? "#f2731a" : Th.Btn, on ? "#ffa500" : Th.Edge(.5), 12, on ? 2 : 1).Say(say, key).Id("ic" + key).On(go).With(n => n.Justify = A.Center);
    static bool Poor(int price) => Session.P is { Unlimited: false, Coins: { } k } && k < price;
    void Fire() { if (_fire) { _fire = false; Say.Now("انشالت النار"); } else if (Poor(30)) { Say.Now("رصيدك من العملات لا يكفي"); Sounds.Illegal(); Toast.Show("رصيدك من العملات لا يكفي"); } else { _fire = true; Say.Now("النار شغّالة، اختر الورقة اللي ترميها"); } App.Draw(); }
    public static readonly (string id, string name)[] Stickers = { ("donkey", "حمار"), ("camel", "جمل"), ("cow", "بقرة"), ("sheep", "خروف"), ("goat", "تيس"), ("chicken", "دجاجة"), ("turkey", "ديك رومي"), ("duck", "بطة"), ("owl", "بومة"), ("monkey", "قرد"), ("turtle", "سلحفاة"), ("snail", "حلزون"), ("frog", "ضفدع"), ("penguin", "بطريق"), ("zebra", "حمار وحشي"), ("hippo", "فرس النهر"), ("bear", "دب"), ("mouse", "فأر"), ("fly", "ذبانة"), ("cockroach", "صرصور"), ("clown", "مهرج"), ("bottle", "رضّاعة"), ("sleepy", "نايم"), ("whiteflag", "ورقة بيضاء"), ("coffee", "قهوة"), ("teapot", "بريق شاي"), ("egg", "بيض فاسد"), ("tomato", "طماطم"), ("zero", "صفر"), ("trash", "قمامة") };
    static void Gift(TableConn c)
    {
        int? to = null; Nav.Dialog("gift", () =>
        {
            var v = c.View!; var me = v.Me ?? 0; var who = new[] { me + 1, me + 2, me + 3 }.Select(s => s % 4).ToList(); var g = U.Grid(6, 8).Add(Stickers.Select(s => (N?)U.Col(3, U.Img($"img/stk_{s.id}.png", 50, 50).With(n => n.Self = A.Center), U.Txt(s.name, 13, Th.Dim).With(n => n.Center = true)).P(4, 8).Look(Th.Panel, Th.Edge(.2), 12).Say(s.name).Id(s.id).On(() => { if (to == null) Say.Now("اختر الاسم أول"); else if (Poor(2)) Say.Now("رصيدك من العملات لا يكفي"); else { Nav.Close("gift"); c.Send("gift", ("seat", to), ("id", s.id)); } })));
            return Ui.Dlg("إرسال هدية", new N?[] { U.Choice("لمين", who.Select(s => (v.Name(s), to == s, (Action)(() => { to = s; App.Draw(); })))), g, Ui.Note("اختر الاسم، والملصق ينرسل أول ما تضغطه — بعملتين") }, 720);
        });
    }
    public override bool Key(TableConn c, TableView v, Key k) { if (v.Me == null) return false; if (k.Name == "G") { Gift(c); return true; } if (k.Name == "F") { Fire(); return true; } return false; }
    public override void Read(TableConn c, TableView v, string dir) { var t = T(v); Say.Now(dir switch { "Left" => t.Trick(), "Right" => t.Contract(), "Up" => t.Turn(), _ => t.Projects() }); }
    public override void Log(TableView v) => Nav.Dialog("log", () =>
    {
        var l = new List<N?>(); var hs = v.O.Objs("history"); if (hs.Count == 0) l.Add(Ui.Body("لم تنتهِ أي صكة بعد").With(n => n.Focusable = true));
        foreach (var m in hs.GroupBy(h => h.Int("match", 1)).OrderByDescending(x => x.Key))
        {
            var f = m.First().Strs("teams"); l.Add(U.Head($"المباراة {m.Key}: {f.GetOr(0)} {m.Sum(h => h.Ints("points").GetOr(0))}، {f.GetOr(1)} {m.Sum(h => h.Ints("points").GetOr(1))}", 17).With(n => n.Fg = Th.Soft)); var i = 0;
            foreach (var r in m) { i++; var tm = r.Strs("teams"); string P2(string k) => $"{tm.GetOr(0)} {r.Ints(k).GetOr(0)}، {tm.GetOr(1)} {r.Ints(k).GetOr(1)}"; var lv = r.Bool("gahwa") ? "قهوة" : r.Int("level", 1) switch { 2 => "دبل", 3 => "ثري", 4 => "فور", _ => "" }; var lines = new List<string> { $"الصكة {i}: {r.Str("contract")}{(lv != "" ? " " + lv : "")}{(r.IntN("kaboot") != null ? "، كبوت" : "")}.", $"المشتري: {r.Str("buyer")} ({tm.GetOr(r.Int("buyerTeam"))}).", $"الأبناط: {P2("abnat")}.", $"المشاريع: {(r.Ints("projects").Any(x => x != 0) ? P2("projects") : "لا توجد")}.", $"النقاط: {P2("points")}." }; if (r.Obj("qaid") is { } q) lines.Add($"التسجيلة: {q.Str("by")} سجّل على {q.Str("target")}، {q.Str("kind")}، {(q.Bool("correct") ? "صحيحة" : "غلط")}."); l.Add(U.Col(2).Add(lines.Select(x => (N?)U.Txt(x, 15))).P(14, 10).Look(Th.Panel, Th.Edge(.2), 12).Say(lines.Join(" ")).With(n => n.Focusable = true)); }
        }
        return Ui.Dlg("السجل", l, 600);
    });
}
static class JEx2 { public static JsonNode? GetAt2(this JsonArray? a, int i) => a != null && i >= 0 && i < a.Count ? a[i] : null; }

/// <summary>التسجيلة (القيد)، وفرش المشروع باليد</summary>
public static class QaidPick
{
    static readonly (string, string)[] Simple = { ("noRaise", "ما طلع بالحكم"), ("noTrump", "ما دق بالحكم"), ("revoke", "قاطع"), ("lockedLead", "تربيع بحكم مقفل"), ("badSawa", "سوا غلط") }, Free = { ("noTrump", "ما دق بالحكم"), ("noRaise", "ما طلع بالحكم"), ("revoke", "قاطع") };
    static readonly string[] Tricks = { "الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة" };
    public static N Clock(TableView v, JsonObject p) { var end = v.At + p.Long("remainingMs"); var s = Tbl.Left(end); return Tbl.Ring(50, (end - App.Now) / (double)Math.Max(1, p.Long("totalMs", 15000)), s.ToString()).With(n => { n.Hidden = false; n.Name = $"باقي {s} ثانية"; n.Focusable = true; }); }
    static string? _kind; static Card? _card; static bool _sent;
    public static void Open(TableConn c)
    {
        _kind = null; _card = null; _sent = false; Nav.Dialog("qaidpick", () =>
        {
            var v = c.View!; var g = v.Game; if (g.Obj("qaidPick") is not { } p) return Ui.Dlg("تسجيلة", Array.Empty<N?>(), 400); var target = p.Int("target"); var sawaOn = v.O.Bool("sawaOn", true); var hands = p.Arr("hands")?.Select(x => Card.List(x as JsonArray)).ToList();
            void Send(string kind, Card? card) { if (_sent) return; _sent = true; App.After(3000, () => { _sent = false; App.Draw(); }); var o = J.Of(("type", "qaid"), ("target", target), ("kind", kind)); if (card is { } k) o["card"] = k.Json; c.Act(o); App.Draw(); }
            if (hands == null) return Ui.Dlg($"تسجيلة على {v.Name(target)}", new N?[] { U.Row(12, Clock(v, p), U.Txt("اختر نوع الغلط", 17)) }.Concat(Simple.Where(x => x.Item1 != "badSawa" || sawaOn).Select(x => (N?)U.Btn(x.Item2, () => Send(x.Item1, null), gold: true, on: !_sent))), 460);
            var special = new List<(string, string)>(); if (g.Obj("doubling").Bool("locked")) special.Add(("lockedLead", "تربيع بحكم مقفل")); if (g.Obj("sawaReveal") != null && sawaOn) special.Add(("badSawa", "سوا غلط")); var kinds = Free.Concat(v.O.Bool("pickProject") ? new[] { ("badProject", "مشروع غلط") } : Array.Empty<(string, string)>()).Concat(special).ToList(); var noCard = special.Any(x => x.Item1 == _kind); var spread = g.Objs("declared").Where(d => d.Int("seat") == target && d.Arr("faces")?.Count > 0).ToList();
            var hint = noCard ? "ما يحتاج ورقة: اضغط «سجّل»" : _kind != "badProject" ? "اختر نوع الغلط، ثم الورقة اللي تثبته" : spread.Count == 0 ? "ما فرش مشروع" : spread.Select(d => $"فرش {d.Strs("kinds").Join(" و")}: {Card.List(d.Arr("faces")).Select(x => x.Label).Join()}").Join(". ");
            N Pic(Card k, string say, double w = 50) => U.Canvas(w, w * 1.42, Tbl.Card("baloot", k, w, 0, _card == k)).Say(say).Id("q" + say).On(() => { _card = k; App.Draw(); }).With(n => n.Selected = _card == k ? true : null);
            var order = new[] { target }.Concat(Enumerable.Range(0, 4).Where(s => s != target && s != p.Int("seat"))).Append(p.Int("seat")).ToList(); var hg = U.Grid(2, 8).Add(order.Where(s => hands.GetOr(s) is { Count: > 0 }).Select(s => (N?)U.Col(5, U.Txt(s == p.Int("seat") ? v.Name(s) + " (أنت)" : v.Name(s), 15, s == target ? "#ffd968" : null, 700).With(n => n.Heading = true), U.Wrap(5).Add(Card.Sort(hands[s]).AsEnumerable().Reverse().Select(k => (N?)Pic(k, $"{k.Label}، مع {v.Name(s)}")))).P(10, 8).Look(s == target ? Th.Edge(.14) : "#0dffffff", s == target ? Th.Gold : null, 12)));
            var ts = p.Arr("tricks")?.Select(x => Baloot.Played(x as JsonArray)).ToList() ?? new(); var tg = U.Grid(4, 8).Add(ts.Select((t, i) => (N?)U.Col(4, U.Dim("الأكلة " + Tricks.GetOr(i), 13), U.Row(5).Add(t.Select(x => (N?)U.Col(2, Pic(x.card, $"{x.card.Label}، لعبها {v.Name(x.seat)}، الأكلة {Tricks.GetOr(i)}", 46), U.Txt(v.Name(x.seat), 11, x.seat == target ? "#ffd968" : Th.Dim, x.seat == target ? 800 : 500).Hide().Sz(46, null).With(n => { n.Center = true; n.Ellipsis = true; }))))).P(8, 6).Look("#0dffffff", null, 12))); var ct = g.Obj("contract"); var kn = kinds.FirstOrDefault(x => x.Item1 == _kind).Item2;
            var body = new List<N?> { U.Row(14, Clock(v, p), U.Txt(hint, 15, Th.Dim).Fl()), U.Choice("نوع الغلط", kinds.Select(x => (x.Item2, _kind == x.Item1, (Action)(() => { _kind = x.Item1; App.Draw(); })))), U.Head("الأوراق الباقية", 16), hg }; if (ts.Count > 0) { body.Add(U.Head("الأكلات — " + (ct.Str("mode") == "sun" ? "صن" : "حكم " + Card.Suits.GetValueOrDefault(ct.Str("trump"), "")) + "، المشتري " + v.Name(ct.Int("buyer")), 16)); body.Add(tg); }
            body.Add(U.Btn(kn == null ? "اختر النوع والورقة" : noCard ? "سجّل: " + kn : _card is not { } cc ? "اختر الورقة" : $"سجّل: {kn}، {cc.Label}", () => Send(_kind!, noCard ? null : _card), gold: true, on: kn != null && (noCard || _card != null) && !_sent)); return Ui.Dlg($"تسجيلة على {v.Name(target)}", body, Math.Min(1080, Frame.W - 60));
        });
    }
    public static void Project(TableConn c)
    {
        var chosen = new List<Card>(); Nav.Dialog("project", () =>
        {
            var v = c.View!; var g = v.Game!; var left = g.Objs("kindDeclared").Where(k => k.Int("seat") == v.Me).Select(k => k.Str("kind")).ToList(); foreach (var d in g.Objs("declared").Where(d => d.Int("seat") == v.Me)) foreach (var k in d.Strs("kinds")) left.Remove(k);
            return Ui.Dlg("افرش مشروعك", new N?[] { U.Txt("أعلنت: " + left.Join(" و"), 16, Th.Soft, 700), U.Wrap(9).Add(Card.Sort(Card.List(g.Arr("myInitial"))).AsEnumerable().Reverse().Select(k => (N?)U.Canvas(78, 78 * 1.42, Tbl.Card("baloot", k, 78, 0, chosen.Contains(k))).Say(k.Label).Id(k.Label).On(() => { if (!chosen.Remove(k)) chosen.Add(k); App.Draw(); }).With(n => { n.Role = Role.Check; n.Checked = chosen.Contains(k); }))), U.Btn(chosen.Count == 0 ? "حدد أوراق المشروع" : $"افرش {chosen.Count} أوراق", () => { Nav.Close("project"); c.Act(J.Of(("type", "showProject"), ("cards", chosen.Select(k => k.Json).ToList()))); }, gold: true, on: chosen.Count is >= 1 and <= 5), Ui.Note("حدد كل أوراق المشروع بنفسك، ثم اضغط افرش. لو نقصت ورقة أو غلطت يقدر الخصم يسجّل عليك") }, 440);
        });
    }
}
