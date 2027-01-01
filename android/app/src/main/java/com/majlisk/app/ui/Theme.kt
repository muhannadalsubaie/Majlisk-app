package com.majlisk.app.ui

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * ألوان التصميم المؤقت (الأخضر الغامق والذهبي، مثل التطبيق الحالي).
 * كل ألوان التطبيق وخطوطه من هنا فقط، فتغيير التصميم لاحقاً يكون في هذا الملف.
 */
object Palette {
    /** الشكل الذهبي (المشترك في الباقة الاحترافية): كل صفحات التطبيق تتلون ليلي وذهبي */
    var goldMode by mutableStateOf(false)
    // الواجهة الذهبية: ألوانها من لون الواجهة اللي اختاره المشترك (UiTheme)
    val green900 get() = if (goldMode) UiTheme.cur.deep else Color(0xFF0D2B20)
    val green800 get() = if (goldMode) UiTheme.cur.panel else Color(0xFF133A2B)
    val green700 get() = if (goldMode) UiTheme.cur.line else Color(0xFF1B4D39)
    val gold get() = if (goldMode) UiTheme.cur.mid else Color(0xFFD4AF37)
    val goldSoft get() = if (goldMode) UiTheme.cur.light else Color(0xFFE8CF7A)
    /** تدرّج مربعات الألعاب الذهبية: فوق وتحت */
    val tileTop get() = if (goldMode) androidx.compose.ui.graphics.lerp(UiTheme.cur.light, UiTheme.cur.mid, 0.55f) else Color(0xFFE2C45E)
    val tileBottom get() = if (goldMode) androidx.compose.ui.graphics.lerp(UiTheme.cur.mid, UiTheme.cur.dark, 0.45f) else Color(0xFFAE8E2D)
    val text get() = if (goldMode) UiTheme.cur.text ?: Color(0xFFF4EFE2) else Color(0xFFF3EFE2)
    val textDim get() = if (goldMode) UiTheme.cur.dim ?: Color(0xFFB9C4BD) else Color(0xFFB9C4BD)
    /** الواجهة فاتحة (ثيم فاتح) */
    val bright get() = goldMode && UiTheme.cur.text != null
    /** الكتابة فوق الذهبي (الأزرار البارزة): غامقة، وفي الثيم الفاتح لون كتابة الثيم */
    val onGold get() = if (bright) UiTheme.cur.ink else green900
    val danger = Color(0xFFC0392B)
    val online = Color(0xFF7FD48F)
}

@Composable
fun MajliskTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.gold,
            onPrimary = if (Palette.bright) UiTheme.cur.ink else Palette.green900,
            secondary = Palette.green700,
            onSecondary = Palette.text,
            background = Palette.green900,
            onBackground = Palette.text,
            surface = Palette.green800,
            onSurface = Palette.text,
            error = Palette.danger,
        ),
        typography = Typography(
            headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
            bodyLarge = TextStyle(fontSize = 18.sp),
            bodyMedium = TextStyle(fontSize = 16.sp),
            labelLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        ),
        content = content,
    )
}


/**
 * لون الواجهة الذهبية (المشترك يختاره من «الشكل»): خلفية، وبطاقات، ولون مميز (ذهبي أو فضي).
 * الأول هو الأصلي (ليلي ذهبي)، وغير المشترك يشوف الأصلي دائماً
 */
data class UiColors(
    val name: String,
    /** الخلفية الغامقة، والتوهّج فوقها */
    val deep: Color, val glow: Color,
    /** البطاقات: الأساسي والأفتح */
    val card: Color, val card2: Color,
    /** اللون المميز: فاتح، وسط، غامق، والكتابة فوقه */
    val light: Color, val mid: Color, val dark: Color, val ink: Color,
    val panel: Color = androidx.compose.ui.graphics.lerp(card, card2, 0.3f),
    val line: Color = androidx.compose.ui.graphics.lerp(card2, Color.White, 0.04f),
    val night: Color = androidx.compose.ui.graphics.lerp(deep, card, 0.5f),
    val night2: Color = androidx.compose.ui.graphics.lerp(card, card2, 0.7f),
    /** بطاقات الألعاب العادية (غير المميزة) في الرئيسية الذهبية: فوق وتحت */
    val gameA: Color = androidx.compose.ui.graphics.lerp(card2, Color.White, 0.06f),
    val gameB: Color = androidx.compose.ui.graphics.lerp(card, glow, 0.25f),
    /** أسود زجاجي: البطاقات شفافة مثل الزجاج، والأيقونات رمادي فاتح */
    val glassy: Boolean = false,
    /** ثيم فاتح: الكتابة غامقة (text) والخافتة (dim) */
    val text: Color? = null, val dim: Color? = null,
)

object UiTheme {
    /** أبيض صافي: خلفية بيضاء وأزرار ذهبية (متاح لغير المشترك بعد) */
    val WHITE = UiColors("أبيض", Color(0xFFF2F3F5), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFF7F8FA), Color(0xFF9A7418), Color(0xFFD4AF37), Color(0xFFA8841E), Color(0xFFFFFFFF),
        panel = Color(0xFFFFFFFF), line = Color(0xFFE3E5E9), night = Color(0xFFEEF0F3), night2 = Color(0xFFF7F8FA), gameA = Color(0xFFFFFFFF), gameB = Color(0xFFF1F2F5), text = Color(0xFF1C1F24), dim = Color(0xFF6B7280))
    /** طاولات غير المشترك بالمظهر الأساسي: التصميم الجديد بألوان التطبيق الأساسية (أخضر غامق وذهبي) */
    val FREE_GREEN = UiColors("أخضر", Color(0xFF0B241B), Color(0xFF1B4D39), Color(0xFF133A2B), Color(0xFF1B4D39),
        Color(0xFFE8CF7A), Color(0xFFD4AF37), Color(0xFF8A6A22), Color(0xFF2A1E05),
        panel = Color(0xFF133A2B), line = Color(0xFF1B4D39), night = Color(0xFF0F3024), night2 = Color(0xFF17432F))
    /** داخل الطاولة: غير المشترك يشوف نفس تصميم المشترك بس بألوان مظهره */
    var inTable by mutableStateOf(false)
    /** مظهر التطبيق لغير المشترك (من الإعدادات) */
    val FREE = listOf("الأساسي", "أبيض", "ليلي ذهبي")
    val COLORS = listOf(
        UiColors("ليلي ذهبي", Color(0xFF0B0F14), Color(0xFF1B2530), Color(0xFF141B22), Color(0xFF232D38),
            Color(0xFFF1DDA0), Color(0xFFD9B45A), Color(0xFF8A6A22), Color(0xFF2A1E05),
            panel = Color(0xFF17202A), line = Color(0xFF26323F), night = Color(0xFF10161C), night2 = Color(0xFF1F2A35),
            gameA = Color(0xFF2B3A4A), gameB = Color(0xFF18212B)),
        UiColors("زمرّدي", Color(0xFF06231A), Color(0xFF0F4A37), Color(0xFF0E3327), Color(0xFF16503D), Color(0xFFA8EFC9), Color(0xFF3FCB8B), Color(0xFF1E7A52), Color(0xFF04261A)),
        UiColors("كحلي ملكي", Color(0xFF070D1F), Color(0xFF16264D), Color(0xFF101A36), Color(0xFF1C2B55), Color(0xFFB9D4FF), Color(0xFF5B9BFF), Color(0xFF2A5BB0), Color(0xFF06122B)),
        UiColors("عنّابي", Color(0xFF1F070C), Color(0xFF4A1220), Color(0xFF2E0C14), Color(0xFF4A1622), Color(0xFFF7B8C4), Color(0xFFE0607A), Color(0xFF8E2238), Color(0xFF2A0710)),
        UiColors("بنفسجي ملكي", Color(0xFF140A24), Color(0xFF33195A), Color(0xFF1F1236), Color(0xFF2E1C4E), Color(0xFFDCC6FF), Color(0xFFA97BFF), Color(0xFF6338B8), Color(0xFF170A30)),
        UiColors("صحراوي", Color(0xFF1C130B), Color(0xFF4A3420), Color(0xFF2B1E13), Color(0xFF3D2B1B), Color(0xFFF2C98A), Color(0xFFD08A45), Color(0xFF8A5222), Color(0xFF2A1405)),
        UiColors("أسود فضي", Color(0xFF08090B), Color(0xFF23262B), Color(0xFF16181C), Color(0xFF24272D), Color(0xFFE8ECF1), Color(0xFFB4BCC8), Color(0xFF6B7380), Color(0xFF111418)),
        UiColors("فيروزي", Color(0xFF04191C), Color(0xFF0E4248), Color(0xFF0B2C30), Color(0xFF124449), Color(0xFFA6F0EC), Color(0xFF35C9C1), Color(0xFF13827C), Color(0xFF03211F)),
        UiColors("أسود زجاجي", Color(0xFF000000), Color(0xFF1C1C1F), Color(0xFF141416), Color(0xFF202124),
            Color(0xFFF2F3F5), Color(0xFFC9CDD3), Color(0xFF80868F), Color(0xFF0B0B0C),
            panel = Color(0xFF17181A), line = Color(0xFF2B2D31), night = Color(0xFF0C0C0E), night2 = Color(0xFF1D1E21),
            gameA = Color(0xFF26272B), gameB = Color(0xFF111113), glassy = true),
        // ثيمات فاتحة: الخلفية والبطاقات فاتحة والكتابة غامقة
        UiColors("لؤلؤي", Color(0xFFF3ECDF), Color(0xFFFBF7EF), Color(0xFFFFFFFF), Color(0xFFF6EFE2), Color(0xFF8A6420), Color(0xFFC9A24A), Color(0xFF9C7A2E), Color(0xFFFFFFFF),
            panel = Color(0xFFFBF6EC), line = Color(0xFFE2D6BF), night = Color(0xFFEFE6D4), night2 = Color(0xFFF7F0E3), gameA = Color(0xFFFFFFFF), gameB = Color(0xFFF1E7D3), text = Color(0xFF2B2418), dim = Color(0xFF7A6E5C)),
        UiColors("سماوي", Color(0xFFE6F0F9), Color(0xFFF7FBFF), Color(0xFFFFFFFF), Color(0xFFEEF5FC), Color(0xFF1F5AA6), Color(0xFF3E82D6), Color(0xFF2A64B0), Color(0xFFFFFFFF),
            panel = Color(0xFFF7FAFE), line = Color(0xFFCFE0EF), night = Color(0xFFE1ECF7), night2 = Color(0xFFEEF4FB), gameA = Color(0xFFFFFFFF), gameB = Color(0xFFE3EEF9), text = Color(0xFF14263A), dim = Color(0xFF5E748A)),
        UiColors("وردي رملي", Color(0xFFF8EAE4), Color(0xFFFFF8F5), Color(0xFFFFFDFB), Color(0xFFFBEFEA), Color(0xFF9A3F52), Color(0xFFC9687C), Color(0xFFA84C60), Color(0xFFFFFFFF),
            panel = Color(0xFFFFF8F5), line = Color(0xFFEBD3C9), night = Color(0xFFF4E2DA), night2 = Color(0xFFFAEEE9), gameA = Color(0xFFFFFDFB), gameB = Color(0xFFF5E4DD), text = Color(0xFF3A1F24), dim = Color(0xFF8A6B70)),
        WHITE,
    )
    /** خلفيات الواجهة الذهبية (فوق أي لون) */
    val BACKGROUNDS = listOf("سادة", "نقشة السدو", "سماء نجوم", "زجاجي متوهّج")

    var color by mutableStateOf(com.majlisk.app.data.Prefs.lookGet("uiColor"))
    var background by mutableStateOf(com.majlisk.app.data.Prefs.lookGet("uiBg"))
    /** غير المشترك: 0 الأساسي (الأخضر)، 1 أبيض، 2 ليلي ذهبي */
    var free by mutableStateOf(com.majlisk.app.data.Prefs.lookGet("uiFree"))
    fun save() { com.majlisk.app.data.Prefs.lookSet("uiColor", color); com.majlisk.app.data.Prefs.lookSet("uiBg", background); com.majlisk.app.data.Prefs.lookSet("uiFree", free) }

    private val pro get() = com.majlisk.app.data.Session.profile.value?.isPro == true
    /** اللون الحالي: اختيار المشترك، وغيره من مظهر الإعدادات (أبيض أو ليلي ذهبي) */
    val cur: UiColors get() = if (pro) COLORS.getOrElse(color) { COLORS[0] } else if (free == 1) WHITE else if (free == 0 && inTable) FREE_GREEN else COLORS[0]
    val bg: Int get() = if (pro) background.coerceIn(0, BACKGROUNDS.lastIndex) else 0
    /** البطاقات في الخلفية الزجاجية شفافة */
    val glass get() = bg == 3 || cur.glassy
    val card get() = if (glass) Color.White.copy(alpha = 0.08f) else cur.card
    val card2 get() = if (glass) Color.White.copy(alpha = 0.12f) else cur.card2
}

/** خلفية الواجهة الذهبية: التوهّج فوق، والنقشة المختارة (السدو، النجوم، الزجاجي) */
fun Modifier.goldBackdrop(t: UiColors = UiTheme.cur, bg: Int = UiTheme.bg): Modifier = this.drawBehind {
    drawRect(androidx.compose.ui.graphics.Brush.radialGradient(listOf(t.glow, t.deep), androidx.compose.ui.geometry.Offset(size.width * 0.7f, 0f), size.maxDimension * 0.9f))
    when (bg) {
        1 -> {
            // السدو: خطوط مائلة متقاطعة خفيفة بلون مميز
            val step = 22.dp.toPx(); val c = t.light.copy(alpha = 0.07f); val sw = 6.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(c, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x + size.height, size.height), sw)
                drawLine(c, androidx.compose.ui.geometry.Offset(x + size.height, 0f), androidx.compose.ui.geometry.Offset(x, size.height), sw)
                x += step
            }
        }
        2 -> {
            // نجوم ثابتة (نفس الأماكن كل مرة)
            val r = java.util.Random(7)
            repeat(90) {
                val a = 0.25f + r.nextFloat() * 0.6f
                drawCircle(Color.White.copy(alpha = a), (0.6f + r.nextFloat() * 1.3f).dp.toPx(),
                    androidx.compose.ui.geometry.Offset(r.nextFloat() * size.width, r.nextFloat() * size.height))
            }
        }
        3 -> {
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(t.mid.copy(alpha = 0.35f), Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.2f), size.width * 0.6f),
                size.width * 0.6f, androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.2f))
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(t.dark.copy(alpha = 0.45f), Color.Transparent), androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * 0.7f), size.width * 0.7f),
                size.width * 0.7f, androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * 0.7f))
        }
    }
}


/** أسود زجاجي: أيقونات التبويبات تحت تطلع رمادي فاتح. صور الألعاب والكروت تبقى بألوانها */
fun Modifier.glassIcon(): Modifier = if (!UiTheme.cur.glassy) this else this.drawWithContent {
    val paint = androidx.compose.ui.graphics.Paint().apply {
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })
        alpha = 0.85f
    }
    drawIntoCanvas { c ->
        c.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), paint)
        drawContent()
        c.restore()
    }
}
