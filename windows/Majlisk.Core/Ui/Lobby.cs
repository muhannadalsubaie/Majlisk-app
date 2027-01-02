using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>صفحة المقاعد قبل بداية المباراة، وإعدادات المباراة</summary>
public static class Lobby
{
    static readonly string[] Ord = { "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع" }; static int _extra; static bool _third; static readonly Dictionary<string, string> _nums = new();
    public static void Reset() { _extra = 0; _third = false; _nums.Clear(); }
    static List<JsonObject> Opts(TableView v) => v.O.Objs("optControls"); static int Opt(TableView v, string k) => Opts(v).Find(o => o.Str("key") == k).Int("value");
    public static bool TeamsMode(TableView v) => v.Kind switch { "baloot" or "tarneeb" or "jackaroo" => true, "ludo" or "domino" or "trix" or "konkan" => v.Opt.Bool("teams", true), _ => Opts(v).Any(o => o.Str("key") == "teams" && o.Int("value") >= 1) };
    public static string SeatName(TableView v, int i) => v.Kind == "chess" ? i == 0 ? "اللاعب الأول (الأبيض)" : "اللاعب الثاني (الأسود)" : !TeamsMode(v) ? "المقعد " + (Ord.GetOr(i) ?? (i + 1).ToString()) : $"المقعد {i + 1}";
    public static string Occupant(TableView v, int i) { if (v.Seats.GetOr(i) is not { } s) return "فارغ"; var t = new[] { i == v.Me ? "أنت" : null, s.Bot ? "روبوت" : null }.NotEmpty().ToList(); return s.Name + (t.Count > 0 ? $" ({t.Join()})" : ""); }
    static List<(string, List<int>)> Groups(TableView v, out bool third)
    {
        var n = v.Seats.Count; third = _third || v.Seats.GetOr(2) != null || v.Seats.GetOr(5) != null; var last = v.Seats.FindLastIndex(s => s != null); var shown = Math.Min(n, Math.Max(4 + _extra, last + 1)); List<int> R(int k) => Enumerable.Range(0, k).ToList(); var two = new List<(string, List<int>)> { ("الفريق الأول", new() { 0, 2 }), ("الفريق الثاني", new() { 1, 3 }) };
        if (n == 2) return new() { ("المقاعد", R(2)) };
        if (v.Kind is "n99" or "farkle" && Opt(v, "teams") == 1 && n >= 6) { var l = new List<(string, List<int>)> { ("الفريق الأول", new() { 0, 3 }), ("الفريق الثاني", new() { 1, 4 }) }; if (third) l.Add(("الفريق الثالث", new() { 2, 5 })); return l; }
        if (n <= 4) return TeamsMode(v) ? two : new() { ("المقاعد", R(n)) }; if (Opts(v).Any(o => o.Str("key") == "teams" && o.Int("value") == 1)) return two;
        if (v.Kind == "konkan" && v.Opt.Bool("teams", true)) { var o = Enumerable.Range(4, n - 4).Where(i => v.Seats[i] != null).ToList(); if (o.Count > 0) two.Add(("مقاعد خارج الفرق", o)); return two; } return new() { ("المقاعد", R(shown)) };
    }
    static N Num(string label, string key, int cur, bool owner, Action<int> send, string? range = null)
    {
        if (!owner) return Ui.Body($"{label}: {cur}"); var t = _nums.GetValueOrDefault(key, cur.ToString()); void Save() { if (int.TryParse(t, out var x)) { send(x); _nums.Remove(key); Say.Now("انحفظ"); } }
        return U.Row(8, U.Col(4, U.Dim(label + (range ?? ""), 14), U.Input("num:" + key, label, t, x => { _nums[key] = x; App.Draw(); }, Save, 6, digits: true).Sz(150, 44)), U.Small("حفظ", Save, true, "حفظ " + label).With(n => n.Self = A.End));
    }
    public static N Build(TableConn c, TableView v)
    {
        var owner = v.Owner == TablePage.MyUid(c); void Set(string k, object x) => c.Send("setOptions", (k, x)); void Oc(string k, int x) => c.Send("setOptions", ("key", k), ("value", x)); var opts = U.Wrap(26); opts.GapY = 14; var o = v.Opt;
        N Seg(string label, string[] names, int at, Action<int> go) => U.Choice(label, names.Select((n, i) => (n, i == at, (Action)(() => { if (owner && i != at) go(i); }))), owner);
        if (v.Kind is "ludo" or "domino" or "trix" or "konkan") opts.Add(Seg("نوع اللعب", new[] { "فردي", "فرق" }, o.Bool("teams", true) ? 1 : 0, i => Set("teams", i == 1))); if (v.Kind is "jackaroo" or "trix") opts.Add(Seg("النسخة", new[] { "عادي", "كومبلكس" }, o.Bool("complex") ? 1 : 0, i => Set("complex", i == 1)));
        if (v.Kind == "chess") opts.Add(Seg("مستوى الروبوت", new[] { "سهل", "متوسط", "صعب" }, o.Int("level", 2) - 1, i => Set("level", i + 1))); if (v.Kind is "domino" or "tarneeb" or "konkan") opts.Add(Num("نهاية المباراة", "target", o.Int("target", 100), owner, x => Set("target", x)));
        foreach (var x in Opts(v)) { var k = x.Str("key"); if (x.Str("kind") == "toggle") continue; if (x.Str("kind") != "number") opts.Add(Seg(x.Str("label"), x.Strs("choices").ToArray(), x.Int("value"), i => Oc(k, i))); else if (x.Str("at") != "start") opts.Add(Num(x.Str("label"), k, x.Int("value"), owner, i => Oc(k, i), $" ({x.Int("min")} إلى {x.Int("max")})")); }
        var gs = Groups(v, out var third); var grid = U.Grid(gs.Count == 1 ? 2 : Math.Min(gs.Count, 3), 14);
        N SeatRow(int i)
        {
            var s = v.Seats.GetOr(i); var who = s is { Bot: false } ? v.Uid(i) : ""; var label = $"{SeatName(v, i)}: {Occupant(v, i)}"; var name = U.Row(10, s != null ? Ui.Avatar(v.Uid(i), s.Name, 40) : U.Draw(40, 40, P.Oval(20, 20, 18, 18, "#22000000", Th.Edge(.5), 1.2, new double[] { 4, 3 })), U.Col(1, U.Txt(s == null ? "فارغ" : Occupant(v, i), 16, ProLooks.NameColor(who), 700).With(n => n.Ellipsis = true), U.Dim(SeatName(v, i), 13)).Fl()).Say(label).Fl().With(n => n.Radius = 10);
            if (who != "" && !c.Local && i != v.Me) name.On(() => TableMenu.Member(who)); else name.Focusable = !owner; var b = U.Row(8, name);
            if (owner) { if (s == null) b.Add(U.Small("دعوة صديق", () => Invite(c, i), say: $"دعوة صديق للمقعد {i + 1}{(c.Local ? "، " + Ui.NeedsNet : "")}", on: !c.Local), U.Small("إضافة لاعب", () => Change(c, i, true), true, "إضافة لاعب: " + SeatName(v, i))); else b.Add(U.Small("تغيير", () => Change(c, i, false), say: $"تغيير {SeatName(v, i)}، {Occupant(v, i)}")); } return b.P(12, 9).Look(Th.Panel, Th.Edge(s == null ? .2 : .45), 14).Id("seat" + i);
        }
        foreach (var (t, l) in gs) if (gs.Count == 1) grid.Add(l.Select(i => (N?)SeatRow(i))); else grid.Add(U.Col(9, U.Txt(t, 16, Th.Soft, 700)).Add(l.Select(i => (N?)SeatRow(i))));
        var seated = v.Seats.Count(s => s != null); var draw = owner && v.Kind is "baloot" or "trix" or "tarneeb" or "domino" or "konkan" && owner && (v.Kind != "konkan" || o.Bool("teams", true)); var dn = v.Kind == "baloot" ? "دق ولد" : "قرعة"; var shown = gs[0].Item2.Count;
        return U.Scroll(U.Col(18, opts.C.Count > 0 ? U.Card(opts) : null, U.Row(10, U.Head("المقاعد", 20).Fl(), draw ? U.Small(dn, () => Daq(c, dn), true) : null, owner && v.Kind is "n99" or "farkle" && owner && Opt(v, "teams") == 1 && v.Seats.Count >= 6 && !third ? U.Small("إضافة فريق", () => { _third = true; App.Draw(); }, say: "إضافة فريق، الفريق الثالث") : null, owner && v.Seats.Count > 4 && gs.Count == 1 && shown < v.Seats.Count ? U.Small("إضافة مقعد", () => { _extra = shown - 3; App.Draw(); }, say: $"إضافة مقعد {shown + 1}") : null), grid,
            U.Dim("المشاهدون: " + (v.Spectators.Count == 0 ? "لا أحد" : v.Spectators.Select(s => s.uid == TablePage.MyUid(c) ? $"{s.name} (أنت)" : s.name).Join()), 15),
            owner ? U.Btn("بدء المباراة", () => Start(c), "Enter", true, on: v.StartCounts.Contains(seated), size: 19).With(n => { n.H = 58; n.Help = null; n.Default = v.StartCounts.Contains(seated); }) : U.Txt("بانتظار مالك الطاولة لبدء المباراة", 18, Th.Soft, 700).With(n => n.Center = true)).P(26, 18).With(n => n.MaxW = 980)).With(n => n.Align = A.Center);
    }
    static List<(string uid, string label)> Candidates(TableConn c, int seat) { var v = c.View!; return v.Seats.Select((s, i) => (i, s)).Where(x => x.i != seat && x.s != null).Select(x => (v.Uid(x.i), $"{Occupant(v, x.i)} — من المقعد {x.i + 1}")).Concat(v.Spectators.Select(s => (s.uid, $"{s.name}{(s.uid == TablePage.MyUid(c) ? " (أنت)" : "")} — مشاهد"))).Where(x => x.Item1 != "").ToList(); }
    static void Change(TableConn c, int i, bool add) => Nav.Dialog("seat", () =>
    {
        var v = c.View!; var s = v.Seats.GetOr(i); void Do(string t, params (string, object?)[] p) { Nav.Close("seat"); c.Send(t, p); } var l = new List<N?>(); string P1(string x) => c.Local ? x : Games.Priced(x, 1); string P2(string x) => c.Local ? x : Games.PricedSpoken(x);
        if (add) l.Add(U.Btn(P1("إضافة روبوت"), () => Do("addBot", ("seat", i)), gold: true, say: P2("إضافة روبوت")).With(n => n.Default = true)); else if (s is not { Bot: true }) l.Add(U.Btn(P1("روبوت مكانه"), () => Do("replace", ("seat", i), ("uid", "bot")), gold: true, say: P2("روبوت مكانه")));
        var cs = Candidates(c, i); if (cs.Count == 0) l.Add(Ui.Body("لا يوجد أحد آخر في الطاولة.")); l.AddRange(cs.Select(x => (N?)U.Btn(x.label, () => Do("replace", ("seat", i), ("uid", x.uid)), size: 15)));
        if (!add) l.Add(U.Btn(s?.Bot == true ? "إزالة الروبوت" : i == v.Me ? "أخلِ مقعدي وأصبح مشاهداً" : "إخلاء المقعد (يصبح مشاهداً)", () => Do("vacate", ("seat", i)), danger: true)); return Ui.Dlg(add ? $"إضافة لاعب في المقعد {i + 1}" : $"{SeatName(v, i)}: {Occupant(v, i)}", l, 480);
    });
    public static void Invite(TableConn c, int? seat)
    {
        List<Friend>? fs = null; App.Run(async () => { try { fs = await Social.List(); } catch { fs = new(); } App.Draw(); });
        Nav.Dialog("invite", () =>
        {
            var o = fs?.Where(f => f.Table != c.Id).OrderByDescending(f => f.Online).ToList(); var l = new List<N?>(); if (fs == null) l.Add(Ui.Body("جارٍ التحميل…")); else if (fs.Count == 0) l.Add(Ui.Body("لا يوجد أصدقاء بعد. أضفهم من شاشة الأصدقاء، أو أضف روبوتاً.")); else if (o!.Count == 0) l.Add(Ui.Body("كل أصدقائك موجودين في الطاولة."));
            l.AddRange((o ?? new()).Select(f => (N?)U.Row(10, Ui.Avatar(f.Uid, f.Name, 38), U.Txt(f.Name, 16, null, 700).Fl(), U.Row(6, U.Draw(9, 9, P.Circle(4.5, 4.5, 4, f.Online ? Th.OnlineDot : "#8a8f96")), U.Dim(f.Online ? "متصل" : "غير متصل", 13)), U.Txt("دعوة", 15, Th.Soft, 700)).P(12, 8).Look(Th.Panel, Th.Edge(.25), 14).Say($"دعوة {f.Name}، {(f.Online ? "متصل" : "غير متصل")}").Id(f.Uid).On(() => App.Run(async () => { try { await Api.Post($"/tables/{c.Id}/inviteFriend", ("uid", f.Uid), ("seat", seat)); Say.Now($"انرسلت الدعوة لـ{f.Name}"); if (seat != null) App.Post(() => Nav.Close("invite")); } catch (Exception e) { Say.Now(Social.Error(e)); Toast.Show(Social.Error(e)); } })))); return Ui.Dlg(seat is { } s ? $"دعوة صديق للمقعد {s + 1}" : "دعوة صديق", l, 500);
        });
    }
    static void Daq(TableConn c, string name)
    {
        var v0 = c.View!; List<(string uid, string name)> People(TableView v) => v.Seats.Select((s, i) => (s, i)).Where(x => x.s is { Bot: false }).Select(x => (v.Uid(x.i), x.s!.Name)).Concat(v.Spectators).Where(x => x.Item1 != "").DistinctBy(x => x.Item1).ToList(); var picked = People(v0).Select(p => p.uid).ToHashSet(); var teams = v0.Opt.Bool("teams", true); var min = v0.Kind == "domino" ? 2 : 4;
        var note = v0.Kind == "domino" ? "اختر اللاعبين (اثنين أو أكثر)، ويُختار منهم حتى أربعة عشوائياً ويتوزّعون على المقاعد." : v0.Kind == "trix" && !teams ? "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على المقاعد." : "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على الفريقين.";
        Nav.Dialog("daq", () => Ui.Dlg(name, new N?[] { Ui.Body(note) }.Concat(People(c.View!).Select(p => (N?)U.Toggle(p.name, picked.Contains(p.uid), on => { if (on) picked.Add(p.uid); else picked.Remove(p.uid); App.Draw(); }))).Append(U.Btn(name, () => { Nav.Close("daq"); c.Send("daqWalad", ("uids", picked.ToList())); }, gold: true, on: picked.Count >= min)), 480));
    }
    static string? Help(string k) => k switch { "doubles" => "أكثر من 30 ورقة والباقين أقل من 10 نقطتين، والديمن كله نقطتين، والسبعات الأربع 3 نقاط", "three" => "اللي يطلع له فاركل ثلاث أدوار ورا بعض ينقص من مجموعه 1000", "minBank" => "بعد أول دخول، كل حفظ لازم يكون على الأقل هالرقم. بدون: ما فيه حد", _ => null };
    public static readonly int[] Limits = { 0, 10, 20, 30, 40, 50, 60 };
    /// <summary>إعدادات المباراة قبل ما تبدأ</summary>
    public static void Start(TableConn c)
    {
        var v = c.View!; var chess = v.Kind == "chess"; var limit = 0; var mins = v.ChessClock.Int("mins"); var pro = Session.IsPro; var o = v.O; bool manual = o.Bool("manualProjects"), qaid = o.Bool("qaid"), free = o.Bool("freeQaid"), pick = o.Bool("pickProject"), sawa = true, auto = true, twos = v.Opt.Bool("twos", true); var secs = o.Int("qaidSecs", 15); var tg = Opts(v).Where(x => x.Str("kind") == "toggle").ToDictionary(x => x.Str("key"), x => x.Int("value") == 1); var nm = Opts(v).Where(x => x.Str("kind") == "number" && x.Str("at") == "start").ToDictionary(x => x.Str("key"), x => x.Int("value"));
        void D() => App.Draw();
        void Go()
        {
            Nav.Close("start"); foreach (var x in Opts(v)) { var k = x.Str("key"); if (tg.TryGetValue(k, out var on) && on != (x.Int("value") == 1)) c.Send("setOptions", ("key", k), ("value", on ? 1 : 0)); if (nm.TryGetValue(k, out var n) && n != x.Int("value")) c.Send("setOptions", ("key", k), ("value", n)); }
            c.Send("start", ("turnLimit", chess ? 0 : limit), ("chessClock", chess ? mins : 0), ("manualProjects", pro && manual), ("qaid", pro && qaid), ("freeQaid", pro && qaid && free), ("pickProject", pro && qaid && free && pick), ("qaidSecs", secs), ("sawa", !pro || sawa), ("autoLast", !pro || auto), ("twos", twos));
        }
        Nav.Dialog("start", () =>
        {
            var l = new List<N?>(); N Dd(string label, string val, IEnumerable<(string, bool, Action)> items) => Ui.Drop(label, val, () => Ui.Pick(label, items));
            if (chess) { l.Add(Dd("ساعة الشطرنج", Games.ChessLabel(mins), Enumerable.Range(0, 13).Select(i => i * 5).Select(m => (Games.ChessLabel(m), m == mins, (Action)(() => mins = m))))); l.Add(Ui.Note("كل لاعب له نفس الوقت، وساعته تمشي بس وقت دوره. اللي يخلص وقته يخسر، إلا لو خصمه ما معه إلا الملك فتصير تعادل.")); }
            else { l.Add(Dd("وقت كل دور", Games.LimitLabel(limit), Limits.Select(s => (Games.LimitLabel(s), s == limit, (Action)(() => limit = s))))); l.Add(Ui.Note("لو خلص وقت اللاعب، الروبوت يلعب عنه أفضل حركة.")); }
            foreach (var x in Opts(v)) { var k = x.Str("key"); if (tg.ContainsKey(k)) l.Add(U.Toggle(x.Str("label"), tg[k], on => { tg[k] = on; D(); }, Help(k))); if (nm.ContainsKey(k)) { string Lb(int n) => n == 0 ? "بدون" : n.ToString(); l.Add(Dd(x.Str("label"), Lb(nm[k]), Steps(x).Select(n => (Lb(n), n == nm[k], (Action)(() => nm[k] = n))))); if (Help(k) is { } h) l.Add(Ui.Note(h)); } }
            if (v.Kind == "trix" && v.Opt.Bool("teams", true)) l.Add(U.Toggle("كشف الثنينات", twos, on => { twos = on; D(); }, "في عقد التركس تنكشف أوراق ٢ للكل طول العقد"));
            if (v.Kind == "baloot" && pro)
            {
                l.Add(U.Toggle("إعلان المشاريع يدوي", manual, on => { manual = on; if (!on) pick = false; D(); }, "كل لاعب يعلن مشروعه بنفسه قبل ورقته الأولى")); l.Add(U.Toggle("القيد والقطع", qaid, on => { qaid = on; D(); }, "اللعب حر، واللي يغلط يتسجّل عليه بزر تسجيلة"));
                if (qaid) l.Add(U.Toggle("قيد حر، تحديد الأوراق يدوي", free, on => { free = on; D(); }, "المسجّل يشوف الأكلات والأوراق الباقية، ويحدد نوع الغلط والورقة اللي تثبته قبل ما يخلص الوقت. لو اختار غلط تنحسب عليه"));
                if (qaid && free) { l.Add(Dd("مؤقت التسجيل", Games.LimitLabel(secs), Enumerable.Range(2, 11).Select(i => i * 5).Select(s => (Games.LimitLabel(s), s == secs, (Action)(() => secs = s))))); l.Add(U.Toggle("تحديد المشروع يدوي", pick, on => { pick = on; if (on) manual = true; D(); }, "اللاعب يحدد أوراق مشروعه بنفسه وقت الفرش، والناقص أو الغلط ينمسك بتسجيلة «مشروع غلط». يشغّل إعلان المشاريع اليدوي معه")); }
                l.Add(U.Toggle("زر سوا", sawa, on => { sawa = on; D(); }, "زر سوا يطلع للكل، ولو توقفه ما يطلع لأحد في هالمباراة")); l.Add(U.Toggle("السحب التلقائي للورقة الأخيرة", auto, on => { auto = on; D(); }, "في آخر أكلة تنزل ورقة كل لاعب لحالها، ولو توقفه كل واحد يلعب ورقته الأخيرة بنفسه")); l.Add(Ui.Note("🔒 هذي الخيارات تتفعل بس لو كل اللاعبين مشتركين في الباقة، وتنضبط قبل بداية المباراة بس. بعد ما تبدأ يتغير المؤقت فقط."));
            }
            l.Add(U.Btn("ابدأ", Go, gold: true, size: 18).With(n => n.Default = true)); return Ui.Dlg("إعدادات المباراة", l, 560);
        });
    }
    static IEnumerable<int> Steps(JsonObject o) { for (var n = o.Int("min"); n <= o.Int("max"); n += Math.Max(1, o.Int("step", 1))) yield return n; }
}
