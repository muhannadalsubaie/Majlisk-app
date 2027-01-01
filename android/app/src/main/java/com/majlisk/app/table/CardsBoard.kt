package com.majlisk.app.table

import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusable
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Sounds
import com.majlisk.app.data.TableConnection
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.CardFace
import com.majlisk.app.model.CardsProgress
import com.majlisk.app.model.CardsView
import com.majlisk.app.model.TableView
import com.majlisk.app.net.jsonOf
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.SecondaryButton
import kotlinx.coroutines.delay
import org.json.JSONArray

/** ورقة مرسومة: رقمها ونوعها (الأحمر للهاص والديمن)، والجوكر نجمة */
@Composable
fun CardsFace(c: CardFace, w: Int, h: Int, dim: Boolean = false, modifier: Modifier = Modifier, selected: Boolean = false) {
    // نفس أوراق البلوت (والمشترك يختار شكلها من المظهر)، والجوكر ورقة بنفس الطقم
    Box(modifier.size(w.dp, h.dp), contentAlignment = Alignment.Center) {
        // نفس حافة أوراق البلوت (لون الحافة يختاره المشترك)
        val edge = com.majlisk.app.data.Look.edge
        val face = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color.White)
            .border(if (edge == Color(0xFFCFC9B8)) 0.5.dp else 2.dp, edge, RoundedCornerShape(6.dp))
        if (c.lono != null) { LonoFaceCard(c.lono, w.dp, dim = dim, selected = selected); return@Box }
        if (c.joker) com.majlisk.app.table.JokerFace(face)
        else com.majlisk.app.table.CardFace(com.majlisk.app.model.Card(c.s, c.r), face)
        // غير المسموحة: تغميق خفيف
        if (dim) Box(Modifier.fillMaxSize().background(Color(0x66000000), RoundedCornerShape(7.dp)))
        // المحددة (الكونكان والشايب): إطار وخلفية ذهبية وعلامة ✓، تبان واضحة بدون قارئ الشاشة
        if (selected) {
            Box(Modifier.fillMaxSize().background(Color(0x55F6D35A), RoundedCornerShape(7.dp)).border(2.dp, Color(0xFFD4AF37), RoundedCornerShape(7.dp)))
            Text("✓", color = Color(0xFF1B5E20), fontSize = (w * 0.3f).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).background(Color(0xFFF6E4A0), RoundedCornerShape(4.dp)).padding(horizontal = 2.dp).clearAndSetSemantics { })
        }
    }
}

/** كشف مؤقت جنب الأسماء (التريكس فرق: مين معه رقم ٢): يتعبى ٥ ثواني ويتفضى */
/** الألعاب اللي فيها تحديد أوراق (لها سطر «محدد» محجوز) */
private val SELECT_GAMES = setOf("konkan", "shayeb", "n99")

private object SeatReveal {
    val shown = androidx.compose.runtime.mutableStateMapOf<Int, List<com.majlisk.app.model.CardFace>>()
    val text = androidx.compose.runtime.mutableStateMapOf<Int, String>()
}

/** اللاعب في سطر واحد (تركس الجوال القصير): اسمه ومؤقته وكم ورقة معه، وأوراق ٢ المكشوفة جنبه */
@Composable
private fun CardsSeatChip(v: TableView, s: com.majlisk.app.model.CardsSeat, modifier: Modifier = Modifier) {
    val me = s.seat == v.mySeat
    val name = if (me) "أنت" else s.name
    val target = v.seatUids.getOrNull(s.seat)
    val human = !me && target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
    val twos = SeatReveal.text[s.seat].orEmpty()
    Row(
        modifier.height(24.dp).background(Color(0xFF173D2C), RoundedCornerShape(12.dp))
            .border(if (s.turn) 2.dp else 1.dp, if (s.turn) Palette.gold else Color(0xFF2C5A44), RoundedCornerShape(12.dp))
            .then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
            .clearAndSetSemantics {
                contentDescription = tr("$name${lvlSay(v, s.seat)}، ${s.count} ${if (s.count == 1) "ورقة" else "أوراق"}${if (s.note.isNotEmpty()) "، ${s.note}" else ""}${if (twos.isNotEmpty()) "، معه $twos" else ""}${if (s.turn) "، عليه الدور" else ""}")
                if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
            }
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
    ) {
        TurnClock(v, s.seat, s.turn)
        FitText(name, 11f, if (s.turn) Palette.gold else Palette.text, Modifier.weight(1f, fill = false), bold = true)
        // المستوى جنب الاسم (مربع صغير، ما يحرك شي)
        if (!me && v.kind != "baloot" && v.seats.getOrNull(s.seat)?.isBot != true) v.levels[s.seat]?.let { lv ->
            Text(LEVEL_NAMES.getOrElse(lv) { "" }, color = Color(0xFFF5D77A), fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                modifier = Modifier.background(Color(0xE6140A0A), RoundedCornerShape(6.dp)).border(1.dp, Color(0x8CD4AF37), RoundedCornerShape(6.dp)).padding(horizontal = 3.dp))
        }
        val cards = SeatReveal.shown[s.seat].orEmpty()
        if (cards.isEmpty()) Text("🂠${s.count}", color = Palette.textDim, fontSize = 10.sp, maxLines = 1, softWrap = false)
        else Row(horizontalArrangement = Arrangement.spacedBy(if (cards.size > 2) (-3).dp else 1.dp)) { cards.forEach { CardsFace(it, 13, 19) } }
    }
}

/** لاعب حول الطاولة: صورته (ومؤقت الدور حولها)، واسمه، وكم ورقة معه، وملاحظته */
@Composable
/** small: صف التركس (الأربعة جنب بعض فوق الطاولة)، أصغر شوي */
private fun CardsSeatTag(v: TableView, s: com.majlisk.app.model.CardsSeat, small: Boolean = false) {
    val me = s.seat == v.mySeat
    val target = v.seatUids.getOrNull(s.seat)
    val human = !me && target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
    Column(
        Modifier.width(if (small) 68.dp else 76.dp)
            // الضغط على اسم اللاعب: خياراته (صداقة، إبلاغ…)
            .then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
            .semantics(mergeDescendants = true) {
            val twos = SeatReveal.text[s.seat].orEmpty()
            contentDescription = tr("${if (me) "أنت" else s.name}${lvlSay(v, s.seat)}، ${s.count} ${if (s.count == 1) "ورقة" else "أوراق"}${if (s.note.isNotEmpty()) "، ${s.note}" else ""}${if (twos.isNotEmpty()) "، معه $twos" else ""}${if (s.turn) "، عليه الدور" else ""}")
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TurnAvatar(v, s.seat, s.turn, v.seatUids.getOrNull(s.seat), s.name, if (small) 34.dp else 44.dp)
        Text(if (me) "أنت" else s.name, color = Palette.text, fontSize = if (small) 11.sp else 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("🂠 ${s.count}", color = Palette.textDim, fontSize = if (small) 10.sp else 11.sp)
        if (!small || s.note.isNotEmpty()) Text(s.note.ifEmpty { " " }, color = Palette.goldSoft, fontSize = if (small) 10.sp else 11.sp, maxLines = 1)
        // التريكس فرق: أوراق رقم ٢ اللي معه مكشوفة جنب بعض طول التركس (قارئ الشاشة يقراها مع اسمه)
        SeatReveal.shown[s.seat]?.takeIf { it.isNotEmpty() }?.let { cards ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.clearAndSetSemantics { }) {
                // على قد عرض اسم اللاعب: ورقتين بحجم واضح، وأكثر تصغر شوي
                // (صف التركس الصغير: أصغر عشان ما ياخذ من مكان صفوف الطاولة)
                val w = when (cards.size) { 1, 2 -> if (small) 22 else 32; 3 -> if (small) 18 else 23; else -> if (small) 14 else 17 }
                cards.forEach { CardsFace(it, w, (w * 1.45f).toInt()) }
            }
        }
    }
}

/**
 * الكنكان: مربعات اللاعبين فوق الطاولة. فردي: كل لاعب بمربعه (اسمه، أوراقه، نازل، نقاطه) جنب بعض، وتصغر كل ما زادوا.
 * فرق: كل شريكين بمربعيهم داخل مربع كبير للفريق، وتحتهم نقاط الفريق. اللي عليه الدور: إطار ذهبي و⏱
 */
@Composable
private fun KonkanPlayers(v: TableView, c: CardsView) {
    val seats = c.seats
    val teams = v.optTeams && seats.size == 4 && c.scores.size == 2
    val big = seats.size <= 4
    val nameSp = if (big) 14.sp else if (seats.size <= 5) 13.sp else 11.sp
    val infoSp = if (big) 12.sp else 10.sp
    val gold = Palette.gold
    val box: @Composable (com.majlisk.app.model.CardsSeat, Int?, Modifier) -> Unit = { s, score, mod ->
        val me = s.seat == v.mySeat
        val target = v.seatUids.getOrNull(s.seat)
        val human = !me && target != null && !target.startsWith("bot-") && v.seats.getOrNull(s.seat)?.isBot != true
        val name = if (me) "أنت" else s.name
        Column(
            mod.background(Color(0xFF173D2C), RoundedCornerShape(12.dp))
                .then(if (s.turn) Modifier.border(2.dp, gold, RoundedCornerShape(12.dp)) else Modifier)
                .then(if (human) Modifier.clickable(onClickLabel = tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
                .clearAndSetSemantics {
                    contentDescription = tr("$name، ${s.count} ${if (s.count == 1) "ورقة" else "أوراق"}${if (s.note.isNotEmpty()) "، ${s.note}" else ""}${score?.let { "، النقاط $it" } ?: ""}${if (s.turn) "، عليه الدور" else ""}")
                    if (human) onClick(tr("خيارات اللاعب")) { PlayerMenu.open.value = target; true }
                }
                .padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (s.turn) "⏱ $name" else name, color = if (s.turn) gold else Palette.text, fontSize = nameSp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text("🂠 ${s.count}${if (s.note.isNotEmpty()) " · ${s.note}" else ""}", color = Palette.textDim, fontSize = infoSp, maxLines = 1)
            if (score != null) Text("$score", color = gold, fontSize = if (big) 18.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (teams) 8.dp else 5.dp)) {
        if (teams) {
            (0..1).forEach { t ->
                val pair = seats.filterIndexed { i, _ -> i % 2 == t }
                val turn = pair.any { it.turn }
                Column(
                    Modifier.weight(1f).background(Color(0xFF12301F), RoundedCornerShape(16.dp))
                        .border(if (turn) 2.dp else 1.dp, if (turn) gold else Color(0xFF2C5A40), RoundedCornerShape(16.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) { pair.forEach { box(it, null, Modifier.weight(1f)) } }
                    val (tn, tv) = c.scores[t]
                    Text("$tv", color = gold, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { contentDescription = tr("$tn $tv") })
                }
            }
        } else seats.forEachIndexed { i, s -> box(s, c.scores.getOrNull(i)?.second, Modifier.weight(1f)) }
    }
}

/**
 * لوحة ألعاب الورق الجديدة (طرنيب، تريكس، كنكان، شايب): نفس الشكل للأربع، والخادم يحدد المحتوى.
 * كل جزء له مكان محجوز (الحالة، النقاط، اللاعبين، الأرض، الأزرار، الأوراق) فالشاشة ما تتحرك.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardsBoard(v: TableView, c: CardsView, conn: TableConnection, isOwner: Boolean, modifier: Modifier = Modifier) {
    // البلياردو: طاولته الخاصة
    if (c.game == "pool" && c.pool != null) { PoolBoard(v, c, c.pool, conn, isOwner, modifier); return }
    val latest by rememberUpdatedState(c)
    // الكنكان: الأوراق المحددة (تنمسح لما تنلعب أو يخلص دورك)
    var selected by remember { mutableStateOf(setOf<Int>()) }
    val handIds = c.hand.map { it.face.id }.toSet()
    if (selected.any { it !in handIds }) selected = selected.filter { it in handIds }.toSet()
    val send = { action: org.json.JSONObject ->
        if (Announcer.readerOn) Announcer.interruptNextEvents()
        conn.send(jsonOf("type" to "cards", "action" to action))
    }
    // سحبت ورقة (الكونكان والشايب): قارئ الشاشة يقول وش الورقة اللي جتك (الخادم يقول للكل «سحب ورقة» بس)
    var drawAt by remember { mutableStateOf(0L) }
    var drawFromPile by remember { mutableStateOf(false) }
    var prevIds by remember(c.game) { mutableStateOf(handIds) }
    LaunchedEffect(handIds) {
        val added = handIds - prevIds
        prevIds = handIds
        if (drawAt > 0 && System.currentTimeMillis() - drawAt < 8000 && added.size == 1) {
            drawAt = 0
            c.hand.firstOrNull { it.face.id in added }?.let { Announcer.announceGame("${if (drawFromPile) "أخذت" else "سحبت"} ${it.label}") }
        }
    }
    val press = { id: String, needs: Boolean ->
        if (id.startsWith("draw:")) { drawAt = System.currentTimeMillis(); drawFromPile = id == "draw:pile" }
        when {
            needs && selected.isEmpty() -> Announcer.announceNow("حدد أوراق أول")
            else -> {
                val a = jsonOf("op" to "button", "id" to id)
                if (needs || id.startsWith("pile:")) a.put("cards", JSONArray(selected.toList()))
                send(a)
                if (needs || id.startsWith("pile:")) selected = emptySet()
            }
        }
    }

    // الجوال القصير: كل جزء ياخذ أقل مكان يكفيه، عشان الطاولة وأوراقك يبانون كاملين
    val short = shortScreen()
    val lastDown = remember { longArrayOf(0L) }
    // لونو: آخر سحبة أفقية (الاتجاه والوقت) عشان السحبتين ورا بعض
    val lastSide = remember { longArrayOf(-1L, 0L) }
    // أصوات الحركات ونغمة الدور: من الاتصال نفسه (CardsGameSounds)، فتشتغل والتطبيق في الخلفية

    Column(
        modifier.fillMaxWidth().twoFingerSwipes {
            val x = latest
            // سحبتين لتحت ورا بعض (خلال ثانية): الإجراء الأهم (لونو: الكشف، فاركل: رمي النرد)
            val now = System.currentTimeMillis()
            // فاركل: سحبة لتحت ترمي، ومن اليمين لليسار تحدد كل النرد اللي يجيب نقاط
            if (x.game == "farkle" && it == SwipeDir.Down) { quickAction(x, press); return@twoFingerSwipes }
            if (x.game == "farkle" && it == SwipeDir.Left) { farklePickAll(x, press); return@twoFingerSwipes }
            // لونو: سحبتين من اليمين لليسار تعلن لونو، وسحبتين من اليسار لليمين تسحب ورقة
            if (x.game == "lono" && (it == SwipeDir.Left || it == SwipeDir.Right)) {
                if (lastSide[0] == it.ordinal.toLong() && now - lastSide[1] < 1000) {
                    lastSide[0] = -1L
                    lonoSide(x, press, it == SwipeDir.Left)
                    return@twoFingerSwipes
                }
                lastSide[0] = it.ordinal.toLong(); lastSide[1] = now
            } else lastSide[0] = -1L
            if (it == SwipeDir.Down && x.game in QUICK_GAMES && now - lastDown[0] < 1000) {
                lastDown[0] = 0L
                quickAction(x, press)
                return@twoFingerSwipes
            }
            lastDown[0] = if (it == SwipeDir.Down) now else 0L
            Announcer.announceNow(when (it) { SwipeDir.Up -> x.readUp; SwipeDir.Down -> x.readDown; SwipeDir.Left -> x.readLeft; SwipeDir.Right -> x.readRight })
        },
        verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 6.dp),
    ) {
        // الحالة: سطر واحد ثابت (الشطرنج: حالته فوق جنب «القائمة»، فالرقعة تاخذ سطرها)
        if (c.game != "chess") Text(c.status.ifEmpty { " " }, color = Palette.goldSoft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics {
                heading()
                // شرط الفوز سطره مخفي في الجوال القصير، فيُقرأ مع الحالة
                if (short && c.game == "konkan") contentDescription = tr(listOf(c.status, c.board?.sub.orEmpty()).filter { it.isNotEmpty() }.joinToString(". "))
            })
        // الكنكان: مربعات اللاعبين فوق (بدل صور اللاعبين حول الطاولة)، وفيها النقاط
        val wide = c.game in WIDE_GAMES
        val konkanBoxes = c.game == "konkan" || wide
        if (c.game == "konkan") KonkanPlayers(v, c) else if (wide) NewGamePlayers(v, c)
        // النقاط
        if (short && !konkanBoxes && c.game != "chess") { if (c.scores.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // الجوال القصير: الاسم والنقاط في سطر واحد
            c.scores.forEach { (name, value) ->
                Row(Modifier.weight(1f).height(24.dp).background(Color(0xFF173D2C), RoundedCornerShape(10.dp)).padding(horizontal = 6.dp).clearAndSetSemantics { contentDescription = tr("$name $value") },
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    FitText(name, 11f, Palette.textDim, Modifier.weight(1f, fill = false))
                    Text("$value", color = Palette.gold, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        } }
        else if (!konkanBoxes && c.game != "chess") Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            c.scores.forEach { (name, value) ->
                Column(
                    Modifier.weight(1f).background(Color(0xFF173D2C), RoundedCornerShape(10.dp)).padding(vertical = 3.dp)
                        .clearAndSetSemantics { contentDescription = tr("$name $value") },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(name, color = Palette.textDim, fontSize = 11.sp, maxLines = 1)
                    Text("$value", color = Palette.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        // الشطرنج: لوحته الخاصة بدل الطاولة واليد
        if (c.game == "chess" && c.chess != null) { ChessBoard(v, c, c.chess, conn, isOwner, Modifier.weight(1f)); return@Column }
        // الطاولة مثل البلوت: اللاعبين حولها (اللي بعدك على جنب، واللي قدامك فوق) ووسطها الأرض
        val myIdx = c.seats.indexOfFirst { it.seat == v.mySeat }
        val n = c.seats.size
        val others = if (myIdx >= 0) (1 until n).map { c.seats[(myIdx + it) % n] } else c.seats.drop(1)
        // 4 لاعبين أو أقل: واحد فوق واثنين على الجنبين. أكثر (الكنكان والشايب حتى 7): أول واحد وآخر واحد على الجنبين، والباقي صف فوق
        val many = others.size > 3
        val top = when (others.size) { 1 -> others[0]; 3 -> others[1]; else -> null }
        val topRow = if (many) others.subList(1, others.size - 1) else listOfNotNull(top)
        val side1 = when { many -> others.first(); others.size == 2 || others.size == 3 -> others[0]; else -> null }
        val side2 = when { many -> others.last(); others.size == 2 -> others[1]; others.size == 3 -> others[2]; else -> null }
        val stack = c.piles.firstOrNull { it.id == "stack" }
        // الأكلة المكتملة: تبقى على الطاولة لحظة (تشوف آخر ورقة) وتنشال مع صوت الأخذ، بدل ما تنتظر أول ورقة في الأكلة الجاية
        var doneHidden by remember { mutableStateOf(false) }
        val doneKey = if (c.centerDone) c.center.joinToString { "${it.first}:${it.second.id}" } else ""
        LaunchedEffect(doneKey) { doneHidden = false; if (doneKey.isNotEmpty()) { delay(850); doneHidden = true } }
        val centerShown = if (c.centerDone && doneHidden) emptyList() else c.center
        val board = c.board
        // كشف رقم ٢ (التريكس فرق): يبقى جنب الأسماء طول التركس
        LaunchedEffect(c.revealKey) {
            SeatReveal.shown.clear(); SeatReveal.text.clear()
            if (c.revealKey.isNotEmpty()) { SeatReveal.shown.putAll(c.reveal); SeatReveal.text.putAll(c.revealText) }
        }
        val trixRows = board?.rows.orEmpty()
        // فيه مجموعات تحت الطاولة (تنزيلات الكنكان): الطاولة أصغر عشان تبان كلها
        // الكنكان: مكان التنزيلات محجوز من أول اللعبة (والطاولة بحجمها الصغير)، فلما تزيد التنزيلات ما تنزل الطاولة ولا تتحرك
        val hasRows = c.game == "konkan" || c.piles.any { it.id != "stack" }
        // المشاهد ما عنده أوراق ولا أزرار: ما نحجز لها مكان
        val watcher = myIdx < 0
        // رأس اللوحة: اسم العقد بلونه، ووش تتجنب، وعقود المملكة
        // (الكنكان في الجوال القصير: مكان سطر شرط الفوز للتنزيلات، ويُقرأ مع الحالة)
        board?.takeIf { !(short && c.game == "konkan") && (it.title.isNotEmpty() || it.sub.isNotEmpty() || it.steps.isNotEmpty()) }?.let { CardsBoardHeader(it) }
        // الشايب: أوراق اللي تسحب منه مقلوبة فوق الطاولة. مكانها محجوز طول اللعب (تطلع وتختفي مع دورك)
        // فالطاولة ما تطلع وتنزل
        if (c.game == "shayeb" && !watcher && !c.over) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ShayebDrawSlot()
                board?.draw?.let { d -> ShayebDrawRow(d) { i -> press("draw:$i", false) } }
            }
        } else board?.draw?.let { d -> ShayebDrawRow(d) { i -> press("draw:$i", false) } }
        if (wide) WideTable(v, c, centerShown, { press(it, false) }, Modifier.weight(10f))
        // الطاولة في نص المساحة الباقية: أوراقك والأزرار دايماً آخر الشاشة، ولو ضاقت الشاشة الطاولة هي اللي تصغر (مو أوراقك)
        else Box(if (hasRows) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Column(
            Modifier.fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0x661B4D39), Color.Transparent)), RoundedCornerShape(24.dp))
                .padding(vertical = if (short) 2.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 6.dp),
        ) {
            if (trixRows.isNotEmpty()) {
                // التركس: اللاعبين الأربعة (وأنت معهم) في صف واحد فوق بحجم أصغر، والطاولة كلها بعرض الشاشة لصفوف الأنواع الأربعة
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val all = if (myIdx >= 0) listOf(c.seats[myIdx]) + others else c.seats
                    if (short) all.forEach { CardsSeatChip(v, it, Modifier.weight(1f).padding(horizontal = 2.dp)) }
                    else all.forEach { CardsSeatTag(v, it, small = true) }
                }
                Box(
                    Modifier.fillMaxWidth()
                        .background(com.majlisk.app.data.Look.cardsFelt(c.game), com.majlisk.app.data.Look.trixShapeOf(oval = false))
                        .border(3.dp, com.majlisk.app.data.Look.cardsRim(c.game), com.majlisk.app.data.Look.trixShapeOf(oval = false)),
                ) { TrixRows(trixRows) }
            } else {
                // الجوال القصير: اللي فوق بحجم أصغر (والتركس سطر واحد) عشان الطاولة ما تنضغط
                val chipTop = short && c.game == "trix"
                if (!konkanBoxes) Row(Modifier.fillMaxWidth().heightIn(min = if (hasRows || short) 0.dp else 92.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    topRow.forEach { if (chipTop) CardsSeatChip(v, it, Modifier.width(120.dp)) else CardsSeatTag(v, it, small = short) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!konkanBoxes) Box(Modifier.width(76.dp), contentAlignment = Alignment.Center) { side1?.let { CardsSeatTag(v, it, small = short && c.game != "lono") } }
                    else Spacer(Modifier.width(30.dp))
                    // وسط الطاولة: الأكلة الحالية (وفوقها الأوراق الخطرة وعداد العقد)، أو السحب والأرض (الكنكان)، أو كومة الأزواج (الشايب)
                    val heaps = board?.stock != null || board?.discard != null
                    val marks = board?.marks.orEmpty()
                    // التركس: مكان الأوراق الخطرة والعداد محجوز في كل العقود (فيه عقود فيها أوراق خطرة وعقود لا)،
                    // فالطاولة بنفس الحجم والأكلة بنفس المكان طول اللعبة، ما تكبر وتصغر مع تغيّر العقد
                    val trix = c.game == "trix"
                    // التركس: شكل الطاولة من «تخصيص الشكل» (الزوايا بس، والمقاس نفسه)
                    val ovalShape = if (trix) com.majlisk.app.data.Look.trixShapeOf(oval = true) else RoundedCornerShape(70.dp)
                    Box(
                        // أقل حجم يسع الأكلة مع مكان الأوراق الخطرة والعداد (كانت تنضغط لين تنقص الأوراق تحت)
                        Modifier.weight(1f).then(if (hasRows) Modifier.height(if (short) 78.dp else 112.dp) else Modifier.heightIn(min = if (marks.isNotEmpty() || trix) (if (short) 138.dp else 150.dp) else if (short) 76.dp else 90.dp).height(if (marks.isNotEmpty() || trix) 200.dp else 160.dp))
                            .background(com.majlisk.app.data.Look.cardsFelt(c.game), ovalShape)
                            .border(3.dp, com.majlisk.app.data.Look.cardsRim(c.game), ovalShape)
                            .then(if (heaps) Modifier else Modifier.semantics(mergeDescendants = true) {
                                contentDescription = tr(stack?.let { "${it.title}: ${it.text}" }
                                    ?: listOfNotNull(c.readLeft, board?.read?.takeIf { it.isNotEmpty() }).joinToString(". "))
                            }),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (stack != null) {
                            stack.cards.forEachIndexed { i, f ->
                                CardsFace(f, 40, 58, modifier = Modifier.graphicsLayer {
                                    rotationZ = ((i * 37) % 30 - 15).toFloat()
                                    // الجوال القصير طاولته أقصر: الكومة تصغر وتبقى داخلها
                                    if (short) { scaleX = 0.8f; scaleY = 0.8f }
                                    translationX = (((i * 53) % 24) - 12).toFloat()
                                    translationY = (((i * 29) % 16) - 8).toFloat()
                                })
                            }
                        } else if (heaps) {
                            if (c.game == "lono" && board != null) LonoCenter(board, c.buttons.any { it.id == "accept" }) { press(if (c.buttons.any { it.id == "accept" }) "accept" else "draw", false) }
                            else KonkanHeaps(board?.stock, board?.discard, { press("draw:stock", false) }, { press("draw:pile", false) })
                        } else Box(Modifier.fillMaxSize()) {
                            // الأوراق الخطرة (شايب الهاص والبنات): صف صغير داخل الطاولة من فوق، بعيد عن إطارها
                            if (marks.isNotEmpty()) Box(Modifier.align(Alignment.TopCenter).padding(top = 14.dp)) { CardsMarksRow(board!!, small = true) }
                            // الأكلة مثل البلوت: ورقة كل لاعب جهته (أنت تحت، اللي قدامك فوق، والجنبين على الجنبين)
                            val bottomSeat = if (myIdx >= 0) v.mySeat else c.seats.firstOrNull()?.seat
                            val counter = board?.counter?.takeIf { it.isNotEmpty() }
                            Box(Modifier.fillMaxSize().padding(top = if (marks.isNotEmpty() || trix) 62.dp else 8.dp, bottom = if (counter != null || trix) 20.dp else 8.dp, start = 18.dp, end = 18.dp)) {
                                centerShown.forEach { (seat, face) ->
                                    val (align, tilt) = when (seat) {
                                        bottomSeat -> Alignment.BottomCenter to -2f
                                        top?.seat -> Alignment.TopCenter to 3f
                                        side1?.seat -> Alignment.CenterStart to -5f
                                        side2?.seat -> Alignment.CenterEnd to 5f
                                        else -> Alignment.Center to 0f
                                    }
                                    // ميلان خفيف (مثل الورقة المرمية)، والرقم يبقى مقروء
                                    CardsFace(face, 38, 55, modifier = Modifier.align(align).graphicsLayer { rotationZ = tilt })
                                }
                            }
                            counter?.let {
                                Text(it, color = boardTone(board?.tone.orEmpty()), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clearAndSetSemantics { })
                            }
                        }
                    }
                    if (!konkanBoxes) Box(Modifier.width(76.dp), contentAlignment = Alignment.Center) { side2?.let { CardsSeatTag(v, it, small = short && c.game != "lono") } }
                    else Spacer(Modifier.width(30.dp))
                }
            }
            // المشاهد: أول لاعب تحت الطاولة
            if (myIdx < 0 && !konkanBoxes && trixRows.isEmpty()) c.seats.firstOrNull()?.let { CardsSeatTag(v, it) }
        } }
        // المجموعات (تنزيلات الكنكان، صفوف التركس): تنضغط في الكنكان للصق المحدد عليها
        // التنزيلات تتمرر داخل مكانها الثابت (ما تكبر وتدفع الطاولة)
        // مكانها محجوز في الكنكان بس (وأي لعبة فيها مجموعات): الألعاب الثانية ما تحجز مكان فاضي ياخذ من الطاولة
        if (hasRows) Column(Modifier.fillMaxWidth().weight(1f).heightIn(min = if (c.game == "konkan") 0.dp else 120.dp).clipToBounds().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            var lastGroup = ""
            c.piles.filter { it.id != "stack" }.forEach { p ->
                // الكنكان: تنزيلات كل لاعب تحت اسمه
                if (p.group.isNotEmpty() && p.group != lastGroup) {
                    lastGroup = p.group
                    Text(p.group, color = Palette.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp).clearAndSetSemantics { })
                }
                val canLay = c.select && c.myTurn && p.id.startsWith("meld:")
                Row(
                    Modifier.fillMaxWidth().background(Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                        .then(if (canLay) Modifier.clickable(role = Role.Button) { press("pile:${p.id}", true) } else Modifier)
                        .padding(4.dp)
                        .semantics(mergeDescendants = true) { contentDescription = tr("${p.title}، ${p.text}${if (canLay) "، اضغط للصق الأوراق المحددة" else ""}") },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (c.game == "konkan") {
                        // الكنكان: أوراق كبيرة متراكبة (يبان رقم ونوع كل ورقة والأخيرة كاملة)، واسم المشروع لقارئ الشاشة بس
                        val (mw, mh, ms) = if (short) Triple(36, 50, 24) else Triple(46, 64, 31)
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).clearAndSetSemantics { }) {
                            val n = p.cards.size
                            val step = if (n < 2) ms else minOf(ms, ((maxWidth.value - mw) / (n - 1)).toInt())
                            Row(horizontalArrangement = Arrangement.spacedBy((step - mw).dp)) { p.cards.forEach { CardsFace(it, mw, mh) } }
                        }
                    } else {
                        Text(p.title, color = Palette.goldSoft, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(56.dp).clearAndSetSemantics { })
                        // صف طويل: الأوراق فوق بعض شوي عشان يبان الصف كامل
                        Row(horizontalArrangement = Arrangement.spacedBy(if (p.cards.size > 8) (-8).dp else 3.dp)) { p.cards.forEach { CardsFace(it, 24, 34) } }
                    }
                }
            }
        }
        // «رجوع» ما يطلع: الورقة اللي اخترتها خلاص، تختار من اللي تحت
        val shownButtons = c.buttons.filter { it.id != "cancel" && !(board?.draw != null && it.id.startsWith("draw:")) }
        // لونو: السحب (ورقة أو 2 أو 4) بلمسة وحدة على كومة السحب (وللكفيف إجراء على الورقة)، فما يطلع زر
        val visibleButtons = shownButtons.filter { !(c.game == "lono" && (it.id == "draw" || it.id == "accept")) }
        // الكنكان: شريط الفتح (مجموع تنزيلك من الـ51)
        // مكانه محجوز طول اللعب (يطلع ويختفي حسب حالتك) فما يدف الأزرار واليد
        if (c.game == "konkan" && !watcher && !c.over) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.alpha(0f).clearAndSetSemantics { }) { KonkanProgress(CardsProgress(0, 1, " ")) }
                board?.progress?.let { KonkanProgress(it) }
                // الجوال القصير: «محدد» على نفس السطر من الجهة الثانية (بدل سطر لحاله)
                if (short && c.select && selected.isNotEmpty()) Text("محدد ${selected.size}", color = Palette.goldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics { })
            }
        } else board?.progress?.let { KonkanProgress(it) }
        // أوراقك: كل ورقة مربوطة بمكانها في اليد (مثل البلوت) فالمؤشر ما يقفز بعد ما تلعب
        // سطر «محدد»: للألعاب اللي فيها تحديد أوراق بس (الكنكان والشايب)
        if (!watcher && c.game in SELECT_GAMES && !(short && c.game == "konkan")) Text(if (c.select && selected.isNotEmpty()) "محدد ${selected.size}" else " ", color = Palette.goldSoft, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }, textAlign = TextAlign.Center)
        val handActions = buildList {
            board?.draw?.let { d -> for (k in 1..d.count) add(com.majlisk.app.i18n.A11yAction("اسحب كرت $k") { press("draw:${k - 1}", false); true }) }
            shownButtons.forEach { b -> add(com.majlisk.app.i18n.A11yAction(b.label) { press(b.id, b.needsSelection); true }) }
        }
        val slotFocus = remember { mutableMapOf<Int, FocusRequester>() }
        var playedPos by remember { mutableStateOf<Int?>(null) }
        val handSize = c.hand.size
        LaunchedEffect(handSize) {
            val p = playedPos ?: return@LaunchedEffect
            playedPos = null
            if (p >= handSize && handSize > 0 && Announcer.readerOn) { delay(50); runCatching { slotFocus[handSize - 1]?.requestFocus() } }
        }
        // كل نوع مع بعض (الشايب: كل رقم مع بعض عشان تبان الأزواج)، وبين المجموعات فراغ، والمجموعة ما تنقسم على سطرين
        val handGroups = c.hand.withIndex().fold(mutableListOf<MutableList<IndexedValue<com.majlisk.app.model.CardsHandCard>>>()) { acc, x ->
            val k = { h: com.majlisk.app.model.CardsHandCard -> if (c.game == "shayeb") h.face.r else h.face.lono?.c ?: h.face.s }
            if (acc.isNotEmpty() && k(acc.last().last().value) == k(x.value)) acc.last().add(x) else acc.add(mutableListOf(x)); acc
        }
        // اليد: الأوراق جنب بعض بدون تراكب (كل ورقة تنضغط بسهولة)، وكل مجموعة (نوع، أو رقم في الشايب) مع بعض.
        // لو ما كفّى السطر تنزل الأوراق لسطر تحته. حجم الورقة ومكان اليد ثابتين طول اللعبة
        // (المكان يكبر بس لو احتاج، وما يصغر)، فالشاشة ما تطلع وتنزل
        var keptRows by remember(c.game) { mutableStateOf(1) }
        var slotW by remember(c.game) { mutableStateOf(if (short && c.game in SHORT_HAND) SHORT_HAND.getValue(c.game) else HAND_SLOTS.first()) }
        val tapCard = { i: Int, h: com.majlisk.app.model.CardsHandCard ->
            val sel = h.face.id in selected
            when {
                c.select -> { selected = if (sel) selected - h.face.id else selected + h.face.id; Announcer.announceNow(if (sel) "شلت التحديد" else "محددة") }
                !c.myTurn -> Announcer.announceNow("ليس دورك")
                !h.legal -> Sounds.illegal()
                else -> { playedPos = i; if (c.game !in LOCAL_SOUND_SKIP) { Sounds.cardsFx(listOf(if (c.board?.rows.isNullOrEmpty()) "c-card" else "c-row"), null); Sounds.markLocal("cards") }; send(jsonOf("op" to "card", "id" to h.face.id)) }
            }
        }
        // ألعاب الأوراق الكثيرة: أوراق كبيرة متراكبة مثل البلوت (صف واحد، ولو زادت عن ٨ صفين)، ومكانها محجوز
        if (c.game in BIG_HAND) {
            if (!(watcher && c.hand.isEmpty())) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val handH = bigHandHeight(c.game, maxWidth.value, short)
                val spots = bigHandSpots(c.hand.size, maxWidth.value, handH, if (c.game == "lono") 1f / LonoCards.RATIO else 1.45f, c.select || c.game in SELECT_GAMES, com.majlisk.app.i18n.I18n.rtl)
                // النظام يكبّر مربع أي زر أصغر من ٤٨ نقطة لقارئ الشاشة، فينزل على الورقة اللي جنبه: هنا المربع على قد الجزء الظاهر بالضبط
                val vc = androidx.compose.ui.platform.LocalViewConfiguration.current
                val exact = remember(vc) { object : androidx.compose.ui.platform.ViewConfiguration by vc { override val minimumTouchTargetSize get() = androidx.compose.ui.unit.DpSize.Zero } }
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalViewConfiguration provides exact) { Box(Modifier.fillMaxWidth().height(handH.dp).semantics { isTraversalGroup = true }) {
                    c.hand.forEachIndexed { i, h -> key(i) {
                        val p = spots[i]
                        val fr = remember { FocusRequester() }
                        DisposableEffect(Unit) {
                            slotFocus[i] = fr
                            onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                        }
                        val sel = h.face.id in selected
                        val shape = RoundedCornerShape((p.w * 0.08f).dp)
                        // العنصر لقارئ الشاشة مستطيل مستقيم على قد مكان الورقة (الميلان والرفع للرسم بس):
                        // كذا اللي فوقه يقص منه بالضبط، فمربع المؤشر على الجزء الظاهر من الورقة ولا يغطي اللي جنبها
                        Box(
                            Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset(p.x.dp, p.top.dp).zIndex(p.z).size(p.w.dp, p.boxH.dp).focusRequester(fr).focusable()
                                // clear مو merge: رسمة ورقة لونو داخلها عنصر، ومع merge يطلع للقارئ عنصر ثاني بحجم الورقة كاملة يركب على جاراتها
                                .clearAndSetSemantics {
                                    contentDescription = tr(h.label + if (sel) "، محددة" else "")
                                    role = Role.Button
                                    onClick { tapCard(i, h); true }
                                    // ترتيب قارئ الشاشة من اليسار لليمين (حتى بالعربي)، والصف اللي فوق قبل اللي تحته
                                    traversalIndex = p.z
                                    if (handActions.isNotEmpty()) customActions = handActions
                                },
                        ) {
                            // الرسمة أطول من مربعها (الصف اللي فوق)، واللمس عليها كلها
                            val tap by rememberUpdatedState { tapCard(i, h) }
                            Box(Modifier.wrapContentSize(androidx.compose.ui.AbsoluteAlignment.TopLeft, unbounded = true).absoluteOffset(0.dp, (p.drop - if (sel) HAND_LIFT else 0f).dp).size(p.w.dp, p.h.dp)
                                .pointerInput(Unit) { detectTapGestures { tap() } }.graphicsLayer { rotationZ = p.rot }.shadow(4.dp, shape)) {
                                CardsFace(h.face, p.w.toInt(), p.h.toInt())
                                if (c.myTurn && !c.select && !h.legal) Box(Modifier.matchParentSize().background(Color(0x73000000), shape))
                                if (sel) Box(Modifier.matchParentSize().background(Color(0x55F6D35A), shape))
                                if (sel || (h.legal && !c.select)) Box(Modifier.matchParentSize().border(3.dp, Palette.gold, shape))
                                if (h.tip.isNotEmpty() && c.myTurn) HandTip(h.tip, Modifier.align(Alignment.BottomCenter))
                            }
                        }
                    } }
                } }
            }
        } else if (c.game != "farkle") androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val avail = maxWidth
            val sizes = handGroups.map { it.size }
            // الكونكان: ورقة زيادة لما تسحب، فنحجز مكانها من البداية
            val planned = c.hand.size + if (c.game == "konkan") 1 else 0
            // أكبر حجم يخلي اليد في ٣ أسطر أو أقل (وما يرجع يكبر بعد ما صغر)
            // أكبر حجم يخلي اليد في سطرين (عشان ما تنزل تحت الشاشة وتنقص)، ولو ما صار ففي ٣ أسطر
            val smaller = HAND_SLOTS.filter { it <= slotW }
            val fit = smaller.firstOrNull { w -> handRowsCount(sizes, planned, avail, w) <= 2 }
                ?: (if (c.game == "konkan") null else smaller.firstOrNull { w -> handRowsCount(sizes, planned, avail, w) <= 3 }) ?: HAND_SLOTS.last()
            if (fit < slotW) slotW = fit
            val rows = packHand(handGroups, avail, slotW)
            // الكنكان: صفين بس دايماً (لو كثرت الأوراق تصغر)، ومكانها محجوز صفين من أول اللعبة
            val need = maxOf(rows.size, handRowsCount(sizes, planned, avail, slotW), if (c.game == "konkan") 2 else 1)
            if (need > keptRows) keptRows = need
            val cardH = slotW * 1.4f
            val height = if (watcher && c.hand.isEmpty()) 0.dp else cardH * keptRows + HAND_ROW_GAP * (keptRows - 1)
            Column(Modifier.fillMaxWidth().height(height), verticalArrangement = Arrangement.spacedBy(HAND_ROW_GAP), horizontalAlignment = Alignment.CenterHorizontally) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(HAND_GROUP_GAP)) {
                        row.forEach { grp ->
                            Row(horizontalArrangement = Arrangement.spacedBy(HAND_CARD_GAP)) {
                                grp.forEach { (i, h) ->
                                    key(i) {
                                        val fr = remember { FocusRequester() }
                                        DisposableEffect(Unit) {
                                            slotFocus[i] = fr
                                            onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                                        }
                                        val sel = h.face.id in selected
                                        Box(
                                            Modifier.focusRequester(fr)
                                                .size(slotW, cardH)
                                                .border(if (sel) 3.dp else 2.dp, if (sel) Palette.gold else if (h.legal && !c.select) Palette.gold.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(8.dp))
                                                .padding(if (sel) 1.dp else 2.dp)
                                                .clickable(role = Role.Button) { tapCard(i, h) }
                                                .semantics(mergeDescendants = true) {
                                                    contentDescription = tr(h.label + if (sel) "، محددة" else "")
                                                    // الأزرار والسحب كإجراءات على الورقة (مثل الشراء في البلوت): الكفيف ما يحتاج يروح للأزرار
                                                    if (handActions.isNotEmpty()) customActions = handActions
                                                },
                                        ) {
                                            CardsFace(h.face, (slotW.value - 4).toInt(), (cardH.value - 4).toInt(), dim = c.myTurn && !c.select && !h.legal, selected = sel)
                                            if (h.tip.isNotEmpty() && c.myTurn) HandTip(h.tip, Modifier.align(Alignment.BottomCenter))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // الأزرار تحت أوراقك: لوحة مكانها محجوز دايماً، وكلها في صف واحد (لو ما كفّت تتمرر جنب)
        // أزرار كثيرة (اختيار العقد في التركس): أصغر
        val compactButtons = visibleButtons.size >= 5 || visibleButtons.sumOf { it.label.length } > 26
        if (!watcher || (c.over && isOwner)) ButtonsBar {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(if (compactButtons) 4.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // أزرار صغيرة مثل أزرار الشراء في البلوت (وأوراق السحب في الشايب ترسم مقلوبة فوق، ما تطلع أزرار)
                visibleButtons.forEach { b ->
                    // لونو، تغيير اللون واسحب 4: الزر كله بلون الورقة اللي تختاره
                    val lono = when (b.id) { "color:R" -> LonoColor.Red; "color:Y" -> LonoColor.Yellow; "color:G" -> LonoColor.Green; "color:B" -> LonoColor.Blue; else -> null }
                    if (lono != null) com.majlisk.app.ui.RaisedButton(b.label, { press(b.id, b.needsSelection) }, Modifier.widthIn(min = 76.dp), base = Color(lono.argb),
                        content = if (lono == LonoColor.Yellow) Color(0xFF1A1200) else Color.White, border = Color.White, minHeight = 44.dp,
                        padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp), fontSize = 16.sp, maxLines = 1)
                    else com.majlisk.app.ui.SmallButton(b.label, { press(b.id, b.needsSelection) }, primary = b.primary, compact = compactButtons)
                }
                if (c.over && isOwner) NewMatchButton("لعبة جديدة", v, conn)
            }
        }
    }
}

/** ألعاب صوت الورقة فيها يجي من الخادم (لونو: صوت حسب نوع الورقة، سكوبا: أكل أو نزول، 99: حسب الورقة) */
private val LOCAL_SOUND_SKIP = setOf("lono", "n99", "scopa")

/** ألعاب أوراقها كبيرة ومتراكبة بعرض الشاشة (مثل البلوت) */
private val BIG_HAND = setOf("lono", "konkan", "shayeb", "trix", "tarneeb")
/** المحددة ترتفع شوي (مكان الرفع محجوز فوق الأوراق) */
private const val HAND_LIFT = 12f

/** ارتفاع مكان الأوراق الكبيرة: ثابت مهما زادت الأوراق أو نقصت، فالطاولة ما تتحرك */
private fun bigHandHeight(game: String, width: Float, short: Boolean): Float {
    val s = minOf(width / 366f, 1.3f)
    return s * when { game == "lono" -> if (short) 166f else 206f; game == "konkan" -> if (short) 146f else 190f; game == "trix" -> if (short) 130f else 176f; else -> if (short) 156f else 200f }
}

/** مكان ورقة: x وtop وboxH مستطيلها (الصف اللي فوق: الجزء الظاهر بس، فمربع القارئ ما ينزل على الصف اللي تحته)، وdrop وrot للرسم داخله، وz مين فوق */
private class HandSpot(val x: Float, val top: Float, val w: Float, val h: Float, val boxH: Float, val drop: Float, val rot: Float, val z: Float)

/** أماكن الأوراق: إلى ٨ صف واحد كبير، وأكثر صفين متراكبين. رقم كل ورقة (زاويتها اليسار) ظاهر دايماً */
private fun bigHandSpots(n: Int, width: Float, height: Float, ratio: Float, lift: Boolean, rtl: Boolean): List<HandSpot> {
    val s = minOf(width / 366f, 1.3f)
    val base = s * (if (n <= 8) 104f else if (n <= 16) 84f else 74f)
    val room = height - if (lift) HAND_LIFT else 0f
    val two = n > 8
    val off = if (two) (room / base - ratio).coerceIn(0.6f, 0.98f) else 0f
    val w = if (two) minOf(base, room / (ratio + off)) else minOf(base, (room - 10f) / ratio)
    val h = w * ratio
    val rows = if (two) listOf((n + 1) / 2, n / 2) else listOf(n)
    val avail = width - if (two) 0f else 10f
    return rows.flatMapIndexed { row, m ->
        val step = if (m > 1) minOf((avail - w) / (m - 1), w + 4f) else 0f
        val left = (width - w - step * (m - 1)) / 2
        val top = if (two) height - h - (if (row == 0) w * off else 0f) else height - h - 10f
        List(m) { i ->
            val p = if (rtl) m - 1 - i else i
            val t = p - (m - 1) / 2f
            HandSpot(left + p * step, top, w, h, if (!two) h + 10f else if (row == 0) w * off else h, if (two) 0f else t * t * 0.75f, if (two) 0f else t * 1.3f, row * 100f + p)
        }
    }
}

/** ألعاب فوق طاولتها وتحتها أشياء كثيرة: أوراق اليد تبدأ أصغر في الجوال القصير */
private val SHORT_HAND = mapOf("konkan" to 42.dp, "shayeb" to 46.dp, "trix" to 42.dp)

/** عرض خانة الورقة في اليد (من الأكبر للأصغر): أكبر حجم يخلي اليد في صفين (ولو ما صار ففي ٣) */
private val HAND_SLOTS = listOf(54.dp, 52.dp, 50.dp, 48.dp, 46.dp, 44.dp, 42.dp, 40.dp, 38.dp, 36.dp, 34.dp, 31.dp)
private val HAND_CARD_GAP = 2.dp
private val HAND_GROUP_GAP = 8.dp
private val HAND_ROW_GAP = 4.dp

/**
 * يرتّب المجموعات في أسطر بدون تراكب: كل مجموعة جنب اللي قبلها بفاصل صغير، ولو ما دخلت كاملة
 * يتعبّى باقي السطر منها وتكمل في السطر الجاي (عشان تكبر الأوراق في صفين)
 */
private fun <T> packHand(groups: List<List<T>>, avail: androidx.compose.ui.unit.Dp, slot: androidx.compose.ui.unit.Dp): List<List<List<T>>> {
    val rows = mutableListOf<MutableList<List<T>>>()
    var used = 0.dp
    // عرض مجموعة فيها n ورقة
    fun width(n: Int) = slot * n + HAND_CARD_GAP * (n - 1).coerceAtLeast(0)
    val cap = ((avail + HAND_CARD_GAP) / (slot + HAND_CARD_GAP)).toInt().coerceAtLeast(1)
    for (g in groups) {
        var rest = g
        while (rest.isNotEmpty()) {
            val inRow = rows.isNotEmpty() && rows.last().isNotEmpty()
            val start = if (inRow) used + HAND_GROUP_GAP else 0.dp
            // كم ورقة تدخل في باقي السطر الحالي
            val room = if (inRow) ((avail - start + HAND_CARD_GAP) / (slot + HAND_CARD_GAP)).toInt() else 0
            if (inRow && room >= rest.size) {
                rows.last().add(rest); used = start + width(rest.size); rest = emptyList()
            } else if (inRow && room >= 1) {
                // المجموعة ما دخلت كاملة: نعبّي باقي السطر منها والباقي يكمل في السطر الجاي (عشان الأوراق تكبر)
                rows.last().add(rest.take(room)); used = start + width(room); rest = rest.drop(room)
            } else {
                val take = minOf(rest.size, cap)
                rows.add(mutableListOf(rest.take(take))); used = width(take); rest = rest.drop(take)
            }
        }
    }
    return rows
}

/** كم سطر تحتاج اليد بهالحجم (ومعها ورقة زيادة متوقعة لو planned أكبر من الموجود: أسوأ حالة مجموعة لحالها) */
private fun handRowsCount(groupSizes: List<Int>, planned: Int, avail: androidx.compose.ui.unit.Dp, slot: androidx.compose.ui.unit.Dp): Int {
    val extra = (planned - groupSizes.sum()).coerceAtLeast(0)
    val groups = groupSizes.map { List(it) { 0 } } + if (extra > 0) listOf(List(extra) { 0 }) else emptyList()
    return packHand(groups, avail, slot).size.coerceAtLeast(1)
}


/**
 * أصوات ألعاب الورق (الطرنيب والتركس والكنكان والشايب): تُستدعى مع كل حالة تصل من الخادم (لا من الشاشة)،
 * فتشتغل والتطبيق في الخلفية. كانت داخل الشاشة، والشاشة ما تتحدث وأنت برا التطبيق فتسكت الأصوات
 */
class CardsGameSounds {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var started = false
    private var heard: Int? = null
    private var lastTurn: String? = null
    private var timeWarn: Runnable? = null
    private var poolNo = 0
    private val CHESS_MOVES = setOf("ch-move", "ch-capture", "ch-castle", "ch-promote")

    fun update(v: TableView) {
        val c = v.cards ?: run { started = false; heard = null; lastTurn = null; return }
        main.post {
            // أصوات الحركات (توزيع، ورقة، أكلة، سحب، تنزيل…): مرة لكل حركة، وأول ما تفتح الطاولة ما نشغل القديم
            val fx = c.fx
            // البلياردو: أصوات الضربة مع حركتها، ووصفها والدور والفوز بعد ما توقف الكور
            val pool = c.pool
            if (pool != null) {
                val shot = pool.last?.takeIf { started && pool.no > poolNo }
                val stop = shot?.let { poolWait(it, v.mySeat) } ?: 0L
                // الفاول: صوت خطأ لحظة ما يتأكد (سقوط البيضاء أو لمس كورة غلط)، وغيره أول ما توقف الكور. والوصف والدور بعده
                val foul = shot?.takeIf { "فاول" in it.text }?.let { s -> s.foulAt?.let { (if (s.seat == v.mySeat) 0L else POOL_LEAD_MS) + (it * 1000).toLong() } ?: stop }
                val wait = maxOf(stop, (foul ?: 0L) + if (foul != null) 350 else 0)
                if (shot != null) {
                    Sounds.poolShot(shot.sounds, if (shot.seat == v.mySeat) 0L else POOL_LEAD_MS)
                    if (foul != null) Sounds.after(foul) { Sounds.pool("foul") }
                    Sounds.after(wait) { Announcer.announceEvent(shot.text) }
                }
                if (started && fx != null && fx.n != heard) Sounds.after(wait) { Sounds.cardsFx(fx.keys, fx.win?.let { w -> v.mySeat?.takeIf { it >= 0 }?.let { it in w } ?: true /* المشاهد يسمع صوت الفوز */ }, c.game) }
                val turn = if (c.myTurn && !pool.practice) "${pool.no}|${c.prompt}" else null
                if (turn != null && turn != lastTurn) Sounds.after(wait + 350) { Sounds.turn(Announcer.readerOn); if (Announcer.readerOn) Announcer.announceGame(c.prompt) }
                lastTurn = turn; heard = fx?.n; poolNo = pool.no; started = true
                return@post
            }
            if (!started) { started = true; heard = fx?.n }
            else if (fx != null && fx.n != heard) {
                heard = fx.n
                val mine = v.mySeat
                // ورقتك: صوتها اشتغل وقت الضغط، فما نعيده لما يوصل رد الخادم
                val keys0 = if (mine != null && fx.by == mine && Sounds.consumeLocal("cards") && fx.keys.firstOrNull()?.let { it == "c-card" || it == "c-row" || it == "c-draw" } == true) fx.keys.drop(1) else fx.keys
                // الشطرنج: صوت حركتك اشتغل وقت الضغط، ويبقى صوت الكش أو الكش مات
                val keys1 = if (mine != null && fx.by == mine && c.game == "chess" && fx.keys.firstOrNull() in CHESS_MOVES && Sounds.consumeLocal("chess")) fx.keys.drop(1) else keys0
                // صوت لمقاعد معينة («اسم@ثواني#0,2»): يشتغل بس لو مقعدك منهم (٩٩ كلاسيك: كسب وخسارة نقطة)
                val keys = keys1.mapNotNull { k ->
                    val h = k.indexOf('#')
                    if (h < 0) k else if (mine != null && mine in k.substring(h + 1).split(',').mapNotNull { it.toIntOrNull() }) k.substring(0, h) else null
                }
                Sounds.cardsFx(keys, fx.win?.let { w -> if (mine == null || mine < 0) true /* المشاهد يسمع صوت الفوز */ else mine in w }, c.game)
            }
            // الشطرنج: باقي ١٠ ثواني على دورك = صوت «الوقت قرب يخلص»
            timeWarn?.let { Sounds.cancel(it) }; timeWarn = null
            // (ساعة الشطرنج: ساعتك تمشي)
            val myColor = c.chess?.color
            val chessEnd = if (myColor != null && v.chessSide == myColor) v.chessLeft.getOrNull(myColor)?.let { v.chessAt + it } else null
            if (c.game == "chess" && c.myTurn) chessEnd?.let { dl ->
                val at = dl - 10_000 - System.currentTimeMillis()
                if (at > 0) { val r = Runnable { Sounds.cardsFx(listOf("ch-time"), null) }; timeWarn = r; Sounds.after(at, r) }
            }
            // جاك الدور: نغمة الدور، وقارئ الشاشة يقول وش المطلوب
            val turn = if (c.myTurn) c.prompt else null
            if (turn != null && turn != lastTurn) {
                Sounds.turn(Announcer.readerOn)
                if (turn.isNotEmpty() && Announcer.readerOn) main.postDelayed({ Announcer.announceGame(turn) }, 350)
            }
            lastTurn = turn
        }
    }
}

/** ألعاب فيها إجراء سريع بسحبتين لتحت */
private val QUICK_GAMES = setOf("lono")

/** لونو بالسحب: إعلان لونو أو سحب ورقة، ولو مو متاح يقول السبب */
private fun lonoSide(c: CardsView, press: (String, Boolean) -> Unit, call: Boolean) {
    val id = if (call) "lono" else if (c.buttons.any { it.id == "accept" }) "accept" else "draw"
    when {
        c.buttons.any { it.id == id } -> { Announcer.interruptNextEvents(); press(id, false) }
        call -> Announcer.announceNow("تعلن لونو لما تبقى معك ورقة وحدة")
        else -> Announcer.announceNow(if (c.myTurn) "ما تقدر تسحب الحين" else "ليس دورك")
    }
}

/** فاركل: يحدد كل النرد اللي يجيب نقاط (بعد ما ترمي في دورك) */
private fun farklePickAll(c: CardsView, press: (String, Boolean) -> Unit) {
    when {
        c.buttons.any { it.id == "bank" } -> { Announcer.interruptNextEvents(); press("all", false) }
        c.buttons.any { it.id == "roll" } -> Announcer.announceNow("ارمِ النرد أول")
        else -> Announcer.announceNow("ليس دورك")
    }
}

/** لونو: كشف اللي ما قال لونو. فاركل: رمي النرد. لو مو متاح يقول السبب */
private fun quickAction(c: CardsView, press: (String, Boolean) -> Unit) {
    val id = if (c.game == "lono") "catch" else "roll"
    val b = c.buttons.firstOrNull { it.id == id }
    when {
        b != null -> { Announcer.interruptNextEvents(); press(b.id, false) }
        c.game == "lono" -> Announcer.announceNow("ما فيه أحد تكشفه")
        else -> Announcer.announceNow(if (c.buttons.isEmpty()) "ليس دورك" else "ما تقدر ترمي الحين")
    }
}
