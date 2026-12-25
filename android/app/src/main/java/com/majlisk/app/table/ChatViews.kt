package com.majlisk.app.table

import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.ChatMessage
import com.majlisk.app.data.TableConnection
import com.majlisk.app.ui.Field
import com.majlisk.app.ui.MajliskDialog
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.SecondaryButton
import kotlinx.coroutines.delay

/** علامات أعلى الطاولة (الدردشة والميكروفون بدون كتابة): كلها بمقاس واحد */
object TableIcons {
    private fun icon(vararg paths: Pair<String, Boolean>) = androidx.compose.ui.graphics.vector.ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        val ink = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black)
        paths.forEach { (d, line) ->
            addPath(androidx.compose.ui.graphics.vector.addPathNodes(d), fill = if (line) null else ink, pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
                stroke = if (line) ink else null, strokeLineWidth = if (line) 2f else 0f, strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }.build()
    private val dots = listOf(7.5f, 12f, 16.5f).joinToString("") { "M${it - 1.4f} 10.2a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z" }
    val chat = icon("M4 3.5h16a2 2 0 0 1 2 2v9.5a2 2 0 0 1 -2 2h-8.5L6.5 21v-4H4a2 2 0 0 1 -2 -2V5.5a2 2 0 0 1 2 -2z$dots" to false)
    private const val MIC = "M12 2.5a3 3 0 0 1 3 3v5.5a3 3 0 0 1 -6 0V5.5a3 3 0 0 1 3 -3z"
    private const val STAND = "M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3.5"
    val mic = icon(MIC to false, STAND to true)
    val micOff = icon(MIC to false, STAND to true, "M4 3.5L20 20.5" to true)
}

@Composable
fun TableIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, base: androidx.compose.ui.graphics.Color = Palette.green700, border: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    val c = androidx.compose.ui.graphics.Color
    Box(
        Modifier.size(44.dp, 42.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(base, c.White, 0.22f), base, androidx.compose.ui.graphics.lerp(base, c.Black, 0.18f))), shape)
            .then(if (border) Modifier.border(1.dp, Palette.gold, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(icon, null, Modifier.size(22.dp), tint = tint) }
}

/** زر الدردشة الكتابية (فوق الميكروفون): عليه عدد الرسائل غير المقروءة */
@Composable
fun ChatButton(conn: TableConnection, icon: Boolean = false, onOpen: () -> Unit) {
    val unread by conn.unread.collectAsState()
    val label = if (unread > 0) "الدردشة، $unread رسائل جديدة" else "الدردشة"
    // علامة بس بدون كتابة (بلوت «أوراق كبيرة»: فوق في الزاوية)
    if (icon) {
        Box(Modifier.clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(label); role = Role.Button; onClick { onOpen(); true } }.clickable(onClick = onOpen)) {
            TableIcon(TableIcons.chat, Palette.goldSoft)
            if (unread > 0) Text(if (unread > 9) "9+" else "$unread", color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).background(androidx.compose.ui.graphics.Color(0xFFC72929), RoundedCornerShape(50))
                    .widthIn(min = 18.dp).padding(horizontal = 4.dp, vertical = 2.dp))
        }
        return
    }
    Text(
        if (unread > 0) "💬 الدردشة ($unread)" else "💬 الدردشة",
        color = Palette.green900, fontSize = 13.sp,
        modifier = Modifier.widthIn(max = 200.dp).heightIn(min = 40.dp)
            .background(Palette.gold, RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(label); role = Role.Button; onClick { onOpen(); true } }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** آخر إشعار ظهر (على مستوى التطبيق، حتى ما يتكرر لو انبنت الشاشة من جديد) */
private var lastToastSeq = 0L

/** آخر رسالة أو انضمام/مغادرة: تظهر ٥ ثوانٍ في الزاوية (قارئ الشاشة يقرؤها من الإعلان، فلا نكررها هنا) */
@Composable
fun ChatToast(conn: TableConnection, modifier: Modifier) {
    val toast by conn.toast.collectAsState()
    var shown by remember { mutableStateOf<com.majlisk.app.data.TableToast?>(null) }
    LaunchedEffect(toast) {
        val t = toast
        // كل إشعار يظهر مرة وحدة: لو رجعت الشاشة (مثل بعد قفل الدردشة) ما يرجع القديم
        if (t == null) { shown = null; return@LaunchedEffect }
        if (t.seq <= lastToastSeq) return@LaunchedEffect
        lastToastSeq = t.seq
        shown = t; delay(5000); shown = null
    }
    val m = shown ?: return
    Box(modifier.navigationBarsPadding().padding(12.dp)) {
        Text(
            m.text,
            color = Palette.text, fontSize = 13.sp, maxLines = 3,
            modifier = Modifier.widthIn(max = 170.dp)
                .background(androidx.compose.ui.graphics.Color(0xCC000000), RoundedCornerShape(12.dp))
                .border(1.dp, Palette.gold, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clearAndSetSemantics { },
        )
    }
}

/** نافذة الدردشة: الرسائل، وخانة الكتابة وزر الإرسال */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChatDialog(conn: TableConnection, onClose: () -> Unit) {
    val allMessages by conn.chat.collectAsState()
    // اللي كتمتهم عندك: ما تشوف كتابتهم (حتى اللي قبل الكتم)
    val mutes by com.majlisk.app.data.Mutes.list.collectAsState()
    val messages = remember(allMessages, mutes) { allMessages.filter { !com.majlisk.app.data.Mutes.isMuted(it.uid) } }
    var text by remember { mutableStateOf("") }
    // أول ما تنفتح: تنزل لآخر الرسائل، ومؤشر قارئ الشاشة يروح لخانة الكتابة (بعد أحدث رسالة على طول) بدون لوحة المفاتيح
    val inputFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(250)
        runCatching { bring.bringIntoView() }
        // المؤشر على الخانة بدون ما تطلع لوحة المفاتيح (تضغط ضغطتين على الخانة إذا تبغى تكتب)
        if (com.majlisk.app.a11y.Announcer.readerOn) {
            runCatching { inputFocus.requestFocus() }
            delay(60)
            keyboard?.hide()
        }
    }
    // تفتح على آخر الرسائل على طول، وكل ما وصلت رسالة جديدة تنزل لها
    val scroll = androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(scroll.maxValue, messages.size) { scroll.scrollTo(scroll.maxValue) }
    MajliskDialog("الدردشة", onClose, scroll, onBack = onClose) {
        if (messages.isEmpty()) Note("ما فيه رسائل بعد.")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            messages.forEach { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .background(if (m.mine) androidx.compose.ui.graphics.Color(0xFF3B5E2E) else Palette.green700, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .then(chatPersonTap(m) { onClose() }),
                    ) {
                        Text(if (m.mine) "أنت" else m.name, color = Palette.goldSoft, fontSize = 12.sp)
                        Text(m.text, color = Palette.text, fontSize = 15.sp)
                    }
                }
            }
        }
        // زر الإرسال في الكيبورد يرسل على طول
        androidx.compose.material3.OutlinedTextField(
            value = text, onValueChange = { text = it.take(200) },
            placeholder = { Text("اكتب رسالة…", color = Palette.textDim, fontSize = 14.sp) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = Palette.text),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { if (text.isNotBlank()) { conn.sendChat(text); text = "" } }),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, cursorColor = Palette.gold),
            modifier = Modifier.fillMaxWidth().focusRequester(inputFocus).bringIntoViewRequester(bring)
                .semantics { contentDescription = com.majlisk.app.i18n.tr("اكتب رسالة") },
        )
        // تنبيه (مثل حظر المطوّر من الدردشة) يطلع هنا بعد، لأن النافذة تغطي الطاولة
        NoticeBanner()
        PrimaryButton("إرسال", { conn.sendChat(text); text = "" }, enabled = text.isNotBlank())
    }
}

/**
 * الدردشة تحت الطاولة: فوق مربع صغير بآخر الرسائل (ارتفاعه محدود، ما يوصل للأوراق، ويتمرر)،
 * وتحته خانة الكتابة وزر الإرسال جنب الميكروفون. تكتب وتضغط إرسال وتنرسل على طول
 */
@Composable
fun ChatBar(conn: TableConnection, mic: @Composable () -> Unit) {
    val allMessages by conn.chat.collectAsState()
    // اللي كتمتهم عندك: ما تشوف كتابتهم (حتى اللي قبل الكتم)
    val mutes by com.majlisk.app.data.Mutes.list.collectAsState()
    val messages = remember(allMessages, mutes) { allMessages.filter { !com.majlisk.app.data.Mutes.isMuted(it.uid) } }
    var text by remember { mutableStateOf("") }
    // الرسائل ظاهرة دائماً: ما فيه «غير مقروءة»
    androidx.compose.runtime.DisposableEffect(Unit) {
        conn.chatOpen = true
        onDispose { conn.chatOpen = false }
    }
    val send = { if (text.isNotBlank()) { conn.sendChat(text); text = "" } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (messages.isNotEmpty()) {
            val list = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(messages.size) { list.animateScrollToItem(messages.size - 1) }
            androidx.compose.foundation.lazy.LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().heightIn(max = 96.dp)
                    .background(androidx.compose.ui.graphics.Color(0x99000000), RoundedCornerShape(12.dp))
                    .border(1.dp, Palette.green700, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(messages.size) { i ->
                    val m = messages[i]
                    Row(Modifier.fillMaxWidth().then(chatPersonTap(m))) {
                        Text("${if (m.mine) "أنت" else m.name}: ", color = Palette.goldSoft, fontSize = 13.sp)
                        Text(m.text, color = Palette.text, fontSize = 13.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(
                value = text, onValueChange = { text = it.take(200) },
                placeholder = { Text("اكتب رسالة…", color = Palette.textDim, fontSize = 14.sp) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = Palette.text),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send() }),
                shape = RoundedCornerShape(22.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700,
                    focusedContainerColor = Palette.green800, unfocusedContainerColor = Palette.green800, cursorColor = Palette.gold,
                ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { contentDescription = com.majlisk.app.i18n.tr("اكتب رسالة") },
            )
            // زر الإرسال (مكان زر الدردشة)
            Text(
                "إرسال ➤", color = Palette.green900, fontSize = 13.sp,
                modifier = Modifier.heightIn(min = 44.dp)
                    .background(if (text.isNotBlank()) Palette.gold else Palette.goldSoft.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .clickable { send() }
                    .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("إرسال"); role = Role.Button; onClick { send(); true } }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
            mic()
        }
    }
}

/**
 * رسالة في الدردشة: قارئ الشاشة يقرأ «الاسم: النص»، والضغط على رسالة لاعب ثاني يفتح خياراته (صداقة، إبلاغ…).
 * before: يقفل نافذة الدردشة قبل ما تنفتح الخيارات
 */
private fun chatPersonTap(m: com.majlisk.app.data.ChatMessage, before: () -> Unit = {}): Modifier {
    val person = !m.mine && m.uid.isNotEmpty() && m.uid != "system" && !m.uid.startsWith("bot-")
    val open = { before(); PlayerMenu.open.value = m.uid }
    return (if (person) Modifier.clickable { open() } else Modifier).clearAndSetSemantics {
        contentDescription = com.majlisk.app.i18n.tr("${if (m.mine) "أنت" else m.name}: ${m.text}")
        if (person) {
            onClick(com.majlisk.app.i18n.tr("خيارات ${m.name}")) { open(); true }
            customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction(com.majlisk.app.i18n.tr("إبلاغ عن ${m.name}")) { open(); true })
        }
    }
}

/** طاولة بدون نت: زر باهت ومكتوب تحته «يحتاج إنترنت» (الضغط يقولها بس) */
@Composable
fun NetPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    val say = { com.majlisk.app.a11y.Announcer.announce(com.majlisk.app.ui.NEEDS_NET) }
    if (icon != null) {
        Box(Modifier.alpha(0.45f).clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$label، ${com.majlisk.app.ui.NEEDS_NET}"); role = Role.Button; onClick { say(); true } }.clickable(onClick = say)) {
            TableIcon(icon, Palette.textDim, border = false)
        }
        return
    }
    androidx.compose.foundation.layout.Column(
        Modifier.alpha(0.45f).heightIn(min = 40.dp)
            .background(Palette.green700, RoundedCornerShape(20.dp))
            .clickable(onClick = say)
            .clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr("$label، ${com.majlisk.app.ui.NEEDS_NET}"); role = Role.Button; onClick { say(); true } }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Text(label, color = Palette.text, fontSize = 13.sp, maxLines = 1)
        Text(com.majlisk.app.ui.NEEDS_NET, color = Palette.textDim, fontSize = 10.sp, maxLines = 1)
    }
}
