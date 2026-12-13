package com.majlisk.app.table

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
/** اسم المربع بحروف عربية: «ز1» */
fun chessSq(i: Int) = "${FILES[i % 8]}${i / 8 + 1}"
private val PIECE = mapOf("K" to "ملك", "Q" to "وزير", "R" to "طابية", "B" to "فيل", "N" to "حصان", "P" to "جندي")
/** الرموز المصمتة لكل القطع، ونلونها أبيض أو أسود (والـ ︎ يمنع الجوال يرسمها إيموجي) */
private val GLYPH = mapOf("K" to "♚", "Q" to "♛", "R" to "♜", "B" to "♝", "N" to "♞", "P" to "♟")
private fun pieceName(p: String) = "${PIECE[p.substring(1)]} ${if (p[0] == 'w') "أبيض" else "أسود"}"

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
                Announcer.announceNow("اخترت ${pieceName(p!!)} ${chessSq(sq)}، يقدر يروح: ${to.joinToString("، ")}")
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
            BoxWithConstraints(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                    // المنظور المايل: الرقعة مايلة للخلف، والجهة البعيدة أصغر
                    .graphicsLayer { rotationX = 24f; cameraDistance = 14f * density; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.75f) }
                    .shadow(18.dp, RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF5A3A1E), Color(0xFF3B2412))), RoundedCornerShape(10.dp))
                    .padding(8.dp)
                    .aspectRatio(1f),
            ) {
                val cell = maxWidth / 8
                val cellPx = with(LocalDensity.current) { cell.toPx() }
                // المربع في الشاشة: الأبيض تحت (أو الأسود لو أنت أسود)
                fun pos(sq: Int): Pair<Int, Int> { val r = sq / 8; val f = sq % 8; return if (flip) (7 - f) to r else f to (7 - r) }
                // المربعات (وهي العناصر اللي ينضغط عليها ويقرأها قارئ الشاشة)
                Column {
                    for (row in 0 until 8) Row {
                        for (col in 0 until 8) {
                            val sq = if (flip) row * 8 + (7 - col) else (7 - row) * 8 + col
                            val light = (sq / 8 + sq % 8) % 2 == 1
                            val p = ch.board[sq]
                            val isLast = sq == ch.lastFrom || sq == ch.lastTo
                            val base = if (light) Color(0xFFEFD9B4) else Color(0xFFB27C4E)
                            val tint = when {
                                sq == sel -> Color(0xFFE9C75A)
                                sq == ch.check -> Color(0xFFD9534F)
                                isLast -> if (light) Color(0xFFF2E38A) else Color(0xFFCBB052)
                                else -> base
                            }
                            val state = listOfNotNull(
                                if (sq == sel) "محدد" else null,
                                if (sq in targets) (if (p != null) "تقدر تاخذه" else "تقدر تنقل هنا") else null,
                                if (sq == ch.check) "مكشوف" else null,
                                if (isLast) "آخر نقلة" else null,
                            ).joinToString("، ")
                            Box(
                                Modifier.size(cell).background(tint)
                                    .clickable(role = Role.Button) { tap(sq) }
                                    .semantics {
                                        contentDescription = tr("${chessSq(sq)}، ${p?.let { pieceName(it) } ?: "فاضي"}")
                                        if (state.isNotEmpty()) stateDescription = tr(state)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // نقطة على المربع اللي تقدر تنقل له، وحلقة لو فيه قطعة تاخذها
                                if (sq in targets) {
                                    if (p == null) Box(Modifier.size(cell * 0.28f).background(Color(0x66000000), CircleShape))
                                    else Box(Modifier.fillMaxSize().padding(2.dp).border(3.dp, Color(0x99000000), CircleShape))
                                }
                                // إحداثيات صغيرة على الطرف (حرف العمود تحت، ورقم الصف على اليسار)
                                if (row == 7) Text(FILES[sq % 8], color = if (light) Color(0xFF8A5A30) else Color(0xFFF3E2C4), fontSize = 8.sp,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp).clearAndSetSemantics { })
                                if (col == 0) Text("${sq / 8 + 1}", color = if (light) Color(0xFF8A5A30) else Color(0xFFF3E2C4), fontSize = 8.sp,
                                    modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp).clearAndSetSemantics { })
                            }
                        }
                    }
                }
                // القطع فوق المربعات (للعين بس): ظل ولمعة، والمتحركة تطير بقوس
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
                    val white = p[0] == 'w'
                    Box(
                        Modifier.offset { IntOffset(x.roundToInt(), (y - lift * cellPx * 0.45f).roundToInt()) }.size(cell)
                            .graphicsLayer { scaleX = 1f + lift * 0.18f; scaleY = 1.12f + lift * 0.18f; translationY = -cellPx * 0.08f }
                            .clearAndSetSemantics { },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${GLYPH[p.substring(1)]}︎",
                            fontSize = (cell.value * 0.78f).sp,
                            color = if (white) Color(0xFFFBF6EA) else Color(0xFF1E1A17),
                            style = TextStyle(shadow = Shadow(if (white) Color(0xCC2A1A0C) else Color(0x88FFFFFF), Offset(0f, if (white) 5f + lift * 10f else 3f + lift * 10f), 6f + lift * 8f)),
                            fontWeight = FontWeight.Bold,
                        )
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
    val txt = pieces.joinToString("") { "${GLYPH[it]}︎" }
    Text(
        txt.ifEmpty { " " }, fontSize = 18.sp, maxLines = 1,
        color = if (color == 0) Color(0xFFFBF6EA) else Color(0xFF1E1A17),
        style = TextStyle(shadow = Shadow(if (color == 0) Color(0xAA000000) else Color(0x88FFFFFF), Offset(0f, 2f), 3f)),
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = tr(if (pieces.isEmpty()) "ما انأخذ شي من ${if (color == 0) "الأبيض" else "الأسود"}"
            else "مأخوذ من ${if (color == 0) "الأبيض" else "الأسود"}: ${pieces.joinToString("، ") { PIECE[it].orEmpty() }}")
        },
    )
}
