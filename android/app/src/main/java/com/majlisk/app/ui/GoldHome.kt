package com.majlisk.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.Ads
import com.majlisk.app.data.Profile

/** اللعبة اللي اختارها من الواجهة الذهبية: شاشة إنشاء الطاولة تفتح عليها مباشرة */
object PendingGame { var game: String? = null }

/** طاولة مجسمة صغيرة (حافة خشب، ولباد أخضر، وورقتين) */
@Composable
private fun MiniTable(modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics { }) {
        val w = size.width; val h = size.height
        // منظور: الطرف البعيد أضيق
        fun trap(inset: Float, top: Float, bottom: Float): Path = Path().apply {
            val narrow = w * 0.16f + inset
            moveTo(narrow, top); lineTo(w - narrow, top); lineTo(w - inset, bottom); lineTo(inset, bottom); close()
        }
        drawPath(trap(w * 0.02f, h * 0.22f, h * 0.98f), Color(0x66000000)) // ظل
        drawPath(trap(0f, h * 0.10f, h * 0.88f), Brush.verticalGradient(listOf(Color(0xFFA06A32), Color(0xFF4A2D13))))
        drawPath(trap(w * 0.05f, h * 0.17f, h * 0.80f), Brush.radialGradient(listOf(Color(0xFF2FA57B), Color(0xFF0F4A37)), Offset(w / 2, h * 0.45f), w * 0.5f))
        val cw = w * 0.11f; val ch = h * 0.32f
        rotate(-10f, Offset(w * 0.45f, h * 0.5f)) {
            drawRoundRect(Color(0xFFFBFBF6), Offset(w * 0.45f - cw / 2, h * 0.32f), Size(cw, ch), CornerRadius(6f))
        }
        rotate(9f, Offset(w * 0.56f, h * 0.5f)) {
            drawRoundRect(Color(0xFFFBFBF6), Offset(w * 0.56f - cw / 2, h * 0.30f), Size(cw, ch), CornerRadius(6f))
        }
    }
}

@Composable
private fun GameCard(name: String, icon: String, featured: Boolean, modifier: Modifier, fan: List<Pair<String, String>>? = null, image: Int? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.height(104.dp).shadow(10.dp, shape)
            .background(Brush.linearGradient(if (featured && UiTheme.cur.glassy) listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)) else if (featured) listOf(Color(0xFF1F7A5A), Color(0xFF124836)) else if (UiTheme.glass) listOf(UiTheme.card2, UiTheme.card) else listOf(UiTheme.cur.gameA, UiTheme.cur.gameB)), shape)
            .border(1.dp, Pro.goldLight.copy(alpha = 0.22f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr("طاولة $name") }
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // ألعاب الورق: نفس مروحة الأوراق اللي في القائمة العادية (مصغّرة)
        if (fan != null) CardFan(fan, Modifier.size(64.dp, 46.dp).glassIcon().clearAndSetSemantics { }, scale = 0.42f)
        // البلوت والدومينو والجاكارو واللودو: نفس صورة الطاولة اللي في القائمة العادية (مصغّرة)
        else if (image != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(image), contentDescription = null,
            modifier = Modifier.height(46.dp).glassIcon().clearAndSetSemantics { }, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        else Text(icon, fontSize = 28.sp, modifier = Modifier.glassIcon().clearAndSetSemantics { })
        Text(name, color = Color(0xFFF4EFE2), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clearAndSetSemantics { })
    }
}

@Composable
private fun NavItem(icon: String, label: String, active: Boolean, modifier: Modifier, badge: Int = 0, needsNet: Boolean = false, onClick: () -> Unit) {
    // الرقم ينقرأ مع اسم التبويب: «الأصدقاء، 5 متصلين»
    val spoken = (if (badge > 0) "$label، ${onlineFriendsText(badge)}" else label) + if (needsNet) "، $NEEDS_NET" else ""
    Column(
        modifier.heightIn(min = 56.dp).alpha(if (needsNet) 0.45f else 1f).clickable(role = Role.Tab, onClick = netClick(needsNet, onClick)).semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(spoken); selected = active },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.clearAndSetSemantics { }) {
            Text(icon, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 10.dp).glassIcon())
            if (badge > 0) Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).background(Color(0xFF2FA84F), RoundedCornerShape(9.dp)).border(1.5.dp, UiTheme.cur.card, RoundedCornerShape(9.dp))
                    .heightIn(min = 18.dp).widthIn(min = 18.dp).padding(horizontal = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Text(label, color = if (active) Pro.goldLight else Pro.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { })
        if (needsNet) NeedsNetLabel(Pro.dim)
    }
}

/** «متصل واحد» / «5 متصلين» */
fun onlineFriendsText(n: Int) = if (n == 1) "متصل واحد" else "$n متصلين"

/**
 * الواجهة الذهبية: الشاشة الرئيسية للمشترك في الباقة الاحترافية (تفتح على طول أول ما يفتح التطبيق)
 */
@Composable
fun GoldMenuScreen(profile: Profile?, navigate: (Route) -> Unit, openTable: (String) -> Unit) {
    var getCoins by remember { mutableStateOf(false) }
    val play = { game: String? -> PendingGame.game = game; navigate(Route.CreateTable) }
    Box(Modifier.fillMaxSize().goldBackdrop()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // الرأس: صورتك بإطار ذهبي، واسمك، وعضو ذهبي، والرصيد
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    // شكل بس (الملف الشخصي من «حسابي» تحت)
                    Modifier.clip(CircleShape).border(3.dp, Brush.sweepGradient(listOf(Pro.goldLight, Pro.goldDark, Pro.goldLight, Pro.gold, Pro.goldLight)), CircleShape).padding(3.dp)
                        .clearAndSetSemantics { },
                ) { Avatar(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid, profile?.username.orEmpty(), 50.dp) }
                Column(Modifier.weight(1f)) {
                    Text(profile?.username.orEmpty(), color = Color(0xFFF4EFE2), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                    Text("👑 عضو ذهبي", color = Pro.goldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (profile?.unlimited == true) "🪙 ∞" else "🪙 ${profile?.coins ?: "…"}",
                    color = Color(0xFFF4EFE2), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(UiTheme.card2, UiTheme.card)))
                        .clickable(role = Role.Button, onClick = netClick(isOffline()) { getCoins = true }).padding(horizontal = 14.dp, vertical = 8.dp)
                        .semantics { contentDescription = com.majlisk.app.i18n.tr("رصيدك ${profile?.coins ?: ""} عملة، الحصول على عملات") },
                )
                // المتصدرين: تحت العملات
                if (!isOffline()) LeadersButton()
                }
            }
            // المتصلون: زر مثل المتصدرين يمين، والجرس على نفس المستوى يسار
            if (isOffline()) Text(NEEDS_NET, color = Pro.dim, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OnlineButton(openTable)
                Spacer(Modifier.weight(1f))
                NotesBell()
            }
            // أبطال الشهر الماضي (أول ٣ أيام من الشهر)
            if (!isOffline()) HomeChampions()
            // الألعاب
            Row(verticalAlignment = Alignment.CenterVertically) {
                // «انضمام إلى طاولة» انشال: تبويب «الطاولات» تحت يكفي
                Text("الألعاب", color = Color(0xFFF4EFE2), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GameCard("بلوت", "🃏", false, Modifier.weight(1f), image = com.majlisk.app.R.drawable.baloot_table) { play("baloot") }
                GameCard("دومينو", "🁫", false, Modifier.weight(1f), image = com.majlisk.app.R.drawable.domino_table) { play("domino") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GameCard("جاكارو", "🎯", false, Modifier.weight(1f), image = com.majlisk.app.R.drawable.jackaroo_table) { play("jackaroo") }
                GameCard("لودو", "🎲", false, Modifier.weight(1f), image = com.majlisk.app.R.drawable.ludo_table) { play("ludo") }
            }
            // ألعاب الورق الجديدة
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GameCard("طرنيب", "♠️", false, Modifier.weight(1f), CARD_FANS.getValue("tarneeb")) { play("tarneeb") }
                GameCard("تريكس", "♥️", false, Modifier.weight(1f), CARD_FANS.getValue("trix")) { play("trix") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GameCard("كنكان", "♦️", false, Modifier.weight(1f), CARD_FANS.getValue("konkan")) { play("konkan") }
                GameCard("شايب", "👴", false, Modifier.weight(1f), CARD_FANS.getValue("shayeb")) { play("shayeb") }
            }
            // ألعاب الخادم التجريبي (البولينج والشطرنج): بس وأنت متصل فيه بحساب مسموح
            val stagingGames by com.majlisk.app.data.Features.stagingGames.collectAsState()
            // كل صف لعبتين
            val tiles = listOfNotNull(
                if ("chess" in stagingGames) "chess" else null, if ("lono" in stagingGames) "lono" else null,
                if ("n99" in stagingGames) "n99" else null, if ("farkle" in stagingGames) "farkle" else null, if ("scopa" in stagingGames) "scopa" else null, if ("pool" in stagingGames) "pool" else null,
            )
            tiles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { g ->
                        when (g) {
                            "chess" -> GameCard("شطرنج", "♞", false, Modifier.weight(1f)) { play("chess") }
                            "pool" -> GameCard("بلياردو", "🎱", false, Modifier.weight(1f)) { play("pool") }
                            "farkle" -> GameCard("فاركل", "🎲", false, Modifier.weight(1f)) { play("farkle") }
                            "lono" -> GameCard("لونو", "🎴", false, Modifier.weight(1f)) { play("lono") }
                            else -> GameCard(com.majlisk.app.data.GAME_NAMES[g].orEmpty(), "🃏", false, Modifier.weight(1f), CARD_FANS.getValue(g)) { play(g) }
                        }
                    }
                    if (row.size < 2) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (getCoins) {
        MajliskDialog("الحصول على عملات", { getCoins = false }, onBack = { getCoins = false }) {
            PrimaryButton("شراء عملات", { getCoins = false; navigate(Route.Shop) })
            PrimaryButton("مشاهدة إعلان (+2 🪙)", { getCoins = false; Ads.watch() }, description = "مشاهدة إعلان للحصول على عملتين")
        }
    }
}

/** التبويبات اللي تبقى علاماتها ثابتة تحت عند المشترك */
val GOLD_TABS = setOf(Route.Menu, Route.Friends, Route.JoinTable, Route.Tours, Route.More, Route.Look, Route.Pro, Route.Profile, Route.Settings)

/** الصفحات اللي تفتح من «المزيد» (تبويب «المزيد» يبقى محدد فيها) */
val MORE_PAGES = setOf(Route.More, Route.Look, Route.Pro, Route.Profile, Route.Settings)

/** الواجهة الذهبية: الصفحة فوق، وعلامات التبويب ثابتة تحت في كل التبويبات */
@Composable
fun GoldTabs(current: Route, navigate: (Route) -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(UiTheme.cur.deep)) {
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalInGoldTabs provides true) { content() }
        }
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(UiTheme.cur.card2, UiTheme.cur.card)), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                // أسود زجاجي: خط فاتح رفيع فوق الشريط مثل حافة الزجاج
                .then(if (UiTheme.cur.glassy) Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)) else Modifier)
                .navigationBarsPadding().padding(vertical = 4.dp)
                .semantics { isTraversalGroup = true },
        ) {
            NavItem("🏠", "الرئيسية", current == Route.Menu, Modifier.weight(1f)) { navigate(Route.Menu) }
            val online by com.majlisk.app.data.Hub.friendsOnline.collectAsState()
            val off = isOffline()
            NavItem("👥", "الأصدقاء", current == Route.Friends, Modifier.weight(1f), badge = online ?: 0, needsNet = off) { navigate(Route.Friends) }
            NavItem("🎴", "الطاولات", current == Route.JoinTable, Modifier.weight(1f), needsNet = off) { navigate(Route.JoinTable) }
            // البطولات: على السيرفر التجريبي بس لين تنعتمد
            if (com.majlisk.app.data.Server.staging.collectAsState().value) NavItem("🏆", "البطولات", current == Route.Tours, Modifier.weight(1f), needsNet = off) { navigate(Route.Tours) }
            NavItem("☰", "المزيد", current in MORE_PAGES, Modifier.weight(1f)) { navigate(Route.More) }
        }
    }
}


/** «المزيد»: حسابي، والباقة، والشكل، والإعدادات */
@Composable
fun MoreScreen(navigate: (Route) -> Unit) {
    Screen {
        TopBar("المزيد", onBack = { navigate(Route.Menu) }, tabRoot = true)
        MoreRow("👤", "حسابي") { navigate(Route.Profile) }
        MoreRow("👑", "الباقة", needsNet = isOffline()) { navigate(Route.Pro) }
        MoreRow("🎨", "المظهر") { navigate(Route.Look) }
        MoreRow("⚙️", "الإعدادات") { navigate(Route.Settings) }
    }
}

@Composable
private fun MoreRow(icon: String, label: String, needsNet: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).alpha(if (needsNet) 0.45f else 1f).clip(RoundedCornerShape(16.dp)).background(UiTheme.card)
            .border(1.dp, Pro.goldLight.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = netClick(needsNet, onClick)).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(label + if (needsNet) "، $NEEDS_NET" else "") },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(icon, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
        Column(Modifier.weight(1f)) {
            Text(label, color = Color(0xFFF4EFE2), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
            if (needsNet) NeedsNetLabel(Pro.dim)
        }
        Text(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "‹" else "›", color = Pro.goldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
    }
}
