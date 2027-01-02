using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>البطولات: القائمة والتفاصيل من الخادم، والتنقل بين غرفة الانتظار والطاولات</summary>
public static class Tours
{
    public static int Bump; public static long DoneAt; public static readonly Dictionary<string, string> TableTour = new();
    public static (string id, string from, string text)? PartnerReq; public static (string id, bool again)? PickFor; public static (string id, string text)? OpenNotice;
    public static bool Elsewhere => TableConn.Here?.View is { } v && v.Tour == null && v.Wait == null;
    public static bool InMatch => TableConn.Here?.View?.Tour is { } t && t.Bool("player") && !t.Bool("done");
    public static async Task<string?> RoomOf(string tour) { if (tour == "") return null; try { var t = (await Api.Post("/tours/room", ("id", tour))).StrN("table"); if (t != null && t != "null") { TableTour[t] = tour; return t; } } catch { } return null; }
    static void Move(string table) { if (TableConn.Here?.Id == table) return; if (Elsewhere) TableConn.Here?.Send("leave"); Nav.Open(table); }
    public static void GoSeat(string table) => Move(table);
    public static void GoRoom(string table) { if (!InMatch) Move(table); }
    static IDisposable? _later;
    public static void GoRoomLater(string table, string from) { _later?.Dispose(); if (InMatch || from == "" || TableConn.Here?.Id == from) _later = App.After(4000, () => Move(table)); }
    public static void GoWatchLater(string id) { _later?.Dispose(); _later = App.After(4000, () => { if (TableConn.Here?.View?.Tour != null) { Nav.CloseTable(); Nav.Go(Page.Tours, id); } }); }
    public static readonly (string kind, string name)[] Kinds = { ("baloot", "بلوت"), ("tarneeb", "طرنيب"), ("trix", "تركس"), ("domino", "دومينو"), ("jackaroo", "جاكارو"), ("ludo", "لودو"), ("chess", "شطرنج"), ("lono", "لونو"), ("n99", "٩٩ مجلسك"), ("farkle", "فاركل"), ("scopa", "سكوبا"), ("konkan", "كنكان"), ("shayeb", "شايب"), ("pool", "بلياردو") };
    public static readonly HashSet<string> Teams = new() { "baloot", "tarneeb", "trix", "domino", "jackaroo", "ludo", "lono", "n99", "farkle", "scopa", "konkan" }, Solo = new() { "domino", "jackaroo", "ludo", "chess", "lono", "n99", "farkle", "scopa", "konkan", "shayeb", "pool" };
    public static async Task<JsonObject> Act(string path, string id, params (string, object?)[] p) { var r = await Api.Post("/tours/" + path, p.Prepend(("id", id)).ToArray()); App.Post(() => { Bump++; App.Draw(); }); return r; }
    public static async Task<JsonObject> Get(string id) { var r = await Api.Post("/tours/get", ("id", id)); return r.Obj("tour") ?? r; }
    public static async Task<List<JsonObject>> List() => (await Api.Post("/tours/public")).Objs("tours");
    /// <summary>كم باقي له بطولات هالأسبوع (تتجدد كل يوم أحد)</summary>
    public static (bool unlimited, int left, int cap)? Quota;
    public static bool Full => Quota is { unlimited: false, left: <= 0 };
    public static string QuotaBtn(string t) => Full ? $"وصلت الحد: {Quota!.Value.cap} بطولات هذا الأسبوع" : t;
    public static string QuotaNote => Quota is not { } q ? "" : q.unlimited ? "بطولاتك هذا الأسبوع بلا حد" : q.left <= 0 ? $"وصلت الحد: {q.cap} بطولات هذا الأسبوع. تتجدد يوم الأحد." : $"باقي لك {q.left} من {q.cap} بطولات هذا الأسبوع";
    public static async Task LoadQuota() { try { var q = await Api.Post("/tours/quota"); App.Post(() => { Quota = (q.Bool("unlimited"), Math.Max(0, q.Int("max") - q.Int("made")), q.Int("max")); App.Draw(); }); } catch { } }
    public static void AfterJoin(string id, JsonObject r) { if (r.Bool("pick")) { PickFor = (id, false); App.Draw(); } else if (r.StrN("wait") is { } w) Move(w); }
    static readonly Dictionary<string, string> Errors = new() { ["pro-only"] = "إنشاء البطولات للمشتركين في الباقة", ["tour-quota"] = "وصلت حد البطولات هذا الأسبوع", ["not-enough-coins"] = "رصيدك من العملات لا يكفي", ["busy"] = "لحظة، حاول مرة ثانية", ["forbidden"] = "هذا للمطور بس", ["network"] = "تأكد من اتصالك بالإنترنت", ["no-username"] = "اختر اسم مستخدم أول", ["not-found"] = "البطولة ما عادت موجودة" };
    public static string Error(Exception e) => e is not ApiError a ? "حدث خطأ، حاول مرة أخرى" : a.ServerMessage != "" ? a.ServerMessage : a.Code.Any(c => c is >= '\u0600' and <= '\u06FF') ? a.Code : Errors.GetValueOrDefault(a.Code, "حدث خطأ، حاول مرة أخرى");
    static DateTime Ksa(long t) => DateTimeOffset.FromUnixTimeMilliseconds(t).UtcDateTime.AddHours(3);
    public static string When(long t)
    {
        if (t <= 0) return ""; var d = Ksa(t); var n = Ksa(App.Now);
        return (d.Date == n.Date ? I18n.Tr("اليوم") : d.Date == n.Date.AddDays(1) ? I18n.Tr("بكرة") : d.ToString("dddd d MMMM", I18n.Culture)) + " " + d.ToString("h:mm tt", I18n.Culture);
    }
    public static string Left(long ms)
    {
        if (ms <= 0) return "الحين"; var m = (ms + 59_999) / 60_000; var (d, h, mm) = (m / 1440, m % 1440 / 60, m % 60);
        return "بعد " + new[] { d > 0 ? d == 1 ? "يوم" : d + " أيام" : null, h > 0 ? h == 1 ? "ساعة" : h + " ساعات" : null, mm > 0 && d == 0 ? mm == 1 ? "دقيقة" : mm + " دقايق" : null }.NotEmpty().Join(" و");
    }
    public static string Format(string f) => f == "league" ? "دوري" : f == "groups" ? "مجموعات ثم خروج المغلوب" : "خروج المغلوب";
}
