package com.majlisk.app.net

import com.google.firebase.auth.FirebaseAuth
import com.majlisk.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** خطأ من الخادم: code هو رمز الخطأ (مثل not-enough-coins) */
/** خطأ من الخادم: الرمز، والرسالة (لو الخادم أرسل نص يوضح السبب) */
open class ApiError(val code: String, val serverMessage: String = "") : Exception(code)
/** ما وصل الخادم (النت أو حجب): نفس «network» للواجهة، ومعه السبب */
class NetError(val io: IOException) : ApiError("network")

object Api {
    /** الخادم الحالي: الأساسي أو التجريبي السري (يتغير من الإعدادات) */
    val BASE: String get() = if (com.majlisk.app.data.Prefs.staging) com.majlisk.app.data.Server.stagingAPI else com.majlisk.app.data.Server.mainAPI
    /** الموقع (الخصوصية، الدليل…) دايماً من الخادم الأساسي */
    val SITE: String get() = com.majlisk.app.data.Server.mainAPI.removeSuffix("/api")

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        // نسخة التطبيق: الخادم العام يفتح الأشياء الجديدة (الألعاب الجديدة والبطولات) لهالنسخة وما بعدها بس
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("X-App-Gen", APP_GEN).build()) }
        .build()

    /** فحص سريع للعنوان (هل يوصل؟) */
    val probeHttp: OkHttpClient by lazy { http.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).callTimeout(8, TimeUnit.SECONDS).build() }

    /** الخطأ صار قبل ما يوصل الطلب للخادم (حجب أو عنوان ما ينحل): آمن نعيده على العنوان الثاني */
    fun beforeSend(e: Throwable): Boolean = e is java.net.UnknownHostException || e is java.net.ConnectException ||
        e is java.net.NoRouteToHostException || e is javax.net.ssl.SSLException ||
        (e is java.net.SocketTimeoutException && e.message.orEmpty().contains("connect", ignoreCase = true))

    const val APP_GEN = "4"

    private val JSON = "application/json".toMediaType()

    suspend fun token(): String {
        val user = FirebaseAuth.getInstance().currentUser ?: throw ApiError("unauthenticated")
        // خدمات Google Play لو معلّقة في الجوال: ما ننتظر للأبد (الزر يقعد غير مفعّل بدون رسالة)
        return kotlinx.coroutines.withTimeoutOrNull(20_000) { user.getIdToken(false).await().token } ?: throw ApiError("network")
    }

    /** طلب POST بتوكن المستخدم الحالي */
    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject =
        send(path, body, token())

    /** طلب بلا تسجيل دخول (مثل فحص توفر اسم المستخدم) */
    suspend fun postPublic(path: String, body: JSONObject = JSONObject()): JSONObject =
        send(path, body, null)

    suspend fun get(path: String): JSONObject {
        val req = Request.Builder().url(BASE + path).header("Authorization", "Bearer ${token()}").build()
        return execute(req)
    }

    /** ملف (صورة) بتوكن المستخدم: null لو ما انجاب */
    suspend fun bytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(BASE + path).header("Authorization", "Bearer ${token()}").build()
            http.newCall(req).await().use { if (it.isSuccessful) it.body?.bytes() else null }
        }.getOrNull()
    }

    private suspend fun send(path: String, body: JSONObject, token: String?): JSONObject {
        val b = Request.Builder().url(BASE + path).post(body.toString().toRequestBody(JSON))
        if (token != null) b.header("Authorization", "Bearer $token")
        return execute(b.build())
    }

    private suspend fun execute(req0: Request): JSONObject = withContext(Dispatchers.IO) {
        val base = com.majlisk.app.data.Server.mainAPI
        val res = try { http.newCall(req0).await() } catch (n: NetError) {
            val e = n.io
            // العنوان محجوب في بلد اللاعب: نتحول للعنوان الثاني ونعيد الطلب مرة
            val url = req0.url.toString()
            if (com.majlisk.app.data.Prefs.staging || !url.startsWith(base) || !beforeSend(e) || !com.majlisk.app.data.Server.failover(base)) throw n
            http.newCall(req0.newBuilder().url(com.majlisk.app.data.Server.mainAPI + url.removePrefix(base)).build()).await()
        }
        res.use {
            val text = it.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (!it.isSuccessful) throw ApiError(json.optString("error").ifEmpty { "http-${it.code}" }, json.optString("message"))
            json
        }
    }

    fun wsUrl(path: String, token: String): String =
        BASE.replaceFirst("http", "ws") + path + "?token=" + java.net.URLEncoder.encode(token, "UTF-8") + "&gen=" + APP_GEN
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(NetError(e)) }
        override fun onResponse(call: Call, response: Response) { cont.resume(response) }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}

fun jsonOf(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply { pairs.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
