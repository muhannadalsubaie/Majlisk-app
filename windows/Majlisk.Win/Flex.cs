using System.Globalization;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
namespace Majlisk;

/// <summary>ترتيب العناصر: عمود، صف، فوق بعض، لف، شبكة، وأماكن ثابتة</summary>
public class FlexPanel : Panel
{
    public Box Owner = null!; N O => Owner.Node; const double Inf = double.PositiveInfinity;
    static double Lim(double v, double? min, double? max) => Math.Min(Math.Max(v, min ?? 0), max ?? Inf);
    static Size Ms(Box b, double w, double h)
    {
        var n = b.Node; var (mx, my) = (n.Margin[0] + n.Margin[2], n.Margin[1] + n.Margin[3]);
        b.MinWidth = n.MinW ?? 0; b.MinHeight = n.MinH ?? 0; b.MaxWidth = n.MaxW ?? Inf; b.MaxHeight = n.MaxH ?? Inf; b.Width = n.W ?? double.NaN; b.Height = n.H ?? double.NaN; b.Measure(new Size(Math.Max(0, n.W is { } fw ? fw + mx : w), Math.Max(0, n.H is { } fh ? fh + my : h))); return b.DesiredSize;
    }
    protected override Size MeasureOverride(Size a)
    {
        var kids = InternalChildren.Cast<Box>().ToList(); var g = O.Gap; if (kids.Count == 0) return default;
        switch (O.Kind)
        {
            case K.Row or K.Col or K.Scroll or K.Fit:
            {
                var row = O.Kind == K.Row; double main = g * (kids.Count - 1), cross = 0, flex = 0; var (am, ac) = row ? (a.Width, a.Height) : (a.Height, a.Width); if (O.Kind == K.Fit) am = Inf;
                foreach (var b in kids)
                {
                    if (b.Node.Flex > 0 && !double.IsInfinity(am)) { flex += b.Node.Flex; continue; }
                    // الصف: النص الطويل ياخذ الباقي من العرض ويلف
                    var s = row ? Ms(b, double.IsInfinity(am) ? Inf : Math.Max(0, am - main), ac) : Ms(b, ac, O.Kind is K.Scroll ? Inf : Inf); main += row ? s.Width : s.Height; cross = Math.Max(cross, row ? s.Height : s.Width);
                }
                var left = Math.Max(0, (double.IsInfinity(am) ? 0 : am) - main); foreach (var b in kids) if (b.Node.Flex > 0 && !double.IsInfinity(am)) { var x = left * b.Node.Flex / flex; var s = row ? Ms(b, x, ac) : Ms(b, ac, x); cross = Math.Max(cross, row ? s.Height : s.Width); }
                if (flex > 0) main = am; return row ? new Size(main, cross) : new Size(cross, main);
            }
            case K.Wrap: { double x = 0, y = 0, h = 0, w = 0; var gy = O.GapY < 0 ? g : O.GapY; foreach (var b in kids) { var s = Ms(b, a.Width, Inf); if (x > 0 && x + s.Width > a.Width + .5) { y += h + gy; x = 0; h = 0; } x += s.Width; w = Math.Max(w, x); x += g; h = Math.Max(h, s.Height); } return new Size(w, y + h); }
            case K.Grid: { var c = O.Cols; var gy = O.GapY < 0 ? g : O.GapY; var cw = double.IsInfinity(a.Width) ? 200 : Math.Max(0, (a.Width - g * (c - 1)) / c); double y = 0; for (var i = 0; i < kids.Count; i += c) y += kids.Skip(i).Take(c).Max(b => Ms(b, cw, Inf).Height) + gy; return new Size(cw * c + g * (c - 1), y - gy); }
            case K.Stack: { double w = 0, h = 0; foreach (var b in kids) { var s = Ms(b, a.Width, a.Height); w = Math.Max(w, s.Width); h = Math.Max(h, s.Height); } return new Size(w, h); }
            default: foreach (var b in kids) Ms(b, Inf, Inf); return new Size(O.W ?? 0, O.H ?? 0);
        }
    }
    static void Put(Box b, double x, double y, double w, double h)
    {
        // المقاس الثابت والمحاذاة إحنا نحسبها، فما نخلي وندز يوسّط لحاله
        b.HorizontalAlignment = HorizontalAlignment.Stretch; b.VerticalAlignment = VerticalAlignment.Stretch; b.Arrange(new Rect(x, y, Math.Max(0, w), Math.Max(0, h)));
    }
    static (double at, double size) Cross(Box b, A al, double room, double want, bool fixedSize) => (b.Node.Self ?? al) switch { A.Stretch when !fixedSize => (0, room), A.Center => ((room - Math.Min(want, room)) / 2, Math.Min(want, room)), A.End => (room - Math.Min(want, room), Math.Min(want, room)), _ => (0, Math.Min(want, room)) };
    protected override Size ArrangeOverride(Size f)
    {
        var kids = InternalChildren.Cast<Box>().ToList(); var g = O.Gap; if (kids.Count == 0) return f;
        switch (O.Kind)
        {
            case K.Row or K.Col or K.Scroll or K.Fit:
            {
                var row = O.Kind == K.Row; var (fm, fc) = row ? (f.Width, f.Height) : (f.Height, f.Width); var flex = O.Kind is K.Scroll or K.Fit ? 0 : kids.Sum(b => b.Node.Flex); double sum = g * (kids.Count - 1); foreach (var b in kids) if (flex == 0 || b.Node.Flex == 0) sum += row ? b.DesiredSize.Width : b.DesiredSize.Height;
                var left = Math.Max(0, fm - sum); double at = 0, gap = g; if (flex == 0) switch (O.Justify) { case A.Center: at = left / 2; break; case A.End: at = left; break; case A.Between when kids.Count > 1: gap += left / (kids.Count - 1); break; }
                foreach (var b in kids) { var d = b.DesiredSize; var m = flex > 0 && b.Node.Flex > 0 ? left * b.Node.Flex / flex : row ? d.Width : d.Height; var fix = (row ? b.Node.H : b.Node.W) != null || (row ? b.Node.MaxH : b.Node.MaxW) is { } mx && mx < fc; var (c, cs) = Cross(b, O.Align, fc, row ? d.Height : fix && b.Node.MaxW is { } mw && b.Node.W == null && (b.Node.Self ?? O.Align) is A.Stretch or A.Center ? Math.Min(fc, mw) : d.Width, fix); if (row) Put(b, at, c, m, cs); else Put(b, c, at, cs, m); at += m + gap; }
                return f;
            }
            case K.Wrap:
            {
                var gy = O.GapY < 0 ? g : O.GapY; double y = 0; var i = 0;
                while (i < kids.Count) { double x = 0, h = 0; var j = i; while (j < kids.Count && (j == i || x + kids[j].DesiredSize.Width <= f.Width + .5)) { x += kids[j].DesiredSize.Width + g; h = Math.Max(h, kids[j].DesiredSize.Height); j++; } var at = O.Justify == A.Center ? Math.Max(0, (f.Width - x + g) / 2) : 0; for (; i < j; i++) { var d = kids[i].DesiredSize; Put(kids[i], at, y + (h - d.Height) / 2, d.Width, d.Height); at += d.Width + g; } y += h + gy; }
                return f;
            }
            case K.Grid: { var c = O.Cols; var gy = O.GapY < 0 ? g : O.GapY; var cw = Math.Max(0, (f.Width - g * (c - 1)) / c); double y = 0; for (var i = 0; i < kids.Count; i += c) { var l = kids.Skip(i).Take(c).ToList(); var h = l.Max(b => b.DesiredSize.Height); for (var j = 0; j < l.Count; j++) Put(l[j], j * (cw + g), y, cw, h); y += h + gy; } return f; }
            case K.Stack: foreach (var b in kids) { var d = b.DesiredSize; var (x, w) = Cross(b, O.Align, f.Width, d.Width, b.Node.W != null); var (y, h) = Cross(b, O.Align == A.Stretch && O.Justify != A.Start ? O.Justify : O.Align, f.Height, d.Height, b.Node.H != null); Put(b, x + b.Node.X, y + b.Node.Y, w, h); } return f;
            default: foreach (var b in kids) { var n = b.Node; Put(b, n.X, n.Y, b.DesiredSize.Width, b.DesiredSize.Height); b.Placed(n.X, n.Y); } return f;
        }
    }
}

/// <summary>رسمة متجهة</summary>
public class Sketch : FrameworkElement
{
    public List<P> Pic = new(); public Sketch() { FlowDirection = FlowDirection.LeftToRight; }
    /// <summary>الرسمة كلها مكانها ينضغط (الفأرة على البلياردو)</summary>
    protected override HitTestResult HitTestCore(PointHitTestParameters h) => new PointHitTestResult(this, h.HitPoint);
    readonly Dictionary<int, BallArt> _balls = new();
    protected override void OnRender(DrawingContext d)
    {
        foreach (var p in Pic)
        {
            if (p.Op == "push") { var tg = new TransformGroup(); tg.Children.Add(new RotateTransform(p.Rot)); tg.Children.Add(new TranslateTransform(p.A[0], p.A[1])); d.PushTransform(tg); d.PushOpacity(Math.Clamp(p.Op2, 0, 1)); continue; } if (p.Op == "pop") { d.Pop(); d.Pop(); continue; }
            if (p.Op == "ball") { var n = (int)p.Size; if (!_balls.TryGetValue(n, out var art)) _balls[n] = art = new(); var k = VisualTreeHelper.GetDpi(this).DpiScaleX; if (art.Get(n, p.A, k) is { } bm) { var z = (p.A[2] + 2 / k) * (.7 + .3 * p.Op2); d.PushOpacity(Math.Clamp(p.Op2, 0, 1)); d.DrawImage(bm, new Rect(p.A[0] - z / 2, p.A[1] - z / 2, z, z)); d.Pop(); } continue; }
            var a = p.A; var fill = Paint.Brush(p.Fill); Pen? pen = null; if (p.Stroke != null) { pen = new Pen(Paint.Brush(p.Stroke), p.Sw) { StartLineCap = PenLineCap.Round, EndLineCap = PenLineCap.Round, LineJoin = PenLineJoin.Round }; if (p.Dash != null) { pen.DashStyle = new DashStyle(p.Dash, 0); pen.DashCap = PenLineCap.Flat; } pen.Freeze(); }
            if (p.Op2 < 1) d.PushOpacity(p.Op2);
            switch (p.Op)
            {
                case "rect": if (p.Rot != 0) d.PushTransform(new RotateTransform(p.Rot, a[0] + a[2] / 2, a[1] + a[3] / 2)); d.DrawRoundedRectangle(fill, pen, new Rect(a[0], a[1], a[2], a[3]), a[4], a[4]); if (p.Rot != 0) d.Pop(); break;
                case "oval": d.DrawEllipse(fill, pen, new Point(a[0], a[1]), a[2], a[3]); break; case "line": d.DrawLine(pen, new Point(a[0], a[1]), new Point(a[2], a[3])); break;
                case "poly": { var g = new StreamGeometry(); using (var c = g.Open()) { c.BeginFigure(new Point(a[0], a[1]), fill != null, fill != null); for (var i = 2; i + 1 < a.Length; i += 2) c.LineTo(new Point(a[i], a[i + 1]), true, true); } g.Freeze(); d.DrawGeometry(fill, pen, g); break; }
                case "img": { var im = Paint.Image(p.T!); if (im == null) break; if (p.Rot != 0) d.PushTransform(new RotateTransform(p.Rot, a[0] + a[2] / 2, a[1] + a[3] / 2)); d.DrawImage(im, new Rect(a[0], a[1], a[2], a[3])); if (p.Rot != 0) d.Pop(); break; }
                case "text":
                {
                    var s = I18n.Tr(p.T); if (Paint.Emoji(s) is { } em) { d.DrawImage(em, new Rect(a[0] - p.Size * .6, a[1] - p.Size * .6, p.Size * 1.2, p.Size * 1.2)); break; }
                    var t = new FormattedText(s, CultureInfo.InvariantCulture, s.Any(ch => ch >= 0x590 && ch < 0x900) ? Win.Dir : FlowDirection.LeftToRight, new Typeface(Paint.Font, FontStyles.Normal, p.Bold ? FontWeights.Bold : FontWeights.Normal, FontStretches.Normal), p.Size, fill ?? Brushes.White, Paint.Digits, 1.25) { TextAlignment = TextAlignment.Center };
                    if (p.Rot != 0) d.PushTransform(new RotateTransform(p.Rot, a[0], a[1])); d.DrawText(t, new Point(a[0], a[1] - t.Height / 2)); if (p.Rot != 0) d.Pop(); break;
                }
            }
            if (p.Op2 < 1) d.Pop();
        }
    }
}

/// <summary>كورة بلياردو: تلف حقيقي ولمعة، نفس رسم الجوال</summary>
public sealed class BallArt
{
    static int[]? _at; System.Windows.Media.Imaging.WriteableBitmap? _b; double[]? _q; int _d;
    static int[]? Atlas() { if (_at != null) return _at; if (Paint.Image("pool/pool_balls.png") is not { } s) return null; var c = new System.Windows.Media.Imaging.FormatConvertedBitmap(s, PixelFormats.Bgra32, null, 0); var a = new int[1024 * 512]; c.CopyPixels(a, 1024 * 4, 0); return _at = a; }
    public ImageSource? Get(int n, double[] a, double dpi)
    {
        var d = Math.Max(8, (int)Math.Round(a[2] * dpi)); if (_b != null && _d == d && _q != null && _q[3] == a[3] && _q[4] == a[4] && _q[5] == a[5] && _q[6] == a[6]) return _b; if (Atlas() is not { } at) return null; var s = d + 2; if (_d != d || _b == null) _b = new(s, s, 96, 96, PixelFormats.Pbgra32, null); _d = d; _q = a; var o = new int[s * s];
        double r = d / 2.0, w = a[3], x = a[4], y = a[5], z = a[6]; int bx = n % 4 * 256, by = n / 4 * 128; double m0 = 1 - 2 * (y * y + z * z), m1 = 2 * (x * y - w * z), m2 = 2 * (x * z + w * y), m3 = 2 * (x * y + w * z), m4 = 1 - 2 * (x * x + z * z), m5 = 2 * (y * z - w * x), m6 = 2 * (x * z - w * y), m7 = 2 * (y * z + w * x), m8 = 1 - 2 * (x * x + y * y); double Ch(int px, int py, int sh) => at[(by + py) * 1024 + bx + (px & 255)] >> sh & 255;
        for (var j = 0; j < s; j++) for (var i = 0; i < s; i++)
        {
            double px = (i + .5 - s / 2.0) / r, py = (j + .5 - s / 2.0) / r, dist = Math.Sqrt(px * px + py * py), al = Math.Clamp((1 - dist) * r + .5, 0, 1); if (al <= 0) continue; var k = dist > .999 ? .999 / dist : 1; double nx = px * k, ny = py * k, nz = Math.Sqrt(Math.Max(0, 1 - nx * nx - ny * ny)), lx = m0 * nx + m3 * ny + m6 * nz, ly = m1 * nx + m4 * ny + m7 * nz, lz = m2 * nx + m5 * ny + m8 * nz;
            var u = Math.Atan2(lx, lz) / (2 * Math.PI) + .25; u -= Math.Floor(u); var v = Math.Asin(Math.Clamp(ly, -1, 1)) / Math.PI + .5; double fx = u * 256 - .5, fy = Math.Clamp(v * 128 - .5, 0, 126.99); int x0 = (int)Math.Floor(fx), y0 = (int)fy; double tx = fx - x0, ty = fy - y0, li = .30 + .80 * Math.Max(0, -.28 * nx - .42 * ny + .863 * nz), ri = Math.Pow(1 - nz, 3), ba = li * (.62 + .38 * nz) * (1 - .45 * ri), aa = Math.Max(0, -.16 * nx - .30 * ny + .94 * nz), sp = 235 * Math.Pow(aa, 144) + 30 * Math.Pow(aa, 14); var c = (int)(al * 255) << 24;
            for (var q = 0; q < 3; q++) { var sh = 16 - q * 8; var t = (Ch(x0, y0, sh) * (1 - tx) + Ch(x0 + 1, y0, sh) * tx) * (1 - ty) + (Ch(x0, y0 + 1, sh) * (1 - tx) + Ch(x0 + 1, y0 + 1, sh) * tx) * ty; c |= (int)(Math.Min(255, t * ba + sp + (q == 0 ? 6 : q == 1 ? 70 : 38) * ri * .8) * al) << sh; } o[j * s + i] = c;
        }
        _b.WritePixels(new Int32Rect(0, 0, s, s), o, s * 4, 0); return _b;
    }
}
