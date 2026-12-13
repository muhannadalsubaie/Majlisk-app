package com.majlisk.app.bowling

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import com.majlisk.app.data.Server
import com.majlisk.app.net.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue

/** لاعب في غرفة البولينج، ومقعده من الأربعة (slot) */
data class BowlingRoomPlayer(val name: String, val ball: String, val online: Boolean, val slot: Int = 0)

/** دعوة بانتظار الرد: لمقعد (يلعب) أو للتفرج */
data class BowlingSeatInvite(val slot: Int, val name: String, val watch: Boolean)

/** صديق تقدر تدعوه (من الخادم التجريبي) */
data class BowlingFriend(val uid: String, val name: String, val online: Boolean)

/** حالة غرفة الانتظار (قبل ما يبدأ المضيف). players مرتبين بمقاعدهم */
data class BowlingLobby(
    val code: String, val players: List<BowlingRoomPlayer>, val host: Int, val you: Int, val theme: String,
    val invites: List<BowlingSeatInvite> = emptyList(), val watchers: List<String> = emptyList(), val watching: Boolean = false,
)

/** المباراة بدأت: الأسماء والكور بترتيب المقاعد، ومقعدك */
data class BowlingStart(val names: List<String>, val balls: List<String>, val theme: String, val you: Int)

/**
 * غرفة البولينج أونلاين (الخادم التجريبي بس): اتصال WebSocket بغرفة بكود.
 * السيرفر يرتب الأدوار وينقل رسائل الرمية (القوة والاتجاه والإمالة لكل لحظة) لكل اللاعبين بالترتيب،
 * وكل جوال يعيد نفس الرمية بنفس الفيزياء فيطلع نفس الشي عند الكل.
 */
class BowlingOnline(val code: String, private val ball: String, val watch: Boolean = false) {
    val lobby = mutableStateOf<BowlingLobby?>(null)
    val error = mutableStateOf<String?>(null)
    val connected = mutableStateOf(false)
    /** لاعب انقطع/رجع: (اسم، متصل) */
    val notice = mutableStateOf<Pair<String, Long>?>(null)
    var onStart: ((BowlingStart) -> Unit)? = null
    var start: BowlingStart? = null
        private set

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inbox = ConcurrentLinkedQueue<String>()
    private val outbox = ConcurrentLinkedQueue<String>()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var lastSeq = 0L
    @Volatile private var closed = false
    private var retries = 0

    fun connect() {
        if (closed) return
        scope.launch {
            val token = runCatching { Api.token() }.getOrNull()
            if (token == null) { main.post { error.value = "سجّل دخولك أول" }; return@launch }
            if (closed) return@launch  // طلع من الغرفة وإحنا ننتظر التوكن
            val base = Server.stagingAPI.replaceFirst("https://", "wss://")
            val url = "$base/bowling/ws?code=${enc(code)}&token=${enc(token)}"
            val req = Request.Builder().url(url).build()
            val socket = Api.http.newWebSocket(req, listener)
            ws = socket
            if (closed) socket.close(1000, null)
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (closed) { webSocket.close(1000, null); return }
            retries = 0
            webSocket.send(JSONObject().put("t", "hello").put("ball", ball).put("since", lastSeq).put("watch", if (watch) 1 else 0).toString())
            while (true) { val m = outbox.poll() ?: break; webSocket.send(m) }
            main.post { connected.value = true }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (closed) return
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return
            when (o.optString("t")) {
                "lobby" -> {
                    val arr = o.optJSONArray("players")
                    val players = (0 until (arr?.length() ?: 0)).map {
                        val p = arr!!.getJSONObject(it)
                        BowlingRoomPlayer(p.optString("name"), p.optString("ball"), p.optInt("on", 1) == 1, p.optInt("slot", it))
                    }
                    val inv = o.optJSONArray("invites")
                    val invites = (0 until (inv?.length() ?: 0)).map {
                        val p = inv!!.getJSONObject(it)
                        BowlingSeatInvite(p.optInt("slot", -1), p.optString("name"), p.optInt("watch") == 1)
                    }
                    val w = o.optJSONArray("watchers")
                    val watchers = (0 until (w?.length() ?: 0)).map { w!!.optString(it) }
                    val l = BowlingLobby(o.optString("code", code), players, o.optInt("host"), o.optInt("you", -1), o.optString("theme", "dark"),
                        invites, watchers, o.optInt("watching") == 1)
                    main.post { lobby.value = l }
                }
                "start" -> {
                    val n = o.optJSONArray("names"); val b = o.optJSONArray("balls")
                    val s = BowlingStart(
                        (0 until (n?.length() ?: 0)).map { n!!.optString(it) },
                        (0 until (b?.length() ?: 0)).map { b!!.optString(it) },
                        o.optString("theme", "dark"), o.optInt("you"),
                    )
                    val q = o.optLong("q", 0)
                    if (q > lastSeq) lastSeq = q
                    main.post { if (start == null) { start = s; onStart?.invoke(s) } }
                }
                "error" -> main.post { error.value = errorText(o.optString("e")) }
                "conn" -> {
                    // مرقّمة مثل رسائل الرمية: لا نعيد الإشعار بعد إعادة الاتصال
                    val q = o.optLong("q", 0)
                    if (q != 0L && q <= lastSeq) return
                    if (q > lastSeq) lastSeq = q
                    val on = o.optInt("on") == 1
                    val name = o.optString("name")
                    main.post { notice.value = (if (on) "$name رجع" else "$name انقطع اتصاله") to System.nanoTime() }
                }
                else -> {
                    // رسائل الرمية: بالترتيب وبلا تكرار (بعد إعادة الاتصال يرسل السيرفر اللي فاتنا بس)
                    val q = o.optLong("q", 0)
                    if (q != 0L && q <= lastSeq) return
                    if (q > lastSeq) lastSeq = q
                    inbox.add(text)
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { dropped(code == 4000) }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (response?.code == 403) { main.post { error.value = "البولينج أونلاين للحسابات التجريبية بس" }; closed = true; return }
            if (response?.code == 404) { main.post { error.value = "ما لقينا غرفة بهالكود" }; closed = true; return }
            dropped(false)
        }
    }

    private fun dropped(final: Boolean) {
        ws = null
        main.post { connected.value = false }
        if (closed || final) return
        retries++
        main.postDelayed({ connect() }, (1000L * retries.coerceAtMost(5)))
    }

    fun send(json: String) {
        val w = ws
        if (w == null || !w.send(json)) outbox.add(json)
    }

    /** رسائل الرمية الواصلة (تنقرى كل إطار في الخيط الرئيسي) */
    fun poll(): String? = inbox.poll()

    fun startGame(theme: String) = send(JSONObject().put("t", "start").put("theme", theme).toString())
    fun setTheme(theme: String) = send(JSONObject().put("t", "theme").put("theme", theme).toString())
    /** صاحب الغرفة يلغي دعوة مقعد */
    fun uninvite(slot: Int) = send(JSONObject().put("t", "uninvite").put("slot", slot).toString())

    fun close() {
        closed = true
        runCatching { ws?.send(JSONObject().put("t", "leave").toString()); ws?.close(1000, null) }
        ws = null
    }

    private fun errorText(e: String) = when (e) {
        "full" -> "الغرفة مليانة"
        "started" -> "المباراة بدأت في هالغرفة"
        "not-found" -> "ما لقينا غرفة بهالكود"
        "need-two" -> "لازم لاعبين على الأقل"
        "over" -> "المباراة في هالغرفة خلصت"
        else -> "صار خطأ في الاتصال"
    }

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        /** طلب للخادم التجريبي (البولينج كله هناك) */
        private suspend fun staging(path: String, body: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
            val token = Api.token()
            val req = Request.Builder().url(Server.stagingAPI + path)
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()
            Api.http.newCall(req).execute().use { r ->
                val o = runCatching { JSONObject(r.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                if (!r.isSuccessful) throw IllegalStateException(o.optString("error").ifEmpty { "http-${r.code}" })
                o
            }
        }

        /** ينشئ غرفة جديدة في الخادم التجريبي ويرجع كودها */
        suspend fun create(): String = staging("/bowling/create").getString("code")

        /** أصدقاؤك (المتصلين أول) */
        suspend fun friends(): List<BowlingFriend> {
            val arr = staging("/friends/list").optJSONArray("friends")
            return (0 until (arr?.length() ?: 0)).map {
                val f = arr!!.getJSONObject(it)
                BowlingFriend(f.optString("uid"), f.optString("username"), f.optBoolean("online"))
            }.sortedByDescending { it.online }
        }

        /** دعوة صديق يلعب في مقعد، أو يتفرج */
        suspend fun invite(code: String, uid: String, seat: Int, watch: Boolean) {
            staging("/bowling/invite", JSONObject().put("code", code).put("uid", uid).put("seat", seat).put("watch", watch))
        }

        /** نص الخطأ للاعب (من رد الخادم) */
        fun errorOf(t: Throwable): String = when (t.message) {
            "not-friends" -> "لازم تكونون أصدقاء عشان تدعوه"
            "offline" -> "صديقك غير متصل وما عنده إشعارات"
            "invite-wait" -> "أرسلت له دعوة قبل شوي. تقدر ترسل له ثانية بعد ١٠ دقائق"
            "seat-taken" -> "هالمقعد محجوز"
            "started" -> "المباراة بدأت"
            "staging" -> "البولينج للحسابات التجريبية بس"
            "already-in-room" -> "صديقك موجود في الغرفة"
            "not-found" -> "الغرفة انتهت"
            else -> "ما قدرنا نرسل الدعوة، تأكد من النت وجرب مرة ثانية"
        }
    }
}
