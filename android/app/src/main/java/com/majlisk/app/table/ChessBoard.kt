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
import androidx.compose.foundation.layout.fillMaxHeight
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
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
import androidx.compose.ui.unit.coerceAtLeast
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
/** اسم الحرف مكتوب لقارئ الشاشة (الحرف لحاله ينقرأ غلط): «باء 1». الحروف نفسها تبان على طرف اللوحة بس */
private val FILE_NAMES = listOf("ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء")
fun chessSq(i: Int) = "${FILE_NAMES[i % 8]} ${i / 8 + 1}"
private val PIECE = mapOf("K" to "ملك", "Q" to "وزير", "R" to "قلعة", "B" to "فيل", "N" to "حصان", "P" to "جندي")
/** «حصان أبيض»، و«قلعة بيضاء» (مؤنثة) */
private fun pieceName(p: String): String {
    val fem = p.substring(1) == "R"
    return "${PIECE[p.substring(1)]} ${if (p[0] == 'w') (if (fem) "بيضاء" else "أبيض") else (if (fem) "سوداء" else "أسود")}"
}

/** الجوال القصير: ما فيه مساحة لصف الدردشة تحت الطاولة */
@Composable
internal fun shortScreen() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 730

/** ارتفاع لوحة الأزرار تحت الرقعة (الاستسلام والتعادل): نفس ButtonsBar */
private const val RESIGN_H = 58

/** سؤال «تبغى تستسلم؟» (زره تحت الرقعة في المنتصف) */
internal object ChessAsk { var resign by mutableStateOf(false) }

/**
 * الشطرنج: لوحة بمنظور مايل (ثلاثي)، والقطع لها ظل ولمعة، والقطعة تنرفع وتنزل بقوس وهي تتحرك.
 * اللمس: اضغط قطعتك ثم المربع. قارئ الشاشة: كل مربع عنصر (اسمه بحروف عربية ووش عليه)، تختار وتنقل بنفس الطريقة.
 */
@Composable
fun ChessBoard(v: TableView, c: CardsView, ch: ChessView, conn: TableConnection, isOwner: Boolean, modifier: Modifier = Modifier) {
    val flip = ch.color == 1
    var selected by remember { mutableStateOf<Int?>(null) }
    var promoChoices by remember { mutableStateOf<List<ChessMoveOpt>>(emptyList()) }
    // الجوال القصير: الشريطين أنحف، والاستسلام فوق جنب «القائمة»، فالرقعة تاخذ عرض الشاشة
    val short = shortScreen()
    val stripH = if (short) 34 else 44
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { ChessAsk.resign = false } }
    // الحركات تتغير مع كل حالة: لو المحدد ما عاد له حركات نمسحه
    val sel = selected?.takeIf { s -> ch.moves.any { it.from == s } }
    val targets = if (sel == null) emptySet() else ch.moves.filter { it.from == sel }.map { it.to }.toSet()
    val send = { m: ChessMoveOpt ->
        if (Announcer.readerOn) Announcer.interruptNextEvents()
        conn.send(com.majlisk.app.net.jsonOf("type" to "cards", "action" to JSONObject().put("op", "button").put("id", m.id)))
        selected = null
    }
    androidx.compose.runtime.LaunchedEffect(c.myTurn) { if (!c.myTurn) promoChoices = emptyList() }
    val tap = { sq: Int ->
        promoChoices = emptyList()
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

    // كل شي مكانه ثابت: شريط الخصم، الرقعة، شريطك، الأزرار. والمقاسات من المساحة الموجودة:
    // الرقعة بعرض الشاشة كامل (هوامش الصفحة تنلغى)، ومربعاتها تطول لين تملأ المساحة بين الشريطين،
    // والاستسلام في لوحة الأزرار آخر الشاشة (مثل كل الألعاب)
    BoxWithConstraints(modifier.fillMaxWidth().layout { m, k ->
        val x = 16.dp.roundToPx()
        val p = m.measure(k.copy(minWidth = k.maxWidth + x * 2, maxWidth = k.maxWidth + x * 2))
        layout(k.maxWidth, p.height) { p.place(-x, 0) }
    }) {
    val gap = if (short) 4 else 8
    // cellW عرض المربع وcellH طوله: يطول لين مرة ونص تقريباً، ولو الطول ما يكفي يقصر شوي ثم تصغر الرقعة كلها
    val room = ((if (constraints.hasBoundedHeight) maxHeight.value else maxWidth.value * 1.4f) - stripH * 2 - RESIGN_H - gap * 3 - 6f) / 8f
    val full = (maxWidth.value - 12f) / 8f
    val cellH = room.coerceIn(18f, full * 1.4f).dp
    val cellW = minOf(full, cellH.value / 0.85f).dp
    // حجم الحجار: يكبر مع طول المربع، ورأس الملك ما يغطي شريط اللاعب
    val unit = minOf(cellH.value * (if (cellH > cellW) 0.94f else 1f), cellW.value * 1.24f).dp
    val dot = minOf(cellW, cellH)
    val myColor = ch.color ?: 0
    Column(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(gap.dp, Alignment.CenterVertically)) {
        ChessStrip(v, c, ch, 1 - myColor, stripH)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          // رقعة مسطحة بإطار أسود لامع ومربعات رخام أبيض وأسود (رأس القطعة العالية يطلع شوي فوق الصف الأول)
          Box(Modifier.fillMaxWidth().zIndex(1f), contentAlignment = Alignment.Center) {
            BoxWithConstraints(
                Modifier.size(cellW * 8 + 6.dp, cellH * 8 + 6.dp)
                    .shadow(14.dp, clip = false)
                    .background(Brush.linearGradient(listOf(Color(0xFF2E2E30), Color(0xFF0F0F11), Color(0xFF222224))))
                    .padding(3.dp),
            ) {
                val cwPx = with(LocalDensity.current) { cellW.toPx() }
                val chPx = with(LocalDensity.current) { cellH.toPx() }
                // المربع في الشاشة: الأبيض تحت (أو الأسود لو أنت أسود)
                fun pos(sq: Int): Pair<Int, Int> { val r = sq / 8; val f = sq % 8; return if (flip) (7 - f) to r else f to (7 - r) }
                // الرخام: لون كل مربع مع تدرج خفيف وعروق رفيعة (ثابتة لكل مربع)
                Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                    val cs = size.width / 8
                    val hs = size.height / 8
                    for (row in 0 until 8) for (col in 0 until 8) {
                        val sq = if (flip) row * 8 + (7 - col) else (7 - row) * 8 + col
                        val light = (sq / 8 + sq % 8) % 2 == 1
                        val tl = Offset(col * cs, row * hs)
                        val sz = androidx.compose.ui.geometry.Size(cs, hs)
                        drawRect(
                            Brush.linearGradient(
                                if (light) listOf(Color(0xFFF8F7F3), Color(0xFFE2E0DA)) else listOf(Color(0xFF414143), Color(0xFF1C1C1E)),
                                tl, Offset(tl.x + cs, tl.y + hs),
                            ), tl, sz,
                        )
                        // عروق الرخام: خطوط رفيعة مايلة شوي
                        val grain = if (light) Color(0x1F6E6E72) else Color(0x1CFFFFFF)
                        for (k in 0 until 5) {
                            val seed = (sq * 37 + k * 11) % 17
                            val y0 = tl.y + hs * (0.12f + k * 0.19f) + seed * 0.4f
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
                                Modifier.size(cellW, cellH)
                                    .then(when {
                                        sq == sel -> Modifier.background(Color(0x7A2E7D32))
                                        isLast -> Modifier.background(if (light) Color(0x66C9D45A) else Color(0x70AFB838))
                                        else -> Modifier
                                    })
                                    .then(if (sq == ch.check) Modifier.background(Brush.radialGradient(listOf(Color(0xE6FF2A1A), Color(0x88D32F2F), Color(0x00D32F2F)))) else Modifier)
                                    .clickable(role = Role.Button) { tap(sq) }
                                    .semantics {
                                        traversalIndex = (row * 8 + col).toFloat()
                                        contentDescription = tr("${chessSq(sq)}، ${if ((sq / 8 + sq % 8) % 2 == 1) "فاتح" else "غامق"}، ${p?.let { pieceName(it) } ?: "فاضي"}")
                                        if (state.isNotEmpty()) stateDescription = tr(state)
                                        if (actions.isNotEmpty()) customActions = actions
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // نقطة على المربع اللي تقدر تنقل له، وحلقة لو فيه قطعة تاخذها
                                if (sq in targets) {
                                    if (p == null) Box(Modifier.size(dot * 0.3f).background(if (light) Color(0x55000000) else Color(0x66FFFFFF), CircleShape))
                                    else Box(Modifier.size(dot).padding(1.dp).border(dot * 0.08f, if (light) Color(0x66000000) else Color(0x80FFFFFF), CircleShape))
                                }
                                // إحداثيات صغيرة على الطرف (حرف العمود تحت، ورقم الصف على اليسار)
                                val coord = if (light) Color(0xFF3A3A3C) else Color(0xFFF2F1ED)
                                if (row == 7) Text(FILES[sq % 8], color = coord, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp).clearAndSetSemantics { })
                                if (col == 0) Text("${sq / 8 + 1}", color = coord, fontSize = 10.sp, fontWeight = FontWeight.Bold,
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
                    var x = cx * cwPx
                    var y = cy * chPx
                    var lift = 0f
                    if (sq == ch.lastTo && ch.lastFrom != null && t < 1f) {
                        val (fx, fy) = pos(ch.lastFrom)
                        x = fx * cwPx + (x - fx * cwPx) * t
                        y = fy * chPx + (y - fy * chPx) * t
                        lift = sin(PI * t).toFloat()
                    }
                    Box(
                        Modifier.zIndex(cy + if (lift > 0f) 10f else 0f).offset { IntOffset(x.roundToInt(), (y - lift * cwPx * 0.35f).roundToInt()) }.size(cellW, cellH)
                            .graphicsLayer { scaleX = 1f + lift * 0.15f; scaleY = 1f + lift * 0.15f }
                            .clearAndSetSemantics { },
                        contentAlignment = Alignment.Center,
                    ) { ChessPiece(p, unit, lift, Modifier.fillMaxSize()) }
                }
            }
          }
        }
        ChessStrip(v, c, ch, myColor, stripH)
    }
        // الاستسلام (وبعد المباراة «مباراة جديدة»): مكانه محجوز دائماً في لوحة الأزرار
        // وعلى جنبيه عرض التعادل (أو قبوله ورفضه): تطلع بس لو الخادم أرسلها
        val drawButton = @Composable { id: String, primary: Boolean ->
            c.buttons.firstOrNull { it.id == id }?.let { b ->
                com.majlisk.app.ui.SmallButton(b.label, { conn.send(com.majlisk.app.net.jsonOf("type" to "cards", "action" to JSONObject().put("op", "button").put("id", id))) }, primary = primary)
            }
        }
        ButtonsBar(wide = false) { if (promoChoices.isNotEmpty()) BarChoices("الجندي يترقى إلى", listOf("Q", "R", "B", "N").mapNotNull { t ->
            promoChoices.firstOrNull { it.promo == t }?.let { m -> PIECE[t].orEmpty() to { promoChoices = emptyList(); send(m) } }
        }) else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { drawButton("drawYes", true) }
            if (c.buttons.any { it.id == "resign" }) com.majlisk.app.ui.SmallButton("استسلام", { ChessAsk.resign = true })
            if (c.over && isOwner) NewMatchButton("مباراة جديدة", v, conn)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { drawButton("draw", false); drawButton("drawNo", false) }
        } }
    }
    }
    if (ChessAsk.resign) MajliskDialog("تبغى تستسلم؟", { ChessAsk.resign = false }) {
        SecondaryButton("نعم، أستسلم", {
            ChessAsk.resign = false
            conn.send(com.majlisk.app.net.jsonOf("type" to "cards", "action" to JSONObject().put("op", "button").put("id", "resign")))
        }, fill = true)
        SecondaryButton("لا", { ChessAsk.resign = false }, fill = true)
    }
}

/** الوقت للقراءة: «9 دقايق و12 ثانية» */
private fun spokenTime(ms: Long): String {
    val sec = ((ms + 999) / 1000).toInt()
    val m = sec / 60; val r = sec % 60
    return when {
        m == 0 -> "$r ثانية"
        r == 0 -> "$m دقيقة"
        else -> "$m دقيقة و$r ثانية"
    }
}
private fun clockText(ms: Long): String { val sec = ((ms + 999) / 1000).toInt(); return "%d:%02d".format(sec / 60, sec % 60) }

/**
 * شريط اللاعب فوق الرقعة أو تحتها: اسمه ونقاطه، والقطع اللي أخذها، وساعته (تعد تنازلياً من لحظة وصول الحالة).
 * قارئ الشاشة: الشريط كله عنصر واحد، وينبهك لما يبقى لك دقيقة، ثم ٣٠ ثانية، ثم ١٠ ثواني.
 */
@Composable
private fun ChessStrip(v: TableView, c: CardsView, ch: ChessView, color: Int, h: Int) {
    val clocks = v.chessMins > 0 && v.chessLeft.size == 2
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    if (clocks) LaunchedEffect(v.chessAt, v.chessSide) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val ms = if (clocks) (v.chessLeft[color] - if (v.chessSide == color) now - v.chessAt else 0L).coerceAtLeast(0) else 0L
    // التنبيهات لساعتك بس، مرة وحدة لكل حد
    val warned = remember { mutableStateOf(setOf<Int>()) }
    if (clocks && ch.color == color && v.chessSide == color) {
        val sec = ((ms + 999) / 1000).toInt()
        if (sec > 60 && warned.value.isNotEmpty()) warned.value = emptySet()
        LaunchedEffect(sec <= 60, sec <= 30, sec <= 10) {
            val mark = listOf(10, 30, 60).firstOrNull { sec <= it && it !in warned.value && sec > it - 5 }
            if (mark != null) {
                warned.value = warned.value + mark
                Announcer.announce(if (mark == 60) "باقي لك دقيقة" else "باقي لك $mark ثانية")
            }
        }
    }
    val (name, points) = c.scores.getOrNull(color) ?: ("" to 0)
    val turn = ch.side == color && !c.over
    val running = clocks && v.chessSide == color
    val lost = ch.taken.getOrElse(1 - color) { emptyList() }
    val who = if (color == 0) "الأبيض" else "الأسود"
    val other = if (color == 0) "الأسود" else "الأبيض"
    val said = if (lost.isEmpty()) "ما أخذ شي" else "أخذ من $other: ${lost.joinToString("، ") { PIECE[it].orEmpty() }}"
    val clock = if (!clocks) "" else "، ${if (ch.color == color) "وقتك" else "وقت $who"} ${spokenTime(ms)}${if (v.chessSide == null) "، الساعة واقفة" else ""}"
    Row(
        Modifier.fillMaxWidth().height(h.dp).padding(horizontal = 8.dp)
            .background(if (turn) Palette.gold.copy(alpha = 0.14f) else Color(0x47000000), RoundedCornerShape(12.dp))
            // إطار ذهبي على المستطيل كامل لصاحب الدور: ينرسم من داخل المستطيل ومقاسه ثابت، فما يتحرك شي
            .border(if (turn) 3.dp else 1.dp, if (turn) Palette.gold else Color(0x33FFFFFF), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp)
            .clearAndSetSemantics { contentDescription = tr("$name، النقاط $points، $said$clock") },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = if (turn) Palette.gold else Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
        Text("$points", color = Palette.gold, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(26.dp))
        // القطع اللي أخذها: مكانها ثابت، وكل ما كثرت تصغر (ولو صغرت كثير تصير سطرين)، فما يتحرك شي
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val n = lost.size.coerceAtLeast(1)
            val one = minOf(21f, maxWidth.value / n / LOST_W)
            val two = minOf((h - 8) / 2f / 1.1f, maxWidth.value / ((n + 1) / 2) / LOST_W)
            val size = maxOf(one, two)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                (if (one >= two) listOf(lost) else lost.chunked((n + 1) / 2)).forEach { line ->
                    Row { line.forEach { Box(Modifier.size((size * LOST_W).dp, (size * (if (one >= two) 1f else 1.1f)).dp).wrapContentSize(Alignment.BottomCenter, unbounded = true)) { ChessPiece((if (color == 0) "b" else "w") + it, size.dp, 0f) } } }
                }
            }
        }
        if (clocks) Text(clockText(ms), color = if (ms in 1..10_000 && running) Color(0xFFFF6B5A) else if (running) Palette.gold else Palette.text,
            fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(66.dp))
    }
}

/** عرض القطعة المأخوذة من ارتفاعها */
private const val LOST_W = 0.7f

/** صور القطع: مجسّمات ثلاثية الأبعاد (طقم شطرنج Poly Haven، رخصة CC0) مرسومة بإضاءة حقيقية */
private fun pieceRes(p: String): Int = when (p) {
    "wK" -> com.majlisk.app.R.drawable.chess_wk; "wQ" -> com.majlisk.app.R.drawable.chess_wq; "wR" -> com.majlisk.app.R.drawable.chess_wr
    "wB" -> com.majlisk.app.R.drawable.chess_wb; "wN" -> com.majlisk.app.R.drawable.chess_wn; "wP" -> com.majlisk.app.R.drawable.chess_wp
    "bK" -> com.majlisk.app.R.drawable.chess_bk; "bQ" -> com.majlisk.app.R.drawable.chess_bq; "bR" -> com.majlisk.app.R.drawable.chess_br
    "bB" -> com.majlisk.app.R.drawable.chess_bb; "bN" -> com.majlisk.app.R.drawable.chess_bn; else -> if (p[0] == 'w') com.majlisk.app.R.drawable.chess_wp else com.majlisk.app.R.drawable.chess_bp
}

/** ارتفاع القطعة من مربعها: العالية (الملك والوزير) يطلع رأسها فوق مربعها */
private val PIECE_H = mapOf('K' to 1.26f, 'Q' to 1.21f, 'B' to 1.13f, 'N' to 1.05f, 'R' to 1.01f, 'P' to 0.95f)

/**
 * قطعة شطرنج واقعية: صورة المجسّم، وتحتها ظل بيضاوي على المربع (يكبر ويخف لما تنرفع القطعة وهي تتحرك).
 * الأسود لامع وله حد فاتح عشان يبان على المربع الأسود، والأبيض له حد غامق
 */
@Composable
private fun ChessPiece(p: String, unit: androidx.compose.ui.unit.Dp, lift: Float, box: Modifier = Modifier.size(unit)) {
    Box(box, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val u = unit.toPx()
            val w = u * (0.72f + lift * 0.12f)
            val h = u * (0.17f + lift * 0.04f)
            val y = size.height - h / 2 + lift * u * 0.3f
            // تدرج بيضاوي: نرسم دايرة ونضغطها بالطول
            withTransform({ scale(1f, h / w, Offset(size.width / 2, y)) }) {
                drawCircle(Brush.radialGradient(listOf(Color(0x99000000), Color(0x00000000)), Offset(size.width / 2, y), w / 2), w / 2, Offset(size.width / 2, y))
            }
        }
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(pieceRes(p)), contentDescription = null,
            modifier = Modifier.offset(y = -unit * 0.01f).wrapContentSize(Alignment.BottomCenter, unbounded = true).height(unit * (PIECE_H[p[1]] ?: 1f)),
            contentScale = androidx.compose.ui.layout.ContentScale.FillHeight,
        )
    }
}
