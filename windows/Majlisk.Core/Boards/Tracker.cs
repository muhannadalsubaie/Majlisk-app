using System.Text.Json.Nodes;
namespace Majlisk;

/// <summary>أصوات اللعب وإعلانات الدور: من الحالة نفسها، فتشتغل والنافذة مصغّرة</summary>
public class Tracker
{
    public const double TrickHold = 1500, PoolLead = 450;
    TableView? _p; string? _turn, _bid, _dbl;
    static void After(double ms, Action a) => App.After(ms, a);
    public static int LastSlam = -1, ShakeNo; public static bool MineSlam;
    public void Update(TableView v)
    {
        if (v.Game != null) { BalootState(v, v.Game); Reset2(); }
        else if (v.Cards != null) { _p = v; _turn = null; CardsState(v, v.Cards); }
        else if (v.Domino != null || v.Jackaroo != null || v.Ludo != null) Other(v);
        else { _p = null; _turn = _bid = _dbl = null; Reset2(); _started = false; }
        if (v.Game == null && v.Cards == null) _p = v;
    }
    void BalootState(TableView v, JsonObject g)
    {
        var p = _p?.Game; _p = v;
        if (p != null)
        {
            BalootSounds(p, g, v);
            if (g.Int("trickNo") == p.Int("trickNo") + 1 && g.Obj("lastTrick") != null && g.Arr("trick")!.Count == 0) After(TrickHold, Sounds.Collect);
            if (p.Obj("sawaReveal") != null && g.Obj("sawaReveal") == null) Sounds.Collect();
        }
        var key = Baloot.TurnKey(g);
        if (key != null && key != _turn) { Sounds.Turn(); if (Prefs.Muted) Say.Game("دورك"); }
        _turn = key;
        var phase = g.Str("phase"); var t = g.Int("turn");
        var bid = phase == "bidding" && !g.Bool("dealing") && t != v.Me ? $"{g.Int("bidRound", 1)}|{t}" : null;
        if (bid != null && bid != _bid) After(700, () => Say.Game("دور " + v.Name(t)));
        _bid = bid;
        var d = g.Obj("doubling"); var who = phase == "doubling" ? Baloot.Deciders(d) : new(); var dk = who.Count == 0 ? null : d.Int("level") + "|" + string.Concat(who);
        if (dk != null && dk != _dbl) { var lb = Baloot.DoubleLabel(d!); var s = v.Me is { } m && who.Contains(m) ? "دورك، بس أو " + lb : $"دور {who.Select(v.Name).Join(" و")}، {(who.Count > 1 ? "يختارون" : "يختار")} بس أو {lb}"; After(700, () => Say.Game(s)); }
        _dbl = dk;
    }
    static void BalootSounds(JsonObject p, JsonObject g, TableView v)
    {
        int Total(JsonObject x) => x.Ints("handCounts").Sum(); var (a, b) = (Total(g), Total(p));
        if (a > b) Sounds.Deal(); else if (g.Str("phase") == "bidding" && g.Int("bidRound", 1) == 1 && p.Str("phase") == "bidding" && (p.Int("bidRound", 1) == 2 || p.Int("dealer") != g.Int("dealer"))) Sounds.Deal();
        var (t, pt) = (Baloot.Played(g.Arr("trick")), Baloot.Played(p.Arr("trick"))); var last = Baloot.Played(g.Obj("lastTrick").Arr("cards")); var (no, pno) = (g.Int("trickNo"), p.Int("trickNo"));
        (int seat, Card card)? played = no == pno && t.Count > pt.Count ? t[^1] : no == pno + 1 && last.Count == 4 && pt.Count < 4 ? last[3] : null;
        var slam = v.O.Obj("slam"); var fresh = slam != null && slam.Int("n") != LastSlam; if (slam != null) LastSlam = slam.Int("n");
        if (played is { } c)
        {
            var mine = c.seat == v.Me && MineSlam;
            if (mine || fresh && slam.Int("seat") == c.seat && c.seat != v.Me) { MineSlam = false; Sounds.Slam(); ShakeNo++; }
            else if (g.Obj("contract").Str("mode") == "hokm" && g.Obj("contract").Str("trump") == c.card.Suit) Sounds.Cut(); else Sounds.Card();
        }
        var (kd, pk) = (g.Objs("kindDeclared"), p.Objs("kindDeclared")); var (de, pd) = (g.Objs("declared"), p.Objs("declared"));
        if (kd.Count > pk.Count) Sounds.Project(kd.Skip(pk.Count).Select(k => k.Str("kind")).ToList()); else if (kd.Count == 0 && de.Count > pd.Count) Sounds.Project(de.Skip(pd.Count).SelectMany(x => x.Strs("kinds")).ToList());
        if (de.Count(x => x.Arr("faces")?.Count > 0) > pd.Count(x => x.Arr("faces")?.Count > 0)) Sounds.ProjectReveal();
        if (g.IntN("balootSeat") != null && p.IntN("balootSeat") == null) Sounds.Baloot();
        if (g.Obj("qaidResult") is { } q && p.Obj("qaidResult") == null) Sounds.Qaid(q.Bool("correct"));
        int? team = v.Me is { } m ? m % 2 : null; var won = g.Obj("outcome").Str("status") == "won"; var ok = team == null || g.Obj("outcome").IntN("winner") == team;
        if (g.Obj("lastHand") is { } lh && p.Obj("lastHand") == null) { After(TrickHold + 200, () => Sounds.HandEnd(lh.IntN("kaboot") != null)); if (won) After(TrickHold + 1600, () => Sounds.MatchEnd(ok)); }
        else if (won && p.Obj("outcome").Str("status") != "won") After(300, () => Sounds.MatchEnd(ok));
    }

    // ───── الدومينو والجاكارو واللودو ─────
    string? _sig, _prompt, _phase, _ludoLast, _lock; bool _mine; int? _deal, _ludoTurn, _ludoDone; public const double Step = .22;
    void Reset2() { _sig = _prompt = _phase = _ludoLast = _lock = null; _mine = false; _deal = _ludoTurn = _ludoDone = null; }
    void Other(TableView v)
    {
        var (d, j, l, ui) = (v.Domino, v.Jackaroo, v.Ludo, v.Ui); var s = (d ?? j ?? l)!; var last = s.Obj("lastMove"); var phase = s.Str("phase");
        var sig = last.Text() + "|" + phase + "|" + (d != null ? $"{d.Int("handNo")}|{d.Arr("boneyard")?.Count}" : j != null ? j.Int("dealNo").ToString() : $"{l.Int("turn")}|{l.Text2("dice")}|{l.Text2("pool")}|{l.Obj("lastRolled").Int("seq")}");
        var first = _sig == null; var changed = sig != _sig; _sig = sig; var kind = last.Str("kind");
        if (d != null)
        {
            var lc = d.Obj("lockCall") is { } x ? $"{x.Int("seat")}|{x.Bool("double")}" : null; if (lc != null && lc != _lock && !first && !Sounds.ConsumeLocal("lock")) Sounds.DominoLockCall(d.Obj("lockCall").Bool("double")); _lock = lc;
            if (changed)
            {
                if (first && d.Arr("line")?.Count == 0 && phase == "playing" || _phase != null && _phase != "playing" && phase == "playing") Sounds.DominoShuffle();
                else if (!first && kind == "draw") Sounds.DominoDraw(); else if (!first && kind == "play") { if (!Sounds.ConsumeLocal("domino")) Sounds.DominoTile(); } else if (!first && kind == "pass") Sounds.DominoPass();
                if (!first && kind == "play" && phase == "playing" && (d.Arr("hands").GetAt(last.Int("seat", -1)) as JsonArray)?.Count == 1) Sounds.DominoLast(.25);
                if (!first && _phase == "playing" && phase is "handOver" or "matchOver" && !first && _phase == "playing") { if (d.Obj("lastHand").Str("kind") == "ghashim") Sounds.DominoGhashim(.4); else Sounds.DominoEnd(.5); }
            }
        }
        else if (j != null && changed)
        {
            if (first && last == null || !first && _deal != null && _deal != j.Int("dealNo")) Sounds.Deal();
            if (!first && last != null)
            {
                if (!Sounds.ConsumeLocal("jackaroo") && last.Str("seven") != "rest") Sounds.JackarooCard();
                var m = last.Obj("move"); var mk = m.Str("kind"); var steps = mk is "forward" or "back" or "kingRun" ? m.Int("steps") : mk == "split" ? m.Objs("parts").Sum(x => x.Int("steps")) : mk is "out" or "swap" ? 1 : 0;
                if (mk == "back") Sounds.JackarooBack(.25); else if (mk == "swap") Sounds.JackarooSwap(.25); else if (steps > 0) Sounds.MarbleSteps(steps, .25);
                var arr = .25 + Math.Clamp(steps, 1, 13) * Step; var cap = last.Arr("captured")?.Count ?? 0; if (cap > 0) Sounds.Capture(arr); if (last.Arr("enteredSafe")?.Count > 0) Sounds.JackarooHome(arr + (cap > 0 ? .5 : 0));
            }
        }
        else if (l != null && changed && !first)
        {
            var newRoll = phase == "move" && (_phase != "move" || _ludoTurn != l.Int("turn")); var moved = last.Text() != _ludoLast && last != null; var rolled = newRoll || moved && _phase != "move"; if (rolled) Sounds.Dice();
            if (moved && last.Obj("token") != null)
            {
                var at = rolled && !newRoll ? .6 : 0; var (f, t) = (last.IntN("from"), last.IntN("to")); var steps = f == null || t == null ? 0 : f == -1 ? 1 : t.Value - f.Value; Sounds.Steps(steps, at + Step); var arr = at + Math.Clamp(steps, 1, 13) * Step;
                if (last.Arr("captured")?.Count > 0) Sounds.Capture(arr); if (last.Bool("finished")) Sounds.LudoHome(arr);
            }
        }
        if (changed && !first)
        {
            var end = d != null ? _phase != "matchOver" && phase == "matchOver" : j != null ? _phase == "playing" && phase == "over" : _phase != "over" && phase == "over"; bool? won = null;
            if (v.Me is not { } me) won = end ? true : null;
            else if (d != null) { var sc = d.Ints("scores"); if (end && ui.Int("mySide", -1) is >= 0 and var ms) won = sc.IndexOf(sc.Max()) == ms; }
            else if (j != null) { if (end) won = j.Bool("teams", true) && (j.Arr("seats")?.Count ?? 4) == 4 ? j.IntN("winnerTeam") == me % 2 : j.IntN("winner") == me; }
            else if (l.Obj("rules").Bool("teams")) { if (end) won = l.IntN("winner") == me % 2; }
            else { var f = l.Ints("finishedOrder"); if (_ludoDone is { } n && f.Count > n && f.Skip(n).Contains(me)) won = !(phase == "over" && f[^1] == me); }
            if (won is { } w) After(1400, () => Sounds.MatchEnd(w));
        }
        _phase = phase; _deal = j?.Int("dealNo"); _ludoLast = last.Text(); _ludoTurn = l?.Int("turn"); _ludoDone = l?.Ints("finishedOrder").Count;
        var my = ui.Bool("myTurn"); var pr = ui.Str("prompt"); if (my && !_mine) Sounds.Turn(); if (my && pr != "" && (pr != _prompt || !_mine) && changed) Say.Game(pr); _prompt = my ? pr : null; _mine = my;
    }

    // ───── ألعاب الورق والشطرنج والبلياردو ─────
    bool _started; int? _heard; string? _cturn; int _poolNo; IDisposable? _warn;
    public static double PoolWait(JsonObject shot, int? me) => (shot.Int("seat") == me ? 0 : PoolLead) + shot.Num("dur") * 1000 + 250;
    void CardsState(TableView v, JsonObject c)
    {
        var fx = c.Obj("fx"); var ui = v.Ui; var game = c.Str("game"); var n = fx.IntN("n"); var me = v.Me; var my = ui.Bool("myTurn"); var prompt = ui.Str("prompt");
        bool? Won() => fx.Arr("win") is { } w ? me is not { } m || w.Ints().Contains(m) : null;
        if (ui.Obj("pool") is { } pool)
        {
            var no = pool.Int("no"); var shot = _started && no > _poolNo ? pool.Obj("last") : null; var stop = shot == null ? 0 : PoolWait(shot, me); var lead = shot.Int("seat") == me ? 0 : PoolLead;
            double? foul = shot != null && shot.Str("text").Contains("فاول") ? shot.Has("foulAt") ? lead + shot.Num("foulAt") * 1000 : stop : null; var wait = Math.Max(stop, foul is { } f ? f + 350 : 0);
            if (shot != null) { Sounds.PoolShot(shot.Objs("sounds").Select(s => (s.Num("t"), s.Str("k"), s.Num("x"), s.Num("v"))), lead); if (foul is { } ft) After(ft, () => Sounds.Pool("foul")); var txt = shot.Str("text"); After(wait, () => Say.Event(txt)); }
            if (_started && fx != null && n != _heard) { var w = Won(); var k = fx.Strs("keys"); After(wait, () => Sounds.CardsFx(k, w, game)); }
            var pt = my && !pool.Bool("practice") ? no + "|" + prompt : null; if (pt != null && pt != _cturn) After(wait + 350, () => { Sounds.Turn(); Say.Game(prompt); });
            _cturn = pt; _heard = n; _poolNo = no; _started = true; return;
        }
        if (!_started) { _started = true; _heard = n; }
        else if (fx != null && n != _heard)
        {
            _heard = n; var keys = fx.Strs("keys"); var mine = me != null && fx.IntN("by") == me; var k0 = keys.FirstOrDefault();
            if (mine && k0 is "c-card" or "c-row" or "c-draw" && mine && Sounds.ConsumeLocal("cards")) keys = keys.Skip(1).ToList();
            if (mine && game == "chess" && k0 is "ch-move" or "ch-capture" or "ch-castle" or "ch-promote" && mine && Sounds.ConsumeLocal("chess")) keys = keys.Skip(1).ToList();
            keys = keys.Select(k => { var h = k.IndexOf('#'); return h < 0 ? k : me is { } m && k[(h + 1)..].Split(',').Contains(m.ToString()) ? k[..h] : null; }).NotEmpty().ToList();
            Sounds.CardsFx(keys, Won(), game);
        }
        _warn?.Dispose(); _warn = null;
        if (game == "chess" && my && ui.Obj("chess").IntN("color") is { } col && v.ChessClock.IntN("side") == col && v.ChessClock.Arr("left").GetAt(col) is { } lf) { var at = (J.AsNum(lf) ?? 0) - 10_000; if (at > 0) _warn = App.After(at, () => Sounds.CardsFx(new[] { "ch-time" }, null)); }
        var turn = my ? prompt : null; if (turn != null && turn != _cturn) { Sounds.Turn(); if (turn != "") After(350, () => Say.Game(turn)); } _cturn = turn;
    }
}
static class JEx { public static JsonNode? GetAt(this JsonArray? a, int i) => a != null && i >= 0 && i < a.Count ? a[i] : null; public static string Text2(this JsonNode? n, string k) => (n as JsonObject)?[k].Text() ?? ""; }
