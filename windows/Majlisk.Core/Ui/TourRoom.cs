using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>طاولة مباراة البطولة قبل البداية، وغرفة الانتظار</summary>
public static class TourRoom
{
    static JsonObject? _t; static long _skew, _next; static string _id = ""; static int _bump = -1; static bool _busy, _toned;
    public static void Reset() { _t = null; _id = ""; _toned = false; }
    static string Hm(long ms) { var m = (Math.Max(0, ms) + 59_999) / 60_000; return m >= 60 ? $"{m / 60} س{(m % 60 > 0 ? $" و{m % 60} د" : "")}" : $"{m} د"; }
    static string Ms(long ms) { var s = (Math.Max(0, ms) + 999) / 1000; return s >= 60 ? $"{s / 60} د {s % 60} ث" : $"{s} ث"; }
    public static N Lobby(TableConn c, TableView v)
    {
        var t = v.Tour!; var at = t.Long("at"); var wins = t.Ints("wins"); var sides = t.Strs("sides"); var seats = t.Strs("seats"); var of = t.Ints("sideOf"); var ready = t.Strs("ready"); var no = t.Strs("no"); var inst = t.Bool("instant"); var done = t.Bool("done"); var next = t.LongN("nextAt"); var player = t.Bool("player"); var me = TablePage.MyUid(c); var now = App.Now; var early = t.Bool("early") && wins.Sum() == 0 && !done; if (inst && next != null && !done && !_toned) { _toned = true; Sounds.Notify(); }
        N Side(int s) { var l = Enumerable.Range(0, of.Count).Where(i => of[i] == s).ToList(); var col = U.Col(8).P(18, 16).Look(Th.Panel, Th.Edge(.4), 18).Fl().With(n => n.Align = A.Center); foreach (var i in l) { var u = seats.GetOr(i) ?? ""; var nm = v.Seats.GetOr(i)?.Name ?? ""; col.Add(Ui.Avatar(u, nm, 64), U.Txt(nm, 18, null, 700), inst ? null : U.Txt(ready.Contains(u) ? "✓ جاهز" : "ما جهز", 15, ready.Contains(u) ? "#45c76a" : Th.Dim, 700)); } col.Say(sides.GetOr(s) + "، " + l.Select(i => (v.Seats.GetOr(i)?.Name ?? "") + (inst ? "" : ready.Contains(seats.GetOr(i) ?? "") ? " جاهز" : " ما جهز")).Join()); col.Focusable = true; return col; }
        var info = t.Bool("cancelled") ? "المنظّم لغى البطولة." : done ? "خلصت المباراة." : early ? $"موعد مباراتكم {Tours.When(at)} (بعد {Hm(at - now)}). تبون تبدون الحين؟ إذا ضغطتوا «جاهز» كلكم تبدأ على طول، وإذا أحد قال «لا» ترجع لموعدها." : next is { } nx ? inst && wins.Sum() == 0 ? $"تبدأ بعد {Ms(nx - now)}" : $"المباراة الجاية تبدأ بعد {Ms(nx - now)}" : now < at ? $"الموعد بعد {Ms(at - now)}. لما يجهز الكل تبدأ على طول." : $"اللي ما يجهز خلال {Ms(t.Long("deadline") - now)} ينحسب غايب.";
        var body = U.Col(16, U.Head("🏆 " + t.Str("name"), 25).With(n => n.Center = true), U.Txt(t.Str("label") + (t.Int("bestOf", 1) == 3 ? $" · أفضل ٢ من ٣ ({wins.GetOr(0)} - {wins.GetOr(1)})" : ""), 18, Th.Soft, 600).With(n => n.Center = true), U.Row(18, Side(0), U.Txt("ضد", 22, Th.Gold, 800), Side(1)).With(n => n.Align = A.Stretch), U.Txt(info, 18, null, 600).With(n => { n.Center = true; n.Focusable = true; }));
        if (player && !done && next == null) { var r = ready.Contains(me); body.Add(r ? U.Btn("✓ جاهز (إلغاء)", () => c.Send("tourReady", ("on", false)), say: "أنت جاهز، اضغط لإلغاء الجاهزية") : U.Btn(early ? "جاهز، نبدأ الحين" : "جاهز", () => c.Send("tourReady", ("on", true)), gold: true, size: 19).With(n => n.Default = true)); if (early) body.Add(no.Contains(me) ? U.Dim("قلت «لا»: تنتظر الباقين يردون.") : U.Btn("لا، في الموعد", () => c.Send("tourReady", ("on", false), ("no", true)))); }
        if (!player) body.Add(U.Dim("أنت تتفرج. اللاعبين ما يشوفون إلا عدد المتفرجين، وما يسمعون صوت المتفرجين.")); bool vo = t.Bool("voice"), ch = t.Bool("chat"); body.Add(U.Dim($"👁 المتفرجين: {t.Int("watchers")}. " + (vo && ch ? "اللاعبين يتكلمون ويكتبون بينهم، والمتفرجين يسمعونهم ويقرون." : vo ? "اللاعبين يتكلمون بينهم، والمتفرجين يسمعونهم. ما فيه كتابة." : ch ? "اللاعبين يكتبون بينهم، والمتفرجين يقرون. ما فيه صوت للاعبين." : "المنظّم قفل الصوت والكتابة للاعبين."))); return U.Scroll(body.P(26, 22).With(n => n.MaxW = 820)).With(n => n.Align = A.Center);
    }
    static void Load(string id)
    {
        if (_id == id && _bump == Tours.Bump && App.Now < _next) return; _id = id; _bump = Tours.Bump; _next = App.Now + (_t.Obj("spec").Bool("instant", true) ? 4000 : 15_000);
        App.Run(async () => { try { var r = await Tours.Get(id); App.Post(() => { _t = r; _skew = _t.Long("now", App.Now) - App.Now; App.Draw(); }); } catch { } });
    }
    public static N Line(string uid, string name, string sub, params N?[] b) => Ui.Person(uid, name, sub, b).With(n => { n.Focusable = true; n.Name = new[] { name, sub }.NotEmpty().Join(); n.Key = "p:" + name; });
    public static N Wait(TableConn c, TableView v)
    {
        var w = v.Wait!; var id = w.Str("id"); Load(id); if (_t is not { } t) return U.Col(0, Ui.Body("جارٍ التحميل…")).P(26); var now = App.Now + _skew; var me = TablePage.MyUid(c); var names = t.Objs("entrants").ToDictionary(e => e.Str("id"), e => e.Str("name")); string Nm(string? k) => k != null && names.TryGetValue(k, out var x) ? x : ""; var col = U.Col(12, U.Head("غرفة الانتظار", 25)); string Mic(string u) => v.Voice.FirstOrDefault(m => m.Uid == u) is { } m ? m.Mic && !m.Muted ? "مايكه مفتوح" : "في الصوت" : "";
        N Gold(string a, string b) => U.Col(4, U.Txt(a, 20, "#2a1e05", 800).With(n => n.Center = true), U.Txt(b, 17, "#2a1e05", 700).With(n => n.Center = true)).P(16, 13).Look("#e8a317", null, 16).Say(a + "، " + b).With(n => { n.Focusable = true; n.Default = true; });
        var next = t.Objs("matches").Where(m => m.Str("st") is "wait" or "open" && Nm(m.StrN("ea")) != "" && Nm(m.StrN("eb")) != "").OrderBy(m => m.Long("at")).FirstOrDefault();
        if (w.LongN("left") is { } lf) { var s = Tbl.Left(v.At + lf); var ch = Nm(t.StrN("champId")); col.Add(Gold(ch == "" ? "🏆 انتهت البطولة" : "🏆 البطل " + ch, $"ترجع للشاشة الرئيسية بعد {s}")); }
        else if (next != null) { var s = Math.Max(0, (next.Long("at") - now) / 1000); col.Add(Gold("⚡ " + next.Str("label") + (s >= 3600 ? "، " + Tours.When(next.Long("at")) : s >= 60 ? $" بعد {s / 60}:{s % 60:00}" : s > 0 ? $" بعد {s}" : ""), $"{Nm(next.StrN("ea"))} ضد {Nm(next.StrN("eb"))}")); }
        var pk = t.Obj("pick"); var open = pk.Bool("open"); var teams = pk != null ? pk.Objs("teams") : t.Objs("entrants").Where(e => e.Arr("uids")?.Count > 0).ToList(); var seats = t.Obj("spec").Int("seats"); void Act(string path, string? done, params (string, object?)[] p) { if (_busy) return; _busy = true; App.Draw(); App.Run(async () => { await Ui.Try(async () => { var r = await Tours.Act(path, id, p); Say.Now(r.Bool("team") ? "صرتوا فريق" : done ?? ""); }, Tours.Error); App.Post(() => { _busy = false; App.Draw(); }); }); }
        if (teams.Count > 0) { col.Add(U.Head(t.Obj("spec").Int("teamSize") == 2 ? seats > 0 ? $"الفرق ({teams.Count} من {seats})" : $"الفرق ({teams.Count})" : "المشاركين", 18)); col.Add(U.Grid(2, 10).Add(teams.Select(x => (N?)Line(x.Strs("uids").FirstOrDefault(u => !u.StartsWith("bot:")) ?? "", x.Strs("names").Join(" و"), x.Strs("uids").Select(Mic).NotEmpty().Join())))); }
        if (pk == null) { var ok = t.Objs("players").Where(p => p.Str("st") == "a").ToList(); if (teams.Count == 0 && ok.Count > 0) { col.Add(U.Head($"وافقوا ({ok.Count})", 18)); col.Add(U.Grid(2, 10).Add(ok.Select(p => (N?)Line(p.Str("uid"), p.Str("name"), Mic(p.Str("uid"))).On(() => TableMenu.Member(p.Str("uid")))))); } return Wrap(); }
        var singles = pk.Objs("singles"); var mine = singles.Any(s => s.Str("uid") == me); var outU = t.Obj("partnerOut").StrN("uid"); var inc = t.Objs("partnerIn").Select(x => x.Str("uid")).ToHashSet(); var refused = pk.Strs("refusedMe");
        if (singles.Count > 0)
        {
            col.Add(U.Head("بدون شريك", 18)); var g = U.Col(8); foreach (var p in singles)
            {
                var u = p.Str("uid"); var n = p.Str("name"); var po = p.StrN("out"); var sub = u == me && outU != null ? $"أرسلت طلب لـ{po}" : po != null && po != "null" ? $"أرسل طلب لـ{po}" : ""; N B(string tx, Action a, bool gold = false) => U.Small(tx, a, gold, $"{tx}، {n}", !_busy);
                g.Add(!open || u == me || !mine ? Line(u, n, sub, u == me && outU != null && open ? B("إلغاء", () => Act("pick-cancel", "ألغيت الطلب")) : null) : inc.Contains(u) ? Line(u, n, "طلبك شريك 👋", B("موافق", () => Act("pick-answer", "صرتوا فريق", ("from", u), ("ok", true)), true), B("رفض", () => Act("pick-answer", "رفضت", ("from", u), ("ok", false)))) : u == outU ? Line(u, n, "بانتظار رده", B("إلغاء", () => Act("pick-cancel", "ألغيت الطلب"))) : outU != null || refused.Contains(u) ? Line(u, n, refused.Contains(u) ? "رفض طلبك" : sub) : Line(u, n, sub, B("طلب شراكة", () => Act("pick", "وصل الطلب لـ" + n, ("to", u)), true)));
            }
            col.Add(g);
        }
        if (open) { var s = Math.Max(0, (pk.Long("fillAt") - now) / 1000); var wt = pk.Objs("waiting").Select(x => x.Str("name")).ToList(); col.Add(U.Dim($"{(wt.Count > 0 ? "ما ردوا: " + wt.Join() + " · " : "")}القرعة بعد {s / 60}:{s % 60:00}", 15)); } return Wrap();
        N Wrap() => U.Scroll(col.P(26, 20).With(n => n.MaxW = 860)).With(n => n.Align = A.Center);
    }
}
