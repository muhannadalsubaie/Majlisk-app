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

    fun start() {
        if (started) return
        started = true
        val cm = Prefs.app.getSystemService(ConnectivityManager::class.java) ?: return
        _online.value = check(cm)
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { post { _online.value = check(cm) } }
                override fun onLost(network: Network) { post { _online.value = check(cm) } }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { post { _online.value = check(cm) } }
            })
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private fun post(f: () -> Unit) = main.post(f)

    private fun check(cm: ConnectivityManager): Boolean {
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** طاولة بدون نت: معرّفها «local:اللعبة:النوع» */
object LocalTable {
    const val PREFIX = "local:"
    fun id(kind: String, variant: String) = "$PREFIX$kind:$variant"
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

    fun create(user: JSONObject, kind: String, variant: String, done: (List<String>, Long) -> Unit) =
        call("MajliskLocal.create(${q(user.toString())},${q(kind)},${q(variant)})", done)
    fun message(raw: String, done: (List<String>, Long) -> Unit) = call("MajliskLocal.message(${q(raw)})", done)
    fun tick(done: (List<String>, Long) -> Unit) = call("MajliskLocal.tick()", done)
    fun close() = main.post { if (ready) web?.evaluateJavascript("MajliskLocal.close()", null) }
}
