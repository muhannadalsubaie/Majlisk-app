package com.majlisk.app.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.SmallButton
import org.json.JSONObject

/** حجر في حركة السبعة: صاحبه ورقمه */
private data class SevenMarble(val owner: Int, val index: Int)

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
    fun others(a: SevenMarble, n: Int) = if (n == 7) emptyList() else marbles.filter { it != a && find(a, n, it) != null }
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

private class SevenItem(val text: String, val spoken: String, val go: () -> Unit)

/**
 * رقم 7 في الجاكارو: أزرار فوق أوراقك على طول بمكان ثابت (عائمة، ما تحرك الشاشة):
 * تختار الحجر، ثم كم يمشي، والباقي للحجر الثاني (لو حجر واحد يكمل يمشي تلقائي، ولو أكثر تختاره)
 */
@Composable
fun JackarooSeven(j: JackarooView, h: JackarooHandCard, play: (JSONObject) -> Unit, close: () -> Unit) {
    val plan = remember(h.moves) { SevenPlan(h.moves) }
    var first by remember { mutableStateOf<SevenMarble?>(null) }
    var n by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    val name = { m: SevenMarble -> "حجر ${m.index + 1}" }
    val at = { m: SevenMarble -> j.marbles.getOrNull(m.owner)?.getOrNull(m.index) }
    val shown = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)} (الأمان ${x.pos + 1})" else "${name(m)} (${x.pos})" } }
    val spoken = { m: SevenMarble -> at(m).let { x -> if (x == null) name(m) else if (x.zone == "safe") "${name(m)}، في الأمان ${x.pos + 1}" else "${name(m)}، في الخانة ${x.pos}" } }
    val back = { if (n != null) n = null else if (first != null) first = null else close() }
    androidx.activity.compose.BackHandler { back() }
    val a = first
    val k = n
    val items = when {
        a != null && k != null -> plan.others(a, k).map { b ->
            val m = plan.find(a, k, b)
            SevenItem(shown(b), "${spoken(b)}، يمشي ${7 - k} ويوصل ${plan.landing(m, b)}") { if (m != null) play(m.move) }
        }
        a != null -> plan.steps(a).map { s ->
            val o = plan.others(a, s)
            val m = plan.find(a, s, o.firstOrNull())
            val rest = if (s == 7) "" else if (o.size == 1) "، والباقي ${7 - s} لـ${name(o[0])}" else "، والباقي ${7 - s} لحجر ثاني تختاره"
            SevenItem("حرك $s", "حرك $s، يوصل ${plan.landing(m, a)}$rest") { if (s == 7 || o.size == 1) { if (m != null) play(m.move) } else n = s }
        }
        else -> plan.marbles.map { b -> SevenItem(shown(b), spoken(b)) { first = b } }
    }
    // المؤشر لأول خيار مع كل خطوة
    LaunchedEffect(a, k) { kotlinx.coroutines.delay(150); runCatching { focus.requestFocus() } }
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.padding(horizontal = 8.dp).widthIn(max = 420.dp).fillMaxWidth().background(Color(0xF50B1A14), shape).border(1.5.dp, Palette.gold, shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("رجوع", { back() }, compact = true)
            Text(if (a == null) "اختر الحجر" else if (k == null) "${shown(a)}: كم يمشي؟" else "اختر الحجر اللي يمشي ${7 - k}", color = Palette.goldSoft, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { heading() })
        }
        val cols = if (a != null && k == null) 4 else 2
        Column(Modifier.height(110.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.chunked(cols).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { c, x ->
                        com.majlisk.app.ui.RaisedButton(x.text, x.go, Modifier.weight(1f).then(if (r == 0 && c == 0) Modifier.focusRequester(focus) else Modifier), description = x.spoken,
                            minHeight = 48.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 8.dp), fontSize = 15.sp, maxLines = 1)
                    }
                    repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}
