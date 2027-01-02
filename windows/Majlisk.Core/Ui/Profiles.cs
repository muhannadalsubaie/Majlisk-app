using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>الملف الشخصي (لك ولغيرك) والحظر</summary>
public static class Profiles
{
    public static readonly string[] MedalIcons = { "", "🥉", "🥈", "🥇", "👑" }, MedalNames = { "", "برونزية", "فضية", "ذهبية", "بطل الشهر" };
    static readonly string[] Months = { "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر" };
    public static string Month(string m) => m.Length < 7 ? m : $"{Months[Math.Clamp(int.TryParse(m.AsSpan(5, 2), out var i) ? i - 1 : 0, 0, 11)]} {m[..4]}";
    public static int MedalOf(int best) => (best >= 3 ? 1 : 0) + (best >= 5 ? 1 : 0) + (best >= 10 ? 1 : 0);
    static JsonObject? _p; static bool _bad; static int _tab, _n; static string? _uid, _name;
    public static void Load(string? uid, string? name) { _uid = uid; _name = name; var n = ++_n; _bad = false; App.Run(async () => { try { var p = await Api.Post("/profile/view", ("uid", uid), ("username", name)); App.Post(() => { if (n == _n) { _p = p; App.Draw(); } }); } catch { App.Post(() => { if (n == _n) { _bad = true; App.Draw(); } }); } }); }
    static void Reload() => Load(_uid, _name);
    public static void Demo(JsonObject p) => _p = p;
    public static void Show(string? uid, string? name = null)
    {
        if (uid != null && (uid.StartsWith("bot") || uid.StartsWith("local")) || string.IsNullOrEmpty(uid) && string.IsNullOrEmpty(name)) return; if (Ui.Offline) { Say.Now(Ui.NeedsNet); return; }
        _p = null; _tab = 0; Load(uid, name); Nav.Dialog("profile", () => Ui.Dlg(_p.Str("username", name ?? "الملف الشخصي"), new[] { Body() }, 720), () => { if (Nav.Now == Page.Profile) { _p = null; Load(Auth.Uid, null); } });
    }
    static void Act(Func<Task> f, string done) => Ui.Do(f, done, Social.Error, Reload);
    static bool Dev => Session.P is { } p && (p.Dev || p.Unlimited);
    static N Cell(string v, string l) => U.Col(0, U.Txt(v, 19, Th.Soft, 700).With(n => n.Center = true), U.Dim(l, 13).With(n => n.Center = true)).Fl();
    public static N Body()
    {
        var p = _p; if (p == null) return Ui.Body(_bad ? "تعذّر فتح الملف، حاول مرة ثانية" : "جارٍ التحميل…"); var uid = p.Str("uid"); var name = p.Str("username"); var self = p.Bool("self");
        var medals = p.Objs("medals"); var mm = medals.Where(m => m.Str("m") == p.Str("month") && m.Int("v") is >= 1 and <= 3).OrderByDescending(m => m.Int("v")).ToList(); var ms = mm.Select(m => $"ميدالية {MedalNames[m.Int("v")]} في {Games.Name(m.Str("k"))}").Join();
        var b = U.Col(14, U.Row(18, Ui.Avatar(uid, name, 92), U.Col(5, U.Row(8, U.Txt(name, 24, ProLooks.NameColor(uid), 700), mm.Count > 0 ? U.Txt(string.Concat(mm.Select(m => MedalIcons[m.Int("v")])), 20) : null).With(n => { n.Name = ms == "" ? name : $"{name}، {ms}"; n.Focusable = true; }), p.Str("bio") != "" ? U.Txt(p.Str("bio"), 16) : self ? U.Dim("ما كتبت نبذة عنك، اضغط تعديل") : null).Fl()));
        if (self) b.Add(U.Wrap(8, U.Small("✏️ تعديل الملف الشخصي", Edit, true, "تعديل الملف الشخصي"), U.Small("🚪 تسجيل الخروج", () => Ui.Ask("تسجيل الخروج", "تبغى تسجل خروجك من هذا الجهاز؟", "تسجيل الخروج", Auth.SignedOut), say: "تسجيل الخروج"), U.Small("⚠️ حذف الحساب", Delete, say: "حذف الحساب")));
        else
        {
            var friend = p.Bool("friend"); var c = Nav.Conn;
            b.Add(U.Wrap(8, c is { Local: false, View: { } v } && friend && v.Quick == null ? U.Small("دعوة للطاولة", () => Act(() => Api.Post($"/tables/{c.Id}/inviteFriend", ("uid", uid)), $"انرسلت الدعوة لـ{name}"), true) : null,
                friend ? U.Small("إلغاء الصداقة", () => Ui.Ask("إلغاء الصداقة", $"تبغى تشيل {name} من أصدقائك؟", "إلغاء الصداقة", () => Act(() => Api.Post("/friends/remove", ("uid", uid)), $"انشال {name} من أصدقائك"))) : p.Bool("sent") ? U.Small("إلغاء طلب الصداقة", () => Act(() => Api.Post("/friends/cancel", ("uid", uid)), "انلغى الطلب")) : U.Small("إضافة صديق", () => Act(() => Api.Post("/friends/request", ("username", name)), "انرسل طلب الصداقة"), true),
                p.Bool("banned") ? U.Small("إلغاء الحظر", () => Act(() => Api.Post("/bans/remove", ("uid", uid)), "انلغى الحظر")) : U.Small("حظر", () => Ui.Ask("حظر", $"تبغى تحظر {name} من طاولاتك؟", "حظر", () => Act(() => Api.Post("/bans/add", ("uid", uid)), $"انحظر {name} من طاولاتك"))),
                Mutes.All.ContainsKey(uid) ? U.Small("إلغاء الكتم", () => Mutes.Set(uid, name, false)) : U.Small("كتم", () => { Mutes.Set(uid, name, true); Say.Now($"كتمت {name} عندك"); }), U.Small("بلاغ", () => Report(uid, name)), Dev ? U.Small("⛔ حظر المطوّر", () => DevBan(name, "uid", uid)) : null));
        }
        b.Add(Ui.Tabs("الملف", new[] { "إحصائيات الشهر", "الميداليات", "الكؤوس" }, _tab, i => _tab = i));
        if (_tab == 0)
        {
            var st = p.Obj("stats"); var l = (st ?? new()).Select(x => (k: x.Key, o: x.Value)).OrderByDescending(x => x.o.Int("p")).ToList(); b.Add(U.Txt(Month(p.Str("month")), 16, Th.Soft, 700)); if (l.Count == 0) b.Add(Ui.Body("ما لعب مباريات أونلاين هذا الشهر"));
            b.Add(U.Grid(2, 12).Add(l.Select(x => { int w = x.o.Int("w"), lo = x.o.Int("l"), best = x.o.Int("best"), m = MedalOf(best), d = x.o.Int("d"), pl = x.o.Int("p"), cur = x.o.Int("cur"); var pct = w + lo > 0 ? $"{(w * 100 + (w + lo) / 2) / (w + lo)}٪" : "-"; var g = Games.Name(x.k); return (N?)U.Card(U.Row(6, U.Txt(g, 17, Th.Gold, 700).Fl(), m > 0 ? U.Txt(MedalIcons[m], 20) : null), U.Row(4, Cell(pl.ToString(), "مباراة"), Cell(w.ToString(), "فوز"), Cell(lo.ToString(), "خسارة")), U.Row(4, Cell(pct, "نسبة الفوز"), Cell(best.ToString(), "أطول فوز متتالي"), Cell(cur.ToString(), "متتالي الحين")), d > 0 ? U.Row(4, Cell(d.ToString(), "تعادل")) : null).With(n => { n.Focusable = true; n.Name = $"{g}{(m > 0 ? "، ميدالية " + MedalNames[m] : "")}: {pl} مباراة، {w} فوز، {lo} خسارة، نسبة الفوز {pct}، أطول فوز متتالي {best}، متتالي الحين {cur}{(d > 0 ? $"، {d} تعادل" : "")}"; }); })));
        }
        else if (_tab == 1)
        {
            if (medals.Count == 0) b.Add(Ui.Body("ما عنده ميداليات للحين")); foreach (var m in medals) { var v = Math.Clamp(m.Int("v"), 0, 4); var t = $"{Month(m.Str("m"))}، {Games.Name(m.Str("k"))}"; var n = v == 4 && m.Int("n") > 0 ? $" ({m.Int("n")})" : ""; b.Add(U.Row(10, U.Txt(t, 16, null, 600).Fl(), U.Txt($"{MedalIcons[v]} {MedalNames[v]}{n}", 16, Th.Soft, 700)).P(14, 10).Look(Th.Panel, Th.Edge(.18), 12).With(x => { x.Focusable = true; x.Name = $"{t}، {MedalNames[v]}{n}"; })); }
        }
        else
        {
            var l = p.Objs("trophies"); if (l.Count == 0) b.Add(Ui.Body("ما عنده كؤوس للحين"));
            foreach (var t in l)
            {
                var n = t.Str("name"); var who = t.Str("partner"); var title = t.Str("t") switch { "cup" => $"🏆🥇 بطل {n}: الكأس والميدالية الذهبية", "silver" => $"🥈 المركز الثاني في {n}: الميدالية الفضية", "bronze" => $"🥉 المركز الثالث في {n}: الميدالية البرونزية", _ => $"🥇 المركز الثاني في {n}" };
                var sub = new[] { Games.Name(t.Str("kind")), who != "" ? "مع " + who : "", $"{t.Int("teams")} {(who != "" ? "فريق" : "لاعب")}", DateTimeOffset.FromUnixTimeMilliseconds(t.Long("at")).ToOffset(TimeSpan.FromHours(3)).ToString("d MMMM yyyy", I18n.Culture) }.NotEmpty().Join();
                b.Add(U.Col(3, U.Txt(title, 16, Th.Soft, 700), U.Dim(sub)).P(14, 10).Look(Th.Panel, Th.Edge(.3), 12).With(x => { x.Focusable = true; x.Name = $"{title}، {sub}"; }));
            }
        }
        return b;
    }
    public static void Report(string uid, string name)
    {
        var t = ""; Nav.Dialog("report", () => Ui.Dlg($"بلاغ على {name}", new N?[] { U.Input("rep", "وش صار؟", t, v => { t = v; App.Draw(); }).With(n => { n.Multi = true; n.H = 130; n.Default = true; }), U.Btn("إرسال البلاغ", () => { Nav.Close("report"); Ui.Do(() => Api.Post("/support/create", ("kind", "complaint"), ("text", t.Trim()), ("target", uid)), "وصل بلاغك، وراح يوصلك الرد في المساعدة والدعم", SupportPage.Err); }, gold: true, on: t.Trim() != "") }, 480));
    }
    static void Delete() => Ui.Ask("حذف الحساب", "سيتم حذف حسابك نهائياً: اسم المستخدم، والعملات، وقائمة الأصدقاء، وبيانات الدخول. لا يمكن التراجع عن هذا الإجراء.", "حذف نهائياً", () => { Say.Now("جارٍ حذف الحساب…"); Ui.Do(async () => { await Api.Post("/me/delete"); App.Post(Auth.SignedOut); }, "تم حذف حسابك نهائياً", _ => "تعذّر حذف الحساب الآن، حاول مرة أخرى"); });
    // ───── تعديل ملفي ─────
    static void Edit()
    {
        var p = _p; if (p == null) return; var uid = p.Str("uid"); var bio = p.Str("bio"); var gender = p.Str("gender"); var err = ""; long next = -1; (string? f, int c) look = (p.Obj("look").StrN("f"), p.Obj("look").Int("c")); var frames = p.Strs("frames"); App.Run(async () => { var r = await Api.Post("/profile/rename", ("check", true)); App.Post(() => { next = r.Long("nextAt"); App.Draw(); }); });
        void Look((string? f, int c) n) => Ui.Do(async () => { var o = new JsonObject(); if (n.f != null) o["f"] = n.f; if (n.c is >= 1 and <= 7) o["c"] = n.c; await Api.Post("/profile/look", o); App.Post(() => { look = n; ProLooks.Map[uid] = n; }); }, "انحفظ", _ => "تعذّر الحفظ، حاول مرة ثانية");
        Nav.Dialog("edit", () =>
        {
            var wait = next - App.Now; var can = next >= 0 && wait <= 0; var g = new List<N?> { U.Row(16, Ui.Avatar(uid, p.Str("username"), 76), U.Wrap(8, U.Small("📷 تغيير الصورة", Photo, true, "تغيير الصورة"), U.Small("🗑️ حذف الصورة", () => Ui.Do(() => Api.Post("/profile/avatar", ("remove", true)), "تم حذف صورتك", _ => "تعذّر حذف الصورة", () => Pics.Bump(uid)), say: "حذف الصورة"), U.Small("✏️ تغيير اسم المستخدم", () => Rename(t => next = t), say: "تغيير اسم المستخدم", on: can)).Fl()), U.Dim(wait > 0 ? $"تغيير الاسم: تقدر بعد {wait / 86_400_000 + 1} يوم" : "تغيير الاسم مرة كل ستة أشهر") };
            g.Add(U.Txt("شكلي (للمشتركين)", 17, Th.Gold, 700)); if (!Session.IsPro) g.Add(Ui.Note("إطار الصورة ولون الاسم للمشتركين في مجلسك برو."));
            else
            {
                g.Add(U.Choice("إطار الصورة", ProLooks.Frames.Select(f => (frames.Contains(f.id) ? f.name : f.name + " 🔒", look.f == f.id, (Action)(() => { if (frames.Contains(f.id)) Look((f.id, look.c)); else Say.Now("مقفل. الإطار تفتحه الميداليات: برونزية، فضية، ذهبية. والتاج لبطل بطولة."); }))).Prepend(("بدون", look.f == null, () => Look((null, look.c))))));
                g.Add(U.Choice("لون الاسم", ProLooks.ColorNames.Select((n, i) => (n, look.c == i + 1, (Action)(() => Look((look.f, i + 1))))).Prepend(("أبيض", look.c == 0, () => Look((look.f, 0)))))); g.Add(Ui.Note("الإطار تفتحه الميداليات: برونزية، فضية، ذهبية. والتاج لبطل بطولة."));
            }
            g.Add(U.Choice("الجنس", new[] { ("ذكر", "m"), ("أنثى", "f") }.Select(x => (x.Item1, gender == x.Item2, (Action)(() => Ui.Do(() => Api.Post("/profile/gender", ("gender", x.Item2)), "انحفظ", _ => "تعذّر الحفظ، حاول مرة ثانية", () => gender = x.Item2)))))); g.Add(Ui.Note("يحدد أسماء الروبوتات اللي تضيفها في طاولتك. ما يطلع لأحد في ملفك."));
            g.Add(U.Input("bio", "اكتب نبذة عنك (150 حرف)", bio, v => { bio = v; err = ""; App.Draw(); }, max: 150).With(n => { n.Multi = true; n.H = 96; })); g.Add(U.Dim($"{bio.Length} من 150", 13)); if (err != "") g.Add(Ui.Err(err));
            g.Add(U.Btn("حفظ النبذة", () => App.Run(async () => { try { await Api.Post("/profile/bio", ("bio", bio.Trim())); Say.Now("انحفظت النبذة"); App.Post(() => { Nav.Close("edit"); Reload(); }); } catch (Exception e) { App.Post(() => { err = (e as ApiError)?.Code == "bad-word" ? "النبذة فيها كلمة غير مسموحة" : "تعذّر الحفظ، حاول مرة ثانية"; Say.Now(err); App.Draw(); }); } }), gold: true)); return Ui.Dlg("تعديل الملف الشخصي", g, 640);
        }, Reload);
        void Photo() { var b = App.P.PickImage(192, true); if (b == null) return; Ui.Do(() => Api.Post("/profile/avatar", ("image", Convert.ToBase64String(b))), "تم تغيير صورتك", _ => "تعذّر رفع الصورة، حاول مرة أخرى", () => Pics.Bump(uid)); }
    }
    static void Rename(Action<long> done)
    {
        Gates.NameReset(); var err = ""; var busy = false; var cur = Session.P?.Username ?? "";
        void Go()
        {
            var n = Gates.NameValue; if (Usernames.Validate(n) is { } bad) { err = Usernames.Errors[bad]; Say.Now(err); App.Draw(); return; } if (busy) return; busy = true;
            App.Run(async () => { try { var r = await Api.Post("/profile/rename", ("username", n)); Say.Now($"تم تغيير اسمك إلى {r.Str("username", n)}"); App.Post(() => { done(r.Long("nextAt")); Nav.Close("rename"); Reload(); }); } catch (Exception e) { App.Post(() => { var c = (e as ApiError)?.Code ?? ""; err = c == "too-soon" ? "ما تقدر تغيّر اسمك الحين، مرة كل ستة أشهر" : c == "same" ? "هذا اسمك الحالي" : Usernames.Errors.GetValueOrDefault(c) ?? "حدث خطأ، حاول مرة أخرى"; Say.Now(err); busy = false; App.Draw(); }); } });
        }
        Nav.Dialog("rename", () => Ui.Dlg("تغيير اسم المستخدم", new N?[] { Ui.Body($"اسمك الحالي: {cur}. بعد التغيير ما تقدر تغيّره مرة ثانية إلا بعد ستة أشهر، واسمك القديم يقدر ياخذه أي أحد.") }.Concat(Gates.NameField(Go)).Append(err == "" ? null : Ui.Err(err)).Append(U.Btn("تأكيد التغيير", Go, gold: true, on: !busy)), 500));
    }
    // ───── حظر المطور ─────
    static readonly (string k, string n)[] BanTypes = { ("chat", "الدردشة الكتابية"), ("voice", "المحادثة الصوتية"), ("qaid", "تسجيل القيد") }; static readonly (int d, string n)[] BanDays = { (1, "يوم"), (7, "أسبوع"), (30, "شهر"), (0, "دائم") };
    public static void DevBan(string name, string key, string val)
    {
        JsonObject? st = null; var types = new HashSet<string>(); var days = 1; App.Run(async () => { JsonObject o; try { o = (await Api.Post("/support/ban-status", (key, val))).Obj("ban") ?? new(); } catch { o = new(); } App.Post(() => { st = o; App.Draw(); }); });
        void Call(string path, string done, params (string, object?)[] p) => Ui.Do(async () => { var r = (await Api.Post(path, p)).Obj("ban") ?? new(); App.Post(() => st = r); }, done, _ => "تعذّر، حاول مرة ثانية");
        Nav.Dialog("devban", () => { var cur = BanTypes.Where(t => st.Has(t.k)).Select(t => $"{t.n} {(st.Long(t.k) == 0 ? "(دائم)" : $"(لين {SupportPage.Time(st.Long(t.k))})")}").ToList(); return Ui.Dlg($"⛔ حظر {name}", new N?[] { Ui.Body(st == null ? "جارٍ التحميل…" : cur.Count == 0 ? "مو محظور" : "محظور من: " + cur.Join()), U.Txt("وش تمنع؟", 16, Th.Soft, 600) }.Concat(BanTypes.Select(t => (N?)U.Toggle(t.n, types.Contains(t.k), v => { if (v) types.Add(t.k); else types.Remove(t.k); App.Draw(); }))).Append(U.Choice("المدة", BanDays.Select(d => (d.n, days == d.d, (Action)(() => { days = d.d; App.Draw(); }))))).Append(U.Btn("حظر", () => Call("/support/ban", "تم الحظر", (key, val), ("types", types.ToList()), ("days", days)), danger: true, on: types.Count > 0)).Append(cur.Count > 0 ? U.Btn("فك الحظر", () => Call("/support/unban", "تم فك الحظر", (key, val))) : null), 500); });
    }
}
public static partial class Pages { static N Profile() => Ui.Page("حسابي", U.Col(0, Profiles.Body()).With(n => { n.MaxW = 860; }), back: true); }
