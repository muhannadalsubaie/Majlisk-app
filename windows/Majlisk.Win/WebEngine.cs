using System.Windows;
using Microsoft.Web.WebView2.Core;
namespace Majlisk;
/// <summary>محرك الصوت: WebView2 (موجود في ويندوز) مخفي بدون نافذة. ما يفتح أي موقع، بس الصفحة الصغيرة اللي داخل البرنامج</summary>
public static class WebEngine
{
    const string Home = "https://voice.majlisk.app/"; static CoreWebView2Controller? _c; static Task<bool>? _start; static WebPeer? _peer; static bool _bad; static int _fails; public static string Extra = "";
    public static void Warm() { if (!_bad) Application.Current.Dispatcher.BeginInvoke(() => _start ??= Open()); }
    public static async Task<IVoicePeer?> Peer()
    {
        var d = Application.Current.Dispatcher; if (_bad) return null;
        var t = await d.InvokeAsync(() => _start ??= Open()); if (await Task.WhenAny(t, Task.Delay(12_000)) != t) { Log.Add("voice engine slow"); return null; } var ok = await t; if (!ok) { _start = null; if (++_fails >= 2) _bad = true; return null; }
        _fails = 0; return _peer = new WebPeer(s => d.BeginInvoke(() => { try { _c?.CoreWebView2.PostWebMessageAsString(s); } catch (Exception e) { Log.Add("voice post " + e.Message); _peer?.Died(); } }));
    }
    static async Task<bool> Open()
    {
        try
        {
            var w = System.Diagnostics.Stopwatch.StartNew(); var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(App.P.DataDir, "voice"), new CoreWebView2EnvironmentOptions("--autoplay-policy=no-user-gesture-required --disable-features=WebRtcHideLocalIpsWithMdns --disable-background-timer-throttling --disable-renderer-backgrounding" + Extra));
            // ‎-3: نافذة رسائل بس، ما تطلع على الشاشة ولا لقارئ الشاشة
            var c = await env.CreateCoreWebView2ControllerAsync(new IntPtr(-3)); var v = c.CoreWebView2; v.Settings.AreDevToolsEnabled = false; v.Settings.AreDefaultContextMenusEnabled = false; v.Settings.IsGeneralAutofillEnabled = false;
            v.PermissionRequested += (_, e) => { e.Handled = true; e.SavesInProfile = true; e.State = e.PermissionKind == CoreWebView2PermissionKind.Microphone && e.Uri.StartsWith(Home) ? CoreWebView2PermissionState.Allow : CoreWebView2PermissionState.Deny; };
            v.AddWebResourceRequestedFilter("*", CoreWebView2WebResourceContext.All); var page = WebPeer.Page.Replace("<script>", "<script>const send = (o) => window.chrome.webview.postMessage(JSON.stringify(o)); window.chrome.webview.addEventListener('message', (e) => take(JSON.parse(e.data)));", StringComparison.Ordinal);
            v.WebResourceRequested += (_, e) => e.Response = e.Request.Uri == Home ? env.CreateWebResourceResponse(new MemoryStream(System.Text.Encoding.UTF8.GetBytes(page)), 200, "OK", "Content-Type: text/html; charset=utf-8") : env.CreateWebResourceResponse(null, 404, "No", "");
            v.WebMessageReceived += (_, e) => { var s = e.TryGetWebMessageAsString(); _peer?.Receive(s); };
            v.ProcessFailed += (_, e) => { Log.Add("voice engine " + e.ProcessFailedKind); if (e.ProcessFailedKind is not (CoreWebView2ProcessFailedKind.BrowserProcessExited or CoreWebView2ProcessFailedKind.RenderProcessExited)) return; if (_c == c) { _c = null; _start = null; } try { c.Close(); } catch { } _peer?.Died(); };
            var done = new TaskCompletionSource<bool>(); v.NavigationCompleted += (_, e) => done.TrySetResult(e.IsSuccess); v.Navigate(Home); if (await Task.WhenAny(done.Task, Task.Delay(10_000)) != done.Task || !await done.Task) throw new Exception("page");
            _c = c; Log.Add($"voice engine {env.BrowserVersionString} {w.ElapsedMilliseconds}ms"); return true;
        }
        catch (Exception e) { Log.Add("voice engine " + e.GetType().Name + " " + e.Message); return false; }
    }
    public static async Task<string> Levels() => _c == null ? "" : await _c.CoreWebView2.ExecuteScriptAsync("JSON.stringify(window.L||[]); levels().then(x=>window.L=x), JSON.stringify(window.L||[])");
    public static uint Pid => _c?.CoreWebView2.BrowserProcessId ?? 0;
}
