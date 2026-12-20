package com.majlisk.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Tours
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.majlisk.app.model.objects
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.majlisk.app.i18n.Text

/** البطولة الفورية باختيار الشركاء: نافذة اختيار الشريك، ونافذة طلب الشراكة (فوق أي شاشة) */
@Composable
fun TourPickOverlay() {
    val pick by Tours.pickFor.collectAsState()
    val req by Tours.partnerReq.collectAsState()
    pick?.let { (id, list) -> PickPartnerDialog(id, list) { Tours.pickFor.value = null } }
    req?.let { r -> PartnerRequestDialog(r) { Tours.partnerReq.value = null } }
}

/** «عندي شريك» يطلع المدعوين، و«ما عندي شريك» يدخلك غرفة الانتظار */
@Composable
private fun PickPartnerDialog(id: String, startList: Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var list by remember(id) { mutableStateOf(startList) }
    var t by remember(id) { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    val bump by Tours.bump.collectAsState()
    LaunchedEffect(id, bump) { runCatching { Tours.get(id) }.onSuccess { t = it } }
    val goRoom = { onClose(); t?.optString("waitRoom")?.takeIf { it.isNotEmpty() && it != "null" }?.let { Tours.room.value = it } }
    MajliskDialog("اختر شريكك", onClose) {
        val v = t
        if (!list) {
            Row(Modifier.fillMaxWidth().widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("عندي شريك", { list = true }, Modifier.weight(1f))
                SecondaryButton("ما عندي شريك", { goRoom() }, Modifier.weight(1f))
            }
            return@MajliskDialog
        }
        if (v == null) { Note("جارٍ التحميل…"); return@MajliskDialog }
        val me = v.optJSONArray("players").objects().firstOrNull { it.optBoolean("me") }?.optString("uid") ?: ""
        val pk = v.optJSONObject("pick")
        if (pk == null || !pk.optBoolean("open")) { Body("انتهى وقت اختيار الشركاء."); SecondaryButton("غرفة الانتظار", { goRoom() }, fill = true); return@MajliskDialog }
        val inTeam = pk.optJSONArray("teams").objects().flatMap { strs(it.optJSONArray("uids")) }.toSet()
        val refused = strs(pk.optJSONArray("refusedMe")).toSet()
        val out = v.optJSONObject("partnerOut")
        if (me in inTeam) { Body("عندك شريك."); SecondaryButton("غرفة الانتظار", { goRoom() }, fill = true); return@MajliskDialog }
        if (out != null) {
            Body("أرسلت طلب لـ${out.optString("name")}، ننتظر رده.")
            SecondaryButton("إلغاء الطلب", { busy = true; scope.launch { runCatching { Tours.act("pick-cancel", id) }; busy = false } }, fill = true, enabled = !busy)
            PrimaryButton("غرفة الانتظار", { goRoom() })
            return@MajliskDialog
        }
        val people = v.optJSONArray("players").objects().filter { val u = it.optString("uid"); u != me && it.optString("st") != "d" && u !in inTeam && u !in refused }
        if (people.isEmpty()) Body("ما فيه أحد متاح الحين.")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            people.forEach { p ->
                val st = if (p.optString("st") == "p") "ما رد على الدعوة" else ""
                PickLine(p.optString("uid"), p.optString("name"), st, "اختيار", !busy) {
                    busy = true
                    scope.launch {
                        runCatching { Tours.act("pick", id, "to" to p.optString("uid")) }
                            .onSuccess { Announcer.announce(if (it.optBoolean("team")) "صرتوا فريق" else "وصل الطلب لـ${p.optString("name")}"); goRoom() }
                            .onFailure { Announcer.announce(Tours.error(it)) }
                        busy = false
                    }
                }
            }
        }
        SecondaryButton("ما عندي شريك", { goRoom() }, fill = true)
    }
}

/** طلب شراكة وصلك: الموافقة تدخلك البطولة وغرفة الانتظار */
@Composable
private fun PartnerRequestDialog(r: Tours.PartnerReq, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    MajliskDialog("🤝 طلب شراكة", onClose) {
        Body(r.text)
        Row(Modifier.fillMaxWidth().widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("موافق", {
                onClose()
                scope.launch {
                    runCatching { Tours.act("pick-answer", r.tourId, "from" to r.from, "ok" to true) }
                        .onSuccess { Announcer.announceNow("صرتوا فريق"); it.optString("wait").takeIf { w -> w.isNotEmpty() }?.let { w -> Tours.room.value = w } }
                        .onFailure { Announcer.announceNow(Tours.error(it)) }
                }
            }, Modifier.weight(1f))
            SecondaryButton("رفض", {
                onClose()
                scope.launch { runCatching { Tours.act("pick-answer", r.tourId, "from" to r.from, "ok" to false) }.onFailure { Announcer.announceNow(Tours.error(it)) } }
            }, Modifier.weight(1f))
        }
    }
}

private fun strs(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

/** سطر لاعب: صورته واسمه وتحته حالته، وزر على الطرف (أو زرين) */
@Composable
internal fun PickLine(uid: String, name: String, sub: String, button: String?, enabled: Boolean = true, second: Pair<String, () -> Unit>? = null, mic: String = "", onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(UiTheme.card, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(uid, name, 34.dp)
        Column(Modifier.weight(1f)) {
            Text(name + mic, color = Palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, color = Palette.textDim, fontSize = 12.sp)
        }
        if (button != null) SecondaryButton(button, onClick, enabled = enabled)
        second?.let { (label, act) -> SecondaryButton(label, act, enabled = enabled) }
    }
}
