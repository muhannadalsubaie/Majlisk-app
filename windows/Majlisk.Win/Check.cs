using System.Reflection;
using System.Windows;
using System.Windows.Automation;
using System.Windows.Automation.Peers;
namespace Majlisk;
/// <summary>فحص آلي على ويندوز حقيقي: --check voice المنفذ السيناريو، و --check say (مع NVDA شغال وسجله مفتوح)</summary>
public static class Check
{
    public static async void Run(Win w, string what, string[] a)
    {
        Console.SetOut(new StreamWriter(Console.OpenStandardOutput(), new System.Text.UTF8Encoding(false)) { AutoFlush = true });
        var bad = false; try { if (what == "voice") bad = !await Call(a[0], a[1]); else await Said(w); } catch (Exception e) { Console.WriteLine("ERROR " + e); bad = true; }
        var lf = Path.Combine(App.P.DataDir, "log.txt"); if (File.Exists(lf)) Console.WriteLine(File.ReadAllText(lf)); Console.Out.Flush(); Environment.Exit(bad ? 1 : 0);
    }
    /// <summary>كل رسالة تنقال مرتين: old بالطريقة القديمة و new بالجديدة، بعد كل شي ممكن يغيّر الشاشة</summary>
    static async Task Said(Win w)
    {
        var n = 0; var root = typeof(Win).GetField("_root", BindingFlags.NonPublic | BindingFlags.Instance)!;
        async Task Two(string at)
        {
            n++; w.Activate(); await Task.Delay(700); var r = (UIElement)root.GetValue(w)!; (UIElementAutomationPeer.FromElement(r) ?? UIElementAutomationPeer.CreatePeerForElement(r)).RaiseNotificationEvent(AutomationNotificationKind.Other, AutomationNotificationProcessing.All, $"oldway {n}", "majlisk"); await Task.Delay(900);
            w.SpeakUia($"newway {n}", n % 2 == 0); await Task.Delay(900); w.Speak($"direct {n}", n % 2 == 1); Console.WriteLine($"{n} {at} reader {Win.Reader} notify {AutomationPeer.ListenerExists(AutomationEvents.Notification)} active {w.IsActive} nvda {Nvda.Running}"); await Task.Delay(900);
        }
        await Task.Delay(2500); await Two("home"); Nav.Go(Page.Settings); await Two("settings"); Nav.Go(Page.Home); await Two("home");
        foreach (var (name, go) in Scenes.All().Where(s => s.Item1.Contains("ludo") || s.Item1.Contains("lono") || s.Item1.Contains("baloot")).Take(2)) { await go(); await Two(name); }
        // برنامج ثاني يستخدم نفس خدمة القراءة ثم يطلع
        for (var i = 0; i < 1; i++)
        {
            var p = System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("powershell", "-NoProfile -Command \"Add-Type -AssemblyName UIAutomationClient,UIAutomationTypes; $h=[System.Windows.Automation.AutomationEventHandler]{}; $r=[System.Windows.Automation.AutomationElement]::RootElement; [System.Windows.Automation.Automation]::AddAutomationEventHandler([System.Windows.Automation.InvokePattern]::InvokedEvent,$r,'Subtree',$h); Start-Sleep 2; [System.Windows.Automation.Automation]::RemoveAllEventHandlers()\"") { UseShellExecute = false, CreateNoWindow = true })!;
            await Task.Delay(1500); await Two("other client"); await p.WaitForExitAsync(); await Two("client left");
        }
        // قائمة الخيارات (نافذة ثانية لحالها) تنفتح وتنقفل
        for (var i = 0; i < 2; i++)
        {
            var m = new System.Windows.Controls.ContextMenu { PlacementTarget = w }; m.Items.Add(new System.Windows.Controls.MenuItem { Header = "item" }); m.IsOpen = true; await Task.Delay(900); m.IsOpen = false; await Task.Delay(400); await Two("menu closed");
        }
        Nav.Go(Page.Friends); await Task.Delay(500); await Two("friends");
        // البرنامج يعلّق لحظات والقارئ يسأله عن العنصر
        foreach (var ms in new[] { 3000, 12000 }) { Nav.Go(Nav.Now == Page.Home ? Page.Settings : Page.Home); await Task.Delay(60); Thread.Sleep(ms); await Task.Delay(1500); await Two("hang " + ms); }
        // لعبة حقيقية ضد الكمبيوتر: كل إعلان طلع من اللعبة لازم يوصل للقارئ
        var said = new List<string>(); void Hear(string s) => said.Add(s); Nav.Open(LocalEngine.MakeId("lono", "classic")); await Task.Delay(2500); var c = Nav.Conn!; for (var s = 1; s < (c.View?.Seats.Count ?? 4) && s < 4; s++) if (c.View?.Seats[s] == null) c.Send("addBot", ("seat", s)); Say.Spoken += Hear; c.Send("start", ("turnLimit", 0));
        for (var i = 0; i < 14; i++) { await Task.Delay(1500); if (c.View?.MyTurn == true && AutoPlay.Live().FirstOrDefault(n => (n.Name ?? "").StartsWith("اسحب") || (n.Key ?? "").StartsWith("h:") && n.Click != null) is { } q) q.Click!(); }
        Say.Spoken -= Hear; Console.WriteLine("game said " + said.Count); foreach (var s in said) Console.WriteLine("GAME " + s); await Two("after game");
        w.WindowState = WindowState.Minimized; await Task.Delay(1500); w.Front(); await Two("restored");
    }
    static async Task<bool> Call(string port, string sc)
    {
        WebEngine.Extra = " --use-fake-device-for-media-stream --allow-loopback-in-peer-connection"; WebEngine.Warm(); for (var i = 0; i < 240 && WebEngine.Pid == 0; i++) await Task.Delay(250);
        Server.Override = "http://127.0.0.1:" + port; void Priv(string n, object v) => typeof(Auth).GetField(n, BindingFlags.NonPublic | BindingFlags.Static)!.SetValue(null, v); string Sid() => typeof(Voice).GetField("_sid", BindingFlags.NonPublic | BindingFlags.Static)!.GetValue(null) as string ?? "";
        typeof(Auth).GetProperty("Uid")!.SetValue(null, "me"); Priv("_refresh", "r"); Priv("_id", "t"); Priv("_exp", App.Now + 3_600_000);
        var who = new List<string>(); var k = 0; var ok = true; var t0 = App.Now; Say.Spoken += s => Console.WriteLine("   said: " + s); using var http = new HttpClient();
        void Feed() => Voice.Sync(who.Select(u => new VoiceMember(u, u, "x" + u, false, true, false)).Prepend(new VoiceMember("me", "me", Sid(), Voice.Muted, !Voice.Muted, false)).ToList(), "t1");
        async Task Show(string n, bool want = true) { await Task.Delay(3500); await WebEngine.Levels(); await Task.Delay(400); if (!Voice.Joined && want) ok = false; Console.WriteLine($"[{(App.Now - t0) / 1000}s] {n}: joined {Voice.Joined} muted {Voice.Muted} re {Voice.Reconnecting} page {await WebEngine.Levels()} sfu {await http.GetStringAsync(Server.Override + "/stats")}"); }
        Voice.Join("t1"); for (var i = 0; i < 60 && !Voice.Joined; i++) await Task.Delay(250); Feed(); await Show("join");
        foreach (var c in sc)
        {
            if (c == 'l') { who.Add("p" + ++k); Feed(); await Show("speaker in"); } else if (c == 'x' && who.Count > 0) { who.RemoveAt(0); Feed(); await Show("speaker out"); }
            else if (c == 'm') { Voice.SetMuted(!Voice.Muted); await Task.Delay(2000); Feed(); await Show("mic"); } else if (c == 'w') { await Task.Delay(15_000); await Show("wait"); }
            else if (c == 'k') { System.Diagnostics.Process.GetProcessById((int)WebEngine.Pid).Kill(); for (var i = 0; i < 80 && !(Voice.Joined && !Voice.Reconnecting); i++) await Task.Delay(250); await Task.Delay(500); Feed(); await Show("engine killed"); }
        }
        return ok;
    }
}
