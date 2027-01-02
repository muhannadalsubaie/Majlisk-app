namespace Majlisk;

public enum K { Col, Row, Stack, Wrap, Grid, Scroll, Text, Input, Slider, Image, Canvas, Draw, Fit, Space }
public enum A { Start, Center, End, Stretch, Between }
/// <summary>مفتاح من لوحة المفاتيح: مكانه على اللوحة مو الحرف، فيشتغل والكتابة عربي</summary>
public record Key(string Name, bool Ctrl = false, bool Shift = false, bool Alt = false);

/// <summary>عنصر واجهة: وصف بس. ويندوز يرسمه ويحدّث الموجود في مكانه فما يضيع التركيز ولا مؤشر القارئ</summary>
public sealed class N
{
    public K Kind; public string? Key; public List<N> C = new(); public string Text = "";
    // المقاس والمكان
    public double? W, H, MinW, MinH, MaxW, MaxH; public double Flex, Gap, GapY = -1; public double[] Pad = Zero, Margin = Zero; public A Align = A.Stretch, Justify = A.Start; public double X, Y; public int Z, Cols; public A? Self;
    // الشكل
    public string? Bg, Border, Fg; public double BorderW = 1, Radius, Size = 15, Opacity = 1, Rotate, Scale = 1; public int Weight = 500; public bool Shadow, Ltr, Center, Clip, Ellipsis, Dashed, Flow, Stick; public int Lines; public double Anim; public bool Pop;
    public string? Src; public List<P>? Pic;
    // السلوك والقارئ
    public Action? Click; public string? Name, Help, State; public Role Role = Role.None; public bool Enabled = true, Hidden, Focusable, Heading, Live, Default, NoTab, NoHit, Inert; public bool? Checked, Selected; public Func<Key, bool>? Keys; public List<(string, Action)>? Actions;
    /// <summary>رسم متحرك: يرجع رسمة جديدة كل إطار، أو null لو ما تغير شي</summary>
    public Func<List<P>?>? Tick; public Action<double, double>? Drag; public Action? DragEnd; public Action<double, double>? ClickAt, Hover; public Action? Focused;
    public string? Value; public Action<string>? Changed; public Action? Submit; public int MaxLen; public bool Secret, Digits, Multi; public double Min, Max, Step = 1, Num; public Action<double>? NumChanged;
    static readonly double[] Zero = { 0, 0, 0, 0 };
    public bool Interactive => Click != null || Kind is K.Input or K.Slider || Focusable;

    public N Add(params N?[] n) { foreach (var x in n) if (x != null) C.Add(x); return this; }
    public N Add(IEnumerable<N?> n) { foreach (var x in n) if (x != null) C.Add(x); return this; }
    public N With(Action<N> f) { f(this); return this; }
    public N Id(string k) { Key = k; return this; }
    public N Sz(double? w, double? h) { W = w; H = h; return this; }
    public N Fl(double f = 1) { Flex = f; return this; }
    public N P(double a) { Pad = new[] { a, a, a, a }; return this; }
    /// <summary>بداية السطر ونهايته (x)، وفوق وتحت (y)</summary>
    public N P(double x, double y) { Pad = new[] { x, y, x, y }; return this; }
    public N Mg(double start, double top, double end, double bottom) { Margin = new[] { start, top, end, bottom }; return this; }
    public N At(double x, double y, int z = 0) { X = x; Y = y; Z = z; return this; }
    public N Look(string? bg, string? border = null, double r = 0, double bw = 1) { Bg = bg; Border = border; Radius = r; BorderW = bw; return this; }
    public N Say(string name, string? help = null) { Name = name; Help = help; return this; }
    public N Hide() { Hidden = true; return this; }
    public N On(Action? a) { Click = a; if (a != null && Role == Role.None) Role = Role.Button; return this; }
}
public enum Role { None, Button, Tab, Radio, Check, Link, Image, List, Group, Dialog, Header }

/// <summary>رسمة متجهة داخل مربع</summary>
public record P(string Op, double[] A, string? Fill = null, string? Stroke = null, double Sw = 1, string? T = null, double Size = 0, double Rot = 0, double Op2 = 1, bool Bold = false, double[]? Dash = null)
{
    public static P Rect(double x, double y, double w, double h, string? fill, double r = 0, string? stroke = null, double sw = 1, double[]? dash = null) => new("rect", new[] { x, y, w, h, r }, fill, stroke, sw, Dash: dash);
    public static P Oval(double cx, double cy, double rx, double ry, string? fill, string? stroke = null, double sw = 1, double[]? dash = null) => new("oval", new[] { cx, cy, rx, ry }, fill, stroke, sw, Dash: dash);
    public static P Circle(double cx, double cy, double r, string? fill, string? stroke = null, double sw = 1) => Oval(cx, cy, r, r, fill, stroke, sw);
    public static P Line(double x1, double y1, double x2, double y2, string stroke, double sw = 1, double[]? dash = null) => new("line", new[] { x1, y1, x2, y2 }, null, stroke, sw, Dash: dash);
    public static P Poly(string? fill, string? stroke, double sw, params double[] pts) => new("poly", pts, fill, stroke, sw);
    public static P Str(string t, double cx, double cy, double size, string fill, bool bold = false, double rot = 0) => new("text", new[] { cx, cy }, fill, T: t, Size: size, Bold: bold, Rot: rot);
    /// <summary>كورة بلياردو مدوّرة بدورانها الحقيقي (q)</summary>
    public static P Ball(int n, double cx, double cy, double d, double[] q, double alpha = 1) => new("ball", new[] { cx, cy, d, q[0], q[1], q[2], q[3] }, Size: n, Op2: alpha);
    public static P Push(double x, double y, double rot, double alpha = 1) => new("push", new[] { x, y }, Rot: rot, Op2: alpha); public static P Pop() => new("pop", Array.Empty<double>());
    public static P Img(string src, double x, double y, double w, double h, double rot = 0) => new("img", new[] { x, y, w, h }, T: src, Rot: rot);
}

/// <summary>اختصارات بناء الواجهة</summary>
public static class U
{
    static N Mk(K k, double gap, N?[] c) => new N { Kind = k, Gap = gap }.Add(c);
    public static N Col(double gap, params N?[] c) => Mk(K.Col, gap, c);
    public static N Row(double gap, params N?[] c) => Mk(K.Row, gap, c).With(n => n.Align = A.Center);
    public static N Stack(params N?[] c) => Mk(K.Stack, 0, c);
    public static N Wrap(double gap, params N?[] c) => Mk(K.Wrap, gap, c);
    public static N Grid(int cols, double gap, params N?[] c) => Mk(K.Grid, gap, c).With(n => n.Cols = cols);
    public static N Scroll(N c) => Mk(K.Scroll, 0, new N?[] { c });
    public static N Canvas(double w, double h, params N?[] c) => Mk(K.Canvas, 0, c).Sz(w, h).With(n => n.Ltr = true);
    /// <summary>رسمة بمقاس ثابت تتكبر وتتصغر على قد المكان</summary>
    public static N Fit(N c) => Mk(K.Fit, 0, new N?[] { c }).Fl();
    public static N Draw(double w, double h, params P[] p) => new N { Kind = K.Draw, Pic = p.ToList(), Hidden = true }.Sz(w, h);
    public static N Img(string src, double w, double h) => new N { Kind = K.Image, Src = src, Hidden = true }.Sz(w, h);
    public static N Space(double flex = 1) => new N { Kind = K.Space, Flex = flex };
    public static N Gap(double s) => new N { Kind = K.Space, W = s, H = s };
    public static N Txt(string s, double size = 15, string? fg = null, int weight = 500) => new() { Kind = K.Text, Text = s, Size = size, Fg = fg, Weight = weight };
    public static N Dim(string s, double size = 14) => Txt(s, size, Th.Dim);
    public static N Head(string s, double size = 24) => Txt(s, size, size >= 22 ? Th.Gold : Th.Text, 700).With(n => n.Heading = true);
    public static N Center(N c) => Col(0, c).With(n => { n.Align = A.Center; n.Justify = A.Center; });
    /// <summary>شارة المفتاح جنب الزر (للمبصر، والقارئ يسمعها من المساعدة)</summary>
    public static N Kbd(string k, bool gold = false) => Row(0, Txt(k, 11, gold ? "#2a1e05" : Th.Bright ? Th.Text : "#cfd8dd", 600).With(n => n.Ltr = true)).P(6, 1).Look(gold ? "#55ffffff" : "#55000000", gold ? "#44000000" : "#2effffff", 5).Hide();
    public static N Btn(string text, Action? go, string? key = null, bool gold = false, string? say = null, bool on = true, double size = 16, string? icon = null, bool danger = false)
    {
        var fg = gold ? Th.Ink : danger ? "#ffffff" : Th.Text;
        var n = Row(8, icon == null ? null : Txt(icon, size + 1).Hide(), Txt(text, size, fg, 700).With(x => x.Center = true), key == null ? null : Kbd(key, gold)).P(18, 9).Look(gold ? Th.GoldGrad : danger ? "#a32222" : Th.Btn, gold ? null : Th.Edge(.55), 14);
        n.Justify = A.Center; n.Click = go ?? (() => { }); n.Role = Role.Button; n.Name = say ?? text; n.Help = key == null ? null : KeySay(key); n.Enabled = on && go != null; n.MinH = size >= 16 ? 44 : 34; if (!n.Enabled) n.Opacity = .5; return n;
    }
    public static string KeySay(string k) => k.Replace("Ctrl ", "كنترول ").Replace("Shift ", "شفت ").Replace("↑", "السهم فوق").Replace("↓", "السهم تحت");
    public static N Small(string text, Action? go, bool gold = false, string? say = null, bool on = true, string? key = null) => Btn(text, go, key, gold, say, on, 14).P(14, 5);
    public static N Card(params N?[] c) => Col(10, c).P(16).Look(Th.Panel, Th.Edge(.2), 16);
    public static N Toggle(string text, bool v, Action<bool> set, string? help = null, bool on = true)
    {
        var sw = Row(0, v ? Space() : null, Draw(20, 20, P.Circle(10, 10, 9, v ? Th.Ink : Th.Dim)), v ? null : Space()).P(3, 3).Sz(48, 26).Look(v ? Th.Gold : Th.Line, null, 13).Hide();
        var n = Row(12, Col(2, Txt(text, 16, null, 600), help == null ? null : Dim(help, 13)).Fl(), sw).P(4, 7); n.Click = () => set(!v); n.Role = Role.Check; n.Checked = v; n.Name = text; n.Help = help; n.Enabled = on; if (!on) n.Opacity = .5; n.Radius = 10; return n.Id("tg:" + text);
    }
    public static N Input(string key, string label, string value, Action<string> set, Action? submit = null, int max = 0, bool secret = false, bool digits = false, string? hint = null)
        => new N { Kind = K.Input, Key = key, Name = label, Text = hint ?? label, Value = value, Changed = set, Submit = submit, MaxLen = max, Secret = secret, Digits = digits, H = 46, Size = 16 }.Look(Th.Bright ? "#ffffff" : "#44000000", Th.Edge(.5), 12).P(14, 8);
    public static N Slide(string label, double v, double min, double max, double step, Action<double> set, Func<double, string>? fmt = null)
        => Row(14, Txt(label, 16, null, 600).Hide().With(n => n.W = 170), new N { Kind = K.Slider, Key = "sl:" + label, Name = label, State = fmt?.Invoke(v) ?? $"{v:0}%", Num = v, Min = min, Max = max, Step = step, NumChanged = set, H = 30 }.Fl(), Txt(fmt?.Invoke(v) ?? $"{v:0}%", 14, Th.Dim).Hide().With(n => n.W = 60));
    /// <summary>اختيار واحد من مجموعة</summary>
    public static N Choice(string label, IEnumerable<(string text, bool on, Action go)> items, bool enabled = true)
    {
        var l = items.ToList(); var w = Wrap(8); var i = 0;
        foreach (var (t, on, go) in l) { i++; var n = Row(0, Txt(t, 15, on ? Th.Ink : Th.Text, on ? 700 : 600)).P(16, 7).Look(on ? Th.GoldGrad : Th.Btn, on ? null : Th.Edge(.35), 12).Id("c:" + label + i); n.Click = go; n.Role = Role.Radio; n.Checked = on; n.Name = $"{label}: {t}"; n.Help = $"{i} من {l.Count}"; n.Enabled = enabled; if (!enabled) n.Opacity = .6; w.Add(n); }
        return Col(8, Txt(label, 15, Th.Soft, 600), w);
    }
    public static N Pill(string t, string bg, string fg, double size = 12) => Row(0, Txt(t, size, fg, 700)).P(8, 1).Look(bg, null, 10);
}
