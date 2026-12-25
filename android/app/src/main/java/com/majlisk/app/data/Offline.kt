package com.majlisk.app.data

import android.annotation.SuppressLint
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * حالة النت: يتحدث أول ما ينقطع أو يرجع.
 * بدون نت التطبيق يفتح عادي، والطاولات تصير محلية مع روبوتات (مجانية، بدون عملات ولا نقاط).
 */
object Net {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online
    private var started = false
    private var cm: ConnectivityManager? = null
    /** حالة الشبكة الافتراضية من نداءات النظام نفسها (مو من activeNetwork اللي ممكن يرجع فاضي غلط) */
    @Volatile private var hasNet = true
    @Volatile private var blocked = false

    fun start() {
        if (started) return
        started = true
        val c = Prefs.app.getSystemService(ConnectivityManager::class.java) ?: return
        cm = c
        hasNet = check(c)
        set(hasNet)
        runCatching {
            c.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { hasNet = true; post { set(true) } }
                override fun onLost(network: Network) { hasNet = false; post { recheck() } }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET); post { set(hasNet) }
                }
                // النظام يحجب النت عن التطبيق وهو بالخلفية (توفير البطارية)، ويرجعه لما يرجع للواجهة
                override fun onBlockedStatusChanged(network: Network, isBlocked: Boolean) { blocked = isBlocked; post { recheck() } }
            })
        }
    }

    /** فتحت التطبيق أو رجعت له: نعيد الفحص (ولو قال ما فيه نت نتأكد باتصال حقيقي بالخادم) */
    fun recheck() {
        val c = cm ?: return
        val v = (hasNet || check(c)) && !blocked
        set(v)
    }

    private fun set(v: Boolean) {
        if (v) { _online.value = true; return }
        // النظام قال ما فيه نت: نتأكد بطلب حقيقي قبل ما نحول للعب بدون نت
        probe()
    }

    @Volatile private var probing = false
    private fun probe() {
        if (probing) return
        probing = true
        Thread {
            var ok = false
            for (i in 0 until 2) {
                ok = runCatching {
                    val u = java.net.URL(com.majlisk.app.net.Api.BASE + "/health").openConnection() as java.net.HttpURLConnection
                    u.connectTimeout = 4000; u.readTimeout = 4000; u.useCaches = false
                    val code = u.responseCode; u.disconnect(); code > 0
                }.getOrDefault(false)
                if (ok) break
                Thread.sleep(1500)
            }
            probing = false
            post {
                _online.value = ok
                // ما فيه نت فعلاً: نحاول كل ١٠ ثواني لين يرجع (لو النظام ما بلّغنا)
                if (!ok) main.postDelayed({ if (!_online.value) probe() }, 10_000)
            }
        }.start()
    }

    private val main = Handler(Looper.getMainLooper())
    private fun post(f: () -> Unit) = main.post(f)

    private fun check(cm: ConnectivityManager): Boolean {
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** طاولة بدون نت: معرّفها «local:اللعبة:النوع»، و«:quick» = اللعب السريع (تبدأ على طول مع الروبوتات) */
object LocalTable {
    const val PREFIX = "local:"
    fun id(kind: String, variant: String) = "$PREFIX$kind:$variant"
    fun quickId(kind: String) = "$PREFIX$kind:classic:quick"
    fun isQuick(id: String) = isLocal(id) && id.endsWith(":quick")
    fun isLocal(id: String?) = id?.startsWith(PREFIX) == true
    fun parse(id: String): Pair<String, String> {
        val p = id.removePrefix(PREFIX).split(":")
        return p.getOrElse(0) { "baloot" } to p.getOrElse(1) { "classic" }
    }
}

/**
 * محرك الطاولة المحلي: نفس قوانين الخادم وروبوتاته (ملف JavaScript داخل التطبيق)،
 * يشتغل في WebView مخفي. كل نداء يرجع رسائل بنفس شكل رسائل الخادم، وموعد النداء الجاي (للروبوتات والمؤقتات).
 */
@SuppressLint("SetJavaScriptEnabled")
object LocalEngine {
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var ready = false
    private val queue = ArrayList<() -> Unit>()

    private fun ensure() {
        if (web != null) return
        val w = WebView(Prefs.app)
        w.settings.javaScriptEnabled = true
        web = w
        // صفحة فاضية فيها ملف المحرك (من ملفات التطبيق)، وأول ما تخلص تحميل ننفّذ النداءات اللي تنتظر
        w.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (ready) return
                ready = true
                val q = ArrayList(queue); queue.clear(); q.forEach { it() }
            }
        }
        w.loadDataWithBaseURL("file:///android_asset/local/", "<!doctype html><html><head><script src=\"engine.js\"></script></head><body></body></html>", "text/html", "utf-8", null)
    }

    /** ينفّذ نداء على المحرك: يرجع الرسائل (نصوص بنفس شكل الخادم) وكم ملي ثانية للنداء الجاي (-1 = ما فيه) */
    private fun call(expr: String, done: (List<String>, Long) -> Unit) {
        main.post {
            ensure()
            val run = {
                val js = "(function(){var o=$expr;return JSON.stringify({o:JSON.parse(o||'[]'),n:MajliskLocal.nextIn()});})()"
                web?.evaluateJavascript(js) { r ->
                    val parsed = runCatching {
                        val text = org.json.JSONTokener(r).nextValue() as String
                        val o = JSONObject(text)
                        val a = o.optJSONArray("o") ?: JSONArray()
                        (0 until a.length()).map { a.optString(it) } to o.optLong("n", -1)
                    }.getOrNull()
                    if (parsed != null) done(parsed.first, parsed.second)
                }
                Unit
            }
            if (ready) run() else queue.add(run)
        }
    }

    private fun q(s: String) = JSONObject.quote(s)

    fun create(user: JSONObject, kind: String, variant: String, quick: Boolean, done: (List<String>, Long) -> Unit) =
        call("MajliskLocal.create(${q(user.toString())},${q(kind)},${q(variant)},$quick)", done)
    fun message(raw: String, done: (List<String>, Long) -> Unit) = call("MajliskLocal.message(${q(raw)})", done)
    fun tick(done: (List<String>, Long) -> Unit) = call("MajliskLocal.tick()", done)
    fun close() = main.post { if (ready) web?.evaluateJavascript("MajliskLocal.close()", null) }
}
