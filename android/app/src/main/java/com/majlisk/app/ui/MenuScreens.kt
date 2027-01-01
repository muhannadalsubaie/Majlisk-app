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
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Ads
import com.majlisk.app.data.Profile
import com.majlisk.app.data.TableRow
import com.majlisk.app.data.Tables
import com.majlisk.app.data.gameTitle
import com.majlisk.app.data.GAME_NAMES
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

/** العملات تحت اسمك: الرصيد، والضغط يفتح «الحصول على عملات» */
@Composable
private fun CoinsPill(profile: Profile?, onClick: () -> Unit) {
    val text = if (profile?.unlimited == true) "🪙 ∞" else "🪙 ${profile?.coins ?: "…"}  ＋"
    val spoken = when {
        profile?.unlimited == true -> "رصيدك عملات لا محدودة، حساب المطوّر"
        profile?.coins == null -> "الرصيد غير متاح بعد"
        else -> "رصيدك ${profile.coins} عملة، الحصول على عملات"
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
    Text(text, color = Palette.goldSoft, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
        modifier = Modifier.raised3d(Raised.dark, Raised.darkEdge, shape, 3.dp).clip(shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).describe(spoken)
            .padding(horizontal = 12.dp, vertical = 4.dp))
}

/** الجوال القصير: نصغّر الأزرار والمسافات شوي عشان كل شي يبان بدون تمرير */
@Composable
fun shortScreen() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700

/** زر «اللعب السريع» الذهبي في الرئيسية */
@Composable
fun QuickButton(onClick: () -> Unit) {
    val on by com.majlisk.app.data.Features.quick.collectAsState()
    if (on) Big3D("⚡ اللعب السريع", Raised.gold, Raised.goldEdge, Palette.green900, 20, onClick = onClick)
}

/** زر عريض بارز (إنشاء طاولة / انضمام) */
@Composable
private fun Big3D(text: String, face: androidx.compose.ui.graphics.Brush, edge: Color, fg: Color, size: Int, needsNet: Boolean = false, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxWidth().alpha(if (needsNet) 0.45f else 1f).raised3d(face, edge, shape, 7.dp).clip(shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = netClick(needsNet, onClick))
            .describe(text.dropWhile { !it.isLetter() } + if (needsNet) "، $NEEDS_NET" else "")
            .heightIn(min = if (shortScreen()) 46.dp else 60.dp).padding(horizontal = 16.dp, vertical = if (shortScreen()) 4.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = fg, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            if (needsNet) NeedsNetLabel(fg)
        }
    }
}

/** مربع صغير بارز: أيقونة واسم، ورقم دائري فوقه (badge) */
@Composable
private fun Tile3D(icon: String, label: String, modifier: Modifier, badge: Int = 0, spoken: String = label, needsNet: Boolean = false, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    Box(modifier.alpha(if (needsNet) 0.45f else 1f)) {
        Column(
            Modifier.fillMaxWidth().raised3d(Raised.dark, Raised.darkEdge, shape, 5.dp).clip(shape)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = netClick(needsNet, onClick)).describe(spoken + if (needsNet) "، $NEEDS_NET" else "")
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(icon, fontSize = 24.sp)
            Text(label, color = Palette.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (needsNet) NeedsNetLabel()
        }
        if (badge > 0) Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.TopStart).offset(x = (-4).dp, y = (-6).dp).clearAndSetSemantics { }
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF5BE07C), Color(0xFF2A9C48))), androidx.compose.foundation.shape.CircleShape)
                .border(2.dp, Palette.green900, androidx.compose.foundation.shape.CircleShape)
                .widthIn(min = 22.dp).heightIn(min = 22.dp).padding(horizontal = 5.dp, vertical = 2.dp))
    }
}

/** شريط الباقة الاحترافية */
@Composable
private fun ProBanner(onClick: () -> Unit) {
    // الاشتراك يحتاج نت (الشراء من المتجر)
    if (isOffline()) return
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().raised3d(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF26323F), Color(0xFF0B0F14))), Color.Black, shape, 5.dp)
            .border(1.dp, Palette.gold, shape).clip(shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).describe("الباقة الاحترافية، اشترك")
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("👑 الباقة الاحترافية", color = Palette.goldSoft, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        Text("اشترك", color = Color(0xFF2A1D02), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.raised3d(Raised.gold, Raised.goldEdge, androidx.compose.foundation.shape.RoundedCornerShape(10.dp), 3.dp).padding(horizontal = 14.dp, vertical = 5.dp))
    }
}

/** طاولة بيضاوية مائلة (خشب وقماش أخضر) والشعار عليها */
@Composable
private fun FeltLogo() {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // يصغر في الجوال القصير
        // ما يكفي للطاولة: الشعار لحاله
        if (maxHeight < 110.dp) { if (maxHeight > 30.dp) Logo(minOf(maxHeight, 84.dp).value.toInt()); return@BoxWithConstraints }
        val w = minOf(maxWidth, 340.dp, (maxHeight - 40.dp) * 1.6f)
        val h = w * 0.5f
        Box(Modifier.size(w, h + 30.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val tw = size.width; val th = h.toPx(); val depth = 26.dp.toPx(); val top = size.height - th - depth
                // ظل تحت الطاولة
                drawOval(Color.Black.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(tw * 0.04f, top + depth + 8.dp.toPx()), androidx.compose.ui.geometry.Size(tw * 0.92f, th))
                // جنب الطاولة (الخشب)
                drawOval(Color(0xFF3D250D), androidx.compose.ui.geometry.Offset(0f, top + depth), androidx.compose.ui.geometry.Size(tw, th))
                drawRect(Color(0xFF3D250D), androidx.compose.ui.geometry.Offset(0f, top + th / 2), androidx.compose.ui.geometry.Size(tw, depth))
                // سطح الخشب، والخط الذهبي، والقماش
                drawOval(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF9A6A30), Color(0xFF6B4520)), top, top + th), androidx.compose.ui.geometry.Offset(0f, top), androidx.compose.ui.geometry.Size(tw, th))
                val r = 14.dp.toPx()
                drawOval(Color(0xFFC99A45), androidx.compose.ui.geometry.Offset(r - 2, top + r * 0.55f - 2), androidx.compose.ui.geometry.Size(tw - 2 * r + 4, th - r * 1.1f + 4))
                drawOval(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF36A070), Color(0xFF176043), Color(0xFF0F4430)), androidx.compose.ui.geometry.Offset(tw / 2, top + th * 0.45f), tw * 0.5f),
                    androidx.compose.ui.geometry.Offset(r, top + r * 0.55f), androidx.compose.ui.geometry.Size(tw - 2 * r, th - r * 1.1f))
            }
            Box(Modifier.offset(y = (-18).dp * (w / 340.dp))) { Logo((110 * (w / 340.dp)).toInt()) }
        }
    }
}

@Composable
fun MainMenuScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit = {}) {
    var getCoins by remember { mutableStateOf(false) }
    val friendsOnline by com.majlisk.app.data.Hub.friendsOnline.collectAsState()
    val off = isOffline()
    Screen(scroll = false) {
        // فوق: صورتك واسمك وتحتهم العملات، وعلى الطرف الثاني عدد المتصلين في التطبيق كله
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.clearAndSetSemantics { }) {
                Avatar(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid, profile?.username.orEmpty(), 52.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(profile?.username?.ifEmpty { null } ?: "مجلسك", color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                CoinsPill(profile, netClick(off) { getCoins = true })
            }
            if (!off) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OnlinePill(openTable)
                // المتصدرين: أطول فوز متتالي في الشهر لكل لعبة
                LeadersButton()
                // التنبيهات: تحت المتصدرين
                NotesBell()
            }
        }
        if (!off) HomeChampions()
        // طاولة خشب وقماش أخضر والشعار عليها (شكل بس)
        Box(Modifier.fillMaxWidth().weight(1f).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { FeltLogo() }
        QuickButton { PendingGame.quick = true; navigate(Route.CreateTable) }
        Big3D("➕ إنشاء طاولة", Raised.gold, Raised.goldEdge, Palette.green900, 20) { navigate(Route.CreateTable) }
        Big3D("🎴 انضمام إلى طاولة", Raised.green, Raised.greenEdge, Palette.text, 18, needsNet = off) { navigate(Route.JoinTable) }
        Big3D("🏆 البطولات", Raised.green, Raised.greenEdge, Palette.text, 18, needsNet = off) { navigate(Route.Tours) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val n = friendsOnline ?: 0
            Tile3D("👥", "الأصدقاء", Modifier.weight(1f), badge = n,
                spoken = if (n > 0) "الأصدقاء، ${com.majlisk.app.ui.onlineFriendsText(n)}" else "الأصدقاء", needsNet = off) { navigate(Route.Friends) }
            Tile3D("🪙", "عملات", Modifier.weight(1f), spoken = "الحصول على عملات", needsNet = off) { getCoins = true }
            Tile3D("👤", "حسابي", Modifier.weight(1f)) { navigate(Route.Profile) }
            Tile3D("⚙️", "الإعدادات", Modifier.weight(1f)) { navigate(Route.Settings) }
        }
        // الباقة الاحترافية لغير المشترك (اللي تظهر له)
        if (profile?.proAccess == true && profile.isPro != true) ProBanner { navigate(Route.Pro) }
    }
    if (getCoins) {
        MajliskDialog("الحصول على عملات", { getCoins = false }, onBack = { getCoins = false }) {
            PrimaryButton("شراء عملات", { getCoins = false; navigate(Route.Shop) })
            PrimaryButton("مشاهدة إعلان (+2 🪙)", { getCoins = false; Ads.watch() }, description = "مشاهدة إعلان للحصول على عملتين")
        }
    }
}

@Composable
fun CreateTableScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    // أولاً تختار اللعبة، ثم إعدادات الطاولة
    // من الواجهة الذهبية: اللعبة مختارة على طول
    // جاي من الواجهة الذهبية (المشترك): الرجوع يرجعه لها، مو لقائمة «اختر اللعبة»
    val fromHome = remember { PendingGame.game != null }
    var picked by remember { mutableStateOf<String?>(PendingGame.game.also { PendingGame.game = null }) }
    val backFromSetup = { if (fromHome) navigate(Route.Menu) else picked = null }
    // الجاكارو: عادي أو كمبلكس — لودو: فردي أو فرق
    var variant by remember { mutableStateOf("classic") }
    var isPrivate by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // اللعب السريع: تختار اللعبة وتدخل على طول
    val quick = remember { PendingGame.quick.also { PendingGame.quick = false } }
    val pick = { k: String ->
        if (!quick) { picked = k; variant = "classic" }
        // بدون نت: على طول مع الروبوتات، بدون انتظار
        else if (!com.majlisk.app.data.Net.online.value) openTable(com.majlisk.app.data.LocalTable.quickId(k))
        else if (!busy) {
            busy = true; error = ""
            scope.launch {
                runCatching { Tables.quick(k) }.onSuccess { openTable(it) }
                    .onFailure { error = Tables.error(it, "تعذّر الدخول، حاول مرة أخرى"); Announcer.announce(error) }
                busy = false
            }
        }
    }

    // الرجوع من إعدادات اللعبة يرجعك لقائمة الألعاب أولاً، والرجوع منها للقائمة الرئيسية
    androidx.activity.compose.BackHandler(enabled = picked != null) { backFromSetup() }
    if (picked == null) {
        Screen {
            TopBar(if (quick) "⚡ اللعب السريع" else "اختر اللعبة", onBack = { navigate(Route.Menu) })
            if (quick) {
                val off = isOffline(); val offText = "بدون نت: اختر اللعبة وتبدأ على طول مع الروبوتات"
                Text(if (off) offText else com.majlisk.app.data.priced("اختر اللعبة وتدخل على طول", 1), color = Palette.textDim, fontSize = 14.sp,
                    modifier = Modifier.describe(if (off) offText else com.majlisk.app.data.pricedSpoken("اختر اللعبة وتدخل على طول")))
                // مكانها محجوز: الخطأ ما يحرك الألعاب
                Text(error.ifEmpty { if (busy) "جارٍ الدخول…" else " " }, color = Palette.goldSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
            } else Spacer(Modifier.height(28.dp))
            GameTile("بلوت", com.majlisk.app.R.drawable.baloot_table) { pick("baloot") }
            GameTile("دومينو", com.majlisk.app.R.drawable.domino_table) { pick("domino") }
            GameTile("جاكارو", com.majlisk.app.R.drawable.jackaroo_table) { pick("jackaroo") }
            GameTile("لودو", com.majlisk.app.R.drawable.ludo_table) { pick("ludo") }
            // ألعاب الورق: نفس بطاقات الألعاب، وبدل الصورة مروحة أوراق
            CardsGameTile("طرنيب", CARD_FANS.getValue("tarneeb")) { pick("tarneeb") }
            CardsGameTile("تريكس", CARD_FANS.getValue("trix")) { pick("trix") }
            CardsGameTile("كنكان", CARD_FANS.getValue("konkan")) { pick("konkan") }
            CardsGameTile("شايب\u200F", CARD_FANS.getValue("shayeb")) { pick("shayeb") }
            // ألعاب الخادم التجريبي (الجديدة): تطلع بس وأنت متصل فيه بحساب مسموح
            val stagingGames = shownNewGames()
            if ("chess" in stagingGames) CardsGameTile("شطرنج", listOf("♜" to "", "♚" to "", "♞" to "")) { pick("chess") }
            if ("pool" in stagingGames) CardsGameTile("بلياردو", listOf("🎱" to "")) { pick("pool") }
            if ("lono" in stagingGames) CardsGameTile("لونو", CARD_FANS.getValue("lono")) { pick("lono") }
            if ("n99" in stagingGames) CardsGameTile("99", CARD_FANS.getValue("n99")) { pick("n99") }
            if ("farkle" in stagingGames) CardsGameTile("فاركل", listOf("⚅" to "", "⚀" to "", "⚄" to "")) { pick("farkle") }
            if ("scopa" in stagingGames) CardsGameTile("سكوبا", CARD_FANS.getValue("scopa")) { pick("scopa") }
        }
        return
    }
    // بدون نت: طاولة محلية مع روبوتات (مجانية: بدون عملات ولا نقاط)
    if (isOffline()) {
        Screen {
            TopBar("طاولة ${gameTitle(picked!!, variant)}", onBack = { backFromSetup() })
            Body("ما فيه إنترنت: تلعب مع الروبوتات، والطاولة مجانية (بدون عملات ولا نقاط).")
            PrimaryButton("إنشاء الطاولة", { openTable(com.majlisk.app.data.LocalTable.id(picked!!, variant)) })
        }
        return
    }
    Screen {
        TopBar("طاولة ${gameTitle(picked!!, variant)}", onBack = { backFromSetup() })
        // النسخة (عادي/كمبلكس، فردي/فرق) وهدف الدومينو تنختار من صفحة المقاعد داخل الطاولة، فما تطلع هنا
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
        PrimaryButton(com.majlisk.app.data.priced("إنشاء الطاولة", 2), {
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
fun JoinTableScreen(navigate: (Route) -> Unit, openTable: (String) -> Unit, demo: List<TableRow>? = null, demoGame: String? = null) {
    var rows by remember { mutableStateOf(demo) }
    var busy by remember { mutableStateOf("") }
    /** اللعبة المختارة من الشريط (null = الكل) */
    var game by remember { mutableStateOf(demoGame) }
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
        if (demo != null) return@DisposableEffect onDispose { }
        // ترتيب ثابت (الطاولة لا تتحرك من مكانها كل حركة لعب، والجديدة تظهر فوق)، ولا نحدّث القائمة إلا إذا تغيّر ما يُقرأ،
        // حتى لا يعيد قارئ الشاشة قراءة الطاولة المحددة كل شوي
        // الطاولات الخاصة ما تظهر في القائمة (ولا من فيها)، وترجع تظهر أول ما تصير عامة
        val reg = Tables.listen { all ->
            // كل الطاولات تطلع، والخاصة مكتوب عليها «خاصة» (بدون عدد ولا أسماء الموجودين)
            val new = all
            val old = rows
            val pos = old.orEmpty().withIndex().associate { it.value.id to it.index }
            // اللي تنتظر لاعبين أول، وبعدها اللي تلعب
            val sorted = new.sortedWith(compareBy({ it.status == "playing" }, { pos[it.id] ?: -1 }))
            if (old == null || sorted != old) rows = sorted
        }
        onDispose { reg.remove() }
    }
    Screen {
        TopBar("الطاولات النشطة", onBack = { navigate(Route.Menu) }, tabRoot = true)
        when {
            rows == null -> Text("جارٍ التحميل…", color = Palette.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            else -> {
                GameFilter(rows!!, game) { game = it }
                val shown = rows!!.count { game == null || it.kind == game }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(game?.let { GAME_NAMES[it] } ?: "كل الألعاب", color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    if (shown > 0) Text(openTablesText(shown), color = Palette.textDim, fontSize = 13.sp)
                }
                if (shown == 0) Text(openTablesText(0), color = Palette.textDim, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 72.dp))
            }
        }
        rows?.filter { game == null || it.kind == game }?.forEach { r -> androidx.compose.runtime.key(r.id) {
            val gameName = gameTitle(r.kind, r.variant)
            // الخاصة والمقفلة بكلمة مرور: اسم اللعبة وصاحبها وحالتها بس (بدون عدد ولا أسماء الموجودين)
            val closed = r.isPrivate || r.locked
            val tag = if (r.locked) "مقفلة بكلمة مرور" else "خاصة"
            val spoken = if (r.isTour) "${r.label}، $gameName${if (r.tourVs.isNotEmpty()) "، ${r.tourVs}" else ""}، ${STATUS[r.status].orEmpty()}، اضغط للتفرج"
                else if (closed) "${r.label}، $gameName، $tag، ${STATUS[r.status].orEmpty()}${if (r.locked) "" else "، اضغط لطلب الانضمام"}"
                else "${r.label}، $gameName، عدد الموجودين ${r.people}، ${STATUS[r.status].orEmpty()}${if (r.quick) "، اضغط للتفرج" else freeSeatsText(r)}"
            TableRowCard(
                r, gameName, closed, tag,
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
                onLongClick = if (closed || r.isTour) null else ({ showing = r }),
            )
        } }
    }
    requesting?.let { r ->
        MajliskDialog(r.label, { requesting = null }, onBack = { requesting = null }) {
            Body("${gameTitle(r.kind, r.variant)}، طاولة خاصة. ترسل طلب انضمام لمالكها، ولو وافق تدخل على طول.")
            // حالة الطلب للمبصر (أُرسل، رفض، انتهى…): فوق الزر، ومكانها محجوز (سطرين) فما يتحرك الزر لما تطلع
            Text(requestStatus.ifEmpty { " " }, color = if (busy == r.id) Palette.goldSoft else androidx.compose.ui.graphics.Color(0xFFFF6B6B),
                fontSize = 15.sp, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics { })
            PrimaryButton(if (busy == r.id) "بانتظار موافقة المالك…" else "طلب الانضمام", { sendJoinRequest(r) }, enabled = busy != r.id)
        }
    }
    asking?.let { r ->
        MajliskDialog("كلمة مرور ${r.label}", { asking = null }, onBack = { asking = null }) {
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

/** «12 طاولة مفتوحة» */
private fun openTablesText(n: Int) = when {
    n == 0 -> "لا يوجد طاولات"
    n == 1 -> "طاولة مفتوحة واحدة"
    n == 2 -> "طاولتان مفتوحتان"
    n % 100 in 3..10 -> "$n طاولات مفتوحة"
    else -> "$n طاولة مفتوحة"
}

/** شريط الألعاب فوق القائمة: كل لعبة وعدد طاولاتها المفتوحة، والضغطة تعرض طاولاتها بس */
@Composable
private fun GameFilter(rows: List<TableRow>, picked: String?, onPick: (String?) -> Unit) {
    val counts = rows.groupingBy { it.kind }.eachCount()
    val all = listOf("baloot", "domino", "jackaroo", "ludo") + com.majlisk.app.data.BETA_GAMES + shownNewGames()
    // الترتيب (الأكثر طاولات أول) ينحسب مرة وحدة لما تفتح الصفحة: الألعاب ما تتحرك من مكانها والأعداد تتغير
    val first = remember { counts }
    val games = (all + counts.keys.filter { it !in all }).sortedByDescending { first[it] ?: 0 }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState(if (picked != null && counts[picked] == null) Int.MAX_VALUE else 0)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GameChip(null, "الكل", rows.size, picked == null) { onPick(null) }
        games.forEach { k -> androidx.compose.runtime.key(k) { GameChip(k, GAME_NAMES[k] ?: k, counts[k] ?: 0, picked == k) { onPick(k) } } }
    }
}

@Composable
private fun GameChip(kind: String?, name: String, count: Int, on: Boolean, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Box(
        Modifier.clickable(role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick)
            .describe("$name، ${openTablesText(count)}").semantics { selected = on },
    ) {
        // الرقم طالع فوق زاوية البطاقة
        Column(
            Modifier.padding(top = 8.dp, start = 2.dp, end = 4.dp).widthIn(min = 76.dp).heightIn(min = 90.dp).clip(shape)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Palette.green700, Palette.green800)))
                .then(if (on) Modifier.background(Palette.gold.copy(alpha = 0.16f)) else Modifier)
                .border(if (on) 2.dp else 1.dp, Palette.gold.copy(alpha = if (on) 1f else 0.2f), shape).padding(horizontal = 8.dp, vertical = 10.dp)
                .clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(56.dp, 40.dp), contentAlignment = Alignment.Center) { if (kind == null) Text("🎮", fontSize = 26.sp) else GameIcon(kind, 56.dp) }
            Text(name, color = if (on) Palette.goldSoft else Palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Text("$count", color = Palette.onGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.TopEnd).widthIn(min = 24.dp).background(Palette.gold, androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp).clearAndSetSemantics { })
    }
}

/** رسمة اللعبة بدون خلفية: صورة طاولتها، أو مروحة أوراقها، أو حصان الشطرنج والكرة والنرد */
@Composable
private fun GameIcon(kind: String, width: androidx.compose.ui.unit.Dp) {
    val fan = CARD_FANS[kind]
    val image = when (kind) {
        "baloot" -> com.majlisk.app.R.drawable.baloot_table; "domino" -> com.majlisk.app.R.drawable.domino_table
        "jackaroo" -> com.majlisk.app.R.drawable.jackaroo_table; "ludo" -> com.majlisk.app.R.drawable.ludo_table
        "chess" -> com.majlisk.app.R.drawable.chess_wn; else -> null
    }
    when {
        fan != null -> CardFan(fan, Modifier.size(width, width * 0.72f), scale = width.value / 135f)
        image != null -> androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(image), contentDescription = null,
            modifier = Modifier.size(width, width * 0.72f), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        else -> Text(if (kind == "pool") "🎱" else "🎲", fontSize = (width.value * 0.46f).sp)
    }
}

/** «، باقي كرسي واحد» / «، باقي 2 كراسي» للطاولة اللي تنتظر (فاضي لو ما نعرف عدد الكراسي) */
private fun freeSeatsText(r: com.majlisk.app.data.TableRow): String {
    val free = r.seats - r.players
    if (r.seats <= 0 || r.status != "waiting" || free <= 0) return ""
    return if (free == 1) "، باقي كرسي واحد" else "، باقي $free كراسي"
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
        (if (Palette.goldMode) Modifier.size(size).shadow(6.dp, shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Palette.tileTop, Palette.gold, Palette.tileBottom)), shape)
        else Modifier.raised3d(Raised.gold, Raised.goldEdge, shape, 5.dp).size(size))
            .clip(shape).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        val fan = CARD_FANS[kind]
        if (kind == "chess" || kind == "pool" || kind == "farkle") GameIcon(kind, size * 0.86f)
        else if (fan != null) CardFan(fan, Modifier.size(size * 0.9f, size * 0.7f), scale = size.value / 150f)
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
        r.watchOnly -> "تفرج"
        r.locked -> "دخول"
        r.isPrivate -> "طلب"
        waiting -> "انضمام"
        else -> "دخول"
    }
    Row(
        modifier.fillMaxWidth()
            .then(if (Palette.goldMode) Modifier.background(Palette.green800, shape).border(1.dp, Palette.gold.copy(alpha = 0.18f), shape) else Modifier.raised3d(Raised.dark, Raised.darkEdge, shape, 6.dp))
            .clip(shape)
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
                Text(if (r.isTour && r.tourVs.isNotEmpty()) "$game · ${r.tourVs}" else if (closed) "$game · $tag" else game, color = Palette.textDim, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val c = if (waiting) Color(0xFF86E39A) else Color(0xFFF2B65A)
                Text(STATUS[r.status].orEmpty(), color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.background(c.copy(alpha = 0.16f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                if (!closed && !r.isTour && !(waiting && r.seats > 0)) Text("👤 ${r.people}", color = Palette.textDim, fontSize = 12.sp, maxLines = 1)
            }
            // الكراسي: المليانة خضراء، والفاضية محفورة (للطاولة العامة اللي تنتظر)
            if (!closed && !r.isTour && waiting && r.seats in 1..8) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                repeat(r.seats) { i ->
                    val full = i < r.players
                    Box(Modifier.size(15.dp).then(
                        if (full) Modifier.background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFFB9F5C6), Color(0xFF45B862))), androidx.compose.foundation.shape.CircleShape)
                        else Modifier.background(Color.Black.copy(alpha = 0.3f), androidx.compose.foundation.shape.CircleShape).border(1.dp, Color.Black.copy(alpha = 0.4f), androidx.compose.foundation.shape.CircleShape)))
                }
            }
        }
        val primary = !closed && waiting && !r.watchOnly
        Text(action, color = if (primary) Palette.green900 else Palette.goldSoft, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { }
                .then(when {
                    !Palette.goldMode && primary -> Modifier.raised3d(Raised.gold, Raised.goldEdge, androidx.compose.foundation.shape.RoundedCornerShape(12.dp), 4.dp)
                    !Palette.goldMode -> Modifier.raised3d(Raised.dark, Raised.darkEdge, androidx.compose.foundation.shape.RoundedCornerShape(12.dp), 4.dp).border(1.dp, Palette.gold.copy(alpha = 0.5f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    primary -> Modifier.background(Palette.gold, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    else -> Modifier.border(1.dp, Palette.gold, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                })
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
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Palette.tileTop, Palette.gold, Palette.tileBottom)), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = Palette.onGold, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics {})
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
    "lono" to listOf("7" to "H", "A" to "D", "4" to "S"),
    "n99" to listOf("9" to "C", "K" to "S", "10" to "H"),
    "scopa" to listOf("7" to "D", "A" to "C", "K" to "H"),
)

@Composable
fun GameTile(name: String, image: Int, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().height(150.dp)
            .shadow(10.dp, shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Palette.tileTop, Palette.gold, Palette.tileBottom)), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // النص مخفي عن قارئ الشاشة حتى لا يُقرأ الاسم مرتين
        Text(name, color = Palette.onGold, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics {})
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(image), contentDescription = null, modifier = Modifier.height(128.dp))
    }
}

/** الشعار بتاج ذهبي فوقه وتحته «اشترك الآن»: يفتح الباقة الاحترافية */
@Composable
private fun CrownLogo(isPro: Boolean, onClick: () -> Unit) {
    val label = if (isPro) "باقتك الاحترافية" else "اشترك الآن"
    Column(
        Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .clearAndSetSemantics { role = androidx.compose.ui.semantics.Role.Button; contentDescription = com.majlisk.app.i18n.tr(if (isPro) label else "$label، الباقة الاحترافية") },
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
