using System.Text.Encodings.Web;
using System.Text.Json;
using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>قراءة سهلة من JSON: اللي ناقص أو من نوع ثاني يرجع القيمة الافتراضية (مثل org.json في أندرويد)</summary>
public static class J
{
    public static readonly JsonSerializerOptions Opts = new() { Encoder = JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
    public static JsonObject? Parse(string? s) { try { return s == null ? null : JsonNode.Parse(s) as JsonObject; } catch { return null; } }
    public static JsonArray? ParseArr(string? s) { try { return s == null ? null : JsonNode.Parse(s) as JsonArray; } catch { return null; } }
    public static string Text(this JsonNode? n) => n?.ToJsonString(Opts) ?? "null";
    public static JsonObject Of(params (string, object?)[] p)
    {
        var o = new JsonObject();
        foreach (var (k, v) in p) o[k] = Node(v);
        return o;
    }
    public static JsonNode? Node(object? v) => v switch
    {
        null => null,
        JsonNode n => n.Parent == null ? n : n.DeepClone(),
        string s => JsonValue.Create(s),
        bool b => JsonValue.Create(b),
        int i => JsonValue.Create(i),
        long l => JsonValue.Create(l),
        double d => JsonValue.Create(d),
        float f => JsonValue.Create(f),
        IEnumerable<string> ss => new JsonArray(ss.Select(x => (JsonNode?)JsonValue.Create(x)).ToArray()),
        IEnumerable<int> xs => new JsonArray(xs.Select(x => (JsonNode?)JsonValue.Create(x)).ToArray()),
        _ => JsonSerializer.SerializeToNode(v, Opts),
    };
    static JsonNode? At(JsonNode? n, string k) => n is JsonObject o && o.TryGetPropertyValue(k, out var v) ? v : null;
    public static JsonObject? Obj(this JsonNode? n, string k) => At(n, k) as JsonObject;
    public static JsonArray? Arr(this JsonNode? n, string k) => At(n, k) as JsonArray;
    public static bool Has(this JsonNode? n, string k) => At(n, k) != null;
    public static string Str(this JsonNode? n, string k, string d = "") => AsStr(At(n, k)) ?? d;
    public static string? StrN(this JsonNode? n, string k) { var s = AsStr(At(n, k)); return string.IsNullOrEmpty(s) ? null : s; }
    public static int Int(this JsonNode? n, string k, int d = 0) => (int)(AsNum(At(n, k)) ?? d);
    public static int? IntN(this JsonNode? n, string k) => AsNum(At(n, k)) is double v ? (int)v : null;
    public static long Long(this JsonNode? n, string k, long d = 0) => (long)(AsNum(At(n, k)) ?? d);
    public static long? LongN(this JsonNode? n, string k) => AsNum(At(n, k)) is double v ? (long)v : null;
    public static double Num(this JsonNode? n, string k, double d = 0) => AsNum(At(n, k)) ?? d;
    public static bool Bool(this JsonNode? n, string k, bool d = false) => At(n, k) is JsonValue v && v.TryGetValue<bool>(out var b) ? b : d;
    public static string? AsStr(JsonNode? n)
    {
        if (n is not JsonValue v) return null;
        if (v.TryGetValue<string>(out var s)) return s;
        return v.ToJsonString();
    }
    public static double? AsNum(JsonNode? n)
    {
        if (n is not JsonValue v) return null;
        if (v.TryGetValue<JsonElement>(out var e))
            return e.ValueKind == JsonValueKind.Number ? e.GetDouble() : e.ValueKind == JsonValueKind.String && double.TryParse(e.GetString(), System.Globalization.CultureInfo.InvariantCulture, out var q) ? q : null;
        if (v.TryGetValue<int>(out var i)) return i;
        if (v.TryGetValue<long>(out var l)) return l;
        if (v.TryGetValue<double>(out var d)) return d;
        return v.TryGetValue<float>(out var f) ? f : null;
    }
    public static List<JsonObject> Objs(this JsonNode? n, string k) => Arr(n, k).Objs();
    public static List<JsonObject> Objs(this JsonArray? a) => a == null ? new() : a.OfType<JsonObject>().ToList();
    public static List<int> Ints(this JsonNode? n, string k) => Arr(n, k).Ints();
    public static List<int> Ints(this JsonArray? a) => a == null ? new() : a.Select(x => (int)(AsNum(x) ?? 0)).ToList();
    public static List<string> Strs(this JsonNode? n, string k) => Arr(n, k).Strs();
    public static List<string> Strs(this JsonArray? a) => a == null ? new() : a.Select(x => AsStr(x) ?? "").ToList();
    public static List<bool> Bools(this JsonNode? n, string k) => Arr(n, k) is { } a ? a.Select(x => x is JsonValue v && v.TryGetValue<bool>(out var b) && b).ToList() : new();
}

public static class Ex
{
    public static T? GetOr<T>(this IReadOnlyList<T> l, int i, T? d = default) => i >= 0 && i < l.Count ? l[i] : d;
    public static string Join(this IEnumerable<string> l, string sep = "، ") => string.Join(sep, l);
    public static IEnumerable<string> NotEmpty(this IEnumerable<string?> l) => l.Where(s => !string.IsNullOrEmpty(s))!;
    public static string Take(this string s, int n) => s.Length <= n ? s : s[..n];
}
