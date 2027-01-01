package com.majlisk.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.AuthService
import com.majlisk.app.data.Billing
import com.majlisk.app.data.Prefs
import com.majlisk.app.data.Profile
import com.majlisk.app.data.Session
import com.majlisk.app.data.StorePack
import com.majlisk.app.data.Tables
import com.majlisk.app.net.Api
import kotlinx.coroutines.launch

/**
 * الإعدادات: تُفتح من القائمة الرئيسية كشاشة، أو من قائمة الطاولة (embedded) دون مغادرة الطاولة.
 * مقسمة أقسام تنفتح وتنقفل. الخروج وحذف الحساب في «حسابي».
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, embedded: Boolean, startOpen: String? = null) {
    var muted by remember { mutableStateOf(Prefs.muted) }
    var support by remember { mutableStateOf(false) }
    if (support) {
        // المطور وفريق الدعم: صندوق كل التذاكر
        val dev = com.majlisk.app.data.Session.profile.collectAsState().value.let { it?.dev == true || it?.support == true || it?.unlimited == true }
        // من داخل الطاولة: الدعم بملء الشاشة فوق الطاولة (بدل ما يكون داخل نافذة الإعدادات)
        if (embedded) androidx.compose.ui.window.Dialog(
            onDismissRequest = { support = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) { SupportScreen(dev) { support = false } }
        else { SupportScreen(dev) { support = false }; return }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val site = Api.SITE

    // قسم واحد مفتوح بالمرة (الضغط على المفتوح يقفله)
    var open by remember { mutableStateOf(startOpen) }
    val toggle = { k: String -> open = if (open == k) null else k }
    val body = @Composable {
        TopBar("الإعدادات", onBack = onBack)
        FoldSection("🌐", "اللغة", open == "lang", { toggle("lang") }) {
            com.majlisk.app.i18n.LanguageButton()
        }
        FoldSection("🔊", "الصوت", open == "sound", { toggle("sound") }) {
            SwitchRow("كتم عام لجميع الأصوات", muted, { muted = it; Prefs.muted = it })
            // كل مجموعة أصوات لحالها: تشغيل وإيقاف، ومستوى صوتها (70% المستوى الأصلي، كل خطوة 5%)
            com.majlisk.app.data.SoundGroup.entries.forEach { SoundGroupRow(it) }
        }
        FoldSection("🤖", "سرعة الروبوتات", open == "bots", { toggle("bots") }) {
            val pace by com.majlisk.app.data.BotSettings.pace.collectAsState()
            com.majlisk.app.data.BotPace.entries.forEach { p ->
                SwitchRow(p.label, pace == p, { if (it) com.majlisk.app.data.BotSettings.set(p) })
            }
        }
        FoldSection("💬", "الدردشة الكتابية", open == "chat", { toggle("chat") }) {
            // اختيارك أنت فقط: ما يأثر على باقي اللاعبين
            val chatMode by com.majlisk.app.data.ChatSettings.mode.collectAsState()
            com.majlisk.app.data.ChatMode.entries.forEach { m ->
                SwitchRow(m.label, chatMode == m, { if (it) com.majlisk.app.data.ChatSettings.set(m) })
            }
        }
        FoldSection("🔇", "المكتومين عندك", open == "mutes", { toggle("mutes") }) {
            // الكتم الشخصي: ما تسمعهم ولا تشوف كتابتهم في أي طاولة، والباقين عادي
            val mutes by com.majlisk.app.data.Mutes.list.collectAsState()
            if (mutes.isEmpty()) Note("ما كتمت أحد. تكتم أي شخص من قائمته في الطاولة (اضغط اسمه).")
            else Note("ما تسمعهم ولا تشوف كتابتهم في أي طاولة، وهم ما يدرون.")
            mutes.forEach { (u, n) ->
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(n.ifEmpty { "لاعب" }, color = Palette.text, modifier = Modifier.weight(1f))
                    SmallButton("إلغاء الكتم", { com.majlisk.app.data.Mutes.set(u, n, false) }, description = "إلغاء كتم ${n.ifEmpty { "اللاعب" }}")
                }
            }
        }
        FoldSection("🏷️", "تسميات الأوراق", open == "names", { toggle("names") }) {
            // أسماء الأوراق والأنواع في كل الألعاب (العرض وقارئ الشاشة)
            SwitchRow("تسميات خليجية (أكة، شايب، بنت، ولد…)", Prefs.cardNames.value == "gulf", { if (it) Prefs.setCardNames("gulf") })
            SwitchRow("تسميات شامية (قص، كبة، ديناري، بستوني، سنك…)", Prefs.cardNames.value == "levant", { if (it) Prefs.setCardNames("levant") })
        }
        // غير المشترك: مظهر التطبيق وشكل الورق من هنا (المشترك عنده صفحة «الشكل» كاملة)
        if (!com.majlisk.app.data.Look.pro) {
            FoldSection("🎨", "مظهر التطبيق", open == "theme", { toggle("theme") }) {
                UiTheme.FREE.forEachIndexed { i, n -> SwitchRow(n, UiTheme.free == i, { if (it) { UiTheme.free = i; UiTheme.save() } }) }
            }
            FoldSection("🃏", "شكل الورق", open == "rows", { toggle("rows") }) {
                Note("شكل أوراقك في البلوت")
                com.majlisk.app.data.Look.HAND_ROWS.forEachIndexed { i, n ->
                    SwitchRow(n, com.majlisk.app.data.Look.balootRows == i, { if (it) { com.majlisk.app.data.Look.balootRows = i; com.majlisk.app.data.Look.save() } })
                }
            }
        }
        // الخادم التجريبي السري: بس للحسابات المسموحة، وما يتحول من داخل الطاولة
        val stgAllowed by com.majlisk.app.data.Features.staging.collectAsState()
        val stgOn by com.majlisk.app.data.Server.staging.collectAsState()
        if (!embedded && (stgAllowed || stgOn)) FoldSection("🧪", "الخادم التجريبي", open == "staging", { toggle("staging") }) {
            SwitchRow("الخادم التجريبي (سري)", stgOn, { com.majlisk.app.data.Server.use(it) })
            Text("في الخادم التجريبي طاولاتك وحالة اتصالك منفصلة تماماً: ما أحد في الخادم الأساسي يشوف طاولاتك ولا يعرف إنك متصل. العملات ما تتغير، والإشعارات والشراء مقفلة. أطفه عشان ترجع للناس.", color = Palette.textDim, fontSize = 13.sp)
            // آخر خروج مفاجئ: ينسخه صاحب التجربة ويرسله
            val crash = remember { com.majlisk.app.data.CrashLog.report(Prefs.app) }
            if (crash.isEmpty()) Note("ما فيه خروج مفاجئ مسجل.")
            else {
                val clip = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.content.ClipboardManager::class.java)
                SecondaryButton("نسخ سبب الخروج المفاجئ", { clip?.setPrimaryClip(android.content.ClipData.newPlainText("majlisk", crash)); com.majlisk.app.a11y.Announcer.announce("تم النسخ") })
            }
        }
        // المطور بس: إعلان يوصل لكل مستخدمي التطبيق مرة وحدة
        val isDev = com.majlisk.app.data.Session.profile.collectAsState().value.let { it?.dev == true || it?.unlimited == true }
        if (isDev) FoldSection("📢", "إعلان المطور", open == "ann", { toggle("ann") }) {
            var annText by remember { mutableStateOf("") }
            var annMsg by remember { mutableStateOf("") }
            androidx.compose.material3.OutlinedTextField(
                annText, { annText = it.take(1000) }, label = { Text("نص الإعلان") }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Palette.text, unfocusedTextColor = Palette.text, focusedBorderColor = Palette.gold, unfocusedBorderColor = Palette.green700, focusedLabelColor = Palette.goldSoft, unfocusedLabelColor = Palette.textDim),
            )
            Text("يوصل لكل اللي يفتحون التطبيق مرة وحدة (المتصلين الحين واللي يدخلون بعدين)، وما يقدرون يردون عليه.", color = Palette.textDim, fontSize = 12.sp)
            PrimaryButton("إرسال للكل", {
                val t = annText.trim()
                scope.launch { annMsg = if (com.majlisk.app.data.Announce.send(t)) { annText = ""; "انرسل الإعلان" } else "ما انرسل، جرّب مرة ثانية" }
            }, enabled = annText.isNotBlank())
            SecondaryButton("مسح الإعلان الحالي", { scope.launch { annMsg = if (com.majlisk.app.data.Announce.send("")) "انمسح الإعلان، ما بيطلع لأحد بعد الحين" else "ما انمسح، جرّب مرة ثانية" } }, fill = true)
            if (annMsg.isNotEmpty()) Text(annMsg, color = Palette.goldSoft, fontSize = 13.sp)
        }
        // المطور بس: تنبيهات التحديث، كلها مطفية لين يشغلها
        if (isDev && !embedded) FoldSection("🔄", "تنبيه التحديث", open == "upd", { toggle("upd") }) { UpdatePanel() }
        // خصوصية اللاعب: طاولتك العامة للأصدقاء فقط. محفوظة على حسابك
        FoldSection("🔒", "الخصوصية", open == "privacy", { toggle("privacy") }) {
            var privacy by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { runCatching { privacy = Api.post("/profile/privacy").optBoolean("on") } }
            SwitchRow("خصوصية اللاعب", privacy, { on ->
                privacy = on
                scope.launch { runCatching { privacy = Api.post("/profile/privacy", org.json.JSONObject().put("on", on)).optBoolean("on") }.onFailure { privacy = !on } }
            })
            Text("إذا شغلته: طاولتك العامة ما يدخلها إلا أصدقاؤك. الطاولة الخاصة تبقى بدعوة أو طلب انضمام.", color = Palette.textDim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        }
        // دليل الاستخدام: داخل التطبيق، من الموقع (نحدّثه بدون تحديث التطبيق) أو نسخته اللي داخل التطبيق
        var guideOpen by remember { mutableStateOf(false) }
        LinkSection("📖", "دليل الاستخدام") { guideOpen = true }
        if (guideOpen) com.majlisk.app.table.PageViewer("$site/guide.html", "دليل الاستخدام") { guideOpen = false }
        LinkSection("🛟", "المساعدة والدعم") { support = true }
        FoldSection("ℹ️", "عن التطبيق", open == "about", { toggle("about") }) {
            SocialLinks()
            SecondaryButton("الشروط والأحكام", { AuthService.openUrl(context, "$site/terms.html") }, fill = true)
            SecondaryButton("سياسة الخصوصية", { AuthService.openUrl(context, "$site/privacy.html") }, fill = true)
            // رخصة صور الكروت (LGPL) تشترط ذكرها مع رابط المصدر والرخصة
            val small = Modifier.fillMaxWidth()
            Text("صور الكروت: Vectorized Playing Cards لكريس أغيلار (Chris Aguilar)، رخصة LGPL-3.0. المؤثرات الصوتية: Kenney، رخصة CC0.", color = Palette.textDim, fontSize = 10.sp, lineHeight = 14.sp, modifier = small)
            Text("مصدر صور الكروت", color = Palette.textDim, fontSize = 10.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = small.clickable(role = androidx.compose.ui.semantics.Role.Button) { AuthService.openUrl(context, "https://github.com/richardschneider/cardsJS/tree/master/cards") })
            Text("رخصة صور الكروت", color = Palette.textDim, fontSize = 10.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = small.clickable(role = androidx.compose.ui.semantics.Role.Button) { AuthService.openUrl(context, "https://www.gnu.org/licenses/lgpl-3.0.html") })
        }
    }
    if (embedded) Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) { body() } else Screen { body() }
}

/** «تابعنا»: أيقونة كل حساب، وضغطة عليها تفتحه على طول (في تطبيقه لو موجود، وإلا المتصفح) */
@Composable
private fun SocialLinks() {
    val context = LocalContext.current
    Text("تابعنا", color = Palette.gold, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().semantics { heading() })
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        listOf(
            Triple("إنستقرام", com.majlisk.app.R.drawable.social_instagram, "https://www.instagram.com/playmajlisak"),
            Triple("منصة إكس", com.majlisk.app.R.drawable.social_x, "https://x.com/playmajlisak"),
            Triple("تيليقرام", com.majlisk.app.R.drawable.social_telegram, "https://t.me/playmajlisak"),
            Triple("موقع مجلسك", com.majlisk.app.R.drawable.logo, "https://majlisk.app"),
        ).forEach { (name, icon, url) ->
            Column(
                Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { AuthService.openUrl(context, url) }
                    .padding(vertical = 8.dp).semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) },
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            ) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon), contentDescription = null,
                    modifier = Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                Text(name, color = Palette.text, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.clearAndSetSemantics { })
            }
        }
    }
}

/** متجر العملات: الباقات بأسعار Google Play، والشراء عبره */
@Composable
fun ShopScreen(profile: Profile?, navigate: (Route) -> Unit) {
    var packs by remember { mutableStateOf<List<StorePack>?>(null) }
    var busy by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { packs = Billing.loadPacks() }
    val balance = if (profile?.unlimited == true) "لا محدود" else "${profile?.coins ?: "…"}"
    Screen {
        TopBar("شراء عملات", onBack = { navigate(Route.Menu) })
        Body("رصيدك الحالي: $balance 🪙")
        if (packs == null) Body("جارٍ تحميل الباقات…")
        packs?.forEach { p ->
            val base = p.coins - p.bonus
            val spoken = "$base عملة${if (p.bonus > 0) " زائد ${p.bonus} هدية" else ""}، بسعر ${p.price}"
            ItemRow {
                Column(Modifier.weight(1f)) {
                    Text("$base عملة", color = Palette.text, fontWeight = FontWeight.Bold)
                    if (p.bonus > 0) Text("+ ${p.bonus} هدية", color = Palette.goldSoft)
                }
                SmallButton(if (busy == p.id) "جارٍ…" else p.price, {
                    busy = p.id
                    scope.launch { Billing.buy(p.id); busy = "" }
                }, primary = true, enabled = busy.isEmpty(), description = "شراء $spoken")
            }
        }
    }
}

/** مجموعة أصوات في الإعدادات: مفتاح تشغيل، وتحته شريط مستواها (لو مشغّلة) */
@Composable
private fun SoundGroupRow(g: com.majlisk.app.data.SoundGroup) {
    var on by remember { mutableStateOf(Prefs.soundOn(g)) }
    var level by remember { mutableStateOf(Prefs.soundVolume(g)) }
    SwitchRow(g.label, on, { on = it; Prefs.setSoundOn(g, it); if (it) com.majlisk.app.data.Sounds.preview(g) })
    if (on) {
        Text("المستوى: $level%", color = com.majlisk.app.ui.Palette.textDim, fontSize = 14.sp)
        androidx.compose.material3.Slider(
            value = level.toFloat(),
            onValueChange = { level = (Math.round(it / 5f) * 5) },
            onValueChangeFinished = { Prefs.setSoundVolume(g, level); com.majlisk.app.data.Sounds.preview(g) },
            valueRange = 0f..100f, steps = 19,
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = com.majlisk.app.ui.Palette.gold, activeTrackColor = com.majlisk.app.ui.Palette.gold, inactiveTrackColor = com.majlisk.app.ui.Palette.green700),
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = com.majlisk.app.i18n.tr("مستوى صوت ${g.label}")
                stateDescription = "$level%"
            },
        )
    }
}
