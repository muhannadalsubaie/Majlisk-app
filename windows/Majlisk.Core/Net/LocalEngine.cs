using System.Collections.Concurrent;
using Jint;
using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>اللعب بدون نت: نفس قوانين الخادم وروبوتاته (engine.js)، على خيط لحاله لأن تفكير الشطرنج والبلياردو ياخذ ثانية أو ثنتين</summary>
public class LocalEngine
{
    public const string Prefix = "local:";
    public static string MakeId(string kind, string variant) => $"{Prefix}{kind}:{variant}"; public static string QuickId(string kind) => $"{Prefix}{kind}:classic:quick";
    public static bool IsLocal(string? id) => id?.StartsWith(Prefix) == true;
    public static (string kind, string variant, bool quick) Parse(string id) { var p = id[Prefix.Length..].Split(':'); return (p[0], p.GetOr(1) ?? "classic", p.GetOr(2) == "quick"); }
    readonly BlockingCollection<Action> _q = new(); Jint.Engine? _js; volatile bool _closed;
    public LocalEngine()
    {
        var t = new Thread(() =>
        {
            try { _js = new Jint.Engine(); _js.Execute(System.Text.Encoding.UTF8.GetString(App.P.Asset("local/engine.js") ?? throw new FileNotFoundException("engine.js"))); }
            catch (Exception e) { Log.Add("engine " + e.Message); }
            foreach (var a in _q.GetConsumingEnumerable()) { if (_closed) break; try { a(); } catch (Exception e) { Log.Add("engine " + e.Message); } }
        }, 16 * 1024 * 1024) { IsBackground = true, Name = "engine" };
        t.Start();
    }
    void Call(string fn, object[] args, Action<List<string>, long> done)
    {
        if (_closed) return;
        _q.Add(() =>
        {
            var o = _js!.GetValue("MajliskLocal").AsObject(); var r = _js.Invoke(o.Get(fn), o, args);
            var l = J.ParseArr(r.IsString() ? r.ToString() : "[]").Strs(); var next = (long)_js.Invoke(o.Get("nextIn"), o, Array.Empty<object>()).ToObject()!.ToDouble();
            App.Post(() => { if (!_closed) done(l, next); });
        });
    }
    public void Create(JsonObject user, string kind, string variant, bool quick, Action<List<string>, long> done) => Call("create", new object[] { user.Text(), kind, variant, quick }, done);
    public void Message(string raw, Action<List<string>, long> done) => Call("message", new object[] { raw }, done);
    public void Tick(Action<List<string>, long> done) => Call("tick", Array.Empty<object>(), done);
    public void Close() { _closed = true; _q.CompleteAdding(); }
}
static class JsEx { public static double ToDouble(this object o) => Convert.ToDouble(o); }
