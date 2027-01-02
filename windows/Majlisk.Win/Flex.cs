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
    protected override void OnRender(DrawingContext d)
    {
        foreach (var p in Pic)
        {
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
                    var t = new FormattedText(s, CultureInfo.InvariantCulture, Win.Dir, new Typeface(Paint.Font, FontStyles.Normal, p.Bold ? FontWeights.Bold : FontWeights.Normal, FontStretches.Normal), p.Size, fill ?? Brushes.White, 1.25) { TextAlignment = TextAlignment.Center };
                    if (p.Rot != 0) d.PushTransform(new RotateTransform(p.Rot, a[0], a[1])); d.DrawText(t, new Point(a[0], a[1] - t.Height / 2)); if (p.Rot != 0) d.Pop(); break;
                }
            }
            if (p.Op2 < 1) d.Pop();
        }
    }
}
