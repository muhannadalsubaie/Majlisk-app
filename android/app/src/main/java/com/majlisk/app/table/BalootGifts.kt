package com.majlisk.app.table

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.R
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Session
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.GameView
import com.majlisk.app.model.TableView
import com.majlisk.app.data.TableConnection
import com.majlisk.app.ui.Palette

/** هدايا البلوت: الملصقات (على صورة لاعب طول الصكة، بعملتين) والنار (ترمي الورقة بقوة وتهتز الطاولة، بـ٣٠ عملة) */
object Stickers {
    val ids = listOf(
        "donkey", "camel", "cow", "sheep", "goat", "chicken", "turkey", "duck", "owl", "monkey",
        "turtle", "snail", "frog", "penguin", "zebra", "hippo", "bear", "mouse", "fly", "cockroach",
        "clown", "bottle", "sleepy", "whiteflag", "coffee", "teapot", "egg", "tomato", "zero", "trash",
    )
    val names = mapOf(
        "donkey" to "حمار", "camel" to "جمل", "cow" to "بقرة", "sheep" to "خروف", "goat" to "تيس", "chicken" to "دجاجة", "turkey" to "ديك رومي",
        "duck" to "بطة", "owl" to "بومة", "monkey" to "قرد", "turtle" to "سلحفاة", "snail" to "حلزون", "frog" to "ضفدع", "penguin" to "بطريق",
        "zebra" to "حمار وحشي", "hippo" to "فرس النهر", "bear" to "دب", "mouse" to "فأر", "fly" to "ذبانة", "cockroach" to "صرصور",
        "clown" to "مهرج", "bottle" to "رضّاعة", "sleepy" to "نايم", "whiteflag" to "ورقة بيضاء", "coffee" to "قهوة", "teapot" to "بريق شاي",
        "egg" to "بيض فاسد", "tomato" to "طماطم", "zero" to "صفر", "trash" to "قمامة",
    )
    const val PRICE = 2
    const val FIRE_PRICE = 30
    fun res(id: String): Int? = when (id) {
        "donkey" -> R.drawable.stk_donkey; "camel" -> R.drawable.stk_camel; "cow" -> R.drawable.stk_cow; "sheep" -> R.drawable.stk_sheep
        "goat" -> R.drawable.stk_goat; "chicken" -> R.drawable.stk_chicken; "turkey" -> R.drawable.stk_turkey; "duck" -> R.drawable.stk_duck
        "owl" -> R.drawable.stk_owl; "monkey" -> R.drawable.stk_monkey; "turtle" -> R.drawable.stk_turtle; "snail" -> R.drawable.stk_snail
        "frog" -> R.drawable.stk_frog; "penguin" -> R.drawable.stk_penguin; "zebra" -> R.drawable.stk_zebra; "hippo" -> R.drawable.stk_hippo
        "bear" -> R.drawable.stk_bear; "mouse" -> R.drawable.stk_mouse; "fly" -> R.drawable.stk_fly; "cockroach" -> R.drawable.stk_cockroach
        "clown" -> R.drawable.stk_clown; "bottle" -> R.drawable.stk_bottle; "sleepy" -> R.drawable.stk_sleepy; "whiteflag" -> R.drawable.stk_whiteflag
        "coffee" -> R.drawable.stk_coffee; "teapot" -> R.drawable.stk_teapot; "egg" -> R.drawable.stk_egg; "tomato" -> R.drawable.stk_tomato
        "zero" -> R.drawable.stk_zero; "trash" -> R.drawable.stk_trash
        else -> null
    }
}

/** حالة النار (مشتعلة قبل ما تختار الورقة) والاهتزاز */
object BalootFx {
    /** ضغطت النار وما لعبت ورقة للحين */
    var fireArmed by mutableStateOf(false)
    /** يزيد مع كل نار: الطاولة تهتز نص ثانية */
    var shakeNo by mutableIntStateOf(0)
    /** لعبت ورقتك بالنار: أول ورقة لك تطلع على الطاولة صوتها صفقة */
    @Volatile var mineSlam = false
    /** آخر رقم نار سمعناه من الخادم */
    @Volatile var lastSlam: Int? = null
}

/** صورة الملصق داخل دائرة صورة اللاعب */
@Composable
fun StickerCircle(id: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Color.White).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Stickers.res(id)?.let { Image(painterResource(it), null, Modifier.size(size * 0.82f)) }
    }
}

/** نافذة «إرسال هدية»: أسماء اللاعبين الثلاثة (تختار واحد)، والضغط على الملصق يرسله على طول */
@Composable
fun GiftSheet(v: TableView, conn: TableConnection, onClose: () -> Unit) {
    val me = v.mySeat ?: 0
    val others = listOf((me + 1) % 4, (me + 2) % 4, (me + 3) % 4)
    var target by remember { mutableStateOf<Int?>(null) }
    com.majlisk.app.ui.MajliskDialog("إرسال هدية", onClose) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { s ->
                val name = v.seats.getOrNull(s)?.username ?: "مقعد ${s + 1}"
                val on = target == s
                Box(
                    Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) Palette.green700 else Palette.green900)
                        .border(if (on) 2.dp else 1.dp, if (on) Palette.gold else Palette.gold.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .clickable { target = s }
                        .clearAndSetSemantics { contentDescription = tr(name); role = Role.Button; selected = on },
                    contentAlignment = Alignment.Center,
                ) { Text(name, color = Palette.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Stickers.ids.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { id ->
                    val name = Stickers.names[id] ?: id
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Palette.green900)
                            .clickable {
                                val t = target
                                val p = Session.profile.value
                                when {
                                    t == null -> Announcer.announceNow("اختر الاسم أول")
                                    p != null && !p.unlimited && p.coins?.let { it in 0L until Stickers.PRICE.toLong() } == true -> Announcer.announceNow("رصيدك من العملات لا يكفي")
                                    else -> { conn.send(com.majlisk.app.net.jsonOf("type" to "gift", "seat" to t, "id" to id)); onClose() }
                                }
                            }
                            // قارئ الشاشة: الاسم بس مرة وحدة (مو الصورة والكلمة)
                            .clearAndSetSemantics { contentDescription = tr(name); role = Role.Button }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Stickers.res(id)?.let { Image(painterResource(it), null, Modifier.size(38.dp)) }
                        Text(name, color = Palette.textDim, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Text("اختر الاسم، والملصق ينرسل أول ما تضغطه — بعملتين", color = Palette.textDim, fontSize = 12.sp)
    }
}

/** نقاط البلوت فوق بين الأزرار: مربع بإطار ذهبي فيه «لنا» و«لهم» وأرقامها، وتحتها 152 */
@Composable
fun BalootTopScore(v: TableView, g: GameView, modifier: Modifier = Modifier) {
    val me = v.mySeat ?: 0
    val team = me % 2
    val name = { i: Int -> v.seats.getOrNull(i % 4)?.username.orEmpty() }
    val usL = if (v.mySeat == null) "${name(0)} و${name(2)}" else "لنا"
    val themL = if (v.mySeat == null) "${name(1)} و${name(3)}" else "لهم"
    val us = g.scores.getOrElse(team) { 0 }
    val them = g.scores.getOrElse(1 - team) { 0 }
    Column(
        modifier.widthIn(min = 132.dp, max = 200.dp).height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x40000000))
            .border(1.5.dp, Palette.gold.copy(alpha = 0.8f), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
            .clearAndSetSemantics { contentDescription = tr("النقاط: $usL $us، $themL $them. الفوز عند 152") },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScoreCol(usL, us, roundPlus(g, team), Modifier.weight(1f))
            ScoreCol(themL, them, roundPlus(g, 1 - team), Modifier.weight(1f))
        }
        androidx.compose.material3.Text("152", color = Palette.textDim, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ScoreCol(label: String, value: Int, plus: Int?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Palette.textDim, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Box(Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xCC0B0606)), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                androidx.compose.material3.Text("$value", color = Palette.gold, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (plus != null) androidx.compose.material3.Text("\u200E+$plus", color = Color(0xFF80E0A0), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** زر الهدية وزر النار */
@Composable
fun GiftButtons(v: TableView, mySeat: Int, modifier: Modifier = Modifier, onGift: () -> Unit) {
    if (v.kind != "baloot") return
    val armed = BalootFx.fireArmed
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GiftIcon("🎁", false, "هدية", onGift)
            GiftIcon("🔥", armed, if (armed) "النار شغّالة، اضغط لإلغائها" else "النار، ٣٠ عملة") { toggleFire() }
        }
    }
}

@Composable
private fun GiftIcon(emoji: String, on: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp, 30.dp).clip(RoundedCornerShape(9.dp))
            .background(if (on) Color(0xFFF2731A) else Palette.green700)
            .border(if (on) 2.dp else 1.dp, if (on) Color(0xFFFFA500) else Palette.gold.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = tr(label); role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Text(emoji, fontSize = 16.sp) }
}

/** النار: تشتعل (تختار بعدها الورقة) أو تنطفي قبل ما تلعب بدون ما ينخصم شي */
private fun toggleFire() {
    if (BalootFx.fireArmed) { BalootFx.fireArmed = false; Announcer.announceNow("انشالت النار"); return }
    val p = Session.profile.value
    if (p != null && !p.unlimited && p.coins?.let { it in 0L until Stickers.FIRE_PRICE.toLong() } == true) {
        Announcer.announceNow("رصيدك من العملات لا يكفي"); com.majlisk.app.data.Sounds.illegal(); return
    }
    BalootFx.fireArmed = true
    Announcer.announceNow("النار شغّالة، اختر الورقة اللي ترميها")
}
