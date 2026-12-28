package com.majlisk.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.net.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** ملف اللاعب: يُقرأ مباشرة من Firestore (الكتابة من الخادم فقط) */
data class Profile(
    val username: String = "",
    /** null حتى يُنشئ الخادم ملف اللاعب */
    val coins: Long? = null,
    val loaded: Boolean = false,
    val unlimited: Boolean = false,
    /** الباقة الاحترافية: متى تنتهي (0 = مو مشترك). يكتبه الخادم بعد التحقق من المتجر أو الهدية */
    val proUntil: Long = 0,
    /** الباقة الاحترافية ظاهرة لهالحساب (تجربة: مجرّبين محددين لين تنفتح للكل) */
    val proAccess: Boolean = false,
    /** حساب المطوّر (يستقبل تذاكر الدعم) */
    val dev: Boolean = false,
    /** فريق الدعم (مع المطور): يشوفون كل التذاكر ويردون عليها ويقفلونها */
    val support: Boolean = false,
    /** نسخة الشروط والأحكام وسياسة الخصوصية اللي وافق عليها (0 = ما وافق بعد) */
    val terms: Int = 0,
) {
    val isPro: Boolean get() = proUntil > System.currentTimeMillis()
}

/** المستخدم الحالي ورصيده، ويتحدثان فور أي تغيير */
object Session {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val auth = FirebaseAuth.getInstance()

    private val _user = MutableStateFlow(auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user
    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile

    private var doc: ListenerRegistration? = null

    /** وضع العرض (نسخة التطوير فقط، لصور المتجر): ملف لاعب ثابت بدون حساب */
    @Volatile var demo = false
        private set
    fun demoProfile(p: Profile) { demo = true; _profile.value = p }

    /** تشخيص: الدخول ضاع بدون ما يضغط اللاعب «تسجيل الخروج» — نرسل السبب لسجل الخادم (بدون بيانات شخصية) */
    private fun reportLost(what: String, detail: String = "") {
        scope.launch {
            runCatching { Api.postPublic("/diag/auth", com.majlisk.app.net.jsonOf("device" to Prefs.deviceId, "what" to what, "detail" to detail.replace(Regex("\\S+@\\S+"), "*"))) }
        }
    }

    /** تشخيص: هل ملف دخول Firebase موجود، ومتى نُزّل التطبيق وتحدّث (يكشف لو أعيد تثبيته) */
    private fun startInfo(): String = runCatching {
        val c = Prefs.app
        val dir = java.io.File(c.applicationInfo.dataDir, "shared_prefs")
        val fb = dir.listFiles()?.filter { it.name.startsWith("com.google.firebase.auth") }.orEmpty()
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        val fmt = java.text.SimpleDateFormat("MM-dd'T'HH:mm", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        "fbfiles=${fb.size} fbsize=${fb.sumOf { it.length() }} install=${fmt.format(pi.firstInstallTime)} update=${fmt.format(pi.lastUpdateTime)} ver=${pi.versionName} sdk=${android.os.Build.VERSION.SDK_INT}"
    }.getOrElse { "info-failed ${it.javaClass.simpleName}" }

    init {
        // فتحنا التطبيق والحساب مو موجود، مع إنه كان مسجل وما ضغط «تسجيل الخروج»
        if (auth.currentUser == null && Prefs.lastUid != null && !Prefs.manualSignOut) reportLost("no-user-on-start", startInfo())
        // الحساب موجود: نتأكد إن تجديد الدخول يشتغل، ولو فشل نسجّل السبب
        auth.currentUser?.let { u ->
            u.getIdToken(true).addOnFailureListener { e ->
                val code = (e as? com.google.firebase.auth.FirebaseAuthException)?.errorCode.orEmpty()
                reportLost("refresh-failed", "${e.javaClass.simpleName} $code ${e.message.orEmpty()}")
            }
        }
        auth.addAuthStateListener { a ->
            if (demo) return@addAuthStateListener
            val u = a.currentUser
            if (u != null) {
                Prefs.lastUid = u.uid; Prefs.manualSignOut = false
                Prefs.googleAuto = u.providerData.any { it.providerId == "google.com" }
                if (Prefs.deviceKeyUid != u.uid || Prefs.deviceKey == null) issueDeviceKey(u.uid)
            }
            else if (Prefs.lastUid != null && !Prefs.manualSignOut) { reportLost("signed-out-while-open"); Prefs.lastUid = null }
            if (u?.uid == _user.value?.uid && doc != null) return@addAuthStateListener
            _user.value = u
            doc?.remove()
            doc = null
            if (u == null) { _profile.value = null; return@addAuthStateListener }
            // بدون نت: آخر ملف لاعب محفوظ في الجوال (الاسم والاشتراك وتاريخ انتهائه) فيفتح التطبيق عادي
            _profile.value = cachedProfile(u.uid) ?: Profile()
            // الخادم ينشئ ملف اللاعب مع العملات الترحيبية عند أول دخول، ويمنح الهدايا لمرة واحدة
            scope.launch {
                runCatching { Api.post("/profile/ensure") }.onSuccess {
                    val gift = it.optInt("gift")
                    if (gift > 0) Announcer.announce("هدية: أُضيفت $gift عملة إلى رصيدك")
                }
            }
            doc = FirebaseFirestore.getInstance().collection("users").document(u.uid).addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                // نسخة الجوال بدون الملف (ما فيه نت): نبقي المحفوظ
                if (snap.metadata.isFromCache && !snap.exists()) return@addSnapshotListener
                _profile.value = Profile(
                    username = snap.getString("username").orEmpty(),
                    coins = snap.getLong("coins") ?: snap.getDouble("coins")?.toLong(),
                    loaded = snap.exists(),
                    unlimited = snap.getBoolean("unlimited") == true,
                    proUntil = snap.getLong("proUntil") ?: 0L,
                    proAccess = snap.getBoolean("proAccess") == true,
                    dev = snap.getBoolean("dev") == true,
                    support = snap.getBoolean("support") == true,
                    terms = (snap.getLong("terms") ?: 0L).toInt(),
                ).also { if (it.loaded) saveProfile(u.uid, it) }
            }
        }
    }

    /** ملف اللاعب محفوظ في الجوال (للعب بدون نت): مشترك أو لا، والاشتراك يتقفل عند تاريخ انتهائه حتى بدون نت */
    private fun saveProfile(uid: String, p: Profile) {
        val o = org.json.JSONObject().put("uid", uid).put("username", p.username).put("coins", p.coins ?: -1)
            .put("unlimited", p.unlimited).put("proUntil", p.proUntil).put("proAccess", p.proAccess).put("terms", p.terms)
        Prefs.app.getSharedPreferences("majlisk", 0).edit().putString("profileCache", o.toString()).apply()
    }
    private fun cachedProfile(uid: String): Profile? = runCatching {
        val o = org.json.JSONObject(Prefs.app.getSharedPreferences("majlisk", 0).getString("profileCache", null) ?: return null)
        if (o.optString("uid") != uid) return null
        Profile(
            username = o.optString("username"), coins = o.optLong("coins", -1).takeIf { it >= 0 }, loaded = true,
            unlimited = o.optBoolean("unlimited"), proUntil = o.optLong("proUntil"), proAccess = o.optBoolean("proAccess"),
            terms = o.optInt("terms"),
        )
    }.getOrNull()

    /** الدخول ضاع بدون «تسجيل الخروج» وكان بحساب Google: نرجّعه بنفس الحساب بدون ما يختار */
    val canAutoGoogle get() = Prefs.googleAuto && !Prefs.manualSignOut

    fun autoGoogleResult(ok: Boolean, detail: String) = reportLost(if (ok) "auto-google-ok" else "auto-google-failed", detail)

    /** مفتاح جديد لهالجوال من الخادم (لو فشل نحاول المرة الجاية) */
    private fun issueDeviceKey(uid: String) {
        scope.launch {
            runCatching {
                val body = com.majlisk.app.net.jsonOf()
                Prefs.deviceKey?.let { body.put("old", it) }
                val k = Api.post("/auth/device-key", body).getString("key")
                if (auth.currentUser?.uid == uid) { Prefs.deviceKey = k; Prefs.deviceKeyUid = uid }
            }
        }
    }

    /** الدخول ضاع لحاله (ما ضغط «تسجيل الخروج») وعندنا مفتاح الجوال: نرجّعه بنفس الحساب بدون كلمة سر */
    val canKeyRestore get() = Prefs.deviceKey != null && !Prefs.manualSignOut

    suspend fun restoreWithKey(): Boolean {
        val key = Prefs.deviceKey ?: return false
        return try {
            val token = Api.postPublic("/auth/restore", com.majlisk.app.net.jsonOf("key" to key)).getString("token")
            auth.signInWithCustomToken(token).await()
            reportLost("key-restore-ok")
            true
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // المفتاح انلغى أو الحساب انحذف: ما نحاول فيه مرة ثانية
            if ((e as? com.majlisk.app.net.ApiError)?.code == "no-key") { Prefs.deviceKey = null; Prefs.deviceKeyUid = null }
            reportLost("key-restore-failed", "${e.javaClass.simpleName} ${(e as? com.majlisk.app.net.ApiError)?.code.orEmpty()}")
            false
        }
    }

    fun signOut() {
        // مفتاح الجوال ينلغي عند الخادم: ما يرجع الدخول لحاله بعد «تسجيل الخروج»
        Prefs.deviceKey?.let { k -> scope.launch { runCatching { Api.postPublic("/auth/device-key/revoke", com.majlisk.app.net.jsonOf("key" to k)) } } }
        Prefs.deviceKey = null; Prefs.deviceKeyUid = null
        // دخولك الجاي على هالجوال يرجّعه جوال الحساب
        Prefs.claimedUid = null
        Prefs.manualSignOut = true
        Prefs.googleAuto = false
        auth.signOut()
    }
}
