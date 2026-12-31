package com.majlisk.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.i18n.Text
import com.majlisk.app.net.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** شكل المشترك: إطار الصورة (f) ولون الاسم (c من ١ إلى ٧) */
data class ProLookData(val f: String? = null, val c: Int = 0)

/**
 * أشكال اللاعبين (المشتركين بس يرجع لهم شكل من الخادم): تنطلب مع بعض كل شوي وتنحفظ،
 * فالصورة والاسم يطلعون بإطارهم ولونهم في الطاولة والأصدقاء والمتصدرين والملف
 */
object ProLooks {
    val map = mutableStateMapOf<String, ProLookData>()
    private val asked = HashSet<String>()
    private val pending = LinkedHashSet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var queued = false

    /** الإطارات بترتيبها: برونزي، فضي، ذهبي، التاج */
    val FRAMES = listOf("bronze", "silver", "gold", "crown")
    val FRAME_NAMES = mapOf("bronze" to "برونزي", "silver" to "فضي", "gold" to "ذهبي", "crown" to "التاج")
    /** ألوان الاسم على خلفية غامقة، وتحتها نفس اللون بدرجة غامقة (للشريط الأبيض والمظهر الفاتح) */
    val COLORS = listOf(0xFFF5D77A, 0xFF7FE0A0, 0xFF7CC4FF, 0xFFFF8A8A, 0xFFC9A0FF, 0xFFFFB36B, 0xFFFF9FD6).map { Color(it) }
    val DARK = listOf(0xFF8A6516, 0xFF0A6B3A, 0xFF0E5A8A, 0xFFA32020, 0xFF5B2A99, 0xFFA8520A, 0xFFA3236E).map { Color(it) }
    val COLOR_NAMES = listOf("ذهبي", "أخضر", "أزرق", "أحمر", "بنفسجي", "برتقالي", "وردي")

    fun want(uid: String?) {
        if (uid.isNullOrEmpty() || uid.startsWith("bot-") || !asked.add(uid)) return
        pending += uid
        if (queued) return
        queued = true
        scope.launch {
            delay(150)
            queued = false
            val batch = pending.take(40); pending.removeAll(batch.toSet())
            runCatching { Api.post("/profile/looks", org.json.JSONObject().put("uids", org.json.JSONArray(batch))) }
                .onSuccess { r ->
                    val o = r.optJSONObject("looks") ?: return@onSuccess
                    for (u in batch) o.optJSONObject(u)?.let { map[u] = ProLookData(it.optString("f").ifEmpty { null }, it.optInt("c")) }
                }
                .onFailure { asked.removeAll(batch.toSet()) }
            if (pending.isNotEmpty()) { val more = pending.toList(); pending.clear(); more.forEach { asked.remove(it); want(it) } }
        }
    }

    fun of(uid: String?): ProLookData? { want(uid); return uid?.let { map[it] } }

    /** لون الاسم: onLight = الاسم على خلفية فاتحة (الشريط الأبيض أو المظهر الفاتح) */
    fun nameColor(uid: String?, onLight: Boolean = Palette.text.luminance() < 0.5f): Color? =
        of(uid)?.c?.takeIf { it in 1..7 }?.let { if (onLight) DARK[it - 1] else COLORS[it - 1] }
}

/** يرسم الإطار حول الصورة (برا حدودها شوي، فما يغيّر مقاسها ولا يحرك شي) */
fun DrawScope.drawProFrame(f: String?) {
    val (inner, outer) = when (f) {
        "bronze" -> Color(0xFFC98B4E) to Color(0xFF6B3F1B)
        "silver" -> Color(0xFFD5D8DC) to Color(0xFF7B8187)
        "gold", "crown" -> Color(0xFFE9C25A) to Color(0xFF8A6516)
        else -> return
    }
    val r = size.minDimension / 2
    val w = (r * 0.14f).coerceAtLeast(2.dp.toPx())
    val c = Offset(size.width / 2, size.height / 2)
    if (f == "gold" || f == "crown") drawCircle(Color(0xFFFFE08A).copy(alpha = 0.35f), r + w * 2.2f, c)
    drawCircle(outer, r + w * 1.5f, c)
    drawCircle(inner, r + w * 1.0f, c, style = Stroke(w))
}

/** صفحة حسابي: «شكلي» للمشترك (الإطار من الميداليات، ولون الاسم) */
@Composable
fun ProLookSection(uid: String, username: String) {
    val pro = com.majlisk.app.data.Session.profile.value?.isPro == true
    val scope = rememberCoroutineScope()
    var frames by remember { mutableStateOf<List<String>?>(null) }
    var look by remember { mutableStateOf(ProLookData()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(uid) {
        runCatching { Api.post("/profile/view", org.json.JSONObject().put("uid", uid)) }.onSuccess { r ->
            val a = r.optJSONArray("frames")
            frames = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }
            r.optJSONObject("look")?.let { look = ProLookData(it.optString("f").ifEmpty { null }, it.optInt("c")) }
        }
    }
    val save: (ProLookData) -> Unit = { n ->
        if (!busy) {
            busy = true
            scope.launch {
                val body = org.json.JSONObject().apply { n.f?.let { put("f", it) }; if (n.c in 1..7) put("c", n.c) }
                runCatching { Api.post("/profile/look", body) }
                    .onSuccess { look = n; if (n.f == null && n.c == 0) ProLooks.map.remove(uid) else ProLooks.map[uid] = n; Announcer.announce("انحفظ") }
                    .onFailure { Announcer.announce("تعذّر الحفظ، حاول مرة ثانية") }
                busy = false
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("شكلي (للمشتركين)", color = Palette.goldSoft, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (!pro) { Text("إطار الصورة ولون الاسم للمشتركين في مجلسك برو.", color = Palette.textDim, fontSize = 13.sp); return@Column }
        Text("إطار الصورة", color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            (listOf<String?>(null) + ProLooks.FRAMES).forEach { f ->
                val open = f == null || frames?.contains(f) == true
                val name = f?.let { ProLooks.FRAME_NAMES[it] } ?: "بدون"
                val sel = look.f == f
                Column(
                    Modifier.alpha(if (open) 1f else 0.35f)
                        .then(if (sel) Modifier.border(2.dp, Palette.goldSoft, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable(enabled = open && !busy) { save(look.copy(f = f)) }.padding(4.dp)
                        .clearAndSetSemantics {
                            contentDescription = com.majlisk.app.i18n.tr(if (open) "إطار $name" else "إطار $name، مقفل")
                            role = Role.RadioButton; selected = sel
                            if (open) onClick { save(look.copy(f = f)); true }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Avatar(uid, username, 48.dp, frame = f ?: "")
                    Text(if (open) name else "$name 🔒", color = Palette.text, fontSize = 11.sp)
                }
            }
        }
        Text("الإطار تفتحه الميداليات: برونزية، فضية، ذهبية. والتاج لبطل بطولة.", color = Palette.textDim, fontSize = 12.sp)
        Text("لون الاسم", color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (0..7).forEach { c ->
                val sel = look.c == c
                val name = if (c == 0) "أبيض" else ProLooks.COLOR_NAMES[c - 1]
                Box(
                    Modifier.size(34.dp)
                        .then(if (sel) Modifier.border(2.dp, Palette.goldSoft, CircleShape).padding(4.dp) else Modifier)
                        .border(1.dp, Color(0x66000000), CircleShape).background(if (c == 0) Color.White else ProLooks.COLORS[c - 1], CircleShape)
                        .clickable(enabled = !busy) { save(look.copy(c = c)) }
                        .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("لون الاسم $name"); role = Role.RadioButton; selected = sel; onClick { save(look.copy(c = c)); true } },
                )
            }
        }
        Text("يطلع في الطاولة، والأصدقاء، والمتصدرين، وملفك.", color = Palette.textDim, fontSize = 12.sp)
    }
}

