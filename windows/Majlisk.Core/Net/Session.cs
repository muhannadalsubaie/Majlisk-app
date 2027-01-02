using System.Text.Json.Nodes;
using Google.Cloud.Firestore;
using Google.Cloud.Firestore.V1;
namespace Majlisk;

public class Profile
{
    public string Username = ""; public long? Coins; public bool Loaded, Unlimited, ProAccess, Dev, Support; public long ProUntil; public int Terms;
    public bool IsPro => ProUntil > App.Now;
}

/// <summary>قراءة مباشرة من Firestore بنفس صلاحية اللاعب (قراءة بس، الكتابة من الخادم)</summary>
public static class Fire
{
    static FirestoreDb? _db;
    public static string? Emulator;
    public static FirestoreDb Db => _db ??= new FirestoreDbBuilder
    {
        ProjectId = FirebaseConfig.ProjectId,
        Endpoint = Emulator,
        ChannelCredentials = Emulator == null ? null : Grpc.Core.ChannelCredentials.Insecure,
        TokenAccessMethod = Emulator == null ? (_, _) => Auth.Token() : null,
        Settings = Emulator == null ? null : FirestoreSettings.GetDefault(),
    }.Build();
    public static void Reset() => _db = null;
    /// <summary>يستمع ويعيد المحاولة لحاله لو انقطع. الراجع يوقفه</summary>
    public static IDisposable Listen<T>(Func<Action<T>, FirestoreChangeListener> start, Action<T> got)
    {
        var l = new Loop(); App.Run(async () =>
        {
            var wait = 2000;
            while (!l.Stopped)
            {
                try
                {
                    await Auth.Token();
                    var fl = start(v => { wait = 2000; App.Post(() => { if (!l.Stopped) got(v); }); });
                    l.Stop = () => { try { _ = fl.StopAsync(); } catch { } };
                    if (l.Stopped) { l.Stop(); break; }
                    await fl.ListenerTask;
                }
                catch (Exception e) { Log.Add("fire " + e.GetType().Name + " " + (e as Grpc.Core.RpcException)?.StatusCode); if ((e as Grpc.Core.RpcException)?.StatusCode == Grpc.Core.StatusCode.Unauthenticated) { try { await Auth.Token(true); } catch { } } }
                if (l.Stopped) break;
                await Task.Delay(wait); wait = Math.Min(wait * 2, 30_000);
            }
        });
        return l;
    }
    class Loop : IDisposable { public bool Stopped; public Action? Stop; public void Dispose() { Stopped = true; Stop?.Invoke(); } }
    public static object? Plain(DocumentSnapshot d, string k) => d.ContainsField(k) ? d.GetValue<object?>(k) : null;
}

/// <summary>اللاعب الحالي وملفه، ويتحدث فور أي تغيير</summary>
public static class Session
{
    public static Profile? P { get; private set; }
    public static bool IsPro => P?.IsPro == true;
    static IDisposable? _doc;
    public static bool Ready => Auth.SignedIn && P is { Loaded: true } && P.Username != "" && P.Terms >= 1 && !Auth.NeedsVerification && !Hub.Locked;
    static bool _hubOn;
    public static void Demo(Profile p) { P = p; }
    public static void Begin()
    {
        End0();
        var uid = Auth.Uid; if (uid == null) return;
        P = Cached(uid) ?? new Profile();
        App.Run(async () =>
        {
            var r = await Api.Post("/profile/ensure");
            if (r.Int("gift") > 0) Say.It($"هدية: أُضيفت {r.Int("gift")} عملة إلى رصيدك");
        });
        _doc = Fire.Listen<DocumentSnapshot>(f => Fire.Db.Collection("users").Document(uid).Listen(f), d =>
        {
            if (Auth.Uid != uid) return;
            long L(string k) => Fire.Plain(d, k) switch { long l => l, double x => (long)x, _ => 0 };
            bool B(string k) => Fire.Plain(d, k) is true;
            P = new Profile { Username = Fire.Plain(d, "username") as string ?? "", Coins = d.ContainsField("coins") ? L("coins") : null, Loaded = d.Exists, Unlimited = B("unlimited"), ProUntil = L("proUntil"), ProAccess = B("proAccess"), Dev = B("dev"), Support = B("support"), Terms = (int)L("terms") };
            if (P.Loaded) Prefs.Set("profileCache", J.Of(("uid", uid), ("username", P.Username), ("coins", P.Coins ?? -1), ("unlimited", P.Unlimited), ("proUntil", P.ProUntil), ("proAccess", P.ProAccess), ("terms", P.Terms)));
            Changed();
        });
        Changed();
    }
    /// <summary>جاهز (له اسم ووافق على الشروط): نفتح مركز اللاعب فيبان متصل</summary>
    public static void Changed()
    {
        var on = Ready;
        if (on != _hubOn) { _hubOn = on; if (on) { Hub.Start(); Features.Refresh(); I18n.Sync(); Nav.Resume(); } else if (!Hub.Locked) Hub.Stop(); }
        App.Draw();
    }
    static Profile? Cached(string uid)
    {
        var o = J.Parse(Prefs.Get("profileCache")); if (o.Str("uid") != uid) return null;
        return new Profile { Username = o.Str("username"), Coins = o.Long("coins", -1) is >= 0 and var c ? c : null, Loaded = true, Unlimited = o.Bool("unlimited"), ProUntil = o.Long("proUntil"), ProAccess = o.Bool("proAccess"), Terms = o.Int("terms") };
    }
    static void End0() { _doc?.Dispose(); _doc = null; _hubOn = false; }
    public static void End() { End0(); P = null; Hub.Stop(); Hub.ClearLock(); Fire.Reset(); Prefs.Set("profileCache", null); }
}

/// <summary>النت: لو ما وصلنا الخادم نلعب محلي مع الروبوتات</summary>
public static class Net
{
    public static bool Online { get; private set; } = true;
    static bool _probing;
    public static void Set(bool v) { if (v == Online) return; Online = v; if (v) { Features.Refresh(); } Say.It(v ? "رجع الإنترنت" : "ما فيه إنترنت. تقدر تلعب مع الروبوتات"); App.Draw(); }
    public static void Init()
    {
        System.Net.NetworkInformation.NetworkChange.NetworkAvailabilityChanged += (_, _) => App.Post(Check);
        System.Net.NetworkInformation.NetworkChange.NetworkAddressChanged += (_, _) => App.Post(() => { Check(); TableConn.Here?.ReconnectNow(); });
        Check();
    }
    public static void Check()
    {
        if (_probing) return; _probing = true;
        App.Run(async () =>
        {
            var ok = false;
            for (var i = 0; i < 2 && !ok; i++)
            {
                try { using var c = new CancellationTokenSource(5000); using var r = await Api.Http.GetAsync(Api.Base + "/health", c.Token); ok = true; }
                catch { if (!Prefs.Staging && await Server.Failover(Server.MainApi)) ok = true; else if (i == 0) await Task.Delay(1500); }
            }
            _probing = false;
            App.Post(() => { Set(ok); if (!ok) App.After(10_000, Check); });
        });
    }
}

/// <summary>المزايا المفتوحة لهالحساب من الخادم</summary>
public static class Features
{
    public static bool Quick = true, Staging;
    public static List<string> Beta = new(Games.Beta), New = new(Games.New);
    public static void Init() { New = (Prefs.Get("newGames") ?? string.Join(",", Games.New)).Split(',').Where(Games.New.Contains).ToList(); Quick = Prefs.GetBool("quickCache", true); }
    static int _n;
    public static void Refresh()
    {
        var n = ++_n;
        App.Run(async () =>
        {
            foreach (var wait in new[] { 0, 3, 10, 30, 60 })
            {
                await Task.Delay(wait * 1000);
                if (n != _n || !Auth.SignedIn) return;
                JsonObject o;
                try { o = await Api.Get("/me/features"); }
                catch (ApiError e) when (e.Code == "staging") { App.Post(() => { Staging = false; Server.Use(false); }); return; }
                catch { continue; }
                App.Post(() =>
                {
                    Quick = o.Bool("quick"); Staging = o.Has("staging");
                    New = o.Strs("stagingGames").Where(Games.New.Contains).ToList();
                    Prefs.Set("quickCache", Quick); Prefs.Set("newGames", string.Join(",", New));
                    if (Prefs.Staging && !Staging) Server.Use(false);
                    App.Draw();
                });
                return;
            }
        });
    }
}
