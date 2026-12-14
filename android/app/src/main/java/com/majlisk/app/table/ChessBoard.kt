package com.majlisk.app.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.TableConnection
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.CardsView
import com.majlisk.app.model.ChessMoveOpt
import com.majlisk.app.model.ChessView
import com.majlisk.app.model.TableView
import com.majlisk.app.ui.MajliskDialog
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.SecondaryButton
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.json.JSONObject

private val FILES = listOf("أ", "ب", "ج", "د", "هـ", "و", "ز", "ح")
/** اسم المربع بحروف عربية: «ز-1» (الشرطة تفصل الحرف عن الرقم لقارئ الشاشة) */
fun chessSq(i: Int) = "${FILES[i % 8]}، ${i / 8 + 1}"  // الفاصلة: وقفة بين الحرف والرقم (قارئ الشاشة ما يقرأها)
private val PIECE = mapOf("K" to "ملك", "Q" to "وزير", "R" to "قلعة", "B" to "فيل", "N" to "حصان", "P" to "جندي")
/** الرموز المصمتة لكل القطع، ونلونها أبيض أو أسود (والـ ︎ يمنع الجوال يرسمها إيموجي) */
private val GLYPH = mapOf("K" to "♚", "Q" to "♛", "R" to "♜", "B" to "♝", "N" to "♞", "P" to "♟")
/** «حصان أبيض»، و«قلعة بيضاء» (مؤنثة) */
private fun pieceName(p: String): String {
    val fem = p.substring(1) == "R"
    return "${PIECE[p.substring(1)]} ${if (p[0] == 'w') (if (fem) "بيضاء" else "أبيض") else (if (fem) "سوداء" else "أسود")}"
}

/**
 * الشطرنج: لوحة بمنظور مايل (ثلاثي)، والقطع لها ظل ولمعة، والقطعة تنرفع وتنزل بقوس وهي تتحرك.
 * اللمس: اضغط قطعتك ثم المربع. قارئ الشاشة: كل مربع عنصر (اسمه بحروف عربية ووش عليه)، تختار وتنقل بنفس الطريقة.
 */
@Composable
fun ChessBoard(v: TableView, c: CardsView, ch: ChessView, conn: TableConnection, isOwner: Boolean) {
    val flip = ch.color == 1
    var selected by remember { mutableStateOf<Int?>(null) }
    var promoChoices by remember { mutableStateOf<List<ChessMoveOpt>>(emptyList()) }
    var askResign by remember { mutableStateOf(false) }
    // الحركات تتغير مع كل حالة: لو المحدد ما عاد له حركات نمسحه
    val sel = selected?.takeIf { s -> ch.moves.any { it.from == s } }
    val targets = if (sel == null) emptySet() else ch.moves.filter { it.from == sel }.map { it.to }.toSet()
    val send = { m: ChessMoveOpt ->
        if (Announcer.readerOn) Announcer.interruptNextEvents()
        conn.send(com.majlisk.app.net.jsonOf("type" to "cards", "action" to JSONObject().put("op", "button").put("id", m.id)))
        selected = null
    }
    val tap = { sq: Int ->
        val p = ch.board[sq]
        val mineHere = ch.moves.any { it.from == sq }
        when {
            sel != null && sq in targets -> {
                val opts = ch.moves.filter { it.from == sel && it.to == sq }
                if (opts.size > 1) promoChoices = opts else send(opts.first())
            }
            mineHere -> {
                selected = sq
                val to = ch.moves.filter { it.from == sq }.map { chessSq(it.to) }.distinct()
                Announcer.announceNow(if (Announcer.readerOn) "اخترت ${pieceName(p!!)} ${chessSq(sq)}، اسحب لفوق أو لتحت واختار المكان: ${to.joinToString("، ")}" else "اخترت ${pieceName(p!!)} ${chessSq(sq)}")
            }
            sel != null -> { selected = null; Announcer.announceNow("لغيت الاختيار") }
            !c.myTurn -> Announcer.announceNow("ليس دورك")
            p != null -> Announcer.announceNow("${pieceName(p)}، ما يقدر يتحرك")
        }
    }

    // الحركة الأخيرة: القطعة تطير من مكانها لمكانها الجديد بقوس (تنرفع وتنزل)
    val anim = remember { Animatable(1f) }
    LaunchedEffect(ch.lastFrom, ch.lastTo) {
        if (ch.lastTo != null) { anim.snapTo(0f); anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // القطع اللي أخذها الخصم (فوق) واللي أخذتها أنت (تحت)
        val myColor = ch.color ?: 0
        TakenRow(ch.taken.getOrElse(myColor) { emptyList() }, myColor)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          // رقعة مسطحة مربعة بنفس مقاس لوحة اللودو، بإطار أسود لامع ومربعات رخام أبيض وأسود
          Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoxWithConstraints(
                Modifier.widthIn(max = ludoSide()).fillMaxWidth().aspectRatio(1f)
                    .shadow(14.dp, RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2E2E30), Color(0xFF0F0F11), Color(0xFF222224))), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(8.dp))
                    .padding(9.dp)
                    .border(1.5.dp, Color(0xFF000000)),
            ) {
                val cell = maxWidth / 8
                val cellPx = with(LocalDensity.current) { cell.toPx() }
                // المربع في الشاشة: الأبيض تحت (أو الأسود لو أنت أسود)
                fun pos(sq: Int): Pair<Int, Int> { val r = sq / 8; val f = sq % 8; return if (flip) (7 - f) to r else f to (7 - r) }
                // الرخام: لون كل مربع مع تدرج خفيف وعروق رفيعة (ثابتة لكل مربع)
                Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                    val cs = size.width / 8
                    for (row in 0 until 8) for (col in 0 until 8) {
                        val sq = if (flip) row * 8 + (7 - col) else (7 - row) * 8 + col
                        val light = (sq / 8 + sq % 8) % 2 == 1
                        val tl = Offset(col * cs, row * cs)
                        val sz = androidx.compose.ui.geometry.Size(cs, cs)
                        drawRect(
                            Brush.linearGradient(
                                if (light) listOf(Color(0xFFF8F7F3), Color(0xFFE2E0DA)) else listOf(Color(0xFF414143), Color(0xFF1C1C1E)),
                                tl, Offset(tl.x + cs, tl.y + cs),
                            ), tl, sz,
                        )
                        // عروق الرخام: خطوط رفيعة مايلة شوي
                        val grain = if (light) Color(0x1F6E6E72) else Color(0x1CFFFFFF)
                        for (k in 0 until 5) {
                            val seed = (sq * 37 + k * 11) % 17
                            val y0 = tl.y + cs * (0.12f + k * 0.19f) + seed * 0.4f
                            drawLine(grain, Offset(tl.x, y0), Offset(tl.x + cs, y0 + cs * (seed - 8) / 160f), strokeWidth = 0.6f + (seed % 3) * 0.35f)
                        }
                    }
                }
                // المربعات: هي اللي تنضغط ويقرأها قارئ الشاشة. مجموعة وحدة مرتبة: صف صف من فوق، ومربع مربع،
                // فقارئ الشاشة ما يطلع منها لعنصر ثاني (الميكروفون...) ولا ينط بين الصفوف
                Column(Modifier.semantics { isTraversalGroup = true }) {
                    for (row in 0 until 8) Row {
                        for (col in 0 until 8) {
                            val sq = if (flip) row * 8 + (7 - col) else (7 - row) * 8 + col
                            val light = (sq / 8 + sq % 8) % 2 == 1
                            val p = ch.board[sq]
                            val isLast = sq == ch.lastFrom || sq == ch.lastTo
                            val canMove = ch.moves.any { it.from == sq }
                            val state = listOfNotNull(
                                if (sq == sel) "محدد، الأماكن في الإجراءات: اسحب لفوق أو لتحت" else null,
                                if (sq in targets) (if (p != null) "تقدر تاخذه" else "تقدر تنقل هنا") else null,
                                if (sq != sel && canMove) "تقدر تحركه" else null,
                                if (sq == ch.check) "مكشوف" else null,
                                if (isLast) "آخر نقلة" else null,
                            ).joinToString("، ")
                            // القطعة المحددة: كل مكان تقدر تروح له إجراء (قارئ الشاشة)
                            val actions = if (sq != sel) emptyList() else ch.moves.filter { it.from == sq }.map { m ->
                                val cap = ch.board[m.to]?.let { "، تاخذ ${PIECE[it.substring(1)]}" } ?: ""
                                val pr = m.promo?.let { "، يترقى ${PIECE[it]}" } ?: ""
                                CustomAccessibilityAction(tr("روح ${chessSq(m.to)}$cap$pr")) { send(m); true }
                            }
                            Box(
                                Modifier.size(cell)
                                    .then(when {
                                        sq == sel -> Modifier.background(Color(0x7A2E7D32))
                                        isLast -> Modifier.background(if (light) Color(0x66C9D45A) else Color(0x70AFB838))
                                        else -> Modifier
                                    })
                                    .then(if (sq == ch.check) Modifier.background(Brush.radialGradient(listOf(Color(0xE6FF2A1A), Color(0x88D32F2F), Color(0x00D32F2F)))) else Modifier)
                                    .clickable(role = Role.Button) { tap(sq) }
                                    .semantics {
                                        traversalIndex = (row * 8 + col).toFloat()
                                        contentDescription = tr("${chessSq(sq)}، ${p?.let { pieceName(it) } ?: "فاضي"}")
                                        if (state.isNotEmpty()) stateDescription = tr(state)
                                        if (actions.isNotEmpty()) customActions = actions
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // نقطة على المربع اللي تقدر تنقل له، وحلقة لو فيه قطعة تاخذها
                                if (sq in targets) {
                                    if (p == null) Box(Modifier.size(cell * 0.3f).background(if (light) Color(0x55000000) else Color(0x66FFFFFF), CircleShape))
                                    else Box(Modifier.fillMaxSize().padding(1.dp).border(cell * 0.08f, if (light) Color(0x66000000) else Color(0x80FFFFFF), CircleShape))
                                }
                                // إحداثيات صغيرة على الطرف (حرف العمود تحت، ورقم الصف على اليسار)
                                val coord = if (light) Color(0xFF3A3A3C) else Color(0xFFF2F1ED)
                                if (row == 7) Text(FILES[sq % 8], color = coord, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp).clearAndSetSemantics { })
                                if (col == 0) Text("${sq / 8 + 1}", color = coord, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp).clearAndSetSemantics { })
                            }
                        }
                    }
                }
                // القطع فوق المربعات (للعين بس): عاج وأبنوس بتدرج وحد وظل، والمتحركة تطير بقوس
                val t = anim.value
                ch.board.forEachIndexed { sq, p ->
                    if (p == null) return@forEachIndexed
                    val (cx, cy) = pos(sq)
                    var x = cx * cellPx
                    var y = cy * cellPx
                    var lift = 0f
                    if (sq == ch.lastTo && ch.lastFrom != null && t < 1f) {
                        val (fx, fy) = pos(ch.lastFrom)
                        x = fx * cellPx + (x - fx * cellPx) * t
                        y = fy * cellPx + (y - fy * cellPx) * t
                        lift = sin(PI * t).toFloat()
                    }
                    Box(
                        Modifier.offset { IntOffset(x.roundToInt(), (y - lift * cellPx * 0.35f).roundToInt()) }.size(cell)
                            .graphicsLayer { scaleX = 1f + lift * 0.15f; scaleY = 1f + lift * 0.15f }
                            .clearAndSetSemantics { },
                        contentAlignment = Alignment.Center,
                    ) { ChessPiece(p, cell, lift) }
                }
            }
          }
        }
        val other = 1 - (ch.color ?: 0)
        TakenRow(ch.taken.getOrElse(other) { emptyList() }, other)
        // أزرار: الاستسلام، ومباراة جديدة بعد ما تخلص
        Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (c.buttons.any { it.id == "resign" }) com.majlisk.app.ui.SmallButton("استسلام", { askResign = true })
            if (c.over && isOwner) NewMatchButton("مباراة جديدة", v, conn)
        }
    }
    if (promoChoices.isNotEmpty()) MajliskDialog("الجندي يترقى إلى", { promoChoices = emptyList() }) {
        listOf("Q", "R", "B", "N").forEach { t ->
            promoChoices.firstOrNull { it.promo == t }?.let { m -> SecondaryButton(PIECE[t].orEmpty(), { promoChoices = emptyList(); send(m) }, fill = true) }
        }
    }
    if (askResign) MajliskDialog("تبغى تستسلم؟", { askResign = false }) {
        SecondaryButton("نعم، أستسلم", {
            askResign = false
            conn.send(com.majlisk.app.net.jsonOf("type" to "cards", "action" to JSONObject().put("op", "button").put("id", "resign")))
        }, fill = true)
        SecondaryButton("لا", { askResign = false }, fill = true)
    }
}

/** القطع المأخوذة من لون: صف صغير */
@Composable
private fun TakenRow(pieces: List<String>, color: Int) {
    Row(
        Modifier.fillMaxWidth().height(26.dp).semantics {
            contentDescription = tr(if (pieces.isEmpty()) "ما انأخذ شي من ${if (color == 0) "الأبيض" else "الأسود"}"
            else "مأخوذ من ${if (color == 0) "الأبيض" else "الأسود"}: ${pieces.joinToString("، ") { PIECE[it].orEmpty() }}")
        },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        val side = if (color == 0) "w" else "b"
        pieces.forEach { Box(Modifier.size(22.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { ChessPiece(side + it, 22.dp, 0f) } }
    }
}

/**
 * قطعة شطرنج «حقيقية»: أبيض للأبيض وأسود لامع للأسود (بحد فاتح عشان يبان على المربع الأسود)، بتدرج ضوء من فوق، وحد غامق، وظل تحتها.
 * نرسم الرمز مرتين: الحد (Stroke) تحت، والتعبئة بالتدرج فوقه.
 */
@Composable
private fun ChessPiece(p: String, cell: androidx.compose.ui.unit.Dp, lift: Float) {
    val white = p[0] == 'w'
    val glyph = "${GLYPH[p.substring(1)]}︎"
    val fs = (cell.value * 0.82f).sp
    val strokePx = with(LocalDensity.current) { (cell * 0.045f).toPx() }
    val fill = if (white) Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F0EC), Color(0xFFD4D2CC)))
    else Brush.verticalGradient(listOf(Color(0xFF5C5C5E), Color(0xFF242426), Color(0xFF0A0A0B)))
    val edge = if (white) Color(0xFF2A2A2A) else Color(0xFFB4B4B6)
    Box(contentAlignment = Alignment.Center) {
        Text(glyph, fontSize = fs, fontWeight = FontWeight.Bold,
            style = TextStyle(color = edge, drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = strokePx, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                shadow = Shadow(Color(0x99000000), Offset(strokePx * 0.6f, strokePx * (1.6f + lift * 4f)), strokePx * (2.2f + lift * 4f))))
        Text(glyph, fontSize = fs, fontWeight = FontWeight.Bold, style = TextStyle(brush = fill))
    }
}
