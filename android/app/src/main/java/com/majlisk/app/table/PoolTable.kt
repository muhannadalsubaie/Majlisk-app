package com.majlisk.app.table

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.customview.widget.ExploreByTouchHelper
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Look
import com.majlisk.app.data.Sounds
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.PoolBall
import com.majlisk.app.model.PoolView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** مقاسات الطاولة بالمتر (نفس الخادم) */
/** مربعات قارئ الشاشة: 17 صف × 9 أعمدة */
private const val CELLS = 153
private const val TW = 1.27f
private const val TH = 2.54f
private const val BR = 0.028575f
/** صورة الطاولة: مقاسها، وكم بكسل للمتر، ومكان ركن اللعب فيها */
private const val IMG_W = 1200f
/** واجهة الطاولة الأمامية (تحت الخشب) تنضغط، فالمساحة تروح للعب */
private const val FRONT_Y = 2206f
private const val FRONT_END = 2280f
private const val FRONT_K = 0.4f
private const val FULL_H = FRONT_Y + (FRONT_END - FRONT_Y) * FRONT_K
/** كم يقدر العرض يختلف عن الطول عشان تملأ الشاشة (أكثر من كذا يبان التمطيط) */
private const val STRETCH = 1.12f
private const val IMG_S = 783.3239f
private const val IMG_X = 102.5893f
private const val IMG_Y = 132.134f
/** فتحات الجيوب (نفس ترتيب الخادم) */
private val POCKETS = arrayOf(0.012f to 0.012f, TW - 0.012f to 0.012f, -0.002f to TH / 2, TW + 0.002f to TH / 2, 0.012f to TH - 0.012f, TW - 0.012f to TH - 0.012f)
/** حركة ضربة غيرك: لحظة تشوف فيها العصا قبل ما تضرب (مع الأصوات) */
const val POOL_LEAD_MS = 450L

/** يرسم كل كورة كأنها مجسمة: يلف خريطة ألوانها حسب دورانها ويضيف الإضاءة واللمعة */
private class BallArt(context: Context) {
    val atlas = IntArray(1024 * 512)
    init {
        context.assets.open("pool/pool_balls.png").use { BitmapFactory.decodeStream(it) }?.let { b -> b.getPixels(atlas, 0, 1024, 0, 0, 1024, 512); b.recycle() }
    }
    private fun ch(x: Int, y: Int, bx: Int, by: Int, sh: Int) = (atlas[(by + y) * 1024 + bx + (x and 255)] shr sh and 255).toFloat()

    fun draw(n: Int, q: FloatArray, d: Int, out: IntArray) {
        val s = d + 2
        val r = d / 2f
        val (w, x, y, z) = q
        val bx = n % 4 * 256
        val by = n / 4 * 128
        val m0 = 1 - 2 * (y * y + z * z); val m1 = 2 * (x * y - w * z); val m2 = 2 * (x * z + w * y)
        val m3 = 2 * (x * y + w * z); val m4 = 1 - 2 * (x * x + z * z); val m5 = 2 * (y * z - w * x)
        val m6 = 2 * (x * z - w * y); val m7 = 2 * (y * z + w * x); val m8 = 1 - 2 * (x * x + y * y)
        for (j in 0 until s) for (i in 0 until s) {
            val px = (i + 0.5f - s / 2f) / r
            val py = (j + 0.5f - s / 2f) / r
            val dist = hypot(px, py)
            val al = ((1 - dist) * r + 0.5f).coerceIn(0f, 1f)
            if (al <= 0f) { out[j * s + i] = 0; continue }
            val k = if (dist > 0.999f) 0.999f / dist else 1f
            val nx = px * k; val ny = py * k
            val nz = sqrt(max(0f, 1 - nx * nx - ny * ny))
            val lx = m0 * nx + m3 * ny + m6 * nz
            val ly = m1 * nx + m4 * ny + m7 * nz
            val lz = m2 * nx + m5 * ny + m8 * nz
            var u = (atan2(lx, lz) / (2 * PI.toFloat())) + 0.25f
            u -= floor(u)
            val v = asin(ly.coerceIn(-1f, 1f)) / PI.toFloat() + 0.5f
            val fx = u * 256 - 0.5f
            val fy = (v * 128 - 0.5f).coerceIn(0f, 126.99f)
            val x0 = floor(fx).toInt(); val y0 = fy.toInt()
            val tx = fx - x0; val ty = fy - y0
            val light = 0.30f + 0.80f * max(0f, -0.28f * nx - 0.42f * ny + 0.863f * nz)
            val rim = (1 - nz).let { it * it * it }
            val base = light * (0.62f + 0.38f * nz) * (1 - 0.45f * rim)
            // لمعة لمبة الطاولة
            val a = max(0f, -0.16f * nx - 0.30f * ny + 0.94f * nz); val a2 = a * a; val a4 = a2 * a2; val a8 = a4 * a4; val a16 = a8 * a8; val a64 = a16 * a16 * a16 * a16
            val spec = 235 * a64 * a64 * a16 + 30 * a8 * a4 * a2
            var c = (al * 255).toInt() shl 24
            for (p in 0..2) {
                val sh = 16 - p * 8
                val t = (ch(x0, y0, bx, by, sh) * (1 - tx) + ch(x0 + 1, y0, bx, by, sh) * tx) * (1 - ty) + (ch(x0, y0 + 1, bx, by, sh) * (1 - tx) + ch(x0 + 1, y0 + 1, bx, by, sh) * tx) * ty
                val g = if (p == 0) 6f else if (p == 1) 70f else 38f
                c = c or (min(255f, t * base + spec + g * rim * 0.8f).toInt() shl sh)
            }
            out[j * s + i] = c
        }
    }
}

/** كورة على الشاشة: مكانها ودورانها وصورتها */
private class Ball(val n: Int, var x: Float, var y: Float) {
    var q = floatArrayOf(1f, 0f, 0f, 0f)
    var alpha = 1f
    var bmp: Bitmap? = null
    var dirty = true
    /** الكورة تدحرجت هالمسافة */
    fun roll(dx: Float, dy: Float) {
        val d = hypot(dx, dy)
        if (d < 1e-6f) return
        val h = d / BR / 2
        val s = sin(h) / d
        val aw = cos(h); val ax = -dy * s; val ay = dx * s
        val (w, x0, y0, z0) = q
        val nq = floatArrayOf(aw * w - ax * x0 - ay * y0, aw * x0 + ax * w + ay * z0, aw * y0 - ax * z0 + ay * w, aw * z0 + ax * y0 - ay * x0)
        val l = sqrt(nq[0] * nq[0] + nq[1] * nq[1] + nq[2] * nq[2] + nq[3] * nq[3])
        for (i in 0..3) nq[i] /= l
        q = nq; dirty = true
    }
}

/**
 * طاولة البلياردو. المبصر: يلمس الطاولة ويحرك إصبعه فتدور العصا، ويسحب العصا لورا ويتركها فتضرب،
 * ويضغط البيضاء فيختار نقطة الضرب. ما فيه خط تصويب ولا أزرار على الطاولة.
 * الكفيف: طبقة مخفية (9 أعمدة و17 صف: عمود «هاء» والصف 9 في النص بالضبط) ما ترسم أبداً، يقراها قارئ الشاشة بس.
 */
@SuppressLint("ViewConstructor")
class PoolTableView(context: Context, private val send: (String) -> Unit) : View(context) {
    private val art = BallArt(context)
    /** لون الطاولة المختار من «المظهر» (المشترك)، وغيره الأخضر */
    private val table: Bitmap? = context.assets.open(PoolArt.TABLES[Look.poolTable].file).use { BitmapFactory.decodeStream(it) }
    private val cueColor = Look.poolCue
    private val cueShape = Look.poolCueShape
    private val dp = resources.displayMetrics.density
    private val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private var ui: PoolView? = null
    private val balls = HashMap<Int, Ball>()
    private var pixels = IntArray(0)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF()
    private val part = Rect()

    // العرض: مقياس الصورة ومكانها. العرض له مقياس والطول له مقياس (تملأ الشاشة)، والكور والعصا مقاسها بينهم فتبقى دائرية
    private var kx = 1f
    private var ky = 1f
    private var ox = 0f
    private var oy = 0f
    private val s get() = IMG_S * sqrt(kx * ky)
    private fun px(x: Float) = ox + (IMG_X + x * IMG_S) * kx
    private fun py(y: Float) = oy + (IMG_Y + y * IMG_S) * ky
    private fun mx(px: Float) = ((px - ox) / kx - IMG_X) / IMG_S
    private fun my(py: Float) = ((py - oy) / ky - IMG_Y) / IMG_S
    /** زاوية اللعب كيف تبان على الشاشة، والعكس: اتجاه الإصبع من البيضاء بزاوية اللعب */
    private fun onScreen(a: Float): Float { val r = a * PI.toFloat() / 180; return deg(cos(r) * kx, sin(r) * ky) }
    private fun degAt(e: MotionEvent, c: PoolBall) = deg(mx(e.x) - c.x, my(e.y) - c.y)

    // الحركة
    private var shown = -1
    private var animFrom = 0L
    private var anim: PoolView.Shot? = null
    private var settleFrom = 0L
    private var settleQ = HashMap<Int, FloatArray>()
    val moving get() = anim != null

    // التصويب
    private var angle = 270f
    private var power = 0f
    private var sx = 0f
    private var sy = 0f
    /** نقطة ضربتك الأخيرة: العصا تضرب من مكانها وما ترجع للنص قبل الضربة */
    private var hitX = 0f
    private var hitY = 0f
    private var call: Int? = null
    private var sentAt = 0L
    private var cueSpot: Pair<Float, Float>? = null
    private var spinOpen = false
    private val canShoot get() = ui?.can == true && !moving && SystemClock.uptimeMillis() - sentAt > 2500
    private fun cue(): PoolBall? = ui?.balls?.firstOrNull { it.n == 0 }?.let { b -> cueSpot?.let { b.copy(x = it.first, y = it.second) } ?: b }

    // ───── العصا المباشرة: الكل يشوف عصا صاحب الدور وهي تتحرك قبل الضربة ─────
    /** يرسل عصاك وأنت تصوّب */
    var onCue: (String) -> Unit = {}
    private var cueSent = ""
    private var cueSentAt = 0L
    /** الدور على غيرك: نعرض عصاه */
    private var watch = false
    private class Remote(val no: Int, val angle: Float, val power: Float, val spot: Pair<Float, Float>?)
    private var rem: Remote? = null
    private var remAt = 0L
    /** وين كانت العصا لما ضرب (تكمل منها بدون قفزة) */
    private var leadAngle = 270f
    private var leadPull = 0f

    private fun pushCue(now: Long) {
        val p = ui ?: return
        if (!p.can || !canShoot) return
        val a = (((angle % 360) + 360) % 360 * 10).roundToInt(); val pw = power.roundToInt(); val c = cueSpot
        val key = "${p.no}|$a|$pw|${c?.let { "${(it.first * 1000).roundToInt()},${(it.second * 1000).roundToInt()}" }}"
        if (key == cueSent) return
        val wait = 80 - (now - cueSentAt)
        if (wait > 0) { postInvalidateDelayed(wait); return }
        cueSent = key; cueSentAt = now
        val at = c?.let { ",\"x\":${(it.first * 1000).roundToInt()},\"y\":${(it.second * 1000).roundToInt()}" } ?: ""
        onCue("{\"type\":\"cue\",\"n\":${p.no},\"a\":$a,\"p\":$pw$at}")
    }
    /** وصلت حركة عصا غيرك */
    fun remote(m: org.json.JSONObject) {
        rem = Remote(m.optInt("n", -1), m.optInt("a") / 10f, m.optInt("p").toFloat(), if (m.has("x") && m.has("y")) m.optInt("x") / 1000f to m.optInt("y") / 1000f else null)
        invalidate()
    }
    /** العصا والبيضاء تمشي بنعومة للمكان اللي وصل. ترجع: لسا تتحرك */
    private fun follow(now: Long): Boolean {
        val p = ui ?: return false
        val r = rem?.takeIf { it.no == p.no } ?: return false
        val f = 1 - exp(-(now - remAt).coerceIn(0, 60) / 55f)
        remAt = now
        val d = ((r.angle - angle) % 360 + 540) % 360 - 180
        val dp0 = r.power - power
        angle = (angle + d * f + 360) % 360; power += dp0 * f
        var far = false
        balls[0]?.let { b ->
            val s0 = p.balls.firstOrNull { it.n == 0 } ?: return@let
            val x = r.spot?.first ?: s0.x; val y = r.spot?.second ?: s0.y
            val dx = (x - b.x) * f; val dy = (y - b.y) * f
            if (hypot(x - b.x, y - b.y) > 0.0004f) { b.roll(dx, dy); b.x += dx; b.y += dy; far = true }
        }
        return far || abs(d) > 0.05f || abs(dp0) > 0.3f
    }

    // ───── الحالة من الخادم ─────
    fun update(p: PoolView, mySeat: Int?, watching: Boolean = false) {
        val old = ui
        ui = p; watch = watching
        val last = p.last
        val changed = old == null || p.balls != old.balls || p.can != old.can
        if ((changed && touch != Touch.Ball) || !p.can) cueSpot = null
        if (p.no < shown) { rem = null; cueSent = "" }
        if (old == null || p.no > shown && last == null || p.no < shown) { shown = p.no; anim = null; place(p, old != null) }
        else if (p.no > shown && last != null) {
            leadAngle = angle; leadPull = power / 100f * 0.24f
            shown = p.no; sentAt = 0; setMode(Mode.Grid); spinOpen = false; hitX = if (last.seat == mySeat) sx else 0f; hitY = if (last.seat == mySeat) sy else 0f; sx = 0f; sy = 0f; call = null; power = 0f
            balls.clearTo(last.before)
            animFrom = SystemClock.uptimeMillis() + if (last.seat == mySeat) 0L else POOL_LEAD_MS
            if (last.seat != mySeat) angle = last.angle
            anim = last
        } else if (anim == null && changed) { place(p, true); sentAt = 0 }
        if (anim == null && p.can && (old == null || old.no != p.no || !old.can)) aimDefault()
        if (anim == null && watch && (old == null || old.no != p.no)) aimWatch()
        help.invalidateRoot()
        invalidate()
    }
    private fun HashMap<Int, Ball>.clearTo(list: List<Triple<Int, Float, Float>>) {
        keys.retainAll(list.map { it.first }.toSet())
        for ((n, x, y) in list) { val b = getOrPut(n) { Ball(n, x, y) }; b.x = x; b.y = y; b.alpha = 1f }
    }
    private fun place(p: PoolView, smooth: Boolean) {
        balls.clearTo(p.balls.map { Triple(it.n, it.x, it.y) })
        cueSpot?.let { c -> balls[0]?.let { it.x = c.first; it.y = c.second } }
        // الأرقام ترجع قدامك بهدوء بعد ما توقف الكور (تتعرف على الكورة على طول)
        settleQ = HashMap(balls.mapValues { it.value.q.copyOf() })
        settleFrom = if (smooth) SystemClock.uptimeMillis() else 0
    }
    /** بداية الدور: العصا على أقرب كورة لك */
    private fun aimDefault() {
        val c = cue() ?: return
        ui?.balls?.filter { it.mine }?.minByOrNull { hypot(it.x - c.x, it.y - c.y) }?.let { angle = deg(it.x - c.x, it.y - c.y) }
    }
    /** عصا غيرك قبل ما يوصل تصويبه: على أقرب كورة للبيضاء */
    private fun aimWatch() {
        if (rem?.no == ui?.no) return
        val c = balls[0] ?: return
        power = 0f
        ui?.balls?.filter { it.n != 0 }?.minByOrNull { hypot(it.x - c.x, it.y - c.y) }?.let { angle = deg(it.x - c.x, it.y - c.y) }
    }
    private fun deg(dx: Float, dy: Float) = (atan2(dy, dx) * 180 / PI).toFloat()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val k = min(w / IMG_W, h / FULL_H)
        kx = min(w / IMG_W, k * STRETCH); ky = min(h / FULL_H, k * STRETCH)
        ox = (w - IMG_W * kx) / 2; oy = (h - FULL_H * ky) / 2
        balls.values.forEach { it.bmp = null; it.dirty = true }
        help.invalidateRoot()
    }

    /** الطاولة واصلة لأطراف الشاشة: السحب من عند العصا ما ينحسب «رجوع» من الجوال */
    private var edgeY = -1
    private fun keepEdges() {
        if (android.os.Build.VERSION.SDK_INT < 29) return
        val c = if (canShoot && !Announcer.readerOn) cue() else null
        val y = if (c == null) -1 else (py(c.y) - sin(onScreen(angle) * PI.toFloat() / 180) * 0.5f * s).toInt().coerceIn(0, height)
        if (y == edgeY || (y >= 0 && edgeY >= 0 && abs(y - edgeY) < 12 * dp)) return
        edgeY = y
        val h = (100 * dp).toInt(); val w = (36 * dp).toInt()
        systemGestureExclusionRects = if (y < 0) emptyList() else listOf(Rect(0, max(0, y - h), w, min(height, y + h)), Rect(width - w, max(0, y - h), width, min(height, y + h)))
    }

    // ───── الرسم ─────
    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        table?.let {
            val seam = (oy + FRONT_Y * ky).roundToInt().toFloat()
            part.set(0, 0, it.width, FRONT_Y.toInt()); dst.set(ox, oy, ox + IMG_W * kx, seam); c.drawBitmap(it, part, dst, bmpPaint)
            part.set(0, FRONT_Y.toInt(), it.width, FRONT_END.toInt()); dst.set(ox, seam, ox + IMG_W * kx, oy + FULL_H * ky); c.drawBitmap(it, part, dst, bmpPaint)
        }
        keepEdges()
        step(now)
        val p = ui ?: return
        val following = watch && !moving && follow(now)
        pushCue(now)
        if (p.call && canShoot) for (i in 0..5) pocketGlow(c, i, now)
        val live = balls.values.sortedBy { it.y }
        val d = 2 * BR * s
        for (b in live) if (b.alpha > 0) {
            // الظل
            val cx = px(b.x) + d * 0.10f; val cy = py(b.y) + d * 0.26f
            val a = (b.alpha * 158).toInt()
            paint.shader = RadialGradient(cx, cy, d * 0.72f, intArrayOf(a shl 24, a shl 24, (a * 0.55f).toInt() shl 24, 0), floatArrayOf(0f, 0.28f, 0.7f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, d * 0.72f, paint)
        }
        paint.shader = null
        for (b in live) if (b.alpha > 0) drawBall(c, b)
        val shot = anim
        if (shot != null && now < animFrom + 260) {
            // قبل الضربة: العصا ترجع لورا، ثم تضرب وتختفي
            val t = now - animFrom
            balls[0]?.let { b0 ->
                val from = shot.before.firstOrNull { it.first == 0 } ?: return@let
                // تكمل من مكانها: تلف للاتجاه الأخير، وترجع لورا
                val e = (t + POOL_LEAD_MS).toFloat()
                val pull = if (t < 0) leadPull + (0.18f * shot.power / 100f - leadPull) * min(1f, e / 330f) else 0f
                val turn = (((shot.angle - leadAngle) % 360 + 540) % 360 - 180) * (1 - min(1f, e / 200f)).let { it * it }
                drawCue(c, if (t < 0) b0.x else from.second, if (t < 0) b0.y else from.third, if (t < 0) shot.angle - turn else shot.angle, pull, if (t < 0) 1f else 1f - t / 260f, hitX, hitY)
            }
        } else if (canShoot || (p.can && !moving)) cue()?.let { drawCue(c, it.x, it.y, angle, power / 100f * 0.24f, 1f, sx, sy) }
        else if (watch && !moving) balls[0]?.let { drawCue(c, it.x, it.y, angle, power / 100f * 0.24f, 1f) }
        if (p.can && !moving && !Announcer.readerOn) powerStrip(c)
        if (touch == Touch.Pull && power > 0) powerBar(c)
        if (spinOpen) drawSpin(c)
        if (following || anim != null || settleFrom > 0 || (p.call && canShoot)) postInvalidateOnAnimation()
    }

    /** يمشّي الكور حسب المسار الجاهز من الخادم */
    private fun step(now: Long) {
        val shot = anim
        if (shot != null) {
            val t = (now - animFrom) / 1000f
            if (t >= 0) for (path in shot.path) {
                val b = balls[path.first] ?: continue
                val pts = path.second
                val end = pts.size / 3 - 1
                var lo = 0; var hi = end
                while (lo < hi) { val m = (lo + hi + 1) / 2; if (pts[m * 3] <= t) lo = m else hi = m - 1 }
                val nx: Float; val ny: Float
                if (lo >= end) { nx = pts[end * 3 + 1]; ny = pts[end * 3 + 2] } else {
                    val f = ((t - pts[lo * 3]) / max(1e-4f, pts[lo * 3 + 3] - pts[lo * 3])).coerceIn(0f, 1f)
                    nx = pts[lo * 3 + 1] + (pts[lo * 3 + 4] - pts[lo * 3 + 1]) * f
                    ny = pts[lo * 3 + 2] + (pts[lo * 3 + 5] - pts[lo * 3 + 2]) * f
                }
                b.roll(nx - b.x, ny - b.y)
                b.x = nx; b.y = ny
                if (shot.potted.any { it.first == b.n }) b.alpha = (1 - (t - (pts[end * 3] - 0.05f)) / 0.12f).coerceIn(0f, 1f)
            }
            if (t >= shot.dur + 0.1f) {
                anim = null
                ui?.let { place(it, true); if (it.can) aimDefault() else if (watch) aimWatch() }
                help.invalidateRoot()
                // ضربت من عناصر التصويب وهي اختفت: المؤشر يرجع لمربع الكورة بمحتواه الجديد
                if (Announcer.readerOn && focused >= CELLS) focus(lastPick.coerceAtLeast(0))
            }
        } else if (settleFrom > 0) {
            val f = ((now - settleFrom) / 380f).coerceIn(0f, 1f)
            val e = f * f * (3 - 2 * f)
            for (b in balls.values) {
                val q = settleQ[b.n] ?: continue
                if (q[0] > 0.9999f) continue
                // أقصر طريق للرقم لقدام
                val sign = if (q[0] < 0) -1f else 1f
                val nq = floatArrayOf(sign * q[0] * (1 - e) + e, sign * q[1] * (1 - e), sign * q[2] * (1 - e), sign * q[3] * (1 - e))
                val l = sqrt(nq[0] * nq[0] + nq[1] * nq[1] + nq[2] * nq[2] + nq[3] * nq[3]).coerceAtLeast(1e-5f)
                b.q = floatArrayOf(nq[0] / l, nq[1] / l, nq[2] / l, nq[3] / l); b.dirty = true
            }
            if (f >= 1f) settleFrom = 0
        }
    }

    private fun drawBall(c: Canvas, b: Ball) {
        val d = max(8, (2 * BR * s).roundToInt())
        val size = d + 2
        var bmp = b.bmp
        if (bmp == null || bmp.width != size) { bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); b.bmp = bmp; b.dirty = true }
        if (b.dirty) {
            if (pixels.size != size * size) pixels = IntArray(size * size)
            art.draw(b.n, b.q, d, pixels)
            bmp.setPixels(pixels, 0, size, 0, 0, size, size)
            b.dirty = false
        }
        bmpPaint.alpha = (b.alpha * 255).toInt()
        val shrink = 0.7f + 0.3f * b.alpha
        val r = size / 2f * shrink
        dst.set(px(b.x) - r, py(b.y) - r, px(b.x) + r, py(b.y) + r)
        c.drawBitmap(bmp, null, dst, bmpPaint)
        bmpPaint.alpha = 255
    }

    private val seg = Path()
    /** العصا خلف البيضاء: pull كم رجعت لورا (متر). وراسها على نقطة الضرب: tx يمين ويسار، وty فوق (يركب على الكورة) وتحت (يبعد عنها) */
    private fun drawCue(c: Canvas, x: Float, y: Float, ang: Float, pull: Float, alpha: Float, tx: Float = 0f, ty: Float = 0f) {
        val d = 2 * BR * s
        val len = 1.05f * s
        val sa = onScreen(ang)
        val g = d * (0.62f - 0.24f * ty) + pull * s
        val w0 = d * 0.2f; val w1 = d * 0.46f
        c.save()
        c.translate(px(x), py(y))
        c.rotate(sa + 180)
        c.translate(0f, -d * 0.3f * tx)
        // الظل يميل مع الإضاءة، مو مع العصا
        val rad = -(sa + 180) * PI.toFloat() / 180
        val shx = d * 0.22f; val shy = d * 0.42f
        val dx = g + shx * cos(rad) - shy * sin(rad); val dy = shx * sin(rad) + shy * cos(rad)
        seg.rewind(); seg.moveTo(dx, dy - w0 / 2); seg.lineTo(dx + len, dy - w1 / 2); seg.lineTo(dx + len, dy + w1 / 2); seg.lineTo(dx, dy + w0 / 2); seg.close()
        paint.shader = null; paint.color = 0xFF000000.toInt(); paint.alpha = (alpha * 90).toInt()
        c.drawPath(seg, paint)
        c.translate(g, 0f)
        PoolArt.drawCue(c, paint, len, w0, w1, cueColor, cueShape, alpha)
        c.restore()
    }

    /** القوة وأنت تسحب: على طرف الطاولة (مكان ثابت) */
    // خط القوة على الخشبة السفلية بين الجيبين: تسحب عليه من اليمين لليسار، وكل ما بعدت زادت القوة
    private val stripY get() = py(TH + 0.062f)
    private val stripX0 get() = px(TW * 0.3f)
    private val stripX1 get() = px(TW * 0.7f)
    private fun powerStrip(c: Canvas) {
        val h = 2.5f * dp; val y = stripY; val x0 = stripX0; val x1 = stripX1
        paint.color = 0x8C000000.toInt(); c.drawRoundRect(x0, y - h, x1, y + h, h, h, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 0.8f * dp; paint.color = 0x8CFFD66B.toInt()
        c.drawRoundRect(x0, y - h, x1, y + h, h, h, paint); paint.style = Paint.Style.FILL
        if (touch == Touch.Strip && power > 0) {
            paint.shader = LinearGradient(x1, 0f, x0, 0f, intArrayOf(0xFF43C46B.toInt(), 0xFFF2C94C.toInt(), 0xFFEB4B3D.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(x1 - (x1 - x0) * power / 100f, y - h, x1, y + h, h, h, paint); paint.shader = null
        }
    }
    private fun powerBar(c: Canvas) {
        val x = px(-0.085f); val top = py(TH * 0.56f); val bot = py(TH * 0.94f); val w = 5 * dp
        paint.color = 0xCC000000.toInt(); c.drawRoundRect(x - w / 2, top, x + w / 2, bot, w, w, paint)
        paint.shader = LinearGradient(0f, bot, 0f, top, intArrayOf(0xFF43C46B.toInt(), 0xFFF2C94C.toInt(), 0xFFEB4B3D.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(x - w / 2, bot - (bot - top) * power / 100f, x + w / 2, bot, w, w, paint); paint.shader = null
    }
    private fun pocketGlow(c: Canvas, i: Int, now: Long) {
        val (x, y) = POCKETS[i]
        val on = call == i
        paint.style = Paint.Style.STROKE; paint.strokeWidth = (if (on) 4 else 2) * dp
        paint.color = 0xFFFFD66B.toInt(); paint.alpha = if (on) 255 else (110 + 80 * sin(now / 300.0)).toInt()
        c.drawCircle(px(x), py(y), 0.068f * s, paint); paint.style = Paint.Style.FILL; paint.alpha = 255
    }

    // نقطة الضرب: كورة بيضاء كبيرة وسط الطاولة
    private val spinR get() = min(width * 0.27f, 120 * dp)
    private var spinSprite: Bitmap? = null
    private fun drawSpin(c: Canvas) {
        paint.color = 0x59000000; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val r = spinR; val cx = width / 2f; val cy = height / 2f
        val d = (2 * r).roundToInt()
        val b = spinSprite?.takeIf { it.width == d + 2 } ?: Bitmap.createBitmap(d + 2, d + 2, Bitmap.Config.ARGB_8888).also { bm ->
            val px = IntArray((d + 2) * (d + 2)); art.draw(0, floatArrayOf(1f, 0f, 0f, 0f), d, px); bm.setPixels(px, 0, d + 2, 0, 0, d + 2, d + 2); spinSprite = bm
        }
        c.drawBitmap(b, cx - b.width / 2f, cy - b.height / 2f, bmpPaint)
        paint.color = 0x55000000; paint.strokeWidth = dp
        c.drawLine(cx - r * 0.55f, cy, cx + r * 0.55f, cy, paint); c.drawLine(cx, cy - r * 0.55f, cx, cy + r * 0.55f, paint)
        // راس المضرب نفسه على النقطة، ويمشي مع إصبعك
        val hx = cx + sx * r * 0.55f; val hy = cy - sy * r * 0.55f; val hr = r * 0.17f
        paint.shader = RadialGradient(hx, hy + 4 * dp, hr * 1.9f, intArrayOf(0x99000000.toInt(), 0x99000000.toInt(), 0), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(hx, hy + 4 * dp, hr * 1.9f, paint); paint.shader = null
        for ((k, col) in listOf(1.35f to PoolArt.head(cueColor), 1f to 0xFFF4EFE0.toInt(), 0.8f to 0xFF2B6FB8.toInt(), 0.42f to 0xFF69B0EE.toInt())) { paint.color = col; c.drawCircle(hx, hy, hr * k, paint) }
    }

    // ───── اللمس (المبصر) ─────
    /** Cue: لمست العصا نفسها، وأول حركة تحدد: على طولها = قوة، وعلى الجنب = تدوير */
    private enum class Touch { None, Aim, Cue, Turn, Pull, Ball, Spin, Strip }
    private var touch = Touch.None
    private var downX = 0f
    private var downY = 0f
    private var prevA = 0f
    private var moved = false
    private var room = 1f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (Announcer.readerOn) return readerTouch(e)
        val c = cue()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touch = Touch.None; moved = false; power = 0f; downX = e.x; downY = e.y
                if (!canShoot || c == null) return true
                parent?.requestDisallowInterceptTouchEvent(true)
                if (spinOpen) { if (hypot(e.x - width / 2f, e.y - height / 2f) <= spinR * 1.15f) { touch = Touch.Spin; setSpin(e.x, e.y) } else { spinOpen = false; invalidate() }; return true }
                if (abs(e.y - stripY) < 22 * dp && e.x > stripX0 - 16 * dp && e.x < stripX1 + 16 * dp) { touch = Touch.Strip; return true }
                if (ui?.call == true) { val i = POCKETS.indices.minByOrNull { hypot(mx(e.x) - POCKETS[it].first, my(e.y) - POCKETS[it].second) }!!
                    if (hypot(mx(e.x) - POCKETS[i].first, my(e.y) - POCKETS[i].second) < 0.11f) { call = i; Sounds.pool("tick"); invalidate(); return true } }
                val dx = e.x - px(c.x); val dy = e.y - py(c.y)
                val rad = onScreen(angle) * PI.toFloat() / 180
                val behind = -(dx * cos(rad) + dy * sin(rad)); val side = abs(-dx * sin(rad) + dy * cos(rad))
                touch = when {
                    hypot(dx, dy) < max(20 * dp, BR * s * 1.5f) -> Touch.Ball
                    behind > 0 && behind < 1.15f * s && side < 30 * dp -> Touch.Cue
                    else -> Touch.Aim
                }
                prevA = degAt(e, c)
                // كم يقدر إصبعك يرجع لورا قبل طرف الشاشة
                val loc = IntArray(2); getLocationOnScreen(loc)
                val sw = resources.displayMetrics.widthPixels; val sh = resources.displayMetrics.heightPixels
                val bx = -cos(rad); val by = -sin(rad); val X = loc[0] + e.x; val Y = loc[1] + e.y
                val toEdge = min(if (bx > 0.01f) (sw - X) / bx else if (bx < -0.01f) -X / bx else 1e6f, if (by > 0.01f) (sh - Y) / by else if (by < -0.01f) -Y / by else 1e6f)
                room = (toEdge * 0.9f).coerceIn(56 * dp, 170 * dp)
            }
            MotionEvent.ACTION_MOVE -> {
                if (c == null) return true
                if (hypot(e.x - downX, e.y - downY) > 7 * dp) moved = true
                when (touch) {
                    Touch.Cue -> if (moved) {
                        val rad = onScreen(angle) * PI.toFloat() / 180; val dx = e.x - downX; val dy = e.y - downY
                        val back = -(dx * cos(rad) + dy * sin(rad)); val side = abs(-dx * sin(rad) + dy * cos(rad))
                        touch = if (back > side) Touch.Pull else Touch.Turn
                        prevA = degAt(e, c)
                    }
                    // ماسك العصا نفسها: تمشي مع إصبعك بالضبط، لفة كاملة
                    Touch.Turn -> {
                        val a = degAt(e, c)
                        if (hypot(e.x - px(c.x), e.y - py(c.y)) > 14 * dp) angle = (angle + a - prevA + 720) % 360
                        prevA = a
                    }
                    Touch.Aim -> if (moved) {
                        // حركة الإصبع حول البيضاء تدوّر العصا نصها: كل ما بعد إصبعك صار أدق
                        val a = degAt(e, c)
                        var d = a - prevA; if (d > 180) d -= 360; if (d < -180) d += 360
                        angle = (angle + d * 0.5f + 360) % 360; prevA = a
                    }
                    Touch.Pull -> { val rad = onScreen(angle) * PI.toFloat() / 180; power = (-((e.x - downX) * cos(rad) + (e.y - downY) * sin(rad)) / room * 100).coerceIn(0f, 100f) }
                    Touch.Ball -> if (moved && ui?.hand != null) moveCue(mx(e.x), my(e.y))
                        // البيضاء مو بيدك: السحب من عندها يدوّر العصا
                        else if (moved && hypot(e.x - px(c.x), e.y - py(c.y)) > 30 * dp) { touch = Touch.Aim; prevA = degAt(e, c) }
                    Touch.Spin -> setSpin(e.x, e.y)
                    Touch.Strip -> {
                        val was = power
                        power = ((downX - e.x) / max(40 * dp, stripX1 - stripX0) * 100).coerceIn(0f, 100f)
                        if ((power / 10).toInt() != (was / 10).toInt()) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    else -> {}
                }
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                when (touch) {
                    Touch.Aim -> if (!moved && c != null) angle = (degAt(e, c) + 360) % 360
                    Touch.Pull, Touch.Strip -> if (power >= 4) shoot(power) else power = 0f
                    Touch.Ball -> if (!moved) spinOpen = true else cueSpot?.let { send("p:${(it.first * 1000).roundToInt()}:${(it.second * 1000).roundToInt()}") }
                    else -> {}
                }
                touch = Touch.None; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { touch = Touch.None; power = 0f; invalidate() }
        }
        return true
    }
    private fun setSpin(x: Float, y: Float) {
        var a = (x - width / 2f) / (spinR * 0.55f); var b = -(y - height / 2f) / (spinR * 0.55f)
        val l = hypot(a, b); if (l > 1) { a /= l; b /= l }
        if (l < 0.08f) { a = 0f; b = 0f }
        sx = a; sy = b; invalidate()
    }
    private fun minY() = if (ui?.hand == "kitchen") TH * 0.75f else BR
    private fun free(x: Float, y: Float) = x in BR..(TW - BR) && y >= minY() - 0.0005f && y <= TH - BR && ui?.balls?.none { it.n != 0 && hypot(it.x - x, it.y - y) < 2 * BR + 0.001f } == true
    private fun moveCue(x0: Float, y0: Float) {
        val x = x0.coerceIn(BR + 0.001f, TW - BR - 0.001f); val y = y0.coerceIn(minY() + 0.001f, TH - BR - 0.001f)
        if (!free(x, y)) return
        cueSpot = x to y; balls[0]?.let { it.roll(x - it.x, y - it.y); it.x = x; it.y = y }
    }

    /** يرسل الضربة: الخادم يحسبها ويرجع المسار للكل */
    private fun shoot(p: Float) {
        val u = ui ?: return
        if (!canShoot) { say(if (moving) "الكور لسه تتحرك" else "ليس دورك"); return }
        if (u.call && call == null) { power = 0f; Announcer.announceNow("حدد جيب السوداء أول"); Sounds.illegal(); invalidate(); return }
        sentAt = SystemClock.uptimeMillis(); dbg("shoot power ${p.roundToInt()} angle ${angle.roundToInt()}")
        send("s:${(angle * 1000).roundToInt().mod(360000)}:${p.roundToInt().coerceIn(1, 100)}:${(sx * 100).roundToInt()}:${(sy * 100).roundToInt()}:${call ?: "-"}")
        invalidate()
    }

    // ───── قارئ الشاشة: الطبقة المخفية ─────
    private enum class Mode { Grid, Aim }
    private var mode = Mode.Grid
    var onMode: ((Boolean) -> Unit)? = null
    private fun setMode(m: Mode) { if (m != mode) { mode = m; onMode?.invoke(m == Mode.Aim) } }
    private var focused = -1
    /** آخر مربع اختار كورته */
    private var lastPick = -1
    /** الهدف: كورة أو مربع فاضي، والإزاحة عن نصها (٥٠ = طرفها) */
    private var target: PoolBall? = null
    private var tx = 0f
    private var ty = 0f
    private var off = 0
    private var pow = 5
    private var spin = 0
    private val help = Helper()
    init {
        ViewCompat.setAccessibilityDelegate(this, help)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isFocusable = false
    }
    private fun say(t: String) { dbg("say $t"); Announcer.announceNow(t) }
    /** سجل الإيماءات في نسخة التطوير بس (فحصها مع قارئ الشاشة) */
    private fun dbg(t: String) { if (com.majlisk.app.BuildConfig.DEBUG) android.util.Log.d("pool", t) }

    private fun cellOf(x: Float, y: Float) = (y / (TH / 17)).toInt().coerceIn(0, 16) * 9 + (8 - (x / (TW / 9)).toInt()).coerceIn(0, 8)
    private fun cellX(id: Int) = (8 - id % 9 + 0.5f) * TW / 9
    private fun cellY(id: Int) = (id / 9 + 0.5f) * TH / 17
    /** الكور الحين، والبيضاء في مكانها الجديد من لحظة ما تحطها (قبل رد الخادم) */
    private fun ballsNow() = ui?.balls.orEmpty().map { b -> if (b.n == 0) cueSpot?.let { b.copy(x = it.first, y = it.second) } ?: b else b }
    private fun ballsIn(id: Int) = ballsNow().filter { cellOf(it.x, it.y) == id }
    private fun pocketAt(id: Int): String? {
        val row = id / 9; val edge = id % 9 == 0 || id % 9 == 8
        return if (!edge) null else if (row == 0 || row == 16) "جيب الزاوية" else if (row == 8) "جيب النص" else null
    }
    private fun cellText(id: Int): String {
        val b = ballsIn(id)
        return listOfNotNull(POOL_FILES[id % 9] + " " + (id / 9 + 1), if (b.isEmpty() && pocketAt(id) == null) "فاضي" else null, b.joinToString("، ") { it.name }.ifEmpty { null }, pocketAt(id)).joinToString("، ")
    }
    /** المربع على الشاشة (الأطراف توصل لطرف الشاشة، فتلقاها بسهولة) */
    private fun cellRect(id: Int): Rect {
        val c = 8 - id % 9; val r = id / 9
        return Rect(if (c == 0) 0 else px(c * TW / 9).toInt(), if (r == 0) 0 else py(r * TH / 17).toInt(), if (c == 8) width else px((c + 1) * TW / 9).toInt(), if (r == 16) height else py((r + 1) * TH / 17).toInt())
    }

    private fun buzz(vararg t: Long) {
        val v = vib ?: return
        // نوع الاهتزاز «وسائط/لعبة»: يشتغل والميكروفون مفتوح (وضع المكالمات) مثل ما يشتغل بدونه
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 33 -> v.vibrate(VibrationEffect.createWaveform(t, -1), android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_MEDIA))
                Build.VERSION.SDK_INT >= 26 -> @Suppress("DEPRECATION") v.vibrate(VibrationEffect.createWaveform(t, -1),
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).build())
                else -> @Suppress("DEPRECATION") v.vibrate(t, -1)
            }
        }
    }
    /** لمست مربع: نغمة حسب الصف (تعلى لفوق) من جهة العمود، واهتزاز حسب وش فيه */
    private fun feel(id: Int) {
        dbg("focus ${cellText(id)}")
        Sounds.poolTone(id / 9 + 1, 1 - 2 * (id % 9) / 8f)
        val b = ballsIn(id)
        when {
            b.any { it.n == 0 } -> buzz(0, 90)
            b.any { it.mine } -> buzz(0, 30)
            b.isNotEmpty() -> buzz(0, 25, 70, 25)
            pocketAt(id) != null -> buzz(0, 20, 45, 20, 45, 20)
            id % 9 == 0 || id % 9 == 8 || id / 9 == 0 || id / 9 == 16 -> buzz(0, 8)
        }
    }
    private fun where(id: Int) {
        val b = ballsIn(id)
        val c = cue()
        if (b.isEmpty()) { say(cellText(id) + (c?.let { "، " + awayText(cellX(id) - it.x, cellY(id) - it.y) } ?: "")); return }
        say(b.joinToString(". ") { "${it.name} ${it.at}. ${it.near}${if (it.n != 0 && it.way.isNotEmpty()) ". ${it.way}" else ""}" })
    }
    private fun awayText(dx: Float, dy: Float): String {
        val h = (dx / (TW / 9)).roundToInt(); val v = (dy / (TH / 17)).roundToInt()
        fun sq(n: Int) = when { n == 1 -> "مربع"; n == 2 -> "مربعين"; n <= 10 -> "$n مربعات"; else -> "$n مربع" }
        return "من البيضاء: " + listOfNotNull(if (v != 0) sq(abs(v)) + if (v < 0) " لفوق" else " لتحت" else null, if (h != 0) sq(abs(h)) + if (h < 0) " يسار" else " يمين" else null).joinToString("، و").ifEmpty { "نفس المربع" }
    }

    private fun whyNot() = say(if (moving) "الكور لسه تتحرك" else "ليس دورك")
    /** ضغطتين على مربع: العصا تتوجه لكورته (أو للمربع نفسه لو فاضي) */
    private fun choose(id: Int) {
        if (!canShoot) { whyNot(); return }
        val c = cue() ?: return
        val b = ballsIn(id).firstOrNull { it.n != 0 }
        if (b == null && ballsIn(id).isNotEmpty()) { say(if (ui?.hand != null) "البيضاء بيدك: روح لمربع فاضي واختر من الإجراءات حط البيضاء هنا" else "هذي البيضاء، اختر الكورة اللي تبي تضربها"); return }
        lastPick = id; target = b; tx = b?.x ?: cellX(id); ty = b?.y ?: cellY(id); off = 0
        setMode(Mode.Aim); turnCue(c)
        help.invalidateRoot(); focus(AIM)
        postDelayed({ say(if (b != null) "العصا على ${b.name}. ${b.way}. القوة $pow" else "العصا على ${cellText(id)}. ${hitText()}") }, 280)
    }
    private fun turnCue(c: PoolBall) {
        val d = hypot(tx - c.x, ty - c.y)
        val side = (off / 50f * 2 * BR / max(d, 2 * BR)).coerceIn(-1f, 1f)
        angle = (deg(tx - c.x, ty - c.y) + asin(side) * 180 / PI.toFloat() + 360) % 360
        invalidate()
    }
    /** أول كورة تلمسها البيضاء بهالاتجاه */
    private fun firstHit(): PoolBall? {
        val c = cue() ?: return null
        val r = angle * PI.toFloat() / 180; val dx = cos(r); val dy = sin(r)
        return ui?.balls.orEmpty().filter { it.n != 0 }.mapNotNull { b ->
            val rx = b.x - c.x; val ry = b.y - c.y; val along = rx * dx + ry * dy; val sd = -rx * dy + ry * dx
            if (along <= 0 || abs(sd) >= 2 * BR) null else b to along - sqrt(4 * BR * BR - sd * sd)
        }.minByOrNull { it.second }?.first
    }
    private fun hitText(): String {
        val h = firstHit(); val t = target
        return when {
            t != null && h?.n == t.n -> if (off == 0) "نص الكورة" else "${if (off > 0) "يمينها" else "يسارها"} ${abs(off)}${if (abs(off) >= 42) "، رقيقة" else ""}"
            h != null -> "تلمس ${h.name} أول"
            t != null -> "ما تلمس الكورة"
            else -> "ما فيه كورة قدامها"
        }
    }
    private fun aimStep(d: Int) {
        val c = cue() ?: return
        val n = (off + d).coerceIn(-60, 60)
        if (n == off) { Sounds.pool("off"); return }
        off = n; turnCue(c)
        Sounds.pool("tick")
        val h = firstHit(); val t = target
        when {
            t != null && h?.n != t.n -> Sounds.pool(if (h == null) "off" else "wrong", pan = off / 60f)
            t != null && off == 0 -> Sounds.pool("center")
            // النغمة على الكورة نفسها: كل ما بعدت عن نصها نزلت، ومن جهة اللمسة
            t != null -> Sounds.poolTone(1 + abs(off) * 13 / 50, off / 50f)
            h != null -> Sounds.pool("wrong")
        }
        say(hitText())
    }
    private fun powStep(d: Int) { pow = (pow + d).coerceIn(1, 10); Sounds.pool("tick"); say("القوة $pow") }
    private fun spinStep(d: Int) { spin = (spin + d).mod(9); sx = SPINS[spin].second; sy = SPINS[spin].third; Sounds.pool("tick"); say("نقطة الضرب: ${SPINS[spin].first}") }
    private fun callStep(d: Int) { call = if (call == null) (if (d > 0) 0 else 5) else (call!! + d).mod(6); Sounds.pool("tick"); say("جيب السوداء: ${ui?.pockets?.getOrNull(call!!).orEmpty()}") }
    private fun fire() { if (ui?.call == true && call == null) { focus(CALL); postDelayed({ say("حدد جيب السوداء أول، اسحب لفوق أو لتحت") }, 280); return }; Announcer.interruptNextEvents(); shoot(pow * 10f); spin = 0 }
    /** يرجع للطاولة بدون ضربة */
    fun back(): Boolean {
        if (mode != Mode.Aim) return false
        setMode(Mode.Grid); help.invalidateRoot(); focus(lastPick.coerceAtLeast(0))
        postDelayed({ say("لغيت الاختيار") }, 250)
        return true
    }
    private fun jump(down: Boolean) {
        val ids = ballsNow().map { cellOf(it.x, it.y) }.distinct().sorted()
        if (ids.isEmpty()) return
        val at = focused.takeIf { it in 0 until CELLS }
        val next = if (at == null) ids.first() else if (down) ids.firstOrNull { it > at } ?: ids.first() else ids.lastOrNull { it < at } ?: ids.last()
        focus(next)
    }
    /** سحب بإصبعين في أي مكان: وقت الاستكشاف ينقلك بين الكور، ووقت التصويب خطوة دقيقة وقوة */
    fun swipe(d: SwipeDir, reads: Pair<String, String>) {
        dbg("two-finger $d in $mode")
        if (mode == Mode.Aim) when (d) {
            SwipeDir.Up -> aimStep(1); SwipeDir.Down -> aimStep(-1); SwipeDir.Right -> powStep(1); SwipeDir.Left -> powStep(-1)
        } else when (d) { SwipeDir.Up -> jump(false); SwipeDir.Down -> jump(true); SwipeDir.Left -> say(reads.first); SwipeDir.Right -> say(reads.second) }
    }
    private fun focus(id: Int) { postDelayed({ help.getAccessibilityNodeProvider(this)?.performAction(id, AccessibilityNodeInfoCompat.ACTION_ACCESSIBILITY_FOCUS, null) }, 60) }
    private fun placeHere(id: Int) {
        if (!canShoot || ui?.hand == null) { whyNot(); return }
        val x = cellX(id); val y = cellY(id); val q = TW / 9 * 0.3f
        val spot = listOf(0f to 0f, -q to 0f, q to 0f, 0f to -q, 0f to q, -q to -q, q to q, -q to q, q to -q).map { x + it.first to y + it.second }.firstOrNull { free(it.first, it.second) }
        if (spot == null) { Sounds.illegal(); say(if (ui?.hand == "kitchen" && id / 9 < 13) "حطها ورا الخط: الصفوف من 14 إلى 17" else "المكان مو فاضي"); return }
        cueSpot = spot; balls[0]?.let { it.x = spot.first; it.y = spot.second }
        send("p:${(spot.first * 1000).roundToInt()}:${(spot.second * 1000).roundToInt()}")
        Sounds.pool("rail"); say("البيضاء صارت في ${POOL_FILES[id % 9]} ${id / 9 + 1}"); help.invalidateRoot(); invalidate()
    }

    /** إجراءات (اسحب لفوق أو لتحت ثم ضغطتين) */
    private fun actions(id: Int): List<Pair<String, () -> Unit>> {
        val u = ui ?: return emptyList()
        val out = ArrayList<Pair<String, () -> Unit>>()
        if (id < CELLS) {
            if (canShoot && u.hand != null && ballsIn(id).isEmpty()) out += "حط البيضاء هنا" to { placeHere(id) }
            out += "المكان بالضبط" to { where(id) }
        } else { out += "اضرب" to { fire() }; out += "ارجع للطاولة" to { back() } }
        out += "وصف الطاولة كاملة" to { say(u.all) }
        u.last?.let { l -> out += "وش تغيّر" to { say(l.text) }; out += "أعد سماع آخر ضربة" to { Sounds.poolShot(l.sounds, 0) } }
        if (id < CELLS && lastPick >= 0) out += "ارجع لآخر كورة اخترتها" to { focus(lastPick) }
        if (u.practice && canShoot) {
            out += "رتّب الكور من جديد" to { setMode(Mode.Grid); send("rack") }
            if (u.undo) out += "ارجع قبل الضربة" to { setMode(Mode.Grid); send("undo") }
        }
        return out
    }

    private var holdAt = 0L
    private val hold = Runnable { if (focused in 0 until CELLS) where(focused) }
    /** ضغطة مطولة مع قارئ الشاشة: مكان الكورة داخل المربع */
    private fun readerTouch(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_MOVE) dbg("touch ${e.actionMasked} fingers ${e.pointerCount}")
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; holdAt = SystemClock.uptimeMillis(); postDelayed(hold, 550) }
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - downX, e.y - downY) > 14 * dp) removeCallbacks(hold)
            MotionEvent.ACTION_UP -> { removeCallbacks(hold)
                if (SystemClock.uptimeMillis() - holdAt < 350 && hypot(e.x - downX, e.y - downY) < 14 * dp && focused >= 0) click(focused) }
            MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
        return true
    }
    private fun click(id: Int) { when (id) { in 0 until CELLS -> choose(id); SHOOT -> fire(); BACK -> back(); else -> say(aimText(id)) } }

    private fun aimItems() = listOfNotNull(AIM, POWER, SPIN, if (ui?.call == true) CALL else null, SHOOT, BACK)
    private fun aimText(id: Int) = when (id) {
        AIM -> "التصويب: ${hitText()}"
        POWER -> "القوة $pow"
        SPIN -> "نقطة الضرب: ${SPINS[spin].first}"
        CALL -> "جيب السوداء: ${call?.let { ui?.pockets?.getOrNull(it) } ?: "ما اخترته"}"
        SHOOT -> "اضرب"
        else -> "ارجع للطاولة"
    }

    override fun dispatchHoverEvent(event: MotionEvent) = help.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private inner class Helper : ExploreByTouchHelper(this@PoolTableView) {
        override fun getVirtualViewAt(x: Float, y: Float): Int {
            if (ui == null) return INVALID_ID
            if (mode == Mode.Aim) { val it = aimItems(); return it[(y / (height / it.size.toFloat())).toInt().coerceIn(0, it.size - 1)] }
            return cellOf(mx(x).coerceIn(0f, TW - 0.001f), my(y).coerceIn(0f, TH - 0.001f))
        }
        override fun getVisibleVirtualViews(ids: MutableList<Int>) { if (ui == null) return; if (mode == Mode.Aim) ids.addAll(aimItems()) else for (i in 0 until CELLS) ids.add(i) }

        override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
            if (id < CELLS) {
                node.contentDescription = tr(cellText(id)); node.className = "android.view.View"
                @Suppress("DEPRECATION") node.setBoundsInParent(cellRect(id))
                node.addAction(AccessibilityActionCompat.ACTION_LONG_CLICK)
            } else {
                val items = aimItems(); val i = items.indexOf(id).coerceAtLeast(0); val h = height / max(1, items.size)
                node.contentDescription = tr(aimText(id))
                @Suppress("DEPRECATION") node.setBoundsInParent(Rect(0, i * h, width, (i + 1) * h))
                if (id == SHOOT || id == BACK) node.className = "android.widget.Button"
                else {
                    // عنصر يتعدل بالسحب لفوق ولتحت
                    node.className = "android.widget.SeekBar"
                    node.setRangeInfo(AccessibilityNodeInfoCompat.RangeInfoCompat.obtain(AccessibilityNodeInfoCompat.RangeInfoCompat.RANGE_TYPE_INT, 0f, 100f, 50f))
                    node.stateDescription = " "
                    node.addAction(AccessibilityActionCompat.ACTION_SCROLL_FORWARD); node.addAction(AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
                    node.addAction(AccessibilityActionCompat.ACTION_SET_PROGRESS)
                }
            }
            node.addAction(AccessibilityActionCompat.ACTION_CLICK)
            actions(id).forEachIndexed { i, a -> node.addAction(AccessibilityActionCompat(ACT + i, tr(a.first))) }
        }

        override fun onPerformActionForVirtualView(id: Int, action: Int, args: Bundle?): Boolean {
            val step = when (action) {
                AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> 1
                AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> -1
                AccessibilityActionCompat.ACTION_SET_PROGRESS.id -> if ((args?.getFloat(AccessibilityNodeInfoCompat.ACTION_ARGUMENT_PROGRESS_VALUE) ?: 50f) >= 50f) 1 else -1
                else -> 0
            }
            if (action != AccessibilityNodeInfoCompat.ACTION_ACCESSIBILITY_FOCUS) dbg("action $action on $id step $step")
            if (step != 0) { when (id) { AIM -> aimStep(5 * step); POWER -> powStep(step); SPIN -> spinStep(step); CALL -> callStep(step); else -> return false }; return true }
            when (action) {
                AccessibilityNodeInfoCompat.ACTION_CLICK -> click(id)
                AccessibilityNodeInfoCompat.ACTION_LONG_CLICK -> if (id < CELLS) where(id)
                else -> { val a = actions(id).getOrNull(action - ACT) ?: return false; a.second() }
            }
            return true
        }

        override fun onPopulateEventForVirtualView(id: Int, event: AccessibilityEvent) {
            event.contentDescription = tr(if (id < CELLS) cellText(id) else aimText(id))
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED && id != focused) { focused = id; if (id < CELLS) feel(id) }
        }
    }

    companion object {
        private const val AIM = 200
        private const val POWER = 201
        private const val SPIN = 202
        private const val CALL = 203
        private const val SHOOT = 204
        private const val BACK = 205
        private const val ACT = 0x7E100000
        private const val D = 0.7f
        private val SPINS = listOf(
            Triple("النص", 0f, 0f), Triple("فوق", 0f, 0.8f), Triple("فوق يمين", D, D), Triple("يمين", 0.8f, 0f), Triple("تحت يمين", D, -D),
            Triple("تحت", 0f, -0.8f), Triple("تحت يسار", -D, -D), Triple("يسار", -0.8f, 0f), Triple("فوق يسار", -D, D),
        )
        /** أسماء الأعمدة من اليمين لليسار */
        val POOL_FILES = listOf("ألف", "باء", "جيم", "دال", "هاء", "واو", "زاي", "حاء", "طاء")
    }
}
