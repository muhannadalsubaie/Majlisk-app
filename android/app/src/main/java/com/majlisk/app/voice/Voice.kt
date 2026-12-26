package com.majlisk.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.majlisk.app.MainActivity
import com.majlisk.app.MajliskApp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Sounds
import com.majlisk.app.model.VoiceMember
import com.majlisk.app.model.objects
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * المحادثة الصوتية للطاولة عبر Cloudflare Realtime (WebRTC) — نفس طريقة التطبيق الحالي:
 * كل شخص ينشر ميكروفونه في جلسة خاصة به، ويسحب أصوات بقية المنضمين إلى نفس الاتصال.
 * الخادم (غرفة الطاولة) يمرر الطلبات ويتحقق أن الشخص في الطاولة ويملك جلسته.
 * يبدأ الميكروفون مكتوماً دائماً (استماع فقط)، والكتم محلي دون إعادة تفاوض.
 */
object Voice {
    enum class Mode { Manual, Auto, Rejoin }
    /** reconnecting: إعادة اتصال صامتة بعد انقطاع — الزر يبقى على حاله (لا يظهر "خارج المحادثة") */
    data class State(val joined: Boolean = false, val muted: Boolean = true, val busy: Boolean = false, val reconnecting: Boolean = false)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private fun set(f: State.() -> State) { _state.value = _state.value.f() }

    private val ctx: Context get() = MajliskApp.instance
    private val lock = Mutex()
    /**
     * كل شغل الصوت (WebRTC والطلبات) على خيط خاص فيه، مو على خيط الشاشة: إنشاء الاتصال وإغلاقه يعلّق
     * لحظات، وكان يعلّق الشاشة معه (تضغط الورقة وما تنلعب) كل ما أحد دخل أو طلع من المحادثة الصوتية
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val voiceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1))
    private var tableId: String? = null
    private var myUid = ""
    private var pc: PeerConnection? = null
    private var mic: AudioTrack? = null
    private var micSource: org.webrtc.AudioSource? = null
    /** قناة بيانات صغيرة تخلّي الاتصال يقوم من أول لحظة (وأنت تسمع بس)، فتسمع الباقين بدون ما تفتح الميكروفون */
    private var keep: DataChannel? = null
    /** محاولات سحب فشلت: نعيدها بعد لحظة بدل ما ننتظر تغيّر قائمة المحادثة */
    private var pullRetries = 0
    private var sessionId: String? = null
    /** من أسحب صوته: uid:session → mid */
    private val pulled = HashMap<String, String>()
    private var members: List<VoiceMember> = emptyList()
    private var leaving = false
    /** كنت في المحادثة وما طلعت منها بنفسك: لو قطعتها مكالمة نرجعك لها بعد المكالمة */
    @Volatile private var wanted = false
    /** مكالمة (أو تطبيق ثاني) أخذت الصوت منا: نرجع للمحادثة أول ما تخلص */
    @Volatile private var interrupted = false
    private var rejoining = false
    /**
     * جلسة الصوت علقت عند الخدمة (سحب صوت لاعب ما كمل، فصارت ترفض أي طلب بعدها: «renegotiation is expected»):
     * نبدأ جلسة جديدة ونفتح المايك فيها على طول، مرة وحدة بس
     */
    private var openMicAfterRejoin = false
    /** محظور من المطوّر من فتح المايك (الخادم يقولها أول ما ينضم): يسمع بس */
    private var micBanned = false
    private var micRecovered = false
    private var lastPullRejoin = 0L
    private fun recoverMic() {
        if (micRecovered) { micRecovered = false; Announcer.announce("تعذّر فتح الميكروفون، حاول مرة أخرى"); return }
        micRecovered = true
        openMicAfterRejoin = true
        Announcer.announce("جاري إصلاح الاتصال الصوتي وفتح الميكروفون")
        rejoin()
    }
    private var autoRetries = 0
    /** قلنا له إن المحادثة انقطعت: نقول له لما ترجع */
    private var lostSaid = false
    private var missingJob: Job? = null

    private val initWebRtc by lazy {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx).createInitializationOptions())
    }
    /**
     * عزل ضوضاء الخلفية مربوط بالجهاز: أجهزة سامسونج (One UI 4 وفوق، أندرويد 12+) فيها «وضع الميكروفون»
     * في اللوحة السريعة وقت المكالمة (عادي / تركيز الصوت / كل الأصوات)، ويشتغل على تطبيقات المكالمات مثلنا.
     * فيها نطفّي عزلنا ونخلي اختيار اللاعب من الجهاز هو اللي يقرر (لو قفله ينقفل).
     * الأجهزة الثانية ما فيها مفتاح من النظام: يبقى عزل التطبيق شغال.
     */
    val deviceMicMode: Boolean =
        Build.MANUFACTURER.equals("samsung", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun makeFactory(usage: Int): PeerConnectionFactory {
        initWebRtc
        val adm = JavaAudioDeviceModule.builder(ctx)
            .setUseHardwareAcousticEchoCanceler(true)
            // الجهاز فيه «وضع الميكروفون» (عزل الصوت) من النظام: نخلي الجهاز يقرر، ما نفرض العزل
            .setUseHardwareNoiseSuppressor(!deviceMicMode)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .createAudioDeviceModule()
        return PeerConnectionFactory.builder().setAudioDeviceModule(adm).createPeerConnectionFactory()
    }
    /** مكبر الجوال: صوت اللاعبين على قناة المكالمات، فإلغاء الصدى في الجوال يلغيه من الميكروفون
     *  (وأصوات اللعبة تنتقل لنفس القناة وقت المحادثة: نفس المستوى، وما يسمعونها منك) */
    private val callFactory by lazy { makeFactory(AudioAttributes.USAGE_VOICE_COMMUNICATION) }
    /** سماعة (سلكية أو بلوتوث): ما فيه صدى، فالصوت يطلع بجودة الوسائط الكاملة (البلوتوث بجودة الأغاني لا المكالمات) */
    private val mediaFactory by lazy { makeFactory(AudioAttributes.USAGE_MEDIA) }
    /** الوضع المختار عند الانضمام: سماعة أو مكبر الجوال (يبقى طول الجلسة، وتغيّره يعيد الانضمام) */
    private var headphonesMode = false
    private val factory: PeerConnectionFactory get() = if (headphonesMode) mediaFactory else callFactory

    private suspend fun request(body: JSONObject): JSONObject = Api.post("/tables/$tableId/voice", body)
    private fun desc(d: SessionDescription) = JSONObject().put("type", d.type.canonicalForm()).put("sdp", d.description)
    private fun parseDesc(o: JSONObject?) = o?.let { SessionDescription(SessionDescription.Type.fromCanonicalForm(it.optString("type")), it.optString("sdp")) }

    /** الانضمام: جلسة استماع فقط بلا ميكروفون — لا يُطلب إذن الميكروفون حتى تفتحه بنفسك */
    fun join(id: String, uid: String, mode: Mode = Mode.Manual) {
        voiceScope.launch {
            lock.withLock {
                if (_state.value.joined || _state.value.busy) return@launch
                set { copy(busy = true) }
                tableId = id
                myUid = uid
                headphonesMode = headphones(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                try {
                    val config = PeerConnection.RTCConfiguration(listOf(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer())).apply {
                        bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
                        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                    }
                    lateinit var created: PeerConnection
                    created = factory.createPeerConnection(config, object : PeerObserver() {
                        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                            // انقطع اتصال الصوت نفسه (تغيّر الشبكة، مكالمة): نعيد الانضمام مكتومين
                            if (newState == PeerConnection.PeerConnectionState.FAILED && pc === created && _state.value.joined && !leaving) rejoin()
                        }
                    }) ?: throw ApiError("voice-failed")
                    pc = created
                    keep = created.createDataChannel("keep", DataChannel.Init())
                    val offer = created.createOfferAwait()
                    created.setLocalAwait(offer)
                    val r = request(JSONObject().put("op", "session").put("offer", desc(offer)))
                    sessionId = r.getString("sessionId")
                    micBanned = r.optString("micBanned").isNotEmpty()
                    val answer = parseDesc(r.optJSONObject("answer"))
                    if (answer != null) created.setRemoteAwait(answer)
                    // خادم قديم ما يرد على العرض: نتراجع عنه ونكمل بالطريقة السابقة
                    else runCatching { created.setLocalAwait(SessionDescription(SessionDescription.Type.ROLLBACK, "")) }
                    members = members.filter { it.uid != uid } + VoiceMember(uid, "", sessionId!!, muted = true, mic = false, blocked = false)
                    set { State(joined = true, muted = true, busy = false) }
                    wanted = true
                    audio(true)
                    autoRetries = 0
                    if (mode != Mode.Rejoin) Announcer.announce("أنت في المحادثة الصوتية، والميكروفون مغلق")
                    else if (lostSaid) Announcer.announce("رجعت للمحادثة الصوتية، والميكروفون مغلق")
                    lostSaid = false
                } catch (e: Exception) {
                    cleanup()
                    val code = (e as? ApiError)?.code
                    // الانضمام التلقائي يفشل بصمت، ويعيد المحاولة بعد قليل إن كان الخطأ عابراً
                    // كان في المحادثة وانقطع (النت طوّل): نظل نحاول لين يرجع أو يطلع بنفسه. كان يطلع بعد ٣ محاولات بدون ما يدري
                    val back = mode == Mode.Rejoin && wanted
                    val retry = mode != Mode.Manual && code != "voice-not-configured" && code != "voice-limit" && (autoRetries < 3 || back)
                    if (!retry) set { copy(reconnecting = false) }
                    if (retry) {
                        autoRetries++
                        val wait = 5000L * autoRetries.coerceAtMost(4)
                        if (back && autoRetries == 2 && !lostSaid) { lostSaid = true; Announcer.announce("انقطعت المحادثة الصوتية، جاري إرجاعك لها") }
                        voiceScope.launch { delay(wait); if (!_state.value.joined && tableId == id && (mode != Mode.Rejoin || wanted)) join(id, uid, mode) }
                    }
                    if (mode == Mode.Manual) Announcer.announce(when (code) {
                        "voice-not-configured" -> "المحادثة الصوتية غير مفعّلة بعد"
                        "voice-limit" -> "المحادثة الصوتية وصلت لحدها هذا الشهر، وترجع بداية الشهر الجاي"
                        // رمز الخطأ آخر الرسالة: يعرّفنا وش صار بالضبط لو تكرر
                        else -> "تعذّر الانضمام للمحادثة الصوتية، حاول مرة أخرى. رمز الخطأ: ${errCode(e)}"
                    })
                    return@launch
                }
            }
            sync(members)
            // بعد جلسة جديدة بسبب تعليق الجلسة القديمة: نفتح المايك اللي طلبه
            if (mode == Mode.Rejoin && openMicAfterRejoin) { openMicAfterRejoin = false; setMuted(false) }
        }
    }

    /** رمز قصير للخطأ: رمز الخادم، أو نوع الخطأ في الجهاز (مثل فشل الاتصال الصوتي نفسه) */
    private fun errCode(e: Exception): String =
        (e as? ApiError)?.code ?: (e.javaClass.simpleName.ifEmpty { "error" } + (e.message?.take(40)?.let { " $it" } ?: ""))

    fun leave(quiet: Boolean = false) {
        wanted = false
        interrupted = false
        lostSaid = false
        if (_state.value.joined) leaving = true else set { copy(reconnecting = false) }
        voiceScope.launch {
            lock.withLock {
                try {
                    if (!_state.value.joined) return@launch
                    runCatching { request(JSONObject().put("op", "leave")) }
                    cleanup()
                    if (!quiet) Announcer.announce("أنت خارج المحادثة الصوتية")
                } finally { leaving = false }
            }
        }
    }

    /** عند الخروج من شاشة الطاولة: نغادر المحادثة بهدوء */
    fun dispose() { leave(quiet = true); tableId = null }

    /** فتح/كتم الميكروفون. أول فتح يطلب إذن الميكروفون وينشره في الجلسة */
    fun setMuted(muted: Boolean) {
        if (!_state.value.joined) return
        // كتمه مالك الطاولة (أو حظره المطوّر من الصوت): لا يستطيع فتح الميكروفون
        if (!muted && members.find { it.uid == myUid }?.blocked == true) {
            Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين"); return
        }
        mic?.let { track ->
            if (muted) {
                // القفل فوري
                track.setEnabled(false)
                set { copy(muted = true) }
                setTalking(false)
                com.majlisk.app.data.Sounds.micToggle(false)
                Announcer.announce("الميكروفون مغلق")
                voiceScope.launch { runCatching { request(JSONObject().put("op", "mute").put("sessionId", sessionId).put("muted", true)) } }
                return
            }
            // الفتح فوري: المحظور من المطوّر عرفناه من أول ما انضم (والمكتوم من المالك فوق)، فما ننتظر الخادم
            if (micBanned) { com.majlisk.app.data.TableNotice.show("أنت ممنوع من المحادثة الصوتية"); return }
            track.setEnabled(true)
            set { copy(muted = false) }
            setTalking(true)
            com.majlisk.app.data.Sounds.micToggle(true)
            Announcer.announce("الميكروفون مفتوح")
            // نبلّغ الخادم بالخلفية (عشان البقية يشوفونه فاتح)
            voiceScope.launch {
                val err = runCatching { request(JSONObject().put("op", "mute").put("sessionId", sessionId).put("muted", false)) }.exceptionOrNull() ?: run { micRecovered = false; return@launch }
                val code = (err as? ApiError)?.code
                if (code == "voice-banned" || code == "voice-blocked") {
                    // انحظر أو انكتم بعد ما انضم: نقفله على طول
                    track.setEnabled(false); set { copy(muted = true) }; setTalking(false)
                    if (code == "voice-banned") { micBanned = true; com.majlisk.app.data.TableNotice.show("أنت ممنوع من المحادثة الصوتية") }
                    else Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين")
                    return@launch
                }
                // الخادم ما عرف جلستنا (تغيّرت): البقية ما يسمعونه، فجلسة جديدة ونفتح المايك فيها.
                // انقطاع نت عابر: المايك يبقى مفتوح
                if (code == "bad-session" || code == "not-a-member") recoverMic()
            }
            return
        }
        if (muted) return
        if (micBanned) { com.majlisk.app.data.TableNotice.show("أنت ممنوع من المحادثة الصوتية"); return }
        voiceScope.launch {
            lock.withLock {
                val conn = pc ?: return@launch
                if (sessionId == null || mic != null) return@launch
                set { copy(busy = true) }
                try {
                    val granted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { MainActivity.current?.requestMicPermission() ?: false }
                    if (!granted) {
                        set { copy(busy = false, muted = true) }
                        Announcer.announce("لم يُسمح باستخدام الميكروفون. فعّله من إعدادات الجهاز للتطبيق")
                        return@launch
                    }
                    // تنقية صوت الميكروفون (مثل الآيفون): إلغاء الضجيج المحيط، وفلتر الطنين، وتوازن المستوى، وإلغاء الصدى.
                    // إلغاء الضجيج من التطبيق بس في الأجهزة اللي ما فيها «وضع الميكروفون» من النظام
                    val source = factory.createAudioSource(MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", (!deviceMicMode).toString()))
                        listOf("googHighpassFilter", "googAutoGainControl", "googEchoCancellation")
                            .forEach { mandatory.add(MediaConstraints.KeyValuePair(it, "true")) }
                    })
                    micSource = source
                    val track = factory.createAudioTrack("mic", source)
                    mic = track
                    val tx = conn.addTransceiver(track, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY))
                    val offer = VoiceSaver.sdp(conn.createOfferAwait())
                    conn.setLocalAwait(offer)
                    val r = request(JSONObject().put("op", "publish").put("sessionId", sessionId).put("offer", desc(offer)).put("mid", tx.mid))
                    // الخادم أنشأ جلسة جديدة (انتهت جلسة الاستماع لخمولها)
                    r.optString("sessionId").takeIf { it.isNotEmpty() }?.let { sessionId = it }
                    conn.setRemoteAwait(VoiceSaver.sdp(parseDesc(r.getJSONObject("answer"))!!))
                    VoiceSaver.capBitrate(tx.sender)
                    set { copy(muted = false, busy = false) }
                    setTalking(true)
                    com.majlisk.app.data.Sounds.micToggle(true)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { MainActivity.current?.requestNotificationsOnce() }
                    background(on = true, withMic = true)
                    micRecovered = false
                    Announcer.announce("الميكروفون مفتوح")
                } catch (e: Exception) {
                    // يُتخلَّص منه مع الاتصال عند المغادرة؛ هنا نوقفه فقط
                    mic?.setEnabled(false); mic = null
                    set { copy(busy = false, muted = true) }
                    // حظر المطوّر من المحادثة الصوتية: رسالة واضحة على الشاشة
                    val code = (e as? ApiError)?.code
                    if (code == "voice-banned") { micBanned = true; com.majlisk.app.data.TableNotice.show("أنت ممنوع من المحادثة الصوتية") }
                    else if (code == "voice-blocked") Announcer.announce("مايكك مقفول، ما تقدر تفتحه الحين")
                    // غالباً الجلسة علقت عند الخدمة: جلسة جديدة ونعيد المحاولة مرة وحدة
                    else recoverMic()
                }
            }
        }
    }

    /** تغيّر الكتم الشخصي: نسكّر صوت المكتوم أو نرجع نسحبه */
    fun refreshMutes() { sync(members) }

    /** يطابق الأصوات المسحوبة مع قائمة المنضمين: يسحب الجدد ويغلق من غادر */
    fun sync(list: List<VoiceMember>, table: String? = null) {
        if (table != null && table != tableId) return
        // نفس القائمة: ما تغيّر شي (إلا لو فيه سحب فشل ينتظر إعادة المحاولة)
        if (table != null && list == members && pullRetries == 0) return
        members = list
        val s = _state.value
        if (!s.joined || s.busy) return
        // لسنا في قائمة الخادم: قد تكون حالة قديمة وصلت قبل تسجيل انضمامنا، أو أخرجنا الخادم فعلاً.
        // نتحقق بعد مهلة من آخر قائمة وصلت، ثم نعود مكتومين.
        if (members.none { it.uid == myUid }) {
            if (!leaving && missingJob == null) missingJob = voiceScope.launch {
                delay(4000)
                missingJob = null
                val st = _state.value
                if (st.joined && !st.busy && !leaving && members.none { it.uid == myUid }) rejoin()
            }
            return
        }
        missingJob?.cancel(); missingJob = null
        // كتمني المالك (أو حظرني المطوّر من الصوت) وميكروفوني مفتوح: نغلقه فوراً
        if (members.find { it.uid == myUid }?.blocked == true && mic != null && !s.muted) {
            mic?.setEnabled(false)
            set { copy(muted = true) }
            setTalking(false)
            Announcer.announce("انقفل مايكك في المحادثة الصوتية")
        }
        voiceScope.launch {
            lock.withLock {
                val conn = pc ?: return@launch
                if (sessionId == null) return@launch
                // المفتاح uid + الجلسة: من أعاد الانضمام بجلسة جديدة نسحب صوته من جديد
                val others = members.filter { it.uid != myUid && it.mic && !it.blocked && !com.majlisk.app.data.Mutes.isMuted(it.uid) }.associateBy { "${it.uid}:${it.sessionId}" }
                val gone = pulled.keys.filter { it !in others }
                if (gone.isNotEmpty()) {
                    val mids = gone.mapNotNull { pulled.remove(it) }
                    runCatching { request(JSONObject().put("op", "close").put("sessionId", sessionId).put("mids", org.json.JSONArray(mids))) }
                }
                var failed = false
                // الخدمة تبي الاتصال قايم قبل ما نسحب أي صوت («Session appears to be disconnected»): ننتظره شوي
                repeat(25) { if (conn.connectionState() != PeerConnection.PeerConnectionState.CONNECTED) delay(200) }
                for ((key, m) in others) {
                    if (key in pulled) continue
                    try {
                        // السحب: الخدمة ترسل عرض (مكان صوته) ونرد بجواب. أي عرض يرجع نجاوب عليه (حتى لو ما قالت لازم)
                        val r = request(JSONObject().put("op", "pull").put("sessionId", sessionId).put("uid", m.uid))
                        r.optString("sessionId").takeIf { it.isNotEmpty() }?.let { sessionId = it }
                        val mid = r.optJSONArray("tracks").objects().firstOrNull()?.optString("mid")?.takeIf { it.isNotEmpty() }
                        if (mid == null) { failed = true; continue }
                        val offer = runCatching { parseDesc(r.optJSONObject("sessionDescription")) }.getOrNull()
                        if (offer != null && offer.type == SessionDescription.Type.OFFER) {
                            conn.setRemoteAwait(offer)
                            val answer = conn.createAnswerAwait()
                            conn.setLocalAwait(answer)
                            request(JSONObject().put("op", "renegotiate").put("sessionId", sessionId).put("answer", desc(answer)))
                        }
                        // ما نحسبه مسحوباً إلا بعد ما ينجح كله: لو فشل نعيد المحاولة
                        pulled[key] = mid
                    } catch (_: Exception) { failed = true }
                }
                if (failed && pullRetries < 5) {
                    pullRetries++
                    voiceScope.launch { delay(3000); if (_state.value.joined) sync(members) }
                } else if (!failed) pullRetries = 0
                else if (System.currentTimeMillis() - lastPullRejoin > 120_000) {
                    // ٥ محاولات فشلت: الجلسة علقت عند الخدمة، نبدأ جلسة جديدة (مرة كل دقيقتين بالكثير)
                    lastPullRejoin = System.currentTimeMillis()
                    pullRetries = 0
                    // كان مايكه مفتوح: يرجع مفتوح في الجلسة الجديدة
                    openMicAfterRejoin = mic != null && !_state.value.muted
                    rejoin()
                }
            }
        }
    }

    /** بعد مكالمة هاتفية قد ينقطع اتصال الصوت: نصلحه عند العودة للتطبيق */
    fun onResume() {
        if (interrupted) { resumeAfterCall(); return }
        val s = _state.value
        if (!s.joined || s.busy) return
        val st = pc?.connectionState()
        if (pc == null || st == PeerConnection.PeerConnectionState.FAILED || st == PeerConnection.PeerConnectionState.CLOSED) rejoin()
    }

    /** في مكالمة الحين: ما نرجع للمحادثة وسطها (كانت تاخذ الصوت من المكالمة)، ننتظر لين تخلص */
    private fun inPhoneCall(): Boolean {
        val m = (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode
        return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_RINGTONE || (m == AudioManager.MODE_IN_COMMUNICATION && !audioOn)
    }

    /** خلصت المكالمة: نرجعك للمحادثة الصوتية (الميكروفون مقفل) */
    private fun resumeAfterCall() {
        if (!interrupted) return
        if (inPhoneCall()) return
        interrupted = false
        if (!wanted || leaving || tableId == null) return
        voiceScope.launch {
            // نعطي الجوال لحظة يرجع الصوت من المكالمة
            delay(1200)
            if (!wanted || leaving) return@launch
            rejoin(force = true)
            Announcer.announce("رجعت للمحادثة الصوتية، والميكروفون مغلق")
        }
    }

    private fun rejoin(force: Boolean = false) {
        if (rejoining || leaving) return
        if (inPhoneCall()) { interrupted = true; return }
        val id = tableId ?: return
        if (force) interrupted = false
        rejoining = true
        set { copy(reconnecting = true) }
        voiceScope.launch {
            lock.withLock { cleanup() }
            join(id, myUid, Mode.Rejoin)
            delay(1000)
            rejoining = false
        }
    }

    private fun cleanup() {
        missingJob?.cancel(); missingJob = null
        pulled.clear()
        keep?.let { runCatching { it.close(); it.dispose() } }
        keep = null
        // الاتصال أولاً ثم الميكروفون ومصدره (المكتبة لا تتخلص من المسار المضاف بنفسها)
        pc?.let { runCatching { it.dispose() } }
        pc = null
        mic?.let { runCatching { it.dispose() } }
        mic = null
        micSource?.let { runCatching { it.dispose() } }
        micSource = null
        sessionId = null
        audio(false)
        background(on = false, withMic = false)
        set { State(reconnecting = reconnecting) }
    }

    // ───── الصوت في الجهاز ─────

    private var focus: AudioFocusRequest? = null
    private var savedMode = AudioManager.MODE_NORMAL

    /**
     * أثناء المحادثة: إذا فيه سماعة موصولة (سلكية أو USB أو بلوتوث) يطلع الصوت منها،
     * وإلا من مكبر الجهاز (لا السماعة الصغيرة). ونتابع توصيل السماعة وفصلها أثناء المحادثة.
     * ونمسك تركيز الصوت ونطلب ألا يخفضنا النظام حين يتكلم TalkBack، فيبقى صوت اللاعبين بنفس المستوى.
     */
    private fun route(am: AudioManager) {
        if (headphonesMode) {
            // سماعة: الوضع العادي بجودة الوسائط الكاملة (سلكية، أو بلوتوث بجودة الأغاني والميكروفون من الجوال)
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice() else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
            am.mode = AudioManager.MODE_NORMAL
            Sounds.callMode(false)
            return
        }
        // الميكروفون مفتوح: وضع المكالمات عشان إلغاء الصدى يشتغل صح، وأصوات اللعبة على نفس القناة (انظر Sounds.callMode).
        // الميكروفون مقفول: الوضع العادي ومؤثرات اللعبة على قناة اللعبة بمستواها الكامل
        // (في وضع المكالمات بدون تسجيل الميكروفون كان الجوال يخفض المؤثرات كثير، وترجع تعلى بس لما تفتح الميكروفون)
        Sounds.callMode(talking)
        am.mode = if (talking) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
        if (Build.VERSION.SDK_INT >= 31) {
            val devices = am.availableCommunicationDevices
            val order = listOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            )
            order.firstNotNullOfOrNull { t -> devices.firstOrNull { it.type == t } }?.let { am.setCommunicationDevice(it) }
        } else {
            @Suppress("DEPRECATION")
            val headset = am.isWiredHeadsetOn || am.isBluetoothScoOn || am.isBluetoothA2dpOn
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = !headset
        }
    }


    /** الميكروفون مفتوح (نحتاج وضع المكالمات لإلغاء الصدى) */
    private var talking = false
    private fun setTalking(on: Boolean) {
        talking = on
        if (audioOn) route(ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
    }

    /** وصّلت سماعة أو فصلتها أثناء المحادثة: لو تغيّر النوع (سماعة ↔ مكبر) نعيد الانضمام بالوضع المناسب، وإلا نعيد اختيار المخرج */
    private val deviceWatch = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = devicesChanged()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = devicesChanged()
    }
    private fun devicesChanged() {
        if (!audioOn) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (headphones(am) != headphonesMode) rejoin() else route(am)
    }

    /** سماعة موصولة: سلكية أو USB أو بلوتوث */
    private fun headphones(am: AudioManager) = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type in setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }
    private var audioOn = false

    private fun audio(on: Boolean) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (on) {
            savedMode = am.mode
            audioOn = true
            talking = false
            route(am)
            runCatching { am.registerAudioDeviceCallback(deviceWatch, android.os.Handler(android.os.Looper.getMainLooper())) }
            if (Build.VERSION.SDK_INT >= 26 && focus == null) {
                focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setWillPauseWhenDucked(true)
                    // مكالمة أخذت الصوت: نتذكر، ولما يرجع الصوت (أو ترجع للتطبيق) نرجعك للمحادثة
                    .setOnAudioFocusChangeListener { change ->
                        when (change) {
                            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (inPhoneCall()) interrupted = true
                            AudioManager.AUDIOFOCUS_GAIN -> resumeAfterCall()
                        }
                    }
                    .build()
                    .also { am.requestAudioFocus(it) }
            }
            background(on = true, withMic = false)
        } else {
            audioOn = false
            talking = false
            Sounds.callMode(false)
            runCatching { am.unregisterAudioDeviceCallback(deviceWatch) }
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice() else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
            am.mode = savedMode
            if (Build.VERSION.SDK_INT >= 26) focus?.let { am.abandonAudioFocusRequest(it) }
            focus = null
        }
    }

    /** تشغيل المحادثة في الخلفية (خدمة أمامية بإشعار ثابت) أو إيقافها */
    private fun background(on: Boolean, withMic: Boolean) = KeepAlive.voice(on, withMic)
}

// ───── مساعدات WebRTC ─────

private open class SdpAdapter : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(p0: String?) {}
    override fun onSetFailure(p0: String?) {}
}

private suspend fun PeerConnection.createOfferAwait(): SessionDescription = suspendCancellableCoroutine { c ->
    createOffer(object : SdpAdapter() {
        override fun onCreateSuccess(p0: SessionDescription?) { c.resume(p0!!) }
        override fun onCreateFailure(p0: String?) { c.resumeWithException(ApiError("sdp")) }
    }, MediaConstraints())
}

private suspend fun PeerConnection.createAnswerAwait(): SessionDescription = suspendCancellableCoroutine { c ->
    createAnswer(object : SdpAdapter() {
        override fun onCreateSuccess(p0: SessionDescription?) { c.resume(p0!!) }
        override fun onCreateFailure(p0: String?) { c.resumeWithException(ApiError("sdp")) }
    }, MediaConstraints())
}

private suspend fun PeerConnection.setLocalAwait(d: SessionDescription): Unit = suspendCancellableCoroutine { c ->
    setLocalDescription(object : SdpAdapter() {
        override fun onSetSuccess() { c.resume(Unit) }
        override fun onSetFailure(p0: String?) { c.resumeWithException(ApiError("sdp")) }
    }, d)
}

private suspend fun PeerConnection.setRemoteAwait(d: SessionDescription): Unit = suspendCancellableCoroutine { c ->
    setRemoteDescription(object : SdpAdapter() {
        override fun onSetSuccess() { c.resume(Unit) }
        override fun onSetFailure(p0: String?) { c.resumeWithException(ApiError("sdp")) }
    }, d)
}

/** الأصوات الواردة تُشغَّل تلقائياً عبر مكتبة WebRTC (لا نحتاج أكثر من مراقبة الاتصال) */
private open class PeerObserver : PeerConnection.Observer {
    override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
    override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
    override fun onIceConnectionReceivingChange(p0: Boolean) {}
    override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
    override fun onIceCandidate(p0: org.webrtc.IceCandidate?) {}
    override fun onIceCandidatesRemoved(p0: Array<out org.webrtc.IceCandidate>?) {}
    override fun onAddStream(p0: MediaStream?) {}
    override fun onRemoveStream(p0: MediaStream?) {}
    override fun onDataChannel(p0: org.webrtc.DataChannel?) {}
    override fun onRenegotiationNeeded() {}
    override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
}

/**
 * توفير استهلاك الصوت (يقلل فاتورة خادم الصوت تقريباً 75%):
 * - DTX: الساكت ما يرسل صوت (إشارة صغيرة كل شوي بس)، ولما يتكلم يرجع الإرسال فوراً. السماع ما يتأثر.
 * - جودة 24 كيلوبت للكلام بدل الافتراضي (حوالي 32 + زيادات).
 * للرجوع للإعدادات السابقة: ENABLED = false
 */
object VoiceSaver {
    const val ENABLED = true
    const val MAX_BITRATE_BPS = 24_000

    fun sdp(d: SessionDescription): SessionDescription =
        if (!ENABLED) d else SessionDescription(d.type, munge(d.description))

    /** يضيف usedtx و maxaveragebitrate لسطر fmtp حق Opus */
    fun munge(sdp: String): String {
        val pt = Regex("a=rtpmap:(\\d+) opus/48000", RegexOption.IGNORE_CASE).find(sdp)?.groupValues?.get(1) ?: return sdp
        val nl = if (sdp.contains("\r\n")) "\r\n" else "\n"
        return sdp.split(nl).joinToString(nl) { line ->
            if (!line.startsWith("a=fmtp:$pt ")) line
            else {
                val l = line.replace(Regex(";?usedtx=\\d"), "").replace(Regex(";?maxaveragebitrate=\\d+"), "")
                l + ";usedtx=1;maxaveragebitrate=$MAX_BITRATE_BPS"
            }
        }
    }

    fun capBitrate(sender: org.webrtc.RtpSender?) {
        if (!ENABLED || sender == null) return
        runCatching {
            val p = sender.parameters
            p.encodings.forEach { it.maxBitrateBps = MAX_BITRATE_BPS }
            sender.setParameters(p)
        }
    }
}
