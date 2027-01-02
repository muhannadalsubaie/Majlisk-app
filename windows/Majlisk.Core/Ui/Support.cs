using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>المساعدة والدعم: شكوى أو استفسار مع صور، وتذاكرك والردود</summary>
public static class SupportPage
{
    static List<JsonObject>? _l; static bool _all, _canBan; static string? _kind, _open; static string _text = "", _reply = "", _err = ""; static bool _busy; static readonly List<byte[]> _img = new();
    static bool Dev => Session.P is { } p && (p.Dev || p.Support || p.Unlimited);
    public static string Time(long ms) => DateTimeOffset.FromUnixTimeMilliseconds(ms).ToLocalTime().ToString("d/M h:mm tt", I18n.Culture);
    public static string Err(Exception e) => (e as ApiError)?.Code == "too-many-tickets" ? "عندك رسائل كثيرة مفتوحة، انتظر الرد عليها أو سكّرها" : "تعذّر الإرسال، حاول مرة ثانية";
    public static void Load(bool all) { if (all != _all) _l = null; _all = all; _kind = null; App.Run(async () => { List<JsonObject> l; try { var r = await Api.Post("/support/list", ("all", all)); l = r.Objs("tickets"); _canBan = r.Bool("canBan"); } catch { l = new(); } App.Post(() => { _l = l; App.Draw(); }); }); }
    static string Kind(JsonObject t) => t.Str("kind") == "complaint" ? "شكوى" : "استفسار"; static string State(JsonObject t) => t.Str("status") switch { "answered" => "تم الرد", "closed" => "مغلقة", _ => "بانتظار الرد" };
    static void To(Action a) { a(); _err = ""; Nav.Serial++; App.Draw(); }
    public static N Build()
    {
        if (_kind != null) return New(); if (_l?.Find(t => t.Str("id") == _open) is { } o) return View(o);
        var b = U.Col(12); if (!_all) b.Add(Ui.Body("كيف نقدر نساعدك؟"), U.Row(12, U.Btn("📝 شكوى", () => To(() => { _kind = "complaint"; _text = ""; _img.Clear(); }), gold: true, say: "شكوى").Fl(), U.Btn("❓ استفسار", () => To(() => { _kind = "question"; _text = ""; _img.Clear(); }), gold: true, say: "استفسار").Fl()));
        if (Dev) b.Add(U.Btn(_all ? "تذاكري أنا" : "🛠 تذاكر الدعم (المطور)", () => To(() => Load(!_all)))); b.Add(U.Head(_all ? "كل التذاكر" : "تذاكري", 19)); if (_l == null) b.Add(Ui.Body("جارٍ التحميل…")); else if (_l.Count == 0) b.Add(Ui.Body(_all ? "ما فيه تذاكر" : "ما عندك تذاكر"));
        b.Add((_l ?? new()).Select(t => { var h = $"{(_all ? t.Str("username") + " · " : "")}{Kind(t)} · {State(t)} · {Time(t.Long("at"))}"; var x = t.Objs("messages").FirstOrDefault().Str("text").Take(80); return (N?)U.Col(3, U.Txt(h, 15, Th.Soft, 700), U.Txt(x, 15).With(n => n.Ellipsis = true)).P(14, 10).Look(Th.Panel, Th.Edge(.2), 14).On(() => To(() => { _open = t.Str("id"); _reply = ""; })).Say($"{h.Replace(" · ", "، ")}، {x}").Id(t.Str("id")); }));
        return Ui.Page(_all ? "تذاكر الدعم" : "المساعدة والدعم", Ui.Form(b), back: true);
    }
    static N New()
    {
        void Send() { _busy = true; _err = ""; App.Draw(); App.Run(async () => { try { await Api.Post("/support/create", ("kind", _kind), ("text", _text.Trim()), ("images", _img.Select(Convert.ToBase64String).ToList())); Say.Now("وصلت رسالتك، وراح يوصلك الرد هنا وبإشعار"); App.Post(() => { _busy = false; To(() => Load(_all)); }); } catch (Exception e) { App.Post(() => { _busy = false; _err = Err(e); Say.Now(_err); App.Draw(); }); } }); }
        var c = _kind == "complaint"; return Ui.Page(c ? "شكوى جديدة" : "استفسار جديد", Ui.Form(U.Input("st", c ? "اكتب شكواك" : "اكتب استفسارك", _text, v => { _text = v; App.Draw(); }).With(n => { n.Multi = true; n.H = 200; n.Default = true; }), _img.Count == 0 ? null : U.Wrap(8).Add(_img.Select((x, i) => (N?)U.Small($"🖼 الصورة {i + 1} ✕", () => { _img.RemoveAt(i); Say.Now($"حُذفت الصورة {i + 1}"); App.Draw(); }, say: $"الصورة {i + 1}، اضغط لحذفها"))),
            _img.Count < 4 ? U.Btn($"📎 إرفاق صور ({_img.Count} من 4)", () => { if (App.P.PickImage(1280, false) is { } b) { _img.Add(b); Say.Now($"أُرفقت {_img.Count} من 4 صور"); App.Draw(); } }, say: $"إرفاق صور، {_img.Count} من 4") : null, _err == "" ? null : Ui.Err(_err), U.Btn(_busy ? "جارٍ الإرسال…" : "إرسال", Send, gold: true, on: !_busy && _text.Trim() != "")), U.Small("إلغاء", () => To(() => _kind = null)));
    }
    static N View(JsonObject t)
    {
        var id = t.Str("id"); var dev = Dev && _all; var b = U.Col(10, U.Dim($"{State(t)} · {Time(t.Long("at"))}")); var i = 0;
        foreach (var m in t.Objs("messages")) { var d = m.Str("from") == "dev"; var who = d ? "الدعم" : dev ? t.Str("username") : "أنت"; var x = U.Col(3, U.Txt(who, 14, Th.Soft, 700), U.Txt(m.Str("text"), 16), U.Dim(Time(m.Long("at")), 12)).P(14, 10).Look(d ? Th.Btn : Th.Panel, Th.Edge(d ? .5 : .15), 14); x.Focusable = true; x.Name = $"{who}: {m.Str("text")}، {Time(m.Long("at"))}"; b.Add(x); if (i++ == 0) for (var k = 0; k < t.Int("images"); k++) { var s = Pics.Get($"mem:s:{id}:{k}", $"/support/image/{id}/{k}", true); b.Add(s == null ? Ui.Note("جارٍ تحميل الصورة…") : new N { Kind = K.Image, Src = s, Name = $"صورة مرفقة {k + 1}", Role = Role.Image, Focusable = true }.Sz(520, 380)); } }
        if (_canBan && dev && t.Obj("target") is { } tg) b.Add(U.Btn($"⛔ حظر {tg.Str("name")}", () => Profiles.DevBan(tg.Str("name"), "id", id)));
        if (t.Str("status") != "closed") b.Add(U.Input("rp", dev ? $"الرد على {t.Str("username")}" : "أضف رسالة", _reply, v => { _reply = v; App.Draw(); }).With(n => { n.Multi = true; n.H = 110; }), U.Btn("إرسال الرد", () => Ui.Do(() => Api.Post("/support/reply", ("id", id), ("text", _reply.Trim())), "أُرسل الرد", _ => "تعذّر الإرسال", () => { _reply = ""; Load(_all); }), gold: true, on: _reply.Trim() != ""), U.Btn("إغلاق التذكرة", () => Ui.Do(() => Api.Post("/support/close", ("id", id)), null, null, () => To(() => { _open = null; Load(_all); }))));
        return Ui.Page($"{Kind(t)}{(dev ? " · " + t.Str("username") : "")}", Ui.Form(b), U.Small("كل التذاكر", () => To(() => _open = null)));
    }
}
