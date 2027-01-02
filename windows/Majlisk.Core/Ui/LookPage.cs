namespace Majlisk;
public static partial class Pages
{
    static string? _look;
    static readonly string[] CardGames = { "tarneeb", "trix", "konkan", "shayeb", "lono", "n99", "farkle", "scopa" }, WideLook = { "n99", "scopa", "farkle" };
    public static readonly (string n, double s)[] TileSizes = { ("صغير", .85), ("وسط", 1), ("كبير", 1.15) };
    public static readonly (string n, string file, string a, string b)[] PoolTables = { ("أخضر", "green", "#1e8a5a", "#0b4a30"), ("كحلي", "navy", "#2b62a8", "#102c58"), ("عنابي", "wine", "#a82e44", "#55101e"), ("بنفسجي", "purple", "#7a4fc0", "#35206a"), ("رمادي فحمي", "gray", "#66707a", "#2a3036"), ("فيروزي", "teal", "#1c9aa6", "#0a4a54"), ("رملي", "sand", "#d8b878", "#8f7038") };
    public static readonly (string n, string wood, string butt, string ring)[] PoolCues = { ("خشبي", "#e2bd80", "#8f3f2f", "#ffe9a8"), ("أسود", "#3b3f43", "#1b1c1e", "#ffffff"), ("أزرق", "#e2bd80", "#17408c", "#ffffff"), ("أخضر", "#e2bd80", "#0f5a3a", "#ffe9a8"), ("عنابي", "#e2bd80", "#741527", "#ffe9a8"), ("أبيض", "#e9e4d6", "#dad4c4", "#ffe9a8"), ("ذهبي", "#e2bd80", "#d9b45a", "#4b4d50"), ("بنفسجي", "#e2bd80", "#4a2a8c", "#ffffff") };
    public static readonly string[] CueShapes = { "كلاسيكي", "مثلثات", "ألماس", "حلقات" };
    /// <summary>قسم اختيارات بعينات مرسومة</summary>
    static N Opts(string title, IEnumerable<(string name, N sample)> items, string key, int cur) { var w = U.Wrap(10); var i = 0; foreach (var (name, s) in items) { var k = i++; var on = k == cur; var n = U.Col(7, U.Center(s).Sz(null, 50), U.Txt(name, 13, on ? Th.Soft : Th.Text, on ? 700 : 500).With(t => t.Center = true)).P(5, 9).Look(Th.Panel, on ? Th.Gold : Th.Edge(.2), 15, on ? 2 : 1).Sz(104, null).Id(key + k).On(() => { Prefs.LookSet(key, k); Say.Now("اخترت " + name); App.Draw(); }); n.Role = Role.Radio; n.Checked = on; n.Name = $"{title}: {name}"; w.Add(n); } return U.Col(8, U.Head(title, 17), w); }
    static N Dot(string bg, string? edge = null, double w = 40, double h = 40, double r = 12, double bw = 3) => U.Col(0).Sz(w, h).Look(bg, edge, r, bw);
    static string Rad(string[] c) => "rad:" + string.Join(",", c); static string Lin(string[] c) => "lin:" + string.Join(",", c);
    static N LookPage()
    {
        if (!Session.IsPro) return Ui.Page("المظهر", Ui.Form(U.Choice("مظهر التطبيق", Th.Free.Select((n, i) => (n, Prefs.LookGet("uiFree") == i, (Action)(() => { Prefs.LookSet("uiFree", i); App.Draw(); })))), Ui.Body("المظهر يغيّر ألوان البرنامج وطاولات الألعاب كلها. تخصيص كل لعبة لحالها للمشتركين في الباقة الاحترافية.")));
        var names = new List<(string id, string n)> { ("ui", "الواجهة") }; names.AddRange(Games.Shown.Where(g => g != "chess").Select(g => (g, Games.Name(g)))); var g = _look ?? "ui"; var at = Math.Max(0, names.FindIndex(x => x.id == g)); g = names[at].id; var b = U.Col(18); int Get(string k) => Prefs.LookGet(k);
        var felts = Lk.Felts.Select(o => (o.Name, Dot(Rad(o.C)))).ToList(); var rims = Lk.Rims.Select(o => (o.Name, Dot(Lin(o.C), r: 20))).ToList();
        void Cards()
        {
            string K(string k) => g == "baloot" ? "card" + k : g + k; int Cur(string k) => g == "baloot" || !Prefs.LookHas(g + k) ? Get("card" + k) : Get(g + k);
            b.Add(Opts("وجه الورق", Lk.Faces.Select((n, i) => (n, U.Center(U.Txt(i == 1 ? "A" : "♠", 19, i == 3 ? "#f1dda0" : i == 2 ? "#2a1e05" : "#111111", 700)).Sz(30, 42).Look(i == 2 ? "#fff8e1" : i == 3 ? "#1f2a35" : "#ffffff", i >= 2 ? "#d9b45a" : "#cfc9b8", 5))), K("Face"), Cur("Face")), Opts("إطار الورق", Lk.Edges.Select(o => (o.Name, Dot("#ffffff", o.C[0], 30, 42, 5, 2))), K("Edge"), Cur("Edge")));
        }
        if (g == "ui") b.Add(Opts("لون الواجهة", Th.All.Select(o => (o.Name, Dot($"diag:{o.Glow},{o.Deep}", o.Mid, r: 20))), "uiColor", Get("uiColor")), Opts("الخلفية", Th.Backs.Select((n, i) => (n, Dot(i == 3 ? "#30ffffff" : Th.Window, Th.Gold, 52, 40, 9, 1))), "uiBg", Get("uiBg")));
        else if (g == "baloot") { b.Add(Opts("شكل الطاولة", Lk.Shapes.Select((n, i) => (n, Dot("#1b7557", "#8b5a2b", 50, 38, i == 0 ? 19 : i == 1 ? 10 : i == 2 ? 14 : 2))), "balootShape", Lk.Shape(g)), Opts("لون الطاولة", felts, "balootFelt", Get("balootFelt")), Opts("حافة الطاولة", rims, "balootRim", Get("balootRim"))); Cards(); }
        else if (g == "domino") b.Add(Opts("لون الطاولة", felts, "dominoFelt", Get("dominoFelt")), Opts("حافة الطاولة", rims, "dominoRim", Get("dominoRim")), Opts("لون الأحجار", Lk.Tiles.Select(o => (o.Name, U.Center(U.Draw(7, 7, P.Circle(3.5, 3.5, 3, o.C[1]))).Sz(50, 25).Look(o.C[0], o.C[2], 5))), "dominoTile", Get("dominoTile")), Opts("حجم الأحجار", TileSizes.Select(x => (x.n, Dot("#faf7ee", "#9e9886", 22 * x.s, 42 * x.s, 4, 1))), "dominoSize", Prefs.LookHas("dominoSize") ? Get("dominoSize") : 1));
        else if (g == "jackaroo") { b.Add(Opts("لوحة الجاكارو", Lk.Boards.Select(o => (o.Name, Dot($"diag:{o.C[0]},{o.C[1]}", o.C[2], 42, 42, 13, 4))), "jkBoard", Get("jkBoard"))); Cards(); }
        else if (g == "ludo") b.Add(Opts("نرد اللودو", Lk.Dices.Select(o => (o.Name, Die(o.C))), "ludoDice", Get("ludoDice")));
        else if (g == "pool") b.Add(Opts("لون الطاولة", PoolTables.Select(o => (o.n, Dot($"rad:{o.a},{o.b}", "#5c3a1a", 34, 46, 7, 4))), "poolTable", Get("poolTable")), Opts("لون العصا", PoolCues.Select((o, i) => (o.n, CuePic(i))), "poolCue", Get("poolCue")), Opts("شكل العصا", PoolBoard.Shapes.Select((n, i) => (n, CuePic(Get("poolCue")))), "poolCueShape", Get("poolCueShape")));
        else if (CardGames.Contains(g))
        {
            if (g == "trix") b.Add(Opts("شكل الطاولة", new[] { "دائرية", "ناعمة", "مثمّنة", "حادة" }.Select((n, i) => (n, Dot("#1b7557", "#8b5a2b", 50, 38, i == 0 ? 19 : i == 1 ? 10 : i == 2 ? 14 : 2))), "trixShape", Get("trixShape"))); if (WideLook.Contains(g)) b.Add(Opts("شكل الطاولة", Lk.WideShapes.Select((n, i) => (n, Dot("#1b7557", "#8b5a2b", 50, 38, i == 0 ? 19 : i == 1 ? 10 : i == 2 ? 14 : 2))), g + "Shape", Get(g + "Shape"))); b.Add(Opts("لون الطاولة", felts, g + "Felt", Get(g + "Felt")), Opts("حافة الطاولة", rims, g + "Rim", Get(g + "Rim")));
            if (g == "farkle") b.Add(Opts("لون النرد", Lk.Dices.Select(o => (o.Name, Die(o.C))), "farkleDice", Get("farkleDice"))); else if (g != "lono") Cards();
        }
        if (g != "ui") b.Add(Opts("خلفية الشاشة", Lk.Bgs.Select(o => (o.Name, Dot(o.C.Length == 0 ? Th.Window : Rad(o.C), "#33ffffff", 52, 40, 9, 1))), g + "Bg", Get(g + "Bg")));
        return Ui.Page("المظهر", U.Col(18, Ui.Tabs("تخصيص المظهر", names.Select(x => x.n).ToArray(), at, i => _look = names[i].id), b.Id("look:" + g)));
    }
    static N Die(string[] c) => U.Draw(40, 40, P.Rect(1, 1, 38, 38, c[0], 9), P.Circle(11, 11, 4, c[1]), P.Circle(20, 20, 4, c[1]), P.Circle(29, 29, 4, c[1]));
    static N CuePic(int i) { var c = PoolCues[Math.Clamp(i, 0, PoolCues.Length - 1)]; return U.Draw(82, 14, P.Poly(c.wood, null, 0, 0, 5, 50, 3.5, 50, 10.5, 0, 9), P.Rect(50, 3, 5, 8, c.ring), P.Poly(c.butt, null, 0, 55, 3, 82, 2, 82, 12, 55, 11)); }
}
