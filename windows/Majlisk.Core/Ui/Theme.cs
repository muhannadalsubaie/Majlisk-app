namespace Majlisk;

/// <summary>ألوان الواجهة: نفس مظاهر الجوال</summary>
public record UiColors(string Name, string Deep, string Glow, string Card, string Card2, string Light, string Mid, string Dark, string Ink, string? Panel = null, string? Line = null, string? GameA = null, string? GameB = null, bool Glassy = false, string? Text = null, string? Dim = null);
public static class Col
{
    static (int r, int g, int b) P(string c) { var v = Convert.ToInt32(c[^6..], 16); return (v >> 16, v >> 8 & 255, v & 255); }
    public static string Mix(string a, string b, double t) { var (x, y) = (P(a), P(b)); int M(int p, int q) => (int)Math.Round(p + (q - p) * t); return $"#{M(x.r, y.r):x2}{M(x.g, y.g):x2}{M(x.b, y.b):x2}"; }
    /// <summary>نفس اللون بشفافية</summary>
    public static string Al(string c, double a) => $"#{(int)(Math.Clamp(a, 0, 1) * 255):x2}{c[^6..]}";
}
public static class Th
{
    public static readonly UiColors White = new("أبيض", "#f2f3f5", "#ffffff", "#ffffff", "#f7f8fa", "#9a7418", "#d4af37", "#a8841e", "#ffffff", "#ffffff", "#e3e5e9", "#ffffff", "#f1f2f5", Text: "#1c1f24", Dim: "#6b7280"),
        Green = new("أخضر", "#0b241b", "#1b4d39", "#133a2b", "#1b4d39", "#e8cf7a", "#d4af37", "#8a6a22", "#2a1e05", "#133a2b", "#1b4d39");
    public static readonly UiColors[] All =
    {
        new("ليلي ذهبي", "#0b0f14", "#1b2530", "#141b22", "#232d38", "#f1dda0", "#d9b45a", "#8a6a22", "#2a1e05", "#17202a", "#26323f", "#2b3a4a", "#18212b"),
        new("زمرّدي", "#06231a", "#0f4a37", "#0e3327", "#16503d", "#a8efc9", "#3fcb8b", "#1e7a52", "#04261a"), new("كحلي ملكي", "#070d1f", "#16264d", "#101a36", "#1c2b55", "#b9d4ff", "#5b9bff", "#2a5bb0", "#06122b"),
        new("عنّابي", "#1f070c", "#4a1220", "#2e0c14", "#4a1622", "#f7b8c4", "#e0607a", "#8e2238", "#2a0710"), new("بنفسجي ملكي", "#140a24", "#33195a", "#1f1236", "#2e1c4e", "#dcc6ff", "#a97bff", "#6338b8", "#170a30"),
        new("صحراوي", "#1c130b", "#4a3420", "#2b1e13", "#3d2b1b", "#f2c98a", "#d08a45", "#8a5222", "#2a1405"), new("أسود فضي", "#08090b", "#23262b", "#16181c", "#24272d", "#e8ecf1", "#b4bcc8", "#6b7380", "#111418"),
        new("فيروزي", "#04191c", "#0e4248", "#0b2c30", "#124449", "#a6f0ec", "#35c9c1", "#13827c", "#03211f"), new("أسود زجاجي", "#000000", "#1c1c1f", "#141416", "#202124", "#f2f3f5", "#c9cdd3", "#80868f", "#0b0b0c", "#17181a", "#2b2d31", "#26272b", "#111113", true),
        new("لؤلؤي", "#f3ecdf", "#fbf7ef", "#ffffff", "#f6efe2", "#8a6420", "#c9a24a", "#9c7a2e", "#ffffff", "#fbf6ec", "#e2d6bf", "#ffffff", "#f1e7d3", Text: "#2b2418", Dim: "#7a6e5c"),
        new("سماوي", "#e6f0f9", "#f7fbff", "#ffffff", "#eef5fc", "#1f5aa6", "#3e82d6", "#2a64b0", "#ffffff", "#f7fafe", "#cfe0ef", "#ffffff", "#e3eef9", Text: "#14263a", Dim: "#5e748a"),
        new("وردي رملي", "#f8eae4", "#fff8f5", "#fffdfb", "#fbefea", "#9a3f52", "#c9687c", "#a84c60", "#ffffff", "#fff8f5", "#ebd3c9", "#fffdfb", "#f5e4dd", Text: "#3a1f24", Dim: "#8a6b70"), White,
    };
    public static readonly string[] Free = { "الأساسي", "أبيض", "ليلي ذهبي" }, Backs = { "سادة", "نقشة السدو", "سماء نجوم", "زجاجي متوهّج" };
    public static UiColors Cur => Session.IsPro ? All[Math.Clamp(Prefs.LookGet("uiColor"), 0, All.Length - 1)] : Prefs.LookGet("uiFree") switch { 1 => White, 0 => Green, _ => All[0] };
    public static int Back => Session.IsPro ? Math.Clamp(Prefs.LookGet("uiBg"), 0, 3) : 0;
    public static bool Bright => Cur.Text != null;
    public static string Text => Cur.Text ?? "#f4efe2"; public static string Dim => Cur.Dim ?? "#b9c4bd"; public static string Gold => Cur.Mid; public static string Soft => Cur.Light; public static string Ink => Cur.Ink; public static string Deep => Cur.Deep;
    public static string Panel => Glass ? "#16ffffff" : Cur.Panel ?? Col.Mix(Cur.Card, Cur.Card2, .3); public static string Line => Cur.Line ?? Col.Mix(Cur.Card2, "#ffffff", .04); public static string Btn => Glass ? "#20ffffff" : Cur.Card2; public static string Side => Glass ? "#14ffffff" : Cur.Card;
    static bool Glass => Back == 3 || Cur.Glassy;
    public static string GoldGrad => $"lin:{(Bright ? Cur.Mid : Col.Mix(Cur.Light, Cur.Mid, .45))},{(Bright ? Cur.Dark : Col.Mix(Cur.Mid, Cur.Dark, .25))}";
    public static string Tile => $"diag:{Cur.GameA ?? Col.Mix(Cur.Card2, "#ffffff", .06)},{Cur.GameB ?? Col.Mix(Cur.Card, Cur.Glow, .25)}";
    public static string Window => $"lin:{Cur.Glow},{Cur.Deep}";
    public static string Edge(double a) => Col.Al(Cur.Mid, a);
    public const string Danger = "#c0392b", OnlineDot = "#45e06a";
}
public record LookOpt(string Name, params string[] C);
/// <summary>تخصيص شكل الألعاب: نفس خيارات الجوال، والمشترك بس يغيّرها</summary>
public static class Lk
{
    public static readonly LookOpt[] Felts = { new("أخضر زمردي", "#1e6b4a", "#145036", "#0b241b"), new("أزرق ليلي", "#3a68ac", "#1f3b66", "#0e1c33"), new("عنابي", "#a52a3a", "#6a1420", "#3a0c13"), new("بنفسجي", "#7a4fb0", "#4a2d70", "#2a1746"), new("رمادي فحمي", "#4a525c", "#2b3036", "#15181c"), new("رملي", "#d9c08a", "#b09460", "#8a6f3a"), new("لؤلؤي", "#d6eedd", "#a9d3b6", "#7fb394"), new("سماوي", "#d6eaf8", "#a9cdeb", "#7eaed8"), new("وردي رملي", "#f6e6cf", "#e3c9a2", "#c9a97c"), new("أبيض", "#ffffff", "#eef0f3", "#c9ced6"), new("كحلي", "#3e5873", "#2e4256", "#18232e") };
    public static readonly LookOpt[] Bgs = { new("خلفية التطبيق"), new("أسود", "#1a1a1c", "#000000"), new("ليلي", "#1e2c38", "#0a1016"), new("كحلي", "#1c2a4a", "#070c18"), new("بني", "#33261a", "#110b06"), new("زيتي", "#223326", "#0a120c"), new("عنابي", "#361820", "#120609") };
    public static readonly LookOpt[] Rims = { new("خشب", "#8a5a2b", "#5c3a1a", "#3b2410"), new("ذهب", "#f1dda0", "#d9b45a", "#8a6a22"), new("رخام", "#f2f0ea", "#c8c4ba", "#8e8a80"), new("أسود", "#3a3f46", "#22262b", "#0b0f14"), new("خشب فاتح", "#ead3a8", "#c9a26a", "#9c7440"), new("سماوي", "#ffffff", "#c9d3dd", "#94a3b4"), new("وردي ذهبي", "#f2c9b8", "#d59c88", "#a86e5c") };
    public static readonly LookOpt[] Edges = { new("كلاسيكي", "#cfc9b8"), new("ذهبي", "#d9b45a"), new("عنابي", "#7a1f2b"), new("أزرق", "#2b4c7e") };
    public static readonly string[] Faces = { "كلاسيكي", "خط كبير", "ذهبي", "ليلي" }, Shapes = { "دائرية", "مستطيلة", "ثمانية", "مربعة" }, WideShapes = { "بيضاوية", "مستديرة", "ثمانية", "مربعة" };
    public static readonly LookOpt[] Tiles = { new("عادي", "#faf7ee", "#1a1a1a", "#9e9886"), new("أسود بنقط ذهبية", "#2a2e33", "#f1dda0", "#0b0f14"), new("ذهبي", "#f1dda0", "#2a1e05", "#8a6a22"), new("أزرق", "#3a68ac", "#ffffff", "#1b3157") };
    public static readonly LookOpt[] Boards = { new("خشب", "#efc987", "#d9a55c", "#8a5a30", "#5a3517", "#3f240c", "#8a5a28", "#5a3517"), new("زمردي", "#1f7a57", "#0f4a34", "#8a5a30", "#4a2d13", "#03140d", "#0d3a28", "#f1dda0"), new("ليلي وذهب", "#2a4673", "#162a4a", "#d9b45a", "#8a6a22", "#050b16", "#132544", "#f1dda0"), new("أسود وذهب", "#343438", "#1a1a1d", "#e4c48f", "#8a6232", "#000000", "#0e0e10", "#e4c48f"), new("عنابي", "#8a2a38", "#4f121c", "#d9b45a", "#8a6a22", "#1e0509", "#45101a", "#f1dda0"), new("رمادي", "#66707c", "#3a414a", "#23272c", "#0b0f14", "#0c0e11", "#262b31", "#eef1f5"), new("لؤلؤي", "#fbf6ea", "#efe3c8", "#d8b98a", "#a9824f", "#b9a27a", "#e2d3b3", "#6e5530"), new("سماوي", "#f4f9fe", "#ddebf7", "#c9d3dd", "#94a3b4", "#9db4cc", "#d2e2f1", "#2a4a70"), new("وردي رملي", "#fff6f1", "#f6e0d6", "#f2c9b8", "#d59c88", "#c9a097", "#ebd1c6", "#7a3e4a") };
    public static readonly LookOpt[] Dices = { new("عادي", "#ffffff", "#1a1a1a"), new("ذهبي", "#f1dda0", "#2a1e05"), new("أسود", "#2a2e33", "#f1dda0"), new("ياقوتي", "#c8394b", "#ffffff") };
    static int Get(string k) => Prefs.LookGet(k);
    static LookOpt Pick(LookOpt[] l, string key)
    {
        if (Session.IsPro) return l[Math.Clamp(Get(key), 0, l.Length - 1)];
        var f = Get("uiFree"); var want = f == 0 ? null : l == Felts ? f == 1 ? "أبيض" : "كحلي" : l == Rims ? "ذهب" : l == Boards ? f == 1 ? "لؤلؤي" : "ليلي وذهب" : null; return l.FirstOrDefault(x => x.Name == want) ?? l[0];
    }
    public static string[] Felt(string g) => Pick(Felts, g + "Felt").C; public static string[] Rim(string g) => Pick(Rims, g + "Rim").C; public static string[] Bg(string g) => Pick(Bgs, g + "Bg").C;
    static string FaceKey(string g, string k) => g == "baloot" || !Prefs.LookHas(g + k) ? "card" + k : g + k;
    public static string Edge(string g) => Pick(Edges, FaceKey(g, "Edge")).C[0]; public static int Face(string g) => Session.IsPro ? Math.Clamp(Get(FaceKey(g, "Face")), 0, 3) : 0;
    public static string[] Tile => Pick(Tiles, "dominoTile").C; public static string[] Board => Pick(Boards, "jkBoard").C; public static string[] Dice(string g) => Pick(Dices, g + "Dice").C;
    public static int Shape(string g) => g == "baloot" ? Session.IsPro ? Prefs.LookHas("balootShape") ? Get("balootShape") : 1 : 1 : Session.IsPro ? Get(g + "Shape") : 0;
}
