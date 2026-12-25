package com.majlisk.app.table

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.majlisk.app.i18n.Text
import com.majlisk.app.ui.BackArrow
import com.majlisk.app.ui.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** ألوان أوراق لونو. «Wild» للأوراق اللي تغيّر اللون */
enum class LonoColor(val argb: Int, val label: String) {
    // ألوان صافية مشبعة (مثل صورة التصميم): أحمر أحمر، وأخضر أخضر
    Red(0xFFE3141E.toInt(), "حمراء"), Yellow(0xFFFFC400.toInt(), "صفراء"),
    Green(0xFF0BA43C.toInt(), "خضراء"), Blue(0xFF1250C4.toInt(), "زرقاء"), Wild(0xFF111316.toInt(), "");
}

/** نوع الورقة: "0".."9" أو skip أو reverse أو draw2 أو wild أو wild4 */
object LonoCards {
    const val RATIO = 0.64f
    val VALUES = (0..9).map { "$it" } + listOf("skip", "reverse", "draw2")
    private const val GOLD = 0xFFE8B54A.toInt()
    private const val NAVY = 0xFF0A1A33.toInt()
    private const val SADU_RED = 0xFFB8322A.toInt()
    private const val CREAM = 0xFFF6E3AE.toInt()

    /** نص قارئ الشاشة بالأرقام العربية: «بطاقة حمراء رقم ٥» */
    fun label(color: LonoColor, value: String, faceUp: Boolean = true): String {
        if (!faceUp) return "بطاقة مقلوبة"
        val ar = { s: String -> s.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("") }
        return when (value) {
            "wild" -> "بطاقة تغيير اللون"
            "wild4" -> "بطاقة تغيير اللون واسحب ٤"
            "skip" -> "بطاقة ${color.label} تخطي"
            "reverse" -> "بطاقة ${color.label} عكس الاتجاه"
            "draw2" -> "بطاقة ${color.label} اسحب ٢"
            else -> "بطاقة ${color.label} رقم ${ar(value)}"
        }
    }

    // الصور المرسومة: كل نوع ولون ومقاس مرة وحدة
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private var ruqaa: Typeface? = null
    private val bold: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    fun bitmap(ctx: android.content.Context, color: LonoColor, value: String, faceUp: Boolean, widthPx: Int): Bitmap {
        val key = "$color/$value/$faceUp/$widthPx"
        cache.get(key)?.let { return it }
        if (ruqaa == null) ruqaa = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/ArefRuqaa-Bold.ttf") }.getOrNull() ?: Typeface.SERIF
        val w = widthPx.toFloat()
        val h = w / RATIO
        val bmp = Bitmap.createBitmap(widthPx, h.roundToInt(), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), w, h, color, value, faceUp)
        cache.put(key, bmp)
        return bmp
    }

    // ───── الرسم ─────

    private fun mix(c: Int, toWhite: Boolean, a: Float): Int {
        val t = if (toWhite) 255 else 0
        fun ch(v: Int) = (v + (t - v) * a).roundToInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(ch(android.graphics.Color.red(c)), ch(android.graphics.Color.green(c)), ch(android.graphics.Color.blue(c)))
    }
    private fun argb(a: Float, c: Int) = (((a * 255).roundToInt() and 0xFF) shl 24) or (c and 0xFFFFFF)
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.FILL }
    private fun stroke(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun text(c: Int, size: Float, tf: Typeface = bold) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; textSize = size; typeface = tf; textAlign = Paint.Align.CENTER; isFakeBoldText = tf == bold }
    /** نص في منتصف النقطة (عمودياً كمان) */
    private fun Canvas.centered(s: String, x: Float, y: Float, p: Paint) {
        val fm = p.fontMetrics
        drawText(s, x, y - (fm.ascent + fm.descent) / 2, p)
    }

    /** شكل اللون لعمى الألوان: الأحمر مثلث، الأصفر دائرة، الأخضر مربع، الأزرق معيّن */
    private fun Canvas.suitShape(color: LonoColor, cx: Float, cy: Float, s: Float, c: Int) {
        val p = fill(c)
        when (color) {
            LonoColor.Red -> drawPath(Path().apply { moveTo(cx, cy - s * .55f); lineTo(cx + s * .55f, cy + s * .45f); lineTo(cx - s * .55f, cy + s * .45f); close() }, p)
            LonoColor.Yellow -> drawCircle(cx, cy, s * .48f, p)
            LonoColor.Green -> drawRect(cx - s * .42f, cy - s * .42f, cx + s * .42f, cy + s * .42f, p)
            LonoColor.Blue -> drawPath(Path().apply { moveTo(cx, cy - s * .58f); lineTo(cx + s * .48f, cy); lineTo(cx, cy + s * .58f); lineTo(cx - s * .48f, cy); close() }, p)
            LonoColor.Wild -> {}
        }
    }

    /** المعيّن بالألوان الأربعة (أوراق تغيير اللون) */
    private fun Canvas.diamond4(cx: Float, cy: Float, s: Float) {
        val q = listOf(Triple(LonoColor.Red, -1, -1), Triple(LonoColor.Blue, 1, -1), Triple(LonoColor.Green, 1, 1), Triple(LonoColor.Yellow, -1, 1))
        for ((c, dx, dy) in q) drawPath(Path().apply { moveTo(cx, cy); lineTo(cx + dx * s, cy); lineTo(cx, cy + dy * s * 1.25f); close() }, fill(c.argb))
        drawPath(Path().apply { moveTo(cx, cy - s * 1.25f); lineTo(cx + s, cy); lineTo(cx, cy + s * 1.25f); lineTo(cx - s, cy); close() }, stroke(0xFFFFFFFF.toInt(), s * .08f))
    }

    /** سهم على قوس (عكس الاتجاه) */
    private fun Canvas.arcArrow(cx: Float, cy: Float, r: Float, a0: Double, a1: Double, lw: Float, c: Int) {
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        drawArc(oval, Math.toDegrees(a0).toFloat(), Math.toDegrees(a1 - a0).toFloat(), false, stroke(c, lw))
        val ex = cx + r * cos(a1).toFloat(); val ey = cy + r * sin(a1).toFloat()
        val t = a1 + PI / 2; val hs = lw * 1.6f
        drawPath(Path().apply {
            moveTo(ex + cos(t).toFloat() * hs * 1.2f, ey + sin(t).toFloat() * hs * 1.2f)
            lineTo(ex + cos(a1).toFloat() * hs, ey + sin(a1).toFloat() * hs)
            lineTo(ex - cos(a1).toFloat() * hs, ey - sin(a1).toFloat() * hs); close()
        }, fill(c))
    }
    private fun Canvas.skipIcon(cx: Float, cy: Float, s: Float, c: Int) {
        val p = stroke(c, s * .13f)
        drawCircle(cx, cy, s * .36f, p)
        drawLine(cx - s * .25f, cy + s * .25f, cx + s * .25f, cy - s * .25f, p)
    }
    private fun Canvas.reverseIcon(cx: Float, cy: Float, s: Float, c: Int) {
        arcArrow(cx, cy, s * .33f, PI * 1.05, PI * 1.75, s * .11f, c)
        arcArrow(cx, cy, s * .33f, PI * .05, PI * .75, s * .11f, c)
    }

    private fun draw(cv: Canvas, w: Float, h: Float, color: LonoColor, value: String, faceUp: Boolean) {
        val r = w * .08f
        val body = Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) }
        val white = 0xFFFFFFFF.toInt()
        cv.save()
        cv.clipPath(body)
        val wild = value == "wild" || value == "wild4"
        val base = if (!faceUp) NAVY else if (wild) LonoColor.Wild.argb else color.argb
        // الأساس: تدرج خفيف من فوق لتحت
        cv.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(mix(base, true, .04f), base, mix(base, false, .06f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        })
        // نقشة السدو: معيّنات صغيرة متناوبة
        val st = w * .1f
        val dot = fill(if (faceUp) argb(.035f, white) else argb(.08f, GOLD))
        var y = 0f; var i = 0
        while (y < h + st) {
            var x = if (i % 2 == 1) st / 2 else 0f
            while (x < w + st) {
                cv.drawPath(Path().apply { moveTo(x, y - st * .22f); lineTo(x + st * .16f, y); lineTo(x, y + st * .22f); lineTo(x - st * .16f, y); close() }, dot)
                x += st
            }
            y += st * .7f; i++
        }
        // الإطار الذهبي على حافة الورقة (بتدرج لمعة الذهب)، وخط رفيع داخله
        cv.drawRoundRect(RectF(0f, 0f, w, h), r, r, stroke(0xFF000000.toInt(), w * .07f).apply {
            shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xFFF7D98A.toInt(), 0xFFD9A43A.toInt(), 0xFFF2CF7A.toInt()), null, Shader.TileMode.CLAMP)
        })
        cv.drawRoundRect(RectF(w * .035f, w * .035f, w * .965f, h - w * .035f), w * .05f, w * .05f, stroke(argb(.35f, 0xFF78500A.toInt()), w * .006f))
        if (!faceUp) {
            // الظهر: شريط سدو (مثلثات ذهبية وحمراء متناوبة) داخل الإطار، وفي الوسط شبكة معيّنات خفيفة
            val b0 = w * .06f
            cv.drawRect(b0, b0, w - b0, h - b0, fill(NAVY))
            val n = ((w - 2 * b0) / (w * .07f)).roundToInt()
            val sx = (w - 2 * b0) / n
            for (k in 0 until n) {
                val c = fill(if (k % 2 == 1) SADU_RED else GOLD)
                val x0 = b0 + k * sx
                cv.drawPath(Path().apply { moveTo(x0, b0 + sx); lineTo(x0 + sx / 2, b0); lineTo(x0 + sx, b0 + sx); close() }, c)
                cv.drawPath(Path().apply { moveTo(x0, h - b0 - sx); lineTo(x0 + sx / 2, h - b0); lineTo(x0 + sx, h - b0 - sx); close() }, c)
            }
            val m = ((h - 2 * b0 - 2 * sx) / sx).roundToInt()
            val sy = (h - 2 * b0 - 2 * sx) / m
            for (k in 0 until m) {
                val c = fill(if (k % 2 == 1) SADU_RED else GOLD)
                val y0 = b0 + sx + k * sy
                cv.drawPath(Path().apply { moveTo(b0, y0); lineTo(b0 + sx, y0 + sy / 2); lineTo(b0, y0 + sy); close() }, c)
                cv.drawPath(Path().apply { moveTo(w - b0, y0); lineTo(w - b0 - sx, y0 + sy / 2); lineTo(w - b0, y0 + sy); close() }, c)
            }
            val inn = b0 + sx + w * .01f
            cv.drawRoundRect(RectF(inn, inn, w - inn, h - inn), w * .02f, w * .02f, stroke(GOLD, w * .008f))
            cv.save()
            cv.clipRect(inn, inn, w - inn, h - inn)
            val ln = stroke(argb(.14f, GOLD), w * .005f)
            val d = w * .16f
            var x = -h
            while (x < w + h) { cv.drawLine(x, 0f, x + h * .8f, h, ln); cv.drawLine(x + h * .8f, 0f, x, h, ln); x += d }
            cv.restore()
            val oval = RectF(w / 2 - w * .36f, h / 2 - w * .25f, w / 2 + w * .36f, h / 2 + w * .25f)
            cv.drawOval(oval, fill(NAVY))
            cv.drawOval(oval, stroke(GOLD, w * .01f))
            for (s in listOf(-1, 1)) {
                val yy = h / 2 + s * w * .34f
                cv.drawPath(Path().apply { moveTo(w / 2, yy - w * .04f); lineTo(w / 2 + w * .03f, yy); lineTo(w / 2, yy + w * .04f); lineTo(w / 2 - w * .03f, yy); close() }, fill(GOLD))
            }
            cv.centered("مجلسك", w / 2, h / 2 + w * .02f, text(GOLD, w * .26f, ruqaa ?: Typeface.SERIF))
        } else {
            val cx = w / 2; val cy = h / 2; val rr = w * .31f
            // الحلقة البيضاء في الوسط
            cv.drawCircle(cx, cy, rr, stroke(white, w * .03f))
            // لون الرموز الصغيرة: نفس لون الورقة (الأصفر أغمق شوي عشان يبان على اللسان الكريمي)
            val dark = when { wild -> LonoColor.Wild.argb; color == LonoColor.Yellow -> 0xFFC98A00.toInt(); else -> color.argb }
            val digit = value.length == 1 && value[0].isDigit()
            if (digit) {
                cv.centered(value, cx + w * .008f, cy + w * .03f, text(argb(.18f, 0xFF000000.toInt()), w * .42f))
                cv.centered(value, cx, cy + w * .02f, text(white, w * .42f))
                // خط تحت الستة والتسعة عشان ما يختلطون
                if (value == "6" || value == "9") cv.drawRect(cx - w * .08f, cy + w * .2f, cx + w * .08f, cy + w * .225f, fill(white))
            } else {
                val s = w * .5f
                when (value) {
                    "skip" -> cv.skipIcon(cx, cy, s, white)
                    "reverse" -> cv.reverseIcon(cx, cy, s, white)
                    "wild" -> cv.diamond4(cx, cy, s * .33f)
                    "draw2", "wild4" -> {
                        val top = cy - s * .2f
                        if (value == "draw2") {
                            for ((dx, a) in listOf(-.08f to -.22f, .08f to .18f)) {
                                cv.save(); cv.translate(cx + dx * s, top); cv.rotate(Math.toDegrees(a.toDouble()).toFloat())
                                cv.drawRoundRect(RectF(-s * .13f, -s * .19f, s * .13f, s * .19f), s * .04f, s * .04f, fill(white))
                                cv.drawRoundRect(RectF(-s * .09f, -s * .15f, s * .09f, s * .15f), s * .025f, s * .025f, stroke(dark, s * .025f))
                                cv.restore()
                            }
                        } else cv.diamond4(cx, top, s * .17f)
                        val t = if (value == "draw2") "+2" else "+4"
                        cv.centered(t, cx, cy + s * .25f, text(dark, s * .4f).apply { style = Paint.Style.STROKE; strokeWidth = s * .07f; strokeJoin = Paint.Join.ROUND })
                        cv.centered(t, cx, cy + s * .25f, text(white, s * .4f))
                    }
                }
            }
            // الزوايا: لسان ذهبي فاتح فيه الرقم وشكل اللون، واللي تحت مقلوب
            for (rot in 0..1) {
                cv.save()
                if (rot == 1) cv.rotate(180f, w / 2, h / 2)
                cv.drawPath(Path().apply {
                    val a = w * .035f
                    moveTo(a, a); lineTo(w * .31f, a); lineTo(w * .31f, w * .43f - w * .12f)
                    quadTo(w * .31f, w * .43f, w * .31f - w * .12f, w * .43f); lineTo(a, w * .43f); close()
                }, fill(CREAM))
                val tx = w * .17f; val ty = w * .17f
                when {
                    digit -> cv.centered(value, tx, ty, text(dark, w * .24f))
                    value == "draw2" || value == "wild4" -> cv.centered(if (value == "draw2") "+2" else "+4", tx, ty, text(dark, w * .16f))
                    value == "wild" -> cv.diamond4(tx, ty, w * .08f)
                    value == "skip" -> cv.skipIcon(tx, ty, w * .22f, dark)
                    value == "reverse" -> cv.reverseIcon(tx, ty, w * .22f, dark)
                }
                if (!wild) cv.suitShape(color, tx, w * .345f, w * .085f, dark)
                cv.restore()
            }
        }
        // اللمعة: ضوء مايل من فوق يسار
        cv.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, w, h * .7f, intArrayOf(argb(.12f, white), argb(.03f, white), 0), floatArrayOf(0f, .35f, .36f), Shader.TileMode.CLAMP)
        })
        cv.restore()
        cv.drawRoundRect(RectF(w * .003f, w * .003f, w * .997f, h - w * .003f), r, r, stroke(0xCC6E4605.toInt(), w * .006f))
    }
}

/**
 * ورقة لونو: مرسومة بالكود (بدون صور)، والصورة تنحفظ لكل نوع ومقاس.
 * highlighted: محددة (تنرفع شوي بتوهج ذهبي). disabled: ما تنلعب (باهتة).
 */
@Composable
fun LonoCard(
    color: LonoColor, value: String, width: Dp, modifier: Modifier = Modifier,
    faceUp: Boolean = true, highlighted: Boolean = false, disabled: Boolean = false,
) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { width.toPx() }.roundToInt().coerceAtLeast(8)
    val img = remember(color, value, faceUp, px) { LonoCards.bitmap(ctx, color, value, faceUp, px).asImageBitmap() }
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.25f) }) }
    val shape = RoundedCornerShape(width * 0.08f)
    Image(
        img, contentDescription = null,
        colorFilter = if (disabled) gray else null,
        modifier = modifier
            .size(width, width / LonoCards.RATIO)
            .offset(y = if (highlighted) -(width * 0.1f) else 0.dp)
            .shadow(if (highlighted) 14.dp else 5.dp, shape, ambientColor = if (highlighted) Palette.gold else androidx.compose.ui.graphics.Color.Black,
                spotColor = if (highlighted) Palette.gold else androidx.compose.ui.graphics.Color.Black)
            .alpha(if (disabled) 0.5f else 1f)
            .semantics {
                contentDescription = LonoCards.label(color, value, faceUp)
                val st = listOfNotNull(if (highlighted) "محددة" else null, if (disabled) "ما تنلعب" else null)
                if (st.isNotEmpty()) stateDescription = st.joinToString("، ")
            },
    )
}

/** معاينة كل الأوراق (للمقارنة مع التصميم): الدك كامل مكشوف وظهر الورقة */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LonoCardsPreview(close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = close)
        Column(Modifier.fillMaxSize().background(Palette.green800).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackArrow(close)
                Text("معاينة أوراق لونو", color = Palette.gold, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { heading() })
                Spacer(Modifier.size(44.dp))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val w = 64.dp
                for (c in listOf(LonoColor.Red, LonoColor.Yellow, LonoColor.Green, LonoColor.Blue)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LonoCards.VALUES.forEach { LonoCard(c, it, w) }
                    }
                }
                Text("تغيير اللون، والمحددة، واللي ما تنلعب، والظهر", color = Palette.goldSoft, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LonoCard(LonoColor.Wild, "wild", w)
                    LonoCard(LonoColor.Wild, "wild4", w)
                    Box(Modifier.padding(top = 8.dp)) { LonoCard(LonoColor.Blue, "7", w, highlighted = true) }
                    LonoCard(LonoColor.Green, "3", w, disabled = true)
                    LonoCard(LonoColor.Red, "0", w, faceUp = false)
                }
                Text("بمقاس كبير", color = Palette.goldSoft, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LonoCard(LonoColor.Red, "7", 110.dp)
                    LonoCard(LonoColor.Wild, "wild4", 110.dp)
                    LonoCard(LonoColor.Red, "0", 110.dp, faceUp = false)
                }
            }
        }
    }
}
