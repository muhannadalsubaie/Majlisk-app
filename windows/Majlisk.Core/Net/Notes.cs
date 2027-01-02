namespace Majlisk;
public record NoteItem(string Id, long At, string Kind, string Text, string Tour, bool Live, bool Pub);
/// <summary>التنبيهات (تبقى ٢٤ ساعة في الخادم)</summary>
public static class Notes
{
    public static List<NoteItem> List = new(); public static int Unread; public static (string id, string text)? TourInvite;
    public static void Refresh() => App.Run(async () =>
    {
        var r = await Api.Get("/me/notes"); App.Post(() => { List = r.Objs("notes").Select(o => new NoteItem(o.Str("id"), o.Long("at"), o.Str("kind"), o.Str("text"), o.Str("tourId"), o.Bool("live"), o.Bool("pub"))).ToList(); if (Nav.Now != Page.Notes) Unread = r.Int("unread"); App.Draw(); });
    });
    public static void Seen() { Unread = 0; App.Run(async () => { await Api.Post("/me/notes/seen"); }); Refresh(); }
    public static void Arrived() { if (Nav.Now != Page.Notes) Unread++; Refresh(); App.Draw(); }
    public static string Icon(string k) => k switch { "invite" => "📨", "match" => "⚔️", "result" => "📊", "qualify" => "✅", "champ" => "🏆", "dev" => "📢", "table" => "👋", _ => "🔔" };
    public static string Ago(long at)
    {
        var m = Math.Max(0, (App.Now - at) / 60_000);
        return m < 1 ? "الحين" : m == 1 ? "قبل دقيقة" : m == 2 ? "قبل دقيقتين" : m < 60 ? $"قبل {m} دقيقة" : m < 120 ? "قبل ساعة" : m < 180 ? "قبل ساعتين" : $"قبل {m / 60} ساعات";
    }
    public static void Answer(string id, bool ok) => App.Run(async () =>
    {
        try { var r = await Tours.Act("respond", id, ("ok", ok)); Say.Now(ok ? "انضميت للبطولة" : "رفضت الدعوة"); if (ok) App.Post(() => Tours.AfterJoin(id, r)); } catch (Exception e) { Say.Now(Tours.Error(e)); Toast.Show(Tours.Error(e)); }
        Refresh();
    });
}
