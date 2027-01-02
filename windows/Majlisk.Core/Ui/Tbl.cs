using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>ورقة أو حجر في يدك</summary>
public record HandItem(string Key, Func<double, N> Pic, string Label, bool Legal, Action Go, bool Selected = false, string? Tip = null, List<(string, Action)>? Actions = null);
/// <summary>زر من أزرار اللعب تحت، ومعه مفتاحه</summary>
public record Act(string Label, Action Go, string? Key = null, bool Gold = false, string? Say = null, bool Danger = false, bool On = true);

/// <summary>لوحة لعبة: كل لعبة ترسم وسطها وأوراقها وأزرارها وقراءاتها</summary>
public abstract class Board
{
    public virtual double HandH(TableView v) => v.Me == null ? 0 : 204; public virtual double CardW => 104; public virtual bool HasLog => false; public virtual bool HasBar => true; public virtual bool Fan => true;
    public abstract N Stage(TableConn c, TableView v, double w, double h);
    public virtual List<HandItem> Hand(TableConn c, TableView v) => new(); public virtual List<Act> Acts(TableConn c, TableView v) => new();
    public virtual string TurnText(TableConn c, TableView v) { var t = v.Turn; return v.Over ? "انتهت اللعبة" : t < 0 ? "" : t == v.Me ? "دورك" : "دور " + v.Name(t); }
    public virtual N? Extra(TableConn c, TableView v) => null; public virtual N? Top(TableConn c, TableView v) => null;
    /// <summary>القراءات السريعة: Left Right Up Down</summary>
    public virtual void Read(TableConn c, TableView v, string dir) { }
    public virtual bool Key(TableConn c, TableView v, Key k) => false; public virtual void State(TableConn c, TableView v) { } public virtual void Reset() { } public virtual void Log(TableView v) { }
}

/// <summary>رسم الطاولة المشترك: اللباد والكراسي والورق</summary>
public static class Tbl
{
    public const double SeatW = 158, SeatH = 158;
    static bool Red(string s) => s is "H" or "D";
    public static N Card(string g, string suit, string rank, double w, double rot = 0, bool sel = false, bool dim = false)
    {
        var f = Lk.Face(g); var h = w * 1.42; var jk = rank is "JK" or "joker" || suit is "JK" or "joker" or ""; N n;
        if (f == 0) { n = Ui.CardPic(jk ? "JK" : suit + rank, w, rot); n.Border = Lk.Edge(g); }
        else
        {
            var red = Red(suit); var (bg, ink, fr) = f switch { 2 => ("lin:#fff8e1,#f1e3bc", jk ? "#6a3fb5" : red ? "#b0302a" : "#2a1e05", "#d9b45a"), 3 => ("lin:#1f2a35,#0b0f14", jk ? "#c9a7ff" : red ? "#ff7a7a" : "#f1dda0", "#d9b45a"), _ => ("#ffffff", jk ? "#6a3fb5" : red ? "#c62828" : "#111111", (string?)null) }; var sy = Majlisk.Card.Symbols.GetValueOrDefault(suit, ""); var p = new List<P>(); if (fr != null) p.Add(P.Rect(w * .06, w * .06, w * .88, h - w * .12, null, w * .06, fr, 1));
            if (jk) { p.Add(P.Str("★", w / 2, h * .42, w * .5, ink)); p.Add(P.Str("JOKER", w / 2, h * .74, w * .17, ink, true)); } else if (f == 1) { p.Add(P.Str(rank, w / 2, h * .32, w * .42, ink, true)); p.Add(P.Str(sy, w / 2, h * .68, w * .48, ink)); } else { p.Add(P.Str(rank, w * .22, w * .2, w * .26, ink, true)); p.Add(P.Str(sy, w * .22, w * .44, w * .22, ink)); p.Add(P.Str(sy, w / 2, h * .6, w * .52, ink)); }
            n = new N { Kind = K.Col, Hidden = true, Rotate = rot, Clip = true }.Sz(w, h).Look(bg, Lk.Edge(g), Math.Max(3, w * .07), .8).Add(U.Draw(w - 2, h - 2, p.ToArray()));
        }
        n.Shadow = w > 60; if (sel) { n.Border = "#ffd968"; n.BorderW = 3; } if (dim) n.Opacity = .5; return n;
    }
    public static N Card(string g, Card c, double w, double rot = 0, bool sel = false, bool dim = false) => Card(g, c.Suit, c.Rank, w, rot, sel, dim);
    /// <summary>ظهر الورقة</summary>
    public static N Back(double w, double rot = 0) => new N { Kind = K.Col, Hidden = true, Rotate = rot }.Sz(w, w * 1.42).Look("lin:#7c1f2a,#57121b", "#e9d7a8", w * .09, Math.Max(1, w * .035)).Add(U.Draw(w - 3, w * 1.42 - 3, P.Rect(w * .1, w * .1, w * .8 - 3, w * 1.22 - 3, null, w * .06, "#55e9d7a8", .8), P.Str("مجلسك", w / 2 - 1.5, w * .71 - 1, w * .23, "#e9d7a8", true)));
    /// <summary>ورق صغير مرصوص (مشروع، أوراق مكشوفة)</summary>
    public static N Mini(string g, IReadOnlyList<Card> l, double w, double step = .62) { var n = U.Canvas(w * (1 + step * Math.Max(0, l.Count - 1)), w * 1.42).Hide(); for (var i = 0; i < l.Count; i++) n.Add(Card(g, l[i], w).At(i * w * step, 0, i)); return n; }

    /// <summary>الطاولة نفسها بالشكل واللون اللي اختاره اللاعب</summary>
    public static N Felt(string g, double w, double h, bool wide = false)
    {
        var f = Lk.Felt(g); var r = Lk.Rim(g); var s = Lk.Shape(g); string Rad(string[] c) => "rad:" + string.Join(",", c.Length > 3 ? c[..3] : c); var p = new List<P>(); const double e = 13; P Sh(double i, string? fill, string? st = null, double sw = 1) { double a = w - i * 2, b = h - i * 2; if (s == 2) { var k = Math.Min(a, b) * .24 - i * .3; return P.Poly(fill, st, sw, i + k, i, i + a - k, i, i + a, i + k, i + a, i + b - k, i + a - k, i + b, i + k, i + b, i, i + b - k, i, i + k, i + k, i); } return P.Rect(i, i, a, b, fill, s == 3 ? 12 : s == 1 ? 44 - i * .6 : Math.Max(20, Math.Min(86, b / 2) - i * .6), st, sw); }
        p.Add(Sh(0, Rad(r))); p.Add(Sh(5, null, "#55fff1c2", 2)); p.Add(Sh(e, Rad(f), "#a98a45", 2)); p.Add(Sh(e + 7, null, "#26ffffff", 1)); return U.Draw(w, h, p.ToArray()).With(n => n.Shadow = true);
    }
    /// <summary>حلقة المؤقت</summary>
    public static IEnumerable<P> Ring(double cx, double cy, double r, double frac, string col, double sw)
    {
        yield return P.Circle(cx, cy, r, null, "#44ffffff", sw); var n = (int)Math.Ceiling(60 * Math.Clamp(frac, 0, 1)); if (n < 1) yield break; var pts = new double[(n + 1) * 2]; for (var i = 0; i <= n; i++) { var a = -Math.PI / 2 + Math.PI * 2 * frac * i / n; pts[i * 2] = cx + r * Math.Cos(a); pts[i * 2 + 1] = cy + r * Math.Sin(a); } yield return P.Poly(null, col, sw, pts);
    }
    public static N Ring(double s, double frac, string text, string? col = null, double sw = 5) => U.Draw(s, s, Ring(s / 2, s / 2, s / 2 - sw, frac, col ?? Th.Gold, sw).Append(P.Str(text, s / 2, s / 2, s * .36, Th.Text, true)).ToArray());
    public static int Left(long end) => (int)Math.Max(0, (end - App.Now + 999) / 1000);

    /// <summary>مكان كل لاعب: اللي بعدك يمين، والمقابل فوق، واللي قبلك يسار</summary>
    public static (double x, double y) Spot(int r, int n, double w, double h)
    {
        var top = 2.0; var mid = Math.Max(70, h * .5 - SeatH * .5); if (r == 0) return ((w - SeatW) / 2, h - SeatH * .8); if (n == 2) return ((w - SeatW) / 2, top); if (r == 1) return (w - SeatW - 4, mid); if (r == n - 1) return (4, mid);
        var k = n - 3; var gap = Math.Min(210, (w - SeatW * 2.1) / k); return (w / 2 + (k - 1) / 2.0 * gap - (r - 2) * gap - SeatW / 2, top);
    }
    /// <summary>كرسي لاعب: ورقه وصورته واسمه، ووش عليه</summary>
    public static N Seat(TableConn c, TableView v, int s, int backs = 3, IEnumerable<(string text, string? suit, bool pill)>? notes = null, string say = "", IReadOnlyList<Card>? faces = null, string? dot = null, string? badge = null)
    {
        var info = v.Seats.GetOr(s); var uid = v.Uid(s); var name = info?.Name ?? "مقعد فارغ"; var turn = v.Turn == s; var l = (notes ?? Array.Empty<(string, string?, bool)>()).ToList(); var n = U.Canvas(SeatW, SeatH); const double av = 50; double ax = (SeatW - av) / 2, ay = 44;
        for (var i = 0; i < Math.Min(backs, 3); i++) { var k = i - (Math.Min(backs, 3) - 1) / 2.0; n.Add(Back(42, k * 20).At(SeatW / 2 - 21 + k * 20, 6 + Math.Abs(k) * 4, i)); }
        if (turn) { var end = v.ClockLimit > 0 && v.ClockSeat == s ? v.Deadline : null; var left = end is { } e ? Left(e) : -1; n.Add(U.Draw(av + 12, av + 12, Ring(av / 2 + 6, av / 2 + 6, av / 2 + 3, left >= 0 ? (end!.Value - App.Now) / 1000.0 / v.ClockLimit : 1, left is >= 0 and <= 5 ? "#e5533d" : "#45e06a", 4).ToArray()).At(ax - 6, ay - 6, 6)); if (left >= 0) n.Add(U.Center(U.Txt(left.ToString(), 15, "#ffffff", 800)).Sz(34, 26).Look(left <= 5 ? "#e5533d" : "#d9000000", "#55ffffff", 13).Hide().At(ax + av - 6, ay - 8, 9)); }
        n.Add(Ui.Avatar(uid, name, av).At(ax, ay, 5)); if (info?.Away == true) n.Add(U.Draw(20, 20, P.Str("📡", 10, 10, 16, "#ffffff")).At(ax - 8, ay + 30, 8)); if (v.Stickers.TryGetValue(s, out var st)) n.Add(U.Canvas(58, 58, U.Draw(58, 58, P.Circle(29, 29, 28, "#ffffff", Th.Gold, 2)), U.Img($"img/stk_{st}.png", 46, 46).At(6, 6)).Hide().At(ax + 40, ay + 6, 10).With(x => x.Pop = true));
        if (v.Voice.FirstOrDefault(m => m.Uid == uid && uid != "") is { } vm) n.Add(U.Draw(22, 22, P.Circle(11, 11, 10.5, Voice.Talking.Contains(uid) ? "#2fa84f" : "#cc10161d", "#66ffffff"), P.Str(vm.Muted || !vm.Mic ? "🔇" : "🔊", 11, 11, 12, "#ffffff")).At(ax - 9, ay - 4, 9));
        if (badge != null) n.Add(U.Row(0, U.Txt(badge, 13, Th.Ink, 800)).P(7, 1).Look(Th.Gold, "#55000000", 9).Hide().At(ax + av - 10, ay + av - 18, 9)); var lv = v.LevelName(s);
        var tags = l.Where(x => x.text != "").Select(x => (N?)U.Row(3, U.Txt(x.text, 12, x.pill ? Th.Ink : "#e8e2d0", 700), x.suit != null ? U.Txt(Majlisk.Card.Symbols.GetValueOrDefault(x.suit, ""), 13, Red(x.suit) ? "#b3121d" : "#111111", 700) : null).P(7, 1).Look(x.pill ? Th.Soft : "#99000000", null, 8)).ToList();
        n.Add(U.Col(2, U.Row(5, dot != null ? U.Draw(12, 12, P.Circle(6, 6, 5.5, dot, "#55000000")) : null, U.Txt(name, 14, ProLooks.NameColor(uid, true) ?? "#17202a", 700).With(x => { x.Ellipsis = true; x.MaxW = 116; }), lv != null && v.Kind == "baloot" ? U.Txt(lv, 10.5, "#7a5a10", 700) : null).P(11, 1).Look(turn ? "#ffe9a8" : "#f6f3ea", turn ? "#45e06a" : null, 8, 2), tags.Count > 0 ? U.Wrap(3).Add(tags).With(x => { x.Justify = A.Center; x.Self = A.Center; }) : null, faces is { Count: > 0 } ? Mini(v.Kind, faces, faces.Count > 5 ? 26 : 34).With(x => x.Self = A.Center) : null).With(x => { x.Align = A.Center; x.Flow = true; }).Sz(SeatW, null).Hide().At(0, ay + av + 3, 7));
        var spoken = new[] { name + (info?.Bot == true ? "، روبوت" : "") + (info?.Away == true ? "، انقطع اتصاله" : ""), lv, turn ? "عليه الدور" : null, l.Select(x => x.text).NotEmpty().Join(), say, faces is { Count: > 0 } ? "أوراقه: " + faces.Select(f => f.Label).Join() : null }.NotEmpty().Join(); n.Id("seat" + s).Say(spoken); n.Focusable = true; n.Radius = 12;
        if (uid != "" && !uid.StartsWith("bot-") && !c.Local && s != v.Me) n.On(() => TableMenu.Member(uid)).With(x => x.Actions = new() { ("الملف الشخصي", () => Profiles.Show(uid, name)), ("إضافة صديق", () => Social.Request(name)), ("إبلاغ عن اللاعب", () => TableMenu.Member(uid)) }); return n;
    }
    /// <summary>الطاولة والكراسي حولها، والوسط</summary>
    public static N Stage(TableView v, double w, double h, Func<int, N> seat, IEnumerable<N?> center, string? say = null, Action? read = null, bool felt = true, bool mine = false)
    {
        var n = v.Seats.Count; var me = v.Me ?? 0; var g = U.Canvas(w, h); var side = n > 2 ? 86.0 : 60; var top = 62.0; if (felt) g.Add(Felt(v.Kind, w - side * 2, h - top - 4).At(side, top));
        for (var r = 1; r < n; r++) { var s = (me + r) % n; if (v.Seats.GetOr(s) == null) continue; var (x, y) = Spot(r, n, w, h); g.Add(seat(s).At(x, y, 5)); } if (v.Me == null || mine) { var (x, y) = Spot(0, n, w, h); g.Add(seat(me).At(x, y, 5)); }
        if (say != null) { var m = new N { Kind = K.Col }.Sz(w * .36, h * .34).At(w * .32, h * .42, 1).Say(say).Id("center"); m.Focusable = true; if (read != null) m.On(read); g.Add(m); } g.Add(center); return g;
    }
    public static readonly string[] Digits = { "1", "2", "3", "4", "5", "6", "7", "8", "9" };
    /// <summary>أوراقك: الأولى يمين، والأرقام تحتها</summary>
    public static N Hand(List<HandItem> l, double w, double h, double cw, bool myTurn, string turnText, bool fan = true)
    {
        var g = U.Canvas(w, h); var n = l.Count; if (n == 0) return g; var ch = cw * 1.42; var many = n > 12; if (many) { cw *= .86; ch = cw * 1.42; } var step = n > 1 ? Math.Min(cw + 8, (w - 60 - cw) / (n - 1)) : 0; var span = step * (n - 1) + cw; var x0 = (w + span) / 2 - cw; var mid = (n - 1) / 2.0; var ang = fan ? Math.Min(3, 24.0 / n) : 0;
        for (var i = 0; i < n; i++)
        {
            var it = l[i]; var k = mid - i; var pic = it.Pic(cw); pic.X = pic.Y = 0; var box = U.Canvas(cw, ch, pic).Id("h:" + it.Key).Say(it.Label, it.Tip).At(x0 - i * step, h - ch - 27 - (fan ? 10 : 2) + (fan ? k * k * (72.0 / (n * n + 20)) : 0) - (it.Selected ? 20 : 0), n - i).With(x => { x.Rotate = k * ang; x.Role = Role.Button; x.Radius = cw * .07; x.Anim = .18; x.Actions = it.Actions; x.Default = false; });
            box.Selected = it.Selected ? true : null; if (myTurn) { box.Enabled = it.Legal; if (!it.Legal) pic.Opacity = .5; } box.Click = it.Legal || myTurn ? it.Go : () => Say.Now(turnText); if (i == 0) box.Default = true; g.Add(box); if (i < 9 && step > 20) g.Add(U.Kbd((i + 1).ToString()).At(x0 - i * step + (step < cw ? cw - step / 2 - 10 : cw / 2 - 10), h - 24, 40));
        }
        return g;
    }
}
