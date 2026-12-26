package com.majlisk.app.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Friend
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
import com.majlisk.app.ui.SectionTitle
import com.majlisk.app.ui.SmallButton
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import com.majlisk.app.i18n.tr

private sealed interface SeatPanel {
    data class Invite(val seat: Int) : SeatPanel
    data class Add(val seat: Int) : SeatPanel
    data class Change(val seat: Int) : SeatPanel
}

/** اسم الجالس في مقعد مع وسومه (أنت، روبوت) */
fun occupantLabel(v: TableView, i: Int): String {
    val s = v.seats.getOrNull(i) ?: return "فارغ"
    val tags = listOfNotNull(if (i == v.mySeat) "أنت" else null, if (s.isBot) "روبوت" else null)
    return s.username + if (tags.isNotEmpty()) " (${tags.joinToString("، ")})" else ""
}

/**
 * المقاعد قبل بدء المباراة، مقسّمة بالفريقين.
 * مالك الطاولة: يدعو صديقاً لمقعد فارغ، أو "إضافة لاعب" (أحد الموجودين أو روبوت)،
 * ويغيّر من يجلس في كل مقعد، ويُخلي أي مقعد.
 */
@Composable
fun SeatsLobby(v: TableView, uid: String, conn: TableConnection) {
    val isOwner = v.ownerUid == uid
    var panel by remember { mutableStateOf<SeatPanel?>(null) }

    // خيارات اللعبة فوق المقاعد: المالك يغيّرها، والباقين يشوفونها بس
    // الخيارين جنب بعض (فردي/فرق، عادي/كومبلكس) بعرض الشاشة
    val teamsOpt = v.kind == "ludo" || v.kind == "domino" || v.kind == "trix" || v.kind == "konkan"
    val complexOpt = v.kind == "jackaroo" || v.kind == "trix"
    if (teamsOpt || complexOpt) androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        if (teamsOpt) Segmented("", listOf("فردي", "فرق"), if (v.optTeams) 1 else 0, isOwner, Modifier.weight(1f)) { conn.send("setOptions", "teams" to (it == 1)) }
        if (complexOpt) Segmented("", listOf("عادي", "كومبلكس"), if (v.optComplex) 1 else 0, isOwner, Modifier.weight(1f)) { conn.send("setOptions", "complex" to (it == 1)) }
    }
    // الشطرنج: مستوى الروبوت
    if (v.kind == "chess") {
        Note("مستوى الروبوت")
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf(1 to "سهل", 2 to "متوسط", 3 to "صعب").forEach { (lv, name) ->
                val on = v.optLevel == lv
                SmallButton(name, { if (isOwner && !on) conn.send("setOptions", "level" to lv) }, primary = on, enabled = isOwner || on, description = "مستوى الروبوت $name${if (on) "، محدد" else ""}")
            }
        }
    }
    // الدومينو والطرنيب والكونكان: المالك يكتب الرقم اللي تنتهي عنده المباراة
    if (v.kind == "domino" || v.kind == "tarneeb" || v.kind == "konkan") {
        if (isOwner) {
            var target by remember(v.optTarget) { mutableStateOf(v.optTarget.toString()) }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = target, onValueChange = { target = it.filter(Char::isDigit).take(4) },
                    label = { Text("نهاية المباراة") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(0.5f),
                )
                SmallButton("حفظ", { target.toIntOrNull()?.let { conn.send("setOptions", "target" to it) } }, primary = true, description = "حفظ نهاية المباراة")
            }
        } else Note("نهاية المباراة: ${v.optTarget}")
    }

    // الألعاب الجديدة (لونو، 99، فاركل، سكوبا): الخادم يرسل الأدوات ونرسمها كما هي
    // الاختيارات والمفاتيح: اثنين في كل سطر بعرض الشاشة، والأرقام كل واحد بسطره (خانة نص الشاشة وجنبها حفظ)
    val sendOpt = { oc: com.majlisk.app.model.OptControl, x: Int -> conn.send("setOptions", "key" to oc.key, "value" to x) }
    v.optControls.filter { it.kind != "number" && it.kind != "toggle" }.chunked(2).forEach { pair ->
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            pair.forEach { oc ->
                val choices = if (oc.kind == "toggle") listOf("مطفي", "مفعّل") else oc.choices
                Segmented(oc.label, choices, oc.value, isOwner, Modifier.weight(1f)) { sendOpt(oc, it) }
            }
            if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
    v.optControls.filter { it.kind == "number" && it.at != "start" }.forEach { oc -> OptControlView(oc, isOwner) { sendOpt(oc, it) } }

    SectionTitle("المقاعد")
    // «دق ولد» (البلوت) / «قرعة» (التركس والطرنيب والدومينو) لمالك الطاولة: يختار من الموجودين، وينختار اللاعبين عشوائياً
    if (isOwner && v.kind in DRAW_KINDS && (v.kind != "konkan" || v.optTeams)) {
        val name = drawName(v.kind)
        var daq by remember { mutableStateOf(false) }
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) { SmallButton(name, { daq = true }, primary = true) }
        if (daq) {
            val people = (v.seats.mapIndexedNotNull { i, s -> if (s != null && !s.isBot) (v.seatUids.getOrNull(i) ?: "") to s.username else null }.filter { it.first.isNotEmpty() } +
                v.spectators.map { it.uid to it.username }).distinctBy { it.first }
            var picked by remember { mutableStateOf(people.map { it.first }.toSet()) }
            com.majlisk.app.ui.MajliskDialog(name, { daq = false }, onBack = { daq = false }) {
                Note(drawNote(v.kind, v.optTeams))
                people.forEach { (u, name) ->
                    com.majlisk.app.ui.SwitchRow(name, u in picked, { on -> picked = if (on) picked + u else picked - u })
                }
                PrimaryButton(name, { conn.send("daqWalad", "uids" to org.json.JSONArray(picked.toList())); daq = false }, enabled = picked.size >= drawMin(v.kind))
            }
        }
    }
    // الكنكان والشايب: حتى 7 مقاعد. تبدأ أربعة، والمالك يضيف مقعد مقعد (والكنكان فرق: فريقين بس)
    // فالصفحة ما تطول بمقاعد فاضية ما يحتاجها
    var extraSeats by remember { mutableStateOf(0) }
    var extraTeam by remember { mutableStateOf(false) }
    val thirdTeam = extraTeam || v.seats.getOrNull(2) != null || v.seats.getOrNull(5) != null
    val lastSeated = v.seats.indexOfLast { it != null }
    val konkanTeams = v.kind == "konkan" && v.optTeams
    val shownSingles = minOf(v.seats.size, maxOf(4 + extraSeats, lastSeated + 1))
    val groups = when {
        // الشطرنج: لاعبين بس (الأبيض والأسود)، بدون فرق
        v.seats.size == 2 -> listOf("المقاعد" to listOf(0, 1))
        // 99 كلاسيك: فرق من اثنين (ثلاث فرق) أو من ثلاثة (فريقين)
        // فرق الاثنين: فريقين، والثالث بزر «إضافة فريق» (أو لو أحد جالس فيه)
        (v.kind == "n99" || v.kind == "farkle") && n99Teams(v) == 1 && v.seats.size >= 6 -> listOf("الفريق الأول" to listOf(0, 3), "الفريق الثاني" to listOf(1, 4)) +
            (if (thirdTeam) listOf("الفريق الثالث" to listOf(2, 5)) else emptyList())
        // فردي: «المقاعد» بالترتيب، وفرق: الفريقين
        v.seats.size <= 4 && !teamsMode(v) -> listOf("المقاعد" to (0 until v.seats.size).toList())
        v.seats.size <= 4 -> listOf("الفريق الأول" to listOf(0, 2), "الفريق الثاني" to listOf(1, 3))
        v.optControls.any { it.key == "teams" && it.value == 1 } -> listOf("الفريق الأول" to listOf(0, 2), "الفريق الثاني" to listOf(1, 3))
        konkanTeams -> buildList {
            add("الفريق الأول" to listOf(0, 2)); add("الفريق الثاني" to listOf(1, 3))
            // أحد جالس برا الفرق (من قبل ما تتغير للفرق): يبان عشان المالك يغيّره
            val outside = (4 until v.seats.size).filter { v.seats[it] != null }
            if (outside.isNotEmpty()) add("مقاعد خارج الفرق" to outside)
        }
        else -> listOf("المقاعد" to (0 until shownSingles).toList())
    }
    groups.forEach { (title, seats) ->
        // «المقاعد» مكتوبة فوق مرة وحدة، فما نكررها
        if (title != "المقاعد") Text(title, color = Palette.goldSoft)
        seats.forEach { i ->
            ItemRow {
                // مكان الصورة محجوز (المقعد الفاضي مكانها فاضي) والاسم سطر واحد: لما يجلس أحد أو يقوم ما يتحرك شي
                v.seats.getOrNull(i)?.let { com.majlisk.app.ui.Avatar(v.seatUids.getOrNull(i), it.username, 32.dp) } ?: Box(Modifier.size(32.dp))
                // الضغط على اسم اللاعب (شخص): يفتح ملفه الشخصي
                val who = v.seats.getOrNull(i)?.takeIf { it.isBot != true }?.let { v.seatUids.getOrNull(i) }?.takeIf { it.isNotEmpty() }
                Text("${seatName(v, i)}: ${occupantLabel(v, i)}", color = Palette.text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).then(if (who != null && !conn.local) Modifier.clickable(onClickLabel = com.majlisk.app.i18n.tr("فتح ملفه")) { com.majlisk.app.ui.Players.show(who, v.seats.getOrNull(i)?.username) } else Modifier))
                if (isOwner) {
                    if (v.seats.getOrNull(i) == null) {
                        SmallButton("دعوة صديق", { panel = SeatPanel.Invite(i) }, enabled = !conn.local, description = "دعوة صديق للمقعد ${i + 1}${if (conn.local) "، ${com.majlisk.app.ui.NEEDS_NET}" else ""}")
                        SmallButton("إضافة لاعب", { panel = SeatPanel.Add(i) }, description = "إضافة لاعب: ${seatName(v, i)}")
                    } else {
                        SmallButton("تغيير", { panel = SeatPanel.Change(i) }, description = "تغيير ${seatName(v, i)}")
                    }
                }
            }
        }
    }
    // للمالك بس: فردي «إضافة مقعد» لين آخر مقعد، وفرق الاثنين في 99 «إضافة فريق» (الألعاب اللي فيها أكثر من فريقين)
    if (isOwner && (v.kind == "n99" || v.kind == "farkle") && n99Teams(v) == 1 && v.seats.size >= 6 && !thirdTeam)
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) { SmallButton("إضافة فريق", { extraTeam = true }, description = "إضافة فريق، الفريق الثالث") }
    if (isOwner && v.seats.size > 4 && groups.size == 1 && groups[0].first == "المقاعد") {
        if (shownSingles < v.seats.size) {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) { SmallButton("إضافة مقعد", { extraSeats = shownSingles - 3 }, description = "إضافة مقعد ${shownSingles + 1}") }
        }
    }
    // سطر المشاهدين محجوز دائماً (سطر واحد، وقارئ الشاشة يقرأه كامل): لما يدخل أو يطلع مشاهد ما تنزل الأزرار تحته
    Text(
        "المشاهدون: " + (if (v.spectators.isEmpty()) "لا أحد" else v.spectators.joinToString("، ") { if (it.uid == uid) "${it.username} (أنت)" else it.username }),
        color = Palette.textDim, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
    val seated = v.seats.count { it != null }
    // «بدء المباراة» يفتح نافذة إعدادات المباراة: فيها وقت كل دور (قائمة منسدلة) وأي إعدادات تنضاف بعدين، ثم «ابدأ»
    if (isOwner) {
        var setup by remember { mutableStateOf(false) }
        PrimaryButton("بدء المباراة", { setup = true }, enabled = seated in v.startCounts)
        if (setup) StartMatchDialog(v, conn) { setup = false }
    } else Body("بانتظار مالك الطاولة لبدء المباراة")

    // كل الموجودين الذين يمكن وضعهم في مقعد: الجالسون في مقاعد أخرى والمشاهدون
    fun candidates(seat: Int): List<Pair<String, String>> =
        v.seats.indices.filter { it != seat && v.seats.getOrNull(it) != null }.map { v.seatUids.getOrElse(it) { "" } to "${occupantLabel(v, it)} — من المقعد ${it + 1}" } +
            v.spectators.map { it.uid to "${it.username}${if (it.uid == uid) " (أنت)" else ""} — مشاهد" }

    when (val p = panel) {
        is SeatPanel.Invite -> InviteFriendsDialog(v.id, seat = p.seat, title = "دعوة صديق للمقعد ${p.seat + 1}") { panel = null }
        is SeatPanel.Add -> MajliskDialog("إضافة لاعب في المقعد ${p.seat + 1}", { panel = null }, onBack = { panel = null }) {
            val list = candidates(p.seat).filter { it.first.isNotEmpty() }
            list.forEach { (u, label) -> SecondaryButton(label, { conn.send("replace", "seat" to p.seat, "uid" to u); panel = null }, fill = true) }
            if (list.isEmpty()) Body("لا يوجد أحد آخر في الطاولة.")
            PrimaryButton(if (conn.local) "إضافة روبوت" else com.majlisk.app.data.priced("إضافة روبوت", 1), { conn.send("addBot", "seat" to p.seat); panel = null }, description = if (conn.local) "إضافة روبوت" else com.majlisk.app.data.pricedSpoken("إضافة روبوت"))
        }
        is SeatPanel.Change -> MajliskDialog("${seatName(v, p.seat)}: ${occupantLabel(v, p.seat)}", { panel = null }, onBack = { panel = null }) {
            val list = candidates(p.seat).filter { it.first.isNotEmpty() }
            list.forEach { (u, label) -> SecondaryButton(label, { conn.send("replace", "seat" to p.seat, "uid" to u); panel = null }, fill = true) }
            if (list.isEmpty()) Body("لا يوجد أحد آخر في الطاولة.")
            val seatInfo = v.seats.getOrNull(p.seat)
            if (seatInfo?.isBot != true)
                PrimaryButton(if (conn.local) "روبوت مكانه" else com.majlisk.app.data.priced("روبوت مكانه", 1), { conn.send("replace", "seat" to p.seat, "uid" to "bot"); panel = null }, description = if (conn.local) "روبوت مكانه" else com.majlisk.app.data.pricedSpoken("روبوت مكانه"))
            DangerButton(
                when { seatInfo?.isBot == true -> "إزالة الروبوت"; p.seat == v.mySeat -> "أخلِ مقعدي وأصبح مشاهداً"; else -> "إخلاء المقعد (يصبح مشاهداً)" },
                { conn.send("vacate", "seat" to p.seat); panel = null },
            )
        }
        null -> Unit
    }
}

/** قائمة الأصدقاء مع حالة الاتصال (تُحدَّث كل 10 ثوانٍ) وزر دعوة للمتصلين */
@Composable
fun InviteFriendsDialog(tableId: String, seat: Int?, title: String, onClose: () -> Unit) {
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var busy by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            friends = runCatching { Social.listFriends().friends }.getOrDefault(friends ?: emptyList())
            delay(10_000)
        }
    }
    MajliskDialog(title, onClose, onBack = onClose) {
        // الأصدقاء اللي موجودين في نفس الطاولة (جالسين أو يتفرجون) ما يطلعون في الدعوة
        val outside = friends?.filter { it.tableId != tableId }
        if (friends == null) Body("جارٍ التحميل…")
        else if (friends!!.isEmpty()) Body("لا يوجد أصدقاء بعد. أضفهم من شاشة الأصدقاء، أو أضف روبوتاً.")
        else if (outside!!.isEmpty()) Body("كل أصدقائك موجودين في الطاولة.")
        outside?.sortedByDescending { it.online }?.forEach { f ->
            ItemRow {
                Text("${f.username}، ${if (f.online) "متصل" else "غير متصل"}", color = Palette.text, modifier = Modifier.weight(1f))
                // غير المتصل تصله الدعوة إشعار على جواله
                SmallButton("دعوة", {
                    busy = f.uid
                    scope.launch {
                        runCatching { Social.inviteFriend(tableId, f.uid, seat) }
                            .onSuccess {
                                // الخادم يعلن للكل «فلان أرسل دعوة إلى فلان» (وتنكتب في الدردشة)، فما نكررها هنا
                                if (seat != null) onClose()
                            }
                            .onFailure { Announcer.announce(Social.error(it)) }
                        busy = ""
                    }
                }, enabled = busy != f.uid, description = "دعوة ${f.username}")
            }
        }
    }
}

/**
 * إعدادات المباراة قبل ما تبدأ: وقت كل دور (قائمة منسدلة)، وخيارات الباقة الاحترافية في البلوت.
 * نفس النافذة من «بدء المباراة» في صفحة المقاعد، ومن «مباراة جديدة» بعد ما تخلص المباراة
 */
@Composable
fun StartMatchDialog(v: TableView, conn: TableConnection, onDismiss: () -> Unit) {
    val seated = v.seats.count { it != null }
    var limit by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf(false) }
    // الشطرنج: ساعة لكل لاعب بدل مؤقت الدور (يبقى اختيار المباراة اللي قبلها)
    val chess = v.kind == "chess"
    var mins by remember { mutableStateOf(v.chessMins) }
    val pro = com.majlisk.app.data.Session.profile.collectAsState().value?.isPro == true
    // خيارات المباراة اللي قبلها تبقى محددة (يقدر يغيرها)
    var manual by remember { mutableStateOf(v.manualProjects) }
    var qaid by remember { mutableStateOf(v.qaid) }
    var freeQaid by remember { mutableStateOf(v.freeQaid) }
    var pickProject by remember { mutableStateOf(v.pickProject) }
    var qaidSecs by remember { mutableStateOf(v.qaidSecs) }
    var secsOpen by remember { mutableStateOf(false) }
    var sawa by remember { mutableStateOf(true) }
    var autoLast by remember { mutableStateOf(true) }
    // التريكس فرق: كشف أوراق ٢ في عقد التركس (يبقى اختيار المباراة اللي قبلها)
    var twos by remember { mutableStateOf(v.optTwos) }
    // مفاتيح اللعبة (المضاعفات في السكوبا الإسبانية، ثلاث فاركل): هنا مع المؤقت بدل صفحة المقاعد
    val toggles = v.optControls.filter { it.kind == "toggle" }
    val tog = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>().apply { toggles.forEach { put(it.key, it.value == 1) } } }
    // أرقام إعدادات المباراة (أقل حفظ في فاركل): قائمة، و٠ = بدون
    val startNums = v.optControls.filter { it.kind == "number" && it.at == "start" }
    val nums = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { startNums.forEach { put(it.key, it.value) } } }
    var numOpen by remember { mutableStateOf<String?>(null) }
    MajliskDialog("إعدادات المباراة", onDismiss, onBack = onDismiss) {
        if (chess) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
            SecondaryButton("ساعة الشطرنج: ${chessMinsLabel(mins)} ▾", { open = true }, fill = true, description = "ساعة الشطرنج، ${chessMinsLabel(mins)}، قائمة")
            androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Palette.green800) {
                CHESS_MINS.forEach { m ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (m == mins) "✓ ${chessMinsLabel(m)}" else chessMinsLabel(m), color = Palette.text, fontSize = 17.sp) },
                        onClick = { mins = m; open = false },
                    )
                }
            }
        }
        if (chess) Note("كل لاعب له نفس الوقت، وساعته تمشي بس وقت دوره. اللي يخلص وقته يخسر، إلا لو خصمه ما معه إلا الملك فتصير تعادل.")
        else androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
            SecondaryButton("وقت كل دور: ${turnLimitLabel(limit)} ▾", { open = true }, fill = true, description = "وقت كل دور، ${turnLimitLabel(limit)}، قائمة")
            androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Palette.green800) {
                TURN_LIMITS.forEach { s ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (s == limit) "✓ ${turnLimitLabel(s)}" else turnLimitLabel(s), color = Palette.text, fontSize = 17.sp) },
                        onClick = { limit = s; open = false },
                    )
                }
            }
        }
        if (!chess) Note("لو خلص وقت اللاعب، الروبوت يلعب عنه أفضل حركة.")
        toggles.forEach { oc ->
            com.majlisk.app.ui.SwitchRow(oc.label, tog[oc.key] == true, { tog[oc.key] = it }, description = optToggleHelp(oc.key))
        }
        startNums.forEach { oc ->
            val cur = nums[oc.key] ?: oc.value
            val label = { n: Int -> if (n == 0) "بدون" else "$n" }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
                SecondaryButton("${oc.label}: ${label(cur)} ▾", { numOpen = oc.key }, fill = true, description = "${oc.label}، ${label(cur)}، قائمة")
                androidx.compose.material3.DropdownMenu(numOpen == oc.key, { numOpen = null }, containerColor = Palette.green800) {
                    (oc.min..oc.max step maxOf(1, oc.step)).forEach { n ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(if (n == cur) "✓ ${label(n)}" else label(n), color = Palette.text, fontSize = 17.sp) },
                            onClick = { nums[oc.key] = n; numOpen = null },
                        )
                    }
                }
            }
            optToggleHelp(oc.key)?.let { Note(it) }
        }
        if (v.kind == "trix" && v.optTeams)
            com.majlisk.app.ui.SwitchRow("كشف الثنينات", twos, { twos = it }, description = "في عقد التركس تنكشف أوراق ٢ للكل طول العقد")
        if (v.kind == "baloot") {
            if (pro) {
                com.majlisk.app.ui.SwitchRow("إعلان المشاريع يدوي", manual, { manual = it; if (!it) pickProject = false }, description = "كل لاعب يعلن مشروعه بنفسه قبل ورقته الأولى")
                com.majlisk.app.ui.SwitchRow("القيد والقطع", qaid, { qaid = it }, description = "اللعب حر، واللي يغلط يتسجّل عليه بزر تسجيلة")
                if (qaid) com.majlisk.app.ui.SwitchRow("قيد حر، تحديد الأوراق يدوي", freeQaid, { freeQaid = it }, description = "المسجّل يشوف الأكلات والأوراق الباقية، ويحدد نوع الغلط والورقة اللي تثبته قبل ما يخلص الوقت. لو اختار غلط تنحسب عليه")
                if (qaid && freeQaid) androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
                    SecondaryButton("مؤقت التسجيل: ${turnLimitLabel(qaidSecs)} ▾", { secsOpen = true }, fill = true, description = "مؤقت التسجيل، ${turnLimitLabel(qaidSecs)}، قائمة")
                    androidx.compose.material3.DropdownMenu(secsOpen, { secsOpen = false }, containerColor = Palette.green800) {
                        QAID_SECS.forEach { s ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (s == qaidSecs) "✓ ${turnLimitLabel(s)}" else turnLimitLabel(s), color = Palette.text, fontSize = 17.sp) },
                                onClick = { qaidSecs = s; secsOpen = false },
                            )
                        }
                    }
                }
                if (qaid && freeQaid) com.majlisk.app.ui.SwitchRow("تحديد المشروع يدوي", pickProject, { pickProject = it; if (it) manual = true }, description = "اللاعب يحدد أوراق مشروعه بنفسه وقت الفرش، والناقص أو الغلط ينمسك بتسجيلة «مشروع غلط». يشغّل معه إعلان المشاريع يدوي")
                com.majlisk.app.ui.SwitchRow("زر سوا", sawa, { sawa = it }, description = "زر سوا يطلع للكل، ولو توقفه ما يطلع لأحد في هالمباراة")
                com.majlisk.app.ui.SwitchRow("السحب التلقائي للورقة الأخيرة", autoLast, { autoLast = it }, description = "في آخر أكلة تنزل ورقة كل لاعب لحالها، ولو توقفه كل واحد يلعب ورقته الأخيرة بنفسه")
                Note("🔒 هذي الخيارات تتفعل بس لو كل اللاعبين مشتركين في الباقة، وتنضبط قبل بداية المباراة بس. بعد ما تبدأ يتغير المؤقت فقط.")
            } else if (com.majlisk.app.data.Session.profile.collectAsState().value?.proAccess == true)
                Note("👑 إعلان المشاريع يدوي، والقيد والقطع، والقيد الحر، وتحديد المشروع يدوي، وتغيير المؤقت أثناء اللعب: للمشتركين في الباقة الاحترافية.")
        }
        PrimaryButton("ابدأ", { onDismiss()
            toggles.forEach { oc -> val on = tog[oc.key] == true; if (on != (oc.value == 1)) conn.send("setOptions", "key" to oc.key, "value" to (if (on) 1 else 0)) }
            startNums.forEach { oc -> val n = nums[oc.key] ?: oc.value; if (n != oc.value) conn.send("setOptions", "key" to oc.key, "value" to n) }
            conn.send("start", "turnLimit" to (if (chess) 0 else limit), "chessClock" to (if (chess) mins else 0), "manualProjects" to (pro && manual), "qaid" to (pro && qaid), "freeQaid" to (pro && qaid && freeQaid), "pickProject" to (pro && qaid && freeQaid && pickProject), "qaidSecs" to qaidSecs, "sawa" to (!pro || sawa), "autoLast" to (!pro || autoLast), "twos" to twos) }, enabled = seated in v.startCounts)
    }
}

/** شرح مفاتيح اللعبة في إعدادات المباراة (لقارئ الشاشة) */
fun optToggleHelp(key: String): String? = when (key) {
    "doubles" -> "أكثر من 30 ورقة والباقين أقل من 10 نقطتين، والديمن كله نقطتين، والسبعات الأربع 3 نقاط"
    "three" -> "اللي يطلع له فاركل ثلاث أدوار ورا بعض ينقص من مجموعه 1000"
    "minBank" -> "بعد أول دخول، كل حفظ لازم يكون على الأقل هالرقم. بدون: ما فيه حد"
    else -> null
}

/** زر «مباراة جديدة» بعد ما تخلص المباراة (لكل الألعاب): يفتح نفس نافذة إعدادات المباراة قبل البداية */
@Composable
fun NewMatchButton(label: String, v: TableView, conn: TableConnection) {
    var setup by remember { mutableStateOf(false) }
    PrimaryButton(label, { setup = true })
    if (setup) StartMatchDialog(v, conn) { setup = false }
}

/** الألعاب اللي فيها «دق ولد» (البلوت) أو «قرعة» (التركس والطرنيب والدومينو) */
private val DRAW_KINDS = setOf("baloot", "trix", "tarneeb", "domino", "konkan")
private fun drawName(kind: String) = if (kind == "baloot") "دق ولد" else "قرعة"
private fun drawMin(kind: String) = if (kind == "domino") 2 else 4
private fun drawNote(kind: String, teams: Boolean) = when {
    kind == "domino" -> "اختر اللاعبين (اثنين أو أكثر)، ويُختار منهم حتى أربعة عشوائياً ويتوزّعون على المقاعد."
    kind == "trix" && !teams -> "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على المقاعد."
    else -> "اختر اللاعبين (أربعة أو أكثر)، ويُختار منهم أربعة عشوائياً ويتوزّعون على الفريقين."
}

/** اسم المقعد: في الشطرنج «اللاعب الأول (الأبيض)» و«اللاعب الثاني (الأسود)»، وفي الباقي «المقعد ٣» */
fun seatName(v: TableView, i: Int): String =
    if (v.kind == "chess") (if (i == 0) "اللاعب الأول (الأبيض)" else "اللاعب الثاني (الأسود)")
    // فردي: «المقعد الأول، الثاني…»
    else if (!teamsMode(v)) "المقعد ${SEAT_ORDINALS.getOrElse(i) { "${i + 1}" }}"
    else "المقعد ${i + 1}"

private val SEAT_ORDINALS = listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع")

/** اللعبة فرق الحين (البلوت والطرنيب والجاكارو دايماً، والباقي حسب اختيار فردي/فرق) */
fun teamsMode(v: TableView): Boolean = when (v.kind) {
    "baloot", "tarneeb", "jackaroo" -> true
    "ludo", "domino", "trix", "konkan" -> v.optTeams
    else -> v.optControls.any { it.key == "teams" && it.value >= 1 }
}

/** 99 كلاسيك: 0 فردي، 1 فرق من اثنين، 2 فرق من ثلاثة */
fun n99Teams(v: TableView): Int = v.optControls.firstOrNull { it.key == "teams" }?.value ?: 0

/** اختيار من خيارين أو أكثر في شريط واحد بعرض محدد: المحدد ذهبي. للمالك يغيّر، والباقين يشوفون بس */
@Composable
fun Segmented(label: String, choices: List<String>, value: Int, isOwner: Boolean, modifier: Modifier = Modifier, send: (Int) -> Unit) {
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
        if (label.isNotEmpty()) Text(label, color = Palette.textDim, fontSize = 12.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().height(38.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .border(1.dp, Palette.gold.copy(alpha = 0.5f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
        ) {
            choices.forEachIndexed { i, name ->
                val on = i == value
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(if (on) Palette.gold else Palette.green700)
                        // المحدد ما ينقفل: الزر المقفول يقراه قارئ الشاشة «غير مفعّل» مع إنه هو المختار
                        .clickable(enabled = isOwner || on, role = androidx.compose.ui.semantics.Role.Button) { if (isOwner && !on) send(i) }
                        .clearAndSetSemantics {
                            contentDescription = tr("${if (label.isNotEmpty()) "$label: " else ""}$name${if (on) "، محدد" else ""}")
                            if (isOwner && !on) onClick { send(i); true }
                        },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Text(name, color = if (on) Palette.green900 else Palette.text, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

/** أداة خيار من الخادم: أزرار اختيار، أو رقم بزر حفظ، أو مفتاح */
@Composable
private fun OptControlView(oc: com.majlisk.app.model.OptControl, isOwner: Boolean, send: (Int) -> Unit) {
    when (oc.kind) {
        "choice" -> {
            Note(oc.label)
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                oc.choices.forEachIndexed { i, name ->
                    val on = i == oc.value
                    SmallButton(name, { if (isOwner && !on) send(i) }, primary = on, enabled = isOwner || on, description = "${oc.label}: $name${if (on) "، محدد" else ""}")
                }
            }
        }
        "toggle" -> {
            val on = oc.value == 1
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                SmallButton(if (on) "مفعّل" else "مطفي", { if (isOwner) send(if (on) 0 else 1) }, primary = on, enabled = isOwner, description = "${oc.label}، ${if (on) "مفعّل" else "مطفي"}")
                Note(oc.label)
            }
        }
        else -> if (isOwner) {
            var text by remember(oc.key, oc.value) { mutableStateOf(oc.value.toString()) }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = text, onValueChange = { text = it.filter(Char::isDigit).take(6) },
                    label = { Text("${oc.label} (${oc.min} إلى ${oc.max})", maxLines = 1) }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(0.5f),
                )
                SmallButton("حفظ", { text.toIntOrNull()?.let(send) }, primary = true, description = "حفظ ${oc.label}")
            }
        } else Note("${oc.label}: ${oc.value}")
    }
}
