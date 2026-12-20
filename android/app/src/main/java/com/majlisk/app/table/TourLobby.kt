package com.majlisk.app.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.TableConnection
import com.majlisk.app.i18n.Text
import com.majlisk.app.i18n.tr
import com.majlisk.app.model.TableView
import com.majlisk.app.ui.Avatar
import com.majlisk.app.ui.Body
import com.majlisk.app.ui.Note
import com.majlisk.app.ui.Palette
import com.majlisk.app.ui.PrimaryButton
import com.majlisk.app.ui.SecondaryButton
import kotlinx.coroutines.delay

/** «ساعة و٢٠ د» */
private fun hm(ms: Long): String {
    val m = (ms.coerceAtLeast(0) + 59_999) / 60_000
    return if (m >= 60) "${m / 60} س${if (m % 60 > 0) " و${m % 60} د" else ""}" else "$m د"
}

/** «٣ د ١٠ ث» */
private fun mmss(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    return if (s >= 60) "${s / 60} د ${s % 60} ث" else "$s ث"
}

/**
 * طاولة مباراة البطولة قبل البداية: الطرفين بصورهم، ومين جاهز، والعد التنازلي.
 * لما يضغط الأربعة «جاهز» تبدأ على طول، واللي ما جهز خلال ٥ دقايق من الموعد ينحسب غايب
 */
@Composable
fun TourLobby(v: TableView, uid: String, conn: TableConnection) {
    val t = v.tour ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🏆 ${t.name}", color = Palette.gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(t.label + if (t.bestOf == 3) " · أفضل ٢ من ٣ (${t.wins.getOrElse(0) { 0 }} - ${t.wins.getOrElse(1) { 0 }})" else "",
            color = Palette.textDim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Side(t, 0, v, Modifier.weight(1f))
            Text("ضد", color = Palette.gold, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
            Side(t, 1, v, Modifier.weight(1f))
        }
        val nextAt = t.nextAt
        // الفورية: نغمة مع بداية العد
        LaunchedEffect(t.instant, nextAt) { if (t.instant && nextAt != null && !t.done) com.majlisk.app.data.Sounds.notifyTone() }
        val waiting = t.early && t.wins.sum() == 0 && !t.done
        when {
            t.cancelled -> Body("المنظّم لغى البطولة.")
            t.done -> Body("خلصت المباراة.")
            waiting -> Body("موعد مباراتكم ${com.majlisk.app.data.Tours.whenText(t.at)} (بعد ${hm(t.at - now)}). تبون تبدون الحين؟ إذا ضغطتوا «جاهز» كلكم تبدأ على طول، وإذا أحد قال «لا» ترجع لموعدها.")
            nextAt != null && t.instant && t.wins.sum() == 0 -> Text("تبدأ بعد ${mmss(nextAt - now)}", color = Palette.gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            nextAt != null -> Body("المباراة الجاية تبدأ بعد ${mmss(nextAt - now)}")
            now < t.at -> Note("الموعد بعد ${mmss(t.at - now)}. لما يجهز الكل تبدأ على طول.")
            else -> Note("اللي ما يجهز خلال ${mmss(t.deadline - now)} ينحسب غايب.")
        }
        if (t.player && !t.done && nextAt == null) {
            val ready = uid in t.ready
            if (ready) SecondaryButton("✓ جاهز (إلغاء)", { conn.send("tourReady", "on" to false) }, fill = true, description = "أنت جاهز، اضغط لإلغاء الجاهزية")
            else PrimaryButton(if (waiting) "جاهز، نبدأ الحين" else "جاهز", { conn.send("tourReady", "on" to true) })
            if (waiting) {
                if (uid in t.no) Note("قلت «لا»: تنتظر الباقين يردون.")
                else SecondaryButton("لا، في الموعد", { conn.send("tourReady", "on" to false, "no" to true) }, fill = true)
            }
        }
        if (!t.player) Note("أنت تتفرج. اللاعبين ما يشوفون إلا عدد المتفرجين، وما يسمعون صوت المتفرجين.")
        Note("👁 المتفرجين: ${t.watchers}. " + when {
            t.voice && t.chat -> "اللاعبين يتكلمون ويكتبون بينهم، والمتفرجين يسمعونهم ويقرون."
            t.voice -> "اللاعبين يتكلمون بينهم، والمتفرجين يسمعونهم. ما فيه كتابة."
            t.chat -> "اللاعبين يكتبون بينهم، والمتفرجين يقرون. ما فيه صوت للاعبين."
            else -> "المنظّم قفل الصوت والكتابة للاعبين."
        })
    }
}

@Composable
private fun Side(t: com.majlisk.app.model.TourInfo, side: Int, v: TableView, modifier: Modifier) {
    val seats = t.sideOf.indices.filter { t.sideOf[it] == side }
    val spoken = t.sides.getOrElse(side) { "" } + "، " + seats.joinToString("، ") { s ->
        val u = t.seats.getOrElse(s) { "" }
        "${v.seats.getOrNull(s)?.username.orEmpty()}${if (t.instant) "" else if (u in t.ready) " جاهز" else " ما جهز"}"
    }
    Column(
        modifier.background(Color(0xFF12392C), RoundedCornerShape(14.dp)).border(1.dp, Palette.gold.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(8.dp)
            .clearAndSetSemantics { contentDescription = tr(spoken) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        seats.forEach { s ->
            val u = t.seats.getOrElse(s) { "" }
            val name = v.seats.getOrNull(s)?.username.orEmpty()
            Avatar(u, name, 44.dp)
            Text(name, color = Palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (!t.instant) Text(if (u in t.ready) "✓ جاهز" else "ما جهز", color = if (u in t.ready) Color(0xFF2FA84F) else Palette.textDim, fontSize = 12.sp)
        }
    }
}
