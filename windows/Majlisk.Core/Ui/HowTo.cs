using System.Text.RegularExpressions;
namespace Majlisk;
/// <summary>كيفية اللعب والدليل: نفس صفحات الجوال من داخل البرنامج، وفوقها اختصارات اللعبة في ويندوز بدل إيماءات اللمس</summary>
public static class HowTo
{
    static string _kind = "guide", _loaded = ""; static List<Sec> _secs = new(); static int _at;
    record Sec(string Id, string Title, List<N> Body);
    public static void Open(string kind) { _kind = kind; _at = 0; if (Nav.Now == Majlisk.Page.Table || Nav.Dialogs.Count > 0) Nav.Dialog("howto", () => Ui.Dlg(Title, new[] { Body() }, Math.Min(1080, Frame.W - 60))); else Nav.Go(Majlisk.Page.HowTo, kind); }
    static string Title => _kind == "guide" ? "دليل الاستخدام" : "كيفية اللعب: " + Games.Name(_kind);
    public static N Page() { if (Nav.Arg != "") _kind = Nav.Arg; return Ui.Page(Title, Body(), back: true); }
    static N Body()
    {
        Load(); _at = Math.Clamp(_at, 0, Math.Max(0, _secs.Count - 1)); var toc = U.Col(5).Sz(260, null); for (var i = 0; i < _secs.Count; i++) { var k = i; var on = i == _at; var n = U.Row(0, U.Txt(_secs[i].Title, 14, on ? Th.Soft : Th.Text, 600)).P(12, 7).Look(on ? Th.Edge(.15) : null, on ? Th.Gold : Th.Edge(.12), 10).On(() => { _at = k; App.Draw(); }).Say(_secs[i].Title).Id("toc" + i); n.Role = Role.Tab; n.Selected = on; toc.Add(n); }
        if (_secs.Count == 0) return Ui.Body("جارٍ التحميل…"); var s = _secs[_at]; var b = U.Col(10, U.Head(s.Title, 22)).Add(s.Body).Id("sec:" + _kind + _at).Fl();
        b.Add(U.Row(10, _at > 0 ? U.Small("السابق", () => { _at--; App.Draw(); }) : null, _at < _secs.Count - 1 ? U.Small("التالي: " + _secs[_at + 1].Title, () => { _at++; App.Draw(); }, true) : null).Mg(0, 8, 0, 0)); return U.Row(24, toc, b).With(n => n.Align = A.Start);
    }
    static void Load()
    {
        var l = I18n.Lang; if (_loaded == _kind + l) return; _loaded = _kind + l; _secs = new(); var d = (l == "ar" ? null : App.P.Asset($"howto/{l}/{_kind}.html")) ?? App.P.Asset($"howto/{_kind}.html"); if (d == null) return; var html = System.Text.Encoding.UTF8.GetString(d);
        var a = html.IndexOf("<body", StringComparison.Ordinal); html = a < 0 ? html : html[a..]; html = Regex.Replace(html, @"<(nav|footer|style|script)[\s\S]*?</\1>|<p class=""lang"">[\s\S]*?</p>", ""); var cur = new Sec("", _kind == "guide" ? "دليل الاستخدام" : "فكرة اللعبة", new()); var first = true;
        foreach (Match m in Regex.Matches(html, @"<(h[1-4]|p|li|caption|tr)\b([^>]*)>([\s\S]*?)(?=</\1>|<(?:ul|ol|li|p|h[1-4]|tr)\b)"))
        {
            var tag = m.Groups[1].Value; var raw = m.Groups[3].Value; if (tag == "h1") continue;
            if (tag == "h2") { if (!first || cur.Body.Count > 0) _secs.Add(cur); first = false; cur = new(Regex.Match(m.Groups[2].Value, "id=\"([^\"]*)\"").Groups[1].Value, Clean(raw), new()); continue; }
            if (tag == "tr") { var cells = Regex.Matches(raw, @"<t([hd])\b[^>]*>([\s\S]*?)</t\1>").Select(c => (h: c.Groups[1].Value == "h", t: Clean(c.Groups[2].Value))).ToList(); if (cells.Count == 0) continue; var head = cells.All(c => c.h); cur.Body.Add(U.Row(10).Add(cells.Select(c => (N?)U.Txt(c.t, 15, c.h ? Th.Soft : Th.Text, c.h ? 700 : 500).Fl().Hide())).P(12, 7).Look(head ? Th.Edge(.14) : Th.Panel, Th.Edge(.14), 8).With(n => { n.Focusable = true; n.Name = cells.Select(c => c.t).Join(); })); continue; }
            var t = Clean(raw); if (t == "") continue; if (raw.Contains("<a ") && Regex.Match(raw, "href=\"(https?://[^\"]+)\"") is { Success: true } lk) { var url = lk.Groups[1].Value; cur.Body.Add(U.Small(t, () => App.P.OpenUrl(url)).With(n => { n.Self = A.Start; n.Role = Role.Link; })); continue; }
            cur.Body.Add(tag switch { "h3" or "h4" => U.Head(t, 18).With(n => n.Fg = Th.Soft), "li" => U.Row(9, U.Txt("•", 16, Th.Gold, 700).Hide(), U.Txt(t, 16).Fl()).With(n => n.Align = A.Start).P(8, 0), "caption" => U.Txt(t, 16, Th.Soft, 700), _ => U.Txt(t, 16) });
        }
        if (cur.Body.Count > 0) _secs.Add(cur); _secs.RemoveAll(s => s.Body.Count == 0 || Regex.IsMatch(s.Title, "^(الإيماءات|إيماءات|كل الإيماءات|Gestures|Gestes|Every gesture|All gestures|Tous les gestes)"));
        if (_secs.Count > 1 && _secs[0].Title == _secs[1].Title) { _secs[1].Body.InsertRange(0, _secs[0].Body); _secs.RemoveAt(0); }
        var keys = (_kind == "guide" ? Pages.Shortcuts : Shortcuts(_kind)).Select(x => U.Row(14, U.Kbd(x.Item1, true).With(n => { n.W = 180; n.Justify = A.Center; n.P(6, 4); }), U.Txt(x.Item2, 16).Fl()).P(8, 4).With(n => { n.Focusable = true; n.Name = $"{U.KeySay(x.Item1)}: {I18n.Tr(x.Item2)}"; n.Radius = 8; })).ToList();
        _secs.Insert(Math.Min(1, _secs.Count), new("keys", "لوحة المفاتيح في ويندوز", keys));
    }
    static string Clean(string s) => Regex.Replace(System.Net.WebUtility.HtmlDecode(Regex.Replace(s, "<[^>]+>", "")), @"\s+", " ").Trim();
    /// <summary>اختصارات كل لعبة</summary>
    public static (string, string)[] Shortcuts(string k)
    {
        var l = new List<(string, string)>(); var cards = k is "baloot" or "tarneeb" or "trix" or "konkan" or "shayeb" or "lono" or "n99" or "scopa" or "jackaroo" or "domino";
        if (cards) l.Add(("← →", k == "domino" ? "التنقل بين أحجارك" : "التنقل بين أوراقك")); if (cards) l.Add(("1 … 9", k == "domino" ? "يوديك لحجرك برقمه" : "يوديك لورقتك برقمها"));
        switch (k)
        {
            case "baloot": l.AddRange(new[] { ("B", "بس، أو ولا"), ("S", "صن"), ("H", "حكم، أو حكم ثاني، أو تأكيد الحكم"), ("A", "أشكل"), ("D", "دبل وما بعده"), ("W", "سوا"), ("P", "إعلان المشروع أو عرضه"), ("G", "إرسال هدية"), ("F", "رمي الورقة بالنار"), ("Ctrl ←", "أوراق الطاولة"), ("Ctrl →", "المشترى والدبل"), ("Ctrl ↑", "الدور عند مين"), ("Ctrl ↓", "المشاريع والأكلات") }); break;
            case "domino": l.AddRange(new[] { ("D", "سحب حجر أو جلا"), ("K", "إعلان القفلة"), ("Ctrl ←", "أطراف الطاولة"), ("Ctrl ↑", "الدور عند مين"), ("Ctrl →", "السجل"), ("Ctrl ↓", "السحب أو الجلا") }); break;
            case "jackaroo": l.AddRange(new[] { ("Enter", "تختار الورقة، وبعدها حركتها"), ("Ctrl ←", "أحجار الخصوم"), ("Ctrl →", "أحجارك"), ("Ctrl ↑", "الدور عند مين"), ("Ctrl ↓", "أماكن كل الأحجار") }); break;
            case "ludo": l.AddRange(new[] { ("R", "رمي النرد"), ("1 … 4", "تحرك الحجر برقمه"), ("D", "تبدّل النرد لو معك أكثر من رقم"), ("Ctrl ←", "آخر رمية نرد"), ("Ctrl →", "رمي النرد"), ("Ctrl ↑", "الدور عند مين"), ("Ctrl ↓", "أماكن الأحجار") }); break;
            case "chess": l.AddRange(new[] { ("← → ↑ ↓", "التنقل بين مربعات الرقعة"), ("Enter", "تختار القطعة، وبعدها المربع اللي تروح له"), ("N", "يوديك للقطعة الجاية اللي تقدر تتحرك"), ("D", "طلب التعادل"), ("R", "الاستسلام"), ("Ctrl ← → ↑ ↓", "القراءات السريعة") }); break;
            case "pool": l.AddRange(new[] { ("← →", "تلف العصا"), ("Shift ← →", "تلف العصا شوي شوي"), ("↑ ↓", "تزيد القوة وتنقصها"), ("N", "التصويب على الكرة الجاية"), ("Space", "تضرب"), ("C", "مكان ضرب البيضاء"), ("P", "جيب السوداء"), ("G", "مربعات الطاولة: تمشي بالأسهم وتختار بـEnter، وتحط البيضاء لما تكون بيدك"), ("W", "وصف الطاولة كاملة"), ("V", "تعيد سماع آخر ضربة"), ("R / U", "في التدريب: ترتيب الكور، أو الرجوع قبل الضربة"), ("Ctrl ← → ↑ ↓", "القراءات السريعة") }); break;
            case "farkle": l.AddRange(new[] { ("1 … 6", "تختار النرد برقمه"), ("R", "رمي النرد"), ("S", "حفظ النقاط"), ("A", "تختار كل اللي له نقاط"), ("Ctrl ← → ↑ ↓", "القراءات السريعة") }); break;
            default: l.AddRange(new[] { ("Enter", "تلعب الورقة أو تحددها"), ("Ctrl ← → ↑ ↓", "القراءات السريعة") }); break;
        }
        l.AddRange(new[] { ("M", "فتح المايك وقفله"), ("T", "الكتابة في الدردشة"), ("F10", "قائمة الطاولة"), ("Esc", "رجوع أو قائمة الطاولة") }); return l.ToArray();
    }
}
