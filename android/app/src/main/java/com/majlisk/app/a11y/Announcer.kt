package com.majlisk.app.a11y

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityManager
import java.lang.ref.WeakReference

/**
 * إعلانات قارئ الشاشة (TalkBack): بالترتيب، كل إعلان بعد ما يخلص اللي قبله.
 */
object Announcer {
    private var view = WeakReference<View>(null)
    private var manager: AccessibilityManager? = null
    private val main = Handler(Looper.getMainLooper())

    fun attach(activity: Activity) {
        view = WeakReference(activity.window.decorView)
        manager = activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    }

    /** هل TalkBack (أو قارئ شاشة آخر) يعمل الآن */
    val readerOn: Boolean
        get() = manager?.let { it.isEnabled && it.isTouchExplorationEnabled } ?: false

    /**
     * طابور القراءة: TalkBack أحياناً يقطع الإعلان اللي يقرؤه لما يجيه إعلان جديد،
     * فنرسل كل إعلان بعد ما يخلص اللي قبله (وقت تقريبي من طول النص) فيُقرأ كل شي بالترتيب
     */
    private val queue = ArrayDeque<String>()
    private var busyUntil = 0L
    private var scheduled = false
    /** وقت تقريبي لقراءة النص بسرعة قارئ الشاشة المعتادة */
    // أقصر وقت ممكن بين إعلان واللي بعده (سلاسة أعلى) بدون ما يقطع واحد الثاني
    private fun readTime(text: String) = 250L + text.length * 47L

    private fun pump() {
        scheduled = false
        val now = System.currentTimeMillis()
        if (now < busyUntil) { scheduled = true; main.postDelayed(::pump, busyUntil - now); return }
        val next = queue.removeFirstOrNull() ?: return
        busyUntil = now + readTime(next)
        @Suppress("DEPRECATION")
        view.get()?.announceForAccessibility(com.majlisk.app.i18n.spoken(next))
        if (queue.isNotEmpty()) { scheduled = true; main.postDelayed(::pump, busyUntil - now) }
    }

    /** يُقرأ بعد ما يخلص اللي قبله (ما يقطعه) */
    fun announce(text0: String) {
        if (text0.isBlank()) return
        val text = com.majlisk.app.i18n.tr(text0)
        main.post {
            queue.addLast(text)
            if (!scheduled) pump()
        }
    }

    /** ننقل مؤشر قارئ الشاشة بعد حركتك: إعلان حركتك القادم يقطع قراءة العنصر المنقول إليه */
    @Volatile private var interruptUntil = 0L

    /** بعد ما تلعب وينتقل المؤشر لـ«أوراقك»: أول إعلان يجي بعدها (ورقة اللاعب اللي بعدك) يقطع القراءة على طول،
     *  حتى لو تأخر اللاعب (كانت المهلة ٣ ثواني بس) */
    fun interruptNextEvents() { interruptUntil = System.currentTimeMillis() + 30_000 }

    /**
     * قائمة الطاولة مفتوحة (الإعدادات، الأصدقاء…): إعلانات اللعب تسكت لين ترجع لصفحة اللعبة،
     * وأول ما تنفتح يروح اللي كان ينتظر منها في الطابور
     */
    @Volatile var gameMuted = false
        set(value) { field = value; if (value) main.post { queue.clear() } }

    /** إعلان من اللعب نفسه (دورك، الوقت…): ما يُقرأ والقائمة مفتوحة */
    fun announceGame(text: String) { if (!gameMuted) announce(text) }

    /** إعلانات اللعب: تنتظر بعضها، إلا بعد نقل المؤشر بحركتك فتقطع قراءة العنصر الجديد */
    fun announceEvent(text: String, urgent: Boolean = false) {
        if (gameMuted) return
        if (System.currentTimeMillis() < interruptUntil) { interruptUntil = 0; announceNow(text); return }
        if (!urgent) { announce(text); return }
        // اللودو: الإعلان ما ينتظر قراءة TalkBack لعنصر تغيّر نصه (صف اللاعب، أو زر اختفى فانتقل المؤشر)،
        // يقطعها ويُقرأ على طول — إلا لو إعلاناتنا نفسها لسا تُقرأ فينتظر دوره (ما يقطع بعضها)
        if (text.isBlank()) return
        val t = com.majlisk.app.i18n.tr(text)
        main.post {
            if (queue.isNotEmpty() || System.currentTimeMillis() < busyUntil) { queue.addLast(t); if (!scheduled) pump(); return@post }
            runCatching { manager?.takeIf { it.isEnabled }?.interrupt() }
            busyUntil = System.currentTimeMillis() + readTime(t)
            @Suppress("DEPRECATION")
            view.get()?.announceForAccessibility(com.majlisk.app.i18n.spoken(t))
        }
    }

    /**
     * يُقرأ الآن: يقطع ما يقرؤه TalkBack (إعلان قديم تأخر) ويقرأ الجديد مباشرة.
     * لأحداث اللعب وردود الإيماءات، فلا تتراكم القراءة خلف اللعب.
     */
    fun announceNow(text0: String) {
        if (text0.isBlank()) return
        val text = com.majlisk.app.i18n.tr(text0)
        main.post {
            // اللي ينتظر في الطابور قديم: الجديد يحل محله
            queue.clear()
            main.removeCallbacksAndMessages(null)
            scheduled = false
            runCatching { manager?.takeIf { it.isEnabled }?.interrupt() }
            busyUntil = System.currentTimeMillis() + readTime(text)
            @Suppress("DEPRECATION")
            view.get()?.announceForAccessibility(com.majlisk.app.i18n.spoken(text))
        }
    }

}

/** قارئ الشاشة يمسح نسخته المحفوظة من الشاشة ويقرا العناصر من جديد (بدون نطق ولا نقل المؤشر) */
fun freshen(host: android.view.View) {
    // نسخة التطوير: نقفلها وقت الفحص عشان نقارن (settings put global majlisk_nofresh 1)
    if (com.majlisk.app.BuildConfig.DEBUG && android.provider.Settings.Global.getInt(host.context.contentResolver, "majlisk_nofresh", 0) == 1) return
    // قارئ الشاشة انطفى (أو النظام يقول إنه مطفي) بين الفحص والإرسال: أندرويد يرمي خطأ ويطلع من التطبيق، فنتأكد ونحمي
    val am = host.context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    if (am?.isEnabled != true) return
    runCatching {
        val e = android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        e.contentChangeTypes = android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
        e.packageName = host.context.packageName
        e.setSource(host)
        host.parent?.requestSendAccessibilityEvent(host, e)
    }
}
