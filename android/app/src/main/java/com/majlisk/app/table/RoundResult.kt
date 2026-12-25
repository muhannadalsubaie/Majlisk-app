package com.majlisk.app.table

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.i18n.Text
import com.majlisk.app.model.GameView
import com.majlisk.app.model.RoundResult
import com.majlisk.app.model.TableView
import com.majlisk.app.model.teamOf
import com.majlisk.app.ui.Palette
import kotlinx.coroutines.delay

/** كم تبقى شاشة النقاط بين الجولتين */
private const val ROUND_SHOW_MS = 3000L
/** بطاقة نتيجة القيد الحر تطلع قبلها */
private const val QAID_CARD_WAIT_MS = 1700L
private val PanelGold = Color(0xFFFFE09A)

/** نقاط الجولة جنب المجموع فوق (بين الجولتين بس) */
fun roundPlus(g: GameView, team: Int): Int? = if (g.phase == "matchOver") null else g.roundResult?.points?.getOrNull(team)

/**
 * شاشة النقاط: لوحة ثلاثية الأبعاد بعرض الشاشة تطلع بعد ما تنسحب آخر أكلة وتختفي لحالها.
 * للعرض بس: ما تمنع الضغط، وقارئ الشاشة يسمع نتيجة الصكة من إعلان السيرفر
 */
@Composable
fun RoundResultLayer(v: TableView, g: GameView, demo: Boolean) {
    val r = if (g.phase == "matchOver") null else g.roundResult
    val first = remember { r }
    var shown by remember { mutableStateOf(false) }
    // أول ما توصل النتيجة (مو لو دخلت الطاولة بعدها)
    LaunchedEffect(r) {
        shown = false
        if (r == null || r === first) return@LaunchedEffect
        // بعد تسجيلة ما فيه أكلة تنسحب، إلا بطاقة القيد الحر
        delay(if (g.qaidShown != null) QAID_CARD_WAIT_MS else if (g.qaidCorrect != null) 400L else TRICK_HOLD_MS)
        shown = true
        delay(ROUND_SHOW_MS)
        shown = false
    }
    // وقت ما تختفي تبقى آخر نتيجة مرسومة
    val last = remember { mutableStateOf<RoundResult?>(null) }
    if (r != null) last.value = r
    // لا semantics على الطبقة نفسها: عنصر فاضي بحجم الشاشة يمنع قارئ الشاشة يوصل باللمس للي تحته (الأوراق كلها). على اللوحة بس وهي ظاهرة
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(r != null && g.qaidPick == null && (shown || demo), enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            last.value?.let { Box(Modifier.clearAndSetSemantics { }) { RoundPanel(it, v) } }
        }
    }
}

@Composable
private fun RoundPanel(r: RoundResult, v: TableView) {
    val team = v.mySeat?.let { teamOf(it) } ?: 0
    fun names(a: Int, b: Int) = "${v.seats.getOrNull(a)?.username ?: "لاعب"} و${v.seats.getOrNull(b)?.username ?: "لاعب"}"
    val us = r.points.getOrElse(team) { 0 }; val them = r.points.getOrElse(1 - team) { 0 }
    val shape = RoundedCornerShape(24.dp)
    // نفس عدد السطور للفريقين، فتبقى الأبناط والمجموع قدام بعض
    val rows = r.projects.maxOfOrNull { it.size } ?: 0
    Box(
        Modifier.padding(horizontal = 10.dp).widthIn(max = 520.dp).fillMaxWidth()
            .graphicsLayer { rotationX = 16f; cameraDistance = 0.016f * size.width; clip = false },
    ) {
        // سُمك اللوحة: حافتين ذهبيتين تحتها
        Box(Modifier.matchParentSize().offset(y = 14.dp).shadow(24.dp, shape).background(Color(0xFF6D4F16), shape))
        Box(Modifier.matchParentSize().offset(y = 7.dp).background(Color(0xFFA67C2A), shape))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).background(Color(0xFF0F161D)).border(2.dp, PanelGold, shape)) {
            Half(r, team, if (v.mySeat == null) names(0, 2) else "لنا", us >= them, rows, Modifier.weight(1f))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.gold.copy(alpha = 0.6f)))
            Half(r, 1 - team, if (v.mySeat == null) names(1, 3) else "لهم", them > us, rows, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Half(r: RoundResult, t: Int, label: String, win: Boolean, rows: Int, modifier: Modifier) {
    val projects = r.projects.getOrNull(t).orEmpty()
    Column(
        modifier.background(Brush.linearGradient(if (win) listOf(Color(0xFF23694A), Color(0xFF0C2A1D)) else listOf(Color(0xFF23313F), Color(0xFF0F161D))))
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.goldSoft, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            androidx.compose.material3.Text("${r.points.getOrElse(t) { 0 }}", color = PanelGold, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
                style = TextStyle(shadow = Shadow(Color(0xFF7C5A19), Offset(0f, 8f), 1f)))
        }
        Line()
        for (i in 0 until rows) projects.getOrNull(i).let { p -> if (p == null) Item(" ", " ") else Item(p.first, "\u200E+${p.second}") }
        Item("الأبناط", "${r.cards.getOrElse(t) { 0 }}")
        Line()
        Item("المجموع", "${r.total.getOrElse(t) { 0 }}", sum = true)
    }
}

@Composable
private fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.gold.copy(alpha = 0.45f)))

@Composable
private fun Item(name: String, value: String, sum: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(if (sum) 28.dp else 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = if (sum) Palette.goldSoft else Palette.text, fontSize = if (sum) 17.sp else 16.sp, fontWeight = if (sum) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(value, color = if (sum) PanelGold else Color.White, fontSize = if (sum) 22.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}
