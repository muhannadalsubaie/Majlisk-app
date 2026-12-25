package com.majlisk.app.table

import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Ads
import com.majlisk.app.data.Social
import com.majlisk.app.data.TableConnection
import com.majlisk.app.model.TableView
import com.majlisk.app.ui.Body
import com.majlisk.app.ui.DangerButton
import com.majlisk.app.ui.ItemRow
import com.majlisk.app.ui.MajliskDialog
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.SecondaryButton
import com.majlisk.app.ui.SettingsScreen
import com.majlisk.app.ui.SwitchRow
import com.majlisk.app.voice.Voice
import kotlinx.coroutines.launch

private sealed interface Page {
    data object Main : Page
    data object Password : Page
    /** اسم الطاولة (المالك يغيّره حتى والمباراة شغالة) */
    data object Rename : Page
    data object Viewers : Page
    data object Players : Page
    data object Invite : Page
    data object Friends : Page
    data object Settings : Page
    data object Stop : Page
    data object ChangeGame : Page
    data class Replace(val seat: Int) : Page
    data class Member(val uid: String) : Page
    data class Confirm(val ban: Boolean, val uid: String) : Page
    data class Report(val uid: String) : Page
    /** حظر المطوّر (دردشة، صوت، قيد) من قائمة اللاعب */
    data class DevBan(val uid: String) : Page
}

/** الضغط على اسم لاعب في الطاولة: تنفتح خياراته (صداقة، إبلاغ، وللمالك الطرد والكتم) */
object PlayerMenu { val open = androidx.compose.runtime.mutableStateOf<String?>(null) }

/** أسباب البلاغ (نفس ترتيب الخادم shared/report.ts). القيد الخاطئ للبلوت بس */
private val REPORT_REASONS = listOf("insult" to "قذف أو شتم", "falseQaid" to "قيد خاطئ متعمد", "other" to "أخرى")

/** صفحة تنفتح عليها القائمة مباشرة (من إجراءات قارئ الشاشة على زر القائمة) */
enum class TableMenuStart { Main, Players, Invite, Friends, Settings, ChangeGame, Stop, Viewers, Password }

/** قائمة الطاولة: اللاعبون، دعوة صديق، مشاهدة إعلان، المحادثة الصوتية، الإعدادات، مغادرة */
@Composable
fun TableMenu(v: TableView, uid: String, conn: TableConnection, onLeave: () -> Unit, onClose: () -> Unit, start: TableMenuStart = TableMenuStart.Main, onTimer: (() -> Unit)? = null, member: String? = null) {
    // والقائمة مفتوحة (وكل صفحاتها): قارئ الشاشة ما يقرأ أحداث اللعب، وترجع أول ما تسكّرها
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.majlisk.app.a11y.Announcer.gameMuted = true
        onDispose { com.majlisk.app.a11y.Announcer.gameMuted = false }
    }
    var page by remember {
        mutableStateOf<Page>(if (member != null) Page.Member(member) else when (start) {
            TableMenuStart.Main -> Page.Main
            TableMenuStart.Players -> Page.Players
            TableMenuStart.Invite -> Page.Invite
            TableMenuStart.Friends -> Page.Friends
            TableMenuStart.Settings -> Page.Settings
            TableMenuStart.ChangeGame -> Page.ChangeGame
            TableMenuStart.Stop -> Page.Stop
            TableMenuStart.Viewers -> Page.Viewers
            TableMenuStart.Password -> Page.Password
        })
    }
    /** مستوى الصفحة: القائمة، ثم صفحاتها (اللاعبون…)، ثم لاعب، ثم إجراء عليه */
    fun level(p: Page): Int = when (p) {
        Page.Main -> 0
        is Page.Member, is Page.Replace -> 2
        is Page.Confirm, is Page.Report, is Page.DevBan -> 3
        else -> 1
    }
    val startLevel = remember { level(page) }
    /** الرجوع ما يطلع فوق الصفحة اللي انفتحت عليها القائمة: لو فتحتها من اسم لاعب، الرجوع (أو بعد إجراء) يقفلها
     *  ويرجعك للطاولة على طول، بدل ما يمر على قائمة اللاعبين ثم القائمة */
    fun go(p: Page) { if (level(p) < startLevel) onClose() else page = p }
    /** المطوّر: يقدر يحظر أي لاعب من قائمته (دردشة، صوت، قيد) */
    val isDev = com.majlisk.app.data.Session.profile.collectAsState().value.let { it?.dev == true || it?.unlimited == true }
    val voice by Voice.state.collectAsState()
    val isOwner = v.ownerUid == uid
    val scope = rememberCoroutineScope()

    /** بجانب اسم كل لاعب (غير الروبوت): في المحادثة الصوتية أو خارجها */
    fun voiceTag(u: String?): String =
        if (u.isNullOrEmpty()) "" else if (v.voice.any { it.uid == u }) "، في المحادثة الصوتية" else "، خارج المحادثة الصوتية"
    fun seatLabel(i: Int): String {
        val s = v.seats.getOrNull(i) ?: return "مقعد فارغ"
        // قائمة اللاعبين: الاسم (ومعه حالة المحادثة الصوتية)؛ الروبوت يتوضح، واللي انقطع اتصاله
        return s.username + (if (s.isBot) "، روبوت" else "") + (if (s.away) "، انقطع اتصاله" else "")
    }
    fun nameOf(u: String) = v.seats.getOrNull(v.seatUids.indexOf(u))?.username ?: v.spectators.find { it.uid == u }?.username
    // أي حاضر حقيقي غيرك: تضغطه فتظهر خياراته
    fun canManage(u: String?) = !u.isNullOrEmpty() && u != uid && !u.startsWith("bot-")
    /** الكتم الشخصي (صوته وكتابته عندك بس، في كل الطاولات). البطولات: المتفرجين يكتمون بعض بس، واللاعبين ما يكتمون أحد */
    val mutes by com.majlisk.app.data.Mutes.list.collectAsState()
    fun canMute(u: String) = canManage(u) && v.tour.let { t -> t == null || (!t.player && u !in t.seats) }
    fun muteLabel(u: String) = if (u in mutes) "🔈 إلغاء كتمه عندي" else "🔇 كتمه عندي (صوته وكتابته)"
    fun toggleMute(u: String) {
        val on = u !in mutes
        val n = nameOf(u) ?: mutes[u].orEmpty()
        com.majlisk.app.data.Mutes.set(u, n, on)
        Announcer.announce(if (on) "كتمت $n عندك، ما تسمعه ولا تشوف كتابته" else "رجّعت $n، تسمعه وتشوف كتابته")
    }
    fun myMuteTag(u: String?) = if (u != null && u in mutes) "، مكتوم عندك" else ""
    /** قارئ الشاشة على اسم اللاعب في قائمة اللاعبين: كل خياراته بالإجراءات (حسب صلاحيتك) بدون ما تفتح صفحته */
    fun memberActions(u: String): List<androidx.compose.ui.semantics.CustomAccessibilityAction> {
        val name = nameOf(u) ?: return emptyList()
        val seat = v.seatUids.indexOf(u)
        val blocked = u in v.voiceBlocked
        return buildList {
            add(com.majlisk.app.i18n.A11yAction("إضافة صديق") {
                scope.launch {
                    runCatching { Social.requestFriend(name) }
                        .onSuccess { Announcer.announce(if (it) "أصبح $name صديقك" else "أُرسل طلب صداقة إلى $name") }
                        .onFailure { Announcer.announce(Social.error(it)) }
                }
                true
            })
            if (isOwner) {
                add(com.majlisk.app.i18n.A11yAction("تعيينه مالكاً للطاولة") { conn.send("setOwner", "uid" to u); onClose(); true })
                add(com.majlisk.app.i18n.A11yAction(if (blocked) "إلغاء الكتم في المحادثة الصوتية" else "كتم في المحادثة الصوتية") { conn.send("voiceBlock", "uid" to u, "blocked" to !blocked); true })
                add(com.majlisk.app.i18n.A11yAction("طرد من الطاولة") { go(Page.Confirm(false, u)); true })
                add(com.majlisk.app.i18n.A11yAction("حظر من الطاولة") { go(Page.Confirm(true, u)); true })
                if (seat >= 0 && v.seats.getOrNull(seat)?.away == true) add(com.majlisk.app.i18n.A11yAction("روبوت مكانه الآن") { conn.send("botNow", "seat" to seat); true })
                if (seat >= 0) add(com.majlisk.app.i18n.A11yAction("استبداله بمشاهد") { go(Page.Replace(seat)); true })
            }
            if (canMute(u)) add(com.majlisk.app.i18n.A11yAction(muteLabel(u)) { toggleMute(u); true })
            add(com.majlisk.app.i18n.A11yAction("الملف الشخصي") { onClose(); com.majlisk.app.ui.Players.show(u, nameOf(u)); true })
            add(com.majlisk.app.i18n.A11yAction("إبلاغ عن اللاعب") { go(Page.Report(u)); true })
        }
    }

    when (val p = page) {
        Page.Main -> MajliskDialog("القائمة", onClose, onBack = onClose) {
            // طاولة بدون نت: اللي يحتاج نت باهت ومكتوب تحته «يحتاج إنترنت»
            val off = conn.local
            val net = { label: String -> if (off) "$label\n${com.majlisk.app.ui.NEEDS_NET}" else label }
            if (off) Note("طاولة بدون نت: مع الروبوتات، ومجانية.")
            else if (v.quick != null) Note("⚡ اللعب السريع: طاولة عامة بدون مالك ولا دعوات")
            else if (isOwner) {
                SwitchRow("طاولة خاصة", v.isPrivate, { conn.send("setPrivate", "isPrivate" to it) })
            } else Note(if (v.isPrivate) "طاولة خاصة: الدخول بالدعوة فقط" else "طاولة عامة")
            SecondaryButton("اللاعبون", { go(Page.Players) }, fill = true)
            // كيفية اللعب: شرح اللعبة كامل داخل التطبيق (المحتوى من الموقع فيتحدث بدون تحديث التطبيق)
            howToUrl(v.kind)?.let { url ->
                SecondaryButton("كيفية اللعب", { onClose(); HowTo.url = url }, fill = true)
            }
            // إعداد المؤقت (المالك المشترك والمباراة شغالة)
            if (onTimer != null) SecondaryButton("⏱ المؤقت", onTimer, fill = true)
            if (isOwner) SecondaryButton(net("دعوة صديق"), { go(Page.Invite) }, fill = true, enabled = !off)
            if (isOwner && !off) SecondaryButton(if (v.title.isNotEmpty()) "اسم الطاولة: ${v.title}" else "اسم الطاولة", { go(Page.Rename) }, fill = true)
            SecondaryButton(net("الأصدقاء"), { go(Page.Friends) }, fill = true, enabled = !off)
            SecondaryButton(net("مشاهدة إعلان (+2 🪙)"), { Ads.watch() }, fill = true, enabled = !off)
            SecondaryButton(
                net(if (voice.joined) "مغادرة المحادثة الصوتية" else "الانضمام للمحادثة الصوتية"),
                { if (voice.joined) Voice.leave() else Voice.join(v.id, uid, Voice.Mode.Manual); onClose() },
                enabled = !voice.busy && !off, fill = true,
            )
            SecondaryButton("الإعدادات", { go(Page.Settings) }, fill = true)
            // الطاولة الثابتة: المالك يغيّر كلمة المرور
            // (لصاحبها الأصلي بس، مو اللي ورث الملكية وهو غايب)
            if (v.pinnedOwner) {
                // الطاولة الثابتة مخفية عن القائمة: تختار من أصدقائك مين يشوفها
                SecondaryButton("👁 من يمكنه رؤية الطاولة", { go(Page.Viewers) }, fill = true)
                SecondaryButton("🔒 تغيير كلمة المرور", { go(Page.Password) }, fill = true)
                // إلغاء الرقم السري: ترجع طاولة عامة عادية، ولو غادرها الكل تنحذف تلقائي
                SecondaryButton("إلغاء الرقم السري", { conn.send("removePassword"); onClose() }, fill = true)
                // حذف الطاولة: ضغطتين (الثانية تأكيد)
                var sure by remember { mutableStateOf(false) }
                DangerButton(if (sure) "تأكيد حذف الطاولة" else "حذف الطاولة", { if (sure) { conn.send("deleteTable"); onClose() } else sure = true })
            }
            if (isOwner) SecondaryButton("تغيير اللعبة", { go(Page.ChangeGame) }, fill = true)
            if (isOwner && (v.hasGame || v.seats.any { it != null })) DangerButton("إيقاف اللعبة", { go(Page.Stop) })
            DangerButton("مغادرة الطاولة", onLeave)
        }
        Page.Stop -> MajliskDialog("إيقاف اللعبة", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            Body("إيقاف نهائي: تُلغى المباراة وترجع النتيجة صفر صفر، ويصبح الجميع مشاهدين والمقاعد فارغة. بعدها تختار أنت من يلعب من صفحة اللاعبين.")
            DangerButton("إيقاف اللعبة", { conn.send("stop"); onClose() })
        }
        // المالك يغيّر لعبة الطاولة: تنتهي اللعبة الحالية، ويبقى الكل في أماكنهم للعبة الجديدة
        Page.ChangeGame -> MajliskDialog("تغيير اللعبة", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            if (!conn.local && !com.majlisk.app.data.Look.pro) Note("تغيير اللعبة بعملتين 🪙")
            // اسم اللعبة بس (الألعاب الثمان كلها)
            // والألعاب الجديدة (شطرنج، لونو، 99، فاركل، سكوبا) لما يعرضها الخادم: النسخة الجديدة بس
            val newGames = if (conn.local) com.majlisk.app.data.STAGING_CARD_GAMES else com.majlisk.app.ui.shownNewGames()
            (listOf("baloot", "domino", "jackaroo", "ludo") + com.majlisk.app.data.BETA_GAMES + com.majlisk.app.data.STAGING_CARD_GAMES.filter { it in newGames }).filter { it != v.kind }.forEach { k ->
                // بلون الواجهة اللي اختاره (ليلي، بنفسجي…) مثل أزرار القائمة
                SecondaryButton(if (k == "n99") "99" else com.majlisk.app.data.gameTitle(k, "classic"), { conn.send("changeGame", "kind" to k); onClose() }, fill = true)
            }
        }
        Page.Invite -> InviteFriendsDialog(v.id, seat = null, title = "دعوة صديق") { go(Page.Main) }
        // قائمة الأصدقاء كاملة (الأصدقاء، الطلبات، المحظورون) من داخل الطاولة، بملء الشاشة
        Page.Friends -> androidx.compose.ui.window.Dialog(
            onDismissRequest = { go(Page.Main) },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val hub by com.majlisk.app.data.Hub.state.collectAsState()
            // دخول طاولة صديق من هنا: تطلع من طاولتك وتنتقل لطاولته على طول
            com.majlisk.app.ui.FriendsScreen(hub, navigate = { go(Page.Main) }, openTable = { id ->
                if (id != v.id) {
                    conn.send("leave")
                    com.majlisk.app.push.Push.switchTable.value = id
                }
                onClose()
            })
        }
        Page.Viewers -> MajliskDialog("من يمكنه رؤية الطاولة", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            val hub by com.majlisk.app.data.Hub.state.collectAsState()
            var picked by remember { mutableStateOf(v.pinnedViewers.toSet()) }
            Note("الطاولة مخفية عن قائمة الطاولات. تطلع بس لك وللأصدقاء اللي تختارهم هنا، ويدخلونها بالرقم السري.")
            if (hub.friends.isEmpty()) Note("ما عندك أصدقاء حالياً.")
            hub.friends.forEach { f ->
                com.majlisk.app.ui.SwitchRow(f.username, f.uid in picked, { on -> picked = if (on) picked + f.uid else picked - f.uid })
            }
            PrimaryButton("حفظ", { conn.send("setViewers", "uids" to org.json.JSONArray(picked.toList())); go(Page.Main) })
        }
        Page.Password -> MajliskDialog("كلمة مرور الطاولة", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            var pw by remember { mutableStateOf("") }
            androidx.compose.material3.OutlinedTextField(
                value = pw, onValueChange = { pw = it.filter(Char::isDigit).take(6) }, label = { Text("كلمة المرور الجديدة (٦ أرقام)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
            )
            Note("اللي داخل الطاولة الحين يبقى، والجديد يدخل بكلمة المرور الجديدة.")
            PrimaryButton("حفظ", { conn.send("setPassword", "password" to pw); go(Page.Main) }, enabled = pw.length == 6)
        }
        Page.Rename -> MajliskDialog("اسم الطاولة", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            var name by remember { mutableStateOf(v.title) }
            androidx.compose.material3.OutlinedTextField(
                value = name, onValueChange = { name = it.take(24) }, label = { Text("اسم الطاولة") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
            )
            Note("يظهر في قائمة الطاولات وفوق الطاولة. تسمية الطاولة للمشتركين في الباقة الاحترافية.")
            PrimaryButton("حفظ", { conn.send("setTitle", "title" to name.trim()); go(Page.Main) }, enabled = name.trim().length >= 2 && name.trim() != v.title)
            if (v.title.isNotEmpty()) SecondaryButton("شيل الاسم", { conn.send("setTitle", "title" to ""); go(Page.Main) }, fill = true)
        }
        Page.Settings -> MajliskDialog("إعدادات", { go(Page.Main) }) {
            SettingsScreen(onBack = { go(Page.Main) }, embedded = true)
        }
        Page.Players -> MajliskDialog("اللاعبون", { go(Page.Main) }, onBack = { go(Page.Main) }) {
            v.seats.indices.forEach { i ->
                val u = v.seatUids.getOrNull(i)
                val muted = if (u != null && u in v.voiceBlocked) "، مكتوم" else ""
                val s = v.seats.getOrNull(i)
                // انقطع اتصاله: ما نكتب حالة المحادثة
                val vt = if (s == null || s.isBot || s.away) "" else voiceTag(u)
                ItemRow {
                    if (canManage(u)) SecondaryButton(seatLabel(i) + vt + muted + myMuteTag(u), { go(Page.Member(u!!)) }, modifier = Modifier.weight(1f).semantics { customActions = memberActions(u!!) })
                    else Text(seatLabel(i) + vt, color = Palette.text, modifier = Modifier.weight(1f))
                    // المالك يستبدل المقعد الفاضي أو الروبوت، أو نفسه (حتى أثناء اللعب: يصير مشاهد ويبقى المالك)
                    if (isOwner && !canManage(u) && (s == null || s.isBot || i == v.mySeat)) {
                        com.majlisk.app.ui.SmallButton("استبدال", { go(Page.Replace(i)) },
                            description = if (i == v.mySeat) "استبدال نفسك بمشاهد" else "استبدال ${s?.username ?: "المقعد الفارغ"}")
                    }
                }
            }
            Text("المشاهدون", color = Palette.goldSoft)
            if (v.spectators.isEmpty()) Note("لا يوجد مشاهدون")
            v.spectators.forEach { s ->
                if (canManage(s.uid)) SecondaryButton("${s.username}${voiceTag(s.uid)}${if (s.uid in v.voiceBlocked) "، مكتوم" else ""}${myMuteTag(s.uid)}", { go(Page.Member(s.uid)) }, modifier = Modifier.semantics { customActions = memberActions(s.uid) }, fill = true)
                else Body("${s.username}${voiceTag(s.uid)}")
            }
        }
        is Page.Member -> {
            val u = p.uid
            val name = nameOf(u)
            val seat = v.seatUids.indexOf(u)
            val blocked = u in v.voiceBlocked
            var friendState by remember(u) { mutableStateOf<String?>(null) }
            LaunchedEffect(u) {
                friendState = runCatching { if (Social.listFriends().friends.any { it.uid == u }) "friend" else "none" }.getOrDefault("none")
            }
            MajliskDialog(name ?: "لم يعد على الطاولة", { go(Page.Players) }, onBack = { go(Page.Players) }) {
                if (name != null) {
                    // الملف الشخصي: الإحصائيات والميداليات والنبذة
                    SecondaryButton("👤 الملف الشخصي", { onClose(); com.majlisk.app.ui.Players.show(u, name) }, fill = true)
                    when (friendState) {
                        "friend" -> Note("صديقك")
                        "sent" -> Note("أُرسل طلب الصداقة")
                        "none" -> PrimaryButton("إضافة صديق", {
                            scope.launch {
                                runCatching { Social.requestFriend(name) }
                                    .onSuccess { friendState = "sent"; Announcer.announce(if (it) "أصبح $name صديقك" else "أُرسل طلب صداقة إلى $name") }
                                    .onFailure { Announcer.announce(Social.error(it)) }
                            }
                        })
                    }
                    if (canMute(u)) SecondaryButton(muteLabel(u), { toggleMute(u) }, fill = true)
                    if (isOwner) {
                        SecondaryButton("تعيينه مالكاً للطاولة", { conn.send("setOwner", "uid" to u); onClose() }, fill = true)
                        SecondaryButton(if (blocked) "إلغاء الكتم في المحادثة الصوتية" else "كتم في المحادثة الصوتية", {
                            conn.send("voiceBlock", "uid" to u, "blocked" to !blocked); go(Page.Players)
                        }, fill = true)
                        DangerButton("طرد من الطاولة", { go(Page.Confirm(false, u)) })
                        DangerButton("حظر من الطاولة", { go(Page.Confirm(true, u)) })
                        if (seat >= 0 && v.seats.getOrNull(seat)?.away == true) {
                            SecondaryButton("روبوت مكانه الآن", { conn.send("botNow", "seat" to seat); go(Page.Players) }, fill = true)
                        }
                        if (seat >= 0) SecondaryButton("استبداله بمشاهد", { go(Page.Replace(seat)) }, fill = true)
                    }
                    // البلاغ: يوصل للدعم مع سجل الطاولة القريب
                    SecondaryButton("🚩 إبلاغ عن اللاعب", { go(Page.Report(u)) }, fill = true, description = "إبلاغ عن $name")
                    // المطوّر: حظر الحساب والجهاز (دردشة، صوت، قيد) مؤقت أو دائم
                    if (isDev) DangerButton("⛔ حظر المطوّر", { go(Page.DevBan(u)) })
                }
            }
        }
        is Page.Confirm -> {
            val name = nameOf(p.uid) ?: "هذا الشخص"
            MajliskDialog(if (p.ban) "حظر $name؟" else "طرد $name؟", { go(Page.Member(p.uid)) }, onBack = { go(Page.Member(p.uid)) }) {
                Body(
                    (if (p.ban) "سيخرج من الطاولة، ولن يستطيع دخول هذه الطاولة ولا أي طاولة تملكها."
                    else "سيخرج من الطاولة. يستطيع دخول أي طاولة أخرى فوراً، والعودة لهذه الطاولة بعد ساعة، أو قبلها لو أرسلت له دعوة.") +
                        if (v.playing && p.uid in v.seatUids) " يحل روبوت مكانه في اللعب." else "",
                )
                DangerButton(if (p.ban) "حظر" else "طرد", { conn.send(if (p.ban) "ban" else "kick", "uid" to p.uid); go(Page.Players) })
            }
        }
        is Page.DevBan -> {
            val name = nameOf(p.uid) ?: "اللاعب"
            MajliskDialog("حظر $name", { go(Page.Member(p.uid)) }, onBack = { go(Page.Member(p.uid)) }) {
                com.majlisk.app.ui.BanBox(name, "uid", p.uid)
            }
        }
        is Page.Report -> {
            val name = nameOf(p.uid) ?: "اللاعب"
            var reason by remember(p.uid) { mutableStateOf<String?>(null) }
            var note by remember(p.uid) { mutableStateOf("") }
            MajliskDialog("إبلاغ عن $name", { go(Page.Member(p.uid)) }, onBack = { go(Page.Member(p.uid)) }) {
                Body("اختر السبب. الخادم يتحقق من البلاغ من آخر ربع ساعة في الطاولة، ولو تحقق يوصل للدعم على طول. «أخرى» اكتب فيها وش صار.")
                REPORT_REASONS.filter { it.first != "falseQaid" || v.kind == "baloot" }.forEach { (id, label) ->
                    if (reason == id) PrimaryButton("✓ $label", { }, description = "$label، محدد")
                    else SecondaryButton(label, { reason = id }, fill = true)
                }
                androidx.compose.material3.OutlinedTextField(
                    value = note, onValueChange = { note = it.take(300) }, label = { Text(if (reason == "other") "وش صار؟" else "ملاحظة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
                )
                PrimaryButton("إرسال البلاغ", { conn.send("report", "uid" to p.uid, "reason" to reason, "note" to note.trim()); onClose() }, enabled = reason != null && (reason != "other" || note.trim().length >= 3))
            }
        }
        is Page.Replace -> MajliskDialog("من يجلس مكان ${v.seats.getOrNull(p.seat)?.username ?: "المقعد الفارغ"}؟", { go(Page.Players) }, onBack = { go(Page.Players) }) {
            v.spectators.forEach { s -> PrimaryButton(s.username, { conn.send("replace", "seat" to p.seat, "uid" to s.uid); go(Page.Players) }) }
            // روبوت مكانه (حتى أثناء اللعب: ياخذ أوراق المقعد)
            if (v.seats.getOrNull(p.seat)?.isBot != true)
                PrimaryButton(com.majlisk.app.data.priced("روبوت", 1), { conn.send("replace", "seat" to p.seat, "uid" to "bot"); go(Page.Players) }, description = com.majlisk.app.data.pricedSpoken("روبوت"))
            if (v.spectators.isEmpty()) Note("ما فيه مشاهدين. تقدر تحط روبوت، أو تدعو صديق وبعد ما يدخل يطلع هنا.")
        }
    }
}

/** رابط صفحة «كيفية اللعب» للعبة (الشطرنج على الخادم التجريبي بس) */
fun howToUrl(kind: String?): String? {
    if (kind !in setOf("baloot", "tarneeb", "trix", "konkan", "shayeb", "domino", "ludo", "jackaroo", "chess", "lono", "n99", "farkle", "scopa", "pool")) return null
    val site = if (com.majlisk.app.data.Prefs.staging && kind in setOf("chess", "lono", "n99", "farkle", "scopa", "pool")) com.majlisk.app.data.Server.stagingAPI.removeSuffix("/api") else com.majlisk.app.net.Api.SITE
    return "$site/howto/$kind.html"
}
