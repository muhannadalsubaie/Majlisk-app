package com.majlisk.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Profile
import com.majlisk.app.data.Tours
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.objects
import com.majlisk.app.table.Segmented
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val CardBg = Color(0xFF12392C)
private val Live = Color(0xFFE5484D)
private val Win = Color(0xFF2FA84F)

/** تبويب «البطولات»: كل البطولات للكل (الجدول والنتايج والتفرج)، وإنشاء بطولة للمشترك، وبطولة عامة للمطور */
@Composable
fun ToursScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit, startTab: Int = 0) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableIntStateOf(0) } // ١ بطولة أصدقاء، ٢ بطولة عامة (المطور)
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    val pushed by Tours.openId.collectAsState()
    LaunchedEffect(pushed) { pushed?.let { openId = it; creating = 0; Tours.openId.value = null } }
    // زر الرجوع في الجهاز: من صفحة البطولة أو الإنشاء يرجع للقائمة
    androidx.activity.compose.BackHandler(enabled = creating != 0 || openId != null) { if (creating != 0) creating = 0 else openId = null }
    when {
        creating != 0 -> TourCreateScreen(open = creating == 2, onBack = { creating = 0 }) { id -> creating = 0; openId = id }
        openId != null -> TourPage(openId!!, onBack = { openId = null }, openTable = openTable)
        else -> ToursList(profile, navigate, tab, { tab = it }, openTable, onOpen = { openId = it }, onCreate = { creating = it })
    }
}

/** التبويبات: مباشر، بطولاتي، البطولات، النتائج */
private val TOUR_TABS = listOf("مباشر", "بطولاتي", "البطولات", "النتائج")

@Composable
private fun ToursList(profile: Profile?, navigate: (Route) -> Unit, tab: Int, onTab: (Int) -> Unit, openTable: (String) -> Unit, onOpen: (String) -> Unit, onCreate: (Int) -> Unit) {
    val bump by Tours.bump.collectAsState()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val curTab by androidx.compose.runtime.rememberUpdatedState(tab)
    LaunchedEffect(bump) {
        while (true) {
            runCatching { Tours.list() }.onSuccess { list = it.objects(); err = null }.onFailure { if (list == null) err = Tours.error(it) }
            // «مباشر»: النتايج تتحدث أسرع
            delay(if (curTab == 0) 15_000 else 30_000)
        }
    }
    val watch: (String, String) -> Unit = { id, match ->
        scope.launch {
            runCatching { Tours.act("watch", id, "match" to match).optString("tableId") }
                .onSuccess { if (it.isNotEmpty()) openTable(it) }
                .onFailure { Announcer.announce(Tours.error(it)) }
        }
    }
    Screen {
        TopBar("البطولات", onBack = { navigate(Route.Menu) }, tabRoot = true)
        Segmented("", TOUR_TABS, tab, true) { onTab(it) }
        if (tab == 1) {
            if (profile?.isPro == true) {
                val quota by Tours.quota.collectAsState()
                LaunchedEffect(bump) { Tours.loadQuota() }
                PrimaryButton(quota?.button("➕ إنشاء بطولة") ?: "➕ إنشاء بطولة", { onCreate(1) }, enabled = quota?.full != true)
            } else Note("إنشاء البطولات للمشتركين في الباقة، والمشاركة والتفرج للكل.")
            if (profile?.dev == true) SecondaryButton("📣 بطولة عامة (للمطور)", { onCreate(2) }, fill = true)
        }
        err?.let { Note(it) }
        val l = list
        if (l == null) { if (err == null) Note("جارٍ التحميل…"); return@Screen }
        val ended = { t: JSONObject -> t.optString("phase") in setOf("done", "cancel") }
        val row: @Composable (JSONObject) -> Unit = { t -> TourRow(t, tab, watch = { m -> watch(t.optString("id"), m) }) { onOpen(t.optString("id")) } }
        when (tab) {
            0 -> {
                val live = l.filter { it.optJSONArray("lives").objects().isNotEmpty() }
                if (live.isEmpty()) Note("ما فيه مباريات مباشرة الحين.")
                live.forEach { row(it) }
            }
            1 -> {
                val my = l.filter { it.optBoolean("isOwner") || it.optBoolean("joined") || it.optBoolean("invited") }
                val made = my.filter { !ended(it) && it.optBoolean("isOwner") }
                val joined = my.filter { !ended(it) && !it.optBoolean("isOwner") }
                val old = my.filter(ended)
                if (my.isEmpty()) Note("ما عندك بطولات الحين.")
                if (made.isNotEmpty()) SectionTitle("بطولات أنشأتها")
                made.forEach { row(it) }
                if (joined.isNotEmpty()) SectionTitle("بطولات مسجل فيها")
                joined.forEach { row(it) }
                if (old.isNotEmpty()) { SectionTitle("انتهت وانلغت"); Note("تختفي بعد 24 ساعة.") }
                old.forEach { row(it) }
            }
            2 -> {
                val now = l.filter { !ended(it) }
                if (now.isEmpty()) Note("ما فيه بطولات الحين.")
                now.forEach { row(it) }
            }
            else -> {
                val done = l.filter { it.optString("phase") == "done" }.sortedByDescending { it.optLong("endedAt", 0) }
                if (done.isEmpty()) Note("ما فيه بطولات خلصت في آخر 24 ساعة.")
                done.forEach { row(it) }
            }
        }
    }
}

private fun phaseText(phase: String, open: Boolean) = when (phase) {
    "run" -> "شغالة"
    "done" -> "انتهت"
    "cancel" -> "انلغت"
    else -> if (open) "التسجيل مفتوح" else "تنتظر الموافقات"
}

/** بطاقة البطولة: الضغط عليها يفتح صفحتها. وتحتها (حسب التبويب) المباريات المباشرة، أو التسجيل والمواعيد */
@Composable
private fun TourRow(t: JSONObject, tab: Int, watch: (String) -> Unit, go: () -> Unit) {
    val phase = t.optString("phase")
    val lives = t.optJSONArray("lives").objects()
    val live = t.optInt("live")
    val joined = t.optBoolean("joined") || t.optBoolean("isOwner")
    val friend = t.optBoolean("friend")
    val team = t.optInt("teamSize") == 2
    val open = t.optJSONObject("open")
    val now = System.currentTimeMillis()
    val canJoin = open != null && !t.optBoolean("joined") && open.optLong("openAt") <= now && now < open.optLong("closeAt") && open.optInt("count") < open.optInt("max")
    val state = when {
        t.optBoolean("invited") && phase == "invite" -> "تنتظر ردك"
        live > 0 -> "مباشر"
        phase == "invite" && open != null -> if (open.optLong("openAt") > now) "التسجيل قريب" else if (canJoin || t.optBoolean("joined")) "التسجيل مفتوح" else "تنتظر"
        phase == "invite" -> "تنتظر"
        else -> phaseText(phase, false)
    }
    val color = when (state) { "مباشر" -> Live; "التسجيل مفتوح", "شغالة" -> Win; "انتهت", "انلغت" -> Palette.textDim; else -> Palette.gold }
    val lines = buildList {
        add("${t.optString("game")}، ${Tours.formatName(t.optString("format"))}، ${t.optInt("teams")} ${if (team) "فريق" else "لاعب"}")
        if (tab == 0) return@buildList
        if (tab == 2) add("المنظم ${t.optString("owner")}")
        if (phase == "done") {
            if (tab == 3) {
                listOf("champ" to "الأول", "second" to "الثاني", "third" to "الثالث").forEach { (k, n) -> t.optString(k).takeIf { it.isNotEmpty() && it != "null" }?.let { add("$n: $it") } }
            } else if (!t.isNull("champ") && t.optString("champ").isNotEmpty()) add("البطل ${t.optString("champ")}")
        } else if (phase == "invite") {
            if (open != null) add(if (open.optLong("openAt") > now) "التسجيل يفتح ${Tours.whenText(open.optLong("openAt"))}، وينقفل ${Tours.whenText(open.optLong("closeAt"))}." else "التسجيل مفتوح لين ${Tours.whenText(open.optLong("closeAt"))}.")
            if (t.optLong("startAt", 0) > 0) add("تبدأ ${Tours.whenText(t.optLong("startAt"))}")
            else if (open == null) add("تبدأ أول ما يكتمل العدد")
        } else {
            val mine = t.optLong("myNext", 0); val next = t.optLong("next", 0)
            if (tab == 1 && mine > 0) add("مباراتك الجاية ${Tours.whenText(mine)}") else if (next > 0) add("المباراة الجاية ${Tours.whenText(next)}")
        }
    }
    val spoken = (listOfNotNull(t.optString("name"), state, if (joined && tab != 1) "أنت فيها" else null, if (friend && !joined) "فيها أخوياك" else null) + lines.map { it.trimEnd('.') }).joinToString("، ")
    Column(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp))
            .border(if (joined) 1.5.dp else 1.dp, if (joined) Palette.gold else Palette.gold.copy(alpha = 0.18f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = go).clearAndSetSemantics { contentDescription = tr(spoken) },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🏆", fontSize = 22.sp)
                Text(t.optString("name"), color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Pill(state, color)
            }
            lines.forEachIndexed { i, x ->
                val medal = if (tab == 3) listOf("الأول: " to "🥇", "الثاني: " to "🥈", "الثالث: " to "🥉").firstOrNull { x.startsWith(it.first) } else null
                Text(if (medal != null) "${medal.second} ${x.removePrefix(medal.first)}" else x, color = if (medal != null) Palette.text else Palette.textDim, fontSize = if (medal != null) 14.sp else 13.sp)
            }
            if ((joined && tab != 1) || (friend && !joined)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (joined && tab != 1) Pill("أنت فيها", Palette.gold)
                if (friend && !joined) Pill("فيها أخوياك", Win)
            }
        }
        if (tab == 0) lives.forEach { m -> LiveLine(m) { watch(m.optString("id")) } }
        if (tab == 2) {
            val rounds = t.optJSONArray("rounds").objects()
            if (rounds.isNotEmpty() && !t.optBoolean("instant")) Inset { Text(rounds.joinToString("\n") { "${it.optString("label")}: ${Tours.whenText(it.optLong("at"))}" }, color = Palette.text, fontSize = 13.sp, modifier = Modifier.weight(1f)) }
            if (open != null) Inset {
                Text("المسجلين ${open.optInt("count")} من ${open.optInt("max")}", color = Palette.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                // التسجيل من صفحتها (فردي أو مع شريك)
                if (canJoin) SmallButton("سجّل", go, primary = true, description = "سجّل في ${t.optString("name")}")
            }
        }
    }
}

@Composable
private fun Inset(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(11.dp)).padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** مباراة مباشرة: مين ضد مين والنتيجة، والضغط يدخلك الطاولة متفرج (أو مقعدك لو هي مباراتك) */
@Composable
private fun LiveLine(m: JSONObject, go: () -> Unit) {
    val mine = m.optBoolean("mine")
    val score = m.optString("score").ifEmpty { if (m.optString("st") == "open") "الطاولة مفتوحة، بتبدأ بعد شوي" else "" }
    val button = if (mine) "ادخل" else "تفرج"
    Row(
        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(11.dp)).clickable(role = Role.Button, onClick = go).padding(horizontal = 11.dp, vertical = 8.dp)
            .clearAndSetSemantics {
                contentDescription = tr("$button، ${m.optString("label")}، ${m.optString("a")} ضد ${m.optString("b")}${if (score.isNotEmpty()) "، $score" else ""}")
            },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(m.optString("label"), color = Palette.goldSoft, fontSize = 12.sp)
            Text("${m.optString("a")} ضد ${m.optString("b")}", color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (score.isNotEmpty()) Text(score, color = Palette.textDim, fontSize = 12.sp)
        }
        SmallButton(button, go, primary = true)
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
}

// ───── صفحة البطولة ─────

private class Entrant(val id: String, val name: String, val uids: List<String>, val names: List<String>, val me: Boolean)

private fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

@Composable
fun TourPage(id: String, onBack: () -> Unit, openTable: (String) -> Unit) {
    val bump by Tours.bump.collectAsState()
    var t by remember(id) { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id, bump, reload) {
        while (true) {
            runCatching { Tours.get(id) }.onSuccess { t = it; err = null }.onFailure { err = Tours.error(it) }
            // الفورية تتحدث أسرع
            delay(if (t?.optJSONObject("spec")?.optBoolean("instant") == true && t?.optString("phase") in setOf("invite", "run")) 5_000 else 20_000)
        }
    }
    val act: (String, Array<Pair<String, Any?>>, String?) -> Unit = { path, extra, done ->
        busy = true
        scope.launch {
            runCatching { Tours.act(path, id, *extra) }
                .onSuccess { r -> done?.let { Announcer.announce(it) }; reload++; if (path == "respond" && extra.any { it.second == true }) Tours.afterJoin(id, r) }
                .onFailure { Announcer.announce(Tours.error(it)) }
            busy = false
        }
    }
    val watch: (String) -> Unit = { match ->
        scope.launch {
            runCatching { Tours.act("watch", id, "match" to match).optString("tableId") }
                .onSuccess { if (it.isNotEmpty()) openTable(it) }
                .onFailure { Announcer.announce(Tours.error(it)) }
        }
    }
    val v = t
    Screen {
        TopBar(v?.optString("name") ?: "البطولة", onBack = onBack)
        if (v == null) { Note(err ?: "جارٍ التحميل…"); return@Screen }
        val entrants = v.optJSONArray("entrants").objects().map { Entrant(it.optString("id"), it.optString("name"), strs(it.optJSONArray("uids")), strs(it.optJSONArray("names")), it.optBoolean("me")) }
            .associateBy { it.id }
        val spec = v.optJSONObject("spec") ?: JSONObject()
        val phase = v.optString("phase")
        val open = v.optJSONObject("open")
        val teamGame = spec.optInt("teamSize") == 2
        // الملخص
        Note(listOf(v.optString("game"), Tours.formatName(spec.optString("format")),
            if (spec.optInt("bestOf") == 3) "أفضل ٢ من ٣" else "مباراة وحدة", "المنظم ${v.optString("owner")}", phaseText(phase, open != null)).joinToString(" · "))
        if (phase == "done" && v.optString("champ").isNotEmpty()) ChampionCard(v, entrants)
        // اختيار الشركاء: البطولة شغالة من البداية، فالمدعو يقبل من هنا لين ينتهي وقت الاختيار
        if (phase == "run" && v.optJSONObject("pick")?.optBoolean("open") == true && v.optString("myInvite") == "p") {
            Body("${v.optString("owner")} دعاك لبطولة «${v.optString("name")}».")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("قبول", { act("respond", arrayOf("ok" to true), "قبلت الدعوة") }, Modifier.weight(1f), enabled = !busy)
                SecondaryButton("رفض", { act("respond", arrayOf("ok" to false), "رفضت الدعوة") }, Modifier.weight(1f), enabled = !busy)
            }
        }
        // غرفة الانتظار (للمشاركين)
        v.optString("waitRoom").takeIf { it.isNotEmpty() && it != "null" }?.let { room -> PrimaryButton("غرفة الانتظار", { openTable(room) }) }
        if (phase == "cancel") Body("البطولة انلغت.")
        if (phase == "invite") {
            if (open != null) OpenRegistration(v, open, teamGame, busy, act)
            else InvitePhase(v, teamGame, busy, act)
        }
        if (phase == "run" || phase == "done") {
            var tab by rememberSaveable(id) { mutableIntStateOf(if (v.optJSONObject("next") != null) 0 else 1) }
            Segmented("", listOf("مبارياتي", "الجدول", "الترتيب", "الإحصائيات"), tab, true) { tab = it }
            val matches = v.optJSONArray("matches").objects()
            when (tab) {
                0 -> MyMatches(v, matches, entrants, spec, busy, act, watch)
                1 -> Schedule(matches, entrants, watch, owner = v.optBoolean("isOwner") && phase == "run", busy = busy) { key, at -> act("round-time", arrayOf("key" to key, "at" to at), "تغيّر موعد الجولة ووصل إشعار للاعبين") }
                2 -> Standings(v, entrants)
                else -> StatsView(v)
            }
        }
        // المنظّم يلغيها أي وقت قبل ما تخلص (حتى بعد ما وافق الكل)
        if (v.optBoolean("canCancel")) {
            var confirm by remember { mutableStateOf(false) }
            DangerButton("إلغاء البطولة", { confirm = true })
            if (confirm) ConfirmDialog("إلغاء البطولة", "تلغي «${v.optString("name")}»؟ يوصل إشعار للكل${if (phase == "run") "، والطاولات المفتوحة تنقفل بدون نتايج" else ""}.", "إلغاء البطولة", danger = true,
                onConfirm = { confirm = false; act("cancel", emptyArray(), "انلغت البطولة") }, onCancel = { confirm = false })
        }
    }
}

/** بطولة الأصدقاء قبل البداية: الدعوات وحالة كل لاعب */
@Composable
private fun InvitePhase(v: JSONObject, teamGame: Boolean, busy: Boolean, act: (String, Array<Pair<String, Any?>>, String?) -> Unit) {
    if (v.optString("myInvite") == "p") {
        Body("${v.optString("owner")} دعاك لبطولة «${v.optString("name")}».")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("قبول", { act("respond", arrayOf("ok" to true), "قبلت الدعوة") }, Modifier.weight(1f), enabled = !busy)
            SecondaryButton("رفض", { act("respond", arrayOf("ok" to false), "رفضت الدعوة") }, Modifier.weight(1f), enabled = !busy)
        }
    }
    val inviteBy = v.optLong("inviteBy")
    val sp = v.optJSONObject("spec") ?: JSONObject()
    if (sp.optBoolean("instant")) { InstantWait(v, sp, teamGame, busy, act) } else
    if (inviteBy > 0) Note("آخر وقت للموافقة ${Tours.whenText(inviteBy)}. البطولة تبدأ أول ما يوافق الكل${if (v.optJSONObject("spec")?.optLong("startAt", 0L) ?: 0L > 0) " وفي موعدها" else ""}.")
    SectionTitle("المدعوين")
    v.optJSONArray("players").objects().forEach { p ->
        val st = when (p.optString("st")) { "a" -> "وافق"; "d" -> "رفض"; else -> "ينتظر" }
        PlayerLine(p.optString("uid"), p.optString("name"), st)
    }
    if (teamGame && v.optJSONObject("spec")?.optBoolean("draw") == true) Note("الفرق بالقرعة أول ما تبدأ البطولة.")
}

/** الفورية: كم وافق من المقاعد، وبعد ٥ دقايق خيارات المنظّم */
@Composable
private fun InstantWait(v: JSONObject, sp: JSONObject, teamGame: Boolean, busy: Boolean, act: (String, Array<Pair<String, Any?>>, String?) -> Unit) {
    val seats = sp.optInt("seats", 4)
    val size = if (teamGame) 2 else 1
    val ok = v.optJSONArray("players").objects().count { it.optString("st") == "a" } / size
    // الساعة من السيرفر (عشان فرق ساعة الجوال)
    val skew = remember(v) { v.optLong("now") - System.currentTimeMillis() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis() + skew) }
    LaunchedEffect(v) { while (true) { delay(1000); now = System.currentTimeMillis() + skew } }
    val fillAt = v.optLong("created") + 5 * 60_000L
    val unit = if (teamGame) "فرق" else "لاعبين"
    Body("وافق $ok من $seats $unit. تبدأ أول ما يكتمل العدد.")
    val cancelIn = ((v.optLong("inviteBy") - now) / 60_000L).coerceAtLeast(0) + 1
    if (!v.optBoolean("isOwner")) { Note("إذا ما اكتمل العدد، المنظم يختار بعد ٥ دقايق. وتنلغي لحالها بعد $cancelIn دقيقة."); return }
    if (now < fillAt) { val s = ((fillAt - now) / 1000).coerceAtLeast(0); Note("إذا ما اكتمل العدد، تطلع لك الخيارات بعد ${s / 60}:${"%02d".format(s % 60)}."); return }
    SectionTitle("ما اكتمل العدد")
    val min = if (teamGame) 2 else 4
    val ko = sp.optString("format") == "knockout"
    PrimaryButton("إضافة روبوتات", { act("fill", arrayOf("mode" to "bots"), "انضافت الروبوتات، البطولة تبدأ") }, enabled = !busy && ok >= 1)
    Note("الروبوتات تكمل المقاعد الفاضية. إذا فاز روبوت ما تنحسب كأس لأحد.")
    SecondaryButton(if (ko) "قرعة" else "ابدأ بالموجودين", { act("fill", arrayOf("mode" to if (ko) "draw" else "start"), "البطولة تبدأ") }, fill = true, enabled = !busy && ok >= min)
    Note(if (ko) "ناس يتأهلون مباشرة بالقرعة والباقي يلعبون." else "تبدأ بالموافقين بس.")
    if (ok < min) Note("تحتاج ${if (teamGame) "فريقين" else "٤ لاعبين"} على الأقل.")
    Note("تنلغي لحالها بعد $cancelIn دقيقة إذا ما اخترت.")
}

@Composable
private fun PlayerLine(uid: String, name: String, status: String) {
    Row(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(12.dp)).padding(10.dp).clearAndSetSemantics { contentDescription = tr("$name، $status") },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(uid, name, 34.dp)
        Text(name, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(status, color = if (status == "وافق" || status == "مسجل") Win else Palette.textDim, fontSize = 13.sp)
    }
}

/** البطولة العامة: التسجيل فردي أو كفريق (دعوة للشريك باسم المستخدم) */
@Composable
private fun OpenRegistration(v: JSONObject, open: JSONObject, teamGame: Boolean, busy: Boolean, act: (String, Array<Pair<String, Any?>>, String?) -> Unit) {
    val max = open.optInt("max"); val count = open.optInt("count")
    val unit = if (teamGame) "فريق" else "لاعب"
    val openAt = open.optLong("openAt")
    val notYet = openAt > System.currentTimeMillis()
    if (notYet) Body("التسجيل يفتح ${Tours.whenText(openAt)}، وينقفل ${Tours.whenText(open.optLong("closeAt"))}.")
    else Body("التسجيل مفتوح لين ${Tours.whenText(open.optLong("closeAt"))}.")
    // الفورية العامة: أول ما ينقفل التسجيل تبدأ
    if (v.optJSONObject("spec")?.optBoolean("instant") == true) Note("أول ما ينتهي التسجيل المباريات تبدأ بعد ٥ دقايق. وقبلها بـ٣ دقايق تدخل غرفة الانتظار تلقائياً، وبعدها طاولتك. اللي ما يدخل ينحسب غايب.")
    Note("المسجلين $count من $max $unit${if (teamGame) ". اللي يسجل لحاله ينحط مع شريك بالقرعة" else ""}.")
    val myTeam = v.optJSONArray("myTeam").objects()
    val out = v.optJSONObject("partnerOut")
    when {
        myTeam.isNotEmpty() -> {
            Body("مسجل كفريق مع ${myTeam.map { it.optString("name") }.joinToString(" و")}.")
            SecondaryButton("إلغاء التسجيل", { act("unregister", emptyArray(), "ألغيت التسجيل") }, enabled = !busy, fill = true)
        }
        v.optBoolean("registered") -> {
            Body(if (teamGame) "مسجل لحالك، وشريكك بالقرعة." else "أنت مسجل.")
            SecondaryButton("إلغاء التسجيل", { act("unregister", emptyArray(), "ألغيت التسجيل") }, enabled = !busy, fill = true)
        }
        out != null -> {
            Body("أرسلت دعوة شراكة لـ${out.optString("name")}، تنتظر رده.")
            SecondaryButton("إلغاء الدعوة", { act("unregister", emptyArray(), "ألغيت الدعوة") }, enabled = !busy, fill = true)
        }
        notYet -> Note("زر التسجيل يطلع لما يفتح التسجيل.")
        count >= max -> Body("اكتمل العدد.")
        else -> {
            PrimaryButton(if (teamGame) "تسجيل لحالي" else "تسجيل", { act("register", emptyArray(), "تم التسجيل") }, enabled = !busy)
            if (teamGame) {
                var partner by remember { mutableStateOf("") }
                SectionTitle("تسجيل كفريق")
                Field("اسم المستخدم لشريكك", partner, { partner = it.take(24) }, ltr = true)
                SecondaryButton("إرسال", { act("partner", arrayOf("username" to partner.trim()), "وصلت الدعوة لشريكك") }, enabled = !busy && partner.isNotBlank(), fill = true,
                    description = "إرسال دعوة الشراكة")
            }
        }
    }
    v.optJSONArray("partnerIn").objects().forEach { r ->
        Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(14.dp)).border(1.dp, Palette.gold, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Body("${r.optString("name")} يبيك شريكه في البطولة.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("قبول", { act("partner-answer", arrayOf("from" to r.optString("uid"), "ok" to true), "تسجلتوا فريق") }, Modifier.weight(1f), enabled = !busy)
                SecondaryButton("رفض", { act("partner-answer", arrayOf("from" to r.optString("uid"), "ok" to false), "رفضت") }, Modifier.weight(1f), enabled = !busy)
            }
        }
    }
}

// ───── المباريات ─────

/** فريق: صورتين واسمين (أو صورة واسم للفردي) */
@Composable
private fun TeamSide(e: Entrant?, fallback: String, winner: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (e != null && e.uids.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { e.uids.forEachIndexed { i, u -> Avatar(u, e.names.getOrElse(i) { e.name }, 38.dp) } }
            e.names.forEach { n -> Text(n, color = if (winner) Palette.gold else Palette.text, fontSize = 13.sp, fontWeight = if (winner) FontWeight.ExtraBold else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
        } else {
            Box(Modifier.size(38.dp).background(Palette.green700, CircleShape), contentAlignment = Alignment.Center) { Text("؟", color = Palette.textDim) }
            Text(fallback.ifEmpty { "لسا ما انعرف" }, color = Palette.textDim, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

private fun sideName(e: Entrant?, name: String, hint: String) = e?.names?.joinToString(" و")?.ifEmpty { null } ?: name.ifEmpty { hint.ifEmpty { "لسا ما انعرف" } }

private fun matchSentence(m: JSONObject, ea: Entrant?, eb: Entrant?): String {
    val a = sideName(ea, m.optString("a"), m.optString("ha")); val b = sideName(eb, m.optString("b"), m.optString("hb"))
    val st = m.optString("st")
    val head = "${m.optString("label")}: $a ضد $b"
    val score = m.optJSONArray("score")
    return when {
        m.optBoolean("bye") -> "${m.optString("label")}: $a تأهل مباشر"
        st == "done" -> {
            val w = if (m.optString("win") == "a") a else b
            head + "، فاز $w" + (if (m.optBoolean("forfeit")) " لغياب الخصم" else if (score != null) "، النتيجة ${score.optInt(0)} مقابل ${score.optInt(1)}" else "")
        }
        st == "live" -> "$head، مباشر الحين"
        st == "open" -> "$head، الطاولة مفتوحة"
        else -> head + (m.optLong("at").takeIf { it > 0 }?.let { "، ${Tours.whenText(it)}" } ?: "") + if (m.optBoolean("postponed")) "، مؤجلة" else ""
    }
}

@Composable
private fun MatchCard(m: JSONObject, entrants: Map<String, Entrant>, watch: (String) -> Unit, hero: Boolean = false) {
    val ea = entrants[m.optString("ea")]; val eb = entrants[m.optString("eb")]
    val st = m.optString("st")
    val mine = m.optBoolean("mine")
    val border = when { st == "live" -> Live; mine -> Palette.gold; else -> Palette.gold.copy(alpha = 0.18f) }
    Column(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp)).border(if (st == "live" || mine) 1.5.dp else 1.dp, border, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = tr(matchSentence(m, ea, eb)) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.optString("label"), color = Palette.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                when {
                    st == "live" -> Pill("● مباشر", Live)
                    st == "open" -> Pill("الطاولة مفتوحة", Palette.gold)
                    st == "done" && m.optBoolean("forfeit") -> Pill("غياب", Palette.textDim)
                    m.optBoolean("postponed") -> Pill("مؤجلة", Palette.gold)
                }
            }
            if (m.optBoolean("bye")) {
                Text("${sideName(ea, m.optString("a"), "")} تأهل مباشر", color = Palette.text, fontSize = 14.sp)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                TeamSide(ea, m.optString("ha"), st == "done" && m.optString("win") == "a", Modifier.weight(1f))
                Column(Modifier.width(if (hero) 90.dp else 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val score = m.optJSONArray("score")
                    if (st == "done" && score != null && !m.optBoolean("forfeit")) Text("${score.optInt(0)} - ${score.optInt(1)}", color = Palette.gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    else Text("ضد", color = Palette.gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    if (st == "wait" && m.optLong("at") > 0) Text(Tours.whenText(m.optLong("at")), color = Palette.textDim, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
                TeamSide(eb, m.optString("hb"), st == "done" && m.optString("win") == "b", Modifier.weight(1f))
            }
        }
        if (m.optBoolean("canWatch")) SmallButton(if (mine) "ادخل الطاولة" else "👁 تفرج", { watch(m.optString("id")) }, primary = mine,
            description = if (mine) "ادخل طاولة مباراتك" else "تفرج على ${m.optString("label")}")
    }
}

@Composable
private fun MyMatches(v: JSONObject, matches: List<JSONObject>, entrants: Map<String, Entrant>, spec: JSONObject, busy: Boolean,
                      act: (String, Array<Pair<String, Any?>>, String?) -> Unit, watch: (String) -> Unit) {
    val next = v.optJSONObject("next")
    val mine = matches.filter { it.optBoolean("mine") }
    if (mine.isEmpty()) { Note("ما عندك مباريات في هذي البطولة. تقدر تتفرج من الجدول."); return }
    if (next != null) {
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
        SectionTitle("مباراتك الجاية")
        val at = next.optLong("at")
        if (next.optString("st") == "wait" && at > 0) Text("تبدأ ${Tours.leftText(at - now)}، والطاولة تنفتح قبلها بخمس دقايق", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        MatchCard(next, entrants, watch, hero = true)
        PostponeBox(next, spec, busy, act)
    }
    SectionTitle("كل مبارياتي")
    mine.filter { it.optString("id") != next?.optString("id") }.forEach { MatchCard(it, entrants, watch) }
}

/** التأجيل: أي واحد من الفريقين يطلب، وأي واحد من الفريق الثاني يقبل أو يرفض */
@Composable
private fun PostponeBox(m: JSONObject, spec: JSONObject, busy: Boolean, act: (String, Array<Pair<String, Any?>>, String?) -> Unit) {
    val post = m.optJSONObject("post")
    val side = m.optString("side")
    val match = m.optString("id")
    if (post != null) {
        val time = Tours.whenText(post.optLong("at"))
        Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(14.dp)).border(1.dp, Palette.gold, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (post.optString("by") == side) Body("طلبتوا التأجيل إلى $time، ينتظر رد الفريق الثاني.")
            else {
                Body("الفريق الثاني يطلب تأجيل المباراة إلى $time. لو وافقت، الفريقين خلص تأجيلهم في البطولة.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("موافق", { act("postpone-answer", arrayOf("match" to match, "ok" to true), "تأجلت المباراة") }, Modifier.weight(1f), enabled = !busy)
                    SecondaryButton("رفض", { act("postpone-answer", arrayOf("match" to match, "ok" to false), "رفضت التأجيل") }, Modifier.weight(1f), enabled = !busy)
                }
            }
        }
        return
    }
    if (!m.optBoolean("canPostpone")) return
    var pick by remember { mutableStateOf(false) }
    SecondaryButton("طلب تأجيل", { pick = true }, enabled = !busy, fill = true)
    Note("التأجيل قبل المباراة بنص ساعة على الأقل، وطلبين بالكثير. لو انقبل، الفريقين ما يقدرون يأجلون مباراة ثانية.")
    if (pick) {
        val slot = spec.optInt("slotMins", 60).coerceAtLeast(20)
        val at = m.optLong("at")
        MajliskDialog("موعد جديد", { pick = false }) {
            (1..6).map { at + it * slot * 60_000L }.forEach { t ->
                SecondaryButton(Tours.whenText(t), { pick = false; act("postpone", arrayOf("match" to match, "at" to t), "وصل طلب التأجيل للفريق الثاني") }, fill = true)
            }
            SecondaryButton("إلغاء", { pick = false }, fill = true)
        }
    }
}

@Composable
private fun Schedule(matches: List<JSONObject>, entrants: Map<String, Entrant>, watch: (String) -> Unit, owner: Boolean = false, busy: Boolean = false, setTime: (String, Long) -> Unit = { _, _ -> }) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // أقسام حسب المرحلة (المجموعة أو الجولة أو الدور)
    val sections = linkedMapOf<String, MutableList<JSONObject>>()
    matches.sortedWith(compareBy({ it.optString("stage") !in setOf("G", "L", "X") }, { it.optInt("round") }, { it.optInt("group") }, { it.optLong("at") })).forEach { m ->
        val key = m.optString("label").substringBefore("،").trim()
        sections.getOrPut(key) { mutableListOf() }.add(m)
    }
    sections.forEach { (title, list) ->
        SectionTitle(title)
        // المنظّم: يغيّر يوم ووقت الجولة (لو ما بدأت مبارياتها)
        val key = list.first().optString("key")
        if (owner && key.isNotEmpty() && list.all { it.optString("st") == "wait" } && list.map { it.optString("key") }.toSet().size == 1) {
            SmallButton("🗓️ تغيير موعد $title", { pickDateTime(ctx, list.first().optLong("at")) { setTime(key, it) } }, enabled = !busy, compact = true)
        }
        list.forEach { MatchCard(it, entrants, watch) }
    }
}

@Composable
private fun Standings(v: JSONObject, entrants: Map<String, Entrant>) {
    val league = v.optJSONArray("league")
    val groups = v.optJSONArray("groups").objects()
    if (league != null) StandingTable("الترتيب", league.objects(), entrants)
    groups.forEach { g -> StandingTable(g.optString("name"), g.optJSONArray("rows").objects(), entrants) }
    if (league == null && groups.isEmpty()) {
        // خروج المغلوب: البطل والوصيف ومين باقي
        val matches = v.optJSONArray("matches").objects()
        val out = matches.filter { it.optString("st") == "done" && !it.optBoolean("bye") }.mapNotNull { if (it.optString("win") == "a") it.optString("eb") else it.optString("ea") }.toSet()
        SectionTitle("الباقين في البطولة")
        entrants.values.filter { it.id !in out }.forEach { e -> PlayerLine(e.uids.firstOrNull().orEmpty(), e.names.joinToString(" و").ifEmpty { e.name }, "باقي") }
        if (out.isNotEmpty()) {
            SectionTitle("طلعوا")
            entrants.values.filter { it.id in out }.forEach { e -> PlayerLine(e.uids.firstOrNull().orEmpty(), e.names.joinToString(" و").ifEmpty { e.name }, "طلع") }
        }
    }
}

@Composable
private fun StandingTable(title: String, rows: List<JSONObject>, entrants: Map<String, Entrant>) {
    SectionTitle(title)
    rows.forEachIndexed { i, r ->
        val e = entrants[r.optString("id")]
        val name = e?.names?.joinToString(" و")?.ifEmpty { null } ?: r.optString("name")
        val form = r.optString("form")
        val p = r.optInt("p"); val w = r.optInt("w"); val l = r.optInt("l"); val pts = r.optInt("pts"); val diff = r.optInt("diff")
        val spoken = "المركز ${i + 1}، $name، $pts نقطة، لعب $p، فاز $w، خسر $l، الفارق $diff" +
            if (form.isNotEmpty()) "، آخر النتايج: " + form.map { if (it == 'W') "فوز" else "خسارة" }.joinToString(" ") else ""
        Row(
            Modifier.fillMaxWidth().background(if (e?.me == true) Palette.gold.copy(alpha = 0.12f) else CardBg, RoundedCornerShape(12.dp)).padding(10.dp)
                .clearAndSetSemantics { contentDescription = tr(spoken) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("${i + 1}", color = Palette.gold, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { (e?.uids ?: emptyList()).forEachIndexed { k, u -> Avatar(u, e!!.names.getOrElse(k) { "" }, 30.dp) } }
            Column(Modifier.weight(1f)) {
                Text(name, color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    form.forEach { c -> Box(Modifier.size(8.dp).background(if (c == 'W') Win else Live, CircleShape)) }
                }
            }
            Text("$w-$l", color = Palette.textDim, fontSize = 12.sp)
            Text("$pts", color = Palette.gold, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun StatsView(v: JSONObject) {
    val s = v.optJSONObject("stats") ?: return
    Body("المباريات: ${s.optInt("played")} من ${s.optInt("total")}")
    Body("المباشرة الحين: ${s.optInt("live")}")
    Body("بالغياب: ${s.optInt("forfeits")}")
    Body("المشاركين: ${v.optJSONArray("entrants")?.length() ?: 0}")
}

@Composable
private fun ChampionCard(v: JSONObject, entrants: Map<String, Entrant>) {
    val champ = entrants[v.optString("champId")]
    val second = entrants[v.optString("secondId")]
    val third = entrants[v.optString("thirdId")]
    val names = champ?.names?.joinToString(" و")?.ifEmpty { null } ?: v.optString("champ")
    Column(
        Modifier.fillMaxWidth().background(Palette.gold.copy(alpha = 0.14f), RoundedCornerShape(20.dp)).border(2.dp, Palette.gold, RoundedCornerShape(20.dp)).padding(16.dp)
            .clearAndSetSemantics { contentDescription = tr("بطل ${v.optString("name")}: $names" + (second?.let { "، والمركز الثاني ${it.names.joinToString(" و")}" } ?: "") + (third?.let { "، والمركز الثالث ${it.names.joinToString(" و")}" } ?: "")) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("🏆", fontSize = 44.sp)
        Text("البطل", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { champ?.uids?.forEachIndexed { i, u -> Avatar(u, champ.names.getOrElse(i) { "" }, 54.dp) } }
        Text(names, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        if (second != null) Text("🥈 المركز الثاني: ${second.names.joinToString(" و")}", color = Palette.textDim, fontSize = 13.sp)
        if (third != null) Text("🥉 المركز الثالث: ${third.names.joinToString(" و")}", color = Palette.textDim, fontSize = 13.sp)
    }
}

// ───── الإنشاء ─────

/** يختار تاريخ ثم وقت (بتوقيت السعودية) من نوافذ النظام */
fun pickDateTime(ctx: android.content.Context, initial: Long, onPick: (Long) -> Unit) {
    val tz = java.util.TimeZone.getTimeZone("Asia/Riyadh")
    val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = initial }
    android.app.DatePickerDialog(ctx, { _, y, mo, d ->
        android.app.TimePickerDialog(ctx, { _, h, mi ->
            val out = java.util.Calendar.getInstance(tz).apply { clear(); set(y, mo, d, h, mi) }
            onPick(out.timeInMillis)
        }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), false).show()
    }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).apply {
        datePicker.minDate = System.currentTimeMillis() - 1000
    }.show()
}

/** تاريخ ووقت بخطوات (بتوقيت السعودية): يوم ± وساعة ± نص ساعة */
@Composable
private fun TimeStepper(label: String, value: Long, onChange: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label: ${Tours.whenText(value)}", color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton("− يوم", { onChange(value - 86_400_000) }, compact = true, description = "$label يوم قبل")
            SmallButton("+ يوم", { onChange(value + 86_400_000) }, compact = true, description = "$label يوم بعد")
            SmallButton("− ½ ساعة", { onChange(value - 1_800_000) }, compact = true, description = "$label نص ساعة قبل")
            SmallButton("+ ½ ساعة", { onChange(value + 1_800_000) }, compact = true, description = "$label نص ساعة بعد")
        }
    }
}

@Composable
private fun HourStepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Palette.green800, RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label: ${hourText(value)}", color = Palette.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        SmallButton("−", { if (value > min) onChange(value - 1) }, compact = true, description = "$label أبكر")
        SmallButton("+", { if (value < max) onChange(value + 1) }, compact = true, description = "$label أخر")
    }
}

private fun hourText(h: Int) = when {
    h == 0 || h == 24 -> "١٢ بالليل"
    h == 12 -> "١٢ الظهر"
    h < 12 -> "$h الصبح"
    else -> "${h - 12} المسا"
}

/** نرتب الوقت على أقرب نص ساعة */
private fun roundHalf(t: Long) = (t + 1_799_999) / 1_800_000 * 1_800_000

// ───── صفحة الإنشاء (البطاقات) ─────

/** بطاقة قسم: عنوان ذهبي بأيقونة، والمحتوى تحته */
@Composable
private fun CreateCard(title: String, badge: String? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().background(Palette.green800, shape).border(1.dp, Palette.gold.copy(alpha = 0.18f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
            badge?.let { Text(it, color = Palette.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Palette.gold.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) }
        }
        content()
    }
}

/** رقم بزر ناقص وزايد في كبسولة وحدة (قارئ الشاشة: عنصر قابل للتعديل بالسحب لفوق وتحت) */
@Composable
private fun NumberStepper(label: String, value: Int, min: Int, max: Int, step: Int, text: String = "$value", onChange: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clearAndSetSemantics {
            contentDescription = tr(label); stateDescription = tr(text)
            setProgress { true }
            customActions = listOf(
                com.majlisk.app.i18n.A11yAction("زيادة") { onChange((value + step).coerceAtMost(max)); true },
                com.majlisk.app.i18n.A11yAction("نقص") { onChange((value - step).coerceAtLeast(min)); true },
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Row(Modifier.background(Palette.green900, shape).border(1.dp, Palette.gold.copy(alpha = 0.2f), shape).clip(shape), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(Palette.green700).clickable(enabled = value > min) { onChange((value - step).coerceAtLeast(min)) }, contentAlignment = Alignment.Center) {
                Text("−", color = if (value > min) Palette.gold else Palette.textDim, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(text, color = Palette.goldSoft, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.width(84.dp))
            Box(Modifier.size(40.dp).background(Palette.green700).clickable(enabled = value < max) { onChange((value + step).coerceAtMost(max)) }, contentAlignment = Alignment.Center) {
                Text("+", color = if (value < max) Palette.gold else Palette.textDim, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** صف فيه عنوان وكبسولة تفتح اختيار (تاريخ ووقت، أو ساعة) */
@Composable
private fun PickRow(label: String, value: String, badge: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = tr("$label: $value${badge?.let { "، $it" }.orEmpty()}، اضغط للتغيير"); onClick { onClick(); true } },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        badge?.let { Text(it, color = Palette.gold, fontSize = 11.sp, modifier = Modifier.background(Palette.gold.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) }
        Box(Modifier.weight(1f))
        Text(value, color = Palette.goldSoft, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.background(Palette.green900, shape).border(1.dp, Palette.gold.copy(alpha = 0.2f), shape).padding(horizontal = 12.dp, vertical = 9.dp))
    }
}

/** اختيار ساعة من قائمة (ساعات اللعب) */
@Composable
private fun HourDialog(title: String, value: Int, range: IntRange, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    MajliskDialog(title, onDismiss, onBack = onDismiss) {
        range.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { h -> Box(Modifier.weight(1f)) { SmallButton(hourShort(h), { onPick(h) }, primary = h == value, compact = true, description = hourText(h)) } }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

private fun hourShort(h: Int) = when {
    h == 0 || h == 24 -> "١٢ ص"
    h == 12 -> "١٢ م"
    h < 12 -> "$h ص"
    else -> "${h - 12} م"
}

/** خيارات كل لعبة في البطولة (نفس حدود السيرفر) */
private data class GameOpt(val key: String, val label: String, val min: Int, val max: Int, val step: Int, val def: Int, val toggle: Boolean = false, val choices: List<String>? = null)

private fun gameOptsFor(kind: String, spanish: Boolean, o: Map<String, Int>, teams: Boolean = false): List<GameOpt> = when (kind) {
    "lono" -> listOf(GameOpt("target", "الهدف", 50, 5000, 50, 500))
    // فرق 99: الكلاسيك بس
    "n99" -> (if (teams) emptyList() else listOf(GameOpt("mode", "النوع", 0, 1, 1, 0, choices = listOf("99 كلاسيك", "99 الحركة")))) +
        if (teams || (o["mode"] ?: 0) == 0) listOf(GameOpt("points", "النقاط", 1, 50, 1, 10)) else listOf(GameOpt("lives", "الأرواح", 1, 50, 1, 3))
    "farkle" -> listOf(
        GameOpt("target", "الهدف", 1000, 100000, 1000, 10000),
        GameOpt("entry", "أول دخول", 100, minOf(10000, o["target"] ?: 10000), 100, 500),
        GameOpt("minBank", "أقل حفظ بعد الدخول", 0, 1000, 100, 0),
        GameOpt("three", "ثلاث فاركل ورا بعض تنقص ١٠٠٠", 0, 1, 1, 0, toggle = true),
    )
    "scopa" -> listOf(GameOpt("target", "الفوز من", 11, 51, 1, if (spanish) 21 else 11)) +
        if (spanish) listOf(GameOpt("doubles", "المضاعفات", 0, 1, 1, 0, toggle = true)) else emptyList()
    "tarneeb" -> listOf(GameOpt("target", "الهدف", 5, 500, 1, 31))
    "domino" -> listOf(GameOpt("target", "الهدف", 10, 1000, 10, 100))
    "trix" -> listOf(GameOpt("twos", "كشف الثنينات", 0, 1, 1, 1, toggle = true))
    "konkan" -> listOf(GameOpt("open", "أول نزول", 0, 1, 1, 0, choices = listOf("51", "72")), GameOpt("target", "نهاية المباراة", 50, 5000, 1, 501))
    else -> emptyList()
}

/** جولات البطولة المتوقعة (نفس مفاتيح السيرفر): K0 النهائي، K1 نصف النهائي…، L0 الجولة ١، G0 أول جولة مجموعات */
private fun expectedRounds(format: Int, n: Int): List<Pair<String, String>> {
    fun pow2(x: Int): Int { var p = 1; while (p < x) p *= 2; return p }
    fun ko(teams: Int): List<Pair<String, String>> {
        var k = 0; var p = pow2(maxOf(2, teams)); while (p > 1) { p /= 2; k++ }
        return (0 until k).map { r ->
            val left = k - 1 - r
            "K$left" to when (left) { 0 -> if (k >= 2) "النهائي والمركز الثالث" else "النهائي"; 1 -> "نصف النهائي"; 2 -> "ربع النهائي"; 3 -> "دور الـ16"; 4 -> "دور الـ32"; else -> "دور الـ64" }
        }
    }
    val m = maxOf(n, 2)
    if (format == 0 || m < 3) return (0 until (if (m % 2 == 0) m - 1 else m)).map { "L$it" to "الجولة ${it + 1}" }
    if (format == 1) return ko(m)
    val g = if (m <= 5) 1 else (m + 3) / 4
    val size = (m + g - 1) / g
    val gr = if (size % 2 == 0) size - 1 else size
    return (0 until gr).map { "G$it" to "المجموعات، الجولة ${it + 1}" } + ko(if (g == 1) 2 else 2 * g)
}

private const val DAY_MS = 86_400_000L
private const val RIYADH_MS = 3 * 3_600_000L

/** أقرب وقت داخل ساعات اللعب (مثل السيرفر) */
private fun alignTo(t: Long, from: Int, to: Int, slot: Int): Long {
    val m = (((t + RIYADH_MS) % DAY_MS) / 60_000).toInt()
    val start = t - ((t + RIYADH_MS) % DAY_MS)
    return when {
        m < from * 60 -> start + from * 3_600_000L
        m > to * 60 - slot -> start + DAY_MS + from * 3_600_000L
        else -> t
    }
}

/** مواعيد الجولات: التلقائي، ومواعيد المنظّم تغلبه، والجولات اللي بعدها ما تصير قبلها */
private fun roundTimes(keys: List<String>, start: Long, from: Int, to: Int, slot: Int, fixed: Map<String, Long>): List<Long> {
    val out = mutableListOf<Long>()
    var t = alignTo(start, from, to, slot)
    keys.forEachIndexed { i, k ->
        val v = fixed[k] ?: if (i > 0 && t <= out[i - 1]) alignTo(out[i - 1] + slot * 60_000L, from, to, slot) else t
        out.add(v)
        t = alignTo(v + slot * 60_000L, from, to, slot)
    }
    return out
}

@Composable
internal fun TourCreateScreen(open: Boolean, onBack: () -> Unit, onCreated: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hub by com.majlisk.app.data.Hub.state.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("baloot") }
    var teams by rememberSaveable { mutableStateOf(true) }
    var format by rememberSaveable { mutableIntStateOf(1) } // ٠ دوري، ١ خروج المغلوب، ٢ مجموعات
    var bestOf by rememberSaveable { mutableIntStateOf(0) }
    var finalBestOf by rememberSaveable { mutableIntStateOf(0) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    var complex by rememberSaveable { mutableStateOf(false) }
    var spanish by rememberSaveable { mutableStateOf(false) }
    var manualProjects by rememberSaveable { mutableStateOf(false) }
    var qaid by rememberSaveable { mutableStateOf(false) }
    var sawa by rememberSaveable { mutableStateOf(true) }
    var autoLast by rememberSaveable { mutableStateOf(true) }
    var voice by rememberSaveable { mutableStateOf(false) }
    var chat by rememberSaveable { mutableStateOf(false) }
    var timed by rememberSaveable { mutableStateOf(open) }
    var startAt by rememberSaveable { mutableLongStateOf(roundHalf(System.currentTimeMillis() + (if (open) 26 else 2) * 3_600_000L)) }
    var closeAt by rememberSaveable { mutableLongStateOf(roundHalf(System.currentTimeMillis() + 24 * 3_600_000L)) }
    // البطولة العامة: فورية (التسجيل لعدد ساعات وبعدها تبدأ) أو موعد محدد (بداية التسجيل ونهايته ومواعيد الجولات)
    var rapid by rememberSaveable { mutableStateOf(true) }
    var hoursText by rememberSaveable { mutableStateOf("1") }
    var openAt by rememberSaveable { mutableLongStateOf(roundHalf(System.currentTimeMillis() + 600_000)) }
    var dayFrom by rememberSaveable { mutableIntStateOf(20) }
    var dayTo by rememberSaveable { mutableIntStateOf(24) }
    var slot by rememberSaveable { mutableIntStateOf(2) }
    var postpone by rememberSaveable { mutableStateOf(true) }
    var play by rememberSaveable { mutableStateOf(true) }
    var draw by rememberSaveable { mutableStateOf(false) }
    /** الفورية (فرق): الشركاء باختيار اللاعبين أو بالقرعة */
    var pick by rememberSaveable { mutableStateOf(true) }
    var max by rememberSaveable { mutableIntStateOf(32) }
    // الفورية: تبدأ أول ما يكتمل العدد، بدون مواعيد
    val instant = !open // البطولة الفردية فورية دايماً
    var seats by rememberSaveable { mutableIntStateOf(4) }
    val now0 = !open && instant
    val invited = remember { mutableStateListOf<String>() }
    val roundAt = remember { androidx.compose.runtime.mutableStateMapOf<String, Long>() }
    val opts = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    var hourPick by remember { mutableIntStateOf(0) } // ١ من، ٢ إلى
    var busy by remember { mutableStateOf(false) }
    val quota0 by Tours.quota.collectAsState()
    val quota = quota0.takeIf { !open }
    LaunchedEffect(open) { if (!open) Tours.loadQuota() }
    val canTeams = kind in Tours.TEAMS; val canSolo = kind in Tours.SOLO
    val teamSize = if (canTeams && (teams || !canSolo)) 2 else 1
    val slots = listOf(30, 45, 60, 90, 120)
    val slotNames = listOf("٣٠د", "٤٥د", "ساعة", "ساعة ونص", "ساعتين")
    val timers = if (kind == "chess") listOf(5, 10, 15, 30) else listOf(0, 10, 15, 20, 30, 45, 60)
    val me = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val all = (if (play) listOf(me) else emptyList()) + invited
    val count = if (open) max else if (now0) seats else all.size / teamSize
    val unit = if (teamSize == 2) "فرق" else "لاعبين"
    Screen {
        TopBar(if (open) "بطولة عامة" else "إنشاء بطولة فورية", onBack = onBack)
        quota?.let { Note(it.note) }
        CreateCard("🏆 اسم البطولة") { Field("اسم البطولة", name, { name = it.take(24) }) }
        if (!open) CreateCard("⚡ البداية") {
            Note("أول ما يكتمل العدد الكل يدخل غرفة الانتظار، وتبدأ بعد ٣ دقايق، والمباريات ورا بعض بدون مواعيد. بعد ٥ دقايق إذا ما اكتمل تختار: روبوتات، أو قرعة، أو تلغيها. وبعد ١٥ دقيقة تنلغي لحالها.")
        }

        CreateCard("🎴 اللعبة") {
            Tours.KINDS.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (k, n) ->
                        val on = kind == k
                        val shape = RoundedCornerShape(14.dp)
                        Column(
                            Modifier.weight(1f).background(if (on) Palette.green700 else Palette.green900, shape)
                                .border(2.dp, if (on) Palette.gold else Color.Transparent, shape)
                                .clickable(role = Role.Button) { if (!on) { kind = k; timer = 0; opts.clear() } }
                                .clearAndSetSemantics { contentDescription = tr(if (on) "$n، محددة" else n); if (!on) onClick { kind = k; timer = 0; opts.clear(); true } }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            GameThumb(k, 40.dp)
                            Text(n, color = if (on) Palette.goldSoft else Palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            if (canTeams && canSolo) Segmented("طريقة اللعب", listOf("فرق ٢ ضد ٢", "فردي"), if (teamSize == 2) 0 else 1, true) { teams = it == 0 }
            if (kind == "trix" || kind == "jackaroo") SwitchRow("كمبلكس", complex, { complex = it })
            if (kind == "scopa") SwitchRow("سكوبا إسبانية", spanish, { spanish = it; opts.remove("target"); opts.remove("doubles") })
        }

        val gopts = gameOptsFor(kind, spanish, opts, teamSize == 2)
        if (gopts.isNotEmpty()) CreateCard("🎯 خيارات ${Tours.KINDS.firstOrNull { it.first == kind }?.second.orEmpty()}") {
            gopts.forEach { o ->
                val v = (opts[o.key] ?: o.def).coerceIn(o.min, o.max)
                when {
                    o.choices != null -> Segmented(o.label, o.choices, v, true) { opts[o.key] = it }
                    o.toggle -> SwitchRow(o.label, v == 1, { opts[o.key] = if (it) 1 else 0 })
                    else -> NumberStepper(o.label, v, o.min, o.max, o.step, text = if (o.key == "minBank" && v == 0) "بدون" else "%,d".format(v)) {
                        opts[o.key] = it
                        if (kind == "farkle" && o.key == "target" && (opts["entry"] ?: 500) > it) opts["entry"] = it
                    }
                }
            }
        }

        CreateCard("📋 النظام") {
            Segmented("", listOf("دوري", "خروج المغلوب", "مجموعات"), format, true) { if (!(now0 && it == 0 && seats == 16)) { format = it; roundAt.clear() } }
            if (now0 && seats == 16) Note("الدوري لـ٤ أو ٨ بس.")
            Segmented("كل مباراة", listOf("صكة وحدة", "أفضل ٢ من ٣"), bestOf, true) { bestOf = it; if (it == 1) finalBestOf = 1 }
            if (format != 0) Segmented("النهائي", listOf("صكة وحدة", "أفضل ٢ من ٣"), finalBestOf, true) { finalBestOf = it }
            Segmented(if (kind == "chess") "ساعة كل لاعب" else "مؤقت الدور", timers.map { if (it == 0) "بدون" else if (kind == "chess") "${it}د" else if (it == 60) "دقيقة" else "${it}ث" }, timers.indexOf(timer).coerceAtLeast(0), true) { timer = timers[it] }
            if (kind == "baloot") {
                Note("خيارات المشتركين: تتفعل بس إذا كل المشاركين مشتركين في الباقة.")
                SwitchRow("المشاريع يدوي", manualProjects, { manualProjects = it })
                SwitchRow("القيد والقطع", qaid, { qaid = it })
                SwitchRow("سوا", sawa, { sawa = it })
                SwitchRow("آخر أكلة تلقائي", autoLast, { autoLast = it })
            }
        }

        CreateCard("🎙️ المحادثة بين اللاعبين") {
            SwitchRow("الصوت", voice, { voice = it }, description = "اللاعبين يسمعون بعض، والمتفرجين يسمعونهم")
            Note(if (voice) "اللاعبين يسمعون بعض، والمتفرجين يسمعونهم." else "اللاعبين بدون صوت.")
            SwitchRow("الكتابة", chat, { chat = it }, description = "اللاعبين يكتبون، والمتفرجين يقرون")
            Note(if (chat) "اللاعبين يكتبون، والمتفرجين يقرون." else "اللاعبين بدون كتابة.")
            Note("المتفرجين لهم صوت خاص بينهم دايم، واللاعبين ما يسمعونهم.")
        }

        if (open) CreateCard("🗓️ طريقة البداية") {
            Segmented("طريقة البداية", listOf("فورية", "موعد محدد"), if (rapid) 0 else 1, true) { rapid = it == 0 }
            if (rapid) {
                Field("التسجيل ينتهي بعد كم ساعة؟", hoursText, { hoursText = it.filter { c -> c.isDigit() || c == '.' }.take(4) }, ltr = true)
                val h = hoursText.toDoubleOrNull()
                if (h == null || h < 0.25 || h > 72) Note("اكتب عدد الساعات من ربع ساعة (0.25) إلى ٧٢.")
                else Note("التسجيل يفتح الحين وينتهي ${Tours.whenText(System.currentTimeMillis() + (h * 3_600_000).toLong())}. أول ما ينتهي يوصل إشعار للكل، والمباراة تبدأ بعد ٥ دقايق، وقبلها بـ٣ دقايق كل لاعب يدخل غرفة الانتظار تلقائياً. بعدها كل مباراة تنفتح أول ما يخلص طرفينها.")
            } else {
                val minOpen = roundHalf(System.currentTimeMillis())
                PickRow("بداية التسجيل", Tours.whenText(maxOf(openAt, System.currentTimeMillis()))) { pickDateTime(ctx, openAt) { openAt = it.coerceAtLeast(minOpen); if (closeAt < openAt + 600_000) closeAt = openAt + 600_000; if (startAt < closeAt + 600_000) startAt = closeAt + 600_000 } }
                PickRow("نهاية التسجيل", Tours.whenText(closeAt)) { pickDateTime(ctx, closeAt) { closeAt = it.coerceAtLeast(maxOf(openAt, System.currentTimeMillis()) + 600_000); startAt = closeAt + 3_600_000 } }
            }
        }
        if (!now0 && !(open && rapid)) CreateCard(if (open) "📋 مواعيد الجولات (بتوقيت السعودية)" else "🗓️ المواعيد (بتوقيت السعودية)") {
            val minStart = roundHalf(System.currentTimeMillis() + 600_000)
            if (open) {
                Note("أول جولة تبدأ بعد نهاية التسجيل بساعة. اضغط أي جولة تغيّر يومها ووقتها.")
            } else {
                SwitchRow("موعد محدد للبداية", timed, { timed = it })
                if (timed) PickRow("البداية", Tours.whenText(startAt)) { pickDateTime(ctx, startAt) { startAt = it.coerceAtLeast(minStart) } }
                else Note("بدون موعد تبدأ أول ما يوافق الكل.")
            }
            if (!open) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { PickRow("اللعب من", hourShort(dayFrom)) { hourPick = 1 } }
                    Box(Modifier.weight(1f)) { PickRow("إلى", hourShort(dayTo)) { hourPick = 2 } }
                }
                Segmented("المسافة بين الجولات", slotNames, slot, true) { slot = it }
            }
            val rounds = expectedRounds(format, count)
            val keys = rounds.map { it.first }
            roundAt.keys.filter { it !in keys }.forEach { roundAt.remove(it) }
            val start = if (timed || open) startAt else roundHalf(System.currentTimeMillis() + 2 * 3_600_000L)
            val times = roundTimes(keys, start, dayFrom, dayTo, slots[slot], roundAt)
            Note(if (open) "مواعيد الجولات على $count $unit. إذا سجّل أقل تنشال الجولات الأولى الزايدة." else "مواعيد الجولات ${if (timed) "" else "(تقريبية لين يوافق الكل) "}على $count $unit. اضغط على أي جولة تغيّر يومها ووقتها.")
            rounds.forEachIndexed { i, (key, label) ->
                PickRow(label, Tours.whenText(times[i]), badge = if (key in roundAt) "معدّل" else null) {
                    pickDateTime(ctx, times[i]) { roundAt[key] = it.coerceAtLeast(minStart) }
                }
            }
            if (roundAt.isNotEmpty()) SmallButton("رجّع المواعيد التلقائية", { roundAt.clear() }, compact = true)
            SwitchRow("السماح بالتأجيل", postpone, { postpone = it }, description = "مرة وحدة لكل فريق إذا وافق الثاني")
        }
        if (hourPick != 0) HourDialog(if (hourPick == 1) "اللعب من" else "إلى", if (hourPick == 1) dayFrom else dayTo, if (hourPick == 1) 0..23 else 1..24,
            onPick = { h -> if (hourPick == 1) { dayFrom = h; if (dayTo <= h) dayTo = h + 1 } else { dayTo = h; if (dayFrom >= h) dayFrom = h - 1 }; hourPick = 0 }, onDismiss = { hourPick = 0 })

        if (open) CreateCard("👥 العدد الأقصى", badge = "$max ${if (teamSize == 2) "فريق" else "لاعب"}") {
            NumberStepper("العدد الأقصى", max, 4, 64, 1) { max = it }
            Note("من ٤ إلى ٦٤. يوصل إشعار لكل اللاعبين، واللي يسجل لحاله في ألعاب الفرق ينحط مع شريك بالقرعة.")
        } else CreateCard("👥 المشاركين", badge = "$count $unit") {
            if (now0) {
                Segmented("المقاعد", listOf("٤", "٨", "١٦"), listOf(4, 8, 16).indexOf(seats).coerceAtLeast(0), true) { seats = listOf(4, 8, 16)[it]; if (seats == 16 && format == 0) format = 1 }
                if (teamSize == 2) Segmented("الشركاء", listOf("قرعة", "اختيار اللاعبين"), if (pick) 1 else 0, true) { pick = it == 1 }
                Note("$seats $unit. ادعُ لين ${seats * teamSize} لاعب.")
            }
            SwitchRow("أشارك فيها", play, { play = it })
            if (teamSize == 2 && !now0) SwitchRow("الفرق بالقرعة", draw, { draw = it }, description = if (draw) null else "الفرق حسب ترتيب اختيارك: كل اثنين ورا بعض فريق")
            val friends = hub.friends
            if (friends.isEmpty()) Note("أضف أخوياك أول عشان تدعوهم.")
            friends.forEach { f ->
                val on = f.uid in invited
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .toggleable(on, role = Role.Checkbox) { if (it) invited.add(f.uid) else invited.remove(f.uid) }
                        .semantics(mergeDescendants = true) { },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Avatar(f.uid, f.username, 36.dp)
                    Text(f.username, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Checkbox(on, null, colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Palette.gold, uncheckedColor = Palette.gold, checkmarkColor = Palette.green900))
                }
            }
            if (now0) Note("المختارين: ${all.size} من ${seats * teamSize}" + if (all.size > seats * teamSize) "، أكثر من المقاعد" else "")
            else Note("${if (teamSize == 2) "الفرق" else "اللاعبين"}: $count (من ٤ إلى ١٦)" + if (teamSize == 2 && all.size % 2 == 1) "، العدد لازم يكون زوجي" else "")
            if (teamSize == 2 && !draw && !now0 && all.size >= 2) {
                val nameOf = { u: String -> if (u == me) "أنت" else friends.firstOrNull { it.uid == u }?.username.orEmpty() }
                Note(all.chunked(2).filter { it.size == 2 }.mapIndexed { i, p -> "الفريق ${i + 1}: ${nameOf(p[0])} و${nameOf(p[1])}" }.joinToString(" · "))
            }
        }
        PrimaryButton(if (open) "إنشاء ونشر" else quota?.button("إنشاء وإرسال الدعوات") ?: "إنشاء وإرسال الدعوات", {
            busy = true
            scope.launch {
                val keys = expectedRounds(format, count).map { it.first }.toSet()
                val go = gameOptsFor(kind, spanish, opts, teamSize == 2).associate { it.key to (opts[it.key] ?: it.def).coerceIn(it.min, it.max) }
                val spec = jsonOf(
                    "name" to name.trim(), "kind" to kind, "teamSize" to teamSize, "complex" to complex, "spanish" to spanish,
                    "format" to listOf("league", "knockout", "groups")[format], "bestOf" to (if (bestOf == 1) 3 else 1), "finalBestOf" to (if (finalBestOf == 1 || bestOf == 1) 3 else 1),
                    "turnLimit" to timer, "instant" to now0, "seats" to seats, "pro" to jsonOf("manualProjects" to manualProjects, "qaid" to qaid, "sawa" to sawa, "autoLast" to autoLast),
                    "startAt" to (if (timed || open) startAt else 0L), "dayFrom" to dayFrom, "dayTo" to dayTo, "slotMins" to slots[slot],
                    "postpone" to postpone, "draw" to draw, "voice" to voice, "chat" to chat, "pick" to (now0 && teamSize == 2 && pick),
                    "roundAt" to JSONObject(roundAt.filterKeys { it in keys }.toMap()),
                    "gameOpts" to JSONObject(go),
                )
                val r = runCatching {
                    if (open && rapid) com.majlisk.app.net.Api.post("/tours/create-open", jsonOf("spec" to spec, "max" to max, "hours" to (hoursText.toDoubleOrNull() ?: 0.0)))
                    else if (open) com.majlisk.app.net.Api.post("/tours/create-open", jsonOf("spec" to spec, "max" to max, "closeAt" to closeAt, "openAt" to openAt))
                    else {
                        val pairs = JSONArray().apply { all.chunked(2).filter { it.size == 2 }.forEach { put(JSONArray(it)) } }
                        com.majlisk.app.net.Api.post("/tours/create", jsonOf("spec" to spec, "invite" to JSONArray(invited.toList()), "play" to play, "teams" to pairs))
                    }
                }
                busy = false
                r.onSuccess { Tours.bump.value++; Announcer.announce(if (open) "انشرت البطولة ووصل الإشعار للكل" else "انشأت البطولة ووصلت الدعوات"); onCreated(it.optString("id")); Tours.afterJoin(it.optString("id"), it) }
                    .onFailure { Announcer.announce(Tours.error(it)); if (!open) Tours.loadQuota() }
            }
        }, enabled = !busy && name.isNotBlank() && quota?.full != true)
    }
}

private fun jsonOf(vararg p: Pair<String, Any?>) = com.majlisk.app.net.jsonOf(*p)
