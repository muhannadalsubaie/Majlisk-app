using System.Text.Json.Nodes;
namespace Majlisk;

public record Friend(string Uid, string Name, bool Online, string? Table, bool TablePrivate, string Game, string Tour);
public record TableInvite(string Table, string FromUid, string From, string Game, bool Watch, long Until);
public record OnlinePlayer(string Uid, string Name, bool Me, string? Table, bool TablePrivate, string Game);

public static class Social
{
    const long InviteMs = 600_000;
    public static List<Friend> Friends(JsonNode? o, string k) => o.Objs(k).Select(x => new Friend(x.Str("uid"), x.Str("username"), x.Bool("online"), x.StrN("tableId"), x.Bool("tablePrivate"), x.Has("tableKind") ? Games.Name(x.Str("tableKind")) : "", x.Str("tableTour"))).ToList();
    public static List<TableInvite> Invites(JsonNode? o) => o.Objs("invites").Select(x => { var now = App.Now; var at = x.Long("at"); return new TableInvite(x.Str("tableId"), x.Str("fromUid"), x.Str("fromName"), x.Str("game"), x.Bool("watch"), (now - at is >= 0 and < InviteMs ? at : now) + InviteMs); }).ToList();
    public static async Task<List<Friend>> List() { var r = await Api.Post("/friends/list"); var f = Friends(r, "friends"); App.Post(() => { Hub.Friends = f; Hub.Requests = Friends(r, "requests"); Hub.Invites = Invites(r); Hub.FriendsOnline = f.Count(x => x.Online); App.Draw(); }); return f; }
    static readonly Dictionary<string, string> Errors = new()
    {
        ["user-not-found"] = "لا يوجد لاعب بهذا الاسم", ["self"] = "هذا اسمك أنت", ["already-friends"] = "أنتما صديقان بالفعل", ["not-friends"] = "هذا اللاعب ليس في قائمة أصدقائك",
        ["offline"] = "صديقك غير متصل وما فعّل إشعارات التطبيق", ["no-invite"] = "انتهت صلاحية الدعوة", ["invite-wait"] = "أرسلت له دعوة قبل شوي. تقدر ترسل له دعوة ثانية بعد ١٠ دقائق من الأولى",
        ["invites-off"] = "هذا الحساب ما يستقبل دعوات", ["requests-off"] = "هذا الحساب ما يستقبل طلبات صداقة", ["not-enough-coins"] = "رصيدك من العملات لا يكفي", ["not-owner"] = "الدعوة لمالك الطاولة فقط",
        ["table-full"] = "الطاولة ممتلئة", ["not-found"] = "الطاولة لم تعد موجودة", ["no-username"] = "اختر اسم مستخدم أولاً", ["request-blocked"] = "ما تقدر ترسل له طلب صداقة الحين، جرّب بكرة", ["busy"] = "لحظة، جرّب مرة ثانية",
    };
    public static string Error(Exception e) => Errors.GetValueOrDefault((e as ApiError)?.Code ?? "") ?? "حدث خطأ، حاول مرة أخرى";
    public static void Request(string name, Action? done = null) => App.Run(async () =>
    {
        try { var now = (await Api.Post("/friends/request", ("username", name))).Bool("friends"); Say.It(now ? $"أصبح {name} صديقك" : $"أُرسل طلب صداقة إلى {name}"); App.Post(() => { done?.Invoke(); App.Draw(); }); }
        catch (Exception e) { Say.It(Error(e)); Toast.Show(Error(e)); }
    });
    public static void Respond(string uid, string name, bool ok) => App.Run(async () =>
    {
        try { await Api.Post("/friends/respond", ("uid", uid), ("accept", ok)); Say.It(ok ? $"أصبح {name} صديقك" : "رفضت الطلب"); await List(); }
        catch (Exception e) { Say.It(Error(e)); }
    });
}

/// <summary>سطر يطلع فوق الشاشة شوي ويختفي (قارئ الشاشة يقراه من مكانه)</summary>
public static class Toast
{
    public static string Text = ""; static IDisposable? _t;
    public static void Show(string s, double ms = 3500) => App.Post(() => { Text = s; _t?.Dispose(); _t = App.After(ms, () => { Text = ""; App.Draw(); }); App.Draw(); });
}

/// <summary>مركز اللاعب: متصل لأصدقائك، والدعوات والطلبات فوراً. والحساب يكون مفتوح في جهاز واحد</summary>
public static class Hub
{
    public static List<Friend> Friends = new(), Requests = new(); public static List<TableInvite> Invites = new(); public static int? FriendsOnline;
    public static int PresenceBump; public static bool Locked { get; private set; }
    static Ws? _ws; static bool _on; static int _gen;
    public static void Start() { if (_on) return; _on = true; Online.Start(); var g = ++_gen; App.Run(() => Loop(g)); }
    public static void Stop() { _on = false; _gen++; Online.Stop(); _ws?.Close(); _ws = null; Friends = new(); Requests = new(); Invites = new(); FriendsOnline = null; App.Draw(); }
    public static void ClearLock() => Locked = false;
    static async Task<bool> Current() { try { return (await Api.Post("/profile/device-status", ("device", Prefs.DeviceId))).Bool("current", true); } catch { return true; } }
    public static void TakeOver() => App.Run(async () =>
    {
        try { await Api.Post("/profile/claim-device", ("device", Prefs.DeviceId)); } catch { Say.It("حدث خطأ، حاول مرة أخرى"); return; }
        App.Post(() => { Prefs.ClaimedUid = Auth.Uid; Locked = false; Session.Changed(); });
    });
    static void Lock() { if (Locked) return; Locked = true; Stop(); Voice.Leave(true); Nav.Reset(); Session.Changed(); Say.It("حسابك انفتح في جهاز ثاني. افتح التطبيق هنا متى ما بغيت ترجع له"); }
    static async Task Loop(int g)
    {
        var retry = 0;
        while (g == _gen)
        {
            string token; try { token = await Auth.Token(); } catch { await Task.Delay(3000); continue; }
            if (Auth.Uid is { } uid && Prefs.ClaimedUid != uid)
            {
                try { await Api.Post("/profile/claim-device", ("device", Prefs.DeviceId)); App.Post(() => Prefs.ClaimedUid = uid); } catch { await Task.Delay(3000); continue; }
            }
            else if (!await Current()) { App.Post(Lock); return; }
            if (g != _gen) return;
            using var ws = _ws = new Ws();
            using var beat = new Timer(_ => ws.Send("ping"), null, 15_000, 15_000);
            await ws.Run("/me/ws", token, "&counts=1&device=" + Prefs.DeviceId + "&hw=w-" + Uri.EscapeDataString(App.P.DeviceHardwareId), () => { retry = 0; Announce.Refresh(); }, Got);
            retry = Math.Min(retry + 1, 6);
            await Task.Delay(1500 * retry);
        }
    }
    static void Got(string text)
    {
        if (text == "pong" || J.Parse(text) is not { } m) return;
        switch (m.Str("type"))
        {
            case "state": Friends = Social.Friends(m, "friends"); Requests = Social.Friends(m, "requests"); Invites = Social.Invites(m); break;
            case "presence": PresenceBump++; break;
            case "friendsOnline": FriendsOnline = m.Int("n"); break;
            case "loggedOut": App.Run(async () => { if (!await Current()) App.Post(Lock); }); break;
            case "notice": Sounds.Notify(); Say.It(m.Str("text")); Toast.Show(m.Str("text")); Tours.Bump++; break;
            case "tour": Tours.Bump++; break;
            case "tourWatch":
                Tours.Bump++; Tours.DoneAt = App.Now;
                if (m.StrN("table") is { } tb) { Tours.TableTour[tb] = m.Str("id"); Tours.GoRoomLater(tb, m.Str("from")); } else Tours.GoWatchLater(m.Str("id"));
                break;
            case "tourPartner": { Sounds.InviteIn(); Tours.Bump++; var g = m.Str("game"); var t = $"{m.Str("fromName")} يبغاك شريكه في «{m.Str("name")}»{(g == "" ? "" : $" ({g})")}"; Say.It(t); Tours.PartnerReq = (m.Str("id"), m.Str("from"), t); App.P.Notify("طلب شراكة", t); break; }
            case "tourPartnerNo": Sounds.Notify(); Tours.Bump++; Say.It($"{m.Str("name")} رفض الشراكة"); Tours.PickFor = (m.Str("id"), true); break;
            case "tourCall": Tours.Bump++; if (!Tours.InMatch) { Sounds.Notify(); Say.It(m.Str("text")); App.P.Notify("البطولات", m.Str("text")); Tours.TableTour[m.Str("table")] = m.Str("id"); Tours.GoRoom(m.Str("table")); } break;
            case "tourSeat":
                Tours.Bump++; if (m.Bool("early") && Tours.Elsewhere) break;
                Sounds.Notify(); Say.It(m.Str("text")); App.P.Notify("البطولات", m.Str("text")); Tours.TableTour[m.Str("tableId")] = m.Str("id"); Tours.GoSeat(m.Str("tableId")); break;
            case "tourInvite": { Sounds.InviteIn(); Tours.Bump++; var g = m.Str("game"); var t = $"{m.Str("from")} دعاك لبطولة «{m.Str("name")}»{(g == "" ? "" : $" ({g})")}"; Say.It(t); Notes.TourInvite = (m.Str("id"), t); App.P.Notify("دعوة لبطولة", t); break; }
            case "note": Notes.Arrived(); break;
            case "record": Sounds.Notify(); Toast.Show(m.Str("text"), 7000); Say.It(m.Str("text")); break;
            case "invite": { Sounds.InviteIn(); var i = m.Obj("invite"); var g = i.Str("game"); var t = g != "" ? $"{i.Str("fromName")} دعاك لطاولة {g}" : $"{i.Str("fromName")} يدعوك لطاولته"; Say.It(t); App.P.Notify("دعوة لطاولة", t); break; }
        }
        App.Draw();
    }
    public static void DropInvite(string t) { Invites = Invites.Where(i => i.Table != t).ToList(); App.Draw(); }
}

/// <summary>المتصلون في التطبيق كله: العدد مباشر، والأسماء لما تفتحها</summary>
public static class Online
{
    public static int? Count; public static List<OnlinePlayer>? List; static Ws? _ws; static bool _on, _watch; static int _gen;
    public static void Start() { if (_on) return; _on = true; var g = ++_gen; App.Run(() => Loop(g)); }
    public static void Stop() { _on = false; _watch = false; _gen++; _ws?.Close(); _ws = null; Count = null; List = null; }
    static async Task Loop(int g)
    {
        var retry = 0;
        while (g == _gen)
        {
            string token; try { token = await Auth.Token(); } catch { await Task.Delay(3000); continue; }
            using var ws = _ws = new Ws(); using var beat = new Timer(_ => ws.Send("ping"), null, 15_000, 15_000);
            await ws.Run("/presence/ws", token, "", () => { retry = 0; if (_watch) ws.Send("{\"type\":\"watch\"}"); }, Got);
            retry = Math.Min(retry + 1, 6); await Task.Delay(1500 * retry);
        }
    }
    static void Got(string text)
    {
        if (text == "pong" || J.Parse(text) is not { } m) return;
        switch (m.Str("type"))
        {
            case "online": Count = m.Int("count"); break;
            case "onlineDelta":
                if (List == null) return;
                var gone = m.Strs("remove").ToHashSet(); var have = List.Select(p => p.Uid).ToHashSet();
                List = List.Where(p => p.Me || !gone.Contains(p.Uid)).Concat(m.Objs("add").Where(o => o.Str("username") != "" && !have.Contains(o.Str("uid"))).Select(o => new OnlinePlayer(o.Str("uid"), o.Str("username"), false, null, false, ""))).ToList();
                break;
            case "announce": Announce.Offer(m.Long("id"), m.Str("text")); break;
            case "note": Notes.Arrived(); break;
            case "tourOpen": Sounds.Notify(); Tours.Bump++; Tours.OpenNotice = (m.Str("id"), m.Str("text")); Say.It(m.Str("text")); break;
        }
        App.Draw();
    }
    public static void Watch(bool on) { _watch = on; _ws?.Send(on ? "{\"type\":\"watch\"}" : "{\"type\":\"unwatch\"}"); if (on) Load(); }
    public static void Load() => App.Run(async () =>
    {
        try
        {
            var r = await Api.Post("/online/list");
            App.Post(() => { Count = r.Int("count"); List = r.Objs("players").Select(o => new OnlinePlayer(o.Str("uid"), o.Str("username"), o.Bool("me"), o.StrN("tableId"), o.Bool("tablePrivate"), o.Has("tableKind") ? Games.Title(o.Str("tableKind"), o.Str("tableVariant")) : "")).ToList(); App.Draw(); });
        }
        catch { App.Post(() => { List ??= new(); App.Draw(); }); }
    });
}

/// <summary>إعلان المطور: يطلع مرة وحدة</summary>
public static class Announce
{
    public static (long id, string text)? Current;
    public static void Offer(long id, string text)
    {
        if (id <= 0 || string.IsNullOrWhiteSpace(text) || id <= Prefs.GetLong("announceSeen") || Current?.id == id) return;
        Current = (id, text); Sounds.Notify(); App.Draw();
    }
    public static void Seen() { if (Current is { } c) Prefs.Set("announceSeen", c.id); Current = null; App.Draw(); }
    public static void Refresh() => App.Run(async () => { var o = (await Api.Get("/me/announce")).Obj("announce"); if (o != null) App.Post(() => Offer(o.Long("id"), o.Str("text"))); });
}

/// <summary>الكتم الشخصي: تكتم لاعب عندك أنت بس، في كل الطاولات</summary>
public static class Mutes
{
    static Dictionary<string, string>? _l; public static HashSet<string> Exempt = new();
    public static Dictionary<string, string> All { get { if (_l != null) return _l; _l = new(); foreach (var (k, v) in J.Parse(Prefs.Get("mutes")) ?? new JsonObject()) _l[k] = J.AsStr(v) ?? ""; return _l; } }
    public static bool IsMuted(string uid) => uid != "" && All.ContainsKey(uid) && !Exempt.Contains(uid);
    public static void Set(string uid, string name, bool on)
    {
        if (uid == "" || uid.StartsWith("bot-") || uid == "system") return;
        if (on) All[uid] = name; else All.Remove(uid);
        Prefs.Set("mutes", J.Of(All.Select(x => (x.Key, (object?)x.Value)).ToArray()).Text()); Voice.Resync(); App.Draw();
    }
}
