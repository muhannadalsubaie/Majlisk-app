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

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.draw.alpha
import com.majlisk.app.model.JackarooCard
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

/** زر: السطر الأول (حجر 1، أو الرقم)، وتحته رقم خانته */
private class SevenItem(val text: String, val spoken: String, val place: String = "", /** ما ينضغط (الحجر اللي مشى) */ val off: Boolean = false, val go: () -> Unit)

/**
 * رقم 7 في الجاكارو (للكل): أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
 * تختار الحجر، ثم كم يمشي، فيمشي عند الكل على طول. والباقي للحجر الثاني: لو واحد بس يمشي لحاله بعده،
 * ولو أكثر تبقى الأزرار وتختاره (اللي مشى ما ينضغط)
 */
@Composable
fun JackarooSeven(j: JackarooView, /** ورقة السبعة (null: انلعبت ومشى الأول) */ h: JackarooHandCard?, /** الحركة، والورقة، وهل خلص اللي عليك */ play: (JSONObject, JackarooCard, Boolean) -> Unit, close: () -> Unit) {
    val rest = j.seven
    val plan = remember(h?.moves) { SevenPlan(h?.moves.orEmpty()) }
    var first by remember { mutableStateOf<SevenMarble?>(null) }
    var sent by remember(j.moveSig, rest != null) { mutableStateOf(false) }
    // انرسلت وما وصل رد (النت): ترجع الأزرار تشتغل
    LaunchedEffect(sent) { if (sent) { delay(3000); sent = false } }
    val focus = remember { FocusRequester() }
    val name = { m: SevenMarble -> "حجر ${m.index + 1}" }
    val at = { m: SevenMarble -> j.marbles.getOrNull(m.owner)?.getOrNull(m.index) }
    val shown = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)} (الأمان ${x.pos + 1})" else "${name(m)} (${x.pos})" } }
    val spoken = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)}، في الأمان ${x.pos + 1}" else "${name(m)}، في الخانة ${x.pos}" } }
    val send = { m: JSONObject, c: JackarooCard, done: Boolean -> if (!sent) { sent = true; play(m, c, done) } }
    // اخترت الحجر وعدده: يمشي عند الكل، والباقي للثاني
    val choose = { a: SevenMarble, k: Int ->
        val o = plan.others(a, k)
        val m = plan.find(a, k, o.firstOrNull())
        if (m != null && h != null) {
            // (نادر: ما ينفع إلا الثاني يمشي قبله، فتنرسل كاملة بترتيبها)
            if (k == 7 || !plan.aFirst(m, a)) send(m.move, h.card, true)
            else send(JSONObject().put("kind", "forward").put("marble", JSONObject().put("owner", a.owner).put("index", a.index)).put("steps", k), h.card, o.size == 1)
        }
    }
    val place = { m: SevenMarble -> at(m).let { x -> if (x == null) "" else if (x.zone == "safe") "الأمان ${x.pos + 1}" else "${x.pos}" } }
    val back = { if (rest != null || sent) Unit else if (first != null) first = null else close() }
    androidx.activity.compose.BackHandler(rest == null) { back() }
    val a = first
    val items = when {
        rest != null -> {
            val left = SevenPlan(rest.options)
            val moved = SevenMarble(rest.movedOwner, rest.moved)
            (left.marbles + moved).sortedWith(compareBy({ it.owner }, { it.index })).map { b ->
                if (b == moved) SevenItem(name(b), "${spoken(b)}، مشى", place(b), off = true) { }
                else { val m = left.find(b, rest.left, null); SevenItem(name(b), "${spoken(b)}، يمشي ${rest.left} ويوصل ${left.landing(m, b)}", place(b)) { if (m != null) send(m.move, JackarooCard("7", sevenSuit(j)), true) } }
            }
        }
        a != null -> plan.steps(a).map { s ->
            val o = plan.others(a, s)
            val m = plan.find(a, s, o.firstOrNull())
            val tail = if (s == 7) "" else if (o.size == 1) "، والباقي ${7 - s} لـ${name(o[0])}" else "، والباقي ${7 - s} لحجر ثاني تختاره"
            SevenItem("$s", "حرك $s، يوصل ${plan.landing(m, a)}$tail") { choose(a, s) }
        }
        else -> plan.marbles.map { b -> SevenItem(name(b), spoken(b), place(b)) { first = b } }
    }
    val focusAt = items.indexOfFirst { !it.off }
    // المؤشر لأول خيار مع كل خطوة
    LaunchedEffect(a, rest != null) { delay(150); runCatching { focus.requestFocus() } }
    // شريط مستطيل نحيف: سطر صغير، وتحته كل الأزرار في صف واحد (يكفي 4 أحجار، أو 7 أرقام)
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.padding(horizontal = 6.dp).widthIn(max = 420.dp).fillMaxWidth().background(Color(0xF50B1A14), shape).border(1.5.dp, Palette.gold, shape).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(if (rest != null) "اختر الحجر اللي يمشي ${rest.left}" else if (a == null) "اختر الحجر" else "${shown(a)}: كم يمشي؟", color = Palette.goldSoft, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { heading() })
        Row(Modifier.height(42.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, x -> SevenKey(x, Modifier.weight(1f).then(if (i == focusAt) Modifier.focusRequester(focus) else Modifier)) }
            // مشى الأول: ما فيه رجوع (ومكان الزر محجوز)
            if (rest == null) SevenKey(SevenItem("رجوع", "رجوع") { back() }, Modifier.width(50.dp), dark = true) else Box(Modifier.width(50.dp))
        }
    }
}

/** زات السبعة اللي على الأرض (الورقة آخر وحدة نزلت) */
private fun sevenSuit(j: JackarooView) = j.pile.lastOrNull()?.suit.orEmpty()

@Composable
private fun SevenKey(x: SevenItem, modifier: Modifier, dark: Boolean = false) {
    val shape = RoundedCornerShape(9.dp)
    val ink = if (dark) Palette.text else Palette.green900
    Column(
        modifier.fillMaxHeight().background(if (dark) Palette.green700 else Palette.gold, shape).border(1.dp, if (dark) Palette.gold else Palette.goldSoft, shape)
            .alpha(if (x.off) 0.4f else 1f)
            .clickable(enabled = !x.off, role = Role.Button, onClick = x.go)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(x.spoken); role = Role.Button; if (x.off) disabled() else onClick { x.go(); true } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(x.text, color = ink, fontSize = if (x.place.isEmpty() && !dark) 18.sp else 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        if (x.place.isNotEmpty()) Text(x.place, color = ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}
