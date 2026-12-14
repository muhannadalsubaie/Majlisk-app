package com.majlisk.app.bowling

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.TableConnection
import com.majlisk.app.i18n.Text
import com.majlisk.app.model.TableView
import com.majlisk.app.table.SeatsLobby
import com.majlisk.app.ui.ItemRow
import com.majlisk.app.ui.Palette
import org.json.JSONObject

/** شاشة المباراة: مفتوحة الحين؟ وطلب مغادرة الطاولة (الخروج من المباراة الشغالة = مغادرة الطاولة، نفس باقي الألعاب) */
object BowlingNav {
    @Volatile var open = false
    /** اتصال الطاولة اللي تحت المباراة: قائمة الطاولة (الرجوع) تنفتح من داخل المباراة نفسها */
    @Volatile var conn: TableConnection? = null
    @Volatile var uid = ""
    val leaveTable = androidx.compose.runtime.mutableStateOf(false)
}

/** يفتح شاشة المباراة ثلاثية الأبعاد (الطاولة تبقى متصلة تحتها: نفس التطبيق) */
fun openBowlingMatch(ctx: Context, tableId: String, room: String, uid: String) {
    BowlingNav.open = true
    ctx.startActivity(Intent(ctx, BowlingActivity::class.java).putExtra("table", tableId).putExtra("room", room).putExtra("uid", uid))
}

/**
 * طاولة البولينج (الخادم التجريبي): نفس صفحة المقاعد حقت باقي الألعاب بالضبط (نفس التصميم)،
 * ولما تبدأ المباراة تنفتح لكل من في الطاولة
 */
@Composable
fun BowlingTablePanel(v: TableView, uid: String, conn: TableConnection, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val b = v.bowling
    val live = b != null && !b.over && b.room.isNotEmpty()
    // كورتك (من «المظهر»): تنرسل للطاولة وتطلع للاعبين في المباراة
    LaunchedEffect(v.id) {
        conn.send(JSONObject().put("type", "bowlingBall").put("ball", BowlingLooks.ball(ctx)))
    }
    // بدأت المباراة: تنفتح على طول لكل من في الطاولة
    DisposableEffect(conn) {
        BowlingNav.conn = conn; BowlingNav.uid = uid
        onDispose {
            if (BowlingNav.conn === conn) BowlingNav.conn = null
            // طلعت من طاولة البولينج: نرجّع ذاكرة الصالة الجاهزة
            BowlingPreload.release()
        }
    }
    // صالتك (ثيمك من الإعدادات) وكور اللاعبين تتجهز وتبقى جاهزة وأنت في الطاولة، فالمباراة تفتح على طول
    LaunchedEffect(v.id, live, v.bowlingBalls) {
        if (!live) BowlingPreload.ensure(ctx, v.bowlingBalls)
    }
    LaunchedEffect(b?.room, live) {
        if (live && !BowlingNav.open) openBowlingMatch(ctx, v.id, b!!.room, uid)
    }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // المباراة تنفتح لحالها لكل من في الطاولة (ما فيه زر رجوع للمباراة، نفس باقي الألعاب)
        if (live) Text("جاري فتح المباراة…", color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        // النتيجة (المباراة الشغالة أو اللي خلصت)
        if (b != null && b.totals.isNotEmpty()) {
            Text(if (b.over) "نتيجة المباراة ${b.no}" else "النتيجة الحين", color = Palette.goldSoft)
            b.names.indices.sortedByDescending { b.totals.getOrElse(it) { 0 } }.forEachIndexed { i, k ->
                ItemRow(Modifier.semantics(mergeDescendants = true) { }) {
                    Text("${i + 1}. ${b.names[k]}", color = Palette.text, modifier = Modifier.weight(1f))
                    Text("${b.totals.getOrElse(k) { 0 }}", color = Palette.gold, fontWeight = FontWeight.Bold)
                }
            }
        }
        // المقاعد والدعوات والروبوت وزر البداية: نفس صفحة المقاعد حقت كل الألعاب
        if (!live) SeatsLobby(v, uid, conn)
        else Text("المشاهدون: " + (if (v.spectators.isEmpty()) "لا أحد" else v.spectators.joinToString("، ") { it.username }), color = Palette.textDim, fontSize = 14.sp)
    }
}
