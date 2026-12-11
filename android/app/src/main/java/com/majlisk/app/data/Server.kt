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
    val mainAPI: String = BuildConfig.API_URL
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
