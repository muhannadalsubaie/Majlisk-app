using System.Net.Http.Headers;
using System.Text;
using System.Text.Json.Nodes;
namespace Majlisk;

public class ApiError(string code, string message = "", bool beforeSend = false) : Exception(code)
{
    public string Code => code;
    public string ServerMessage => message;
    /// <summary>الخطأ صار قبل ما يوصل الطلب للخادم: آمن نعيده على العنوان الثاني</summary>
    public bool BeforeSend => beforeSend;
}

/// <summary>إعدادات Firebase العامة (نفس قيم الموقع، مو سرية)</summary>
public static class FirebaseConfig
{
    public const string ApiKey = "AIzaSyApAHHEomLEyRHg84ud_DmE1zbCcEhSSAg";
    public const string AuthDomain = "majlisk-87eef.firebaseapp.com";
    public const string ProjectId = "majlisk-87eef";
    public const string AppId = "1:152865871542:web:8104fea05808f05f4a7817";
}

public static class Server
{
    static readonly string[] Hosts = { "https://majlisk.app/api", "https://majlisk-api.majlisk.workers.dev/api" };
    static bool _alt;
    /// <summary>للفحص على خادم محلي</summary>
    public static string? Override;
    public static string MainApi => Override ?? Hosts[_alt ? 1 : 0];
    public const string StagingApi = "https://majlisk-api-staging.majlisk.workers.dev/api";
    static readonly SemaphoreSlim Gate = new(1, 1);
    public static async Task<bool> Failover(string failed)
    {
        if (Override != null) return false;
        await Gate.WaitAsync();
        try
        {
            if (failed != MainApi) return true;
            try { using var c = new CancellationTokenSource(8000); using var r = await Api.Http.GetAsync(Hosts[_alt ? 0 : 1] + "/ping", c.Token); } catch { return false; }
            _alt = !_alt; return true;
        }
        finally { Gate.Release(); }
    }
    public static void Use(bool staging)
    {
        if (staging == Prefs.Staging) return;
        Prefs.Staging = staging; Prefs.LastTable = null;
        Voice.Leave(true); Hub.Stop(); Hub.Start(); Features.Refresh();
        Say.It(staging ? "تحولت للخادم التجريبي. ما أحد في الخادم الأساسي يشوفك" : "رجعت للخادم الأساسي");
        App.Draw();
    }
}

public static class Api
{
    public const string AppGen = "4";
    public static string Base => Prefs.Staging ? Server.StagingApi : Server.MainApi;
    public static string Site => Server.MainApi.EndsWith("/api") ? Server.MainApi[..^4] : Server.MainApi;
    public static readonly HttpClient Http = Make();
    static HttpClient Make()
    {
        var c = new HttpClient(new SocketsHttpHandler { ConnectTimeout = TimeSpan.FromSeconds(15), PooledConnectionLifetime = TimeSpan.FromMinutes(5), AutomaticDecompression = System.Net.DecompressionMethods.All }) { Timeout = TimeSpan.FromSeconds(40) };
        c.DefaultRequestHeaders.Add("X-App-Gen", AppGen);
        return c;
    }
    public static Task<JsonObject> Post(string path, params (string, object?)[] body) => Send(HttpMethod.Post, path, J.Of(body), true);
    public static Task<JsonObject> Post(string path, JsonObject body) => Send(HttpMethod.Post, path, body, true);
    public static Task<JsonObject> PostPublic(string path, params (string, object?)[] body) => Send(HttpMethod.Post, path, J.Of(body), false);
    public static Task<JsonObject> Get(string path) => Send(HttpMethod.Get, path, null, true);
    public static async Task<byte[]?> Bytes(string path)
    {
        try
        {
            using var q = new HttpRequestMessage(HttpMethod.Get, Base + path);
            q.Headers.Authorization = new("Bearer", await Auth.Token());
            using var r = await Http.SendAsync(q);
            return r.IsSuccessStatusCode ? await r.Content.ReadAsByteArrayAsync() : null;
        }
        catch { return null; }
    }
    static async Task<JsonObject> Send(HttpMethod m, string path, JsonObject? body, bool auth)
    {
        var token = auth ? await Auth.Token() : null;
        var host = Base;
        try { return await Once(m, host + path, body, token); }
        catch (ApiError e) when (e.BeforeSend && !Prefs.Staging && host == Server.MainApi)
        {
            if (!await Server.Failover(host)) throw;
            return await Once(m, Server.MainApi + path, body, token);
        }
    }
    public static async Task<JsonObject> Once(HttpMethod m, string url, JsonObject? body, string? token)
    {
        using var q = new HttpRequestMessage(m, url);
        if (token != null) q.Headers.Authorization = new AuthenticationHeaderValue("Bearer", token);
        if (body != null) q.Content = new StringContent(body.Text(), Encoding.UTF8, "application/json");
        HttpResponseMessage r;
        try { r = await Http.SendAsync(q); }
        catch (HttpRequestException e) { throw new ApiError("network", "", e.HttpRequestError is HttpRequestError.NameResolutionError or HttpRequestError.ConnectionError or HttpRequestError.SecureConnectionError); }
        catch (TaskCanceledException) { throw new ApiError("network"); }
        using (r)
        {
            string text; try { text = await r.Content.ReadAsStringAsync(); } catch { throw new ApiError("network"); }
            var o = J.Parse(text) ?? new JsonObject();
            if (!r.IsSuccessStatusCode) throw new ApiError(o.StrN("error") ?? "http-" + (int)r.StatusCode, o.Str("message"));
            return o;
        }
    }
    public static string WsUrl(string path, string token) => "ws" + Base[4..] + path + "?token=" + Uri.EscapeDataString(token) + "&gen=" + AppGen;
}

/// <summary>اتصال مباشر بالخادم: يقرأ على خيط الواجهة، والإرسال بالترتيب</summary>
public sealed class Ws : IDisposable
{
    readonly System.Net.WebSockets.ClientWebSocket _s = new();
    readonly CancellationTokenSource _cts = new();
    readonly System.Threading.Channels.Channel<string> _out = System.Threading.Channels.Channel.CreateUnbounded<string>();
    public bool Open { get; private set; }
    public void Send(string t) => _out.Writer.TryWrite(t);
    public void Cancel() { try { _cts.Cancel(); } catch { } }
    public void Close() { _out.Writer.TryComplete(); }
    /// <summary>ينتهي لما ينقطع الاتصال</summary>
    public async Task Run(string path, string token, string extra, Action onOpen, Action<string> onText)
    {
        var host = Api.Base;
        _s.Options.SetRequestHeader("X-App-Gen", Api.AppGen);
        _s.Options.KeepAliveInterval = TimeSpan.FromSeconds(25);
        try
        {
            using var limit = CancellationTokenSource.CreateLinkedTokenSource(_cts.Token); limit.CancelAfter(20_000);
            await _s.ConnectAsync(new Uri(Api.WsUrl(path, token) + extra), limit.Token);
        }
        catch (Exception e)
        {
            Log.Add("ws " + path.Split('/').Last() + " " + e.GetType().Name + " " + (int)_s.HttpStatusCode);
            if ((int)_s.HttpStatusCode == 0 && !Prefs.Staging && !_cts.IsCancellationRequested) await Server.Failover(host);
            return;
        }
        Open = true; App.Post(() => { if (Open) onOpen(); });
        var pump = Pump();
        try
        {
            var buf = new byte[32768]; using var ms = new MemoryStream();
            while (true)
            {
                var r = await _s.ReceiveAsync(buf, _cts.Token);
                if (r.MessageType == System.Net.WebSockets.WebSocketMessageType.Close) break;
                ms.Write(buf, 0, r.Count);
                if (!r.EndOfMessage) continue;
                string? text;
                if (r.MessageType == System.Net.WebSockets.WebSocketMessageType.Text) text = Encoding.UTF8.GetString(ms.GetBuffer(), 0, (int)ms.Length);
                else text = Inflate(ms.ToArray());
                ms.SetLength(0);
                if (text != null) App.Post(() => onText(text));
            }
        }
        catch { }
        Open = false; _out.Writer.TryComplete(); Cancel();
        try { await pump; } catch { }
    }
    async Task Pump()
    {
        await foreach (var t in _out.Reader.ReadAllAsync(_cts.Token))
            await _s.SendAsync(Encoding.UTF8.GetBytes(t), System.Net.WebSockets.WebSocketMessageType.Text, true, _cts.Token);
        using var c = new CancellationTokenSource(2000);
        try { await _s.CloseOutputAsync(System.Net.WebSockets.WebSocketCloseStatus.NormalClosure, null, c.Token); } catch { }
        Cancel();
    }
    public static string? Inflate(byte[] d)
    {
        try { using var z = new System.IO.Compression.DeflateStream(new MemoryStream(d), System.IO.Compression.CompressionMode.Decompress); using var r = new StreamReader(z, Encoding.UTF8); return r.ReadToEnd(); } catch { return null; }
    }
    public void Dispose() { Cancel(); _s.Dispose(); }
}
