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
    /** «تبي تطلع؟» (زر الخروج، أو الرجوع بالإيماءة/الزر مثل الطاولات) */
    private val exitAsk = mutableStateOf(false)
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
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                // فحص المحاكي في GitHub يفتح تدريب على طول (الشاشة مو مصدّرة: ما يقدر يفتحها إلا adb)
                val ciPractice = intent?.getBooleanExtra("ci_practice", false) == true
                var setup by remember { mutableStateOf(if (ciPractice) BowlingSetup(listOf("أنت"), listOf(-1), false, BowlingLooks.hall(this@BowlingActivity), ballsFor(1)) else null) }
                // دعوة بولينج مقبولة: تنفتح الغرفة على طول (مقعدك محجوز، أو تتفرج)
                var room by remember {
                    mutableStateOf(intent?.getStringExtra("room")?.takeIf { it.length == 5 }?.let {
                        BowlingOnline(it, myBall, watch = intent.getBooleanExtra("watch", false)).also { r -> r.connect() }
                    })
                }
                // الرجوع (الزر أو الإيماءة) ما يطلّعك على طول: يسألك أول، مثل الطاولات
                BackHandler {
                    when {
                        exitAsk.value -> exitAsk.value = false
                        setup != null && (gameOverState.value != null || errorState.value != null) -> { stopGame(); setup = null; room = null }
                        setup != null || room != null -> exitAsk.value = true
                        else -> finish()
                    }
                }
                val notice = room?.notice?.value
                LaunchedEffect(notice) { notice?.let { banner(it.first) } }
                Box(Modifier.fillMaxSize().background(Ink)) {
                    val s = setup
                    val r = room
                    when {
                        s != null -> GameScreen(s, onExit = { stopGame(); setup = null; room = null })
                        r != null -> LobbyScreen(r, onLeave = { r.close(); room = null }, onStart = { st ->
                            // you = -1: تتفرج (ما لك دور)
                            setup = BowlingSetup(st.names, List(st.names.size) { -1 }, false, st.theme, st.balls, st.you, r)
                        })
                        else -> SetupScreen(onStart = { setup = it }, onOnline = { room = it }, onClose = { finish() })
                    }
                }
            }
        }
    }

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
            val dt = if (lastFrameNs == 0L) 1.0 / 60 else ((now - lastFrameNs) / 1e9).coerceIn(0.0, 0.1)
            lastFrameNs = now
            online?.let { o ->
                while (true) { val m = o.poll() ?: break; BowlingNative.netApply(handle, m) }
            }
            BowlingNative.frame(handle, dt)
            online?.let { o ->
                while (true) { val m = BowlingNative.netTake(handle) ?: break; o.send(m) }
            }
            drainEvents()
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
                BowlingNative.EV_ANNOUNCE -> if (talkBack && text.isNotBlank()) surfaceView?.announceForAccessibility(text)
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

    override fun onDestroy() {
        stopGame()
        super.onDestroy()
    }

    // ───────────── الشاشات ─────────────

    @Composable
    private fun GameScreen(setup: BowlingSetup, onExit: () -> Unit) {
        val hud by hudState
        val error by errorState
        LaunchedEffect(setup) { errorState.value = null; startGame(setup) }
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { ctx ->
                SurfaceView(ctx).also { sv ->
                    surfaceView = sv
                    sv.contentDescription = "ملعب البولينج"
                    sv.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {}
                        override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {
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
            if (error != null) ErrorPanel(error!!, onExit)
            else Hud(hud, onExit)
        }
    }

    @Composable
    private fun Hud(hud: BowlingHud, onExit: () -> Unit) {
        var confirmExit by exitAsk
        val banner by bannerState
        val winner by gameOverState
        Box(Modifier.fillMaxSize()) {
        // قارئ الشاشة: مكان الكورة الحقيقي على الشاشة (فوق المشهد بالضبط)
        if (talkBack && hud.state == BowlingNative.AIMING && hud.localTurn) BallSpot()
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundButton("✕", "خروج من اللعبة") { confirmExit = true }
                    Spacer(Modifier.width(8.dp))
                    Text("الجولة ${hud.frame.coerceAtMost(10)} من 10", color = Cream, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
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
                            .semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            // تحت: أزرار التخطي، وشريط الإمالة وقت التدحرج، ودور مين (ما فيه شرح ولا أزرار تحريك:
            // الكورة تنسحب يمين ويسار بالإصبع، ومع قارئ الشاشة بالنقر المزدوج مع الإمساك)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    hud.state == BowlingNative.SEATED || hud.state == BowlingNative.MOVE_TO_LANE ->
                        Pill("تخطي ⏭", "تخطي الحركة والذهاب للمسار") { if (handle != 0L) BowlingNative.skip(handle) }
                    hud.state == BowlingNative.REPLAY -> Pill("تخطي الإعادة ⏭", "تخطي الإعادة البطيئة") { if (handle != 0L) BowlingNative.skip(handle) }
                    hud.state == BowlingNative.ROLLING && hud.localTurn -> TiltBar(hud.tilt)
                    hud.state == BowlingNative.AIMING && !hud.localTurn -> Hint(if (hud.isBot) "البوت يجهز رميته…" else "دور ${names.getOrElse(hud.current) { "" }}")
                }
            }
            if (winner != null) GameOver(hud, winner!!, onAgain = if (online != null) null else ({ val s = lastSetup; stopGame(); s?.let { startGame(it) } }), onExit = onExit)
            if (confirmExit) ConfirmExit(online != null, onYes = { confirmExit = false; onExit() }, onNo = { confirmExit = false })
        }
        }
    }

    /**
     * قارئ الشاشة: مربع فوق الكورة نفسها (يتبعها). تمرّر إصبعك على الشاشة ولما توصل الكورة يقول «أنت على الكورة».
     * بعدها تنقر مرتين والثانية تمسكها، وتسحب لفوق: TalkBack يوصّل سحبتك للعبة من مكان الكورة،
     * فسرعة السحب قوة الرمية واتجاهه انحرافها، مثل المبصر بالضبط. (ما فيه زر رمي)
     */
    @Composable
    private fun BallSpot() {
        val spot by ballSpotState
        val b = spot ?: return
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val size = maxOf(64.dp, maxHeight * (b[2] * 2.6f))
            val x = maxWidth * b[0] - size / 2
            val y = maxHeight * b[1] - size / 2
            Box(Modifier.offset(x, y).size(size).semantics {
                contentDescription = "أنت على الكورة. انقر مرتين وامسك في الضغطة الثانية: اسحب يمين أو يسار تحرّك الكورة، أو اسحب لفوق للرمي، وسرعة السحب قوة الرمية واتجاهه انحرافها"
            })
        }
    }

    private var lastSetup: BowlingSetup? = null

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
                Pill("خروج", "خروج من اللعبة", onClick = onExit)
            }
        }
    }

    /** نفس نافذة «مغادرة الطاولة» في الألعاب الثانية (قارئ الشاشة يقراها ويرجع للعبة بالرجوع) */
    @Composable
    private fun ConfirmExit(online: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
        com.majlisk.app.ui.ConfirmDialog(
            "الخروج من اللعبة",
            if (online) "المباراة شغالة مع أخوياك، ولو طلعت يرمي السيرفر عنك. متأكد إنك تبي تطلع؟" else "متأكد إنك تبي تطلع؟ اللعبة ما تنحفظ.",
            "اطلع", danger = true, onConfirm = onYes, onCancel = onNo,
        )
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
    private fun SetupScreen(onStart: (BowlingSetup) -> Unit, onOnline: (BowlingOnline) -> Unit, onClose: () -> Unit) {
        var mode by remember { mutableStateOf(0) }  // 0 ضد البوت، 1 أونلاين
        var bots by remember { mutableStateOf(1) }
        var skill by remember { mutableStateOf(1) }
        var joinCode by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var onlineErr by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        val theme = myTheme
        fun enter(code: String) {
            val r = BowlingOnline(code.uppercase(), myBall)
            r.connect(); onOnline(r)
        }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B140C), Ink))).safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton("✕", "إغلاق", onClose)
                Spacer(Modifier.width(10.dp))
                Text("بولينج 🎳", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.width(8.dp))
                Text("تجريبي", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Gold).padding(horizontal = 6.dp, vertical = 2.dp))
            }
            Section("طريقة اللعب")
            Choice("ضد البوت", "أنت ضد 1 إلى 3 بوتات", mode == 0) { mode = 0 }
            Choice("أونلاين", "غرفة بأربع مقاعد، تدعو فيها أخوياك يلعبون أو يتفرجون", mode == 1) { mode = 1 }
            if (mode == 0) {
                Section("عدد البوتات")
                Segments(listOf("1", "2", "3"), bots - 1) { bots = it + 1 }
                Section("مستوى البوت")
                Segments(listOf("مبتدئ", "عادي", "محترف", "خارق"), skill) { skill = it }
                Spacer(Modifier.height(6.dp))
                Pill("ابدأ اللعب", "ابدأ اللعب", Modifier.fillMaxWidth()) {
                    val setup = BowlingSetup(listOf("أنت") + (1..bots).map { if (bots == 1) "البوت" else "بوت $it" }, listOf(-1) + List(bots) { skill },
                        false, theme, ballsFor(1 + bots))
                    lastSetup = setup
                    onStart(setup)
                }
            } else {
                Pill(if (busy) "لحظة…" else "أنشئ غرفة", "أنشئ غرفة أونلاين بأربع مقاعد", Modifier.fillMaxWidth()) {
                    if (busy) return@Pill
                    busy = true; onlineErr = null
                    scope.launch {
                        val code = runCatching { BowlingOnline.create() }
                        busy = false
                        code.onSuccess { enter(it) }.onFailure { onlineErr = "ما قدرنا ننشئ الغرفة، تأكد من النت وجرب مرة ثانية" }
                    }
                }
                Section("أو ادخل غرفة بكودها")
                OutlinedTextField(
                    value = joinCode, onValueChange = { joinCode = it.filter { c -> c.isLetterOrDigit() }.take(5).uppercase() }, singleLine = true,
                    label = { Text("كود الغرفة (5 حروف)") }, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Cream, unfocusedTextColor = Cream, focusedBorderColor = Gold,
                        unfocusedBorderColor = GoldDeep.copy(alpha = 0.5f), focusedLabelColor = Gold, unfocusedLabelColor = Dim),
                )
                Pill("ادخل الغرفة", "ادخل الغرفة بالكود", Modifier.fillMaxWidth()) {
                    if (joinCode.length == 5) enter(joinCode) else onlineErr = "اكتب كود الغرفة كامل (5 حروف)"
                }
                onlineErr?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 14.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
            Text("القاعة والكورة تختارها من «المظهر» في إعدادات التطبيق.", color = Dim, fontSize = 13.sp)
        }
    }

    @Composable
    private fun LobbyScreen(room: BowlingOnline, onLeave: () -> Unit, onStart: (BowlingStart) -> Unit) {
        DisposableEffect(room) {
            room.onStart = { onStart(it) }
            room.start?.let { onStart(it) }
            onDispose { room.onStart = null }
        }
        val lobby = room.lobby.value
        val err = room.error.value
        val conn = room.connected.value
        var inviteFor by remember { mutableStateOf<Int?>(null) }   // مقعد (0..3) أو -1 = يتفرج
        var cancelFor by remember { mutableStateOf<BowlingSeatInvite?>(null) }
        var leaveAsk by exitAsk
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B140C), Ink))).safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton("✕", "اطلع من الغرفة") { leaveAsk = true }
                Spacer(Modifier.width(10.dp))
                Text("غرفة البولينج", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
            }
            val codeSpoken = room.code.toList().joinToString(" ")
            Text("الكود: ${room.code}", color = Cream, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(10.dp)
                    .semantics { contentDescription = "كود الغرفة: $codeSpoken" })
            if (err != null) Text(err, color = Color(0xFFFF8A80), fontSize = 15.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            else if (!conn) Text("جاري الاتصال…", color = Dim, fontSize = 15.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (lobby != null) {
                val seated = lobby.you >= 0
                Section("المقاعد")
                for (slot in 0 until 4) {
                    val i = lobby.players.indexOfFirst { it.slot == slot }
                    val p = lobby.players.getOrNull(i)
                    val inv = lobby.invites.firstOrNull { !it.watch && it.slot == slot }
                    when {
                        p != null -> {
                            val ball = BowlingLooks.BALLS.firstOrNull { it.id == p.ball }
                            val tags = listOfNotNull(if (i == lobby.host) "صاحب الغرفة" else null, if (i == lobby.you) "أنت" else null, if (!p.online) "منقطع" else null)
                            SeatRow("المقعد ${slot + 1}: ${p.name}${tags.joinToString("") { "، $it" }}، كورته ${ball?.name ?: ""}", null) {
                                if (ball != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(ball.image), null, Modifier.size(36.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(p.name, color = if (p.online) Cream else Dim, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = Gold, fontSize = 13.sp)
                            }
                        }
                        inv != null -> SeatRow(
                            "المقعد ${slot + 1}: بانتظار ${inv.name}" + if (lobby.you == lobby.host) "، انقر مرتين لإلغاء الدعوة" else "",
                            if (lobby.you == lobby.host) ({ cancelFor = inv }) else null,
                        ) {
                            Text("⏳", fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
                            Spacer(Modifier.width(10.dp))
                            Text("بانتظار ${inv.name}…", color = Dim, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        }
                        else -> SeatRow(
                            if (seated) "المقعد ${slot + 1} فاضي، انقر مرتين لدعوة صديق يلعب فيه" else "المقعد ${slot + 1} فاضي",
                            if (seated) ({ inviteFor = slot }) else null,
                        ) {
                            Text("＋", color = Gold, fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics { })
                            Spacer(Modifier.width(10.dp))
                            Text(if (seated) "مقعد فاضي — ادعُ صديق" else "مقعد فاضي", color = Dim, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                val watching = lobby.watchers + lobby.invites.filter { it.watch }.map { "${it.name} (مدعو)" }
                Text("المتفرجين: " + (if (watching.isEmpty()) "لا أحد" else watching.joinToString("، ")), color = Dim, fontSize = 14.sp)
                if (seated) Pill("ادعُ صديق يتفرج", "ادعُ صديق يتفرج على المباراة", Modifier.fillMaxWidth()) { inviteFor = -1 }
                if (lobby.watching) Text("أنت تتفرج. المباراة تبدأ لما يبدأها صاحب الغرفة.", color = Cream, fontSize = 15.sp)
                else if (lobby.you == lobby.host) {
                    Text("القاعة: ${BowlingLooks.HALLS.firstOrNull { it.id == myTheme }?.name ?: ""} (من «المظهر»)", color = Dim, fontSize = 13.sp)
                    if (lobby.players.size >= 2) Pill("ابدأ المباراة", "ابدأ المباراة", Modifier.fillMaxWidth()) { room.startGame(myTheme) }
                    else Text("ادعُ صديق واحد على الأقل عشان تبدأ.", color = Dim, fontSize = 14.sp)
                } else Text("انتظر صاحب الغرفة يبدأ المباراة.", color = Dim, fontSize = 14.sp)
            }
        }
        inviteFor?.let { seat -> InviteDialog(room.code, seat) { inviteFor = null } }
        cancelFor?.let { inv ->
            com.majlisk.app.ui.ConfirmDialog("إلغاء الدعوة", "تلغي دعوة ${inv.name} للمقعد ${inv.slot + 1}؟", "ألغِ الدعوة",
                onConfirm = { room.uninvite(inv.slot); cancelFor = null }, onCancel = { cancelFor = null })
        }
        if (leaveAsk) com.majlisk.app.ui.ConfirmDialog("مغادرة الغرفة", "متأكد إنك تبي تطلع من الغرفة؟", "اطلع", danger = true,
            onConfirm = { leaveAsk = false; onLeave() }, onCancel = { leaveAsk = false })
    }

    /** مقعد: سطر واحد يقراه قارئ الشاشة كامل، وينضغط لو له عمل */
    @Composable
    private fun SeatRow(spoken: String, onClick: (() -> Unit)?, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).background(Card)
                .border(1.dp, GoldDeep.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(12.dp)
                .clearAndSetSemantics { contentDescription = spoken; if (onClick != null) role = Role.Button },
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }

    /** أصدقاؤك (المتصلين أول): دعوة يلعب في المقعد، أو يتفرج (seat = -1) */
    @Composable
    private fun InviteDialog(code: String, seat: Int, onClose: () -> Unit) {
        var friends by remember { mutableStateOf<List<BowlingFriend>?>(null) }
        var busy by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            while (true) {
                friends = runCatching { BowlingOnline.friends() }.getOrDefault(friends ?: emptyList())
                delay(10_000)
            }
        }
        com.majlisk.app.ui.MajliskDialog(if (seat < 0) "ادعُ صديق يتفرج" else "ادعُ صديق للمقعد ${seat + 1}", onClose, onBack = onClose) {
            val list = friends
            when {
                list == null -> com.majlisk.app.ui.Body("جاري التحميل…")
                list.isEmpty() -> com.majlisk.app.ui.Body("ما عندك أصدقاء في الخادم التجريبي. أضفهم من شاشة الأصدقاء، أو أرسل لهم كود الغرفة.")
            }
            msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 14.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            list?.forEach { f ->
                com.majlisk.app.ui.ItemRow {
                    Text("${f.name}، ${if (f.online) "متصل" else "غير متصل"}", color = com.majlisk.app.ui.Palette.text, modifier = Modifier.weight(1f))
                    com.majlisk.app.ui.SmallButton("دعوة", {
                        busy = f.uid; msg = null
                        scope.launch {
                            runCatching { BowlingOnline.invite(code, f.uid, seat, seat < 0) }
                                .onSuccess {
                                    com.majlisk.app.a11y.Announcer.announce("انرسلت الدعوة لـ ${f.name}")
                                    onClose()
                                }
                                .onFailure { msg = BowlingOnline.errorOf(it) }
                            busy = ""
                        }
                    }, enabled = busy != f.uid, description = "دعوة ${f.name}" + if (seat < 0) " يتفرج" else " يلعب في المقعد ${seat + 1}")
                }
            }
        }
    }

    @Composable private fun Section(t: String) = Text(t, color = Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })

    @Composable
    private fun Choice(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (selected) Color(0xFF2E2210) else Card)
                .border(if (selected) 1.5.dp else 1.dp, if (selected) Gold else GoldDeep.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .clickable(role = Role.RadioButton, onClick = onClick).padding(14.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$title، $sub${if (selected) "، محدد" else ""}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (selected) Gold else Dim, CircleShape).padding(4.dp)) {
                if (selected) Box(Modifier.fillMaxSize().clip(CircleShape).background(Gold))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, color = Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = Dim, fontSize = 13.sp)
            }
        }
    }

    @Composable
    private fun Segments(items: List<String>, selected: Int, onPick: (Int) -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, t ->
                Text(t, color = if (i == selected) Ink else Cream, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (i == selected) Gold else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onPick(i) }.padding(vertical = 10.dp)
                        .semantics { contentDescription = t + if (i == selected) "، محدد" else "" })
            }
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
