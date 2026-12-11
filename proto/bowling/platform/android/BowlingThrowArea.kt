// Bowling throw area (Android): the same drag-to-place / swipe-up-to-throw as iOS, with or without TalkBack.
// Android has no "direct interaction" for apps, so with TalkBack on:
//   - placing: sliding one finger is touch exploration, which reaches the view as hover events -> the ball
//     follows the finger exactly like on iOS.
//   - throwing: TalkBack keeps fast one-finger swipes for itself, but a TWO-FINGER swipe is passed through
//     to the app as a normal drag (with its speed and curve). Double-tap-and-hold then swipe also passes through.
//   So the method taught to everyone on both systems is: slide to place, swipe up with two fingers to throw.
//   Without TalkBack one finger works as well (same as iOS).
// Not wired into the app: bowling is a separate prototype (proto/bowling). Mirrors src/swipe.h.
package com.majlisk.app.bowling

import android.annotation.SuppressLint
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class BowlingThrow(val x: Float, val speed: Float, val angleDeg: Float, val revs: Float, val axisDeg: Float)

/** Gesture -> throw, same numbers as src/swipe.h (SwipeThrow) and the iOS model. */
class SwipeThrowModel {
    companion object {
        const val MAX_X = 0.42f; const val PLACE_SPAN = 0.7f; const val MIN_SWIPE = 0.12f
        fun laneX(sx: Float) = -((sx - 0.5f) / (PLACE_SPAN * 0.5f)).coerceIn(-1f, 1f) * MAX_X
    }
    data class P(val t: Float, val x: Float, val y: Float)
    var aimX = 0f
    fun drag(sx: Float) { aimX = laneX(sx) }
    /** Returns a throw, or null when the gesture was a placement. */
    fun gesture(g: List<P>): BowlingThrow? {
        if (g.size < 3) return null
        val first = g.first(); val last = g.last()
        if (first.y - last.y < MIN_SWIPE) { drag(last.x); return null }
        val i0 = g.indexOfFirst { it.y <= last.y + 0.35f }.coerceAtLeast(0)
        val a = g[i0]
        val dy = a.y - last.y; val dx = last.x - a.x; val dt = maxOf(0.02f, last.t - a.t)
        val vel = dy / dt
        val len = maxOf(1e-3f, sqrt(dx * dx + dy * dy))
        var curve = 0f
        for (i in i0 until g.size) {
            val cx = g[i].x - a.x; val cy = a.y - g[i].y
            val d = (dx * cy - dy * cx) / len
            if (abs(d) > abs(curve)) curve = d
        }
        val c = (curve / len).coerceIn(-0.3f, 0.3f); val k = abs(c) / 0.3f
        return BowlingThrow(
            x = aimX,
            speed = (3.6f + 1.5f * vel).coerceIn(5f, 10.5f),
            angleDeg = (-atan2(dx, dy) * 57.2958f * 0.08f).coerceIn(-3f, 3f),
            revs = 60f + 400f * k,
            axisDeg = (5f + 50f * k) * (if (c > 0) -1f else 1f),
        )
    }
}

class BowlingThrowView(context: Context) : View(context) {
    var onPlace: ((Float) -> Unit)? = null     // live ball position while placing (lane x, m)
    var onThrow: ((BowlingThrow) -> Unit)? = null
    private val model = SwipeThrowModel()
    private val points = ArrayList<SwipeThrowModel.P>()
    private var t0 = 0L
    private var lastZone = 0
    private val a11y = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager

    init {
        contentDescription = "منطقة الرمي. اسحب يمين ويسار لمكان الكورة، واسحب لفوق بإصبعين للرمي"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isHapticFeedbackEnabled = true
    }

    private fun add(e: MotionEvent) {
        if (width == 0 || height == 0) return
        // two fingers (TalkBack off): follow their midpoint; with TalkBack the pass-through drag has one pointer
        var mx = 0f; var my = 0f
        for (i in 0 until e.pointerCount) { mx += e.getX(i); my += e.getY(i) }
        mx /= e.pointerCount; my /= e.pointerCount
        val p = SwipeThrowModel.P((e.eventTime - t0) / 1000f, mx / width, my / height)
        points.add(p)
        if (points.first().y - p.y < SwipeThrowModel.MIN_SWIPE) place(p.x)
    }
    private fun place(sx: Float) {
        val lx = SwipeThrowModel.laneX(sx)
        onPlace?.invoke(lx)
        val zone = if (abs(lx) < 0.03f) 1 else if (abs(lx) > SwipeThrowModel.MAX_X - 0.01f) 2 else 0
        if (zone != 0 && zone != lastZone) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        lastZone = zone
    }
    private fun finish() {
        val g = ArrayList(points); points.clear()
        val th = model.gesture(g)
        if (th != null) onThrow?.invoke(th) else g.lastOrNull()?.let { model.drag(it.x); onPlace?.invoke(model.aimX) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { points.clear(); t0 = e.eventTime; add(e) }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                // replay the batched samples too: fast swipes need every point for speed and curve
                for (h in 0 until e.historySize) {
                    var mx = 0f; var my = 0f
                    for (i in 0 until e.pointerCount) { mx += e.getHistoricalX(i, h); my += e.getHistoricalY(i, h) }
                    points.add(SwipeThrowModel.P((e.getHistoricalEventTime(h) - t0) / 1000f, mx / e.pointerCount / width, my / e.pointerCount / height))
                }
                add(e)
            }
            MotionEvent.ACTION_UP -> { add(e); finish() }
            MotionEvent.ACTION_CANCEL -> points.clear()
        }
        return true
    }

    // TalkBack touch exploration: a sliding finger arrives as hover events -> place the ball like on iOS
    override fun onHoverEvent(e: MotionEvent): Boolean {
        if (!a11y.isTouchExplorationEnabled) return super.onHoverEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> if (width > 0) place(e.x / width)
            MotionEvent.ACTION_HOVER_EXIT -> if (width > 0) { model.drag(e.x / width); onPlace?.invoke(model.aimX) }
        }
        super.onHoverEvent(e)   // keep TalkBack's focus/announcement of the area
        return true
    }
}
