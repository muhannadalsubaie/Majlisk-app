package com.majlisk.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.majlisk.app.i18n.Text
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Tours
import com.majlisk.app.i18n.tr
import com.majlisk.app.net.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** تنبيه في صفحة التنبيهات (يبقى ٢٤ ساعة في السيرفر) */
data class NoteItem(val id: String, val at: Long, val kind: String, val text: String, val tourId: String, val live: Boolean, val pub: Boolean)

/**
 * التنبيهات: الجرس في الرئيسية (عليه عدد الجديد) وصفحتها.
 * الجديد ينحسب لين تفتح الصفحة. دعوة البطولة فيها انضم/رفض بس وهي لسا مفتوحة لك.
 */
object Notes {
    val list = MutableStateFlow<List<NoteItem>>(emptyList())
    val unread = MutableStateFlow(0)
    val open = MutableStateFlow(false)
    /** دعوة بطولة وصلت الحين: تطلع فوق أي شاشة (حتى الطاولة). id، النص */
    val invite = MutableStateFlow<Pair<String, String>?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refresh() {
        scope.launch {
            runCatching { Api.get("/me/notes") }.onSuccess { r ->
                val arr = r.optJSONArray("notes") ?: return@onSuccess
                list.value = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    NoteItem(o.optString("id"), o.optLong("at"), o.optString("kind"), o.optString("text"), o.optString("tourId"), o.optBoolean("live"), o.optBoolean("pub"))
                }
                if (!open.value) unread.value = r.optInt("unread")
            }
        }
    }

    /** فتحت الصفحة: الرقم يختفي */
    fun seen() {
        unread.value = 0
        scope.launch { runCatching { Api.post("/me/notes/seen") } }
    }

    /** وصل تنبيه جديد (من السيرفر مباشرة) */
    fun arrived() { if (!open.value) unread.value++; refresh() }
}

/** الجرس تحت «المتصدرين»: عليه عدد التنبيهات الجديدة */
@Composable
fun NotesBell() {
    val n by Notes.unread.collectAsState()
    LaunchedEffect(Unit) { Notes.refresh() }
    Box(
        Modifier.size(46.dp).background(UiTheme.card, CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable(role = Role.Button) { Notes.open.value = true }
            .semantics { contentDescription = tr(if (n > 0) "التنبيهات، $n جديدة" else "التنبيهات") },
        contentAlignment = Alignment.Center,
    ) {
        Text("🔔", fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
        if (n > 0) Text(if (n > 99) "99+" else "$n", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopStart).offset((-4).dp, (-4).dp).background(Color(0xFFD32F2F), RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 1.dp).clearAndSetSemantics { })
    }
}

private fun noteIcon(kind: String) = when (kind) {
    "invite" -> "📨"; "match" -> "⚔️"; "result" -> "📊"; "qualify" -> "✅"; "champ" -> "🏆"; "dev" -> "📢"; "table" -> "👋"; else -> "🔔"
}

/** «قبل دقيقتين» */
private fun agoText(at: Long): String {
    val m = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "الحين"
        m == 1L -> "قبل دقيقة"
        m == 2L -> "قبل دقيقتين"
        m < 60 -> "قبل $m دقيقة"
        m < 120 -> "قبل ساعة"
        m < 180 -> "قبل ساعتين"
        else -> "قبل ${m / 60} ساعات"
    } + " · " + java.text.SimpleDateFormat("h:mm a", com.majlisk.app.i18n.I18n.dateLocale).apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Riyadh") }.format(java.util.Date(at))
}

/** صفحة التنبيهات ودعوة البطولة: فوق أي شاشة */
@Composable
fun NotesOverlay() {
    val open by Notes.open.collectAsState()
    val inv by Notes.invite.collectAsState()
    if (open) NotesDialog { Notes.open.value = false }
    inv?.let { (id, text) -> TourInviteDialog(id, text) { Notes.invite.value = null } }
    TourPickOverlay()
}

@Composable
private fun NotesDialog(onClose: () -> Unit) {
    val list by Notes.list.collectAsState()
    LaunchedEffect(Unit) { Notes.seen(); Notes.refresh() }
    FullDialog(onClose) {
        Screen {
            TopBar("التنبيهات", onBack = onClose)
            if (list.isEmpty()) Note("ما فيه تنبيهات. التنبيهات تنمسح بعد ٢٤ ساعة")
            list.forEach { n -> NoteRow(n, onClose) }
        }
    }
}

@Composable
private fun NoteRow(n: NoteItem, close: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val canOpen = n.tourId.isNotEmpty() && !(n.kind == "invite" && n.live && !n.pub)
    Row(
        Modifier.fillMaxWidth().background(UiTheme.card, RoundedCornerShape(14.dp)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(14.dp))
            .then(if (canOpen) Modifier.clickable(role = Role.Button) { Tours.openId.value = n.tourId; close() } else Modifier)
            .padding(12.dp)
            .semantics(mergeDescendants = n.kind != "invite" || !n.live) { contentDescription = tr("${n.text}، ${agoText(n.at)}") },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(noteIcon(n.kind), fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // السطر كامل له وصف (النص والوقت): النص الظاهر ما ينقرأ مرة ثانية. الدعوة المفتوحة: النص ينقرأ لحاله مع أزرارها
            Text(n.text, color = Palette.text, fontSize = 15.sp, modifier = if (n.kind != "invite" || !n.live) Modifier.clearAndSetSemantics { } else Modifier)
            // دعوة لسا مفتوحة: انضم/رفض من هنا. البطولة العامة: صفحتها (التسجيل منها)
            if (n.kind == "invite" && n.live) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (n.pub) PrimaryButton("صفحة البطولة", { Tours.openId.value = n.tourId; close() })
                else {
                    PrimaryButton("انضم", { busy = true; scope.launch { answerTour(n.tourId, true); busy = false } }, enabled = !busy)
                    SecondaryButton("رفض", { busy = true; scope.launch { answerTour(n.tourId, false); busy = false } }, enabled = !busy)
                }
            }
            Text(agoText(n.at), color = Palette.textDim, fontSize = 12.sp, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}

/** يرد على دعوة البطولة (من النافذة أو صفحة التنبيهات) */
private suspend fun answerTour(id: String, ok: Boolean) {
    runCatching { Tours.act("respond", id, "ok" to ok) }
        .onSuccess { Announcer.announceNow(if (ok) "انضميت للبطولة" else "رفضت الدعوة"); if (ok) Tours.afterJoin(id, it) }
        .onFailure { Announcer.announceNow(Tours.error(it)) }
    Notes.refresh()
}

/** دعوة بطولة وصلتك: فوق أي شاشة (حتى لو أنت في طاولة) */
@Composable
private fun TourInviteDialog(id: String, text: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    MajliskDialog("📨 دعوة لبطولة", onClose) {
        Body(text)
        Row(Modifier.fillMaxWidth().widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("انضم", { onClose(); scope.launch { answerTour(id, true) } }, Modifier.weight(1f))
            SecondaryButton("رفض", { onClose(); scope.launch { answerTour(id, false) } }, Modifier.weight(1f))
            SecondaryButton("بعدين", onClose, Modifier.weight(1f))
        }
    }
}
