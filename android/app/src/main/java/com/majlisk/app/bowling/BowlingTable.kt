package com.majlisk.app.bowling

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.Social
import com.majlisk.app.data.TableConnection
import com.majlisk.app.model.TableView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private val Gold = Color(0xFFFFC766)
private val GoldDeep = Color(0xFFC9A227)
private val Ink = Color(0xFF0E0B09)
private val CardBg = Color(0xE6151110)
private val Cream = Color(0xFFF4EFE2)
private val Dim = Color(0xFFB9AE98)

/** غرف المباريات اللي انفتحت من هالجهاز (ما تنفتح مرة ثانية لحالها لو طلعت منها للطاولة) */
private val opened = mutableSetOf<String>()

/** يفتح شاشة المباراة ثلاثية الأبعاد (الطاولة تبقى متصلة تحتها: نفس التطبيق) */
fun openBowlingMatch(ctx: Context, tableId: String, room: String, uid: String) {
    opened += room
    ctx.startActivity(Intent(ctx, BowlingActivity::class.java).putExtra("table", tableId).putExtra("room", room).putExtra("uid", uid))
}

/**
 * طاولة البولينج (الخادم التجريبي): نفس نظام الطاولات (المقاعد، الدعوات، المشاهدين، الروبوت، الرقم السري، الصوت)
 * بشكل البولينج الحالي. أول ما يبدأ المالك المباراة تنفتح لكل من في الطاولة.
 */
@Composable
fun BowlingTablePanel(v: TableView, uid: String, conn: TableConnection, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = v.ownerUid == uid
    val b = v.bowling
    val live = b != null && !b.over && b.room.isNotEmpty()
    // كورتك (من «المظهر»): تنرسل للطاولة وتطلع جنب اسمك
    LaunchedEffect(v.id) {
        conn.send(JSONObject().put("type", "bowlingBall").put("ball", BowlingLooks.ball(ctx)))
    }
    // بدأت المباراة: تنفتح على طول (مرة وحدة لكل مباراة)
    LaunchedEffect(b?.room, live) {
        if (live && b!!.room !in opened) openBowlingMatch(ctx, v.id, b.room, uid)
    }
    var seatMenu by remember { mutableStateOf<Int?>(null) }
    var inviteFor by remember { mutableStateOf<Int?>(null) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1B140C), Ink)))
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("بولينج 🎳", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.width(8.dp))
            Text("تجريبي", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Gold).padding(horizontal = 6.dp, vertical = 2.dp))
        }
        if (live) {
            Text("المباراة شغالة", color = Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            BowlingPill(if (v.mySeat != null) "ارجع للمباراة" else "تفرّج على المباراة", Modifier.fillMaxWidth()) { openBowlingMatch(ctx, v.id, b!!.room, uid) }
        }
        // آخر نتيجة (أو نتيجة المباراة الشغالة)
        if (b != null && b.totals.isNotEmpty()) {
            BowlingSection(if (b.over) "نتيجة المباراة ${b.no}" else "النتيجة الحين")
            b.names.indices.sortedByDescending { b.totals.getOrElse(it) { 0 } }.forEachIndexed { i, k ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
                    Text("${i + 1}. ${b.names[k]}", color = Cream, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${b.totals.getOrElse(k) { 0 }}", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        BowlingSection("المقاعد")
        for (seat in 0 until minOf(4, v.seats.size)) {
            val p = v.seats[seat]
            if (p != null) {
                val ball = BowlingLooks.BALLS.firstOrNull { it.id == v.bowlingBalls.getOrNull(seat) }
                val tags = listOfNotNull(
                    if (v.seatUids.getOrNull(seat) == v.ownerUid) "صاحب الطاولة" else null,
                    if (v.mySeat == seat) "أنت" else null,
                    if (p.isBot) "روبوت" else null,
                    if (p.away) "منقطع" else null,
                )
                BowlingSeatRow("المقعد ${seat + 1}: ${p.username}${tags.joinToString("") { "، $it" }}${ball?.let { "، كورته ${it.name}" } ?: ""}" +
                    if (owner && !live) "، انقر مرتين للخيارات" else "",
                    if (owner && !live) ({ seatMenu = seat }) else null) {
                    if (ball != null) Image(painterResource(ball.image), null, Modifier.size(36.dp))
                    else Text(if (p.isBot) "🤖" else "🎳", fontSize = 26.sp, modifier = Modifier.clearAndSetSemantics { })
                    Spacer(Modifier.width(10.dp))
                    Text(p.username, color = if (p.away) Dim else Cream, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = Gold, fontSize = 13.sp)
                }
            } else {
                BowlingSeatRow(
                    if (owner && !live) "المقعد ${seat + 1} فاضي، انقر مرتين لدعوة صديق أو إضافة روبوت" else "المقعد ${seat + 1} فاضي",
                    if (owner && !live) ({ seatMenu = seat }) else null,
                ) {
                    Text("＋", color = Gold, fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics { })
                    Spacer(Modifier.width(10.dp))
                    Text(if (owner && !live) "مقعد فاضي — ادعُ صديق أو روبوت" else "مقعد فاضي", color = Dim, fontSize = 16.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        Text("المتفرجين: " + (if (v.spectators.isEmpty()) "لا أحد" else v.spectators.joinToString("، ") { it.username }), color = Dim, fontSize = 14.sp)
        if (owner) BowlingPill("ادعُ صديق يتفرج", Modifier.fillMaxWidth()) { inviteFor = -1 }
        if (!live) {
            val seated = v.seats.take(4).count { it != null }
            when {
                owner && seated >= 2 -> {
                    Text("القاعة: ${BowlingLooks.HALLS.firstOrNull { it.id == BowlingLooks.hall(ctx) }?.name ?: ""} (من «المظهر»)", color = Dim, fontSize = 13.sp)
                    BowlingPill("ابدأ المباراة", Modifier.fillMaxWidth()) {
                        conn.send(JSONObject().put("type", "start").put("theme", BowlingLooks.hall(ctx)))
                    }
                }
                owner -> Text("لازم لاعبين على الأقل (صديق أو روبوت) عشان تبدأ.", color = Dim, fontSize = 14.sp)
                else -> Text("انتظر صاحب الطاولة يبدأ المباراة.", color = Dim, fontSize = 14.sp)
            }
        }
    }
    seatMenu?.let { seat ->
        val p = v.seats.getOrNull(seat)
        com.majlisk.app.ui.MajliskDialog("المقعد ${seat + 1}", { seatMenu = null }, onBack = { seatMenu = null }) {
            if (p == null) {
                com.majlisk.app.ui.PrimaryButton("ادعُ صديق", { seatMenu = null; inviteFor = seat })
                com.majlisk.app.ui.SecondaryButton("أضف روبوت", { seatMenu = null; conn.send(JSONObject().put("type", "addBot").put("seat", seat)) }, fill = true)
            } else if (v.seatUids.getOrNull(seat) != uid) {
                com.majlisk.app.ui.SecondaryButton(if (p.isBot) "شيل الروبوت" else "خلّه يتفرج", {
                    seatMenu = null; conn.send(JSONObject().put("type", "vacate").put("seat", seat))
                }, fill = true)
            } else com.majlisk.app.ui.Body("هذا مقعدك.")
        }
    }
    inviteFor?.let { seat -> BowlingInviteDialog(v.id, seat) { inviteFor = null } }
}

/** أصدقاؤك (المتصلين أول): دعوة للطاولة في مقعد (يلعب) أو تتفرج (seat = -1)، بنفس شكل دعوات البولينج */
@Composable
private fun BowlingInviteDialog(tableId: String, seat: Int, onClose: () -> Unit) {
    var friends by remember { mutableStateOf<List<com.majlisk.app.data.Friend>?>(null) }
    var busy by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            friends = runCatching { Social.listFriends().friends.sortedByDescending { it.online } }.getOrDefault(friends ?: emptyList())
            delay(10_000)
        }
    }
    com.majlisk.app.ui.MajliskDialog(if (seat < 0) "ادعُ صديق يتفرج" else "ادعُ صديق للمقعد ${seat + 1}", onClose, onBack = onClose) {
        val list = friends
        when {
            list == null -> com.majlisk.app.ui.Body("جاري التحميل…")
            list.isEmpty() -> com.majlisk.app.ui.Body("ما عندك أصدقاء في الخادم التجريبي. أضفهم من شاشة الأصدقاء.")
        }
        msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 14.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        list?.forEach { f ->
            com.majlisk.app.ui.ItemRow {
                Text("${f.username}، ${if (f.online) "متصل" else "غير متصل"}", color = com.majlisk.app.ui.Palette.text, modifier = Modifier.weight(1f))
                com.majlisk.app.ui.SmallButton("دعوة", {
                    busy = f.uid; msg = null
                    scope.launch {
                        runCatching { Social.inviteFriend(tableId, f.uid, if (seat < 0) null else seat) }
                            .onSuccess {
                                com.majlisk.app.a11y.Announcer.announce("انرسلت الدعوة لـ ${f.username}")
                                onClose()
                            }
                            .onFailure { msg = Social.error(it) }
                        busy = ""
                    }
                }, enabled = busy != f.uid, description = "دعوة ${f.username}" + if (seat < 0) " يتفرج" else " يلعب في المقعد ${seat + 1}")
            }
        }
    }
}

@Composable
private fun BowlingSection(t: String) = Text(t, color = Cream, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })

/** مقعد: سطر واحد يقراه قارئ الشاشة كامل، وينضغط لو له عمل */
@Composable
private fun BowlingSeatRow(spoken: String, onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).background(CardBg)
            .border(1.dp, GoldDeep.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(12.dp)
            .clearAndSetSemantics { contentDescription = spoken; if (onClick != null) role = Role.Button },
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun BowlingPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(50)).background(Brush.verticalGradient(listOf(Color(0xFFFFE2A0), Gold, GoldDeep)))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp)
            .semantics { contentDescription = text })
}
