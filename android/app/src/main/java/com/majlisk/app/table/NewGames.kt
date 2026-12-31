package com.majlisk.app.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.Look
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.CardFace
import com.majlisk.app.model.CardsBoardInfo
import com.majlisk.app.model.CardsView
import com.majlisk.app.model.FarkleDice
import com.majlisk.app.model.LonoFace
import com.majlisk.app.model.TableView
import com.majlisk.app.ui.Palette
import kotlinx.coroutines.delay
import kotlin.random.Random

/** الألعاب الجديدة اللي طاولتها عريضة واللاعبين في مربعات فوق (99 بنمطيها، فاركل، سكوبا) */
val WIDE_GAMES = setOf("n99", "farkle", "scopa")

/** ورقة لونو من وجه الخادم: اللون وقيمتها بأسماء الرسم */
fun lonoColorOf(c: String) = when (c) { "R" -> LonoColor.Red; "Y" -> LonoColor.Yellow; "G" -> LonoColor.Green; "B" -> LonoColor.Blue; else -> LonoColor.Wild }
fun lonoValueOf(v: String) = when (v) { "rev" -> "reverse"; "d2" -> "draw2"; "w4" -> "wild4"; else -> v }

@Composable
fun LonoFaceCard(f: LonoFace, w: Dp, dim: Boolean = false, selected: Boolean = false, modifier: Modifier = Modifier) =
    // الرسم بس: اسم الورقة يقوله اللي فوقها (الورقة في اليد أو الأرض)، وإلا ينقرأ مرتين
    Box(modifier.clearAndSetSemantics { }) { LonoCard(lonoColorOf(f.c), lonoValueOf(f.v), w, disabled = dim, highlighted = selected) }

private val BOX = Color(0xFF173D2C)

/**
 * مربعات اللاعبين فوق الطاولة (مثل الكنكان): اسمه، وملاحظته (أرواح، دخل، مأكول)، ونقاطه.
 * سكوبا فرق: كل شريكين داخل مربع الفريق، وتحتهم نقاط الفريق.
 */
@Composable
fun NewGamePlayers(v: TableView, c: CardsView) {
    val seats = c.seats
    // عدد الفرق (٢ أو ٣)، والشريكين بينهم عدد الفرق في ترتيب المقاعد
    val sides = c.scores.size
    val teams = sides in 2..3 && seats.size == sides * 2
    val perSeat = c.scores.size == seats.size
    val big = seats.size <= 4
    val gold = Palette.gold
    val fmt = { x: Int -> if (c.game == "n99" && (c.board?.total?.lives ?: 0) > 0) "❤ $x" else "$x" }
    // سكوبا: عدد السكوبات لكل جهة (فردي: لكل لاعب، فرق: للفريق)
    val scopaOf = { i: Int -> if (c.game == "scopa") c.board?.taken?.getOrNull(if (teams) i % sides else i)?.scopas else null }
    val box: @Composable (com.majlisk.app.model.CardsSeat, Int?, Modifier) -> Unit = { s, score, mod ->
        val sc = if (teams) null else scopaOf(seats.indexOf(s))
        val me = s.seat == v.mySeat
        val target = v.seatUids.getOrNull(s.seat)
        val human = !me && target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
        val name = if (me) "أنت" else s.name
        val countText = if (c.game == "farkle") "" else "${s.count} ${if (s.count == 1) "ورقة" else "أوراق"}، "
        Column(
            mod.background(BOX, RoundedCornerShape(12.dp))
                .then(if (s.turn) Modifier.border(2.dp, gold, RoundedCornerShape(12.dp)) else Modifier)
                .then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
                .clearAndSetSemantics {
                    contentDescription = tr("$name${lvlSay(v, s.seat)}، $countText${if (s.note.isNotEmpty()) "${s.note}، " else ""}${sc?.let { "سكوبا $it، " } ?: ""}${score?.let { if (c.game == "n99" && (c.board?.total?.lives ?: 0) > 0) "الأرواح $it" else "النقاط $it" } ?: ""}${if (s.turn) "، عليه الدور" else ""}")
                    if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
                }
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (s.turn) "⏱ $name" else name, color = if (s.turn) gold else Palette.text, fontSize = if (big) 14.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = listOfNotNull(if (c.game == "farkle") null else "🂠 ${s.count}", s.note.takeIf { it.isNotEmpty() }, sc?.let { "سكوبا $it" }).joinToString(" · ")
            FitText(info.ifEmpty { " " }, if (big) 11f else 10f, Palette.textDim)
            if (score != null) Text(fmt(score), color = gold, fontSize = if (big) 18.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (teams && big) 8.dp else 5.dp)) {
        if (teams) (0 until sides).forEach { t ->
            val pair = seats.filterIndexed { i, _ -> i % sides == t }
            val turn = pair.any { it.turn }
            Column(
                Modifier.weight(1f).background(Color(0xFF12301F), RoundedCornerShape(16.dp))
                    .border(if (turn) 2.dp else 1.dp, if (turn) gold else Color(0xFF2C5A40), RoundedCornerShape(16.dp)).padding(if (big) 6.dp else 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // ثلاث فرق: الشريكين فوق بعض (عشان الأسماء تبان)
                if (big) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) { pair.forEach { box(it, null, Modifier.weight(1f)) } }
                else pair.forEach { box(it, null, Modifier.fillMaxWidth()) }
                val (tn, tv) = c.scores[t]
                val tsc = scopaOf(t)
                Text(if (tsc != null) "$tv · سكوبا $tsc" else "$tv", color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = tr("$tn $tv${tsc?.let { "، سكوبا $it" } ?: ""}") })
            }
        } else seats.forEachIndexed { i, s -> box(s, if (perSeat) c.scores.getOrNull(i)?.second else null, Modifier.weight(1f)) }
    }
    // سكوبا: كم باقي في الدك
    if (c.game == "scopa") c.board?.stock?.let { st ->
        Text("الدك: ${st.count} ${if (st.count in 3..10) "أوراق" else "ورقة"}", color = Palette.goldSoft, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** الطاولة العريضة (بعرض الشاشة) للألعاب الجديدة: كل لعبة ومحتواها */
@Composable
fun WideTable(v: TableView, c: CardsView, center: List<Pair<Int, CardFace>>, press: (String) -> Unit, modifier: Modifier = Modifier) {
    val b = c.board
    when {
        c.game == "farkle" && b?.dice != null -> FarkleTray(b.dice, v, press, modifier)
        c.game == "scopa" && b != null -> Table3D(c.game, modifier) { ScopaTable(v, c, b, Modifier.fillMaxSize()) }
        c.game == "n99" && b?.total != null -> Table3D(c.game, modifier) { N99Count(b) }
        else -> Table3D(c.game, modifier) { TricksTable(c, center, Modifier.fillMaxWidth()) }
    }
}

/**
 * طاولة مجسّمة مثل البلوت: مايلة كأنك جالس عليها، بحافة ومفرش وشكل من «المظهر» (لكل لعبة لحالها).
 * اللعب كله داخلها في النص.
 */
@Composable
fun Table3D(game: String, modifier: Modifier = Modifier, tilt: Float = 24f, content: @Composable BoxScope.() -> Unit) {
    val shape = Look.wideShape(game)
    val felt = Look.feltColors(game)
    Box(
        modifier.fillMaxWidth().padding(horizontal = 2.dp)
            .graphicsLayer { rotationX = tilt; cameraDistance = 0.02f * size.height.coerceAtLeast(size.width) }
            .shadow(14.dp, shape)
            .background(Brush.verticalGradient(Look.rimColors(game)), shape)
            .padding(9.dp)
            .clip(shape)
            .drawBehind { drawRect(Brush.radialGradient(felt, Offset(size.width / 2, size.height * 0.42f), size.maxDimension * 0.7f)) }
            .border(1.dp, Color(0x55D4AF37), shape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** خلفية الكلام المكتوب على الطاولة أو حافتها (لونها يختاره المشترك وممكن يكون فاتح) */
private val LABEL_BACK = Color(0x99000000)

/** 99 الحركة والكلاسيك (العدّ): المجموع في دائرة بارزة في نص الطاولة، والسحب وآخر ورقة تحتها */
@Composable
private fun N99Count(b: CardsBoardInfo) {
    val t = b.total!!
    val short = shortScreen()
    val danger = t.value >= 90
    val ring = @Composable { size: Dp, font: Int ->
        Box(
            Modifier.size(size).clearAndSetSemantics { }.shadow(10.dp, CircleShape)
                .background(Brush.radialGradient(listOf(Color(0x33FFFFFF), Color(0x66000000))), CircleShape)
                .border(3.dp, if (danger) Color(0xFFFF6B5B) else Palette.gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${t.value}", color = if (danger) Color(0xFFFF6B5B) else Color.White, fontSize = font.sp, lineHeight = (font * 1.1f).sp, fontWeight = FontWeight.Black,
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xAA000000), Offset(0f, 6f), 8f)))
                Text("المجموع", color = Palette.goldSoft, fontSize = if (short) 11.sp else 13.sp)
            }
        }
    }
    val dirText = @Composable {
        Text(if (t.dir == 1) "↻ مع عقارب الساعة" else "↺ عكس عقارب الساعة", color = Palette.goldSoft, fontSize = if (short) 11.sp else 12.sp, maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { }.background(LABEL_BACK, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 1.dp))
    }
    val stock = @Composable {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            CardBack(46.dp)
            Text("${b.stock?.count ?: 0}", color = Palette.goldSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp).background(LABEL_BACK, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp))
        }
    }
    val last = @Composable {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            b.discard?.card?.let { CardsFace(it, 52, 74) } ?: Box(Modifier.size(52.dp, 74.dp).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(6.dp)))
            Text("آخر ورقة", color = Palette.goldSoft, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp).background(LABEL_BACK, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp))
        }
    }
    // الجوال القصير: كومة السحب وآخر ورقة على جنبي المجموع، فكلها تبان
    if (short) {
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = tr(b.read) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.width(66.dp), contentAlignment = Alignment.Center) { stock() }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) { ring(92.dp, 38); dirText() }
            Box(Modifier.width(66.dp), contentAlignment = Alignment.Center) { last() }
        }
        return
    }
    Column(
        Modifier.padding(16.dp).semantics(mergeDescendants = true) { contentDescription = tr(b.read) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ring(150.dp, 58)
        dirText()
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) { stock(); last() }
    }
}

/** ظهر ورقة بسيط (كومة السحب) */
@Composable
fun CardBack(w: Dp) {
    Box(
        Modifier.size(w, w * 1.42f).background(Brush.linearGradient(listOf(Color(0xFF7A1F2B), Color(0xFF4A0F18))), RoundedCornerShape(6.dp))
            .border(2.dp, Color(0xFFE9D9A6), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) { Text("م", color = Color(0xFFE9D9A6), fontSize = (w.value * 0.4f).sp, fontWeight = FontWeight.Bold) }
}

/** 99 المجلس: الأكلة في النص (ورقة كل لاعب واسمه تحتها)، ويد اللي كشف تحتها */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TricksTable(c: CardsView, center: List<Pair<Int, CardFace>>, modifier: Modifier) {
    val names = c.seats.associate { it.seat to it.name }
    Column(
        modifier.padding(10.dp).semantics(mergeDescendants = true) { contentDescription = tr(c.readLeft) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.clearAndSetSemantics { }) {
            center.forEach { (seat, f) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CardsFace(f, 50, 72)
                    Text(names[seat].orEmpty(), color = Palette.goldSoft, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        c.reveal.entries.firstOrNull { it.value.isNotEmpty() }?.let { (seat, cards) ->
            Spacer(Modifier.height(6.dp))
            Text("يد ${names[seat].orEmpty()} المكشوفة", color = Palette.textDim, fontSize = 11.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) { cards.forEach { CardsFace(it, 22, 32) } }
        }
    }
}

/**
 * سكوبا: الطاولة كاملة بعرض الشاشة (مثل التركس). فوق: الدك ونقاط كل جهة وسكوباتها.
 * الخصوم حول الأرض (اللي قدامك فوق، والجنبين على الجنبين) وأوراقهم مقلوبة مثل المروحة.
 * الأرض صفين بالكثير، والأوراق تصغر كل ما زادت. والأكل: ورقتك تنزل على اللي أكلته وبعدين ينشالون لجهة اللي أكل.
 */
@Composable
private fun ScopaTable(v: TableView, c: CardsView, b: CardsBoardInfo, modifier: Modifier) {
    val gold = Palette.gold
    val seats = c.seats
    val n = seats.size
    val teams = n == 4 && c.scores.size == 2
    val myIdx = seats.indexOfFirst { it.seat == v.mySeat }
    val others = if (myIdx >= 0) (1 until n).map { seats[(myIdx + it) % n] } else seats.drop(1)
    val top = when (others.size) { 1 -> others[0]; 3 -> others[1]; else -> null }
    val side1 = when (others.size) { 2, 3 -> others[0]; else -> null }
    val side2 = when (others.size) { 2 -> others[1]; 3 -> others[2]; else -> null }
    val mySide = if (myIdx < 0) -1 else if (teams) myIdx % 2 else myIdx
    val partner = if (teams && myIdx >= 0) seats[(myIdx + 2) % 4].seat else null
    // وين اللي أكل: تحت (أنت)، فوق، أو أحد الجنبين
    val dirOf = { seat: Int? ->
        when (seat) {
            null -> 0f to 0f
            v.mySeat -> 0f to 1f
            top?.seat -> 0f to -1f
            side1?.seat -> -1f to 0f
            side2?.seat -> 1f to 0f
            else -> 0f to 0f
        }
    }
    val opponent: @Composable (com.majlisk.app.model.CardsSeat, Boolean) -> Unit = { s, vertical ->
        val target = v.seatUids.getOrNull(s.seat)
        val human = target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
        val name = s.name + if (s.seat == partner) " (شريكك)" else ""
        Column(
            Modifier.then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
                .clearAndSetSemantics {
                    contentDescription = tr("$name، ${s.count} ${if (s.count == 1) "ورقة" else "أوراق"}${if (s.turn) "، عليه الدور" else ""}")
                    if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
                },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(if (s.turn) "⏱ $name" else name, color = if (s.turn) gold else Palette.goldSoft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(10.dp))
                    .then(if (s.turn) Modifier.border(1.5.dp, gold, RoundedCornerShape(10.dp)) else Modifier).padding(horizontal = 8.dp, vertical = 2.dp))
            // المروحة: كل ورقة مقلوبة مايلة شوي عن اللي قبلها
            val k = s.count.coerceAtMost(3)
            Box(Modifier.size(if (vertical) 44.dp else 70.dp, if (vertical) 74.dp else 52.dp), contentAlignment = Alignment.Center) {
                for (i in 0 until k) {
                    val off = i - (k - 1) / 2f
                    Box(Modifier.graphicsLayer {
                        if (vertical) { rotationZ = 90f + off * 8f; translationY = off * 14.dp.toPx() }
                        else { rotationZ = off * 10f; translationX = off * 14.dp.toPx() }
                    }) { CardBack(32.dp) }
                }
            }
        }
    }
    // الأكل: ورقة اللي أكل تنزل على المأكول، وبعدين كلهم ينشالون لجهته
    val cap = remember { Animatable(1f) }
    var capShown by remember { mutableStateOf<Pair<List<CardFace>, Pair<Float, Float>>?>(null) }
    var seenKey by remember { mutableStateOf(b.lastCapKey) }
    LaunchedEffect(b.lastCapKey) {
        if (b.lastCapKey.isEmpty() || b.lastCapKey == seenKey) { seenKey = b.lastCapKey; return@LaunchedEffect }
        seenKey = b.lastCapKey
        capShown = b.lastCapCards to dirOf(b.lastCapSeat)
        cap.snapTo(0f)
        cap.animateTo(1f, tween(1100))
        capShown = null
    }
    Column(modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(6.dp))
        top?.let { opponent(it, false) }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).heightIn(min = 170.dp), contentAlignment = Alignment.Center) {
            val sideW = if (side1 != null || side2 != null) 58.dp else 0.dp
            val avail = maxWidth - sideW * 2 - 8.dp
            val count = b.ground.size
            // صف واحد لين 4 أوراق، وبعدها صفين (الأوراق تصغر كل ما زادت)
            val perRow = if (count <= 4) maxOf(count, 1) else (count + 1) / 2
            val gap = 6.dp
            val w = ((avail - gap * (perRow - 1)) / perRow).coerceIn(30.dp, 72.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(sideW), contentAlignment = Alignment.Center) { side1?.let { opponent(it, true) } }
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = tr("الأرض: ${b.read}") },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    if (count == 0) Text("الأرض فاضية", color = Palette.textDim, fontSize = 13.sp, modifier = Modifier.clearAndSetSemantics { })
                    b.ground.chunked(perRow).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { f -> CardsFace(f, w.value.toInt(), (w.value * 1.42f).toInt(), selected = f.id in b.groundSel, modifier = Modifier.clearAndSetSemantics { }) }
                        }
                    }
                }
                Box(Modifier.width(sideW), contentAlignment = Alignment.Center) { side2?.let { opponent(it, true) } }
            }
            capShown?.let { (cards, dir) ->
                val p = cap.value
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                val dx = if (rtl) -dir.first else dir.first
                Row(
                    Modifier.clearAndSetSemantics { }.graphicsLayer {
                        // بعد ما تنزل الورقة: الكل يطير لجهة اللي أكل ويختفي
                        val q = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        translationX = dx * q * 260.dp.toPx(); translationY = dir.second * q * 260.dp.toPx()
                        alpha = 1f - q; scaleX = 1f - q * 0.4f; scaleY = 1f - q * 0.4f
                    },
                    horizontalArrangement = Arrangement.spacedBy((-18).dp),
                ) {
                    cards.drop(1).forEach { CardsFace(it, 52, 74) }
                    cards.firstOrNull()?.let { played ->
                        // الورقة اللي أكل فيها: تجي من جهته وتنزل فوقهم
                        val d = (1f - (p / 0.45f).coerceIn(0f, 1f))
                        CardsFace(played, 52, 74, modifier = Modifier.graphicsLayer {
                            translationX = dx * d * 200.dp.toPx(); translationY = dir.second * d * 200.dp.toPx() - 10.dp.toPx(); rotationZ = 8f
                        })
                    }
                }
                if (b.lastCapScopa) Text("سكوبا!", color = gold, fontSize = 30.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = if (p < 0.85f) 1f else (1f - p) / 0.15f }.clearAndSetSemantics { })
            }
        }
        // المشاهد: أول لاعب تحت الأرض
        if (myIdx < 0) seats.firstOrNull()?.let { opponent(it, false) }
    }
}

// ───── فاركل: صينية نرد خشبية ─────
private val WOOD_EDGE = Color(0xFF3B230C)

@Composable
private fun FarkleTray(d: FarkleDice, v: TableView, press: (String) -> Unit, modifier: Modifier) {
    val mine = d.seat == v.mySeat
    // الرمي: النرد يتقلب لحظة قبل ما يوقف على الأرقام
    var rolling by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(d.values) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(d.rolls, d.seat) {
        if (d.values.isEmpty()) { shown = emptyList(); return@LaunchedEffect }
        rolling = true
        spin.snapTo(0f)
        repeat(7) { shown = d.values.map { Random.nextInt(1, 7) }; delay(80) }
        shown = d.values
        rolling = false
    }
    LaunchedEffect(d.values, d.held) { if (!rolling) shown = d.values }
    val waiting = d.values.isEmpty()
    // دورك وما رميت: نردك الست قدامك. دور غيرك وما رمى: الصينية فاضية
    val faces = if (waiting) (if (mine) List(6) { 0 } else emptyList()) else shown
    Column(
        // صينية مجسّمة: حافتها وشكلها ومفرشها من «المظهر» (فاركل)
        modifier.fillMaxWidth().graphicsLayer { rotationX = 9f; cameraDistance = 0.02f * size.width; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
            .shadow(12.dp, Look.wideShape("farkle")).background(Brush.verticalGradient(Look.rimColors("farkle")), Look.wideShape("farkle"))
            .border(2.dp, WOOD_EDGE, Look.wideShape("farkle")).padding(12.dp).clip(Look.wideShape("farkle"))
            .drawBehind { drawRect(Brush.radialGradient(Look.feltColors("farkle"), Offset(size.width / 2, size.height / 2), size.maxDimension * 0.7f)) }
            .border(2.dp, Color(0x55000000), Look.wideShape("farkle")).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // خلفية غامقة ورا الكلام: يبان على أي لون حافة يختاره المشترك
        Text(if (mine) "نردك" else "نرد ${d.name}", color = Color(0xFFF3E2BF), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { }.background(LABEL_BACK, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp))
        Spacer(Modifier.height(4.dp))
        // الطاولة تملأ المساحة، والنرد يكبر على قدها
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            val die = minOf((maxWidth - 64.dp) / 3, (maxHeight - 24.dp) / 2.3f).coerceIn(40.dp, 96.dp)
            Column(verticalArrangement = Arrangement.spacedBy(die * 0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                faces.chunked(3).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(die * 0.24f)) {
                        row.forEachIndexed { k, value ->
                            val i = r * 3 + k
                            val held = d.held.getOrNull(i) == true
                            val scoring = d.scoring.getOrNull(i) != false
                            val label = d.labels.getOrNull(i).orEmpty()
                            Die(value, size = die, held = held, dim = !waiting && !rolling && !scoring && !d.farkle, tilt = if (rolling) Random.nextInt(-25, 25).toFloat() else ((i * 37) % 13 - 6).toFloat(),
                                modifier = Modifier
                                    .then(if (d.can && !waiting) Modifier.clickable(role = Role.Button) { press("die:$i") } else Modifier)
                                    .semantics { contentDescription = tr(if (waiting) "نرد" else label) })
                        }
                    }
                }
            }
            if (d.farkle) Text("فاركل!", color = Color(0xFFFF5A4A), fontSize = 34.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.background(Color(0xAA000000), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp).clearAndSetSemantics { })
            else if (d.hot) Text("نرد مشتعل!", color = Color(0xFFFFB13B), fontSize = 18.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp).clearAndSetSemantics { })
        }
        Spacer(Modifier.height(6.dp))
        // بعيد عن زوايا الطاولة المدورة (كانت تقص الرقم)
        Row(Modifier.fillMaxWidth().height(24.dp).clearAndSetSemantics { contentDescription = tr("نقاط الدور ${d.turnPts + d.sel}${if (d.sel > 0) "، منها المحدد ${d.sel}" else ""}") },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            if (d.kept.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { d.kept.forEach { Die(it, size = 22.dp) } }
            Text("الدور ${d.turnPts + d.sel}${if (d.sel > 0) " (+${d.sel})" else ""}", color = Color(0xFFFFE6A8), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(LABEL_BACK, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp))
        }
    }
}

/** نرد: نقاط مرسومة. value 0 = ما انرمى بعد */
@Composable
fun Die(value: Int, modifier: Modifier = Modifier, size: Dp = 50.dp, held: Boolean = false, dim: Boolean = false, tilt: Float = 0f) {
    Box(
        modifier.size(size).graphicsLayer { rotationZ = tilt; translationY = if (held) -8f else 0f; alpha = if (dim) 0.45f else 1f }
            // ألوان النرد من «المظهر» (المحفوظ يتميز بإطار ذهبي)
            .background(Look.fDice[0], RoundedCornerShape(size * 0.2f))
            .border(if (held) 3.dp else 1.dp, if (held) Palette.gold else Look.fDice[1].copy(alpha = 0.35f), RoundedCornerShape(size * 0.2f)),
    ) {
        Canvas(Modifier.fillMaxSize().padding(size * 0.16f)) {
            val r = this.size.minDimension * 0.11f
            val w = this.size.width; val h = this.size.height
            val pips = when (value) {
                1 -> listOf(.5f to .5f)
                2 -> listOf(0f to 0f, 1f to 1f)
                3 -> listOf(0f to 0f, .5f to .5f, 1f to 1f)
                4 -> listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)
                5 -> listOf(0f to 0f, 1f to 0f, .5f to .5f, 0f to 1f, 1f to 1f)
                6 -> listOf(0f to 0f, 1f to 0f, 0f to .5f, 1f to .5f, 0f to 1f, 1f to 1f)
                else -> emptyList()
            }
            pips.forEach { (x, y) -> drawCircle(Look.fDice[1], r, Offset(r + (w - 2 * r) * x, r + (h - 2 * r) * y)) }
        }
    }
}

/** لونو: السحب (تضغطه تسحب) والأرض، وتحتهم اللون المطلوب والاتجاه والعقوبة */
@Composable
fun LonoCenter(b: CardsBoardInfo, take4: Boolean, onStock: () -> Unit) {
    val l = b.lono
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (shortScreen()) 1.dp else 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            // take4: عليك «اسحب 4»، لمسة وحدة على الكومة تسحب لك الأربع
            val can = b.stock?.can == true || take4
            Box(
                Modifier.then(if (can) Modifier.clickable(role = Role.Button, onClickLabel = tr("اسحب")) { onStock() } else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = tr(b.stock?.text.orEmpty() + if (take4) "، اضغط تسحب ${(b.lono?.penalty ?: 0).takeIf { it > 0 } ?: 4}" else "") },
                contentAlignment = Alignment.Center,
            ) {
                LonoCard(LonoColor.Wild, "0", if (shortScreen()) 42.dp else 54.dp, modifier = Modifier.clearAndSetSemantics { }, faceUp = false, highlighted = can)
                Text("${b.stock?.count ?: 0}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp).clearAndSetSemantics { })
            }
            Box(Modifier.semantics(mergeDescendants = true) { contentDescription = tr(b.discard?.text.orEmpty()) }) {
                b.discard?.card?.lono?.let { LonoFaceCard(it, if (shortScreen()) 45.dp else 58.dp, modifier = Modifier.clearAndSetSemantics { }) }
            }
        }
        if (l != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clearAndSetSemantics { }) {
            Box(Modifier.size(14.dp).background(Color(lonoColorOf(l.color).argb), RoundedCornerShape(7.dp)).border(1.dp, Color.White, RoundedCornerShape(7.dp)))
            Text(if (l.dir == 1) "↻" else "↺", color = Palette.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (l.penalty > 0) Text("+${l.penalty}", color = Color(0xFFFF6B5B), fontSize = 15.sp, fontWeight = FontWeight.Black)
        }
    }
}

/** نص صغير تحت الورقة في اليد (99: وش يصير المجموع، سكوبا: وش تاكل) */
@Composable
fun HandTip(tip: String, modifier: Modifier = Modifier) {
    Text(tip, color = Color.White, fontSize = 9.sp, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 10.sp,
        modifier = modifier.fillMaxWidth().background(Color(0xCC0B241A), RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)).padding(horizontal = 1.dp).clearAndSetSemantics { })
}

@Suppress("unused")
private fun widthFor(n: Int): Dp = if (n > 10) 42.dp else 46.dp
