using System.Text.Json.Nodes;
namespace Majlisk;
/// <summary>البلياردو: الطاولة بالعرض. الفأرة تصوّب، وتضغط وتسحب لورا وتترك فتضرب. والكيبورد والقارئ يلعبون كل شي</summary>
public class PoolBoard : Board
{
    const double TW = 1.27, TH = 2.54, BR = 0.028575, S0 = 783.3239, IX = 102.5893, IY = 132.134, Front = 2206, ImgH = 2288, Lead = 450;
    static readonly (double x, double y)[] Pockets = { (.012, .012), (TW - .012, .012), (-.002, TH / 2), (TW + .002, TH / 2), (.012, TH - .012), (TW - .012, TH - .012) };
    static readonly string[] Files = { "ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء", "طاء" }, Tables = { "green", "navy", "wine", "purple", "gray", "teal", "sand" };
    static readonly (string n, double x, double y)[] Spins = { ("النص", 0, 0), ("فوق", 0, .8), ("فوق يمين", .7, .7), ("يمين", .8, 0), ("تحت يمين", .7, -.7), ("تحت", 0, -.8), ("تحت يسار", -.7, -.7), ("يسار", -.8, 0), ("فوق يسار", -.7, .7) };
    public static readonly string[] Shapes = { "كلاسيكي", "مثلثات", "ألماس", "حلقات" };
    static readonly (string shaft, string butt, string inlay)[] Cues =
    {
        ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#3a1512,#8f3f2f,#5a221a,#230b09", "#a07b2c,#ffe9a8,#7f5f1d"), ("#26282b,#8a9096,#3b3f43,#101113", "#0b0b0c,#4b4d50,#1b1c1e,#050505", "#8c9094,#ffffff,#74787c"), ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#0a1c44,#3f74cc,#17408c,#06102a", "#8c9094,#ffffff,#74787c"), ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#06301f,#2f9a68,#0f5a3a,#031a11", "#a07b2c,#ffe9a8,#7f5f1d"),
        ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#3d0712,#b8304a,#741527,#21030a", "#a07b2c,#ffe9a8,#7f5f1d"), ("#bdb7a6,#ffffff,#e9e4d6,#8f8977", "#9a9484,#ffffff,#dad4c4,#6f6a5c", "#a07b2c,#ffe9a8,#7f5f1d"), ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#7a5a16,#ffe9a8,#d9b45a,#5a4110", "#0b0b0c,#4b4d50,#050505"), ("#b98a4d,#f3d9a4,#e2bd80,#8d6433", "#24104a,#8a5cd0,#4a2a8c,#150a2e", "#8c9094,#ffffff,#74787c"),
    };
    sealed class Ball(int n, double x, double y)
    {
        public int N = n; public double X = x, Y = y, A = 1; public double[] Q = { 1, 0, 0, 0 };
        /// <summary>تتدحرج بقد حركتها على الشاشة (الطاولة ملفوفة بالعرض)</summary>
        public void Roll(double tx, double ty) { double dx = -ty, dy = tx, d = Math.Sqrt(dx * dx + dy * dy); if (d < 1e-6) return; double h = d / BR / 2, s = Math.Sin(h) / d, aw = Math.Cos(h), ax = -dy * s, ay = dx * s, w = Q[0], x0 = Q[1], y0 = Q[2], z0 = Q[3]; var q = new[] { aw * w - ax * x0 - ay * y0, aw * x0 + ax * w + ay * z0, aw * y0 - ax * z0 + ay * w, aw * z0 + ax * y0 - ay * x0 }; var l = Math.Sqrt(q.Sum(v => v * v)); Q = q.Select(v => v / l).ToArray(); }
    }
    readonly Dictionary<int, Ball> _balls = new(); TableConn? _c; TableView? _seen; JsonObject? _p; int _shown = -1; double _from, _until; JsonObject? _shot; double _ang = 270, _pow = 50, _pull, _sx, _sy, _hx, _hy, _lead, _leadPull; int? _call; double _sent = -9999; (double x, double y)? _spot; bool _kb, _dirty = true, _grab, _ball, _spinOpen; (double x, double y) _down, _mouse; double _k = .5, _ox, _oy, _w, _h; string _cueKey = ""; double _cueAt; int _spin; int _off; JsonObject? _target; (double x, double y)? _tp; int _cell = -1; bool _grid, _dead;
    public override double HandH(TableView v) => 0; public override void Reset() { _balls.Clear(); _seen = null; _p = null; _shown = -1; _shot = null; _c = null; _until = 0; _call = null; _spot = null; _grid = false; _target = null; _spinOpen = false; }
    static JsonObject Pl(TableView v) => v.Ui.Obj("pool") ?? new(); List<JsonObject> Bs => _p.Objs("balls"); bool Moving => _shot != null; bool Can => _p.Bool("can") && !Moving && App.Now - _sent > 2500; static int Look(string k, int n) => Session.IsPro ? Math.Clamp(Prefs.LookGet(k), 0, n - 1) : 0;
    TableView Seen(TableView v) => _seen ?? v; (double x, double y)? Cue => _spot ?? (Bs.FirstOrDefault(b => b.Int("n") == 0) is { } b ? (b.Num("x"), b.Num("y")) : null);
    static double Deg(double dx, double dy) => Math.Atan2(dy, dx) * 180 / Math.PI; static double Hyp(double a, double b) => Math.Sqrt(a * a + b * b);
    public override void State(TableConn c, TableView v)
    {
        _c = c; var p = Pl(v); var old = _p; var me = v.Me; var no = p.Int("no"); var last = p.Obj("last"); var changed = old == null || old.Arr("balls").Text() != p.Arr("balls").Text() || old.Bool("can") != p.Bool("can"); _p = p; _dirty = true; if (changed && !_ball || !p.Bool("can")) _spot = null; if (no < _shown) _cueKey = "";
        if (old == null || no > _shown && last == null || no < _shown) { _shown = no; _shot = null; Place(); _until = 0; }
        else if (no > _shown && last != null)
        {
            var mine = last.Int("seat") == me; _lead = _ang; _leadPull = (mine ? Pull() : _pull) / 100 * .24; _shown = no; _sent = -9999; _hx = mine ? _sx : 0; _hy = mine ? _sy : 0; _sx = _sy = 0; _spin = 0; _call = null; _pull = 0; _grid = false; _spinOpen = false; _target = null; _tp = null; Set(last.Objs("before")); _from = App.Now + (mine ? 0 : Lead); if (!mine) _ang = last.Num("angle"); _shot = last; _until = App.Now + Tracker.PoolWait(last, me);
            var w = (int)(_until - App.Now); App.After(w + 30, () => { if (_c != c) return; if (_shot != null && App.Now >= _until - 200) End(); _seen = c.View; App.Draw(); });
        }
        else if (_shot == null && changed) { Place(); _sent = -9999; } if (_shot == null && changed && p.Bool("can") && (old == null || old.Int("no") != no || !old.Bool("can"))) Aim0(); if (App.Now >= _until) _seen = v;
    }
    void End() { _shot = null; _dirty = true; Place(); if (_p.Bool("can")) Aim0(); }
    void Set(List<JsonObject> l) { var ids = l.Select(b => b.Int("n")).ToHashSet(); foreach (var k in _balls.Keys.Where(k => !ids.Contains(k)).ToList()) _balls.Remove(k); foreach (var b in l) { if (!_balls.TryGetValue(b.Int("n"), out var x)) _balls[b.Int("n")] = x = new(b.Int("n"), 0, 0); x.X = b.Num("x"); x.Y = b.Num("y"); x.A = 1; } }
    void Place() { Set(Bs); foreach (var b in _balls.Values) if (b.N != 0) b.Q = new[] { 1.0, 0, 0, 0 }; }
    void Aim0() { if (Cue is not { } c) return; if (Bs.Where(b => b.Bool("mine")).OrderBy(b => Hyp(b.Num("x") - c.x, b.Num("y") - c.y)).FirstOrDefault() is { } t) _ang = Norm(Deg(t.Num("x") - c.x, t.Num("y") - c.y)); _off = 0; _target = null; _tp = null; } static double Norm(double a) => ((a % 360) + 360) % 360;
    // ───── الأماكن على الشاشة ─────
    double X(double y) => _ox + (Front - IY - y * S0) * _k; double Y(double x) => _oy + (IX + x * S0) * _k; (double x, double y) T(double sx, double sy) => (((sy - _oy) / _k - IX) / S0, (Front - IY - (sx - _ox) / _k) / S0); double S => S0 * _k;
    double Pull() => _grab ? _pull : _kb ? _pow : 0;
    List<P>? Tick()
    {
        var now = App.Now; if (_shot != null) { Step(now); return Pic(now); } var watch = _p != null && !_p.Bool("can") && _seen is { Over: false } && _c?.Cue is { } m && m.Int("n", -1) == _p.Int("no"); if (watch && Follow(_c!.Cue!)) return Pic(now); Push(now); if (_dirty || _p.Bool("call") && Can) { _dirty = false; return Pic(now); } return null;
    }
    bool Follow(JsonObject m) { var d = ((m.Int("a") / 10.0 - _ang) % 360 + 540) % 360 - 180; var dp = m.Int("p") - _pull; _ang = Norm(_ang + d * .25); _pull += dp * .25; var far = false; if (_balls.GetValueOrDefault(0) is { } b) { var s = Bs.FirstOrDefault(x => x.Int("n") == 0); var x = m.Has("x") ? m.Int("x") / 1000.0 : s.Num("x"); var y = m.Has("y") ? m.Int("y") / 1000.0 : s.Num("y"); double dx = x - b.X, dy = y - b.Y; if (Hyp(dx, dy) > .0004) { b.Roll(dx * .25, dy * .25); b.X += dx * .25; b.Y += dy * .25; far = true; } } return far || Math.Abs(d) > .05 || Math.Abs(dp) > .3; }
    /// <summary>غيرك يشوف عصاك وأنت تصوّب</summary>
    void Push(double now) { if (!Can || _c == null || _c.Local || now - _cueAt < 80) return; var a = (int)Math.Round(Norm(_ang) * 10) % 3600; var at = _spot is { } s ? $",\"x\":{(int)Math.Round(s.x * 1000)},\"y\":{(int)Math.Round(s.y * 1000)}" : ""; var t = $"{{\"type\":\"cue\",\"n\":{_p.Int("no")},\"a\":{a},\"p\":{(int)Pull()}{at}}}"; if (t == _cueKey) return; _cueKey = t; _cueAt = now; _c.SendRaw(t); }
    void Step(double now)
    {
        var t = (now - _from) / 1000; if (t < 0) return; var pot = _shot.Objs("potted").Select(x => x.Int("n")).ToHashSet();
        foreach (var o in _shot.Objs("path")) { if (!_balls.TryGetValue(o.Int("n"), out var b)) continue; var a = Pts(o); var end = a.Length / 3 - 1; if (end < 0) continue; int lo = 0, hi = end; while (lo < hi) { var m = (lo + hi + 1) / 2; if (a[m * 3] <= t) lo = m; else hi = m - 1; } double nx, ny; if (lo >= end) { nx = a[end * 3 + 1]; ny = a[end * 3 + 2]; } else { var f = Math.Clamp((t - a[lo * 3]) / Math.Max(1e-4, a[lo * 3 + 3] - a[lo * 3]), 0, 1); nx = a[lo * 3 + 1] + (a[lo * 3 + 4] - a[lo * 3 + 1]) * f; ny = a[lo * 3 + 2] + (a[lo * 3 + 5] - a[lo * 3 + 2]) * f; } b.Roll(nx - b.X, ny - b.Y); b.X = nx; b.Y = ny; if (pot.Contains(b.N)) b.A = Math.Clamp(1 - (t - (a[end * 3] - .05)) / .12, 0, 1); }
        if (t >= _shot.Num("dur") + .1) End();
    }
    JsonObject? _ptsOf; readonly Dictionary<int, double[]> _pts = new(); double[] Pts(JsonObject o) { if (_ptsOf != _shot) { _ptsOf = _shot; _pts.Clear(); } var n = o.Int("n"); if (!_pts.TryGetValue(n, out var a)) _pts[n] = a = (o.Arr("pts") ?? new()).Select(x => J.AsNum(x) ?? 0).ToArray(); return a; }
    List<P> Pic(double now)
    {
        var l = new List<P>(); if (_p == null) return l; var d = 2 * BR * S; if (_p.Bool("call") && Can) for (var i = 0; i < 6; i++) l.Add(P.Circle(X(Pockets[i].y), Y(Pockets[i].x), .068 * S, null, _call == i ? "#ffd968" : "#" + ((int)(130 + 70 * Math.Sin(now / 300))).ToString("x2") + "ffd968", _call == i ? 5 : 2.5));
        var live = _balls.Values.Where(b => b.A > 0).OrderBy(b => b.X).ToList(); foreach (var b in live) l.Add(P.Circle(X(b.Y) + d * .1, Y(b.X) + d * .26, d * .72, $"rad:#{(int)(b.A * 158):x2}000000,#{(int)(b.A * 120):x2}000000,#00000000")); foreach (var b in live) l.Add(P.Ball(b.N, X(b.Y), Y(b.X), d, b.Q, b.A));
        if (_grid && _cell >= 0) { double cx = CellX(_cell), cy = CellY(_cell), cw = TW / 9 * S, ch = TH / 17 * S; l.Add(P.Rect(X(cy) - ch / 2, Y(cx) - cw / 2, ch, cw, "#22ffffff", 4, "#ffe28a", 2.5)); }
        if (_shot != null) { if (now < _from + 260 && _shot.Objs("before").FirstOrDefault(b => b.Int("n") == 0) is { } s) { var t = now - _from; var e = t + Lead; var pull = t < 0 ? _leadPull + (.18 * _shot.Num("power") / 100 - _leadPull) * Math.Min(1, e / 330) : 0; var turn = ((_shot.Num("angle") - _lead) % 360 + 540) % 360 - 180; turn *= Math.Pow(1 - Math.Min(1, e / 200), 2); CuePic(l, s.Num("x"), s.Num("y"), t < 0 ? _shot.Num("angle") - turn : _shot.Num("angle"), pull, t < 0 ? 1 : 1 - t / 260, _hx, _hy); } }
        else if (_p.Bool("can") && Cue is { } c) CuePic(l, c.x, c.y, _ang, Pull() / 100 * .24, App.Now - _sent < 2500 ? .6 : 1, _sx, _sy); else if (_seen is { Over: false } && !_p.Bool("practice") && _balls.GetValueOrDefault(0) is { } b0) CuePic(l, b0.X, b0.Y, _ang, _pull / 100 * .24, 1, 0, 0);
        // القوة على الحافة تحت
        if (_p.Bool("can") && _shot == null) { double x0 = X(TH * .7), x1 = X(TH * .3), y = Y(TW + .062); l.Add(P.Rect(x0, y - 4, x1 - x0, 8, "#a0000000", 4, "#55ffffff", 1)); var pw = Pull(); if (pw > 0) l.Add(P.Rect(x0, y - 4, (x1 - x0) * pw / 100, 8, pw < 40 ? "#43c46b" : pw < 75 ? "#f2c94c" : "#eb4b3d", 4)); } return l;
    }
    void CuePic(List<P> l, double x, double y, double ang, double pull, double al, double tx, double ty)
    {
        double d = 2 * BR * S, len = 1.05 * S, g = d * (.62 - .24 * ty) + pull * S, w0 = d * .2, w1 = d * .46; var (sh, bt, il) = Cues[Look("poolCue", Cues.Length)]; double W(double t) => w0 + (w1 - w0) * t; l.Add(P.Push(X(y), Y(x), ang + 90 + 180, al)); l.Add(P.Push(0, -d * .3 * tx, 0)); l.Add(P.Poly("#5a000000", null, 0, g + d * .2, d * .3 - w0 / 2, g + len, d * .42 - w1 / 2, g + len, d * .42 + w1 / 2, g + d * .2, d * .3 + w0 / 2));
        void Part(double a, double b, string c) { double wa = W(a) / 2, wb = W(b) / 2; l.Add(P.Poly("lin:" + c, null, 0, g + a * len, -wa, g + b * len, -wb, g + b * len, wb, g + a * len, wa)); } void Dia(double t) { var hw = W(t) * .31; l.Add(P.Poly("#fffaf0", null, 0, g + (t - .021) * len, 0, g + t * len, -hw, g + (t + .021) * len, 0, g + t * len, hw)); } const string Blk = "#120d0b,#574236,#0c0807", Iv = "#d9d4c5,#ffffff,#a9a492"; Part(0, .012, "#2b6fb8,#69b0ee,#1d4f88"); Part(.012, .035, Iv); Part(.035, .6, sh);
        switch (Look("poolCueShape", 4))
        {
            case 1: Part(.72, .985, bt); Part(.6, .72, sh); void Sp(double a, double k, string c) => l.Add(P.Poly("lin:" + c, null, 0, g + a * len, 0, g + .72 * len, -W(.72) / 2 * k, g + .72 * len, W(.72) / 2 * k)); Sp(.605, 1, il); Sp(.622, .82, bt); Part(.6, .606, il); Part(.76, .768, il); Part(.768, .9, Blk); Part(.9, .908, il); break;
            case 2: Part(.6, .612, il); Part(.612, .985, bt); foreach (var t in new[] { .65, .7, .75 }) Dia(t); Part(.79, .796, il); Part(.796, .9, Blk); Part(.9, .906, il); Dia(.944); break;
            case 3: Part(.6, .61, il); Part(.61, .985, bt); foreach (var t in new[] { .632, .654, .676, .698, .905, .927, .949 }) Part(t, t + .007, il); Part(.72, .88, Blk); Part(.713, .72, il); Part(.88, .887, il); break;
            default: Part(.6, .615, il); Part(.615, .68, Blk); Part(.68, .9, bt); Part(.9, .985, Blk); break;
        }
        Part(.985, 1, il); l.Add(P.Pop()); l.Add(P.Pop());
    }
    public override N Stage(TableConn c, TableView v, double w, double h)
    {
        _c = c; _p ??= Pl(v); _k = Math.Min((w - 16) / Front, (h - 12) / 1200); _w = Front * _k; _h = 1200 * _k; _ox = (w - _w) / 2; _oy = (h - _h) / 2; var g = U.Canvas(w, h); var file = $"pool/pool_table_{Tables[Look("poolTable", Tables.Length)]}.png"; double iw = 1200 * _k, ih = ImgH * _k;
        g.Add(U.Canvas(_w, _h, U.Draw(_w, _h, P.Img(file, (Front - ImgH / 2) * _k - iw / 2, 600 * _k - ih / 2, iw, ih, 90)).Id("img").Hide()).With(n => { n.Clip = true; n.Shadow = false; }).At(_ox, _oy, 1).Hide());
        var d = U.Draw(w, h, Pic(App.Now).ToArray()).At(0, 0, 3).Id("pool").Say(_grid ? "مربعات الطاولة" : "طاولة البلياردو", "الأسهم تلف العصا وتغير القوة، والمسافة تضرب"); d.Focusable = true; d.Tick = Tick; d.Hover = Hover; d.Drag = Drag; d.DragEnd = Up; d.Keys = k => !k.Ctrl && Key(c, v, k); d.Default = true; d.Hidden = false; g.Add(d); _dirty = true;
        if (_spinOpen) { const double r = 96; var q = new double[] { 1, 0, 0, 0 }; var sp = U.Draw(r * 2 + 8, r * 2 + 8, P.Ball(0, r + 4, r + 4, r * 2, q), P.Line(r * .45 + 4, r + 4, r * 1.55 + 4, r + 4, "#55000000"), P.Line(r + 4, r * .45 + 4, r + 4, r * 1.55 + 4, "#55000000"), P.Circle(r + 4 + _sx * r * .55, r + 4 - _sy * r * .55, r * .17, "rad:#69b0ee,#2b6fb8", "#f4efe0", 4)); sp.Drag = (x, y) => { double a = (x - r - 4) / (r * .55), b = -(y - r - 4) / (r * .55), n = Hyp(a, b); if (n > 1) { a /= n; b /= n; } if (n < .08) a = b = 0; _sx = a; _sy = b; App.Draw(); }; sp.DragEnd = () => { }; g.Add(BalootBoard.Panel(w / 2, h / 2 - 50, 300, U.Txt("نقطة الضرب", 18, Th.Soft, 800), sp.With(n => n.Self = A.Center), U.Btn("تم", () => { _spinOpen = false; App.Draw(); }, null, true)).Id("spin")); }
        var s = Seen(v); if (s.Over || s.Ui.Objs("buttons").Count > 0) g.Add(BalootBoard.Over(s.Ui.Str("status"), 440, w / 2, h / 2)); return g;
    }
    public override N? Top(TableConn c, TableView v)
    {
        if (Pl(v).Bool("practice")) return null; var s = Seen(v); var r = U.Row(10).Id("score"); foreach (var x in s.Ui.Objs("seats")) { var me = x.Int("seat") == v.Me; var on = x.Bool("turn") && !s.Over; var uid = v.Uid(x.Int("seat")); var n = U.Row(9, Ui.Avatar(uid, x.Str("name"), 34), U.Col(0, U.Txt(me ? "أنت" : x.Str("name"), 14, on ? Th.Gold : null, 800).With(t => { t.Ellipsis = true; t.MaxW = 150; }), U.Txt(x.Str("note"), 12, Th.Dim, 600).With(t => { t.Ellipsis = true; t.MaxW = 170; }))).P(11, 3).Look(on ? Th.Edge(.18) : "#50000000", on ? Th.Gold : "#40ffffff", 13, on ? 2 : 1).Sz(null, 52).Say($"{(me ? "أنت" : x.Str("name"))}، {x.Str("note")}{(on ? "، عليه الدور" : "")}").Id("pl" + x.Int("seat")); if (!me && !uid.StartsWith("bot-") && uid != "") n.On(() => TableMenu.Member(uid)); else n.Focusable = true; r.Add(n); } return r;
    }
    public override string TurnText(TableConn c, TableView v) { var s = Seen(v); return Moving ? "" : s.Over ? "انتهت اللعبة" : _p.Bool("practice") ? "تدريب" : s.Ui.Bool("myTurn") ? _p.StrN("hand") != null ? "دورك، والبيضاء بيدك" : "دورك" : base.TurnText(c, s); }
    void Send(string id) { Say.CutNext(); _c?.Send("cards", ("action", J.Of(("op", "button"), ("id", id)))); }
    public override List<Act> Acts(TableConn c, TableView v)
    {
        var l = new List<Act>(); if (v.Me == null) return l; var s = Seen(v); var i = 1; foreach (var b in s.Ui.Objs("buttons")) { var id = b.Str("id"); l.Add(new(b.Str("label"), () => Send(id), (i++).ToString(), b.Bool("primary"))); } var can = _p.Bool("can") && !Moving;
        if (!s.Over && l.Count == 0) { l.Add(new("اضرب", Fire, "Space", true, On: can)); l.Add(new("الكرة الجاية", () => Next(1), "N", On: can)); l.Add(new("نقطة الضرب", () => { if (!App.P.ReaderOn) { _spinOpen = !_spinOpen; App.Draw(); } else SpinStep(); }, "C", Say: "نقطة الضرب: " + SpinName(), On: can)); if (_p.Bool("call")) l.Add(new(_call is { } k ? "جيب السوداء: " + (_p.Strs("pockets").GetOr(k) ?? "") : "حدد جيب السوداء", CallStep, "P", _call == null, On: can)); }
        if (_p.Bool("practice")) { l.Add(new("رتّب الكور من جديد", () => Send("rack"), "R", On: can)); l.Add(new("ارجع قبل الضربة", () => Send("undo"), "U", On: can && _p.Bool("undo"))); } if (s.Over) l.AddRange(TablePage.Again(c, v)); return l;
    }
    string SpinName() => _sx == 0 && _sy == 0 ? "النص" : Spins.OrderBy(s => Hyp(s.x - _sx, s.y - _sy)).First().n; void SpinStep() { _spin = (_spin + 1) % 9; _sx = Spins[_spin].x; _sy = Spins[_spin].y; Sounds.Pool("tick"); Say.Now("نقطة الضرب: " + Spins[_spin].n); App.Draw(); } void CallStep() { _call = _call == null ? 0 : (_call + 1) % 6; Sounds.Pool("tick"); Say.Now("جيب السوداء: " + (_p.Strs("pockets").GetOr(_call.Value) ?? "")); App.Draw(); }
    void WhyNot() => Say.Now(Moving ? "الكور لسه تتحرك" : "ليس دورك"); void Fire() { _kb = true; Shoot(_pow); }
    void Shoot(double p) { if (!Can) { WhyNot(); return; } if (_p.Bool("call") && _call == null) { _pull = 0; Say.Now("حدد جيب السوداء أول"); Sounds.Illegal(); _dirty = true; return; } _sent = App.Now; Send($"s:{((int)Math.Round(_ang * 1000) % 360000 + 360000) % 360000}:{Math.Clamp((int)Math.Round(p), 1, 100)}:{(int)Math.Round(_sx * 100)}:{(int)Math.Round(_sy * 100)}:{(_call is { } k ? k.ToString() : "-")}"); }
    // ───── الفأرة ─────
    void Hover(double x, double y) { if (Hyp(x - _mouse.x, y - _mouse.y) < .6) return; var far = _mouse != default; _mouse = (x, y); if (!far || !Can || _spinOpen || Cue is not { } c) return; if (x < _ox || x > _ox + _w || y < _oy || y > _oy + _h) return; var (tx, ty) = T(x, y); if (Hyp(tx - c.x, ty - c.y) < .04) return; _ang = Norm(Deg(tx - c.x, ty - c.y)); _kb = false; _target = null; _tp = null; _dirty = true; }
    void Drag(double x, double y)
    {
        if (_dead) return; if (!_grab && !_ball) { _down = (x, y); _pull = 0; if (!Can || Cue is not { } c0) { _dead = true; return; } var (ax, ay) = T(x, y); if (_p.Bool("call")) { var i = Enumerable.Range(0, 6).MinBy(k => Hyp(ax - Pockets[k].x, ay - Pockets[k].y)); if (Hyp(ax - Pockets[i].x, ay - Pockets[i].y) < .11) { _call = i; Sounds.Pool("tick"); App.Draw(); _dead = true; return; } } if (Hyp(ax - c0.x, ay - c0.y) < BR * 1.8 && _p.StrN("hand") != null) { _ball = true; return; } _grab = true; _kb = false; return; }
        if (_ball) { var (bx, by) = T(x, y); MoveCue(bx, by); _dirty = true; return; } var r = (_ang + 90) * Math.PI / 180; _pull = Math.Clamp(-((x - _down.x) * Math.Cos(r) + (y - _down.y) * Math.Sin(r)) / 190 * 100, 0, 100); _dirty = true;
    }
    void Up() { _dead = false; if (_ball) { _ball = false; if (_spot is { } s) Send($"p:{(int)Math.Round(s.x * 1000)}:{(int)Math.Round(s.y * 1000)}"); } else if (_grab) { _grab = false; if (_pull >= 4) Shoot(_pull); _pull = 0; } _dirty = true; }
    double MinY => _p.StrN("hand") == "kitchen" ? TH * .75 : BR; bool Free(double x, double y) => x >= BR && x <= TW - BR && y >= MinY - .0005 && y <= TH - BR && !Bs.Any(b => b.Int("n") != 0 && Hyp(b.Num("x") - x, b.Num("y") - y) < 2 * BR + .001);
    void MoveCue(double x, double y) { x = Math.Clamp(x, BR + .001, TW - BR - .001); y = Math.Clamp(y, MinY + .001, TH - BR - .001); if (!Free(x, y)) return; _spot = (x, y); if (_balls.GetValueOrDefault(0) is { } b) { b.Roll(x - b.X, y - b.Y); b.X = x; b.Y = y; } }
    // ───── لوحة المفاتيح والقارئ ─────
    static double CellX(int id) => (8 - id % 9 + .5) * TW / 9; static double CellY(int id) => (id / 9 + .5) * TH / 17; static int CellOf(double x, double y) => Math.Clamp((int)(y / (TH / 17)), 0, 16) * 9 + Math.Clamp(8 - (int)(x / (TW / 9)), 0, 8); (double x, double y) At(JsonObject b) => b.Int("n") == 0 && _spot is { } s ? s : (b.Num("x"), b.Num("y")); List<JsonObject> In(int id) => Bs.Where(b => { var (x, y) = At(b); return CellOf(x, y) == id; }).ToList();
    static string? Pocket(int id) { int r = id / 9, c = id % 9; return c is not (0 or 8) ? null : r is 0 or 16 ? "جيب الزاوية" : r == 8 ? "جيب النص" : null; } string CellText(int id) { var b = In(id); return string.Join("، ", new[] { $"{Files[id % 9]} {id / 9 + 1}", b.Count == 0 && Pocket(id) == null ? "فاضي" : null, b.Count > 0 ? string.Join("، ", b.Select(x => x.Str("name"))) : null, Pocket(id) }.Where(x => x != null)); }
    JsonObject? FirstHit() { if (Cue is not { } c) return null; var r = _ang * Math.PI / 180; double dx = Math.Cos(r), dy = Math.Sin(r); return Bs.Where(b => b.Int("n") != 0).Select(b => { double rx = b.Num("x") - c.x, ry = b.Num("y") - c.y, al = rx * dx + ry * dy, sd = -rx * dy + ry * dx; return (b, d: al <= 0 || Math.Abs(sd) >= 2 * BR ? double.MaxValue : al - Math.Sqrt(4 * BR * BR - sd * sd)); }).Where(z => z.d < double.MaxValue).OrderBy(z => z.d).FirstOrDefault().b; }
    string HitText() { var h = FirstHit(); var t = _target; return t != null && h != null && h.Int("n") == t.Int("n") ? _off == 0 ? "نص الكورة" : $"{(_off > 0 ? "يمينها" : "يسارها")} {Math.Abs(_off)}{(Math.Abs(_off) >= 42 ? "، رقيقة" : "")}" : h != null ? $"تلمس {h.Str("name")} أول" : t != null ? "ما تلمس الكورة" : "ما فيه كورة قدامها"; }
    void Turn() { if (Cue is not { } c || _tp is not { } t) return; var d = Hyp(t.x - c.x, t.y - c.y); var sd = Math.Clamp(_off / 50.0 * 2 * BR / Math.Max(d, 2 * BR), -1, 1); _ang = Norm(Deg(t.x - c.x, t.y - c.y) + Math.Asin(sd) * 180 / Math.PI); _dirty = true; }
    void Choose(JsonObject? b, double x, double y, string where) { _target = b; _tp = (x, y); _off = 0; _grid = false; _kb = true; Turn(); App.Draw(); Say.Now(b != null ? $"العصا على {b.Str("name")}. {b.Str("way")}. القوة {(int)Math.Round(_pow / 10)}" : $"العصا على {where}. {HitText()}"); }
    void Next(int d) { if (!Can) { WhyNot(); return; } var c = Cue ?? (0, 0); var l = Bs.Where(b => b.Int("n") != 0).OrderByDescending(b => b.Bool("mine")).ThenBy(b => Hyp(b.Num("x") - c.x, b.Num("y") - c.y)).ToList(); if (l.Count == 0) return; var i = _target == null ? -1 : l.FindIndex(b => b.Int("n") == _target.Int("n")); var t = l[i < 0 ? d > 0 ? 0 : l.Count - 1 : (i + d + l.Count) % l.Count]; Choose(t, t.Num("x"), t.Num("y"), ""); }
    void AimStep(int d)
    {
        if (!Can) { WhyNot(); return; } _kb = true; if (_target == null && _tp == null || !App.P.ReaderOn) { _target = null; _tp = null; _ang = Norm(_ang + d * .3); _dirty = true; if (App.P.ReaderOn) { Sounds.Pool("tick"); Say.Now(HitText()); } return; }
        var n = Math.Clamp(_off + d, -60, 60); if (n == _off) { Sounds.Pool("off"); return; } _off = n; Turn(); Sounds.Pool("tick"); var h = FirstHit(); if (_target != null && h?.Int("n") != _target.Int("n")) Sounds.Pool(h == null ? "off" : "wrong", _off / 60.0); else if (_target != null && _off == 0) Sounds.Pool("center"); else if (_target != null) Sounds.PoolTone(1 + Math.Abs(_off) * 13 / 50, _off / 50.0); else if (h != null) Sounds.Pool("wrong"); Say.Now(HitText());
    }
    void Put(int id) { if (!Can || _p.StrN("hand") == null) { WhyNot(); return; } double x = CellX(id), y = CellY(id), q = TW / 9 * .3; var s = new[] { (0, 0), (-q, 0), (q, 0), (0, -q), (0, q), (-q, -q), (q, q), (-q, q), (q, -q) }.Select(o => (x: x + o.Item1, y: y + o.Item2)).Where(o => Free(o.x, o.y)).ToList(); if (s.Count == 0) { Sounds.Illegal(); Say.Now(_p.StrN("hand") == "kitchen" && id / 9 < 13 ? "حطها ورا الخط: الصفوف من 14 إلى 17" : "المكان مو فاضي"); return; } _spot = s[0]; if (_balls.GetValueOrDefault(0) is { } b) { b.X = s[0].x; b.Y = s[0].y; } Send($"p:{(int)Math.Round(s[0].x * 1000)}:{(int)Math.Round(s[0].y * 1000)}"); Sounds.Pool("rail"); Say.Now($"البيضاء صارت في {Files[id % 9]} {id / 9 + 1}"); _dirty = true; }
    public override bool Key(TableConn c, TableView v, Key k)
    {
        if (k.Name == "W") { Say.Now(_p.Str("all")); return true; } if (k.Name == "G" && v.Me != null) { _grid = !_grid; if (_cell < 0 && Cue is { } q) _cell = CellOf(q.x, q.y); App.Draw(); Say.Now(_grid ? "مربعات الطاولة. " + CellText(Math.Max(0, _cell)) : "رجعت للتصويب"); App.P.Focus("pool"); return true; } if (v.Me == null) return false;
        if (k.Name == "N") { Next(k.Shift ? -1 : 1); return true; } if (k.Name == "C" && !App.P.ReaderOn) { _spinOpen = false; SpinStep(); _dirty = true; return true; }
        if (_grid) { int r = _cell / 9, f = _cell % 9; switch (k.Name) { case "Up": r--; break; case "Down": r++; break; case "Right": f--; break; case "Left": f++; break; case "Enter": { var bl = In(_cell).FirstOrDefault(b => b.Int("n") != 0); if (!Can) WhyNot(); else if (bl == null && _p.StrN("hand") != null) Put(_cell); else if (bl == null && In(_cell).Count > 0) Say.Now("هذي البيضاء، اختر مكان ثاني"); else Choose(bl, bl?.Num("x") ?? CellX(_cell), bl?.Num("y") ?? CellY(_cell), CellText(_cell)); return true; } case "Space": { var bl = In(_cell); Say.Now(bl.Count == 0 ? CellText(_cell) : string.Join(". ", bl.Select(b => $"{b.Str("name")} {b.Str("at")}. {b.Str("near")}{(b.Int("n") != 0 && b.Str("way") != "" ? ". " + b.Str("way") : "")}"))); return true; } default: return false; } if (r is < 0 or > 16 || f is < 0 or > 8) { Sounds.Pool("off"); return true; } _cell = r * 9 + f; Sounds.PoolTone(r + 1, 1 - 2 * f / 8.0); _dirty = true; Say.Now(CellText(_cell)); return true; }
        switch (k.Name) { case "Right": AimStep(k.Shift ? 1 : 5); return true; case "Left": AimStep(k.Shift ? -1 : -5); return true; case "Up" or "Down": if (!Can) { WhyNot(); return true; } _kb = true; _pow = Math.Clamp(_pow + (k.Name == "Up" ? 1 : -1) * (k.Shift ? 2 : 10), k.Shift ? 2 : 10, 100); Sounds.Pool("tick"); Say.Now("القوة " + (k.Shift ? (_pow / 10).ToString("0.#") : ((int)Math.Round(_pow / 10)).ToString())); _dirty = true; return true; } return false;
    }
    public override void Read(TableConn c, TableView v, string dir) { var r = Seen(v).Ui.Obj("reads"); if (dir == "Down") Say.Now(_p.Str("all")); else if (dir == "Up") Say.Now(r.Str("up") is { Length: > 0 } u ? u : TurnText(c, v)); else Say.Now(r.Str(dir.ToLowerInvariant())); }
}
