using System.Globalization;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Documents;
using System.Windows.Media;
using System.Windows.Media.Imaging;
namespace Majlisk;
public static class Paint
{
    public static readonly FontFamily Font = new("Segoe UI, Tahoma, Segoe UI Emoji"); static readonly Dictionary<string, Brush> B = new(); static readonly Dictionary<string, BitmapSource?> I = new();
    /// <summary>الأرقام مثل الجوال: 0-9 لو النص كتبها كذا، وما تنقلب حسب لغة ويندوز</summary>
    public static readonly NumberSubstitution Digits = new(NumberCultureSource.Override, System.Globalization.CultureInfo.GetCultureInfo("en-US"), NumberSubstitutionMethod.European);
    /// <summary>شريط التمرير: رفيع وذهبي هادي</summary>
    public static System.Windows.ResourceDictionary Styles() => (System.Windows.ResourceDictionary)System.Windows.Markup.XamlReader.Parse("""
        <ResourceDictionary xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation" xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml">
          <Style x:Key="Blank" TargetType="RepeatButton"><Setter Property="Focusable" Value="False"/><Setter Property="Template"><Setter.Value><ControlTemplate TargetType="RepeatButton"><Border Background="Transparent"/></ControlTemplate></Setter.Value></Setter></Style>
          <Style TargetType="ScrollBar"><Setter Property="Width" Value="9"/><Setter Property="MinWidth" Value="9"/><Setter Property="Template"><Setter.Value><ControlTemplate TargetType="ScrollBar">
            <Grid Background="Transparent"><Track x:Name="PART_Track" IsDirectionReversed="True"><Track.DecreaseRepeatButton><RepeatButton Style="{StaticResource Blank}" Command="ScrollBar.PageUpCommand"/></Track.DecreaseRepeatButton><Track.IncreaseRepeatButton><RepeatButton Style="{StaticResource Blank}" Command="ScrollBar.PageDownCommand"/></Track.IncreaseRepeatButton>
              <Track.Thumb><Thumb><Thumb.Template><ControlTemplate TargetType="Thumb"><Border CornerRadius="4" Background="#70D9B45A" Margin="1,0"/></ControlTemplate></Thumb.Template></Thumb></Track.Thumb></Track></Grid>
          </ControlTemplate></Setter.Value></Setter></Style>
        </ResourceDictionary>
        """);
    static Color C(string s) => (Color)ColorConverter.ConvertFromString(s);
    /// <summary>لون، أو تدرّج: lin من فوق لتحت، diag مايل، rad من الوسط</summary>
    public static Brush? Brush(string? s)
    {
        if (string.IsNullOrEmpty(s)) return null; if (B.TryGetValue(s, out var b)) return b; var i = s.IndexOf(':');
        if (i < 0) b = new SolidColorBrush(C(s));
        else
        {
            var c = s[(i + 1)..].Split(',').Select(C).ToList(); var st = new GradientStopCollection(c.Select((x, k) => new GradientStop(x, c.Count == 1 ? 0 : (double)k / (c.Count - 1))));
            b = s[..i] switch { "rad" => new RadialGradientBrush(st) { RadiusX = .7, RadiusY = .7 }, "diag" => new LinearGradientBrush(st, new Point(0, 0), new Point(1, 1)), _ => new LinearGradientBrush(st, new Point(0, 0), new Point(0, 1)) };
        }
        b.Freeze(); if (B.Count > 3000) B.Clear(); return B[s] = b;
    }
    public static BitmapSource? Image(string src)
    {
        if (I.TryGetValue(src, out var v)) return v; BitmapSource? r = null;
        try { if ((src.StartsWith("mem:") ? Pics.Bytes.GetValueOrDefault(src) : App.P.Asset(src)) is { } d) { var b = new BitmapImage(); b.BeginInit(); b.CacheOption = BitmapCacheOption.OnLoad; b.StreamSource = new MemoryStream(d); b.EndInit(); b.Freeze(); r = b; } } catch (Exception e) { Log.Add("image " + src + " " + e.Message); }
        return I[src] = r;
    }
    static readonly Regex Em = new(@"(?:\uD83C[\uDDE6-\uDDFF]){2}|(?:[\uD83C-\uD83E][\uDC00-\uDFFF]|[\u2600-\u27BF\u23E9-\u23FA\u2B50\u2B55\u231A\u231B])(?:\uFE0F|\uD83C[\uDFFB-\uDFFF])?(?:\u200D(?:[\uD83C-\uD83E][\uDC00-\uDFFF]|[\u2600-\u27BF])\uFE0F?)*");
    static string Code(string s) => string.Join("-", s.EnumerateRunes().Where(r => r.Value != 0xFE0F).Select(r => r.Value.ToString("x")));
    public static BitmapSource? Emoji(string s) => s.Length is > 0 and < 12 && Em.Match(s) is { Success: true } m && m.Length == s.Length ? Image("emoji/" + Code(s) + ".png") : null;
    public static void Text(TextBlock t, string s, double size)
    {
        var ms = Em.Matches(s); if (ms.Count == 0) { t.Text = s; return; } t.Inlines.Clear(); var at = 0;
        foreach (Match m in ms) { var im = Image("emoji/" + Code(m.Value) + ".png"); if (im == null) continue; if (m.Index > at) t.Inlines.Add(new Run(s[at..m.Index])); t.Inlines.Add(new InlineUIContainer(new Image { Source = im, Width = size * 1.25, Height = size * 1.25, FlowDirection = FlowDirection.LeftToRight }) { BaselineAlignment = BaselineAlignment.Center }); at = m.Index + m.Length; }
        if (at < s.Length) t.Inlines.Add(new Run(s[at..]));
    }
}
