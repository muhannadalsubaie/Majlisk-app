using Majlisk;
var f = new Fake(); App.P = f; Prefs.Init(); I18n.Init();
var which = args.Length > 0 ? args[0] : "engine";
if (which == "engine") foreach (var k in Games.Names.Keys)
{
    var t = App.Now; Nav.Open(LocalEngine.MakeId(k, "classic")); var c = Nav.Conn!; f.Until(() => c.View != null, 8000); var v = c.View; var boot = App.Now - t;
    c.Send("start", ("turnLimit", 0)); for (var s = 1; s < (v?.Seats.Count ?? 4) && s < 4; s++) if (v?.Seats[s] == null) c.Send("addBot", ("seat", s)); c.Send("start", ("turnLimit", 0));
    var ok = f.Until(() => c.View?.Playing == true && c.View.MyTurn, 12000); Console.WriteLine($"{k}: boot {boot}ms seats {v?.Seats.Count} me {v?.Me} playing {c.View?.Playing} myTurn {ok} said {f.Spoken.Count} [{string.Join(" | ", f.Spoken.TakeLast(2))}] played {f.Played.Count}"); f.Spoken.Clear(); f.Played.Clear(); Nav.CloseTable();
}
if (which == "tr") foreach (var l in new[] { "en", "fr" }) { I18n.Set(l); var n = 0; foreach (var x in File.ReadLines(args[1]).Skip(1).Where(x => !x.StartsWith("# "))) { var i = 0; var a = System.Text.RegularExpressions.Regex.Replace(x.Replace("\\n", "\n"), @"\{\}", _ => "5" + i++); if (System.Text.RegularExpressions.Regex.IsMatch(I18n.Tr(a), "[\u0621-\u064a]")) { n++; Console.WriteLine($"{l}: {a} => {I18n.Tr(a)}"); } } Console.WriteLine($"{l} left {n}"); }
// يلعب بالواجهة نفسها لين تنتهي المباراة: play <لعبة[:نوع]> <دقائق> <تسريع>
if (which == "play")
{
    var (kind, variant) = args[1].Split(':') is { Length: 2 } sp ? (sp[0], sp[1]) : (args[1], "classic"); Fake.Speed = args.Length > 3 ? double.Parse(args[3]) : 20; Frame.W = 1366; Frame.H = 768; Prefs.BotPace = "fast"; Gates.Demo = true; Session.Demo(new Profile { Username = "أبو فهد", Coins = 9, Loaded = true, Terms = 1, ProUntil = App.Now + 86_400_000 }); var end = App.Now + long.Parse(args[2]) * 60_000; Exception? err = null; var steps = 0; var stuck = 0; var seen = new Dictionary<string, int>(); string last = "";
    Nav.Open(LocalEngine.MakeId(kind, variant)); var c = Nav.Conn!; TablePage.StartOffline(); f.Until(() => c.View != null, 9000); for (var s = 1; s < c.View!.Seats.Count && s < 4; s++) if (c.View.Seats[s] == null) c.Send("addBot", ("seat", s)); c.Send("start", ("turnLimit", 0)); f.Until(() => c.View?.Playing == true, 9000); AutoPlay.Never = AutoPlay.Never.Append("تراجع").Append("العودة").ToArray(); string Sig() => c.View!.O.Text();
    try
    {
        while (App.Now < end && c.View is { Over: false })
        {
            f.Until(() => c.View!.MyTurn || c.View.Over || Nav.Dialogs.Count > 0, 1500); Frame.Build(); if (c.View.Over) break; var b = Sig(); string? did = null;
            if (kind == "pool" && c.View.MyTurn) { var k = new[] { "N", "N", "Space", "P", "Up", "Right", "Space" }[steps % 7]; TablePage.Keys(new Key(k)); did = k; } else if (kind == "chess") { var sq = AutoPlay.Live().Where(n => n.State != null && (n.State.Contains("تقدر تنقل") || n.State.Contains("تقدر تاخذه"))).ToList(); if (sq.Count == 0) sq = AutoPlay.Live().Where(n => n.State?.Contains("تقدر تحركه") == true || (n.Key ?? "").StartsWith("promo")).ToList(); if (sq.Count > 0) { var x = sq[Random.Shared.Next(sq.Count)]; x.Click!(); did = x.Name; } } else if (kind == "konkan" && stuck > 6 && AutoPlay.Live().Any(n => (n.Name ?? "").StartsWith("ارمِ المحدد"))) { var sel = AutoPlay.Live().Where(n => (n.Key ?? "").StartsWith("h:") && ((n.Name ?? "") + n.State).Contains("محدد")).ToList(); var thr = AutoPlay.Live().FirstOrDefault(n => (n.Name ?? "").StartsWith("ارمِ المحدد")); var x = sel.Count > 1 ? sel[0] : sel.Count == 1 && thr != null ? thr : AutoPlay.Live().Where(n => (n.Key ?? "").StartsWith("h:")).OrderBy(_ => Random.Shared.Next()).FirstOrDefault(); x?.Click?.Invoke(); did = "رمي"; } else did = AutoPlay.Step(c);
            steps++; if (did != null) { var w = did.Split(' ')[0]; seen[w] = seen.GetValueOrDefault(w) + 1; last = did; } f.Until(() => false, 15); foreach (var d in new[] { "Left", "Right", "Up", "Down" }) if (steps % 40 == 0 && !(d is "Right" or "Down" && kind is "ludo" or "domino" or "farkle")) { TablePage.Keys(new Key(d, Ctrl: true)); Nav.Dialogs.RemoveAll(z => z.key == "dlog"); } if (b == Sig()) { if (++stuck == (kind == "pool" ? 3000 : 400)) { Console.WriteLine($"{args[1]} STUCK last={last} phase={c.View.Ui.Str("status")} {c.View.Ui.Str("prompt")} live={string.Join(" | ", AutoPlay.Live().Select(AutoPlay.Say0).Take(25))}"); break; } } else stuck = 0;
        }
    }
    catch (Exception e) { err = e; }
    Frame.Build(); Console.WriteLine($"{args[1]}: {(err != null ? "ERROR " + err : c.View!.Over ? "OVER" : "not finished")} steps {steps} score [{string.Join(",", c.View!.Ui.Objs("scores").Select(x => x.Str("name") + x.Int("value")))}] did {string.Join(" ", seen.OrderByDescending(x => x.Value).Take(14).Select(x => x.Key + "×" + x.Value))}"); if (kind == "pool" || stuck > 300) Console.WriteLine(string.Join(" / ", f.Spoken.TakeLast(25)));
}
Console.WriteLine(File.Exists(f.DataDir + "/log.txt") ? File.ReadAllText(f.DataDir + "/log.txt") : "no log");
