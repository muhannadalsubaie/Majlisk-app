package com.majlisk.app.data

import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.net.jsonOf
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** البطولات (السيرفر التجريبي بس لين تنعتمد) */
object Tours {
    /** يزيد كل ما وصل تحديث لبطولة: الصفحة المفتوحة تتحدث على طول */
    val bump = MutableStateFlow(0)
    /** بطولة عامة جديدة (من المطور): تطلع فوق الشاشة مرة */
    val openNotice = MutableStateFlow<Pair<String, String>?>(null)
    /** فتح صفحة بطولة من أي مكان (إشعار أو دعوة) */
    val openId = MutableStateFlow<String?>(null)
    /** طاولة مباراتك في البطولة انفتحت: التطبيق ينقلك لمقعدك على طول */
    val seat = MutableStateFlow<String?>(null)
    /** الفورية: خلصت مباراتك، تنتقل لصفحة البطولة (تتفرج) */
    val watchGo = MutableStateFlow<String?>(null)
    /** الفورية: خلصت مباراتك، ترجع لغرفة الانتظار بعد شوي */
    val roomLater = MutableStateFlow<String?>(null)
    /** البطولة العامة: طاولة المباراة اللي خلصت. ينتقل بس لو هو لسا فيها (ما نسحبه من طاولة ثانية) */
    @Volatile var roomFrom = ""
    /** الطاولة المفتوحة الحين */
    @Volatile var here: TableConnection? = null
    /** جالس الحين يلعب في طاولة عادية (مو طاولة بطولة ولا غرفة انتظار) */
    fun elsewhere(): Boolean { val v = here?.view?.value ?: return false; return v.tour == null && v.wait == null }
    /** يلعب الحين مباراة بطولة ما خلصت */
    fun inMatch(): Boolean = here?.view?.value?.tour?.let { it.player && !it.done } == true
    /** البطولة سحبته: يطلع من طاولته العادية ومكانه يفضى على طول */
    fun leaveHere() { if (elsewhere()) here?.send("leave") }
    /** طاولة ← بطولتها (من أحداث البطولة): لو انقفلت قبل ما توصل حالتها نعرف وين نرجعه. فاضي = للرئيسية */
    val tableTour = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** انقفلت طاولة بطولة: غرفة الانتظار لو البطولة الفورية شغالة، وإلا null (للرئيسية) */
    suspend fun roomOf(tour: String): String? = if (tour.isEmpty()) null else
        runCatching { Api.post("/tours/room", jsonOf("id" to tour)).optString("table") }.getOrNull()?.takeIf { it.isNotEmpty() && it != "null" }?.also { tableTour[it] = "" }
    /** غرفة انتظار البطولة: التطبيق يدخلها على طول */
    val room = MutableStateFlow<String?>(null)
    /** اختيار الشركاء: نافذة «عندي شريك / ما عندي شريك» (رقم البطولة، وتبدأ على القائمة؟) */
    val pickFor = MutableStateFlow<Pair<String, Boolean>?>(null)
    /** طلب شراكة وصلك: نافذة موافق / رفض */
    data class PartnerReq(val tourId: String, val from: String, val text: String)
    val partnerReq = MutableStateFlow<PartnerReq?>(null)

    /** بعد القبول (أو الإنشاء وأنت مشارك): اختيار الشريك، أو غرفة الانتظار على طول */
    fun afterJoin(id: String, r: JSONObject) {
        if (r.optBoolean("pick")) pickFor.value = id to false
        else r.optString("wait").takeIf { it.isNotEmpty() }?.let { room.value = it }
    }

    val KINDS = listOf(
        "baloot" to "بلوت", "tarneeb" to "طرنيب", "trix" to "تركس", "domino" to "دومينو", "jackaroo" to "جاكارو",
        "ludo" to "لودو", "chess" to "شطرنج", "lono" to "لونو", "n99" to "٩٩ مجلسك", "farkle" to "فاركل", "scopa" to "سكوبا",
    )
    /** ألعاب الفرق والفردي */
    val TEAMS = setOf("baloot", "tarneeb", "trix", "domino", "jackaroo", "ludo", "lono", "n99", "farkle", "scopa")
    val SOLO = setOf("domino", "jackaroo", "ludo", "chess", "lono", "n99", "farkle", "scopa")

    /** وضع العرض (الصور): بطولات ثابتة بدل الخادم */
    var demo: JSONArray? = null
    suspend fun list(): JSONArray = demo ?: Api.post("/tours/public").optJSONArray("tours") ?: JSONArray()
    suspend fun get(id: String): JSONObject = Api.post("/tours/get", jsonOf("id" to id)).getJSONObject("tour")
    /** كم سوى هالشهر، والبطولة الجاية بكم (المجانية ثم بعملات لين الحد) */
    class Quota(val unlimited: Boolean, val free: Int, val left: Int, val price: Int, val cap: Int) {
        val full get() = !unlimited && left <= 0
        /** الكلام اللي على الزر: السعر يطلع بعد ما تخلص المجانية (حتى للمشترك) */
        fun button(text: String) = if (full) "وصلت الحد: $cap بطولات هذا الشهر" else if (!unlimited && price > 0) "$text، $price عملة" else text
        val note get() = when {
            unlimited -> "بطولاتك هذا الشهر بلا حد"
            full -> "وصلت الحد: $cap بطولات هذا الشهر"
            price > 0 -> "خلصت المجانية. باقي لك $left من $cap بطولات هذا الشهر، كل وحدة بـ$price عملة"
            else -> "باقي لك $free بطولات مجانية هذا الشهر"
        }
    }
    val quota = kotlinx.coroutines.flow.MutableStateFlow<Quota?>(null)
    suspend fun loadQuota() {
        val q = runCatching { Api.post("/tours/quota") }.getOrNull() ?: return
        val free = q.optInt("free", (q.optInt("max") - q.optInt("made")).coerceAtLeast(0))
        quota.value = Quota(q.optBoolean("unlimited"), free, q.optInt("left", free), q.optInt("price"), q.optInt("cap", 3))
    }
    suspend fun act(path: String, id: String, vararg pairs: Pair<String, Any?>): JSONObject =
        Api.post("/tours/$path", jsonOf("id" to id, *pairs)).also { bump.value++ }

    fun error(e: Throwable): String {
        val err = e as? ApiError ?: return "حدث خطأ، حاول مرة أخرى"
        if (err.serverMessage.isNotEmpty()) return err.serverMessage
        // أخطاء البطولة ترجع بالعربي من السيرفر
        if (err.code.any { it in '\u0600'..'\u06FF' }) return err.code
        return when (err.code) {
            "pro-only" -> "إنشاء البطولات للمشتركين في الباقة"
            "tour-quota" -> "وصلت حد البطولات هذا الشهر"
            "tour-price" -> "السعر تغيّر، شوف الزر واضغطه مرة ثانية"
            "not-enough-coins" -> "رصيدك من العملات لا يكفي"
            "busy" -> "لحظة، حاول مرة ثانية"
            "forbidden" -> "هذا للمطور بس"
            "network" -> "تأكد من اتصالك بالإنترنت"
            "no-username" -> "اختر اسم مستخدم أول"
            "not-found" -> "البطولة ما عادت موجودة"
            else -> "حدث خطأ، حاول مرة أخرى"
        }
    }

    // ───── الأوقات بتوقيت السعودية ─────
    private val riyadh = java.util.TimeZone.getTimeZone("Asia/Riyadh")
    private fun fmt(p: String) = java.text.SimpleDateFormat(p, com.majlisk.app.i18n.I18n.dateLocale).apply { timeZone = riyadh }
    private fun dayKey(t: Long) = fmt("yyyyMMdd").format(java.util.Date(t))

    /** «اليوم ٩:٠٠ م» / «بكرة ١٠:٣٠ م» / «الخميس ٢٠ ديسمبر ٩:٠٠ م» */
    fun whenText(t: Long): String {
        if (t <= 0) return ""
        val now = System.currentTimeMillis()
        val time = fmt("h:mm a").format(java.util.Date(t))
        val day = when (dayKey(t)) {
            dayKey(now) -> "اليوم"
            dayKey(now + 86_400_000) -> "بكرة"
            else -> fmt("EEEE d MMMM").format(java.util.Date(t))
        }
        return "$day $time"
    }

    /** «بعد ساعتين و١٠ دقايق» */
    fun leftText(ms: Long): String {
        if (ms <= 0) return "الحين"
        val m = (ms + 59_999) / 60_000
        val d = m / 1440; val h = (m % 1440) / 60; val mm = m % 60
        return "بعد " + listOfNotNull(
            if (d > 0) (if (d == 1L) "يوم" else "$d أيام") else null,
            if (h > 0) (if (h == 1L) "ساعة" else "$h ساعات") else null,
            if (mm > 0 && d == 0L) (if (mm == 1L) "دقيقة" else "$mm دقايق") else null,
        ).joinToString(" و")
    }

    fun formatName(f: String) = when (f) { "league" -> "دوري"; "groups" -> "مجموعات ثم خروج المغلوب"; else -> "خروج المغلوب" }
}
