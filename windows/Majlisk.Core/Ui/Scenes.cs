using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>مشاهد جاهزة للتصوير والفحص بأسماء وهمية: كل الصفحات، وكل الألعاب من طاولة حقيقية بدون نت</summary>
public static class Scenes
{
    static readonly string[] Ppl = { "أبو فهد", "سعد", "نواف", "خالد", "ريم", "عبدالله" }; static JsonObject O(params (string, object?)[] p) => J.Of(p); static JsonArray Ar(params object?[] x) => new(x.Select(J.Node).ToArray()); static bool _in;
    static void In() { if (_in) return; _in = true; Gates.Demo = true; Session.Demo(new Profile { Username = "أبو فهد", Coins = 240, Loaded = true, Terms = 1, ProUntil = App.Now + 86_400_000 }); Hub.FriendsOnline = 2; Hub.Friends = new() { new("u1", "سعد", true, null, false, "", ""), new("u2", "نواف", true, "t1", false, "بلوت", ""), new("u3", "ريم", false, null, false, "", "") }; Pages.DemoBoard(O(("champions", O(("month", "2027-01"), ("list", Ar(O(("uid", "u1"), ("username", "سعد"), ("kind", "baloot"), ("best", 9)), O(("uid", "u2"), ("username", "نواف"), ("kind", "chess"), ("best", 7)))))))); }
    static TableRow Row(string id, string owner, string kind, int n, string st, string score = "", string title = "") => new(id, owner, false, n, n, st, kind, "classic", Enumerable.Range(0, n).Select(i => (Ppl[i], "player")).ToList(), score, false, title, 4, "", "", false);
    static Func<Task> P(Page p, string a = "", Action? pre = null) => async () => { In(); if (Nav.Conn != null) Nav.CloseTable(); Nav.Dialogs.Clear(); pre?.Invoke(); Nav.Go(p, a); pre?.Invoke(); App.Draw(); await Task.Delay(250); };
    static async Task<bool> Until(Func<bool> f, int ms) { var e = App.Now + ms; while (App.Now < e) { if (f()) return true; await Task.Delay(40); } return f(); }
    /// <summary>طاولة حقيقية مع الروبوتات لين يجي دورك بعد كم لعبة</summary>
    public static async Task<TableConn> Game(string kind, string variant = "classic", int turns = 1, int ms = 20_000)
    {
        In(); if (Nav.Conn != null) Nav.CloseTable(); Nav.Dialogs.Clear(); Nav.Open(LocalEngine.MakeId(kind, variant)); var c = Nav.Conn!; TablePage.StartOffline(); await Until(() => c.View != null, 15_000); for (var s = 1; s < (c.View?.Seats.Count ?? 4) && s < 4; s++) if (c.View?.Seats[s] == null) c.Send("addBot", ("seat", s)); c.Send("start", ("turnLimit", 0)); await Until(() => c.View?.Playing == true, 8000);
        for (var i = 0; i < turns; i++) { await Until(() => c.View is { } v && (v.MyTurn || v.Over), ms); if (i < turns - 1 && c.View is { MyTurn: true }) { AutoPlay.Step(c); await Task.Delay(300); } } await Task.Delay(1700); return c;
    }
    static Func<Task> G(string kind, string variant = "classic", int turns = 1, Action? then = null) => async () => { await Game(kind, variant, turns); then?.Invoke(); await Task.Delay(300); };
    /// <summary>نفس المشهد كأنه على الخادم: أسماء وصوت ودردشة</summary>
    static Func<Task> Net0(string kind, string variant = "classic", int turns = 1) => async () =>
    {
        var v = (await Game(kind, variant, turns)).View!; var o = (JsonObject)v.O.DeepClone(); var n = v.Seats.Count; var me = v.Me ?? 0; for (var s = 0; s < n; s++) { if (o["seats"]![s] == null) continue; ((JsonObject)o["seats"]![s]!)["username"] = Ppl[(s - me + n) % n]; ((JsonObject)o["seats"]![s]!)["isBot"] = false; o["seatUids"]![s] = s == me ? "local" : "u" + s; }
        o["ownerUid"] = "local"; o["ownerName"] = Ppl[0]; o["voice"] = Ar(Enumerable.Range(0, Math.Min(n, 4)).Select(s => (object?)O(("uid", s == me ? "local" : "u" + s), ("username", Ppl[(s - me + n) % n]), ("session", "x"), ("muted", s == 1), ("mic", true))).ToArray()); o["clock"] = O(("seat", v.Turn < 0 ? me : v.Turn), ("limit", 30), ("remainingMs", 21_000)); var c = Nav.Demo("demo"); c.Chat.Add(new("u1", "سعد", "يلا يا شباب، اللي يخسر عليه القهوة", false)); c.Chat.Add(new("local", "أبو فهد", "جاهز", true)); c.Chat.Add(new("system", "", "انضم نواف للمحادثة الصوتية", false)); c.Demo(new TableView(o)); await Task.Delay(700);
    };
    static JsonObject Tour(string name, string phase, int live) => O(("id", "x" + name), ("name", name), ("phase", phase), ("game", "بلوت"), ("format", "knockout"), ("teams", 8), ("teamSize", 2), ("owner", "سعد"), ("live", live), ("joined", live > 0), ("startAt", App.Now + 7_200_000), ("next", App.Now + 3_600_000), ("lives", live > 0 ? Ar(O(("id", "m1"), ("label", "نصف النهائي"), ("a", "سعد ونواف"), ("b", "ريم وخالد"), ("score", "62 - 45"))) : Ar()));
    public static List<(string name, Func<Task> go)> All() => new()
    {
        ("01-home", P(Page.Home)), ("02-friends", P(Page.Friends)), ("03-tables", P(Page.Tables, "", () => Tables.Rows = new() { Row("a", "سعد", "baloot", 3, "waiting"), Row("b", "نواف", "baloot", 4, "playing", "لنا 45، لهم 62", "ديوانية نواف"), Row("c", "ريم", "chess", 2, "playing"), Row("d", "خالد", "domino", 1, "waiting") })), ("04-tours", P(Page.Tours, "", () => TourPages.Demo(new() { Tour("كأس المجلس", "run", 1), Tour("بطولة الخميس", "invite", 0) }, null))), ("05-tourcreate", P(Page.Tours, "create")), ("06-look", P(Page.Look)), ("07-settings", P(Page.Settings)), ("08-create", P(Page.Create, "baloot")), ("09-howto", P(Page.HowTo, "baloot")), ("10-notes", P(Page.Notes)), ("11-support", P(Page.Support)),
        ("12-auth", async () => { In(); if (Nav.Conn != null) Nav.CloseTable(); Gates.Demo = false; App.Draw(); await Task.Delay(300); }),
        ("20-baloot-bid", async () => { Gates.Demo = true; await Net0("baloot")(); }), ("21-baloot-play", Net0("baloot", "classic", 4)), ("22-lobby", async () => { In(); Gates.Demo = true; if (Nav.Conn != null) Nav.CloseTable(); Nav.Open(LocalEngine.MakeId("baloot", "classic")); await Until(() => Nav.Conn?.View != null, 15_000); await Task.Delay(300); }), ("23-menu", async () => { TableMenu.Open(); await Task.Delay(300); }),
        ("30-tarneeb", Net0("tarneeb", "classic", 3)), ("31-trix", Net0("trix", "classic", 6)), ("32-konkan", Net0("konkan", "classic", 2)), ("33-shayeb", Net0("shayeb", "classic", 2)), ("34-lono", Net0("lono", "classic", 3)), ("35-n99", Net0("n99", "classic", 3)), ("36-scopa", Net0("scopa", "classic", 3)), ("37-farkle", Net0("farkle", "classic", 3)),
        ("40-domino", Net0("domino", "classic", 5)), ("41-ludo", Net0("ludo", "classic", 6)), ("42-jackaroo", Net0("jackaroo", "classic", 4)), ("43-chess", Net0("chess", "classic", 1)), ("44-pool", Net0("pool", "classic", 1)),
        ("50-home-en", async () => { I18n.Set("en"); await P(Page.Home)(); }), ("51-baloot-en", async () => { await Net0("baloot", "classic", 3)(); }), ("52-chess-en", async () => { await Net0("chess", "classic", 1)(); }), ("53-settings-fr", async () => { I18n.Set("fr"); await P(Page.Settings)(); }),
    };
}
/// <summary>لاعب آلي يلعب بالواجهة نفسها: يضغط أي شي متاح (للفحص)</summary>
public static class AutoPlay
{
    static readonly Random R = new(7); static IEnumerable<N> Walk(N n) { if (n.Inert) yield break; yield return n; foreach (var c in n.C) if (c != null) foreach (var x in Walk(c)) yield return x; }
    public static string[] Never = { "القائمة", "السجل", "كيفية اللعب", "خروج", "المغادرة", "أستسلم", "استسلام", "هدية", "النار", "تسجيلة", "مباراة جديدة", "التعادل" };
    /// <summary>الأشياء اللي تنضغط الحين داخل الطاولة</summary>
    public static List<N> Live() { var root = Frame.Build(); return Walk(root).Where(n => n.Click != null && n.Enabled && Say0(n) is var s && !Never.Any(s.Contains) && !(n.Key ?? "").StartsWith("seat") && n.Key != "center" && n.Key != "mic").ToList(); }
    public static string Say0(N n) => n.Name ?? string.Join(" ", Walk(n).Select(x => x.Text).Where(t => !string.IsNullOrEmpty(t)));
    public static string? Step(TableConn c)
    {
        var l = Live(); if (l.Count == 0) return null; var dlg = Nav.Dialogs.Count > 0; var main = dlg ? l : l.Where(n => (n.Key ?? "").StartsWith("h:") || (n.Key ?? "").StartsWith("act:") || (n.Key ?? "").StartsWith("go:")).ToList(); if (main.Count == 0) main = l; var x = main[R.Next(main.Count)]; var s = Say0(x); x.Click!(); return s;
    }
}
