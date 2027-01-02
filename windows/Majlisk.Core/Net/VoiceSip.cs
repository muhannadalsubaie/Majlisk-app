using System.Net;
using Concentus;
using Concentus.Enums;
using SIPSorcery.Net;
using SIPSorceryMedia.Abstractions;
namespace Majlisk;

/// <summary>الاحتياط لو محرك ويندوز مو موجود: مكتبة صوت داخل البرنامج، والمايك والسماعة من IVoiceAudio</summary>
public class SipPeer : IVoicePeer
{
    VoicePc? _pc; MediaStreamTrack? _track; uint _ts; bool _on; readonly VoiceMix _mix = new(); IOpusEncoder? _enc; readonly byte[] _buf = new byte[1275];
    public event Action<string>? State; public string Connection => _pc?.connectionState.ToString() ?? "closed";
    public async Task<string> Start()
    {
        var pc = _pc = new VoicePc(new RTCConfiguration { iceServers = new() { new RTCIceServer { urls = Voice.Stun } }, bundlePolicy = RTCBundlePolicy.max_bundle }); await pc.createDataChannel("keep");
        pc.onconnectionstatechange += s => State?.Invoke(s.ToString());
        pc.OnRtpPacketReceivedByIndex += (i, _, kind, pkt) => { if (kind == SDPMediaTypesEnum.audio) _mix.Packet(pkt.Header.SyncSource, pkt.Header.SequenceNumber, pkt.Payload); };
        var offer = pc.createOffer(); await Mine(offer); return offer.sdp;
    }
    public void Speaker() { App.P.Audio.StopSpeaker(); App.P.Audio.StartSpeaker(_mix.Mix); }
    /// <summary>الوصف يتثبت مثل ما طلع بالحرف: لو تغيّر فيه حرف المكتبة ترفضه بدون ما توقف</summary>
    async Task Mine(RTCSessionDescriptionInit d) { var r = await _pc!.setLocalDescription(d); if (r != SetDescriptionResultEnum.OK) throw new Exception("local-" + r); }
    public Task Remote(string type, string sdp)
    {
        var r = _pc!.setRemoteDescription(new RTCSessionDescriptionInit { type = type == "offer" ? RTCSdpType.offer : RTCSdpType.answer, sdp = sdp }); if (r != SetDescriptionResultEnum.OK) throw new Exception("sdp-" + r); return Task.CompletedTask;
    }
    public async Task<string> Answer() { var a = _pc!.createAnswer(); await Mine(a); return a.sdp; }
    public async Task<(string sdp, string mid)> Mic()
    {
        if (!App.P.Audio.StartMic(Frame)) throw new NoMicException("start");
        _enc = OpusCodecFactory.CreateEncoder(48000, 1, OpusApplication.OPUS_APPLICATION_VOIP); _enc.Bitrate = 24000; _enc.UseDTX = true; _enc.UseInbandFEC = true; _enc.PacketLossPercent = 10;
        _track = new MediaStreamTrack(new AudioFormat(AudioCodecsEnum.OPUS, 111, 48000, 2, "minptime=10;useinbandfec=1;usedtx=1;maxaveragebitrate=24000"), MediaStreamStatusEnum.SendOnly); _pc!.addTrack(_track);
        var offer = _pc.createOffer(); await Mine(offer); _on = true; return (offer.sdp, Voice.SdpMids(offer.sdp).LastOrDefault(x => x.kind == "audio").mid);
    }
    public Task Open(bool on) { if (on && !App.P.Audio.StartMic(Frame)) throw new NoMicException("start"); _on = on; if (!on) App.P.Audio.StopMic(); return Task.CompletedTask; }
    public async Task Devices() { Speaker(); if (_on) { App.P.Audio.StopMic(); await Open(true); } }
    public void Volume() { }
    void Frame(short[] f) { if (!_on || _pc is not { } pc || _enc == null) return; _ts += (uint)f.Length; try { var n = _enc.Encode(f, f.Length, _buf, _buf.Length); if (n > 2) pc.AudioStreamList.FirstOrDefault(s => s.LocalTrack == _track)?.SendAudioAt(_ts, (uint)f.Length, _buf.AsSpan(0, n).ToArray()); } catch { } }
    public void Close() { _on = false; App.P.Audio.StopMic(); App.P.Audio.StopSpeaker(); var pc = _pc; _pc = null; try { pc?.close(); } catch { } }
}

/// <summary>المايك ياخذ مكان خاص فيه. المكتبة كانت تحطه في مكان صوت لاعب نسمعه، فينقطع صوته عندنا ومايكنا ما يوصل لأحد</summary>
public class VoicePc(RTCConfiguration c) : RTCPeerConnection(c)
{
    static readonly System.Reflection.MethodInfo Ready = typeof(RTPSession).GetMethod("InitIPEndPointAndSecurityContext", System.Reflection.BindingFlags.NonPublic | System.Reflection.BindingFlags.Instance)!;
    protected override AudioStream GetNextAudioStreamByLocalTrack()
    {
        // الترتيب هو اللي يربط كل صوت بمكانه، فالمكان اللي ما انستخدم أبداً (تحجزه المكتبة أول ما تبدأ) ياخذه المايك قبل ما نزيد واحد
        if (AudioStreamList.FirstOrDefault(x => x.LocalTrack == null && x.RemoteTrack == null) is { } free) return free;
        var n = AudioStreamList.Count; var s = GetOrCreateAudioStream(n); s.AcceptRtpFromAny = AcceptRtpFromAny; if (n > 0) Ready.Invoke(this, new object[] { s }); return s;
    }
}

/// <summary>يجمع أصوات اللاعبين: لكل واحد مخزن صغير (60 جزء من الألف) يتحمل تقطيع النت</summary>
public class VoiceMix
{
    class Src { public readonly IOpusDecoder Dec = OpusCodecFactory.CreateDecoder(48000, 1); public readonly SortedDictionary<long, byte[]> Q = new(); public long Next = -1, Top; public bool On; public readonly Queue<short> Pcm = new(); public long Last; public int Lost; }
    readonly Dictionary<uint, Src> _s = new();
    public void Packet(uint ssrc, ushort seq, byte[] data)
    {
        if (data.Length < 1) return;
        lock (_s)
        {
            if (!_s.TryGetValue(ssrc, out var s)) { if (_s.Count > 40) foreach (var k in _s.Where(x => App.Now - x.Value.Last > 30_000).Select(x => x.Key).ToList()) _s.Remove(k); s = _s[ssrc] = new Src { Top = seq }; }
            var n = s.Top + (short)(seq - (ushort)s.Top); if (n > s.Top) s.Top = n; s.Last = App.Now; if (s.Next >= 0 && n < s.Next && s.On) return; s.Q[n] = data; while (s.Q.Count > 25) s.Q.Remove(s.Q.Keys.First());
        }
    }
    public short[] Mix(int n)
    {
        var sum = new int[n];
        lock (_s) foreach (var s in _s.Values)
        {
            if (!s.On) { if (s.Q.Count < 3) continue; s.On = true; s.Next = s.Q.Keys.First(); s.Lost = 0; }
            while (s.Pcm.Count < n)
            {
                if (s.Q.Count > 10) { while (s.Q.Count > 4) s.Q.Remove(s.Q.Keys.First()); s.Next = s.Q.Keys.First(); }
                var pcm = new short[5760]; int got;
                try
                {
                    if (s.Q.Remove(s.Next, out var d)) { got = s.Dec.Decode(d, pcm, 5760); s.Next++; s.Lost = 0; }
                    else if (s.Q.Count == 0 && ++s.Lost > 3) { s.On = false; break; }
                    else if (s.Q.Count > 0 && s.Q.Keys.First() - s.Next > 5) { s.Next = s.Q.Keys.First(); continue; }
                    else { got = s.Dec.Decode(ReadOnlySpan<byte>.Empty, pcm, 960); if (s.Q.Count > 0) s.Next++; }
                }
                catch { s.Next++; if (s.Q.Count == 0) { s.On = false; break; } continue; }
                for (var i = 0; i < got; i++) s.Pcm.Enqueue(pcm[i]);
            }
            for (var i = 0; i < n && s.Pcm.Count > 0; i++) sum[i] += s.Pcm.Dequeue();
        }
        var v = Prefs.VoiceVolume / 100.0; var o = new short[n]; for (var i = 0; i < n; i++) { var x = sum[i] * v / 32768; o[i] = (short)(32767 * (Math.Abs(x) < .7 ? x : Math.Sign(x) * (.7 + .3 * Math.Tanh((Math.Abs(x) - .7) / .3)))); } return o;
    }
}
