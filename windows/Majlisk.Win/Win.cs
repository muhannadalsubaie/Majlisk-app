using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Windows;
using System.Windows.Automation;
using System.Windows.Automation.Peers;
using System.Windows.Automation.Provider;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Threading;
namespace Majlisk;
public class Platform(Dispatcher d) : IPlatform
{
    readonly SoundMixer _snd = new(); readonly VoiceIo _voice = new(); bool _dirty; System.Windows.Forms.NotifyIcon? _tray;
    public void Invalidate() { if (!d.CheckAccess()) { d.BeginInvoke(Invalidate); return; } if (_dirty) return; _dirty = true; d.BeginInvoke(DispatcherPriority.Render, () => { _dirty = false; Win.Me?.Render(); }); }
    public void Post(Action a) => d.BeginInvoke(() => { try { a(); } catch (Exception e) { Log.Add("ui " + e); } });
    class T : IDisposable { public DispatcherTimer? D; public bool Off; public void Dispose() { Off = true; D?.Stop(); } }
    public IDisposable After(double ms, Action a) { var t = new T(); void Go() { if (t.Off) return; t.D = new DispatcherTimer(DispatcherPriority.Normal, d) { Interval = TimeSpan.FromMilliseconds(Math.Max(1, ms)) }; t.D.Tick += (_, _) => { t.D.Stop(); if (!t.Off) try { a(); } catch (Exception e) { Log.Add("timer " + e); } }; t.D.Start(); } if (d.CheckAccess()) Go(); else d.BeginInvoke(Go); return t; }
    public void Speak(string text, bool cut) { if (!d.CheckAccess()) { d.BeginInvoke(() => Speak(text, cut)); return; } Win.Me?.Speak(text, cut); }
    public bool ReaderOn => Win.Reader;
    public void Play(string n, double at, double g, double r, double p) => _snd.Play(n, at, g, r, p); public void StopSounds() => _snd.Stop();
    public void OpenUrl(string url) { if (url.StartsWith("https://") || url.StartsWith("http://localhost:") || url.StartsWith("mailto:")) try { Process.Start(new ProcessStartInfo(url) { UseShellExecute = true }); } catch (Exception e) { Log.Add("url " + e.Message); } }
    public void CopyText(string t) { try { Clipboard.SetText(t); } catch { } }
    public void Notify(string title, string text) => Post(() =>
    {
        if (Win.Me is not { } w || w.IsActive) return; Win.Flash(new WindowInteropHelper(w).Handle); if (!Prefs.GetBool("winNotify", true)) return;
        _tray ??= new System.Windows.Forms.NotifyIcon { Icon = System.Drawing.Icon.ExtractAssociatedIcon(Environment.ProcessPath!), Text = "مجلسك" }; _tray.Visible = true; _tray.BalloonTipClicked -= Show; _tray.BalloonTipClicked += Show; _tray.ShowBalloonTip(6000, I18n.Tr(title), I18n.Tr(text), System.Windows.Forms.ToolTipIcon.None);
    });
    void Show(object? s, EventArgs e) => Win.Me?.Front(); public void HideTray() { if (_tray != null) _tray.Visible = false; }
    public byte[]? Asset(string path) { using var s = typeof(Platform).Assembly.GetManifestResourceStream(path); if (s == null) return null; var b = new byte[s.Length]; s.ReadExactly(b); return b; }
    public string DataDir { get; } = Directory.CreateDirectory(Environment.GetEnvironmentVariable("MAJLISK_DATA") ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Majlisk")).FullName;
    public string DeviceHardwareId { get { try { var g = Microsoft.Win32.Registry.GetValue(@"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", "") as string ?? ""; return Convert.ToHexString(SHA256.HashData(System.Text.Encoding.UTF8.GetBytes("majlisk" + g)))[..32].ToLower(); } catch { return Prefs.DeviceId; } } }
    public byte[] Protect(byte[] x) => ProtectedData.Protect(x, null, DataProtectionScope.CurrentUser); public byte[] Unprotect(byte[] x) => ProtectedData.Unprotect(x, null, DataProtectionScope.CurrentUser);
    public IVoiceAudio Audio => _voice; public void Exit() => Post(() => Win.Me?.Close());
    public bool Focus(string key) => Win.Me?.FocusKey(key) == true;
    public byte[]? PickImage(int side, bool square)
    {
        var f = new Microsoft.Win32.OpenFileDialog { Filter = "JPG, PNG|*.jpg;*.jpeg;*.png;*.bmp;*.webp" }; if (f.ShowDialog(Win.Me) != true) return null;
        try
        {
            System.Windows.Media.Imaging.BitmapSource b = System.Windows.Media.Imaging.BitmapFrame.Create(new Uri(f.FileName), System.Windows.Media.Imaging.BitmapCreateOptions.None, System.Windows.Media.Imaging.BitmapCacheOption.OnLoad);
            if (square) { var s = Math.Min(b.PixelWidth, b.PixelHeight); b = new System.Windows.Media.Imaging.CroppedBitmap(b, new Int32Rect((b.PixelWidth - s) / 2, (b.PixelHeight - s) / 2, s, s)); }
            var k = Math.Min(1, (double)side / Math.Max(b.PixelWidth, b.PixelHeight)); if (k < 1) b = new System.Windows.Media.Imaging.TransformedBitmap(b, new ScaleTransform(k, k));
            var e = new System.Windows.Media.Imaging.JpegBitmapEncoder { QualityLevel = 85 }; e.Frames.Add(System.Windows.Media.Imaging.BitmapFrame.Create(b)); using var m = new MemoryStream(); e.Save(m); return m.ToArray();
        }
        catch (Exception e) { Log.Add("pick " + e.Message); return null; }
    }
}
public class Win : Window
{
    public static Win? Me; public static FlowDirection Dir => I18n.Rtl ? FlowDirection.RightToLeft : FlowDirection.LeftToRight; public static bool Motion => SystemParameters.ClientAreaAnimation && !Reader; public static bool Reader;
    [DllImport("user32")] static extern bool SystemParametersInfo(int a, int b, ref int c, int d); [DllImport("dwmapi")] static extern int DwmSetWindowAttribute(IntPtr h, int a, ref int v, int s);
    [StructLayout(LayoutKind.Sequential)] struct FL { public int S; public IntPtr H; public int F, C, T; } [DllImport("user32")] static extern bool FlashWindowEx(ref FL f); public static void Flash(IntPtr h) { var f = new FL { S = Marshal.SizeOf<FL>(), H = h, F = 2 | 12, C = 5 }; FlashWindowEx(ref f); }
    readonly Grid _host = new(); Box? _root; readonly ScaleTransform _sc = new(1, 1); int _serial = -1; readonly Dictionary<int, WeakReference<IInputElement>> _back = new(); int _dlg; bool _wasLight;
    public Win()
    {
        Title = "مجلسك"; MinWidth = 720; MinHeight = 480; Width = 1366; Height = 800; WindowStartupLocation = WindowStartupLocation.CenterScreen; UseLayoutRounding = true; FontFamily = Paint.Font; Language = System.Windows.Markup.XmlLanguage.GetLanguage("ar-SA"); Icon = new System.Windows.Media.Imaging.BitmapImage(new Uri("pack://application:,,,/app.ico"));
        Content = _host; _host.LayoutTransform = _sc; SizeChanged += (_, _) => App.Draw(); _host.Focusable = false; Background = Brushes.Black; TextOptions.SetTextFormattingMode(this, TextFormattingMode.Ideal); InputMethod.SetIsInputMethodEnabled(this, true);
        PreviewKeyDown += Keys0; Activated += (_, _) => { Detect(); TableConn.Here?.ReconnectNow(); (App.P as Platform)?.HideTray(); }; SourceInitialized += (_, _) => Bar();
        Closing += (_, _) => { try { Voice.Leave(true); Prefs.Flush(); (App.P as Platform)?.HideTray(); } catch { } };
    }
    public void Front() { if (WindowState == WindowState.Minimized) WindowState = WindowState.Normal; Show(); Activate(); }
    void Bar() { var h = new WindowInteropHelper(this).Handle; var on = Th.Bright ? 0 : 1; DwmSetWindowAttribute(h, 20, ref on, 4); var c = Convert.ToInt32(Th.Deep[^6..], 16); c = (c >> 16) | (c & 0xff00) | (c & 255) << 16; DwmSetWindowAttribute(h, 35, ref c, 4); }
    static void Detect() { var v = 0; SystemParametersInfo(0x46, 0, ref v, 0); var r = v != 0 || AutomationPeer.ListenerExists(AutomationEvents.AutomationFocusChanged); if (r != Reader) { Reader = r; App.Draw(); } }
    public void Render()
    {
        if (!Reader) Detect(); var w = Math.Max(300, (Content as FrameworkElement)!.ActualWidth * _sc.ScaleX); var h = Math.Max(300, _host.ActualHeight * _sc.ScaleY); if (_host.ActualWidth < 1) { w = 1350; h = 760; }
        var s = Math.Clamp(Math.Min(w / 1180, h / 700), .62, 2.4) * Prefs.GetInt("zoom", 100) / 100; if (Math.Abs(s - _sc.ScaleX) > .004) _sc.ScaleX = _sc.ScaleY = s; Frame.W = w / s; Frame.H = h / s;
        FlowDirection = Dir; var light = Th.Bright; if (light != _wasLight || _serial < 0) { _wasLight = light; Bar(); }
        var focus = Keyboard.FocusedElement as FrameworkElement; var inside = focus != null && _root != null && _root.IsAncestorOf(focus); var before = inside ? All(_root!) : null; var idx = before?.FindIndex(b => b == focus || b.IsAncestorOf(focus!)) ?? -1; var fb = idx >= 0 ? before![idx] : null; var group = fb == null ? null : VisualTreeHelper.GetParent(fb) as FlexPanel;
        N n; try { n = Frame.Build(); } catch (Exception e) { Log.Add("build " + e); return; }
        if (_root == null || !_root.Patch(n)) { _root = new Box(n); _root.Apply(n, true); _host.Children.Clear(); _host.Children.Add(_root); }
        Title = I18n.Tr(Frame.Title);
        if (_serial != Nav.Serial)
        {
            var first = _serial < 0; _serial = Nav.Serial; var d = Nav.Dialogs.Count; var up = d > _dlg; if (up && focus != null) _back[d] = new(focus); WeakReference<IInputElement>? wr = null; if (d < _dlg) _back.Remove(_dlg, out wr); _dlg = d;
            Dispatcher.BeginInvoke(DispatcherPriority.Loaded, () => { if (wr != null && wr.TryGetTarget(out var t) && t is FrameworkElement { IsVisible: true, IsEnabled: true } e && _root.IsAncestorOf(e)) { e.Focus(); return; } FocusFirst(); });
        }
        else if (fb != null && !(fb.IsVisible && _root.IsAncestorOf(fb) && fb.Focusable)) Dispatcher.BeginInvoke(DispatcherPriority.Loaded, () =>
        {
            // العنصر اللي عليه التركيز راح (انلعبت الورقة): نروح لجاره
            if (Keyboard.FocusedElement is FrameworkElement k && k != this && _root.IsAncestorOf(k) && k.IsVisible) return; var all = All(_root); if (all.Count == 0) { Focus(); return; } var at = Math.Clamp(idx, 0, all.Count - 1);
            if (group != null && all.FirstOrDefault(b => VisualTreeHelper.GetParent(b) == group && all.IndexOf(b) >= at) is { } near) near.Focus(); else if (group != null && all.LastOrDefault(b => VisualTreeHelper.GetParent(b) == group) is { } l) l.Focus(); else if (all.FirstOrDefault(b => b.Node.Default) is { } df) df.Focus(); else all[at].Focus();
        });
    }
    static List<Box> All(Box root)
    {
        var l = new List<Box>(); void Go(DependencyObject o) { if (o is Box b) { if (b.Node.Inert || !b.IsVisible && b.IsLoaded) return; if (b.Focusable && b.Node.Enabled | b.Node.Click != null || b.Node.Kind is K.Input or K.Slider) { l.Add(b); return; } } for (var i = 0; i < VisualTreeHelper.GetChildrenCount(o); i++) Go(VisualTreeHelper.GetChild(o, i)); } Go(root); return l;
    }
    static bool FocusBox(Box b) => b.Node.Kind == K.Input ? (b.Child is Grid g ? g.Children[1] : b.Child).Focus() : b.Node.Kind == K.Slider ? b.Child.Focus() : b.Focus();
    public void FocusFirst() { if (_root == null) return; var l = All(_root); var b = l.FirstOrDefault(x => x.Node.Default) ?? l.FirstOrDefault(x => x.Node.Click != null || x.Node.Focusable || x.Node.Kind == K.Input) ?? l.FirstOrDefault(); if (b != null) FocusBox(b); else Focus(); }
    /// <summary>ينقل التركيز لعنصر باسمه (الشطرنج، ورقة بالرقم)</summary>
    public bool FocusKey(string key) { if (_root == null || key != "chat" && Keyboard.FocusedElement is TextBox { Text.Length: > 0 }) return false; var b = All(_root).FirstOrDefault(x => x.Node.Key == key); return b != null && FocusBox(b); }
    /// <summary>
    /// مصدر إعلانات ثابت مربوط بالنافذة نفسها. كان الإعلان يطلع من عنصر في الشاشة وعبر عدّاد المستمعين في WPF:
    /// لو انبنت الشاشة من جديد، أو نقص العدّاد لأن برنامج ثاني فصل، يسكت الناطق لين ينقفل التطبيق
    /// </summary>
    class Sayer(IntPtr h) : IRawElementProviderSimple
    {
        public ProviderOptions ProviderOptions => ProviderOptions.ServerSideProvider; public object? GetPatternProvider(int id) => null; public object? GetPropertyValue(int id) => null;
        public IRawElementProviderSimple HostRawElementProvider => AutomationInteropProvider.HostProviderFromHandle(h);
    }
    Sayer? _say;
    public void Speak(string text, bool cut) { if (Nvda.Running) { if (IsActive) Nvda.Say(text, cut); } else SpeakUia(text, cut); }
    public void SpeakUia(string text, bool cut)
    {
        try
        {
            if (!AutomationInteropProvider.ClientsAreListening) return; var h = new WindowInteropHelper(this).Handle; if (h == IntPtr.Zero) return;
            AutomationInteropProvider.RaiseAutomationEvent(AutomationElementIdentifiers.NotificationEvent, _say ??= new Sayer(h), new NotificationEventArgs(AutomationNotificationKind.Other, cut ? AutomationNotificationProcessing.ImportantMostRecent : AutomationNotificationProcessing.All, text, "majlisk"));
        }
        catch (Exception e) { Log.Add("say " + e.GetType().Name + " " + e.Message); }
    }
    // ───── لوحة المفاتيح ─────
    static string KeyName(System.Windows.Input.Key k) => k switch { >= System.Windows.Input.Key.D0 and <= System.Windows.Input.Key.D9 => ((int)(k - System.Windows.Input.Key.D0)).ToString(), >= System.Windows.Input.Key.NumPad0 and <= System.Windows.Input.Key.NumPad9 => ((int)(k - System.Windows.Input.Key.NumPad0)).ToString(), System.Windows.Input.Key.Return => "Enter", System.Windows.Input.Key.Escape => "Esc", _ => k.ToString() };
    void Keys0(object s, KeyEventArgs e)
    {
        var k = e.Key == System.Windows.Input.Key.System ? e.SystemKey : e.Key == System.Windows.Input.Key.ImeProcessed ? e.ImeProcessedKey : e.Key; var m = Keyboard.Modifiers; if (k is System.Windows.Input.Key.LeftCtrl or System.Windows.Input.Key.RightCtrl or System.Windows.Input.Key.LeftShift or System.Windows.Input.Key.RightShift or System.Windows.Input.Key.LeftAlt or System.Windows.Input.Key.RightAlt or System.Windows.Input.Key.Tab) return; if ((m & ModifierKeys.Windows) != 0 || (m & ModifierKeys.Alt) != 0) return;
        if (Press(new Key(KeyName(k), (m & ModifierKeys.Control) != 0, (m & ModifierKeys.Shift) != 0))) e.Handled = true;
    }
    public bool Press(Key k)
    {
        if (_root == null) return false; var f = Keyboard.FocusedElement as FrameworkElement; var typing = f is TextBox or PasswordBox; if (f is MenuItem or System.Windows.Controls.ContextMenu) return false; if (f is Slider && (k.Name is "Left" or "Right" or "Up" or "Down") && !k.Ctrl) return false;
        if (typing && !(k.Name is "Esc" || k.Name.Length is 2 or 3 && k.Name[0] == 'F' && char.IsDigit(k.Name[1]) || k.Ctrl && k.Name.Length == 1 && char.IsDigit(k.Name[0]) || k.Name is "Up" or "Down" && !k.Ctrl)) return false;
        if (k.Name == "Apps" || k.Name == "F10" && k.Shift) return (f as Box)?.Menu() == true;
        for (DependencyObject? o = f != null && _root.IsAncestorOf(f) ? f : Deep(_root); o != null; o = VisualTreeHelper.GetParent(o)) if (o is Box { Node: { Keys: { } h, Inert: false } } && h(k)) return true;
        if (f is Box b && b.Node.Click != null && !k.Ctrl && k.Name is "Enter" or "Space" && f is Box { Node.Click: not null } q) { q.Press(); return true; }
        if (!k.Ctrl && !k.Shift && k.Name is "Left" or "Right" or "Up" or "Down" && !k.Ctrl) { Move(k.Name, f); return true; }
        if (k.Name is "Home" or "End" && !typing) { var l = All(_root); if (l.Count > 0) FocusBox(k.Name == "Home" ? l[0] : l[^1]); return true; }
        return Frame.Keys(k);
    }
    /// <summary>ما فيه تركيز: نبدأ من أعمق صفحة أو نافذة لها مفاتيح</summary>
    static DependencyObject Deep(Box r) { DependencyObject best = r; void Go(DependencyObject o) { if (o is Box b) { if (b.Node.Inert) return; if (b.Node.Keys != null) best = b; } for (var i = 0; i < VisualTreeHelper.GetChildrenCount(o); i++) Go(VisualTreeHelper.GetChild(o, i)); } Go(r); return best; }
    void Move(string d, FrameworkElement? f)
    {
        var l = All(_root!); if (l.Count == 0) return; var i = f == null ? -1 : l.FindIndex(b => b == f || b.IsAncestorOf(f)); if (i < 0) { FocusFirst(); return; }
        Rect R(Box b) { try { return b.TransformToAncestor(_host).TransformBounds(new Rect(0, 0, b.ActualWidth, b.ActualHeight)); } catch { return Rect.Empty; } }
        // الإحداثيات تنعكس في العربي: نقلبها عشان «يمين» يصير يمين الشاشة
        var me = R(l[i]); if (I18n.Rtl) me = Flip(me); Box? best = null; var bs = double.MaxValue;
        foreach (var b in l)
        {
            if (b == l[i]) continue; var r = R(b); if (r.IsEmpty) continue; if (I18n.Rtl) r = Flip(r); var dx = r.X + r.Width / 2 - me.X - me.Width / 2; var dy = r.Y + r.Height / 2 - me.Y - me.Height / 2; double a, c;
            switch (d) { case "Right": a = dx; c = Gap(r.Top, r.Bottom, me.Top, me.Bottom); break; case "Left": a = -dx; c = Gap(r.Top, r.Bottom, me.Top, me.Bottom); break; case "Down": a = dy; c = Gap(r.Left, r.Right, me.Left, me.Right); break; default: a = -dy; c = Gap(r.Left, r.Right, me.Left, me.Right); break; }
            if (a < 4) continue; if (d is "Left" or "Right" && c > 4) continue; var score = a + c * 3; if (score < bs) { bs = score; best = b; }
        }
        if (best == null) { var j = d is "Left" or "Down" == I18n.Rtl || d == "Down" ? i + 1 : d is "Right" or "Up" == I18n.Rtl || d == "Up" ? i - 1 : d == "Right" ? i + 1 : i - 1; if (j < 0 || j >= l.Count) return; best = l[j]; } FocusBox(best);
        static double Gap(double a0, double a1, double b0, double b1) => a1 < b0 ? b0 - a1 : b1 < a0 ? a0 - b1 : 0;
    }
    Rect Flip(Rect r) => new(_host.ActualWidth - r.Right, r.Y, r.Width, r.Height);
}
public static class Start
{
    [STAThread] public static int Main(string[] args)
    {
        using var one = new Mutex(true, "Majlisk.One", out var mine); var check = Array.IndexOf(args, "--check"); var shots = check >= 0 ? check : Array.IndexOf(args, "--shots"); using var wake = new EventWaitHandle(false, EventResetMode.AutoReset, "Majlisk.Wake"); if (!mine && shots < 0) { wake.Set(); return 0; }
        var app = new Application { ShutdownMode = ShutdownMode.OnMainWindowClose }; var p = new Platform(app.Dispatcher); App.P = p; Prefs.Init(); I18n.Init();
        AppDomain.CurrentDomain.UnhandledException += (_, e) => Log.Add("fatal " + e.ExceptionObject); app.DispatcherUnhandledException += (_, e) => { Log.Add("ui " + e.Exception); e.Handled = shots < 0; }; TaskScheduler.UnobservedTaskException += (_, e) => e.SetObserved();
        app.Resources.MergedDictionaries.Add(Paint.Styles()); var w = Win.Me = new Win(); NumberSubstitution.SetSubstitution(w, NumberSubstitutionMethod.European); w.Loaded += (_, _) => { Frame.Start(shots >= 0); App.Draw(); if (check >= 0) Check.Run(w, args[check + 1], args.Skip(check + 2).ToArray()); else if (shots >= 0) Shots.Run(w, args[shots + 1], args.Skip(shots + 2).ToArray()); };
        new Thread(() => { while (true) { wake.WaitOne(); app.Dispatcher.BeginInvoke(w.Front); } }) { IsBackground = true }.Start(); return app.Run(w);
    }
}
