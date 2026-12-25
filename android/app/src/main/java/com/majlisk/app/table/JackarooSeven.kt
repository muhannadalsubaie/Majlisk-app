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
import com.majlisk.app.model.JackarooHandCard
import com.majlisk.app.model.JackarooMove
import com.majlisk.app.model.JackarooView
import com.majlisk.app.model.Marble
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Sounds
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.majlisk.app.ui.Palette
import org.json.JSONObject

/** حجر السبعة الأول: مشى على شاشتك (sig: آخر حركة وقتها، توصل حركة جديدة فيروح) */
data class SevenWalk(val sig: String, val marble: SevenMarble, val to: Marble)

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

/** زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته */
private class SevenItem(val text: String, val spoken: String, val place: String = "", val go: () -> Unit)

/**
 * رقم 7 في الجاكارو: أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
 * تختار الحجر، ثم كم يمشي، والباقي للحجر الثاني (لو حجر واحد يكمل يمشي تلقائي، ولو أكثر تختاره)
 */
@Composable
fun JackarooSeven(j: JackarooView, h: JackarooHandCard, /** الحجر الأول مشى (وين صار): يبان على اللوحة على طول، والثاني يمشي بعده */ step: (SevenMarble, Marble) -> Unit, play: (JSONObject) -> Unit, close: () -> Unit) {
    val plan = remember(h.moves) { SevenPlan(h.moves) }
    var first by remember { mutableStateOf<SevenMarble?>(null) }
    var n by remember { mutableStateOf<Int?>(null) }
    // متى يخلص مشي الأول (null: ما مشى)
    var walked by remember { mutableStateOf<Long?>(null) }
    var sent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val name = { m: SevenMarble -> "حجر ${m.index + 1}" }
    val at = { m: SevenMarble -> j.marbles.getOrNull(m.owner)?.getOrNull(m.index) }
    val shown = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)} (الأمان ${x.pos + 1})" else "${name(m)} (${x.pos})" } }
    val spoken = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)}، في الأمان ${x.pos + 1}" else "${name(m)}، في الخانة ${x.pos}" } }
    // الثاني يمشي بعد ما يخلص الأول
    val finish = { m: JackarooMove? ->
        if (m != null && !sent) {
            sent = true
            scope.launch { delay(((walked ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0L)); play(m.move) }
        }
    }
    // اخترت الحجر وعدده: يمشي على طول، ولو ما فيه إلا حجر ثاني واحد يمشي بالباقي بعده لحاله
    val choose = { a: SevenMarble, k: Int ->
        val o = plan.others(a, k)
        val m = plan.find(a, k, o.firstOrNull())
        if (m != null && !sent) {
            if (k == 7) { sent = true; play(m.move) }
            else {
                if (plan.aFirst(m, a)) {
                    val to = plan.landing(m, a); val num = to.filter { it.isDigit() }.toIntOrNull() ?: 0
                    step(a, if ("الأمان" in to) Marble("safe", num - 1) else Marble("track", num))
                    Sounds.jackarooSeven(k)
                    walked = System.currentTimeMillis() + (k * Sounds.STEP_GAP * 1000).toLong() + 300
                }
                if (o.size == 1) finish(m) else {
                    n = k
                    if (walked != null) scope.launch { delay(600); Announcer.announce("${name(a)} وصل ${plan.landing(m, a)}") }
                }
            }
        }
    }
    val place = { m: SevenMarble -> at(m).let { x -> if (x == null) "" else if (x.zone == "safe") "الأمان ${x.pos + 1}" else "${x.pos}" } }
    val back = { if (walked != null) Unit else if (n != null) n = null else if (first != null) first = null else close() }
    androidx.activity.compose.BackHandler { back() }
    val a = first
    val k = n
    val items = when {
        a != null && k != null -> plan.others(a, k).map { b ->
            val m = plan.find(a, k, b)
            SevenItem(name(b), "${spoken(b)}، يمشي ${7 - k} ويوصل ${plan.landing(m, b)}", place(b)) { finish(m) }
        }
        a != null -> plan.steps(a).map { s ->
            val o = plan.others(a, s)
            val m = plan.find(a, s, o.firstOrNull())
            val rest = if (s == 7) "" else if (o.size == 1) "، والباقي ${7 - s} لـ${name(o[0])}" else "، والباقي ${7 - s} لحجر ثاني تختاره"
            SevenItem("$s", "حرك $s، يوصل ${plan.landing(m, a)}$rest") { choose(a, s) }
        }
        else -> plan.marbles.map { b -> SevenItem(name(b), spoken(b), place(b)) { first = b } }
    }
    // المؤشر لأول خيار مع كل خطوة
    LaunchedEffect(a, k) { delay(150); runCatching { focus.requestFocus() } }
    // شريط مستطيل نحيف: سطر صغير، وتحته كل الأزرار في صف واحد (يكفي 4 أحجار، أو 7 أرقام)
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.padding(horizontal = 6.dp).widthIn(max = 420.dp).fillMaxWidth().background(Color(0xF50B1A14), shape).border(1.5.dp, Palette.gold, shape).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(if (a == null) "اختر الحجر" else if (k == null) "${shown(a)}: كم يمشي؟" else "اختر الحجر اللي يمشي ${7 - k}", color = Palette.goldSoft, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
        Row(Modifier.height(42.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, x -> SevenKey(x, Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(focus) else Modifier)) }
            // مشى الأول: ما فيه رجوع (ومكان الزر محجوز)
            if (walked == null) SevenKey(SevenItem("رجوع", "رجوع") { back() }, Modifier.width(50.dp), dark = true) else Box(Modifier.width(50.dp))
        }
    }
}

@Composable
private fun SevenKey(x: SevenItem, modifier: Modifier, dark: Boolean = false) {
    val shape = RoundedCornerShape(9.dp)
    val ink = if (dark) Palette.text else Palette.green900
    Column(
        modifier.fillMaxHeight().background(if (dark) Palette.green700 else Palette.gold, shape).border(1.dp, if (dark) Palette.gold else Palette.goldSoft, shape)
            .clickable(role = Role.Button, onClick = x.go).clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(x.spoken); role = Role.Button; onClick { x.go(); true } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(x.text, color = ink, fontSize = if (x.place.isEmpty() && !dark) 18.sp else 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        if (x.place.isNotEmpty()) Text(x.place, color = ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}
