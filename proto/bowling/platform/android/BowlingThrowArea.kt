// Bowling throw area (Android). Mirrors src/swipe.h; the iOS file uses the same model and the same gesture.
//
// Without TalkBack: put a finger down, slide sideways to move the ball, swipe up to throw.
// With TalkBack: the SAME movement after "double-tap and hold": double-tap, keep the second tap down,
//   then slide/swipe. TalkBack passes the finger movement to the app (Google: "double-tap and hold, then
//   drag" is how a slider is moved). VoiceOver does the same with the same gesture, so blind players learn
//   one method on both systems.
// Placing is RELATIVE (the ball moves by how far the finger moved), same as iOS.
// Not wired into the app: bowling is a separate prototype (proto/bowling).
package com.majlisk.app.bowling

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class BowlingThrow(val x: Float, val speed: Float, val angleDeg: Float, val revs: Float, val axisDeg: Float)

/** Gesture -> throw, same numbers as src/swipe.h and the iOS model. */
class SwipeThrowModel {
    companion object {
        const val MAX_X = 0.42f; const val PLACE_SPAN = 0.7f; const val MIN_SWIPE = 0.12f
        fun laneDelta(dx: Float) = -dx / (PLACE_SPAN * 0.5f) * MAX_X
        /** spoken position for screen reader players */
        fun zoneName(x: Float): String {
            val u = -x / MAX_X   // +1 = right
            return when { u > 0.8f -> "أقصى اليمين"; u > 0.25f -> "يمين"; u < -0.8f -> "أقصى اليسار"; u < -0.25f -> "يسار"; else -> "وسط" }
        }
    }
    data class P(val t: Float, val x: Float, val y: Float)
    var aimX = 0f
    private var startX = 0f
    fun begin() { startX = aimX }
    fun move(x0: Float, x: Float) { aimX = (startX + laneDelta(x - x0)).coerceIn(-MAX_X, MAX_X) }
    /** Returns a throw, or null when the gesture was only placing. */
    fun gesture(g: List<P>): BowlingThrow? {
        if (g.size < 2) return null
        begin()
        val first = g.first(); val last = g.last()
        var k = 0
        while (k < g.size && first.y - g[k].y < MIN_SWIPE) { move(first.x, g[k].x); k++ }
        if (k == g.size || g.size < 3) return null
        val i0 = g.indexOfFirst { it.y <= last.y + 0.35f }.coerceAtLeast(0)
        val a = g[i0]
        val dy = a.y - last.y; val dx = last.x - a.x; val dt = maxOf(0.02f, last.t - a.t)
        val vel = dy / dt
        val len = maxOf(1e-3f, sqrt(dx * dx + dy * dy))
        var curve = 0f
        for (i in i0 until g.size) {
            val d = (dx * (a.y - g[i].y) - dy * (g[i].x - a.x)) / len
            if (abs(d) > abs(curve)) curve = d
        }
        val c = (curve / len).coerceIn(-0.3f, 0.3f); val kk = abs(c) / 0.3f
        return BowlingThrow(
            x = aimX,
            speed = (3.6f + 1.5f * vel).coerceIn(5f, 10.5f),
            angleDeg = (-atan2(dx, dy) * 57.2958f * 0.08f).coerceIn(-3f, 3f),
            revs = 60f + 400f * kk,
            axisDeg = (5f + 50f * kk) * (if (c > 0) -1f else 1f),
        )
    }
}

class BowlingThrowView(context: Context) : View(context) {
    var onPlace: ((Float) -> Unit)? = null     // live ball position while placing (lane x, m)
    var onThrow: ((BowlingThrow) -> Unit)? = null
    private val model = SwipeThrowModel()
    private val points = ArrayList<SwipeThrowModel.P>()
    private var t0 = 0L
    private var zone = "وسط"
    private var lastSpoken = 0L
    private val a11y = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager

    init {
        contentDescription = "منطقة الرمي. انقر مرتين وثبّت، ثم اسحب يمين ويسار لمكان الكورة، واسحب لفوق للرمي"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isHapticFeedbackEnabled = true
    }

    private fun addPoint(t: Long, sx: Float, sy: Float) {
        if (width == 0 || height == 0) return
        val p = SwipeThrowModel.P((t - t0) / 1000f, sx / width, sy / height)
        points.add(p)
        val f = points.first()
        if (f.y - p.y >= SwipeThrowModel.MIN_SWIPE) return
        // still placing: move the ball live (relative to where the finger started)
        val m = SwipeThrowModel().also { it.aimX = model.aimX; it.begin(); it.move(f.x, p.x) }
        onPlace?.invoke(m.aimX)
        val z = SwipeThrowModel.zoneName(m.aimX)
        if (z != zone) {
            zone = z
            if (z == "وسط" || z.startsWith("أقصى")) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            // TalkBack: say where the ball is, throttled so it doesn't talk over the game sound
            val now = SystemClock.uptimeMillis()
            if (a11y.isTouchExplorationEnabled && now - lastSpoken > 300) { lastSpoken = now; announceForAccessibility(z) }
        }
    }
    // two fingers (screen reader off): follow their midpoint
    private fun mid(e: MotionEvent, h: Int = -1): Pair<Float, Float> {
        var mx = 0f; var my = 0f
        for (i in 0 until e.pointerCount) {
            mx += if (h < 0) e.getX(i) else e.getHistoricalX(i, h)
            my += if (h < 0) e.getY(i) else e.getHistoricalY(i, h)
        }
        return mx / e.pointerCount to my / e.pointerCount
    }
    private fun finish() {
        val g = ArrayList(points); points.clear()
        val th = model.gesture(g)
        if (th != null) onThrow?.invoke(th) else onPlace?.invoke(model.aimX)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { points.clear(); t0 = e.eventTime; mid(e).let { addPoint(e.eventTime, it.first, it.second) } }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                // the batched samples too: fast swipes need every point for speed and curve
                for (h in 0 until e.historySize) mid(e, h).let { addPoint(e.getHistoricalEventTime(h), it.first, it.second) }
                mid(e).let { addPoint(e.eventTime, it.first, it.second) }
            }
            MotionEvent.ACTION_UP -> { mid(e).let { addPoint(e.eventTime, it.first, it.second) }; finish() }
            MotionEvent.ACTION_CANCEL -> points.clear()
        }
        return true
    }
}
