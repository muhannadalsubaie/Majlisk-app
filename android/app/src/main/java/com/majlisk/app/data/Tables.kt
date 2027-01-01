package com.majlisk.app.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.model.TableView
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.net.jsonOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

val GAME_NAMES = mapOf(
    "baloot" to "بلوت", "domino" to "دومينو", "jackaroo" to "جاكارو", "ludo" to "لودو",
    "tarneeb" to "طرنيب", "trix" to "تريكس", "konkan" to "كنكان", "shayeb" to "شايب\u200F", "chess" to "شطرنج",
    "lono" to "لونو", "n99" to "99", "farkle" to "فاركل", "scopa" to "سكوبا", "pool" to "بلياردو",
)
/** ألعاب الخادم التجريبي في التطبيق (الجديدة) */
val STAGING_CARD_GAMES = listOf("chess", "lono", "n99", "farkle", "scopa", "pool")
/** ألعاب الورق التجريبية: تطلع بس للي فتحها له الخادم (/me/features) */
val BETA_GAMES = listOf("tarneeb", "trix", "konkan", "shayeb")

/** السعر بالعملات على الزر: المشترك ما ينخصم منه شي، فما يطلع له ولا يقراه قارئ الشاشة */
fun priced(s: String, coins: Int) = if (Look.pro) s else "$s ($coins 🪙)"
fun pricedSpoken(s: String) = if (Look.pro) s else "$s، عملة واحدة"

/** اسم اللعبة كما في الخادم (shared/games.ts → gameTitle) */
fun gameTitle(kind: String, variant: String?): String {
    val base = GAME_NAMES[kind] ?: "بلوت"
    return when {
        kind == "jackaroo" && variant == "complex" -> "$base كمبلكس"
        kind == "trix" -> base + (if (variant == "complex" || variant == "cteams") " كمبلكس" else "") + (if (variant == "teams" || variant == "cteams") " فرق" else "")
        kind == "ludo" && variant == "teams" -> "$base فرق"
        kind == "konkan" && variant == "teams" -> "$base فرق"
        kind == "lono" && variant == "teams" -> "$base فرق"
        kind == "n99" -> if (variant == "tricks") "99 المجلس" else if (variant == "move") "99 الحركة" else "99 كلاسيك"
        kind == "pool" && variant == "practice" -> "$base تدريب"
        kind == "scopa" && variant == "spanish" -> "سكوبا الإسبانية"
        else -> base
    }
}

data class TableRow(
    val id: String, val ownerName: String, val isPrivate: Boolean, val players: Int, val people: Int,
    val status: String, val kind: String, val variant: String,
    /** الموجودين: (الاسم، player|bot|spectator) */
    val members: List<Pair<String, String>> = emptyList(),
    /** نتيجة اللعب الجاري (فاضي إذا ما فيه لعب) */
    val score: String = "",
    /** طاولة ثابتة بكلمة مرور (الباقة الاحترافية) */
    val locked: Boolean = false,
    /** اسم الطاولة (للمشترك)، فاضي = بدون اسم */
    val title: String = "",
    /** عدد كراسي الطاولة (0 = ما وصل من الخادم) */
    val seats: Int = 0,
    /** طاولة بطولة (للتفرج بس): «البطولة · الدور» و«فلان ضد فلان» */
    val tourTitle: String = "",
    val tourVs: String = "",
    /** لعب سريع: تتفرج عليها بس من القائمة */
    val quick: Boolean = false,
) {
    val isTour: Boolean get() = tourTitle.isNotEmpty()
    val watchOnly: Boolean get() = isTour || quick
    /** اللي يظهر للناس: اسم الطاولة لو له اسم، وإلا «طاولة فلان» */
    val label: String get() = if (isTour) tourTitle else if (quick) "⚡ اللعب السريع" else title.ifBlank { "طاولة $ownerName" }
    /** قائمة الموجودين مقروءة: اللاعبين ثم المشاهدين */
    val membersText: String get() {
        if (members.isEmpty()) return "القائمة غير متوفرة الحين"
        val players = members.filter { it.second != "spectator" }.map { if (it.second == "bot") "${it.first} (روبوت)" else it.first }
        val specs = members.filter { it.second == "spectator" }.map { it.first }
        return listOfNotNull(
            if (players.isEmpty()) "ما فيه لاعبين" else "اللاعبين: " + players.joinToString("، "),
            if (specs.isEmpty()) "ما فيه مشاهدين" else "المشاهدين: " + specs.joinToString("، "),
            // اللعب جاري: نتيجة الصكة
            if (status == "playing" && score.isNotEmpty()) score else null,
        ).joinToString("\n")
    }
}

object Tables {
    val ERRORS = mapOf(
        "needs-update" to "يجب تحديث التطبيق للانضمام",
        "not-enough-coins" to "رصيدك من العملات لا يكفي",
        "no-username" to "اختر اسم مستخدم أولاً",
        "table-full" to "الطاولة ممتلئة",
        "banned" to "مالك الطاولة حظرك من هذه الطاولة",
        "join-rejected" to "رفض مالك الطاولة طلب انضمامك، تقدر تدخل بدعوة منه أو بعد نصف ساعة من طلبك",
        "banned-by-owner" to "مالك هذه الطاولة حظرك، فلا يمكنك دخول طاولاته",
        "friends-only" to "صاحب الطاولة مفعّل خصوصية اللاعب: طاولته للأصدقاء فقط",
        "kicked" to "أُخرجت من هذه الطاولة، ويمكنك العودة إليها بعد ساعة من طردك، أو قبلها بدعوة من مالكها. يمكنك دخول أي طاولة أخرى الآن",
        "not-found" to "الطاولة غير موجودة",
        "not-a-member" to "لست عضواً في هذه الطاولة",
        "private" to "هذه طاولة خاصة — تحتاج دعوة من مالكها",
        "tour-watch" to "المشاهدة في هالبطولة للمدعوين بس",
        "tour-wait" to "الجولة لم تبدأ، حاول بعد قليل",
        "not-owner" to "هذا الإجراء لمالك الطاولة فقط",
        "wrong-password" to "كلمة المرور غير صحيحة",
        "too-many-attempts" to "محاولات كثيرة غلط، جرّب بعد ربع ساعة",
        "password-required" to "هذه الطاولة بكلمة مرور",
        "bad-password" to "كلمة المرور من 4 إلى 20 حرف",
        "pro-only" to "هذي الميزة للمشتركين في الباقة الاحترافية",
        "bad-title-word" to "اسم الطاولة فيه كلمة غير لائقة، اختر اسماً آخر",
        "bad-title" to "اسم الطاولة من حرفين إلى ٢٤ حرف: حروف وأرقام ومسافات",
    )

    /** صديقه في بطولة والجولة ما بدت: السيرفر يرسل التنبيه بنفسه (ينقرأ ويطلع فوق)، فما نقرأ الرسالة مرتين */
    fun roundWait(e: Throwable) = (e as? ApiError)?.code == "tour-wait"
    fun error(e: Throwable, fallback: String) = ERRORS[(e as? ApiError)?.code] ?: fallback

    /** password = طاولة ثابتة بكلمة مرور (الباقة الاحترافية) */
    suspend fun create(isPrivate: Boolean, kind: String, variant: String, password: String? = null, title: String? = null): String =
        Api.post("/tables", jsonOf("isPrivate" to isPrivate, "kind" to kind, "variant" to variant, "password" to password, "title" to title)).getString("id")

    /** اللعب السريع: يدخلك طاولة تنتظر لاعبين، أو يفتح وحدة */
    suspend fun quick(kind: String): String = Api.post("/tables/quick", jsonOf("kind" to kind)).getString("id")

    suspend fun join(id: String, password: String? = null) { Api.post("/tables/$id/join", jsonOf("password" to password)) }
    /** طلب انضمام لطاولة خاصة (يوصل للمالك تنبيه)، وحالته: pending / accepted / ignored */
    /** الحالة وكم دقيقة باقية (للمعلّق والمرفوض) */
    suspend fun requestJoin(id: String): Pair<String, Int> = Api.post("/tables/$id/join-request").let { it.optString("status") to it.optInt("minutes") }
    suspend fun joinRequestStatus(id: String): Pair<String, Int> = Api.post("/tables/$id/join-request/status").let { it.optString("status") to it.optInt("minutes") }

    suspend fun deleteAccount() { Api.post("/me/delete") }

    private fun rowOf(id: String, g: (String) -> Any?): TableRow = TableRow(
        id = id,
        ownerName = (g("ownerName") as? String).orEmpty(),
        isPrivate = g("isPrivate") == true,
        players = (g("players") as? Number)?.toInt() ?: 0,
        people = (g("people") as? Number)?.toInt() ?: 0,
        status = (g("status") as? String).orEmpty(),
        kind = g("kind") as? String ?: "baloot",
        variant = g("variant") as? String ?: "classic",
        members = runCatching {
            val a = org.json.JSONArray(g("members") as? String ?: "[]")
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("name") to o.optString("role") } }
        }.getOrDefault(emptyList()),
        score = (g("score") as? String).orEmpty(),
        // لعبة جديدة: مقفلة بس عن النسخ القديمة (gen = أقل جيل يدعمها)
        locked = g("locked") == true && ((g("gen") as? Number)?.toInt() ?: 0) !in 1..com.majlisk.app.net.Api.APP_GEN.toInt(),
        title = (g("title") as? String).orEmpty(),
        seats = (g("seats") as? Number)?.toInt() ?: 0,
        quick = g("quick") == true,
    ).let { r ->
        // طاولة بطولة: ما فيها طلب انضمام، الضغط عليها تفرج
        val t = runCatching { org.json.JSONObject(g("tour") as? String ?: return@let r) }.getOrNull() ?: return@let r
        val sides = t.optJSONArray("sides")
        r.copy(isPrivate = false,
            tourTitle = "🏆 ${t.optString("name")}${t.optString("label").takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
            tourVs = if (sides != null && sides.length() == 2) "${sides.optString(0)} ضد ${sides.optString(1)}" else "")
    }

    /**
     * الطاولات النشطة (أحدث 50) — تتحدث مباشرة. والطاولات الثابتة (برقم سري) مخفية عن القائمة العامة:
     * تطلع بس لصاحبها ولأصدقائه اللي اختارهم (من الخادم، تتحدث كل ٢٠ ثانية)
     */
    fun listen(onRows: (List<TableRow>) -> Unit): ListenerRegistration {
        var fire = emptyList<TableRow>()
        var hidden = emptyList<TableRow>()
        // Firestore يعطي أول شي نسخة قديمة محفوظة في الجهاز (طاولات انتهت من زمان)، ثم الحقيقية من الخادم:
        // ما نعرض القائمة إلا بعد ما توصل النسخة الحقيقية، عشان ما تطلع طاولات وهمية وتختفي
        var fresh = false
        // آخر طاولات الخادم الأساسي (من Firestore): نرجعها على طول لما ترجع من التجريبي
        var mainRows: List<TableRow>? = null
        // طاولات البطولات ما تطلع هنا: مكانها «مباشر» في صفحة البطولات
        val emit = { if (fresh) onRows((fire.filterNot { it.locked } + hidden).filterNot { it.isTour }.distinctBy { it.id }) }
        val job = Session.scope.launch {
            var last = Prefs.staging
            var nextVisible = 0L
            while (true) {
                val stg = Prefs.staging
                // تغيّر الخادم: نفضي القائمة لين توصل طاولات الخادم الثاني
                if (stg != last) {
                    last = stg; nextVisible = 0L
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        hidden = emptyList()
                        val back = if (stg) null else mainRows
                        fire = back ?: emptyList(); fresh = back != null
                        if (fresh) emit() else onRows(emptyList())
                    }
                }
                if (stg) {
                    // التجريبي: طاولاته منفصلة (ما تنقرى من Firestore)، نجيبها من الخادم كل ٣ ثواني (الأحدث أول)
                    runCatching {
                        val a = Api.get("/tables/list").optJSONArray("tables") ?: org.json.JSONArray()
                        val rows = (0 until a.length()).map { i -> a.getJSONObject(i).let { o -> rowOf(o.optString("id")) { k -> if (o.has(k)) o.get(k) else null } } }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { fire = rows; hidden = emptyList(); fresh = true; emit() }
                    }
                } else if (System.currentTimeMillis() >= nextVisible) {
                    nextVisible = System.currentTimeMillis() + 6_000
                    runCatching {
                        val a = Api.post("/tables/visible").optJSONArray("tables") ?: org.json.JSONArray()
                        hidden = (0 until a.length()).map { i -> a.getJSONObject(i).let { o -> rowOf(o.optString("id")) { k -> if (o.has(k)) o.get(k) else null } } }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { emit() }
                    }
                }
                kotlinx.coroutines.delay(3_000)
            }
        }
        val reg = FirebaseFirestore.getInstance().collection("tables")
            .orderBy("updatedAt", Query.Direction.DESCENDING).limit(200)
            // MetadataChanges.INCLUDE: لو النسخة المحفوظة نفس اللي في الخادم، Firestore ما يرسل تحديث ثاني إلا بهالخيار
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snap, err ->
                if (err == null && snap != null && snap.metadata.isFromCache) return@addSnapshotListener
                val rows = if (err != null || snap == null) emptyList() else snap.documents.map { d -> rowOf(d.id) { k -> d.get(k) } }
                mainRows = rows
                // في التجريبي القائمة من الخادم التجريبي بس (ونحفظ هذي لما ترجع)
                if (Prefs.staging) return@addSnapshotListener
                fresh = true
                fire = rows
                emit()
            }
        return ListenerRegistration { reg.remove(); job.cancel() }
    }
}

/** اتصال حي بالطاولة: يستقبل الحالة والإعلانات، ويعيد الاتصال تلقائياً عند الانقطاع */
/** من نص إعلان الخادم: الانضمام ورجوع الاتصال بنغمة الانضمام، والمغادرة وانقطاع الاتصال بنغمة المغادرة */
private fun eventSound(events: List<String>) {
    when {
        events.any { it.startsWith("انضم ") || (it.startsWith("دخل ") && !it.endsWith("منطقة الأمان")) || it.startsWith("عاد اتصال") } -> Sounds.tableJoin()
        events.any { it.startsWith("غادر ") || it.startsWith("انقطع اتصال") || (it.startsWith("خرج ") && it.contains("من الطاولة")) } -> Sounds.tableLeave()
        events.any { it.endsWith("انضم للمحادثة الصوتية") } -> Sounds.voiceJoin()
        events.any { it.endsWith("غادر المحادثة الصوتية") } -> Sounds.voiceLeave()
    }
}

/** حدث انضمام أو مغادرة (الطاولة أو المحادثة الصوتية) */
private fun isPresence(e: String) =
    e.startsWith("انضم ") || e.startsWith("غادر ") || (e.startsWith("خرج ") && e.contains("من الطاولة")) ||
        e.endsWith("انضم للمحادثة الصوتية") || e.endsWith("غادر المحادثة الصوتية")

/** سطور المزايدة والدبل اللي يغطيها التعليق الصوتي */
private val BID_LINE = listOf(
    Regex(".* اشترى .*"), Regex(".* (بس|ولا)$"), Regex(".*أكد الحكم.*"), Regex(".* قال قبلك$"), Regex(".* دبّل$"),
    Regex("^(مقفل|مفتوح)$"), Regex(".*: (مقفل|مفتوح)$"),
)

/**
 * الطاولة الجاية في البطولة: نتصل فيها وأنت لسا على طاولتك (تشوف نتيجتك)، وأول ما توصل حالتها ننقلك لها،
 * فما تطلع شاشة «جارٍ التحميل» بين الطاولتين
 */
object TablePrewarm {
    private var c: TableConnection? = null
    fun start(id: String, uid: String): TableConnection {
        c?.let { if (it.tableId == id) return it else it.stop() }
        return TableConnection(id).also { it.myUid = uid; it.start(); c = it }
    }
    fun take(id: String): TableConnection? = c?.takeIf { it.tableId == id }?.also { c = null }
}

class TableConnection(val tableId: String) {
    /** طاولة بدون نت: المحرك داخل الجوال مع روبوتات (ما فيه خادم ولا دردشة ولا صوت) */
    val local = LocalTable.isLocal(tableId)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _view = MutableStateFlow<TableView?>(null)
    /** يُستدعى مع كل حالة تصل (حتى والتطبيق في الخلفية): لأصوات اللعب */
    var onState: ((TableView) -> Unit)? = null
    val view: StateFlow<TableView?> = _view
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected
    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed
    /** انقفلت غرفة انتظار البطولة أو طاولتها: يرجع للرئيسية على طول بدون شاشة «أُغلقت الطاولة» */
    @Volatile var closedHome = false
    /** أخرجه المالك أو حظره: لا نعيد الاتصال */
    private val _kicked = MutableStateFlow<String?>(null)
    val kicked: StateFlow<String?> = _kicked
    /** للمالك: صديق يطلب الانضمام لطاولته الخاصة (uid، الاسم) — موافق / تجاهل */
    val joinRequest = MutableStateFlow<Pair<String, String>?>(null)

    // ───── الدردشة الكتابية ─────
    /** مقعدك (لتمييز رسائلك وعدم قراءتها عليك) */
    var myUid: String = ""
    /** نافذة الدردشة مفتوحة الآن (فلا نزيد عدد غير المقروء) */
    var chatOpen = false
        set(v) { field = v; if (v) { _unread.value = 0; _toast.value = null } }
    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chat: StateFlow<List<ChatMessage>> = _chat
    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread
    /** آخر رسالة وصلت (تظهر لحظات في زاوية الشاشة) */
    private val _toast = MutableStateFlow<TableToast?>(null)
    val toast: StateFlow<TableToast?> = _toast

    fun sendChat(text: String) {
        val t = text.trim()
        if (t.isNotEmpty() && !local) ws?.send(org.json.JSONObject().put("type", "chat").put("text", t.take(200)).toString())
    }

    /** آخر حركة وصلت لعصا البلياردو (الخصم يصوّب الحين) */
    val cue = MutableStateFlow<JSONObject?>(null)
    /** عصاك وهي تتحرك: للي معك على الطاولة، ولو ضاعت وحدة ما يضر (بدون إعادة إرسال) */
    fun sendCue(m: String) { if (!local) ws?.takeIf { _connected.value }?.send(m) }

    /** قدرات التطبيق وسرعة الروبوتات اللي اخترتها */
    private fun capsMessage() = "{\"type\":\"caps\",\"voice\":true,\"z\":true,\"lock\":true,\"pace\":\"${BotSettings.pace.value.key}\"}"

    private fun sendChatPref() {
        if (local) return
        ws?.send(org.json.JSONObject().put("type", "chatPref").put("off", ChatSettings.mode.value == ChatMode.OFF).toString())
    }

    init {
        // غيّرت سرعة الروبوتات وأنت على الطاولة: تتطبق من الحركة الجاية
        scope.launch {
            BotSettings.pace.drop(1).collect {
                if (stopped) return@collect
                if (local) LocalEngine.message(capsMessage(), ::localOut) else ws?.takeIf { _connected.value }?.send(capsMessage())
            }
        }
        // تغيّر اختيارك للدردشة: نبلغ الخادم فوراً، وإن أطفأتها نمسح الرسائل
        scope.launch {
            ChatSettings.mode.collect { m ->
                sendChatPref()
                if (m == ChatMode.OFF) { _chat.value = emptyList(); _unread.value = 0; _toast.value = null }
            }
        }
    }

    private var ws: WebSocket? = null
    private var stopped = false
    private var loop: Job? = null
    private var wake = CompletableDeferred<Unit>()

    fun start() {
        Tours.here = this
        // وضع العرض (نسخة التطوير فقط، لصور المتجر): حالة لعب محفوظة بدل الاتصال بالخادم
        if (com.majlisk.app.BuildConfig.DEBUG && tableId.startsWith("demo:")) {
            runCatching {
                val text = Prefs.app.assets.open("demo/${tableId.removePrefix("demo:")}.json").bufferedReader().readText()
                val o = org.json.JSONObject(text)
                TableView.parse(o).let { _view.value = it; onState?.invoke(it) }; _connected.value = true
                // حالة ثانية بعد لحظة: نشوف الحركة نفسها (ضربة البلياردو)
                o.optJSONObject("demoNext")?.let { n -> scope.launch { delay(o.optLong("demoAfter")); TableView.parse(n).let { _view.value = it; onState?.invoke(it) } } }
            }
            return
        }
        if (local) { startLocal(); return }
        // نبقي التطبيق شغال والطاولة مفتوحة حتى لو طلعت منه: بدونها يجمّده Android فتتأخر الأصوات وتعلق
        com.majlisk.app.voice.KeepAlive.table(true, this)
        loop = scope.launch {
            var retry = 0
            while (!stopped) {
                val token = runCatching { Api.token() }.getOrNull()
                if (token != null) {
                    val done = CompletableDeferred<Unit>()
                    ws = Api.http.newWebSocket(Request.Builder().url(Api.wsUrl("/tables/$tableId/ws", token)).build(), object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            _connected.value = true; retry = 0
                            webSocket.send(org.json.JSONObject().put("type", "chatPref").put("off", ChatSettings.mode.value == ChatMode.OFF).toString())
                            // z: حالة الطاولة توصل مضغوطة (أصغر بثلاث لأربع مرات، أسرع على النت الضعيف)
                            webSocket.send(capsMessage())
                            // حركات انرسلت والاتصال ميت (ضاعت): نعيد إرسالها بالترتيب مع الاتصال الجديد.
                            // كل حركة لها رقم (mid): لو كانت وصلت الخادم قبل، يتجاهلها ويرد بالحالة بس (ما تنحسب مرتين)
                            val now = System.currentTimeMillis()
                            synchronized(outbox) {
                                outbox.removeAll { now - it.at > 20_000 }
                                outbox.forEach { resent = true; webSocket.send(it.text) }
                            }
                        }
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            lastHeard = System.currentTimeMillis()
                            if (text != "pong") { lastData = lastHeard; handle(text) }
                        }
                        override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                            lastHeard = System.currentTimeMillis(); lastData = lastHeard
                            inflate(bytes.toByteArray())?.let { handle(it) }
                        }
                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { done.complete(Unit) }
                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { Server.wsFailed(webSocket.request().url.toString(), t, response); done.complete(Unit) }
                    })
                    // نبضة كل 3 ثوانٍ: الخادم يكتشف انقطاع نتك خلال ثوانٍ، ونحن نكتشف الاتصال الميت (ما يرد) فنعيده فوراً
                    lastHeard = System.currentTimeMillis(); lastData = lastHeard; syncAt = 0L
                    val beat = scope.launch {
                        while (true) {
                            delay(if (myTurn()) 2_000 else 3_000)
                            val now = System.currentTimeMillis()
                            // ١٢ ثانية بلا أي رد = الاتصال ميت (كانت ٨: على النت الضعيف كانت تقطع وتعيد بلا داعي)
                            // والدور عندك: ٦ ثوانٍ تكفي، فترجع بسرعة وما يحس البقية بتعليق
                            if (now - lastHeard > (if (myTurn()) 6_000 else 12_000)) { ws?.cancel(); break }
                            // طلبنا الحالة وما وصلت خلال ٤ ثوانٍ: الطاولة ما توصلنا (الاتصال معلّق)، نعيده
                            if (syncAt > 0 && lastData < syncAt && now - syncAt > 4_000) { ws?.cancel(); break }
                            // الدور عندك وما وصلنا شي من الطاولة ٢٠ ثانية: نطلب الحالة (لا تبقى شاشتك على حالة قديمة).
                            // بس للي الدور عنده: طلب كل الجوالات كان يصحّي الطاولة كل ١٠ ثوانٍ فما تنام أبداً (يزيد المصروف)
                            if (myTurn() && now - lastData > 20_000 && (syncAt == 0L || lastData >= syncAt)) resync()
                            ws?.send("ping")
                        }
                    }
                    done.await()
                    beat.cancel()
                    _connected.value = false
                }
                if (stopped) break
                retry = (retry + 1).coerceAtMost(6)
                // بعد عدة محاولات: هل الطاولة أُغلقت أو أُخرجنا منها؟ أم الشبكة فقط؟
                if (retry >= 3) {
                    val member = runCatching { Api.get("/tables/$tableId/member").optBoolean("member") }.getOrNull()
                    if (member == false) {
                        // غبت أكثر من المهلة (مكالمة مثلاً) فطلعك الخادم من الطاولة: لو الطاولة موجودة نرجعك لها على طول،
                        // وما نقول «أُغلقت الطاولة» إلا لو فعلاً ما تقدر ترجع (انقفلت أو خاصة أو انحذفت)
                        if (runCatching { Tables.join(tableId) }.isSuccess) {
                            Announcer.announce("رجعت للطاولة")
                            retry = 0
                            continue
                        }
                        stopped = true; closeNow(); break
                    }
                }
                wake = CompletableDeferred()
                // يرجع النت: نعيد الاتصال على طول بدل انتظار المحاولة التالية
                // أول محاولة على طول، وبعدها تتباعد شوي (ثانية، ثنتين، ...)
                kotlinx.coroutines.withTimeoutOrNull(1000L * (retry - 1)) { wake.await() }
            }
        }
    }

    /** الطاولة ما عاد موجودة. البطولة: غرفة الانتظار أو الرئيسية على طول، بدون شاشة «أُغلقت الطاولة» */
    private suspend fun closeNow() {
        val v = _view.value
        val tour = v?.tour?.id ?: v?.wait?.id ?: Tours.tableTour[tableId]
        if (tour != null) {
            closedHome = true
            val room = Tours.roomOf(tour)
            if (room != null && room != tableId) { Tours.room.value = room; return }
        }
        _closed.value = true
    }

    // ───── الطاولة المحلية (بدون نت) ─────
    private val localTimer = android.os.Handler(android.os.Looper.getMainLooper())
    private val localTick = Runnable { if (!stopped) LocalEngine.tick(::localOut) }

    private fun startLocal() {
        // التطبيق في الخلفية: اللعب يكمل (نفس الطاولة العادية)
        com.majlisk.app.voice.KeepAlive.table(true, this)
        val (kind, variant) = LocalTable.parse(tableId)
        val p = Session.profile.value
        val user = JSONObject().put("uid", myUid).put("username", p?.username.orEmpty()).put("pro", p?.isPro == true).put("pace", BotSettings.pace.value.key)
        _connected.value = true
        LocalEngine.create(user, kind, variant, LocalTable.isQuick(tableId), ::localOut)
    }

    /** رسائل المحرك المحلي: نفس معالجة رسائل الخادم، ونجدول دور الروبوت أو المؤقت الجاي */
    private fun localOut(msgs: List<String>, next: Long) {
        if (stopped) return
        msgs.forEach { handle(it) }
        localTimer.removeCallbacks(localTick)
        if (next >= 0 && !stopped) localTimer.postDelayed(localTick, next.coerceAtLeast(10))
    }

    /** العودة للتطبيق: نعيد الاتصال فوراً بدل انتظار المحاولة التالية */
    fun reconnectNow() {
        if (local) { if (!stopped) LocalEngine.tick(::localOut); return }; if (!_connected.value) wake.complete(Unit) else resync() }

    /** نطلب الحالة الحالية من الطاولة (ونتأكد إن الاتصال يوصل لها فعلاً) */
    fun resync() {
        if (local) { LocalEngine.message("{\"type\":\"sync\"}", ::localOut); return }
        if (!_connected.value) return
        syncAt = System.currentTimeMillis()
        ws?.send("{\"type\":\"sync\"}")
    }

    /** الدور عندك الحين (في أي لعبة) */
    private fun myTurn(): Boolean = _view.value?.let { v ->
        v.game?.myTurn == true || v.domino?.myTurn == true || v.jackaroo?.myTurn == true || v.ludo?.myTurn == true
    } ?: false

    @Volatile private var lastHeard = 0L
    /** آخر رسالة حقيقية من الطاولة (غير رد النبضة) */
    @Volatile private var lastData = 0L
    /** متى طلبنا الحالة (0 = ما فيه طلب ينتظر) */
    @Volatile private var syncAt = 0L
    // رجع النت (أو تغيّرت الشبكة): نعيد الاتصال فوراً، فيُعلن رجوعك للبقية على طول
    private val connectivity = com.majlisk.app.MajliskApp.instance.getSystemService(android.net.ConnectivityManager::class.java)
    private val netCallback = object : android.net.ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: android.net.Network) {
            scope.launch {
                // ما نقطع الاتصال على طول وهو حي: نطلب الحالة، ولو ما ردت الطاولة خلال ثوانٍ نعيده
                if (_connected.value && System.currentTimeMillis() - lastHeard > 3_500) ws?.cancel()
                reconnectNow()
            }
        }
    }
    init { if (!local) runCatching { connectivity.registerDefaultNetworkCallback(netCallback) } }

    private fun handle(text: String) {
        val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (msg.optString("type")) {
            // المحادثة الصوتية من غرفتها المستقلة: نحدّث القائمة بس (بدون الطاولة كاملة)
            "voice" -> {
                val list = com.majlisk.app.model.parseVoice(msg.optJSONArray("voice"))
                serverView = serverView?.copy(voice = list)
                _view.value?.let { v -> val next = v.copy(voice = list); _view.value = next; onState?.invoke(next) }
                scope.launch { com.majlisk.app.voice.Voice.sync(list, tableId) }
            }
            "state" -> runCatching { TableView.parse(msg.getJSONObject("view")) }.onSuccess { server ->
                // خادم قديم (ما يرد بـ ack): أي حالة تعتبر رد على الحركات
                if (!serverAcks) synchronized(outbox) { outbox.clear() }
                serverView = server
                // حركتك الفورية لسا ما وصلت الخادم: تبقى ظاهرة على الحالة الجديدة (ما ترجع الورقة ليدك وتطلع ثاني)
                val shown = optimistic?.let { f -> f(server) ?: run { optimistic = null; null } } ?: server
                _view.value = shown; onState?.invoke(shown); scope.launch { com.majlisk.app.voice.Voice.sync(server.voice, tableId) }
            }
            // الخادم استلم الحركة ونفّذها (أو كانت منفّذة قبل)
            "ack" -> {
                serverAcks = true
                val mid = msg.optString("mid")
                synchronized(outbox) { outbox.removeAll { it.mid == mid } }
                // وصل التأكيد والحركة الفورية لسا معروضة = الخادم تجاهلها (مثلاً وقت مهلة الأكلة): نرجع لحالته
                if (optimisticMid == mid && optimistic != null) {
                    optimistic = null; optimisticMid = null
                    Sounds.clearLocal()
                    serverView?.let { _view.value = it; onState?.invoke(it) }
                }
            }
            // كل حدث إعلان مستقل حتى يقرأها قارئ الشاشة بالترتيب
            // أحداث الحركة الواحدة تُقرأ جملة واحدة، وتنتظر ما قبلها حتى يكتمل (لا تقطع بعضها)
            "events" -> msg.optJSONArray("events")?.let { a ->
                val events = (0 until a.length()).map { a.optString(it) }
                // المزايدة والدبل بأصوات منطوقة (حكم، صن، بس/ولا، دبل...)
                val voices = msg.optJSONArray("voices")?.let { v -> (0 until v.length()).map { v.optString(it) } }.orEmpty()
                if (voices.isNotEmpty()) Sounds.voices(voices)
                eventSound(events)
                // الانضمام والمغادرة (للطاولة وللمحادثة الصوتية): إشعار لحظي للمبصرين بس، لا ينكتب في الدردشة
                events.lastOrNull { isPresence(it) }?.let { if (!chatOpen) _toast.value = TableToast.of(com.majlisk.app.i18n.tr(it)) }
                // المزايدة والدبل: التعليق الصوتي يبيّن وش اشترى أو قال، فقارئ الشاشة ما يقرأ نصها
                // (يقول بس «دور فلان» مع تغيّر الدور)، ويبقى ما سواها مثل «ورقة الأرض لفلان»
                val spoken = if (voices.isEmpty()) events else events.filterNot { e -> BID_LINE.any { it.matches(e) } }
                if (spoken.isNotEmpty()) Announcer.announceEvent(spoken.joinToString("، "), urgent = _view.value?.ludo != null)
            }
            "joinRequest" -> scope.launch {
                val name = msg.optString("name")
                joinRequest.value = msg.optString("uid") to name
                Sounds.joinRequest()
                // قارئ الشاشة يقرأ الطلب على طول
                Announcer.announceNow("$name طلب الانضمام")
            }
            // عصا البلياردو عند غيرك وهي تتحرك
            "cue" -> cue.value = msg
            "chat" -> {
                val mode = ChatSettings.mode.value
                if (mode == ChatMode.OFF) return
                // كتمته عندك: ما تشوف كتابته
                if (Mutes.isMuted(msg.optString("uid"))) return
                val m = ChatMessage(msg.optString("uid"), msg.optString("name"), msg.optString("text"), msg.optString("uid") == myUid)
                _chat.value = (_chat.value + m).takeLast(100)
                // سطر من الطاولة نفسها (مثل الدعوات): ينكتب في الدردشة بس، لأن قارئ الشاشة قرأه من الإعلان
                if (m.uid == "system") return
                // صوت الدردشة حتى للمرسل: رجعت رسالتك من الخادم = انرسلت فعلاً
                Sounds.chat()
                if (!m.mine) {
                    if (!chatOpen) _unread.value += 1
                    _toast.value = TableToast.of("${m.name}: ${m.text}")
                    if (mode == ChatMode.READ) Announcer.announce("${m.name}: ${m.text}")
                }
            }
            "error" -> {
                val mid = msg.optString("mid").takeIf { it.isNotEmpty() }
                synchronized(outbox) { if (mid != null) outbox.removeAll { it.mid == mid } else if (!serverAcks) outbox.clear() }
                // الحركة الفورية رُفضت: ترجع الورقة ليدك
                if (optimistic != null && (mid == null || mid == optimisticMid)) {
                    optimistic = null; optimisticMid = null
                    Sounds.clearLocal()
                    serverView?.let { _view.value = it; onState?.invoke(it) }
                }
                if (resent) resent = false else Announcer.announce(msg.optString("message"))
            }
            "notice" -> TableNotice.show(msg.optString("message"))
            "tip" -> TableTip.show(msg.optString("message"))
            "kicked" -> {
                stopped = true
                val banned = msg.optBoolean("banned")
                _kicked.value = if (banned) "banned" else "kicked"
                Announcer.announce(if (banned) "حظرك مالك الطاولة" else "أخرجك مالك الطاولة")
            }
            "closed" -> {
                stopped = true
                closedHome = msg.optBoolean("home")
                TableNotice.home(msg.optString("say"))
                // طاولة مباراة بطولة: يرجع لغرفة الانتظار لو البطولة لسا شغالة، وإلا للرئيسية
                if (closedHome && _view.value?.tour != null) scope.launch { closeNow() }
                else {
                    _closed.value = true
                    if (!closedHome) Announcer.announce("أُغلقت الطاولة")
                }
            }
        }
    }

    /**
     * آخر حركة لعب انرسلت ولسا ما جا رد الخادم عليها. لو الاتصال ميت وهو يبان شغال (النت انقطع ثواني)
     * كانت الحركة تضيع: الحين لو ما وصل شي من الخادم خلال ثانيتين ونص نعيد الاتصال على طول،
     * ونعيد إرسال الحركة مع الاتصال الجديد
     */
    private data class Outgoing(val mid: String, val text: String, val at: Long)
    /** الحركات اللي انرسلت ولسا ما أكدها الخادم (ack): تنعاد بالترتيب لو انقطع الاتصال */
    private val outbox = ArrayList<Outgoing>()
    /** الخادم الجديد يرد بـ ack على كل حركة (القديم ما يرد) */
    @Volatile private var serverAcks = false
    /** أعدنا إرسال حركة: لو كانت انلعبت قبل، خطأ الخادم («ليس دورك») ما ينقرأ */
    @Volatile private var resent = false
    /** آخر حالة من الخادم (بدون اللعب الفوري): نرجع لها لو رُفضت الحركة */
    @Volatile private var serverView: TableView? = null
    /** اللعب الفوري: الحركة اللي تنعرض قبل رد الخادم، ورقمها */
    @Volatile private var optimistic: ((TableView) -> TableView?)? = null
    @Volatile private var optimisticMid: String? = null
    private var seq = 0
    private val watchdog = android.os.Handler(android.os.Looper.getMainLooper())

    fun send(msg: JSONObject) {
        val isMove = msg.has("action")
        val at = System.currentTimeMillis()
        if (isMove) {
            val mid = "${at.toString(36)}-${++seq}"
            msg.put("mid", mid)
            val text = msg.toString()
            synchronized(outbox) { outbox.add(Outgoing(mid, text, at)) }
            resent = false
            // اللعب الفوري: الورقة تطلع من يدك على طول، والخادم يأكدها بعدين
            // على المعروض الحين (فضغطتين ورا بعض على نفس الورقة ما تنلعب مرتين)
            _view.value?.let { base ->
                Optimistic.patch(base, msg)?.let { f -> f(base)?.let { shown ->
                    optimistic = f; optimisticMid = mid
                    _view.value = shown; onState?.invoke(shown)
                } }
            }
            if (local) { LocalEngine.message(text, ::localOut); return }
            val ok = ws?.takeIf { _connected.value }?.send(text) ?: false
            // ما فيه اتصال الحين: الحركة محفوظة وتنرسل أول ما يرجع
            if (!ok) { Announcer.announce("جارٍ إعادة الاتصال بالطاولة…"); return }
            // ما وصل أي شي من الخادم خلال ٥ ثوانٍ: الاتصال ميت، نعيده (والحركة تنعاد معه)
            watchdog.postDelayed({
                val waiting = synchronized(outbox) { outbox.any { it.mid == mid } }
                if (waiting && lastHeard < at) ws?.cancel()
            }, 5_000)
            return
        }
        if (local) { LocalEngine.message(msg.toString(), ::localOut); return }
        val ok = ws?.takeIf { _connected.value }?.send(msg.toString()) ?: false
        if (!ok) Announcer.announce("جارٍ إعادة الاتصال بالطاولة…")
    }

    /** حالة مضغوطة من الخادم (deflate-raw) */
    private fun inflate(data: ByteArray): String? = runCatching {
        val inf = java.util.zip.Inflater(true)
        inf.setInput(data)
        val out = java.io.ByteArrayOutputStream(data.size * 4)
        val buf = ByteArray(8192)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            out.write(buf, 0, n)
        }
        inf.end()
        out.toString("UTF-8")
    }.getOrNull()

    fun send(type: String, vararg pairs: Pair<String, Any?>) = send(jsonOf("type" to type, *pairs))

    fun stop() {
        stopped = true
        if (Tours.here === this) Tours.here = null
        com.majlisk.app.voice.KeepAlive.table(false, this)
        if (local) { localTimer.removeCallbacks(localTick); LocalEngine.close() }
        runCatching { connectivity.unregisterNetworkCallback(netCallback) }
        ws?.close(1000, null)
        scope.cancel()
    }
}

/** المزايا المفتوحة لهالحساب من الخادم: الألعاب التجريبية (تطلع في إنشاء الطاولة وتغيير اللعبة) */
/**
 * إعلان المطور: رسالة توصل لكل مستخدمي التطبيق مرة وحدة (المتصل الحين، واللي يفتح التطبيق بعدين).
 * بدون رد ولا تفاعل: تنقرأ وتنقفل بس.
 */
object Announce {
    val current = kotlinx.coroutines.flow.MutableStateFlow<Pair<Long, String>?>(null)
    private val sp get() = Prefs.app.getSharedPreferences("majlisk", 0)
    fun offer(id: Long, text: String) {
        if (id <= 0 || text.isBlank() || id <= sp.getLong("announceSeen", 0)) return
        if (current.value?.first == id) return
        current.value = id to text
        Sounds.notifyTone()
    }
    fun seen() {
        current.value?.let { sp.edit().putLong("announceSeen", it.first).apply() }
        current.value = null
    }
    suspend fun refresh() {
        runCatching { com.majlisk.app.net.Api.get("/me/announce") }.onSuccess { o ->
            o.optJSONObject("announce")?.let { offer(it.optLong("id"), it.optString("text")) }
        }
    }
    /** المطور بس (الخادم يرفض غيره). نص فاضي يمسح الإعلان */
    suspend fun send(text: String): Boolean = runCatching {
        com.majlisk.app.net.Api.post("/admin/announce", org.json.JSONObject().put("text", text)).optBoolean("ok")
    }.getOrDefault(false)
}

object Features {
    /** الخادم يعرف اللعب السريع (محفوظة آخر قيمة) */
    val quick = kotlinx.coroutines.flow.MutableStateFlow(Prefs.app.getSharedPreferences("majlisk", 0).getBoolean("quickCache", true))
    val betaGames = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
    /** هالحساب مسموح له بالخادم التجريبي (يطلع له زر التحويل في الإعدادات) */
    val staging = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** ألعاب الخادم التجريبي (الجديدة): السيرفر يرسلها بس لما يكون التطبيق متصل فيه */
    val stagingGames = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(
        // آخر قائمة وصلت (محفوظة): بدون نت تبقى الألعاب نفسها ظاهرة
        Prefs.app.getSharedPreferences("majlisk", 0).getString("stagingGamesCache", "").orEmpty().split(",").filter { it in STAGING_CARD_GAMES })
    /** إعادة المحاولة لو فشل الطلب (بالثواني) */
    private val RETRY_AFTER = longArrayOf(3, 10, 30, 60)
    private var job: kotlinx.coroutines.Job? = null
    /** في نطاق التطبيق (مو الشاشة): الخروج من الشاشة وسط الطلب ما يلغيه. وطلب جديد يلغي إعادات المحاولة القديمة */
    @Synchronized fun refresh() {
        job?.cancel()
        job = Session.scope.launch {
            for (tries in 0..RETRY_AFTER.size) {
                if (load() || tries == RETRY_AFTER.size) break
                kotlinx.coroutines.delay(RETRY_AFTER[tries] * 1000)
            }
        }
    }
    /** false = خطأ عابر (نت ضعيف): الألعاب تبقى مثل ما هي ونعيد المحاولة */
    private suspend fun load(): Boolean {
        // بدون نت: نبقي آخر قائمة محفوظة (ولما يرجع النت ينطلب من جديد)
        if (!Net.online.value) return true
        val r = runCatching { com.majlisk.app.net.Api.get("/me/features") }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        r.onSuccess { o ->
            val a = o.optJSONArray("betaGames")
            betaGames.value = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { it in BETA_GAMES }
            staging.value = o.has("staging")
            quick.value = o.optBoolean("quick")
            Prefs.app.getSharedPreferences("majlisk", 0).edit().putBoolean("quickCache", quick.value).apply()
            val g = o.optJSONArray("stagingGames")
            stagingGames.value = if (g == null) emptyList() else (0 until g.length()).map { g.optString(it) }.filter { it in STAGING_CARD_GAMES }
        }
        // انشال من القائمة (أو التجريبي رفضه): نرجعه للأساسي
        val denied = (r.exceptionOrNull() as? com.majlisk.app.net.ApiError)?.code == "staging"
        if (r.isFailure && !denied) return false
        if (denied) { staging.value = false; stagingGames.value = emptyList() }
        if (Prefs.staging && (denied || (r.isSuccess && !staging.value))) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { Server.use(false) }
        }
        Prefs.app.getSharedPreferences("majlisk", 0).edit().putString("stagingGamesCache", stagingGames.value.joinToString(",")).apply()
        return true
    }
}

/**
 * رسالة خفيفة أسفل الطاولة تطلع ثانية ونص وتختفي (مثل: فلان لم يحدث التطبيق). قارئ الشاشة يقراها على طول:
 * ننتظر لحظة لين تقفل القائمة، عشان نقل المؤشر ما يقطعها
 */
object TableTip {
    val state = MutableStateFlow<Pair<String, Long>?>(null)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    fun show(text: String) {
        if (text.isBlank()) return
        state.value = text to System.nanoTime()
        main.postDelayed({ Announcer.announceNow(text) }, 350)
    }
}

/** تنبيه يطلع على شاشة الطاولة لحظة (مثل حظر المطوّر: «أنت ممنوع من الدردشة الكتابية») */
object TableNotice {
    val state = MutableStateFlow<Pair<String, Long>?>(null)
    fun show(text: String) {
        if (text.isBlank()) return
        state.value = text to System.nanoTime()
        Announcer.announce(text)
    }

    /** انقفلت الطاولة ورجع للرئيسية: يعرف ليش (بعد لحظة، عشان ما يقطعها قارئ الشاشة وهو يقرأ الشاشة الجديدة) */
    val homeState = MutableStateFlow<Pair<String, Long>?>(null)
    fun home(text: String) {
        if (text.isBlank()) return
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ homeState.value = text to System.nanoTime(); Announcer.announce(text) }, 900)
    }
}
