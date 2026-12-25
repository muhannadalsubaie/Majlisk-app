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
fun VoiceButton(tableId: String, uid: String, iconOnly: Boolean = false, glass: Boolean = false) {
    val raw by Voice.state.collectAsState()
    // أثناء إعادة الاتصال الصامتة يبقى الزر على حاله: في المحادثة والميكروفون مغلق
    val s = if (raw.reconnecting) raw.copy(joined = true, muted = true, busy = false) else raw
    val status = when {
        s.busy -> "جارٍ الاتصال بالمحادثة الصوتية"
        !s.joined -> "المحادثة الصوتية: اضغط مطولاً للانضمام"
        s.muted -> "الميكروفون مغلق"
        else -> "الميكروفون مفتوح"
    }
    val toggleMute = {
        if (!s.busy) {
            // خرجت بنفسك: الضغطة العادية لا تعيدك، العودة بالضغط المطول فقط
            if (!s.joined) Announcer.announce("للانضمام للمحادثة الصوتية اضغط ضغطة مطولة")
            else Voice.setMuted(!s.muted)
        }
    }
    val toggleJoin = { if (!s.busy) { if (s.joined) Voice.leave() else Voice.join(tableId, uid) } }
    // نفس ألوان زر الميكروفون في التطبيق الحالي: ذهبي مفتوح، وأخضر بإطار ذهبي مغلق، وباهت خارج المحادثة
    val bg = if (s.joined && !s.muted) Palette.gold else Palette.green700
    val fg = when { !s.joined -> Palette.textDim; s.muted -> Palette.gold; else -> Palette.green900 }
    val borderWidth = if (s.joined && s.muted) 2.dp else 1.dp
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
    // بلوت «أوراق كبيرة»: علامة ميكروفون بنفس شكل أزرار أعلى الطاولة
    if (glass) {
        androidx.compose.foundation.layout.Box(act) {
            com.majlisk.app.table.TableIcon(if (s.joined && s.muted) com.majlisk.app.table.TableIcons.micOff else com.majlisk.app.table.TableIcons.mic,
                tint = if (s.joined && s.muted) Palette.goldSoft else fg, base = bg)
        }
        return
    }
    Text(
        // البولينج: علامة ميكروفون صغيرة بس (بدون كتابة)، والحالة لقارئ الشاشة
        if (iconOnly) "🎤" else "🎤 $status",
        color = fg,
        // سطر واحد بخط أصغر (كان ياخذ سطرين)
        fontSize = if (iconOnly) 18.sp else 11.sp,
        lineHeight = if (iconOnly) 22.sp else 14.sp,
        maxLines = 1,
        softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        textAlign = if (iconOnly) androidx.compose.ui.text.style.TextAlign.Center else null,
        modifier = (if (iconOnly) Modifier.size(44.dp).wrapContentHeight() else Modifier.widthIn(max = 260.dp).heightIn(min = 32.dp))
            .background(bg, RoundedCornerShape(if (iconOnly) 22.dp else 20.dp))
            .border(borderWidth, Palette.gold, RoundedCornerShape(20.dp))
            .then(act)
            .padding(horizontal = if (iconOnly) 0.dp else 10.dp, vertical = if (iconOnly) 0.dp else 8.dp),
    )
}
