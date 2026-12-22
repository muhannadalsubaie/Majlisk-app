package com.majlisk.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.majlisk.app.R
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.AuthService
import com.majlisk.app.data.Session
import com.majlisk.app.data.Usernames
import com.majlisk.app.net.Api
import com.majlisk.app.net.ApiError
import com.majlisk.app.net.jsonOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Logo(size: Int) {
    // شعار التطبيق: زوايا دائرية وظل وإطار ذهبي خفيف (كالتطبيق الحالي)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(22)
    Image(
        painterResource(R.drawable.logo), contentDescription = null,
        modifier = Modifier.size(size.dp)
            .shadow(12.dp, shape)
            .clip(shape)
            .border(1.dp, androidx.compose.ui.graphics.Color(0x55D4AF37), shape),
    )
}

/** شاشة البداية: ننتظر Firebase يتذكر الحساب ثم نذهب للقائمة أو الدخول */
@Composable
fun SplashScreen(done: () -> Unit) {
    LaunchedEffect(Unit) { delay(300); done() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Logo(160)
            CircularProgressIndicator(color = Palette.gold, modifier = Modifier.semantics { })
        }
    }
}

private val AUTH_ERRORS = mapOf(
    "ERROR_INVALID_CREDENTIAL" to "البريد أو كلمة المرور غير صحيحة",
    "ERROR_WRONG_PASSWORD" to "البريد أو كلمة المرور غير صحيحة",
    "ERROR_USER_NOT_FOUND" to "البريد أو كلمة المرور غير صحيحة",
    "ERROR_INVALID_EMAIL" to "البريد الإلكتروني غير صالح",
    "ERROR_EMAIL_ALREADY_IN_USE" to "هذا البريد مسجّل مسبقاً، سجّل الدخول بدلاً من ذلك",
    "ERROR_WEAK_PASSWORD" to "كلمة المرور قصيرة — 6 أحرف على الأقل",
    "ERROR_TOO_MANY_REQUESTS" to "محاولات كثيرة، حاول بعد قليل",
    "ERROR_OPERATION_NOT_ALLOWED" to "طريقة الدخول هذه غير مفعّلة بعد",
    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" to "بريد هذا الحساب مسجّل بطريقة دخول أخرى، ادخل بها",
    "cancelled" to "تم إغلاق نافذة الدخول",
    "missing-password" to "أدخل كلمة المرور",
    "network" to "تعذّر الاتصال بالإنترنت",
)

fun authMessage(e: Throwable): String {
    val code = (e as? com.google.firebase.auth.FirebaseAuthException)?.errorCode ?: (e as? ApiError)?.code ?: e.message
    if (e is com.google.firebase.FirebaseNetworkException) return AUTH_ERRORS.getValue("network")
    return AUTH_ERRORS[code] ?: Usernames.ERRORS[code] ?: "حدث خطأ، حاول مرة أخرى"
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, password: Boolean = false, email: Boolean = false, ltr: Boolean = false) {
    val field = @Composable {
        OutlinedTextField(
            value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            // العنوان على اليمين (التطبيق عربي)، والإيميل وكلمة المرور تنكتب من اليسار
            textStyle = if (ltr) androidx.compose.material3.LocalTextStyle.current.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr, textAlign = androidx.compose.ui.text.style.TextAlign.Left) else androidx.compose.material3.LocalTextStyle.current,
            visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = when { password -> KeyboardType.Password; email -> KeyboardType.Email; else -> KeyboardType.Text }),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Palette.green800, unfocusedContainerColor = Palette.green800,
                focusedBorderColor = Palette.goldSoft, unfocusedBorderColor = Palette.green700,
                focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim,
                focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, cursorColor = Palette.gold,
            ),
        )
    }
    field()
}

/** حقل اسم المستخدم مع فحص فوري للصيغة والتوفر (القرار النهائي في الخادم) */
@Composable
fun UsernameField(value: String, onChange: (String) -> Unit) {
    var hint by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(Palette.textDim) }
    LaunchedEffect(value) {
        if (value.isBlank()) { hint = ""; color = Palette.textDim; return@LaunchedEffect }
        val invalid = Usernames.validate(value)
        if (invalid != null) { hint = Usernames.ERRORS.getValue(invalid); color = Palette.goldSoft; return@LaunchedEffect }
        hint = "جارٍ التحقق…"; color = Palette.textDim
        delay(450)
        runCatching { Api.postPublic("/username/available", jsonOf("username" to value)) }.onSuccess {
            if (it.optBoolean("available")) { hint = "✓ الاسم متاح"; color = Palette.online }
            else { hint = Usernames.ERRORS[it.optString("error", "taken")] ?: Usernames.ERRORS.getValue("taken"); color = Palette.goldSoft }
        }
    }
    Field("اسم المستخدم", value, onChange)
    if (hint.isNotEmpty()) Text(hint, color = color, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
fun AuthScreen(done: () -> Unit) {
    var signup by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var testToken by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // الدخول ضاع لحاله (ما ضغط «تسجيل الخروج") وكان بحساب Google: نرجّعه بنفس الحساب تلقائياً
    LaunchedEffect(Unit) {
        if (!com.majlisk.app.data.Session.canAutoGoogle) return@LaunchedEffect
        busy = true
        try {
            AuthService.google(silent = true)
            com.majlisk.app.data.Session.autoGoogleResult(true, "")
            Announcer.announce("تم تسجيل الدخول")
            done()
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            com.majlisk.app.data.Session.autoGoogleResult(false, e.javaClass.simpleName)
        } finally { busy = false }
    }

    fun run(block: suspend () -> Unit) {
        busy = true; error = ""
        scope.launch {
            try { block() } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                error = authMessage(e); Announcer.announce(error)
            } finally { busy = false }
        }
    }

    Screen {
        // تغيير اللغة قبل تسجيل الدخول
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) { com.majlisk.app.i18n.LanguageButton() }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(120) }
        Title(if (signup) "حساب جديد" else "تسجيل الدخول")
        if (signup) UsernameField(name) { name = it }
        Field("البريد الإلكتروني", email, { email = it }, email = true, ltr = true)
        Field("كلمة المرور", password, { password = it }, password = true, ltr = true)
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        PrimaryButton(if (signup) "إنشاء الحساب (+30 🪙)" else "دخول", {
            run {
                if (signup) {
                    AuthService.signUp(name, email.trim(), password)
                    Announcer.announce("أهلاً ${name.trim()}، حصلت على 30 عملة ترحيبية وشهر مجاني من الباقة الذهبية")
                } else {
                    AuthService.signIn(email.trim(), password)
                    Announcer.announce("تم تسجيل الدخول")
                }
                done()
            }
        }, enabled = !busy)
        SecondaryButton("الدخول بحساب Google", { run { AuthService.google(); Announcer.announce("تم تسجيل الدخول"); done() } }, enabled = !busy, fill = true)
        SecondaryButton(if (signup) "عندي حساب — تسجيل الدخول" else "ما عندي حساب — حساب جديد", { signup = !signup; error = "" }, enabled = !busy, fill = true)
        if (!signup) SecondaryButton("نسيت كلمة المرور", {
            run {
                AuthService.resetPassword(email.trim())
                error = "أرسلنا رابط استعادة كلمة المرور إلى بريدك"
                Announcer.announce(error)
            }
        }, enabled = !busy, fill = true)
        if (!signup) {
            Field("إذن دخول تجريبي", testToken, { testToken = it }, ltr = true)
            SecondaryButton("دخول تجريبي", { run { AuthService.customToken(testToken); Announcer.announce("تم تسجيل الدخول التجريبي"); done() } }, enabled = !busy && testToken.isNotBlank(), fill = true)
        }
        // آخر شي، نص صغير بلا مربع
        Text(
            "سياسة الخصوصية", color = Palette.textDim, fontSize = 12.sp, textAlign = TextAlign.Center,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
            modifier = Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) {
                AuthService.openUrl(context, "${Api.SITE}/privacy.html")
            },
        )
    }
}

/** يظهر لأي حساب بلا اسم مستخدم (مثل أول دخول بحساب Google) قبل الوصول للقائمة */
/** خطوة التحقق من البريد: رابط يصل للإيميل، ثم نكمل تلقائياً أول ما يُضغط */
@Composable
fun VerifyEmailScreen(email: String, onVerified: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var sentAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    // نفحص كل بضع ثوانٍ: أول ما يضغط الرابط ويرجع للتطبيق يكمل بدون ما يضغط شي
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(4000)
            if (AuthService.checkVerified()) { Announcer.announce("تم التحقق من بريدك"); onVerified(); break }
        }
    }
    Screen {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(100) }
        Title("تحقق من بريدك")
        Body("أرسلنا رابط تحقق إلى $email. افتح الإيميل واضغط الرابط، ثم ارجع للتطبيق. إذا ما لقيته شوف مجلد الرسائل غير المرغوب فيها.")
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        PrimaryButton("تحققت", {
            busy = true; error = ""
            scope.launch {
                if (AuthService.checkVerified()) { Announcer.announce("تم التحقق من بريدك"); onVerified() }
                else { error = "ما تم التحقق بعد. اضغط الرابط اللي في الإيميل ثم حاول مرة ثانية."; Announcer.announce(error) }
                busy = false
            }
        }, enabled = !busy)
        SecondaryButton("إعادة إرسال الرابط", {
            if (System.currentTimeMillis() - sentAt < 60_000) { error = "انتظر دقيقة قبل إعادة الإرسال."; Announcer.announce(error); return@SecondaryButton }
            busy = true; error = ""
            scope.launch {
                AuthService.sendVerification()
                sentAt = System.currentTimeMillis()
                Announcer.announce("أرسلنا الرابط مرة ثانية إلى $email")
                busy = false
            }
        }, enabled = !busy, fill = true)
        SecondaryButton("تسجيل الخروج", { Session.signOut() }, enabled = !busy, fill = true)
    }
}

@Composable
fun ChooseUsernameScreen() {
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Screen {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(100) }
        Title("اختر اسم المستخدم")
        UsernameField(name) { name = it }
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        PrimaryButton("تأكيد", {
            val invalid = Usernames.validate(name)
            if (invalid != null) { error = Usernames.ERRORS.getValue(invalid); Announcer.announce(error); return@PrimaryButton }
            busy = true; error = ""
            scope.launch {
                runCatching { Api.post("/profile/username", jsonOf("username" to name)) }
                    .onSuccess { Announcer.announce("تم حجز اسم المستخدم $name") }
                    .onFailure { error = Usernames.ERRORS[(it as? ApiError)?.code] ?: "حدث خطأ، حاول مرة أخرى"; Announcer.announce(error) }
                busy = false
            }
        }, enabled = !busy)
        SecondaryButton("تسجيل الخروج", { Session.signOut() }, enabled = !busy, fill = true)
    }
}

/** نسخة الشروط والأحكام وسياسة الخصوصية الحالية: لو زادت، تطلع نافذة الموافقة للكل من جديد */
const val TERMS_VERSION = 1

/** الموافقة على الشروط والأحكام وسياسة الخصوصية: قبل أي شاشة ثانية (للجديد والموجود) */
@Composable
fun TermsScreen(onAccepted: () -> Unit) {
    var agree by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val site = Api.SITE
    Screen {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(100) }
        Title("الشروط والأحكام وسياسة الخصوصية")
        Body("أهلاً بك في مجلسك. قبل ما تكمل، اقرأ الشروط والأحكام وسياسة الخصوصية ووافق عليها.")
        SecondaryButton("📄 الشروط والأحكام", { com.majlisk.app.data.AuthService.openUrl(context, "$site/terms.html") }, fill = true)
        SecondaryButton("🔒 سياسة الخصوصية", { com.majlisk.app.data.AuthService.openUrl(context, "$site/privacy.html") }, fill = true)
        SwitchRow("قرأت الشروط والأحكام وسياسة الخصوصية وأوافق عليها", agree, { agree = it })
        if (error.isNotEmpty()) Text(error, color = Palette.goldSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        PrimaryButton("أوافق وأكمل", {
            busy = true; error = ""
            scope.launch {
                runCatching { Api.post("/profile/terms", jsonOf("version" to TERMS_VERSION)) }
                    .onSuccess { onAccepted() }
                    .onFailure { error = "تعذّر حفظ موافقتك، حاول مرة أخرى"; Announcer.announce(error) }
                busy = false
            }
        }, enabled = agree && !busy)
        SecondaryButton("تسجيل الخروج", { Session.signOut() }, enabled = !busy, fill = true)
    }
}
