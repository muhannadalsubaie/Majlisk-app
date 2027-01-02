using System.Globalization;
using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>البطولات: القائمة، صفحة البطولة، واختيار الشريك</summary>
public static class TourPages
{
    const string Live = "#E5484D", Win = "#2FA84F"; static List<JsonObject>? _list; static JsonObject? _t; static string? _err; static string _id = "", _partner = ""; static int _tab, _inner, _bump = -1, _gen; static long _next, _skew; static bool _busy, _loading;
    static readonly string[] TabNames = { "مباشر", "بطولاتي", "البطولات", "النتائج" };
    public static void Demo(List<JsonObject>? l, JsonObject? t, int tab = 2, int inner = 1) { _list = l; _t = t; _id = t?.Str("id") ?? ""; _tab = tab; _inner = inner; _next = long.MaxValue; _bump = Tours.Bump; }
    public static void Enter(string a) { _gen++; _err = null; _busy = _loading = false; _next = 0; TourCreate.Close(); if (a == "create") { _id = ""; TourCreate.Start(false); } else if (a != _id) { _id = a; _t = null; _inner = -1; _partner = ""; } Tick(_gen); }
    public static void Leave() => _gen++;
    static void Tick(int g) { if (g != _gen) return; Load(); App.After(1000, () => { if (g != _gen) return; if (_id != "") App.Draw(); Tick(g); }); }
    static void Load()
    {
        if (_loading || TourCreate.Open0 || App.Now < _next && _bump == Tours.Bump) return; _bump = Tours.Bump; _loading = true; var id = _id; var g = _gen; _next = App.Now + (id == "" ? _tab == 0 ? 15_000 : 30_000 : _t.Obj("spec").Bool("instant") && _t.Str("phase") is "invite" or "run" ? 5000 : 20_000);
        App.Run(async () => { List<JsonObject>? l = null; JsonObject? t = null; string? e = null; try { if (id == "") l = await Tours.List(); else t = await Tours.Get(id); } catch (Exception x) { e = Tours.Error(x); } if (id == "" && Session.IsPro) _ = Tours.LoadQuota(); App.Post(() => { if (g != _gen) return; _loading = false; if (l != null) _list = l; if (t != null && id == _id) { _t = t; _skew = t.Long("now", App.Now) - App.Now; if (_inner < 0) _inner = t.Obj("next") != null ? 0 : 1; } _err = e; App.Draw(); }); });
    }
    static void Act(string path, string? done, params (string, object?)[] p) { if (_busy) return; var id = _id; _busy = true; App.Draw(); App.Run(async () => { await Ui.Try(async () => { var r = await Tours.Act(path, id, p); if (done != null) Say.Now(done); if (path == "respond" && p.Any(x => x.Item2 is true)) App.Post(() => Tours.AfterJoin(id, r)); }, Tours.Error); App.Post(() => { _busy = false; _next = 0; App.Draw(); }); }); }
    static void Watch(string id, string match) => App.Run(() => Ui.Try(async () => { var r = await Tours.Act("watch", id, ("match", match)); if (r.StrN("tableId") is { Length: > 0 } t) App.Post(() => { Tours.TableTour[t] = id; Nav.Open(t); }); }, Tours.Error));
    public static N Build()
    {
        if (Session.P == null) return Ui.Page("البطولات", Ui.Note(Ui.NeedsNet)); if (TourCreate.Open0) return TourCreate.Build(); if (_id != "") return One();
        var b = U.Col(14); if (_tab == 1 && Session.IsPro) b.Add(U.Row(10, U.Btn(Tours.QuotaBtn("➕ إنشاء بطولة"), () => { TourCreate.Start(false); }, gold: true, on: !Tours.Full, say: Tours.QuotaBtn("إنشاء بطولة")), Session.P?.Dev == true ? U.Btn("📣 بطولة عامة (للمطور)", () => TourCreate.Start(true), say: "بطولة عامة (للمطور)") : null));
        if (_err != null && _list == null) b.Add(Ui.Note(_err)); if (_list is not { } l) { if (_err == null) b.Add(Ui.Note("جارٍ التحميل…")); return Wrap(); } bool End(JsonObject t) => t.Str("phase") is "done" or "cancel"; void Rows(string? title, IEnumerable<JsonObject> x, string? empty = null, string? note = null) { var y = x.ToList(); if (y.Count == 0) { if (empty != null) b.Add(Ui.Note(empty)); return; } if (title != null) b.Add(U.Head(title, 18)); if (note != null) b.Add(Ui.Note(note)); b.Add(U.Grid(2, 12).Add(y.Select(t => (N?)Row(t)))); }
        switch (_tab)
        {
            case 0: Rows(null, l.Where(t => t.Objs("lives").Count > 0), "ما فيه مباريات مباشرة الحين."); break;
            case 1: var my = l.Where(t => t.Bool("isOwner") || t.Bool("joined") || t.Bool("invited")).ToList(); if (my.Count == 0) b.Add(Ui.Note("ما عندك بطولات الحين.")); Rows("بطولات أنشأتها", my.Where(t => !End(t) && t.Bool("isOwner"))); Rows("بطولات مسجل فيها", my.Where(t => !End(t) && !t.Bool("isOwner"))); Rows("انتهت وانلغت", my.Where(End), null, "تختفي بعد 24 ساعة."); break;
            case 2: Rows(null, l.Where(t => !End(t)), "ما فيه بطولات الحين."); break;
            default: Rows(null, l.Where(t => t.Str("phase") == "done").OrderByDescending(t => t.Long("endedAt")), "ما فيه بطولات خلصت في آخر 24 ساعة."); break;
        }
        return Wrap(); N Wrap() => Ui.Page("البطولات", U.Col(14, Ui.Tabs("البطولات", TabNames, _tab, i => { _tab = i; _next = 0; App.Draw(); }), b));
    }
    static string Phase(string p, bool open) => p switch { "run" => "شغالة", "done" => "انتهت", "cancel" => "انلغت", _ => open ? "التسجيل مفتوح" : "تنتظر الموافقات" };
    static N Row(JsonObject t)
    {
        var id = t.Str("id"); var ph = t.Str("phase"); var joined = t.Bool("joined") || t.Bool("isOwner"); var friend = t.Bool("friend") && !joined; var open = t.Obj("open"); var now = App.Now; var can = open != null && !t.Bool("joined") && open.Long("openAt") <= now && now < open.Long("closeAt") && open.Int("count") < open.Int("max");
        var state = t.Bool("invited") && ph == "invite" ? "تنتظر ردك" : t.Int("live") > 0 ? "مباشر" : ph == "invite" ? open == null ? "تنتظر" : open.Long("openAt") > now ? "التسجيل قريب" : can || t.Bool("joined") ? "التسجيل مفتوح" : "تنتظر" : Phase(ph, false); var col = state switch { "مباشر" => Live, "التسجيل مفتوح" or "شغالة" => Win, "انتهت" or "انلغت" => Th.Dim, _ => Th.Gold };
        var lines = new List<string> { $"{t.Str("game")}، {Tours.Format(t.Str("format"))}، {t.Int("teams")} {(t.Int("teamSize") == 2 ? "فريق" : "لاعب")}" };
        if (_tab != 0) { if (_tab == 2) lines.Add("المنظم " + t.Str("owner")); if (ph == "done") { if (_tab == 3) foreach (var (k, n) in new[] { ("champ", "🥇 الأول"), ("second", "🥈 الثاني"), ("third", "🥉 الثالث") }) if (t.StrN(k) is { Length: > 0 } c && c != "null") lines.Add($"{n}: {c}"); } else if (ph == "invite") { if (open != null) lines.Add(open.Long("openAt") > now ? $"التسجيل يفتح {Tours.When(open.Long("openAt"))}، وينقفل {Tours.When(open.Long("closeAt"))}." : $"التسجيل مفتوح لين {Tours.When(open.Long("closeAt"))}."); if (t.Long("startAt") > 0) lines.Add("تبدأ " + Tours.When(t.Long("startAt"))); else if (open == null) lines.Add("تبدأ أول ما يكتمل العدد"); } else if (ph == "run") { if (_tab == 1 && t.Long("myNext") > 0) lines.Add("مباراتك الجاية " + Tours.When(t.Long("myNext"))); else if (t.Long("next") > 0) lines.Add("المباراة الجاية " + Tours.When(t.Long("next"))); } }
        var head = U.Col(6, U.Row(8, U.Txt("🏆", 20), U.Txt(t.Str("name"), 18, null, 800).Fl(), Tag(state, col))).Add(lines.Select(x => (N?)U.Txt(x, 14, _tab == 3 ? Th.Text : Th.Dim))).Add(joined && _tab != 1 || friend ? U.Row(6, Tag(joined ? "أنت فيها" : "فيها أخوياك", joined ? Th.Gold : Win)) : null).Say(new[] { t.Str("name"), state, joined && _tab != 1 ? "أنت فيها" : null, friend ? "فيها أخوياك" : null }.Concat(lines.Select(x => x.TrimEnd('.').Replace("🥇 ", "").Replace("🥈 ", "").Replace("🥉 ", ""))).NotEmpty().Join()).On(() => Nav.Go(Page.Tours, id)).Id("t"); head.Radius = 12;
        var c0 = U.Col(9, head).P(15, 13).Look(Th.Panel, joined ? Th.Gold : Th.Edge(.25), 16, joined ? 1.5 : 1).Id("tour:" + id);
        if (_tab == 0) foreach (var m in t.Objs("lives")) { var mine = m.Bool("mine"); var sc = m.Str("score") is { Length: > 0 } s ? s : m.Str("st") == "open" ? "الطاولة مفتوحة، بتبدأ بعد شوي" : ""; var bt = mine ? "ادخل" : "تفرج"; var vs = $"{m.Str("a")} ضد {m.Str("b")}"; c0.Add(U.Row(10, U.Col(2, U.Txt(m.Str("label"), 13, Th.Gold, 700), U.Txt(vs, 15, null, 700), sc == "" ? null : U.Dim(sc, 13)).Fl().Hide(), U.Small(bt, () => Watch(id, m.Str("id")), true, new[] { bt, m.Str("label"), vs, sc }.NotEmpty().Join())).P(11, 8).Look("#40000000", null, 11).Id(m.Str("id"))); }
        if (_tab == 2) { var r = t.Objs("rounds"); if (r.Count > 0 && !t.Bool("instant")) { var ls = r.Select(x => $"{x.Str("label")}: {Tours.When(x.Long("at"))}").ToList(); c0.Add(U.Col(2).Add(ls.Select(x => (N?)U.Txt(x, 13, Th.Dim))).P(11, 8).Look("#40000000", null, 11).Say(ls.Join()).With(n => n.Focusable = true)); } if (open != null) c0.Add(U.Row(10, U.Txt($"المسجلين {open.Int("count")} من {open.Int("max")}", 14).Fl(), can ? U.Small("سجّل", () => Nav.Go(Page.Tours, id), true, "سجّل في " + t.Str("name")) : null).P(11, 8).Look("#40000000", null, 11)); }
        return c0;
    }
    static N Tag(string t, string c) => U.Row(0, U.Txt(t, 12, c, 700)).P(9, 1).Look(null, c, 10);
    // ───── صفحة البطولة ─────
    record Ent(string Id, string Name, List<string> Uids, List<string> Names, bool Me) { public string Full => Names.Count > 0 ? Names.Join(" و") : Name; }
    static N One()
    {
        var back = (Action)(() => Nav.Back()); if (_t is not { } v) return Ui.Page("البطولة", Ui.Note(_err ?? "جارٍ التحميل…"), back: true);
        var ents = v.Objs("entrants").Select(e => new Ent(e.Str("id"), e.Str("name"), e.Strs("uids"), e.Strs("names"), e.Bool("me"))).ToDictionary(e => e.Id); var spec = v.Obj("spec"); var ph = v.Str("phase"); var open = v.Obj("open"); var team = spec.Int("teamSize") == 2; var b = U.Col(14); var ms = v.Objs("matches");
        b.Add(Ui.Note(new[] { v.Str("game"), Tours.Format(spec.Str("format")), spec.Int("bestOf") == 3 ? "أفضل ٢ من ٣" : "مباراة وحدة", "المنظم " + v.Str("owner"), Phase(ph, open != null) }.Join(" · ")).With(n => n.Focusable = true)); if (ph == "done" && v.Str("champ") != "") b.Add(Champ(v, ents));
        void Inv() { b.Add(Ui.Body($"{v.Str("owner")} دعاك لبطولة «{v.Str("name")}».")); b.Add(Yes("قبول", () => Act("respond", "قبلت الدعوة", ("ok", true)), "رفض", () => Act("respond", "رفضت الدعوة", ("ok", false)))); }
        if (v.Str("myInvite") == "p" && (ph == "invite" && open == null || ph == "run" && v.Obj("pick").Bool("open"))) Inv(); if (v.StrN("waitRoom") is { Length: > 0 } wr && wr != "null") b.Add(U.Btn("غرفة الانتظار", () => { Tours.TableTour[wr] = _id; Nav.Open(wr); }, gold: true).With(n => n.Self = A.Start)); if (ph == "cancel") b.Add(Ui.Body("البطولة انلغت.")); if (ph == "invite") { if (open != null) Register(b, v, open, team); else Invited(b, v, spec, team); }
        if (ph is "run" or "done")
        {
            b.Add(Ui.Tabs("أقسام البطولة", new[] { "مبارياتي", "الجدول", "الترتيب", "الإحصائيات" }, Math.Max(0, _inner), i => { _inner = i; App.Draw(); }));
            switch (_inner)
            {
                case <= 0: Mine(b, v, ms, ents, spec); break;
                case 1:
                    foreach (var g in ms.OrderBy(m => m.Str("stage") is "G" or "L" or "X" ? 0 : 1).ThenBy(m => m.Int("round")).ThenBy(m => m.Int("group")).ThenBy(m => m.Long("at")).GroupBy(m => m.Str("label").Split('،')[0].Trim()))
                    {
                        b.Add(U.Head(g.Key, 18)); var f = g.First(); var key = f.Str("key"); if (v.Bool("isOwner") && ph == "run" && key != "" && g.All(m => m.Str("st") == "wait") && g.Select(m => m.Str("key")).Distinct().Count() == 1) b.Add(U.Small("🗓️ تغيير موعد " + g.Key, () => DatePick.Open("تغيير موعد " + g.Key, f.Long("at"), t => Act("round-time", "تغيّر موعد الجولة ووصل إشعار للاعبين", ("key", key), ("at", t))), on: !_busy, say: "تغيير موعد " + g.Key).With(n => n.Self = A.Start)); b.Add(U.Grid(2, 12).Add(g.Select(m => (N?)Match(m, ents))));
                    }
                    break;
                case 2: Stand(b, v, ms, ents); break;
                default: var s = v.Obj("stats"); foreach (var x in new[] { $"المباريات: {s.Int("played")} من {s.Int("total")}", $"المباشرة الحين: {s.Int("live")}", $"بالغياب: {s.Int("forfeits")}", $"المشاركين: {ents.Count}" }) b.Add(Ui.Body(x).With(n => n.Focusable = true)); break;
            }
        }
        if (v.Bool("canCancel")) b.Add(U.Btn("إلغاء البطولة", () => Ui.Ask("إلغاء البطولة", $"تلغي «{v.Str("name")}»؟ يوصل إشعار للكل{(ph == "run" ? "، والطاولات المفتوحة تنقفل بدون نتايج" : "")}.", "إلغاء البطولة", () => Act("cancel", "انلغت البطولة"), true, "رجوع"), danger: true).With(n => n.Self = A.Start)); return Ui.Page(v.Str("name"), b, back: true);
    }
    static N Yes(string a, Action go, string c, Action no) => U.Row(12, U.Btn(a, go, gold: true, on: !_busy).Fl(), U.Btn(c, no, on: !_busy).Fl()).With(n => n.MaxW = 560);
    static N Line(string uid, string name, string st) => U.Row(12, Ui.Avatar(uid, name, 38), U.Txt(name, 16, null, 700).Fl(), U.Txt(st, 14, st is "وافق" or "مسجل" ? "#45c76a" : Th.Dim, 700)).P(11, 8).Look(Th.Panel, null, 12).Say($"{name}، {st}").With(n => n.Focusable = true);
    static void Invited(N b, JsonObject v, JsonObject? sp, bool team)
    {
        if (sp.Bool("instant"))
        {
            var seats = sp.Int("seats", 4); var ok = v.Objs("players").Count(p => p.Str("st") == "a") / (team ? 2 : 1); var now = App.Now + _skew; var fill = v.Long("created") + 300_000; var cancel = Math.Max(0, (v.Long("inviteBy") - now) / 60_000) + 1; b.Add(Ui.Body($"وافق {ok} من {seats} {(team ? "فرق" : "لاعبين")}. تبدأ أول ما يكتمل العدد."));
            if (!v.Bool("isOwner")) b.Add(Ui.Note($"إذا ما اكتمل العدد، المنظم يختار بعد ٥ دقايق. وتنلغي لحالها بعد {cancel} دقيقة.")); else if (now < fill) { var s = (fill - now) / 1000; b.Add(Ui.Note($"إذا ما اكتمل العدد، تطلع لك الخيارات بعد {s / 60}:{s % 60:00}.")); }
            else { var min = team ? 2 : 4; var ko = sp.Str("format") == "knockout"; b.Add(U.Head("ما اكتمل العدد", 18)); b.Add(U.Btn("إضافة روبوتات", () => Act("fill", "انضافت الروبوتات، البطولة تبدأ", ("mode", "bots")), gold: true, on: !_busy && ok >= 1).With(n => n.Self = A.Start)); b.Add(Ui.Note("الروبوتات تكمل المقاعد الفاضية. إذا فاز روبوت ما تنحسب كأس لأحد.")); b.Add(U.Btn(ko ? "قرعة" : "ابدأ بالموجودين", () => Act("fill", "البطولة تبدأ", ("mode", ko ? "draw" : "start")), on: !_busy && ok >= min).With(n => n.Self = A.Start)); b.Add(Ui.Note(ko ? "ناس يتأهلون مباشرة بالقرعة والباقي يلعبون." : "تبدأ بالموافقين بس.")); if (ok < min) b.Add(Ui.Note($"تحتاج {(team ? "فريقين" : "٤ لاعبين")} على الأقل.")); b.Add(Ui.Note($"تنلغي لحالها بعد {cancel} دقيقة إذا ما اخترت.")); }
        }
        else if (v.Long("inviteBy") > 0) b.Add(Ui.Note($"آخر وقت للموافقة {Tours.When(v.Long("inviteBy"))}. البطولة تبدأ أول ما يوافق الكل{(sp.Long("startAt") > 0 ? " وفي موعدها" : "")}."));
        b.Add(U.Head("المدعوين", 18)); b.Add(U.Grid(2, 9).Add(v.Objs("players").Select(p => (N?)Line(p.Str("uid"), p.Str("name"), p.Str("st") switch { "a" => "وافق", "d" => "رفض", _ => "ينتظر" })))); if (team && sp.Bool("draw")) b.Add(Ui.Note("الفرق بالقرعة أول ما تبدأ البطولة."));
    }
    static void Register(N b, JsonObject v, JsonObject o, bool team)
    {
        var at = o.Long("openAt"); var not = at > App.Now; b.Add(Ui.Body(not ? $"التسجيل يفتح {Tours.When(at)}، وينقفل {Tours.When(o.Long("closeAt"))}." : $"التسجيل مفتوح لين {Tours.When(o.Long("closeAt"))}.")); if (v.Obj("spec").Bool("instant")) b.Add(Ui.Note("أول ما ينتهي التسجيل المباريات تبدأ بعد ٥ دقايق. وقبلها بـ٣ دقايق تدخل غرفة الانتظار تلقائياً، وبعدها طاولتك.")); b.Add(Ui.Note($"المسجلين {o.Int("count")} من {o.Int("max")} {(team ? "فريق" : "لاعب")}{(team ? ". اللي يسجل لحاله ينحط مع شريك بالقرعة" : "")}.")); N Btn(string t, Action a, bool gold = false, bool on = true) => U.Btn(t, a, gold: gold, on: on && !_busy).With(n => n.Self = A.Start);
        var mt = v.Objs("myTeam"); if (mt.Count > 0) { b.Add(Ui.Body($"مسجل كفريق مع {mt.Select(x => x.Str("name")).Join(" و")}.")); b.Add(Btn("إلغاء التسجيل", () => Act("unregister", "ألغيت التسجيل"))); } else if (v.Bool("registered")) { b.Add(Ui.Body(team ? "مسجل لحالك، وشريكك بالقرعة." : "أنت مسجل.")); b.Add(Btn("إلغاء التسجيل", () => Act("unregister", "ألغيت التسجيل"))); } else if (v.Obj("partnerOut") is { } po) { b.Add(Ui.Body($"أرسلت دعوة شراكة لـ{po.Str("name")}، تنتظر رده.")); b.Add(Btn("إلغاء الدعوة", () => Act("unregister", "ألغيت الدعوة"))); }
        else if (not) b.Add(Ui.Note("زر التسجيل يطلع لما يفتح التسجيل.")); else if (o.Int("count") >= o.Int("max")) b.Add(Ui.Body("اكتمل العدد.")); else { b.Add(Btn(team ? "تسجيل لحالي" : "تسجيل", () => Act("register", "تم التسجيل"), true)); if (team) { void Send() { if (_partner.Trim() != "") Act("partner", "وصلت الدعوة لشريكك", ("username", _partner.Trim())); } b.Add(U.Head("تسجيل كفريق", 18)); b.Add(U.Row(10, U.Input("partner", "اسم المستخدم لشريكك", _partner, t => { _partner = t; App.Draw(); }, Send, 24, hint: "اسم المستخدم لشريكك").Sz(300, null), U.Btn("إرسال", Send, say: "إرسال دعوة الشراكة", on: !_busy && _partner.Trim() != ""))); } }
        foreach (var r in v.Objs("partnerIn")) b.Add(U.Card(Ui.Body($"{r.Str("name")} يبيك شريكه في البطولة."), Yes("قبول", () => Act("partner-answer", "تسجلتوا فريق", ("from", r.Str("uid")), ("ok", true)), "رفض", () => Act("partner-answer", "رفضت", ("from", r.Str("uid")), ("ok", false)))).With(n => n.Border = Th.Gold));
    }
    static string SideName(Ent? e, string name, string hint) => e is { Names.Count: > 0 } ? e.Full : name != "" ? name : hint != "" ? hint : "لسا ما انعرف";
    static N Match(JsonObject m, Dictionary<string, Ent> es, bool hero = false)
    {
        var ea = es.GetValueOrDefault(m.Str("ea")); var eb = es.GetValueOrDefault(m.Str("eb")); var st = m.Str("st"); var mine = m.Bool("mine"); var a = SideName(ea, m.Str("a"), m.Str("ha")); var b = SideName(eb, m.Str("b"), m.Str("hb")); var sc = m.Ints("score"); var ff = m.Bool("forfeit"); var lb = m.Str("label"); var at = m.Long("at"); var done = st == "done"; var pp = m.Bool("postponed"); var w = m.Str("win");
        var say = m.Bool("bye") ? $"{lb}: {a} تأهل مباشر" : $"{lb}: {a} ضد {b}" + (done ? $"، فاز {(w == "a" ? a : b)}{(ff ? " لغياب الخصم" : sc.Count > 1 ? $"، النتيجة {sc[0]} مقابل {sc[1]}" : "")}" : st == "live" ? "، مباشر الحين" : st == "open" ? "، الطاولة مفتوحة" : (at > 0 ? "، " + Tours.When(at) : "") + (pp ? "، مؤجلة" : ""));
        N Sd(Ent? e, string nm, bool won) => U.Col(4, e is { Uids.Count: > 0 } ? U.Row(4).Add(e.Uids.Select((u, i) => (N?)Ui.Avatar(u, e.Names.GetOr(i) ?? e.Name, hero ? 48 : 38))) : U.Draw(38, 38, P.Circle(19, 19, 18, Th.Btn), P.Str("؟", 19, 19, 18, Th.Dim, true)), U.Txt(nm, 14, won ? Th.Gold : Th.Text, won ? 800 : 600).With(n => n.Center = true)).Fl().With(n => n.Align = A.Center);
        var top = U.Row(8, U.Txt(lb, 14, Th.Dim, 700).Fl(), st == "live" ? Tag("● مباشر", Live) : st == "open" ? Tag("الطاولة مفتوحة", Th.Gold) : done && ff ? Tag("غياب", Th.Dim) : pp ? Tag("مؤجلة", Th.Gold) : null); var info = U.Col(9, top, m.Bool("bye") ? U.Txt(a + " تأهل مباشر", 15, null, 700) : U.Row(8, Sd(ea, a, done && w == "a"), U.Col(2, done && sc.Count > 1 && !ff ? U.Txt($"{sc[0]} - {sc[1]}", 20, Th.Gold, 800) : U.Txt("ضد", 17, Th.Dim, 700), st == "wait" && at > 0 ? U.Txt(Tours.When(at), 12, Th.Dim).With(n => n.Center = true) : null).Sz(hero ? 110 : 92, null).With(n => n.Align = A.Center), Sd(eb, b, done && w == "b"))).Say(say).With(n => { n.Focusable = true; n.Radius = 12; });
        return U.Col(10, info, m.Bool("canWatch") ? U.Small(mine ? "ادخل الطاولة" : "👁 تفرج", () => Watch(_id, m.Str("id")), mine, mine ? "ادخل طاولة مباراتك" : "تفرج على " + lb) : null).P(14, 12).Look(Th.Panel, st == "live" ? Live : mine ? Th.Gold : Th.Edge(.22), 16, st == "live" || mine ? 1.5 : 1).Id("m:" + m.Str("id"));
    }
    static void Mine(N b, JsonObject v, List<JsonObject> ms, Dictionary<string, Ent> es, JsonObject? spec)
    {
        var next = v.Obj("next"); var mine = ms.Where(m => m.Bool("mine")).ToList(); if (mine.Count == 0) { b.Add(Ui.Note("ما عندك مباريات في هذي البطولة. تقدر تتفرج من الجدول.")); return; }
        if (next != null)
        {
            b.Add(U.Head("مباراتك الجاية", 18)); var at = next.Long("at"); if (next.Str("st") == "wait" && at > 0) b.Add(Ui.Body($"تبدأ {Tours.Left(at - App.Now)}، والطاولة تنفتح قبلها بخمس دقايق")); b.Add(Match(next, es, true).With(n => n.MaxW = 620)); var id = next.Str("id");
            if (next.Obj("post") is { } p) { var t = Tours.When(p.Long("at")); b.Add(p.Str("by") == next.Str("side") ? Ui.Body($"طلبتوا التأجيل إلى {t}، ينتظر رد الفريق الثاني.") : U.Card(Ui.Body($"الفريق الثاني يطلب تأجيل المباراة إلى {t}. لو وافقت، الفريقين خلص تأجيلهم في البطولة."), Yes("موافق", () => Act("postpone-answer", "تأجلت المباراة", ("match", id), ("ok", true)), "رفض", () => Act("postpone-answer", "رفضت التأجيل", ("match", id), ("ok", false)))).With(n => n.Border = Th.Gold)); }
            else if (next.Bool("canPostpone")) { var slot = Math.Max(20, spec.Int("slotMins", 60)); b.Add(U.Btn("طلب تأجيل", () => Ui.Pick("موعد جديد", Enumerable.Range(1, 6).Select(i => at + i * slot * 60_000L).Select(t => (Tours.When(t), false, (Action)(() => Act("postpone", "وصل طلب التأجيل للفريق الثاني", ("match", id), ("at", t)))))), on: !_busy).With(n => n.Self = A.Start)); b.Add(Ui.Note("التأجيل قبل المباراة بنص ساعة على الأقل، وطلبين بالكثير. لو انقبل، الفريقين ما يقدرون يأجلون مباراة ثانية.")); }
        }
        b.Add(U.Head("كل مبارياتي", 18)); b.Add(U.Grid(2, 12).Add(mine.Where(m => m.Str("id") != next?.Str("id")).Select(m => (N?)Match(m, es))));
    }
    static void Stand(N b, JsonObject v, List<JsonObject> ms, Dictionary<string, Ent> es)
    {
        void Table(string title, List<JsonObject> rows)
        {
            b.Add(U.Head(title, 18)); var i = 0; foreach (var r in rows) { i++; var e = es.GetValueOrDefault(r.Str("id")); var nm = e is { Names.Count: > 0 } ? e.Full : r.Str("name"); var f = r.Str("form"); int w = r.Int("w"), l = r.Int("l"), pts = r.Int("pts"); b.Add(U.Row(12, U.Txt(i.ToString(), 18, Th.Gold, 800).Sz(28, null), U.Row(4).Add((e?.Uids ?? new()).Select((u, k) => (N?)Ui.Avatar(u, e!.Names.GetOr(k) ?? "", 32))), U.Txt(nm, 16, null, 700).Fl(), U.Row(4).Add(f.Select(c => (N?)U.Draw(10, 10, P.Circle(5, 5, 4.5, c == 'W' ? Win : Live)))), U.Txt($"{w}-{l}", 15, Th.Dim).With(n => n.Ltr = true), U.Txt(pts.ToString(), 19, Th.Gold, 800)).P(12, 8).Look(e?.Me == true ? Th.Edge(.16) : Th.Panel, null, 12).Say($"المركز {i}، {nm}، {pts} نقطة، لعب {r.Int("p")}، فاز {w}، خسر {l}، الفارق {r.Int("diff")}" + (f != "" ? "، آخر النتايج: " + f.Select(c => c == 'W' ? "فوز" : "خسارة").Join(" ") : "")).With(n => n.Focusable = true)); }
        }
        var lg = v.Arr("league"); var gs = v.Objs("groups"); if (lg != null) Table("الترتيب", lg.Objs()); foreach (var g in gs) Table(g.Str("name"), g.Objs("rows")); if (lg != null || gs.Count > 0) return;
        var outs = ms.Where(m => m.Str("st") == "done" && !m.Bool("bye")).Select(m => m.Str("win") == "a" ? m.Str("eb") : m.Str("ea")).ToHashSet(); N Pl(Ent e, string s) => Line(e.Uids.FirstOrDefault() ?? "", e.Full, s); b.Add(U.Head("الباقين في البطولة", 18)); b.Add(U.Grid(2, 9).Add(es.Values.Where(e => !outs.Contains(e.Id)).Select(e => (N?)Pl(e, "باقي")))); if (outs.Count > 0) { b.Add(U.Head("طلعوا", 18)); b.Add(U.Grid(2, 9).Add(es.Values.Where(e => outs.Contains(e.Id)).Select(e => (N?)Pl(e, "طلع")))); }
    }
    static N Champ(JsonObject v, Dictionary<string, Ent> es)
    {
        var c = es.GetValueOrDefault(v.Str("champId")); var s = es.GetValueOrDefault(v.Str("secondId")); var t = es.GetValueOrDefault(v.Str("thirdId")); var nm = c is { Names.Count: > 0 } ? c.Full : v.Str("champ");
        return U.Col(8, U.Txt("🏆", 44), U.Txt("البطل", 16, Th.Dim, 700), U.Row(8).Add((c?.Uids ?? new()).Select((u, i) => (N?)Ui.Avatar(u, c!.Names.GetOr(i) ?? "", 60))), U.Txt(nm, 24, Th.Soft, 800), s == null ? null : U.Txt("🥈 المركز الثاني: " + s.Full, 15), t == null ? null : U.Txt("🥉 المركز الثالث: " + t.Full, 15)).P(20, 16).Look(Th.Edge(.14), Th.Gold, 20, 2).With(n => { n.Align = A.Center; n.Focusable = true; }).Say($"بطل {v.Str("name")}: {nm}" + (s != null ? "، والمركز الثاني " + s.Full : "") + (t != null ? "، والمركز الثالث " + t.Full : ""));
    }
    // ───── اختيار الشريك (نافذة فوق أي شاشة) ─────
    static JsonObject? _pt; static string _pid = ""; static int _pb = -1; static bool _plist, _pbusy;
    public static N Partner(string id, bool again)
    {
        if (_pid != id) { _pid = id; _pt = null; _plist = again; _pb = -1; } else if (again && !_plist) _plist = true; if (_pb != Tours.Bump) { _pb = Tours.Bump; App.Run(async () => { try { var t = await Tours.Get(id); App.Post(() => { if (_pid == id) { _pt = t; App.Draw(); } }); } catch { } }); }
        void Close() { Tours.PickFor = null; _pid = ""; App.Draw(); } void Room() { var w = _pt.StrN("waitRoom"); Close(); if (w is { Length: > 0 } && w != "null") { Tours.TableTour[w] = id; Tours.GoRoom(w); } } N Dl(params N?[] c) => Ui.Dlg("اختر شريكك", c, 520, Close); void Go(string path, Action<JsonObject> ok, params (string, object?)[] p) { _pbusy = true; App.Draw(); App.Run(async () => { await Ui.Try(async () => { var r = await Tours.Act(path, id, p); App.Post(() => ok(r)); }, Tours.Error); App.Post(() => { _pbusy = false; App.Draw(); }); }); }
        if (!_plist) return Dl(U.Row(12, U.Btn("عندي شريك", () => { _plist = true; App.Draw(); }, gold: true).Fl(), U.Btn("ما عندي شريك", Room).Fl())); if (_pt is not { } v) return Dl(Ui.Note("جارٍ التحميل…"));
        var me = v.Objs("players").FirstOrDefault(p => p.Bool("me")).Str("uid"); var pk = v.Obj("pick"); var room = U.Btn("غرفة الانتظار", Room, gold: true); if (!pk.Bool("open")) return Dl(Ui.Body("انتهى وقت اختيار الشركاء."), room); var inT = pk.Objs("teams").SelectMany(t => t.Strs("uids")).ToHashSet(); if (inT.Contains(me)) return Dl(Ui.Body("عندك شريك."), room);
        if (v.Obj("partnerOut") is { } po) return Dl(Ui.Body($"أرسلت طلب لـ{po.Str("name")}، ننتظر رده."), U.Btn("إلغاء الطلب", () => Go("pick-cancel", _ => { }), on: !_pbusy), room); var no = pk.Strs("refusedMe"); var l = v.Objs("players").Where(p => p.Str("uid") != me && p.Str("st") != "d" && !inT.Contains(p.Str("uid")) && !no.Contains(p.Str("uid"))).ToList();
        return Dl(new N?[] { l.Count == 0 ? Ui.Body("ما فيه أحد متاح الحين.") : null }.Concat(l.Select(p => (N?)TourRoom.Line(p.Str("uid"), p.Str("name"), p.Str("st") == "p" ? "ما رد على الدعوة" : "", U.Small("اختيار", () => Go("pick", r => { Say.Now(r.Bool("team") ? "صرتوا فريق" : "وصل الطلب لـ" + p.Str("name")); Room(); }, ("to", p.Str("uid"))), true, "اختيار، " + p.Str("name"), !_pbusy)))).Append(U.Btn("ما عندي شريك", Room)).ToArray());
    }
}
/// <summary>اختيار يوم ووقت بتوقيت السعودية</summary>
public static class DatePick
{
    static DateTime Ksa(long t) => DateTimeOffset.FromUnixTimeMilliseconds(t).UtcDateTime.AddHours(3);
    public static void Open(string title, long at, Action<long> ok)
    {
        var d = Ksa(Math.Max(at, App.Now)); var day = d.Date; var min = (int)d.TimeOfDay.TotalMinutes / 5 * 5; long Val() => new DateTimeOffset(day.AddMinutes(min).AddHours(-3), TimeSpan.Zero).ToUnixTimeMilliseconds(); void Add(int m) { var x = day.AddMinutes(min + m); if (x < Ksa(App.Now).AddMinutes(-1)) return; day = x.Date; min = (int)x.TimeOfDay.TotalMinutes; Say.Now(Tours.When(Val())); App.Draw(); }
        Nav.Dialog("date", () => Ui.Dlg(title, new N?[] { U.Txt(Tours.When(Val()), 21, Th.Soft, 800).With(n => { n.Center = true; n.Focusable = true; }), Ui.Note("بتوقيت السعودية").With(n => n.Center = true), St("اليوم", "يوم", 1440), St("الساعة", "ساعة", 60), St("الدقايق", "٥ دقايق", 5), U.Btn("تم", () => { Nav.Close("date"); ok(Val()); }, gold: true) }, 460));
        N St(string l, string u, int m) => U.Row(10, U.Txt(l, 16, null, 700).Fl(), U.Small("− " + u, () => Add(-m), say: $"ناقص {u}"), U.Small("+ " + u, () => Add(m), say: $"زايد {u}"));
    }
}
