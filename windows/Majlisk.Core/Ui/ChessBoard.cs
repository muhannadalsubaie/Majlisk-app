using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>الشطرنج: كل مربع عنصر لحاله، تختار القطعة وبعدها المكان</summary>
public class ChessBoard : Board
{
    static string[] Files => I18n.Lang == "ar" ? ArFiles : EnFiles; static readonly string[] EnFiles = { "a", "b", "c", "d", "e", "f", "g", "h" }, ArFiles = { "أ", "ب", "ج", "د", "هـ", "و", "ز", "ح" }, FileNames = { "ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء" };
    static readonly Dictionary<string, string> Piece = new() { ["K"] = "ملك", ["Q"] = "وزير", ["R"] = "قلعة", ["B"] = "فيل", ["N"] = "حصان", ["P"] = "جندي" };
    int? _sel; List<JsonObject> _promo = new(); string _last = ""; bool _first = true; readonly List<string> _log = new(); readonly HashSet<int> _warned = new(); int _count;
    public override double HandH(TableView v) => 0; public override bool HasBar => false; public override bool HasLog => true; public override void Reset() { _sel = null; _promo = new(); _last = ""; _first = true; _log.Clear(); _warned.Clear(); _count = 0; }
    static JsonObject Ch(TableView v) => v.Ui.Obj("chess") ?? new(); public static string Sq(int i) => $"{FileNames[i % 8]} {i / 8 + 1}"; static string Nm(string p) { var f = p[1..] == "R"; return $"{Piece.GetValueOrDefault(p[1..], "")} {(p[0] == 'w' ? f ? "بيضاء" : "أبيض" : f ? "سوداء" : "أسود")}"; }
    static bool Light(int s) => (s / 8 + s % 8) % 2 == 1;
    public override void State(TableConn c, TableView v)
    {
        var h = Ch(v); var b = ChessLogic.Board(h); var l = h.Obj("last"); var n = b.Count(x => x != null); if (n == 32 && l == null) { _log.Clear(); _last = ""; } var k = l.Text(); if (k != _last && l != null) { _last = k; var to = l.Int("to"); if (b[to] is { } p) { var mine = h.IntN("color") is { } cc && cc == (p[0] == 'w' ? 0 : 1); var who = mine && v.Me != null ? "أنت" : v.Ui.Objs("scores").GetOr(p[0] == 'w' ? 0 : 1).Str("name"); _log.Add($"{who}: {(Math.Abs(to - l.Int("from")) == 2 && p[1] == 'K' ? "تبييت" : "ال" + Piece.GetValueOrDefault(p[1..], "") + " إلى " + Files[to % 8] + " " + (to / 8 + 1))}{(n < _count ? "، وأخذ قطعة" : "")}"); } } _count = n;
        if (!v.Ui.Bool("myTurn")) _promo = new(); if (_sel is { } s && !h.Objs("moves").Any(m => m.Int("from") == s)) _sel = null; if (_first) { _first = false; App.After(150, () => { if (Nav.Conn == c && v.Me != null) App.P.Focus("sq" + (h.Int("color") == 1 ? 51 : 12)); }); }
    }
    void Send(TableConn c, string id) { _sel = null; _promo = new(); Say.CutNext(); c.Send("cards", ("action", J.Of(("op", "button"), ("id", id)))); }
    void Tap(TableConn c, TableView v, int q)
    {
        var h = Ch(v); var mv = h.Objs("moves"); var b = ChessLogic.Board(h); _promo = new(); if (_sel is { } s && mv.Where(m => m.Int("from") == s && m.Int("to") == q).ToList() is { Count: > 0 } o) { if (o.Count > 1) { _promo = o; App.Draw(); Say.Now("الجندي يترقى إلى"); App.Post(() => App.P.Focus("promo0")); } else Send(c, o[0].Str("id")); return; }
        if (q != _sel && mv.Any(m => m.Int("from") == q)) { _sel = q; var to = mv.Where(m => m.Int("from") == q).Select(m => Sq(m.Int("to"))).Distinct(); Say.Now($"اخترت {Nm(b[q]!)} {Sq(q)}، يروح: {string.Join("، ", to)}"); App.Draw(); } else if (_sel != null) { _sel = null; Say.Now("لغيت الاختيار"); App.Draw(); } else if (!v.Ui.Bool("myTurn")) Say.Now("ليس دورك"); else if (b[q] is { } p) Say.Now(Nm(p) + "، ما يقدر يتحرك");
    }
    static JsonObject? Btn(TableView v, string id) => v.Ui.Objs("buttons").FirstOrDefault(b => b.Str("id") == id);
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); if (v.Me == null) return l; if (Btn(v, "drawYes") is { } y) l.Add(new(y.Str("label"), () => Send(c, "drawYes"), "Y", true)); if (Btn(v, "drawNo") is { } no) l.Add(new(no.Str("label"), () => Send(c, "drawNo"), "X")); if (Btn(v, "draw") is { } d) l.Add(new(d.Str("label"), () => Send(c, "draw"), "D"));
        if (Btn(v, "resign") != null) l.Add(new("استسلام", () => Ui.Ask("تبغى تستسلم؟", "", "نعم، أستسلم", () => Send(c, "resign"), true, "لا"), "R")); l.AddRange(TablePage.Again(c, v)); return l;
    }
    public override bool Key(TableConn c, TableView v, Key k)
    {
        if (_promo.Count > 0 && k.Name.Length == 1 && k.Name[0] is >= '1' and <= '4') { var o = Promo(); if (k.Name[0] - '1' < o.Count) Send(c, o[k.Name[0] - '1'].Str("id")); return true; }
        if (k.Name == "N" && !v.Over) { var f = Ch(v).Objs("moves").Select(m => m.Int("from")).Distinct().OrderBy(x => x).ToList(); if (f.Count == 0) { Say.Now("ليس دورك"); return true; } var i = k.Shift ? f.FindLastIndex(x => x < _at) : f.FindIndex(x => x > _at); App.P.Focus("sq" + f[i < 0 ? k.Shift ? f.Count - 1 : 0 : i]); return true; } return false;
    }
    int _at = -1; List<JsonObject> Promo() => new[] { "Q", "R", "B", "N" }.Select(t => _promo.FirstOrDefault(m => m.Str("promo") == t)).Where(m => m != null).Select(m => m!).ToList();
    public override void Read(TableConn c, TableView v, string dir) { var t = v.Ui.Obj("reads").Str(dir.ToLowerInvariant()); if (v.ChessClock.Int("mins") > 0 && dir == "Up") t += $"، {(Ch(v).IntN("color") is { } me ? "وقتك " + SpokenTime(Left(v, me)) + "، وقت الخصم " + SpokenTime(Left(v, 1 - me)) : "")}"; Say.Now(t); }
    public override void Log(TableView v) => Nav.Dialog("dlog", () => Ui.Dlg("آخر النقلات", new N?[] { _log.Count == 0 ? Ui.Note("ما فيه نقلات بعد.") : U.Col(6).Add(_log.AsEnumerable().Reverse().Select(x => (N?)U.Txt(x, 17))) }));
    static double Left(TableView v, int col) { var k = v.ChessClock; var l = J.AsNum(k.Arr("left").GetAt(col)) ?? 0; return Math.Max(0, l - (k.IntN("side") == col ? App.Now - v.At : 0)); } static int Sec(double ms) => (int)((ms + 999) / 1000); static string SpokenTime(double ms) { var s = Sec(ms); int m = s / 60, r = s % 60; return m == 0 ? $"{r} ثانية" : r == 0 ? $"{m} دقيقة" : $"{m} دقيقة و{r} ثانية"; }
    N Strip(TableView v, JsonObject h, int col)
    {
        var sc = v.Ui.Objs("scores").GetOr(col); var name = sc.Str("name"); foreach (var z in new[] { " (الأبيض)", " (الأسود)" }) if (name.EndsWith(z)) name = name[..^z.Length]; var clk = v.ChessClock.Int("mins") > 0; var ms = clk ? Left(v, col) : 0; var run = clk && v.ChessClock.IntN("side") == col; var turn = h.Int("side") == col && !v.Over; var mine = h.IntN("color") == col && v.Me != null; if (clk && mine && run) { var s = Sec(ms); if (s > 60) _warned.Clear(); var mk = new[] { 10, 30, 60 }.FirstOrDefault(x => s <= x && !_warned.Contains(x) && s > x - 5); if (mk > 0) { _warned.Add(mk); App.Post(() => Say.It(mk == 60 ? "باقي لك دقيقة" : $"باقي لك {mk} ثانية")); } }
        var lost = (h.Arr("taken")?.GetAt2(1 - col) as JsonArray ?? new()).Select(x => J.AsStr(x) ?? "").ToList(); var st = v.Ui.Objs("seats").FirstOrDefault(x => x.Str("name") == name); var seat = st?.Int("seat") ?? col; var side = col == 0 ? "الأبيض" : "الأسود"; var t = Sec(ms); var row = U.Wrap(0).Sz(244, 46).Hide(); foreach (var p in lost) row.Add(U.Img($"img/chess_{(col == 0 ? "b" : "w")}{p.ToLowerInvariant()}.png", 19, 23));
        var n = U.Col(5, U.Row(10, Ui.Avatar(v.Uid(seat), name, 44), U.Txt($"{(mine ? "أنت" : name)} ({side})", 17, turn ? Th.Gold : null, 700).With(x => x.Ellipsis = true).Fl(), clk ? U.Txt($"{t / 60}:{t % 60:00}", 21, run && ms <= 10_000 ? "#ff6b5a" : run ? Th.Gold : Th.Text, 800).With(x => x.Ltr = true) : null), U.Row(6, U.Txt($"النقاط {sc.Int("value")}", 13, Th.Dim, 600), row.Fl())).P(14, 10).Look(turn ? Th.Edge(.16) : Th.Panel, turn ? Th.Gold : Th.Edge(.3), 14, turn ? 2.5 : 1).Id("strip" + col);
        n.Say($"{name}، {side}، النقاط {sc.Int("value")}، {(lost.Count == 0 ? "ما أخذ شي" : $"أخذ من {(col == 0 ? "الأسود" : "الأبيض")}: {string.Join("، ", lost.Select(p => Piece.GetValueOrDefault(p, "")))}")}{(clk ? $"، {(mine ? "وقتك" : "وقت " + side)} {SpokenTime(ms)}{(v.ChessClock.IntN("side") == null ? "، الساعة واقفة" : "")}" : "")}"); n.Focusable = true; return n;
    }
    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        var ch = Ch(v); var b = ChessLogic.Board(ch); var flip = ch.Int("color") == 1; var mv = ch.Objs("moves"); var from = mv.Select(m => m.Int("from")).ToHashSet(); var tg = _sel is { } s0 ? mv.Where(m => m.Int("from") == s0).Select(m => m.Int("to")).ToHashSet() : new(); var last = ch.Obj("last"); var chk = ch.IntN("check"); const double side = 280, gap = 26; var bs = Math.Min(h - 62, w - side - gap - 40); var cs = Math.Floor((bs - 12) / 8); bs = cs * 8 + 12; var x0 = (w - bs - gap - side) / 2 + side + gap; var y0 = (h - bs) / 2;
        var g = U.Canvas(w, h); var bd = U.Canvas(bs, bs).Look("diag:#2e2e30,#0f0f11,#222224", null, 5).Id("board").With(n => n.Shadow = true); (double, double) Pos(int q) { int r = q / 8, f = q % 8; return (6 + (flip ? 7 - f : f) * cs, 6 + (flip ? r : 7 - r) * cs); }
        for (var i = 0; i < 64; i++)
        {
            var q = flip ? i / 8 * 8 + (7 - i % 8) : (7 - i / 8) * 8 + i % 8; var (x, y) = Pos(q); var lt = Light(q); var p = b[q]; var isL = last != null && (q == last.Int("from") || q == last.Int("to")); var ops = new List<P> { P.Rect(0, 0, cs, cs, lt ? "diag:#fbfaf6,#dfdfd8" : "diag:#4a4a4c,#2b2b2d") }; if (q == _sel) ops.Add(P.Rect(0, 0, cs, cs, "#7a2e7d32")); else if (isL) ops.Add(P.Rect(0, 0, cs, cs, lt ? "#66c9d45a" : "#70afb838")); if (q == chk) ops.Add(P.Rect(0, 0, cs, cs, "rad:#e6ff2a1a,#88d32f2f,#00d32f2f"));
            if (i / 8 == 7) ops.Add(P.Str(Files[q % 8], cs - 9, cs - 10, 13, lt ? "#3a3a3c" : "#f2f1ed", true)); if (i % 8 == 0) ops.Add(P.Str((q / 8 + 1).ToString(), 8, 10, 13, lt ? "#3a3a3c" : "#f2f1ed", true)); var pic = new List<P>(); if (tg.Contains(q)) pic.Add(p == null ? P.Circle(cs / 2, cs / 2, cs * .15, lt ? "#55000000" : "#66ffffff") : P.Circle(cs / 2, cs / 2, cs * .45, null, lt ? "#66000000" : "#80ffffff", cs * .07));
            var st = new[] { q == _sel ? "محدد" : null, tg.Contains(q) ? p != null ? "تقدر تاخذه" : "تقدر تنقل هنا" : null, q != _sel && from.Contains(q) ? "تقدر تحركه" : null, q == chk ? "مكشوف" : null, isL ? "آخر نقلة" : null }.Where(t => t != null); var n = U.Canvas(cs, cs, U.Draw(cs, cs, ops.Concat(pic).ToArray())).Id("sq" + q).Say($"{Sq(q)}، {(lt ? "فاتح" : "غامق")}، {(p != null ? Nm(p) : "فاضي")}").At(x, y, 1).On(() => Tap(c, v, q)); var stt = string.Join("، ", st); n.State = stt == "" ? null : stt; n.Focused = () => _at = q; n.Radius = 0; n.NoTab = false; if (q == (flip ? 51 : 12)) n.Default = true;
            if (q == _sel) n.Actions = mv.Where(m => m.Int("from") == q).Select(m => ($"روح {Sq(m.Int("to"))}{(b[m.Int("to")] is { } k ? "، تاخذ " + Piece.GetValueOrDefault(k[1..], "") : "")}{(m.StrN("promo") is { } pr ? "، يترقى " + Piece.GetValueOrDefault(pr, "") : "")}", (Action)(() => Send(c, m.Str("id"))))).ToList(); bd.Add(n);
        }
        // القطع فوق المربعات وتمشي لمكانها
        var ids = Track(b, last); for (var q = 0; q < 64; q++) if (b[q] is { } p) { var (x, y) = Pos(q); bd.Add(U.Canvas(cs, cs, U.Img($"img/chess_{p.ToLowerInvariant()}.png", cs * .9, cs * .9).At(cs * .05, cs * .05)).Hide().At(x, y, 3).Id("pc" + ids[q]).With(n => { n.Anim = .16; n.NoHit = true; })); } g.Add(bd.At(x0, y0, 1));
        var top = 1 - (ch.IntN("color") ?? 0); var col = U.Col(12, Strip(v, ch, top), U.Col(7, U.Txt("آخر النقلات", 16, null, 700).With(n => n.Heading = true)).Add(_log.Count == 0 ? new N?[] { U.Dim("ما فيه نقلات بعد", 14) } : _log.AsEnumerable().Reverse().Take(6).Select(t => (N?)U.Txt(t, 15, Th.Dim))).P(14, 12).Look("#40101820", null, 14).With(n => n.Clip = true).Fl(), Strip(v, ch, 1 - top)).Sz(side, bs).With(n => n.Flow = true);
        if (_promo.Count > 0) { var r = U.Row(8); var i = 0; foreach (var m in Promo()) r.Add(U.Btn(Piece[m.Str("promo")], () => Send(c, m.Str("id")), (i + 1).ToString(), true, size: 14).With(n => n.P(7, 8)).Id("promo" + i++)); col.Add(U.Txt("الجندي يترقى إلى", 16, Th.Gold, 700), new N { Kind = K.Wrap, Gap = 8 }.Add(r.C)); } else foreach (var a in Acts(c, v)) col.Add(U.Btn(a.Label, a.Go, a.Key, a.Gold, size: 17).With(n => n.H = 50).Id("act:" + a.Label));
        g.Add(col.At(x0 - gap - side, y0, 2).Id("side")); if (v.Over) g.Add(BalootBoard.Over(v.Ui.Str("status"), Math.Min(440, bs - 40), x0 + bs / 2, y0 + bs / 2)); return g;
    }
    // كل قطعة لها رقم ثابت عشان تتحرك بدل ما تختفي وتطلع
    int[] _id = new int[64]; List<string?> _prev = new(); int _next = 1;
    int[] Track(List<string?> b, JsonObject? last)
    {
        if (_prev.Count == 64 && b.SequenceEqual(_prev)) return _id; var n = new int[64]; var free = new List<int>(); for (var i = 0; i < 64; i++) if (_prev.Count == 64 && _prev[i] != null) { if (b[i] == _prev[i]) n[i] = _id[i]; else free.Add(i); }
        if (last != null && _prev.Count == 64 && free.Contains(last.Int("from")) && b[last.Int("to")] is { } mp && _prev[last.Int("from")]?[0] == mp[0]) { n[last.Int("to")] = _id[last.Int("from")]; free.Remove(last.Int("from")); } for (var i = 0; i < 64; i++) if (b[i] != null && n[i] == 0) { var f = free.FindIndex(k => _prev[k] == b[i]); if (f >= 0) { n[i] = _id[free[f]]; free.RemoveAt(f); } else n[i] = _next++; } _prev = b; return _id = n;
    }
}
