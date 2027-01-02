using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>صور تجي من النت (الصور الشخصية ومرفقات الدعم)، وتتحفظ بالذاكرة</summary>
public static class Pics
{
    public static readonly Dictionary<string, byte[]> Bytes = new(); static readonly HashSet<string> Asked = new(); static readonly Dictionary<string, int> Ver = new();
    public static void Bump(string uid) { Ver[uid] = Ver.GetValueOrDefault(uid) + 1; App.Draw(); }
    public static string? Avatar(string? uid) => string.IsNullOrEmpty(uid) || uid.StartsWith("bot") || uid.StartsWith("local") || !Net.Online ? null : Get($"mem:a:{uid}:{Ver.GetValueOrDefault(uid)}", $"/avatar/{uid}?v={Ver.GetValueOrDefault(uid)}", false);
    public static string? Get(string key, string path, bool auth)
    {
        if (Bytes.ContainsKey(key)) return key; if (!Asked.Add(key)) return null;
        App.Run(async () =>
        {
            byte[]? b = null; try { if (auth) b = await Api.Bytes(path); else { using var r = await Api.Http.GetAsync(Api.Base + path); if (r.IsSuccessStatusCode) b = await r.Content.ReadAsByteArrayAsync(); } } catch { App.Post(() => App.After(20_000, () => Asked.Remove(key))); }
            if (b is { Length: > 0 }) App.Post(() => { Bytes[key] = b; App.Draw(); });
        });
        return null;
    }
}
/// <summary>إطار الصورة ولون الاسم للمشتركين</summary>
public static class ProLooks
{
    public static readonly Dictionary<string, (string? f, int c)> Map = new(); static readonly HashSet<string> Asked = new(); static readonly List<string> Wait = new(); static bool _q;
    public static readonly (string id, string name)[] Frames = { ("bronze", "برونزي"), ("silver", "فضي"), ("gold", "ذهبي"), ("crown", "التاج") };
    public static readonly string[] Colors = { "#f5d77a", "#7fe0a0", "#7cc4ff", "#ff8a8a", "#c9a0ff", "#ffb36b", "#ff9fd6" }, Dark = { "#8a6516", "#0a6b3a", "#0e5a8a", "#a32020", "#5b2a99", "#a8520a", "#a3236e" }, ColorNames = { "ذهبي", "أخضر", "أزرق", "أحمر", "بنفسجي", "برتقالي", "وردي" };
    public static (string? f, int c) Of(string? uid)
    {
        if (string.IsNullOrEmpty(uid) || uid.StartsWith("bot") || uid.StartsWith("local") || !Net.Online) return default; if (Map.TryGetValue(uid, out var v)) return v;
        if (Asked.Add(uid)) { Wait.Add(uid); if (!_q) { _q = true; App.After(150, Ask); } } return default;
    }
    static void Ask()
    {
        _q = false; var l = Wait.Take(40).ToList(); Wait.RemoveRange(0, l.Count); if (Wait.Count > 0) { _q = true; App.After(150, Ask); } if (l.Count == 0) return;
        App.Run(async () => { try { var o = (await Api.Post("/profile/looks", ("uids", l))).Obj("looks"); App.Post(() => { foreach (var u in l) Map[u] = o.Obj(u) is { } x ? (x.StrN("f"), x.Int("c")) : default; App.Draw(); }); } catch { App.Post(() => l.ForEach(u => Asked.Remove(u))); } });
    }
    public static string? NameColor(string? uid, bool? light = null) => Of(uid).c is >= 1 and <= 7 and var c ? (light ?? Th.Bright ? Dark : Colors)[c - 1] : null;
}

/// <summary>قطع مشتركة بين الصفحات والطاولات</summary>
public static class Ui
{
    public static readonly Dictionary<string, string[]> Fans = new() { ["tarneeb"] = new[] { "SA", "HK", "D7" }, ["trix"] = new[] { "HK", "SQ", "DJ" }, ["konkan"] = new[] { "C5", "C6", "JK" }, ["shayeb"] = new[] { "DQ", "CQ", "HK" }, ["lono"] = new[] { "H7", "DA", "S4" }, ["n99"] = new[] { "C9", "SK", "H10" }, ["scopa"] = new[] { "D7", "CA", "HK" } };
    public static string NeedsNet => "يحتاج إنترنت";
    public static N Avatar(string? uid, string name, double s = 46, string? frame = null)
    {
        var bot = string.IsNullOrEmpty(uid) || uid.StartsWith("bot"); var src = Pics.Avatar(uid); var f = frame ?? ProLooks.Of(uid).f; var (a, b) = f switch { "bronze" => ("#c98b4e", "#6b3f1b"), "silver" => ("#d5d8dc", "#7b8187"), "gold" or "crown" => ("#e9c25a", "#8a6516"), _ => (Th.Gold, "") };
        var n = new N { Kind = K.Canvas, Ltr = true }.Sz(s, s); var p = new List<P>(); if (b != "") { p.Add(P.Circle(s / 2, s / 2, s / 2 + s * .09, b)); } p.Add(P.Circle(s / 2, s / 2, s / 2 - 1, Th.Line, b == "" ? Th.Gold : a, b == "" ? 1.6 : s * .07));
        n.Add(U.Draw(s, s, p.ToArray())); if (src != null) n.Add(new N { Kind = K.Image, Src = src, Hidden = true, Radius = s / 2, Clip = true }.Sz(s - 5, s - 5).At(2.5, 2.5).With(x => x.Role = Role.Image)); else n.Add(U.Draw(s, s, P.Str(bot ? "🤖" : name.Trim().Take(1), s / 2, s / 2, s * (bot ? .5 : .42), Th.Gold, true)));
        if (f == "crown") n.Add(U.Draw(s, s, P.Str("👑", s / 2, -s * .05, s * .32, "#ffffff"))); return n.Hide();
    }
    public static N CardPic(string code, double w, double rot = 0) => new N { Kind = K.Col, Hidden = true, Rotate = rot, Clip = true }.Sz(w, w * 1.42).Look("#fdfcf8", "#55000000", Math.Max(3, w * .07), .7).Add(U.Img($"cards/{code}.png", w - 1.4, w * 1.42 - 1.4));
    public static N GameIcon(string k, double w)
    {
        var h = w * .7;
        if (Games.Main.Contains(k)) return U.Img($"img/{k}_table.png", w, h); if (k == "chess") return U.Img("img/chess_wn.png", w, h);
        if (Fans.TryGetValue(k, out var f)) return U.Canvas(w, h, f.Select((c, i) => (N?)CardPic(c, w * .36, (i - 1) * 13).At(w * (.08 + .24 * i), h * .08 + Math.Abs(i - 1) * 3, i)).ToArray()).Hide();
        return U.Draw(w, h, P.Str(k == "pool" ? "🎱" : "🎲", w / 2, h / 2, h * .8, "#ffffff"));
    }
    public static N Note(string s) => U.Dim(s, 14);
    public static N Body(string s) => U.Txt(s, 16);
    /// <summary>صفحة بعنوان وزر رجوع، والمحتوى يتمرر</summary>
    public static N Page(string title, N body, N? side = null, bool back = false) => U.Col(14, U.Row(14, back ? U.Small("رجوع", Nav.Back, key: "Esc") : null, U.Head(title, 25).Fl(), side), U.Scroll(body.P(2, 4)).Fl()).P(28, 20);
    public static N Form(params N?[] c) => U.Col(14, c).With(n => { n.MaxW = 680; n.Self = A.Center; });
    public static N Err(string s) => U.Txt(s, 15, Th.Soft, 600).With(n => n.Live = true);
    /// <summary>سطر في قائمة: صورة واسم ووصف وأزرار</summary>
    public static N Person(string? uid, string name, string sub, params N?[] buttons) => U.Row(12, Avatar(uid, name, 40), U.Col(1, U.Txt(name, 16, ProLooks.NameColor(uid), 700).With(n => n.Hidden = true), sub == "" ? null : U.Dim(sub, 13).Hide()).Fl()).Add(buttons).P(14, 9).Look(Th.Panel, Th.Edge(.18), 14);
    public static N Tabs(string label, string[] names, int at, Action<int> go)
    {
        var r = U.Wrap(8); for (var i = 0; i < names.Length; i++) { var k = i; var on = i == at; var b = U.Row(0, U.Txt(names[i], 15, on ? Th.Ink : Th.Text, 700)).P(18, 8).Look(on ? Th.GoldGrad : Th.Btn, on ? null : Th.Edge(.35), 13).Id("tab" + i); b.Click = () => { go(k); App.Draw(); }; b.Role = Role.Tab; b.Selected = on; b.Name = names[i]; b.Help = $"تبويب {i + 1} من {names.Length}"; r.Add(b); }
        return r;
    }
    /// <summary>اختيار من قائمة طويلة</summary>
    public static N Drop(string label, string value, Action open) => U.Btn($"{label}: {value} ▾", open, say: $"{label}، {value}، قائمة");
    public static void Pick(string title, IEnumerable<(string text, bool on, Action go)> items) { var l = items.ToList(); Nav.Dialog("pick:" + title, () => Dlg(title, new[] { U.Col(8, l.Select((x, i) => (N?)U.Btn(x.on ? "✓ " + x.text : x.text, () => { Nav.Close("pick:" + title); x.go(); App.Draw(); }, gold: x.on, say: x.text + (x.on ? "، محدد" : "")).Id("o" + i).With(n => n.Default = x.on)).ToArray()) })); }
    /// <summary>نافذة فوق الصفحة</summary>
    public static N Dlg(string title, IEnumerable<N?> body, double w = 560, Action? close = null)
        => new N { Kind = K.Col, Gap = 14, Role = Role.Dialog, Name = title, W = w, Self = A.Center, MaxH = Frame.H - 40 }.P(24, 20).Look(Th.Bright ? "#ffffff" : Col.Mix(Th.Deep, Th.Cur.Card, .7), Th.Edge(.6), 20, 1.5).Add(
            U.Row(10, U.Head(title, 21).Fl(), U.Small("إغلاق", close ?? (() => Nav.Close()), key: "Esc")), U.Scroll(U.Col(12).Add(body).P(3, 3)).With(n => n.MaxH = Frame.H - 130));
    public static void Ask(string title, string text, string yes, Action go, bool danger = true, string no = "إلغاء") => Nav.Dialog("ask", () => Dlg(title, new[] { Body(text).With(n => { n.Focusable = true; n.Default = true; }), U.Row(12, U.Btn(yes, () => { Nav.Close("ask"); go(); }, danger: danger, gold: !danger).Fl(), U.Btn(no, () => Nav.Close("ask")).Fl()) }, 480));
    public static void Menu(string title, IEnumerable<(string text, Action go, bool danger)> items) { var l = items.ToList(); Nav.Dialog("menu", () => Dlg(title, l.Select((x, i) => (N?)U.Btn(x.text, () => { Nav.Close("menu"); x.go(); }, danger: x.danger).Id("m" + i)), 440)); }
    public static async Task Try(Func<Task> f, Func<Exception, string>? err = null) { try { await f(); } catch (Exception e) { var t = err?.Invoke(e) ?? "حدث خطأ، حاول مرة أخرى"; Say.Now(t); Toast.Show(t); } }
    public static void Do(Func<Task> f, string? done = null, Func<Exception, string>? err = null, Action? then = null) => App.Run(() => Try(async () => { await f(); if (done != null) Say.Now(done); App.Post(() => { then?.Invoke(); App.Draw(); }); }, err));
    public static bool Offline => !Net.Online;
}
