package com.majlisk.app.bowling

import android.app.ActivityManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.customActions
import com.majlisk.app.table.SwipeDir
import com.majlisk.app.table.TableGestures
import com.majlisk.app.table.tableGestureArea
import com.majlisk.app.a11y.Announcer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File

private val Gold = Color(0xFFFFC766)
private val GoldDeep = Color(0xFFC9A227)
private val Ink = Color(0xFF0E0B09)
private val Card = Color(0xE6151110)
private val Cream = Color(0xFFF4EFE2)
private val Dim = Color(0xFFB9AE98)

/** إعدادات المباراة اللي يختارها اللاعب قبل البدء */
data class BowlingSetup(
    val names: List<String>,
    val bots: List<Int>,
    val passAndPlay: Boolean,
    val theme: String,
    /** كورة كل مقعد (معرّفات كريم) */
    val balls: List<String> = emptyList(),
    /** مقعد هذا الجوال (في الأونلاين) */
    val local: Int = 0,
    /** غرفة الأونلاين (null = على نفس الجوال) */
    val online: BowlingOnline? = null,
)

/**
 * لعبة البولينج: شاشة اختيار (تدريب / ضد البوت / مع أخوياك على نفس الجوال + الثيم)،
 * بعدها المشهد ثلاثي الأبعاد على SurfaceView والواجهة (النقاط والتعليمات) فوقه.
 * (نسخة تجريبية على فرع البولينج بس)
 */
class BowlingActivity : ComponentActivity() {
    private var handle = 0L
    private companion object { const val AIM_STEPS = 5; const val AIM_STEP_M = 0.42f / 5 }
    private var audio: BowlingAudio? = null
    private var running = false
    private var lastFrameNs = 0L
    private val ints = IntArray(58)
    private val floats = FloatArray(6)
    private val evInts = IntArray(6)
    private val evFloats = FloatArray(3)
    private var surfaceView: SurfaceView? = null
    private val hudState = mutableStateOf(BowlingHud())
    private val ballSpotState = mutableStateOf<FloatArray?>(null)
    private val spotBuf = FloatArray(3)
    private val bannerState = mutableStateOf<Pair<String, Long>?>(null)
    private val gameOverState = mutableStateOf<Int?>(null)
    private val errorState = mutableStateOf<String?>(null)
    /** القاعة تجهز رسومياتها (الشيدرات وأول إطار مخفي) — تنعرض شاشة التحميل بدل صورة متقطعة */
    private val loadingState = mutableStateOf(true)
    /** الشاشة أسرع من 100 هرتز ولا قدرنا ننزلها لـ60: نرسم إطار ونترك إطار */
    private var skipAlternate = false
    /** «تبي تطلع؟» (زر الخروج، أو الرجوع بالإيماءة/الزر مثل الطاولات) */
    private val exitAsk = mutableStateOf(false)
    /** قائمة الطاولة (نفس باقي الألعاب): الرجوع يفتحها بدل سؤال الخروج */
    private val menuOpen = mutableStateOf(false)
    private var names: List<String> = emptyList()
    private var online: BowlingOnline? = null
    /** كورتك وقاعتك: تنختار من «المظهر» في التطبيق (مو من هنا) */
    private val myBall get() = BowlingLooks.ball(this)
    private val myTheme get() = BowlingLooks.hall(this)
    private fun ballsFor(n: Int) = BowlingLooks.ballsFor(this, n)
    private var sensors: SensorManager? = null
    private var lastRoll = 0f
    private var lastPitch = 0f
    private var lastSensorNs = 0L
    private var calibrateNext = true
    // يتحدث كل مرة (لو شغّل قارئ الشاشة وهو في اللعبة)
    private val talkBack get() = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        preferSixtyHz()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // تنفتح من الطاولة: الطاولة ورقم غرفة المباراة (البولينج صار من ضمن الطاولات)
        val tableId = intent?.getStringExtra("table").orEmpty()
        val roomId = intent?.getStringExtra("room").orEmpty()
        voiceUid = intent?.getStringExtra("uid").orEmpty()
        voiceTable = tableId
        val ciPractice = intent?.getBooleanExtra("ci_practice", false) == true
        if (!ciPractice && (tableId.isEmpty() || roomId.isEmpty())) { finish(); return }
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                // فحص المحاكي في GitHub يفتح تدريب على طول (الشاشة مو مصدّرة: ما يقدر يفتحها إلا adb)
                var setup by remember { mutableStateOf(if (ciPractice) BowlingSetup(listOf("أنت"), listOf(-1), false, BowlingLooks.hall(this@BowlingActivity), ballsFor(1)) else null) }
                val room = remember { if (ciPractice) null else BowlingOnline(tableId, roomId).also { it.connect() } }
                DisposableEffect(room) {
                    room?.onStart = { st ->
                        // you = -1: تتفرج (ما لك دور). الروبوت: جوال واحد يرمي عنه (يختاره السيرفر)
                        setup = BowlingSetup(st.names, st.bots.map { if (it) 1 else -1 }, false, st.theme, st.balls, st.you, room)
                    }
                    room?.start?.let { room.onStart?.invoke(it) }
                    onDispose { room?.onStart = null }
                }
                // الرجوع (الزر أو الإيماءة) ما يطلّعك على طول: يسألك أول، مثل الطاولات
                // الرجوع: نفس باقي الألعاب، تنفتح قائمة الطاولة (إيقاف اللعبة، الأصدقاء، الدعوات، الإعدادات، المغادرة)
                val tableConn = BowlingNav.conn
                BackHandler {
                    when {
                        exitAsk.value -> exitAsk.value = false
                        menuOpen.value -> menuOpen.value = false
                        // أي أحد في الطاولة (لاعب أو متفرج، قبل المباراة أو بعدها): نفس قائمة الطاولة
                        tableConn != null -> menuOpen.value = true
                        gameOverState.value != null -> finish()
                        errorState.value != null || setup == null -> leaveTable()
                        else -> exitAsk.value = true
                    }
                }
                val notice = room?.notice?.value
                LaunchedEffect(notice) { notice?.let { banner(it.first) } }
                if (room?.aborted?.value == true) LaunchedEffect(Unit) { errorState.value = "توقفت المباراة" }
                // السحب بإصبعين (أو بإصبع مع TalkBack): نفس قراءات باقي الألعاب
                Box(Modifier.fillMaxSize().background(Ink).tableGestureArea()) {
                    val s = setup
                    when {
                        s != null -> GameScreen(s, onExit = { finish() })
                        room?.error?.value != null -> ErrorPanel(room.error.value!!) { leaveTable() }
                        else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("جاري الاتصال بالمباراة…", color = Cream, fontSize = 17.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                    if (menuOpen.value && tableConn != null) {
                        val tv by tableConn.view.collectAsState()
                        tv?.let { v ->
                            com.majlisk.app.table.TableMenu(v, BowlingNav.uid, tableConn,
                                onLeave = { menuOpen.value = false; if (!loadingState.value && errorState.value == null) exitAsk.value = true else leaveTable() },
                                onClose = { menuOpen.value = false })
                        }
                    }
                    // المحادثة الصوتية للطاولة: علامة ميكروفون صغيرة في الزاوية تحت يسار (بدون كتابة)
                    if (voiceTable.isNotEmpty() && voiceUid.isNotEmpty())
                        Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.BottomLeft).safeDrawingPadding().padding(12.dp)) {
                            com.majlisk.app.voice.VoiceButton(voiceTable, voiceUid, iconOnly = true)
                        }
                }
            }
        }
    }

    private var voiceUid = ""
    private var voiceTable = ""

    // ───────────── تشغيل اللعبة ─────────────

    private fun deviceTier(): Int {
        val am = getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gb = mi.totalMem / 1_000_000_000.0
        return when {
            am.isLowRamDevice || gb < 3.5 || Build.VERSION.SDK_INT < 26 -> 0  // ضعيف: خامات خفيفة
            gb < 6.5 -> 1
            else -> 2
        }
    }

    /** ينسخ ملف القاعة من داخل التطبيق لمجلد الملفات (مرة وحدة) عشان المحرك يقرأه مباشرة */
    private fun sceneFile(theme: String, lite: Boolean): File? {
        val name = "${theme}_${if (lite) "lite" else "hq"}.glb"
        val out = File(filesDir, "bowling/$name")
        return runCatching {
            val len = assets.openFd("bowling/halls/$name").use { it.length }
            if (!out.exists() || out.length() != len) {
                out.parentFile?.mkdirs()
                val tmp = File(out.path + ".tmp")
                assets.open("bowling/halls/$name").use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
                tmp.renameTo(out)
            }
            out
        }.getOrNull()
    }

    /** كور اللاعبين (ملفات ktx2 في bowling/balls): تنسخ مرة وحدة لمجلد الملفات عشان المحرك يقراها */
    private fun ballsDir(): File? = runCatching {
        val dir = File(filesDir, "bowling/balls")
        val files = assets.list("bowling/balls").orEmpty()
        if (files.isEmpty()) return null
        dir.mkdirs()
        for (f in files) {
            val out = File(dir, f)
            if (out.exists() && out.length() > 0) continue
            val tmp = File(dir, "$f.tmp")
            assets.open("bowling/balls/$f").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            tmp.renameTo(out)
        }
        dir
    }.getOrNull()

    private fun startGame(s: BowlingSetup) {
        if (handle != 0L) return
        loadingState.value = true
        if (!BowlingNative.load()) { errorState.value = "ما قدرنا نشغّل اللعبة على هذا الجوال"; return }
        val tier = deviceTier()
        val scene = sceneFile(s.theme, lite = tier == 0) ?: sceneFile(s.theme, lite = false)
        if (scene == null) { errorState.value = "ملفات اللعبة ناقصة"; return }
        names = s.names
        online = s.online
        handle = BowlingNative.create(
            scene.absolutePath, s.theme, s.names.joinToString(",") { it.replace(",", " ") }, s.bots.joinToString(","),
            s.local, s.passAndPlay, "ar", tier, 1, false,
            s.online != null, s.balls.joinToString(","), ballsDir()?.absolutePath ?: "",
        )
        if (handle == 0L) { errorState.value = "ما قدرنا نشغّل اللعبة على هذا الجوال"; return }
        audio = BowlingAudio(this)
        calibrateNext = true
        surfaceView?.holder?.surface?.takeIf { it.isValid }?.let { BowlingNative.setSurface(handle, it, surfaceView!!.width, surfaceView!!.height) }
        startLoop()
        startSensors()
    }

    private fun stopGame() {
        online?.close(); online = null
        running = false
        stopSensors()
        audio?.release(); audio = null
        if (handle != 0L) { BowlingNative.destroy(handle); handle = 0L }
        gameOverState.value = null
        bannerState.value = null
        hudState.value = BowlingHud()
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!running || handle == 0L) return
            // 60 إطار ثابتة: على شاشة 120 نتجاوز الإطار اللي يجي قبل وقته
            if (skipAlternate && lastFrameNs != 0L && now - lastFrameNs < 12_000_000L) {
                Choreographer.getInstance().postFrameCallback(this); return
            }
            val dt = if (lastFrameNs == 0L) 1.0 / 60 else ((now - lastFrameNs) / 1e9).coerceIn(0.0, 0.1)
            lastFrameNs = now
            if (loadingState.value) {
                // تجهيز الرسوميات تحت شاشة التحميل؛ رسائل الأونلاين تنتظر في طابورها لين نجهز
                BowlingNative.frame(handle, dt)
                if (BowlingNative.ready(handle)) loadingState.value = false
                Choreographer.getInstance().postFrameCallback(this); return
            }
            online?.let { o ->
                while (true) { val m = o.poll() ?: break; BowlingNative.netApply(handle, m) }
            }
            BowlingNative.frame(handle, dt)
            online?.let { o ->
                while (true) { val m = BowlingNative.netTake(handle) ?: break; o.send(m) }
            }
            drainEvents()
            speakPending()
            val (hud, f) = BowlingHud.read(handle, ints, floats)
            audio?.roll(f[1], f[2], f[3])
            if (hud != hudState.value) hudState.value = hud
            if (talkBack) {
                val ok = BowlingNative.ballScreen(handle, spotBuf)
                val old = ballSpotState.value
                if (!ok) { if (old != null) ballSpotState.value = null }
                else if (old == null || kotlin.math.abs(old[0] - spotBuf[0]) > 0.004f || kotlin.math.abs(old[1] - spotBuf[1]) > 0.004f ||
                    kotlin.math.abs(old[2] - spotBuf[2]) > 0.003f) ballSpotState.value = spotBuf.copyOf()
            }
            if (hud.state == BowlingNative.AIMING && hud.localTurn && calibrateNext) {
                BowlingNative.calibrate(handle, lastRoll, lastPitch); calibrateNext = false
            }
            if (hud.state != BowlingNative.AIMING) calibrateNext = true
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** نطلب من الشاشة 60 هرتز (نفس الدقة) إذا تدعمها؛ وإلا نتجاوز إطار من كل اثنين فوق 100 هرتز */
    private fun preferSixtyHz() {
        @Suppress("DEPRECATION")
        val d = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return
        val cur = d.mode
        val sixty = d.supportedModes.firstOrNull {
            it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight && kotlin.math.abs(it.refreshRate - 60f) < 1f
        }
        if (sixty != null) {
            window.attributes = window.attributes.also { it.preferredDisplayModeId = sixty.modeId }
            skipAlternate = false
        } else {
            skipAlternate = cur.refreshRate > 100f
        }
    }

    private fun startLoop() {
        if (running) return
        running = true
        lastFrameNs = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun drainEvents() {
        while (true) {
            val text = BowlingNative.pollEvent(handle, evInts, evFloats) ?: break
            when (evInts[0]) {
                BowlingNative.EV_SOUND -> audio?.play(evInts[2], evFloats[0], evFloats[1], evFloats[2])
                BowlingNative.EV_HAPTIC -> vibrate(evInts[2], evInts[4])
                BowlingNative.EV_ANNOUNCE -> if (talkBack && text.isNotBlank()) pendingSpeech += text
                BowlingNative.EV_TURN -> {
                    val p = evInts[1]
                    banner(if (evInts[5] != 0) (if (names.size == 1) "الجولة ${evInts[2]}" else "دورك يا ${names.getOrElse(p) { "" }}") else "دور ${names.getOrElse(p) { "" }}")
                }
                BowlingNative.EV_RESULT -> banner(
                    when (evInts[3]) {
                        1 -> "سترايك! 🎳"
                        2 -> "سبير! ✨"
                        3 -> "طاحت في القناة"
                        else -> if (evInts[2] == 0) "ما طاح شي" else if (evInts[2] == 1) "طاحت قارورة وحدة" else if (evInts[2] == 2) "طاحت قارورتين" else "طاحت ${evInts[2]} قوارير"
                    },
                )
                BowlingNative.EV_GAME_OVER -> gameOverState.value = evInts[1]
            }
        }
    }

    // قارئ الشاشة: كل إعلان جديد كان يقطع اللي قبله (النتيجة وكم باقي، ثم المجموع، ثم الإعادة)، فما ينسمع كم طاح.
    // نجمع اللي يجي مع بعض في جملة وحدة، واللي بعده ينتظر لين يخلص الكلام (تقدير بطول النص)
    private val pendingSpeech = mutableListOf<String>()
    private var speechBusyUntil = 0L
    private fun speakPending() {
        if (pendingSpeech.isEmpty()) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now < speechBusyUntil) return
        val text = pendingSpeech.joinToString("، ")
        pendingSpeech.clear()
        surfaceView?.announceForAccessibility(text)
        speechBusyUntil = now + 700 + 75L * text.length
    }

    private fun readSwipe(dir: SwipeDir) {
        val h = hudState.value
        val aimingMine = h.state == BowlingNative.AIMING && h.localTurn
        // مع TalkBack الرمية (نقرتين وإمساك وسحب لفوق) توصلنا مثل السحب لفوق: وقت دورك ما نقرأ عليها
        if (dir == SwipeDir.Up && aimingMine && Announcer.readerOn) return
        val text = when (dir) {
            SwipeDir.Up -> "${if (h.localTurn) "دورك" else "دور ${names.getOrElse(h.current) { "" }}"}، الجولة ${h.frame.coerceAtMost(10)} من 10، الرمية ${h.ball}"
            SwipeDir.Down -> "النقاط: " + (0 until h.players).joinToString("، ") { "${names.getOrElse(it) { "" }} ${h.totals.getOrElse(it) { 0 }}" }
            SwipeDir.Left -> (0 until 10).count { h.standing shr it and 1 == 1 }.let { if (it == 0) "طاحت كل القوارير" else "باقي $it قوارير واقفة" }
            SwipeDir.Right -> if (aimingMine) "مكان الكورة: ${aimLabel(aimStep(h.aim))}" else if (h.isBot) "البوت يرمي" else "انتظر دورك"
        }
        surfaceView?.announceForAccessibility(text) ?: window.decorView.announceForAccessibility(text)
    }

    private fun banner(text: String) { bannerState.value = text to System.nanoTime() }

    @Suppress("DEPRECATION")
    private fun vibrate(intensity: Int, ms: Int) {
        if (intensity <= 0 || ms <= 0) return
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!v.hasVibrator()) return
        // الاهتزاز زيادة: لو رفضه الجوال ما يطلّعنا من اللعبة
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms.toLong(), (intensity * 2.55f).toInt().coerceIn(1, 255)))
            else v.vibrate(ms.toLong())
        }
    }

    // ───────────── الإمالة (توجيه الكورة) ─────────────

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val gx = e.values[0]; val gy = e.values[1]; val gz = e.values[2]
            // الإمالة يمين = طرف الجوال اليمين ينزل
            lastRoll = kotlin.math.atan2(-gx, kotlin.math.sqrt(gy * gy + gz * gz))
            lastPitch = kotlin.math.atan2(gz, gy)
            val dt = if (lastSensorNs == 0L) 0.016f else ((e.timestamp - lastSensorNs) / 1e9f).coerceIn(0f, 0.1f)
            lastSensorNs = e.timestamp
            if (handle != 0L) BowlingNative.tilt(handle, lastRoll, lastPitch, dt)
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun startSensors() {
        val sm = getSystemService(SensorManager::class.java) ?: return
        sensors = sm
        val s = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm.registerListener(sensorListener, s, SensorManager.SENSOR_DELAY_GAME)
    }

    private fun stopSensors() { sensors?.unregisterListener(sensorListener); lastSensorNs = 0L }

    override fun onPause() {
        super.onPause()
        running = false
        stopSensors()
        audio?.pause()
    }

    override fun onResume() {
        super.onResume()
        if (handle != 0L) { audio?.resume(); startSensors(); startLoop() }
    }

    /** مقعدك في المباراة (-1 = تتفرج) */
    private var localSeat = -1

    override fun onDestroy() {
        if (!isChangingConfigurations) BowlingNav.open = false
        stopGame()
        super.onDestroy()
    }

    // ───────────── الشاشات ─────────────

    @Composable
    private fun GameScreen(setup: BowlingSetup, onExit: () -> Unit) {
        val hud by hudState
        val error by errorState
        localSeat = setup.local
        LaunchedEffect(setup) { errorState.value = null; startGame(setup) }
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { ctx ->
                SurfaceView(ctx).also { sv ->
                    surfaceView = sv
                    sv.contentDescription = "ملعب البولينج"
                    }
                    sv.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {}
                        override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {
                            if (Build.VERSION.SDK_INT >= 30) runCatching {
                                h.surface.setFrameRate(60f, android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
                            }
                            if (handle != 0L) BowlingNative.setSurface(handle, h.surface, w, hh)
                        }
                        override fun surfaceDestroyed(h: SurfaceHolder) { if (handle != 0L) BowlingNative.setSurface(handle, null, 0, 0) }
                    })
                    sv.setOnTouchListener { v, ev ->
                        if (handle == 0L) return@setOnTouchListener false
                        val a = when (ev.actionMasked) {
                            MotionEvent.ACTION_DOWN -> 0; MotionEvent.ACTION_MOVE -> 1; MotionEvent.ACTION_UP -> 2
                            MotionEvent.ACTION_CANCEL -> 3; else -> -1
                        }
                        if (a >= 0) {
                            // اللمسات المتراكمة بين الإطارات تعطي سرعة سحب أدق
                            if (a == 1) for (i in 0 until ev.historySize)
                                BowlingNative.touch(handle, 1, ev.getHistoricalX(i) / v.width, ev.getHistoricalY(i) / v.height, ev.getHistoricalEventTime(i) / 1000.0)
                            BowlingNative.touch(handle, a, ev.x / v.width, ev.y / v.height, ev.eventTime / 1000.0)
                            if (a == 2) v.performClick()
                        }
                        true
                    }
                }
            }, modifier = Modifier.fillMaxSize())
            if (error != null) ErrorPanel(error!!) { if (online != null) leaveTable() else onExit() }
            else if (loadingState.value) LoadingPanel()
            else Hud(hud, onExit)
        }
    }

    @Composable
    private fun LoadingPanel() {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text("جاري تجهيز الصالة…", color = Color.White, fontSize = 18.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }

    @Composable
    private fun Hud(hud: BowlingHud, onExit: () -> Unit) {
        var confirmExit by exitAsk
        val banner by bannerState
        val winner by gameOverState
        // إيماءات القراءة: نفس باقي الألعاب (فوق الدور، تحت النقاط، يسار القوارير، يمين مكان الكورة).
        // لما تقفل اللعبة ترجع إيماءات الطاولة اللي تحتها
        DisposableEffect(Unit) {
            val prev = TableGestures.handler
            val h: (SwipeDir) -> Unit = { readSwipe(it) }
            TableGestures.handler = h
            onDispose { if (TableGestures.handler === h) TableGestures.handler = prev }
        }
        Box(Modifier.fillMaxSize()) {
        // قارئ الشاشة: مكان الكورة الحقيقي على الشاشة (فوق المشهد بالضبط)
        if (talkBack && hud.state == BowlingNative.AIMING && hud.localTurn) BallSpot()
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (BowlingNav.conn != null) RoundButton("☰", "القائمة") { menuOpen.value = true }
                    else RoundButton("✕", "خروج من اللعبة") { confirmExit = true }
                    Spacer(Modifier.width(8.dp))
                    Text("الجولة ${hud.frame.coerceAtMost(10)} من 10", color = Cream, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    PinDiagram(hud.standing)
                }
                ScoreStrip(hud)
            }
            // تنبيه الدور والنتيجة
            banner?.let { (text, at) ->
                var show by remember(at) { mutableStateOf(true) }
                LaunchedEffect(at) { delay(1900); show = false }
                AnimatedVisibility(show, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
                    Text(text, color = Gold, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xB3000000)).padding(horizontal = 26.dp, vertical = 14.dp)
                            .clearAndSetSemantics { })
                }
            }
            // تحت: أزرار التخطي، وشريط الإمالة وقت التدحرج، ودور مين (ما فيه شرح ولا أزرار تحريك:
            // الكورة تنسحب يمين ويسار بالإصبع، ومع قارئ الشاشة بالنقر المزدوج مع الإمساك)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    hud.state == BowlingNative.SEATED || hud.state == BowlingNative.MOVE_TO_LANE ->
                        Pill("تخطي ⏭", "تخطي الحركة والذهاب للمسار") { if (handle != 0L) BowlingNative.skip(handle) }
                    hud.state == BowlingNative.ROLLING && hud.localTurn -> TiltBar(hud.tilt)
                    hud.state == BowlingNative.AIMING && !hud.localTurn -> Hint(if (hud.isBot) "البوت يجهز رميته…" else "دور ${names.getOrElse(hud.current) { "" }}")
                }
            }
            if (winner != null) GameOver(hud, winner!!, onAgain = null, onExit = onExit)
            if (confirmExit) ConfirmExit(online != null, onYes = { confirmExit = false; if (online != null) leaveTable() else onExit() }, onNo = { confirmExit = false })
        }
        }
    }

    /**
     * قارئ الشاشة: مربع فوق الكورة نفسها (يتبعها). تمرّر إصبعك على الشاشة ولما توصل الكورة يقول «أنت على الكورة».
     * بعدها تنقر مرتين والثانية تمسكها، وتسحب لفوق: TalkBack يوصّل سحبتك للعبة من مكان الكورة،
     * فسرعة السحب قوة الرمية واتجاهه انحرافها، مثل المبصر بالضبط. (ما فيه زر رمي)
     */
    /** مكان الكورة بخطوات: من 5 يسار (-5) لين 5 يمين (+5)، و0 النص */
    private fun aimStep(aim: Float) = kotlin.math.round(aim / AIM_STEP_M).toInt().coerceIn(-AIM_STEPS, AIM_STEPS)
    private fun aimLabel(step: Int) = if (step == 0) "0" else "${kotlin.math.abs(step)} من $AIM_STEPS ${if (step > 0) "يمين" else "يسار"}"
    private fun moveAimStep(dir: Int): Boolean {
        if (handle == 0L) return false
        val aim = hudState.value.aim
        val target = (aimStep(aim) + dir).coerceIn(-AIM_STEPS, AIM_STEPS)
        BowlingNative.nudgeAim(handle, target * AIM_STEP_M - aim)
        hudState.value = hudState.value.copy(aim = target * AIM_STEP_M)
        // اللعبة نفسها تقول المكان («2 من 5 يمين» أو «0»)
        return true
    }

    @Composable
    private fun BallSpot() {
        val spot by ballSpotState
        val b = spot ?: return
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val size = maxOf(64.dp, maxHeight * (b[2] * 2.6f))
            val x = maxWidth * b[0] - size / 2
            val y = maxHeight * b[1] - size / 2
            val step = aimStep(hudState.value.aim)
            Box(Modifier.offset(x, y).size(size).semantics {
                contentDescription = "أنت على الكورة. اسحب لفوق تتحرك يمين، ولتحت تتحرك يسار. انقر مرتين وامسك في الضغطة الثانية واسحب لفوق للرمي، وسرعة السحب قوة الرمية واتجاهه انحرافها"
                stateDescription = aimLabel(step)
                // الإجراءات (TalkBack: اسحب لفوق أو لتحت): الكورة حبة يمين أو حبة يسار على نفس المسار، 5 خطوات كل جهة
                customActions = listOf(
                    androidx.compose.ui.semantics.CustomAccessibilityAction("يمين") { moveAimStep(+1) },
                    androidx.compose.ui.semantics.CustomAccessibilityAction("يسار") { moveAimStep(-1) },
                )
            })
        }
    }


    @Composable
    private fun ScoreStrip(hud: BowlingHud) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (p in 0 until hud.players) {
                val cur = p == hud.current
                val name = names.getOrElse(p) { "" }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (cur) Brush.verticalGradient(listOf(Color(0xE63A2A10), Color(0xE6201608))) else Brush.verticalGradient(listOf(Card, Card)))
                        .border(1.dp, if (cur) Gold else GoldDeep.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "$name، ${hud.totals.getOrElse(p) { 0 }} نقطة" },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = if (cur) Gold else Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                        Text("${hud.totals.getOrElse(p) { 0 }}", color = Cream, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    val marks = hud.marks.getOrElse(p) { "" }.split('|').takeLast(4).joinToString("  ")
                    Text(marks.ifBlank { "—" }, color = Dim, fontSize = 11.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
                }
            }
        }
    }

    @Composable
    private fun PinDiagram(standing: Int) {
        // مثلث القوارير: 7 8 9 10 / 4 5 6 / 2 3 / 1
        val rows = listOf(listOf(7, 8, 9, 10), listOf(4, 5, 6), listOf(2, 3), listOf(1))
        val count = (0 until 10).count { standing shr it and 1 == 1 }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Card).padding(6.dp)
                .semantics { contentDescription = "باقي $count قوارير واقفة" }) {
            for (r in rows) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (pin in r) Box(Modifier.size(8.dp).clip(CircleShape).background(if (standing shr (pin - 1) and 1 == 1) Cream else Color(0x33FFFFFF)))
            }
        }
    }

    @Composable
    private fun TiltBar(tilt: Float) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { contentDescription = "أمل الجوال يمين ويسار لتوجيه الكورة" }) {
            Text("أمل الجوال يمين ويسار لتوجيه الكورة", color = Cream, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(Modifier.width(220.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0x55FFFFFF))) {
                // الاتجاه على الشاشة: يمين = يمين حتى في واجهة عربية
                val x = (maxWidth - 18.dp) * ((tilt.coerceIn(-1f, 1f) + 1f) / 2f)
                Box(Modifier.offset(x = -x).align(Alignment.CenterEnd).size(18.dp, 10.dp).clip(RoundedCornerShape(5.dp)).background(Gold))
            }
        }
    }

    @Composable
    private fun GameOver(hud: BowlingHud, winner: Int, onAgain: (() -> Unit)?, onExit: () -> Unit) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.padding(24.dp).clip(RoundedCornerShape(24.dp)).background(Brush.verticalGradient(listOf(Color(0xFF241A0E), Color(0xFF120D08))))
                    .border(1.5.dp, Gold, RoundedCornerShape(24.dp)).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (hud.players == 1) "انتهت اللعبة" else "الفايز: ${names.getOrElse(winner) { "" }} 🏆", color = Gold, fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                val order = (0 until hud.players).sortedByDescending { hud.totals.getOrElse(it) { 0 } }
                order.forEachIndexed { i, p ->
                    Row(Modifier.width(240.dp)) {
                        Text("${i + 1}. ${names.getOrElse(p) { "" }}", color = Cream, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text("${hud.totals.getOrElse(p) { 0 }}", color = Gold, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (onAgain != null) Pill("العب مرة ثانية", "العب مرة ثانية", onClick = onAgain)
                Pill("رجوع للطاولة", "رجوع للطاولة", onClick = onExit)
            }
        }
    }

    /** نفس نافذة «مغادرة الطاولة» في الألعاب الثانية (قارئ الشاشة يقراها ويرجع للعبة بالرجوع) */
    @Composable
    private fun ConfirmExit(online: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
        // أونلاين: نفس نافذة «مغادرة الطاولة» حقت باقي الألعاب (الخروج من المباراة يطلّعك من الطاولة)
        val playing = online && localSeat >= 0
        com.majlisk.app.ui.ConfirmDialog(
            if (online) "مغادرة الطاولة" else "الخروج من اللعبة",
            when { !online -> "متأكد إنك تبي تطلع؟ اللعبة ما تنحفظ."; playing -> "المباراة جارية — سيحل روبوت مكانك. هل تريد المغادرة؟"; else -> "هل تريد مغادرة الطاولة؟" },
            if (online) "مغادرة" else "اطلع", danger = true, onConfirm = onYes, onCancel = onNo,
        )
    }

    /** الخروج من المباراة الشغالة = مغادرة الطاولة (شاشة الطاولة تحتها تطلع) */
    private fun leaveTable() {
        BowlingNav.leaveTable.value = true
        finish()
    }

    @Composable
    private fun ErrorPanel(text: String, onExit: () -> Unit) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = Cream, fontSize = 18.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Pill("رجوع", "رجوع", onClick = onExit)
        }
    }

    @Composable
    private fun Pill(text: String, desc: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            modifier = modifier.clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xFFFFE2A0), Gold, GoldDeep)))
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp)
                .semantics { contentDescription = desc })
    }

    @Composable
    private fun RoundButton(text: String, desc: String, onClick: () -> Unit) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Card).border(1.dp, GoldDeep.copy(alpha = 0.5f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
            Text(text, color = Cream, fontSize = 18.sp, modifier = Modifier.clearAndSetSemantics { })
        }
    }

    @Composable
    private fun Hint(text: String) {
        Text(text, color = Cream, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x99000000)).padding(horizontal = 16.dp, vertical = 10.dp))
    }
}
