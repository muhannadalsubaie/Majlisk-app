using Majlisk;
var f = new Fake(); App.P = f; Prefs.Init(); I18n.Init();
var which = args.Length > 0 ? args[0] : "engine";
if (which == "engine") foreach (var k in Games.Names.Keys)
{
    var t = App.Now; Nav.Open(LocalEngine.MakeId(k, "classic")); var c = Nav.Conn!; f.Until(() => c.View != null, 8000); var v = c.View; var boot = App.Now - t;
    c.Send("start", ("turnLimit", 0)); for (var s = 1; s < (v?.Seats.Count ?? 4) && s < 4; s++) if (v?.Seats[s] == null) c.Send("addBot", ("seat", s)); c.Send("start", ("turnLimit", 0));
    var ok = f.Until(() => c.View?.Playing == true && c.View.MyTurn, 12000); Console.WriteLine($"{k}: boot {boot}ms seats {v?.Seats.Count} me {v?.Me} playing {c.View?.Playing} myTurn {ok} said {f.Spoken.Count} [{string.Join(" | ", f.Spoken.TakeLast(2))}] played {f.Played.Count}"); f.Spoken.Clear(); f.Played.Clear(); Nav.CloseTable();
}
Console.WriteLine(File.Exists(f.DataDir + "/log.txt") ? File.ReadAllText(f.DataDir + "/log.txt") : "no log");
