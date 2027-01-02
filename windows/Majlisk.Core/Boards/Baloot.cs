using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>قراءات البلوت السريعة بنفس كلام الجوال</summary>
public static class Baloot
{
    public static bool MyTurn(JsonObject g) { var a = g.Obj("actions"); return a.Arr("bids")?.Count > 0 || a.Obj("double") != null || a.Bool("canPassDouble") || a.Bool("chooseLock") || a.Arr("legal")?.Count > 0 || a.Bool("waraqDecision"); }
    public static string? TurnKey(JsonObject g) => !MyTurn(g) ? null : string.Join("|", g.Str("phase"), g.Int("bidRound", 1), g.Obj("hokmBid").Text(), g.Obj("contract").IntN("buyer"), g.Obj("doubling").Int("level", 1), g.Int("trickNo"), g.Arr("trick")?.Count ?? 0);
    public static readonly Dictionary<string, string> ProjectKinds = new() { ["sira"] = "سرا", ["fifty"] = "خمسين", ["hundred"] = "مية", ["fourHundred"] = "أربعمية" };
    public static string BidLabel(JsonObject b, int round) => b.Str("type") switch { "pass" => round == 2 ? "ولا" : "بس", "sun" => "صن", "ashkal" => "أشكل", "secondHokm" => "حكم ثاني", "qablak" => "قبلك", "confirmHokm" => "تأكيد الحكم", "double" => "دبل", "hokm" => $"حكم {Card.Suits.GetValueOrDefault(b.Str("suit"), "")} {Card.Symbols.GetValueOrDefault(b.Str("suit"), "")}", var t => t };
    public static string DoubleLabel(JsonObject d) => new[] { "دبل", "ثري", "فور", "قهوة" }[Math.Clamp(d.Int("level", 1), 1, 4) - 1];
    public static List<int> Deciders(JsonObject? d) => d.IntN("lockPending") != null ? new() : d.IntN("awaitingSeat") is { } s ? new() { s } : d.IntN("awaitingTeam") is { } t ? new[] { t, t + 2 }.Where(x => !d.Ints("passed").Contains(x)).ToList() : new();
    public static List<(int seat, Card card)> Played(JsonArray? a) => a.Objs().Where(p => p.Obj("card") != null).Select(p => (p.Int("seat"), Card.From(p.Obj("card"))!.Value)).ToList();

    public class Text(TableView v, JsonObject g, List<(int seat, Card card)> shown)
    {
        int Me => v.Me ?? 0; readonly int _no = (g.Arr("trick")?.Count ?? 0) == 0 && shown.Count > 0 ? g.Int("trickNo") - 1 : g.Int("trickNo");
        string Phase => g.Str("phase");
        public bool Revealing => Phase == "playing" && _no == 1;
        string Team(int s) => v.Me == null ? "فريق " + v.Name(s) : s % 2 == Me % 2 ? "فريقك" : "الخصم";
        string Who(int s) => s == v.Me ? "أنت" : v.Name(s);
        Card? Qaba => Card.From(g.Obj("qaba"));
        public string Trick() { var t = Played(g.Arr("trick")); return t.Count > 0 ? t.Select(p => $"{v.Name(p.seat)}: {p.card.Label}").Join() : Phase is "bidding" or "doubling" or "waraq" && Qaba is { } q ? "ورقة الأرض: " + q.Label : "لا توجد أوراق على الطاولة"; }
        string First() { var f = (g.Int("dealer") + 1) % 4; return f == v.Me ? "البداية عندك" : "البداية عند " + v.Name(f); }
        public string Contract()
        {
            var c = g.Obj("contract");
            if (c == null)
            {
                var ground = Qaba is { } q ? "، ورقة الأرض " + q.Label : "";
                if (g.Obj("pendingBuy") is { } pb) { var s = pb.Int("seat"); var k = pb.Bool("qablak") ? "صن" : pb.Str("kind") switch { "sun" => "صن", "ashkal" => "أشكل", "secondHokm" => "حكم ثاني", _ => "حكم" }; return (s == v.Me ? "أنت اشتريت " + k : $"{v.Name(s)} اشترى {k}، {Team(s)}") + ground + "، " + First(); }
                return $"لم يشترِ أحد بعد، اللفة {(g.Int("bidRound", 1) == 1 ? "الأولى" : "الثانية")}{ground}، {First()}";
            }
            var mode = c.Str("mode") == "sun" ? "صن" : "حكم " + Card.Suits.GetValueOrDefault(c.Str("trump"), ""); var b = c.Int("buyer"); var to = c.Int("qabaTo");
            var p = new List<string> { b == v.Me ? "أنت اشتريت " + mode : $"{v.Name(b)} اشترى {mode}، {Team(b)}" };
            if (to != b) p.Add("ورقة الأرض لـ" + (to == v.Me ? "ك" : v.Name(to)));
            p.Add(First());
            var d = g.Obj("doubling"); var lv = d.Int("level", 1); var gh = d.Bool("gahwa"); int? by = lv <= 1 ? null : !gh && lv % 2 == 0 ? d.IntN("doubler") : b; var bt = by is not { } x ? "" : x == v.Me ? " منك" : " من " + v.Name(x);
            p.Add(gh ? "قهوة" + bt : lv > 1 ? (lv == 2 ? "دبل" : lv == 3 ? "ثري" : "فور") + bt + (c.Str("mode") == "hokm" ? d.Bool("locked") ? " مقفل" : " مفتوح" : "") : "بدون دبل");
            return p.Join();
        }
        public string Projects()
        {
            var active = Phase == "playing" && _no <= 1; var decl = g.Objs("declared"); var lines = new List<string>();
            if (active)
            {
                foreach (var d in decl)
                {
                    var kinds = d.Strs("kinds"); var cards = d.Arr("cards")?.Strs();
                    lines.Add(Who(d.Int("seat")) + ": " + (cards != null ? kinds.Select((k, i) => cards.GetOr(i) is { Length: > 0 } t ? $"{k}: {t}" : k).Join("، و") : d.Bool("cancelled") ? "أُلغي المشروع" : kinds.Join(" و")));
                }
                foreach (var gr in g.Objs("kindDeclared").Where(k => decl.All(d => d.Int("seat") != k.Int("seat"))).GroupBy(k => k.Int("seat"))) lines.Add($"{Who(gr.Key)}: مشروع {gr.Select(k => k.Str("kind")).Join(" و")}");
            }
            if (g.IntN("balootSeat") is { } bs && (g.IntN("balootTrick") is not { } bt || _no <= bt)) lines.Add(Who(bs) + ": بلوت");
            var all = lines.Count == 0 ? "لا توجد مشاريع معلنة" : lines.Join(". "); return Phase == "playing" ? all + ". " + Tricks() : all;
        }
        public string Tricks()
        {
            var w = g.Ints("tricksWon"); var (a, b) = (w.GetOr(0), w.GetOr(1));
            return v.Me == null ? $"الأكلات: فريق {v.Name(0)} و{v.Name(2)} {a}، فريق {v.Name(1)} و{v.Name(3)} {b}" : $"الأكلات: لنا {(Me % 2 == 0 ? a : b)}، لهم {(Me % 2 == 0 ? b : a)}";
        }
        public string Turn()
        {
            if (Phase == "matchOver") return "انتهت المباراة"; var t = g.Int("turn"); var who = t == v.Me ? "دورك" : "دور " + v.Name(t);
            return Phase switch { "bidding" => who, "doubling" => MyTurn(g) ? "دورك تقرر الدبل" : "بانتظار قرار الدبل", "waraq" => MyTurn(g) ? "دورك: بس أو ورق" : $"بانتظار {v.Name(t)}: بس أو ورق", _ => who + " في اللعب" };
        }
        public string Kinds(int s) => !Revealing ? "" : g.Objs("declared").Where(d => d.Int("seat") == s).SelectMany(d => d.Strs("kinds")).Join(" + ");
        public List<Card> Faces(int s) => !Revealing ? new() : g.Objs("declared").Where(d => d.Int("seat") == s).SelectMany(d => Card.List(d.Arr("faces"))).ToList();
    }
    /// <summary>تحت اسم كل لاعب: وش اشترى، والدبل، والموزع وقت الشراء</summary>
    public static List<(string text, string? suit, bool pill)> Notes(JsonObject g, int seat)
    {
        var l = new List<(string, string?, bool)>(); var c = g.Obj("contract");
        if (c != null)
        {
            if (c.Int("buyer") == seat) l.Add(c.Str("mode") == "hokm" ? ((g.Int("bidRound", 1) == 2 || g.IntN("secondHokmSeat") == seat ? "حكم ثاني " : "حكم ") + Card.Suits.GetValueOrDefault(c.Str("trump"), ""), c.Str("trump"), true) : (c.Bool("qablak") ? "قبلك صن" : c.Int("qabaTo") != c.Int("buyer") ? "أشكل" : "صن", null, true));
            var d = g.Obj("doubling"); var lv = d.Int("level", 1); var gh = d.Bool("gahwa"); int? by = !gh && lv % 2 == 0 ? d.IntN("doubler") : c.Int("buyer");
            if ((lv > 1 || gh) && by == seat) l.Add(((gh ? "قهوة" : lv == 2 ? "دبل" : lv == 3 ? "ثري" : "فور") + (c.Str("mode") == "hokm" && !gh && d.IntN("lockPending") == null ? d.Bool("locked") ? " مقفل" : " مفتوح" : ""), null, true));
        }
        else if (g.Obj("pendingBuy") is { } pb && pb.Int("seat") == seat)
        {
            var s = g.Obj("hokmBid").Str("suit"); var k = pb.Bool("qablak") ? "qablak" : pb.Str("kind");
            l.Add(k switch { "sun" => ("صن", null, true), "ashkal" => ("أشكل", null, true), "qablak" => ("قبلك صن", null, true), "secondHokm" => ("حكم ثاني", null, true), _ => Card.Suits.TryGetValue(s, out var n) ? ("حكم " + n, s, true) : ("حكم", (string?)null, true) });
        }
        if (g.Int("dealer") == seat && g.Str("phase") is "bidding" or "doubling" && g.Int("dealer") == seat) l.Add(("الموزع", null, false));
        return l;
    }
}
