package com.majlisk.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** خيار شكل: اسم يُقرأ، وألوانه */
data class LookOption(val name: String, val colors: List<Color>)

/**
 * تخصيص الشكل (الباقة الاحترافية): يتحفظ في الجوال، ويطلع للمشترك بس — غيره يشوف الشكل العادي (الخيار الأول).
 * كل لعبة تقرأ ألوانها من هنا.
 */
object Look {
    // ألوان المفرش: [وسط، منتصف، حافة]
    val FELTS = listOf(
        LookOption("أخضر زمردي", listOf(Color(0xFF1E6B4A), Color(0xFF145036), Color(0xFF0B241B))),
        LookOption("أزرق ليلي", listOf(Color(0xFF3A68AC), Color(0xFF1F3B66), Color(0xFF0E1C33))),
        LookOption("عنابي", listOf(Color(0xFFA52A3A), Color(0xFF6A1420), Color(0xFF3A0C13))),
        LookOption("بنفسجي", listOf(Color(0xFF7A4FB0), Color(0xFF4A2D70), Color(0xFF2A1746))),
        LookOption("رمادي فحمي", listOf(Color(0xFF4A525C), Color(0xFF2B3036), Color(0xFF15181C))),
        LookOption("رملي", listOf(Color(0xFFD9C08A), Color(0xFFB09460), Color(0xFF8A6F3A))),
        // فاتحة (تمشي مع الثيمات الفاتحة)
        LookOption("لؤلؤي", listOf(Color(0xFFD6EEDD), Color(0xFFA9D3B6), Color(0xFF7FB394))),
        LookOption("سماوي", listOf(Color(0xFFD6EAF8), Color(0xFFA9CDEB), Color(0xFF7EAED8))),
        LookOption("وردي رملي", listOf(Color(0xFFF6E6CF), Color(0xFFE3C9A2), Color(0xFFC9A97C))),
        // مع مظهر التطبيق: الأبيض والليلي الذهبي
        LookOption("أبيض", listOf(Color(0xFFFFFFFF), Color(0xFFEEF0F3), Color(0xFFC9CED6))),
        LookOption("كحلي", listOf(Color(0xFF3E5873), Color(0xFF2E4256), Color(0xFF18232E))),
    )
    /** خلفية شاشة الطاولة (لكل لعبة لحالها، مستقلة عن لون الطاولة): [وسط، أطراف]. الأول = خلفية التطبيق نفسها */
    val BGS = listOf(
        LookOption("خلفية التطبيق", emptyList()),
        LookOption("أسود", listOf(Color(0xFF1A1A1C), Color(0xFF000000))),
        LookOption("ليلي", listOf(Color(0xFF1E2C38), Color(0xFF0A1016))),
        LookOption("كحلي", listOf(Color(0xFF1C2A4A), Color(0xFF070C18))),
        LookOption("بني", listOf(Color(0xFF33261A), Color(0xFF110B06))),
        LookOption("زيتي", listOf(Color(0xFF223326), Color(0xFF0A120C))),
        LookOption("عنابي", listOf(Color(0xFF361820), Color(0xFF120609))),
    )
    /** الألعاب اللي لها خلفية تتغير */
    val BG_GAMES = listOf("baloot", "domino", "jackaroo", "ludo", "tarneeb", "trix", "konkan", "shayeb", "lono", "n99", "farkle", "scopa", "pool")
    /** الطاولة المجسّمة للألعاب الجديدة (٩٩ وسكوبا وفاركل): شكلها */
    val WIDE_LOOK = listOf("n99", "scopa", "farkle")
    val WIDE_SHAPES = listOf("بيضاوية", "مستديرة", "ثمانية", "مربعة")
    /** شكل طاولة البلوت */
    val SHAPES = listOf("دائرية", "مستطيلة", "ثمانية", "مربعة")
    /** حافة الطاولة: [فاتح، وسط، غامق] */
    val RIMS = listOf(
        LookOption("خشب", listOf(Color(0xFF8A5A2B), Color(0xFF5C3A1A), Color(0xFF3B2410))),
        LookOption("ذهب", listOf(Color(0xFFF1DDA0), Color(0xFFD9B45A), Color(0xFF8A6A22))),
        LookOption("رخام", listOf(Color(0xFFF2F0EA), Color(0xFFC8C4BA), Color(0xFF8E8A80))),
        LookOption("أسود", listOf(Color(0xFF3A3F46), Color(0xFF22262B), Color(0xFF0B0F14))),
        LookOption("خشب فاتح", listOf(Color(0xFFEAD3A8), Color(0xFFC9A26A), Color(0xFF9C7440))),
        LookOption("سماوي", listOf(Color(0xFFFFFFFF), Color(0xFFC9D3DD), Color(0xFF94A3B4))),
        LookOption("وردي ذهبي", listOf(Color(0xFFF2C9B8), Color(0xFFD59C88), Color(0xFFA86E5C))),
    )
    /** إطار الورق: لون حافة الورقة */
    val CARD_EDGES = listOf(
        LookOption("كلاسيكي", listOf(Color(0xFFCFC9B8))),
        LookOption("ذهبي", listOf(Color(0xFFD9B45A))),
        LookOption("عنابي", listOf(Color(0xFF7A1F2B))),
        LookOption("أزرق", listOf(Color(0xFF2B4C7E))),
    )
    /** وجه الورق (البلوت) */
    val FACES = listOf("كلاسيكي", "خط كبير", "ذهبي", "ليلي")
    /** أحجار الدومينو: [الوجه، النقاط، الحافة] */
    val TILES = listOf(
        LookOption("عادي", listOf(Color(0xFFFAF7EE), Color(0xFF1A1A1A), Color(0xFF9E9886))),
        LookOption("أسود بنقط ذهبية", listOf(Color(0xFF2A2E33), Color(0xFFF1DDA0), Color(0xFF0B0F14))),
        LookOption("ذهبي", listOf(Color(0xFFF1DDA0), Color(0xFF2A1E05), Color(0xFF8A6A22))),
        LookOption("أزرق", listOf(Color(0xFF3A68AC), Color(0xFFFFFFFF), Color(0xFF1B3157))),
    )
    val SIZES = listOf("صغير" to 0.85f, "وسط" to 1f, "كبير" to 1.15f)
    /** لوحة الجاكارو (الألوان بس، والشكل واحد): [اللوحة ٢، الإطار ٢، عمق الخانات ٢، الخطوط والأرقام] */
    val JK_BOARDS = listOf(
        LookOption("خشب", listOf(Color(0xFFEFC987), Color(0xFFD9A55C), Color(0xFF8A5A30), Color(0xFF5A3517), Color(0xFF3F240C), Color(0xFF8A5A28), Color(0xFF5A3517))),
        LookOption("زمردي", listOf(Color(0xFF1F7A57), Color(0xFF0F4A34), Color(0xFF8A5A30), Color(0xFF4A2D13), Color(0xFF03140D), Color(0xFF0D3A28), Color(0xFFF1DDA0))),
        LookOption("ليلي وذهب", listOf(Color(0xFF2A4673), Color(0xFF162A4A), Color(0xFFD9B45A), Color(0xFF8A6A22), Color(0xFF050B16), Color(0xFF132544), Color(0xFFF1DDA0))),
        LookOption("أسود وذهب", listOf(Color(0xFF343438), Color(0xFF1A1A1D), Color(0xFFE4C48F), Color(0xFF8A6232), Color(0xFF000000), Color(0xFF0E0E10), Color(0xFFE4C48F))),
        LookOption("عنابي", listOf(Color(0xFF8A2A38), Color(0xFF4F121C), Color(0xFFD9B45A), Color(0xFF8A6A22), Color(0xFF1E0509), Color(0xFF45101A), Color(0xFFF1DDA0))),
        LookOption("رمادي", listOf(Color(0xFF66707C), Color(0xFF3A414A), Color(0xFF23272C), Color(0xFF0B0F14), Color(0xFF0C0E11), Color(0xFF262B31), Color(0xFFEEF1F5))),
        LookOption("لؤلؤي", listOf(Color(0xFFFBF6EA), Color(0xFFEFE3C8), Color(0xFFD8B98A), Color(0xFFA9824F), Color(0xFFB9A27A), Color(0xFFE2D3B3), Color(0xFF6E5530))),
        LookOption("سماوي", listOf(Color(0xFFF4F9FE), Color(0xFFDDEBF7), Color(0xFFC9D3DD), Color(0xFF94A3B4), Color(0xFF9DB4CC), Color(0xFFD2E2F1), Color(0xFF2A4A70))),
        LookOption("وردي رملي", listOf(Color(0xFFFFF6F1), Color(0xFFF6E0D6), Color(0xFFF2C9B8), Color(0xFFD59C88), Color(0xFFC9A097), Color(0xFFEBD1C6), Color(0xFF7A3E4A))),
    )
    /** نرد اللودو: [الوجه، النقاط] */
    val DICE = listOf(
        LookOption("عادي", listOf(Color.White, Color(0xFF1A1A1A))),
        LookOption("ذهبي", listOf(Color(0xFFF1DDA0), Color(0xFF2A1E05))),
        LookOption("أسود", listOf(Color(0xFF2A2E33), Color(0xFFF1DDA0))),
        LookOption("ياقوتي", listOf(Color(0xFFC8394B), Color.White)),
    )

    private fun saved(key: String) = Prefs.lookGet(key)
    var balootFelt by mutableIntStateOf(saved("balootFelt"))
    /** شكل طاولة البلوت: المستطيلة الأساسية للكل. اللي اختار شكل ثاني قبل (غير الدائرية القديمة) يبقى على اختياره */
    var balootShape by mutableIntStateOf(
        if (Prefs.lookHas("balootShapeV2")) saved("balootShape")
        else (saved("balootShape").takeIf { it != 0 } ?: 1).also { Prefs.lookSet("balootShape", it); Prefs.lookSet("balootShapeV2", 1) }
    )
    var balootRim by mutableIntStateOf(saved("balootRim"))
    /** شكل أوراقك في البلوت: 0 صف واحد، 1 صفين (أربع قدام وأربع وراها طالع نصها، والأوراق أكبر). للمشتركين مثل باقي المظهر */
    var balootRows by mutableIntStateOf(saved("balootRows"))
    val HAND_ROWS = listOf("صف واحد", "صفين")
    var cardEdge by mutableIntStateOf(saved("cardEdge"))
    var cardFace by mutableIntStateOf(saved("cardFace"))
    var dominoFelt by mutableIntStateOf(saved("dominoFelt"))
    var dominoRim by mutableIntStateOf(saved("dominoRim"))
    var dominoTile by mutableIntStateOf(saved("dominoTile"))
    var dominoSize by mutableIntStateOf(saved("dominoSize").let { if (it == 0 && !Prefs.lookHas("dominoSize")) 1 else it })
    var jkBoard by mutableIntStateOf(saved("jkBoard"))
    var ludoDice by mutableIntStateOf(saved("ludoDice"))
    /** نرد فاركل (نفس ألوان نرد اللودو، واختياره لحاله) */
    var farkleDice by mutableIntStateOf(saved("farkleDice"))
    /** البلياردو: لون الطاولة، ولون العصا، وشكلها */
    var poolTableI by mutableIntStateOf(saved("poolTable"))
    var poolCueI by mutableIntStateOf(saved("poolCue"))
    var poolShapeI by mutableIntStateOf(saved("poolCueShape"))
    /** شكل طاولة التريكس (زواياها وإطارها بس، والمقاس نفسه): دائرية، ناعمة، مثمّنة، حادة */
    var trixShape by mutableIntStateOf(saved("trixShape"))
    val TRIX_SHAPES = listOf("دائرية", "ناعمة", "مثمّنة", "حادة")
    /** ألعاب الورق الأربع (طرنيب، تريكس، كنكان، شايب): لون طاولة كل لعبة وحافتها */
    val CARD_GAMES = listOf("tarneeb", "trix", "konkan", "shayeb", "lono", "n99", "farkle", "scopa")
    /** الألعاب اللي لها وجه ورق وإطار لحالها */
    val FACE_GAMES = CARD_GAMES + "jackaroo"
    val gameFelt = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { CARD_GAMES.forEach { put(it, saved("${it}Felt")) } }
    val gameRim = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { CARD_GAMES.forEach { put(it, saved("${it}Rim")) } }
    /** وجه الورق وإطاره لكل لعبة ورق لحالها (البلوت: cardFace/cardEdge). أول مرة: نفس اختيار البلوت */
    val gameFace = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { FACE_GAMES.forEach { put(it, if (Prefs.lookHas("${it}Face")) saved("${it}Face") else saved("cardFace")) } }
    val gameEdge = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { FACE_GAMES.forEach { put(it, if (Prefs.lookHas("${it}Edge")) saved("${it}Edge") else saved("cardEdge")) } }
    val gameBg = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { BG_GAMES.forEach { put(it, saved("${it}Bg")) } }
    val gameShape = androidx.compose.runtime.mutableStateMapOf<String, Int>().apply { WIDE_LOOK.forEach { put(it, saved("${it}Shape")) } }
    /** اللعبة اللي على الطاولة الحين (الطاولة تحدده): ورقها يتبع اختيارها */
    var current = "baloot"
    fun faceOf(game: String) = if (game == "baloot") cardFace else gameFace[game] ?: cardFace
    fun edgeOf(game: String) = if (game == "baloot") cardEdge else gameEdge[game] ?: cardEdge
    fun setFace(game: String, i: Int) { if (game == "baloot") cardFace = i else gameFace[game] = i }
    fun setEdge(game: String, i: Int) { if (game == "baloot") cardEdge = i else gameEdge[game] = i }

    fun save() {
        mapOf("balootFelt" to balootFelt, "balootShape" to balootShape, "balootRim" to balootRim, "balootRows" to balootRows, "cardEdge" to cardEdge, "cardFace" to cardFace,
            "dominoFelt" to dominoFelt, "dominoRim" to dominoRim, "dominoTile" to dominoTile, "dominoSize" to dominoSize,
            "jkBoard" to jkBoard, "ludoDice" to ludoDice, "farkleDice" to farkleDice, "trixShape" to trixShape,
            "poolTable" to poolTableI, "poolCue" to poolCueI, "poolCueShape" to poolShapeI).forEach { (k, v) -> Prefs.lookSet(k, v) }
        BG_GAMES.forEach { g -> Prefs.lookSet("${g}Bg", gameBg[g] ?: 0) }
        WIDE_LOOK.forEach { g -> Prefs.lookSet("${g}Shape", gameShape[g] ?: 0) }
        CARD_GAMES.forEach { g -> Prefs.lookSet("${g}Felt", gameFelt[g] ?: 0); Prefs.lookSet("${g}Rim", gameRim[g] ?: 0)
        }
        FACE_GAMES.forEach { g -> Prefs.lookSet("${g}Face", faceOf(g)); Prefs.lookSet("${g}Edge", edgeOf(g)) }
    }

    /** المشترك يشوف اختياره، وغيره الشكل العادي */
    val pro get() = Session.profile.value?.isPro == true
    private fun <T> pick(list: List<T>, i: Int): T = if (pro) list.getOrElse(i) { list[0] } else list[freeIdx(list)]
    /** غير المشترك: طاولات متوافقة مع مظهر التطبيق (أبيض: طاولة فاتحة، ليلي ذهبي: كحلي وذهب) */
    private fun freeIdx(list: List<*>): Int {
        val f = com.majlisk.app.ui.UiTheme.free
        if (f == 0) return 0
        val name = when {
            list === FELTS -> if (f == 1) "أبيض" else "كحلي"
            list === RIMS -> "ذهب"
            list === JK_BOARDS -> if (f == 1) "لؤلؤي" else "ليلي وذهب"
            else -> return 0
        }
        return list.indexOfFirst { (it as LookOption).name == name }.coerceAtLeast(0)
    }

    val felt get() = pick(FELTS, balootFelt).colors
    val shape get() = if (pro) balootShape else 1
    val rim get() = pick(RIMS, balootRim).colors
    val edge get() = pick(CARD_EDGES, edgeOf(current)).colors[0]
    val face get() = if (pro) faceOf(current).coerceIn(0, FACES.lastIndex) else 0
    val dFelt get() = pick(FELTS, dominoFelt).colors
    val dRim get() = pick(RIMS, dominoRim).colors
    val tile get() = pick(TILES, dominoTile).colors
    val tileScale get() = if (pro) SIZES.getOrElse(dominoSize) { SIZES[1] }.second else 1f
    val jk get() = pick(JK_BOARDS, jkBoard).colors
    val dice get() = pick(DICE, ludoDice).colors
    val poolTable get() = if (pro) poolTableI.coerceIn(com.majlisk.app.table.PoolArt.TABLES.indices) else 0
    val poolCue get() = if (pro) poolCueI.coerceIn(com.majlisk.app.table.PoolArt.CUES.indices) else 0
    val poolCueShape get() = if (pro) poolShapeI.coerceIn(com.majlisk.app.table.PoolArt.SHAPES.indices) else 0
    val fDice get() = pick(DICE, farkleDice).colors
    /** طاولة لعبة ورق: لونها (وسطها) وحافتها */
    fun cardsFelt(game: String) = pick(FELTS, gameFelt[game] ?: 0).colors[1]
    fun cardsRim(game: String) = pick(RIMS, gameRim[game] ?: 0).colors[1]
    /**
     * شكل طاولة التريكس: يتغير شكل الزوايا بس، والمقاس والمسافات داخلها نفسها (الأوراق ما تتغطى ولا تنقص).
     * oval: طاولة عقود الأكلات (الأصلية بحواف دائرية كبيرة)، وإلا لوحة صفوف التركس. any: للمعاينة (حتى لغير المشترك)
     */
    fun trixShapeOf(oval: Boolean, any: Boolean = false): Shape = when (if (any || pro) trixShape else 0) {
        1 -> RoundedCornerShape(12.dp)
        2 -> CutCornerShape(10.dp)
        3 -> RoundedCornerShape(4.dp)
        else -> RoundedCornerShape(if (oval) 70.dp else 22.dp)
    }
    /** خلفية شاشة الطاولة: null = خلفية التطبيق. any: للمعاينة */
    fun bgColors(game: String, any: Boolean = false): List<Color>? =
        (if (any) BGS.getOrElse(gameBg[game] ?: 0) { BGS[0] } else pick(BGS, gameBg[game] ?: 0)).colors.takeIf { it.isNotEmpty() }
    /** ألوان طاولة لعبة ورق كاملة (المفرش والحافة): للطاولة المجسّمة */
    fun feltColors(game: String, any: Boolean = false) = (if (any) FELTS.getOrElse(gameFelt[game] ?: 0) { FELTS[0] } else pick(FELTS, gameFelt[game] ?: 0)).colors
    fun rimColors(game: String, any: Boolean = false) = (if (any) RIMS.getOrElse(gameRim[game] ?: 0) { RIMS[0] } else pick(RIMS, gameRim[game] ?: 0)).colors
    /** شكل الطاولة المجسّمة (٩٩ وسكوبا وفاركل). الزوايا بنسبة من العرض، فتبان بيضاوية في الطاولة الطويلة */
    fun wideShape(game: String, any: Boolean = false): Shape = when (if (any || pro) gameShape[game] ?: 0 else 0) {
        1 -> RoundedCornerShape(16)
        2 -> CutCornerShape(14)
        3 -> RoundedCornerShape(4)
        else -> RoundedCornerShape(42)
    }
    /** للمعاينة في «تخصيص الشكل»: اختيارك حتى لو ما أنت مشترك */
    fun cardsFeltAny(game: String) = FELTS.getOrElse(gameFelt[game] ?: 0) { FELTS[0] }.colors[1]
    fun cardsRimAny(game: String) = RIMS.getOrElse(gameRim[game] ?: 0) { RIMS[0] }.colors[1]
}
