package com.majlisk.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** الكتم الشخصي: تكتم لاعب عنك أنت بس (صوته وكتابته) في كل الطاولات، والباقين يسمعونه عادي.
 *  يتحفظ على جوالك (المعرّف مع الاسم عشان تشوفهم في الإعدادات وتلغي الكتم) */
object Mutes {
    private val sp by lazy { Prefs.app.getSharedPreferences("majlisk", Context.MODE_PRIVATE) }
    private val _list = MutableStateFlow<Map<String, String>>(emptyMap())
    val list: StateFlow<Map<String, String>> = _list
    private var loaded = false
    /** لاعبين مباراة البطولة اللي أنت لاعب فيها: ما ينكتمون عنك (اللاعبين ما يكتمون بعض في البطولات) */
    @Volatile var exempt: Set<String> = emptySet()
        set(v) { if (field != v) { field = v; changed() } }
    /** يتنادى لما يتغير الكتم (الصوت يعيد السحب) */
    var onChange: (() -> Unit)? = null

    private fun load() {
        if (loaded) return
        loaded = true
        val o = runCatching { JSONObject(sp.getString("mutes", "{}") ?: "{}") }.getOrElse { JSONObject() }
        _list.value = o.keys().asSequence().associateWith { o.optString(it) }
    }

    fun all(): Map<String, String> { load(); return _list.value }
    fun has(uid: String) = uid in all()
    /** مكتوم عندك الحين (إلا لو كلكم لاعبين في نفس مباراة البطولة) */
    fun isMuted(uid: String) = uid.isNotEmpty() && has(uid) && uid !in exempt

    fun set(uid: String, name: String, on: Boolean) {
        load()
        if (uid.isEmpty() || uid.startsWith("bot-") || uid == "system") return
        _list.value = if (on) _list.value + (uid to name) else _list.value - uid
        sp.edit().putString("mutes", JSONObject(_list.value).toString()).apply()
        changed()
    }

    private fun changed() { onChange?.invoke() }
}
