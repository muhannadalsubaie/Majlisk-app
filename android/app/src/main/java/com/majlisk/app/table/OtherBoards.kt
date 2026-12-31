package com.majlisk.app.table

// الدومينو والجاكارو واللودو على طاولة مجلسك (نفس فكرة النسخة السابقة):
// الحالة والحركات المسموحة ونصوصها من الخادم، والتطبيق يرسم اللوحة ويعرض الأزرار ويرسل الحركة.
// لقارئ الشاشة: كل قطعة/ورقة/خيار زر بنص واضح، والضغط على اللوحة يقرأها كاملة، وحركات الجميع يعلنها الخادم.
// سحب بإصبعين: من اليمين لليسار = اللوحة كاملة، من اليسار لليمين = (الطرفان والنقاط) أو (أحجارك).

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Sounds
import com.majlisk.app.data.TableConnection
import com.majlisk.app.model.DominoHandTile
import com.majlisk.app.model.DominoView
import com.majlisk.app.model.JackarooCard
import com.majlisk.app.model.JackarooHandCard
import com.majlisk.app.model.JackarooView
import com.majlisk.app.model.LudoView
import com.majlisk.app.model.PlacedTile
import com.majlisk.app.model.TableView
import com.majlisk.app.model.Tile
import com.majlisk.app.net.jsonOf
import com.majlisk.app.ui.MajliskDialog
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.RowButton
import com.majlisk.app.ui.SecondaryButton
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private fun names(v: TableView) = v.seats.mapIndexed { i, s -> s?.username ?: "المقعد ${i + 1}" }
private fun act(conn: TableConnection, game: String, action: JSONObject) = conn.send(jsonOf("type" to game, "action" to action))

/** مربع نقاط (مثل البلوت) */
@Composable
private fun ScoreTile(label: String, value: String, mine: Boolean, modifier: Modifier) {
    Column(
        modifier.background(Palette.green800, RoundedCornerShape(14.dp))
            .border(1.dp, if (mine) Palette.gold else Palette.green700, RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Palette.textDim, fontSize = 14.sp, textAlign = TextAlign.Center)
        Text(value, color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 26.sp)
    }
}

/** سطر لاعب: إطار ذهبي على من عليه الدور، وخط بلونه */
@Composable
private fun PlayerLine(text: String, turn: Boolean, color: Color? = null, spoken: String? = null, trailing: (@Composable () -> Unit)? = null, avatar: Pair<String?, String>? = null) {
    Row(
        Modifier.fillMaxWidth()
            .border(1.dp, Color.Transparent, RoundedCornerShape(12.dp))
            .background(Color.Transparent, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .let { m -> if (spoken != null) m.semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(spoken) } else m },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (color != null) Box(Modifier.size(12.dp).background(color, RoundedCornerShape(6.dp)))
        avatar?.let { (u, n) -> com.majlisk.app.ui.Avatar(u, n, 30.dp) }
        Text(text, color = Palette.text, fontSize = 15.sp, fontWeight = if (turn) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f).then(if (spoken != null) Modifier.clearAndSetSemantics { } else Modifier))
        trailing?.invoke()
    }
}

// ═════════════ الدومينو ═════════════

/** مواضع النقاط في نصف القطعة (كسور من العرض والارتفاع) */
private val PIPS = mapOf(
    0 to emptyList(), 1 to listOf(.5f to .5f), 2 to listOf(.25f to .25f, .75f to .75f), 3 to listOf(.25f to .25f, .5f to .5f, .75f to .75f),
    4 to listOf(.25f to .25f, .75f to .25f, .25f to .75f, .75f to .75f),
    5 to listOf(.25f to .25f, .75f to .25f, .5f to .5f, .25f to .75f, .75f to .75f),
    6 to listOf(.25f to .2f, .75f to .2f, .25f to .5f, .75f to .5f, .25f to .8f, .75f to .8f),
)

/** قطعة دومينو للعين: عمودية (a فوق) أو أفقية (a يمين) */
@Composable
private fun DominoTileView(t: Tile, vertical: Boolean, unit: Float = 22f, dim: Boolean = false, modifier: Modifier = Modifier) {
    // المشترك يختار لون القطع وحجمها
    val look = com.majlisk.app.data.Look.tile
    val w = if (vertical) unit else unit * 2
    val h = if (vertical) unit * 2 else unit
    Canvas(modifier.size(w.dp, h.dp)) {
        val face = if (dim) look[0].copy(alpha = 0.6f) else look[0]
        drawRoundRect(face, cornerRadius = CornerRadius(size.minDimension * 0.18f))
        drawRoundRect(look[2], cornerRadius = CornerRadius(size.minDimension * 0.18f), style = Stroke(1.dp.toPx()))
        val half = if (vertical) Size(size.width, size.height / 2) else Size(size.width / 2, size.height)
        // الفاصل
        if (vertical) drawLine(look[1].copy(alpha = 0.8f), Offset(size.width * 0.12f, size.height / 2), Offset(size.width * 0.88f, size.height / 2), 1.5.dp.toPx())
        else drawLine(look[1].copy(alpha = 0.8f), Offset(size.width / 2, size.height * 0.12f), Offset(size.width / 2, size.height * 0.88f), 1.5.dp.toPx())
        val r = min(half.width, half.height) * 0.1f
        fun pips(n: Int, origin: Offset) = PIPS[n].orEmpty().forEach { (x, y) ->
            drawCircle(look[1], r, Offset(origin.x + x * half.width, origin.y + y * half.height))
        }
        if (vertical) { pips(t.a, Offset.Zero); pips(t.b, Offset(0f, half.height)) }
        else { pips(t.a, Offset(half.width, 0f)); pips(t.b, Offset.Zero) }
    }
}

/** نعرض القطعة بحيث يلاصق رقمها المطابق جارتها في الخط (نفس النسخة السابقة) */
private fun orient(p: PlacedTile): Tile {
    if (p.side == "first") return p.tile
    val inner = if (p.tile.a == p.outer) p.tile.b else p.tile.a
    return if (p.side == "right") Tile(inner, p.outer) else Tile(p.outer, inner)
}

/** لاعب حول لوحة الجاكارو: صورته بإطار لونه، واسمه وكم ورقة معه، وإطار ذهبي لما يكون دوره */
@Composable
private fun JkSeatTag(name: String, uid: String?, color: Color, count: Int, turn: Boolean, spoken: String) {
    Column(
        Modifier
            .border(1.dp, Color.Transparent, RoundedCornerShape(10.dp))
            .background(Color.Transparent, RoundedCornerShape(10.dp))
            .padding(4.dp)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(spoken) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.border(2.dp, color, androidx.compose.foundation.shape.CircleShape).padding(2.dp)) { com.majlisk.app.ui.Avatar(uid, name, 32.dp) }
        Text(name, color = Palette.text, fontSize = 12.sp, fontWeight = if (turn) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        Text("$count أوراق", color = Palette.textDim, fontSize = 11.sp)
    }
}

/** لاعب على طاولة الدومينو: صورته واسمه وكم قطعة معه، بإطار ذهبي لما يكون دوره */
@Composable
private fun DominoSeatTag(name: String, uid: String?, count: Int, partner: Boolean, turn: Boolean, modifier: Modifier) {
    Column(
        modifier
            .border(1.dp, Color.Transparent, RoundedCornerShape(10.dp))
            .background(Color.Transparent, RoundedCornerShape(10.dp))
            .padding(4.dp)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$name${if (partner) "، شريكك" else ""}، $count قطع${if (turn) "، عليه الدور" else ""}") },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        com.majlisk.app.ui.Avatar(uid, name, 32.dp)
        Text(name, color = Palette.text, fontSize = 12.sp, fontWeight = if (turn) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        Text("$count قطع", color = Palette.textDim, fontSize = 11.sp)
    }
}

/** قطعة بمكانها على الطاولة (dp من فوق يسار) وكيف تنرسم */
private class DominoSpot(val x: Float, val y: Float, val vertical: Boolean, val tile: Tile)

/**
 * خط اللعب يبدأ من الوسط: أول قطعة بالطول في منتصف الطاولة، والسلسلة تمشي يمين ويسار بخط عرضي.
 * اليمين لما يوصل حافة الطاولة يطلع لفوق ثم يرجع يسار، واليسار ينزل لتحت ثم يرجع يمين.
 * الدبل ينحط بالعرض عكس اتجاه الخط. يرجع null لو ما كفت الطاولة بهالحجم (فنصغّر القطع).
 */
private fun dominoSpiral(line: List<PlacedTile>, W: Float, H: Float, u: Float): List<DominoSpot>? {
    if (line.isEmpty()) return emptyList()
    val f = line.indexOfFirst { it.side == "first" }.let { if (it < 0) 0 else it }
    val S = u; val L = 2 * u; val g = 2f; val m = u * 0.5f
    val cx = W / 2; val cy = H / 2
    val out = mutableListOf<DominoSpot>()
    val first = orient(line[f])
    // أول قطعة: الدبل بالطول، وغير الدبل بالعرض
    val firstDbl = first.a == first.b
    val c0w = if (firstDbl) S else L; val c0h = if (firstDbl) L else S
    val c0x = cx - c0w / 2; val c0y = cy - c0h / 2
    // الأفقية تنرسم a يمين و b يسار: الرقم اليسار (a في الخط) جهة اليسار
    out += DominoSpot(c0x, c0y, firstDbl, if (firstDbl) Tile(first.a, first.b) else Tile(first.b, first.a))
    fun fits(x: Float, y: Float, w: Float, h: Float) = x >= m && y >= m && x + w <= W - m && y + h <= H - m
    fun run(tiles: List<PlacedTile>, side: Int): Boolean {
        val turns = if (side > 0) listOf(1 to 0, 0 to -1, -1 to 0) else listOf(-1 to 0, 0 to 1, 1 to 0)
        var ti = 0; var d = turns[0]
        var lx = c0x; var ly = c0y; var lw = c0w; var lh = c0h
        var c = cy
        for (p in tiles) {
            val t = orient(p)
            // الرقم الداخلي يلاصق القطعة اللي قبله (جهة الوسط)
            val inner = if (side > 0) t.a else t.b
            val outer = if (side > 0) t.b else t.a
            val dbl = t.a == t.b
            var x: Float; var y: Float; var w: Float; var h: Float
            if (d.second == 0) {
                w = if (dbl) S else L; h = if (dbl) L else S
                x = if (d.first > 0) lx + lw + g else lx - g - w; y = c - h / 2
            } else {
                w = if (dbl) L else S; h = if (dbl) S else L
                y = if (d.second > 0) ly + lh + g else ly - g - h; x = c - w / 2
            }
            if (!fits(x, y, w, h)) {
                // وصل الحافة: يلف (قطعة عمودية على آخر الخط)
                if (ti + 1 >= turns.size) return false
                when (d) {
                    1 to 0 -> { x = lx + lw - S; y = ly - g - L; w = S; h = L }
                    0 to -1 -> { x = lx - g - L; y = ly; w = L; h = S }
                    -1 to 0 -> { x = lx; y = ly + lh + g; w = S; h = L }
                    else -> { x = lx + lw + g; y = ly + lh - S; w = L; h = S }
                }
                if (!fits(x, y, w, h)) return false
                ti++; d = turns[ti]
                c = if (d.second != 0) x + S / 2 else y + S / 2
            }
            // الرسم: الأفقية a يمين و b يسار، العمودية a فوق و b تحت
            val tile = when {
                d.first > 0 -> Tile(outer, inner)
                d.first < 0 -> Tile(inner, outer)
                d.second < 0 -> Tile(outer, inner)
                else -> Tile(inner, outer)
            }
            out += DominoSpot(x, y, h > w, tile)
            lx = x; ly = y; lw = w; lh = h
        }
        return true
    }
    if (!run(line.subList(f + 1, line.size), 1)) return null
    if (!run(line.subList(0, f).reversed(), -1)) return null
    return out
}

@Composable
private fun DominoSnake(line: List<PlacedTile>, modifier: Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clearAndSetSemantics { },
        // المواضع محسوبة من فوق على اليسار مهما كان اتجاه الواجهة (العربية من اليمين)
        contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft,
    ) {
        val W = maxWidth.value; val H = maxHeight.value
        // أكبر حجم يكفي كل القطع، وتصغر بس لما تكثر
        // (حجم القطع: يختاره المشترك، ويصغر لو ما وسعت الطاولة)
        var u = 32f * com.majlisk.app.data.Look.tileScale
        var spots = dominoSpiral(line, W, H, u)
        while (spots == null && u > 7f) { u -= 0.5f; spots = dominoSpiral(line, W, H, u) }
        spots.orEmpty().forEach { s -> DominoTileView(s.tile, s.vertical, u, modifier = Modifier.absoluteOffset(s.x.dp, s.y.dp)) }
    }
}

/** نص الدور في الدومينو: "دورك" أو "دور فلان" */
private fun dominoTurnText(v: TableView, d: DominoView): String = when {
    d.phase == "chooseStarter" -> if (d.chooser == v.mySeat) "دورك: اختر من يبدأ، أنت أو شريكك" else "${names(v).getOrElse(d.chooser ?: 0) { "" }} يختار من يبدأ"
    d.phase == "matchOver" -> "انتهت المباراة"
    d.phase != "playing" -> "انتهت الصكة، الصكة التالية بعد لحظات"
    d.turn == v.mySeat -> "دورك"
    else -> "دور ${names(v).getOrElse(d.turn) { "" }}"
}

/** جلا (تمرير): لما ما عندك قطعة تصلح */
private fun dominoJala(conn: TableConnection, d: DominoView) = when {
    !d.myTurn -> Announcer.announceNow("ليس دورك")
    d.canPass -> act(conn, "domino", jsonOf("type" to "pass"))
    d.canDraw -> Announcer.announceNow("ما تقدر تجلي، اسحب من البنك")
    else -> Announcer.announceNow("ما تقدر تجلي، عندك قطعة تصلح")
}

/** إيماءة الجلا (من فوق لتحت): لو فيه بنك (اللعب الفردي) تسحب لك قطعة، وإلا (الفرق) تجلي */
private fun dominoDrawOrJala(conn: TableConnection, d: DominoView) {
    if (d.myTurn && d.canDraw) act(conn, "domino", jsonOf("type" to "draw")) else dominoJala(conn, d)
}

/**
 * سحب بإصبعين في الدومينو: من اليمين لليسار = الطرفان، من تحت لفوق = الدور عند مين،
 * من اليسار لليمين = سجل الجولات، من فوق لتحت = سحب من البنك (الفردي) أو جلا (الفرق)
 */
@Composable
private fun Modifier.dominoSwipes(v: TableView, d: DominoView, conn: TableConnection, openLog: () -> Unit): Modifier = twoFingerSwipes {
    when (it) {
        SwipeDir.Left -> Announcer.announceNow(d.endsText)
        SwipeDir.Up -> Announcer.announceNow(dominoTurnText(v, d))
        SwipeDir.Right -> openLog()
        SwipeDir.Down -> dominoDrawOrJala(conn, d)
    }
}

/** أعلى طاولة الدومينو: النقاط، اللاعبون، وخط اللعب */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DominoBoard(v: TableView, d: DominoView, conn: TableConnection, isOwner: Boolean, modifier: Modifier = Modifier, openLog: () -> Unit) {
    val mySeat = v.mySeat
    val names = names(v)

    Column(modifier.fillMaxWidth().dominoSwipes(v, d, conn, openLog), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // النتيجة: شريط صغير «فريقك 10 — الخصم 0» (أو نقاط كل لاعب في الفردي)
        Row(
            Modifier.fillMaxWidth().height(36.dp)
                .background(Color(0xFF173D2C), RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF2C5A44), RoundedCornerShape(18.dp))
                .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(d.scoreText) },
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            d.scores.forEachIndexed { side, n ->
                val mine = side == d.mySide
                Text("${if (mine && d.players == 4) "فريقك" else d.sideNames.getOrElse(side) { "" }} $n",
                    color = if (mine) Palette.gold else Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { })
            }
        }
        // الطاولة تملأ باقي الشاشة، واللاعبين على حوافها: اللي قدامك فوق، والباقين يمين ويسار، وأنت تحت
        val me = mySeat ?: 0
        val others = (1 until maxOf(d.players, 2)).map { (me + it) % d.players }
        val top = when (d.players) { 4 -> others[1]; 2 -> others[0]; else -> null }
        val right = if (d.players >= 3) others[0] else null
        val left = when (d.players) { 4 -> others[2]; 3 -> others[1]; else -> null }
        val bottom = mySeat ?: 0
        val short = shortScreen()
        val seatChip: @Composable (Int, Modifier) -> Unit = { seat, m ->
            val partner = mySeat != null && d.players == 4 && seat == (me + 2) % 4
            val turn = d.turn == seat && d.phase == "playing"
            val n = if (seat == mySeat) "أنت" else names.getOrElse(seat) { "" }
            val count = d.handCounts.getOrElse(seat) { 0 }
            // الجوال القصير: اللي فوق واللي تحت اسمهم جنب صورتهم، فيبقى مكان أكبر للحجار
            if (short && (seat == top || seat == bottom)) Row(
                m.height(36.dp).clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$n${lvlSay(v, seat)}${if (partner) "، شريكك" else ""}، $count قطع${if (turn) "، عليه الدور" else ""}") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(36.dp).background(Color(0xFF173D2C), androidx.compose.foundation.shape.CircleShape)
                        .border(if (turn) 3.dp else 2.dp, Palette.gold.copy(alpha = if (turn) 1f else 0.7f), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) { com.majlisk.app.ui.Avatar(v.seatUids.getOrNull(seat), n, 28.dp) }
                Text("$n · $count", color = if (turn) Palette.gold else Palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.background(Color(0xCC0F2A1E), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                TurnClock(v, seat, turn)
            }
            else Column(
                m.clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$n${lvlSay(v, seat)}${if (partner) "، شريكك" else ""}، $count قطع${if (turn) "، عليه الدور" else ""}") },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(40.dp).background(Color(0xFF173D2C), androidx.compose.foundation.shape.CircleShape)
                        .border(if (turn) 3.dp else 2.dp, Palette.gold.copy(alpha = if (turn) 1f else 0.7f), androidx.compose.foundation.shape.CircleShape)
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) { com.majlisk.app.ui.Avatar(v.seatUids.getOrNull(seat), n, 32.dp) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("$n · $count", color = if (turn) Palette.gold else Palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.background(Color(0xCC0F2A1E), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                    TurnClock(v, seat, turn)
                }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                // المفرش
                // (المشترك يختار لون المفرش وحافته)
                val look = com.majlisk.app.data.Look
                Box(
                    Modifier.fillMaxSize().padding(vertical = 20.dp, horizontal = 8.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(look.dRim), RoundedCornerShape(20.dp)).padding(5.dp)
                        .background(androidx.compose.ui.graphics.Brush.radialGradient(look.dFelt.take(2)), RoundedCornerShape(16.dp))
                        .border(1.dp, Palette.gold.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                )
                // القطع: داخل المفرش بعيد عن صور اللاعبين
                DominoSnake(d.line, Modifier.fillMaxSize().padding(vertical = if (shortScreen()) 38.dp else 70.dp, horizontal = 44.dp))
                if (d.line.isEmpty() && d.phase == "playing") Text("الطاولة فارغة", color = Palette.textDim, modifier = Modifier.align(Alignment.Center))
                top?.let { seatChip(it, Modifier.align(Alignment.TopCenter)) }
                left?.let { seatChip(it, Modifier.align(Alignment.CenterStart).width(64.dp)) }
                right?.let { seatChip(it, Modifier.align(Alignment.CenterEnd).width(64.dp)) }
                seatChip(bottom, Modifier.align(Alignment.BottomCenter))
                // نهاية الصكة أو المباراة: نافذة فوق الطاولة (ما تغيّر طول الشاشة)
                if (d.phase != "playing") Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 66.dp).widthIn(max = 300.dp)
                        .background(Color(0xEE0B1A14), RoundedCornerShape(18.dp))
                        .border(1.5.dp, Palette.gold, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(dominoTurnText(v, d), color = Palette.goldSoft, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (d.phase == "matchOver" && isOwner) NewMatchButton("مباراة جديدة", v, conn)
                }
            }
        }
        // الطرفين: سطر محجوز دائماً (قبل أول قطعة يبقى فاضي) فالشاشة ما تتحرك
        val e = d.ends
        Text(if (e == null) " " else "يمين ${e.second} — يسار ${e.first}${if (d.boneyard > 0) " — في البنك ${d.boneyard}" else ""}", color = Palette.goldSoft, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** قطعك في أسفل الشاشة فوق الميكروفون، ومعها زر جلا (وسحب من البنك إن وجد) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DominoHand(v: TableView, d: DominoView, conn: TableConnection, openLog: () -> Unit) {
    if (v.mySeat == null) return
    var chooseSide by remember { mutableStateOf<DominoHandTile?>(null) }
    var lockAsk by remember { mutableStateOf(false) }
    // راح الدور: الاختيار المفتوح تحت ينقفل
    LaunchedEffect(d.myTurn, d.phase) { if (!d.myTurn || d.phase != "playing") { chooseSide = null; lockAsk = false } }
    // الإيماءات مسجّلة من لوحة الدومينو، وتشتغل في أي مكان في الشاشة
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("قطعك", color = Color.Transparent, modifier = Modifier.size(1.dp).semantics { heading() })
        // مكان القطع محجوز لسطرين دائماً: لما تقل قطعك (أو تزيد بالسحب) ما تتحرك الشاشة
        val tileUnit = 24f * com.majlisk.app.data.Look.tileScale
        // كل قطعة عنصر مربوط بمكانها في اليد (مو بالقطعة نفسها) مثل البلوت: لما تلعب قطعة يبقى مكانها
        // (وتصير فيه القطعة اللي بعدها) فمؤشر قارئ الشاشة ما يقفز، وإعلان لعبك واللي بعدك يقطع قراءته على طول
        val slotFocus = remember { mutableMapOf<Int, FocusRequester>() }
        var playedPos by remember { mutableStateOf<Int?>(null) }
        val handSize = d.hand.size
        LaunchedEffect(handSize) {
            val p = playedPos ?: return@LaunchedEffect
            playedPos = null
            // لعبت آخر قطعة في الصف (مكانها اختفى): المؤشر للمكان اللي قبله
            if (p >= handSize && handSize > 0 && Announcer.readerOn) { delay(50); runCatching { slotFocus[handSize - 1]?.requestFocus() } }
        }
        val played: (Int) -> Unit = { i -> if (Announcer.readerOn) { Announcer.interruptNextEvents(); playedPos = i } }
        // ارتفاع ثابت لسطرين: لو زادت القطع بالسحب تنزل داخله بالتمرير والشاشة ما تتحرك
        // وإلى ٧ قطع (وهي الأغلب) تكبر في صف واحد يملأ نفس المكان
        androidx.compose.foundation.layout.BoxWithConstraints {
        val unit = if (d.hand.size > 7) tileUnit else minOf(38f * com.majlisk.app.data.Look.tileScale, maxWidth.value / 7 - 17f, tileUnit * 2 + 6).coerceAtLeast(tileUnit)
        FlowRow(Modifier.fillMaxWidth().height((2 * (tileUnit * 2 + 12) + 8).dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            d.hand.forEachIndexed { i, h ->
                androidx.compose.runtime.key(i) {
                    val fr = remember { FocusRequester() }
                    DisposableEffect(Unit) {
                        slotFocus[i] = fr
                        onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                    }
                    Box(
                        Modifier
                            .focusRequester(fr)
                            .border(2.dp, if (h.legal) Palette.gold else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                when {
                                    !d.myTurn -> Announcer.announceNow("ليس دورك")
                                    !h.legal -> Sounds.illegal() // نفس صوت البلوت للورقة اللي ما تنلعب، بدون كلام
                                    h.askSide -> { lockAsk = false; playedPos = i; chooseSide = h }
                                    else -> { played(i); act(conn, "domino", jsonOf("type" to "play", "tile" to h.tile.json())) }
                                }
                            }
                            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(h.label) }
                            .padding(4.dp),
                    ) { DominoTileView(h.tile, vertical = true, unit = unit, dim = d.myTurn && !h.legal) }
                }
            }
        }
        }
        // تحت حجارك: مكان محجوز دائماً للأزرار (من يبدأ، أو السحب والجلا): تطلع وتختفي والشاشة ما تتحرك
        ButtonsBar {
            val pick = chooseSide
            val e = d.ends
            if (pick != null && e != null) {
                // على اليمين (يطابق ${e.second}) تصير الجهتين ${e.first}، وعلى اليسار تصير ${e.second}
                val side = { to: String -> chooseSide = null; if (Announcer.readerOn) Announcer.interruptNextEvents(); act(conn, "domino", jsonOf("type" to "play", "tile" to pick.tile.json(), "side" to to)) }
                BarChoices("القطعة تصلح على الطرفين: وش تبي تصير الجهتين؟", listOf("الجهتين ${e.first}" to { side("right") }, "الجهتين ${e.second}" to { side("left") }))
            } else if (lockAsk) {
                val lock = { double: Boolean -> lockAsk = false; Sounds.dominoLockKind(double); Sounds.markLocal("lock"); act(conn, "domino", jsonOf("type" to "lock", "double" to double)) }
                BarChoices("قفلة: عادي أو دبل؟", listOf("قفلة عادي" to { lock(false) }, "قفلة دبل" to { lock(true) }))
            }
            // فاز فريقك بالصكة: تختار من يبدأ (أنت أو شريكك)
            else if (d.starterOptions.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.starterOptions.forEach { (seat, text) ->
                        RowButton(text, { act(conn, "domino", jsonOf("type" to "starter", "starter" to seat)) }, modifier = Modifier.weight(1f), primary = true)
                    }
                }
            } else if (d.phase == "playing") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // زر «قفلة» ثابت طول اللعب: تعلنها في دورك قبل ما تلعب الحجر اللي يسدّ (عادي أو دبل)، وما تنلغي
                    val lockLabel = when (d.myLockCall) { "double" -> "قفلة دبل معلنة"; "normal" -> "قفلة معلنة"; else -> "قفلة" }
                    RowButton(lockLabel, {
                        when {
                            d.myLockCall != null -> Announcer.announceNow("أعلنت القفلة، العب حجرك")
                            d.canLock -> { Sounds.dominoLock(); chooseSide = null; lockAsk = true }
                            !d.myTurn -> Announcer.announceNow("القفلة بس في دورك")
                            else -> Announcer.announceNow(d.lockText.ifEmpty { "ما تقدر تعلن قفلة الحين" })
                        }
                    }, modifier = Modifier.weight(1f))
                    // «سحب» و«جلا» ثابتين طول الصكة (ما يطلعون ويختفون مع الدور فيقفز مؤشر قارئ الشاشة):
                    // الضغط في غير وقتها يقول ليش. «سحب» ثابت حتى لو خلص البنك (عشان ما تتحرك الأزرار)
                    RowButton("سحب من البنك", {
                        when {
                            d.boneyard <= 0 && !d.canDraw -> Announcer.announceNow("البنك فاضي")
                            !d.myTurn -> Announcer.announceNow("ليس دورك")
                            d.canDraw -> { Announcer.interruptNextEvents(); act(conn, "domino", jsonOf("type" to "draw")) }
                            else -> Announcer.announceNow("ما تحتاج تسحب، عندك قطعة تصلح")
                        }
                    }, modifier = Modifier.weight(1f), primary = true)
                    RowButton("جلا", { if (d.myTurn && d.canPass) Announcer.interruptNextEvents(); dominoJala(conn, d) }, modifier = Modifier.weight(1f), primary = true)
                }
            }
        }
    }

}

/** سجل الدومينو: حركات كل جولة بالترتيب، تتنقل بين الجولات (يبدأ من الجولة الحالية) */
@Composable
fun DominoLogDialog(d: DominoView, onClose: () -> Unit) {
    var page by remember { mutableStateOf(d.log.lastIndex.coerceAtLeast(0)) }
    val entry = d.log.getOrNull(page)
    val current = page == d.log.lastIndex
    MajliskDialog(if (entry == null) "السجل" else "سجل الجولة ${entry.first}${if (current) " (الحالية)" else ""}", onClose, onBack = onClose) {
        val lines = entry?.second.orEmpty()
        if (lines.isEmpty()) Note(if (entry == null) "ما فيه حركات بعد." else "ما انلعبت حجار في هذه الجولة بعد.")
        lines.forEach { Text(it, color = Palette.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth()) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page > 0) SecondaryButton("الجولة السابقة", { page-- }, modifier = Modifier.weight(1f), fill = true)
            if (page < d.log.lastIndex) SecondaryButton("الجولة التالية", { page++ }, modifier = Modifier.weight(1f), fill = true)
        }
    }
}

// ═════════════ الجاكارو ═════════════

private val JK_COLORS = listOf(Color(0xFFD4AF37), Color(0xFFC0392B), Color(0xFF2E86DE), Color(0xFF27AE60))
private val JK_COLOR_NAMES = listOf("الذهبي", "الأحمر", "الأزرق", "الأخضر")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JackarooBoard(v: TableView, j: JackarooView, conn: TableConnection, isOwner: Boolean, modifier: Modifier = Modifier) {
    val mySeat = v.mySeat
    val names = names(v)
    // (demo-keys للصور: أول ورقة مختارة)
    var picked by remember { mutableStateOf(if (com.majlisk.app.BuildConfig.DEBUG && v.id == "demo-keys") j.hand.first() else null as JackarooHandCard?) }
    // تغيرت اللعبة (راح الدور أو انلعبت): الاختيار المفتوح ينقفل
    LaunchedEffect(j.moveSig, j.myTurn) { if (!(com.majlisk.app.BuildConfig.DEBUG && v.id == "demo-keys")) picked = null }
    val playMove = { h: JackarooHandCard, m: com.majlisk.app.model.JackarooMove ->
        picked = null; if (Announcer.readerOn) Announcer.interruptNextEvents(); act(conn, "jackaroo", jsonOf("type" to "play", "card" to h.card.json(), "move" to m.move))
    }
    var sevenPos by remember { mutableStateOf(0) }
    var sevenClosed by remember { mutableStateOf(0) }
    // أماكن الأحجار (من فوق لتحت): أحجارك أولاً ثم كل لاعب
    var posOpen by remember { mutableStateOf(false) }
    if (posOpen) {
        MajliskDialog("أماكن الأحجار", { posOpen = false }, onBack = { posOpen = false }) {
            jackarooPositions(j, mySeat).forEach { (title, color, lines) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).background(JK_COLORS.getOrElse(color) { Palette.gold }, RoundedCornerShape(6.dp)))
                    Text("$title، ${JK_COLOR_NAMES.getOrElse(color) { "" }}", color = Palette.goldSoft, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                }
                lines.forEach { Text(it, color = Palette.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth()) }
            }
        }
    }
    val myTeam = (mySeat ?: 0) % 2
    // الجهات على الشاشة: ٠ أنت تحت، ١ يسار، ٢ فوق (شريكك)، ٣ يمين
    val at = { k: Int -> ((mySeat ?: 0) + k) % 4 }

    // سحب بإصبعين: من اليمين لليسار = أحجار الخصم، من اليسار لليمين = أحجارك،
    // من تحت لفوق = الدور عند مين، من فوق لتحت = قائمة أماكن الأحجار
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().wide(16.dp).heightIn(min = 300.dp).twoFingerSwipes {
        when (it) {
            SwipeDir.Left -> Announcer.announceNow(j.oppText.ifEmpty { j.boardText })
            SwipeDir.Right -> Announcer.announceNow(j.mineText)
            SwipeDir.Up -> Announcer.announceNow(jackarooTurnText(v, j))
            SwipeDir.Down -> posOpen = true
        }
    }) {
        // كل المقاسات من مساحة الشاشة بس (مو من حالة اللعب)، فما يتحرك شي وقت اللعب
        val w = maxWidth.value
        val h = maxHeight.value
        val seated = mySeat != null
        val full = w - 6
        val burnH = if (h < 600) 26f else 36f
        val cw = ((h - full - JK_TAG - burnH - JK_BAR - 18) / 1.45f).coerceIn(58f, 84f)
        val handH = if (seated) cw * 1.45f + 12 else 0f
        val area = h - handH - (if (seated) burnH + JK_BAR else 26f)
        // اللي مقابلك في سطر واحد فوق اللوحة، وباقي الطول كله للوحة: عرض الشاشة كامل، وتطول لو فيه مكان
        val headH = 34f
        val boardH = minOf(w * 1.18f, area - headH).coerceAtLeast(160f)
        val boardW = minOf(w, boardH)
        val top = headH + ((area - headH - boardH) / 2).coerceAtLeast(0f)
        val left = (w - boardW) / 2
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(area.dp).zIndex(1f), contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft) {
                // اللوحة: للعين فقط، لمسها ما يقرأ شي (أماكن الأحجار بالإيماءات)
                Box(Modifier.absoluteOffset(left.dp, top.dp).size(boardW.dp, boardH.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { drawJackaroo(j, mySeat ?: 0) }
                    // أوراق اللفة الحالية في وسط الطاولة (تنمسح مع كل لفة جديدة)
                    val pw = boardW * 0.12f
                    val n = j.centerCards.size
                    j.centerCards.forEachIndexed { i, c ->
                        val t = i - (n - 1) / 2f
                        CardFaceBox(c.face, Modifier.absoluteOffset((t * pw * 0.36f).dp).graphicsLayer { rotationZ = t * 9f }.size(pw.dp, (pw * 1.45f).dp), 4.dp)
                    }
                }
                val tag = @Composable { k: Int, x: Float, y: Float, compact: Boolean ->
                    val o = at(k)
                    if (o in j.active) Box(Modifier.absoluteOffset((x - (if (compact) 75 else 38)).dp, y.dp).width(if (compact) 150.dp else 76.dp), contentAlignment = Alignment.TopCenter) {
                        JkTag(v, j, o, if (o == mySeat) "أنت" else names.getOrElse(o) { "" }, compact)
                    }
                }
                tag(2, w / 2, top - headH, true)
                // لو اللوحة أضيق من الشاشة (جوال قصير) اللاعبين يطلعون برا عنها وما يغطونها
                val edge = maxOf(38f, left - 20)
                tag(1, edge, top - 30, false)
                tag(3, w - edge, top - 30, false)
                tag(0, w - edge, minOf(top + boardH - JK_TAG + 20, area - JK_TAG), false)
                // نافذة الفوز فوق اللوحة (ما تغيّر طول الشاشة)
                if (j.phase == "over") Box(Modifier.absoluteOffset(0.dp, top.dp).size(w.dp, boardH.dp), contentAlignment = Alignment.Center) {
                    val win = j.winnerTeam ?: 0
                    val wonText = if (!j.teams) (if (j.winner == mySeat && mySeat != null) "🎉 فزت!" else "فاز ${names.getOrElse(j.winner ?: 0) { "" }}")
                        else if (mySeat == null) "فاز فريق ${names[win]} و${names[win + 2]}" else if (win == myTeam) "🎉 فاز فريقك!" else "فاز الفريق الآخر"
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .background(Color(0xEE0B1A14), RoundedCornerShape(18.dp))
                            .border(1.5.dp, Palette.gold, RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(wonText, color = Palette.goldSoft, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (isOwner) NewMatchButton("لعبة جديدة", v, conn)
                    }
                }
            }
            if (seated) {
                // سطر محجوز دائماً فوق أوراقك: «احرق ورقة» نص يطلع لما تكون الورقة اللي تختارها بتنحرق
                // (أحد لعب عليك ١٠، أو ما عندك لعب) ويختفي بعدها. ومعه وش المطلوب للسبعة واختيار الحركة
                Box(Modifier.fillMaxWidth().height(burnH.dp), contentAlignment = Alignment.Center) {
                    Text("أوراقك${if (j.burning) "، اختر ورقة لحرقها" else ""}", color = Color.Transparent, modifier = Modifier.size(1.dp).semantics { heading() })
                    if (j.burning) Box(
                        Modifier.clearAndSetSemantics { }.height((burnH - 4).dp)
                            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFE8432F), Color(0xFFA81C10))), RoundedCornerShape(50))
                            .border(2.dp, Color(0xFFFFD86B), RoundedCornerShape(50)).padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("🔥 احرق ورقة", color = Color.White, fontSize = if (burnH > 32) 19.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    val ask = j.seven?.let { if (it.moved != null) "اختر الحجر اللي يمشي ${it.left}" else "اختر الحجر" } ?: picked?.ask(v.optComplex)
                    if (!j.burning && ask != null) Text(ask, color = Palette.goldSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
                }
                // مكان الأوراق محجوز (حتى لما تخلص أوراقك آخر اللفة) فاللوحة فوقها ما تكبر وتصغر.
                // وكل ورقة عنصر مربوط بمكانها (مثل البلوت): تلعب ورقة فيبقى المؤشر مكانه وما يقفز
                val slotFocus = remember { mutableMapOf<Int, FocusRequester>() }
                var playedPos by remember { mutableStateOf<Int?>(null) }
                val handSize = j.hand.size
                LaunchedEffect(handSize) {
                    val p = playedPos ?: return@LaunchedEffect
                    playedPos = null
                    if (p >= handSize && handSize > 0 && Announcer.readerOn) { delay(50); runCatching { slotFocus[handSize - 1]?.requestFocus() } }
                }
                // قفلت أزرار السبعة: المؤشر يرجع لأوراقك
                LaunchedEffect(sevenClosed) { if (sevenClosed > 0) { delay(350); runCatching { slotFocus[minOf(sevenPos, slotFocus.size - 1)]?.requestFocus() } } }
                val played: (Int) -> Unit = { i -> if (Announcer.readerOn) { Announcer.interruptNextEvents(); playedPos = i } }
                val step = if (handSize > 1) minOf(cw + 5, (w - 20 - cw) / (handSize - 1)) else 0f
                // قائمة أرقام السبعة فوق أوراقك: القارئ يمشي عليها بس، والأوراق ترجع له لما تتسكر
                var sevenOpen by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxWidth().height(handH.dp).then(if (sevenOpen) Modifier.clearAndSetSemantics { } else Modifier), contentAlignment = Alignment.TopCenter) {
                    j.hand.forEachIndexed { i, h2 ->
                        androidx.compose.runtime.key(i) {
                            val fr = remember { FocusRequester() }
                            DisposableEffect(Unit) {
                                slotFocus[i] = fr
                                onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                            }
                            // الورقة الأولى يمين بالعربي (مثل قبل)، ولو تراكبت يبان رقم كل ورقة (زاويتها اليسار)
                            val t = (i - (handSize - 1) / 2f) * (if (com.majlisk.app.i18n.I18n.rtl) -1 else 1)
                            val shape = RoundedCornerShape(7.dp)
                            Box(
                                Modifier.absoluteOffset((t * step).dp, 0.dp).zIndex(t).size(cw.dp, handH.dp)
                                    .focusRequester(fr)
                                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Button) {
                                        picked = null
                                        when {
                                            !j.myTurn -> Announcer.announceNow("ليس دورك")
                                            j.seven != null -> Sounds.illegal() // السبعة على الأرض: كمّلها أول
                                            j.burning -> { played(i); act(conn, "jackaroo", jsonOf("type" to "burn", "card" to h2.card.json())) }
                                            h2.moves.isEmpty() -> Sounds.illegal() // صوت «ما تنلعب» بس، بدون كلام (مثل البلوت)
                                            // (حركة وحدة وتاكل حجرك: تطلع لك تحت أول، ما تنلعب على طول)
                                            h2.moves.size == 1 && !h2.moves[0].eatsOwn -> { played(i); act(conn, "jackaroo", jsonOf("type" to "play", "card" to h2.card.json(), "move" to h2.moves[0].move)) }
                                            // السبعة تنزل على الأرض عند الكل (بلا تراجع)، وبعدها تختار الأحجار
                                            h2.card.rank == "7" -> { sevenPos = i; act(conn, "jackaroo", jsonOf("type" to "play", "card" to h2.card.json(), "move" to jsonOf("kind" to "open"))) }
                                            else -> { playedPos = i; picked = h2 }
                                        }
                                    }
                                    .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(h2.card.spoken(v.optComplex)) },
                            ) {
                                // الميلان للرسم بس، ومربع قارئ الشاشة مستقيم على الجزء الظاهر من الورقة
                                Box(Modifier.absoluteOffset(0.dp, (2 + kotlin.math.abs(t) * 2.5f).dp).size(cw.dp, (cw * 1.45f).dp).graphicsLayer { rotationZ = t * 2.5f }) {
                                    CardFaceBox(h2.card.face, Modifier.fillMaxSize(), 7.dp)
                                    if (j.myTurn && !h2.usable && !j.burning) Box(Modifier.fillMaxSize().background(Color(0x66000000), shape))
                                    if (h2.usable || j.burning) Box(Modifier.fillMaxSize().border(3.dp, Palette.gold, shape))
                                }
                            }
                        }
                    }
                }
                // تحت أوراقك: لوحة الأزرار (أحجار السبعة، أو اختيار الحركة) مكانها محجوز دايماً
                Box(Modifier.zIndex(2f)) { ButtonsBar(wide = false) {
                    val k = j.seven
                    val h = picked?.takeIf { it.moves.size <= BAR_MOVES }
                    if (k != null) JackarooSeven(j, k, open = com.majlisk.app.BuildConfig.DEBUG && v.id == "demo-seven", listOpen = { sevenOpen = it }) { m, done ->
                        act(conn, "jackaroo", jsonOf("type" to "play", "card" to JackarooCard("7", j.pile.lastOrNull()?.suit.orEmpty()).json(), "move" to m))
                        if (done) sevenClosed++
                    } else if (h != null) JackarooMoves(h.ask(v.optComplex), h.moves) { m -> playMove(h, m) }
                } }
            }
        }
    }

    // حركات كثيرة (تبديل الولد مع أي حجر): قائمة، وغيرها يطلع تحت في لوحة الأزرار
    picked?.takeIf { it.moves.size > BAR_MOVES }?.let { h ->
        MajliskDialog("${h.card.spoken(v.optComplex)}: اختر الحركة", { picked = null }, onBack = { picked = null }) {
            h.moves.forEach { m -> PrimaryButton(m.text, { playMove(h, m) }) }
        }
    }
}

/** السطر فوق أوراقك: وش تختار (البنت السوداء: ورقة من أوراق اللي بعدك) */
private fun JackarooHandCard.ask(complex: Boolean): String =
    if (moves.isNotEmpty() && moves.all { it.move.optString("kind") == "discardNext" }) "احرق ورقة من أوراق ${moves[0].text.substringAfter(" من أوراق ")}"
    else "${card.spoken(complex)}: اختر الحركة"

/** أكثر عدد حركات تطلع في لوحة الأزرار */
private const val BAR_MOVES = 6

/** ارتفاع بطاقة اللاعب حول لوحة الجاكارو (الصورة والاسم وعدد أحجار الأمان) */
private const val JK_TAG = 82f

/** لوحة الأزرار تحت الأوراق (نفس ButtonsBar) */
private const val JK_BAR = 58f

/** تعريض العنصر برا هوامش الصفحة من الجهتين */
internal fun Modifier.wide(pad: androidx.compose.ui.unit.Dp) = layout { m, c ->
    val e = pad.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + e * 2, maxWidth = c.maxWidth + e * 2))
    layout(c.maxWidth, p.height) { p.place(-e, 0) }
}

/** ورقة الجاكارو بصورتها الحقيقية (وجهها وإطارها من المظهر) */
private val com.majlisk.app.model.JackarooCard.face get() = com.majlisk.app.model.Card(suit, rank)

/** لاعب حول اللوحة: صورته بلونه (والمؤقت فوقها وقت دوره)، واسمه، وكم حجر دخّل منطقة الأمان. مقاسه ثابت */
@Composable
private fun JkTag(v: TableView, j: JackarooView, o: Int, who: String, compact: Boolean) {
    val turn = j.turn == o && j.phase == "playing"
    val color = JK_COLORS[o]
    val face = @Composable {
        val s = if (compact) 26.dp else 36.dp
        Box(Modifier.size(s + 8.dp).background(if (turn) Palette.gold.copy(alpha = 0.35f) else Color(0x66000000), RoundedCornerShape(50))
            .border(2.5.dp, if (turn) Color.Transparent else color, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            TurnAvatar(v, o, turn, v.seatUids.getOrNull(o), v.seats.getOrNull(o)?.username ?: who, s)
        }
    }
    val name = @Composable {
        Box(Modifier.background(if (turn) Palette.gold else Color(0xCC000000), RoundedCornerShape(50)).border(1.5.dp, if (turn) Palette.gold else color, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 1.dp)) {
            Text(who, color = if (turn) Color(0xFF1A1206) else Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
    val safe = @Composable {
        Text("${j.safeOf(o)}/4", color = color, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 2f), 4f)))
    }
    val m = Modifier.clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$who${lvlSay(v, o)}، ${JK_COLOR_NAMES[o].removePrefix("ال")}، ${j.safeOf(o)} من 4${if (turn) "، عليه الدور" else ""}") }
    if (compact) Row(m.height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { face(); Box(Modifier.weight(1f, fill = false)) { name() }; safe() }
    else Column(m.height(JK_TAG.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) { face(); name(); safe() }
}

/** حجم لوحة اللودو والجاكارو: يتكيّف مع طول شاشة الجوال، فتكفي الطاولة كلها صفحة وحدة بلا تمرير */
@Composable
private fun boardSide(full: Int): androidx.compose.ui.unit.Dp {
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    return minOf(full, maxOf(170, h - 550)).dp
}

/** لوحة اللودو أكبر (شلنا النرد الكبير اللي تحتها): تاخذ عرض الشاشة لو فيه مكان بالطول */
@Composable
internal fun ludoSide(readerRoom: Boolean = false): androidx.compose.ui.unit.Dp {
    // نفس المقاس دايماً (مع قارئ الشاشة وبدونه): مكان أزرار الأحجار فوق الميكروفون محجوز من الفراغ اللي تحت اللوحة
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    return minOf(440, maxOf(180, h - 440)).dp
}

/** قطع الدومينو على الطاولة: أصغر شوي في الجوالات القصيرة */
@Composable
private fun dominoUnit(): Float = if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 740) 15f else 18f

/** الدور عند مين في الجاكارو */
private fun jackarooTurnText(v: TableView, j: JackarooView): String {
    val names = names(v)
    val me = v.mySeat
    if (j.phase == "over") {
        val w = j.winnerTeam ?: 0
        return if (me != null) (if (w == me % 2) "انتهت اللعبة، فاز فريقك" else "انتهت اللعبة، فاز الفريق الآخر")
        else "انتهت اللعبة، فاز فريق ${names[w]} و${names[w + 2]}"
    }
    if (j.turn == me) return if (j.burning) "دورك، ما عندك لعب صالح، احرق ورقة" else "دورك"
    return "الدور عند ${names.getOrElse(j.turn) { "" }}"
}

/**
 * "أحجار فلان: 1 في البيت، 2 على المسار، باقي له…" ← العنوان وسطر لكل حجر
 * (الفاصل بين الأحجار فاصلة بعدها رقم الحجر، لأن وصف المكان نفسه فيه فواصل)
 */
private fun splitMarbles(text: String): Pair<String, List<String>> {
    val i = text.indexOf(": ")
    if (i < 0) return text to emptyList()
    val lines = text.substring(i + 2).split(Regex("، (?=\\d)")).filter { it.isNotBlank() }.map { "حجر $it" }
    return text.substring(0, i) to lines
}

/** أماكن الأحجار: أحجارك أولاً (أو أحجار شريكك لو تلعب بها)، ثم باقي اللاعبين بترتيب اللعب */
private fun jackarooPositions(j: JackarooView, mySeat: Int?): List<Triple<String, Int, List<String>>> {
    val all = j.boardText.split(". ")
    val out = mutableListOf<Triple<String, Int, List<String>>>()
    if (mySeat != null) {
        val (title, lines) = splitMarbles(j.mineText)
        out += Triple(title, if (title.startsWith("أحجارك") || !j.teams) mySeat else (mySeat + 2) % 4, lines)
    }
    val start = mySeat ?: 0
    for (k in 0 until 4) {
        val seat = (start + k) % 4
        val idx = j.active.indexOf(seat)
        if (seat == mySeat || idx < 0 || idx >= all.size) continue
        val (title, lines) = splitMarbles(all[idx])
        out += Triple(title, seat, lines)
    }
    return out
}

/**
 * مفاتيح الشكل: true = الجديد. لو ما عجبك، false يرجّع الشكل القديم كما كان بالضبط
 * (اللودو: أحجار مسطحة تنقل لمكانها مباشرة)
 */
const val LUDO_3D = true

/**
 * لوحة الجاكارو الثمانية: لكل لاعب ١٩ خانة على جهته، وخانة البداية عليها حلقة بلونه.
 * أماكن خانات جهة اللاعب اللي تحت (الوحدة = المسافة بين خانتين، والمركز صفر)، وباقي الجهات بالتدوير
 */
private val JK_HOLES = listOf(
    -1f to 10.5f, -2f to 10.5f, -2f to 9.5f, -2f to 8.5f, -2f to 7.5f, -2f to 6.5f, -2f to 5.5f,
    -2.75f to 4.8f, -3.45f to 4.12f, -4.12f to 3.45f, -4.8f to 2.75f,
    -5.5f to 2f, -6.5f to 2f, -7.5f to 2f, -8.5f to 2f, -9.5f to 2f, -10.5f to 2f, -10.5f to 1f, -10.5f to 0f,
)
/** مكان رقم الخانة بالنسبة لها */
private fun jkNum(i: Int): Pair<Float, Float> = when (i) {
    0 -> 0f to 0.86f
    in 1..6 -> -0.92f to 0f
    in 7..10 -> 0.62f to -0.58f
    11 -> -0.15f to 0.86f // بعيد شوي عن الخانة اللي قبلها
    in 12..16 -> 0f to 0.86f
    else -> -0.86f to 0f
}
private val JK_LANE = listOf(-1f to 9.9f, -1f to 6.3f, -0.45f to 5.65f, 0.45f to 5.65f, 1f to 6.3f, 1f to 9.9f)
private val JK_YARD_SPOTS = listOf(0f to -0.85f, 0.95f to 0f, 0f to 0.85f, -0.95f to 0f)

/** تدوير ربع لفة مع عقارب الساعة على الشاشة، k مرات */
private fun jkRot(x: Float, y: Float, k: Int): Pair<Float, Float> {
    var a = x; var b = y
    repeat(((k % 4) + 4) % 4) { val t = a; a = -b; b = t }
    return a to b
}

private fun DrawScope.drawJackaroo(j: JackarooView, bottom: Int) {
    // لوحة غير الحجم المعتاد (١٩ خانة لكل لاعب): الرسم الدائري القديم
    if (j.segment != JK_HOLES.size) return drawJackarooRound(j, bottom)
    // اللوحة أطول من عرضها لو الشاشة تسمح: المسافات بالطول أوسع، والخانات والأحجار دوائر دايماً
    val u = size.width / 24.7f; val uy = size.height / 24.7f
    fun at(p: Pair<Float, Float>, k: Int = 0): Offset { val (x, y) = jkRot(p.first, p.second, k); return Offset(center.x + x * u, center.y + y * uy) }
    val rk = { seat: Int -> (seat - bottom + 4) % 4 }
    fun yard(i: Int) = (-5.35f + JK_YARD_SPOTS[i % 4].first) to (8f + JK_YARD_SPOTS[i % 4].second)
    // ألوان اللوحة (من المظهر): وجهها، وإطارها، وعمق الخانات، والخطوط والأرقام
    val c = com.majlisk.app.data.Look.jk
    val line = c[6]
    val diag = { a: Color, b: Color -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(a, b), Offset.Zero, Offset(size.width, size.height)) }
    fun octagon(r: Float) = Path().apply {
        for (i in 0 until 8) {
            val a = Math.toRadians(22.5 + 45.0 * i); val rr = r / cos(Math.toRadians(22.5)).toFloat()
            val q = Offset(center.x + rr * u * cos(a).toFloat(), center.y + rr * uy * sin(a).toFloat())
            if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
        }
        close()
    }
    drawPath(octagon(12.35f), diag(c[2], c[3]))
    drawPath(octagon(12.18f), Color(0x55000000), style = Stroke(u * 0.08f))
    val face = octagon(12.02f)
    drawPath(face, diag(c[0], c[1]))
    // عروق الخشب
    clipPath(face) {
        for (i in 0 until 26) {
            val y = i * size.height / 25; val W = size.width
            drawPath(Path().apply { moveTo(0f, y); cubicTo(W * 0.3f, y + ((i * 37) % 13 - 6) * u * 0.07f, W * 0.6f, y - ((i * 23) % 15 - 7) * u * 0.07f, W, y + ((i * 11) % 9 - 4) * u * 0.07f) },
                line.copy(alpha = 0.12f), style = Stroke(u * (0.07f + i % 3 * 0.04f)))
        }
    }
    drawPath(face, Color(0x88000000), style = Stroke(u * 0.12f))
    // خانة محفورة: ظل غامق من فوق، وقاعها أفتح تحت، وحافة تلمع من تحت
    fun drawHole(p: Offset, r: Float = 0.45f) {
        drawCircle(Color.White.copy(alpha = 0.38f), r * u * 1.08f, p + Offset(0f, u * 0.07f))
        drawCircle(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c[4], c[5]), p.y - r * u, p.y + r * u), r * u, p)
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to Color.Transparent, 0.62f to Color.Transparent, 1f to Color(0xB3000000), center = p + Offset(0f, r * u * 0.22f), radius = r * u * 1.22f), r * u, p)
    }
    fun marble(color: Color, p: Offset) {
        val r = 0.56f * u; val q = p - Offset(0f, u * 0.06f)
        drawOval(Color(0x77000000), Offset(p.x - r, p.y + r * 0.25f), Size(r * 2, r * 1.05f))
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to Color.White, 0.3f to color, 1f to Color.Black, center = Offset(q.x - r * 0.3f, q.y - r * 0.4f), radius = r * 1.75f), r, q)
    }
    val num = android.graphics.Paint().apply {
        isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = u * 0.7f
        typeface = android.graphics.Typeface.DEFAULT_BOLD; color = android.graphics.Color.argb(255, (line.red * 255).toInt(), (line.green * 255).toInt(), (line.blue * 255).toInt())
    }
    // جهة كل لاعب: الخانات وأرقامها (رقم ثابت للجميع، نفس الرقم في الإعلانات)، والبيت ومنطقة الأمان
    for (seat in 0..3) {
        val k = rk(seat)
        val active = seat in j.active
        val color = JK_COLORS[seat]
        JK_HOLES.forEachIndexed { i, h ->
            val p = at(h, k)
            // القاعدة (خانة النزول): الخانة الثانية من جهة اللاعب، بعد مدخل منطقة الأمان
            if (i == 1 && active) {
                drawCircle(Color(0x99000000), 0.62f * u, p, style = Stroke(u * 0.3f))
                drawCircle(color, 0.62f * u, p, style = Stroke(u * 0.18f))
            }
            drawHole(p)
            val (dx, dy) = jkNum(i)
            val t = at((h.first + dx) to (h.second + dy), k)
            // رقم خانة البداية واللي قبلها بين الخانة والإطار: أصغر شوي عشان ما يطلع برا
            num.textSize = u * (if (i == 0 || i > 16) 0.6f else 0.7f)
            drawContext.canvas.nativeCanvas.drawText("${(seat * j.segment + i).let { if (it == 0) j.segment * 4 else it }}", t.x, t.y + num.textSize * 0.35f, num)
        }
        if (!active) continue
        val lane = Path().apply { JK_LANE.forEachIndexed { i, q -> val p = at(q, k); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val round = { w: Float -> Stroke(u * w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round) }
        drawPath(lane, Color(0x99000000), style = round(0.36f))
        drawPath(lane, color, style = round(0.22f))
        for (i in 0 until 4) { drawHole(at(0f to 9.5f - i, k)); drawHole(at(yard(i), k)) }
    }
    // الوسط: حلقة ذهبية وسهم لجهة صاحب الدور
    val gold = Color(0xFFE2BE62)
    if (j.phase == "playing") {
        val k = rk(j.turn)
        drawPath(Path().apply { listOf(-1.4f to 3f, 1.4f to 3f, 0f to 4.8f).forEachIndexed { i, q -> val p = at(q, k); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, gold)
    }
    drawCircle(c[1], 3.4f * u, center)
    drawCircle(gold, 3.4f * u, center, style = Stroke(u * 0.24f))
    drawCircle(line.copy(alpha = 0.5f), 2.9f * u, center, style = Stroke(u * 0.07f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(u * 0.4f, u * 0.33f))))
    // الأحجار
    for (o in j.active) j.marbles.getOrNull(o).orEmpty().forEachIndexed { i, m ->
        marble(JK_COLORS[o], when (m.zone) {
            "track" -> at(JK_HOLES[m.pos % j.segment], rk(m.pos / j.segment))
            "safe" -> at(0f to 9.5f - m.pos.coerceIn(0, 3), rk(o))
            else -> at(yard(i), rk(o))
        })
    }
}

/** الرسم الدائري القديم (للوحة بعدد خانات مختلف) */
private fun DrawScope.drawJackarooRound(j: JackarooView, bottom: Int) {
    val k = size.minDimension / 320f
    val L = j.segment * 4
    val c = 160f; val R = 130f
    val start = { o: Int -> o * j.segment + 1 }
    val base = start(bottom)
    fun at(pos: Float, r: Float = R): Offset {
        val a = PI / 2 + 2 * PI * (pos - base) / L
        return Offset((c + r * cos(a)).toFloat() * k, (c + r * sin(a)).toFloat() * k)
    }
    drawCircle(Color(0xFF0B241B), (R + 30) * k, Offset(c * k, c * k))
    drawCircle(Color(0x33D4AF37), (R + 30) * k, Offset(c * k, c * k), style = Stroke(1f * k))
    for (p in 0 until L) {
        val owner = (0..3).firstOrNull { start(it) == p && it in j.active }
        drawCircle(if (owner != null) JK_COLORS[owner] else Color(0x33FFFFFF), (if (owner != null) 6f else 3.5f) * k, at(p.toFloat()))
        // رقم الخانة (ثابت للجميع، نفس الرقم اللي ينقال في الإعلان) داخل الدائرة جنب كل نقطة
        val tp = at(p.toFloat(), R - 12)
        drawContext.canvas.nativeCanvas.drawText("${if (p == 0) L else p}", tp.x, tp.y + 2.3f * k, android.graphics.Paint().apply {
            isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = 6.5f * k
            color = android.graphics.Color.argb(190, 255, 255, 255)
        })
    }
    for (o in j.active) {
        for (s in 0 until 4) drawCircle(JK_COLORS[o], 5f * k, at((start(o) - 1).toFloat(), R - 16 - s * 14), style = Stroke(1.5f * k))
        j.marbles.getOrNull(o).orEmpty().forEachIndexed { i, m ->
            val p = when (m.zone) {
                "track" -> at(m.pos.toFloat())
                "safe" -> at((start(o) - 1).toFloat(), R - 16 - m.pos * 14)
                else -> at(start(o) + 3 + i * 1.6f, R + 18)
            }
            val alpha = if (m.zone == "home") 0.55f else 1f
            drawCircle(JK_COLORS[o].copy(alpha = alpha), 7f * k, p)
            drawCircle(Color(0xAA000000), 7f * k, p, style = Stroke(1.5f * k))
        }
    }
}

// ═════════════ لودو ═════════════

// ترتيب الألوان مع ترتيب اللعب: أحمر ← أزرق ← أصفر ← أخضر (الفرق: أحمر+أصفر ضد أزرق+أخضر)
private val LUDO_COLORS = listOf(Color(0xFFD9453B), Color(0xFF2F7FD8), Color(0xFFE6B422), Color(0xFF2EA661))
private val LUDO_COLOR_NAMES = listOf("الأحمر", "الأزرق", "الأصفر", "الأخضر")

@Composable
fun LudoBoard(v: TableView, l: LudoView, conn: TableConnection, isOwner: Boolean) {
    val mySeat = v.mySeat
    val names = names(v)
    val partner = if (mySeat == null) -1 else (mySeat + 2) % 4
    // آخر رمية لكل لاعب (نرد صغير جنب اسمه)، نتذكرها من الحالات اللي توصل
    val rolls = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    // عدّاد رميات لكل لاعب: يزيد مع كل رمية جديدة فيتدحرج نرده
    val rollTicks = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    val prev = remember { arrayOf<Any?>(null, null, null, 0) } // المرحلة، الدور، آخر حركة، عدّاد الرميات
    androidx.compose.runtime.LaunchedEffect(l.moveSig) {
        // السيرفر الجديد يرسل آخر رمية مع عدّادها: النرد الجديد يطلع على طول ويحل محل القديم
        if (l.rollSeq > 0) {
            val pSeq = prev[3] as Int
            if (l.rollSeq != pSeq && l.rolledSeat != null && l.rolledValue != null) {
                rolls[l.rolledSeat] = l.rolledValue
                if (pSeq != 0) rollTicks[l.rolledSeat] = (rollTicks[l.rolledSeat] ?: 0) + 1
            }
            prev[0] = l.phase; prev[1] = l.turn; prev[2] = l.lastSig; prev[3] = l.rollSeq
            return@LaunchedEffect
        }
        val (pPhase, pTurn, pLast) = Triple(prev[0] as String?, prev[1] as Int?, prev[2] as String?)
        if (l.phase == "move" && l.dice != null && (pPhase != "move" || pTurn != l.turn)) {
            rolls[l.turn] = l.dice; rollTicks[l.turn] = (rollTicks[l.turn] ?: 0) + 1
        } else if (l.lastSeat != null && l.lastRoll != null && l.lastSig != pLast && pPhase != "move" && pPhase != null) {
            rolls[l.lastSeat] = l.lastRoll; rollTicks[l.lastSeat] = (rollTicks[l.lastSeat] ?: 0) + 1
        } else if (l.lastSeat != null && l.lastRoll != null && rolls[l.lastSeat] == null) rolls[l.lastSeat] = l.lastRoll
        prev[0] = l.phase; prev[1] = l.turn; prev[2] = l.lastSig
    }

    // حركة الأحجار: الحجر يقفز خانة خانة لين يوصل (نفس توقيت نقرات الخطوات)، والمأكول يطير لبيته
    val hops = remember { androidx.compose.runtime.mutableStateMapOf<Pair<Int, Int>, LudoHop>() }
    // ساعة الإطارات (نفس أساس withFrameNanos) عشان الحركة تمشي مع كل إطار بدون تقطيع
    var clock by remember { mutableStateOf(System.nanoTime() / 1_000_000) }
    // آخر حركة حرّكناها على الشاشة، والمرحلة اللي قبلها (عشان نعرف هل الرمية والحركة جو مع بعض)
    var seenSig by remember { mutableStateOf(l.lastSig) }
    val seenPhase = remember { arrayOf(l.phase) }
    // حالة جديدة من السيرفر: لو فيها حركة حجر جديدة نحسب طريقه من الحركة نفسها (من وين لوين)،
    // فالحركة على الشاشة دايماً هي نفس حركة السيرفر ونفس عدد نقرات الصوت
    androidx.compose.runtime.LaunchedEffect(l.moveSig) {
        val wasPhase = seenPhase[0]
        seenPhase[0] = l.phase
        if (l.lastSig == seenSig) return@LaunchedEffect
        seenSig = l.lastSig
        if (!LUDO_3D || l.lastIndex < 0) return@LaunchedEffect
        val now = System.nanoTime() / 1_000_000
        // رمى وتحرك بنفس اللحظة: الحجر يبدأ بعد صوت النرد (نفس توقيت نقرات الخطوات)
        val delayMs = if (wasPhase != "move") 600L else 0L
        val stepMs = (Sounds.STEP_GAP * 1000).toLong()
        val o = l.lastOwner; val i = l.lastIndex
        val path = if (l.lastFrom == -1) listOf(ludoCell(o, i, -1), ludoCell(o, i, l.lastTo)) else (l.lastFrom..maxOf(l.lastFrom, l.lastTo)).map { ludoCell(o, i, it) }
        val hop = LudoHop(path, now + delayMs, stepMs)
        hops[o to i] = hop
        // المأكول: يبقى مكانه لين يوصله اللي أكله، وبعدها يطير لبيته
        for ((co, ci) in l.lastCaptured) hops[co to ci] = LudoHop(listOf(ludoCell(o, i, l.lastTo), ludoCell(co, ci, -1)), hop.end, 520)
    }
    androidx.compose.runtime.LaunchedEffect(hops.size) {
        while (hops.isNotEmpty()) {
            androidx.compose.runtime.withFrameNanos { clock = it / 1_000_000 }
            hops.entries.filter { clock >= it.value.end }.map { it.key }.forEach { hops.remove(it) }
        }
    }
    // قارئ الشاشة شغّال: يبقى كل شي زي ما هو (الإيماءة وأزرار الاختيار)
    val reader = Announcer.readerOn
    // الرقم اللي اختاره (لما يكون عنده أكثر من رقم، مثل ستة وثلاثة): الحجر اللي يلمسه يمشي فيه
    var pickedDie by remember { mutableStateOf<Int?>(null) }
    val doRoll = { act(conn, "ludo", jsonOf("type" to "roll")) }
    // لمس حجر على اللوحة: يتحرك بالرقم المختار (أو أول رقم يقدر يمشيه)
    val tapBoard = { at: Offset, w: Float ->
        if (l.myTurn && l.phase == "move" && l.options.isNotEmpty()) {
            val U = w / 15f
            val movable = l.options.map { it.token }.toSet()
            val hit = ludoTokenPoints(w, l, mySeat ?: 0)
                .filter { it.first == l.movableOwner && it.second in movable }
                .map { it to (it.third - at).getDistance() }
                .filter { it.second < U * 0.9f }
                .minByOrNull { it.second }?.first
            if (hit != null) {
                val opts = l.options.filter { it.token == hit.second }
                val o = opts.firstOrNull { it.die == pickedDie } ?: opts.first()
                pickedDie = null
                act(conn, "ludo", jsonOf("type" to "move", "token" to o.token, "die" to o.die))
            }
        }
    }
    val latestTap = androidx.compose.runtime.rememberUpdatedState(tapBoard)
    // السجل (من فوق لتحت): قائمة فيها كل لاعب وأحجاره في أي خانة، تتنقل فيها
    var logOpen by remember { mutableStateOf(false) }
    if (logOpen) {
        MajliskDialog("أماكن الأحجار", { logOpen = false }, onBack = { logOpen = false }) {
            l.positions.forEach { (name, color, tokens) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).background(LUDO_COLORS.getOrElse(color) { Palette.gold }, RoundedCornerShape(6.dp)))
                    Text("$name، ${LUDO_COLOR_NAMES.getOrElse(color) { "" }}", color = Palette.goldSoft, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                }
                tokens.forEach { Text(it, color = Palette.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth()) }
            }
        }
    }

    // سحب بإصبعين: من فوق لتحت = أماكن الأحجار، من تحت لفوق = الدور عند مين،
    // من اليمين لليسار = آخر رمية نرد، من اليسار لليمين = ترمي النرد مباشرة
    Column(
        Modifier.fillMaxWidth().twoFingerSwipes {
            when (it) {
                SwipeDir.Down -> logOpen = true
                SwipeDir.Up -> Announcer.announceNow(l.turnText)
                SwipeDir.Left -> Announcer.announceNow(l.diceText)
                SwipeDir.Right -> if (l.canRoll) { Announcer.interruptNextEvents(); act(conn, "ludo", jsonOf("type" to "roll")) } else Announcer.announceNow(if (l.myTurn) "اختر الحجر أولاً" else l.turnText)
            }
        },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // اسم كل لاعب عند زاوية لونه في اللوحة، وجنبه نرد بآخر رقم جاه
        val corner = { o: Int ->
            val turns = (3 - (mySeat ?: 0) + 4) % 4
            var p = (YARDS[o].first + 2.5f) to (YARDS[o].second + 2.5f)
            repeat(turns) { p = p.second to 14f - p.first }
            (p.first < 7f) to (p.second < 7f) // (فوق؟، يسار؟)
        }
        // عند كل لون: صورة اللاعب الدائرية واسمه، وجنبها النرد بآخر رقم رماه (يتحرك أول ما يرمي)
        val label: @Composable (Int) -> Unit = { o ->
            val n = names.getOrElse(o) { "" }
            // آخر رمية من السيرفر مباشرة (تتحدث على طول لكل اللاعبين)، وإلا آخر رمية محفوظة له
            val roll = if (l.rollSeq > 0 && l.rolledSeat == o && l.rolledValue != null) l.rolledValue else rolls[o]
            val turn = l.turn == o && l.phase != "over"
            val left = corner(o).second
            // دحرجة النرد مع كل رمية جديدة
            val spin = remember { androidx.compose.animation.core.Animatable(0f) }
            val tick = rollTicks[o] ?: 0
            androidx.compose.runtime.LaunchedEffect(tick) {
                if (tick > 0) { spin.snapTo(0f); spin.animateTo(360f, androidx.compose.animation.core.tween(450)) }
            }
            val mine = o == mySeat && !reader
            // الفردي: مركزه لو خلّص (الأول، الثاني…) — الأخير ما ينكتب له مركز إلا لما تخلص المباراة
            val place = if (l.teams) null else l.finishedOrder.indexOf(o).takeIf { it >= 0 }
            val distinct = l.pool.distinct()
            // رميات هالدور (للي عليه الدور بس)
            val pool = if (turn) l.pool else emptyList()
            // النرد الكبير تضغطه وترمي، وتحته نرد صغير لكل رقم جاك في هالدور (اللي تلعبه يختفي).
            // لك ولو عندك أكثر من رقم: تضغط النرد الصغير وتختار الرقم اللي تلعبه، ثم تلمس الحجر
            val selectable = mine && l.myTurn && l.phase == "move" && distinct.size > 1
            val usable = l.options.map { it.die }.toSet()
            val chosen = pickedDie?.takeIf { it in usable } ?: l.options.firstOrNull()?.die
            val dice: @Composable () -> Unit = {
                val canTap = mine && l.canRoll
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        // النرد الكبير بمقاس ثابت (لما يجي دورك يكبر داخل نفس المكان)
                        Modifier.size(56.dp).wrapContentSize(Alignment.Center).graphicsLayer { rotationZ = spin.value }
                            // النرد نفسه زر الرمي (وقارئ الشاشة يقرأه «ارمِ النرد»)
                            .then(if (canTap) Modifier.border(3.dp, Palette.gold, RoundedCornerShape(10.dp)).padding(3.dp)
                                .clickable(onClickLabel = com.majlisk.app.i18n.tr("ارمِ النرد"), role = androidx.compose.ui.semantics.Role.Button) { doRoll() }
                                .semantics { contentDescription = com.majlisk.app.i18n.tr("ارمِ النرد") } else Modifier),
                    ) { Dice(if (canTap && l.pool.isEmpty()) null else roll, LUDO_COLORS[o], if (canTap) 46 else 40) }
                    // النرد الصغير: مكانه محجوز دائماً (يطلع ويختفي والشاشة ما تتحرك)
                    Row(Modifier.height(32.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        pool.forEach { d ->
                            Box(
                                Modifier.border(2.5.dp, if (selectable && chosen == d) Palette.gold else Color.Transparent, RoundedCornerShape(6.dp)).padding(1.dp)
                                    .graphicsLayer { alpha = if (!selectable || d in usable) 1f else 0.4f }
                                    .then(if (selectable && d in usable) Modifier.clickable { pickedDie = d } else Modifier),
                            ) { Dice(d, LUDO_COLORS[o], if (selectable) 26 else 20) }
                        }
                    }
                }
            }
            // الصورة يسار والنرد يمين مهما كانت لغة التطبيق
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Row(
                Modifier.semantics(mergeDescendants = true) {
                    // وصف ثابت (ما يتغير مع كل رمية أو دور): لو تغيّر والمؤشر عليه، قارئ الشاشة يعيد قراءته ويغطي
                    // على إعلان اللاعب اللي بعدك. الرميات والدور تنسمع بالإعلانات والإيماءات
                    contentDescription = com.majlisk.app.i18n.tr("${if (o == mySeat) "أنت" else n}${lvlSay(v, o)}${if (l.teams && o == partner) "، شريكك" else ""}، ${LUDO_COLOR_NAMES[o]}، وصل ${l.home(o)} من 4${place?.let { "، المركز ${LUDO_PLACES.getOrElse(it) { "${it + 1}" }}" } ?: ""}")
                },
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // الصورة على اليسار والنرد على يمينها (لكل اللاعبين)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    // علامة الدور (الساعة والحلقة الذهبية) على الصورة أول ما يجي دوره، قبل ما يرمي. نفس المقاس
                    Box(
                        Modifier.border(3.dp, if (turn) Color.Transparent else LUDO_COLORS[o], androidx.compose.foundation.shape.CircleShape),
                    ) {
                        TurnAvatar(v, o, turn, v.seatUids.getOrNull(o), n, 50.dp)
                        // المركز فوق الصورة (ما ياخذ مكان ولا يحرك النرد): الأول ذهبي، والأخير أحمر
                        place?.let {
                            val last = l.phase == "over" && it == l.finishedOrder.size - 1
                            Column(Modifier.matchParentSize().background(Color(0x99000000), androidx.compose.foundation.shape.CircleShape).clearAndSetSemantics { },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(if (last) "😞" else if (it == 0) "🏆" else "🏅", fontSize = 16.sp)
                                Text(LUDO_PLACES.getOrElse(it) { "${it + 1}" }, color = if (last) Color(0xFFFF8A80) else if (it == 0) Palette.gold else Palette.goldSoft,
                                    fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("$n${if (o == mySeat) " (أنت)" else if (l.teams && o == partner) " (شريكك)" else ""}", color = Palette.text, fontSize = 13.sp,
                            fontWeight = if (turn) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                            modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                    Text("وصل ${l.home(o)}/4", color = Palette.textDim, fontSize = 11.sp)
                }
                dice()
            }
            }
        }
        val cornerRow: @Composable (Boolean) -> Unit = { top ->
            val here = l.seats.filter { corner(it).first == top }
            if (here.isNotEmpty()) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(Modifier.widthIn(max = 360.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // في الواجهة العربية أول عنصر يصير يمين: نحط لاعب اليمين أولاً
                    Box(Modifier.weight(1f), contentAlignment = androidx.compose.ui.AbsoluteAlignment.CenterRight) { here.firstOrNull { !corner(it).second }?.let { label(it) } }
                    Box(Modifier.weight(1f), contentAlignment = androidx.compose.ui.AbsoluteAlignment.CenterLeft) { here.firstOrNull { corner(it).second }?.let { label(it) } }
                }
            }
        }
        cornerRow(true)
        // اللوحة: للعين فقط، لمسها ما يقرأ شي (أماكن الأحجار بالإيماءات)
        // فوق اللوحة (نافذة منبثقة): الفوز، واختيارات قارئ الشاشة — ما تغيّر طول الشاشة ولا تحركها
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            val movable = if (l.myTurn && l.phase == "move") l.options.map { l.movableOwner to it.token } else emptyList()
            // بدون قارئ الشاشة: تلمس الحجر اللي تبيه ويتحرك
            Canvas(
                Modifier.widthIn(max = ludoSide(mySeat != null)).fillMaxWidth().aspectRatio(1f)
                    // اللمس يستخدم آخر حالة دائماً (ما يعلق على حالة قديمة لو تغيّرت بدون ما تتغير البصمة)
                    .pointerInput(reader) { if (!reader) detectTapGestures { latestTap.value(it, size.width.toFloat()) } },
            ) {
                // وصلت الحركة والطريق لسا ما انحسب (إطار واحد): نرسم الحجر في مكانه القديم بدل ما يطلع في مكان الوصول ويرجع
                val pending = LUDO_3D && l.lastSig != seenSig && l.lastIndex >= 0 && l.tokens.getOrNull(l.lastOwner)?.getOrNull(l.lastIndex) != null
                val shown = if (!pending) l else l.copy(tokens = l.tokens.mapIndexed { o, row -> if (o != l.lastOwner) row else row.mapIndexed { i, p -> if (i == l.lastIndex) l.lastFrom else p } })
                drawLudo(shown, mySeat ?: 0, movable, hops, clock)
            }
        }
            val card = Modifier
                .background(Color(0xEE0B1A14), RoundedCornerShape(18.dp))
                .border(1.5.dp, Palette.gold, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
            if (l.phase == "over") {
                val won = l.winner != null && mySeat != null && (if (l.teams) l.winner == mySeat % 2 else l.winner == mySeat)
                val w = l.winner ?: 0
                Column(card.widthIn(max = 300.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (won) "🎉 فزت!" else if (l.teams) "فاز فريق ${names[w]} و${names[w + 2]}" else "فاز ${names.getOrElse(w) { "" }}",
                        color = Palette.goldSoft, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (isOwner) NewMatchButton("لعبة جديدة", v, conn)
                }
            }
        }
        cornerRow(false)
        // اختيارات قارئ الشاشة عائمة فوق الميكروفون (في شاشة الطاولة): ما تاخذ مكان ولا تحرك الطاولة
    }
}

/**
 * قارئ الشاشة في اللودو: اختيار الحجر (والرقم) تحت نردك وصورتك، فوق الميكروفون على طول.
 * مقاسه ثابت ومحجوز دائماً وقارئ الشاشة شغّال: الطاولة ما تتغير ولا تتحرك.
 * السطر الأول: الأرقام (لو جاك أكثر من رقم)، والثاني: الأحجار الأربعة جنب بعض.
 */
@Composable
fun LudoFloatingChoices(v: TableView, l: LudoView, conn: TableConnection) {
    if (v.mySeat == null || !Announcer.readerOn || l.phase == "over") return
    // عائمة: طولها صفر في الصفحة، وترتسم فوق سطر الميكروفون على طول (تحت اسمك وصورتك)
    Box(
        Modifier.fillMaxWidth().zIndex(1f).layout { m, c ->
            val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            layout(p.width, 0) { p.place(0, -p.height) }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(bottom = 6.dp)
                .background(Color(0xEE0B1A14), RoundedCornerShape(14.dp))
                .border(1.5.dp, Palette.gold, RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) { LudoReaderChoices(l, conn) }
    }
}

@Composable
fun LudoReaderChoices(l: LudoView, conn: TableConnection) {
    var pickedDie by remember { mutableStateOf<Int?>(null) }
    val playing = l.myTurn && l.phase == "move"
    val dice = if (playing) l.options.map { it.die }.distinct() else emptyList()
    val die = pickedDie?.takeIf { it in dice } ?: dice.firstOrNull()
    val opts = if (playing) l.options.filter { it.die == die } else emptyList()
    val cell: @Composable (@Composable () -> Unit) -> Unit = { c -> Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) { c() } }
    // سطرين بمكان ثابت: الأرقام فوق، والأحجار الأربعة تحتها في سطر واحد
    Column(
        Modifier.height(84.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (l.phase == "over") return@Column
        // أكثر من رقم (مثل ستة وستة وأربعة): تختار الرقم اللي تلعبه أول، وبعدين الحجر. مكانه محجوز دائماً
        Row(Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dice.size > 1) dice.forEach { d ->
                cell { com.majlisk.app.ui.SmallButton(if (die == d) "✓$d" else "$d", { pickedDie = d }, primary = die == d, description = "بالـ$d${if (die == d) "، محدد" else ""}", compact = true) }
            }
        }
        // الأحجار الأربعة ثابتة طول اللعب (ما تطلع وتختفي مع الدور فيقفز مؤشر قارئ الشاشة):
        // اللي يتحرك يقول وين بيروح، والباقي يقول ليش ما يتحرك
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in 0 until 4) {
                val o = opts.firstOrNull { it.token == t }
                cell {
                    com.majlisk.app.ui.SmallButton("${t + 1}", {
                        when {
                            o != null -> { pickedDie = null; Announcer.interruptNextEvents(); act(conn, "ludo", jsonOf("type" to "move", "token" to o.token, "die" to o.die)) }
                            !l.myTurn -> Announcer.announceNow("ليس دورك")
                            l.canRoll -> Announcer.announceNow("ارمِ النرد أولاً")
                            else -> Announcer.announceNow("هالحجر ما يتحرك")
                        }
                    }, primary = o != null, description = o?.text ?: "حجر ${t + 1}", compact = true)
                }
            }
        }
    }
}

/** النرد: نقاط للعين، والرقم يُعلن صوتياً */
@Composable
private fun Dice(value: Int?, color: Color, sizeDp: Int = 54) {
    val spots = mapOf(1 to listOf(4), 2 to listOf(0, 8), 3 to listOf(0, 4, 8), 4 to listOf(0, 2, 6, 8), 5 to listOf(0, 2, 4, 6, 8), 6 to listOf(0, 2, 3, 5, 6, 8))
    Canvas(Modifier.size(sizeDp.dp).clearAndSetSemantics { }) {
        val r = size.width * 0.19f
        val look = com.majlisk.app.data.Look.dice
        drawRoundRect(look[0], cornerRadius = CornerRadius(r))
        drawRoundRect(color, cornerRadius = CornerRadius(r), style = Stroke(size.width * 0.055f))
        val on = value?.let { spots[it] }.orEmpty()
        for (i in on) {
            val x = (i % 3 + 0.5f) / 3f * size.width
            val y = (i / 3 + 0.5f) / 3f * size.height
            drawCircle(look[1], size.width * 0.08f, Offset(x, y))
        }
    }
}

// رسم اللوحة (15×15) — نفس خانات النسخة السابقة
private val TRACK_CELLS: List<Pair<Float, Float>> = buildList {
    listOf(1, 2, 3, 4, 5).forEach { add(6f to it.toFloat()) }
    listOf(5, 4, 3, 2, 1, 0).forEach { add(it.toFloat() to 6f) }
    add(0f to 7f)
    listOf(0, 1, 2, 3, 4, 5).forEach { add(it.toFloat() to 8f) }
    listOf(9, 10, 11, 12, 13, 14).forEach { add(6f to it.toFloat()) }
    add(7f to 14f)
    listOf(14, 13, 12, 11, 10, 9).forEach { add(8f to it.toFloat()) }
    listOf(9, 10, 11, 12, 13, 14).forEach { add(it.toFloat() to 8f) }
    add(14f to 7f)
    listOf(14, 13, 12, 11, 10, 9).forEach { add(it.toFloat() to 6f) }
    listOf(5, 4, 3, 2, 1, 0).forEach { add(8f to it.toFloat()) }
    add(7f to 0f); add(6f to 0f)
}
private val HOME_CELLS: List<List<Pair<Float, Float>>> = listOf(
    listOf(1, 2, 3, 4, 5).map { 7f to it.toFloat() },
    listOf(1, 2, 3, 4, 5).map { it.toFloat() to 7f },
    listOf(13, 12, 11, 10, 9).map { 7f to it.toFloat() },
    listOf(13, 12, 11, 10, 9).map { it.toFloat() to 7f },
)
private val YARDS = listOf(0f to 0f, 0f to 9f, 9f to 9f, 9f to 0f)
// أحجار البيت الأربعة متقاربة في وسط البيت
private val YARD_SPOTS = listOf(2.5f to 2.5f, 2.5f to 3.5f, 3.5f to 2.5f, 3.5f to 3.5f)
private val CENTER_SPOT = listOf(7f to 6.25f, 6.25f to 7f, 7f to 7.75f, 7.75f to 7f)

/** خانة الحجر (قبل تدوير اللوحة) حسب تقدّمه: البيت، المسار، ممر المنزل، المنزل */
private fun ludoCell(o: Int, i: Int, p: Int): Pair<Float, Float> = when {
    p == -1 -> (YARDS[o].first + YARD_SPOTS[i].first - 0.5f) to (YARDS[o].second + YARD_SPOTS[i].second - 0.5f)
    // في المنزل: كل حجر له مكانه الثابت بالترتيب على طرف مثلث لونه (ما تتكدس فوق بعض)
    p == LudoView.FINISH -> {
        val c = CENTER_SPOT[o]; val dx = c.first - 7f; val dy = c.second - 7f; val len = maxOf(0.01f, kotlin.math.hypot(dx, dy))
        val k = (i - 1.5f) * 0.42f
        (c.first - dy / len * k) to (c.second + dx / len * k)
    }
    // ممر المنزل 6 خانات: الخمس الملوّنة، والسادسة عند حافة الوسط
    p > LudoView.LAST_TRACK && p - LudoView.LAST_TRACK - 1 < 5 -> HOME_CELLS[o][p - LudoView.LAST_TRACK - 1]
    p > LudoView.LAST_TRACK -> ((HOME_CELLS[o][4].first + CENTER_SPOT[o].first) / 2) to ((HOME_CELLS[o][4].second + CENTER_SPOT[o].second) / 2)
    else -> TRACK_CELLS[LudoView.absPos(o, p)]
}

/** حجر يتحرك: الخانات اللي يمر عليها (أولها مكانه القديم)، ومتى يبدأ، ووقت كل قفزة */
class LudoHop(val path: List<Pair<Float, Float>>, val startAt: Long, val stepMs: Long) {
    val end: Long get() = startAt + (path.size - 1) * stepMs
}

/** مكان كل حجر على اللوحة (نفس حساب الرسم، مع إزاحة الأحجار المتكدسة): (اللون، رقم الحجر، النقطة) */
private fun ludoTokenPoints(width: Float, l: LudoView, bottom: Int): List<Triple<Int, Int, Offset>> {
    val U = width / 15f
    val turns = (3 - bottom + 4) % 4
    fun rot(cell: Pair<Float, Float>): Pair<Float, Float> { var p = cell; repeat(turns) { p = p.second to 14f - p.first }; return p }
    fun xy(cell: Pair<Float, Float>): Offset { val (r, c) = rot(cell); return Offset(c * U + U / 2, r * U + U / 2) }
    val out = mutableListOf<Triple<Int, Int, Offset>>()
    val seen = HashMap<String, Int>()
    for (o in l.seats) {
        l.tokens.getOrNull(o).orEmpty().forEachIndexed { i, p ->
            val pt = xy(ludoCell(o, i, p))
            // البيت والمنزل: كل حجر له مكانه الثابت (ما يتكدس)
            if (p == -1 || p == LudoView.FINISH) { out += Triple(o, i, pt); return@forEachIndexed }
            val key = "${pt.x.toInt()},${pt.y.toInt()}"
            val n = seen[key] ?: 0
            seen[key] = n + 1
            out += Triple(o, i, Offset(pt.x + n * U * 0.18f, pt.y - n * U * 0.18f))
        }
    }
    return out
}

private fun DrawScope.drawLudo(l: LudoView, bottom: Int, movable: List<Pair<Int, Int>>, hops: Map<Pair<Int, Int>, LudoHop> = emptyMap(), clock: Long = 0L) {
    val U = size.minDimension / 15f
    // ندير اللوحة حتى يكون بيت صاحب الجهاز أسفل اليسار
    val turns = (3 - bottom + 4) % 4
    fun rot(cell: Pair<Float, Float>): Pair<Float, Float> {
        var p = cell
        repeat(turns) { p = p.second to 14f - p.first }
        return p
    }
    fun xy(cell: Pair<Float, Float>): Offset { val (r, c) = rot(cell); return Offset(c * U + U / 2, r * U + U / 2) }
    val paper = Color(0xFFF8F3E3)
    drawRoundRect(Color(0xFF0B241B), cornerRadius = CornerRadius(U * 0.6f))
    YARDS.forEachIndexed { o, y ->
        val a = rot(y); val b = rot(y.first + 5 to y.second + 5)
        val x0 = min(a.second, b.second) * U; val y0 = min(a.first, b.first) * U
        drawRoundRect(LUDO_COLORS[o].copy(alpha = if (o in l.seats) 0.9f else 0.25f), Offset(x0 + 1, y0 + 1), Size(6 * U - 2, 6 * U - 2), CornerRadius(U * 0.45f))
        // داخل البيت بنفس لون الجهة: تدرج من فاتح لغامق مع حفر غامقة لأماكن الحجار
        val on = o in l.seats
        drawRoundRect(LUDO_COLORS[o].copy(alpha = if (on) 1f else 0.3f), Offset(x0 + U, y0 + U), Size(4 * U, 4 * U), CornerRadius(U * 0.35f))
        drawRoundRect(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.32f), Color.Transparent, Color.Black.copy(alpha = 0.32f)),
                start = Offset(x0 + U, y0 + U), end = Offset(x0 + 5 * U, y0 + 5 * U)
            ),
            Offset(x0 + U, y0 + U), Size(4 * U, 4 * U), CornerRadius(U * 0.35f)
        )
        YARD_SPOTS.forEach { (sr, sc) ->
            val q = xy((y.first + sr - 0.5f) to (y.second + sc - 0.5f))
            drawCircle(Color.Black.copy(alpha = if (on) 0.30f else 0.15f), U * 0.42f, q)
            drawCircle(Color.Black.copy(alpha = 0.18f), U * 0.42f, q + Offset(0f, -U * 0.05f), style = Stroke(U * 0.06f))
            drawCircle(Color.White.copy(alpha = 0.22f), U * 0.42f, q, style = Stroke(U * 0.04f))
        }
    }
    TRACK_CELLS.forEachIndexed { i, cell ->
        val p = xy(cell)
        val start = LudoView.STARTS.indexOf(i)
        drawRect(if (start >= 0) LUDO_COLORS[start] else paper, Offset(p.x - U / 2 + 0.5f, p.y - U / 2 + 0.5f), Size(U - 1, U - 1))
        drawRect(Color(0x550D2B20), Offset(p.x - U / 2 + 0.5f, p.y - U / 2 + 0.5f), Size(U - 1, U - 1), style = Stroke(1f))
        if (i in LudoView.SAFE && start < 0) drawStar(p, U * 0.32f, Color(0x990D2B20))
        // رقم الخانة ثابت للجميع من 1 إلى 52 (نفس الأرقام اللي ينطقها الإعلان لكل اللاعبين)
        val num = i + 1
        drawContext.canvas.nativeCanvas.drawText("$num", p.x, p.y + U * 0.16f, android.graphics.Paint().apply {
            isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; textSize = U * 0.42f
            color = if (start >= 0) android.graphics.Color.WHITE else android.graphics.Color.argb(200, 13, 43, 32)
        })
    }
    HOME_CELLS.forEachIndexed { o, cells -> cells.forEach { cell ->
        val p = xy(cell)
        drawRect(LUDO_COLORS[o], Offset(p.x - U / 2 + 0.5f, p.y - U / 2 + 0.5f), Size(U - 1, U - 1))
    } }
    // الوسط: أربعة مثلثات، كل مثلث بلون صاحبه جهة ممره
    val c0 = xy(6f to 6f); val c2 = xy(8f to 8f)
    val L = min(c0.x, c2.x) - U / 2; val T = min(c0.y, c2.y) - U / 2; val R = L + 3 * U; val B = T + 3 * U
    val M = Offset((L + R) / 2, (T + B) / 2)
    for (o in 0..3) {
        val edge = xy(HOME_CELLS[o][4])
        val pts = when {
            edge.x < L -> listOf(Offset(L, T), Offset(L, B))
            edge.x > R -> listOf(Offset(R, T), Offset(R, B))
            edge.y < T -> listOf(Offset(L, T), Offset(R, T))
            else -> listOf(Offset(L, B), Offset(R, B))
        }
        drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(M.x, M.y); close() }, LUDO_COLORS[o])
    }
    // الأحجار (أكثر من حجر في خانة: تُزاح قليلاً). نرسم الواقفة أول، والمتحركة فوقها
    val seen = HashMap<String, Int>()
    val flying = mutableListOf<Triple<Int, Offset, Float>>()
    for (o in l.seats) {
        l.tokens.getOrNull(o).orEmpty().forEachIndexed { i, p ->
            val hop = hops[o to i]
            if (hop != null && clock < hop.end && hop.path.size > 1) {
                // بين خانتين: ينتقل بنعومة ويرتفع في نص القفزة
                val t = ((clock - hop.startAt).toFloat() / hop.stepMs).coerceIn(0f, (hop.path.size - 1).toFloat())
                val k = min(t.toInt(), hop.path.size - 2)
                val f = t - k
                // سرعة ثابتة بين الخانات (بدون وقفة عند كل خانة)، والقفزة فوق بس
                val e = if (hop.path.size == 2) f * f * (3 - 2 * f) else f
                val a = xy(hop.path[k]); val b = xy(hop.path[k + 1])
                val lift = if (t <= 0f) 0f else sin(PI * f).toFloat() * (if (hop.path.size == 2 && hop.stepMs > 400) 1.6f else 1f)
                flying += Triple(o, Offset(a.x + (b.x - a.x) * e, a.y + (b.y - a.y) * e), lift)
                return@forEachIndexed
            }
            val pt = xy(ludoCell(o, i, p))
            val key = "${pt.x.toInt()},${pt.y.toInt()}"
            // البيت والمنزل: كل حجر له مكانه الثابت (ما يتكدس)
            val fixed = p == -1 || p == LudoView.FINISH
            val n = if (fixed) 0 else seen[key] ?: 0
            if (!fixed) seen[key] = n + 1
            val q = Offset(pt.x + n * U * 0.18f, pt.y - n * U * 0.18f)
            if (movable.any { it.first == o && it.second == i }) drawCircle(Color(0xFFD4AF37), U * 0.5f, q, style = Stroke(U * 0.14f))
            if (LUDO_3D) {
                drawPawn(LUDO_COLORS[o], q, if (p == LudoView.FINISH) U * 0.25f else U * 0.36f, 0f, U)
                // الحجر داخل البيت: دائرة بيضاء صغيرة في وسطه للتمييز
                if (p == -1) drawCircle(Color.White, U * 0.11f, Offset(q.x, q.y - U * 0.36f * 0.30f))
            }
            else {
                // الشكل القديم: دائرة مسطحة بإطار ونقطة بيضاء
                val r = if (p == LudoView.FINISH) U * 0.23f else U * 0.36f
                drawCircle(LUDO_COLORS[o], r, q)
                drawCircle(Color(0xFF0D2B20), r, q, style = Stroke(U * 0.09f))
                if (p != LudoView.FINISH) drawCircle(Color(0xAAFFFFFF), U * 0.14f, q)
            }
        }
    }
    flying.forEach { (o, q, lift) -> drawPawn(LUDO_COLORS[o], q, U * 0.36f, lift, U) }
}

/**
 * حجر بشكل مجسّم: ظل على الأرض، قاعدة أغمق، ورأس كروي بلمعة.
 * lift (٠ إلى ١): وهو يقفز يرتفع ويكبر شوي، وظله يصغر ويخف
 */
private fun DrawScope.drawPawn(color: Color, q: Offset, r: Float, lift: Float, U: Float) {
    val dark = Color(color.red * 0.45f, color.green * 0.45f, color.blue * 0.45f, 1f)
    val light = Color(color.red + (1 - color.red) * 0.55f, color.green + (1 - color.green) * 0.55f, color.blue + (1 - color.blue) * 0.55f, 1f)
    val sh = 1f - lift.coerceIn(0f, 1.6f) * 0.25f
    drawOval(Color.Black.copy(alpha = 0.35f * sh), Offset(q.x - r * 0.95f * sh, q.y + r * 0.2f), Size(r * 1.9f * sh, r * 0.75f * sh))
    val h = lift * U * 0.42f
    val s = r * (1f + lift * 0.14f)
    val c = Offset(q.x, q.y - h - s * 0.12f)
    // القاعدة
    drawOval(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color, dark), c.y, c.y + s * 0.95f), Offset(c.x - s * 0.95f, c.y + s * 0.05f), Size(s * 1.9f, s * 0.9f))
    // الرأس الكروي
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(light, color, dark), Offset(c.x - s * 0.3f, c.y - s * 0.38f), s * 1.25f), s * 0.78f, Offset(c.x, c.y - s * 0.18f))
    drawCircle(Color(0x55000000), s * 0.78f, Offset(c.x, c.y - s * 0.18f), style = Stroke(U * 0.035f))
    // لمعة
    drawCircle(Color.White.copy(alpha = 0.75f), s * 0.17f, Offset(c.x - s * 0.28f, c.y - s * 0.48f))
}

private fun DrawScope.drawStar(c: Offset, r: Float, color: Color) {
    val path = Path()
    for (k in 0 until 10) {
        val rr = if (k % 2 == 0) r else r * 0.45f
        val a = -PI / 2 + k * PI / 5
        val x = (c.x + rr * cos(a)).toFloat(); val y = (c.y + rr * sin(a)).toFloat()
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

/** مراكز اللودو الفردي */
val LUDO_PLACES = listOf("الأول", "الثاني", "الثالث", "الرابع")

// ═════════════ الأصوات والإعلانات ═════════════

/** أصوات الدومينو والجاكارو واللودو ونص "دورك" (حتى والتطبيق في الخلفية) */
class OtherGameSounds {
    private var sig: String? = null
    private var wasMyTurn = false
    private var lastPrompt: String? = null
    private var phase: String? = null
    private var deal: Int? = null
    private var ludoLast: String? = null
    private var ludoTurn: Int? = null
    /** اللودو الفردي: كم واحد خلّص (عشان صوت الفوز لكل واحد يخلّص، والخسارة للأخير) */
    private var ludoDone: Int? = null
    /** القفلة المعلنة الحين (مقعد ونوع): صوت عادي أو دبل لكل اللاعبين أول ما تنعلن */
    private var lockSig: String? = null

    fun update(v: TableView) {
        val d = v.domino; val j = v.jackaroo; val l = v.ludo
        val newSig = d?.moveSig ?: j?.moveSig ?: l?.moveSig
        if (newSig == null) { sig = null; wasMyTurn = false; lastPrompt = null; phase = null; deal = null; ludoLast = null; ludoTurn = null; return }
        val first = sig == null
        val changed = sig != newSig
        sig = newSig
        // الدومينو: أحد أعلن قفلة (عادي أو دبل) — الباقين يسمعون «قفلة» ثم نوعها، واللي ضغطها سمع صوته وقت الاختيار
        if (d != null) {
            val ls = if (d.lockCallSeat >= 0) "${d.lockCallSeat}|${d.lockCallDouble}" else null
            if (ls != null && ls != lockSig && !first && !Sounds.consumeLocal("lock")) Sounds.dominoLockCall(d.lockCallDouble)
            lockSig = ls
        }
        if (changed) {
            when {
                // الدومينو: صوت خلط القطع مع كل توزيع، وطقة القطعة لما تنلعب أو تنسحب
                d != null -> {
                    when {
                        (first && d.line.isEmpty() && d.phase == "playing") || (phase != null && phase != "playing" && d.phase == "playing") -> Sounds.dominoShuffle()
                        // لعبت قطعتك (لعب فوري): صوتها طلع وقت الضغط
                        !first && d.lastKind == "draw" -> Sounds.dominoDraw()
                        !first && d.lastKind == "play" -> { if (!Sounds.consumeLocal("domino")) Sounds.dominoTile() }
                        !first && d.lastKind == "pass" -> Sounds.dominoPass()
                    }
                    // لاعب بقت معه قطعة وحدة: صوت التنبيه بعد طقة القطعة
                    if (!first && d.lastKind == "play" && d.phase == "playing" && d.handCounts.getOrNull(d.lastSeat) == 1) Sounds.dominoLast(0.25)
                    // انتهت الصكة (أو المباراة): بعد طقة آخر قطعة
                    if (!first && phase == "playing" && (d.phase == "handOver" || d.phase == "matchOver")) {
                        // قفلة غشيم: صوتها الخاص بدل صوت نهاية الصكة
                        if (d.handKind == "ghashim") Sounds.dominoGhashim(0.4) else Sounds.dominoEnd(0.5)
                    }
                }
                // الجاكارو: توزيع الورق، وصوت الورقة، ونقرة لكل خطوة يمشيها الحجر
                j != null -> {
                    if ((first && !j.hasMove) || (!first && deal != null && deal != j.dealNo)) Sounds.deal(true)
                    if (!first && j.hasMove) {
                        // ورقتك (لعب فوري): صوتها طلع وقت الضغط
                        // (تكملة السبعة: ما فيها ورقة جديدة)
                        if (!Sounds.consumeLocal("jackaroo") && !j.lastRest) Sounds.jackarooCard()
                        val steps = j.lastSteps
                        // رجوع ٤ وتبديل حجرين: صوتهم الخاص بدل نقرات الخطوات
                        when (j.lastKind) {
                            "back" -> Sounds.jackarooBack(at = 0.25)
                            "swap" -> Sounds.jackarooSwap(at = 0.25)
                            else -> if (steps > 0) Sounds.marbleSteps(steps, at = 0.25)
                        }
                        val arrive = 0.25 + steps.coerceIn(1, 13) * Sounds.STEP_GAP
                        // أكل حجر: بعد ما يوصل الحجر
                        if (j.captures > 0) Sounds.capture(at = arrive)
                        // دخل حجر منطقة الأمان (المنزل)
                        if (j.enteredSafe > 0) Sounds.jackarooHome(at = arrive + if (j.captures > 0) 0.5 else 0.0)
                    }
                }
                // لودو: صوت النرد مع كل رمية، ونقرة لكل خطوة يمشيها الحجر
                l != null && !first -> {
                    val newTurnRoll = l.phase == "move" && (phase != "move" || ludoTurn != l.turn)
                    val moveChanged = l.lastSig != ludoLast && l.lastSig != "null"
                    // رمى ثم تحرك مباشرة (خيار واحد) أو ما فيه حركة: النرد ثم النقرات
                    val rolledNow = newTurnRoll || (moveChanged && phase != "move")
                    if (rolledNow) Sounds.dice()
                    if (moveChanged && l.moved) {
                        val at = if (rolledNow && !newTurnRoll) 0.6 else 0.0
                        // النقرة مع نزول الحجر على كل خانة (مو مع بداية القفزة)
                        Sounds.steps(l.lastSteps, at = at + Sounds.STEP_GAP)
                        // أكل حجر: بعد ما يوصل الحجر
                        if (l.captures > 0) Sounds.capture(at = at + l.lastSteps.coerceIn(1, 13) * Sounds.STEP_GAP)
                        // وصل الحجر المنزل
                        if (l.finished) Sounds.ludoHome(at = at + l.lastSteps.coerceIn(1, 13) * Sounds.STEP_GAP)
                    }
                }
            }
        }
        // نهاية المباراة: المشاهد يسمع صوت الفوز
        if (changed && !first && v.mySeat == null) {
            val ended = (d != null && phase != "matchOver" && d.phase == "matchOver") || (j != null && phase == "playing" && j.phase == "over") ||
                (l != null && phase != "over" && l.phase == "over")
            if (ended) Sounds.after(1400) { Sounds.matchEnd(true) }
        }
        // نهاية المباراة: صوت الفوز أو الخسارة (نفس البلوت) — للاعب الجالس
        val me = v.mySeat
        if (changed && !first && me != null) {
            val won: Boolean? = when {
                d != null && phase != "matchOver" && d.phase == "matchOver" && d.mySide >= 0 ->
                    d.scores.indexOf(d.scores.maxOrNull()) == d.mySide
                j != null && phase == "playing" && j.phase == "over" ->
                    if (j.teams) j.winnerTeam == me % 2 else j.winner == me
                // الفرق: الفريق الفائز. الفردي: كل واحد يخلّص يسمع صوت الفوز، والأخير بس يسمع الخسارة
                l != null && l.teams && phase != "over" && l.phase == "over" -> l.winner == me % 2
                l != null && !l.teams && ludoDone != null && l.finishedOrder.size > (ludoDone ?: 0) && me in l.finishedOrder.drop(ludoDone ?: 0) ->
                    !(l.phase == "over" && l.finishedOrder.lastOrNull() == me)
                else -> null
            }
            if (won != null) Sounds.after(1400) { Sounds.matchEnd(won) }
        }
        phase = d?.phase ?: j?.phase ?: l?.phase
        deal = j?.dealNo
        ludoLast = l?.lastSig
        ludoTurn = l?.turn
        ludoDone = l?.finishedOrder?.size
        val myTurn = d?.myTurn ?: j?.myTurn ?: l?.myTurn ?: false
        val prompt = d?.prompt ?: j?.prompt ?: l?.prompt ?: ""
        if (myTurn && !wasMyTurn) Sounds.turn(Announcer.readerOn)
        // نص الدور (مع الطرفين في الدومينو، أو "اختر الحجر" في لودو): مرة لكل تغيّر
        if (myTurn && prompt.isNotEmpty() && (prompt != lastPrompt || !wasMyTurn) && changed) Announcer.announceGame(prompt)
        lastPrompt = if (myTurn) prompt else null
        wasMyTurn = myTurn
    }
}
