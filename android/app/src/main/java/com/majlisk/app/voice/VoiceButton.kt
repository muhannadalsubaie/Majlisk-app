package com.majlisk.app.voice

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.ui.Palette

/**
 * بعد ما تلعب ورقة: مؤشر قارئ الشاشة ينتقل لزر الميكروفون بصمت (اسمه مخفي لحظات)،
 * فتسمع ورقتك وباقي اللعب بدل اسم الزر، ويُقرأ عادي لما تحرك المؤشر.
 */
object MicFocus {
    var requester: androidx.compose.ui.focus.FocusRequester? = null
    val silent = androidx.compose.runtime.mutableStateOf(false)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun take() {
        val r = requester ?: return
        if (!Announcer.readerOn) return
        silent.value = true
        Announcer.interruptNextEvents()
        runCatching { r.requestFocus() }
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ silent.value = false }, 4000)
    }
}

/**
 * زر المحادثة الصوتية — للاعبين والمشاهدين.
 * ضغطة: فتح/كتم الميكروفون. ضغطة مطولة (ومع TalkBack: نقر مرتين مع الإبقاء): انضمام/مغادرة.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceButton(tableId: String, uid: String) {
    val raw by Voice.state.collectAsState()
    // أثناء إعادة الاتصال الصامتة يبقى الزر على حاله: في المحادثة والميكروفون مغلق
    val s = if (raw.reconnecting) raw.copy(joined = true, muted = true, busy = false) else raw
    val status = when {
        s.busy -> "جارٍ الاتصال بالمحادثة الصوتية"
        !s.joined -> "أنت خارج المحادثة الصوتية، اضغط مطولاً للانضمام"
        s.muted -> "أنت في المحادثة الصوتية، الميكروفون مغلق"
        else -> "أنت في المحادثة الصوتية، الميكروفون مفتوح"
    }
    val toggleMute = {
        if (!s.busy) {
            // خرجت بنفسك: الضغطة العادية لا تعيدك، العودة بالضغط المطول فقط
            if (!s.joined) Announcer.announce("للانضمام للمحادثة الصوتية اضغط ضغطة مطولة")
            else Voice.setMuted(!s.muted)
        }
    }
    val toggleJoin = { if (!s.busy) { if (s.joined) Voice.leave() else Voice.join(tableId, uid) } }
    // اللون للمبصرين: أحمر خارج المحادثة، أصفر داخلها والميكروفون مقفل، أخضر مفتوح
    val open = s.joined && !s.muted
    val bg = when { !s.joined -> Color(0xFFC72929); s.muted -> Color(0xFFF2B705); else -> Color(0xFF2E9E4F) }
    val fg = if (s.joined && s.muted) Color(0xFF2A1D00) else Color.White
    val fr = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        MicFocus.requester = fr
        onDispose { if (MicFocus.requester === fr) MicFocus.requester = null }
    }
    val silent by MicFocus.silent
    val act = Modifier
            .focusRequester(fr)
            // صامت بعد لعب ورقة: ما ينطق شي أبداً (ولا «زر»)، عشان تسمع لعب اللي بعدك؛ وإلا حالته وإجراءاته.
            // نمسح دلالات الضغط نفسها (مو بس النص)، فما يعرّفه قارئ الشاشة كزر وقت الصمت
            .clearAndSetSemantics {
                if (!silent) {
                    contentDescription = com.majlisk.app.i18n.tr(status)
                    role = Role.Button
                    onClick { toggleMute(); true }
                    onLongClick { toggleJoin(); true }
                    // إجراءات قارئ الشاشة (مثل الآيفون): الانضمام/الخروج من المحادثة، وفتح/قفل المايك
                    customActions = buildList {
                        add(com.majlisk.app.i18n.A11yAction(if (s.joined) "الخروج من المحادثة الصوتية" else "الانضمام للمحادثة الصوتية") { toggleJoin(); true })
                        if (s.joined) add(com.majlisk.app.i18n.A11yAction(if (s.muted) "فتح الميكروفون" else "قفل الميكروفون") { toggleMute(); true })
                    }
                } else {
                    // علامة اتجاه غير مسموعة: تخلي المؤشر يقدر يوقف هنا بدون كلام
                    contentDescription = com.majlisk.app.i18n.tr("\u200F")
                }
            }
            .focusable()
            .combinedClickable(onClick = toggleMute, onLongClick = toggleJoin)
    // علامة بس بدون كتابة (مكانها فوق ثابت في كل الطاولات)، والحالة لقارئ الشاشة
    androidx.compose.foundation.layout.Box(act) {
        com.majlisk.app.table.TableIcon(if (open) com.majlisk.app.table.TableIcons.mic else com.majlisk.app.table.TableIcons.micOff, tint = fg, base = bg)
    }
}
