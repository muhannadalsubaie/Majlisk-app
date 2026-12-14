package com.majlisk.app.bowling

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import java.io.File
import kotlin.concurrent.thread

/** ملفات البولينج على الجهاز (الصالات والكور) وجودة الجهاز */
object BowlingFiles {
    fun deviceTier(ctx: Context): Int {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gb = mi.totalMem / 1_000_000_000.0
        return when {
            am.isLowRamDevice || gb < 3.5 || Build.VERSION.SDK_INT < 26 -> 0  // ضعيف: خامات خفيفة
            gb < 6.5 -> 1
            else -> 2
        }
    }

    /** ينسخ ملف القاعة من داخل التطبيق لمجلد الملفات (مرة وحدة) عشان المحرك يقرأه مباشرة */
    fun sceneFile(ctx: Context, theme: String, lite: Boolean): File? {
        val name = "${theme}_${if (lite) "lite" else "hq"}.glb"
        val out = File(ctx.filesDir, "bowling/$name")
        return runCatching {
            val len = ctx.assets.openFd("bowling/halls/$name").use { it.length }
            if (!out.exists() || out.length() != len) {
                out.parentFile?.mkdirs()
                val tmp = File(out.path + ".tmp")
                ctx.assets.open("bowling/halls/$name").use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
                tmp.renameTo(out)
            }
            out
        }.getOrNull()
    }

    fun scene(ctx: Context, theme: String, tier: Int): File? =
        sceneFile(ctx, theme, lite = tier == 0) ?: sceneFile(ctx, theme, lite = false)

    /** كور اللاعبين (ملفات ktx2 في bowling/balls): تنسخ مرة وحدة لمجلد الملفات عشان المحرك يقراها */
    fun ballsDir(ctx: Context): File? = runCatching {
        val dir = File(ctx.filesDir, "bowling/balls")
        val files = ctx.assets.list("bowling/balls").orEmpty()
        if (files.isEmpty()) return null
        dir.mkdirs()
        for (f in files) {
            val out = File(dir, f)
            if (out.exists() && out.length() > 0) continue
            val tmp = File(dir, "$f.tmp")
            ctx.assets.open("bowling/balls/$f").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            tmp.renameTo(out)
        }
        dir
    }.getOrNull()
}

/**
 * صالة البولينج جاهزة دايم: وأنت في طاولة البولينج، صالتك (الثيم اللي مختاره أنت من الإعدادات)
 * وكور اللاعبين ورسوميات كرت الشاشة تتجهز بالخلفية وتبقى جاهزة، فالمباراة تفتح على طول بأعلى جودة.
 * كل شي على الخيط الرئيسي (المحرك نفسه)، ونسخ الملفات في خيط ثاني.
 */
object BowlingPreload {
    private val main = Handler(Looper.getMainLooper())
    private var hall = 0L
    private var key = ""
    private var ready = false
    private var loadingKey = ""

    private fun keyOf(theme: String, tier: Int) = "$theme/$tier"

    /** يجهّز صالة الثيم المختار (لو ما هي جاهزة). ينادى من صفحة الطاولة */
    fun ensure(ctx: Context, balls: List<String>) {
        val app = ctx.applicationContext
        val theme = BowlingLooks.hall(app)
        val tier = BowlingFiles.deviceTier(app)
        val k = keyOf(theme, tier)
        if (k == key || k == loadingKey) return
        release()
        loadingKey = k
        thread(name = "bowling-files") {
            val scene = BowlingFiles.scene(app, theme, tier)
            val dir = BowlingFiles.ballsDir(app)
            main.post {
                if (loadingKey != k || scene == null || !BowlingNative.load()) { if (loadingKey == k) loadingKey = ""; return@post }
                loadingKey = ""
                val h = BowlingNative.hallPreload(scene.absolutePath, theme, tier, 1, dir?.absolutePath ?: "",
                    balls.filter { it.isNotEmpty() }.distinct().joinToString(","))
                if (h == 0L) return@post
                hall = h; key = k; ready = false
                Choreographer.getInstance().postFrameCallback(step)
            }
        }
    }

    private val step = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (hall == 0L || ready) return
            ready = BowlingNative.hallStep(hall)
            if (!ready) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** المباراة بدأت: تاخذ الصالة الجاهزة (لو هي نفس الثيم والجودة)، والمحرك يتكفل فيها من هنا */
    fun take(theme: String, tier: Int): Long {
        if (hall == 0L || key != keyOf(theme, tier)) return 0L
        val h = hall
        hall = 0L; key = ""; ready = false
        return h
    }

    /** طلعت من الطاولة: نرجّع الذاكرة */
    fun release() {
        loadingKey = ""
        if (hall != 0L) { BowlingNative.hallDestroy(hall); hall = 0L }
        key = ""; ready = false
    }
}
