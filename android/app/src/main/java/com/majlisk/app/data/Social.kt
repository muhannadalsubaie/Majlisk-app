package com.majlisk.app.data

import com.majlisk.app.a11y.Announcer
import com.majlisk.app.model.objects
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.net.jsonOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/** tableId: الطاولة اللي فيها الصديق المتصل الآن (إن وُجدت) */
data class Friend(val uid: String, val username: String, val online: Boolean = false, val tableId: String? = null, val tablePrivate: Boolean = false, val tableGame: String = "",
    /** في بطولة: in يلعب فيها، watch يتفرج عليها، فاضي = طاولة عادية */
    val tour: String = "")
data class TableInvite(val tableId: String, val code: String, val fromUid: String, val fromName: String, val game: String = "", val watch: Boolean = false,
    /** متى تنتهي الدعوة (بساعة الجوال) */
    val until: Long = Long.MAX_VALUE)
data class HubState(val friends: List<Friend> = emptyList(), val requests: List<Friend> = emptyList(), val invites: List<TableInvite> = emptyList())

// قائمة الأصدقاء: اسم اللعبة بس بدون النوع الفرعي («طاولة تريكس» مو «تريكس كمبلكس»)
private fun friends(o: JSONObject, key: String) = o.optJSONArray(key).objects().map { Friend(it.optString("uid"), it.optString("username"), it.optBoolean("online"), it.optString("tableId").ifEmpty { null }, it.optBoolean("tablePrivate"),
    if (it.has("tableKind")) GAME_NAMES[it.optString("tableKind")] ?: "بلوت" else "", it.optString("tableTour")) }
/** مدة دعوة الطاولة (نفس الخادم) */
private const val INVITE_MS = 10 * 60_000L
/**
 * متى تنتهي: من وقت إرسالها. الخادم ما يرسل إلا الدعوة السارية، فلو طلع عمرها غلط (ساعة الجوال مقدمة أو مأخرة)
 * نحسب المدة من وقت وصولها.
 */
private fun inviteUntil(at: Long, now: Long = System.currentTimeMillis()) = (if (now - at in 0 until INVITE_MS) at else now) + INVITE_MS
private fun invites(o: JSONObject) = o.optJSONArray("invites").objects().map {
    TableInvite(it.optString("tableId"), it.optString("code"), it.optString("fromUid"), it.optString("fromName"), it.optString("game"), it.optBoolean("watch"), inviteUntil(it.optLong("at")))
}

object Social {
    suspend fun listFriends(): HubState = Api.post("/friends/list").let { HubState(friends(it, "friends"), friends(it, "requests"), invites(it)) }
    /** true = أصبحتما صديقين مباشرة (كان قد أرسل لك طلباً) */
    suspend fun requestFriend(username: String): Boolean = Api.post("/friends/request", jsonOf("username" to username)).optBoolean("friends")
    suspend fun respondFriend(uid: String, accept: Boolean) { Api.post("/friends/respond", jsonOf("uid" to uid, "accept" to accept)) }
    suspend fun removeFriend(uid: String) { Api.post("/friends/remove", jsonOf("uid" to uid)) }
    suspend fun listBans(): List<Friend> = friends(Api.post("/bans/list"), "bans")
    /** طلبات الصداقة اللي أرسلتها وما انردت */
    suspend fun listSent(): List<Friend> = friends(Api.post("/friends/sent"), "sent")
    suspend fun cancelRequest(uid: String) { Api.post("/friends/cancel", jsonOf("uid" to uid)) }
    suspend fun unban(uid: String) { Api.post("/bans/remove", jsonOf("uid" to uid)) }
    suspend fun inviteFriend(tableId: String, uid: String, seat: Int? = null) {
        Api.post("/tables/$tableId/inviteFriend", jsonOf("uid" to uid, "seat" to seat))
    }
    /** يرجع معرّف الطاولة عند القبول */
    suspend fun respondInvite(tableId: String, accept: Boolean) { Api.post("/invites/respond", jsonOf("tableId" to tableId, "accept" to accept)) }

    private val ERRORS = mapOf(
        "user-not-found" to "لا يوجد لاعب بهذا الاسم",
        "self" to "هذا اسمك أنت",
        "already-friends" to "أنتما صديقان بالفعل",
        "not-friends" to "هذا اللاعب ليس في قائمة أصدقائك",
        "offline" to "صديقك غير متصل وما فعّل إشعارات التطبيق",
        "no-invite" to "انتهت صلاحية الدعوة",
        "invite-wait" to "أرسلت له دعوة قبل شوي. تقدر ترسل له دعوة ثانية بعد ١٠ دقائق من الأولى",
        "invites-off" to "هذا الحساب ما يستقبل دعوات",
        "requests-off" to "هذا الحساب ما يستقبل طلبات صداقة",
        "not-enough-coins" to "رصيدك من العملات لا يكفي",
        "not-owner" to "الدعوة لمالك الطاولة فقط",
        "table-full" to "الطاولة ممتلئة",
        "not-found" to "الطاولة لم تعد موجودة",
        "no-username" to "اختر اسم مستخدم أولاً",
        "request-blocked" to "ما تقدر ترسل له طلب صداقة الحين، جرّب بكرة",
        "busy" to "لحظة، جرّب مرة ثانية",
    )

    fun error(e: Throwable): String = ERRORS[(e as? ApiError)?.code] ?: "حدث خطأ، حاول مرة أخرى"
}

/**
 * اتصال دائم بمركز اللاعب أثناء تشغيل التطبيق: يجعلك "متصلاً" لأصدقائك،
 * ويستقبل طلبات الصداقة والدعوات فوراً.
 */
object Hub {
    private val _state = MutableStateFlow(HubState())
    val state: StateFlow<HubState> = _state
    /** يزيد كلما اتصل صديق أو خرج: قائمة الأصدقاء تتحدث فوراً */
    private val _presence = MutableStateFlow(0)
    val presence: StateFlow<Int> = _presence
    /** عدد أصدقائك المتصلين الحين (null = ما وصل بعد): يطلع رقم على تبويب الأصدقاء */
    private val _friendsOnline = MutableStateFlow<Int?>(null)
    val friendsOnline: StateFlow<Int?> = _friendsOnline
    /** قائمة الأصدقاء انجابت (من شاشة الأصدقاء مثلاً): نحدّث الرقم منها */
    fun noteFriends(list: List<Friend>) { _friendsOnline.value = list.count { it.online } }
    private var ws: WebSocket? = null
    private var job: Job? = null
    private var enabled = false

    /**
     * الحساب مفتوح في جهاز ثاني: هالجهاز «مقفول» (بدون تسجيل خروج). أي جهاز يفتح التطبيق ياخذ الحساب
     * على طول والثاني يتقفل؛ لو رجعت فتحته هنا ينفتح ويتقفل الثاني.
     */
    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked

    /** فتحت التطبيق (أو رجعت له): هالجهاز ياخذ الحساب، والجهاز الثاني يتقفل */
    fun takeOver() {
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return
        Session.scope.launch {
            val ok = runCatching { Api.post("/profile/claim-device", jsonOf("device" to Prefs.deviceId)) }.isSuccess
            if (!ok) return@launch
            Prefs.claimedUid = uid
            if (_locked.value) { _locked.value = false; start() }
        }
    }

    /** تسجيل خروج: ما يبقى القفل لحساب ثاني يدخل */
    fun clearLock() { _locked.value = false }

    /** جهاز ثاني أخذ الحساب: نقفل هالجهاز (نوقف الاتصال والمحادثة الصوتية) بدون تسجيل خروج */
    private fun lock() {
        if (_locked.value) return
        _locked.value = true
        stop()
        com.majlisk.app.voice.Voice.leave(quiet = true)
        Announcer.announce("حسابك انفتح في جهاز ثاني. افتح التطبيق هنا متى ما بغيت ترجع له")
    }

    fun start() {
        if (enabled) return
        enabled = true
        Online.start()
        // رقم الأصدقاء المتصلين: الخادم يرسله جاهز (friendsOnline) أول ما نتصل، وكل ما اتصل صديق أو طلع أو تغيّرت قائمة الأصدقاء
        job = Session.scope.launch {
            var retry = 0
            while (enabled) {
                val token = runCatching { Api.token() }.getOrNull()
                if (token == null) { delay(3000); continue }
                // دخول جديد بهالحساب على هالجوال: يصير هو جهاز الحساب (والجهاز الثاني يتقفل) قبل ما نتصل
                val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null && Prefs.claimedUid != uid) {
                    val ok = runCatching { Api.post("/profile/claim-device", jsonOf("device" to Prefs.deviceId)) }.isSuccess
                    if (ok) Prefs.claimedUid = uid else { delay(3000); continue }
                } else if (uid != null) {
                    // رجع الاتصال (بعد انقطاع): لو جهاز ثاني أخذ الحساب وقتها، نتقفل بدل ما نرجع ناخذه
                    val current = runCatching { Api.post("/profile/device-status", jsonOf("device" to Prefs.deviceId)).optBoolean("current", true) }.getOrDefault(true)
                    if (!current) { Session.scope.launch { lock() }; break }
                }
                val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
                ws = Api.http.newWebSocket(Request.Builder().url(Api.wsUrl("/me/ws", token) + "&counts=1&device=" + Prefs.deviceId + "&hw=a-" + java.net.URLEncoder.encode(Prefs.hwId, "UTF-8")).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        retry = 0
                        // فتحت التطبيق (أو رجع الاتصال): إعلان المطور اللي فاتك
                        Session.scope.launch { Announce.refresh(); com.majlisk.app.ui.AppUpdate.refresh() }
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "pong") return
                        val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                        when (msg.optString("type")) {
                            "state" -> _state.value = HubState(friends(msg, "friends"), friends(msg, "requests"), invites(msg))
                            "presence" -> _presence.value++
                            "friendsOnline" -> _friendsOnline.value = msg.optInt("n")
                            // الحساب انفتح من جهاز ثاني: نقفل هالجهاز (بدون تسجيل خروج)
                            "loggedOut" -> Session.scope.launch {
                                // نتأكد من الخادم إن جهاز ثاني فعلاً أخذ الحساب (ما نتقفل بالغلط)
                                val current = runCatching { Api.post("/profile/device-status", jsonOf("device" to Prefs.deviceId)).optBoolean("current", true) }.getOrDefault(true)
                                if (!current) lock()
                            }
                            "notice" -> { Sounds.notifyTone(); Announcer.announce(msg.optString("text")); Tours.bump.value++ }
                            // البطولات: تحديث، ودعوة لبطولة
                            "tour" -> Tours.bump.value++
                            "tourWatch" -> { Tours.bump.value++; Tours.doneAt = System.currentTimeMillis(); val tb = msg.optString("table"); if (tb.isNotEmpty()) { Tours.tableTour[tb] = msg.optString("id"); Tours.roomFrom = msg.optString("from"); Tours.roomLater.value = tb } else Tours.watchGo.value = msg.optString("id") }
                            // طلب شراكة في البطولة الفورية: نافذة فوق أي شاشة (موافق / رفض)
                            "tourPartner" -> { Sounds.inviteIn(); Tours.bump.value++; val t = "${msg.optString("fromName")} يبغاك شريكه في «${msg.optString("name")}»${msg.optString("game").let { if (it.isEmpty()) "" else " ($it)" }}"; Announcer.announce(t); Tours.partnerReq.value = Tours.PartnerReq(msg.optString("id"), msg.optString("from"), t) }
                            // رفض الشراكة: ترجع لك قائمة المتاحين
                            "tourPartnerNo" -> { Sounds.notifyTone(); Tours.bump.value++; Announcer.announce("${msg.optString("name")} رفض الشراكة"); Tours.pickFor.value = msg.optString("id") to true }
                            // مباراة البطولة انفتحت: ينتقل لمقعده على طول (حتى لو كان في طاولة ثانية)
                            // مباراتك قربت: ينسحب من أي مكان لغرفة الانتظار (إلا لو في نص مباراة بطولة)
                            "tourCall" -> { Tours.bump.value++; if (!Tours.inMatch()) { Sounds.notifyTone(); Announcer.announce(msg.optString("text")); Tours.tableTour[msg.optString("table")] = msg.optString("id"); Tours.room.value = msg.optString("table") } }
                            // البداية بدري اختيارية: ما تسحبه من طاولة ثانية (توصله الدعوة، وينتقل في الموعد)
                            "tourSeat" -> if (msg.optBoolean("early") && Tours.elsewhere()) Tours.bump.value++ else { Sounds.notifyTone(); Tours.bump.value++; Announcer.announce(msg.optString("text")); Tours.tableTour[msg.optString("tableId")] = msg.optString("id"); Tours.seat.value = msg.optString("tableId") }
                            // دعوة لبطولة: نافذة فوق أي شاشة (انضم، رفض، بعدين)، وتنحفظ في التنبيهات
                            "tourInvite" -> { Sounds.inviteIn(); Tours.bump.value++; val t = "${msg.optString("from")} دعاك لبطولة «${msg.optString("name")}»${msg.optString("game").let { if (it.isEmpty()) "" else " ($it)" }}"; Announcer.announce(t); com.majlisk.app.ui.Notes.invite.value = msg.optString("id") to t }
                            // تنبيه جديد في صفحة التنبيهات: الجرس يزيد
                            "note" -> com.majlisk.app.ui.Notes.arrived()
                            // رقم قياسي جديد في الشهر: يطلع فوق الشاشة شوي ويقراه قارئ الشاشة
                            "record" -> { Sounds.notifyTone(); com.majlisk.app.ui.Players.notice.value = msg.optString("text"); Announcer.announce(msg.optString("text")) }
                            "invite" -> { Sounds.inviteIn(); val inv = msg.optJSONObject("invite"); val g = inv?.optString("game").orEmpty(); val from = inv?.optString("fromName")
                                Announcer.announce(when {
                                    g.isNotEmpty() -> "$from دعاك لطاولة $g"
                                    else -> "$from يدعوك لطاولته"
                                }) }
                        }
                    }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { Server.wsFailed(webSocket.request().url.toString(), t, response); closed.complete(Unit) }
                })
                // نبضة كل 15 ثانية: بها يعرف الخادم أنك متصل (وإذا انقطعت تصير "غير متصل" لأصدقائك)
                val ping = launch { while (true) { delay(15_000); ws?.send("ping") } }
                closed.await()
                ping.cancel()
                if (!enabled) break
                retry = (retry + 1).coerceAtMost(6)
                delay(1500L * retry)
            }
        }
    }

    fun stop() {
        enabled = false
        Online.stop()
        _friendsOnline.value = null
        job?.cancel()
        ws?.close(1000, null)
        ws = null
        _state.value = HubState()
    }

    /** الدعوات اللي خلص وقتها تختفي (رجعت للتطبيق بعد مدة، أو خلص وقتها وهي قدامك) */
    fun dropExpired() {
        val now = System.currentTimeMillis()
        if (_state.value.invites.any { it.until <= now }) _state.value = _state.value.copy(invites = _state.value.invites.filter { it.until > now })
    }

    /** أزل دعوة من القائمة محلياً بعد الرد عليها */
    fun dropInvite(tableId: String) {
        _state.value = _state.value.copy(invites = _state.value.invites.filter { it.tableId != tableId })
    }
}

/** لاعب متصل في التطبيق (me = أنت)، وطاولته لو هو جالس على طاولة: اللعبة، وخاصة أو عامة */
data class OnlinePlayer(val uid: String, val username: String, val me: Boolean, val tableId: String? = null, val tablePrivate: Boolean = false, val tableGame: String = "")

/**
 * المتصلون في التطبيق كله: العدد يوصل من الخادم على طول مع كل دخول وطلوع،
 * وقائمة الأسماء تنطلب لما تفتحها
 */
object Online {
    private val _count = MutableStateFlow<Int?>(null)
    val count: StateFlow<Int?> = _count
    private val _list = MutableStateFlow<List<OnlinePlayer>?>(null)
    val list: StateFlow<List<OnlinePlayer>?> = _list
    /** وضع العرض (نسخة التطوير فقط): عدد متصلين ثابت */
    fun demoCount(n: Int) { _count.value = n }
    private var ws: WebSocket? = null
    private var job: Job? = null
    private var enabled = false
    /** قائمة المتصلين مفتوحة: الخادم يرسل اللي دخل واللي طلع بس (والقائمة ما تنعاد كاملة) */
    @Volatile private var watching = false

    fun start() {
        if (enabled) return
        enabled = true
        job = Session.scope.launch {
            var retry = 0
            while (enabled) {
                val token = runCatching { Api.token() }.getOrNull()
                if (token == null) { delay(3000); continue }
                val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
                ws = Api.http.newWebSocket(Request.Builder().url(Api.wsUrl("/presence/ws", token)).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { retry = 0; if (watching) webSocket.send("{\"type\":\"watch\"}") }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text == "pong") return
                        val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                        when (msg.optString("type")) {
                            // اللي دخل ينضاف تحت في آخر القائمة، واللي طلع يختفي من مكانه، والباقي ما يتحركون
                            "onlineDelta" -> applyDelta(msg)
                            "online" -> _count.value = msg.optInt("count")
                            // إعلان المطور وصل الحين
                            "announce" -> Announce.offer(msg.optLong("id"), msg.optString("text"))
                            // بطولة عامة جديدة من المطور
                            // تنبيه عام جديد (البطولة العامة، إشعار المطور)
                            "note" -> com.majlisk.app.ui.Notes.arrived()
                            "tourOpen" -> { Sounds.notifyTone(); Tours.bump.value++; Tours.openNotice.value = msg.optString("id") to msg.optString("text") }
                        }
                    }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { Server.wsFailed(webSocket.request().url.toString(), t, response); closed.complete(Unit) }
                })
                val ping = launch { while (true) { delay(15_000); ws?.send("ping") } }
                closed.await()
                ping.cancel()
                if (!enabled) break
                retry = (retry + 1).coerceAtMost(6)
                delay(1500L * retry)
            }
        }
    }

    /** قائمة المتصلين مع طاولة كل واحد (من الخادم). clear = تفضى أول («جارٍ التحميل») — السحب لتحت يبقيها لين توصل الجديدة */
    fun requestList(clear: Boolean = true) {
        if (clear) _list.value = null
        Session.scope.launch { loadList() }
    }

    /** السحب لتحت: تنجاب القائمة من جديد كاملة (مع الطاولات) */
    suspend fun loadList() {
        runCatching { Api.post("/online/list") }.onSuccess { r ->
            _count.value = r.optInt("count")
            _list.value = r.optJSONArray("players").objects().map {
                OnlinePlayer(it.optString("uid"), it.optString("username"), it.optBoolean("me"), it.optString("tableId").ifEmpty { null }, it.optBoolean("tablePrivate"),
                    if (it.has("tableKind")) gameTitle(it.optString("tableKind"), it.optString("tableVariant")) else "")
            }
        }.onFailure { if (_list.value == null) _list.value = emptyList() }
    }

    /** فتح القائمة وقفلها: وهي مفتوحة يوصل الفرق بس من الخادم */
    fun watch(on: Boolean) {
        watching = on
        ws?.send(if (on) "{\"type\":\"watch\"}" else "{\"type\":\"unwatch\"}")
    }

    private fun applyDelta(msg: JSONObject) {
        val cur = _list.value ?: return
        val gone = msg.optJSONArray("remove")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
        val have = cur.map { it.uid }.toHashSet()
        val added = msg.optJSONArray("add").objects()
            .filter { it.optString("uid") !in have && it.optString("username").isNotEmpty() }
            .map { OnlinePlayer(it.optString("uid"), it.optString("username"), false) }
        // أنت ما تختفي من قائمتك
        _list.value = cur.filter { it.me || it.uid !in gone } + added
    }

    fun stop() {
        enabled = false
        watching = false
        job?.cancel()
        ws?.close(1000, null)
        ws = null
        _count.value = null; _list.value = null
    }
}
