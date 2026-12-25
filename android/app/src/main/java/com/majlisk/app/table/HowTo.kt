package com.majlisk.app.table

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.majlisk.app.i18n.Text
import com.majlisk.app.ui.BackArrow
import com.majlisk.app.ui.Palette

/** صفحة «كيفية اللعب» تنفتح داخل التطبيق (بدون متصفح)، ومحتواها من الموقع فيتحدث بدون تحديث التطبيق */
object HowTo {
    var url by mutableStateOf<String?>(null)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HowToViewer() {
    val url = HowTo.url ?: return
    PageViewer(url, "كيفية اللعب") { HowTo.url = null }
}

/** صفحة من الموقع داخل التطبيق (كيفية اللعب ودليل الاستخدام)، ولو ما وصلت تنفتح نسختها اللي داخل التطبيق */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PageViewer(url: String, title: String, close: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // نجرب نسخة الموقع (أحدث)، ولو ما وصلت أو مو صفحة شرح نفتح النسخة اللي داخل التطبيق
    val lang = com.majlisk.app.i18n.I18n.lang.value
    val page by androidx.compose.runtime.produceState<Pair<String, String>?>(null, url, lang) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { howToHtml(app, url, lang) }
    }
    // وهي مفتوحة: إيماءات اللعبة واقفة
    DisposableEffect(Unit) {
        TableGestures.openDialogs++
        onDispose { TableGestures.openDialogs-- }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = close)
        // وهي مفتوحة: قارئ الشاشة ما يقرأ أحداث اللعب
        DisposableEffect(Unit) {
            com.majlisk.app.a11y.Announcer.gameMuted = true
            onDispose { com.majlisk.app.a11y.Announcer.gameMuted = false }
        }
        Column(Modifier.fillMaxSize().background(Palette.green800).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackArrow(close)
                Text(title, color = Palette.gold, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { heading() })
                Spacer(Modifier.size(44.dp))
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#0a2219"))
                        settings.javaScriptEnabled = false
                        webViewClient = object : WebViewClient() {
                            // الروابط داخل الصفحة (المحتويات والرجوع للدليل) تفتح هنا، وأي موقع ثاني (حساباتنا والمتجر) يفتح برا
                            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                val host = req.url.host ?: return true
                                if (host == android.net.Uri.parse(url).host) return false
                                com.majlisk.app.data.AuthService.openUrl(ctx, req.url.toString())
                                return true
                            }
                            // روابط الدليل وصفحات الألعاب بينها: من النسخة اللي داخل التطبيق (تفتح بدون نت)
                            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): android.webkit.WebResourceResponse? {
                                val path = req.url.path ?: return null
                                if (req.url.host != android.net.Uri.parse(url).host || !path.endsWith(".html")) return null
                                return try {
                                    android.webkit.WebResourceResponse("text/html", "utf-8", ctx.assets.open("howto/" + path.removePrefix("/").removePrefix("howto/")))
                                } catch (_: Exception) { null }
                            }
                        }
                    }
                },
                update = { w -> val p = page; if (p != null && w.tag != p) { w.tag = p; w.loadDataWithBaseURL(p.first, p.second, "text/html", "utf-8", null) } },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

/** صفحة الشرح (العنوان الأساسي للروابط مع الصفحة): بلغة التطبيق لو موجودة، وإلا العربي من داخل التطبيق، وإلا من الموقع */
private fun howToHtml(ctx: android.content.Context, url: String, lang: String): Pair<String, String>? {
    // النسخة اللي داخل التطبيق دائماً (تفتح على طول، مع النت وبدونه). الموقع بس لو الصفحة مو موجودة فيه
    val kind = url.substringAfterLast('/')
    if (lang != com.majlisk.app.i18n.I18n.AR) try {
        val t = ctx.assets.open("howto/$lang/$kind").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val u = android.net.Uri.parse(url)
        return "${u.scheme}://${u.authority}/howto/$lang/$kind" to t
    } catch (_: Exception) {}
    try { return url to ctx.assets.open("howto/$kind").bufferedReader(Charsets.UTF_8).use { it.readText() } } catch (_: Exception) {}
    try {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 4000; c.readTimeout = 4000
        if (c.responseCode == 200) {
            val t = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (t.contains("<h1>كيفية اللعب") || t.contains("<h1>دليل استخدام")) return url to t
        }
    } catch (_: Exception) {}
    return null
}
