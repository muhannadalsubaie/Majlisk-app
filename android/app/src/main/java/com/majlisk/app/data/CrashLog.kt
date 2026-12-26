package com.majlisk.app.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * سبب الخروج المفاجئ: ينحفظ في الجوال بس (ما ينرسل لأي مكان)، ويطلع في قسم «الخادم التجريبي» لحسابات التجربة.
 * خطأ التطبيق نحفظه لحظتها، والباقي (قفله النظام، تعليق، خطأ مكتبة) من سجل النظام نفسه (أندرويد 11+).
 */
object CrashLog {
    private fun file(c: Context) = File(c.filesDir, "last-crash.txt")
    private fun time(t: Long) = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(t))

    fun install(c: Context) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { file(c).writeText("${time(System.currentTimeMillis())} ${t.name}\n" + e.stackTraceToString().take(6000)) }
            before?.uncaughtException(t, e)
        }
    }

    /** آخر الخروجات غير الطبيعية (الأحدث أول)، فاضي = ما فيه */
    fun report(c: Context): String {
        val out = StringBuilder()
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10)
                .filter { it.reason !in setOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED, ApplicationExitInfo.REASON_EXIT_SELF) }
                .take(4).forEach { x ->
                    out.append("${time(x.timestamp)} reason=${x.reason} status=${x.status} importance=${x.importance} ${x.description.orEmpty()}\n")
                    // التعليق: نص يبيّن وين علق. خطأ المكتبة ملفه ثنائي: ناخذ النصوص المقروءة منه
                    if (x.reason == ApplicationExitInfo.REASON_ANR || x.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) runCatching {
                        val raw = x.traceInputStream?.use { it.readBytes() } ?: return@runCatching
                        val text = Regex("[\\x20-\\x7e]{6,}").findAll(String(raw, Charsets.ISO_8859_1)).map { it.value }
                        out.append((if (x.reason == ApplicationExitInfo.REASON_ANR) text.dropWhile { "\"main\"" !in it }.take(40) else text.take(60)).joinToString("\n").take(3000)).append("\n")
                    }
                }
        }
        runCatching { file(c).takeIf { it.exists() }?.readText()?.let { out.append(it) } }
        return out.toString().trim()
    }
}
