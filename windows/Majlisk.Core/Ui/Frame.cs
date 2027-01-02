namespace Majlisk;
/// <summary>هيكل البرنامج: القائمة الجانبية، والصفحة، والنوافذ فوقها، والاختصارات العامة</summary>
public static class Frame
{
    public static double W = 1366, H = 768; public static string Title = "مجلسك"; static string _gate = "";
    static readonly (Page p, string icon, string name)[] Menu = { (Page.Home, "🏠", "الرئيسية"), (Page.Friends, "👥", "الأصدقاء"), (Page.Tables, "🎴", "الطاولات"), (Page.Tours, "🏆", "البطولات"), (Page.Notes, "🔔", "التنبيهات"), (Page.Look, "🎨", "المظهر"), (Page.Settings, "⚙️", "الإعدادات") };
    public static void Start(bool shots)
    {
        Features.Init(); if (shots) return; Auth.Init(); Net.Init(); if (Auth.SignedIn) Session.Begin(); Sounds.AppOpen();
    }
    public static N Build()
    {
        Popups(); var g = Gates.Key(); if (g != _gate) { _gate = g; Nav.Serial++; }
        var dl = Nav.Dialogs; N page;
        if (g != "") page = Gates.Build(g);
        else if (Nav.Now == Page.Table && Nav.Conn != null) page = TablePage.Build(Nav.Conn);
        else page = U.Row(0, Side(), Pages.Build(Nav.Now).Fl().Id("page:" + Nav.Now + Nav.Arg)).With(n => n.Align = A.Stretch);
        Title = g != "" ? "مجلسك" : Nav.Now == Page.Table ? TablePage.Title : Pages.Title(Nav.Now) + " - مجلسك";
        var root = U.Stack(page.Id("main").With(n => n.Inert = dl.Count > 0)).Look(Th.Window).Sz(W, H);
        for (var i = 0; i < dl.Count; i++) { var d = dl[i].build(); d.Inert = i < dl.Count - 1; d.Keys ??= _ => false; root.Add(new N { Kind = K.Stack, Align = A.Center, Justify = A.Center, Z = 10 + i }.Look("#b0000000").Sz(W, H).Id("dlg:" + dl[i].key).Add(d)); }
        if (Toast.Text != "") root.Add(new N { Kind = K.Stack, Align = A.Center, Justify = A.Start, Z = 50, Hidden = true }.Id("toast").Add(U.Row(0, U.Txt(Toast.Text, 16, "#ffffff", 700).With(n => n.Center = true)).P(22, 11).Look("#f01b2530", Th.Gold, 16, 1.5).Mg(0, 74, 0, 0).With(n => { n.Self = A.Center; n.MaxW = 700; n.Pop = true; })));
        return root;
    }
    static N Side()
    {
        var p = Session.P; var off = !Net.Online; var c = U.Col(5).P(12, 16).Look(Th.Side, Th.Edge(.18)).Sz(232, null);
        var name = p?.Username is { Length: > 0 } u ? u : "مجلسك"; var coins = p?.Unlimited == true ? "∞" : p?.Coins?.ToString() ?? "…";
        c.Add(U.Row(10, Ui.Avatar(Auth.Uid, name, 46), U.Col(0, U.Txt(name, 16, null, 700).With(n => n.Ellipsis = true), Session.IsPro ? U.Txt("👑 عضو ذهبي", 12, Th.Soft, 600) : null).Fl()).P(4, 4).On(() => Nav.Go(Page.Profile)).Say(name + (Session.IsPro ? "، عضو ذهبي" : "") + "، حسابي").With(n => n.Radius = 12));
        c.Add(U.Row(6, U.Txt("🪙 " + coins, 15, Th.Soft, 700).Fl(), off ? null : U.Txt("＋", 15, Th.Soft, 700)).P(12, 7).Look("#40000000", null, 12).Mg(0, 7, 0, 9).On(off ? null : () => Nav.Go(Page.Shop)).Say(p?.Unlimited == true ? "رصيدك عملات لا محدودة، حساب المطوّر" : p?.Coins == null ? "الرصيد غير متاح بعد" : $"رصيدك {coins} عملة، الحصول على عملات").With(n => { n.Click ??= () => { }; n.Role = Role.Button; n.Enabled = !off; }));
        for (var i = 0; i < Menu.Length; i++)
        {
            var (pg, icon, label) = Menu[i]; var on = Nav.Now == pg; var net = off && pg is Page.Friends or Page.Tables or Page.Tours or Page.Notes && off; var badge = pg == Page.Friends ? Hub.FriendsOnline ?? 0 : pg == Page.Notes ? Notes.Unread : 0; var req = pg == Page.Friends ? Hub.Requests.Count : 0;
            var n = U.Row(10, U.Txt(icon, 18).Hide(), U.Txt(label, 15, on ? Th.Soft : Th.Text, 600).Fl(), badge > 0 ? U.Pill(badge > 99 ? "99+" : badge.ToString(), pg == Page.Notes ? "#c0392b" : Th.Gold, pg == Page.Notes ? "#ffffff" : Th.Ink).Hide() : null, U.Kbd("Ctrl " + (i + 1))).P(12, 0).Look(on ? Th.Edge(.15) : null, on ? Th.Gold : null, 13).Sz(null, 46).Id("nav" + i);
            n.Click = () => Nav.Go(pg); n.Role = Role.Tab; n.Selected = on; n.Enabled = !net; if (net) n.Opacity = .45; n.Help = "كنترول " + (i + 1);
            n.Name = label + (pg == Page.Friends && badge > 0 ? "، " + (badge == 1 ? "متصل واحد" : badge + " متصلين") : pg == Page.Notes && badge > 0 ? $"، {badge} جديدة" : "") + (req > 0 ? $"، {req} طلبات صداقة" : "") + (net ? "، " + Ui.NeedsNet : ""); c.Add(n);
        }
        c.Add(U.Space()); if (off) c.Add(U.Dim("بدون نت: تلعب مع الروبوتات", 13));
        else { var t = Online.Count is { } k ? $"المتصلون {k}" : "المتصلون …"; c.Add(U.Row(8, U.Draw(10, 10, P.Circle(5, 5, 4.5, Th.OnlineDot)), U.Txt(t, 14, Th.Dim, 600)).P(12, 9).On(() => Nav.Go(Page.Online)).Say(Online.Count is { } z ? $"المتصلون الآن {z}" : "المتصلون، جارٍ التحميل").With(n => n.Radius = 12)); }
        return c.Id("side");
    }
    // ───── نوافذ تطلع لحالها: دعوة، إعلان، بطولة ─────
    static void Popups()
    {
        var want = new Dictionary<string, Func<N>>(); var ok = Gates.Key() == "";
        if (ok)
        {
            Hub.Invites.RemoveAll(i => i.Until < App.Now);
            foreach (var i in Hub.Invites.Where(i => i.Table != Nav.Conn?.Id)) want["auto:inv:" + i.Table] = () => Invite(i);
            if (Announce.Current is { } a) want["auto:ann" + a.id] = () => Auto("📢 إعلان", a.text, ("حسناً", Announce.Seen));
            if (Tours.OpenNotice is { } o) want["auto:topen" + o.id] = () => Auto("🏆 بطولة جديدة", o.text, ("صفحة البطولة", () => { Tours.OpenNotice = null; if (Nav.Now != Page.Table) Nav.Go(Page.Tours, o.id); }), ("بعدين", () => { Tours.OpenNotice = null; App.Draw(); }));
            if (Notes.TourInvite is { } t) want["auto:tinv" + t.id] = () => Auto("🏆 دعوة لبطولة", t.text, ("قبول", () => { Notes.TourInvite = null; Notes.Answer(t.id, true); }), ("رفض", () => { Notes.TourInvite = null; Notes.Answer(t.id, false); }), ("بعدين", () => { Notes.TourInvite = null; App.Draw(); }));
            if (Tours.PartnerReq is { } r) want["auto:partner" + r.from] = () => Auto("🤝 طلب شراكة", r.text, ("موافق", () => Partner(r.id, r.from, true)), ("رفض", () => Partner(r.id, r.from, false)));
            if (Tours.PickFor is { } p) want["auto:pick" + p.id] = () => TourPages.Partner(p.id, p.again);
            if (Nav.Conn is { JoinRequest: { } q } c) want["auto:join" + q.uid] = () => Auto("طلب انضمام", $"{q.name} يطلب الانضمام للطاولة", ("قبول", () => Answer(c, q.uid, "accept")), ("رفض", () => Answer(c, q.uid, "reject")));
        }
        var ds = Nav.Dialogs; for (var i = ds.Count - 1; i >= 0; i--) if (ds[i].key.StartsWith("auto:") && !want.ContainsKey(ds[i].key)) { ds.RemoveAt(i); Nav.Serial++; }
        foreach (var (k, f) in want) if (ds.All(d => d.key != k)) { ds.Add((k, f, () => Dismiss(k))); Nav.Serial++; }
        if (!ok && ds.Count > 0 && Gates.Key() is not "auth") { ds.Clear(); Nav.Serial++; }
    }
    /// <summary>انقفلت بـEsc: نفس «بعدين»</summary>
    static void Dismiss(string k)
    {
        if (k.StartsWith("auto:inv:")) Hub.DropInvite(k[9..]); else if (k.StartsWith("auto:ann")) Announce.Seen(); else if (k.StartsWith("auto:topen")) Tours.OpenNotice = null; else if (k.StartsWith("auto:tinv")) Notes.TourInvite = null; else if (k.StartsWith("auto:partner")) Tours.PartnerReq = null; else if (k.StartsWith("auto:pick")) Tours.PickFor = null;
        else if (k.StartsWith("auto:join") && Nav.Conn is { JoinRequest: { } q } c) Answer(c, q.uid, "reject");
    }
    static void Answer(TableConn c, string uid, string a) { c.JoinRequest = null; c.Send("joinAnswer", ("uid", uid), ("answer", a), ("accept", a == "accept")); App.Draw(); }
    static void Partner(string id, string from, bool ok) { Tours.PartnerReq = null; App.Draw(); App.Run(() => Ui.Try(async () => { var r = await Tours.Act("pick-answer", id, ("from", from), ("ok", ok)); if (!ok) return; Say.Now("صرتوا فريق"); if (r.StrN("wait") is { } w) App.Post(() => Tours.GoRoom(w)); }, Tours.Error)); }
    /// <summary>التركيز على النص أول، فلو كنت تكتب وضغطت إنتر ما يقبل بالغلط</summary>
    public static N Auto(string title, string text, params (string t, Action go)[] b) => Ui.Dlg(title, new N?[] { Ui.Body(text).With(n => { n.Focusable = true; n.Default = true; }), U.Row(12).Add(b.Select((x, i) => (N?)U.Btn(x.t, x.go, gold: i == 0).Fl())) }, 520);
    static N Invite(TableInvite i) => Auto("📨 دعوة لطاولة", i.Game != "" ? $"{i.From} دعاك لطاولة {i.Game}" : $"{i.From} يدعوك لطاولته", (i.Watch ? "تفرج" : "قبول", () => Reply(i, true)), ("رفض", () => Reply(i, false)));
    static void Reply(TableInvite i, bool ok)
    {
        Hub.DropInvite(i.Table); App.Run(() => Ui.Try(async () => { var r = await Api.Post("/invites/respond", ("tableId", i.Table), ("accept", ok)); if (!ok) return; if (Nav.Conn is { } c && c.Id != i.Table) c.Send("leave"); App.Post(() => Nav.Open(i.Table)); }, e => Games.Error(e, "تعذّر الانضمام")));
    }
    // ───── الاختصارات العامة ─────
    public static bool Keys(Key k)
    {
        if (Gates.Key() != "") return false; if (k.Name == "Esc") { Nav.Back(); return true; } if (Nav.Dialogs.Count > 0) return false;
        if (k.Ctrl && !k.Shift && k.Name.Length == 1 && k.Name[0] is >= '1' and <= '7') { var (p, _, _) = Menu[k.Name[0] - '1']; if (Nav.Now == Page.Table) { TablePage.AskLeave(() => Nav.Go(p)); return true; } if (!Net.Online && p is Page.Friends or Page.Tables or Page.Tours or Page.Notes && !Net.Online) { Say.Now(Ui.NeedsNet); return true; } Nav.Go(p); return true; }
        if (Nav.Now == Page.Table) return TablePage.Keys(k); if (k.Ctrl) return false;
        if (k.Name == "Q" && Nav.Now == Page.Home) { Nav.Go(Page.Quick); return true; } if (k.Name == "F1") { HowTo.Open("guide"); return true; }
        if (k.Name == "F5" && Nav.Now is Page.Friends or Page.Online or Page.Tours or Page.Notes && k.Name == "F5") { Pages.Enter(Nav.Now, Nav.Arg); Say.Now("تحدّثت القائمة"); return true; } return false;
    }
}
