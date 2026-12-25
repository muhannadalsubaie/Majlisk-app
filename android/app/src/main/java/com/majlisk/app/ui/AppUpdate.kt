package com.majlisk.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.majlisk.app.BuildConfig
import com.majlisk.app.data.AuthService
import com.majlisk.app.data.Prefs
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.table.Segmented
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** شاشة «حدّث التطبيق»: ما تطلع إلا إذا المطور شغّلها. إجبارية (زر تحديث بس)، أو اختيارية (ومعها «ذكرني لاحقاً») */
object AppUpdate {
    data class Due(val id: Long, val must: Boolean, val text: String, val url: String)
    val due = MutableStateFlow<Due?>(null)
    private val sp get() = Prefs.app.getSharedPreferences("majlisk", 0)

    suspend fun refresh() {
        // ما وصل رد: يبقى اللي على الشاشة مثل ما هو
        val o = runCatching { Api.get("/me/update?p=android&v=${BuildConfig.RELEASE}") }.getOrNull() ?: return
        val u = o.optJSONObject("update")
        val d = u?.let { Due(it.optLong("id"), it.optString("mode") == "must", it.optString("text"), it.optString("url")) }
        // «ذكرني لاحقاً»: يرجع بعد يوم، أو على طول لو المطور أرسل تنبيه جديد
        val waiting = d != null && !d.must && sp.getLong("updLaterId", 0) == d.id && System.currentTimeMillis() - sp.getLong("updLaterAt", 0) < 24 * 3_600_000L
        due.value = if (waiting) null else d
    }

    fun later() {
        due.value?.let { if (it.id > 0) sp.edit().putLong("updLaterId", it.id).putLong("updLaterAt", System.currentTimeMillis()).apply() }
        due.value = null
    }
}

@Composable
fun UpdateScreen(d: AppUpdate.Due) {
    val ctx = LocalContext.current
    // الإجبارية: زر الرجوع في الجهاز يطلع من التطبيق وما يتخطاها، والاختيارية: مثل «ذكرني لاحقاً»
    androidx.activity.compose.BackHandler { if (d.must) (ctx as? android.app.Activity)?.moveTaskToBack(true) else AppUpdate.later() }
    LaunchedEffect(d.id) { com.majlisk.app.a11y.Announcer.announce(com.majlisk.app.i18n.tr(d.text)) }
    Screen {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(100) }
        Title("تحديث جديد")
        Body(d.text)
        PrimaryButton("تحديث", { AuthService.openUrl(ctx, d.url) })
        if (!d.must) SecondaryButton("ذكرني لاحقاً", { AppUpdate.later() }, fill = true)
    }
}

/** لوحة المطور: وش يشتغل من تنبيهات التحديث. كلها مطفية لين يحفظها هو */
@Composable
fun UpdatePanel() {
    val scope = rememberCoroutineScope()
    var bar by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(false) }
    var oldText by remember { mutableStateOf("فيه تحديث جديد. حدّث التطبيق من المتجر.") }
    var mode by remember { mutableStateOf(0) }
    var on by remember { mutableStateOf(0) }
    var min by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("يجب تحديث التطبيق للمتابعة.") }
    var msg by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { Api.get("/admin/update").optJSONObject("update") ?: JSONObject() }.onSuccess { u ->
            val b = u.optString("bar"); val x = u.optString("box")
            bar = b.isNotEmpty(); box = x.isNotEmpty()
            if (b.isNotEmpty() || x.isNotEmpty()) oldText = b.ifEmpty { x }
            u.optJSONObject("screen")?.let { s ->
                mode = if (s.optString("mode") == "must") 2 else 1
                on = when (s.optString("on")) { "ios" -> 1; "android" -> 2; else -> 0 }
                min = s.optString("min"); text = s.optString("text")
            }
            ready = true
        }.onFailure { msg = "ما قدرنا نجيب الحالة الحالية. اقفل القسم وافتحه مرة ثانية." }
    }
    fun save() {
        val body = JSONObject()
        if (bar) body.put("bar", oldText.trim())
        if (box) body.put("box", oldText.trim())
        if (mode != 0) body.put("screen", JSONObject().put("mode", if (mode == 2) "must" else "later").put("on", listOf("all", "ios", "android")[on]).put("min", min.trim()).put("text", text.trim()))
        scope.launch {
            msg = try {
                Api.post("/admin/update", body)
                if (!bar && !box && mode == 0) "انحفظ: كل التنبيهات مطفية" else "انحفظ واشتغل"
            } catch (e: ApiError) {
                when (e.code) {
                    "not-in-store" -> "ما انحفظ: هالنسخة ما نزلت في متجر آبل للحين، فما بيلقون تحديث"
                    "bad-request" -> "ما انحفظ: اكتب رقم النسخة مثل 2.0.12، والنص"
                    else -> "ما انحفظ، جرّب مرة ثانية"
                }
            } catch (e: Exception) { "ما انحفظ، جرّب مرة ثانية" }
            com.majlisk.app.a11y.Announcer.announce(msg)
        }
    }
    Note("كلها مطفية لين تشغلها وتضغط حفظ. نسخة جوالك: ${BuildConfig.RELEASE}")
    SectionTitle("النسخ القديمة (2.0.10 وأقدم)")
    SwitchRow("شريط كل ما فتحوا التطبيق", bar, { bar = it })
    SwitchRow("نافذة أول ما يدخلون طاولة، مرة في اليوم", box, { box = it })
    if (bar || box) Field("نص الشريط والنافذة", oldText, { oldText = it.take(200) })
    SectionTitle("شاشة التحديث (من 2.0.11 وطالع)")
    Segmented("شاشة التحديث", listOf("مطفية", "اختيارية", "إجبارية"), mode, true) {
        mode = it
        // النص الجاهز يناسب النوع (لو ما غيّره المطور)
        if (it == 1 && text == "يجب تحديث التطبيق للمتابعة.") text = "فيه تحديث جديد. حدّث التطبيق من المتجر." else if (it == 2 && text == "فيه تحديث جديد. حدّث التطبيق من المتجر.") text = "يجب تحديث التطبيق للمتابعة."
    }
    if (mode != 0) {
        Note(if (mode == 2) "إجبارية: فيها زر «تحديث» بس، وما يقدر يتخطاها." else "اختيارية: فيها «تحديث» و«ذكرني لاحقاً»، وترجع له بعد يوم.")
        Segmented("تطلع في", listOf("الكل", "الآيفون", "الأندرويد"), on, true) { on = it }
        Field("تطلع لكل نسخة أقدم من", min, { min = it.filter { c -> c.isDigit() || c == '.' }.take(12) }, ltr = true)
        Field("نص الشاشة", text, { text = it.take(500) })
        SecondaryButton("معاينة عندي بس", { AppUpdate.due.value = AppUpdate.Due(0, false, text.trim(), "https://play.google.com/store/apps/details?id=com.majlisk.app") }, fill = true)
    }
    PrimaryButton("حفظ", { if (mode == 2) sure = true else save() }, enabled = ready && (!(bar || box) || oldText.isNotBlank()) && (mode == 0 || (min.isNotBlank() && text.isNotBlank())))
    if (msg.isNotEmpty()) Text(msg, color = Palette.goldSoft, fontSize = 13.sp)
    if (sure) ConfirmDialog("شاشة إجبارية", "كل من نسخته أقدم من $min ما يقدر يستخدم التطبيق لين يحدّث. تأكد إن النسخة $min نزلت في المتجر.", "شغّلها", danger = true, onConfirm = { sure = false; save() }, onCancel = { sure = false })
}
