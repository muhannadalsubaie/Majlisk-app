using System.Collections.Concurrent;
using System.Runtime.InteropServices;
using NAudio.CoreAudioApi;
using NAudio.Wave;
namespace Majlisk;

/// <summary>أصوات اللعب: كل الملفات تنخلط في مخرج واحد مفتوح، فالصوت يطلع وقت الضغطة بالضبط</summary>
public class SoundMixer : ISampleProvider
{
    class V { public float[] D = null!; public double Pos, Rate; public float L, R; public long Delay; public int Ch; }
    public WaveFormat WaveFormat { get; } = WaveFormat.CreateIeeeFloatWaveFormat(48000, 2); readonly List<V> _v = new(); readonly ConcurrentDictionary<string, (float[] d, int rate, int ch)?> _c = new(); WasapiOut? _out; long _idle; readonly object _gate = new(); long _failed;
    (float[] d, int rate, int ch)? Load(string n) => _c.GetOrAdd(n, k =>
    {
        try { var b = App.P.Asset("sounds/" + k + ".mp3"); if (b == null) { Log.Add("no sound " + k); return null; } using var m = new NLayer.MpegFile(new MemoryStream(b)); var l = new List<float>(); var buf = new float[16384]; int r; while ((r = m.ReadSamples(buf, 0, buf.Length)) > 0) l.AddRange(buf.AsSpan(0, r)); return (l.ToArray(), m.SampleRate, m.Channels); } catch (Exception e) { Log.Add("sound " + k + " " + e.Message); return null; }
    });
    public void Play(string n, double at, double gain, double rate, double pan)
    {
        var t0 = App.Now;
        Task.Run(() =>
        {
            if (Load(n) is not { } s) return; var g = (float)gain; var wait = Math.Max(0, at - (App.Now - t0) / 1000.0);
            lock (_gate) { _v.Add(new V { D = s.d, Ch = s.ch, Rate = rate * s.rate / 48000, L = g * (float)Math.Min(1, 1 - pan), R = g * (float)Math.Min(1, 1 + pan), Delay = (long)(wait * 48000) }); if (_v.Count > 48) _v.RemoveAt(0); _idle = App.Now; Open(); }
        });
    }
    void Open()
    {
        if (_out != null || App.Now - _failed < 5000) return; try { var o = new WasapiOut(AudioClientShareMode.Shared, true, 40); o.PlaybackStopped += (_, _) => Task.Run(() => { lock (_gate) { if (_out == o) _out = null; } o.Dispose(); }); o.Init(this); o.Play(); _out = o; } catch (Exception e) { _failed = App.Now; Log.Add("audio " + e.Message); }
    }
    public void Stop() { lock (_gate) _v.Clear(); }
    public int Read(float[] b, int off, int n)
    {
        // b هنا بايتات متنكرة بشكل أرقام (من NAudio): Array.Clear يمسح ربعها بس، فيرجع الصوت القديم ينعاد. نمسح رقم رقم
        for (var i = off; i < off + n; i++) b[i] = 0;
        lock (_gate)
        {
            for (var k = _v.Count - 1; k >= 0; k--)
            {
                var v = _v[k]; var i = 0; if (v.Delay > 0) { var d = (int)Math.Min(v.Delay, n / 2); v.Delay -= d; i = d; }
                for (; i < n / 2; i++) { var p = (int)v.Pos; if ((p + 1) * v.Ch + v.Ch - 1 >= v.D.Length) { _v.RemoveAt(k); break; } var f = (float)(v.Pos - p); float S(int c) => v.D[p * v.Ch + c] * (1 - f) + v.D[(p + 1) * v.Ch + c] * f; var l = S(0); var r = v.Ch > 1 ? S(1) : l; b[off + i * 2] += l * v.L; b[off + i * 2 + 1] += r * v.R; v.Pos += v.Rate; }
            }
            if (_v.Count > 0) _idle = App.Now; else if (App.Now - _idle > 30_000) { _out = null; return 0; }
        }
        for (var i = off; i < off + n; i++) { var x = b[i]; if (Math.Abs(x) > .8f) b[i] = Math.Sign(x) * (.8f + .2f * MathF.Tanh((Math.Abs(x) - .8f) / .2f)); } return n;
    }
}

/// <summary>المايك والسماعة للمحادثة. المايك عبر معالج الصوت في ويندوز (يلغي الصدى والضوضاء)، ولو ما اشتغل نفتحه عادي</summary>
public class VoiceIo : IVoiceAudio
{
    class Pull(Func<int, short[]> f) : IWaveProvider { public WaveFormat WaveFormat { get; } = new(48000, 16, 1); readonly Queue<byte> _q = new(); public int Read(byte[] b, int o, int n) { while (_q.Count < n) foreach (var s in f(960)) { _q.Enqueue((byte)s); _q.Enqueue((byte)(s >> 8)); } for (var i = 0; i < n; i++) b[o + i] = _q.Dequeue(); return n; } }
    static MMDevice? Dev(DataFlow f, string? id) { using var e = new MMDeviceEnumerator(); if (id != null) try { var d = e.GetDevice(id); if (d.State == DeviceState.Active) return d; } catch { } try { return e.GetDefaultAudioEndpoint(f, Role0); } catch { return null; } }
    const NAudio.CoreAudioApi.Role Role0 = NAudio.CoreAudioApi.Role.Communications;
    static List<(string, string)> List(DataFlow f) { try { using var e = new MMDeviceEnumerator(); return e.EnumerateAudioEndPoints(f, DeviceState.Active).Select(d => (d.ID, d.FriendlyName)).ToList(); } catch { return new(); } }
    public List<(string id, string name)> Mics() => List(DataFlow.Capture); public List<(string id, string name)> Speakers() => List(DataFlow.Render);
    public Task<IVoicePeer?> Engine() => WebEngine.Peer(); public void Warm() => WebEngine.Warm();
    WasapiOut? _out; bool _speak;
    public void StartSpeaker(Func<int, short[]> mix) { StopSpeaker(); _speak = true; try { var d = Dev(DataFlow.Render, Prefs.SpeakerDevice); if (d == null) return; var o = new WasapiOut(d, AudioClientShareMode.Shared, true, 60); o.Init(new Pull(mix)); o.PlaybackStopped += (_, _) => { if (_out == o && _speak) App.Post(() => App.After(1000, () => { if (_out == o && _speak) StartSpeaker(mix); })); }; o.Play(); _out = o; } catch (Exception e) { Log.Add("speaker " + e.Message); } }
    public void StopSpeaker() { _speak = false; var o = _out; _out = null; try { o?.Stop(); o?.Dispose(); } catch { } }
    WasapiCapture? _cap; volatile int _gen; Aec? _aec;
    public bool StartMic(Action<short[]> frame)
    {
        StopMic(); var g = ++_gen; var fr = new List<short>(); void Push(ReadOnlySpan<short> s) { if (g != _gen) return; fr.AddRange(s); while (fr.Count >= 960) { var x = fr.GetRange(0, 960).ToArray(); fr.RemoveRange(0, 960); frame(x); } }
        if (Prefs.GetBool("echoCancel", true) && Prefs.MicDevice == null && Prefs.SpeakerDevice == null)
            try { var a = new Aec(); if (a.Start(Push)) { _aec = a; return true; } a.Stop(); } catch (Exception e) { Log.Add("aec " + e.Message); }
        try
        {
            var d = Dev(DataFlow.Capture, Prefs.MicDevice); if (d == null) return false; var c = new WasapiCapture(d, true, 20) { WaveFormat = new WaveFormat(48000, 16, 1) };
            c.DataAvailable += (_, e) => Push(MemoryMarshal.Cast<byte, short>(e.Buffer.AsSpan(0, e.BytesRecorded))); c.StartRecording(); _cap = c; return true;
        }
        catch (Exception e) { Log.Add("mic " + e.Message); return false; }
    }
    public void StopMic() { _gen++; _aec?.Stop(); _aec = null; var c = _cap; _cap = null; try { c?.StopRecording(); c?.Dispose(); } catch { } }
}

/// <summary>إلغاء الصدى من ويندوز نفسه (Voice Capture DSP): يشيل صوت السماعة من المايك</summary>
public unsafe class Aec
{
    [ComImport, Guid("745057C7-F353-4F2D-A7EE-58434477730E")] class CMic { }
    [ComImport, Guid("D8AD0F58-5494-4102-97C5-EC798E59BCF4"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMediaObject
    {
        [PreserveSig] int GetStreamCount(out int i, out int o); [PreserveSig] int GetInputStreamInfo(int i, out int f); [PreserveSig] int GetOutputStreamInfo(int i, out int f);
        [PreserveSig] int GetInputType(int s, int t, IntPtr mt); [PreserveSig] int GetOutputType(int s, int t, IntPtr mt); [PreserveSig] int SetInputType(int s, IntPtr mt, int f); [PreserveSig] int SetOutputType(int s, ref Mt mt, int f);
        [PreserveSig] int GetInputCurrentType(int s, IntPtr mt); [PreserveSig] int GetOutputCurrentType(int s, IntPtr mt); [PreserveSig] int GetInputSizeInfo(int s, out int a, out int b, out int c); [PreserveSig] int GetOutputSizeInfo(int s, out int a, out int b);
        [PreserveSig] int GetInputMaxLatency(int s, out long l); [PreserveSig] int SetInputMaxLatency(int s, long l); [PreserveSig] int Flush(); [PreserveSig] int Discontinuity(int s); [PreserveSig] int AllocateStreamingResources(); [PreserveSig] int FreeStreamingResources();
        [PreserveSig] int GetInputStatus(int s, out int f); [PreserveSig] int ProcessInput(int s, IntPtr b, int f, long t, long l); [PreserveSig] int ProcessOutput(int f, int n, ref OutBuf b, out int st); [PreserveSig] int Lock(int l);
    }
    [ComImport, Guid("886D8EEB-8CF2-4446-8D02-CDBA1DBDCF99"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IPropertyStore { [PreserveSig] int GetCount(out int n); [PreserveSig] int GetAt(int i, out PKey k); [PreserveSig] int GetValue(ref PKey k, out PVar v); [PreserveSig] int SetValue(ref PKey k, ref PVar v); [PreserveSig] int Commit(); }
    [ComImport, Guid("59EFF8B9-938C-4A26-82F2-95CB84CDC837"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMediaBuffer { [PreserveSig] int SetLength(int n); [PreserveSig] int GetMaxLength(out int n); [PreserveSig] int GetBufferAndLength(IntPtr* b, int* n); }
    [StructLayout(LayoutKind.Sequential)] struct PKey { public Guid F; public int Id; }
    [StructLayout(LayoutKind.Sequential)] struct PVar { public ushort Vt; ushort a, b, c; public IntPtr V; IntPtr _p; }
    [StructLayout(LayoutKind.Sequential)] struct Mt { public Guid Major, Sub; public int Fixed, Temporal, Sample; public Guid Format; public IntPtr Unk; public int Cb; public IntPtr Pb; }
    [StructLayout(LayoutKind.Sequential)] struct OutBuf { public IntPtr Buf; public int Status; public long T, L; }
    class Mem : IMediaBuffer { public readonly IntPtr P = Marshal.AllocHGlobal(Max); public const int Max = 32000; public int Len; public int SetLength(int n) { Len = n; return 0; } public int GetMaxLength(out int n) { n = Max; return 0; } public int GetBufferAndLength(IntPtr* b, int* n) { if (b != null) *b = P; if (n != null) *n = Len; return 0; } ~Mem() => Marshal.FreeHGlobal(P); }
    volatile bool _stop; public void Stop() => _stop = true;
    public bool Start(SpanAct push)
    {
        var ready = new ManualResetEventSlim(); var ok = false;
        var t = new Thread(() => { try { Run(push, () => { ok = true; ready.Set(); }); } catch (Exception e) { Log.Add("aec " + e.Message); } ready.Set(); }) { IsBackground = true, Priority = ThreadPriority.AboveNormal, Name = "mic" }; t.SetApartmentState(ApartmentState.MTA); t.Start(); ready.Wait(2500); if (!ok) _stop = true; return ok;
    }
    public delegate void SpanAct(ReadOnlySpan<short> s);
    void Run(SpanAct push, Action first)
    {
        var o = new CMic(); var dmo = (IMediaObject)o; var ps = (IPropertyStore)o; var k = new Guid("6f52c567-0360-4bd2-9617-ccbf1421c939");
        void Ck(int hr) => Marshal.ThrowExceptionForHR(hr); var p2 = new PKey { F = k, Id = 2 }; var v = new PVar { Vt = 3, V = 0 }; Ck(ps.SetValue(ref p2, ref v)); // قناة وحدة مع إلغاء الصدى
        var wf = Marshal.AllocCoTaskMem(18); var w = (short*)wf; w[0] = 1; w[1] = 1; *(int*)(w + 2) = 16000; *(int*)(w + 4) = 32000; w[6] = 2; w[7] = 16; w[8] = 0;
        var mt = new Mt { Major = new("73647561-0000-0010-8000-00AA00389B71"), Sub = new("00000001-0000-0010-8000-00AA00389B71"), Fixed = 1, Sample = 2, Format = new("05589F81-C356-11CE-BF01-00AA0055595A"), Cb = 18, Pb = wf };
        try
        {
            Ck(dmo.SetOutputType(0, ref mt, 0)); Ck(dmo.AllocateStreamingResources()); var m = new Mem(); var mp = Marshal.GetComInterfaceForObject(m, typeof(IMediaBuffer)); var got = false; var t0 = App.Now; short last = 0;
            try
            {
                while (!_stop)
                {
                    OutBuf b; do
                    {
                        m.Len = 0; b = new OutBuf { Buf = mp }; var hr = dmo.ProcessOutput(0, 1, ref b, out _); if (hr < 0) Ck(hr); var n = m.Len / 2; if (hr == 1 || n == 0) break; if (!got) { got = true; first(); }
                        // 16 ألف إلى 48 ألف عينة
                        var src = new ReadOnlySpan<short>((void*)m.P, n); var d = new short[n * 3]; for (var i = 0; i < n; i++) { var x = src[i]; d[i * 3] = (short)((last * 2 + x) / 3); d[i * 3 + 1] = (short)((last + x * 2) / 3); d[i * 3 + 2] = x; last = x; } push(d);
                    } while ((b.Status & 0x01000000) != 0 && !_stop);
                    if (!got && App.Now - t0 > 2200) throw new Exception("no data"); Thread.Sleep(8);
                }
            }
            finally { dmo.FreeStreamingResources(); Marshal.Release(mp); GC.KeepAlive(m); }
        }
        finally { Marshal.FreeCoTaskMem(wf); Marshal.ReleaseComObject(o); }
    }
}
