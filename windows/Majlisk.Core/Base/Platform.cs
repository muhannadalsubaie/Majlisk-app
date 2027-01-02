namespace Majlisk;

/// <summary>اللي يحتاجه التطبيق من ويندوز: الرسم والقارئ والصوت والملفات. الباقي كله مشترك ويتجرب بدون ويندوز</summary>
public interface IPlatform
{
    /// <summary>الشاشة تغيرت: يعاد رسمها في أقرب فرصة</summary>
    void Invalidate();
    /// <summary>ينفذ على خيط الواجهة</summary>
    void Post(Action a);
    /// <summary>ينفذ على خيط الواجهة بعد مدة. الراجع يلغيه</summary>
    IDisposable After(double ms, Action a);
    void Speak(string text, bool interrupt);
    bool ReaderOn { get; }
    void Play(string name, double at, double gain, double rate, double pan);
    void StopSounds();
    void OpenUrl(string url);
    void CopyText(string text);
    void Notify(string title, string text);
    byte[]? Asset(string path);
    string DataDir { get; }
    string DeviceHardwareId { get; }
    /// <summary>تشفير بحساب ويندوز نفسه (ملف الدخول ما ينقرأ من جهاز ثاني)</summary>
    byte[] Protect(byte[] data);
    byte[] Unprotect(byte[] data);
    IVoiceAudio Audio { get; }
    void Exit();
    /// <summary>اختيار صورة من الجهاز: JPEG بعد التصغير (square = مربعة من الوسط)، أو null</summary>
    byte[]? PickImage(int side, bool square);
    /// <summary>ينقل التركيز لعنصر باسمه</summary>
    bool Focus(string key);
}

/// <summary>الميكروفون والسماعة للمحادثة الصوتية: 48000 عينة، قناة وحدة، إطارات 20 جزء من الألف</summary>
public interface IVoiceAudio
{
    /// <summary>محرك الصوت الأساسي (null: ما هو موجود، نستخدم الاحتياط)</summary>
    Task<IVoicePeer?> Engine() => Task.FromResult<IVoicePeer?>(null);
    /// <summary>نجهّز المحرك أول ما تدخل طاولة أونلاين، فما تنتظره وقت الانضمام</summary>
    void Warm() { }
    bool StartMic(Action<short[]> frame);
    void StopMic();
    void StartSpeaker(Func<int, short[]> mix);
    void StopSpeaker();
    List<(string id, string name)> Mics();
    List<(string id, string name)> Speakers();
}

public static class App
{
    public static IPlatform P = null!;
    public static void Post(Action a) => P.Post(a);
    public static void Draw() => P.Invalidate();
    public static IDisposable After(double ms, Action a) => P.After(ms, a);
    public static long Now => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
    /// <summary>مهمة بالخلفية: خطأها ما يطيّح التطبيق</summary>
    public static async void Run(Func<Task> f) { try { await f(); } catch (Exception e) { Log.Add("run " + e.GetType().Name + " " + e.Message); } }
}

/// <summary>سجل صغير للأعطال على جهاز اللاعب: بدون أسماء ولا بريد ولا توكن</summary>
public static class Log
{
    static readonly object Gate = new();
    static readonly System.Text.RegularExpressions.Regex Mail = new(@"\S+@\S+"), Tok = new(@"(token=|Bearer )[^&\s]+"), Long = new(@"[A-Za-z0-9_\-\.]{40,}");
    public static void Add(string s)
    {
        try
        {
            s = Long.Replace(Tok.Replace(Mail.Replace(s, "*"), "$1*"), "*");
            lock (Gate)
            {
                var f = Path.Combine(App.P.DataDir, "log.txt");
                if (File.Exists(f) && new FileInfo(f).Length > 400_000) File.Delete(f);
                File.AppendAllText(f, $"{DateTime.UtcNow:MM-dd HH:mm:ss} {s}\n");
            }
        }
        catch { }
    }
}

/// <summary>إعدادات الجهاز: ملف واحد، ويتحفظ بعد التغيير بلحظة</summary>
public static class Prefs
{
    static System.Text.Json.Nodes.JsonObject _o = new();
    static IDisposable? _save;
    static string FileName => Path.Combine(App.P.DataDir, "settings.json");
    public static void Init() { try { _o = J.Parse(File.ReadAllText(FileName)) ?? new(); } catch { _o = new(); } }
    public static void Flush()
    {
        _save?.Dispose(); _save = null;
        try { var t = FileName + ".tmp"; File.WriteAllText(t, _o.Text()); File.Move(t, FileName, true); } catch { }
    }
    static void Touch() { _save?.Dispose(); _save = App.After(300, Flush); }
    public static string? Get(string k) => _o.StrN(k);
    public static int GetInt(string k, int d = 0) => _o.Int(k, d);
    public static long GetLong(string k, long d = 0) => _o.Long(k, d);
    public static bool GetBool(string k, bool d = false) => _o.Bool(k, d);
    public static bool Has(string k) => _o.Has(k);
    public static void Set(string k, object? v) { if (v == null) _o.Remove(k); else _o[k] = J.Node(v); Touch(); }

    public static string CardNames { get => Get("cardNames") ?? "gulf"; set => Set("cardNames", value); }
    public static bool Staging { get => GetBool("server.staging"); set => Set("server.staging", value); }
    public static bool Muted { get => GetBool("muted"); set => Set("muted", value); }
    public static bool SoundOn(SoundGroup g) => GetBool($"snd_{g}_on", true);
    public static void SetSoundOn(SoundGroup g, bool on) => Set($"snd_{g}_on", on);
    public static int SoundVolume(SoundGroup g) => GetInt($"snd_{g}_vol", 70);
    public static void SetSoundVolume(SoundGroup g, int v) => Set($"snd_{g}_vol", Math.Clamp(v, 0, 100));
    public static string BotPace { get => Get("botPace") ?? "mid"; set => Set("botPace", value); }
    public static string ChatMode { get => Get("chatMode") ?? "read"; set => Set("chatMode", value); }
    public static string? LastTable { get => Get("lastTable"); set => Set("lastTable", value); }
    public static long LastTableAt { get => GetLong("lastTableAt"); set => Set("lastTableAt", value); }
    public static string DeviceId { get { var d = Get("deviceId"); if (d == null) { d = Guid.NewGuid().ToString(); Set("deviceId", d); } return d; } }
    public static string? ClaimedUid { get => Get("claimedUid"); set => Set("claimedUid", value); }
    public static int LookGet(string k) => GetInt("look." + k);
    public static bool LookHas(string k) => Has("look." + k);
    public static void LookSet(string k, int v) => Set("look." + k, v);
    /// <summary>أجهزة الصوت المختارة للمحادثة (فاضي = الافتراضي في ويندوز)</summary>
    public static string? MicDevice { get => Get("micDevice"); set => Set("micDevice", value); }
    public static string? SpeakerDevice { get => Get("speakerDevice"); set => Set("speakerDevice", value); }
    public static int VoiceVolume { get => GetInt("voiceVolume", 100); set => Set("voiceVolume", Math.Clamp(value, 0, 200)); }
}
