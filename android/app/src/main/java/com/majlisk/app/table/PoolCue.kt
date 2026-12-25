package com.majlisk.app.table

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** أشكال البلياردو اللي تختارها من «المظهر»: لون الطاولة، ولون العصا، وشكلها (نفس بيانات الآيفون) */
object PoolArt {
    private fun k(vararg c: Int) = IntArray(c.size) { c[it] or (0xFF shl 24) }

    /** لون الطاولة: الاسم، وملف صورتها، ولونين لمربع الاختيار */
    class Table(val name: String, val file: String, val light: Int, val dark: Int)
    val TABLES = listOf(
        Table("أخضر", "pool/pool_table_green.webp", 0x1E8A5A or (0xFF shl 24), 0x0B4A30 or (0xFF shl 24)),
        Table("كحلي", "pool/pool_table_navy.webp", 0x2B62A8 or (0xFF shl 24), 0x102C58 or (0xFF shl 24)),
        Table("عنابي", "pool/pool_table_wine.webp", 0xA82E44 or (0xFF shl 24), 0x55101E or (0xFF shl 24)),
        Table("بنفسجي", "pool/pool_table_purple.webp", 0x7A4FC0 or (0xFF shl 24), 0x35206A or (0xFF shl 24)),
        Table("رمادي فحمي", "pool/pool_table_gray.webp", 0x66707A or (0xFF shl 24), 0x2A3036 or (0xFF shl 24)),
        Table("فيروزي", "pool/pool_table_teal.webp", 0x1C9AA6 or (0xFF shl 24), 0x0A4A54 or (0xFF shl 24)),
        Table("رملي", "pool/pool_table_sand.webp", 0xD8B878 or (0xFF shl 24), 0x8F7038 or (0xFF shl 24)),
    )
    /** لون العصا: الخشب، والمقبض، والحلقات */
    class Cue(val name: String, val shaft: IntArray, val butt: IntArray, val inlay: IntArray)
    val CUES = listOf(
        Cue("خشبي", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x3A1512, 0x8F3F2F, 0x5A221A, 0x230B09), k(0xA07B2C, 0xFFE9A8, 0x7F5F1D)),
        Cue("أسود", k(0x26282B, 0x8A9096, 0x3B3F43, 0x101113), k(0x0B0B0C, 0x4B4D50, 0x1B1C1E, 0x050505), k(0x8C9094, 0xFFFFFF, 0x74787C)),
        Cue("أزرق", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x0A1C44, 0x3F74CC, 0x17408C, 0x06102A), k(0x8C9094, 0xFFFFFF, 0x74787C)),
        Cue("أخضر", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x06301F, 0x2F9A68, 0x0F5A3A, 0x031A11), k(0xA07B2C, 0xFFE9A8, 0x7F5F1D)),
        Cue("عنابي", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x3D0712, 0xB8304A, 0x741527, 0x21030A), k(0xA07B2C, 0xFFE9A8, 0x7F5F1D)),
        Cue("أبيض", k(0xBDB7A6, 0xFFFFFF, 0xE9E4D6, 0x8F8977), k(0x9A9484, 0xFFFFFF, 0xDAD4C4, 0x6F6A5C), k(0xA07B2C, 0xFFE9A8, 0x7F5F1D)),
        Cue("ذهبي", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x7A5A16, 0xFFE9A8, 0xD9B45A, 0x5A4110), k(0x0B0B0C, 0x4B4D50, 0x050505)),
        Cue("بنفسجي", k(0xB98A4D, 0xF3D9A4, 0xE2BD80, 0x8D6433), k(0x24104A, 0x8A5CD0, 0x4A2A8C, 0x150A2E), k(0x8C9094, 0xFFFFFF, 0x74787C)),
    )
    /** لون خشب العصا (لراسها لما تشوفه من قدام) */
    fun head(i: Int) = (CUES.getOrNull(i) ?: CUES[0]).shaft[2]
    val SHAPES = listOf("كلاسيكي", "مثلثات", "ألماس", "حلقات")

    private val BLACK = k(0x120D0B, 0x574236, 0x0C0807)
    private val IVORY = k(0xD9D4C5, 0xFFFFFF, 0xA9A492)
    private val TIP = k(0x2B6FB8, 0x69B0EE, 0x1D4F88)
    private val path = Path()

    /** العصا أفقية، راسها عند (0، 0) ومقبضها يمين: len طولها، وw0 عرض الراس، وw1 عرض المقبض */
    fun drawCue(c: Canvas, p: Paint, len: Float, w0: Float, w1: Float, color: Int, shape: Int, alpha: Float = 1f) {
        val col = CUES.getOrElse(color) { CUES[0] }
        fun w(t: Float) = w0 + (w1 - w0) * t
        p.style = Paint.Style.FILL
        fun fill(h: Float, cs: IntArray) {
            p.shader = LinearGradient(0f, -h / 2, 0f, h / 2, cs, null, Shader.TileMode.CLAMP)
            p.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
            c.drawPath(path, p)
        }
        fun part(a: Float, b: Float, cs: IntArray) {
            val wa = w(a) / 2; val wb = w(b) / 2
            path.rewind(); path.moveTo(a * len, -wa); path.lineTo(b * len, -wb); path.lineTo(b * len, wb); path.lineTo(a * len, wa); path.close()
            fill(wb * 2, cs)
        }
        // شكل داخل العصا: نقاطه (على الطول 0..1، وعلى العرض -1..1)
        fun poly(cs: IntArray, vararg v: Float) {
            path.rewind()
            for (i in v.indices step 2) { val x = v[i] * len; val y = v[i + 1] * w(v[i]) / 2; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            path.close(); fill(w(0.7f), cs)
        }
        fun ring(a: Float, b: Float) = part(a, b, col.inlay)
        part(0f, 0.012f, TIP); part(0.012f, 0.035f, IVORY); part(0.035f, 0.6f, col.shaft)
        when (shape) {
            1 -> { // رؤوس طويلة تدخل في الخشب
                part(0.72f, 0.985f, col.butt); part(0.6f, 0.72f, col.shaft)
                poly(col.inlay, 0.605f, 0f, 0.72f, -1f, 0.72f, 1f); poly(col.butt, 0.622f, 0f, 0.72f, -0.82f, 0.72f, 0.82f)
                ring(0.6f, 0.606f); ring(0.76f, 0.768f); part(0.768f, 0.9f, BLACK); ring(0.9f, 0.908f)
            }
            2 -> { // معينات صدف
                ring(0.6f, 0.612f); part(0.612f, 0.985f, col.butt)
                for (t in floatArrayOf(0.65f, 0.7f, 0.75f)) poly(IVORY, t - 0.021f, 0f, t, -0.62f, t + 0.021f, 0f, t, 0.62f)
                ring(0.79f, 0.796f); part(0.796f, 0.9f, BLACK); ring(0.9f, 0.906f)
                poly(IVORY, 0.925f, 0f, 0.944f, -0.62f, 0.963f, 0f, 0.944f, 0.62f)
            }
            3 -> { // حلقات
                ring(0.6f, 0.61f); part(0.61f, 0.985f, col.butt)
                for (t in floatArrayOf(0.632f, 0.654f, 0.676f, 0.698f, 0.905f, 0.927f, 0.949f)) ring(t, t + 0.007f)
                part(0.72f, 0.88f, BLACK); ring(0.713f, 0.72f); ring(0.88f, 0.887f)
            }
            else -> { ring(0.6f, 0.615f); part(0.615f, 0.68f, BLACK); part(0.68f, 0.9f, col.butt); part(0.9f, 0.985f, BLACK) }
        }
        ring(0.985f, 1f)
        p.shader = null; p.alpha = 255
    }
}
