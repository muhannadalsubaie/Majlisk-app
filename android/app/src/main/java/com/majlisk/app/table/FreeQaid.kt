package com.majlisk.app.table

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.Card
import com.majlisk.app.model.GameView
import com.majlisk.app.model.PlayedCard
import com.majlisk.app.model.QaidPick
import com.majlisk.app.model.QaidShown
import com.majlisk.app.model.SUIT_NAMES
import com.majlisk.app.model.SUIT_SYMBOLS
import com.majlisk.app.model.TableView
import com.majlisk.app.model.sortHand
import com.majlisk.app.net.jsonOf
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.RaisedButton
import kotlinx.coroutines.delay

/** القيد الحر: مدة التسجيلة (نفس الخادم)، وكم تبقى بطاقة النتيجة */
private const val QAID_CARD_SHOW_MS = 1500L
private val QaidGold = Color(0xFFFFD968)
private val TRICK_NAMES = listOf("الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة")
private val FREE_KINDS = listOf("noTrump" to "ما دق بالحكم", "noRaise" to "ما طلع بالحكم", "revoke" to "قاطع")
private val BAD_PROJECT = "badProject" to "مشروع غلط"

private fun TableView.nameOf(seat: Int) = seats.getOrNull(seat)?.username ?: "لاعب"

/** القيد الحر فوق الطاولة: شاشة المسجّل، و«فلان يسجّل» للباقين، وبطاقة النتيجة للكل */
@Composable
fun FreeQaidLayer(v: TableView, g: GameView, demo: Boolean, act: (org.json.JSONObject) -> Unit) {
    val r = g.qaidShown
    val first = remember { r }
    var showing by remember { mutableStateOf(false) }
    // تطلع أول ما توصل النتيجة (مو لو دخلت الطاولة بعدها)
    LaunchedEffect(r) {
        if (r == null || r === first) { showing = false; return@LaunchedEffect }
        showing = true
        delay(QAID_CARD_SHOW_MS)
        showing = false
    }
    val p = g.qaidPick
    if (p != null && p.hands != null && p.seat == v.mySeat) FreeQaidPicker(v, g, p, p.hands, act)
    else if (p != null && p.seat == v.mySeat) QaidKindPicker(v, p, act)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // الباقين: اللعب متوقف، ويقدرون يستخدمون الدردشة والقائمة
        if (p != null && p.seat != v.mySeat) Panel(Modifier.semantics(mergeDescendants = true) {}) {
            QaidClock(p.deadline, p.totalMs)
            Text("${v.nameOf(p.seat)} يسجّل على ${v.nameOf(p.target)}", color = Palette.goldSoft, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("اللعب متوقف لين يختار", color = Palette.text, fontSize = 15.sp)
        }
        // النتيجة: السيرفر ينطقها لقارئ الشاشة، فالبطاقة للعرض بس
        AnimatedVisibility(p == null && r != null && (showing || demo), enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut()) {
            // وقت ما تختفي تبقى آخر نتيجة مرسومة
            val last = remember { mutableStateOf<QaidShown?>(null) }
            if (r != null) last.value = r
            last.value?.let { x ->
                Panel(Modifier.clearAndSetSemantics { }) {
                    Text(if (x.correct) "تسجيلة صحيحة" else "تسجيلة غلط", color = if (x.correct) Color(0xFF7FE0A0) else Color(0xFFFF7A70), fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${v.nameOf(x.by)} سجّل على ${v.nameOf(x.target)}: ${x.kind}", color = Palette.text, fontSize = 16.sp, textAlign = TextAlign.Center)
                    x.card?.let { QaidCardFace(it, 96.dp, true) }
                }
            }
        }
    }
}

/** القيد العادي: اللعب واقف عند الكل، والمسجّل يختار نوع الغلط قبل ما يخلص وقته */
@Composable
private fun QaidKindPicker(v: TableView, p: QaidPick, act: (org.json.JSONObject) -> Unit) {
    var sent by remember { mutableStateOf(false) }
    // ما وصلت (انقطع الاتصال): يقدر يضغط مرة ثانية
    LaunchedEffect(sent) { if (sent) { delay(3000); sent = false } }
    // نافذة فوق كل شي: الطاولة وراها ما تنضغط ولا يوصلها قارئ الشاشة، والرجوع ما يقفلها (الوقت يمشي)
    androidx.compose.ui.window.Dialog({}, androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Panel(Modifier) {
            QaidClock(p.deadline, p.totalMs)
            Text("تسجيلة على ${v.nameOf(p.target)}", color = Palette.goldSoft, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text("اختر نوع الغلط", color = Palette.text, fontSize = 14.sp)
            QAID_OPTIONS.filter { it.first != "badSawa" || v.sawaOn }.forEach { (kind, name) ->
                com.majlisk.app.ui.PrimaryButton(name, {
                    if (!sent) { sent = true; act(jsonOf("type" to "qaid", "target" to p.target, "kind" to kind)) }
                }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(horizontal = 28.dp).widthIn(max = 330.dp).fillMaxWidth()
            .background(Color(0xF50F161D), RoundedCornerShape(24.dp)).border(1.dp, Palette.gold, RoundedCornerShape(24.dp))
            .padding(vertical = 22.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

/** العدّاد: ثواني المسجّل */
@Composable
private fun QaidClock(deadline: Long, total: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(deadline) { while (true) { now = System.currentTimeMillis(); delay(200) } }
    val left = (deadline - now).coerceIn(0, total)
    val secs = ((left + 999) / 1000).toInt()
    val gold = Palette.gold
    Box(Modifier.size(46.dp).clearAndSetSemantics { contentDescription = tr("باقي $secs ثانية") }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = 4.5.dp.toPx()
            val at = Offset(s / 2, s / 2); val sz = Size(size.width - s, size.height - s)
            drawArc(Color(0x26FFFFFF), 0f, 360f, false, at, sz, style = Stroke(s))
            drawArc(gold, -90f, 360f * left / total, false, at, sz, style = Stroke(s, cap = StrokeCap.Round))
        }
        Text("$secs", color = Palette.goldSoft, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun QaidCardFace(card: Card, w: Dp, selected: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(maxOf(3f, w.value * 0.09f).dp)
    CardFace(card, modifier.size(w, w * 1.45f).clip(shape).background(Color.White).border(if (selected) 3.dp else 0.5.dp, if (selected) QaidGold else com.majlisk.app.data.Look.edge, shape))
}

/** شاشة المسجّل: النوع فوق، وكل الأكلات، والأوراق الباقية مع كل لاعب، وزر التسجيل */
@Composable
private fun FreeQaidPicker(v: TableView, g: GameView, pick: QaidPick, hands: List<List<Card>>, act: (org.json.JSONObject) -> Unit) {
    var kind by remember { mutableStateOf<String?>(null) }
    var card by remember { mutableStateOf<Card?>(null) }
    var sent by remember { mutableStateOf(false) }
    // ما وصلت (انقطع الاتصال): يقدر يضغط مرة ثانية
    LaunchedEffect(sent) { if (sent) { delay(3000); sent = false } }
    // «مشروع غلط» يطلع مع خيار «تحديد المشروع يدوي» بس
    val kinds = if (v.pickProject) FREE_KINDS + BAD_PROJECT else FREE_KINDS
    // ما تحتاج ورقة: «تربيع بحكم مقفل» لو الحكم مقفل، و«سوا غلط» وقت كشف أوراق سوا. صف ثاني تحت الأنواع
    val special = listOfNotNull(if (g.doubling.locked) "lockedLead" to "تربيع بحكم مقفل" else null, if (g.sawaHands != null && v.sawaOn) "badSawa" to "سوا غلط" else null)
    val noCard = special.any { it.first == kind }
    // وش يسوي الحين. ومع «مشروع غلط»: الأوراق اللي فرشها، عشان يعرف الناقصة
    val spread = g.declared.filter { it.seat == pick.target && it.faces.isNotEmpty() }
    val hint = if (noCard) "ما يحتاج ورقة: اضغط «سجّل»"
        else if (kind != BAD_PROJECT.first) "اختر نوع الغلط، ثم الورقة اللي تثبته"
        else if (spread.isEmpty()) "ما فرش مشروع"
        else spread.joinToString(". ") { d -> "فرش ${d.kinds.joinToString(" و")}: ${d.faces.joinToString("، ") { it.label }}" }
    Dialog({}, DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2530), Color(0xFF0B0F14)))).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("تسجيلة على ${v.nameOf(pick.target)}", color = Palette.goldSoft, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    Text(hint, color = Palette.textDim, fontSize = if (hint.length > 44) 11.sp else 13.sp, lineHeight = 16.sp, minLines = if (v.pickProject) 2 else 1, maxLines = if (v.pickProject) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
                QaidClock(pick.deadline, pick.totalMs)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                kinds.forEach { (k, label) -> KindKey(label, kind == k, if (kinds.size > 3) 2 else 1) { kind = k } }
            }
            if (special.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                special.forEach { (k, label) -> KindKey(label, kind == k, 2) { kind = k } }
            }
            CardsGrid(v, g, pick, hands, card, Modifier.weight(1f).fillMaxWidth()) { card = it }
            val kindName = (kinds + special).firstOrNull { it.first == kind }?.second
            val c = card
            RaisedButton(
                if (kindName == null) "اختر النوع والورقة" else if (noCard) "سجّل: $kindName" else if (c == null) "اختر الورقة" else "سجّل: $kindName، ${c.label}",
                {
                    val k = kind
                    if (k != null && noCard) { sent = true; act(jsonOf("type" to "qaid", "target" to pick.target, "kind" to k)) }
                    else if (k != null && c != null) { sent = true; act(jsonOf("type" to "qaid", "target" to pick.target, "kind" to k, "card" to jsonOf("suit" to c.suit, "rank" to c.rank))) }
                },
                Modifier.fillMaxWidth(), enabled = kindName != null && (noCard || c != null) && !sent, maxLines = 1,
            )
        }
    }
}

/** زر نوع الغلط (ينقسم عرض الصف) */
@Composable
private fun androidx.compose.foundation.layout.RowScope.KindKey(label: String, on: Boolean, lines: Int, pick: () -> Unit) {
    Box(
        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(13.dp)).background(if (on) QaidGold else Palette.green700)
            .border(1.dp, if (on) Color(0xB3FFFFFF) else Palette.gold.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
            .clickable(role = Role.Button) { pick() }.semantics { selected = on }.padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) Palette.green900 else Palette.text, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = lines, softWrap = lines > 1) }
}

/** كل شي يكفي الشاشة بدون تمرير: حجم الأوراق يتحسب من المساحة وعدد الصفوف */
@Composable
private fun CardsGrid(v: TableView, g: GameView, pick: QaidPick, hands: List<List<Card>>, card: Card?, modifier: Modifier, choose: (Card) -> Unit) {
    val tricks = pick.tricks.orEmpty()
    BoxWithConstraints(modifier) {
        val fullW = maxWidth
        val most = hands.maxOfOrNull { it.size } ?: 0
        val tRows = (tricks.size + 1) / 2
        // أوراق كثيرة: كل لاعب سطر كامل، وقليلة: لاعبين في السطر
        val hCols = if (most > 4) 1 else 2
        val hRows = if (most == 0) 0 else 4 / hCols
        val labels = ((if (tRows > 0) 1 else 0) + (if (hRows > 0) 1 else 0)) * 25
        val rows = maxOf(1, tRows + hRows)
        // الجوال القصير: الأوراق ما تصغر عن حجم ينقرا وينضغط، والباقي يتمرر
        val rowH = ((maxHeight.value - labels - 6 * rows) / rows).coerceIn(84f, 108f)
        val half = (maxWidth.value - 6) / 2
        val tW = maxOf(16f, minOf((half - 14 - 12) / 4, (rowH - 40) / 1.45f)).dp
        val hW = maxOf(16f, minOf(((if (hCols == 1) maxWidth.value else half) - 14 - maxOf(0, most - 1) * 4) / maxOf(1, most), (rowH - 30) / 1.45f)).dp
        val pickCard = @Composable { c: Card, w: Dp, said: String ->
            QaidCardFace(c, w, card == c, Modifier.clickable { choose(c) }.clearAndSetSemantics {
                contentDescription = tr(said); role = Role.Button; selected = card == c; onClick { choose(c); true }
            })
        }
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (tRows > 0) Column(Modifier.semantics { isTraversalGroup = true; traversalIndex = 1f }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth().height(19.dp), verticalAlignment = Alignment.CenterVertically) {
                    Section("الأكلات", Modifier.weight(1f))
                    g.contract?.let { c ->
                        val what = if (c.mode == "sun") "صن" else "حكم ${SUIT_NAMES[c.trump].orEmpty()}"
                        // الشكل بلونه دائماً مهما كان لون الواجهة
                        c.trump?.let { Text("${SUIT_SYMBOLS[it].orEmpty()} ", color = if (it == "H" || it == "D") Color(0xFFFF5C52) else Color.White, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { }) }
                        Text("$what — المشتري ${v.nameOf(c.buyer)}", color = Palette.text, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                tricks.withIndex().chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (i, t) -> TrickCell(v, pick, i, t, half.dp, rowH.dp, tW) { c, said -> pickCard(c, tW, said) } }
                    }
                }
            }
            // قارئ الشاشة: الأوراق الباقية قبل الأكلات (اللي تسجّل عليه أول واحد)
            if (hRows > 0) Column(Modifier.semantics { isTraversalGroup = true; traversalIndex = 0f }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Section("الأوراق الباقية", Modifier.height(19.dp))
                // اللي تسجّل عليه أول، ثم الباقين، وأنت آخر واحد
                val order = listOf(pick.target) + hands.indices.filter { it != pick.target && it != pick.seat } + pick.seat
                order.chunked(hCols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { s ->
                            val target = s == pick.target
                            Column(
                                Modifier.width(if (hCols == 1) fullW else half.dp).height(rowH.dp)
                                    .background(if (target) Palette.gold.copy(alpha = 0.14f) else Color(0x0DFFFFFF), RoundedCornerShape(12.dp))
                                    .border(1.dp, if (target) Palette.gold else Color.Transparent, RoundedCornerShape(12.dp)).padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(if (s == pick.seat) "${v.nameOf(s)} (أنت)" else v.nameOf(s), color = if (target) QaidGold else Palette.text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(17.dp).semantics { heading() })
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { sortHand(hands[s]).reversed().forEach { c -> pickCard(c, hW, "${c.label}، مع ${v.nameOf(s)}") } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(t: String, modifier: Modifier) =
    Text(t, color = Palette.gold, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = modifier.semantics { heading() })

@Composable
private fun TrickCell(v: TableView, pick: QaidPick, i: Int, t: List<PlayedCard>, w: Dp, h: Dp, cardW: Dp, cardAt: @Composable (Card, String) -> Unit) {
    val title = "الأكلة ${TRICK_NAMES.getOrElse(i) { "${i + 1}" }}"
    Column(Modifier.width(w).height(h).background(Color(0x0DFFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 7.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = Palette.textDim, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, modifier = Modifier.height(14.dp).clearAndSetSemantics { })
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            t.forEach { p ->
                val target = p.seat == pick.target
                Column(Modifier.width(cardW), horizontalAlignment = Alignment.CenterHorizontally) {
                    cardAt(p.card, "${p.card.label}، لعبها ${v.nameOf(p.seat)}، $title")
                    Text(v.nameOf(p.seat), color = if (target) QaidGold else Palette.textDim, fontSize = 9.sp, lineHeight = 12.sp, fontWeight = if (target) FontWeight.ExtraBold else FontWeight.Normal,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(13.dp).clearAndSetSemantics { })
                }
            }
        }
    }
}

/** نافذة «افرش مشروعك» مفتوحة؟ (من الزر، أو من إجراءات قارئ الشاشة على أوراقك) */
internal object ProjectPick { var open by mutableStateOf(false) }

/** تحديد المشروع يدوي: يحدد أوراق مشروعه بنفسه. ما فيه تنبيه لو ناقص أو غلط، الخصم هو اللي يمسكه */
@Composable
internal fun ProjectPickDialog(v: TableView, g: GameView, act: (org.json.JSONObject) -> Unit) {
    var chosen by remember { mutableStateOf(listOf<Card>()) }
    // المشاريع اللي أعلنها ولسا ما فرشها
    val left = g.kindDeclared.filter { it.first == v.mySeat }.map { it.second }.toMutableList()
    g.declared.filter { it.seat == v.mySeat }.forEach { d -> d.kinds.forEach { left.remove(it) } }
    val close = { ProjectPick.open = false }
    com.majlisk.app.ui.MajliskDialog("افرش مشروعك", close, onBack = close) {
        Text("أعلنت: ${left.joinToString(" و")}", color = Palette.goldSoft, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = minOf(70f, (maxWidth.value - 30) / 4).dp
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                sortHand(g.myInitial).reversed().chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { c ->
                            val on = c in chosen
                            val flip = { chosen = if (on) chosen - c else chosen + c }
                            QaidCardFace(c, w, on, Modifier.clickable { flip() }.clearAndSetSemantics { contentDescription = tr(c.label); role = Role.Button; selected = on; onClick { flip(); true } })
                        }
                    }
                }
            }
        }
        com.majlisk.app.ui.PrimaryButton(if (chosen.isEmpty()) "حدد أوراق المشروع" else "افرش ${chosen.size} أوراق", {
            close()
            act(jsonOf("type" to "showProject", "cards" to org.json.JSONArray(chosen.map { jsonOf("suit" to it.suit, "rank" to it.rank) })))
        }, enabled = chosen.size in 1..5)
        com.majlisk.app.ui.Note("حدد كل أوراق المشروع بنفسك، ثم اضغط افرش. لو نقصت ورقة أو غلطت يقدر الخصم يسجّل عليك")
    }
}
