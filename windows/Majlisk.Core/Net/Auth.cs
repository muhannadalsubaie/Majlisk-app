using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>
/// الدخول بنفس حسابات الجوال (Firebase): بريد وكلمة مرور، أو Google وApple من المتصفح.
/// المفتاح اللي يجدد الدخول محفوظ مشفّر بحساب ويندوز، وكلمة المرور ما تنحفظ أبداً.
/// </summary>
public static class Auth
{
    public static string? Uid { get; private set; }
    public static string Email { get; private set; } = "";
    public static bool EmailVerified { get; private set; }
    public static bool PasswordAccount { get; private set; }
    public static long CreatedAt { get; private set; }
    static string? _refresh, _id; static long _exp;
    static readonly SemaphoreSlim Gate = new(1, 1);
    /// <summary>للفحص على محاكي محلي</summary>
    public static string IdentityHost = "https://identitytoolkit.googleapis.com", TokenHost = "https://securetoken.googleapis.com";
    static string AuthFile => Path.Combine(App.P.DataDir, "account.bin");
    public static bool SignedIn => Uid != null;

    public static void Init()
    {
        try
        {
            if (!File.Exists(AuthFile)) return;
            var o = J.Parse(Encoding.UTF8.GetString(App.P.Unprotect(File.ReadAllBytes(AuthFile)))); if (o == null) return;
            _refresh = o.StrN("r"); Uid = _refresh == null ? null : o.StrN("u"); Email = o.Str("e");
            EmailVerified = o.Bool("v"); PasswordAccount = o.Bool("p"); CreatedAt = o.Long("c");
        }
        catch { }
    }
    static void Save()
    {
        try
        {
            if (Uid == null) { File.Delete(AuthFile); return; }
            File.WriteAllBytes(AuthFile, App.P.Protect(Encoding.UTF8.GetBytes(J.Of(("r", _refresh), ("u", Uid), ("e", Email), ("v", EmailVerified), ("p", PasswordAccount), ("c", CreatedAt)).Text())));
        }
        catch { }
    }
    static async Task<JsonObject> Call(string method, params (string, object?)[] body)
    {
        using var q = new HttpRequestMessage(HttpMethod.Post, $"{IdentityHost}/v1/accounts:{method}?key={FirebaseConfig.ApiKey}") { Content = new StringContent(J.Of(body).Text(), Encoding.UTF8, "application/json") };
        if (method == "sendOobCode") q.Headers.Add("X-Firebase-Locale", "ar");
        return await Raw(q);
    }
    static async Task<JsonObject> Raw(HttpRequestMessage q)
    {
        HttpResponseMessage r;
        try { r = await Api.Http.SendAsync(q); } catch { throw new ApiError("network"); }
        using (r)
        {
            var o = J.Parse(await r.Content.ReadAsStringAsync()) ?? new JsonObject();
            if (r.IsSuccessStatusCode) return o;
            var m = o.Obj("error").Str("message", "http-" + (int)r.StatusCode);
            throw new ApiError(m.Split(' ')[0]);
        }
    }
    public static async Task<string> Token(bool fresh = false)
    {
        if (_refresh == null) throw new ApiError("unauthenticated");
        if (!fresh && _id != null && App.Now < _exp) return _id;
        await Gate.WaitAsync();
        try
        {
            if (!fresh && _id != null && App.Now < _exp) return _id;
            var was = _refresh ?? throw new ApiError("unauthenticated");
            using var q = new HttpRequestMessage(HttpMethod.Post, $"{TokenHost}/v1/token?key={FirebaseConfig.ApiKey}") { Content = new FormUrlEncodedContent(new Dictionary<string, string> { ["grant_type"] = "refresh_token", ["refresh_token"] = was }) };
            JsonObject o;
            try { o = await Raw(q); }
            catch (ApiError e) when (e.Code is "TOKEN_EXPIRED" or "USER_DISABLED" or "USER_NOT_FOUND" or "INVALID_REFRESH_TOKEN")
            {
                // كلمة المرور تغيرت أو الحساب انحذف: يرجع لشاشة الدخول
                App.Post(() => { if (_refresh == was) SignedOut(); });
                throw new ApiError("unauthenticated");
            }
            if (_refresh != was) throw new ApiError("unauthenticated");
            Take(o.Str("id_token"), o.Str("refresh_token"), o.Long("expires_in", 3600));
            return _id!;
        }
        finally { Gate.Release(); }
    }
    static void Take(string id, string refresh, long secs)
    {
        _id = id; _refresh = refresh; _exp = App.Now + (secs - 300) * 1000;
        var c = Claims(id);
        EmailVerified = c.Bool("email_verified"); Email = c.Str("email", Email);
        Save();
    }
    static JsonObject? Claims(string jwt)
    {
        try { var p = jwt.Split('.')[1].Replace('-', '+').Replace('_', '/'); return J.Parse(Encoding.UTF8.GetString(Convert.FromBase64String(p.PadRight((p.Length + 3) / 4 * 4, '=')))); } catch { return null; }
    }
    static async Task Entered(JsonObject o)
    {
        Take(o.Str("idToken"), o.Str("refreshToken"), o.Long("expiresIn", 3600));
        var uid = o.StrN("localId") ?? Claims(_id!).Str("user_id");
        try { await Lookup(); } catch { }
        Uid = uid; Save();
        App.Post(() => { Session.Begin(); App.Draw(); });
    }
    static async Task Lookup()
    {
        var o = await Call("lookup", ("idToken", _id));
        if (o.Objs("users").FirstOrDefault() is not { } u) return;
        CreatedAt = u.Long("createdAt"); EmailVerified = u.Bool("emailVerified"); Email = u.Str("email", Email);
        PasswordAccount = u.Objs("providerUserInfo").Any(p => p.Str("providerId") == "password");
    }
    public static async Task SignIn(string email, string password)
    {
        if (password.Length == 0) throw new ApiError("missing-password");
        await Entered(await Call("signInWithPassword", ("email", email), ("password", password), ("returnSecureToken", true)));
    }
    public static async Task SignUp(string name, string email, string password)
    {
        if (Usernames.Validate(name) is { } bad) throw new ApiError(bad);
        if (password.Length == 0) throw new ApiError("missing-password");
        var check = await Api.PostPublic("/username/available", ("username", name));
        if (!check.Bool("available")) throw new ApiError(check.Str("error", "taken"));
        await Entered(await Call("signUp", ("email", email), ("password", password), ("returnSecureToken", true)));
        await SendVerification();
        try { await Api.Post("/profile/username", ("username", name)); } catch { }
    }
    public static async Task ResetPassword(string email)
    {
        if (email.Length == 0) throw new ApiError("INVALID_EMAIL");
        await Call("sendOobCode", ("requestType", "PASSWORD_RESET"), ("email", email));
    }
    public static async Task SendVerification() { try { await Call("sendOobCode", ("requestType", "VERIFY_EMAIL"), ("idToken", await Token())); } catch { } }
    public static bool NeedsVerification => Uid != null && !EmailVerified && PasswordAccount && CreatedAt >= 1_793_318_400_000;
    public static async Task<bool> CheckVerified()
    {
        try { await Token(); await Lookup(); if (EmailVerified) await Token(true); Save(); } catch { }
        return EmailVerified;
    }
    public static void SignedOut()
    {
        Uid = null; _id = null; _refresh = null; Email = ""; Prefs.ClaimedUid = null; Prefs.LastTable = null; Save();
        Voice.Leave(true); Nav.Reset(); Session.End(); App.Draw();
    }

    static readonly Dictionary<string, string> Errors = new()
    {
        ["INVALID_LOGIN_CREDENTIALS"] = "البريد أو كلمة المرور غير صحيحة", ["INVALID_PASSWORD"] = "البريد أو كلمة المرور غير صحيحة", ["EMAIL_NOT_FOUND"] = "البريد أو كلمة المرور غير صحيحة",
        ["INVALID_EMAIL"] = "البريد الإلكتروني غير صالح", ["MISSING_EMAIL"] = "البريد الإلكتروني غير صالح", ["EMAIL_EXISTS"] = "هذا البريد مسجّل مسبقاً، سجّل الدخول بدلاً من ذلك",
        ["WEAK_PASSWORD"] = "كلمة المرور قصيرة — 6 أحرف على الأقل", ["TOO_MANY_ATTEMPTS_TRY_LATER"] = "محاولات كثيرة، حاول بعد قليل", ["OPERATION_NOT_ALLOWED"] = "طريقة الدخول هذه غير مفعّلة بعد",
        ["cancelled"] = "تم إغلاق نافذة الدخول", ["missing-password"] = "أدخل كلمة المرور", ["network"] = "تعذّر الاتصال بالإنترنت", ["USER_DISABLED"] = "هذا الحساب موقوف",
        ["account-exists"] = "بريد هذا الحساب مسجّل بطريقة دخول أخرى، ادخل بها",
    };
    public static string Message(Exception e) => Errors.GetValueOrDefault((e as ApiError)?.Code ?? "") ?? Usernames.Errors.GetValueOrDefault((e as ApiError)?.Code ?? "") ?? "حدث خطأ، حاول مرة أخرى";

    // ───── Google وApple: المتصفح يفتح صفحة صغيرة من التطبيق نفسه على هذا الجهاز، وترجع النتيجة له بس ─────
    static CancellationTokenSource? _browser;
    public static void CancelBrowser() => _browser?.Cancel();
    public static async Task Browser(string provider)
    {
        _browser?.Cancel(); var cts = _browser = new CancellationTokenSource(TimeSpan.FromMinutes(5));
        var nonce = Convert.ToHexString(RandomNumberGenerator.GetBytes(24)).ToLowerInvariant();
        HttpListener? l = null; var port = 0;
        for (var i = 0; i < 20 && l == null; i++)
        {
            port = RandomNumberGenerator.GetInt32(49200, 64000);
            var t = new HttpListener(); t.Prefixes.Add($"http://localhost:{port}/");
            try { t.Start(); l = t; } catch { }
        }
        if (l == null) throw new ApiError("network");
        using var stop = cts.Token.Register(() => { try { l.Stop(); } catch { } });
        App.P.OpenUrl($"http://localhost:{port}/?s={nonce}");
        JsonObject? got = null;
        try
        {
            while (got == null)
            {
                HttpListenerContext c;
                try { c = await l.GetContextAsync(); } catch { throw new ApiError("cancelled"); }
                // الصفحة ما تنفتح ولا تستقبل شي إلا بالرمز العشوائي اللي فتحناها به، ومن نفس العنوان
                var okHost = c.Request.Headers["Host"] == $"localhost:{port}";
                if (!okHost || c.Request.QueryString["s"] != nonce) { c.Response.StatusCode = 404; c.Response.Close(); continue; }
                if (c.Request.HttpMethod == "POST" && c.Request.Url!.AbsolutePath == "/done" && c.Request.Headers["Origin"] == $"http://localhost:{port}" && c.Request.ContentLength64 is > 0 and < 20_000)
                {
                    using var rd = new StreamReader(c.Request.InputStream, Encoding.UTF8); got = J.Parse(await rd.ReadToEndAsync());
                    c.Response.StatusCode = 204; c.Response.Close(); break;
                }
                var html = Encoding.UTF8.GetBytes(Page(provider, nonce));
                c.Response.ContentType = "text/html; charset=utf-8"; c.Response.Headers["Cache-Control"] = "no-store"; c.Response.Headers["Referrer-Policy"] = "no-referrer";
                c.Response.ContentLength64 = html.Length; await c.Response.OutputStream.WriteAsync(html); c.Response.Close();
            }
        }
        finally { try { l.Close(); } catch { } }
        if (got.StrN("refresh") is not { } refresh) throw new ApiError(got.Str("error").Contains("different-credential") ? "account-exists" : got.Str("error").Contains("popup-closed") ? "cancelled" : "failed");
        // ما نثق باللي جا من الصفحة إلا بعد ما يجدده خادم الدخول نفسه
        using var q = new HttpRequestMessage(HttpMethod.Post, $"{TokenHost}/v1/token?key={FirebaseConfig.ApiKey}") { Content = new FormUrlEncodedContent(new Dictionary<string, string> { ["grant_type"] = "refresh_token", ["refresh_token"] = refresh }) };
        var o = await Raw(q);
        await Entered(J.Of(("idToken", o.Str("id_token")), ("refreshToken", o.Str("refresh_token")), ("expiresIn", o.Str("expires_in", "3600")), ("localId", o.Str("user_id"))));
    }
    static string Page(string provider, string nonce)
    {
        string T(string s) => WebUtility.HtmlEncode(I18n.Tr(s));
        var name = provider == "apple" ? "Apple" : "Google";
        return $$"""
<!doctype html><html lang="{{I18n.Lang}}" dir="{{(I18n.Rtl ? "rtl" : "ltr")}}"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>{{T("مجلسك")}}</title>
<style>body{background:#0b0f14;color:#f4efe2;font:20px 'Segoe UI',Tahoma,sans-serif;display:grid;place-items:center;min-height:100vh;margin:0;text-align:center}button{font:bold 20px 'Segoe UI',Tahoma;background:#d9b45a;color:#2a1e05;border:0;border-radius:12px;padding:14px 32px;cursor:pointer}button:focus{outline:3px solid #fff}</style>
<main><h1>{{T("مجلسك")}}</h1><p id="m" role="status">{{T("اضغط الزر لتكمل الدخول")}}</p><button id="b" autofocus>{{T("الدخول بحساب " + name)}}</button></main>
<script type="module">
import { initializeApp } from 'https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js';
import { initializeAuth, inMemoryPersistence, browserPopupRedirectResolver, signInWithPopup, GoogleAuthProvider, OAuthProvider } from 'https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js';
const auth = initializeAuth(initializeApp({ apiKey: '{{FirebaseConfig.ApiKey}}', authDomain: '{{FirebaseConfig.AuthDomain}}', projectId: '{{FirebaseConfig.ProjectId}}', appId: '{{FirebaseConfig.AppId}}' }), { persistence: inMemoryPersistence, popupRedirectResolver: browserPopupRedirectResolver });
auth.languageCode = '{{I18n.Lang}}';
const m = document.getElementById('m'), b = document.getElementById('b');
b.onclick = async () => {
  b.disabled = true;
  let out;
  try {
    const p = {{(provider == "apple" ? "new OAuthProvider('apple.com')" : "new GoogleAuthProvider()")}};
    {{(provider == "apple" ? "p.addScope('email'); p.addScope('name');" : "p.setCustomParameters({ prompt: 'select_account' });")}}
    const r = await signInWithPopup(auth, p);
    out = { refresh: r.user.refreshToken };
  } catch (e) {
    if (e.code === 'auth/popup-closed-by-user' || e.code === 'auth/cancelled-popup-request' || e.code === 'auth/popup-blocked') { m.textContent = {{System.Text.Json.JsonSerializer.Serialize(I18n.Tr("ما كمل الدخول. اضغط الزر مرة ثانية"))}}; b.disabled = false; b.focus(); return; }
    out = { error: String(e.code || e) };
  }
  await fetch('/done?s={{nonce}}', { method: 'POST', body: JSON.stringify(out) });
  m.textContent = out.refresh ? {{System.Text.Json.JsonSerializer.Serialize(I18n.Tr("تم. ارجع لبرنامج مجلسك، وتقدر تقفل هذي الصفحة"))}} : {{System.Text.Json.JsonSerializer.Serialize(I18n.Tr("تعذّر الدخول. ارجع لبرنامج مجلسك وحاول مرة ثانية"))}};
  b.remove();
};
</script></html>
""";
    }
}

public static class Usernames
{
    static readonly System.Text.RegularExpressions.Regex Allowed = new("^[ء-غف-يa-zA-Z0-9٠-٩_]+$"), Marks = new("[\u064B-\u065F\u0670\u0640]");
    public static readonly Dictionary<string, string> Errors = new()
    {
        ["too-short"] = "اسم المستخدم قصير — 3 أحرف على الأقل", ["too-long"] = "اسم المستخدم طويل — 16 حرفاً كحد أقصى",
        ["invalid-chars"] = "استخدم حروفاً عربية أو إنجليزية أو أرقاماً أو _ فقط، بدون مسافات", ["only-underscores"] = "يجب أن يحتوي اسم المستخدم على حرف أو رقم",
        ["taken"] = "اسم المستخدم مأخوذ، جرّب اسماً آخر", ["already-set"] = "لديك اسم مستخدم مسبقاً", ["bad-word"] = "الاسم فيه كلمة غير لائقة، اختر اسماً آخر",
    };
    public static string? Validate(string raw)
    {
        var n = Marks.Replace(raw.Trim(), "");
        return n.Length < 3 ? "too-short" : n.Length > 16 ? "too-long" : !Allowed.IsMatch(n) ? "invalid-chars" : n.All(c => c == '_') ? "only-underscores" : null;
    }
}
