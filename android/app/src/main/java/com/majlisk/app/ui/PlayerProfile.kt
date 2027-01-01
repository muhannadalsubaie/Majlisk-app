package com.majlisk.app.ui

import com.majlisk.app.model.objects
import com.majlisk.app.table.Segmented
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.GAME_NAMES
import com.majlisk.app.data.Social
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.net.jsonOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** إحصائية لعبة في الشهر */
data class GameStat(val p: Int, val w: Int, val l: Int, val d: Int, val best: Int, val cur: Int)
/** ميدالية في السجل: v ١ برونزية، ٢ فضية، ٣ ذهبية، ٤ بطل الشهر */
data class MedalRec(val month: String, val kind: String, val v: Int, val n: Int)
data class PlayerInfo(
    val uid: String, val username: String, val self: Boolean, val bio: String, val month: String,
    val stats: List<Pair<String, GameStat>>, val medals: List<MedalRec>, val friend: Boolean, val banned: Boolean, val sent: Boolean,
    val trophies: List<TrophyRec> = emptyList(),
    /** الجنس (لصاحب الملف بس): f أنثى، m ذكر، فاضي ما حدد */
    val gender: String = "",
)
/** كأس البطولة (البطل) أو ميدالية المركز الثاني */
/** t: cup البطل (الكأس والذهبية)، silver الثاني، bronze الثالث، second سجل قديم (الثاني بذهبية) */
data class TrophyRec(val t: String, val name: String, val kind: String, val at: Long, val teams: Int, val partner: String)
data class BoardEntry(val uid: String, val username: String, val best: Int, val cups: Int = 0, val silver: Int = 0, val bronze: Int = 0)
data class Champion(val kind: String, val uid: String, val username: String, val best: Int)

val MEDAL_ICONS = listOf("", "🥉", "🥈", "🥇", "👑")
val MEDAL_LABELS = listOf("", "برونزية", "فضية", "ذهبية", "بطل الشهر")
private val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
fun monthLabel(m: String): String = "${MONTHS.getOrElse((m.drop(5).take(2).toIntOrNull() ?: 1) - 1) { "" }} ${m.take(4)}"
fun medalOf(best: Int) = listOf(3, 5, 10).count { best >= it }
fun gameName(kind: String) = GAME_NAMES[kind] ?: kind

/**
 * الملف الشخصي للاعب ولوحة المتصدرين: يفتحون فوق أي شاشة (حتى الطاولة)
 */
object Players {
    /** الملف المفتوح: uid أو اسم مستخدم */
    val open = MutableStateFlow<Pair<String?, String?>?>(null)
    val board = MutableStateFlow(false)
    /** إعلان رقم قياسي: يطلع فوق الشاشة شوي */
    val notice = MutableStateFlow<String?>(null)
    /** الطاولة اللي أنت فيها (لزر «دعوة للطاولة») */
    var tableId: String? = null
    /** اللعب السريع: ما فيه دعوات */
    var noInvite = false
    fun show(uid: String?, username: String? = null) { if (!uid.isNullOrEmpty() && uid.startsWith("bot-")) return; open.value = uid to username }

    suspend fun load(uid: String?, username: String?): PlayerInfo {
        val r = Api.post("/profile/view", jsonOf("uid" to uid, "username" to username))
        val st = r.optJSONObject("stats") ?: JSONObject()
        val stats = st.keys().asSequence().map { k ->
            val o = st.getJSONObject(k)
            k to GameStat(o.optInt("p"), o.optInt("w"), o.optInt("l"), o.optInt("d"), o.optInt("best"), o.optInt("cur"))
        }.sortedByDescending { it.second.p }.toList()
        val ms = r.optJSONArray("medals")
        val medals = (0 until (ms?.length() ?: 0)).map { i -> ms!!.getJSONObject(i).let { MedalRec(it.optString("m"), it.optString("k"), it.optInt("v"), it.optInt("n")) } }
        return PlayerInfo(r.optString("uid"), r.optString("username"), r.optBoolean("self"), r.optString("bio"), r.optString("month"),
            stats, medals, r.optBoolean("friend"), r.optBoolean("banned"), r.optBoolean("sent"),
            r.optJSONArray("trophies").objects().map { TrophyRec(it.optString("t"), it.optString("name"), it.optString("kind"), it.optLong("at"), it.optInt("teams"), it.optString("partner")) },
            r.optString("gender"))
    }

    var demoBoard = false
    suspend fun loadBoard(): Triple<String, List<Pair<String, List<BoardEntry>>>, Pair<String, List<Champion>>?> {
        // وضع العرض (صور المتجر): بيانات ثابتة
        val r = if (demoBoard) JSONObject(com.majlisk.app.data.Prefs.app.assets.open("demo/board.json").bufferedReader().readText()) else Api.post("/board")
        val b = r.optJSONObject("board") ?: JSONObject()
        val order = GAME_NAMES.keys.toList()
        val lists = b.keys().asSequence().map { k ->
            val a = b.getJSONArray(k)
            k to (0 until a.length()).map { i -> a.getJSONObject(i).let { BoardEntry(it.optString("uid"), it.optString("username"), it.optInt("best"), it.optInt("cups"), it.optInt("silver"), it.optInt("bronze")) } }
        }.filter { it.second.isNotEmpty() }.sortedBy { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }.toList()
        val ch = r.optJSONObject("champions")?.let { c ->
            val a = c.optJSONArray("list")
            c.optString("month") to (0 until (a?.length() ?: 0)).map { i -> a!!.getJSONObject(i).let { Champion(it.optString("kind"), it.optString("uid"), it.optString("username"), it.optInt("best")) } }
        }
        return Triple(r.optString("month"), lists, ch)
    }

    /** ميداليات الشهر للاعبين الطاولة في لعبتها */
    suspend fun tableMedals(uids: List<String>, kind: String): Map<String, Int> {
        val r = Api.post("/profile/medals", jsonOf("uids" to org.json.JSONArray(uids), "kind" to kind)).optJSONObject("medals") ?: return emptyMap()
        return r.keys().asSequence().associateWith { r.optInt(it) }
    }
}

/** النوافذ كلها: تنحط مرة وحدة في AppRoot */
@Composable
fun PlayersOverlay() {
    val board by Players.board.collectAsState()
    val open by Players.open.collectAsState()
    val notice by Players.notice.collectAsState()
    if (board) LeaderboardDialog { Players.board.value = false }
    open?.let { (uid, name) -> PlayerProfileDialog(uid, name) { Players.open.value = null } }
    notice?.let { text ->
        LaunchedEffect(text) { delay(6000); if (Players.notice.value == text) Players.notice.value = null }
        androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter, onDismissRequest = { Players.notice.value = null }) {
            Text(text, color = Color(0xFF1A1406), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 420.dp)
                    .background(Palette.goldSoft, RoundedCornerShape(14.dp)).clickable { Players.notice.value = null }.padding(14.dp))
        }
    }
}

@Composable
internal fun FullDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.majlisk.app.table.TableGestures.openDialogs++
        onDispose { com.majlisk.app.table.TableGestures.openDialogs-- }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) { content() }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Palette.textDim, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun GameStatCard(kind: String, s: GameStat) {
    val medal = medalOf(s.best)
    Column(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(gameName(kind), color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            if (medal > 0) Text(MEDAL_ICONS[medal], fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = tr("ميدالية ${MEDAL_LABELS[medal]}") })
        }
        val pct = if (s.w + s.l > 0) "${(s.w * 100 + (s.w + s.l) / 2) / (s.w + s.l)}٪" else "-"
        Row { StatCell("${s.p}", "مباراة", Modifier.weight(1f)); StatCell("${s.w}", "فوز", Modifier.weight(1f)); StatCell("${s.l}", "خسارة", Modifier.weight(1f)) }
        Row { StatCell(pct, "نسبة الفوز", Modifier.weight(1f)); StatCell("${s.best}", "أطول فوز متتالي", Modifier.weight(1f)); StatCell("${s.cur}", "متتالي الحين", Modifier.weight(1f)) }
        if (s.d > 0) Row { StatCell("${s.d}", "تعادل", Modifier.weight(1f)) }
    }
}

@Composable
fun PlayerProfileDialog(uid: String?, username: String?, onClose: () -> Unit) {
    FullDialog(onClose) { Screen { PlayerProfileBody(uid, username, onClose) } }
}

/** الملف الشخصي (للاعب أي أحد، أو «حسابي» لك). page: صفحة «حسابي» بعنوانها، وselfMenu: إعدادات ملفك في النقاط الثلاث */
@Composable
fun ColumnScope.PlayerProfileBody(uid: String?, username: String?, onClose: () -> Unit, page: Boolean = false,
    /** صورتك واسم المستخدم: فوق في صفحة «تعديل الملف الشخصي» */
    selfEdit: (@Composable () -> Unit)? = null, selfMenu: (@Composable (close: () -> Unit) -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var info by remember(uid, username) { mutableStateOf<PlayerInfo?>(null) }
    var failed by remember(uid, username) { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var editBio by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var devBan by remember { mutableStateOf(false) }
    val isDev = com.majlisk.app.data.Session.profile.collectAsState().value.let { it?.dev == true || it?.unlimited == true }
    LaunchedEffect(uid, username, reload) {
        runCatching { Players.load(uid, username) }.onSuccess { info = it; failed = false }.onFailure { failed = true }
    }
    val act: (suspend () -> Unit, String) -> Unit = { f, done ->
        scope.launch { runCatching { f() }.onSuccess { Announcer.announce(done); reload++ }.onFailure { Announcer.announce(Social.error(it)) } }
    }
    run {
        run {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackArrow(onClose)
                Spacer(Modifier.weight(1f))
                if (page) Text("حسابي", color = Palette.gold, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                if (page) Spacer(Modifier.weight(1f))
                val p = info
                if (selfMenu != null && (p == null || p.self)) Box {
                    Text("⋮", color = Palette.gold, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.size(48.dp).clickable(role = Role.Button) { menu = true }.padding(top = 4.dp)
                            .semantics { contentDescription = tr("إعدادات الملف الشخصي") }, textAlign = TextAlign.Center)
                    DropdownMenu(menu, { menu = false }) {
                        if (p != null) DropdownMenuItem({ Text("✏️ تعديل الملف الشخصي") }, { menu = false; editBio = true })
                        selfMenu { menu = false }
                    }
                }
                else if (p != null && p.self) SmallButton("✏️ تعديل", { editBio = true }, description = "تعديل الملف الشخصي")
                else if (p != null) Box {
                    Text("⋮", color = Palette.gold, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.size(48.dp).clickable(role = Role.Button) { menu = true }.padding(top = 4.dp)
                            .semantics { contentDescription = tr("المزيد من الخيارات") }, textAlign = TextAlign.Center)
                    DropdownMenu(menu, { menu = false }) {
                        val tid = Players.tableId
                        if (tid != null && p.friend && !Players.noInvite) DropdownMenuItem({ Text("دعوة للطاولة") }, {
                            menu = false; act({ Social.inviteFriend(tid, p.uid) }, "انرسلت الدعوة لـ${p.username}")
                        })
                        when {
                            p.friend -> DropdownMenuItem({ Text("إلغاء الصداقة") }, { menu = false; confirmRemove = true })
                            p.sent -> DropdownMenuItem({ Text("إلغاء طلب الصداقة") }, { menu = false; act({ Social.cancelRequest(p.uid) }, "انلغى الطلب") })
                            else -> DropdownMenuItem({ Text("إضافة صديق") }, { menu = false; act({ Social.requestFriend(p.username) }, "انرسل طلب الصداقة") })
                        }
                        if (p.banned) DropdownMenuItem({ Text("إلغاء الحظر") }, { menu = false; act({ Social.unban(p.uid) }, "انلغى الحظر") })
                        else DropdownMenuItem({ Text("حظر") }, { menu = false; act({ Api.post("/bans/add", jsonOf("uid" to p.uid)) }, "انحظر ${p.username} من طاولاتك") })
                        DropdownMenuItem({ Text("بلاغ", color = Color(0xFFFF8A80)) }, { menu = false; report = true })
                        if (isDev) DropdownMenuItem({ Text("⛔ حظر المطوّر") }, { menu = false; devBan = true })
                    }
                }
            }
            val p = info
            if (p == null) {
                Note(if (failed) "تعذّر فتح الملف، حاول مرة ثانية" else "جارٍ التحميل…")
                return@run
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.border(3.dp, Palette.gold, androidx.compose.foundation.shape.CircleShape).padding(3.dp).clearAndSetSemantics { }) { Avatar(p.uid, p.username, 96.dp) }
            }
            val monthMedals = p.medals.filter { it.month == p.month && it.v in 1..3 }.sortedByDescending { it.v }
            val medalsText = monthMedals.joinToString("، ") { "ميدالية ${MEDAL_LABELS[it.v]} في ${gameName(it.kind)}" }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { heading(); contentDescription = tr(if (medalsText.isEmpty()) p.username else "${p.username}، $medalsText") },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(p.username, color = ProLooks.nameColor(p.uid) ?: Palette.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                if (monthMedals.isNotEmpty()) Text(" " + monthMedals.joinToString("") { MEDAL_ICONS[it.v] }, fontSize = 15.sp)
            }
            // المطوّر: حظر الحساب والجهاز (دردشة، صوت، قيد)
            if (devBan && isDev && !p.self) BanBox(p.username, "uid", p.uid)
            if (p.bio.isNotEmpty()) Text(p.bio, color = Palette.textDim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            else if (p.self) Text("ما كتبت نبذة عنك، اضغط تعديل", color = Palette.textDim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth()) {
                listOf("إحصائيات الشهر", "الميداليات", "الكؤوس").forEachIndexed { i, label ->
                    val on = tab == i
                    Column(Modifier.weight(1f).clickable(role = Role.Tab) { tab = i }.semantics { selected = on }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, color = if (on) Palette.gold else Palette.textDim, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Box(Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(min = 3.dp).background(if (on) Palette.gold else Color.Transparent))
                    }
                }
            }
            if (tab == 0) {
                Text(monthLabel(p.month), color = Palette.textDim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                if (p.stats.isEmpty()) Note("ما لعب مباريات أونلاين هذا الشهر")
                p.stats.forEach { (k, s) -> GameStatCard(k, s) }
            } else if (tab == 2) {
                if (p.trophies.isEmpty()) Note("ما عنده كؤوس للحين")
                p.trophies.forEach { t ->
                    val date = java.text.SimpleDateFormat("d MMMM yyyy", com.majlisk.app.i18n.I18n.dateLocale).apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Riyadh") }.format(java.util.Date(t.at))
                    val title = when (t.t) {
                        "cup" -> "🏆🥇 بطل ${t.name}: الكأس والميدالية الذهبية"
                        "silver" -> "🥈 المركز الثاني في ${t.name}: الميدالية الفضية"
                        "bronze" -> "🥉 المركز الثالث في ${t.name}: الميدالية البرونزية"
                        else -> "🥇 المركز الثاني في ${t.name}"
                    }
                    val color = when (t.t) { "cup" -> Palette.gold; "silver" -> androidx.compose.ui.graphics.Color(0xFFD5D8DC); "bronze" -> androidx.compose.ui.graphics.Color(0xFFD9A066); else -> Palette.goldSoft }
                    val sub = listOfNotNull(gameName(t.kind), if (t.partner.isNotEmpty()) "مع ${t.partner}" else null, "${t.teams} ${if (t.partner.isNotEmpty()) "فريق" else "لاعب"}", date).joinToString("، ")
                    Column(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(12.dp)).padding(12.dp).semantics(mergeDescendants = true) { }) {
                        Text(title, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(sub, color = Palette.textDim, fontSize = 13.sp)
                    }
                }
            } else {
                if (p.medals.isEmpty()) Note("ما عنده ميداليات للحين")
                p.medals.forEach { m ->
                    Row(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(12.dp)).padding(12.dp).semantics(mergeDescendants = true) { },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${monthLabel(m.month)}، ${gameName(m.kind)}", color = Palette.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text("${MEDAL_ICONS[m.v]} ${MEDAL_LABELS[m.v]}${if (m.v == 4 && m.n > 0) " (${m.n})" else ""}", color = Palette.goldSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val p = info
        if (editBio && p != null) {
            var text by remember { mutableStateOf(p.bio) }
            var err by remember { mutableStateOf("") }
            // الجنس: يحدد أسماء الروبوتات اللي تضيفها
            var gender by remember { mutableStateOf(p.gender) }
            MajliskDialog("تعديل الملف الشخصي", { editBio = false }, onBack = { editBio = false }) {
                selfEdit?.invoke()
                Segmented("الجنس", listOf("ذكر", "أنثى"), if (gender == "f") 1 else if (gender == "m") 0 else -1, true) { i ->
                    val g = if (i == 1) "f" else "m"
                    gender = g
                    scope.launch { runCatching { Api.post("/profile/gender", jsonOf("gender" to g)) }.onSuccess { Announcer.announce("انحفظ"); reload++ }.onFailure { Announcer.announce("تعذّر الحفظ، حاول مرة ثانية") } }
                }
                Note("يحدد أسماء الروبوتات اللي تضيفها في طاولتك. ما يطلع لأحد في ملفك.")
                OutlinedTextField(text, { text = it.take(150); err = "" }, label = { Text("اكتب نبذة عنك (150 حرف)") }, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp))
                Note("${text.length} من 150")
                if (err.isNotEmpty()) Text(err, color = Palette.goldSoft)
                PrimaryButton("حفظ النبذة", {
                    scope.launch {
                        runCatching { Api.post("/profile/bio", jsonOf("bio" to text.trim())) }
                            .onSuccess { editBio = false; Announcer.announce("انحفظت النبذة"); reload++ }
                            .onFailure { err = if ((it as? ApiError)?.code == "bad-word") "النبذة فيها كلمة غير مسموحة" else "تعذّر الحفظ، حاول مرة ثانية"; Announcer.announce(err) }
                    }
                })
            }
        }
        if (report && p != null) {
            var text by remember { mutableStateOf("") }
            MajliskDialog("بلاغ على ${p.username}", { report = false }, onBack = { report = false }) {
                OutlinedTextField(text, { text = it }, label = { Text("وش صار؟") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
                PrimaryButton("إرسال البلاغ", {
                    scope.launch {
                        runCatching { Api.post("/support/create", jsonOf("kind" to "complaint", "text" to text.trim(), "target" to p.uid)) }
                            .onSuccess { report = false; Announcer.announce("وصل بلاغك، وراح يوصلك الرد في المساعدة والدعم") }
                            .onFailure { Announcer.announce(if ((it as? ApiError)?.code == "too-many-tickets") "عندك رسائل كثيرة مفتوحة، انتظر الرد عليها" else "تعذّر الإرسال، حاول مرة ثانية") }
                    }
                }, enabled = text.isNotBlank())
            }
        }
        if (confirmRemove && p != null) ConfirmDialog("إلغاء الصداقة", "تبغى تشيل ${p.username} من أصدقائك؟", "إلغاء الصداقة", danger = true,
            onConfirm = { confirmRemove = false; act({ Social.removeFriend(p.uid) }, "انشال ${p.username} من أصدقائك") }, onCancel = { confirmRemove = false })
    }
}

@Composable
fun LeaderboardDialog(onClose: () -> Unit) {
    var data by remember { mutableStateOf<Triple<String, List<Pair<String, List<BoardEntry>>>, Pair<String, List<Champion>>?>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { Players.loadBoard() }.onSuccess { data = it }.onFailure { failed = true } }
    FullDialog(onClose) {
        Screen {
            TopBar("المتصدرين", onBack = onClose)
            val d = data
            if (d == null) { Note(if (failed) "تعذّر التحميل، حاول مرة ثانية" else "جارٍ التحميل…"); return@Screen }
            Text("أطول فوز متتالي في ${monthLabel(d.first)}", color = Palette.textDim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (d.second.isEmpty()) Note("ما فيه متصدرين للحين هذا الشهر")
            d.second.forEach { (kind, list) ->
                Text(gameName(kind), color = Palette.gold, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                list.forEachIndexed { i, e ->
                    val medal = medalOf(e.best)
                    Row(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(12.dp)).clickable(role = Role.Button) { Players.show(e.uid) }.padding(10.dp)
                        .clearAndSetSemantics { contentDescription = tr("${i + 1}، ${e.username}، ${e.best} فوز متتالي${if (medal > 0) "، ميدالية ${MEDAL_LABELS[medal]}" else ""}${trophySay(e)}") },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${i + 1}", color = Palette.gold, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.widthIn(min = 24.dp))
                        Avatar(e.uid, e.username, 34.dp)
                        Text(e.username, color = ProLooks.nameColor(e.uid) ?: Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (medal > 0) Text(MEDAL_ICONS[medal], fontSize = 18.sp)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${e.best} فوز متتالي", color = Palette.goldSoft, fontSize = 14.sp)
                            trophyLine(e)?.let { Text(it, color = Palette.text, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
    }
}

/** كؤوس وميداليات البطولات في نفس اللعبة: «🏆2 🥈1 🥉3» */
fun trophyLine(e: BoardEntry): String? =
    listOfNotNull(e.cups.takeIf { it > 0 }?.let { "🏆$it" }, e.silver.takeIf { it > 0 }?.let { "🥈$it" }, e.bronze.takeIf { it > 0 }?.let { "🥉$it" })
        .joinToString(" ").ifEmpty { null }
fun trophySay(e: BoardEntry): String =
    listOfNotNull(e.cups.takeIf { it > 0 }?.let { "$it كأس" }, e.silver.takeIf { it > 0 }?.let { "$it فضية" }, e.bronze.takeIf { it > 0 }?.let { "$it برونزية" })
        .joinToString("، ").let { if (it.isEmpty()) "" else "، بطولات: $it" }

/** بنر أبطال الشهر الماضي (أول ٣ أيام من الشهر): شريط صغير يعرض بطل وحدة كل ٣ ثواني ويلف */
@Composable
fun ChampionsBanner(month: String, list: List<Champion>) {
    if (list.isEmpty()) return
    var i by remember(list) { mutableIntStateOf(0) }
    LaunchedEffect(list) { while (true) { delay(3000); i = (i + 1) % list.size } }
    val c = list[i % list.size]
    val all = list.joinToString("، ") { "بطل ${gameName(it.kind)}: ${it.username}، ${it.best} فوز متتالي" }
    Box(Modifier.fillMaxWidth().height(56.dp).background(Palette.green800, RoundedCornerShape(16.dp)).border(1.dp, Palette.gold, RoundedCornerShape(16.dp))
        // قارئ الشاشة: ما يتحرك معه، يقرأ كل الأبطال، والضغط يفتح ملف البطل الظاهر
        .clearAndSetSemantics { contentDescription = tr("أبطال ${monthLabel(month)}: $all") }
        .clickable(role = Role.Button) { Players.show(c.uid) }.padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("👑", fontSize = 20.sp)
            Text("أبطال ${monthLabel(month).substringBefore(' ')}", color = Palette.gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            androidx.compose.animation.AnimatedContent(targetState = i % list.size, modifier = Modifier.weight(1f), label = "champ",
                transitionSpec = {
                    (androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn()) togetherWith
                        (androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut())
                }) { k ->
                val x = list[k]
                Text(tr("بطل ${gameName(x.kind)}: ${x.username}، ${x.best} فوز متتالي"), color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            list.indices.forEach { k -> Box(Modifier.size(4.dp).background(if (k == i % list.size) Palette.gold else Palette.gold.copy(alpha = 0.25f), RoundedCornerShape(50))) }
        }
    }
}

/** زر «المتصدرين» تحت العملات، وبنر الأبطال في الرئيسية */
@Composable
fun LeadersButton(modifier: Modifier = Modifier) {
    Text("🏆 المتصدرين", color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
        modifier = modifier.padding(top = 6.dp).background(UiTheme.card, RoundedCornerShape(50)).border(1.dp, Palette.gold.copy(alpha = 0.4f), RoundedCornerShape(50))
            .clickable(role = Role.Button) { Players.board.value = true }.padding(horizontal = 16.dp, vertical = 9.dp))
}

@Composable
fun HomeChampions() {
    var champ by remember { mutableStateOf<Pair<String, List<Champion>>?>(null) }
    LaunchedEffect(Unit) { champ = runCatching { Players.loadBoard().third }.getOrNull() }
    champ?.let { (m, l) -> ChampionsBanner(m, l) }
}
