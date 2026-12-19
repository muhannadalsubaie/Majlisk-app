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
fun ToursScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableIntStateOf(0) } // ١ بطولة أصدقاء، ٢ بطولة عامة (المطور)
    val pushed by Tours.openId.collectAsState()
    LaunchedEffect(pushed) { pushed?.let { openId = it; creating = 0; Tours.openId.value = null } }
    // زر الرجوع في الجهاز: من صفحة البطولة أو الإنشاء يرجع للقائمة
    androidx.activity.compose.BackHandler(enabled = creating != 0 || openId != null) { if (creating != 0) creating = 0 else openId = null }
    when {
        creating != 0 -> TourCreateScreen(open = creating == 2, onBack = { creating = 0 }) { id -> creating = 0; openId = id }
        openId != null -> TourPage(openId!!, onBack = { openId = null }, openTable = openTable)
        else -> ToursList(profile, navigate, onOpen = { openId = it }, onCreate = { creating = it })
    }
}

@Composable
private fun ToursList(profile: Profile?, navigate: (Route) -> Unit, onOpen: (String) -> Unit, onCreate: (Int) -> Unit) {
    val bump by Tours.bump.collectAsState()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(bump) {
        while (true) {
            runCatching { Tours.list() }.onSuccess { list = it.objects(); err = null }.onFailure { if (list == null) err = Tours.error(it) }
            delay(30_000)
        }
    }
    Screen {
        TopBar("البطولات", onBack = { navigate(Route.Menu) }, tabRoot = true)
        if (profile?.isPro == true) PrimaryButton("➕ إنشاء بطولة", { onCreate(1) })
        else Note("إنشاء البطولات للمشتركين في الباقة، والمشاركة والتفرج للكل.")
        if (profile?.dev == true) SecondaryButton("📣 بطولة عامة (للمطور)", { onCreate(2) }, fill = true)
        err?.let { Note(it) }
        val l = list
        when {
            l == null && err == null -> Note("جارٍ التحميل…")
            l != null && l.isEmpty() -> Note("ما فيه بطولات الحين.")
            l != null -> l.forEach { TourRow(it) { onOpen(it.optString("id")) } }
        }
    }
}

private fun phaseText(phase: String, open: Boolean) = when (phase) {
    "run" -> "شغالة"
    "done" -> "انتهت"
    "cancel" -> "انلغت"
    else -> if (open) "التسجيل مفتوح" else "تنتظر الموافقات"
}

@Composable
private fun TourRow(t: JSONObject, onClick: () -> Unit) {
    val phase = t.optString("phase")
    val live = t.optInt("live")
    val mine = t.optBoolean("mine")
    val friend = t.optBoolean("friend")
    val teams = t.optInt("teams")
    val unit = if (t.optInt("teamSize") == 2) "فريق" else "لاعب"
    val champ = t.optString("champ")
    val next = t.optLong("next", 0)
    val sub = buildList {
        add("${t.optString("game")}، ${Tours.formatName(t.optString("format"))}، $teams $unit")
        add(phaseText(phase, false).let { if (phase == "invite") "تنتظر البداية" else it })
        if (live > 0) add(if (live == 1) "مباراة مباشرة" else "$live مباريات مباشرة")
        if (phase == "done" && champ.isNotEmpty()) add("البطل $champ")
        else if (next > 0) add("المباراة الجاية ${Tours.whenText(next)}")
    }
    val spoken = listOfNotNull(t.optString("name"), if (mine) "أنت فيها" else null, if (friend && !mine) "فيها أخوياك" else null).joinToString("، ") + "، " + sub.joinToString("، ")
    Column(
        Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(16.dp))
            .border(if (mine) 1.5.dp else 1.dp, if (mine) Palette.gold else Palette.gold.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(14.dp)
            .clearAndSetSemantics { contentDescription = tr(spoken) },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🏆", fontSize = 22.sp)
            Text(t.optString("name"), color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (live > 0) Pill("● مباشر", Live)
            else Pill(phaseText(phase, false).let { if (phase == "invite") "تنتظر" else it }, if (phase == "done") Palette.textDim else Palette.gold)
        }
        Text(sub.joinToString(" · "), color = Palette.textDim, fontSize = 13.sp)
        if (mine || friend) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (mine) Pill("أنت فيها", Palette.gold)
            if (friend) Pill("فيها أخوياك", Win)
        }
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
            delay(20_000)
        }
    }
    val act: (String, Array<Pair<String, Any?>>, String?) -> Unit = { path, extra, done ->
        busy = true
        scope.launch {
            runCatching { Tours.act(path, id, *extra) }
                .onSuccess { done?.let { Announcer.announce(it) }; reload++ }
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
    if (inviteBy > 0) Note("آخر وقت للموافقة ${Tours.whenText(inviteBy)}. البطولة تبدأ أول ما يوافق الكل${if (v.optJSONObject("spec")?.optLong("startAt", 0L) ?: 0L > 0) " وفي موعدها" else ""}.")
    SectionTitle("المدعوين")
    v.optJSONArray("players").objects().forEach { p ->
        val st = when (p.optString("st")) { "a" -> "وافق"; "d" -> "رفض"; else -> "ينتظر" }
        PlayerLine(p.optString("uid"), p.optString("name"), st)
    }
    if (teamGame && v.optJSONObject("spec")?.optBoolean("draw") == true) Note("الفرق بالقرعة أول ما تبدأ البطولة.")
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
    Body("التسجيل مفتوح لين ${Tours.whenText(open.optLong("closeAt"))}.")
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
    matches.sortedWith(compareBy({ it.optString("stage") != "G" && it.optString("stage") != "L" }, { it.optInt("round") }, { it.optInt("group") }, { it.optLong("at") })).forEach { m ->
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
    val names = champ?.names?.joinToString(" و")?.ifEmpty { null } ?: v.optString("champ")
    Column(
        Modifier.fillMaxWidth().background(Palette.gold.copy(alpha = 0.14f), RoundedCornerShape(20.dp)).border(2.dp, Palette.gold, RoundedCornerShape(20.dp)).padding(16.dp)
            .clearAndSetSemantics { contentDescription = tr("بطل ${v.optString("name")}: $names" + (second?.let { "، والمركز الثاني ${it.names.joinToString(" و")}" } ?: "")) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("🏆", fontSize = 44.sp)
        Text("البطل", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { champ?.uids?.forEachIndexed { i, u -> Avatar(u, champ.names.getOrElse(i) { "" }, 54.dp) } }
        Text(names, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        if (second != null) Text("🥈 المركز الثاني: ${second.names.joinToString(" و")}", color = Palette.textDim, fontSize = 13.sp)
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

@Composable
private fun TourCreateScreen(open: Boolean, onBack: () -> Unit, onCreated: (String) -> Unit) {
    val scope = rememberCoroutineScope()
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
    var timed by rememberSaveable { mutableStateOf(open) }
    var startAt by rememberSaveable { mutableLongStateOf(roundHalf(System.currentTimeMillis() + (if (open) 26 else 2) * 3_600_000L)) }
    var closeAt by rememberSaveable { mutableLongStateOf(roundHalf(System.currentTimeMillis() + 24 * 3_600_000L)) }
    var dayFrom by rememberSaveable { mutableIntStateOf(20) }
    var dayTo by rememberSaveable { mutableIntStateOf(24) }
    var slot by rememberSaveable { mutableIntStateOf(3) }
    var postpone by rememberSaveable { mutableStateOf(true) }
    var play by rememberSaveable { mutableStateOf(true) }
    var draw by rememberSaveable { mutableStateOf(false) }
    var max by rememberSaveable { mutableIntStateOf(32) }
    val invited = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var quota by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(open) {
        if (!open) runCatching { Tours.quota() }.onSuccess { quota = "باقي لك ${(it.optInt("max") - it.optInt("made")).coerceAtLeast(0)} من ${it.optInt("max")} بطولات هذا الشهر" }
    }
    val canTeams = kind in Tours.TEAMS; val canSolo = kind in Tours.SOLO
    val teamSize = if (canTeams && (teams || !canSolo)) 2 else 1
    val slots = listOf(20, 30, 45, 60, 90, 120)
    val timers = if (kind == "chess") listOf(5, 10, 15, 30) else listOf(0, 10, 15, 20, 30)
    Screen {
        TopBar(if (open) "بطولة عامة" else "إنشاء بطولة", onBack = onBack)
        quota?.let { Note(it) }
        Field("اسم البطولة", name, { name = it.take(24) })
        SectionTitle("اللعبة")
        Tours.KINDS.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (k, n) ->
                    Box(Modifier.weight(1f)) { SmallButton(n, { kind = k; timer = 0 }, primary = kind == k, description = if (kind == k) "$n، محددة" else n, compact = true) }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        if (canTeams && canSolo) Segmented("اللعب", listOf("فرق", "فردي"), if (teamSize == 2) 0 else 1, true) { teams = it == 0 }
        if (kind == "trix" || kind == "jackaroo") SwitchRow("كمبلكس", complex, { complex = it })
        if (kind == "scopa") SwitchRow("سكوبا إسبانية", spanish, { spanish = it })
        Segmented("النظام", listOf("دوري", "خروج المغلوب", "مجموعات"), format, true) { format = it }
        Segmented("المباراة", listOf("وحدة", "أفضل ٢ من ٣"), bestOf, true) { bestOf = it; if (it == 1) finalBestOf = 1 }
        if (format != 0) Segmented("النهائي", listOf("وحدة", "أفضل ٢ من ٣"), finalBestOf, true) { finalBestOf = it }
        Segmented(if (kind == "chess") "ساعة كل لاعب (دقايق)" else "مؤقت الدور (ثواني)", timers.map { if (it == 0) "بدون" else "$it" }, timers.indexOf(timer).coerceAtLeast(0), true) { timer = timers[it] }
        if (kind == "baloot") {
            SectionTitle("خيارات المشتركين")
            Note("تتفعل بس إذا كل المشاركين مشتركين في الباقة.")
            SwitchRow("المشاريع يدوي", manualProjects, { manualProjects = it })
            SwitchRow("القيد والقطع", qaid, { qaid = it })
            SwitchRow("سوا", sawa, { sawa = it })
            SwitchRow("آخر أكلة تلقائي", autoLast, { autoLast = it })
        }
        SectionTitle("المواعيد (بتوقيت السعودية)")
        if (open) {
            TimeStepper("قفل التسجيل", closeAt) { closeAt = it.coerceAtLeast(roundHalf(System.currentTimeMillis() + 600_000)) }
            TimeStepper("البداية", startAt) { startAt = it.coerceAtLeast(closeAt + 600_000) }
        } else {
            SwitchRow("موعد محدد للبداية", timed, { timed = it }, description = if (timed) null else "بدونه تبدأ أول ما يوافق الكل")
            if (timed) TimeStepper("البداية", startAt) { startAt = it.coerceAtLeast(roundHalf(System.currentTimeMillis() + 600_000)) }
        }
        HourStepper("اللعب من", dayFrom, 0, 23) { dayFrom = it; if (dayTo <= it) dayTo = it + 1 }
        HourStepper("إلى", dayTo, 1, 24) { dayTo = it; if (dayFrom >= it) dayFrom = it - 1 }
        Segmented("وقت كل مباراة (دقايق)", slots.map { "$it" }, slot, true) { slot = it }
        SwitchRow("السماح بالتأجيل", postpone, { postpone = it }, description = "تأجيل وحدة لكل فريق في البطولة إذا وافق الفريق الثاني")
        if (open) {
            SectionTitle("العدد الأقصى")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$max ${if (teamSize == 2) "فريق" else "لاعب"}", color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SmallButton("−", { max = (max - 1).coerceAtLeast(4) }, compact = true, description = "أقل")
                SmallButton("+", { max = (max + 1).coerceAtMost(64) }, compact = true, description = "أكثر")
            }
            Note("من ٤ إلى ٦٤. يوصل إشعار لكل اللاعبين، واللي يسجل لحاله في ألعاب الفرق ينحط مع شريك بالقرعة.")
        } else {
            SectionTitle("المشاركين")
            SwitchRow("أشارك فيها", play, { play = it })
            if (teamSize == 2) SwitchRow("الفرق بالقرعة", draw, { draw = it }, description = if (draw) null else "الفرق حسب ترتيب اختيارك: كل اثنين ورا بعض فريق")
            val friends = hub.friends
            if (friends.isEmpty()) Note("أضف أخوياك أول عشان تدعوهم.")
            friends.forEach { f ->
                val on = f.uid in invited
                SwitchRow(f.username, on, { if (it) invited.add(f.uid) else invited.remove(f.uid) })
            }
            val me = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            val all = (if (play) listOf(me) else emptyList()) + invited
            val n = all.size / teamSize
            Note("${if (teamSize == 2) "الفرق" else "اللاعبين"}: $n (من ٤ إلى ١٦)" + if (teamSize == 2 && all.size % 2 == 1) "، العدد لازم يكون زوجي" else "")
            if (teamSize == 2 && !draw && all.size >= 2) {
                val nameOf = { u: String -> if (u == me) "أنت" else friends.firstOrNull { it.uid == u }?.username.orEmpty() }
                all.chunked(2).filter { it.size == 2 }.forEachIndexed { i, p -> Note("الفريق ${i + 1}: ${nameOf(p[0])} و${nameOf(p[1])}") }
            }
        }
        PrimaryButton(if (open) "إنشاء ونشر" else "إنشاء وإرسال الدعوات", {
            busy = true
            scope.launch {
                val spec = jsonOf(
                    "name" to name.trim(), "kind" to kind, "teamSize" to teamSize, "complex" to complex, "spanish" to spanish,
                    "format" to listOf("league", "knockout", "groups")[format], "bestOf" to (if (bestOf == 1) 3 else 1), "finalBestOf" to (if (finalBestOf == 1 || bestOf == 1) 3 else 1),
                    "turnLimit" to timer, "pro" to jsonOf("manualProjects" to manualProjects, "qaid" to qaid, "sawa" to sawa, "autoLast" to autoLast),
                    "startAt" to (if (timed || open) startAt else 0L), "dayFrom" to dayFrom, "dayTo" to dayTo, "slotMins" to slots[slot],
                    "postpone" to postpone, "draw" to draw,
                )
                val me = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
                val r = runCatching {
                    if (open) com.majlisk.app.net.Api.post("/tours/create-open", jsonOf("spec" to spec, "max" to max, "closeAt" to closeAt))
                    else {
                        val all = (if (play) listOf(me) else emptyList()) + invited
                        val pairs = JSONArray().apply { all.chunked(2).filter { it.size == 2 }.forEach { put(JSONArray(it)) } }
                        com.majlisk.app.net.Api.post("/tours/create", jsonOf("spec" to spec, "invite" to JSONArray(invited.toList()), "play" to play, "teams" to pairs))
                    }
                }
                busy = false
                r.onSuccess { Tours.bump.value++; Announcer.announce(if (open) "انشرت البطولة ووصل الإشعار للكل" else "انشأت البطولة ووصلت الدعوات"); onCreated(it.optString("id")) }
                    .onFailure { Announcer.announce(Tours.error(it)) }
            }
        }, enabled = !busy && name.isNotBlank())
    }
}

private fun jsonOf(vararg p: Pair<String, Any?>) = com.majlisk.app.net.jsonOf(*p)
