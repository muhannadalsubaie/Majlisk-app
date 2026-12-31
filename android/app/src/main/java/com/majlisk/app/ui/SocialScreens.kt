package com.majlisk.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.selected
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Friend
import com.majlisk.app.data.HubState
import com.majlisk.app.data.Social
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** الأصدقاء: تبويب للقائمة مع حالة الاتصال، وتبويب للطلبات الواردة، وتبويب للطلبات المرسلة (تقدر تلغيها)، وتبويب للمحظورين */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun FriendsScreen(hub: HubState, navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var bans by remember { mutableStateOf<List<Friend>?>(null) }
    var sent by remember { mutableStateOf<List<Friend>?>(null) }
    var adding by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<Friend?>(null) }
    var profileOf by remember { mutableStateOf<Friend?>(null) }
    var joining by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    // نتيجة ضغطتك تُقرأ فقط، بلا سطر مكتوب فوق الشاشة
    val say: (String) -> Unit = { Announcer.announce(it) }
    /** نتيجة محاولة الدخول لطاولة الصديق: تنقرأ، وتنكتب بالأحمر فوق «دخول طاولته» في ملفه (للمبصر) */
    var joinMsg by remember { mutableStateOf("") }
    // الدخول لطاولة الصديق (ضغط مطوّل على اسمه، أو من ملفه)
    val joinFriend: (Friend) -> Unit = join@{ f ->
        joinMsg = ""
        val say: (String) -> Unit = { joinMsg = it; Announcer.announce(it) }
        val id = f.tableId
        when {
            joining -> return@join
            // ما هو في طاولة: الضغط المطوّل لا يسوي شي (بلا تلميحات)
            !f.online || id == null -> Unit
            // طاولته خاصة: يوصل له تنبيه «فلان يريد الانضمام»، وننتظر رده (موافق = ندخل على طول)
            f.tablePrivate -> {
                joining = true
                scope.launch {
                    try {
                        var (st, mins) = com.majlisk.app.data.Tables.requestJoin(id)
                        if (st == "pending") say("أُرسل طلب الانضمام لمالك الطاولة، ننتظر موافقته")
                        // ننتظر رده طول مدة الطلب (5 دقائق): قبول = ندخل على طول
                        var n = 0
                        while (st == "pending" && n < 155) {
                            kotlinx.coroutines.delay(2000)
                            runCatching { com.majlisk.app.data.Tables.joinRequestStatus(id) }.getOrNull()?.let { st = it.first; mins = it.second }
                            n++
                        }
                        when (st) {
                            "accepted" -> { com.majlisk.app.data.Tables.join(id); profileOf = null; openTable(id) }
                            "rejected" -> say("رفض مالك الطاولة طلب الانضمام، تقدر تدخل بدعوة منه أو تحاول بعد ${minutesText(mins)}")
                            "waiting" -> say("أرسلت نفس الطلب لهالطاولة قبل، ننتظر رد مالكها")
                            else -> say("انتهى طلب الانضمام بدون رد من مالك الطاولة")
                        }
                    } catch (e: Exception) {
                        val t = com.majlisk.app.data.Tables.error(e, "تعذّر إرسال طلب الانضمام")
                        if (com.majlisk.app.data.Tables.roundWait(e)) joinMsg = t else say(t)
                    } finally { joining = false }
                }
            }
            else -> {
                joining = true
                scope.launch {
                    runCatching { com.majlisk.app.data.Tables.join(id) }
                        .onSuccess { profileOf = null; openTable(id) }
                        .onFailure { say(com.majlisk.app.data.Tables.error(it, "تعذّر الانضمام")) }
                    joining = false
                }
            }
        }
    }

    // تحديث القائمة فوراً لما يتصل صديق أو يخرج (إشعار من المركز)، وعند أي تغيير، وكل 10 ثوانٍ احتياطاً
    val presence by com.majlisk.app.data.Hub.presence.collectAsState()
    LaunchedEffect(hub.friends.size, refreshKey, presence) {
        while (true) {
            friends = runCatching { Social.listFriends().friends }.onSuccess { com.majlisk.app.data.Hub.noteFriends(it) }.getOrDefault(friends ?: emptyList())
            delay(10_000)
        }
    }
    LaunchedEffect(tab, refreshKey) {
        if (tab == 2) sent = runCatching { Social.listSent() }.getOrNull() ?: sent ?: emptyList()
        if (tab == 3) bans = runCatching { Social.listBans() }.getOrDefault(emptyList())
    }

    Screen {
        TopBar("الأصدقاء", onBack = { navigate(Route.Menu) }, tabRoot = true) {
            SmallButton("إضافة صديق", { adding = true })
        }
        // التبويبات: أزرار بسطر واحد، والمختار ذهبي
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("الأصدقاء${friends?.let { " (${it.size})" } ?: ""}", "طلبات الصداقة${if (hub.requests.isNotEmpty()) " ${hub.requests.size}" else ""}", "الطلبات المرسلة", "المحظورون").forEachIndexed { i, label ->
                val on = tab == i
                RaisedButton(label, { tab = i }, Modifier.weight(1f).semantics { selected = on },
                    base = if (on) Palette.gold else Palette.green700, content = if (on) Palette.green900 else Palette.text, border = if (on) null else Palette.gold,
                    minHeight = 40.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 6.dp), fontSize = 12.sp, maxLines = 1)
            }
        }
        when (tab) {
            0 -> {
                if (friends == null) Body("جارٍ التحميل…")
                else if (friends!!.isEmpty()) Note("لا يوجد أصدقاء بعد.")
                friends?.sortedByDescending { it.online }?.forEach { f ->
                    // الضغط يفتح ملفه، والضغط المطوّل يدخلك طاولته إن كان فيها. في بطولة بالعكس: الضغط يدخلك متفرج، والمطوّل يفتح ملفه
                    val status = friendStatus(f)
                    val tour = f.online && f.tableId != null && f.tour.isNotEmpty()
                    val profile = { Players.show(f.uid, f.username) }
                    ItemRow(
                        Modifier.combinedClickable(
                            onClickLabel = com.majlisk.app.i18n.tr(if (tour) "الدخول متفرج" else "فتح ملفه"), onClick = { if (tour) joinFriend(f) else profile() },
                            onLongClickLabel = if (tour) com.majlisk.app.i18n.tr("فتح ملفه") else if (f.tableId != null) "دخول طاولته" else null,
                            onLongClick = { if (tour) profile() else joinFriend(f) },
                        ).semantics(mergeDescendants = true) {
                            contentDescription = com.majlisk.app.i18n.tr("${f.username}، $status")
                            // قارئ الشاشة: «دخول طاولته» إجراء (سحب لفوق أو تحت) مثل الآيفون
                            customActions = listOf(if (tour) com.majlisk.app.i18n.A11yAction("فتح ملفه") { profile(); true } else com.majlisk.app.i18n.A11yAction("دخول طاولته") { joinFriend(f); true })
                        },
                    ) {
                        // قارئ الشاشة يقرأ وصف السطر بس (كان يكرر الاسم ونوع الطاولة من النص المكتوب)
                        androidx.compose.foundation.layout.Box(Modifier.clearAndSetSemantics { }) { Avatar(f.uid, f.username, 40.dp) }
                        Text("${if (f.online) "🟢" else "⚪"} ${f.username}، $status", color = ProLooks.nameColor(f.uid) ?: Palette.text, modifier = Modifier.weight(1f).clearAndSetSemantics { })
                    }
                }
            }
            1 -> {
                if (hub.requests.isEmpty()) Note("لا توجد طلبات صداقة.")
                hub.requests.forEach { r ->
                    ItemRow {
                        Text(r.username, color = Palette.text, modifier = Modifier.weight(1f))
                        SmallButton("قبول", {
                            scope.launch { runCatching { Social.respondFriend(r.uid, true) }.onSuccess { say("أصبحت أنت و${r.username} أصدقاء"); refreshKey++ }.onFailure { say(Social.error(it)) } }
                        }, description = "قبول طلب ${r.username}")
                        SmallButton("رفض", {
                            scope.launch { runCatching { Social.respondFriend(r.uid, false) }.onSuccess { say("رُفض طلب ${r.username}") }.onFailure { say(Social.error(it)) } }
                        }, description = "رفض طلب ${r.username}")
                    }
                }
            }
            2 -> {
                if (sent == null) Body("جارٍ التحميل…")
                else if (sent!!.isEmpty()) Note("ما فيه طلبات مرسلة تنتظر الرد.")
                sent?.forEach { r ->
                    ItemRow {
                        androidx.compose.foundation.layout.Box(Modifier.clearAndSetSemantics { }) { Avatar(r.uid, r.username, 40.dp) }
                        Text(r.username, color = Palette.text, modifier = Modifier.weight(1f))
                        SmallButton("إلغاء الطلب", {
                            scope.launch {
                                runCatching { Social.cancelRequest(r.uid) }
                                    .onSuccess { sent = sent?.filter { it.uid != r.uid }; say("أُلغي طلب الصداقة المرسل إلى ${r.username}") }
                                    .onFailure { say(Social.error(it)) }
                            }
                        }, description = "إلغاء طلب الصداقة المرسل إلى ${r.username}")
                    }
                }
            }
            else -> {
                if (bans == null) Body("جارٍ التحميل…")
                else if (bans!!.isEmpty()) Note("لا يوجد محظورون.")
                bans?.forEach { b ->
                    ItemRow {
                        Text(b.username, color = Palette.text, modifier = Modifier.weight(1f))
                        SmallButton("رفع الحظر", {
                            scope.launch {
                                runCatching { Social.unban(b.uid) }
                                    .onSuccess { bans = bans?.filter { it.uid != b.uid }; Announcer.announce("رُفع الحظر عن ${b.username}") }
                                    .onFailure { Announcer.announce(Social.error(it)) }
                            }
                        }, description = "رفع الحظر عن ${b.username}")
                    }
                }
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        MajliskDialog("إضافة صديق", { adding = false }, onBack = { adding = false }) {
            Field("اسم المستخدم", name, { name = it })
            PrimaryButton("إرسال طلب صداقة", {
                busy = true
                scope.launch {
                    runCatching { Social.requestFriend(name.trim()) }
                        .onSuccess { became -> say(if (became) "أصبحت أنت و${name.trim()} أصدقاء" else "أُرسل طلب الصداقة إلى ${name.trim()}"); adding = false; refreshKey++ }
                        .onFailure { say(Social.error(it)) }
                    busy = false
                }
            }, enabled = !busy && name.isNotBlank())
        }
    }
    profileOf?.let { f ->
        val status = friendStatus(f)
        LaunchedEffect(f.uid) { joinMsg = "" }
        MajliskDialog(f.username, { profileOf = null }, onBack = { profileOf = null }) {
            Body(status)
            // سبب ما قدر يدخل (خصوصية اللاعب، مقفلة، ممنوع…) بالأحمر فوق الزر
            if (joinMsg.isNotEmpty() && f.online && f.tableId != null) Text(joinMsg, color = androidx.compose.ui.graphics.Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { })
            if (f.online && f.tableId != null) PrimaryButton(if (f.tablePrivate) "طلب انضمام" else "دخول طاولته", { joinFriend(f) }, enabled = !joining)
            DangerButton("حذف من الأصدقاء", { profileOf = null; toRemove = f })
            // المطوّر: حظر الحساب والجهاز (دردشة، صوت، قيد) مؤقت أو دائم
            val isDev = com.majlisk.app.data.Session.profile.collectAsState().value.let { it?.dev == true || it?.unlimited == true }
            if (isDev) {
                var showBan by remember(f.uid) { mutableStateOf(false) }
                if (showBan) BanBox(f.username, "uid", f.uid) else DangerButton("⛔ حظر المطوّر", { showBan = true })
            }
        }
    }
    toRemove?.let { f ->
        ConfirmDialog("حذف صديق", "هل تريد حذف ${f.username} من أصدقائك؟", "حذف", danger = true, onConfirm = {
            toRemove = null
            scope.launch { runCatching { Social.removeFriend(f.uid) }; refreshKey++ }
        }, onCancel = { toRemove = null })
    }
}

/** حالة الصديق: غير متصل، أو متصل في الرئيسية، أو متصل في طاولة (واسم اللعبة، ومقفلة إن كانت) */
private fun friendStatus(f: Friend): String = when {
    !f.online -> "غير متصل"
    f.tableId != null && f.tour.isNotEmpty() -> "متصل، ${if (f.tour == "watch") "يتفرج على بطولة" else "في بطولة"} ${f.tableGame}"
    f.tableId != null -> listOf("متصل، في طاولة", f.tableGame, if (f.tablePrivate) "مقفلة" else "").filter { it.isNotEmpty() }.joinToString(" ")
    else -> "متصل، في الرئيسية"
}

/** «دقيقة» / «دقيقتين» / «3 دقائق» / «11 دقيقة» */
fun minutesText(m: Int): String = when {
    m <= 1 -> "دقيقة"
    m == 2 -> "دقيقتين"
    m <= 10 -> "$m دقائق"
    else -> "$m دقيقة"
}
