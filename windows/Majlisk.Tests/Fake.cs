using System.Collections.Concurrent;
namespace Majlisk;
/// <summary>منصة وهمية للفحص على أي جهاز: خيط واجهة واحد، وكل اللي ينقال وينسمع يتسجل</summary>
public class Fake : IPlatform, IVoiceAudio
{
    readonly BlockingCollection<Action> _q = new(); readonly PriorityQueue<(Action a, Cancel c), long> _t = new(); public int Draws; public bool Dirty; public readonly List<string> Spoken = new(), Played = new();
    public static double Speed = 1;
    static readonly string Assets = Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, "../../../../../android/app/src/main/assets"));
    public class Cancel : IDisposable { public bool Off; public void Dispose() => Off = true; }
    public void Invalidate() => Dirty = true;
    public void Post(Action a) => _q.Add(a);
    public IDisposable After(double ms, Action a) { var c = new Cancel(); lock (_t) _t.Enqueue((a, c), App.Now + (long)(ms / Speed)); return c; }
    public void Speak(string text, bool interrupt) => Spoken.Add(text);
    public bool ReaderOn => true;
    public void Play(string name, double at, double gain, double rate, double pan) => Played.Add(name);
    public void StopSounds() { } public void OpenUrl(string url) { } public void CopyText(string text) { } public void Notify(string title, string text) { }
    public byte[]? Asset(string path) { var f = Path.Combine(Assets, path); if (!File.Exists(f)) f = Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, "../../../../Majlisk.Win/Assets", path)); return File.Exists(f) ? File.ReadAllBytes(f) : null; }
    public string DataDir { get; } = Directory.CreateTempSubdirectory("mj").FullName; public string DeviceHardwareId => "test";
    public byte[] Protect(byte[] d) => d; public byte[] Unprotect(byte[] d) => d; public IVoiceAudio Audio => this; public void Exit() { } public byte[]? PickImage(int side, bool square) => null; public string? Focused; public bool Focus(string key) { Focused = key; return true; }
    /// <summary>محرك المتصفح (WEB=1): node Majlisk.Tests/web.js</summary>
    public static System.Diagnostics.Process? Web; public static string Levels = ""; static WebPeer? _peer; public static void Kill() => _peer!.Died();
    public async Task<IVoicePeer?> Engine()
    {
        if (Environment.GetEnvironmentVariable("WEB") != "1") return null;
        if (Web == null)
        {
            var h = Path.GetTempFileName(); File.WriteAllText(h, WebPeer.Page); var ready = new TaskCompletionSource(); Web = System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("node", $"Majlisk.Tests/web.js {h}") { RedirectStandardInput = true, RedirectStandardOutput = true })!;
            new Thread(() => { while (Web.StandardOutput.ReadLine() is { } l) if (l == "ready") ready.SetResult(); else if (l.StartsWith("L[")) Levels = l; else _peer?.Receive(l); }) { IsBackground = true }.Start(); await ready.Task;
        }
        return _peer = new WebPeer(s => { lock (Web) { Web.StandardInput.WriteLine(s); Web.StandardInput.Flush(); } });
    }
    public Action<short[]>? Mic; public Func<int, short[]>? Speaker; public bool StartMic(Action<short[]> f) { Mic = f; return true; } public void StopMic() => Mic = null; public void StartSpeaker(Func<int, short[]> m) => Speaker = m; public void StopSpeaker() => Speaker = null;
    public List<(string, string)> Mics() => new() { ("m", "ميكروفون") }; public List<(string, string)> Speakers() => new() { ("s", "سماعة") };
    /// <summary>يشغل خيط الواجهة لين يتحقق الشرط أو ينتهي الوقت</summary>
    public bool Until(Func<bool> done, int ms)
    {
        var end = App.Now + ms;
        while (App.Now < end)
        {
            if (done()) return true;
            while (true) { (Action a, Cancel c) x; lock (_t) { if (!_t.TryPeek(out x, out var at) || at > App.Now) break; _t.Dequeue(); } if (!x.c.Off) x.a(); }
            if (_q.TryTake(out var q, 3)) q();
        }
        return done();
    }
}
