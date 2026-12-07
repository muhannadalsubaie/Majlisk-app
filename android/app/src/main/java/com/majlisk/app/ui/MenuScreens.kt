package com.majlisk.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Ads
import com.majlisk.app.data.Profile
import com.majlisk.app.data.TableRow
import com.majlisk.app.data.Tables
import com.majlisk.app.data.gameTitle
import kotlinx.coroutines.launch

@Composable
fun CoinsBadge(profile: Profile?) {
    val text = when {
        profile?.unlimited == true -> "🪙 ∞"
        else -> "🪙 ${profile?.coins ?: "…"}"
    }
    val spoken = when {
        profile?.unlimited == true -> "رصيدك عملات لا محدودة، حساب المطوّر"
        profile?.coins == null -> "الرصيد غير متاح بعد"
        else -> "رصيدك ${profile?.coins} عملة"
    }
    Text(text, color = Palette.gold, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { contentDescription = com.majlisk.app.i18n.tr(spoken) })
}

@Composable
fun MainMenuScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit = {}) {
    var getCoins by remember { mutableStateOf(false) }
    Screen(scroll = false) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // صورتك الدائرية: شكل بس (الملف الشخصي من زره تحت)
            Box(Modifier.clearAndSetSemantics { }) {
                Avatar(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid, profile?.username.orEmpty(), 48.dp)
            }
            Column(Modifier.weight(1f)) {
                Title("مجلسك")
                if (!profile?.username.isNullOrEmpty()) Note("أهلاً ${profile?.username}")
                // عدد المتصلين في التطبيق كله (مباشر)، والضغط يوديك للطاولات
                OnlineLine(openTable) { navigate(Route.JoinTable) }
            }
            CoinsBadge(profile)
        }
        // شعار التطبيق في المنتصف، والقائمة في أسفل الشاشة.
        // الباقة الاحترافية: تاج ذهبي فوق الشعار وتحته «اشترك الآن» لغير المشترك بس (المشترك له واجهته الذهبية)، والضغط يفتح المزايا
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (profile?.proAccess == true && profile.isPro != true) CrownLogo(false) { navigate(Route.Pro) } else Logo(180)
        }
        PrimaryButton("إنشاء طاولة", { navigate(Route.CreateTable) })
        PrimaryButton("انضمام إلى طاولة", { navigate(Route.JoinTable) })
        SecondaryButton("الأصدقاء", { navigate(Route.Friends) }, fill = true)
        SecondaryButton("الحصول على عملات 🪙", { getCoins = true }, fill = true)
        SecondaryButton("حسابي", { navigate(Route.Profile) }, fill = true)
        SecondaryButton("الإعدادات", { navigate(Route.Settings) }, fill = true)
    }
    if (getCoins) {
        MajliskDialog("الحصول على عملات", { getCoins = false }) {
            PrimaryButton("شراء عملات", { getCoins = false; navigate(Route.Shop) })
            PrimaryButton("مشاهدة إعلان (+2 🪙)", { getCoins = false; Ads.watch() }, description = "مشاهدة إعلان للحصول على عملتين")
            SecondaryButton("إلغاء", { getCoins = false }, fill = true)
        }
    }
}

@Composable
fun CreateTableScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    // أولاً تختار اللعبة، ثم إعدادات الطاولة
    // من الواجهة الذهبية: اللعبة مختارة على طول
    var picked by remember { mutableStateOf<String?>(PendingGame.game.also { PendingGame.game = null }) }
    // الجاكارو: عادي أو كمبلكس — لودو: فردي أو فرق
    var variant by remember { mutableStateOf("classic") }
    var isPrivate by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // الرجوع من إعدادات اللعبة يرجعك لقائمة الألعاب أولاً، والرجوع منها للقائمة الرئيسية
    androidx.activity.compose.BackHandler(enabled = picked != null) { picked = null }
    if (picked == null) {
        Screen {
            TopBar("اختر اللعبة", onBack = { navigate(Route.Menu) })
            Spacer(Modifier.height(28.dp))
            GameTile("بلوت", com.majlisk.app.R.drawable.baloot_table) { picked = "baloot"; variant = "classic" }
            GameTile("دومينو", com.majlisk.app.R.drawable.domino_table) { picked = "domino"; variant = "classic" }
            GameTile("جاكارو", com.majlisk.app.R.drawable.jackaroo_table) { picked = "jackaroo"; variant = "classic" }
            GameTile("لودو", com.majlisk.app.R.drawable.ludo_table) { picked = "ludo"; variant = "classic" }
            // ألعاب الورق: نفس بطاقات الألعاب، وبدل الصورة مروحة أوراق
            CardsGameTile("طرنيب", CARD_FANS.getValue("tarneeb")) { picked = "tarneeb"; variant = "classic" }
            CardsGameTile("تريكس", CARD_FANS.getValue("trix")) { picked = "trix"; variant = "classic" }
            CardsGameTile("كنكان", CARD_FANS.getValue("konkan")) { picked = "konkan"; variant = "classic" }
            CardsGameTile("شايب", CARD_FANS.getValue("shayeb")) { picked = "shayeb"; variant = "classic" }
        }
        return
    }
    Screen {
        TopBar("طاولة ${gameTitle(picked!!, variant)}", onBack = { picked = null })
        // النسخة (عادي/كمبلكس، فردي/فرق) وهدف الدومينو تنختار من صفحة المقاعد داخل الطاولة، فما تطلع هنا
        val balance = if (profile?.unlimited == true) "لا محدود" else "${profile?.coins ?: "…"} عملة"
        // اسم الطاولة: للمشترك (عامة أو خاصة أو بكلمة مرور)، يظهر للناس بدل اسمك
        if (profile?.isPro == true) androidx.compose.material3.OutlinedTextField(
            value = title, onValueChange = { title = it.take(24) }, label = { Text("👑 اسم الطاولة (اختياري)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
        )
        SwitchRow("طاولة خاصة", isPrivate, { isPrivate = it })
        // الطاولة الثابتة بكلمة مرور: للمشترك في الباقة الاحترافية (ما تتقفل لو فضيت)
        if (profile?.isPro == true) {
            SwitchRow("👑 طاولة ثابتة بكلمة مرور", pinned, { pinned = it }, description = "ما تتقفل لو فضيت، وتدخلها بكلمة مرور")
            if (pinned) androidx.compose.material3.OutlinedTextField(
                // كلمة المرور: ٦ أرقام (لوحة أرقام بس)
                value = password, onValueChange = { password = it.filter(Char::isDigit).take(6) }, label = { Text("كلمة المرور (٦ أرقام)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
            )
        }
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        PrimaryButton("إنشاء الطاولة (2 🪙)", {
            busy = true; error = ""
            scope.launch {
                runCatching { Tables.create(isPrivate, picked!!, variant, if (pinned && profile?.isPro == true) password.trim() else null, title.trim().takeIf { it.isNotEmpty() && profile?.isPro == true }) }
                    .onSuccess { Announcer.announce("تم إنشاء الطاولة"); openTable(it) }
                    .onFailure { error = Tables.error(it, "تعذّر إنشاء الطاولة، حاول مرة أخرى"); Announcer.announce(error) }
                busy = false
            }
        }, enabled = !busy && (!pinned || password.length == 6))
    }
}

private val STATUS = mapOf("waiting" to "في الانتظار", "playing" to "قيد اللعب", "finished" to "في الانتظار")

@Composable
fun JoinTableScreen(navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    var rows by remember { mutableStateOf<List<TableRow>?>(null) }
    var busy by remember { mutableStateOf("") }
    // ضغطة مطولة على طاولة: قائمة الموجودين فيها
    var showing by remember { mutableStateOf<TableRow?>(null) }
    // طاولة ثابتة بكلمة مرور: نطلب الكلمة قبل الدخول
    var asking by remember { mutableStateOf<TableRow?>(null) }
    /** طاولة خاصة ضغطتها: نافذة فيها «طلب الانضمام»، وحالة الطلب مكتوبة تحت */
    var requesting by remember { mutableStateOf<TableRow?>(null) }
    var requestStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    /** يرسل طلب الانضمام لمالك الطاولة الخاصة وينتظر رده (قبول = تدخل على طول)، والحالة تنكتب في النافذة */
    fun sendJoinRequest(r: TableRow) {
        if (busy == r.id) return
        busy = r.id
        requestStatus = "جارٍ إرسال الطلب…"
        scope.launch {
            runCatching { askPrivateJoin(r.id, { id -> requesting = null; openTable(id) }) { requestStatus = it } }
                .onFailure { val t = Tables.error(it, "تعذّر إرسال طلب الانضمام"); requestStatus = t; Announcer.announce(t) }
            busy = ""
        }
    }
    var pass by remember { mutableStateOf("") }
    var passError by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        // ترتيب ثابت (الطاولة لا تتحرك من مكانها كل حركة لعب، والجديدة تظهر فوق)، ولا نحدّث القائمة إلا إذا تغيّر ما يُقرأ،
        // حتى لا يعيد قارئ الشاشة قراءة الطاولة المحددة كل شوي
        // الطاولات الخاصة ما تظهر في القائمة (ولا من فيها)، وترجع تظهر أول ما تصير عامة
        val reg = Tables.listen { all ->
            // كل الطاولات تطلع، والخاصة مكتوب عليها «خاصة» (بدون عدد ولا أسماء الموجودين)
            val new = all
            val old = rows
            val pos = old.orEmpty().withIndex().associate { it.value.id to it.index }
            val sorted = new.sortedBy { pos[it.id] ?: -1 }
            if (old == null || sorted != old) rows = sorted
        }
        onDispose { reg.remove() }
    }
    Screen {
        TopBar("الطاولات النشطة", onBack = { navigate(Route.Menu) }, tabRoot = true)
        when {
            rows == null -> Text("جارٍ التحميل…", color = Palette.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            rows!!.isEmpty() -> Text("لا توجد طاولات الآن — أنشئ طاولة جديدة.", color = Palette.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        rows?.forEach { r -> androidx.compose.runtime.key(r.id) {
            val game = gameTitle(r.kind, r.variant)
            // الخاصة والمقفلة بكلمة مرور: اسم اللعبة وصاحبها وحالتها بس (بدون عدد ولا أسماء الموجودين)
            val closed = r.isPrivate || r.locked
            val tag = if (r.locked) "مقفلة بكلمة مرور" else "خاصة"
            val spoken = if (closed) "${r.label}، $game، $tag، ${STATUS[r.status].orEmpty()}${if (r.locked) "" else "، اضغط لطلب الانضمام"}"
                else "${r.label}، $game، عدد الموجودين ${r.people}، ${STATUS[r.status].orEmpty()}"
            TableRowCard(
                r, game, closed, tag,
                onOpen = {
                    if (r.locked) { asking = r; pass = ""; passError = "" }
                    // الخاصة: تنفتح نافذة فيها «طلب الانضمام»
                    else if (r.isPrivate) { requesting = r; if (busy != r.id) requestStatus = "" }
                    else {
                        busy = r.id
                        scope.launch {
                            runCatching { Tables.join(r.id) }
                                .onSuccess { openTable(r.id) }
                                .onFailure { Announcer.announce(Tables.error(it, "تعذّر الانضمام")) }
                            busy = ""
                        }
                    }
                },
                // قارئ الشاشة: «طلب الانضمام» إجراء على الطاولة الخاصة (يرسل على طول)
                modifier = if (r.isPrivate && !r.locked) Modifier.semantics {
                    customActions = listOf(com.majlisk.app.i18n.A11yAction("طلب الانضمام") { sendJoinRequest(r); true })
                } else Modifier,
                enabled = busy != r.id || r.isPrivate,
                spoken = spoken,
                onLongClick = if (closed) null else ({ showing = r }),
            )
        } }
    }
    requesting?.let { r ->
        MajliskDialog(r.label, { requesting = null }) {
            Body("${gameTitle(r.kind, r.variant)}، طاولة خاصة. ترسل طلب انضمام لمالكها، ولو وافق تدخل على طول.")
            PrimaryButton(if (busy == r.id) "بانتظار موافقة المالك…" else "طلب الانضمام", { sendJoinRequest(r) }, enabled = busy != r.id)
            // حالة الطلب للمبصر (أُرسل، رفض، انتهى…)
            if (requestStatus.isNotEmpty()) Text(requestStatus, color = if (busy == r.id) Palette.goldSoft else androidx.compose.ui.graphics.Color(0xFFFF6B6B),
                fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clearAndSetSemantics { })
            SecondaryButton("إغلاق", { requesting = null }, fill = true)
        }
    }
    asking?.let { r ->
        MajliskDialog("كلمة مرور ${r.label}", { asking = null }) {
            androidx.compose.material3.OutlinedTextField(
                value = pass, onValueChange = { pass = it.filter(Char::isDigit).take(6); passError = "" }, label = { Text("كلمة المرور (٦ أرقام)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
            )
            if (passError.isNotEmpty()) Text(passError, color = Palette.goldSoft)
            PrimaryButton("دخول", {
                busy = r.id
                scope.launch {
                    runCatching { Tables.join(r.id, pass.trim()) }
                        .onSuccess { asking = null; openTable(r.id) }
                        .onFailure { passError = Tables.error(it, "تعذّر الانضمام"); Announcer.announce(passError) }
                    busy = ""
                }
            }, enabled = pass.isNotBlank() && busy.isEmpty())
            SecondaryButton("إلغاء", { asking = null }, fill = true)
        }
    }
    showing?.let { r ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showing = null },
            confirmButton = { androidx.compose.material3.TextButton({ showing = null }) { Text("تم") } },
            title = { Text("الموجودين في ${r.label}") },
            text = { Text(r.membersText) },
        )
    }
}

/** صورة اللعبة المصغّرة (نفس صور إنشاء الطاولة): صورة الطاولة، أو مروحة الأوراق */
@Composable
fun GameThumb(kind: String, size: androidx.compose.ui.unit.Dp) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(size * 0.24f)
    val image = when (kind) {
        "domino" -> com.majlisk.app.R.drawable.domino_table
        "jackaroo" -> com.majlisk.app.R.drawable.jackaroo_table
        "ludo" -> com.majlisk.app.R.drawable.ludo_table
        "baloot" -> com.majlisk.app.R.drawable.baloot_table
        else -> null
    }
    Box(
        Modifier.size(size).shadow(6.dp, shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFE2C45E), Palette.gold, Color(0xFFAE8E2D))), shape)
            .clip(shape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        val fan = CARD_FANS[kind]
        if (fan != null) CardFan(fan, Modifier.size(size * 0.9f, size * 0.7f), scale = size.value / 150f)
        else androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(image ?: com.majlisk.app.R.drawable.baloot_table), contentDescription = null,
            modifier = Modifier.size(size * 0.86f), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}

/** طاولة في قائمة الطاولات النشطة: صورة اللعبة، والاسم، واللعبة والحالة والعدد، وزر حسب نوعها */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TableRowCard(r: com.majlisk.app.data.TableRow, game: String, closed: Boolean, tag: String, onOpen: () -> Unit, modifier: Modifier, enabled: Boolean, spoken: String, onLongClick: (() -> Unit)?) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    val waiting = r.status != "playing"
    val action = when {
        r.locked -> "دخول"
        r.isPrivate -> "طلب"
        waiting -> "انضمام"
        else -> "دخول"
    }
    Row(
        modifier.fillMaxWidth().background(Palette.green800, shape).border(1.dp, Palette.gold.copy(alpha = 0.18f), shape).clip(shape)
            .combinedClickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen, onLongClick = onLongClick, onLongClickLabel = onLongClick?.let { "عرض الموجودين" })
            .describe(spoken)
            .then(if (onLongClick != null) Modifier.semantics {
                customActions = listOf(com.majlisk.app.i18n.A11yAction("عرض الموجودين") { onLongClick(); true })
            } else Modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GameThumb(r.kind, 64.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text("${if (r.locked) "👑🔑 " else if (r.isPrivate) "🔒 " else ""}${r.label}", color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text(if (closed) "$game · $tag" else game, color = Palette.textDim, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val c = if (waiting) Color(0xFF86E39A) else Color(0xFFF2B65A)
                Text(STATUS[r.status].orEmpty(), color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.background(c.copy(alpha = 0.16f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                if (!closed) Text("👤 ${r.people}", color = Palette.textDim, fontSize = 12.sp, maxLines = 1)
            }
        }
        val primary = !closed && waiting
        Text(action, color = if (primary) Palette.green900 else Palette.goldSoft, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { }
                .then(if (primary) Modifier.background(Palette.gold, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    else Modifier.border(1.dp, Palette.gold, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                .padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

/** مربع لعبة عريض: اسمها على اليمين وصورتها على اليسار، ويُقرأ زراً واحداً باسم اللعبة */
@Composable
fun CardsGameTile(name: String, cards: List<Pair<String, String>>, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().height(150.dp)
            .shadow(10.dp, shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFE2C45E), Palette.gold, Color(0xFFAE8E2D))), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = Palette.green900, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics {})
        // مروحة ثلاث أوراق مكان صورة الطاولة
        CardFan(cards, Modifier.size(130.dp, 110.dp).clearAndSetSemantics {}, scale = 0.9f)
    }
}

/** مروحة ثلاث أوراق (أيقونة ألعاب الورق): نفس أوراق اللعب (البلوت) بالضبط، وتتبع شكل الورق المختار من المظهر، والحجم يتغير بـ scale */
@Composable
fun CardFan(cards: List<Pair<String, String>>, modifier: Modifier, scale: Float = 1f) {
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = Alignment.Center) {
        cards.forEachIndexed { i, (r, su) ->
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp * scale)
            val edge = com.majlisk.app.data.Look.edge
            androidx.compose.foundation.layout.Box(
                Modifier.graphicsLayer {
                    rotationZ = (i - 1) * 14f
                    translationX = (i - 1) * 24.dp.toPx() * scale
                    translationY = if (i == 1) -5.dp.toPx() * scale else 0f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.2f)
                }.size(52.dp * scale, 76.dp * scale).shadow(3.dp * scale, shape),
            ) {
                val face = Modifier.fillMaxSize().clip(shape).background(Color.White, shape)
                    .border(if (edge == Color(0xFFCFC9B8)) 0.5.dp else 2.dp * scale, edge, shape)
                if (r == "JK") com.majlisk.app.table.JokerFace(face)
                else com.majlisk.app.table.CardFace(com.majlisk.app.model.Card(su, r), face)
            }
        }
    }
}

/** أوراق مروحة كل لعبة ورق (نفسها في قائمة الألعاب العادية والذهبية) */
val CARD_FANS = mapOf(
    "tarneeb" to listOf("A" to "S", "K" to "H", "7" to "D"),
    "trix" to listOf("K" to "H", "Q" to "S", "J" to "D"),
    "konkan" to listOf("5" to "C", "6" to "C", "JK" to ""),
    "shayeb" to listOf("Q" to "D", "Q" to "C", "K" to "H"),
)

@Composable
fun GameTile(name: String, image: Int, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().height(150.dp)
            .shadow(10.dp, shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFE2C45E), Palette.gold, Color(0xFFAE8E2D))), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // النص مخفي عن قارئ الشاشة حتى لا يُقرأ الاسم مرتين
        Text(name, color = Palette.green900, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics {})
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(image), contentDescription = null, modifier = Modifier.height(128.dp))
    }
}

/** الشعار بتاج ذهبي فوقه وتحته «اشترك الآن»: يفتح الباقة الاحترافية */
@Composable
private fun CrownLogo(isPro: Boolean, onClick: () -> Unit) {
    val label = if (isPro) "باقتك الاحترافية" else "اشترك الآن"
    Column(
        Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(if (isPro) label else "$label، الباقة الاحترافية") },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Box(Modifier.padding(top = 44.dp)) { Logo(160) }
            Crown(Modifier.size(104.dp, 64.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = Palette.gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** تاج ذهبي مرسوم: خمس رؤوس عليها جواهر، وشريط بجوهرة حمراء في النص */
@Composable
private fun Crown(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        val gold = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFEBA8), Color(0xFFE2B93B), Color(0xFF9C7A1E)))
        val edge = Color(0xFF5A4410)
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.08f, h * 0.74f); lineTo(w * 0.03f, h * 0.22f); lineTo(w * 0.28f, h * 0.50f)
            lineTo(w * 0.5f, h * 0.08f); lineTo(w * 0.72f, h * 0.50f); lineTo(w * 0.97f, h * 0.22f); lineTo(w * 0.92f, h * 0.74f); close()
        }
        drawPath(body, gold)
        drawPath(body, edge, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        val band = androidx.compose.ui.geometry.Rect(w * 0.07f, h * 0.72f, w * 0.93f, h * 0.97f)
        drawRoundRect(gold, band.topLeft, band.size, androidx.compose.ui.geometry.CornerRadius(h * 0.06f))
        drawRoundRect(edge, band.topLeft, band.size, androidx.compose.ui.geometry.CornerRadius(h * 0.06f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        val tip = w * 0.055f
        listOf(0.03f to 0.22f, 0.5f to 0.08f, 0.97f to 0.22f).forEach { (x, y) ->
            drawCircle(Color(0xFFFFF4CC), tip, androidx.compose.ui.geometry.Offset(w * x, h * y))
            drawCircle(edge, tip, androidx.compose.ui.geometry.Offset(w * x, h * y), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
        }
        drawCircle(Color(0xFFC0182B), h * 0.08f, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.845f))
        drawCircle(Color(0xFF1E6FC0), h * 0.055f, androidx.compose.ui.geometry.Offset(w * 0.27f, h * 0.845f))
        drawCircle(Color(0xFF1E6FC0), h * 0.055f, androidx.compose.ui.geometry.Offset(w * 0.73f, h * 0.845f))
    }
}
