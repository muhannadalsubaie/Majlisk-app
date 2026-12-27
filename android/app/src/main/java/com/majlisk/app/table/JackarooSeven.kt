package com.majlisk.app.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.i18n.Text
import com.majlisk.app.model.JackarooMove
import com.majlisk.app.model.JackarooView

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.draw.alpha
import com.majlisk.app.model.SevenRest
import kotlinx.coroutines.delay
import com.majlisk.app.ui.Palette
import org.json.JSONObject

/** حجر في حركة السبعة: صاحبه ورقمه */
data class SevenMarble(val owner: Int, val index: Int)

/** خيارات السبعة من حركات الخادم: الحجر، ثم كم يمشي، ثم الحجر الثاني */
private class SevenPlan(moves: List<JackarooMove>) {
    private val all = moves.map { m ->
        val ref = { o: JSONObject -> SevenMarble(o.optInt("owner"), o.optInt("index")) }
        val parts = m.move.optJSONArray("parts")
        m to if (parts != null) (0 until parts.length()).map { parts.getJSONObject(it).let { p -> ref(p.getJSONObject("marble")) to p.optInt("steps") } }
        else listOfNotNull(m.move.optJSONObject("marble")?.let { ref(it) to m.move.optInt("steps") })
    }
    val marbles = all.flatMap { a -> a.second.map { it.first } }.distinct().sortedWith(compareBy({ it.owner }, { it.index }))
    /** كم يقدر يمشي هالحجر */
    fun steps(a: SevenMarble) = all.flatMap { m -> m.second.filter { it.first == a }.map { it.second } }.distinct().sorted()
    /** الأحجار اللي تكمل الباقي */
    fun others(a: SevenMarble, n: Int): List<SevenMarble> {
        val list = if (n == 7) emptyList() else marbles.filter { it != a && find(a, n, it) != null }
        return list.filter { aFirst(find(a, n, it), a) }.ifEmpty { list }
    }
    /** هالحجر هو اللي يمشي أول في الحركة */
    fun aFirst(m: JackarooMove?, a: SevenMarble) = all.firstOrNull { it.first === m }?.second?.firstOrNull()?.first == a
    /** الحجر اللي اخترته يمشي أول (ولو ما ينفع إلا بالعكس نلعبها بالعكس) */
    fun find(a: SevenMarble, n: Int, b: SevenMarble?): JackarooMove? {
        if (b == null) return all.firstOrNull { it.second == listOf(a to n) }?.first
        val hit = all.filter { m -> m.second.size == 2 && (a to n) in m.second && m.second.any { it.first == b } }
        return (hit.firstOrNull { it.second[0].first == a } ?: hit.firstOrNull())?.first
    }
    /** وين يوصل الحجر (من نص الخادم: «حجرك من 24 إلى 26 يتقدم 2، و…») */
    fun landing(m: JackarooMove?, a: SevenMarble): String {
        val i = all.firstOrNull { it.first === m }?.second?.indexOfFirst { it.first == a } ?: return ""
        return m!!.text.split("، و").getOrNull(i)?.substringAfter(" إلى ", "")?.substringBefore(" يتقدم")?.trim('،', ' ').orEmpty()
    }
}

/** الحركة تاكل حجر من أحجارك: يعرف قبل ما يضغط */
private fun own(m: JackarooMove?) = if (m?.eatsOwn == true) "، ويرجع حجر من أحجارك للبيت" else ""

/** زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته */
private class SevenItem(val text: String, val spoken: String, val place: String = "", /** ما ينضغط */ val off: Boolean = false, val on: Boolean = false, val big: Boolean = false, val go: () -> Unit = {})

/**
 * السبعة على الأرض (للكل): أزرار الأحجار في لوحة الأزرار تحت أوراقك بمكان ثابت.
 * تضغط حجر فتطلع فوقه قائمة صغيرة من 1 إلى 7، تختار فتتسكر ويمشي عند الكل على طول، والأحجار تبقى قدامك:
 * اللي تضغطه بعده يمشي الباقي (واللي مشى ما ينضغط). ولو ما فيه إلا حجر واحد يكمل، يمشي لحاله
 */
@Composable
fun JackarooSeven(j: JackarooView, k: SevenRest, /** للصور: قائمة أول حجر مفتوحة */ open: Boolean = false, /** قائمة الأرقام مفتوحة (فوق أوراقك) */ listOpen: (Boolean) -> Unit = {}, /** الحركة، وهل خلص اللي عليك */ play: (JSONObject, Boolean) -> Unit) {
    val plan = remember(k.options) { SevenPlan(k.options) }
    val moved = k.moved?.let { SevenMarble(it.first, it.second) }
    // نفس الأزرار ومكانها قبل وبعد ما يمشي الأول
    var row by remember { mutableStateOf(emptyList<SevenMarble>()) }
    val marbles = (row + plan.marbles + listOfNotNull(moved)).distinct().sortedWith(compareBy({ it.owner }, { it.index }))
    LaunchedEffect(marbles) { row = marbles }
    var first by remember { mutableStateOf(if (open) plan.marbles.firstOrNull() else null) }
    val a = first?.takeIf { moved == null && it in plan.marbles }
    LaunchedEffect(a != null) { listOpen(a != null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { listOpen(false) } }
    var sent by remember(j.moveSig, moved) { mutableStateOf(false) }
    // انرسلت وما وصل رد (النت): ترجع الأزرار تشتغل
    LaunchedEffect(sent) { if (sent) { delay(3000); sent = false } }
    val focus = remember { FocusRequester() }
    val name = { m: SevenMarble -> "حجر ${m.index + 1}" }
    val at = { m: SevenMarble -> j.marbles.getOrNull(m.owner)?.getOrNull(m.index) }
    val shown = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)} (الأمان ${x.pos + 1})" else "${name(m)} (${x.pos})" } }
    val spoken = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)}، في الأمان ${x.pos + 1}" else "${name(m)}، في الخانة ${x.pos}" } }
    val place = { m: SevenMarble -> at(m).let { x -> if (x == null) "" else if (x.zone == "safe") "الأمان ${x.pos + 1}" else "${x.pos}" } }
    val send = { m: JSONObject, done: Boolean -> if (!sent) { sent = true; first = null; play(m, done) } }
    val numbers = if (a == null) emptyList() else { val can = plan.steps(a); (1..7).map { s ->
        val o = plan.others(a, s)
        val m = plan.find(a, s, o.firstOrNull())
        if (s !in can || m == null) SevenItem("$s", "$s", off = true)
        else {
            val tail = if (s == 7) "" else if (o.size == 1) "، والباقي ${7 - s} لـ${name(o[0])}" else "، والباقي ${7 - s} لحجر ثاني تختاره"
            SevenItem("$s", "حرك $s، يوصل ${plan.landing(m, a)}$tail${own(m)}") {
                // (نادر: ما ينفع إلا الثاني يمشي قبله، فتنرسل كاملة بترتيبها)
                if (s == 7 || !plan.aFirst(m, a)) send(m.move, true)
                else send(JSONObject().put("kind", "forward").put("marble", JSONObject().put("owner", a.owner).put("index", a.index)).put("steps", s), o.size == 1)
            }
        }
    } }
    val keys = marbles.map { b ->
        when {
            b == moved -> SevenItem(name(b), "${spoken(b)}، مشى", place(b), off = true)
            b !in plan.marbles -> SevenItem(name(b), spoken(b), place(b), off = true)
            moved == null -> SevenItem(name(b), spoken(b), place(b), on = b == a) { first = b }
            else -> { val m = plan.find(b, k.left, null); SevenItem(name(b), "${spoken(b)}، يمشي ${k.left} ويوصل ${plan.landing(m, b)}${own(m)}", place(b)) { if (m != null) send(m.move, true) } }
        }
    }
    // المؤشر لأول خيار مع كل خطوة
    LaunchedEffect(a, moved) { delay(150); runCatching { focus.requestFocus() } }
    val shape = RoundedCornerShape(12.dp)
    val row7 = @Composable { items: List<SevenItem>, focused: Boolean ->
        val focusAt = if (focused) items.indexOfFirst { !it.off } else -1
        Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().height(43.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, x -> SevenKey(x, Modifier.weight(1f).then(if (i == focusAt) Modifier.focusRequester(focus) else Modifier)) }
        }
    }
    Box(contentAlignment = Alignment.TopCenter) {
        row7(keys, a == null)
        // الأرقام فوق اللوحة على طول (فوق أوراقك لين تختار)، وما تحرك شي
        if (a != null) Column(
            Modifier.layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)); layout(p.width, 0) { p.place(0, -p.height - 16.dp.roundToPx()) } }
                .widthIn(max = 460.dp).fillMaxWidth().background(Color(0xF50B1A14), shape).border(1.5.dp, Palette.gold, shape).padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text("${shown(a)}: كم يمشي؟", color = Palette.goldSoft, fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
            row7(numbers, true)
        }
    }
}

@Composable
private fun SevenKey(x: SevenItem, modifier: Modifier) {
    val shape = RoundedCornerShape(9.dp)
    val ink = if (x.on) Palette.text else Palette.green900
    Column(
        modifier.fillMaxHeight().background(if (x.on) Palette.green700 else Palette.gold, shape).border(1.dp, if (x.on) Palette.gold else Palette.goldSoft, shape)
            .alpha(if (x.off) 0.4f else 1f)
            .clickable(enabled = !x.off, role = Role.Button, onClick = x.go)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(x.spoken); role = Role.Button; if (x.off) disabled() else onClick { x.go(); true } }
            .padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        KeyText(x.text, ink, if (x.place.isEmpty()) 18f else 13f, 18.sp, FontWeight.Bold)
        if (x.place.isNotEmpty()) KeyText(x.place, ink, if (x.big) 16f else 13f, if (x.big) 19.sp else 16.sp, FontWeight.ExtraBold)
    }
}

/** سطر داخل الزر: يصغر لين يكفي عرضه */
@Composable
private fun KeyText(text: String, ink: Color, size: Float, line: androidx.compose.ui.unit.TextUnit, weight: FontWeight) {
    val m = androidx.compose.ui.text.rememberTextMeasurer()
    val d = androidx.compose.ui.platform.LocalDensity.current
    val base = androidx.compose.material3.LocalTextStyle.current
    androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        // نقيس الكلام كامل ونصغره بقد عرض الزر على طول (بهامش بسيط)
        val room = constraints.maxWidth
        val fit = remember(text, size, room, d, base) {
            val w = m.measure(com.majlisk.app.i18n.tr(text), base.copy(fontSize = size.sp, fontWeight = weight), softWrap = false, maxLines = 1, density = d).size.width
            if (w <= room) size else (size * room / w * 0.96f).coerceAtLeast(7f)
        }
        Text(text, color = ink, fontSize = fit.sp, lineHeight = line, fontWeight = weight, maxLines = 1, softWrap = false)
    }
}

/** كلام الزر المختصر (سطرين) من حركة الخادم: الحجر ورقم خانته. ولو نفس الحجر له حركتين (الأكة ١ أو ١١) ينكتب معه كم يمشي. الجملة الكاملة تبقى لقارئ الشاشة */
internal fun JackarooMove.brief(all: List<JackarooMove>): Pair<String, String> {
    // ترجّع حجر من أحجارك للبيت: علامة تنبيه
    val warn = if (eatsOwn) "⚠️ " else ""
    val path = Regex("^(حجر.*) من (الأمان [0-9]+|البيت|[0-9]+) إلى (الأمان [0-9]+|البيت|[0-9]+)(،.*)?$").find(text)
    val short = { p: String -> p.replace("الأمان", if (com.majlisk.app.i18n.I18n.rtl) "أمان" else "★") }
    return when (move.optString("kind")) {
        "discardNext" -> "ورقة" to "${move.optInt("index") + 1}"
        "skipNext" -> "يحرق" to text.substringBefore(" يحرق ورقة")
        "out" -> Regex("^إنزال (حجر.*?) إلى").find(text)?.groupValues?.get(1).let { "نزّل" to if (it == null || it == "حجرك") "حجر" else it }
        "swap" -> Regex("^تبديل حجرك اللي في (.+?) مع حجر (.+) اللي في (.+?)$").find(text)?.groupValues?.let { "مع ${it[2]}" to "${short(it[1])} ⇄ ${short(it[3])}" } ?: (text to "")
        else -> path?.groupValues?.let { 
            val twice = all.count { o -> o.move.optJSONObject("marble")?.toString() == move.optJSONObject("marble")?.toString() && o.move.optString("kind") != "out" } > 1
            "$warn${it[1]}${if (twice) " +${move.optInt("steps")}" else ""}" to short(it[2])
         } ?: (text to "")
    }
}

/** اختيار الحركة في لوحة الأزرار: كل الأزرار قدامك بدون سحب، تتقاسم العرض */
@Composable
internal fun JackarooMoves(title: String, moves: List<JackarooMove>, play: (JackarooMove) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(title, moves.size) { if (com.majlisk.app.a11y.Announcer.readerOn) { com.majlisk.app.a11y.Announcer.announceNow(title); delay(150); runCatching { focus.requestFocus() } } }
    Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().height(43.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        moves.forEachIndexed { i, m ->
            val b = m.brief(moves)
            SevenKey(SevenItem(b.first, m.text, b.second, big = true) { play(m) }, Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(focus) else Modifier))
        }
    }
}
