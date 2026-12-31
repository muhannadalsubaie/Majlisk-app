package com.majlisk.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.data.Usernames
import com.majlisk.app.net.Api
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream

/** الصور الشخصية: تُحمّل من الخادم مرة وتُحفظ في الذاكرة، وتتحدث لما يغيّرها صاحبها */
object Avatars {
    private val cache = LruCache<String, Any>(64) // ImageBitmap أو NONE
    private val NONE = Any()
    /** رقم نسخة لكل صورة: يزيد لما تغيّر صورتك فتنعاد قراءتها */
    val versions = mutableStateMapOf<String, Int>()

    fun bump(uid: String) { cache.remove(uid); versions[uid] = (versions[uid] ?: 0) + 1 }

    suspend fun load(uid: String): ImageBitmap? {
        cache.get(uid)?.let { return if (it === NONE) null else it as ImageBitmap }
        val img = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url("${Api.BASE}/avatar/$uid?v=${versions[uid] ?: 0}").build()
                Api.http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) null else r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                }
            }.getOrNull()
        }
        cache.put(uid, img ?: NONE)
        return img
    }

    /** نجهّز الصورة للرفع: مربعة من الوسط، 192×192، JPEG */
    fun prepare(bytes: ByteArray): String? {
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 192, 192, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}

/**
 * أيقونة دائرية بالصورة الشخصية، وإن ما فيه صورة فأول حرف من الاسم.
 * للعين فقط: الاسم جنبها يقرأه قارئ الشاشة.
 */
@Composable
fun Avatar(uid: String?, name: String, size: Dp = 36.dp, modifier: Modifier = Modifier, frame: String? = null) {
    val bot = uid.isNullOrEmpty() || uid.startsWith("bot-")
    // إطار المشترك (frame: لصفحة الاختيار، "" = بدون)
    val f = frame?.ifEmpty { null } ?: if (frame == null && !bot) ProLooks.of(uid)?.f else null
    val version = uid?.let { Avatars.versions[it] } ?: 0
    val img by produceState<ImageBitmap?>(null, uid, version) { value = if (bot) null else Avatars.load(uid!!) }
    // ميدالية الشهر في لعبة الطاولة (داخل الطاولة بس): شارة صغيرة على طرف الصورة
    val medal = uid?.let { TableMedals.map[it] } ?: 0
    Box(modifier.size(size).clearAndSetSemantics { }.drawBehind { drawProFrame(f) }) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Palette.green700).then(if (f == null) Modifier.border(1.5.dp, Palette.gold, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val i = img
            if (i != null) Image(i, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            else Text(if (bot) "🤖" else name.trim().take(1), color = Palette.gold, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
        }
        // المستوى: شارة صغيرة على طرف الصورة من تحت (ما تاخذ مكان)
        uid?.let { TableMedals.levels[it] }?.takeIf { size >= 28.dp }?.let { lv ->
            Text(LEVEL_TITLES.getOrElse(lv) { "" }, color = Color(0xFFF5D77A), fontSize = (size.value * 0.2f).coerceIn(8f, 10f).sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = size * 0.16f).wrapContentWidth(unbounded = true)
                    .background(Color(0xE6140A0A), RoundedCornerShape(7.dp)).border(1.dp, Color(0x8CD4AF37), RoundedCornerShape(7.dp)).padding(horizontal = 4.dp))
        }
        if (f == "crown") Text("👑", fontSize = (size.value * 0.34f).coerceAtLeast(10f).sp, modifier = Modifier.align(Alignment.TopCenter).offset(y = -size * 0.36f))
        if (medal in 1..3) Text(MEDAL_ICONS[medal], fontSize = (size.value * 0.36f).coerceAtLeast(11f).sp, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

/** ميداليات الشهر للاعبين الطاولة الحالية في لعبتها (uid ← ١ برونزية، ٢ فضية، ٣ ذهبية) */
object TableMedals {
    val map = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    /** مستوى لاعبين الطاولة في لعبتها (uid ← ٠ مبتدئ … ٥ نابغة): شارة صغيرة تحت صورته (البلوت له بطاقته) */
    val levels = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    fun label(uid: String?): String? = (uid?.let { map[it] } ?: 0).takeIf { it in 1..3 }?.let { "ميدالية ${MEDAL_LABELS[it]}" }
}

/** الملف الشخصي: صورتك الدائرية واسمك، وتغيير الصورة أو حذفها */
@Composable
fun ProfileScreen(profile: com.majlisk.app.data.Profile?, onBack: () -> Unit) {
    val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val upload: (ByteArray) -> Unit = { bytes ->
        val b64 = Avatars.prepare(bytes)
        if (b64 == null) com.majlisk.app.a11y.Announcer.announce("تعذّر فتح الصورة")
        else {
            busy = true
            scope.launch {
                runCatching { Api.post("/profile/avatar", org.json.JSONObject().put("image", b64)) }
                    .onSuccess { Avatars.bump(uid); com.majlisk.app.a11y.Announcer.announce("تم تغيير صورتك") }
                    .onFailure { com.majlisk.app.a11y.Announcer.announce("تعذّر رفع الصورة، حاول مرة أخرى") }
                busy = false
            }
        }
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let(upload)
    }
    val removePhoto = {
        busy = true
        scope.launch {
            runCatching { Api.post("/profile/avatar", org.json.JSONObject().put("remove", true)) }
                .onSuccess { Avatars.bump(uid); com.majlisk.app.a11y.Announcer.announce("تم حذف صورتك") }
                .onFailure { com.majlisk.app.a11y.Announcer.announce("تعذّر حذف الصورة") }
            busy = false
        }
    }
    // متى يقدر يغيّر اسمه (0 = الحين)، null = ما وصل الرد بعد
    var nextAt by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var rename by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var confirmDelete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(profile?.username) {
        runCatching { Api.post("/profile/rename", org.json.JSONObject().put("check", true)) }.onSuccess { nextAt = it.optLong("nextAt", 0L) }
    }
    val wait = nextAt?.let { it - System.currentTimeMillis() }?.takeIf { it > 0 }
    // «حسابي» = ملفك الشخصي مثل ما يشوفه غيرك، وإعداداته في النقاط الثلاث فوق
    Screen {
        PlayerProfileBody(uid, profile?.username, onBack, page = true, selfEdit = {
            // صفحة «تعديل الملف الشخصي»: الصورة واسم المستخدم (وتحتهم الجنس والنبذة)
            Box(Modifier.fillMaxWidth().clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Avatar(uid, profile?.username.orEmpty(), 84.dp) }
            SecondaryButton("📷 تغيير الصورة", {
                picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, fill = true, enabled = !busy)
            SecondaryButton("🗑️ حذف الصورة", { removePhoto() }, fill = true, enabled = !busy)
            SecondaryButton("✏️ تغيير اسم المستخدم", { rename = true }, fill = true, enabled = nextAt != null && wait == null)
            Note(if (wait != null) "تقدر بعد ${(wait / 86_400_000L) + 1} يوم" else "مرة كل ستة أشهر")
            if (uid.isNotEmpty()) ProLookSection(uid, profile?.username.orEmpty())
        }) { close ->
            androidx.compose.material3.DropdownMenuItem({ Text("🚪 تسجيل الخروج") }, { close(); com.majlisk.app.data.Session.signOut() })
            androidx.compose.material3.DropdownMenuItem({ Text("⚠️ حذف الحساب", color = androidx.compose.ui.graphics.Color(0xFFFF8A80)) }, { close(); confirmDelete = true })
        }
    }
    if (rename) RenameDialog(profile?.username.orEmpty(), onDone = { nextAt = it }) { rename = false }
    if (confirmDelete) DeleteAccountDialog { confirmDelete = false }
}

/** تأكيد حذف الحساب */
@Composable
private fun DeleteAccountDialog(onClose: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    ConfirmDialog(
        "حذف الحساب",
        "سيتم حذف حسابك نهائياً: اسم المستخدم، والعملات، وقائمة الأصدقاء، وبيانات الدخول. لا يمكن التراجع عن هذا الإجراء.",
        "حذف نهائياً", danger = true,
        onConfirm = {
            onClose()
            com.majlisk.app.a11y.Announcer.announce("جارٍ حذف الحساب…")
            scope.launch {
                runCatching { com.majlisk.app.data.Tables.deleteAccount() }
                    .onSuccess { com.majlisk.app.data.Session.signOut(); com.majlisk.app.a11y.Announcer.announce("تم حذف حسابك نهائياً") }
                    .onFailure { com.majlisk.app.a11y.Announcer.announce("تعذّر حذف الحساب الآن، حاول مرة أخرى") }
            }
        },
        onCancel = onClose,
    )
}

/** تغيير اسم المستخدم: مرة كل ستة أشهر، والاسم القديم يصير متاح لغيرك */
@Composable
private fun RenameDialog(current: String, onDone: (Long) -> Unit, onClose: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var error by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    MajliskDialog("تغيير اسم المستخدم", { if (!busy) onClose() }, onBack = { if (!busy) onClose() }) {
        Text("اسمك الحالي: $current. بعد التغيير ما تقدر تغيّره مرة ثانية إلا بعد ستة أشهر، واسمك القديم يقدر ياخذه أي أحد.", color = Palette.text)
        UsernameField(name) { name = it }
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft)
        PrimaryButton("تأكيد التغيير", {
            val invalid = Usernames.validate(name)
            if (invalid != null) { error = Usernames.ERRORS.getValue(invalid); com.majlisk.app.a11y.Announcer.announce(error); return@PrimaryButton }
            busy = true; error = ""
            scope.launch {
                runCatching { Api.post("/profile/rename", org.json.JSONObject().put("username", name)) }
                    .onSuccess {
                        onDone(it.optLong("nextAt", 0L)); onClose()
                        com.majlisk.app.a11y.Announcer.announce("تم تغيير اسمك إلى ${it.optString("username", name)}")
                    }
                    .onFailure {
                        error = when ((it as? com.majlisk.app.net.ApiError)?.code) {
                            "too-soon" -> "ما تقدر تغيّر اسمك الحين، مرة كل ستة أشهر"
                            "same" -> "هذا اسمك الحالي"
                            else -> Usernames.ERRORS[(it as? com.majlisk.app.net.ApiError)?.code] ?: "حدث خطأ، حاول مرة أخرى"
                        }
                        com.majlisk.app.a11y.Announcer.announce(error)
                    }
                busy = false
            }
        }, enabled = !busy)
    }
}


/** أسماء المستويات (من ٠ إلى ٥) */
val LEVEL_TITLES = listOf("مبتدئ", "متوسط", "متقدم", "محترف", "خبير", "نابغة")
