package com.majlisk.app.table

import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentHeight
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.addOutline
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.key
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Sounds
import com.majlisk.app.data.TableConnection
import com.majlisk.app.data.gameTitle
import com.majlisk.app.model.Bid
import com.majlisk.app.model.Card
import com.majlisk.app.model.GameView
import com.majlisk.app.model.PlayedCard
import com.majlisk.app.model.TableView
import com.majlisk.app.model.sortHand
import com.majlisk.app.model.teamOf
import com.majlisk.app.net.jsonOf
import com.majlisk.app.ui.Body
import com.majlisk.app.ui.ConfirmDialog
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.Screen
import com.majlisk.app.ui.SecondaryButton
import com.majlisk.app.ui.Title
import com.majlisk.app.voice.Voice
import com.majlisk.app.voice.VoiceButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** كم تبقى الأكلة المكتملة ظاهرة قبل أن تذهب لصاحبها */
internal const val TRICK_HOLD_MS = 1500L
/** كم يبقى اسم الورقة اللي انتقل لها المؤشر بعد حركتك مخفياً (حتى تُقرأ إعلانات اللعب) */

@Composable
fun TableScreen(tableId: String, uid: String, exit: () -> Unit) {
    // أصوات اللعب تُشغَّل من الاتصال نفسه، فتستمر والتطبيق في الخلفية ما دمت في الطاولة
    // طاولة البطولة الجاية: الاتصال جاهز من قبل (TablePrewarm)، فتطلع على طول بدون شاشة تحميل
    val conn = remember(tableId) {
        val pre = com.majlisk.app.data.TablePrewarm.take(tableId)
        (pre ?: TableConnection(tableId)).also { c ->
            val s = GameSoundTracker(); val o = OtherGameSounds(); val k = CardsGameSounds()
            c.onState = { v -> s.update(v); o.update(v); k.update(v) }; c.myUid = uid
            if (pre == null) c.start() else c.view.value?.let { v -> s.update(v); o.update(v); k.update(v) }
        }
    }
    DisposableEffect(conn) { onDispose { conn.stop(); Voice.dispose(); Sounds.leftTable() } }
    // غير المشترك: نفس تصميم طاولة المشترك (الأزرار المرتفعة والنتيجة والميكروفون) بألوان مظهر تطبيقه بس
    DisposableEffect(Unit) {
        com.majlisk.app.ui.UiTheme.inTable = true; com.majlisk.app.ui.Palette.goldMode = true
        onDispose {
            com.majlisk.app.ui.UiTheme.inTable = false
            com.majlisk.app.ui.Palette.goldMode = com.majlisk.app.data.Session.profile.value?.isPro == true || com.majlisk.app.ui.UiTheme.free > 0
        }
    }
    // الشاشة لا تنطفئ ما دمت في الطاولة (انطفاؤها يقطع الاتصال والمحادثة الصوتية)
    val window = (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)?.window
    HowToViewer()
    DisposableEffect(window) {
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // الشاشة ما تنطفي طول ما التطبيق مفتوح (حتى برا الطاولة)، فما نرجّعها هنا
        onDispose { }
    }
    // العودة للتطبيق (بعد مكالمة أو تطبيق آخر): نعيد الاتصال فوراً
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { conn.reconnectNow(); Voice.onResume() } }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // نحفظ أنك في هذه الطاولة (كل 10 ثوانٍ): إن أُغلق التطبيق وفُتح خلال دقيقة يرجعك لها
    LaunchedEffect(tableId) {
        while (true) {
            com.majlisk.app.data.Prefs.lastTable = tableId
            com.majlisk.app.data.Prefs.lastTableAt = System.currentTimeMillis()
            kotlinx.coroutines.delay(10_000)
        }
    }
    val view by conn.view.collectAsState()
    val connected by conn.connected.collectAsState()
    val closed by conn.closed.collectAsState()
    val kicked by conn.kicked.collectAsState()
    val joinRequest by conn.joinRequest.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    /** الصفحة اللي تنفتح عليها القائمة (من إجراءات قارئ الشاشة على زر القائمة) */
    var menuStart by remember { mutableStateOf(TableMenuStart.Main) }
    /** الضغط على اسم لاعب: القائمة تنفتح على خياراته (صداقة، إبلاغ…) */
    var menuMember by remember { mutableStateOf<String?>(null) }
    /** حالة المحادثة الصوتية (لإجراء «الانضمام/مغادرة المحادثة الصوتية» على زر القائمة) */
    val voiceState by Voice.state.collectAsState()
    val proNow = com.majlisk.app.data.Session.profile.collectAsState().value?.isPro == true
    val tappedPlayer by PlayerMenu.open
    // البطولات: لاعبين المباراة ما يكتمون بعض (لو كاتم واحد منهم من قبل، يسمعه في المباراة)
    val tourNow = view?.tour
    LaunchedEffect(tourNow?.player, tourNow?.seats) {
        com.majlisk.app.data.Mutes.exempt = if (tourNow?.player == true) tourNow.seats.toSet() else emptySet()
    }
    DisposableEffect(Unit) { onDispose { com.majlisk.app.data.Mutes.exempt = emptySet() } }
    LaunchedEffect(tappedPlayer) { tappedPlayer?.let { menuMember = it; menuOpen = true; PlayerMenu.open.value = null } }
    var historyOpen by remember { mutableStateOf(false) }
    var timerOpen by remember { mutableStateOf(false) }
    var dominoLogOpen by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var chatOpen by remember { mutableStateOf(false) }
    val chatMode by com.majlisk.app.data.ChatSettings.mode.collectAsState()

    // زر الرجوع في الجهاز يفتح قائمة الطاولة (ومنها المغادرة) بدل الخروج المفاجئ
    BackHandler(enabled = kicked == null && !closed) { menuOpen = true }

    // طردك المالك: تطلع على طول للصفحة الرئيسية (ومن المحادثة الصوتية) بدون أي نافذة
    if (kicked != null) {
        LaunchedEffect(Unit) { Voice.leave(quiet = true); exit() }
        return
    }
    if (closed && conn.closedHome) {
        LaunchedEffect(Unit) { Voice.leave(quiet = true); com.majlisk.app.data.Prefs.lastTable = null; exit() }
        return
    }
    if (closed) {
        Screen {
            Title("أُغلقت الطاولة")
            Body("لم يبق أحد على الطاولة، فأُغلقت تلقائياً.")
            PrimaryButton("العودة للقائمة الرئيسية", exit)
        }
        return
    }
    val v = view
    if (v == null) {
        Screen {
            com.majlisk.app.ui.TopBar("الطاولة", onBack = exit)
            CircularProgressIndicator(color = Palette.gold)
            Body(if (connected) "جارٍ التحميل…" else "جارٍ الاتصال بالطاولة…")
        }
        return
    }

    // كل من يدخل الطاولة ينضم للمحادثة الصوتية مستمعاً، وميكروفونه مقفل حتى يفتحه بنفسه
    // نغمة الانضمام يسمعها المنضم نفسه أول ما تفتح الطاولة (الموجودون يسمعونها من إعلان الخادم)
    // المحادثة الصوتية ما تدخلها تلقائياً: اللي يبيها يضغط ضغطة مطولة على زر الميكروفون
    LaunchedEffect(tableId) { Sounds.tableJoin() }
    // تغيّرت اللعبة داخل الطاولة (مو أول ما تدخل)
    val kindNow = v.kind
    // ورق الطاولة يتبع مظهر لعبتها (كل لعبة ورق لها وجه وإطار لحالها)
    com.majlisk.app.data.Look.current = kindNow
    var lastKind by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(kindNow) { if (lastKind != null && lastKind != kindNow) Sounds.gameChange(); lastKind = kindNow }
    // ميداليات الشهر للاعبين الجالسين في لعبة الطاولة (تطلع على صورهم)
    val medalUids = v.seats.mapIndexedNotNull { i, s -> if (s != null && s.isBot != true) v.seatUids.getOrNull(i) else null }.filter { it.isNotEmpty() }
    LaunchedEffect(medalUids, kindNow) {
        if (com.majlisk.app.data.LocalTable.isLocal(v.id) || medalUids.isEmpty()) { com.majlisk.app.ui.TableMedals.map.clear(); return@LaunchedEffect }
        runCatching { com.majlisk.app.ui.Players.tableMedals(medalUids, kindNow) }.onSuccess { m ->
            com.majlisk.app.ui.TableMedals.map.clear(); com.majlisk.app.ui.TableMedals.map.putAll(m)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.majlisk.app.ui.TableMedals.map.clear(); com.majlisk.app.ui.TableMedals.levels.clear() } }
    // المستوى في باقي الألعاب: شارة تحت صورة كل لاعب (البلوت له بطاقته)
    LaunchedEffect(v.kind, v.levels, v.seatUids) {
        val m = if (v.kind == "baloot") emptyMap() else v.levels.mapNotNull { (seat, lv) -> v.seatUids.getOrNull(seat)?.takeIf { it.isNotEmpty() && !it.startsWith("bot-") }?.let { it to lv } }.toMap()
        if (com.majlisk.app.ui.TableMedals.levels.toMap() != m) { com.majlisk.app.ui.TableMedals.levels.clear(); com.majlisk.app.ui.TableMedals.levels.putAll(m) }
    }
    androidx.compose.runtime.DisposableEffect(v.quick != null) { com.majlisk.app.ui.Players.noInvite = v.quick != null; onDispose { com.majlisk.app.ui.Players.noInvite = false } }
    // انتقلت ملكية الطاولة (مو أول ما تدخل)
    val ownerNow = v.ownerUid
    var lastOwner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ownerNow) { if (lastOwner != null && lastOwner != ownerNow && ownerNow.isNotEmpty()) Sounds.ownerChange(); if (ownerNow.isNotEmpty()) lastOwner = ownerNow }
    // متابعة المنضمين للمحادثة الصوتية صارت في اتصال الطاولة نفسه (تشتغل والتطبيق في الخلفية)

    // قارئ الشاشة يحفظ نسخة من العنصر اللي هو عليه (اسمه وإجراءاته): مع كل تغيّر في الطاولة نقول له يمسحها،
    // فالإجراءات تطلع جديدة وهو في مكانه (بدون نطق)
    val host = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(v) { if (Announcer.readerOn) { delay(250); com.majlisk.app.a11y.freshen(host) } }

    val leave = { conn.send("leave"); exit() }

    // ترتيب واحد لكل الألعاب: الدردشة والميكروفون علامات ثابتة فوق، واسم الطاولة والمالك سطر صغير فوق النقاط،
    // وتحت: أوراقك وبعدها لوحة الأزرار
    val chess = v.cards?.chess != null && v.hasGame

    // إيماءات اللعبة تشتغل في أي مكان في شاشة الطاولة
    Box(Modifier.fillMaxSize().tableGestureArea()) {
        Screen(fill = true, scroll = false, backdrop = com.majlisk.app.data.Look.bgColors(v.kind)) {
            // سطر واحد دايماً: لو طال (اسم المالك طويل) يصغر الخط على قده، فما ينزل سطر ثاني ويحرك الطاولة.
            // يبدأ بـ13 ويصغر لين يكفي (ما يرسم إلا بعد ما يكفي، فما يرمش)
            // وكل شي مكانه ثابت: القفل في أول السطر (مكانه محجوز لو الطاولة مفتوحة)، والكلام يبدأ بعده دايماً من نفس النقطة
            val headline: @Composable (Modifier) -> Unit = { m ->
                // الطاولة مقفلة (بكلمة مرور) أو خاصة: وش ينقرأ، وفاضي لو مفتوحة
                val lock = if (conn.local || v.wait != null || v.tour != null || v.quick != null) "" else if (v.pinned) "مقفلة بكلمة مرور" else if (v.isPrivate) "طاولة خاصة" else ""
                // اسم اللعبة الأساسي بس (بدون فرق/كمبلكس)، واسم الطاولة بين قوسين لو المالك سمّاها، والمالك:
                // «تريكس (سهرة الخميس) — المالك فلان». يتحدث أول ما يتغير المالك أو الاسم
                val headText = if (v.wait != null) "🏆 ${v.wait.name}" else if (v.tour != null) "🏆 ${v.tour.name} — ${v.tour.label} · 👁 ${v.tour.watchers}" else if (v.quick != null) "⚡ ${gameTitle(v.kind, null)} — اللعب السريع" else "${gameTitle(v.kind, null)}${if (v.title.isNotEmpty()) " (${v.title})" else ""}${if (v.ownerName.isNotEmpty()) " — المالك ${v.ownerName}" else ""}"
                var headSize by remember(headText) { mutableStateOf(12f) }
                var headReady by remember(headText) { mutableStateOf(false) }
                val spoken = com.majlisk.app.i18n.tr(headText + if (lock.isEmpty()) "" else "، $lock")
                Row(m.clearAndSetSemantics { contentDescription = spoken; heading() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                androidx.compose.material3.Icon(TableIcons.lock, null, Modifier.size(15.dp).alpha(if (lock.isEmpty()) 0f else 1f), tint = Palette.gold)
                Text(
                    headText,
                    color = Palette.textDim,
                    fontSize = headSize.sp, maxLines = 1, softWrap = false,
                    onTextLayout = { r -> if (r.hasVisualOverflow && headSize > 6f) headSize -= 0.5f else headReady = true },
                    modifier = Modifier.weight(1f).drawWithContent { if (headReady) drawContent() },
                    textAlign = TextAlign.Start,
                )
                }
            }
            Row(
                // البلوت: شريط فوق له خلفية من طرف الشاشة لطرفها وخط ذهبي تحته (يتلون مع الثيم)
                (if (v.kind == "baloot" && v.game != null) Modifier.drawBehind {
                    val bleed = 24.dp.toPx(); val down = 6.dp.toPx()
                    drawRect(Palette.green800.copy(alpha = 0.92f), androidx.compose.ui.geometry.Offset(-bleed, -120.dp.toPx()), androidx.compose.ui.geometry.Size(size.width + bleed * 2, size.height + 120.dp.toPx() + down))
                    drawRect(Palette.gold.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(-bleed, size.height + down), androidx.compose.ui.geometry.Size(size.width + bleed * 2, 1.5.dp.toPx()))
                } else Modifier),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                // قارئ الشاشة: الإجراءات تفتح الصفحة المطلوبة على طول (بدون ما تدخل القائمة)
                // الإجراءات على الزر نفسه (كانت على غلاف حوله، فيصير عنصر فاضي ما يفتح القائمة)
                // القائمة: علامة ثلاث نقاط بس (بمقاس الدردشة والميكروفون)، فتاخذ مكان أقل وتكبر النتيجة
                val openMenu = { menuStart = TableMenuStart.Main; menuOpen = true }
                Box(Modifier.clickable(onClick = openMenu).clearAndSetSemantics {
                    contentDescription = com.majlisk.app.i18n.tr("القائمة"); role = androidx.compose.ui.semantics.Role.Button; onClick { openMenu(); true }
                    // كل اللي في القائمة (حسب صلاحيتك: مالك أو منضم)
                    val owner = v.ownerUid == uid
                    val open = { s: TableMenuStart -> menuMember = null; menuStart = s; menuOpen = true; true }
                    customActions = listOfNotNull(
                        com.majlisk.app.i18n.A11yAction("اللاعبون") { open(TableMenuStart.Players) },
                        howToUrl(v.kind)?.let { url -> com.majlisk.app.i18n.A11yAction("كيفية اللعب") { HowTo.url = url; true } },
                        if (owner && v.playing && v.kind != "chess" && v.allPro && proNow) com.majlisk.app.i18n.A11yAction("المؤقت") { timerOpen = true; true } else null,
                        if (v.tour == null && owner && !conn.local) com.majlisk.app.i18n.A11yAction("دعوة صديق") { open(TableMenuStart.Invite) } else null,
                        if (!conn.local) com.majlisk.app.i18n.A11yAction("الأصدقاء") { open(TableMenuStart.Friends) } else null,
                        if (!conn.local) com.majlisk.app.i18n.A11yAction("مشاهدة إعلان") { com.majlisk.app.data.Ads.watch(); true } else null,
                        if ((v.tour == null || !v.tour.player || v.tour.voice) && !conn.local) com.majlisk.app.i18n.A11yAction(if (voiceState.joined) "مغادرة المحادثة الصوتية" else "الانضمام للمحادثة الصوتية") {
                            if (voiceState.joined) Voice.leave() else Voice.join(v.id, uid, Voice.Mode.Manual); true
                        } else null,
                        com.majlisk.app.i18n.A11yAction("الإعدادات") { open(TableMenuStart.Settings) },
                        if (v.pinnedOwner) com.majlisk.app.i18n.A11yAction("من يمكنه رؤية الطاولة") { open(TableMenuStart.Viewers) } else null,
                        if (v.pinnedOwner) com.majlisk.app.i18n.A11yAction("تغيير كلمة المرور") { open(TableMenuStart.Password) } else null,
                        if (owner) com.majlisk.app.i18n.A11yAction("تغيير اللعبة") { open(TableMenuStart.ChangeGame) } else null,
                        if (owner && (v.hasGame || v.seats.any { it != null })) com.majlisk.app.i18n.A11yAction("إيقاف اللعبة") { open(TableMenuStart.Stop) } else null,
                        com.majlisk.app.i18n.A11yAction("مغادرة الطاولة") { confirmLeave = true; true },
                    )
                }) { TableIcon(TableIcons.more, Palette.goldSoft, size = 36.dp) }
                // مكان زر «السجل» محجوز دائماً (في الألعاب اللي ما فيها سجل يبقى مكانه فاضي ومخفي)
                // فزر القائمة واسم الطاولة ما يتحركون لما تتغير اللعبة أو تبدأ
                when {
                    v.kind == "baloot" -> LogButton { historyOpen = true }
                    v.domino != null -> LogButton { dominoLogOpen = true }
                    chess -> {}
                    else -> Box(Modifier.alpha(0f).clearAndSetSemantics { }) { LogButton {} }
                }
                // الدردشة والميكروفون علامات بس، فوق في الزاوية
                // الشطرنج: الدور بين القائمة والعلامات (فما ياخذ سطر من مساحة الرقعة)
                if (chess) FitText(v.cards?.status.orEmpty().ifEmpty { " " }, 14f, Palette.goldSoft, Modifier.weight(1f).semantics { heading() }, bold = true)
                // البلوت: النقاط بين الأزرار فوق (لنا ولهم وتحتها 152)
                else if (v.game != null && v.kind == "baloot") BalootTopScore(v, v.game, Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                if (conn.local) {
                    NetPill("الدردشة", TableIcons.chat)
                    NetPill("المحادثة الصوتية", TableIcons.mic)
                } else {
                    if (v.tour?.chat != false && chatMode != com.majlisk.app.data.ChatMode.OFF) ChatButton(conn) { chatOpen = true; conn.chatOpen = true }
                    if (v.tour == null || !v.tour.player || v.tour.voice) VoiceButton(v.id, uid)
                }
            }
            // العلامات فوق: اسم الطاولة والمالك سطر صغير فوق النقاط على طول
            // ارتفاعه ثابت مهما صغر الخط (كان يتغير مع طول الاسم فيتحرك اللي تحته)
            headline(Modifier.fillMaxWidth().layout { m, c -> val p = m.measure(c); val h = 1.dp.roundToPx(); layout(p.width, h) { p.place(0, (h - p.height) / 2) } })

            // اللودو في منتصف الشاشة: مسافة فوقها مثل اللي تحتها
            // (الجاكارو تملأ المساحة كلها بنفسها)
            if (v.hasGame && v.ludo != null) Spacer(Modifier.weight(1f))
            when {
                // صفحة المقاعد تتمرر داخل مكانها، والدردشة والميكروفون ثابتين فوق
                !v.hasGame -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (v.wait != null) WaitRoom(v, uid) else if (v.tour != null) TourLobby(v, uid, conn) else if (v.quick != null) QuickWait(v, v.quick, conn) { leave() } else SeatsLobby(v, uid, conn)
                }
                // الدومينو: الطاولة تملأ المساحة الباقية بالضبط (صفحة وحدة بدون تمرير)
                v.domino != null -> DominoBoard(v, v.domino, conn, v.ownerUid == uid, Modifier.weight(1f)) { dominoLogOpen = true }
                v.jackaroo != null -> JackarooBoard(v, v.jackaroo, conn, v.ownerUid == uid, Modifier.weight(1f))
                v.ludo != null -> LudoBoard(v, v.ludo, conn, v.ownerUid == uid)
                // ألعاب الورق الجديدة: لوحة وحدة للأربع، تملأ المساحة الباقية
                v.cards != null -> CardsBoard(v, v.cards, conn, v.ownerUid == uid, Modifier.weight(1f))
                v.game != null -> BalootBoard(v, v.game, uid, conn, Modifier.weight(1f))
            }
            // اللودو والدومينو: الباقي من المساحة تحت الطاولة
            if (v.hasGame && v.domino == null && v.cards == null && v.jackaroo == null && v.game == null) Spacer(Modifier.weight(1f))
            // الدومينو: قطعك وتحتها أزرارك
            v.domino?.let { DominoHand(v, it, conn) { dominoLogOpen = true } }
            // اللودو مع قارئ الشاشة: اختيار الرقم والحجر عائم آخر الشاشة (ما يحرك الطاولة)
            v.ludo?.let { LudoFloatingChoices(v, it, conn) }
        }
        // الفقاعة: آخر رسالة لحظات تحت علامة الدردشة فوق، عشان ما تغطي الأزرار ولا الأوراق
        if (!chatOpen) ChatToast(conn, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(top = 50.dp))
        // اللعب السريع خلص: العب مرة ثانية أو خروج
        if (v.quick?.phase == "over" && v.mySeat != null) QuickOver(v.quick, conn, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 12.dp)) { leave() }
        // تنبيه لحظة (مثل حظر المطوّر من الدردشة أو الصوت أو القيد)
        NoticeBanner(Modifier.align(Alignment.TopCenter).padding(top = 100.dp))
        TipBanner(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 72.dp))
        // انقطع الاتصال: تنبيه طافي فوق الشاشة (كان سطر داخل الصفحة يدف الطاولة والأوراق لتحت)
        if (!connected) Note("انقطع الاتصال — جارٍ إعادة المحاولة…", Modifier.align(Alignment.TopCenter).padding(top = 60.dp)
            .background(Palette.green900.copy(alpha = 0.92f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
    }
    // شاشة النقاط بين الجولتين
    v.game?.let { g -> RoundResultLayer(v, g, demo = com.majlisk.app.BuildConfig.DEBUG && tableId.startsWith("demo:")) }
    // القيد الحر: شاشة المسجّل، و«فلان يسجّل» للباقين، وبطاقة النتيجة
    v.game?.let { g -> FreeQaidLayer(v, g, demo = com.majlisk.app.BuildConfig.DEBUG && tableId.startsWith("demo:")) { conn.send(jsonOf("type" to "action", "action" to it)) } }
    if (chatOpen) ChatDialog(conn) { chatOpen = false; conn.chatOpen = false }
    // طاولة بدون نت ورجع النت: نسأله يطلع للرئيسية (يلعب مع أخوياك) أو يكمل (ما يبان متصل لين يطلع)
    if (conn.local) {
        val online by com.majlisk.app.data.Net.online.collectAsState()
        var asked by remember { mutableStateOf(false) }
        if (online && !asked) {
            LaunchedEffect(Unit) { Announcer.announce("رجع الإنترنت") }
            com.majlisk.app.ui.MajliskDialog("رجع الإنترنت", { asked = true }, onBack = { asked = true }) {
                Body("تبي تطلع من الطاولة وترجع للرئيسية عشان تلعب مع أخوياك؟")
                com.majlisk.app.ui.PrimaryButton("نعم", { asked = true; leave() })
                com.majlisk.app.ui.SecondaryButton("لا", { asked = true }, fill = true)
            }
        }
    }

    if (historyOpen) HistoryDialog(v.history) { historyOpen = false }
    if (timerOpen) com.majlisk.app.ui.MajliskDialog("إعدادات المباراة", { timerOpen = false }) {
        Note("تقدر تغيّر وقت الدور أو توقفه والمباراة شغالة.")
        TURN_LIMITS.forEach { s ->
            val cur = v.clockLimit == s
            if (cur) PrimaryButton("✓ ${turnLimitLabel(s)}", { timerOpen = false }, description = "${turnLimitLabel(s)}، الحالي")
            else SecondaryButton(turnLimitLabel(s), { timerOpen = false; conn.send("turnLimit", "turnLimit" to s) }, fill = true)
        }
        if (v.game != null) Note("🔒 إعلان المشاريع ${if (v.manualProjects) "يدوي" else "تلقائي"}، والقيد والقطع ${if (v.qaid) "مفعّل" else "مو مفعّل"}: ينضبطون قبل بداية المباراة بس.")
    }
    if (dominoLogOpen && v.domino != null) DominoLogDialog(v.domino) { dominoLogOpen = false }
    // طلب انضمام لطاولتك الخاصة من صديق
    joinRequest?.let { (rid, rname) ->
        val answer = { a: String -> conn.send(jsonOf("type" to "joinAnswer", "uid" to rid, "answer" to a, "accept" to (a == "accept"))); conn.joinRequest.value = null }
        // نافذة في منتصف الشاشة (بنفس شكل التطبيق): فلان طلب الانضمام
        // قبول: يدخل على طول؛ تجاهل: يبقى طلبه معلّق 5 دقائق؛ رفض: ما يقدر يدخل أو يطلب نصف ساعة
        com.majlisk.app.ui.MajliskDialog("$rname طلب الانضمام", { answer("ignore") }) {
            com.majlisk.app.ui.PrimaryButton("قبول", { answer("accept") })
            com.majlisk.app.ui.SecondaryButton("تجاهل", { answer("ignore") }, fill = true)
            com.majlisk.app.ui.DangerButton("رفض", { answer("reject") })
        }
    }
    // المالك المشترك في الباقة الاحترافية: إعداد المؤقت والمباراة شغالة (داخل القائمة)
    val canTimer = v.ownerUid == uid && v.playing && v.kind != "chess" && v.allPro && com.majlisk.app.data.Session.profile.collectAsState().value?.isPro == true
    if (menuOpen && !confirmLeave) TableMenu(v, uid, conn, onLeave = { confirmLeave = true }, onClose = { menuOpen = false; menuMember = null }, start = menuStart,
        onTimer = if (canTimer) ({ menuOpen = false; timerOpen = true }) else null, member = menuMember)
    if (confirmLeave) {
        ConfirmDialog(
            "مغادرة الطاولة",
            if (v.playing && v.mySeat != null) "المباراة جارية — سيحل روبوت مكانك. هل تريد المغادرة؟" else "هل تريد مغادرة الطاولة؟",
            "مغادرة",
            onConfirm = { confirmLeave = false; leave() },
            onCancel = { confirmLeave = false; menuOpen = false },
        )
    }
}

@Composable
internal fun BalootBoard(v: TableView, g: GameView, uid: String, conn: TableConnection, area: Modifier) {
    val mySeat = v.mySeat
    val me = mySeat ?: 0
    val myTeam = teamOf(me)
    val isOwner = v.ownerUid == uid
    val act: (org.json.JSONObject) -> Unit = { conn.send(jsonOf("type" to "action", "action" to it)) }

    // بعد آخر ورقة في الأكلة: نبقي الأوراق الأربع ظاهرة لحظة قبل أن تذهب لصاحبها
    // الحساب فوري في نفس الإطار (بدون انتظار تأثير جانبي)، فما تختفي أوراق الأكلة وترجع
    var releasedTrick by remember { mutableStateOf(g.trickNo) }
    LaunchedEffect(g.trickNo) {
        val n = g.trickNo
        delay(TRICK_HOLD_MS)
        releasedTrick = n
    }
    // (التسجيلة تنهي الصكة على طول: ما نرجّع أوراق الأكلة اللي قبل)
    val shownTrick: List<PlayedCard> = if (g.trick.isEmpty() && g.trickNo > 0 && releasedTrick != g.trickNo && g.qaidCorrect == null) (g.lastTrick ?: g.trick) else g.trick
    val text = BalootText(v, g, shownTrick)

    // إعلان "دورك" عند بداية كل دور (حتى لو جاك الدور مرتين ورا بعض، مثل لما تاكل الأكلة)
    var lastTurn by remember { mutableStateOf<String?>(null) }
    val turnNow = turnKey(g)
    LaunchedEffect(turnNow) {
        val starts = turnNow != null && turnNow != lastTurn
        lastTurn = turnNow
        // الجرس أولاً، ثم "دورك" بعد لحظة: قارئ الشاشة يخفض الأصوات وهو يتكلم فكان يغطي الجرس
        // صوت "دورك" المنطوق يكفي؛ قارئ الشاشة يعلنها فقط إذا كان الصوت مطفأ (الكتم العام)
        if (starts && com.majlisk.app.data.Prefs.muted) Announcer.announceGame("دورك")
    }

    val reads = mapOf(
        SwipeDir.Left to { Announcer.announceNow(text.trick()) },
        SwipeDir.Right to { val c = text.contract(); if (c.isNotEmpty()) Announcer.announceNow(c) },
        // من تحت لفوق = الدور عند مين (مثل باقي الألعاب)، ومن فوق لتحت = المشاريع
        SwipeDir.Up to { Announcer.announceNow(text.turn()) },
        SwipeDir.Down to { Announcer.announceNow(text.projects()) },
    )

    // النقاط: جملة واحدة كاملة لقارئ الشاشة
    val us = g.scores.getOrElse(myTeam) { 0 }
    val them = g.scores.getOrElse(1 - myTeam) { 0 }
    // المشاهد: بدل "لنا ولهم" أسماء كل فريق
    val teamName = { t: Int -> "${text.name(t)} و${text.name(t + 2)}" }
    val usLabel = if (mySeat == null) teamName(0) else "لنا"
    val themLabel = if (mySeat == null) teamName(1) else "لهم"
    // نهاية المباراة: النتيجة وزر المباراة الجديدة في نافذة فوق الطاولة (ما تغيّر طول الشاشة ولا تحرك شي)
    val matchOver: @Composable (Modifier) -> Unit = { m ->
        if (g.phase == "matchOver" && g.outcomeStatus == "won") Column(
            m.wrapContentSize(unbounded = true).widthIn(max = 300.dp)
                .background(Color(0xEE0B1A14), RoundedCornerShape(18.dp))
                .border(1.5.dp, Palette.gold, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // المشاهد: اسم الفريق الفائز بس (بلا «فريقك»)
            Text(if (mySeat == null) "فاز فريق ${teamName(g.outcomeWinner ?: 0)}" else if (g.outcomeWinner == myTeam) "🎉 فاز فريقك!" else "فاز الفريق الآخر", color = Palette.goldSoft,
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (isOwner) NewMatchButton("مباراة جديدة", v, conn)
        }
    }
    // مؤشر قارئ الشاشة: بعد ما تلعب ورقة ينتقل لكلمة «أوراقك»، وأزرار الشراء لما تختفي ينتقل لأوراقك
    val hand = if (mySeat != null) sortHand(g.myHand) else emptyList()
    // البلوت مع إعلان المشاريع يدوي: لما تلعب الورقة الثانية من الشايب والبنت (الحكم) يسألك تعلن بلوت أو لا
    var balootAsk by remember { mutableStateOf<Card?>(null) }
    // يلعب الورقة (ولو النار مشتعلة: تنرمى بقوة، والخادم يخصم ٣٠ عملة)
    val sendPlay = { c: Card ->
        if (BalootFx.fireArmed && v.kind == "baloot") {
            BalootFx.fireArmed = false
            BalootFx.mineSlam = true
            act(jsonOf("type" to "play", "card" to c.toJson(), "fire" to true))
        } else { BalootFx.mineSlam = false; act(jsonOf("type" to "play", "card" to c.toJson())) }
    }
    val playCard = { c: Card ->
        val ct = g.contract
        if (g.actions.canBaloot && ct?.mode == "hokm" && c.suit == ct.trump && (c.rank == "K" || c.rank == "Q")) balootAsk = c
        else sendPlay(c)
    }
    balootAsk?.let { c ->
        com.majlisk.app.ui.MajliskDialog("إعلان مشروع بلوت؟", { balootAsk = null }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("نعم", {
                    balootAsk = null
                    act(jsonOf("type" to "declareBaloot"))
                    sendPlay(c)
                }, modifier = Modifier.weight(1f))
                SecondaryButton("لا", {
                    balootAsk = null
                    sendPlay(c)
                }, modifier = Modifier.weight(1f), fill = true)
            }
        }
    }
    // كل ورقة عنصر لحالها (تتنقل بينها يمين ويسار)، بس العنصر مربوط بمكانه في اليد مو بالورقة:
    // لما تلعب ورقة يبقى مكانها (ويصير فيه الورقة اللي جنبها) فالمؤشر ما يقفز
    val slotFocus = remember { mutableMapOf<Int, FocusRequester>() }
    val focusSlot: (Int) -> Unit = { i ->
        slotFocus[i]?.let { fr -> if (Announcer.readerOn) { Announcer.interruptNextEvents(); runCatching { fr.requestFocus() } } }
    }
    val focusCard: (Card?) -> Unit = { c -> if (c != null) focusSlot(hand.size - 1) }
    // لعبت آخر ورقة في اليد (مكانها يختفي): المؤشر للمكان اللي قبله
    var playedPos by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(hand.size) {
        val p = playedPos ?: return@LaunchedEffect
        playedPos = null
        if (p >= hand.size && hand.isNotEmpty()) { delay(50); focusSlot(hand.size - 1) }
    }
    // بعد ما تضغط زر شراء/دبل يختفي: المؤشر يروح لأوراقك (ما ينط فوق ولا تحت)
    // pending: (null، الورقة اللي يروح لها المؤشر)
    var pending by remember { mutableStateOf<Pair<String?, String>?>(null) }
    LaunchedEffect(hand.map(::cardKey), g.actions.bids.size, g.actions.doubleLabel, g.actions.chooseLock) {
        val p = pending ?: return@LaunchedEffect
        if (p.first != null && hand.any { cardKey(it) == p.first }) return@LaunchedEffect
        pending = null
        delay(60)
        focusCard(hand.firstOrNull { cardKey(it) == p.second })
    }
    val toHand = { hand.lastOrNull()?.let { pending = null to cardKey(it) }; Unit }
    // إجراءات قارئ الشاشة على أوراقك (والمؤشر على أي ورقة): نفس أزرار الشراء والدبل الظاهرة الحين
    val cardActions = buildList {
        g.actions.bids.forEach { b -> add((if (b.type == "pass" && g.bidRound == 2) "ولا" else b.label) to { act(jsonOf("type" to "bid", "bid" to b.raw)) }) }
        // الدبل: «بس» أول خيار و«دبل» الثاني
        if (g.actions.canPassDouble) add("بس" to { act(jsonOf("type" to "doublePass")) })
        g.actions.doubleLabel?.let { add(it to { act(jsonOf("type" to "double")) }) }
        if (g.actions.canSawa) add("سوا" to { act(jsonOf("type" to "sawa")) })
        if (g.actions.canProject && v.manualProjects) add("مشروع" to { act(jsonOf("type" to "declareProject")) })
        // القيد: إعلان المشروع بالإيماءة (سحب لفوق أو تحت على أوراقك)
        g.actions.declareKinds.forEach { k -> add("مشروع ${PROJECT_KIND_NAMES[k] ?: k}" to { act(jsonOf("type" to "declareKind", "kind" to k)) }) }
        if (g.actions.canShowProject) add("فرش المشروع" to { if (v.pickProject) ProjectPick.open = true else act(jsonOf("type" to "showProject")) })
        if (g.actions.waraqDecision) add("بس" to { act(jsonOf("type" to "waraq", "call" to false)) })
        if (g.actions.canWaraq) add("ورق" to { act(jsonOf("type" to "waraq", "call" to true)) })
        if (g.actions.chooseLock) {
            add("مقفل" to { act(jsonOf("type" to "doubleLock", "locked" to true)) })
            add("مفتوح" to { act(jsonOf("type" to "doubleLock", "locked" to false)) })
        }
    }
    // كل الأزرار (الشراء، الدبل، التسجيلة، المشاريع، ورق): w تعطي كل مجموعة نصيبها من العرض
    val buttons: @Composable (w: (Float) -> Modifier) -> Unit = { w ->
    // أزرار المزايدة
        if (g.actions.bids.isNotEmpty()) {
            // صف واحد جنب بعض (ما ينزل لسطر ثاني فالطاولة والأوراق ما تتحرك)
            Row(w(g.actions.bids.size.toFloat()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                g.actions.bids.forEach { b ->
                    // اللفة الثانية: "ولا" بدل "بس"
                    val primary = b.type != "pass"
                    com.majlisk.app.ui.RaisedButton(
                        if (b.type == "pass" && g.bidRound == 2) "ولا" else b.label, { toHand(); act(jsonOf("type" to "bid", "bid" to b.raw)) }, Modifier.weight(if (b.type == "hokm") 1.4f else 1f),
                        base = if (primary) com.majlisk.app.ui.Palette.gold else com.majlisk.app.ui.Palette.green700,
                        content = if (primary) com.majlisk.app.ui.Palette.green900 else com.majlisk.app.ui.Palette.text,
                        border = if (primary) null else com.majlisk.app.ui.Palette.gold,
                        minHeight = 48.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp), fontSize = 17.sp, maxLines = 1,
                    )
                }
            }
        }
        // الدبل: الضغطة تعلن الدبل فوراً للجميع، ثم يختار صاحبه مقفل أو مفتوح
        if (g.actions.doubleLabel != null || g.actions.canPassDouble) {
            Row(w(2f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // «بس» يمين و«دبل» يسار
                if (g.actions.canPassDouble) SecondaryButton("بس", { toHand(); act(jsonOf("type" to "doublePass")) }, modifier = Modifier.weight(1f), fill = true)
                g.actions.doubleLabel?.let { label ->
                    PrimaryButton(label, {
                        toHand()
                        act(jsonOf("type" to "double"))
                    }, modifier = Modifier.weight(1f))
                }
            }
        }
        // سوا (اختياري): كل أوراقك مضمونة تاكل، تنحسب الأكلات الباقية لفريقك وتنتهي الصكة
        // القيد والقطع: تسجيلة، وإعلان مشروع، وسوا (بعد الشراء، مكان أزرار الصن والحكم)
        // (نهاية المباراة: زر التسجيلة يبقى عشر ثواني بعد آخر أكلة)
        // وقت اللعب ثلاث خانات ثابتة (المشروع يمين، تسجيلة في النص، سوا يسار) بحجم واحد، كل زر في مكانه دايماً
        if (g.phase == "playing" || g.phase == "matchOver") QaidButtons(v, g, act, w(3f))
        else if (g.actions.canSawa) PrimaryButton("سوا", { act(jsonOf("type" to "sawa")) }, modifier = w(1f))
        // إعلان المشاريع يدوي (خيار الباقة الاحترافية): أعلن مشروعك قبل ما تلعب ورقتك، وإلا يروح عليك
        if (g.actions.canProject && v.manualProjects && g.phase != "playing") PrimaryButton("أعلن مشروعك", { act(jsonOf("type" to "declareProject")) }, modifier = w(1.5f))
        // «ورق»: أوراقك الخمس الأولى كلها ٧ و٨ و٩ بس — يعاد التوزيع. بعد الشراء يجيك دورك: بس أو ورق
        if (g.actions.waraqDecision) {
            Row(w(2f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("بس", { toHand(); act(jsonOf("type" to "waraq", "call" to false)) }, modifier = Modifier.weight(1f), fill = true)
                PrimaryButton("ورق", { toHand(); act(jsonOf("type" to "waraq", "call" to true)) }, modifier = Modifier.weight(1f))
            }
        } else if (g.actions.canWaraq) PrimaryButton("ورق", { toHand(); act(jsonOf("type" to "waraq", "call" to true)) }, modifier = w(1f))
        if (g.actions.chooseLock) {
            Row(w(2f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("مقفل", { toHand(); act(jsonOf("type" to "doubleLock", "locked" to true)) }, modifier = Modifier.weight(1f))
                PrimaryButton("مفتوح", { toHand(); act(jsonOf("type" to "doubleLock", "locked" to false)) }, modifier = Modifier.weight(1f))
            }
        }
    }
    BigBaloot(v, g, uid, conn, area, text, shownTrick, reads, hand, cardActions, slotFocus, usLabel to us, themLabel to them, { playedPos = it }, playCard, buttons, matchOver)
}

/** لوحة الأزرار آخر الشاشة: تكمل بنفس اللون لتحت (تحت شريط الجهاز) */
private fun Modifier.barPanel() = drawBehind {
    val r = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx())
    val tall = size.copy(height = size.height + 200.dp.toPx())
    drawRoundRect(Brush.verticalGradient(listOf(Palette.green800, Palette.green900), endY = size.height), size = tall, cornerRadius = r)
    drawRoundRect(Palette.gold.copy(alpha = 0.5f), size = tall, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
}

/** لوحة الأزرار تحت الأوراق في كل الألعاب (مثل البلوت): مكانها وطولها محجوزين دايماً، من طرف الشاشة لطرفها */
@Composable
internal fun ButtonsBar(wide: Boolean = true, content: @Composable () -> Unit) {
    val short = shortScreen()
    Box(Modifier.fillMaxWidth().then(if (wide) Modifier.wide(16.dp) else Modifier).height(if (short) 51.dp else 58.dp).barPanel().padding(top = if (short) 7.dp else 12.dp, start = 12.dp, end = 12.dp), contentAlignment = Alignment.TopCenter) { content() }
}

/**
 * اختيارات تطلع في لوحة الأزرار تحت (بدل نافذة، وبدون «رجوع»): كلها في صف واحد، وتتمرر جنب لو كثرت.
 * title لقارئ الشاشة، ومؤشره يروح لأول اختيار
 */
@Composable
internal fun BarChoices(title: String, items: List<Pair<String, () -> Unit>>) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(title, items.size) { if (Announcer.readerOn) { Announcer.announceNow(title); delay(150); runCatching { focus.requestFocus() } } }
    val fit = items.size <= 4 && items.sumOf { it.first.length } <= 44
    Row(
        if (fit) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Color.Transparent, modifier = Modifier.size(1.dp).semantics { heading() })
        items.forEachIndexed { i, (text, go) ->
            com.majlisk.app.ui.RowButton(text, go, (if (fit) Modifier.weight(1f) else Modifier.padding(horizontal = 2.dp)).then(if (i == 0) Modifier.focusRequester(focus) else Modifier), primary = true)
        }
    }
}

/**
 * النقاط سطر واحد، والطاولة كبيرة واللاعبين على حوافها، وأوراقك صف واحد بعرض الشاشة، والأزرار تحتها.
 * المقاسات كلها من المساحة الموجودة، فأي جوال (قصير أو طويل) تطلع فيه الشاشة كاملة بدون تمرير.
 */
@Composable
private fun BigBaloot(
    v: TableView, g: GameView, uid: String, conn: TableConnection, area: Modifier, text: BalootText, shownTrick: List<PlayedCard>, reads: Map<SwipeDir, () -> Unit>,
    hand: List<Card>, cardActions: List<Pair<String, () -> Unit>>, slotFocus: MutableMap<Int, FocusRequester>, us: Pair<String, Int>, them: Pair<String, Int>,
    onPlayed: (Int) -> Unit, playCard: (Card) -> Unit, buttons: @Composable ((Float) -> Modifier) -> Unit, matchOver: @Composable (Modifier) -> Unit,
) {
    val mySeat = v.mySeat
    val me = mySeat ?: 0
    val seated = mySeat != null
    // هوامش الصفحة (١٦ على الجنب و١٢ تحت) تنلغى: الأوراق ولوحة الأزرار من طرف الشاشة لطرفها
    androidx.compose.foundation.layout.BoxWithConstraints(area.fillMaxWidth().layout { m, c ->
        val x = 16.dp.roundToPx(); val y = 12.dp.roundToPx()
        val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth + x * 2, c.maxHeight + y))
        layout(c.maxWidth, c.maxHeight) { p.place(-x, 0) }
    }.twoFingerSwipes { reads[it]?.invoke() }) {
        val w = maxWidth.value; val h = maxHeight.value
        // الجوال القصير: كل شي أضغط شوي، ومشروع الشريك ينزل على حافة الطاولة
        val short = h < 660
        val gap = if (short) 2 else 6
        val scoresH = 0
        val partnerH = if (short) 96 else 110
        val noteH = if (short) 40 else 46
        val barH = if (short) 58 else 72
        // «صفين» من قائمة المظهر: أربع جنب بعض بعرض الشاشة، وطول الصفين (ورقة ونص) قد ثلث الشاشة تقريباً
        val rows = com.majlisk.app.data.Look.balootRows == 1
        val card = if (rows) minOf((w - 16) / 4 - 4, (h * (if (short) 0.27f else 0.3f) - 16) / 1.45f / 1.5f, 150f)
            else minOf(w * 0.265f, h * (if (short) 0.2f else 0.224f) / 1.45f, 150f)
        val handW = if (rows) w else minOf(w, card * 5.2f)
        val handH = if (seated) card * 1.45f * (if (rows) 1.5f else 1f) + (if (short) 12 else 16) else 104f
        val rest = maxOf(110f, h - scoresH - partnerH - noteH - handH - (if (seated) barH else 0) - gap * 6)
        val tableW = minOf(w - 68, rest * 1.75f, 640f)
        val tableH = minOf(rest, tableW * 0.86f)
        val trick = (tableH * 0.335f).coerceIn(58f, 98f)
        val tag: @Composable (Int, Modifier, Boolean, Boolean, Boolean) -> Unit = { r, m, partner, wide, above ->
            val s = (me + r) % 4
            PlayerTag(v, g, s, faces = g.sawaHands?.getOrNull(s) ?: text.faces(s), kind = if (g.sawaHands == null) text.kinds(s) else null, notes = tagNotes(g, s),
                partner = partner, modifier = m, wide = wide, conn = conn, me = uid, projectAbove = above, side = r, avatar = 44.dp, fanK = if (short) 0.7f else 0.88f)
        }
        // النار: الطاولة كلها تهتز نص ثانية
        val shake = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(BalootFx.shakeNo) {
            if (BalootFx.shakeNo == 0) return@LaunchedEffect
            shake.snapTo(0f)
            shake.animateTo(1f, androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.LinearEasing))
        }
        var giftOpen by remember { mutableStateOf(false) }
        if (giftOpen) GiftSheet(v, conn) { giftOpen = false }
        Column(Modifier.fillMaxSize().graphicsLayer {
            // اهتزاز حقيقي: ضربة قوية أول، وبعدها يتذبذب ويهدأ بنعومة (بلا قفزات)
            val p = shake.value
            if (p < 1f) {
                val t = p * 0.65f
                val k = kotlin.math.exp(-5.5f * p) * kotlin.math.sin(kotlin.math.min(1f, p * 14f) * Math.PI.toFloat() / 2)
                translationX = 20.dp.toPx() * k * kotlin.math.sin(t * 2 * Math.PI.toFloat() * 11f)
                translationY = 11.dp.toPx() * k * kotlin.math.sin(t * 2 * Math.PI.toFloat() * 13f + 1.3f)
                rotationZ = 1.6f * k * kotlin.math.sin(t * 2 * Math.PI.toFloat() * 9f + 0.7f)
            }
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap.dp)) {
            // النقاط فوق في شريط الأزرار (BalootTopScore)
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height((partnerH + tableH).dp).zIndex(1f), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.align(Alignment.BottomCenter).size(tableW.dp, tableH.dp), contentAlignment = Alignment.Center) {
                    BigTable(g, shownTrick, me, text, reads, tableW, trick)
                    // بعد «سوا»: أوراق اللي تحت واللي فوق قدامه على حافة الطاولة من جهته
                    g.sawaHands?.let { sh ->
                        listOf(me to false, (me + 2) % 4 to true).forEach { (st, up) ->
                            sh.getOrNull(st)?.takeIf { it.isNotEmpty() }?.let { f ->
                                val title = if (st == mySeat) "أوراقك" else "أوراق ${v.seats.getOrNull(st)?.username ?: ""}"
                                Box(Modifier.align(if (up) Alignment.TopCenter else Alignment.BottomCenter).offset(y = if (up) (-10).dp else 28.dp).clearAndSetSemantics { }) {
                                    ProjectFaces(f, 150f, onTap = { projectSpot.value = Spot(title, f) })
                                }
                            }
                        }
                    }
                }
                tag(2, Modifier.zIndex(3f), seated, true, false)
                // مركز صورة اللاعب على حافة الطاولة (وما يطلع برا الشاشة).
                // اللاعب اللي بعدك يمين دايماً (مثل جهة ورقته)، بأي لغة
                // (الجوال القصير طاولته صغيرة: اللاعبين لطرف الشاشة، فأوراق مشاريعهم ما تغطي الأوراق الملعوبة)
                val dx = if (short) w / 2 - 46 else minOf(tableW / 2 - 12, w / 2 - 46)
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
                    Row(Modifier.align(Alignment.BottomCenter).width((dx * 2 + 92).dp).height(tableH.dp).zIndex(2f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        tag(1, Modifier.width(92.dp), false, false, false)
                        tag(3, Modifier.width(92.dp), false, false, false)
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter).size(tableW.dp, tableH.dp).zIndex(4f), contentAlignment = Alignment.Center) {
                    ProjectSpotlight(v, g, text)
                    matchOver(Modifier)
                }
            }
            Spacer(Modifier.weight(1f))
            if (mySeat == null) {
                Box(Modifier.fillMaxWidth().height(handH.dp), contentAlignment = Alignment.Center) { tag(0, Modifier, false, true, true) }
                return@Column
            }
            // صف الأزرار: مكانه محجوز دائماً. تحت الأوراق يصير لوحة تكمل بنفس اللون لآخر الشاشة (تحت شريط الجهاز)
            val bar = @Composable {
                Row(
                    Modifier.fillMaxWidth().height(barH.dp).barPanel().padding(horizontal = 12.dp).widthIn(max = 560.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) { buttons { Modifier.weight(it) } }
            }
            // مشروعك: فوق أوراقك على الطرف (ما ياخذ مكان)
            Box(Modifier.fillMaxWidth().height(0.dp)) {
                MyProject(text, g, mySeat, Modifier.align(Alignment.BottomEnd).layout { m, c ->
                    val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                    layout(p.width, 0) { p.placeRelative(0, -p.height) }
                })
            }
            if (rows) RowsHand(g, hand, cardActions, slotFocus, card, handW, handH, onPlayed, playCard)
            else BigHand(g, hand, cardActions, slotFocus, card, handW, handH, onPlayed, playCard)
            // سطرك تحت أوراقك: صورتك و«أنت» (أو «دورك» وملاحظاتك) في النص، ومستواك يمين، والهدية والنار يسار. ثابت دايماً
            MyStrip(v, g, mySeat, conn, noteH) { giftOpen = true }
            bar()
        }
    }
}

/** أوراقك: card عرض الورقة، وhandW عرض الصف كامل */
@Composable
private fun BigHand(
    g: GameView, hand: List<Card>, cardActions: List<Pair<String, () -> Unit>>, slotFocus: MutableMap<Int, FocusRequester>,
    card: Float, handW: Float, handH: Float, onPlayed: (Int) -> Unit, playCard: (Card) -> Unit,
) {
    // أوراقك صف واحد من طرف الشاشة لطرفها، بميلان بسيط، ورمز كل ورقة (زاويتها اليسرى) ظاهر.
    // الإنجليزي والفرنسي: اليد معكوسة (هاص الأكبر يسار، والقراءة تبدأ من اليسار)
    val mirror = !com.majlisk.app.i18n.I18n.rtl
    val n = hand.size
    // كثرت الأوراق تتداخل، وقلّت تتباعد لين تصير جنب بعض
    val step = if (n > 1) minOf((handW - 16 - card) / (n - 1), card + 6) else 0f
    Box(Modifier.fillMaxWidth().height(handH.dp).semantics { isTraversalGroup = true }) {
        hand.forEachIndexed { i, c ->
            key(i) {
                val k = (i - (n - 1) / 2f) * (if (mirror) -1 else 1)
                val fr = remember { FocusRequester() }
                DisposableEffect(Unit) {
                    slotFocus[i] = fr
                    onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                }
                // العنصر مستطيل مستقيم بارتفاع واحد لكل الأوراق (والميلان والنزول للرسم بس): اللي فوقه يقص منه بالضبط،
                // فمربع قارئ الشاشة على الجزء الظاهر من الورقة ولا يغطي اللي جنبها
                val dy = k * k * (if (n > 5) 0.75f else 1.7f) * card / 104
                HandCard(
                    c, legal = g.actions.legal.contains(c), fanAngle = k * (if (n > 5) 1.5f else 2f), actions = cardActions, corner = 9.dp, size = card, dy = dy,
                    modifier = Modifier.align(Alignment.TopCenter).zIndex(if (mirror) -i.toFloat() else i.toFloat())
                        .absoluteOffset((k * step).dp, 0.dp)
                        .size(card.dp, handH.dp).focusRequester(fr).semantics { traversalIndex = (n - i).toFloat() },
                ) {
                    if (Announcer.readerOn) { Announcer.interruptNextEvents(); onPlayed(i) }
                    playCard(c)
                }
            }
        }
    }
}

/**
 * «صفين» من قائمة المظهر: آخر أربع أوراق قدام كاملة، والباقي وراها طالع نصه الفوق (رقمها وشكلها واضح).
 * خمس أوراق أو أقل (وقت الشراء، أو آخر الصكة): صف واحد جنب بعض
 */
@Composable
private fun RowsHand(
    g: GameView, hand: List<Card>, cardActions: List<Pair<String, () -> Unit>>, slotFocus: MutableMap<Int, FocusRequester>,
    card0: Float, handW: Float, handH: Float, onPlayed: (Int) -> Unit, playCard: (Card) -> Unit,
) {
    val mirror = !com.majlisk.app.i18n.I18n.rtl
    val n = hand.size
    val two = n > 5
    val card = if (two) card0 else minOf(card0 * 1.1f, (handW - 16) / maxOf(n, 4) - 4)
    val step = card + 4
    val back = if (two) n - 4 else 0
    val peek = card * 1.45f * 0.5f
    // الصف اللي ورا فوق، والقدام ينزل عليه ويغطي نصه
    val frontY = if (two) peek else (handH - 16 - card * 1.45f) / 2
    Box(Modifier.fillMaxWidth().height(handH.dp).semantics { isTraversalGroup = true }) {
        hand.forEachIndexed { i, c ->
            key(i) {
                val inBack = i < back
                val row = if (inBack) back else n - back
                val j = if (inBack) i else i - back
                val x = (j - (row - 1) / 2f) * step * (if (mirror) -1 else 1)
                val fr = remember { FocusRequester() }
                DisposableEffect(Unit) {
                    slotFocus[i] = fr
                    onDispose { if (slotFocus[i] === fr) slotFocus.remove(i) }
                }
                // مربع قارئ الشاشة على الجزء الظاهر بس (نص الورقة للي ورا)
                HandCard(
                    c, legal = g.actions.legal.contains(c), fanAngle = 0f, actions = cardActions, corner = 9.dp, size = card, dy = 0f,
                    modifier = Modifier.align(Alignment.TopCenter).zIndex(if (inBack) i.toFloat() else 100f + i)
                        .absoluteOffset(x.dp, (if (inBack) 0f else frontY).dp)
                        .size(card.dp, (if (inBack) peek else card * 1.45f).dp).focusRequester(fr).semantics { traversalIndex = (n - i).toFloat() },
                ) {
                    if (Announcer.readerOn) { Announcer.interruptNextEvents(); onPlayed(i) }
                    playCard(c)
                }
            }
        }
    }
}

/** الطاولة الكبيرة: من فوق (بلا ميلان) عشان الأوراق تبان واضحة */
@Composable
private fun BigTable(g: GameView, shownTrick: List<PlayedCard>, me: Int, text: BalootText, reads: Map<SwipeDir, () -> Unit>, tableW: Float, trick: Float) {
    val look = com.majlisk.app.data.Look
    val shape: androidx.compose.ui.graphics.Shape = when (look.shape) {
        1 -> RoundedCornerShape(40.dp)
        2 -> androidx.compose.foundation.shape.CutCornerShape(29)
        3 -> RoundedCornerShape(10.dp)
        else -> androidx.compose.foundation.shape.GenericShape { s, _ -> addOval(androidx.compose.ui.geometry.Rect(0f, 0f, s.width, s.height)) }
    }
    val r = with(androidx.compose.ui.platform.LocalDensity.current) { (tableW / 2).dp.toPx() }
    // الرسم مخفي عن قارئ الشاشة، ومربعه بين اسمي اللاعبين على الجنبين (كان بعرض الطاولة كلها ويركب عليهم)
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { Box(
        Modifier.fillMaxSize().shadow(14.dp, shape).background(Brush.radialGradient(look.rim, radius = r), shape)
            // إطار مزخرف على الحافة (خطوط مايلة فاتحة وغامقة)، ياخذ لون الحافة اللي اخترته
            .drawWithCache {
                val inset = 5.5.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    addOutline(shape.createOutline(androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset), layoutDirection, this@drawWithCache))
                    translate(androidx.compose.ui.geometry.Offset(inset, inset))
                }
                val on = 5.dp.toPx(); val off = 4.dp.toPx(); val w = 7.dp.toPx()
                val light = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(on, off)))
                val dark = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(off, on), off))
                onDrawBehind {
                    drawPath(path, Color(0x70FFF1C2), style = light)
                    drawPath(path, Color(0x45000000), style = dark)
                    drawPath(path, Color(0x99D4AF37), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
            }
            .padding(11.dp)
            .background(Brush.radialGradient(look.felt, radius = r), shape).border(1.dp, Color(0x66D4AF37), shape)
            .clip(shape).clickable { reads.getValue(SwipeDir.Left)() },
    ) }
    Box(Modifier.width((tableW - 112).coerceAtLeast(120f).dp).fillMaxHeight().semantics(mergeDescendants = true) {
        contentDescription = com.majlisk.app.i18n.tr("وسط الطاولة: ${text.trick()}")
        onClick { reads.getValue(SwipeDir.Left)(); true }
    })
    if ((g.phase == "bidding" || g.phase == "doubling" || g.phase == "waraq") && g.qaba != null) {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("ورقة الأرض", color = Palette.text.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 16.sp)
            CardFaceBox(g.qaba, Modifier.size((trick * 1.05f).dp, (trick * 1.05f * 1.45f).dp), 8.dp)
        }
    }
    val k = trick / 74
    // رقم الأكلة اللي على الطاولة: لما تنلعب الرابعة يزيد الرقم والأوراق الأربع لسا ظاهرة (أوراق الأكلة اللي قبل).
    // كانت كلها تنعاد كأنها جديدة (تختفي وتطلع مرة ثانية) فيبان تقطيع مكان الأوراق
    val shownNo = if (g.trick.isEmpty() && shownTrick.isNotEmpty() && shownTrick === g.lastTrick) g.trickNo - 1 else g.trickNo
    shownTrick.forEach { p ->
        val (dx, dy, rot) = when ((p.seat - me + 4) % 4) {
            0 -> Triple(0f, 36 * k, 3f)
            1 -> Triple(47 * k, 2f, 9f)
            2 -> Triple(0f, -36 * k, -4f)
            else -> Triple(-47 * k, 2f, -9f)
        }
        key(shownNo, p.seat) {
            val anim = remember { androidx.compose.animation.core.Animatable(0f) }
            // مع قارئ الشاشة: الورقة تظهر على طول بدون حركة (المؤشر ما ينتظر الحركة)
            LaunchedEffect(Unit) { if (Announcer.readerOn) anim.snapTo(1f) else anim.animateTo(1f, androidx.compose.animation.core.tween(350)) }
            val f = 1f - anim.value
            Box(
                Modifier.clearAndSetSemantics { }.absoluteOffset((dx + dx * 1.5f * f).dp, (dy + dy * 1.5f * f).dp)
                    .graphicsLayer { rotationZ = rot; alpha = anim.value; scaleX = 0.85f + 0.15f * anim.value; scaleY = scaleX },
            ) { CardFaceBox(p.card, Modifier.size(trick.dp, (trick * 1.45f).dp), 7.dp) }
        }
    }
}

/** مشروعك (اللفة الثانية): صغير بعنوان «مشروعك» على طرف أوراقك */
@Composable
private fun MyProject(text: BalootText, g: GameView, mySeat: Int?, modifier: Modifier) {
    val f = if (mySeat != null && g.sawaHands == null) text.faces(mySeat) else emptyList()
    if (f.isEmpty()) return
    Column(modifier.padding(horizontal = 2.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("مشروعك", color = Palette.goldSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        ProjectFaces(f, 76f, onTap = { projectSpot.value = Spot("مشروعك", f) })
    }
}

@Composable
private fun ScoreBox(label: String, value: Int, mine: Boolean, modifier: Modifier, slim: Boolean = false, plus: Int? = null) {
    // نقاط الجولة اللي انتهت جنب المجموع (ما تاخذ مكان، فما يتحرك الرقم)
    val withPlus: @Composable (@Composable () -> Unit) -> Unit = { number ->
        Box {
            number()
            if (plus != null) Text("\u200E+$plus", color = Color(0xFF7FE0A0), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.CenterEnd).layout { m, _ ->
                    val p = m.measure(androidx.compose.ui.unit.Constraints())
                    layout(0, p.height) { p.placeRelative(6.dp.roundToPx(), 0) }
                })
        }
    }
    val box = modifier.shadow(6.dp, RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Palette.green700, Palette.green800)), RoundedCornerShape(14.dp))
            .border(1.dp, if (mine) Palette.gold else Palette.green700, RoundedCornerShape(14.dp))
    // سطر واحد: الاسم والرقم جنب بعض
    if (slim) {
        Row(box.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            Text(label, color = Palette.textDim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            withPlus { Text("$value", color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 24.sp, maxLines = 1) }
        }
        return
    }
    Column(
        box.padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = Palette.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        withPlus { Text("$value", color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 24.sp) }
    }
}

/**
 * تحت اسم اللاعب قبل توزيع بقية الورق: «الموزع»، ونوع ما اشتراه (حكم، صن، أشكل).
 * أول ما تتوزع بقية الأوراق تختفي كلها.
 */
private fun seatNote(g: GameView, seat: Int): String? = tagNotes(g, seat).takeIf { it.isNotEmpty() }?.joinToString("، ") { it.text }

/** ملاحظة تحت اسم اللاعب. pill: شريط ذهبي واضح (وش اشترى، والدبل) */
private data class TagNote(val text: String, val suit: String? = null, val pill: Boolean = true)

/** تحت اسم كل لاعب: وش اشترى من أول ما يضغط (حتى قبل ما يتأكد) ويبقى طول الصكة، وآخر دبل عند صاحبه، و«الموزع» وقت الشراء */
private fun tagNotes(g: GameView, seat: Int): List<TagNote> = buildList {
    val names = com.majlisk.app.model.SUIT_NAMES
    val c = g.contract
    if (c != null) {
        if (c.buyer == seat) add(when {
            c.mode == "hokm" -> TagNote((if (g.bidRound == 2 || g.secondHokmSeat == seat) "حكم ثاني " else "حكم ") + names[c.trump].orEmpty(), c.trump)
            c.qablak -> TagNote("قبلك صن")
            c.qabaTo != c.buyer -> TagNote("أشكل")
            else -> TagNote("صن")
        })
        val d = g.doubling
        // الدبل والفور من المدبّل، والثري والقهوة من المشتري
        val doubler = if (!d.gahwa && d.level % 2 == 0) d.doubler else c.buyer
        if ((d.level > 1 || d.gahwa) && doubler == seat) {
            val lock = if (c.mode == "hokm" && !d.gahwa && d.lockPending == null) (if (d.locked) " مقفل" else " مفتوح") else ""
            add(TagNote((if (d.gahwa) "قهوة" else mapOf(2 to "دبل", 3 to "ثري", 4 to "فور")[d.level].orEmpty()) + lock))
        }
    } else g.pendingBuy?.takeIf { it.first == seat }?.let { (_, kind) ->
        // ما تأكد بعد: ينكتب من أول ما يضغط
        add(when (kind) {
            "sun" -> TagNote("صن")
            "ashkal" -> TagNote("أشكل")
            "qablak" -> TagNote("قبلك صن")
            "secondHokm" -> TagNote("حكم ثاني")
            else -> g.hokmBidKey?.drop(1)?.takeIf { it in names }?.let { TagNote("حكم ${names[it]}", it) } ?: TagNote("حكم")
        })
    }
    if (g.dealer == seat && (g.phase == "bidding" || g.phase == "doubling")) add(TagNote("الموزع", pill = false))
}

/** سطرك فوق أوراقك: «دورك» وملاحظاتك. قارئ الشاشة يقرأها «أنت: …» */
@Composable
private fun MyNotes(g: GameView, seat: Int, turn: Boolean) {
    val said = seatNote(g, seat)?.let { com.majlisk.app.i18n.tr("أنت: $it") }
    Row(Modifier.clearAndSetSemantics { if (said != null) contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (turn && turnKey(g) != null) Text("دورك", color = Palette.goldSoft, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
        NotesLine(tagNotes(g, seat))
    }
}

/** على الجنب: «حكم ثاني هاص» أعرض من خانته، فينقسم سطرين (حكم ثاني، وتحته هاص) */
private fun sideNotes(notes: List<TagNote>): List<TagNote> = notes.flatMap { n ->
    val head = "حكم ثاني "
    if (n.suit != null && n.text.startsWith(head)) listOf(TagNote("حكم ثاني"), TagNote(n.text.removePrefix(head), n.suit)) else listOf(n)
}

/** ملاحظات اللاعب: سطر محجوز دائماً. اللاعب على الجنب خانته ضيقة: الثانية تنزل تحت الأولى بدون ما تحرك شي */
@Composable
private fun NotesLine(notes: List<TagNote>, stacked: Boolean = false) {
    val items: @Composable () -> Unit = {
        val size = if (stacked) 11.sp else 12.sp
        (if (stacked) sideNotes(notes) else notes).forEach { n ->
            if (n.pill) Row(
                Modifier.height(18.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFF5D77A), Color(0xFFC9952E))), RoundedCornerShape(50)).padding(horizontal = if (stacked) 6.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(n.text, color = Color(0xFF2A1A00), fontWeight = FontWeight.Bold, fontSize = size, lineHeight = 16.sp, maxLines = 1, softWrap = false)
                n.suit?.let { Text(com.majlisk.app.model.SUIT_SYMBOLS[it].orEmpty(), color = if (it == "H" || it == "D") Color(0xFFB80D0D) else Color(0xFF1A0F00), fontSize = size, lineHeight = 16.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { }) }
            } else Text(n.text, color = Palette.goldSoft, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, softWrap = false)
        }
    }
    if (stacked) Box(Modifier.height(18.dp).layout { m, c ->
        val p = m.measure(androidx.compose.ui.unit.Constraints())
        val h = 18.dp.roundToPx()
        layout(minOf(p.width, c.maxWidth), h) { p.place((minOf(p.width, c.maxWidth) - p.width) / 2, 0) }
    }) { Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) { items() } }
    else Row(Modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { items() }
}

@Composable
private fun PlayerTag(v: TableView, g: GameView, seat: Int, faces: List<Card> = emptyList(), partner: Boolean = false, notes: List<TagNote> = emptyList(), modifier: Modifier = Modifier, wide: Boolean = partner, conn: TableConnection? = null, me: String = "", projectAbove: Boolean = false, kind: String? = null, side: Int = 1, avatar: androidx.compose.ui.unit.Dp = 40.dp, /** حجم مروحة المشروع */ fanK: Float = 1f) {
    val s = v.seats.getOrNull(seat)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val target = v.seatUids.getOrNull(seat)
    // إجراءات قارئ الشاشة على اللاعب (سحب لفوق أو لتحت وهو محدد): أوراقه المكشوفة، صداقة، وللمالك كتم الصوت والطرد
    val playerActions = buildList {
        if (faces.isNotEmpty()) add(com.majlisk.app.i18n.A11yAction("أوراقه المكشوفة") { Announcer.announceNow("أوراق ${s?.username ?: "اللاعب"}: ${faces.joinToString("، ") { it.label }}"); true })
        if (s != null && s.isBot != true && target != null && target != me) {
            add(com.majlisk.app.i18n.A11yAction("إضافة صديق") {
                scope.launch {
                    runCatching { com.majlisk.app.data.Social.requestFriend(s.username) }
                        .onSuccess { Announcer.announceNow(if (it) "صرتوا أصدقاء" else "انرسل طلب الصداقة") }
                        .onFailure { Announcer.announceNow(com.majlisk.app.data.Social.error(it)) }
                }
                true
            })
            add(com.majlisk.app.i18n.A11yAction("الملف الشخصي") { com.majlisk.app.ui.Players.show(target, s.username); true })
            add(com.majlisk.app.i18n.A11yAction("إبلاغ عن اللاعب") { PlayerMenu.open.value = target; true })
            if (conn != null && v.ownerUid == me) {
                val blocked = target in v.voiceBlocked
                add(com.majlisk.app.i18n.A11yAction(if (blocked) "إلغاء كتم صوته" else "كتم صوته") { conn.send("voiceBlock", "uid" to target, "blocked" to !blocked); true })
                add(com.majlisk.app.i18n.A11yAction("طرد") { conn.send("kick", "uid" to target); true })
            }
        }
    }
    val turn = g.turn == seat && g.phase != "matchOver"
    val label = buildString {
        append(s?.username ?: "مقعد ${seat + 1}")
        if (s?.isBot == true) append(" (روبوت)")
        if (s?.away == true) append(" (انقطع الاتصال)")
        if (partner) append(" (شريكك)")
        v.stickers[seat]?.let { append("، عليه ملصق ${Stickers.names[it].orEmpty()}") }
        if (s?.isBot != true) v.levels[seat]?.let { append("، ${LEVEL_NAMES.getOrElse(it) { "" }}") }
    }
    // المستوى تحت الصورة (والروبوت مكتوب «روبوت»)
    val levelText = if (s?.isBot == true) "روبوت" else v.levels[seat]?.let { LEVEL_NAMES.getOrElse(it) { "" } }
    // على الجنب: بلا هوامش جانبية، عشان الصورة تبقى دائرة بحجمها والاسم ما ينكسر
    // اللي فوق: سطر واحد ثابت فوق صورته: اسمه في النص، ويساره نوع المشترى، ويمينه اسم المشروع. كلها ما تحرك شي
    val top = side == 2
    val box = modifier.padding(horizontal = if (wide) 4.dp else 0.dp, vertical = if (top) 0.dp else 4.dp)
    // اللي عليه الدور: إطار على قد اللاعب نفسه (صورته واسمه) — مو على عرض المكان كله،
    // والمؤقت فوق صورته (بحجمها) ويروح للي بعده أول ما يلعب
    val onTap = { projectSpot.value = Spot("أوراق ${s?.username ?: "اللاعب"}", faces) }
    val who: @Composable () -> Unit = {
        Column(
            Modifier
                .then(if (playerActions.isNotEmpty()) Modifier.semantics(mergeDescendants = true) { customActions = playerActions } else Modifier)
                // ميدالية الشهر في هاللعبة: قارئ الشاشة يقرأها بعد الاسم
                .then(com.majlisk.app.ui.TableMedals.label(target)?.let { m -> Modifier.semantics { stateDescription = com.majlisk.app.i18n.tr(m) } } ?: Modifier)
                // الضغط على اسم لاعب حقيقي (غيرك): تنفتح خياراته (صداقة، إبلاغ، وللمالك الطرد والكتم)
                .then(if (s != null && s.isBot != true && target != null && target != me) Modifier.clickable(onClickLabel = com.majlisk.app.i18n.tr("خيارات اللاعب")) { PlayerMenu.open.value = target } else Modifier)
                .border(1.dp, Color.Transparent, RoundedCornerShape(14.dp))
                .background(Color.Transparent, RoundedCornerShape(14.dp))
                .padding(horizontal = if (wide) 8.dp else 2.dp, vertical = if (top) 2.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (top) 2.dp else 4.dp),
        ) {
            // الاسم بس (بلا «روبوت» و«شريكك» — قارئ الشاشة يقرأها) على خلفية سوداء فوق الأوراق
            // اللاعب اللي على الجنب: خانته ضيقة فالاسم الطويل كان ينقص («البرجو» بدل «البرجوازي»).
            // مثل الآيفون: لو ما كفّى الاسم يصغر خطه شوي شوي لين يكفي (لين ٧٠٪ من حجمه)
            val shown = s?.username ?: "مقعد ${seat + 1}"
            val baseSize = if (wide) 13f else 12f
            var nameSize by remember(shown, wide) { mutableStateOf(baseSize) }
            var nameReady by remember(shown, wide) { mutableStateOf(false) }
            val name = @Composable {
                Text(shown, color = (if (s?.isBot == true) null else com.majlisk.app.ui.ProLooks.nameColor(v.seatUids.getOrNull(seat), onLight = true)) ?: Color(0xFF1A1208), fontWeight = FontWeight.Bold, fontSize = nameSize.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                    onTextLayout = { r -> if (r.hasVisualOverflow && nameSize > baseSize * 0.7f) nameSize = maxOf(baseSize * 0.7f, nameSize - 0.5f) else nameReady = true },
                    modifier = Modifier.drawWithContent { if (nameReady) drawContent() }.semantics { contentDescription = com.majlisk.app.i18n.tr(label) }
                        .background(Color(0xF2FFFFFF), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 1.dp))
            }
            // بطاقة اللاعب: المستوى فوق، والاسم على شريط أبيض تحته
            val plate = @Composable {
                Column(
                    Modifier.background(Color(0xD9140A0A), RoundedCornerShape(9.dp)).border(1.dp, Palette.gold.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(levelText ?: " ", color = Palette.textDim, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
                    name()
                }
            }
            val kindTag = @Composable { m: Modifier ->
                Text(kind.orEmpty(), color = Color(0xFF2A1A00), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.clearAndSetSemantics { }.then(m)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFF5D77A), Color(0xFFC9952E))), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp))
            }
            // المشروع مروحة طالعة من صورته لجهة الطاولة (ما ياخذ مكان)، واسم المشروع شريط ذهبي (عند اللي فوق: جنب اسمه)
            val fan = faces.isNotEmpty() && (!wide || g.sawaHands == null)
            Box(contentAlignment = Alignment.Center) {
                // أوراقه المقلوبة ورا صورته (ثابتة دايماً، إلا وقت ما يطلع مشروعه)
                if (!fan && seat != v.mySeat && g.handCounts.getOrElse(seat) { 0 } > 0) BackFan(avatar)
                if (fan) AvatarFan(faces, dir = when { wide && projectAbove -> 270f; wide -> 90f; side == 3 -> 180f; else -> 0f }, radius = (if (top) 40f else if (wide) 44f else 55f) * (1 + fanK) / 2, k = fanK, onTap = onTap)
                TurnAvatar(v, seat, turn, v.seatUids.getOrNull(seat), s?.username.orEmpty(), avatar)
                // ملصق هدية: داخل دائرة صورته طول الصكة
                v.stickers[seat]?.let { StickerCircle(it, avatar) }
                if (fan && kind != null && !top) kindTag(Modifier.floatAt(if (wide && projectAbove) 34f else -34f))
            }
            if (top) NameRow(plate, { NotesLine(notes) }, { if (fan && kind != null) kindTag(Modifier) })
            else plate()
            // ملاحظة اللاعب (الموزع، اشترى، دبل…): سطرها محجوز دائماً تحت اسم كل لاعب، فما يتحرك شي لما تطلع
            if (!top) NotesLine(notes, stacked = !wide)
        }
    }
    // فوق وتحت: الاسم في النص، ومشروعه عند اسمه (اللي فوق: تحته، واللي تحت: فوق صورته). ما ياخذ مكان فما يتحرك الاسم ولا الطاولة
    Box(box, contentAlignment = Alignment.Center) { who() }
}

/** سطر اللاعب اللي فوق: الاسم في النص بالضبط، والملاحظة بعده والمشروع قبله، بارتفاع ثابت (تطلع وتختفي وما يتحرك شي) */
@Composable
private fun NameRow(name: @Composable () -> Unit, after: @Composable () -> Unit, before: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = { Box { name() }; Box { after() }; Box { before() } }) { ms, _ ->
        val (n, a, b) = ms.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        val gap = 5.dp.roundToPx(); val h = maxOf(20.dp.roundToPx(), n.height)
        val half = maxOf(a.width, b.width) + gap
        layout(n.width + half * 2, h) {
            n.placeRelative(half, (h - n.height) / 2)
            a.placeRelative(half + n.width + gap, (h - a.height) / 2)
            b.placeRelative(half - gap - b.width, (h - b.height) / 2)
        }
    }
}

/** سطرك تحت أوراقك في البلوت */
@Composable
private fun MyStrip(v: TableView, g: GameView, me: Int, conn: TableConnection, h: Int, onGift: () -> Unit) {
    val turn = g.turn == me && g.phase != "matchOver"
    val level = v.levels[me]?.let { LEVEL_NAMES.getOrElse(it) { "" } }
    val notes = tagNotes(g, me)
    val myTurn = turnKey(g) != null
    val said = buildString {
        append("أنت")
        level?.let { append("، $it") }
        v.stickers[me]?.let { append("، عليك ملصق ${Stickers.names[it].orEmpty()}") }
        seatNote(g, me)?.let { append("، $it") }
    }
    Row(Modifier.fillMaxWidth().height(h.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        // الهدية والنار يمين، والتصنيف يسار، وأنت في النص
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (!conn.local && g.phase != "matchOver") GiftButtons(v, me) { onGift() }
        }
        Row(Modifier.clearAndSetSemantics { contentDescription = com.majlisk.app.i18n.tr(said) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(contentAlignment = Alignment.Center) {
                TurnAvatar(v, me, turn, v.seatUids.getOrNull(me), v.seats.getOrNull(me)?.username.orEmpty(), (h - 8).dp)
                v.stickers[me]?.let { StickerCircle(it, (h - 8).dp) }
            }
            if (myTurn || notes.isNotEmpty()) MyNotes(g, me, true)
            else Text("أنت", color = Palette.textDim, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (level != null) Text(level, color = Color(0xFF2A1A00), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clearAndSetSemantics { }.background(Palette.goldSoft, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 1.dp))
        }
    }
}

/** أسماء المستويات (من نقاط البلوت) */
internal val LEVEL_NAMES = listOf("مبتدئ", "متوسط", "متقدم", "محترف", "خبير", "نابغة")

/** ثلاث أوراق مقلوبة ورا صورة اللاعب، طالعة لفوق مثل المروحة (ما تاخذ مكان) */
@Composable
private fun BackFan(avatar: androidx.compose.ui.unit.Dp) {
    val w = avatar * 0.82f
    Box(Modifier.size(avatar).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        listOf(-24f, 0f, 24f).forEach { r ->
            Box(Modifier.offset(y = -avatar * 0.72f).graphicsLayer {
                rotationZ = r
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }) { MajliskBack(w) }
        }
    }
}

/** ظهر ورقة البلوت: شعار مجلسك في النص، وتحته «مجلسك» بخط صغير */
@Composable
private fun MajliskBack(w: androidx.compose.ui.unit.Dp) {
    val cream = Color(0xFFE9D9A6)
    val shape = RoundedCornerShape(w * 0.1f)
    Column(
        // أطول من الورقة العادية عشان الشعار يطلع فوق صورة اللاعب
        Modifier.size(w, w * 1.85f).background(Brush.linearGradient(listOf(Color(0xFF7A1F2B), Color(0xFF4A0F18))), shape)
            .border(1.5.dp, cream, shape).padding(w * 0.08f).border(0.5.dp, cream.copy(alpha = 0.5f), RoundedCornerShape(w * 0.06f)),
        // الكتابة والشعار فوق (نص الورقة السفلي وراء صورة اللاعب)
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top,
    ) {
        Text("مجلسك", color = cream, fontSize = (w.value * 0.15f).sp, fontWeight = FontWeight.Bold, maxLines = 1, lineHeight = (w.value * 0.18f).sp)
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.majlisk.app.R.drawable.logo), contentDescription = null,
            Modifier.size(w * 0.5f).clip(RoundedCornerShape(w * 0.1f)),
        )
    }
}

/** يحط العنصر فوق/تحت مركز الصورة بمسافة dy بدون ما ياخذ مكان */
private fun Modifier.floatAt(dy: Float) = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity, minHeight = 0))
    layout(0, 0) { p.place(-p.width / 2, (dy.dp.toPx() - p.height / 2f).toInt()) }
}

/** مروحة أوراق المشروع طالعة من صورة اللاعب باتجاه dir (درجات: ٠ لجهة النهاية، ٩٠ تحت، ١٨٠ لجهة البداية، ٢٧٠ فوق). ما تاخذ مكان */
@Composable
private fun AvatarFan(sorted: List<Card>, dir: Float, radius: Float, k: Float, onTap: () -> Unit) {
    val faces = if (com.majlisk.app.i18n.I18n.rtl) sorted else sorted.reversed()
    val n = faces.size
    val spread = minOf(130f, 21f * n)
    val w = 36f * k; val h = w * 1.45f
    androidx.compose.ui.layout.Layout(
        content = { faces.forEach { c -> CardFaceBox(c, Modifier.size(w.dp, h.dp).pointerInput(faces) { detectTapGestures { if (com.majlisk.app.data.Look.pro) onTap() } }) } },
        modifier = Modifier.clearAndSetSemantics { },
    ) { ms, _ ->
        val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints.fixed(w.dp.roundToPx(), h.dp.roundToPx())) }
        val r = radius.dp.toPx()
        // dir محسوب من البداية للنهاية: بالعربي (من اليمين) ينعكس، فتطلع المروحة دايماً لجهة الطاولة
        val d0 = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) 180f - dir else dir
        layout(0, 0) {
            ps.forEachIndexed { i, p ->
                val a = d0 - spread / 2 + spread * (if (n == 1) 0.5f else i / (n - 1f))
                val rad = Math.toRadians(a.toDouble())
                val cx = (Math.cos(rad) * r).toFloat(); val cy = (Math.sin(rad) * r).toFloat()
                p.placeWithLayer((cx - p.width / 2f).toInt(), (cy - p.height / 2f).toInt()) { rotationZ = a + 90f }
            }
        }
    }
}

/** مشاريع انكشفت لوحتها (لكل صكة ولاعب): برا الشاشة، فما تنعاد لو انبنت الشاشة من جديد */
private object ProjectsShown {
    private val keys = LinkedHashSet<String>()
    fun add(k: String): Boolean {
        if (k in keys) return false
        keys += k
        while (keys.size > 200) keys.remove(keys.first())
        return true
    }
}




/** أوراق المشروع مكشوفة قدام صاحبه طوال اللفة الثانية (للعرض فقط — قارئ الشاشة يسمعها من الإعلان) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectFaces(sorted: List<Card>, maxWidth: Float = 200f, onTap: (() -> Unit)? = null) {
    // الإنجليزي والفرنسي: نفس اتجاه اليد (هاص يسار)
    val faces = if (com.majlisk.app.i18n.I18n.rtl) sorted else sorted.reversed()
    // تحت اسم صاحبه: أوراق واضحة جنب بعض بدون تراكب، وتنزل لسطر ثاني لو ما كفّاها المكان
    val w = if (maxWidth < 100f) 34f else 38f; val h = w * 1.45f
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        // مروحة لكل اللاعبين (فوق وتحت والجنب): كل ورقة فوق اللي قبلها ومايلة، ورمزها في الزاوية يبقى ظاهر
        if (true) {
            val n = faces.size
            val step = if (n > 1) minOf(if (maxWidth < 100f) 14f else 22f, (maxWidth - w) / (n - 1)) else 0f
            val mid = (n - 1) / 2f
            Box(
                Modifier.clearAndSetSemantics { }.size((w + step * (n - 1)).dp, (h + 8f).dp)
                    .pointerInput(faces) { detectTapGestures { if (com.majlisk.app.data.Look.pro) onTap?.invoke() } },
            ) {
                faces.forEachIndexed { i, c ->
                    CardFaceBox(c, Modifier.absoluteOffset(x = (i * step).dp, y = 6.dp).size(w.dp, h.dp).graphicsLayer {
                        rotationZ = (i - mid) * minOf(12f, 40f / maxOf(1, n - 1))
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1.3f)
                    })
                }
            }
            return@CompositionLocalProvider
        }
        FlowRow(
            Modifier.clearAndSetSemantics { }.widthIn(max = maxWidth.dp)
                // لمسة على الأوراق الصغيرة تكبّرها وسط الطاولة
                .pointerInput(faces) { detectTapGestures { if (com.majlisk.app.data.Look.pro) onTap?.invoke() } },
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            faces.forEach { c -> CardFaceBox(c, Modifier.size(w.dp, h.dp)) }
        }
    }
}


/** مشروع اللاعب اللي على الجنب: داخل عموده بالضبط. لين ٣ أوراق سطر واحد، وأكثر سطرين (فوق: النص الأول).
 *  الأوراق متراكبة بالعرض على قد العمود، وزاوية الرقم والنوع تبقى ظاهرة في كل ورقة */
@Composable
private fun SideProject(sorted: List<Card>, onTap: () -> Unit) {
    val w = 30f; val h = w * 1.45f; val rowGap = 22f
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().height((h + rowGap + 4f).dp).clearAndSetSemantics { },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (sorted.isEmpty()) return@BoxWithConstraints
        val faces = if (com.majlisk.app.i18n.I18n.rtl) sorted else sorted.reversed()
        val avail = maxWidth.value.coerceAtLeast(w)
        val perRow = if (faces.size <= 3) faces.size else (faces.size + 1) / 2
        val step = if (perRow > 1) minOf(16f, (avail - w) / (perRow - 1)) else 0f
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Box(Modifier.fillMaxSize().pointerInput(faces) { detectTapGestures { if (com.majlisk.app.data.Look.pro) onTap() } }) {
                faces.chunked(perRow).forEachIndexed { r, row ->
                    Box(Modifier.align(Alignment.TopCenter).offset(y = (rowGap * r).dp).size((w + step * (row.size - 1)).dp, h.dp)) {
                        row.forEachIndexed { i, c -> CardFaceBox(c, Modifier.absoluteOffset(x = (i * step).dp).size(w.dp, h.dp)) }
                    }
                }
            }
        }
    }
}

/** لوحة كشف المشروع: عنوانها وأوراقها */
private data class Spot(val title: String, val cards: List<Card>)
private val projectSpot = mutableStateOf<Spot?>(null)

/**
 * كشف المشروع: أول ما ينفرش مشروع تطلع أوراقه كبيرة وسط الطاولة في لوحة ذهبية (تنقلب ورقة ورقة)،
 * وبعد ثواني تختفي وتبقى الأوراق الصغيرة تحت اسم صاحبها. للعرض فقط — قارئ الشاشة يسمعها من الإعلان.
 */
@Composable
private fun ProjectSpotlight(v: TableView, g: GameView, text: BalootText) {
    // ميزة للمشتركين في الباقة الاحترافية بس (غيرهم يشوفون الأوراق الصغيرة تحت الاسم)
    if (!com.majlisk.app.data.Look.pro || (com.majlisk.app.BuildConfig.DEBUG && v.id == "demo-flat")) return
    val queue = remember { androidx.compose.runtime.mutableStateListOf<Spot>() }
    val now = (0..3).map { text.faces(it) }
    // مرة وحدة بس لكل لاعب في الصكة، ووقت اللفة الثانية نفسها بس (ما تنعاد لو انبنت الشاشة أو رجع الاتصال، وما تطلع في الثالثة)
    val hand = "${v.id}|${g.dealer}|${g.scores.joinToString(",")}"
    LaunchedEffect(now) {
        if (g.phase != "playing" || g.trickNo != 1) return@LaunchedEffect
        now.forEachIndexed { seat, cards ->
            if (cards.isNotEmpty() && ProjectsShown.add("$hand|$seat")) {
                val kinds = g.declared.filter { it.seat == seat && it.faces.isNotEmpty() }.flatMap { it.kinds }.map { PROJECT_KIND_NAMES[it] ?: it }
                val name = v.seats.getOrNull(seat)?.username ?: "اللاعب"
                queue.add(Spot("مشروع $name" + if (kinds.isEmpty()) "" else ": " + kinds.joinToString(" و"), cards))
            }
        }
    }
    val spot = projectSpot.value
    LaunchedEffect(queue.size, spot) { if (spot == null && queue.isNotEmpty()) projectSpot.value = queue.removeAt(0) }
    if (spot == null) return
    key(spot) {
        val reader = com.majlisk.app.a11y.Announcer.readerOn
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(4500); if (projectSpot.value === spot) projectSpot.value = null }
        val enter = remember { androidx.compose.animation.core.Animatable(if (reader) 1f else 0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, androidx.compose.animation.core.tween(400)) }
        val shape = RoundedCornerShape(20.dp)
        val w = if (spot.cards.size >= 5) 54f else 62f
        Column(
            Modifier.wrapContentSize(unbounded = true)
                // اللوحة تطلع من الطاولة: تميل وتكبر وهي تظهر
                .graphicsLayer { alpha = enter.value; scaleX = 0.8f + 0.2f * enter.value; scaleY = scaleX; rotationX = 35f * (1f - enter.value); cameraDistance = 14f * density }
                .shadow(24.dp, shape)
                .background(Brush.verticalGradient(listOf(Color(0xF51D2C3D), Color(0xF50A111D))), shape)
                .border(1.5.dp, Brush.linearGradient(listOf(Palette.goldSoft, Palette.gold, Color(0xFF8A6A1F))), shape)
                .pointerInput(Unit) { detectTapGestures { projectSpot.value = null } }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(spot.title, color = Palette.goldSoft, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                // جنب بعض بدون تراكب، خمس في السطر
                spot.cards.chunked(5).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEachIndexed { i, c ->
                            val flip = remember { androidx.compose.animation.core.Animatable(if (reader) 1f else 0f) }
                            LaunchedEffect(Unit) { kotlinx.coroutines.delay(150L + (r * 5 + i) * 110L); flip.animateTo(1f, androidx.compose.animation.core.tween(380)) }
                            val mid = (row.size - 1) / 2f
                            CardFaceBox(c, Modifier.size(w.dp, (w * 1.45f).dp).graphicsLayer {
                                // كل ورقة تنقلب على وجهها، وترتاح مايلة شوي كأنها مفروشة باليد
                                rotationY = -90f * (1f - flip.value); cameraDistance = 10f * density
                                rotationZ = (i - mid) * 3f; translationY = (i - mid) * (i - mid) * 2f * density
                                alpha = if (flip.value > 0.02f) 1f else 0f
                            })
                        }
                    }
                }
            }
        }
    }
}

/** ورقة بحجم أوراق الطاولة: خلفية بيضاء وزوايا وظل */
@Composable
internal fun CardFaceBox(card: Card, modifier: Modifier = Modifier.size(58.dp, 84.dp), corner: androidx.compose.ui.unit.Dp = 6.dp) {
    // سُمك الورقة: حافة رمادية تحتها، وظل أعمق
    Box(modifier.shadow(8.dp, RoundedCornerShape(corner))) {
        Box(Modifier.matchParentSize().absoluteOffset(y = 1.5.dp).background(Color(0xFFB9B4A6), RoundedCornerShape(corner)))
        val edge = com.majlisk.app.data.Look.edge
        CardFace(card, Modifier.matchParentSize().clip(RoundedCornerShape(corner)).background(Color.White).border(if (edge == Color(0xFFCFC9B8)) 0.5.dp else 2.dp, edge, RoundedCornerShape(corner)))
    }
}

/**
 * ورقة في اليد: تبقى قابلة للتركيز حتى وهي غير مسموحة، فلا يقفز مؤشر قارئ الشاشة حين ينتهي دورك.
 * لا نعلن "غير متاحة" كحالة: تغيّرها لحظة انتهاء دورك كان يجعل قارئ الشاشة يعيد قراءة الورقة المحددة.
 */
@Composable
private fun HandCard(card: Card, legal: Boolean, fanAngle: Float, modifier: Modifier, actions: List<Pair<String, () -> Unit>> = emptyList(), corner: androidx.compose.ui.unit.Dp = 6.dp, size: Float, dy: Float, onPlay: () -> Unit) {
    val tap = { if (legal) onPlay() else { Sounds.illegal(); Announcer.announceNow("غير متاحة") } }
    Box(
        modifier
            .focusable()
            // اسم الورقة دائماً (ما نفرّغه أبداً: كان يُقرأ "فاضي" أو "مسافة")
            .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { tap() }.semantics(mergeDescendants = true) {
                contentDescription = com.majlisk.app.i18n.tr(card.label)
                role = Role.Button
                onClick { tap(); true }
                // الشراء والدبل كإجراءات على الورقة (للمكفوفين: ما يحتاجون يروحون للأزرار)
                if (actions.isNotEmpty()) customActions = actions.map { (label, run) -> com.majlisk.app.i18n.A11yAction(label) { run(); true } }
            },
    ) {
        // ميلانها ونزولها، والمسموح لعبها بإطار ذهبي فقط فيبقى شكل المروحة واحداً
        Box(
            Modifier.absoluteOffset(0.dp, dy.dp).size(size.dp, (size * 1.45f).dp).graphicsLayer { rotationZ = fanAngle }
                .then(if (legal) Modifier.border(3.dp, Palette.goldSoft, RoundedCornerShape(corner)) else Modifier),
        ) { CardFaceBox(card, Modifier.fillMaxSize(), corner) }
    }
}

/**
 * هوية الدور الحالي إن كان لك (null إن لم يكن): تتغير مع كل دور جديد لك حتى لو جاك مرتين ورا بعض
 * (أكلت الأكلة فبدأت التالية، أو رجع لك الدور في المزايدة أو الدبل)، فينقال "دورك" كل مرة
 */
fun turnKey(g: GameView): String? = if (!g.myTurn) null else
    listOf(g.phase, g.bidRound, g.hokmBidKey, g.contract?.buyer, g.doubling.level, g.trickNo, g.trick.size).joinToString("|")

private fun cardKey(c: Card) = "${c.suit}${c.rank}"


/**
 * أصوات اللعب: تُستدعى مع كل حالة تصل من الخادم (لا من الشاشة)، فتشتغل والتطبيق في الخلفية.
 * نقارن الحالة الجديدة بالسابقة لنعرف ما حدث.
 */
class GameSoundTracker {
    private var prev: GameView? = null
    private var lastTurn: String? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var lastBidTurn: String? = null
    private var lastDoubleTurn: String? = null

    fun update(v: TableView) {
        val g = v.game ?: run { prev = null; lastTurn = null; return }
        val p = prev
        prev = g
        if (p != null) {
            gameSounds(p, g, v.mySeat, v)
            // اكتملت الأكلة: صوت سحبها قبل أن تذهب لصاحبها
            if (g.trickNo == p.trickNo + 1 && g.lastTrick != null && g.trick.isEmpty()) Sounds.after(TRICK_HOLD_MS) { Sounds.collect() } // نفس لحظة انسحاب الأوراق
            // «سوا»: انتهى كشف الأوراق، تتجمع وتنحسب الصكة
            if (p.sawaHands != null && g.sawaHands == null) Sounds.collect()
        }
        // نغمة الدور (فورية، قبل إعلان "دورك")
        val key = turnKey(g)
        if (key != null && key != lastTurn) Sounds.turn(Announcer.readerOn)
        lastTurn = key
        // أثناء المزايدة: قارئ الشاشة يقول «دور فلان» لما ينتقل الدور لغيرك (ودورك يقوله التعليق الصوتي)
        // بعد التوزيع: «دور فلان» ينتظر لين تخلص مهلة التوزيع (فتنسمع ورقة الأرض كاملة)
        val bidTurn = if (g.phase == "bidding" && !g.dealing && g.turn != v.mySeat) "${g.phase}|${g.bidRound}|${g.turn}" else null
        if (bidTurn != null && bidTurn != lastBidTurn) {
            val who = v.seats.getOrNull(g.turn)?.username ?: "مقعد ${g.turn + 1}"
            main.postDelayed({ Announcer.announceGame("دور $who") }, 700)
        }
        lastBidTurn = bidTurn
        // قرار الدبل: «دور فلان» ثم خياراته (بس أو دبل/ثري/فور/قهوة)
        val deciders = if (g.phase == "doubling") g.doubling.deciders else emptyList()
        val dblTurn = if (deciders.isEmpty()) null else "${g.doubling.level}|$deciders"
        if (dblTurn != null && dblTurn != lastDoubleTurn) {
            val label = g.doubling.label
            val me = v.mySeat
            val text = if (me != null && me in deciders) "دورك، بس أو $label" else {
                val names = deciders.map { v.seats.getOrNull(it)?.username ?: "مقعد ${it + 1}" }
                "دور ${names.joinToString(" و")}، ${if (names.size > 1) "يختارون" else "يختار"} بس أو $label"
            }
            main.postDelayed({ Announcer.announceGame(text) }, 700)
        }
        lastDoubleTurn = dblTurn
    }
}

private fun gameSounds(prev: GameView, g: GameView, mySeat: Int?, v: TableView) {
    val total = { x: GameView -> x.handCounts.sum() }
    if (total(g) > total(prev)) Sounds.deal(total(g) - total(prev) > 12)
    // الكل قال بس في اللفتين: إعادة توزيع (نفس عدد الأوراق) بصوت التوزيع مثل بداية الجولة
    else if (g.phase == "bidding" && g.bidRound == 1 && prev.phase == "bidding" && (prev.bidRound == 2 || prev.dealer != g.dealer)) Sounds.deal(true)
    // الورقة الجديدة: آخر ورقة في الأكلة الحالية، أو الرابعة إن اكتملت الأكلة للتو
    val played: Pair<Card, Int>? = when {
        g.trickNo == prev.trickNo && g.trick.size > prev.trick.size -> g.trick.last().card to g.trick.last().seat
        // (لو الرابعة كانت ظاهرة قبل — لعبتها أنت لعب فوري — صوتها طلع خلاص)
        g.trickNo == prev.trickNo + 1 && g.lastTrick != null && g.lastTrick.size == 4 && prev.trick.size < 4 -> g.lastTrick[3].card to g.lastTrick[3].seat
        else -> null
    }
    // النار: رقمها الجديد من الخادم (أو ورقتك اللي لعبتها بالنار): صوت صفقة بدل صوت الورقة، والطاولة تهتز
    val newSlam = v.slamNo != null && v.slamNo != BalootFx.lastSlam
    if (v.slamNo != null) BalootFx.lastSlam = v.slamNo
    if (played != null) {
        val trump = g.contract?.takeIf { it.mode == "hokm" }?.trump
        val mine = played.second == mySeat && BalootFx.mineSlam
        if (mine || (newSlam && v.slamSeat == played.second && played.second != mySeat)) {
            if (mine) BalootFx.mineSlam = false
            Sounds.slam()
            android.os.Handler(android.os.Looper.getMainLooper()).post { BalootFx.shakeNo++ }
        }
        // أي ورقة حكم في الحكم (قطع أو أول ورقة في الأرض): صوت الحكم
        else if (trump != null && played.first.suit == trump) Sounds.cut() else Sounds.card()
    }
    // إعلان المشروع (اللفة الأولى): صوت كل مشروع
    // (القيد: صوت المشروع أول ما يختار نوعه، وعند الفرش صوت الكشف بس)
    if (g.kindDeclared.size > prev.kindDeclared.size) Sounds.project(g.kindDeclared.drop(prev.kindDeclared.size).map { it.second })
    else if (g.kindDeclared.isEmpty() && g.declared.size > prev.declared.size) Sounds.project(g.declared.drop(prev.declared.size).flatMap { it.kinds })
    // كشف أوراق المشروع (اللفة الثانية)
    if (g.declared.count { it.faces.isNotEmpty() } > prev.declared.count { it.faces.isNotEmpty() }) Sounds.projectReveal()
    if (g.balootSeat != null && prev.balootSeat == null) Sounds.baloot()
    // القيد: صوت التسجيلة الصحيحة أو الغلط
    g.qaidCorrect?.let { if (prev.qaidCorrect == null) Sounds.qaid(it) }
    // نهاية الصكة (بعد صوت سحب الأكلة الأخيرة)، ثم نهاية المباراة
    val r = g.lastHand
    if (r != null && prev.lastHand == null) {
        val team = mySeat?.let { teamOf(it) }
        val result = if (team == null) "neutral" else {
            val mine = r.points.getOrElse(team) { 0 }; val theirs = r.points.getOrElse(1 - team) { 0 }
            if (mine > theirs) "win" else if (mine < theirs) "lose" else "neutral"
        }
        Sounds.after(TRICK_HOLD_MS + 200) { Sounds.handEnd(result, r.kaboot != null) }
        // المشاهد يسمع صوت الفوز، والخسران بس يسمع صوت الخسارة
        if (g.outcomeStatus == "won") Sounds.after(TRICK_HOLD_MS + 1600) { Sounds.matchEnd(team == null || g.outcomeWinner == team) }
    } else if (g.outcomeStatus == "won" && prev.outcomeStatus != "won") {
        // القيد والقطع: النتيجة طلعت بعد مهلة التسجيلة
        val team = mySeat?.let { teamOf(it) }
        Sounds.after(300) { Sounds.matchEnd(team == null || g.outcomeWinner == team) }
    }
    // المزايدة والدبل: أصوات منطوقة يرسلها الخادم مع الإعلان (Sounds.voices)
}

private val PROJECT_KIND_NAMES = mapOf("sira" to "سرا", "fifty" to "خمسين", "hundred" to "مية", "fourHundred" to "أربعمية")
internal val QAID_OPTIONS = listOf(
    "noRaise" to "ما طلع بالحكم", "noTrump" to "ما دق بالحكم", "revoke" to "قاطع",
    "lockedLead" to "تربيع بحكم مقفل", "badSawa" to "سوا غلط",
)

/** القيد والقطع: أزرار تسجيلة، وإعلان مشروع، وسوا */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QaidButtons(v: TableView, g: GameView, act: (org.json.JSONObject) -> Unit, modifier: Modifier) {
    var qaidOpen by remember { mutableStateOf(false) }
    var projectOpen by remember { mutableStateOf(false) }
    // اسم اللاعب يوقف اللعب عند الكل ويبدأ المؤقت على طول (FreeQaidLayer)، وما فيه تراجع بعده: «تربيع بحكم مقفل» و«سوا غلط» داخل نفس الشاشة
    val openFree = { s: Int -> qaidOpen = false; act(jsonOf("type" to "qaidOpen", "target" to s)) }
    // أزرار عريضة تتقاسم عرض الصف
    val btn: @Composable androidx.compose.foundation.layout.RowScope.(String, () -> Unit) -> Unit = { t, run ->
        com.majlisk.app.ui.RaisedButton(t, run, Modifier.weight(1f), minHeight = 48.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp), fontSize = 16.sp, maxLines = 1)
    }
    // أزرار صغيرة (عشان الطاولة ما تطول وتتحرك فوق وتحت)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        // الخانة الفاضية تبقى مكانها
        val empty = @Composable { Spacer(Modifier.weight(1f)) }
        // الترتيب ثابت: المشروع يمين (إعلانه، وبعده فرشه في نفس المكان)، وتسجيلة في النص، وسوا يسار
        if (g.actions.declareKinds.isNotEmpty()) btn("إعلان مشروع", { projectOpen = true })
        // فرش المشروع (اللفة الثانية): ضغطة وحدة وينفرش لحاله (أو يحدد أوراقه بنفسه لو الخيار شغال). ما تضغطه = تلعب عادي ويروح المشروع
        else if (g.actions.canShowProject) btn("فرش المشروع", { if (v.pickProject) ProjectPick.open = true else act(jsonOf("type" to "showProject")) })
        else if (g.actions.canProject && v.manualProjects) btn("إعلان مشروع", { act(jsonOf("type" to "declareProject")) })
        else empty()
        if (g.actions.qaidTargets.isNotEmpty()) btn("تسجيلة", { qaidOpen = true }) else empty()
        if (g.actions.canSawa) btn("سوا", { act(jsonOf("type" to "sawa")) }) else empty()
    }
    if (qaidOpen) com.majlisk.app.ui.MajliskDialog("تسجيلة على مين؟", { qaidOpen = false }, onBack = { qaidOpen = false }) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            g.actions.qaidTargets.forEach { s -> com.majlisk.app.ui.SmallButton(v.seats.getOrNull(s)?.username ?: "لاعب", { openFree(s) }, primary = true) }
        }
    }
    if (projectOpen) com.majlisk.app.ui.MajliskDialog("نوع مشروعك", { projectOpen = false }, onBack = { projectOpen = false }) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            g.actions.declareKinds.forEach { k ->
                com.majlisk.app.ui.SmallButton(PROJECT_KIND_NAMES[k] ?: k, { projectOpen = false; act(jsonOf("type" to "declareKind", "kind" to k)) }, primary = true)
            }
        }
        Note(if (v.pickProject) "في اللفة اللي بعدها اضغط «فرش المشروع» وحدد أوراقه بنفسك." else "في اللفة اللي بعدها اضغط «فرش المشروع» وينفرش لحاله.")
    }
    // راح وقته: النافذة تقفل
    LaunchedEffect(g.actions.canShowProject) { if (!g.actions.canShowProject) ProjectPick.open = false }
    if (ProjectPick.open && g.actions.canShowProject) ProjectPickDialog(v, g, act)
}

/** رسالة خفيفة أسفل الشاشة: ثانية ونص وتختفي، طافية فوق الطاولة فما تحرك شي (وقارئ الشاشة يقراها من الإعلان) */
@Composable
fun TipBanner(modifier: Modifier = Modifier) {
    val n by com.majlisk.app.data.TableTip.state.collectAsState()
    var shown by remember { mutableStateOf("") }
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(n) {
        val x = n ?: return@LaunchedEffect
        // قديمة (الشاشة انبنت من جديد): ما ترجع
        if (System.nanoTime() - x.second > 1_500_000_000L) return@LaunchedEffect
        shown = com.majlisk.app.i18n.tr(x.first); on = true; kotlinx.coroutines.delay(1500); on = false
    }
    androidx.compose.animation.AnimatedVisibility(on, modifier, androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)), androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200))) {
        Text(shown, color = Color.White, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).background(Color(0xE6202428), RoundedCornerShape(22.dp))
                .border(1.dp, Palette.gold, RoundedCornerShape(22.dp)).padding(horizontal = 18.dp, vertical = 11.dp).clearAndSetSemantics { })
    }
}

/** تنبيه لحظة فوق الطاولة (٤ ثواني)، وقارئ الشاشة يقرأه من نفسه. home = فوق الرئيسية بعد ما انقفلت الطاولة */
@Composable
fun NoticeBanner(modifier: Modifier = Modifier, home: Boolean = false) {
    val n by (if (home) com.majlisk.app.data.TableNotice.homeState else com.majlisk.app.data.TableNotice.state).collectAsState()
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(n) { val x = n ?: return@LaunchedEffect; shown = x.first; kotlinx.coroutines.delay(4000); shown = null }
    shown?.let {
        Text(it, color = Palette.text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = modifier.padding(horizontal = 24.dp).background(Palette.danger.copy(alpha = 0.95f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp).clearAndSetSemantics { })
    }
}

/** قارئ الشاشة: «، متوسط» بعد اسم اللاعب في باقي الألعاب (البلوت يقولها في بطاقته) */
internal fun lvlSay(v: TableView, seat: Int): String =
    if (v.kind == "baloot" || v.seats.getOrNull(seat)?.isBot == true) "" else v.levels[seat]?.let { "، ${LEVEL_NAMES.getOrElse(it) { "" }}" } ?: ""
