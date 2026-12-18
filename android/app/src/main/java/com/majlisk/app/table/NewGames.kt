package com.majlisk.app.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val teams = seats.size == 4 && c.scores.size == 2
    val perSeat = c.scores.size == seats.size
    val big = seats.size <= 4
    val gold = Palette.gold
    val fmt = { x: Int -> if (c.game == "n99" && (c.board?.total?.lives ?: 0) > 0) "❤ $x" else "$x" }
    val box: @Composable (com.majlisk.app.model.CardsSeat, Int?, Modifier) -> Unit = { s, score, mod ->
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
                    contentDescription = tr("$name، $countText${if (s.note.isNotEmpty()) "${s.note}، " else ""}${score?.let { if (c.game == "n99" && (c.board?.total?.lives ?: 0) > 0) "الأرواح $it" else "النقاط $it" } ?: ""}${if (s.turn) "، عليه الدور" else ""}")
                    if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
                }
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (s.turn) "⏱ $name" else name, color = if (s.turn) gold else Palette.text, fontSize = if (big) 14.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = listOfNotNull(if (c.game == "farkle") null else "🂠 ${s.count}", s.note.takeIf { it.isNotEmpty() }).joinToString(" · ")
            Text(info.ifEmpty { " " }, color = Palette.textDim, fontSize = if (big) 11.sp else 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (score != null) Text(fmt(score), color = gold, fontSize = if (big) 18.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (teams) 8.dp else 5.dp)) {
        if (teams) (0..1).forEach { t ->
            val pair = seats.filterIndexed { i, _ -> i % 2 == t }
            val turn = pair.any { it.turn }
            Column(
                Modifier.weight(1f).background(Color(0xFF12301F), RoundedCornerShape(16.dp))
                    .border(if (turn) 2.dp else 1.dp, if (turn) gold else Color(0xFF2C5A40), RoundedCornerShape(16.dp)).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) { pair.forEach { box(it, null, Modifier.weight(1f)) } }
                val (tn, tv) = c.scores[t]
                Text("$tv", color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { contentDescription = tr("$tn $tv") })
            }
        } else seats.forEachIndexed { i, s -> box(s, if (perSeat) c.scores.getOrNull(i)?.second else null, Modifier.weight(1f)) }
    }
}

/** الطاولة العريضة (بعرض الشاشة) للألعاب الجديدة: كل لعبة ومحتواها */
@Composable
fun WideTable(v: TableView, c: CardsView, center: List<Pair<Int, CardFace>>, press: (String) -> Unit, modifier: Modifier = Modifier) {
    val b = c.board
    val shape = RoundedCornerShape(28.dp)
    val felt = Modifier.fillMaxWidth().background(Look.cardsFelt(c.game), shape).border(3.dp, Look.cardsRim(c.game), shape)
    when {
        c.game == "farkle" && b?.dice != null -> FarkleTray(b.dice, v, press, modifier)
        c.game == "scopa" && b != null -> ScopaTable(b, felt.then(modifier))
        c.game == "n99" && b?.total != null -> N99Count(b, felt.then(modifier))
        else -> TricksTable(c, center, felt.then(modifier))
    }
}

/** 99 الحركة (العدّ): المجموع كبير في النص، والسحب يمين وآخر ورقة يسار */
@Composable
private fun N99Count(b: CardsBoardInfo, modifier: Modifier) {
    val t = b.total!!
    Row(
        modifier.height(190.dp).padding(horizontal = 16.dp).semantics(mergeDescendants = true) { contentDescription = tr(b.read) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            CardBack(48.dp)
            Text("${b.stock?.count ?: 0}", color = Palette.goldSoft, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            Text("المجموع", color = Palette.textDim, fontSize = 13.sp)
            val danger = t.value >= 90
            Text("${t.value}", color = if (danger) Color(0xFFFF6B5B) else Palette.gold, fontSize = 58.sp, fontWeight = FontWeight.Black)
            Text(if (t.dir == 1) "↻ مع عقارب الساعة" else "↺ عكس عقارب الساعة", color = Palette.goldSoft, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
            b.discard?.card?.let { CardsFace(it, 52, 74) } ?: Box(Modifier.size(52.dp, 74.dp).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(6.dp)))
            Text("آخر ورقة", color = Palette.textDim, fontSize = 11.sp)
        }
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
        modifier.height(200.dp).padding(10.dp).semantics(mergeDescendants = true) { contentDescription = tr(c.readLeft) },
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

/** سكوبا: أوراق الأرض بعرض الطاولة، والدك فوق، والمأكول لكل جهة تحت */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScopaTable(b: CardsBoardInfo, modifier: Modifier) {
    val many = b.ground.size > 10
    val w = if (many) 42 else 46
    Box(modifier.height(250.dp).padding(10.dp)) {
        Text("الدك ${b.stock?.count ?: 0}", color = Palette.goldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).background(Color(0x33000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp).clearAndSetSemantics { })
        FlowRow(
            Modifier.align(Alignment.Center).fillMaxWidth().padding(top = 18.dp, bottom = 26.dp).semantics(mergeDescendants = true) { contentDescription = tr("الأرض: ${b.read}") },
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (b.ground.isEmpty()) Text("الأرض فاضية", color = Palette.textDim, fontSize = 13.sp)
            b.ground.forEach { f -> CardsFace(f, w, (w * 1.42f).toInt(), selected = f.id in b.groundSel, modifier = Modifier.clearAndSetSemantics { }) }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            b.taken.forEach { t ->
                Text("${t.name}: ${t.count}${if (t.scopas > 0) " · سكوبا ${t.scopas}" else ""}", color = Palette.text, fontSize = 10.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).background(Color(0x33000000), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

// ───── فاركل: صينية نرد خشبية ─────
private val WOOD = Brush.verticalGradient(listOf(Color(0xFF8A5A2B), Color(0xFF5E3A17)))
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
        modifier.fillMaxWidth().background(WOOD, RoundedCornerShape(26.dp)).border(3.dp, WOOD_EDGE, RoundedCornerShape(26.dp)).padding(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (mine) "نردك" else "نرد ${d.name}", color = Color(0xFFF3E2BF), fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(170.dp).background(Look.cardsFelt("farkle"), RoundedCornerShape(18.dp))
                .border(2.dp, Color(0x55000000), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                faces.chunked(3).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { k, value ->
                            val i = r * 3 + k
                            val held = d.held.getOrNull(i) == true
                            val scoring = d.scoring.getOrNull(i) != false
                            val label = d.labels.getOrNull(i).orEmpty()
                            Die(value, held = held, dim = !waiting && !rolling && !scoring && !d.farkle, tilt = if (rolling) Random.nextInt(-25, 25).toFloat() else ((i * 37) % 13 - 6).toFloat(),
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
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = tr("نقاط الدور ${d.turnPts + d.sel}${if (d.sel > 0) "، منها المحدد ${d.sel}" else ""}") },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { d.kept.forEach { Die(it, size = 22.dp) } }
            Text("الدور ${d.turnPts + d.sel}${if (d.sel > 0) " (+${d.sel})" else ""}", color = Color(0xFFFFE6A8), fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
fun LonoCenter(b: CardsBoardInfo, onStock: () -> Unit) {
    val l = b.lono
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            val can = b.stock?.can == true
            Box(
                Modifier.then(if (can) Modifier.clickable(role = Role.Button, onClickLabel = tr("اسحب")) { onStock() } else Modifier)
                    .semantics(mergeDescendants = true) { contentDescription = tr(b.stock?.text.orEmpty()) },
                contentAlignment = Alignment.Center,
            ) {
                LonoCard(LonoColor.Wild, "0", 54.dp, faceUp = false, highlighted = can)
                Text("${b.stock?.count ?: 0}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp).clearAndSetSemantics { })
            }
            Box(Modifier.semantics(mergeDescendants = true) { contentDescription = tr(b.discard?.text.orEmpty()) }) {
                b.discard?.card?.lono?.let { LonoFaceCard(it, 58.dp, modifier = Modifier.clearAndSetSemantics { }) }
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
