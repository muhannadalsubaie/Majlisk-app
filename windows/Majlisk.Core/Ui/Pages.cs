using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>الصفحات: نفس صفحات الجوال ونصوصها، بترتيب يناسب الشاشة العريضة</summary>
public static partial class Pages
{
    public static string Title(Page p) => p switch { Page.Home => "الرئيسية", Page.Friends => "الأصدقاء", Page.Tables => "الطاولات النشطة", Page.Tours => "البطولات", Page.Notes => "التنبيهات", Page.Look => "المظهر", Page.Settings => "الإعدادات", Page.Profile => "حسابي", Page.Create => "طاولة " + Games.Title(Nav.Arg, _variant), Page.Quick => "⚡ اللعب السريع", Page.Leaders => "المتصدرين", Page.Online => "المتصلون الآن", Page.Shop => "العملات والباقة", Page.Support => "المساعدة والدعم", Page.HowTo => "كيفية اللعب", _ => "مجلسك" };
    static int _gen; static string _err = ""; static bool _busy; static IDisposable? _tick;
    public static void Leave(Page p) { _gen++; _tick?.Dispose(); _tick = null; if (p == Page.Tables) Tables.Watch(false); if (p == Page.Online) Online.Watch(false); if (p == Page.Tours) TourPages.Leave(); }
    static void Every(double ms, Func<Task> f) { var g = _gen; App.Run(async () => { while (g == _gen) { if (Net.Online) try { await f(); } catch { } App.Draw(); await Task.Delay((int)ms); } }); }
    public static void Enter(Page p, string a)
    {
        _err = ""; _busy = false; var g = ++_gen;
        switch (p)
        {
            case Page.Home: case Page.Leaders: LoadBoard(); if (p == Page.Home) { Notes.Refresh(); } else _boardGame = null; break;
            case Page.Friends: _ftab = 0; _sent = null; _bans = null; Every(10_000, async () => { await Social.List(); App.Post(() => _friendsOk = true); }); break;
            case Page.Tables: Tables.Watch(true); break; case Page.Online: Online.Watch(true); Online.Load(); break;
            case Page.Tours: TourPages.Enter(a); break; case Page.Notes: Notes.Seen(); break;
            case Page.Create: _variant = "classic"; _priv = _pin = false; _title = _pw = ""; break;
            case Page.Profile: Profiles.Load(Auth.Uid, null); break; case Page.Settings: _privacy = null; if (Net.Online) App.Run(async () => { var on = (await Api.Post("/profile/privacy")).Bool("on"); App.Post(() => { _privacy = on; App.Draw(); }); }); break;
            case Page.Support: SupportPage.Load(false); break; case Page.Look: _look ??= "ui"; break;
        }
    }
    public static N Build(Page p)
    {
        var n = p switch
        {
            Page.Home => Home(), Page.Friends => Friends(), Page.Tables => TablesPage(), Page.Tours => TourPages.Build(), Page.Notes => NotesPage(), Page.Look => LookPage(), Page.Settings => Settings(), Page.Profile => Profile(), Page.Create => Create(), Page.Quick => Quick(),
            Page.Leaders => Leaders(), Page.Online => OnlinePage(), Page.Shop => Shop(), Page.Support => SupportPage.Build(), Page.HowTo => HowTo.Page(), _ => U.Col(0),
        };
        n.Name ??= Title(p); n.Role = Role.Group; if (!Find(n, x => x.Default)) Mark(n); return n;
    }
    static bool Find(N n, Func<N, bool> f) => f(n) || n.C.Any(c => Find(c, f));
    static bool Mark(N n) { if (n.Interactive && !n.NoTab && n.Name != "رجوع") { n.Default = true; return true; } return n.C.Any(Mark); }
    // ───── الرئيسية ─────
    static JsonObject? _board; static bool _boardBad; static int _champ; static IDisposable? _champT; static string? _boardGame;
    static void LoadBoard() { if (!Net.Online) return; var g = _gen; App.Run(async () => { try { var b = await Api.Post("/board"); App.Post(() => { _board = b; _boardBad = false; App.Draw(); }); } catch { App.Post(() => { _boardBad = true; App.Draw(); }); } }); }
    public static void DemoBoard(JsonObject b) => _board = b;
    static N? Champions()
    {
        var c = _board.Obj("champions"); var l = c.Objs("list"); if (l.Count == 0) return null; string S(JsonObject x) => $"بطل {Games.Name(x.Str("kind"))}: {x.Str("username")}، {x.Int("best")} فوز متتالي";
        _champT ??= App.After(3000, () => { _champT = null; _champ++; if (Nav.Now == Page.Home) App.Draw(); }); var at = l[_champ % l.Count]; var m = Profiles.Month(c.Str("month"));
        return U.Row(12, U.Txt("👑", 24), U.Txt("أبطال " + m.Split(' ')[0], 16, Th.Soft, 700), U.Txt(S(at), 16, null, 600).Fl().With(n => n.Ellipsis = true), U.Row(4).Add(l.Take(14).Select((_, i) => (N?)U.Draw(5, 5, P.Circle(2.5, 2.5, 2.2, i == _champ % l.Count ? Th.Gold : Th.Edge(.3)))))).P(18, 0).Sz(null, 54).Look(Th.Panel, Th.Gold, 16).On(() => Profiles.Show(at.Str("uid"), at.Str("username"))).Say($"أبطال {m}: {l.Select(S).Join()}").Fl();
    }
    static N Tile(string k, Action go) => U.Col(6, Ui.GameIcon(k, 100).With(n => n.Self = A.Center), U.Txt(Games.Name(k), 17, null, 700).With(n => n.Center = true)).P(6, 10).Look(Th.Tile, Th.Edge(.35), 18).On(go).Say(Games.Name(k)).Id("game:" + k).With(n => { n.Justify = A.Center; n.H = 142; n.Shadow = true; });
    static N GamesGrid(Action<string> go) => U.Grid(5, 14).Add(Games.Shown.Select(k => (N?)Tile(k, () => go(k))));
    static N Home() => U.Scroll(U.Col(16,
        Ui.Offline ? null : U.Row(12, Champions() ?? U.Space(), U.Row(0, U.Txt("🏆 المتصدرين", 16, Th.Soft, 700)).P(20, 0).Sz(null, 54).Look(Th.Panel, Th.Edge(.5), 16).On(() => Nav.Go(Page.Leaders)).Say("المتصدرين")),
        Features.Quick ? U.Btn("⚡ اللعب السريع", () => Nav.Go(Page.Quick), "Q", true, "اللعب السريع", size: 21).With(n => { n.H = 62; n.Default = true; n.Radius = 20; }) : null,
        U.Head("الألعاب", 20), GamesGrid(k => Nav.Go(Page.Create, k)))).P(28, 20);
    static N Quick()
    {
        var off = Ui.Offline; var t = off ? "بدون نت: اختر اللعبة وتبدأ على طول مع الروبوتات" : Games.Priced("اختر اللعبة وتدخل على طول", 1);
        return Ui.Page("⚡ اللعب السريع", U.Col(14, U.Txt(_busy ? "جارٍ الدخول…" : t, 16, Th.Soft, 600).With(n => n.Name = off || _busy ? null : Games.PricedSpoken("اختر اللعبة وتدخل على طول")), _err == "" ? null : Ui.Err(_err), GamesGrid(k =>
        {
            if (_busy) return; if (off) { Nav.Open(LocalEngine.QuickId(k)); return; } _busy = true; _err = ""; App.Draw();
            App.Run(async () => { try { var id = await Tables.Quick(k); App.Post(() => Nav.Open(id)); } catch (Exception e) { App.Post(() => { _err = Games.Error(e, "تعذّر الدخول، حاول مرة أخرى"); Say.Now(_err); }); } finally { App.Post(() => { _busy = false; App.Draw(); }); } });
        })), back: true);
    }
    // ───── إنشاء طاولة ─────
    static string _variant = "classic", _title = "", _pw = ""; static bool _priv, _pin;
    static N Create()
    {
        var k = Nav.Arg; var pro = Session.IsPro; var icon = U.Row(0, Ui.GameIcon(k, 210)).With(n => n.Justify = A.Center).P(0, 6); var how = U.Btn("📖 كيفية اللعب", () => HowTo.Open(k), "F1");
        if (Ui.Offline) return Ui.Page("طاولة " + Games.Title(k, _variant), Ui.Form(icon, Ui.Body("ما فيه إنترنت: تلعب مع الروبوتات، والطاولة مجانية (بدون عملات ولا نقاط)."), U.Btn("إنشاء الطاولة", () => Nav.Open(LocalEngine.MakeId(k, _variant)), gold: true).With(n => n.Default = true), how), back: true);
        return Ui.Page("طاولة " + Games.Title(k, _variant), Ui.Form(icon, pro ? U.Input("title", "👑 اسم الطاولة (اختياري)", _title, v => _title = v, max: 24) : null, U.Toggle("طاولة خاصة", _priv, v => { _priv = v; App.Draw(); }),
            pro ? U.Toggle("👑 طاولة ثابتة بكلمة مرور", _pin, v => { _pin = v; App.Draw(); }, "ما تتقفل لو فضيت، وتدخلها بكلمة مرور") : null, pro && _pin ? U.Input("pw", "كلمة المرور (٦ أرقام)", _pw, v => { _pw = v; App.Draw(); }, max: 6, digits: true) : null, _err == "" ? null : Ui.Err(_err),
            U.Btn(Games.Priced("إنشاء الطاولة", 2), () =>
            {
                if (_busy) return; _busy = true; _err = ""; App.Draw();
                App.Run(async () => { try { var id = await Tables.Create(_priv, k, _variant, pro && _pin ? _pw : null, pro && _title.Trim() != "" ? _title.Trim() : null); Say.Now("تم إنشاء الطاولة"); App.Post(() => Nav.Open(id)); } catch (Exception e) { App.Post(() => { _err = Games.Error(e, "تعذّر إنشاء الطاولة، حاول مرة أخرى"); Say.Now(_err); }); } finally { App.Post(() => { _busy = false; App.Draw(); }); } });
            }, gold: true, say: pro ? "إنشاء الطاولة" : "إنشاء الطاولة، بعملتين", on: !_busy && (!_pin || _pw.Length == 6)).With(n => n.Default = true), how), back: true);
    }
    // ───── الطاولات ─────
    static string? _filter; static readonly Dictionary<string, string> Status = new() { ["waiting"] = "في الانتظار", ["playing"] = "قيد اللعب", ["finished"] = "في الانتظار" };
    public static string OpenText(int n) => n == 0 ? "لا يوجد طاولات" : n == 1 ? "طاولة مفتوحة واحدة" : n == 2 ? "طاولتان مفتوحتان" : n % 100 is >= 3 and <= 10 ? $"{n} طاولات مفتوحة" : $"{n} طاولة مفتوحة";
    static N TablesPage()
    {
        var rows = Tables.Rows; if (rows == null) return Ui.Page("الطاولات النشطة", Ui.Body("جارٍ التحميل…")); var counts = rows.GroupBy(r => r.Kind).ToDictionary(g => g.Key, g => g.Count());
        N Chip(string? k, string name, int c) { var on = _filter == k; return U.Stack(U.Col(5, k == null ? U.Txt("🎮", 27).With(n => n.Center = true) : Ui.GameIcon(k, 58).With(n => n.Self = A.Center), U.Txt(name, 14, on ? Th.Soft : Th.Text, 700).With(n => n.Center = true)).Look(on ? Th.Edge(.2) : Th.Tile, on ? Th.Gold : Th.Edge(.22), 16, on ? 2 : 1).Sz(96, 92).With(n => n.Justify = A.Center), U.Pill(c.ToString(), Th.Gold, Th.Ink, 12).At(0, -5, 2).With(n => { n.Self = A.Start; n.W = null; })).Sz(98, 98).On(() => { _filter = k; App.Draw(); }).Say($"{name}، {OpenText(c)}").Id("chip:" + k).With(n => { n.Role = Role.Tab; n.Selected = on; n.Justify = A.End; }); }
        var all = Games.Shown.Concat(counts.Keys.Where(k => !Games.Shown.Contains(k))).OrderByDescending(k => counts.GetValueOrDefault(k)).ToList(); var show = rows.Where(r => _filter == null || r.Kind == _filter).ToList();
        return U.Col(14, U.Head("الطاولات النشطة", 25), U.Wrap(7).Add(all.Select(k => (N?)Chip(k, Games.Name(k), counts.GetValueOrDefault(k))).Prepend(Chip(null, "الكل", rows.Count))).With(n => n.GapY = 9).P(0, 4),
            U.Row(10, U.Head(_filter == null ? "كل الألعاب" : Games.Name(_filter), 20).Fl(), show.Count > 0 ? U.Dim(OpenText(show.Count)) : null), show.Count == 0 ? U.Txt(OpenText(0), 19, Th.Dim, 600).With(n => n.Center = true).P(0, 60) : U.Scroll(U.Grid(2, 12).Add(show.Select(r => (N?)Row(r))).P(2, 2)).Fl()).P(28, 18);
    }
    static N Row(TableRow r)
    {
        var game = Games.Title(r.Kind, r.Variant); var closed = r.Private || r.Locked; var tag = r.Locked ? "مقفلة بكلمة مرور" : "خاصة"; var waiting = r.Status != "playing"; var st = Status.GetValueOrDefault(r.Status, ""); var free = r.Seats - r.Players; var watch = r.IsTour || r.Quick;
        var say = r.IsTour ? $"{r.Label}، {game}{(r.TourVs != "" ? "، " + r.TourVs : "")}، {st}، اضغط للتفرج" : closed ? $"{r.Label}، {game}، {tag}، {st}{(r.Locked ? "" : "، اضغط لطلب الانضمام")}" : $"{r.Label}، {game}، عدد الموجودين {r.People}، {st}{(r.Quick ? "، اضغط للتفرج" : r.Status == "waiting" && free > 0 && r.Seats > 0 ? free == 1 ? "، باقي كرسي واحد" : $"، باقي {free} كراسي" : "")}";
        var gold = !closed && waiting && !watch; var act = watch ? "تفرج" : r.Locked ? "دخول" : r.Private ? "طلب" : waiting ? "انضمام" : "دخول"; var c = waiting ? "#86e39a" : "#f2b65a"; if (Th.Bright) c = waiting ? "#1d7a35" : "#9a5a10";
        var dots = !closed && !r.IsTour && waiting && r.Seats is >= 1 and <= 8 ? U.Row(5).Add(Enumerable.Range(0, r.Seats).Select(i => (N?)U.Draw(14, 14, i < r.Players ? P.Circle(7, 7, 6, "#58c774") : P.Circle(7, 7, 6, "#4d000000", "#66ffffff")))) : null;
        var n = U.Row(13, U.Center(Ui.GameIcon(r.Kind, 72)).Sz(84, 84).Look(Th.GoldGrad, null, 18), U.Col(4, U.Txt($"{(r.Locked ? "👑🔑 " : r.Private ? "🔒 " : "")}{r.Label}", 17, null, 700).With(t => t.Ellipsis = true), U.Row(8, U.Dim(r.IsTour && r.TourVs != "" ? $"{game} · {r.TourVs}" : closed ? $"{game} · {tag}" : game, 14).With(t => t.Ellipsis = true), U.Pill(st, Col.Al(c, .16), c, 13), !closed && !r.IsTour && !(waiting && r.Seats > 0) ? U.Dim("👤 " + r.People, 13) : null), dots).Fl(),
            U.Row(0, U.Txt(act, 15, gold ? Th.Ink : Th.Soft, 700)).P(18, 8).Look(gold ? Th.GoldGrad : null, gold ? null : Th.Gold, 13)).P(12, 0).Look(Th.Panel, Th.Edge(.2), 18).Sz(null, 112).Say(say).Id("t:" + r.Id);
        n.On(() => { if (r.Locked) AskPassword(r); else if (r.Private) AskJoin(r); else Tables.Enter(r.Id, false); });
        if (!closed && !r.IsTour) { n.Actions = new() { ("عرض الموجودين", () => Nav.Dialog("members", () => Ui.Dlg("الموجودين في " + r.Label, r.MembersText.Split('\n').Select(x => (N?)Ui.Body(x))))) }; n.Help = "شفت F10: عرض الموجودين"; } return n;
    }
    static void AskPassword(TableRow r)
    {
        var pw = ""; var err = ""; var busy = false; void Go() { if (pw == "" || busy) return; busy = true; App.Run(async () => { try { await Tables.Join(r.Id, pw); App.Post(() => Nav.Open(r.Id)); } catch (Exception e) { App.Post(() => { busy = false; err = Games.Error(e, "تعذّر الانضمام"); Say.Now(err); App.Draw(); }); } }); App.Draw(); }
        Nav.Dialog("password", () => Ui.Dlg("كلمة مرور " + r.Label, new N?[] { U.Input("pw", "كلمة المرور (٦ أرقام)", pw, v => { pw = v; err = ""; App.Draw(); }, Go, 6, digits: true).With(n => n.Default = true), err == "" ? null : Ui.Err(err), U.Btn("دخول", Go, gold: true, on: pw != "" && !busy) }, 440));
    }
    static string _askId = "", _askText = "";
    static void AskJoin(TableRow r)
    {
        if (_askId != r.Id) _askText = ""; void Go() { if (_askId == r.Id) return; _askId = r.Id; _askText = "جارٍ إرسال الطلب…"; App.Draw(); App.Run(async () => { try { await Tables.AskPrivate(r.Id, t => App.Post(() => { _askText = t; App.Draw(); })); } catch (Exception e) { App.Post(() => { _askText = Games.Error(e, "تعذّر إرسال طلب الانضمام"); Say.Now(_askText); }); } finally { App.Post(() => { _askId = ""; App.Draw(); }); } }); }
        Nav.Dialog("ask-join", () => Ui.Dlg(r.Label, new N?[] { Ui.Body($"{Games.Title(r.Kind, r.Variant)}، طاولة خاصة. ترسل طلب انضمام لمالكها، ولو وافق تدخل على طول."), _askText == "" ? null : Ui.Err(_askText), U.Btn(_askId == r.Id ? "بانتظار موافقة المالك…" : "طلب الانضمام", Go, gold: true, on: _askId != r.Id).With(n => n.Default = true) }, 480));
    }
    // ───── الأصدقاء والمتصلون ─────
    static int _ftab; static bool _friendsOk; static List<Friend>? _sent, _bans;
    static string Where(Friend f) => !f.Online ? "غير متصل" : f.Table == null ? "متصل، في الرئيسية" : f.Tour != "" ? $"متصل، {(f.Tour == "watch" ? "يتفرج على بطولة" : "في بطولة")} {f.Game}" : new[] { "متصل، في طاولة", f.Game, f.TablePrivate ? "مقفلة" : "" }.NotEmpty().Join(" ");
    static N Friends()
    {
        var req = Hub.Requests; var l = Hub.Friends; var body = U.Col(9);
        if (_ftab == 0)
        {
            if (!_friendsOk && l.Count == 0) body.Add(Ui.Body("جارٍ التحميل…")); else if (l.Count == 0) body.Add(Ui.Body("لا يوجد أصدقاء بعد."));
            body.Add(U.Grid(2, 10).Add(l.OrderByDescending(f => f.Online).Select(f =>
            {
                var tour = f.Online && f.Table != null && f.Tour != ""; void Prof() => Profiles.Show(f.Uid, f.Name); void Enter() => Tables.Enter(f.Table!, f.TablePrivate); var can = f.Online && f.Table != null;
                var join = can ? U.Small(tour ? "تفرج" : f.TablePrivate ? "طلب انضمام" : "دخول طاولته", Enter, true, $"{(tour ? "تفرج على" : f.TablePrivate ? "طلب انضمام لطاولة" : "دخول طاولة")} {f.Name}") : null;
                var n = U.Row(10, Ui.Avatar(f.Uid, f.Name, 42), U.Col(1, U.Row(6, U.Draw(10, 10, P.Circle(5, 5, 4.5, f.Online ? Th.OnlineDot : "#8a8f96")), U.Txt(f.Name, 16, ProLooks.NameColor(f.Uid), 700).With(t => t.Ellipsis = true).Fl()), U.Dim(Where(f), 13)).Fl()).On(Prof).Say($"{f.Name}، {Where(f)}").Fl().Id("f:" + f.Uid).With(x => x.Radius = 10);
                if (can) { n.Actions = new() { (tour ? "الدخول متفرج" : "دخول طاولته", Enter), ("فتح ملفه", Prof) }; } return (N?)U.Row(8, n, join).P(12, 9).Look(Th.Panel, Th.Edge(.18), 14);
            })));
        }
        else if (_ftab == 1) { if (req.Count == 0) body.Add(Ui.Body("لا توجد طلبات صداقة.")); body.Add(req.Select(r => (N?)Ui.Person(r.Uid, r.Name, "", U.Small("قبول", () => Social.Respond(r.Uid, r.Name, true), true, "قبول طلب " + r.Name), U.Small("رفض", () => Social.Respond(r.Uid, r.Name, false), say: "رفض طلب " + r.Name)))); }
        else if (_ftab == 2) { if (_sent == null) body.Add(Ui.Body("جارٍ التحميل…")); else if (_sent.Count == 0) body.Add(Ui.Body("ما فيه طلبات مرسلة تنتظر الرد.")); body.Add(_sent?.Select(r => (N?)Ui.Person(r.Uid, r.Name, "", U.Small("إلغاء الطلب", () => Ui.Do(() => Api.Post("/friends/cancel", ("uid", r.Uid)), $"أُلغي طلب الصداقة المرسل إلى {r.Name}", Social.Error, () => _sent?.Remove(r)), say: $"إلغاء طلب الصداقة المرسل إلى {r.Name}"))) ?? Array.Empty<N?>()); }
        else { if (_bans == null) body.Add(Ui.Body("جارٍ التحميل…")); else if (_bans.Count == 0) body.Add(Ui.Body("لا يوجد محظورون.")); body.Add(_bans?.Select(r => (N?)Ui.Person(r.Uid, r.Name, "", U.Small("رفع الحظر", () => Ui.Do(() => Api.Post("/bans/remove", ("uid", r.Uid)), $"رُفع الحظر عن {r.Name}", Social.Error, () => _bans?.Remove(r)), say: $"رفع الحظر عن {r.Name}"))) ?? Array.Empty<N?>()); }
        return Ui.Page("الأصدقاء", U.Col(14, Ui.Tabs("الأصدقاء", new[] { $"الأصدقاء ({l.Count})", "طلبات الصداقة" + (req.Count > 0 ? $" {req.Count}" : ""), "الطلبات المرسلة", "المحظورون" }, _ftab, i => { _ftab = i; if (i == 2) Load("/friends/sent", "sent", x => _sent = x); if (i == 3) Load("/bans/list", "bans", x => _bans = x); }), body), U.Btn("إضافة صديق", AddFriend, gold: true));
    }
    static void Load(string path, string k, Action<List<Friend>> set) => App.Run(async () => { List<Friend> l; try { l = Social.Friends(await Api.Post(path), k); } catch { l = new(); } App.Post(() => { set(l); App.Draw(); }); });
    static void AddFriend() { var n = ""; void Go() { if (n.Trim() != "") Social.Request(n.Trim(), () => Nav.Close("add")); } Nav.Dialog("add", () => Ui.Dlg("إضافة صديق", new N?[] { U.Input("fn", "اسم المستخدم", n, v => { n = v; App.Draw(); }, Go, 24).With(x => x.Default = true), U.Btn("إرسال طلب صداقة", Go, gold: true, on: n.Trim() != "") }, 440)); }
    static readonly HashSet<string> Asked = new();
    static N OnlinePage()
    {
        var l = Online.List; var body = U.Grid(2, 10); if (l == null) return Ui.Page(Online.Count is { } c ? $"المتصلون الآن ({c})" : "المتصلون الآن", Ui.Body("جارٍ التحميل…"), back: true);
        foreach (var p in l)
        {
            var friend = Hub.Friends.Any(f => f.Uid == p.Uid); var asked = Hub.Requests.Any(f => f.Uid == p.Uid); var sent = Asked.Contains(p.Uid); var place = p.Table == null ? "في الرئيسية" : new[] { p.Game, p.TablePrivate ? "طاولة خاصة" : "طاولة عامة" }.NotEmpty().Join(); var rel = p.Me ? "أنت" : friend ? "صديقك" : sent ? "أُرسل طلب الصداقة" : null;
            void Prof() => Profiles.Show(p.Uid, p.Name); var n = U.Row(10, Ui.Avatar(p.Uid, p.Name, 40), U.Col(1, U.Txt(p.Me ? $"{p.Name} (أنت)" : p.Name, 16, ProLooks.NameColor(p.Uid), 700).With(t => t.Ellipsis = true), U.Dim(place, 13)).Fl(), rel != null && !p.Me ? U.Txt(friend ? "صديقك" : "أُرسل", 13, Th.Soft, 600) : null).On(Prof).Say(new[] { p.Name, place, rel }.NotEmpty().Join()).Fl().Id("o:" + p.Uid).With(x => x.Radius = 10);
            void Enter() => Tables.Enter(p.Table!, p.TablePrivate); if (!p.Me && p.Table != null) n.Actions = new() { (p.TablePrivate ? "طلب انضمام لطاولته" : "دخول طاولته", Enter) };
            body.Add(U.Row(8, n, !p.Me && p.Table != null ? U.Small(p.TablePrivate ? "طلب انضمام" : "دخول", Enter, say: (p.TablePrivate ? "طلب انضمام لطاولة " : "دخول طاولة ") + p.Name) : null, p.Me || friend || sent ? null : asked ? U.Small("قبول", () => Social.Respond(p.Uid, p.Name, true), true, "قبول طلب صداقة " + p.Name) : U.Small("إضافة صديق", () => Social.Request(p.Name, () => Asked.Add(p.Uid)), say: $"إضافة {p.Name} صديق")).P(12, 8).Look(Th.Panel, Th.Edge(.18), 14));
        }
        return Ui.Page($"المتصلون الآن ({Online.Count ?? l.Count})", l.Count == 0 ? Ui.Body("ما فيه أحد متصل الحين") : body, U.Small("تحديث القائمة", () => App.Run(async () => { Online.Load(); await Task.Delay(300); Say.Now("تحدّثت القائمة"); }), key: "F5"), true);
    }
    // ───── المتصدرين ─────
    static N Leaders()
    {
        if (_board == null) return Ui.Page("المتصدرين", Ui.Body(_boardBad ? "تعذّر التحميل، حاول مرة ثانية" : "جارٍ التحميل…"), back: true); var b = _board.Obj("board"); var ks = Games.Names.Keys.Where(k => b.Arr(k)?.Count > 0).ToList(); var title = U.Dim("أطول فوز متتالي في " + Profiles.Month(_board.Str("month")), 15);
        if (ks.Count == 0) return Ui.Page("المتصدرين", U.Col(12, title, Ui.Body("ما فيه متصدرين للحين هذا الشهر")), back: true); var g = _boardGame is { } q && ks.Contains(q) ? q : ks[0]; var i = 0;
        return Ui.Page("المتصدرين", U.Col(12, title, Ui.Tabs("اللعبة", ks.Select(Games.Name).ToArray(), ks.IndexOf(g), x => _boardGame = ks[x]), U.Grid(2, 9).Add(b.Objs(g).Select(e =>
        {
            i++; var best = e.Int("best"); var m = Profiles.MedalOf(best); int c = e.Int("cups"), s = e.Int("silver"), z = e.Int("bronze"); var cups = new[] { c > 0 ? $"🏆{c}" : "", s > 0 ? $"🥈{s}" : "", z > 0 ? $"🥉{z}" : "" }.NotEmpty().Join(" "); var say = new[] { c > 0 ? $"{c} كأس" : "", s > 0 ? $"{s} فضية" : "", z > 0 ? $"{z} برونزية" : "" }.NotEmpty().Join(); var uid = e.Str("uid"); var name = e.Str("username");
            return (N?)U.Row(12, U.Txt(i.ToString(), 18, i <= 3 ? Th.Soft : Th.Dim, 700).With(t => { t.W = 30; t.Center = true; }), Ui.Avatar(uid, name, 38), U.Txt(name, 16, ProLooks.NameColor(uid), 700).With(t => t.Ellipsis = true).Fl(), m > 0 ? U.Txt(Profiles.MedalIcons[m], 20) : null, U.Col(0, U.Txt($"{best} فوز متتالي", 14, Th.Soft, 600), cups == "" ? null : U.Dim(cups, 13))).P(12, 8).Look(Th.Panel, Th.Edge(i <= 3 ? .55 : .16), 14).On(() => Profiles.Show(uid, name)).Say($"{i}، {name}، {best} فوز متتالي{(m > 0 ? "، ميدالية " + Profiles.MedalNames[m] : "")}{(say == "" ? "" : "، بطولات: " + say)}").Id($"{g}:{uid}");
        }))), back: true);
    }
    // ───── التنبيهات ─────
    static N NotesPage()
    {
        var b = U.Col(9); if (Notes.List.Count == 0) b.Add(Ui.Body("ما فيه تنبيهات. التنبيهات تنمسح بعد ٢٤ ساعة"));
        foreach (var n in Notes.List)
        {
            var inv = n.Kind == "invite" && n.Live; var open = n.Tour != "" && !(inv && !n.Pub); var ago = Notes.Ago(n.At); void Tour() => Nav.Go(Page.Tours, n.Tour);
            var t = U.Row(12, U.Txt(Notes.Icon(n.Kind), 24).Hide(), U.Col(3, U.Txt(n.Text, 16, null, 600), U.Dim(ago, 13)).Fl()).Say($"{n.Text}، {ago}").Fl(); if (open) t.On(Tour); else t.Focusable = true; t.Radius = 10;
            b.Add(U.Row(10, t, inv && n.Pub ? U.Small("صفحة البطولة", Tour, true) : null, inv && !n.Pub ? U.Small("انضم", () => Notes.Answer(n.Tour, true), true) : null, inv && !n.Pub ? U.Small("رفض", () => Notes.Answer(n.Tour, false)) : null).P(16, 12).Look(Th.Panel, Th.Edge(.18), 14).Id("n:" + n.Id));
        }
        return Ui.Page("التنبيهات", b);
    }
    // ───── العملات والباقة ─────
    static readonly string[] Pro = { "اللعب بدون عملات طول مدة الاشتراك", "طاولات وألوان وأشكال مميزة لكل الألعاب", "كشف المشاريع بلوحة كبيرة ثلاثية الأبعاد", "طاولة ثابتة باسمك وبكلمة مرور", "إعلان المشاريع يدوي، والقيد والقطع، والقيد الحر، وتحديد المشروع يدوي", "زر «ورق» متاح لك حتى لو مو دورك", "تشغيل وإيقاف المؤقت أثناء اللعب", "إهداء الباقة لأي لاعب" };
    static N Shop()
    {
        var p = Session.P; var until = p is { ProUntil: > 0 } ? DateTimeOffset.FromUnixTimeMilliseconds(p.ProUntil).ToOffset(TimeSpan.FromHours(3)).ToString("d/M/yyyy", System.Globalization.CultureInfo.InvariantCulture) : "";
        return Ui.Page("العملات والباقة", Ui.Form(U.Txt($"رصيدك الحالي: {(p?.Unlimited == true ? "لا محدود" : p?.Coins?.ToString() ?? "…")} 🪙", 19, Th.Soft, 700), U.Card(U.Head("👑 الباقة الاحترافية", 19), Session.IsPro ? U.Txt($"✓ مشترك في الباقة حتى {until}", 16, Th.Soft, 700) : U.Dim("كل مزايا مجلسك في اشتراك واحد")).Add(Pro.Select(f => (N?)U.Txt("✓ " + f, 15))),
            Ui.Body("شراء العملات والاشتراك من تطبيق مجلسك في الجوال بنفس حسابك، ويطلع هنا على طول."), Session.IsPro ? U.Btn("🎨 تخصيص المظهر", () => Nav.Go(Page.Look), gold: true) : null), back: true);
    }
}
