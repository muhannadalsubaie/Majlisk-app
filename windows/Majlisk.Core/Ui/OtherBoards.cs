using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
namespace Majlisk;
/// <summary>الدومينو: الخط يبدأ من الوسط ويمشي يمين ويسار ويلف مع الحواف</summary>
public class DominoBoard : Board
{
    JsonObject? _side; bool _lock; (int, int) _last;
    public override bool Fan => false; public override double CardW => 84; public override bool HasLog => true; public override double HandH(TableView v) => v.Me == null ? 0 : 172;
    static JsonObject D(TableView v) => v.Domino ?? new(); static int Players(TableView v) => D(v).Obj("rules").Int("players", 4);
    static readonly (double, double)[][] Pips = { Array.Empty<(double, double)>(), new[] { (.5, .5) }, new[] { (.25, .25), (.75, .75) }, new[] { (.25, .25), (.5, .5), (.75, .75) }, new[] { (.25, .25), (.75, .25), (.25, .75), (.75, .75) }, new[] { (.25, .25), (.75, .25), (.5, .5), (.25, .75), (.75, .75) }, new[] { (.25, .2), (.75, .2), (.25, .5), (.75, .5), (.25, .8), (.75, .8) } };
    /// <summary>حجر: بالطول a فوق وb تحت، وبالعرض a يمين وb يسار (مثل التطبيق)</summary>
    public static N Tile(int a, int b, bool up, double u, bool back = false)
    {
        var l = Lk.Tile; double w = up ? u : 2 * u, h = up ? 2 * u : u; var p = new List<P> { P.Rect(.5, .5, w - 1, h - 1, l[0], u * .18, l[2], 1.2) }; if (!back)
        {
            if (up) p.Add(P.Line(w * .12, u, w * .88, u, l[1], 1.4)); else p.Add(P.Line(u, h * .12, u, h * .88, l[1], 1.4)); void Half(int n, double x, double y) { foreach (var (px, py) in Pips[Math.Clamp(n, 0, 6)]) p.Add(P.Circle(x + px * u, y + py * u, u * .1, l[1])); }
            if (up) { Half(a, 0, 0); Half(b, 0, u); } else { Half(a, u, 0); Half(b, 0, 0); }
        }
        return U.Draw(w, h, p.ToArray()).With(n => n.Shadow = u > 20);
    }
    record Spot(double X, double Y, bool Up, int A, int B, string Id);
    static (int a, int b) Orient(JsonObject p) { var t = p.Obj("tile"); int a = t.Int("a"), b = t.Int("b"), o = p.Int("outer"); if (p.Str("side") == "first") return (a, b); var inner = a == o ? b : a; return p.Str("side") == "right" ? (inner, o) : (o, inner); }
    static List<Spot>? Spiral(List<JsonObject> line, double W, double H, double u)
    {
        var o = new List<Spot>(); if (line.Count == 0) return o; var f = Math.Max(0, line.FindIndex(p => p.Str("side") == "first")); double S = u, L = 2 * u, g = 2, m = u * .4, cx = W / 2, cy = H / 2; var (fa, fb) = Orient(line[f]); var fd = fa == fb; double c0w = fd ? S : L, c0h = fd ? L : S, c0x = cx - c0w / 2, c0y = cy - c0h / 2;
        string Id(JsonObject p) => $"t{p.Obj("tile").Int("a")}{p.Obj("tile").Int("b")}"; o.Add(new(c0x, c0y, fd, fd ? fa : fb, fd ? fb : fa, Id(line[f]))); bool Fits(double x, double y, double w, double h) => x >= m && y >= m && x + w <= W - m && y + h <= H - m;
        bool Run(IEnumerable<JsonObject> tiles, int side)
        {
            var turns = side > 0 ? new[] { (1, 0), (0, -1), (-1, 0), (0, -1), (1, 0) } : new[] { (-1, 0), (0, 1), (1, 0), (0, 1), (-1, 0) }; var ti = 0; var d = turns[0]; double lx = c0x, ly = c0y, lw = c0w, lh = c0h, c = cy;
            foreach (var p in tiles)
            {
                var (ta, tb) = Orient(p); int inner = side > 0 ? ta : tb, outer = side > 0 ? tb : ta; var dbl = ta == tb; double x, y, w, h;
                if (d.Item2 == 0) { w = dbl ? S : L; h = dbl ? L : S; x = d.Item1 > 0 ? lx + lw + g : lx - g - w; y = c - h / 2; } else { w = dbl ? L : S; h = dbl ? S : L; y = d.Item2 > 0 ? ly + lh + g : ly - g - h; x = c - w / 2; }
                if (!Fits(x, y, w, h))
                {
                    if (ti + 1 >= turns.Length) return false; var nx = turns[ti + 1]; if (d.Item2 == 0) { x = d.Item1 > 0 ? lx + lw - S : lx; y = nx.Item2 < 0 ? ly - g - L : ly + lh + g; w = S; h = L; } else { x = nx.Item1 > 0 ? lx + lw + g : lx - g - L; y = d.Item2 < 0 ? ly : ly + lh - S; w = L; h = S; }
                    if (!Fits(x, y, w, h)) return false; ti++; d = turns[ti]; c = d.Item2 != 0 ? x + S / 2 : y + S / 2;
                }
                var (a, b) = d.Item1 > 0 ? (outer, inner) : d.Item1 < 0 ? (inner, outer) : d.Item2 < 0 ? (outer, inner) : (inner, outer); var at = new Spot(x, y, h > w, a, b, Id(p)); foreach (var q in o) { double qw = q.Up ? S : L, qh = q.Up ? L : S; if (x < q.X + qw - 1 && q.X < x + w - 1 && y < q.Y + qh - 1 && q.Y < y + h - 1) return false; } o.Add(at); lx = x; ly = y; lw = w; lh = h;
            }
            return true;
        }
        return Run(line.Skip(f + 1), 1) && Run(line.Take(f).Reverse(), -1) ? o : null;
    }
    static string Turn(TableView v) { var d = D(v); var t = d.Int("turn"); return d.Str("phase") switch { "chooseStarter" => d.IntN("chooser") == v.Me ? "دورك: اختر من يبدأ، أنت أو شريكك" : $"{v.Name(d.Int("chooser"))} يختار من يبدأ", "matchOver" => "انتهت المباراة", "playing" => t == v.Me ? "دورك" : "دور " + v.Name(t), _ => "انتهت الصكة، الصكة التالية بعد لحظات" }; }
    public override string TurnText(TableConn c, TableView v) => _side != null ? "القطعة تصلح على الطرفين: وش تبي تصير الجهتين؟" : _lock ? "قفلة: عادي أو دبل؟" : Turn(v);
    public override void State(TableConn c, TableView v) { if (!v.Ui.Bool("myTurn") || D(v).Str("phase") != "playing") { _side = null; _lock = false; } } public override void Reset() { _side = null; _lock = false; }
    static void Act(TableConn c, params (string, object?)[] p) { Say.CutNext(); c.Send("domino", ("action", J.Of(p))); }
    public override N? Top(TableConn c, TableView v)
    {
        var u = v.Ui; var s = D(v).Ints("scores"); var nm = u.Strs("sideNames"); var my = u.Int("mySide", -1); var n = U.Row(18).P(18, 3).Look("#40000000", Th.Gold, 14, 1.6).Sz(null, 52).Say(u.Str("scoreText")).Id("score"); n.Focusable = true; for (var i = 0; i < s.Count; i++) n.Add(U.Row(7, U.Txt(i == my && Players(v) == 4 ? "فريقك" : nm.GetOr(i) ?? "", 14, Th.Dim, 600).With(t => { t.Ellipsis = true; t.MaxW = 120; }), U.Txt(s[i].ToString(), 21, i == my ? Th.Gold : Th.Text, 800))); return n;
    }
    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        var d = D(v); var u = v.Ui; var n = Players(v); var line = d.Objs("line"); var mid = new List<N?>(); var idx = Enumerable.Range(0, n).ToList(); var side = n > 2 ? 86.0 + 62 : 72; double fx = side, fw = w - side * 2, fy = 62 + 15, fh = h - 66 - 30 - 30; var hands = d.Arr("hands"); var ph = d.Str("phase");
        if (n != 3) { fy += 84; fh -= 84; } var k = 38.0; var sp = Spiral(line, fw, fh, k); while (sp == null && k > 9) sp = Spiral(line, fw, fh, k -= .5); foreach (var s in sp ?? new()) mid.Add(Tile(s.A, s.B, s.Up, k).At(fx + s.X, fy + s.Y, 4).Id(s.Id).With(x => { x.Pop = true; x.Anim = .2; }));
        if (line.Count == 0 && ph == "playing") mid.Add(U.Txt("الطاولة فارغة", 18, Th.Dim, 600).Hide().Sz(300, null).With(t => t.Center = true).At(w / 2 - 150, fy + fh / 2, 3)); if (u.Obj("ends") is { } e) mid.Add(CardsBoard.Lbl($"يمين {e.Int("right")} — يسار {e.Int("left")}{(d.Arr("boneyard")?.Count is > 0 and var bn ? $" — في البنك {bn}" : "")}", 330).At(w / 2 - 165, h - 42, 5));
        if (ph != "playing") mid.Add(BalootBoard.Over(Turn(v), 480, w / 2, fy + fh / 2)); var me = v.Me ?? -1; N Seat(int s) { var cnt = (hands?[s] as JsonArray)?.Count ?? 0; var pr = me >= 0 && n == 4 && s == (me + 2) % 4; return Tbl.Seat(c, v, s, 0, null, $"{(pr ? "شريكك، " : "")}{cnt} قطع", null, null, cnt.ToString()); }
        return CardsBoard.Ring(v, w, h, idx, me, Seat, mid, $"{u.Str("lineText")}. {u.Str("endsText")}", true, () => Say.Now(u.Str("endsText")));
    }
    public override List<HandItem> Hand(TableConn c, TableView v)
    {
        var mine = v.Ui.Bool("myTurn"); return v.Ui.Objs("hand").Select(x => { var t = x.Obj("tile"); int a = t.Int("a"), b = t.Int("b"); var legal = x.Bool("legal"); return new HandItem($"{a}{b}", cw => U.Canvas(cw, cw * 1.42, Tile(a, b, true, cw * .71).At(cw * .145, 0)).Hide(), x.Str("label"), legal, () =>
        {
            if (!mine) Say.Now("ليس دورك"); else if (!legal) Sounds.Illegal(); else if (x.Bool("askSide")) { _lock = false; _side = x; App.Draw(); App.Post(() => App.P.Focus("act:" + Acts(c, v)[0].Label)); Say.Now("القطعة تصلح على الطرفين: وش تبي تصير الجهتين؟"); } else Play(c, t!, null);
        }, _side == x); }).ToList();
    }
    void Play(TableConn c, JsonObject t, string? side) { _side = null; Sounds.DominoTile(); Sounds.MarkLocal("domino"); var a = J.Of(("type", "play"), ("tile", t.DeepClone())); if (side != null) a["side"] = side; Say.CutNext(); c.Send("domino", ("action", a)); }
    static void Jala(TableConn c, TableView v) { var u = v.Ui; if (!u.Bool("myTurn")) Say.Now("ليس دورك"); else if (u.Bool("canPass")) Act(c, ("type", "pass")); else Say.Now(u.Bool("canDraw") ? "ما تقدر تجلي، اسحب من البنك" : "ما تقدر تجلي، عندك قطعة تصلح"); }
    static void DrawOrJala(TableConn c, TableView v) { if (v.Ui.Bool("myTurn") && v.Ui.Bool("canDraw")) Act(c, ("type", "draw")); else Jala(c, v); }
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); var u = v.Ui; var d = D(v); if (v.Me == null) return l; var e = u.Obj("ends");
        if (_side != null && e != null) { var t = _side.Obj("tile")!; l.Add(new($"الجهتين {e.Int("left")}", () => Play(c, t, "right"), "1", true)); l.Add(new($"الجهتين {e.Int("right")}", () => Play(c, t, "left"), "2", true)); l.Add(new("تراجع", () => { _side = null; App.Draw(); }, "0")); }
        else if (_lock) { void Lk1(bool dbl) { _lock = false; Sounds.DominoLockKind(dbl); Sounds.MarkLocal("lock"); Act(c, ("type", "lock"), ("double", dbl)); } l.Add(new("قفلة عادي", () => Lk1(false), "1", true)); l.Add(new("قفلة دبل", () => Lk1(true), "2", true)); l.Add(new("تراجع", () => { _lock = false; App.Draw(); }, "0")); }
        else if (u.Objs("starterOptions") is { Count: > 0 } so) { var i = 1; foreach (var s in so) l.Add(new(s.Str("text"), () => Act(c, ("type", "starter"), ("starter", s.Int("seat"))), (i++).ToString(), true)); }
        else if (d.Str("phase") == "playing")
        {
            var can = u.Bool("canDraw") || u.Bool("canPass"); var call = u.StrN("myLockCall"); if (d.Obj("rules").Bool("boneyard", Players(v) < 4) || u.Bool("canDraw") || d.Arr("boneyard")?.Count > 0) l.Add(new("سحب من البنك", () => { if (!u.Bool("myTurn")) Say.Now("ليس دورك"); else if (u.Bool("canDraw")) Act(c, ("type", "draw")); else Say.Now(d.Arr("boneyard")?.Count is null or 0 ? "البنك فاضي" : "ما تحتاج تسحب، عندك قطعة تصلح"); }, u.Bool("canPass") ? null : "D", u.Bool("canDraw")));
            l.Add(new("جلا", () => Jala(c, v), l.Count == 0 || u.Bool("canPass") ? "D" : null, u.Bool("canPass"))); l.Add(new(call == "double" ? "قفلة دبل معلنة" : call != null ? "قفلة معلنة" : "قفلة", () => { if (call != null) Say.Now("أعلنت القفلة، العب حجرك"); else if (u.Bool("canLock")) { Sounds.DominoLock(); _lock = true; App.Draw(); Say.Now("قفلة: عادي أو دبل؟"); } else Say.Now(!u.Bool("myTurn") ? "القفلة بس في دورك" : u.Str("lockText") is { Length: > 0 } t ? t : "ما تقدر تعلن قفلة الحين"); }, "K", u.Bool("canLock")));
        }
        l.AddRange(TablePage.Again(c, v)); return l;
    }
    public override void Read(TableConn c, TableView v, string dir) { if (dir == "Left") Say.Now(v.Ui.Str("endsText")); else if (dir == "Up") Say.Now(Turn(v)); else if (dir == "Right") Log(v); else DrawOrJala(c, v); }
    int _page = -1;
    public override void Log(TableView v)
    {
        _page = -1; Nav.Dialog("dlog", () => { var l = Nav.Conn?.View?.O.Objs("dominoLog") ?? new(); if (l.Count == 0) return Ui.Dlg("السجل", new N?[] { Ui.Note("ما فيه حركات بعد.") }); if (_page < 0 || _page >= l.Count) _page = l.Count - 1; var e = l[_page]; var lines = e.Strs("lines"); var body = new List<N?>(); if (lines.Count == 0) body.Add(Ui.Note("ما انلعبت حجار في هذه الجولة بعد.")); else body.Add(U.Col(7).Add(lines.Select(x => (N?)U.Txt(x, 17)))); body.Add(U.Row(10, _page > 0 ? U.Btn("الجولة السابقة", () => { _page--; App.Draw(); }) : null, _page < l.Count - 1 ? U.Btn("الجولة التالية", () => { _page++; App.Draw(); }) : null)); return Ui.Dlg($"سجل الجولة {e.Int("hand")}{(_page == l.Count - 1 ? " (الحالية)" : "")}", body.ToArray()); });
    }
}

/// <summary>اللودو</summary>
public class LudoBoard : Board
{
    public static readonly string[] Cols = { "#d9453b", "#2f7fd8", "#e6b422", "#2ea661" }, Names = { "الأحمر", "الأزرق", "الأصفر", "الأخضر" }, Places = { "الأول", "الثاني", "الثالث", "الرابع" };
    static readonly int[] Starts = { 0, 13, 26, 39 }; static readonly HashSet<int> Safe = new() { 0, 8, 13, 21, 26, 34, 39, 47 }; const int Fin = 56, Last = 50; const double Step = .22; static readonly List<(double r, double c)> Track = MakeTrack();
    static List<(double, double)> MakeTrack() { var l = new List<(double, double)>(); for (var i = 1; i <= 5; i++) l.Add((6, i)); for (var i = 5; i >= 0; i--) l.Add((i, 6)); l.Add((0, 7)); for (var i = 0; i <= 5; i++) l.Add((i, 8)); for (var i = 9; i <= 14; i++) l.Add((6, i)); l.Add((7, 14)); for (var i = 14; i >= 9; i--) l.Add((8, i)); for (var i = 9; i <= 14; i++) l.Add((i, 8)); l.Add((14, 7)); for (var i = 14; i >= 9; i--) l.Add((i, 6)); for (var i = 5; i >= 0; i--) l.Add((8, i)); l.Add((7, 0)); l.Add((6, 0)); return l; }
    static (double r, double c) Home(int o, int i) => o switch { 0 => (7, 1 + i), 1 => (1 + i, 7), 2 => (7, 13 - i), _ => (13 - i, 7) };
    static readonly (double r, double c)[] Yards = { (0, 0), (0, 9), (9, 9), (9, 0) }, YardSpots = { (2.5, 2.5), (2.5, 3.5), (3.5, 2.5), (3.5, 3.5) }, Mid = { (7, 6.25), (6.25, 7), (7, 7.75), (7.75, 7) };
    static (double r, double c) Cell(int o, int i, int p) { if (p == -1) return (Yards[o].r + YardSpots[i].r - .5, Yards[o].c + YardSpots[i].c - .5); if (p == Fin) { var m = Mid[o]; double dx = m.r - 7, dy = m.c - 7, len = Math.Max(.01, Math.Sqrt(dx * dx + dy * dy)), k = (i - 1.5) * .42; return (m.r - dy / len * k, m.c + dx / len * k); } return p > Last ? Home(o, Math.Min(4, p - Last - 1)) : Track[(Starts[o] + p) % 52]; }
    static JsonObject L(TableView v) => v.Ludo ?? new(); static List<List<int>> Tokens(JsonObject l) => (l.Arr("tokens") ?? new()).Select(a => (a as JsonArray ?? new()).Select(x => (int)(J.AsNum(x) ?? -1)).ToList()).ToList();
    readonly Dictionary<(int, int), int> _show = new(); readonly Dictionary<int, int> _rolls = new(); string _sig = ""; int _seq = -1, _die; bool _first = true; string _phase = ""; int _spin, _run;
    public override double HandH(TableView v) => 0; public override bool HasLog => true; public override void Reset() { _show.Clear(); _rolls.Clear(); _sig = ""; _seq = -1; _first = true; _run++; _die = 0; _phase = ""; }
    public override void State(TableConn c, TableView v)
    {
        var l = L(v); var lr = l.Obj("lastRolled"); var m = l.Obj("lastMove"); var sig = m.Text(); var ph = l.Str("phase"); if (lr != null && lr.Int("seq") != _seq) { _seq = lr.Int("seq"); _rolls[lr.Int("seat")] = lr.Int("roll"); _spin++; } else if (lr == null && m.IntN("roll") is { } rr) _rolls[m.Int("seat")] = rr;
        if (sig != _sig) { var was = _sig; _sig = sig; if (!_first && m.Obj("token") is { } t) Hop(m!, t.Int("owner"), t.Int("index"), _phase != "move" ? 600 : 0); } var key = ph + l.Int("turn") + v.Ui.Arr("options").Text(); if (key != _opt) { _opt = key; if (v.Ui.Bool("myTurn") && v.Me != null) App.After(120, () => { if (Nav.Conn == c && Nav.Dialogs.Count == 0 && c.View is { } x && Acts(c, x) is { Count: > 0 } a) App.P.Focus("act:" + a[0].Label); }); } _phase = ph; _first = false;
    }
    string _opt = "";
    void Hop(JsonObject m, int o, int i, int wait)
    {
        var run = ++_run; _show.Clear(); var from = m.IntN("from") ?? -1; var to = m.IntN("to") ?? -1; var path = from == -1 ? new List<int> { to } : Enumerable.Range(from + 1, Math.Max(0, to - from)).ToList(); _show[(o, i)] = from; var caps = m.Objs("captured"); foreach (var k in caps) { var p = L(Nav.Conn!.View!).Arr("tokens"); _show[(k.Int("owner"), k.Int("index"))] = Back(k.Int("owner"), o, to); }
        var n = 0; foreach (var p in path) { var q = p; App.After(wait + n++ * (int)(Step * 1000) + 1, () => { if (run != _run) return; _show[(o, i)] = q; App.Draw(); }); } App.After(wait + n * (int)(Step * 1000) + 60, () => { if (run != _run) return; _show.Clear(); App.Draw(); });
    }
    /// <summary>مكان المأكول على مساره هو (نفس الخانة اللي وصلها الآكل)</summary>
    static int Back(int owner, int o, int to) => to is < 0 or > Last ? -1 : (Starts[o] + to - Starts[owner] + 52) % 52;
    static void Act(TableConn c, params (string, object?)[] p) { Say.CutNext(); c.Send("ludo", ("action", J.Of(p))); }
    static List<JsonObject> Opts(TableView v) => v.Ui.Bool("myTurn") && L(v).Str("phase") == "move" ? v.Ui.Objs("options") : new(); int Die(List<JsonObject> o) => o.Any(x => x.Int("die") == _die) ? _die : o.FirstOrDefault().Int("die");
    void Move(TableConn c, JsonObject o) { _die = 0; var a = J.Of(("type", "move"), ("token", o.Int("token"))); if (o.Has("die")) a["die"] = o.Int("die"); Say.CutNext(); c.Send("ludo", ("action", a)); }
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); if (v.Me == null) return l; if (v.Ui.Bool("canRoll")) l.Add(new("ارمِ النرد", () => Act(c, ("type", "roll")), "R", true)); var o = Opts(v); var ds = o.Select(x => x.Int("die")).Distinct().ToList(); var die = Die(o);
        foreach (var x in o.Where(x => x.Int("die") == die).OrderBy(x => x.Int("token"))) { var x1 = x; l.Add(new($"حجر {x.Int("token") + 1}", () => Move(c, x1), (x.Int("token") + 1).ToString(), true, x.Str("text"))); } if (ds.Count > 1) foreach (var d in ds) { var d1 = d; l.Add(new((d == die ? "✓ " : "") + $"بالـ{d}", () => { _die = d1; App.Draw(); Say.Now($"بالـ{d1}، محدد"); }, d == ds[(ds.IndexOf(die) + 1) % ds.Count] ? "D" : null, false, $"بالـ{d}{(d == die ? "، محدد" : "")}")); }
        l.AddRange(TablePage.Again(c, v, "لعبة جديدة")); return l;
    }
    public override bool Key(TableConn c, TableView v, Key k) { if (v.Me == null || k.Name.Length != 1 || k.Name[0] is < '1' or > '4' || v.Over) return false; var o = Opts(v); var d = Die(o); if (o.FirstOrDefault(x => x.Int("die") == d && x.Int("token") == k.Name[0] - '1') is { } x) Move(c, x); else Say.Now(!v.Ui.Bool("myTurn") ? "ليس دورك" : v.Ui.Bool("canRoll") ? "ارمِ النرد أولاً" : "هالحجر ما يتحرك"); return true; }
    public override void Read(TableConn c, TableView v, string dir) { var u = v.Ui; if (dir == "Down") Log(v); else if (dir == "Up") Say.Now(u.Str("turnText")); else if (dir == "Left") Say.Now(u.Str("diceText")); else if (u.Bool("canRoll")) Act(c, ("type", "roll")); else Say.Now(u.Bool("myTurn") ? "اختر الحجر أولاً" : u.Str("turnText")); }
    public override void Log(TableView v) => Nav.Dialog("dlog", () => Ui.Dlg("أماكن الأحجار", (Nav.Conn?.View?.Ui.Objs("positions") ?? new()).Select(p => (N?)U.Col(4, U.Row(8, U.Draw(14, 14, P.Circle(7, 7, 6.5, Cols[p.Int("color") % 4])), U.Head($"{p.Str("name")}، {Names[p.Int("color") % 4]}", 18))).Add(p.Strs("tokens").Select(t => (N?)U.Txt(t, 16)))).ToArray()));
    public override string TurnText(TableConn c, TableView v) { var u = v.Ui; return v.Over ? "انتهت اللعبة" : u.Bool("myTurn") ? u.Bool("canRoll") ? "دورك، ارمِ النرد" : "دورك، اختر الحجر" : base.TurnText(c, v); }
    public static N Dice(int? v, string col, double s, bool glow = false) { var n = CardsBoard.Die("ludo", v ?? 0, s, glow); n.Pic![0] = P.Rect(1.5, 1.5, s - 3, s - 3, Lk.Dice("ludo")[0], s * .19, glow ? "#ffd968" : col, glow ? 4 : s * .055); return n; }
    static (double x, double y) Rot((double r, double c) q, int t, double u) { for (var i = 0; i < t; i++) q = (q.c, 14 - q.r); return (q.c * u + u / 2, q.r * u + u / 2); }
    static P Star(double x, double y, double r, string f) { var a = new double[20]; for (var k = 0; k < 10; k++) { var rr = k % 2 == 0 ? r : r * .45; var t = -Math.PI / 2 + k * Math.PI / 5; a[k * 2] = x + rr * Math.Cos(t); a[k * 2 + 1] = y + rr * Math.Sin(t); } return P.Poly(f, null, 0, a); }
    static List<P> BoardPic(double size, int turns, HashSet<int> seats)
    {
        var u = size / 15; var p = new List<P> { P.Rect(0, 0, size, size, "#0b241b", u * .6) }; string Fade(string c, bool on) => on ? c : "#4c" + c[1..]; for (var o = 0; o < 4; o++) { var on = seats.Contains(o); var (ax, ay) = Rot(Yards[o], turns, u); var (bx, by) = Rot((Yards[o].r + 5, Yards[o].c + 5), turns, u); double x0 = Math.Min(ax, bx) - u / 2, y0 = Math.Min(ay, by) - u / 2; p.Add(P.Rect(x0 + 1, y0 + 1, 6 * u - 2, 6 * u - 2, Fade(Cols[o], on), u * .45)); p.Add(P.Rect(x0 + u, y0 + u, 4 * u, 4 * u, "diag:#52ffffff,#00000000,#52000000", u * .35)); foreach (var s in YardSpots) { var (x, y) = Rot((Yards[o].r + s.r - .5, Yards[o].c + s.c - .5), turns, u); p.Add(P.Circle(x, y, u * .42, on ? "#4c000000" : "#26000000", "#38ffffff", u * .04)); } }
        for (var i = 0; i < 52; i++) { var (x, y) = Rot(Track[i], turns, u); var st = Array.IndexOf(Starts, i); p.Add(P.Rect(x - u / 2 + .5, y - u / 2 + .5, u - 1, u - 1, st >= 0 ? Cols[st] : "#f8f3e3", 0, "#550d2b20", 1)); if (Safe.Contains(i) && st < 0) p.Add(Star(x, y, u * .36, "#440d2b20")); p.Add(P.Str((i + 1).ToString(), x, y, u * .38, st >= 0 ? "#ffffff" : "#c80d2b20")); }
        for (var o = 0; o < 4; o++) for (var i = 0; i < 5; i++) { var (x, y) = Rot(Home(o, i), turns, u); p.Add(P.Rect(x - u / 2 + .5, y - u / 2 + .5, u - 1, u - 1, Cols[o], 0)); }
        double L0 = 6 * u, R0 = 9 * u, M = 7.5 * u; for (var o = 0; o < 4; o++) { var (x, y) = Rot(Home(o, 4), turns, u); var q = x < L0 ? (L0, L0, L0, R0) : x > R0 ? (R0, L0, R0, R0) : y < L0 ? (L0, L0, R0, L0) : (L0, R0, R0, R0); p.Add(P.Poly(Cols[o], null, 0, q.Item1, q.Item2, q.Item3, q.Item4, M, M)); } return p;
    }
    static string Mix(string a, string b, double t) => Col.Mix(a, b, t);
    static N Pawn(string c, double u, double k, bool gold) { var s = u * 1.3; double x = s / 2, y = s / 2, r = u * .36 * k; var dk = Mix(c, "#000000", .55); var lt = Mix(c, "#ffffff", .55); var p = new List<P>(); if (gold) p.Add(P.Circle(x, y, u * .52, "#55ffd968", "#ffd968", u * .12)); p.Add(P.Oval(x, y + r * .55, r * .95, r * .38, "#59000000")); p.Add(P.Oval(x, y + r * .4, r * .95, r * .45, $"lin:{c},{dk}")); p.Add(P.Circle(x, y - r * .3, r * .78, $"rad:{lt},{c},{dk}", "#55000000", u * .035)); p.Add(P.Circle(x - r * .28, y - r * .6, r * .17, "#bfffffff")); return U.Draw(s, s, p.ToArray()); }
    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        var l = L(v); var u0 = v.Ui; var g = U.Canvas(w, h); var bs = Math.Min(h - 12, w - 470); var bx = (w - bs) / 2; var by = (h - bs) / 2; var u = bs / 15; var me = v.Me ?? 0; var turns = (3 - me + 4) % 4; var seats = l.Ints("seats"); var on = seats.ToHashSet(); var tk = Tokens(l); var teams = l.Obj("rules").Bool("teams"); var ph = l.Str("phase"); var order = l.Ints("finishedOrder");
        g.Add(U.Draw(bs, bs, BoardPic(bs, turns, on).ToArray()).With(n => n.Shadow = true).At(bx, by, 1).Id("board")); var ctr = new N { Kind = K.Col }.Sz(bs * .5, bs * .3).At(w / 2 - bs * .25, h / 2 - bs * .15, 2).Say(u0.Str("boardText")).Id("center"); ctr.Focusable = true; ctr.NoTab = true; g.Add(ctr);
        var opts = Opts(v); var die = Die(opts); var mo = u0.Int("movableOwner", -1); var seen = new Dictionary<(int, int), int>();
        foreach (var o in seats) for (var i = 0; i < (tk.GetOr(o)?.Count ?? 0); i++)
        {
            var p = _show.TryGetValue((o, i), out var sh) ? sh : tk[o][i]; var (x, y) = Rot(Cell(o, i, p), turns, u); x += bx; y += by; if (p != -1 && p != Fin) { var key = ((int)x, (int)y); var n = seen.GetValueOrDefault(key); seen[key] = n + 1; x += n * u * .18; y -= n * u * .18; }
            var op = o == mo ? opts.FirstOrDefault(q => q.Int("token") == i && q.Int("die") == die) ?? opts.FirstOrDefault(q => q.Int("token") == i) : null; var pawn = Pawn(Cols[o], u, p == Fin ? .7 : 1, op != null); var s = u * 1.3; var b = U.Canvas(s, s, pawn).At(x - s / 2, y - s / 2, 5 + (op != null ? 4 : 0)).Id($"p{o}:{i}").With(n => n.Anim = .17); if (op != null) { b.Click = () => Move(c, op); b.NoTab = true; b.Hidden = true; } else b.Hidden = true; g.Add(b);
        }
        foreach (var o in seats)
        {
            var q = (Yards[o].r + 2.5, Yards[o].c + 2.5); var (px, py) = Rot(q, turns, 1); var lf = px < 7.5; var tp = py < 7.5; var x = lf ? bx - 166 : bx + bs + 8; var y = tp ? by + 2 : by + bs - 160; var turn = l.Int("turn") == o && ph != "over"; var pl = teams ? -1 : order.IndexOf(o); var home = tk.GetOr(o)?.Count(p => p == Fin) ?? 0; var nt = new List<(string, string?, bool)> { ($"وصل {home}/4", null, false) }; if (pl >= 0) nt.Add(((ph == "over" && pl == order.Count - 1 ? "" : pl == 0 ? "🏆 " : "🏅 ") + Places[pl], null, true));
            g.Add(Tbl.Seat(c, v, o, 0, nt, $"{(teams && v.Me is { } m1 && o == (m1 + 2) % 4 ? "شريكك، " : "")}{Names[o]}، وصل {home} من 4{(pl >= 0 ? "، المركز " + Places[pl] : "")}", null, Cols[o]).At(x, y, 5)); var can = o == v.Me && u0.Bool("canRoll"); var pool = turn ? u0.Ints("pool") : new(); double dx = lf ? x - 54 : x + 158, dy = y + 42; var dn = Dice(can && pool.Count == 0 ? null : _rolls.TryGetValue(o, out var rv) ? rv : null, Cols[o], 54, can).Id($"dice{o}:{(turn ? _spin : 0)}").With(n => n.Pop = true); var db = U.Canvas(54, 54, dn).At(dx, dy, 6).Hide(); if (can) { db.Click = () => Act(c, ("type", "roll")); db.NoTab = true; } g.Add(db); for (var i = 0; i < pool.Count && i < 4; i++) { var d = pool[i]; var pn = U.Canvas(26, 26, Dice(d, Cols[o], 26, opts.Count > 0 && d == die && pool.Distinct().Count() > 1)).At(dx + i % 2 * 28 - 1, dy + 60 + i / 2 * 28, 6).Hide(); if (opts.Any(z => z.Int("die") == d)) { pn.Click = () => { _die = d; App.Draw(); }; pn.NoTab = true; } g.Add(pn); }
        }
        if (ph == "over") { var win = l.IntN("winner"); var won = win != null && v.Me is { } m && (teams ? win == m % 2 : win == m); var wi = win ?? 0; g.Add(BalootBoard.Over(won ? "🎉 فزت!" : teams ? $"فاز فريق {v.Name(wi)} و{v.Name(wi + 2)}" : "فاز " + v.Name(wi), 440, w / 2, h / 2)); } return g;
    }
}

/// <summary>الجاكارو</summary>
public class JackarooBoard : Board
{
    public static readonly string[] Cols = { "#d4af37", "#c0392b", "#2e86de", "#27ae60" }, Names = { "الذهبي", "الأحمر", "الأزرق", "الأخضر" };
    static readonly (double x, double y)[] Holes = { (-1, 10.5), (-2, 10.5), (-2, 9.5), (-2, 8.5), (-2, 7.5), (-2, 6.5), (-2, 5.5), (-2.75, 4.8), (-3.45, 4.12), (-4.12, 3.45), (-4.8, 2.75), (-5.5, 2), (-6.5, 2), (-7.5, 2), (-8.5, 2), (-9.5, 2), (-10.5, 2), (-10.5, 1), (-10.5, 0) }, Lane = { (-1, 9.9), (-1, 6.3), (-.45, 5.65), (.45, 5.65), (1, 6.3), (1, 9.9) }, YardS = { (0, -.85), (.95, 0), (0, .85), (-.95, 0) };
    int _pick = -1, _run; (int o, int i)? _first; JsonObject? _old; string _sig = ""; bool _busy; List<(int, int)> _row = new(); string _opt = "";
    public override double HandH(TableView v) => v.Me == null ? 0 : 176; public override double CardW => 92; public override bool HasLog => true; public override void Reset() { _pick = -1; _first = null; _sig = ""; _busy = false; _row.Clear(); _opt = ""; }
    static JsonObject Jk(TableView v) => v.Jackaroo ?? new(); static List<int> Active(JsonObject j) => j.Ints("seats") is { Count: > 0 } l ? l : new() { 0, 1, 2, 3 }; static bool Teams(JsonObject j) => j.Bool("teams", true) && Active(j).Count == 4; static bool Cx(TableView v) => v.O.Obj("options").Bool("complex");
    static (double x, double y) Num(int i) => i == 0 ? (0, .86) : i <= 6 ? (-.92, 0) : i <= 10 ? (.62, -.58) : i == 11 ? (-.15, .86) : i <= 16 ? (0, .86) : (-.86, 0); static (double x, double y) Rot(double x, double y, int k) { for (var i = 0; i < ((k % 4) + 4) % 4; i++) (x, y) = (-y, x); return (x, y); }
    static List<JsonObject> Marbles(JsonObject j, int o) => (j.Arr("marbles")?[o] as JsonArray)?.Objs() ?? new(); static int SafeOf(JsonObject j, int o) => Marbles(j, o).Count(m => m.Str("zone") == "safe"); static JsonArray MyCards(TableView v) => v.Me is { } m ? Jk(v).Arr("hands")?[m] as JsonArray ?? new() : new();
    public override void State(TableConn c, TableView v)
    {
        var j = Jk(v); var s = j.Arr("marbles").Text() + j.Obj("lastMove").Text() + j.Int("dealNo"); if (s != _sig) { _sig = s; _pick = -1; _first = null; _busy = false; } if (!v.Ui.Bool("myTurn")) { _pick = -1; _first = null; }
        var sv = v.Ui.Obj("seven"); var key = sv.Text(); if (key != _opt) { _opt = key; if (sv == null) _row.Clear(); else Focus(c); }
    }
    void Focus(TableConn c) => App.After(120, () => { if (Nav.Conn == c && Nav.Dialogs.Count == 0 && c.View is { } x && Acts(c, x).FirstOrDefault(a => a.On && a.Gold) is { } a) App.P.Focus("act:" + a.Label); });
    static void Act(TableConn c, JsonObject a) { Say.CutNext(); c.Send("jackaroo", ("action", a)); }
    static string Turn(TableView v) { var j = Jk(v); var me = v.Me; if (j.Str("phase") == "over") { var w = j.Int("winnerTeam"); return !Teams(j) ? "انتهت اللعبة، " + (j.IntN("winner") == me && me != null ? "فزت" : "فاز " + v.Name(j.Int("winner"))) : me != null ? w == me % 2 ? "انتهت اللعبة، فاز فريقك" : "انتهت اللعبة، فاز الفريق الآخر" : $"انتهت اللعبة، فاز فريق {v.Name(w)} و{v.Name(w + 2)}"; } var t = j.Int("turn"); return t == me ? v.Ui.Bool("burning") ? "دورك، ما عندك لعب صالح، احرق ورقة" : "دورك" : "الدور عند " + v.Name(t); }
    public override string TurnText(TableConn c, TableView v)
    {
        var sv = v.Ui.Obj("seven"); if (sv != null) return _first != null ? "كم يمشي؟" : sv.Obj("moved") != null ? $"اختر الحجر اللي يمشي {sv.Int("left")}" : "اختر الحجر"; if (_pick >= 0) return "اختر الحركة"; if (Jk(v).Str("phase") == "over") return "انتهت اللعبة"; return v.Ui.Bool("burning") && v.Ui.Bool("myTurn") ? "🔥 احرق ورقة" : base.TurnText(c, v);
    }
    public override List<HandItem> Hand(TableConn c, TableView v)
    {
        var u = v.Ui; var ui = u.Objs("hand"); var burn = u.Bool("burning"); var mine = u.Bool("myTurn"); var sv = u.Obj("seven") != null; var i = 0; return MyCards(v).Objs().Select(k => { var at = i++; var h = ui.GetOr(at); var use = h.Bool("usable") || burn; return new HandItem(at.ToString(), w => Tbl.Card("jackaroo", k.Str("suit"), k.Str("rank"), w), Spoken(v, k), use && mine && !sv, () => Tap(c, v, at, k, h), _pick == at); }).ToList();
    }
    static bool Eats(JsonObject m) => m.Str("text").EndsWith("للبيت");
    static string Spoken(TableView v, JsonObject k) { var r = k.Str("rank"); return Majlisk.Card.RankName(r) + (Cx(v) ? " " + Majlisk.Card.Suits.GetValueOrDefault(k.Str("suit"), "") : ""); }
    void Tap(TableConn c, TableView v, int at, JsonObject k, JsonObject? h)
    {
        var u = v.Ui; _pick = -1; if (!u.Bool("myTurn")) { Say.Now("ليس دورك"); return; } if (u.Obj("seven") != null) { Sounds.Illegal(); return; } var mv = h.Objs("moves"); var card = k.DeepClone(); void Snd() { Sounds.JackarooCard(); Sounds.MarkLocal("jackaroo"); }
        if (u.Bool("burning")) { Snd(); Act(c, J.Of(("type", "burn"), ("card", card))); return; } if (mv.Count == 0) { Sounds.Illegal(); return; } if (mv.Count == 1 && !Eats(mv[0])) { Snd(); Act(c, J.Of(("type", "play"), ("card", card), ("move", mv[0]["move"]!.DeepClone()))); return; }
        if (k.Str("rank") == "7") { Snd(); Act(c, J.Of(("type", "play"), ("card", card), ("move", J.Of(("kind", "open"))))); return; } var ask = Ask(v, k, mv); if (mv.Count <= 6) { _pick = at; App.Draw(); Say.Now(ask); App.Post(() => App.P.Focus("act:" + Acts(c, v)[0].Label)); } else Ui.Pick(ask, mv.Select(m => (m.Str("text"), false, (Action)(() => Play(c, v, at, m)))));
    }
    static string Ask(TableView v, JsonObject k, List<JsonObject> mv) => mv.All(m => m.Obj("move").Str("kind") == "discardNext") ? "احرق ورقة من أوراق " + mv[0].Str("text").Split(" من أوراق ").Last() : Spoken(v, k) + ": اختر الحركة";
    void Play(TableConn c, TableView v, int at, JsonObject m) { _pick = -1; if (MyCards(v).Objs().GetOr(at) is not { } k) return; Sounds.JackarooCard(); Sounds.MarkLocal("jackaroo"); Act(c, J.Of(("type", "play"), ("card", k.DeepClone()), ("move", m["move"]!.DeepClone()))); }
    /// <summary>اسم قصير للحركة على الزر (والقارئ يسمع النص كامل)</summary>
    static string Brief(JsonObject m, List<JsonObject> all)
    {
        var t = m.Str("text"); var mv = m.Obj("move"); var warn = Eats(m) ? "⚠️ " : ""; switch (mv.Str("kind")) { case "discardNext": return $"ورقة {mv.Int("index") + 1}"; case "skipNext": return "يحرق " + t.Split(" يحرق ورقة")[0]; case "out": { var g = Regex.Match(t, "^إنزال (حجر.*?) إلى"); return "نزّل " + (!g.Success || g.Groups[1].Value == "حجرك" ? "حجر" : g.Groups[1].Value); } case "swap": { var g = Regex.Match(t, "^تبديل حجرك اللي في (.+?) مع حجر (.+) اللي في (.+?)$"); return g.Success ? $"مع {g.Groups[2].Value} {g.Groups[1].Value} ⇄ {g.Groups[3].Value}" : t; } }
        var r = Regex.Match(t, "^(حجر.*) من (الأمان [0-9]+|البيت|[0-9]+) إلى (الأمان [0-9]+|البيت|[0-9]+)(،.*)?$"); if (!r.Success) return t; var id = mv.Obj("marble").Text(); var twice = all.Count(o => o.Obj("move").Obj("marble").Text() == id && o.Obj("move").Str("kind") != "out") > 1; return $"{warn}{r.Groups[1].Value}{(twice ? $" +{mv.Int("steps")}" : "")} ({r.Groups[2].Value})";
    }
    // ───── السبعة ─────
    sealed class Plan(List<JsonObject> moves)
    {
        readonly List<(JsonObject m, List<((int o, int i) a, int n)> p)> _all = moves.Select(m => { var mv = m.Obj("move"); (int, int) R(JsonObject? x) => (x.Int("owner"), x.Int("index")); var pt = mv.Objs("parts"); return (m, pt.Count > 0 ? pt.Select(x => (R(x.Obj("marble")), x.Int("steps"))).ToList() : mv.Obj("marble") is { } b ? new List<((int, int), int)> { (R(b), mv.Int("steps")) } : new()); }).ToList();
        public List<(int o, int i)> Marbles => _all.SelectMany(a => a.p.Select(x => x.a)).Distinct().OrderBy(x => x).ToList(); public HashSet<int> Steps((int, int) a) => _all.SelectMany(m => m.p.Where(x => x.a == a).Select(x => x.n)).ToHashSet();
        public bool First(JsonObject? m, (int, int) a) => _all.FirstOrDefault(x => x.m == m).p?.FirstOrDefault().a == a; public List<(int o, int i)> Others((int, int) a, int n) { var l = n == 7 ? new() : Marbles.Where(x => x != a && Find(a, n, x) != null).ToList(); var f = l.Where(x => First(Find(a, n, x), a)).ToList(); return f.Count > 0 ? f : l; }
        public JsonObject? Find((int, int) a, int n, (int, int)? b) { if (b is not { } q) return _all.FirstOrDefault(x => x.p.Count == 1 && x.p[0].a == a && x.p[0].n == n).m; var h = _all.Where(m => m.p.Count == 2 && m.p.Contains((a, n)) && m.p.Any(x => x.a == q)).ToList(); return (h.FirstOrDefault(x => x.p[0].a == a).m ?? h.FirstOrDefault().m); }
        public string Landing(JsonObject? m, (int, int) a) { var i = _all.FirstOrDefault(x => x.m == m).p?.FindIndex(x => x.a == a) ?? -1; if (i < 0) return ""; var t = m.Str("text").Split("، و").GetOr(i) ?? ""; var k = t.IndexOf(" إلى "); if (k < 0) return ""; t = t[(k + 5)..]; var e = t.IndexOf(" يتقدم"); return (e >= 0 ? t[..e] : t).Trim('،', ' '); }
    }
    void Send7(TableConn c, TableView v, JsonObject move) { if (_busy) return; _busy = true; _first = null; App.After(3000, () => _busy = false); Act(c, J.Of(("type", "play"), ("card", J.Of(("rank", "7"), ("suit", Jk(v).Objs("pile").LastOrDefault().Str("suit")))), ("move", move.DeepClone()))); }
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); var u = v.Ui; var j = Jk(v); if (v.Me == null) return l;
        if (u.Obj("seven") is { } sv)
        {
            var pl = new Plan(sv.Objs("options")); (int o, int i)? moved = sv.Obj("moved") is { } md ? (md.Int("owner"), md.Int("index")) : null; if (_row.Count == 0) _row = pl.Marbles; var all = _row.Concat(pl.Marbles).Concat(moved is { } z ? new[] { z } : Array.Empty<(int, int)>()).Distinct().OrderBy(x => x).ToList(); string Nm((int o, int i) m) => $"حجر {m.i + 1}{(m.o != v.Me ? " " + Names[m.o] : "")}"; JsonObject? At((int o, int i) m) => Marbles(j, m.o).GetOr(m.i); string Pl((int o, int i) m) => At(m) is { } x ? x.Str("zone") == "safe" ? $"الأمان {x.Int("pos") + 1}" : x.Int("pos").ToString() : ""; string Sp((int o, int i) m) => At(m) is { } x ? $"{Nm(m)}، في {(x.Str("zone") == "safe" ? "" : "الخانة ")}{Pl(m)}" : Nm(m); string Own(JsonObject? m) => m != null && Eats(m) ? "، ويرجع حجر من أحجارك للبيت" : "";
            if (_first is { } a && moved == null && pl.Marbles.Contains(a)) { var can = pl.Steps(a); for (var s = 1; s <= 7; s++) { var n = s; var o = pl.Others(a, s); var m = pl.Find(a, s, o.Count > 0 ? o[0] : null); if (!can.Contains(s) || m == null) continue; var tail = s == 7 ? "" : o.Count == 1 ? $"، والباقي {7 - s} لـ{Nm(o[0])}" : $"، والباقي {7 - s} لحجر ثاني تختاره"; l.Add(new(s.ToString(), () => { if (n == 7 || !pl.First(m, a)) Send7(c, v, m.Obj("move")!); else Send7(c, v, J.Of(("kind", "forward"), ("marble", J.Of(("owner", a.o), ("index", a.i))), ("steps", n))); }, s.ToString(), true, $"حرك {s}، يوصل {pl.Landing(m, a)}{tail}{Own(m)}")); } l.Add(new("تراجع", () => { _first = null; App.Draw(); }, "0")); return l; }
            var q = 1; foreach (var b in all) { var b1 = b; var has = pl.Marbles.Contains(b) && b != moved; var nm = $"{Nm(b)} ({Pl(b)})"; if (!has) { l.Add(new(nm, () => { }, null, false, Sp(b) + (b == moved ? "، مشى" : ""), On: false)); continue; } var key = q++.ToString(); if (moved == null) l.Add(new(nm, () => { _first = b1; App.Draw(); Say.Now($"{Nm(b1)}: كم يمشي؟"); App.Post(() => App.P.Focus("act:" + Acts(c, v)[0].Label)); }, key, true, Sp(b))); else { var m = pl.Find(b, sv.Int("left"), null); l.Add(new(nm, () => { if (m != null) Send7(c, v, m.Obj("move")!); }, key, true, $"{Sp(b)}، يمشي {sv.Int("left")} ويوصل {pl.Landing(m, b)}{Own(m)}")); } } return l;
        }
        if (_pick >= 0 && u.Objs("hand").GetOr(_pick) is { } h) { var mv = h.Objs("moves"); var at = _pick; for (var i = 0; i < mv.Count; i++) { var m = mv[i]; var b = Brief(m, mv); while (l.Any(x => x.Label == b)) b += " "; l.Add(new(b, () => Play(c, v, at, m), (i + 1).ToString(), true, m.Str("text"))); } l.Add(new("تراجع", () => { _pick = -1; App.Draw(); App.Post(() => App.P.Focus("h:" + at)); }, "0")); return l; }
        l.AddRange(TablePage.Again(c, v, "لعبة جديدة")); return l;
    }
    public override void Read(TableConn c, TableView v, string dir) { var u = v.Ui; if (dir == "Left") Say.Now(u.Str("oppText") is { Length: > 0 } t ? t : u.Str("boardText")); else if (dir == "Right") Say.Now(u.Str("mineText")); else if (dir == "Up") Say.Now(Turn(v)); else Log(v); }
    static (string t, List<string> l) Split(string s) { var i = s.IndexOf(": "); return i < 0 ? (s, new()) : (s[..i], Regex.Split(s[(i + 2)..], "، (?=\\d)").Where(x => x.Trim() != "").Select(x => "حجر " + x).ToList()); }
    public override void Log(TableView v) => Nav.Dialog("dlog", () =>
    {
        if (Nav.Conn?.View is not { } x) return U.Col(0); var j = Jk(x); var all = x.Ui.Str("boardText").Split(". "); var o = new List<(string, int, List<string>)>(); if (x.Me is { } me) { var (t, l) = Split(x.Ui.Str("mineText")); o.Add((t, t.StartsWith("أحجارك") || !Teams(j) ? me : (me + 2) % 4, l)); } var ac = Active(j); for (var k = 0; k < 4; k++) { var s = ((x.Me ?? 0) + k) % 4; var i = ac.IndexOf(s); if (s == x.Me || i < 0 || i >= all.Length) continue; var (t, l) = Split(all[i]); o.Add((t, s, l)); }
        return Ui.Dlg("أماكن الأحجار", o.Select(p => (N?)U.Col(4, U.Row(8, U.Draw(14, 14, P.Circle(7, 7, 6.5, Cols[p.Item2])), U.Head($"{p.Item1}، {Names[p.Item2]}", 18))).Add(p.Item3.Select(z => (N?)U.Txt(z, 16)))).ToArray());
    });
    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        var j = Jk(v); var g = U.Canvas(w, h); var bh = h - 8; var bw = Math.Min(w - 400, bh * 1.32); var bx = (w - bw) / 2; const double by = 4; double ux = bw / 24.7, uy = bh / 24.7, um = Math.Min(ux, uy) * 1.06; var bot = v.Me ?? 0; var ac = Active(j); var seg = Math.Max(1, j.Obj("rules").Int("segment", 19)); int Rk(int s) => (s - bot + 4) % 4; (double x, double y) At(double x, double y, int k = 0) { var (a, b) = Rot(x, y, k); return (bw / 2 + a * ux, bh / 2 + b * uy); } (double, double) Yard(int i) => (-5.35 + YardS[i % 4].x, 8 + YardS[i % 4].y);
        var cl = Lk.Board; var p = new List<P>(); double[] Oct(double r) { var a = new double[16]; for (var i = 0; i < 8; i++) { var t = (22.5 + 45 * i) * Math.PI / 180; var rr = r / Math.Cos(22.5 * Math.PI / 180); a[i * 2] = bw / 2 + rr * ux * Math.Cos(t); a[i * 2 + 1] = bh / 2 + rr * uy * Math.Sin(t); } return a; } p.Add(P.Poly($"diag:{cl[2]},{cl[3]}", null, 0, Oct(12.35))); p.Add(P.Poly($"diag:{cl[0]},{cl[1]}", "#88000000", um * .12, Oct(12.02))); void Hole(double x, double y, double r = .45) { p.Add(P.Circle(x, y + um * .07, r * um * 1.08, "#61ffffff")); p.Add(P.Circle(x, y, r * um, $"lin:{cl[4]},{cl[5]}")); }
        foreach (var s in Enumerable.Range(0, 4))
        {
            var k = Rk(s); var on = ac.Contains(s); for (var i = 0; i < 19; i++) { var (x, y) = At(Holes[i].x, Holes[i].y, k); if (i == 1 && on) { p.Add(P.Circle(x, y, .62 * um, null, "#99000000", um * .3)); p.Add(P.Circle(x, y, .62 * um, null, Cols[s], um * .18)); } Hole(x, y); var d = Num(i); var (tx, ty) = At(Holes[i].x + d.x, Holes[i].y + d.y, k); var no = s * seg + i; p.Add(P.Str((no == 0 ? seg * 4 : no).ToString(), tx, ty, um * .68, cl[6], true)); }
            if (!on) continue; var ln = Lane.SelectMany(q => { var (x, y) = At(q.x, q.y, k); return new[] { x, y }; }).ToArray(); p.Add(P.Poly(null, "#99000000", um * .36, ln)); p.Add(P.Poly(null, Cols[s], um * .22, ln)); for (var i = 0; i < 4; i++) { var (x, y) = At(0, 9.5 - i, k); Hole(x, y); var (ya, yb) = Yard(i); (x, y) = At(ya, yb, k); Hole(x, y); }
        }
        if (j.Str("phase") == "playing") { var k = Rk(j.Int("turn")); p.Add(P.Poly("#e2be62", null, 0, new[] { (-1.4, 3.0), (1.4, 3.0), (0, 4.8) }.SelectMany(q => { var (x, y) = At(q.Item1, q.Item2, k); return new[] { x, y }; }).ToArray())); } p.Add(P.Circle(bw / 2, bh / 2, 3.4 * um, cl[1], "#e2be62", um * .24)); p.Add(P.Circle(bw / 2, bh / 2, 2.9 * um, null, cl[6], um * .05)); g.Add(U.Draw(bw, bh, p.ToArray()).At(bx, by, 1).Id("board"));
        var ctr = new N { Kind = K.Col }.Sz(bw * .4, bh * .4).At(w / 2 - bw * .2, h / 2 - bh * .2, 2).Say(v.Ui.Str("boardText")).Id("center"); ctr.Focusable = true; g.Add(ctr);
        foreach (var o in ac) { var ms = Marbles(j, o); for (var i = 0; i < ms.Count; i++) { var m = ms[i]; var pos = m.Int("pos"); double hx, hy; int k; if (m.Str("zone") == "track") { (hx, hy) = Holes[pos % seg % 19]; k = Rk(pos / seg); } else if (m.Str("zone") == "safe") { (hx, hy) = (0, 9.5 - Math.Clamp(pos, 0, 3)); k = Rk(o); } else { (hx, hy) = Yard(i); k = Rk(o); } var (x, y) = At(hx, hy, k); var s = um * 1.5; var r = um * .56; var on = _first == (o, i); var q = new List<P>(); if (on) q.Add(P.Circle(s / 2, s / 2, um * .7, null, "#ffffff", um * .12)); q.Add(P.Oval(s / 2, s / 2 + r * .6, r, r * .5, "#66000000")); q.Add(P.Circle(s / 2, s / 2, r, $"rad:#ffffff,{Cols[o]},{Col.Mix(Cols[o], "#000000", .5)}")); g.Add(U.Draw(s, s, q.ToArray()).Hide().At(bx + x - s / 2, by + y - s / 2, 5).Id($"m{o}:{i}").With(n => n.Anim = .45)); } }
        var pile = j.Objs("pile"); var cc = pile.Count == 0 ? pile : pile.TakeLast((pile.Count - 1) % Math.Max(1, ac.Count) + 1).ToList(); var pw = um * 2.9; for (var i = 0; i < cc.Count; i++) { var t = i - (cc.Count - 1) / 2.0; g.Add(Tbl.Card("jackaroo", cc[i].Str("suit"), cc[i].Str("rank"), pw, t * 9).At(w / 2 - pw / 2 + t * pw * .36, h / 2 - pw * .71, 6 + i).Id($"c{pile.Count - cc.Count + i}").With(n => n.Pop = true)); }
        foreach (var o in ac) { var k = Rk(o); var (x, y) = k switch { 0 => (bx + bw + 14, h - 158), 1 => (bx - 172, h / 2 - 50), 2 => (bx - 172 + Math.Max(0, bw * .06), 0.0), _ => (bx + bw + 14, h / 2 - 130) }; var n = SafeOf(j, o); g.Add(Tbl.Seat(c, v, o, 0, new[] { ($"{n}/4", (string?)null, true) }, $"{Names[o][2..]}، {n} من 4", null, Cols[o]).At(x, y, 7)); }
        if (j.Str("phase") == "over") { var wt = j.Int("winnerTeam"); g.Add(BalootBoard.Over(!Teams(j) ? j.IntN("winner") == v.Me && v.Me != null ? "🎉 فزت!" : "فاز " + v.Name(j.Int("winner")) : v.Me is not { } m ? $"فاز فريق {v.Name(wt)} و{v.Name(wt + 2)}" : wt == m % 2 ? "🎉 فاز فريقك!" : "فاز الفريق الآخر", 440, w / 2, h / 2)); } return g;
    }
}
