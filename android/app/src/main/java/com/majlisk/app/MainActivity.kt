package com.majlisk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.majlisk.app.data.Sounds
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.ui.AppRoot
import com.majlisk.app.ui.MajliskTheme

class MainActivity : ComponentActivity() {
    private var micResult: CompletableDeferred<Boolean>? = null
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { micResult?.complete(it) }

    private val notifyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** إذن الإشعارات (Android 13+): يُطلب مرة واحدة عند فتح الميكروفون، حتى يظهر إشعار المحادثة في الخلفية */
    fun requestNotificationsOnce() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("majlisk", MODE_PRIVATE)
        if (prefs.getBoolean("askedNotify", false)) return
        prefs.edit().putBoolean("askedNotify", true).apply()
        notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** إذن الميكروفون: يُطلب أول مرة يفتح فيها اللاعب الميكروفون بنفسه */
    suspend fun requestMicPermission(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        val wait = CompletableDeferred<Boolean>()
        micResult = wait
        micPermission.launch(Manifest.permission.RECORD_AUDIO)
        return wait.await()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // الشاشة ما تنطفي أبداً طول ما التطبيق مفتوح قدامك
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Announcer.attach(this)
        current = this
        if (savedInstanceState == null) Sounds.appOpen()
        // فتحت التطبيق من إشعار دعوة: ندخلك الطاولة
        com.majlisk.app.push.Push.fromIntent(intent?.extras)
        // وضع العرض لصور المتجر (نسخة التطوير فقط)
        val demo = intent?.getStringExtra("demo")?.takeIf { BuildConfig.DEBUG }
        if (demo != null) com.majlisk.app.ui.Demo.setup(intent.getBooleanExtra("demoFree", false), intent.getIntExtra("demoColor", 0), intent.getIntExtra("demoBg", 0), intent.getIntExtra("demoShape", 0), intent.getIntExtra("demoLook", 0))
        setContent {
            // اتجاه الشاشة من لغة التطبيق (مو لغة الجهاز): العربي من اليمين، والإنجليزي والفرنسي من اليسار
            com.majlisk.app.i18n.I18n.init()
            // الثيم الفاتح: الساعة والبطارية فوق، وشريط التنقل تحت، غامقة عشان تبان
            val bright = com.majlisk.app.ui.Palette.bright
            androidx.compose.runtime.SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = bright; isAppearanceLightNavigationBars = bright }
            }
            // التابلت: نفس تصميم الجوال مكبّر يملأ الشاشة (طول الشاشة 956dp مثل أكبر جوال) بدل ما تتمدد الصفحات بالعرض
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val dens = androidx.compose.ui.platform.LocalDensity.current
            val zoom = if (cfg.smallestScreenWidthDp >= 600) maxOf(1f, minOf(cfg.screenWidthDp / 440f, cfg.screenHeightDp / 956f)) else 1f
            CompositionLocalProvider(
                LocalLayoutDirection provides if (com.majlisk.app.i18n.I18n.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dens.density * zoom, dens.fontScale),
                // مقاس الشاشة كما تشوفه الصفحات (بعد التكبير)
                androidx.compose.ui.platform.LocalConfiguration provides if (zoom == 1f) cfg else android.content.res.Configuration(cfg).apply {
                    screenWidthDp = (cfg.screenWidthDp / zoom).toInt(); screenHeightDp = (cfg.screenHeightDp / zoom).toInt()
                },
            ) {
                MajliskTheme { com.majlisk.app.ui.FontCap(1.6f) { if (demo != null) com.majlisk.app.ui.DemoRoot(demo) else androidx.compose.foundation.layout.Box { AppRoot(); com.majlisk.app.ui.StagingBadge(); com.majlisk.app.table.NoticeBanner(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopCenter).safeDrawingPadding().padding(top = 96.dp), home = true) } } }
            }
        }
    }


    /** فتحت التطبيق أو رجعت له: هالجهاز ياخذ الحساب والجهاز الثاني يتقفل */
    override fun onResume() {
        super.onResume()
        com.majlisk.app.data.Hub.dropExpired()
        com.majlisk.app.data.Net.recheck()
        com.majlisk.app.data.Hub.takeOver()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.majlisk.app.push.Push.fromIntent(intent.extras)
    }

    /** إذن الإشعارات (Android 13+) عند تسجيل الدخول: عشان تصلك دعوات أصدقائك حتى والتطبيق مقفل */
    fun requestNotifications() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("majlisk", MODE_PRIVATE)
        if (prefs.getBoolean("askedNotifyInvites", false)) return
        prefs.edit().putBoolean("askedNotifyInvites", true).putBoolean("askedNotify", true).apply()
        notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onDestroy() {
        if (current === this) current = null
        super.onDestroy()
    }

    companion object {
        /** النشاط الحالي (للإعلانات والشراء وتسجيل الدخول التي تحتاج نافذة) */
        var current: MainActivity? = null
            private set
    }
}
