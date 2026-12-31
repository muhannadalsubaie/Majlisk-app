package com.majlisk.app.data

import com.majlisk.app.BuildConfig
import com.majlisk.app.a11y.Announcer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * الخادم الأساسي (مع الناس) أو الخادم التجريبي السري (للتجارب).
 * زر التحويل يطلع بس للحسابات اللي يسمح لها الخادم (/me/features ← staging).
 * في التجريبي: نفس الحساب، بس طاولاتك وحالة اتصالك وأصدقاؤك فيه منفصلة تماماً، وما يشوفها أحد في الأساسي
 * (تطلع عندهم «غير متصل»). العملات ما تنخصم ولا تنضاف، والإشعارات مطفية، والشراء مقفل.
 */
object Server {
    /** عنوانين لنفس الخادم: دومين مجلسك أول، والعنوان القديم احتياط (لو واحد محجوب في بلد اللاعب) */
    val hosts = listOf(BuildConfig.API_URL, BuildConfig.API_FALLBACK)
    @Volatile var alt = false
    val mainAPI: String get() = hosts[if (alt) 1 else 0]

    /** يوصل للعنوان؟ أي رد من الخادم (حتى «مو موجود») يعني يوصل. ما يقرا من القاعدة */
    private fun reach(host: String): Boolean = runCatching {
        com.majlisk.app.net.Api.probeHttp.newCall(okhttp3.Request.Builder().url("$host/ping").build()).execute().use { true }
    }.getOrDefault(false)

    /** العنوان الحالي ما يوصل: نجرب الثاني ونتحول له لو وصل. يرجع true لو تحولنا */
    private val probing = Any()
    fun failover(failed: String = mainAPI): Boolean {
        synchronized(probing) {
            if (failed != mainAPI) return true // تحول غيرنا قبل شوي
            val other = hosts[if (alt) 0 else 1]
            if (!reach(other)) return false
            alt = !alt
            android.util.Log.i("Server", "switched to ${if (alt) "fallback" else "main"} host")
            return true
        }
    }

    /** اتصال مباشر (المركز، الطاولة، المتصلين) ما وصل للخادم: نشيك العنوان الثاني عشان المحاولة الجاية تروح له */
    fun wsFailed(url: String, t: Throwable, response: okhttp3.Response?) {
        if (response != null || Prefs.staging || !com.majlisk.app.net.Api.beforeSend(t)) return
        val base = mainAPI.replaceFirst("http", "ws")
        if (url.startsWith(base)) failover(mainAPI)
    }
    const val stagingAPI = "https://majlisk-api-staging.majlisk.workers.dev/api"

    /** للواجهة (الشريط فوق وزر الإعدادات) */
    val staging = MutableStateFlow(Prefs.staging)

    /** التحويل: نقفل كل الاتصالات (المركز، المتصلين، الصوت) ونفتحها على الخادم الثاني */
    fun use(on: Boolean) {
        if (on == Prefs.staging) return
        Prefs.staging = on
        staging.value = on
        com.majlisk.app.voice.Voice.leave(quiet = true)
        Prefs.lastTable = null
        Hub.stop()
        Hub.start()
        Session.scope.launch { Features.refresh() }
        Announcer.announce(if (on) "تحولت للخادم التجريبي. ما أحد في الخادم الأساسي يشوفك" else "رجعت للخادم الأساسي")
    }
}
