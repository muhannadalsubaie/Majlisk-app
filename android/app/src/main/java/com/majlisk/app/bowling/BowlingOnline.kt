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

/** المباراة بدأت: الأسماء والكور بترتيب المقاعد، والروبوتات، ومقعدك (-1 = تتفرج) */
data class BowlingStart(val names: List<String>, val balls: List<String>, val bots: List<Boolean>, val theme: String, val you: Int)

/**
 * مباراة البولينج في طاولة (الخادم التجريبي بس): اتصال WebSocket بغرفة المباراة (tableId + room).
 * المقاعد والدعوات والمشاهدين والصوت كلها في الطاولة؛ هنا الرميات بس.
 * السيرفر يرتب الأدوار وينقل رسائل الرمية (القوة والاتجاه والإمالة لكل لحظة) لكل الأجهزة بالترتيب،
 * وكل جوال يعيد نفس الرمية بنفس الفيزياء فيطلع نفس الشي عند الكل.
 */
class BowlingOnline(val tableId: String, val room: String) {
    val error = mutableStateOf<String?>(null)
    val connected = mutableStateOf(false)
    /** المالك أوقف المباراة (أو ما بقى أحد) */
    val aborted = mutableStateOf(false)
    /** لاعب انقطع/رجع: (اسم، متصل) */
    val notice = mutableStateOf<Pair<String, Long>?>(null)
    var onStart: ((BowlingStart) -> Unit)? = null
    var start: BowlingStart? = null
        private set

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inbox = ConcurrentLinkedQueue<String>()
    @Volatile private var myUid = ""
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
            val url = "$base/bowling/ws?table=${enc(tableId)}&room=${enc(room)}&token=${enc(token)}"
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
            webSocket.send(JSONObject().put("t", "hello").put("since", lastSeq).toString())
            while (true) { val m = outbox.poll() ?: break; webSocket.send(m) }
            main.post { connected.value = true }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (closed) return
            val o = runCatching { JSONObject(text) }.getOrNull() ?: return
            when (o.optString("t")) {
                "start" -> {
                    // حسابك (السيرفر يقوله): تعرف منه إن جوالك هو اللي يرمي عن الروبوتات حتى لو تتفرج
                    o.optString("uid").takeIf { it.isNotEmpty() }?.let { myUid = it }
                    val n = o.optJSONArray("names"); val b = o.optJSONArray("balls"); val bt = o.optJSONArray("bots")
                    val s = BowlingStart(
                        (0 until (n?.length() ?: 0)).map { n!!.optString(it) },
                        (0 until (b?.length() ?: 0)).map { b!!.optString(it) },
                        (0 until (n?.length() ?: 0)).map { (bt?.optInt(it) ?: 0) == 1 },
                        o.optString("theme", "dark"), o.optInt("you", -1),
                    )
                    val q = o.optLong("q", 0)
                    if (q > lastSeq) lastSeq = q
                    main.post { if (start == null) { start = s; onStart?.invoke(s) } }
                }
                "error" -> main.post { error.value = errorText(o.optString("e")) }
                "over" -> {
                    val q = o.optLong("q", 0)
                    if (q > lastSeq) lastSeq = q
                    if (o.optInt("aborted") == 1) main.post { aborted.value = true }
                }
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
                    // الجهاز اللي يرمي عن الروبوتات هو جوالك (لاعب أو متفرج والروبوتات لحالها)
                    if (o.optString("t") == "driver" && myUid.isNotEmpty() && o.optString("u") == myUid) inbox.add("{\"me\":1," + text.drop(1))
                    else inbox.add(text)
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { dropped(code == 4000) }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (response?.code == 403) { main.post { error.value = "المباراة لأعضاء الطاولة بس" }; closed = true; return }
            if (response?.code == 404) { main.post { error.value = "المباراة انتهت" }; closed = true; return }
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

    fun close() {
        closed = true
        runCatching { ws?.send(JSONObject().put("t", "leave").toString()); ws?.close(1000, null) }
        ws = null
    }

    private fun errorText(e: String) = when (e) {
        "full" -> "المتفرجين مكتملين"
        else -> "صار خطأ في الاتصال"
    }

    private companion object {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    }
}
