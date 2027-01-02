namespace Majlisk;
public enum Page { Home, Friends, Tables, Tours, Notes, Look, Settings, Profile, Create, Quick, Leaders, Online, Shop, Support, HowTo, Table }
/// <summary>التنقل: صفحة وحدة ظاهرة، ونوافذ فوقها</summary>
public static class Nav
{
    public static Page Now = Page.Home; public static string Arg = ""; static readonly Stack<(Page, string)> Back0 = new();
    public static TableConn? Conn; static Tracker? _track;
    /// <summary>يزيد مع كل صفحة أو نافذة جديدة: التركيز يروح لأولها</summary>
    public static int Serial;
    public static readonly List<(string key, Func<N> build, Action? closed)> Dialogs = new();
    public static void Go(Page p, string arg = "")
    {
        if (p == Now && arg == Arg) return; Back0.Push((Now, Arg)); if (p is Page.Home) Back0.Clear(); Set(p, arg);
    }
    static void Set(Page p, string arg) { Pages.Leave(Now); Now = p; Arg = arg; Serial++; Pages.Enter(p, arg); App.Draw(); }
    public static void Back()
    {
        if (Dialogs.Count > 0) { Close(); return; }
        if (Now == Page.Table) { TablePage.Menu(); return; }
        if (Now == Page.Home) return; var (p, a) = Back0.Count > 0 ? Back0.Pop() : (Page.Home, ""); if (p == Page.Table && Conn == null) (p, a) = (Page.Home, ""); Set(p, a);
    }
    public static void Dialog(string key, Func<N> build, Action? closed = null) { Dialogs.RemoveAll(d => d.key == key); Dialogs.Add((key, build, closed)); Serial++; App.Draw(); }
    public static void Close(string? key = null) { var i = key == null ? Dialogs.Count - 1 : Dialogs.FindIndex(d => d.key == key); if (i < 0) return; var d = Dialogs[i]; Dialogs.RemoveAt(i); Serial++; d.closed?.Invoke(); App.Draw(); }
    public static void Open(string id)
    {
        if (Conn?.Id == id) { if (Now != Page.Table) Set(Page.Table, id); return; }
        if (Conn != null) Drop(); Dialogs.Clear(); while (Back0.Count > 0 && Back0.Peek().Item1 == Page.Table) Back0.Pop(); if (Now != Page.Table) Back0.Push((Now, Arg));
        Conn = new TableConn(id); _track = new Tracker(); var t = _track; var c = Conn; c.OnState = v => { t.Update(v); TablePage.State(c, v); }; Prefs.LastTable = c.Local ? null : id; Prefs.LastTableAt = App.Now; c.Start(); if (!c.Local) App.P.Audio.Warm(); Sounds.TableJoin(); Set(Page.Table, id); Keep(c);
    }
    public static TableConn Demo(string id) { Dialogs.Clear(); if (Conn != null) Drop(); var c = Conn = new TableConn(id); c.OnState = v => TablePage.State(c, v); Set(Page.Table, id); return c; }
    static void Keep(TableConn c) => App.After(10_000, () => { if (Conn != c) return; Prefs.LastTableAt = App.Now; Keep(c); });
    static void Drop() { Conn?.Stop(); Conn = null; Voice.Leave(true); Sounds.LeftTable(); Prefs.LastTable = null; TablePage.Reset(); }
    public static void Leave() { Conn?.Send("leave"); CloseTable(); }
    public static void CloseTable() { Drop(); Dialogs.Clear(); if (Now == Page.Table) { var (p, a) = Back0.Count > 0 ? Back0.Pop() : (Page.Home, ""); if (p is Page.Create or Page.Quick or Page.Table) (p, a) = (Page.Home, ""); Set(p, a); } Tours.Bump++; }
    public static void Reset() { Pages.Leave(Now); if (Conn != null) Drop(); Dialogs.Clear(); Back0.Clear(); Now = Page.Home; Arg = ""; Serial++; }
    /// <summary>انقفل البرنامج وأنت على طاولة وفتحته خلال دقيقة: يرجعك لها</summary>
    public static void Resume() { if (Prefs.LastTable is { } t && App.Now - Prefs.LastTableAt < 60_000 && Conn == null) App.Run(async () => { await Tables.Join(t); App.Post(() => Open(t)); }); else Prefs.LastTable = null; }
}
