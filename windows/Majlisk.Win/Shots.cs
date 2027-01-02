using System.Windows;
using System.Windows.Automation.Peers;
using System.Windows.Media;
using System.Windows.Media.Imaging;
namespace Majlisk;
/// <summary>فحص آلي: يفتح الصفحات والطاولات، يصورها، ويكتب اللي يسمعه قارئ الشاشة</summary>
public static class Shots
{
    public static async void Run(Win w, string dir, string[] only)
    {
        Directory.CreateDirectory(dir); var log = new List<string>(); Say.Spoken += s => log.Add("   قال: " + s); var bad = 0;
        try
        {
            await Task.Delay(1500); foreach (var (name, go) in Scenes.All())
            {
                if (only.Length > 0 && !only.Any(name.StartsWith)) continue; var t = App.Now;
                try { log.Add("== " + name); await go(); w.UpdateLayout(); await Task.Delay(350); Snap(w, Path.Combine(dir, name + ".png")); Win.Reader = true; App.Draw(); await Task.Delay(120); var peer = UIElementAutomationPeer.CreatePeerForElement((UIElement)((System.Windows.Controls.Grid)w.Content).Children[0]); Dump(peer, 0, log); if (System.Windows.Input.Keyboard.FocusedElement is Box f) log.Add("   التركيز: " + Box.Full(f.Node)); Win.Reader = false; } catch (Exception e) { bad++; log.Add("FAIL " + e); }
                Console.WriteLine($"{name} {App.Now - t}ms");
            }
        }
        catch (Exception e) { bad++; log.Add("FAIL " + e); }
        File.WriteAllLines(Path.Combine(dir, "reader.txt"), log); var lf = Path.Combine(App.P.DataDir, "log.txt"); if (File.Exists(lf)) File.Copy(lf, Path.Combine(dir, "log.txt"), true); Environment.Exit(bad > 0 ? 3 : 0);
    }
    static void Snap(Win w, string f) { var c = (FrameworkElement)w.Content; var dpi = 1.0; var r = new RenderTargetBitmap((int)(w.ActualWidth * dpi), (int)(w.ActualHeight * dpi), 96, 96, PixelFormats.Pbgra32); var v = new DrawingVisual(); using (var d = v.RenderOpen()) d.DrawRectangle(new VisualBrush(c) { Stretch = Stretch.None, AlignmentX = AlignmentX.Left, AlignmentY = AlignmentY.Top }, null, new Rect(0, 0, c.ActualWidth * ((ScaleTransform)c.LayoutTransform).ScaleX, c.ActualHeight * ((ScaleTransform)c.LayoutTransform).ScaleY)); r.Render(v); var e = new PngBitmapEncoder(); e.Frames.Add(BitmapFrame.Create(r)); using var s = File.Create(f); e.Save(s); }
    static void Dump(AutomationPeer p, int depth, List<string> o)
    {
        if (p.IsControlElement() && p.GetName() is { Length: > 0 } n) o.Add(new string(' ', 2) + p.GetAutomationControlType() + ": " + n + (p.GetHelpText() is { Length: > 0 } h ? " [" + h + "]" : "") + (p.IsEnabled() ? "" : " (غير متاح)"));
        foreach (var c in p.GetChildren() ?? new()) Dump(c, depth + 1, o);
    }
}
