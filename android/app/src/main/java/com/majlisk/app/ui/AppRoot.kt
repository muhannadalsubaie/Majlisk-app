package com.majlisk.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.majlisk.app.MainActivity
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Billing
import com.majlisk.app.data.Hub
import com.majlisk.app.data.Prefs
import com.majlisk.app.net.Api
import com.majlisk.app.data.Session
import androidx.compose.foundation.layout.fillMaxWidth
import com.majlisk.app.data.Social
import com.majlisk.app.table.TableScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

enum class Route { Splash, Auth, Menu, CreateTable, JoinTable, Table, Friends, Settings, Shop, Profile, Pro, Gift, Look, More, Tours }

@Composable
fun AppRoot() {
    val user by Session.user.collectAsState()
    val profile by Session.profile.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Route.Splash) }
    var tableId by rememberSaveable { mutableStateOf<String?>(null) }
    val hub by Hub.state.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmExit by remember { mutableStateOf(false) }

    val navigate: (Route) -> Unit = { screen = it }
    val openTable: (String) -> Unit = { tableId = it; screen = Route.Table }

    // المشترك: كل صفحات التطبيق بالشكل الذهبي
    // لغة التطبيق: نبلغ الخادم مرة بعد الدخول (للإشعارات)
    LaunchedEffect(profile?.loaded) { if (profile?.loaded == true) com.majlisk.app.i18n.I18n.sync() }
    LaunchedEffect(profile?.isPro, UiTheme.free, UiTheme.inTable) { Palette.goldMode = profile?.isPro == true || UiTheme.free > 0 || UiTheme.inTable }
    // بعد تسجيل الخروج (أو حذف الحساب) من أي شاشة نعود لشاشة الدخول
    LaunchedEffect(user) {
        if (user == null && screen != Route.Splash) screen = Route.Auth
    }
    val signedIn = user != null && !profile?.username.isNullOrEmpty()
    // مركز اللاعب (الأصدقاء والدعوات)، واستكمال أي شراء دُفع ولم تُسلَّم عملاته
    // بدون نت: طاولة محلية مع روبوتات. وأنت فيها ما تبان متصل عند أخوياك (لين تطلع منها)
    val online by com.majlisk.app.data.Net.online.collectAsState()
    val inLocal = screen == Route.Table && com.majlisk.app.data.LocalTable.isLocal(tableId)
    LaunchedEffect(signedIn, inLocal) {
        if (signedIn && !inLocal) { Hub.start(); Billing.recover(); com.majlisk.app.data.Features.refresh() } else { Hub.stop(); if (!signedIn) Hub.clearLock() }
    }
    // رجع النت وأنت برا الطاولة المحلية: «جارٍ التحميل» نص ثانية، وبعدها نتصل على طول فتبان لأخوياك
    var reloading by remember { mutableStateOf(false) }
    var wasOnline by remember { mutableStateOf(online) }
    LaunchedEffect(online) {
        val back = online && !wasOnline
        wasOnline = online
        if (back && signedIn && !inLocal) {
            reloading = true
            kotlinx.coroutines.delay(500)
            Hub.stop(); Hub.start(); com.majlisk.app.data.Features.refresh()
            reloading = false
        }
    }

    // زر الرجوع في الجهاز: يرجع للصفحة السابقة، ومن الرئيسية يسأل قبل الخروج
    BackHandler(enabled = screen != Route.Splash && screen != Route.Table) {
        when (screen) {
            Route.Menu, Route.Auth -> confirmExit = true
            // المشترك: صفحات «المزيد» ترجع لـ«المزيد»
            else -> screen = if (profile?.isPro == true && screen in MORE_PAGES && screen != Route.More) Route.More else Route.Menu
        }
    }

    // أي حساب مسجّل بلا اسم مستخدم يجب أن يختار اسماً قبل أي شاشة أخرى
    val needsUsername = user != null && profile?.loaded == true && profile?.username.isNullOrEmpty() && screen != Route.Splash
    // حساب جديد بالبريد لم يضغط رابط التحقق بعد
    var verified by remember(user?.uid) { mutableStateOf(!com.majlisk.app.data.AuthService.needsVerification(user)) }
    // الشروط والأحكام وسياسة الخصوصية: لازم يوافق على النسخة الحالية قبل ما يكمل
    var termsOk by remember(user?.uid) { mutableStateOf(false) }
    // (قبل اختيار اسم المستخدم للحساب الجديد، وما يقدر يتجاوزها: لا يوافق، لا يدخل)
    val needsTerms = user != null && profile?.loaded == true && (profile?.terms ?: 0) < TERMS_VERSION && !termsOk && screen != Route.Splash
    // ملف اللاعب ما وصل بعد: ننتظره (عشان ما يدخل أي شاشة قبل ما نعرف هل وافق على الشروط)
    val profileLoading = user != null && profile?.loaded != true && screen != Route.Splash && screen != Route.Auth
    // ما يطلع فوقها شي (دعوات، عروض، فتح طاولة) لين يخلص اسم المستخدم والموافقة
    // شاشة التحديث (لو المطور شغّلها): ما تقطع عليه وهو في طاولة، تطلع أول ما يطلع منها
    val updateDue by AppUpdate.due.collectAsState()
    val update = updateDue?.takeIf { user != null && screen != Route.Table && screen != Route.Splash }
    val gated = needsTerms || needsUsername || profileLoading || update != null
    // الحساب مفتوح في جهاز ثاني: هالجهاز مقفول (بدون تسجيل خروج) لين ترجع تفتحه هنا
    val locked by Hub.locked.collectAsState()
    when {
        // أول مرة (ما سجّل دخول قبل) لازم نت
        user == null && !online && screen != Route.Splash -> Screen {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { Logo(100) }
            Title("تحتاج إنترنت أول مرة")
            Body("سجّل دخولك مرة وحدة وأنت متصل، وبعدها تقدر تلعب مع الروبوتات بدون نت.")
        }
        reloading -> Screen {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { Logo(100) }
            Body("جارٍ التحميل…")
        }
        user != null && locked -> Screen {
            Title("حسابك مفتوح في جهاز ثاني")
            Body("فتحت حسابك من جهاز ثاني، فتقفل هنا. حسابك ما تسجّل خروجه.")
            PrimaryButton("استخدم حسابي هنا", { Hub.takeOver() })
            Note("أي جهاز تفتح فيه التطبيق ياخذ الحساب على طول، والجهاز الثاني يتقفل.")
        }
        user != null && !verified && screen != Route.Splash -> VerifyEmailScreen(user?.email.orEmpty()) { verified = true }
        profileLoading -> Screen {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { Logo(100) }
            Body("جارٍ التحميل…")
            SecondaryButton("تسجيل الخروج", { Session.signOut() }, fill = true)
        }
        update != null -> UpdateScreen(update)
        needsTerms -> TermsScreen { termsOk = true }
        needsUsername -> ChooseUsernameScreen()
        // المشترك: علامات التبويب ثابتة تحت، وكل تبويب يفتح فوقها (ما يفتح صفحة مستقلة)
        profile?.isPro == true && screen in GOLD_TABS -> GoldTabs(screen, navigate) {
            when (screen) {
                Route.Menu -> FontCap(1.25f) { GoldMenuScreen(profile, navigate, openTable) }
                Route.JoinTable -> JoinTableScreen(navigate, openTable)
                Route.Friends -> FriendsScreen(hub, navigate, openTable)
                Route.More -> MoreScreen(navigate)
                Route.Tours -> ToursScreen(profile, navigate, openTable)
                // صفحات «المزيد»: الرجوع لـ«المزيد»
                Route.Settings -> SettingsScreen(onBack = { screen = Route.More }, embedded = false)
                Route.Profile -> ProfileScreen(profile) { screen = Route.More }
                Route.Pro -> ProScreen(profile, onBack = { screen = Route.More }, onGift = { screen = Route.Gift }, onLook = { screen = Route.Look })
                else -> LookScreen { screen = Route.More }
            }
        }
        else -> when (screen) {
            Route.Splash -> SplashScreen {
                if (user == null) { screen = Route.Auth; return@SplashScreen }
                // أُغلق التطبيق وأنت في طاولة قبل أقل من ٣ دقائق: نرجعك لها إن كنت ما زلت فيها
                val last = Prefs.lastTable
                // طاولة بدون نت وانقفل التطبيق: اللعبة تبدأ من جديد (نفس اللعبة)
                if (last != null && com.majlisk.app.data.LocalTable.isLocal(last) && System.currentTimeMillis() - Prefs.lastTableAt < 180_000 && !online) {
                    openTable(last)
                } else if (last != null && !com.majlisk.app.data.LocalTable.isLocal(last) && online && System.currentTimeMillis() - Prefs.lastTableAt < 180_000) {
                    scope.launch {
                        val member = runCatching { Api.get("/tables/$last/member").optBoolean("member") }.getOrDefault(false)
                        if (member) openTable(last) else screen = Route.Menu
                    }
                } else screen = Route.Menu
            }
            Route.Auth -> AuthScreen { screen = Route.Menu }
            // المشترك في الباقة الاحترافية: يفتح على الواجهة الذهبية على طول
            Route.Menu -> FontCap(1.25f) { if (profile?.isPro == true) GoldMenuScreen(profile, navigate, openTable) else MainMenuScreen(profile, navigate, openTable) }
            Route.CreateTable -> CreateTableScreen(profile, navigate, openTable)
            Route.JoinTable -> JoinTableScreen(navigate, openTable)
            Route.Friends -> FriendsScreen(hub, navigate, openTable)
            Route.Settings -> SettingsScreen(onBack = { screen = Route.Menu }, embedded = false)
            Route.Shop -> ShopScreen(profile, navigate)
            Route.Profile -> ProfileScreen(profile) { screen = Route.Menu }
            Route.Pro -> ProScreen(profile, onBack = { screen = Route.Menu }, onGift = { screen = Route.Gift }, onLook = { screen = Route.Look })
            Route.Gift -> GiftScreen { screen = Route.Pro }
            Route.More -> MoreScreen(navigate)
            Route.Tours -> ToursScreen(profile, navigate, openTable)
            // تخصيص الشكل: للمشترك (غيره يروح لشاشة الباقة)
            Route.Look -> if (profile?.isPro == true) LookScreen { screen = Route.Menu } else ProScreen(profile, onBack = { screen = Route.Menu }, onGift = { screen = Route.Gift })
            Route.Table -> tableId?.let { id -> FontCap(1.25f) { TableScreen(id, user?.uid.orEmpty()) { Prefs.lastTable = null; screen = Route.Menu } } } ?: run { screen = Route.Menu }
        }
    }

    // بعد تسجيل الدخول: إذن الإشعارات ورمز الجهاز، عشان تصلك دعوات أصدقائك حتى والتطبيق مقفل
    LaunchedEffect(user?.uid, verified, needsUsername) {
        if (user != null && verified && !needsUsername) {
            com.majlisk.app.MainActivity.current?.requestNotifications()
            com.majlisk.app.push.Push.register()
        }
    }
    // انتقلت لطاولة صديق من داخل طاولة: نفتحها على طول
    val switchTo by com.majlisk.app.push.Push.switchTable.collectAsState()
    LaunchedEffect(switchTo, gated) {
        val id = switchTo ?: return@LaunchedEffect
        if (gated) return@LaunchedEffect
        com.majlisk.app.push.Push.switchTable.value = null
        tableId = id; screen = Route.Table
    }
    // ضغطت على إشعار دعوة: يفتح التطبيق ويطلع لك مربع الدعوة (قبول أو رفض) — ما ننقبلها تلقائي،
    // لأن أي تطبيق ثاني في الجوال يقدر يفتح التطبيق بنفس بيانات الإشعار. لو أنت أصلاً في الطاولة ندخلك
    val pushTable by com.majlisk.app.push.Push.pendingTable.collectAsState()
    LaunchedEffect(pushTable, user?.uid, verified, gated) {
        val id = pushTable ?: return@LaunchedEffect
        if (user == null || !verified || gated) return@LaunchedEffect
        com.majlisk.app.push.Push.pendingTable.value = null
        val member = runCatching { Api.get("/tables/$id/member").optBoolean("member") }.getOrDefault(false)
        if (member) openTable(id)
    }

    // نافذة «تحديث جديد» ملغية (التحديث يوصل من المتجر)

    // إعلان المطور: يطلع فوق أي شاشة مرة وحدة، وما فيه إلا زر إغلاق
    val announce by com.majlisk.app.data.Announce.current.collectAsState()
    announce?.let { (_, text) ->
        MajliskDialog("📢 إعلان", { com.majlisk.app.data.Announce.seen() }) {
            Body(text)
            PrimaryButton("حسناً", { com.majlisk.app.data.Announce.seen() })
        }
    }

    // بطولة عامة جديدة (من المطور): تطلع فوق أي شاشة، ومنها تفتح صفحة البطولة
    val tourOpen by com.majlisk.app.data.Tours.openNotice.collectAsState()
    tourOpen?.let { (id, text) ->
        if (!gated) MajliskDialog("🏆 بطولة جديدة", { com.majlisk.app.data.Tours.openNotice.value = null }) {
            Body(text)
            PrimaryButton("صفحة البطولة", { com.majlisk.app.data.Tours.openNotice.value = null; com.majlisk.app.data.Tours.openId.value = id; if (screen != Route.Table) screen = Route.Tours })
            SecondaryButton("بعدين", { com.majlisk.app.data.Tours.openNotice.value = null }, fill = true)
        }
    }
    // فتح صفحة بطولة (من دعوة أو إشعار)
    val tourGo by com.majlisk.app.data.Tours.openId.collectAsState()
    LaunchedEffect(tourGo, gated) { if (tourGo != null && !gated && screen != Route.Table) screen = Route.Tours }

    // البطولة الفورية: خلصت مباراتك، بعد ٤ ثواني تنتقل لصفحة البطولة تتفرج (لو انفتحت مباراتك الجاية تنتقل لها)
    val watchGo by com.majlisk.app.data.Tours.watchGo.collectAsState()
    LaunchedEffect(watchGo) {
        val id = watchGo ?: return@LaunchedEffect
        val from = if (screen == Route.Table) tableId else null
        kotlinx.coroutines.delay(4000)
        com.majlisk.app.data.Tours.watchGo.value = null
        if (gated || (screen == Route.Table && tableId != from)) return@LaunchedEffect
        if (screen == Route.Table) Prefs.lastTable = null
        com.majlisk.app.data.Tours.openId.value = id
        screen = Route.Tours
    }

    // غرفة انتظار البطولة الفورية: يدخلها على طول (بعد القبول أو اختيار الشريك)
    val tourRoom by com.majlisk.app.data.Tours.room.collectAsState()
    LaunchedEffect(tourRoom, gated, verified) {
        val id = tourRoom ?: return@LaunchedEffect
        if (gated || !verified || user == null) return@LaunchedEffect
        com.majlisk.app.data.Tours.room.value = null
        if (screen == Route.Table && tableId == id) return@LaunchedEffect
        com.majlisk.app.data.Tours.leaveHere()
        openTable(id)
    }
    // خلصت مباراتك: بعد ٤ ثواني ترجع لغرفة الانتظار (لو ما انتقلت لمباراة ثانية)
    val roomLater by com.majlisk.app.data.Tours.roomLater.collectAsState()
    LaunchedEffect(roomLater) {
        val id = roomLater ?: return@LaunchedEffect
        val match = com.majlisk.app.data.Tours.roomFrom
        if (match.isNotEmpty() && !(screen == Route.Table && tableId == match)) { com.majlisk.app.data.Tours.roomLater.value = null; return@LaunchedEffect }
        val from = if (screen == Route.Table) tableId else null
        kotlinx.coroutines.delay(4000)
        com.majlisk.app.data.Tours.roomLater.value = null
        if (gated || (screen == Route.Table && tableId != from)) return@LaunchedEffect
        com.majlisk.app.data.Tours.room.value = id
    }

    // مباراة البطولة انفتحت: ينتقل لمقعده على طول بدون دعوة (من أي شاشة، حتى من طاولة ثانية)
    val tourSeat by com.majlisk.app.data.Tours.seat.collectAsState()
    LaunchedEffect(tourSeat, gated, verified) {
        val id = tourSeat ?: return@LaunchedEffect
        if (gated || !verified || user == null) return@LaunchedEffect
        com.majlisk.app.data.Tours.seat.value = null
        if (screen == Route.Table && tableId == id) return@LaunchedEffect
        // ما يرجع لغرفة الانتظار: ينتقل من طاولته على طول لمباراته الجاية
        com.majlisk.app.data.Tours.roomLater.value = null
        // القبول والاتصال بالطاولة الجديدة مع بعض، وهو لسا يشوف نتيجته (٤ ثواني من نهاية مباراته)
        val accept = scope.launch { runCatching { Social.respondInvite(id, true) } }
        val pre = com.majlisk.app.data.TablePrewarm.start(id, user?.uid.orEmpty())
        val doneAt = com.majlisk.app.data.Tours.doneAt
        val minAt = if (screen == Route.Table && System.currentTimeMillis() - doneAt < 4000) doneAt + 4000 else 0L
        kotlinx.coroutines.withTimeoutOrNull(5000) { pre.view.first { it != null } }
        (minAt - System.currentTimeMillis()).takeIf { it > 0 }?.let { kotlinx.coroutines.delay(it) }
        accept.join()
        com.majlisk.app.data.Tours.leaveHere()
        Hub.dropInvite(id)
        openTable(id)
    }

    // دعوة واردة لطاولة: تظهر فوق أي شاشة (إلا إن كنت في نفس الطاولة)
    val invite = hub.invites.firstOrNull { !(screen == Route.Table && tableId == it.tableId) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // خلص وقت الدعوة وهي قدامك: تختفي
    LaunchedEffect(invite) { if (invite != null) { kotlinx.coroutines.delay((invite.until - System.currentTimeMillis()).coerceAtLeast(0)); Hub.dropExpired() } }
    if (invite != null && invite.until > System.currentTimeMillis() && !gated && verified && user != null) {
        var busy by remember(invite.tableId) { mutableStateOf(false) }
        val answer: (Boolean) -> Unit = { accept ->
            busy = true
            scope.launch {
                runCatching { Social.respondInvite(invite.tableId, accept) }
                    .onSuccess {
                        Hub.dropInvite(invite.tableId)
                        if (accept) openTable(invite.tableId)
                    }
                    .onFailure { Hub.dropInvite(invite.tableId); Announcer.announce(Social.error(it)) }
                busy = false
            }
        }
        MajliskDialog("دعوة لطاولة", onDismiss = { answer(false) }) {
            // نوع اللعبة: «فلان دعاك لطاولة بلوت»
            Body(when {
                invite.game.isNotEmpty() -> "${invite.fromName} دعاك لطاولة ${invite.game}"
                else -> "${invite.fromName} يدعوك للعب معه في طاولته."
            })
            PrimaryButton("قبول", { answer(true) }, enabled = !busy)
            SecondaryButton("رفض", { answer(false) }, enabled = !busy, fill = true)
        }
    }

    // نافذة عرض الباقة الاحترافية: أول ما يفتح التطبيق على القائمة، لغير المشتركين، ومرة كل يومين بالكثير
    var offer by remember { mutableStateOf(false) }
    LaunchedEffect(screen, profile?.loaded, profile?.isPro, gated) {
        val p = profile ?: return@LaunchedEffect
        if (screen == Route.Menu && !gated && p.loaded && p.proAccess && !p.isPro && !p.unlimited && invite == null &&
            System.currentTimeMillis() - com.majlisk.app.data.Prefs.offerShownAt > 2 * 24 * 60 * 60 * 1000L) {
            com.majlisk.app.data.Prefs.offerShownAt = System.currentTimeMillis()
            offer = true
        }
    }
    if (offer && update == null) ProOfferDialog(onSubscribe = { offer = false; screen = Route.Pro }, onDismiss = { offer = false })

    // الملف الشخصي للاعب ولوحة المتصدرين وإعلان الرقم القياسي: فوق أي شاشة
    Players.tableId = if (screen == Route.Table && !com.majlisk.app.data.LocalTable.isLocal(tableId)) tableId else null
    if (signedIn && !gated) PlayersOverlay()
    // التنبيهات (من الجرس) ودعوة البطولة: فوق أي شاشة، حتى الطاولة
    if (signedIn && !gated) NotesOverlay()

    if (confirmExit) {
        ConfirmDialog(
            title = "الخروج من مجلسك", message = "هل تريد الخروج من مجلسك؟", confirm = "خروج",
            onConfirm = { confirmExit = false; MainActivity.current?.finish() },
            onCancel = { confirmExit = false },
        )
    }
}

/**
 * حجم الخط يكبر مع إعداد الجوال، بحد أعلى حتى ما تخرب الشاشة:
 * التطبيق كله لين ١٫٦ ضعف، والطاولة وقائمة الألعاب (مساحتها محدودة) لين ١٫٢٥
 */
@androidx.compose.runtime.Composable
fun FontCap(max: Float, content: @androidx.compose.runtime.Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    if (d.fontScale <= max) { content(); return }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, max),
        content = content,
    )
}
