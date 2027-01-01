package com.majlisk.app.data

import android.content.Context
import android.content.SharedPreferences

/** إعدادات الجهاز (كتم الأصوات، نغمة الدور) */
object Prefs {
    private lateinit var sp: SharedPreferences
    lateinit var app: Context
    fun init(c: Context) { app = c.applicationContext; sp = c.getSharedPreferences("majlisk", Context.MODE_PRIVATE) }

    /** شكل أوراقك في البلوت: مروحة (fan) أو كروت جنب بعض (row) — يتحدث على الطاولة على طول */
    /** تسميات الأوراق (تبقى لين يغيرها صاحب الجوال): gulf (أكة، هاص، شريا…) أو levant (قص، كبة، سنك…) */
    val cardNames: androidx.compose.runtime.MutableState<String> by lazy { androidx.compose.runtime.mutableStateOf(sp.getString("cardNames", "gulf") ?: "gulf") }
    fun setCardNames(v: String) { cardNames.value = v; sp.edit().putString("cardNames", v).apply() }
    /** شكل الدردشة الكتابية: inline على الشاشة مباشرة، bubble فقاعة (زر الدردشة ونافذتها) */
    val chatStyle: androidx.compose.runtime.MutableState<String> by lazy { androidx.compose.runtime.mutableStateOf(sp.getString("chatStyle", "inline") ?: "inline") }
    fun setChatStyle(v: String) { chatStyle.value = v; sp.edit().putString("chatStyle", v).apply() }

    /** الخادم التجريبي السري (للحسابات المسموحة بس) */
    var staging: Boolean
        get() = sp.getBoolean("server.staging", false)
        set(v) { sp.edit().putBoolean("server.staging", v).apply() }

    var muted: Boolean
        get() = sp.getBoolean("muted", false)
        set(v) { sp.edit().putBoolean("muted", v).apply() }

    /** مستوى صوت المؤثرات من 0 إلى 100 (70 = المستوى الأصلي، وفوقه مجال 30% للرفع) */
    var effectsVolume: Int
        get() = sp.getInt("effectsVolume", 70)
        set(v) { sp.edit().putInt("effectsVolume", v.coerceIn(0, 100)).apply() }

    /** مجموعات الأصوات (الإعدادات): كل مجموعة تشتغل وتطفى لحالها، ولها مستواها (يبدأ من مستوى المؤثرات القديم) */
    fun soundOn(g: SoundGroup): Boolean = sp.getBoolean("snd_${g.key}_on", true)
    fun setSoundOn(g: SoundGroup, on: Boolean) { sp.edit().putBoolean("snd_${g.key}_on", on).apply() }
    fun soundVolume(g: SoundGroup): Int = sp.getInt("snd_${g.key}_vol", effectsVolume)
    fun setSoundVolume(g: SoundGroup, v: Int) { sp.edit().putInt("snd_${g.key}_vol", v.coerceIn(0, 100)).apply() }

    /** الدردشة الكتابية: read / silent / off */
    /** سرعة الروبوتات: slow / mid / fast */
    var botPace: String
        get() = sp.getString("botPace", "mid") ?: "mid"
        set(v) { sp.edit().putString("botPace", v).apply() }
    var chatMode: String
        get() = sp.getString("chatMode", "read") ?: "read"
        set(v) { sp.edit().putString("chatMode", v).apply() }

    /** آخر طاولة كنت فيها ومتى (للرجوع لها تلقائياً إن أُغلق التطبيق وفُتح خلال دقيقة) */
    var lastTable: String?
        get() = sp.getString("lastTable", null)
        set(v) { sp.edit().putString("lastTable", v).apply() }
    var lastTableAt: Long
        get() = sp.getLong("lastTableAt", 0)
        set(v) { sp.edit().putLong("lastTableAt", v).apply() }

    /** رقم هالجوال (ثابت): الحساب يكون مسجل في جوال واحد بس */
    /** رقم الجهاز الثابت (ما يتغيّر لو حذف التطبيق ونزّله من جديد): لحظر المطوّر على مستوى الجوال */
    val hwId: String get() = runCatching { android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID) }.getOrNull().orEmpty()
    val deviceId: String
        get() = sp.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }
    /** الحساب اللي سجّل هالجوال نفسه جواله عند الخادم (عشان ما نعيدها كل ما فتحت التطبيق) */
    var claimedUid: String?
        get() = sp.getString("claimedUid", null)
        set(v) { sp.edit().putString("claimedUid", v).apply() }
    /** تشخيص: آخر حساب كان مسجل، وهل اللاعب ضغط «تسجيل الخروج» بنفسه */
    var lastUid: String?
        get() = sp.getString("lastUid", null)
        set(v) { sp.edit().putString("lastUid", v).apply() }
    var manualSignOut: Boolean
        get() = sp.getBoolean("manualSignOut", false)
        set(v) { sp.edit().putBoolean("manualSignOut", v).apply() }
    /** آخر دخول كان بحساب Google: لو ضاع الدخول بدون «تسجيل الخروج» نرجّعه تلقائياً بنفس الحساب */
    /** تخصيص الشكل (الباقة الاحترافية) */
    fun lookGet(key: String): Int = sp.getInt("look.$key", 0)
    fun lookHas(key: String): Boolean = sp.contains("look.$key")
    fun lookSet(key: String, v: Int) { sp.edit().putInt("look.$key", v).apply() }
    /** نافذة عرض الباقة الاحترافية: آخر مرة طلعت (ما ترجع قبل يومين) */
    var offerShownAt: Long
        get() = sp.getLong("offerShownAt", 0)
        set(v) { sp.edit().putLong("offerShownAt", v).apply() }
    /** هدية دُفعت وما تأكد تسليمها: اسم المستلم (يُكمل تسليمها عند الفتح التالي) */
    var pendingGiftTo: String?
        get() = sp.getString("pendingGiftTo", null)
        set(v) { sp.edit().putString("pendingGiftTo", v).apply() }
    var googleAuto: Boolean
        get() = sp.getBoolean("googleAuto", false)
        set(v) { sp.edit().putBoolean("googleAuto", v).apply() }
    /** مفتاح هالجوال عند الخادم: يرجّع الدخول لو ضاع (بعض جوالات أندرويد)، والحساب اللي له */
    var deviceKey: String?
        get() = sp.getString("deviceKey", null)
        set(v) { sp.edit().putString("deviceKey", v).apply() }
    var deviceKeyUid: String?
        get() = sp.getString("deviceKeyUid", null)
        set(v) { sp.edit().putString("deviceKeyUid", v).apply() }

}
