package com.majlisk.app.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Tours
import com.majlisk.app.i18n.Text
import com.majlisk.app.model.TableView
import com.majlisk.app.model.objects
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PickLine
import com.majlisk.app.ui.SectionTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * غرفة انتظار البطولة الفورية: الفرق، واللي بدون شريك (تطلب منهم شراكة من هنا)، والمباراة الجاية.
 * الميكروفون للكل، والكتم الفردي من الضغط على الاسم
 */
@Composable
fun WaitRoom(v: TableView, uid: String) {
    val w = v.wait ?: return
    val bump by Tours.bump.collectAsState()
    var t by remember(w.id) { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(w.id, bump) { while (true) { runCatching { Tours.get(w.id) }.onSuccess { t = it }; delay(if (t?.optJSONObject("spec")?.optBoolean("instant") == false) 15_000 else 4_000) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    // البطولة خلصت: الغرفة تبقى دقيقة وترجع للشاشة الرئيسية
    val endsAt = remember(w.left) { w.left?.let { System.currentTimeMillis() + it } }
    val act: (String, Array<Pair<String, Any?>>, String?) -> Unit = { path, extra, done ->
        busy = true
        scope.launch {
            runCatching { Tours.act(path, w.id, *extra) }
                .onSuccess { r -> (if (r.optBoolean("team")) "صرتوا فريق" else done)?.let { Announcer.announce(it) } }
                .onFailure { Announcer.announce(Tours.error(it)) }
            busy = false
        }
    }
    Text("غرفة الانتظار", color = Palette.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { heading() })
    val tv = t ?: run { Note("جارٍ التحميل…"); return }
    val skew = remember(tv) { tv.optLong("now") - System.currentTimeMillis() }
    val nowS = now + skew
    // المتكلمين الحين (المايك مفتوح)
    val talking = v.voice.filter { it.mic && !it.muted }.map { it.uid }.toSet()
    val inVoice = v.voice.map { it.uid }.toSet()
    val mic = { u: String -> if (u in talking) " 🎙️" else if (u in inVoice) " 🔈" else "" }
    // المباراة الجاية (الطرفين معروفين)
    val names = tv.optJSONArray("entrants").objects().associate { it.optString("id") to it.optString("name") }
    val next = tv.optJSONArray("matches").objects()
        .filter { it.optString("st") in setOf("wait", "open") && !names[it.optString("ea")].isNullOrEmpty() && !names[it.optString("eb")].isNullOrEmpty() }
        .minByOrNull { it.optLong("at") }
    if (endsAt != null) {
        val s = ((endsAt - now) / 1000).coerceAtLeast(0)
        val champ = names[tv.optString("champId")].orEmpty()
        Column(Modifier.fillMaxWidth().background(Color(0xFFE8A317), RoundedCornerShape(14.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (champ.isEmpty()) "🏆 انتهت البطولة" else "🏆 البطل $champ", color = Color.Black, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("ترجع للشاشة الرئيسية بعد $s", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    } else if (next != null) {
        val s = ((next.optLong("at") - nowS) / 1000).coerceAtLeast(0)
        Column(Modifier.fillMaxWidth().background(Color(0xFFE8A317), RoundedCornerShape(14.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // المواعيد البعيدة: الوقت بدل عدّ الثواني
            Text(if (s >= 3600) "⚡ ${next.optString("label")}، ${Tours.whenText(next.optLong("at"))}" else if (s >= 60) "⚡ ${next.optString("label")} بعد ${s / 60}:${"%02d".format(java.util.Locale.US, s % 60)}" else if (s > 0) "⚡ ${next.optString("label")} بعد $s" else "⚡ ${next.optString("label")} الحين", color = Color.Black, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("${names[next.optString("ea")]} ضد ${names[next.optString("eb")]}", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
    val pk = tv.optJSONObject("pick")
    val open = pk?.optBoolean("open") == true
    val me = uid
    // الفرق
    val teams: List<Pair<List<String>, List<String>>> = if (pk != null) pk.optJSONArray("teams").objects().map { strs(it.optJSONArray("uids")) to strs(it.optJSONArray("names")) }
        else tv.optJSONArray("entrants").objects().filter { it.optJSONArray("uids")?.length() ?: 0 > 0 }.map { strs(it.optJSONArray("uids")) to strs(it.optJSONArray("names")) }
    val seats = tv.optJSONObject("spec")?.optInt("seats") ?: 0
    if (teams.isNotEmpty()) {
        SectionTitle(if (tv.optJSONObject("spec")?.optInt("teamSize") == 2) (if (seats > 0) "الفرق (${teams.size} من $seats)" else "الفرق (${teams.size})") else "المشاركين")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            teams.forEach { (us, ns) ->
                PickLine(us.firstOrNull { !it.startsWith("bot:") } ?: "", ns.joinToString(" و"), us.joinToString("، ") { u -> mic(u).trim() }.trim(' ', '،'), null) {}
            }
        }
    }
    if (pk == null) {
        // بالقرعة: اللي وافقوا لين تبدأ
        val ok = tv.optJSONArray("players").objects().filter { it.optString("st") == "a" }
        if (teams.isEmpty() && ok.isNotEmpty()) {
            SectionTitle("وافقوا (${ok.size})")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { ok.forEach { p -> PickLine(p.optString("uid"), p.optString("name"), "", null, mic = mic(p.optString("uid"))) { PlayerMenu.open.value = p.optString("uid") } } }
        }
        return
    }
    // بدون شريك: تطلب منه شراكة، أو ترد على طلبه
    val singles = pk.optJSONArray("singles").objects()
    val iAmSingle = singles.any { it.optString("uid") == me }
    val out = tv.optJSONObject("partnerOut")?.optString("uid")
    val incoming = tv.optJSONArray("partnerIn").objects().map { it.optString("uid") }.toSet()
    val refused = strs(pk.optJSONArray("refusedMe")).toSet()
    if (singles.isNotEmpty()) {
        SectionTitle("بدون شريك")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            singles.forEach { p ->
                val u = p.optString("uid"); val n = p.optString("name")
                val sub = when {
                    u == me && out != null -> "أرسلت طلب لـ${p.optString("out")}"
                    p.optString("out").let { it.isNotEmpty() && it != "null" } -> "أرسل طلب لـ${p.optString("out")}"
                    else -> ""
                }
                when {
                    !open || u == me || !iAmSingle -> PickLine(u, n, sub, if (u == me && out != null && open) "إلغاء" else null, !busy, mic = mic(u)) { act("pick-cancel", emptyArray(), "ألغيت الطلب") }
                    u in incoming -> PickLine(u, n, "طلبك شريك 👋", "موافق", !busy, second = "رفض" to { act("pick-answer", arrayOf("from" to u, "ok" to false), "رفضت") }, mic = mic(u)) {
                        act("pick-answer", arrayOf("from" to u, "ok" to true), "صرتوا فريق")
                    }
                    u == out -> PickLine(u, n, "بانتظار رده", "إلغاء", !busy, mic = mic(u)) { act("pick-cancel", emptyArray(), "ألغيت الطلب") }
                    out != null || u in refused -> PickLine(u, n, if (u in refused) "رفض طلبك" else sub, null, mic = mic(u))
                    else -> PickLine(u, n, sub, "طلب شراكة", !busy, mic = mic(u)) { act("pick", arrayOf("to" to u), "وصل الطلب لـ$n") }
                }
            }
        }
    }
    val waiting = pk.optJSONArray("waiting").objects().map { it.optString("name") }
    if (open) {
        val s = ((pk.optLong("fillAt") - nowS) / 1000).coerceAtLeast(0)
        Note("${if (waiting.isNotEmpty()) "ما ردوا: ${waiting.joinToString("، ")} · " else ""}القرعة بعد ${s / 60}:${"%02d".format(s % 60)}")
    }
}

private fun strs(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
