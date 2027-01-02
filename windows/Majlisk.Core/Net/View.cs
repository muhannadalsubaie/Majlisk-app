using System.Text.Json.Nodes;
namespace Majlisk;

public readonly record struct Card(string Suit, string Rank)
{
    public static readonly Dictionary<string, string> Suits = new() { ["S"] = "سبيت", ["H"] = "هاص", ["C"] = "شريا", ["D"] = "ديمن" }, Symbols = new() { ["S"] = "♠", ["H"] = "♥", ["C"] = "♣", ["D"] = "♦" },
        Ranks = new() { ["A"] = "أكة", ["K"] = "شايب", ["Q"] = "بنت", ["J"] = "ولد" };
    public static string RankName(string r) => Ranks.GetValueOrDefault(r, r);
    public string Label => RankName(Rank) + " " + Suits.GetValueOrDefault(Suit, "");
    public JsonObject Json => J.Of(("suit", Suit), ("rank", Rank));
    public static Card? From(JsonNode? o) => o is JsonObject ? new Card(o.Str("suit"), o.Str("rank")) : null;
    public static List<Card> List(JsonArray? a) => a.Objs().Select(o => From(o)!.Value).ToList();
    static readonly string[] Hand = { "S", "D", "C", "H" }, Order = { "A", "K", "Q", "J", "10", "9", "8", "7" };
    /// <summary>من اليسار لليمين، مثل الجوال: هاص يمين، والأكبر يمين</summary>
    public static List<Card> Sort(IEnumerable<Card> h) => h.OrderBy(c => Array.IndexOf(Hand, c.Suit)).ThenBy(c => -Array.IndexOf(Order, c.Rank)).ToList();
}
public record SeatInfo(string Name, bool Bot, bool Away);
public record VoiceMember(string Uid, string Name, string Session, bool Muted, bool Mic, bool Blocked);

/// <summary>حالة الطاولة مثل ما يرسلها الخادم لهذا اللاعب. اللعبة نفسها تنقرأ من Json مباشرة</summary>
public class TableView(JsonObject o)
{
    public readonly JsonObject O = o; public readonly long At = App.Now;
    public string Id => O.Str("id"); public string Owner => O.Str("ownerUid"); public string OwnerName => O.Str("ownerName"); public string Title => O.Str("title");
    public bool Private => O.Bool("isPrivate"); public int? Me => O.IntN("mySeat"); public string Kind => O.Str("kind", "baloot"); public string Variant => O.Str("variant", "classic");
    List<SeatInfo?>? _seats; public List<SeatInfo?> Seats => _seats ??= (O.Arr("seats") ?? new()).Select(s => s is JsonObject x ? new SeatInfo(x.Str("username"), x.Bool("isBot"), x.Bool("away")) : null).ToList();
    List<string>? _uids; public List<string> Uids => _uids ??= O.Strs("seatUids");
    public string Name(int s) => Seats.GetOr(s)?.Name ?? $"مقعد {s + 1}";
    public string Uid(int s) => Uids.GetOr(s) ?? "";
    public List<(string uid, string name)> Spectators => O.Objs("spectators").Select(x => (x.Str("uid"), x.Str("username"))).ToList();
    public static List<VoiceMember> ParseVoice(JsonArray? a) => a.Objs().Select(x => new VoiceMember(x.Str("uid"), x.Str("username"), x.Str("sessionId"), x.Bool("muted"), x.Bool("mic"), x.Bool("blocked"))).ToList();
    public List<VoiceMember> Voice => ParseVoice(O.Arr("voice")); public List<string> VoiceBlocked => O.Strs("voiceBlocked");
    public JsonObject? Game => O.Obj("game"); public JsonObject? Domino => O.Obj("domino"); public JsonObject? Jackaroo => O.Obj("jackaroo"); public JsonObject? Ludo => O.Obj("ludo"); public JsonObject? Cards => O.Obj("cards");
    /// <summary>حركات ونصوص هذا اللاعب: للورق داخل cards، وللباقي بجنب الحالة</summary>
    public JsonObject Ui => (Cards != null ? Cards.Obj("ui") : O.Obj("ui")) ?? new JsonObject();
    public bool HasGame => Game != null || Domino != null || Jackaroo != null || Ludo != null || Cards != null;
    public bool Playing => Game != null && Game.Str("phase") != "matchOver" || Domino != null && Domino.Str("phase") != "matchOver" || Jackaroo?.Str("phase") == "playing" || Ludo != null && Ludo.Str("phase") != "over" || Cards != null && !Cards.Bool("over");
    public bool Over => HasGame && !Playing;
    public JsonObject Opt => O.Obj("options") ?? new JsonObject();
    public List<int> StartCounts => O.Ints("startCounts") is { Count: > 0 } l ? l : new() { 4 };
    public int ClockLimit => O.Obj("clock").Int("limit"); public int? ClockSeat => O.Obj("clock").IntN("seat");
    public long? Deadline => O.Obj("clock").LongN("remainingMs") is { } ms ? At + ms : null;
    public JsonObject? ChessClock => O.Obj("chessClock");
    public JsonObject? Tour => O.Obj("tour"); public JsonObject? Wait => O.Obj("wait"); public JsonObject? Quick => O.Obj("quick");
    public bool TourPlayer => Tour.Bool("player");
    public bool VoiceAllowed => Tour == null || !TourPlayer || Tour.Bool("voice"); public bool ChatAllowed => Tour == null || Tour.Bool("chat", true);
    public bool Pinned => O.Bool("pinned"); public bool AllPro => O.Bool("allPro");
    Dictionary<int, int>? _lv; public Dictionary<int, int> Levels => _lv ??= O.Objs("levels").GroupBy(x => x.Int("seat")).ToDictionary(g => g.Key, g => g.First().Int("lvl"));
    public string? LevelName(int s) => Seats.GetOr(s)?.Bot == true ? null : Levels.TryGetValue(s, out var l) ? Games.Levels.GetOr(l) : null;
    public Dictionary<int, string> Stickers => O.Objs("stickers").GroupBy(x => x.Int("seat")).ToDictionary(g => g.Key, g => g.Last().Str("id"));
    public bool MyTurn => Game != null ? Baloot.MyTurn(Game) : Ui.Bool("myTurn");
    /// <summary>المقعد اللي عليه الدور (-1 = ما فيه)</summary>
    public int Turn => !Playing ? -1 : Game != null ? Game.Int("turn") : Domino != null ? Domino.Int("turn") : Jackaroo != null ? Jackaroo.Int("turn") : Ludo != null ? Ludo.Int("turn") : Ui.Objs("seats").FirstOrDefault(x => x.Bool("turn")) is { } t ? t.Int("seat") : -1;
    public TableView With(Action<JsonObject> f) { var c = (JsonObject)O.DeepClone(); if (c.Obj("clock") is { } k && k.Has("remainingMs")) k["remainingMs"] = Math.Max(0, k.Long("remainingMs") - (App.Now - At)); if (c.Obj("chessClock") is { } h && h.IntN("side") is { } sd && h.Arr("left") is { } a && sd < a.Count) a[sd] = Math.Max(0, (long)(J.AsNum(a[sd]) ?? 0) - (App.Now - At)); f(c); return new TableView(c); }
}

public record TableRow(string Id, string OwnerName, bool Private, int Players, int People, string Status, string Kind, string Variant, List<(string name, string role)> Members, string Score, bool Locked, string Title, int Seats, string TourTitle, string TourVs, bool Quick)
{
    public bool IsTour => TourTitle != "";
    public string Label => IsTour ? TourTitle : Quick ? "⚡ اللعب السريع" : string.IsNullOrWhiteSpace(Title) ? "طاولة " + OwnerName : Title;
    public string MembersText
    {
        get
        {
            if (Members.Count == 0) return "القائمة غير متوفرة الحين";
            var p = Members.Where(m => m.role != "spectator").Select(m => m.role == "bot" ? m.name + " (روبوت)" : m.name).ToList(); var s = Members.Where(m => m.role == "spectator").Select(m => m.name).ToList();
            return new[] { p.Count == 0 ? "ما فيه لاعبين" : "اللاعبين: " + p.Join(), s.Count == 0 ? "ما فيه مشاهدين" : "المشاهدين: " + s.Join(), Status == "playing" ? Score : null }.NotEmpty().Join("\n");
        }
    }
    public static TableRow Of(string id, Func<string, object?> g)
    {
        string S(string k) => g(k) as string ?? ""; bool B(string k) => g(k) is true; int I(string k) => g(k) switch { long l => (int)l, double d => (int)d, int i => i, _ => 0 };
        var t = J.Parse(g("tour") as string); var sides = t.Strs("sides");
        return new TableRow(id, S("ownerName"), B("isPrivate") && t == null, I("players"), I("people"), S("status"), S("kind") is { Length: > 0 } k ? k : "baloot", S("variant") is { Length: > 0 } v ? v : "classic",
            J.ParseArr(g("members") as string).Objs().Select(o => (o.Str("name"), o.Str("role"))).ToList(), S("score"), B("locked") && !(I("gen") is >= 1 and <= 4), S("title"), I("seats"),
            t == null ? "" : "🏆 " + t.Str("name") + (t.Str("label").Trim() is { Length: > 0 } l ? " · " + l : ""), sides.Count == 2 ? $"{sides[0]} ضد {sides[1]}" : "", B("quick"));
    }
    public static TableRow Of(JsonObject o) => Of(o.Str("id"), k => o.TryGetPropertyValue(k, out var n) && n is JsonValue v ? v.TryGetValue<bool>(out var b) ? b : J.AsNum(v) is { } d && v.GetValueKind() == System.Text.Json.JsonValueKind.Number ? d : J.AsStr(v) : null);
}
