package com.majlisk.app.table

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.TableConnection
import com.majlisk.app.data.priced
import com.majlisk.app.data.pricedSpoken
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.QuickInfo
import com.majlisk.app.model.TableView
import com.majlisk.app.ui.Avatar
import com.majlisk.app.ui.DangerButton
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import kotlinx.coroutines.delay

/** الثواني الباقية (تتحدث لحالها) */
@Composable
private fun secondsLeft(end: Long?): Float {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(end) { while (end != null) { now = System.currentTimeMillis(); delay(250) } }
    return if (end == null) 0f else ((end - now).coerceAtLeast(0L)) / 1000f
}

/** اللعب السريع قبل البداية: العداد، والمقاعد، و«ابدأ الآن مع البوتات» */
@Composable
fun QuickWait(v: TableView, q: QuickInfo, conn: TableConnection, exit: () -> Unit) {
    val left = secondsLeft(q.endsAt)
    val n = kotlin.math.ceil(left).toInt()
    // قارئ الشاشة: ينطق الباقي عند 30 و10 بس
    LaunchedEffect(q.endsAt) {
        val end = q.endsAt ?: return@LaunchedEffect
        for (s in listOf(30, 10)) {
            val wait = end - System.currentTimeMillis() - s * 1000L
            if (wait <= 0) continue
            delay(wait)
            if (Announcer.readerOn) Announcer.announce("باقي $s ثانية")
        }
    }
    val short = com.majlisk.app.ui.shortScreen()
    Box(Modifier.fillMaxWidth().height(if (short) 76.dp else 140.dp).clearAndSetSemantics { contentDescription = tr("باقي $n ثانية") }, contentAlignment = Alignment.Center) {
        val base = Palette.text.copy(alpha = 0.15f); val gold = Palette.gold
        Canvas(Modifier.size(if (short) 76.dp else 128.dp)) {
            val w = (if (short) 8 else 11).dp.toPx()
            val o = androidx.compose.ui.geometry.Offset(w / 2, w / 2); val s = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
            drawArc(base, 0f, 360f, false, o, s, style = Stroke(w))
            drawArc(gold, -90f, 360f * (left / 60f).coerceAtMost(1f), false, o, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$n", color = Palette.goldSoft, fontSize = if (short) 26.sp else 46.sp, lineHeight = if (short) 28.sp else 50.sp, fontWeight = FontWeight.ExtraBold)
            Text("ثانية", color = Palette.textDim, fontSize = if (short) 11.sp else 14.sp, lineHeight = if (short) 13.sp else 15.sp)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(quickCount(q), color = Palette.text, fontSize = if (short) 18.sp else 20.sp, lineHeight = if (short) 22.sp else 26.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text("إذا خلص الوقت تكمّل الروبوتات", color = Palette.textDim, fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
    }
    (0 until q.size).chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { Seat(v, it, Modifier.weight(1f)) } }
    }
    if (v.mySeat != null) PrimaryButton(if (q.mine) "✓ وافقت، ننتظر الباقين" else "🤖 ابدأ الآن مع البوتات", { conn.send("quickYes") }, enabled = !q.mine,
        description = if (q.mine) "وافقت، ننتظر الباقين" else "ابدأ الآن مع البوتات")
    // مكانه محجوز دايم فما يتحرك زر الخروج
    if (q.humans > 1) Text("وافق ${q.yes.size} من ${q.humans}", color = Palette.textDim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    else Text(" ", fontSize = 14.sp, modifier = Modifier.clearAndSetSemantics { })
    DangerButton("خروج", exit)
}

@Composable
private fun Seat(v: TableView, i: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val s = v.seats.getOrNull(i)
    val gold = Palette.gold
    val face = if (com.majlisk.app.ui.shortScreen()) 28.dp else 42.dp
    val h = face + 46.dp
    // الجوال القصير: الصورة والاسم جنب بعض، فالأزرار كلها تبان بدون تمرير
    if (face < 40.dp) {
        val name = if (s == null) "ننتظر لاعب…" else if (i == v.mySeat) "${s.username} (أنت)" else s.username
        Row(modifier.height(44.dp).then(if (s != null) Modifier.background(Palette.green800, shape) else Modifier).border(1.dp, gold.copy(alpha = if (s != null) 0.45f else 0.25f), shape).padding(horizontal = 8.dp)
            .clearAndSetSemantics { if (s != null) contentDescription = tr(name) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            if (s != null) Avatar(v.seatUids.getOrNull(i), s.username, face)
            Text(name, color = if (s != null) Palette.text else Palette.textDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    if (s != null) {
        val name = if (i == v.mySeat) "${s.username} (أنت)" else s.username
        Column(modifier.heightIn(min = h).background(Palette.green800, shape).border(1.dp, gold.copy(alpha = 0.45f), shape).padding(if (face < 40.dp) 5.dp else 8.dp)
            .clearAndSetSemantics { contentDescription = tr(name) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Avatar(v.seatUids.getOrNull(i), s.username, face)
            Text(name, color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else Column(modifier.heightIn(min = h).drawBehind {
        drawRoundRect(gold.copy(alpha = 0.4f), cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
    }.padding(if (face < 40.dp) 5.dp else 8.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.height(face), contentAlignment = Alignment.Center) { Text("+", color = Palette.textDim, fontSize = 28.sp) }
        Text("ننتظر لاعب…", color = Palette.textDim, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** «دخل 3، باقي لاعب واحد» */
private fun quickCount(q: QuickInfo) = when (q.missing) {
    0 -> "اكتمل العدد"
    1 -> "دخل ${q.humans}، باقي لاعب واحد"
    2 -> "دخل ${q.humans}، باقي لاعبين"
    else -> "دخل ${q.humans}، باقي ${q.missing} لاعبين"
}

/** خلصت اللعبة: «العب مرة ثانية» أو «خروج» (لوحة عائمة تحت، ما تحرك الشاشة) */
@Composable
fun QuickOver(q: QuickInfo, conn: TableConnection, modifier: Modifier, exit: () -> Unit) {
    val n = kotlin.math.ceil(secondsLeft(q.endsAt)).toInt()
    Column(
        modifier.padding(horizontal = 14.dp).fillMaxWidth().background(Color(0xF50B1A14), RoundedCornerShape(18.dp)).border(1.5.dp, Palette.gold, RoundedCornerShape(18.dp)).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(if (q.endsAt == null) "خلصت اللعبة" else "وافق ${q.yes.size} من ${q.humans}، تبدأ بعد $n ثانية", color = Palette.goldSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (q.mine) "✓ وافقت" else priced("العب مرة ثانية", 1), { conn.send("quickYes") }, Modifier.weight(1f), enabled = !q.mine,
                description = if (q.mine) "وافقت، ننتظر الباقين" else pricedSpoken("العب مرة ثانية"))
            DangerButton("خروج", exit, Modifier.width(100.dp), fill = false)
        }
    }
}
