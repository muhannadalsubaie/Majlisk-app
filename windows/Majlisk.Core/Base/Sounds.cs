namespace Majlisk;

public enum SoundGroup { table, game, speech, alerts }

/// <summary>أصوات التطبيق: نفس ملفات الجوال ونفس توقيتها ومستوياتها</summary>
public static class Sounds
{
    public static readonly (SoundGroup g, string label, string sample)[] Groups =
    {
        (SoundGroup.table, "أصوات الطاولة والمحادثة الصوتية (دخول وخروج)", "table-join"),
        (SoundGroup.game, "مؤثرات اللعب", "card1"),
        (SoundGroup.speech, "الأصوات المنطوقة (حكم، صن، دبل، دورك…)", "voice-hokm"),
        (SoundGroup.alerts, "التنبيهات والدردشة (المايك، الرسائل، الدعوات)", "chat-msg"),
    };
    static readonly HashSet<string> TableS = new() { "table-join", "table-leave", "voice-join", "voice-leave" }, AlertS = new() { "mic-on", "mic-off", "chat-msg", "join-request", "invite-in", "voice-invite", "notify" };
    public static SoundGroup GroupOf(string n) => TableS.Contains(n) ? SoundGroup.table : AlertS.Contains(n) ? SoundGroup.alerts : n.StartsWith("voice-") || n.StartsWith("c-konkan-") ? SoundGroup.speech : SoundGroup.game;
    /// <summary>للفحص: كل صوت انطلب</summary>
    public static event Action<string>? Played;
    static void Play(string name, double at = 0, double gain = .8, bool vary = true, double pan = 0)
    {
        if (Prefs.Muted) return;
        var g = GroupOf(name);
        if (!Prefs.SoundOn(g)) return;
        Played?.Invoke(name);
        App.P.Play(name, at, Math.Clamp(gain * Prefs.SoundVolume(g) / 100.0, 0, 1), vary ? .95 + Random.Shared.NextDouble() * .1 : 1, pan);
    }
    public static void Preview(SoundGroup g) => Play(Groups.First(x => x.g == g).sample, gain: 1, vary: false);
    public static void LeftTable() => App.P.StopSounds();
    static readonly Dictionary<string, long> Recent = new(), Local = new();
    static bool Once(string k) { if (App.Now - Recent.GetValueOrDefault(k) < 2500) return false; Recent[k] = App.Now; return true; }
    /// <summary>صوت حركتك اشتغل وقت الضغط: ما يتكرر لما توصل حالة الخادم</summary>
    public static void MarkLocal(string k) => Local[k] = App.Now;
    public static void ClearLocal() => Local.Clear();
    public static bool ConsumeLocal(string k) => Local.Remove(k, out var at) && App.Now - at < 4000;

    public static void Deal() => Play("deal", gain: 1, vary: false);
    public static void Capture(double at = 0) => Play("capture", at, 1, false);
    public static void AppOpen() => Play("app-open", vary: false);
    public static void TableJoin() => Play("table-join", gain: .7, vary: false);
    public static void TableLeave() => Play("table-leave", gain: .7, vary: false);
    public static void Voices(IList<string> keys) { for (var i = 0; i < keys.Count; i++) Play("voice-" + keys[i], i * .7, 1, false); }
    public static void DominoShuffle() => Play("domino-shuffle", gain: 1, vary: false);
    public static void DominoTile() => Play("domino-tile", gain: 1);
    public static void DominoLock() => Play("domino-lock", gain: 1, vary: false);
    public static void DominoLockKind(bool dbl) => Play(dbl ? "domino-lock-double" : "domino-lock-normal", gain: 1, vary: false);
    public static void DominoLockCall(bool dbl) { DominoLock(); Play(dbl ? "domino-lock-double" : "domino-lock-normal", .7, 1, false); }
    public static void DominoGhashim(double at = 0) => Play("domino-ghashim", at, 1, false);
    public static void DominoDraw() => Play("domino-draw", gain: 1);
    public static void DominoPass() => Play("domino-pass", gain: 1, vary: false);
    public static void DominoLast(double at = 0) => Play("domino-last", at, 1, false);
    public static void DominoEnd(double at = 0) => Play("domino-end", at, 1, false);
    public static void GameChange() => Play("game-change", gain: .9, vary: false);
    public static void OwnerChange() => Play("owner-change", gain: .9, vary: false);
    public static void Qaid(bool ok) => Play(ok ? "qaid-right" : "qaid-wrong", gain: .9, vary: false);
    public static void JackarooCard() => Play("jackaroo-card", gain: 1);
    public static void Dice() => Play("dice", gain: .9);
    public static void Steps(int n, double at = 0) => Play("steps-" + Math.Clamp(n, 1, 13), at, .9, false);
    public static void MarbleSteps(int n, double at = 0) => Play("marbles-" + Math.Clamp(n, 1, 13), at, .9, false);
    public static void Mic(bool open) => Play(open ? "mic-on" : "mic-off", gain: .8, vary: false);
    public static void VoiceJoin() => Play("voice-join", gain: .7, vary: false);
    public static void VoiceLeave() => Play("voice-leave", gain: .7, vary: false);
    public static void Illegal() => Play("illegal", gain: .9, vary: false);
    public static void InviteIn() => Play("invite-in", gain: 1, vary: false);
    public static void Notify() => Play("notify", gain: .9, vary: false);
    public static void JoinRequest() => Play("join-request", gain: 1, vary: false);
    public static void Chat() => Play("chat-msg", gain: .8, vary: false);
    public static void JackarooHome(double at = 0) => Play("jk-home", at, 1, false);
    public static void LudoHome(double at = 0) => Play("ludo-home", at, 1, false);
    public static void JackarooBack(double at = 0) => Play("jk-back", at, 1, false);
    public static void JackarooSwap(double at = 0) => Play("jk-swap", at, 1, false);
    static readonly HashSet<string> Fresh = new() { "lono", "n99", "farkle", "scopa", "chess", "pool" };
    public static void CardsFx(IList<string> keys, bool? won, string game = "")
    {
        double last = 0;
        foreach (var k in keys)
        {
            var p = k.Split('@'); double at = 0;
            if (p.Length > 1) double.TryParse(p[1], System.Globalization.CultureInfo.InvariantCulture, out at);
            last = Math.Max(last, at);
            Play(p[0], at, 1, p[0] == "c-card");
        }
        var fresh = Fresh.Contains(game);
        if (won == true) Play(fresh ? "new-win" : "c-win", last + 1.2, .9, false);
        else if (won == false && !keys.Any(k => k.StartsWith("c-shayeb"))) Play(fresh ? "new-lose" : "c-lose", last + 1.2, .9, false);
    }
    public static void PoolShot(IEnumerable<(double t, string k, double x, double v)> list, double delayMs) { foreach (var s in list) Play("pl-" + s.k, s.t + delayMs / 1000, s.v, s.k == "ball", (s.x * 2 - 1) * .9); }
    public static void Pool(string n, double pan = 0) => Play("pl-" + n, 0, .8, false, pan);
    public static void PoolTone(int row, double pan) => Play("pl-row" + Math.Clamp(row, 1, 17), 0, .7, false, pan);
    public static void Collect() => Play("trick-collect", gain: 1, vary: false);
    public static void Turn() => Play("voice-turn", gain: 1, vary: false);
    public static void HandEnd(bool kaboot) => Play(kaboot ? "kaboot" : "hand-end", gain: kaboot ? 1 : .9, vary: false);
    public static void MatchEnd(bool won) => Play(won ? "match-win" : "match-lose", gain: .8, vary: false);
    public static void Card() => Play("card" + Random.Shared.Next(1, 5), gain: 1);
    public static void Slam() => Play("slam", gain: 1, vary: false);
    public static void CardsCard() => Play("c-card", gain: 1);
    public static void Cut() => Play("trump-cut", gain: 1, vary: false);
    public static void Project(ICollection<string> k) => Play(k.Contains("أربعمية") ? "proj-400" : k.Contains("مية") ? "proj-hundred" : k.Contains("خمسين") ? "proj-fifty" : "proj-sira", gain: .8, vary: false);
    public static void ProjectReveal() => Play("proj-reveal", gain: 1, vary: false);
    public static void Baloot() => Play("proj-baloot", gain: .8, vary: false);
    public static void Hokm() { if (Once("hokm")) Play("bid", gain: .8, vary: false); }
    public static void Sun() { if (Once("sun")) Play("bid-sun", gain: .8, vary: false); }
    public static void ConfirmHokm() { if (Once("confirm")) Play("bid", gain: .7, vary: false); }
    public static void Double(int lv) { if (Once("double" + lv)) for (var i = 0; i < Math.Min(lv, 4); i++) Play("bid", i * .2, .9, false); }
    public static void Gahwa() { if (!Once("gahwa")) return; for (var i = 0; i < 3; i++) Play("bid", i * .2, .9, false); Play("cup1", .7, .9); }
}
