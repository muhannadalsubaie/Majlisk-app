package com.majlisk.app.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.TableConnection
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.CardsView
import com.majlisk.app.model.PoolView
import com.majlisk.app.model.TableView
import com.majlisk.app.net.jsonOf
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.SecondaryButton
import com.majlisk.app.ui.SmallButton
import kotlinx.coroutines.delay

/** كم تاخذ حركة الضربة على الشاشة (ضربتك تبدأ على طول، وضربة غيرك تشوف العصا قبلها) */
fun poolWait(s: PoolView.Shot, mySeat: Int?): Long = (if (s.seat == mySeat) 0L else POOL_LEAD_MS) + (s.dur * 1000).toLong() + 250

/** البلياردو: صف اللاعبين فوق، والطاولة تحته ثابتة في مكانها. أي شي يطلع يصير فوق الطاولة وما يحركها */
@Composable
fun PoolBoard(v: TableView, c: CardsView, p: PoolView, conn: TableConnection, isOwner: Boolean, modifier: Modifier = Modifier) {
    val press = { id: String ->
        if (Announcer.readerOn) Announcer.interruptNextEvents()
        conn.send(jsonOf("type" to "cards", "action" to jsonOf("op" to "button", "id" to id)))
    }
    val send by rememberUpdatedState(press)
    // النتيجة والدور يبانون بعد ما توقف الكور، مو قبل
    var seen by remember { mutableStateOf(c) }
    // لو وصل تحديث ثاني والكور تتحرك: يكمل نفس الانتظار وما يبدأ من جديد
    val until = remember { longArrayOf(p.no.toLong(), 0L) }
    LaunchedEffect(c) {
        val old = seen.pool
        val last = p.last
        if (p.no.toLong() != until[0]) {
            until[1] = if (last != null && old != null && p.no > old.no) android.os.SystemClock.uptimeMillis() + poolWait(last, v.mySeat) else 0L
            until[0] = p.no.toLong()
        }
        delay((until[1] - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0))
        seen = c
    }
    var table by remember { mutableStateOf<PoolTableView?>(null) }
    var aiming by remember { mutableStateOf(false) }
    // عصا غيرك تتحرك قدامك وهو يصوّب
    LaunchedEffect(table) { val t = table ?: return@LaunchedEffect; conn.cue.collect { m -> m?.let(t::remote) } }
    BackHandler(aiming) { table?.back() }

    Column(modifier.fillMaxWidth().twoFingerSwipes { table?.swipe(it, seen.readLeft to seen.readRight) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // النقاط فوق العصا: لما يضرب أحد من فوق تمر العصا تحتها وما تغطيها
        if (!p.practice) Row(Modifier.fillMaxWidth().height(42.dp).zIndex(2f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            seen.seats.forEach { s -> PlayerBox(v, s, seen.over, Modifier.weight(1f)) }
        }
        // الطاولة من طرف الشاشة لطرفها، وتنزل لآخرها (هوامش الصفحة ما تنطبق عليها)
        val nav = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(LocalDensity.current)
        val down = with(LocalDensity.current) { if (p.practice) 0 else 8.dp.roundToPx() + if (nav <= 32.dp.roundToPx()) (nav - 8.dp.roundToPx()).coerceAtLeast(0) else 0 }
        Box(Modifier.fillMaxWidth().weight(1f).edgeToEdge(16.dp, down).clipToBounds(), contentAlignment = Alignment.BottomCenter) {
            AndroidView(
                factory = { ctx -> PoolTableView(ctx) { send(it) }.also { t -> t.onCue = { m -> conn.sendCue(m) }; t.onMode = { aiming = it }; table = t } },
                update = { it.update(p, v.mySeat, !p.can && !c.over && c.seats.any { s -> s.turn && s.seat != v.mySeat }) },
                modifier = Modifier.fillMaxSize(),
            )
            val b = seen.buttons
            if (b.isNotEmpty() || seen.over) Column(
                Modifier.widthIn(max = 300.dp).padding(12.dp).background(Color(0xF2101012), RoundedCornerShape(18.dp)).border(1.dp, Palette.gold.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(seen.status, color = Palette.goldSoft, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                b.forEach { x -> if (x.primary) PrimaryButton(x.label, { send(x.id) }) else SecondaryButton(x.label, { send(x.id) }) }
                if (seen.over && isOwner) NewMatchButton("مباراة جديدة", v, conn)
            }
        }
        // التدريب: أزراره ثابتة تحت الطاولة
        if (p.practice) ButtonsBar {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val can = p.can
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SmallButton("رتّب الكور من جديد", { send("rack") }, enabled = can, compact = true) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SmallButton("ارجع قبل الضربة", { send("undo") }, enabled = can && p.undo, compact = true) }
            }
        }
    }
}

/** يكبر عن مكانه: يمين ويسار بقد هامش الصفحة، وتحت بقد [down] بكسل */
private fun Modifier.edgeToEdge(side: androidx.compose.ui.unit.Dp, down: Int) = layout { m, c ->
    val e = side.roundToPx()
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth + e * 2, c.maxHeight + down))
    layout(c.maxWidth, c.maxHeight) { p.place(-e, 0) }
}

/** اسم اللاعب ونوع كوره وكم باقي له، واللي عليه الدور مضيء */
@Composable
private fun PlayerBox(v: TableView, s: com.majlisk.app.model.CardsSeat, over: Boolean, modifier: Modifier) {
    val me = s.seat == v.mySeat
    val target = v.seatUids.getOrNull(s.seat)
    val human = !me && target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
    val name = if (me) "أنت" else s.name
    val on = s.turn && !over
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.fillMaxHeight().background(if (on) Palette.gold.copy(alpha = 0.18f) else Color(0x66000000), shape)
            .border(if (on) 2.dp else 1.dp, if (on) Palette.gold else Color(0x40FFFFFF), shape)
            .then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
            .clearAndSetSemantics {
                contentDescription = tr("$name${lvlSay(v, s.seat)}، ${s.note}${if (on) "، عليه الدور" else ""}")
                if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
            }.padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(name, color = if (on) Palette.gold else Palette.text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.note, color = Palette.textDim, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
