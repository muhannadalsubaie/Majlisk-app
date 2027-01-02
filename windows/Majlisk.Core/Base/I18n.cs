using System.Text;
using System.Text.RegularExpressions;
namespace Majlisk;

/// <summary>لغة التطبيق: نفس قاموس الجوال (i18n.json) ونفس طريقة الترجمة</summary>
public static class I18n
{
    public static readonly (string code, string name)[] Langs = { ("ar", "العربية"), ("en", "English"), ("fr", "Français") };
    public static string Lang { get; private set; } = "ar";
    public static bool Rtl => Lang == "ar";
    static bool _loaded;
    static readonly Dictionary<string, string[]> Exact = new();
    record Tpl(Regex Re, string[] Out, int Weight, string[] Lits);
    static readonly List<Tpl> Templates = new();
    static readonly Dictionary<string, string> Cache = new();
    static readonly Regex Arabic = new("[\u0600-\u06FF]"), Letters = new("[\u0621-\u064A]"), Unit = new(@"^(?:\{0\} ?[ء-نهىي]( .*|\{1\})?)$"), Slot = new(@"\{\d\}");

    public static void Init()
    {
        Lang = Prefs.Get("lang") is { } l && Langs.Any(x => x.code == l) ? l : "ar";
        Load();
    }
    static void Load()
    {
        if (_loaded) return; _loaded = true;
        foreach (var (file, own) in new[] { ("i18n.json", false), ("i18n-win.json", true) })
        {
            var b = App.P.Asset(file); if (b == null) continue;
            if (J.Parse(Encoding.UTF8.GetString(b)) is not { } json) continue;
            foreach (var (k, o) in json)
            {
                var outp = new[] { o.Str("en"), o.Str("fr") };
                if (!k.Contains("{0}")) { Exact[k] = outp; continue; }
                var literal = Slot.Replace(k, "");
                if (!Letters.IsMatch(literal)) continue;
                var parts = Slot.Split(k);
                var unit = Unit.IsMatch(k);
                var sb = new StringBuilder("^(?:").Append(Regex.Escape(parts[0]));
                for (var j = 1; j < parts.Length; j++)
                    sb.Append(j > 1 && parts[j - 1] == " " ? @"(\S+)" : unit && j == 1 ? "(.*[0-9٠-٩])" : "(.*?)").Append(Regex.Escape(parts[j]));
                Templates.Add(new(new Regex(sb.Append(")$").ToString(), RegexOptions.Singleline | RegexOptions.CultureInvariant), outp, literal.Length, parts.Where(x => x.Length > 0).OrderByDescending(x => x.Length).ToArray()));
            }
        }
        var sorted = Templates.OrderByDescending(t => t.Weight).ToList(); Templates.Clear(); Templates.AddRange(sorted);
    }
    public static void Set(string l)
    {
        Lang = l; lock (Cache) Cache.Clear();
        Prefs.Set("lang", l); Sync(); App.Draw();
    }
    public static void Sync() { var l = Lang; App.Run(async () => { if (Auth.Uid != null) await Api.Post("/profile/lang", ("lang", l)); }); }
    static string LatinDigits(string s) { if (!s.Any(c => c is >= '٠' and <= '٩')) return s; return string.Concat(s.Select(c => c is >= '٠' and <= '٩' ? (char)('0' + (c - '٠')) : c)); }
    public static string Tr(string? s)
    {
        if (string.IsNullOrEmpty(s)) return "";
        if (Lang == "ar") return Prefs.CardNames == "levant" ? Levant(s) : s;
        if (!Arabic.IsMatch(s)) return s;
        lock (Cache) if (Cache.TryGetValue(s, out var c)) return c;
        var fr = Lang == "fr" ? 1 : 0; var r = LatinDigits(s.Length > 260 && !Exact.ContainsKey(s) && s.Contains(". ") ? string.Join(". ", s.Split(". ").Select(x => Translate(x, fr, 0))) : Translate(s, fr, 0));
        lock (Cache) { if (Cache.Count > 4000) Cache.Clear(); Cache[s] = r; }
        return r;
    }
    static readonly (string, string, string)[] Seps = { ("\n", "\n", "\n"), (". ", ". ", ". "), (" — ", " — ", " — "), ("، ", ", ", ", "), ("،", ",", ","), (": ", ": ", " : "), (" · ", " · ", " · "), (" و", " and ", " et ") };
    static string Translate(string s, int i, int depth)
    {
        if (s.Length == 0 || !Arabic.IsMatch(s) || depth > 8) return s;
        if (Exact.TryGetValue(s, out var e)) return e[i];
        var t = s.Trim();
        if (t.Length != s.Length && t.Length > 0) { var a = s.IndexOf(t, StringComparison.Ordinal); return s[..a] + Translate(t, i, depth + 1) + s[(a + t.Length)..]; }
        string? best = null;
        foreach (var tp in Templates)
        {
            if (Array.Exists(tp.Lits, x => !s.Contains(x, StringComparison.Ordinal))) continue; var m = tp.Re.Match(s); if (!m.Success) continue;
            var o = tp.Out[i];
            for (var n = 1; n < m.Groups.Count; n++) o = o.Replace("{" + (n - 1) + "}", Translate(m.Groups[n].Value, i, depth + 1));
            best = o; break;
        }
        if (best != null && Left(best) == 0) return best;
        foreach (var (sep, en, fr) in Seps)
        {
            if (!s.Contains(sep)) continue;
            var alt = string.Join(i == 1 ? fr : en, s.Split(sep).Select(x => Translate(x, i, depth + 1)));
            return best == null || Left(alt) < Left(best) ? alt : best;
        }
        return best ?? s;
    }
    static int Left(string s) => Letters.Matches(s).Count;

    // التسميات الشامية للورق
    static readonly Dictionary<string, string> Lev = new() { ["سبيت"] = "بستوني", ["هاص"] = "كبة", ["ديمن"] = "ديناري", ["شريا"] = "سنك" };
    static readonly Regex SuitRe = new(@"(?<!\p{L})(ال|لل|بال|وال|لـ|بـ)?(سبيت|هاص|ديمن|شريا)(?!\p{L})"), AceRe = new(@"(?<!\p{L})أكة (سبيت|هاص|ديمن|شريا)(?!\p{L})");
    static string Levant(string s)
    {
        if (!(s.Contains("سبيت") || s.Contains("هاص") || s.Contains("ديمن") || s.Contains("شريا") || s == "أكة")) return s;
        var r = s == "أكة" ? "قص" : s;
        r = AceRe.Replace(r, m => "قص " + m.Groups[1].Value);
        return SuitRe.Replace(r, m => m.Groups[1].Value + Lev[m.Groups[2].Value]);
    }
    public static System.Globalization.CultureInfo Culture => _cultures[Lang];
    static readonly Dictionary<string, System.Globalization.CultureInfo> _cultures = MakeCultures();
    static Dictionary<string, System.Globalization.CultureInfo> MakeCultures()
    {
        var d = new Dictionary<string, System.Globalization.CultureInfo>();
        foreach (var l in new[] { "ar", "en", "fr" })
        {
            var c = (System.Globalization.CultureInfo)new System.Globalization.CultureInfo(l == "ar" ? "ar-EG" : l).Clone();
            c.DateTimeFormat.Calendar = new System.Globalization.GregorianCalendar();
            if (l == "ar") { c.DateTimeFormat.AMDesignator = "ص"; c.DateTimeFormat.PMDesignator = "م"; }
            d[l] = c;
        }
        return d;
    }
}

/// <summary>إعلانات قارئ الشاشة (NVDA أو الراوي). الطابور عند القارئ نفسه، وإحنا نقول له يقطع أو ينتظر</summary>
public static class Say
{
    static long _interruptUntil;
    /// <summary>قائمة الطاولة مفتوحة: إعلانات اللعب تسكت</summary>
    public static bool GameMuted;
    public static event Action<string>? Spoken;
    static void Out(string s, bool cut) { var t = I18n.Tr(s); Spoken?.Invoke(t); App.P.Speak(t, cut); }
    public static void It(string s) { if (!string.IsNullOrWhiteSpace(s)) Out(s, false); }
    public static void Now(string s) { if (!string.IsNullOrWhiteSpace(s)) Out(s, true); }
    public static void Game(string s) { if (!GameMuted) It(s); }
    /// <summary>بعد حركتك: أول إعلان من اللعب يقطع قراءة العنصر اللي انتقل له التركيز</summary>
    public static void CutNext() => _interruptUntil = App.Now + 30_000;
    public static void Event(string s)
    {
        if (GameMuted) return;
        if (App.Now < _interruptUntil) { _interruptUntil = 0; Now(s); } else It(s);
    }
}
