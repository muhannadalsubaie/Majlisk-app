using System.Collections.Concurrent;
using System.Runtime.InteropServices;
namespace Majlisk;
/// <summary>الكلام مع NVDA مباشرة (مكتبته الرسمية للألعاب): ما يعتمد على أحداث ويندوز اللي ممكن توقف. غيره من القراء (الراوي، JAWS) عن طريق ويندوز</summary>
public static class Nvda
{
    const string D = "nvdaControllerClient.dll"; [DllImport(D)] static extern int nvdaController_testIfRunning(); [DllImport(D, CharSet = CharSet.Unicode)] static extern int nvdaController_speakText(string t); [DllImport(D)] static extern int nvdaController_cancelSpeech(); [DllImport(D, CharSet = CharSet.Unicode)] static extern int nvdaController_brailleMessage(string t);
    static readonly BlockingCollection<(string t, bool cut)> Q = new(); static bool _none; static long _at; static bool _on, _started;
    public static bool Running
    {
        get { if (_none) return false; if (App.Now - _at < 1500 && _at > 0) return _on; _at = App.Now; try { _on = nvdaController_testIfRunning() == 0; } catch (Exception e) { _none = true; _on = false; Log.Add("nvda " + e.GetType().Name); } return _on; }
    }
    /// <summary>في خيط لحاله: لو القارئ مشغول ما توقف اللعبة</summary>
    public static void Say(string t, bool cut)
    {
        if (!_started) { _started = true; new Thread(() => { foreach (var (x, c) in Q.GetConsumingEnumerable()) try { if (c) nvdaController_cancelSpeech(); var r = nvdaController_speakText(x); nvdaController_brailleMessage(x); if (r != 0) { _at = 0; Log.Add("nvda " + r); App.Post(() => Win.Me?.SpeakUia(x, c)); } } catch (Exception e) { Log.Add("nvda " + e.Message); } }) { IsBackground = true, Name = "nvda" }.Start(); }
        Q.Add((t, cut));
    }
}
