using System.Windows;
using System.Windows.Automation;
using System.Windows.Automation.Peers;
using System.Windows.Automation.Provider;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Animation;
using System.Windows.Media.Effects;
namespace Majlisk;

/// <summary>عنصر على الشاشة يمثل N واحد. يتحدث في مكانه، فالتركيز وقارئ الشاشة ما يضيعون</summary>
public class Box : Border
{
    public N Node; public double Ax, Ay; double _down; Point _from; bool _drag;
    static readonly Style Ring = MakeRing();
    static Style MakeRing()
    {
        var t = new ControlTemplate(); var r = new FrameworkElementFactory(typeof(System.Windows.Shapes.Rectangle)); r.SetValue(FrameworkElement.MarginProperty, new Thickness(-4)); r.SetValue(System.Windows.Shapes.Shape.StrokeProperty, new SolidColorBrush(Color.FromRgb(0xff, 0xe0, 0x8a))); r.SetValue(System.Windows.Shapes.Shape.StrokeThicknessProperty, 3.5); r.SetValue(System.Windows.Shapes.Rectangle.RadiusXProperty, 9.0); r.SetValue(System.Windows.Shapes.Rectangle.RadiusYProperty, 9.0); t.VisualTree = r;
        var s = new Style(); s.Setters.Add(new Setter(Control.TemplateProperty, t)); return s;
    }
    public Box(N n) { Node = n; FocusVisualStyle = Ring; SnapsToDevicePixels = true; }
    public static bool Reads(N n) => n.Kind == K.Text && n.Text != "" && !n.Hidden;
    public FlexPanel? Panel => Child as FlexPanel ?? (Child as ScrollViewer)?.Content as FlexPanel ?? ((Child as Viewbox)?.Child as FlexPanel);
    public bool Patch(N n)
    {
        if (n.Kind != Node.Kind || n.Key != Node.Key || n.Interactive != Node.Interactive) return false; Apply(n, false); return true;
    }
    public void Apply(N n, bool first)
    {
        var old = Node; Node = n;
        Focusable = (n.Click != null || n.Focusable) && !n.NoTab || n.Kind == K.Text && Win.Reader && Reads(n); KeyboardNavigation.SetIsTabStop(this, n.Click != null || n.Focusable);
        if (first || n.Margin != old.Margin) Margin = new Thickness(n.Margin[0], n.Margin[1], n.Margin[2], n.Margin[3]);
        if (first || n.Pad != old.Pad) Padding = new Thickness(n.Pad[0], n.Pad[1], n.Pad[2], n.Pad[3]);
        if (first || n.Bg != old.Bg) Background = Paint.Brush(n.Bg) ?? (n.Click != null || n.Drag != null || n.ClickAt != null ? Brushes.Transparent : null);
        if (first || n.Border != old.Border || n.BorderW != old.BorderW) { BorderBrush = Paint.Brush(n.Border); BorderThickness = new Thickness(n.Border == null ? 0 : n.BorderW); }
        if (first || n.Radius != old.Radius) CornerRadius = new CornerRadius(n.Radius);
        if (first || n.Opacity != old.Opacity) Opacity = n.Opacity;
        if (first || n.Shadow != old.Shadow) Effect = n.Shadow ? new DropShadowEffect { BlurRadius = 9, ShadowDepth = 3, Opacity = .55, Direction = 270 } : null;
        if (first || n.Clip != old.Clip) ClipToBounds = n.Clip;
        if (first || n.Rotate != old.Rotate || n.Scale != old.Scale) { RenderTransformOrigin = new Point(.5, .5); Xf(); }
        Cursor = n.Click != null && n.Enabled ? Cursors.Hand : null; IsHitTestVisible = !n.NoHit; System.Windows.Controls.Panel.SetZIndex(this, n.Z); IsEnabled = !n.Inert;
        if (first || n.Ltr != old.Ltr) { if (n.Ltr || n.Kind is K.Canvas or K.Draw or K.Fit) FlowDirection = FlowDirection.LeftToRight; else if (!first) ClearValue(FlowDirectionProperty); if (n.Kind == K.Text && !n.Ltr) FlowDirection = Win.Dir; } if (n.Flow) FlowDirection = Win.Dir;
        AutomationProperties.SetHeadingLevel(this, n.Heading ? n.Size >= 22 ? AutomationHeadingLevel.Level1 : AutomationHeadingLevel.Level2 : AutomationHeadingLevel.None);
        switch (n.Kind)
        {
            case K.Text: PatchText(n, old, first); break;
            case K.Image: { var im = Child as Image; if (im == null) { Child = im = new Image { Stretch = Stretch.Uniform }; RenderOptions.SetBitmapScalingMode(im, BitmapScalingMode.HighQuality); } if (first || n.Src != old.Src) im.Source = Paint.Image(n.Src!); break; }
            case K.Draw: { if (Child is not Sketch s) Child = s = new Sketch(); if (first || n.Tick == null && !Same(s.Pic, n.Pic)) { s.Pic = n.Pic!; s.InvalidateVisual(); } if (n.Tick != null && !_ticks) { _ticks = true; var run = false; void Go(object? o, EventArgs e) { if (Node.Tick?.Invoke() is { } p) { s.Pic = p; s.InvalidateVisual(); } } Loaded += (_, _) => { if (!run) { run = true; CompositionTarget.Rendering += Go; } }; Unloaded += (_, _) => { run = false; CompositionTarget.Rendering -= Go; }; } break; }
            case K.Input: PatchInput(n, first); break;
            case K.Slider: PatchSlider(n); break;
            case K.Space: break;
            default: PatchKids(n, first); break;
        }
        if (!first && Win.Reader)
        {
            var p = UIElementAutomationPeer.FromElement(this) as BoxPeer;
            if (p != null) { if (!n.Hidden && (n.Click != null || n.Focusable || n.Kind == K.Text || n.Name != null) && (Plain(old) != Plain(n) || old.State != n.State)) p.RaisePropertyChangedEvent(AutomationElementIdentifiers.NameProperty, Full(old), Full(n)); if (old.Checked != n.Checked && n.Checked != null) p.RaiseChecked(n.Checked == true); }
        }
    }
    static bool Same(List<P>? a, List<P>? b) => a != null && b != null && a.Count == b.Count && a.Zip(b).All(x => x.First == x.Second || x.First.Op == x.Second.Op && x.First.Fill == x.Second.Fill && x.First.Stroke == x.Second.Stroke && x.First.Sw == x.Second.Sw && x.First.T == x.Second.T && x.First.Size == x.Second.Size && x.First.Rot == x.Second.Rot && x.First.Op2 == x.Second.Op2 && x.First.A.AsSpan().SequenceEqual(x.Second.A));
    void Xf(double dx = 0, double dy = 0) { var g = new TransformGroup(); if (Node.Scale != 1) g.Children.Add(new ScaleTransform(Node.Scale, Node.Scale)); if (Node.Rotate != 0) g.Children.Add(new RotateTransform(Node.Rotate)); _move = new TranslateTransform(dx, dy); g.Children.Add(_move); RenderTransform = g; }
    TranslateTransform? _move; bool _placed;
    /// <summary>تغيّر مكانه: يمشي له بدل ما ينط</summary>
    public void Placed(double x, double y)
    {
        if (_placed && Node.Anim > 0 && (Math.Abs(x - Ax) > 1 || Math.Abs(y - Ay) > 1) && Win.Motion && _move != null)
        {
            var d = new Duration(TimeSpan.FromSeconds(Node.Anim)); var e = new CubicEase { EasingMode = EasingMode.EaseOut };
            _move.BeginAnimation(TranslateTransform.XProperty, new DoubleAnimation(Ax - x + _move.X, 0, d) { EasingFunction = e }); _move.BeginAnimation(TranslateTransform.YProperty, new DoubleAnimation(Ay - y + _move.Y, 0, d) { EasingFunction = e });
        }
        else if (!_placed && Node.Pop && Win.Motion) BeginAnimation(OpacityProperty, new DoubleAnimation(0, Node.Opacity, TimeSpan.FromSeconds(.18)) { FillBehavior = FillBehavior.Stop });
        Ax = x; Ay = y; _placed = true;
    }
    void PatchText(N n, N old, bool first)
    {
        if (Child is not TextBlock t) Child = t = new TextBlock { TextWrapping = TextWrapping.Wrap, VerticalAlignment = VerticalAlignment.Center };
        if (first || n.Text != old.Text || n.Size != old.Size || _lang != I18n.Lang) { _lang = I18n.Lang; t.FontSize = n.Size; Paint.Text(t, I18n.Tr(n.Text), n.Size); }
        t.FontWeight = FontWeight.FromOpenTypeWeight(n.Weight); t.Foreground = Paint.Brush(n.Fg ?? Th.Text); t.TextAlignment = n.Center ? TextAlignment.Center : TextAlignment.Left;
        t.TextWrapping = n.Ellipsis || n.Lines == 1 ? TextWrapping.NoWrap : TextWrapping.Wrap; t.TextTrimming = n.Ellipsis || n.Lines > 0 ? TextTrimming.CharacterEllipsis : TextTrimming.None; t.MaxHeight = n.Lines > 1 ? n.Lines * n.Size * 1.45 : double.PositiveInfinity;
    }
    string? _lang; bool _self, _ticks;
    void PatchInput(N n, bool first)
    {
        void Base(Control c) { c.Background = Brushes.Transparent; c.BorderThickness = new Thickness(0); c.Foreground = Paint.Brush(Th.Text); c.FontSize = n.Size; c.VerticalContentAlignment = n.Multi ? VerticalAlignment.Top : VerticalAlignment.Center; c.FocusVisualStyle = null; AutomationProperties.SetName(c, I18n.Tr(n.Name)); AutomationProperties.SetHelpText(c, I18n.Tr(n.Help)); c.FlowDirection = n.Secret || n.Ltr ? FlowDirection.LeftToRight : Win.Dir; }
        if (n.Secret)
        {
            var p = (Child as Grid)?.Children[1] as PasswordBox; if (p == null) { p = new PasswordBox { CaretBrush = Brushes.Goldenrod }; var ht = new Quiet { VerticalAlignment = VerticalAlignment.Center, IsHitTestVisible = false }; var pg = new Grid(); pg.Children.Add(ht); pg.Children.Add(p); Child = pg; var q = p; p.PasswordChanged += (_, _) => { ht.Visibility = q.Password == "" ? Visibility.Visible : Visibility.Collapsed; if (!_self) Node.Changed?.Invoke(q.Password); }; Hook(p); }
            var ph = (TextBlock)((Grid)Child).Children[0]; ph.Text = I18n.Tr(n.Text); ph.FontSize = n.Size; ph.Foreground = Paint.Brush(Th.Dim); ph.Margin = new Thickness(4, 0, 4, 0); Base(p); if (n.MaxLen > 0) p.MaxLength = n.MaxLen; if (p.Password != n.Value) { _self = true; p.Password = n.Value; _self = false; } return;
        }
        Grid g; TextBox t; TextBlock hint;
        if (Child is Grid g0 && g0.Children[1] is TextBox) { g = g0; t = (TextBox)g.Children[1]; hint = (TextBlock)g.Children[0]; }
        else
        {
            g = new Grid();  hint = new Quiet { VerticalAlignment = VerticalAlignment.Center, IsHitTestVisible = false }; t = new TextBox { CaretBrush = Brushes.Goldenrod }; var q = t; var h = hint; g.Children.Add(hint); g.Children.Add(t); Child = g;
            t.TextChanged += (_, _) => { h.Visibility = q.Text == "" ? Visibility.Visible : Visibility.Collapsed; if (_self) return; if (Node.Digits) { var d = string.Concat(q.Text.Where(char.IsDigit).Select(c => (char)('0' + char.GetNumericValue(c)))); if (d != q.Text) { _self = true; q.Text = d; q.CaretIndex = d.Length; _self = false; } } Node.Changed?.Invoke(q.Text); }; Hook(t);
        }
        Base(t); hint.Text = I18n.Tr(n.Text); hint.FontSize = n.Size - 1; hint.Foreground = Paint.Brush(Th.Dim); hint.Margin = new Thickness(3, 0, 3, 0); t.AcceptsReturn = false; t.TextWrapping = n.Multi ? TextWrapping.Wrap : TextWrapping.NoWrap; if (n.MaxLen > 0) t.MaxLength = n.MaxLen; if (t.Text != (n.Value ?? "")) { _self = true; t.Text = n.Value ?? ""; t.CaretIndex = t.Text.Length; _self = false; }
    }
    void Hook(Control c)
    {
        c.GotKeyboardFocus += (_, _) => { BorderBrush = Paint.Brush("#ffe08a"); BorderThickness = new Thickness(2.5); Node.Focused?.Invoke(); }; c.LostKeyboardFocus += (_, _) => { BorderBrush = Paint.Brush(Node.Border); BorderThickness = new Thickness(Node.BorderW); };
        c.PreviewKeyDown += (_, e) => { if (e.Key == System.Windows.Input.Key.Enter && Node.Submit != null) { e.Handled = true; Node.Submit(); } };
    }
    void PatchSlider(N n)
    {
        if (Child is not Slider s) { Child = s = new Slider { VerticalAlignment = VerticalAlignment.Center, IsSnapToTickEnabled = true }; var q = s; s.ValueChanged += (_, _) => { if (!_self) Node.NumChanged?.Invoke(q.Value); }; }
        _self = true; s.Minimum = n.Min; s.Maximum = n.Max; s.TickFrequency = n.Step; s.SmallChange = n.Step; s.LargeChange = n.Step * 2; if (s.Value != n.Num) s.Value = n.Num; _self = false; AutomationProperties.SetName(s, I18n.Tr(n.Name)); AutomationProperties.SetItemStatus(s, I18n.Tr(n.State));
    }
    void PatchKids(N n, bool first)
    {
        var p = Panel;
        if (p == null)
        {
            p = new FlexPanel { Owner = this };
            if (n.Kind == K.Scroll) { var sv = new ScrollViewer { VerticalScrollBarVisibility = ScrollBarVisibility.Auto, HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled, Content = p, Focusable = false, FocusVisualStyle = null, PanningMode = PanningMode.VerticalOnly }; sv.ScrollChanged += (_, e) => { if (Node.Stick && e.ExtentHeightChange != 0) sv.ScrollToEnd(); }; Child = sv; }
            else if (n.Kind == K.Fit) Child = new Viewbox { Stretch = Stretch.Uniform, Child = p }; else Child = p;
        }
        var kids = p.Children; var old = kids.Cast<Box>().ToList(); var byKey = new Dictionary<string, Box>(); foreach (var b in old) if (b.Node.Key != null) byKey[b.Node.Key] = b;
        var next = new List<Box>(n.C.Count); var used = new HashSet<Box>(); var at = 0; var plain = old.Where(b => b.Node.Key == null).ToList();
        foreach (var c in n.C)
        {
            Box? b = null; if (c.Key != null) byKey.TryGetValue(c.Key, out b); else if (at < plain.Count) b = plain[at++];
            if (b == null || used.Contains(b) || !b.Patch(c)) { b = new Box(c); b.Apply(c, true); }
            used.Add(b); next.Add(b);
        }
        if (!old.SequenceEqual(next))
        {
            foreach (var b in old) if (!used.Contains(b)) kids.Remove(b);
            for (var i = 0; i < next.Count; i++) { if (i < kids.Count && kids[i] == next[i]) continue; var b = next[i]; var f = b.IsKeyboardFocusWithin ? Keyboard.FocusedElement : null; if (kids.Contains(b)) kids.Remove(b); kids.Insert(i, b); if (f != null) f.Focus(); }
        }
        p.InvalidateMeasure(); p.InvalidateArrange();
    }
    // ───── الفأرة ─────
    protected override void OnMouseLeftButtonDown(MouseButtonEventArgs e)
    {
        var n = Node; if (n.Inert) return;
        if (n.Drag != null) { _drag = true; CaptureMouse(); var p = e.GetPosition(Target); n.Drag(p.X, p.Y); e.Handled = true; }
        else if (n.ClickAt != null) { var p = e.GetPosition(Target); n.ClickAt(p.X, p.Y); e.Handled = true; }
        if (n.Click != null) { _down = 1; _from = e.GetPosition(this); CaptureMouse(); e.Handled = true; if (Focusable) Keyboard.Focus(this); }
    }
    IInputElement Target => Panel ?? (IInputElement?)Child ?? this;
    protected override void OnMouseMove(MouseEventArgs e) { var p = e.GetPosition(Target); if (_drag) Node.Drag?.Invoke(p.X, p.Y); else Node.Hover?.Invoke(p.X, p.Y); }
    protected override void OnMouseLeftButtonUp(MouseButtonEventArgs e)
    {
        if (_drag) { _drag = false; ReleaseMouseCapture(); Node.DragEnd?.Invoke(); e.Handled = true; }
        if (_down == 0) return; _down = 0; ReleaseMouseCapture(); var p = e.GetPosition(this); e.Handled = true; if (p.X >= -4 && p.Y >= -4 && p.X <= ActualWidth + 4 && p.Y <= ActualHeight + 4) Press();
    }
    protected override void OnMouseRightButtonUp(MouseButtonEventArgs e) { if (Node.Actions is { Count: > 0 }) { e.Handled = true; Menu(); } }
    public bool Menu()
    {
        if (Node.Actions is not { Count: > 0 } l) return false; var m = new ContextMenu { FlowDirection = Win.Dir, PlacementTarget = this, FontSize = 16 }; foreach (var (t, a) in l) { var i = new MenuItem { Header = I18n.Tr(t) }; i.Click += (_, _) => a(); m.Items.Add(i); } m.IsOpen = true; return true;
    }
    public void Press() { if (Node.Enabled && !Node.Inert && Node.Click != null) { Say.CutNext(); Node.Click(); } }
    protected override void OnGotKeyboardFocus(KeyboardFocusChangedEventArgs e) { if (e.NewFocus == this) { BringIntoView(); Node.Focused?.Invoke(); } base.OnGotKeyboardFocus(e); }
    // ───── قارئ الشاشة ─────
    public static string Plain(N n) { if (n.Hidden) return ""; if (n.Name != null) return n.Name; if (n.Kind == K.Text) return n.Text; return string.Join("، ", n.C.Select(Plain).Where(x => x != "")); }
    /// <summary>كل قطعة تترجم لحالها: ترجمة شاشة كاملة كجملة وحدة تعلّق البرنامج</summary>
    static string Words(N n) => n.Hidden ? "" : n.Name != null ? I18n.Tr(n.Name) : n.Kind == K.Text ? I18n.Tr(n.Text) : string.Join(I18n.Tr("، "), n.C.Select(Words).Where(x => x != ""));
    public static string Full(N n) { var s = Words(n); return n.State == null ? s : s + I18n.Tr("، ") + I18n.Tr(n.State); }
    protected override AutomationPeer OnCreateAutomationPeer() => new BoxPeer(this);
}
public class BoxPeer(Box b) : FrameworkElementAutomationPeer(b), IInvokeProvider, IToggleProvider, ISelectionItemProvider
{
    N N => b.Node; bool Leaf => N.Click != null || N.Focusable || N.Kind is K.Text or K.Image or K.Draw || N.Role == Role.Image;
    bool Shown => !N.Hidden && !Buried && (N.Click != null || N.Focusable || N.Kind == K.Text && N.Text != "" || N.Name != null && N.Kind is not (K.Input or K.Slider));
    bool Buried { get { for (var p = VisualTreeHelper.GetParent(b); p != null; p = VisualTreeHelper.GetParent(p)) if (p is Box x && (x.Node.Hidden || x.Node.Inert)) return true; return false; } }
    protected override string GetNameCore() => Shown ? Box.Full(N) : "";
    protected override string GetHelpTextCore() => N.Help == null ? "" : I18n.Tr(N.Help);
    protected override string GetClassNameCore() => "Majlisk";
    protected override string GetAutomationIdCore() => N.Key ?? "";
    protected override bool IsControlElementCore() => Shown; protected override bool IsContentElementCore() => Shown;
    protected override bool IsEnabledCore() => N.Enabled && !N.Inert;
    protected override AutomationControlType GetAutomationControlTypeCore() => N.Click != null ? N.Role switch { Role.Tab => AutomationControlType.TabItem, Role.Radio => AutomationControlType.RadioButton, Role.Check => AutomationControlType.CheckBox, Role.Link => AutomationControlType.Hyperlink, _ => AutomationControlType.Button } : N.Kind == K.Text || N.Focusable ? AutomationControlType.Text : N.Role == Role.Image || N.Kind is K.Image or K.Draw ? AutomationControlType.Image : AutomationControlType.Group;
    protected override List<AutomationPeer>? GetChildrenCore() => N.Hidden || N.Inert || Leaf ? null : base.GetChildrenCore();
    public override object? GetPattern(PatternInterface p) => p switch
    {
        PatternInterface.Invoke when N.Click != null && N.Role is not (Role.Radio or Role.Check or Role.Tab) => this, PatternInterface.Toggle when N.Role == Role.Check && N.Click != null => this, PatternInterface.SelectionItem when N.Role is Role.Radio or Role.Tab && N.Click != null => this, _ => null,
    };
    public void Invoke() { if (!IsEnabled()) throw new ElementNotEnabledException(); b.Dispatcher.BeginInvoke(b.Press); }
    public void Toggle() => Invoke(); public void Select() => Invoke(); public void AddToSelection() => Invoke(); public void RemoveFromSelection() { }
    public ToggleState ToggleState => N.Checked == true ? ToggleState.On : ToggleState.Off; public bool IsSelected => N.Checked == true || N.Selected == true; public IRawElementProviderSimple? SelectionContainer => null;
    public void RaiseChecked(bool on) { if (N.Role == Role.Check) RaisePropertyChangedEvent(TogglePatternIdentifiers.ToggleStateProperty, on ? ToggleState.Off : ToggleState.On, ToggleState); else if (on) RaiseAutomationEvent(AutomationEvents.SelectionItemPatternOnElementSelected); }
}
/// <summary>نص يشوفه المبصر بس (القارئ يسمع اسم الخانة نفسها)</summary>
sealed class Quiet : TextBlock { protected override AutomationPeer? OnCreateAutomationPeer() => null; }
