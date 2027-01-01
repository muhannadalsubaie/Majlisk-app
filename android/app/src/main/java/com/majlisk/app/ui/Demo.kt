package com.majlisk.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.majlisk.app.data.Look
import com.majlisk.app.data.Online
import com.majlisk.app.data.Profile
import com.majlisk.app.data.Session

/**
 * وضع العرض لصور المتجر (نسخة التطوير فقط، ما يشتغل في نسخة المتجر):
 * يفتح شاشة حقيقية من التطبيق بملف لاعب ثابت وحالة لعب محفوظة بدل الخادم.
 * adb shell am start -n com.majlisk.app/.MainActivity --es demo baloot --ei demoColor 0 --ei demoBg 1
 * demoShape: شكل الطاولة (0 دائرية/بيضاوية، 1 مستطيلة/مستديرة، 2 ثمانية، 3 مربعة)
 * demoLook: بذرة تنويع ألوان الطاولة والإطار والخلفية والأحجار والنرد لصور النشر
 */
object Demo {
    fun setup(free: Boolean, color: Int, bg: Int, shape: Int = 0, look: Int = 0) {
        Session.demoProfile(Profile(
            username = "أبو فهد", coins = 1250, loaded = true,
            proUntil = if (free) 0 else System.currentTimeMillis() + 300L * 24 * 3600 * 1000,
            terms = 99,
        ))
        Online.demoCount(1284)
        Players.demoBoard = true
        com.majlisk.app.data.Features.stagingGames.value = com.majlisk.app.data.STAGING_CARD_GAMES
        UiTheme.color = color; UiTheme.background = bg
        Palette.goldMode = !free
        // أشكال الطاولات: بلوت وتريكس و٩٩ وسكوبا وفاركل
        Look.balootShape = if (shape == 0) 1 else shape; Look.trixShape = shape
        // شكل المشترك للصور: إطار ذهبي ولون أزرق
        ProLooks.map["u1"] = ProLookData("gold", 3); ProLooks.map["u2"] = ProLookData("silver", 2); ProLooks.map["u3"] = ProLookData("crown", 5)
        Look.WIDE_LOOK.forEach { Look.gameShape[it] = shape }
        // تنويع المظهر بين الصور: قماش وإطار وخلفية وورق وأحجار ونرد
        Look.balootFelt = look % Look.FELTS.size; Look.balootRim = look % Look.RIMS.size
        Look.dominoFelt = look % Look.FELTS.size; Look.dominoRim = (look + 1) % Look.RIMS.size
        Look.dominoTile = look % Look.TILES.size; Look.jkBoard = look % Look.JK_BOARDS.size
        Look.ludoDice = look % Look.DICE.size; Look.farkleDice = (look + 1) % Look.DICE.size
        Look.CARD_GAMES.forEachIndexed { i, g ->
            Look.gameFelt[g] = (look + i) % Look.FELTS.size
            Look.gameRim[g] = (look + i) % Look.RIMS.size
            Look.gameBg[g] = (look + i) % Look.BGS.size
        }
        Look.BG_GAMES.forEachIndexed { i, g -> Look.gameBg[g] = (look + i) % Look.BGS.size }
        // تنبيهات عرض لصفحة التنبيهات
        val now = System.currentTimeMillis()
        Notes.list.value = listOf(
            NoteItem("d1", now - 2 * 60_000, "invite", "بندر دعاك لبطولة بلوت فورية", "", true, false),
            NoteItem("d2", now - 35 * 60_000, "champ", "مبروك! فزت ببطولة الجاكارو وخدت الكأس والميدالية الذهبية", "", false, false),
            NoteItem("d3", now - 3 * 3600_000, "table", "حمد يدعوك لطاولته في الدومينو", "", false, false),
            NoteItem("d4", now - 5 * 3600_000, "result", "نتيجة مباراتك في التريكس: فوز ٣ - ١", "", false, false),
        )
        Notes.unread.value = 2
    }
}

@Composable
fun DemoRoot(screen: String) {
    val profile by Session.profile.collectAsState()
    // look-pool-N وz-pool-N: شكل البلياردو رقم N (الطاولة والعصا)
    val n = Regex("^(?:look|z)-pool-(\\d)$").find(screen)?.groupValues?.get(1)?.toInt()
    if (n != null) {
        Look.poolTableI = n; Look.poolCueI = n; Look.poolShapeI = n % 4
        if (screen.startsWith("look")) GoldTabs(Route.Look, {}) { LookScreen(start = "pool") {} } else com.majlisk.app.table.TableScreen("demo:z-pool", "u1") {}
        return
    }
    // z-projectpick: نافذة «افرش مشروعك» مفتوحة
    if (screen.startsWith("z-projectpick")) androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(2000); com.majlisk.app.table.ProjectPick.open = true }
    when (screen) {
        "look-baloot" -> GoldTabs(Route.Look, {}) { LookScreen(start = "baloot") {} }
        "home" -> GoldTabs(Route.Menu, {}) { GoldMenuScreen(profile, {}, {}) }
        "free" -> MainMenuScreen(profile, {}, {})
        "update-must" -> UpdateScreen(AppUpdate.Due(1, true, "يجب تحديث التطبيق للمتابعة.", ""))
        "update-later" -> UpdateScreen(AppUpdate.Due(1, false, "فيه تحديث جديد. حدّث التطبيق من المتجر.", ""))
        "update-panel" -> Screen { UpdatePanel() }
        "pro" -> ProScreen(profile, {}, {})
        "look" -> GoldTabs(Route.Look, {}) { LookScreen {} }
        "about" -> GoldTabs(Route.Settings, {}) { SettingsScreen(onBack = {}, embedded = false, startOpen = "about") }
        "bots" -> GoldTabs(Route.Settings, {}) { SettingsScreen(onBack = {}, embedded = false, startOpen = "bots") }
        "settings" -> GoldTabs(Route.Settings, {}) { SettingsScreen(onBack = {}, embedded = false) }
        "shop" -> ShopScreen(profile, {})
        "profile" -> GoldTabs(Route.Profile, {}) { ProfileScreen(profile) {} }
        "more" -> GoldTabs(Route.More, {}) { MoreScreen {} }
        "tours-0", "tours-1", "tours-2", "tours-3" -> {
            com.majlisk.app.data.Tours.demo = androidx.compose.runtime.remember {
                val now = System.currentTimeMillis()
                // الأوقات في الملف بالساعات من الآن
                fun fix(o: org.json.JSONObject) {
                    for (k in listOf("next", "myNext", "startAt", "endedAt", "at", "openAt", "closeAt")) if (o.has(k)) o.put(k, now + (o.getDouble(k) * 3_600_000).toLong())
                    o.optJSONObject("open")?.let { fix(it) }
                    o.optJSONArray("rounds")?.let { a -> for (i in 0 until a.length()) fix(a.getJSONObject(i)) }
                }
                val a = org.json.JSONObject(com.majlisk.app.data.Prefs.app.assets.open("demo/tours.json").bufferedReader().readText()).getJSONArray("tours")
                for (i in 0 until a.length()) fix(a.getJSONObject(i))
                a
            }
            GoldTabs(Route.Tours, {}) { ToursScreen(profile, {}, {}, screen.takeLast(1).toInt()) }
        }
        "tours" -> GoldTabs(Route.Tours, {}) { ToursScreen(profile, {}, {}) }
        "tour-create" -> TourCreateScreen(true, {}, {})
        "create" -> CreateTableScreen(profile, {}, {})
        "join", "join-baloot", "join-empty" -> GoldTabs(Route.JoinTable, {}) { JoinTableScreen({}, {}, demoTables(), if (screen == "join") null else if (screen == "join-empty") "scopa" else "baloot") }
        "notes" -> { GoldTabs(Route.Menu, {}) { GoldMenuScreen(profile, {}, {}) }; Notes.open.value = true; NotesOverlay() }
        "leaders" -> { GoldTabs(Route.Menu, {}) { GoldMenuScreen(profile, {}, {}) }; LeaderboardDialog {} }
        // quick-اللعبة: لعب سريع حقيقي مع الروبوتات (المحرك داخل الجوال)
        else -> if (screen.startsWith("quick-")) com.majlisk.app.table.TableScreen(com.majlisk.app.data.LocalTable.quickId(screen.removePrefix("quick-")), "u1") {}
        else com.majlisk.app.table.TableScreen("demo:${screen.removeSuffix("-big")}", "u1") {}
    }
}

/** طاولات ثابتة لصور قائمة الطاولات */
private fun demoTables(): List<com.majlisk.app.data.TableRow> {
    val names = listOf("أبو فهد", "سالم", "ريم", "نواف", "خالد", "ماجد")
    return listOf("baloot" to 6, "jackaroo" to 4, "tarneeb" to 3, "ludo" to 2, "chess" to 2, "pool" to 1).flatMap { (k, n) ->
        (0 until n).map { i -> com.majlisk.app.data.TableRow("$k$i", names[i], i == 2, if (i < 3) 2 + i % 2 else 4, 4 + i % 3, if (i < 3) "waiting" else "playing", k, "classic", seats = if (k == "chess" || k == "pool") 2 else 4) }
    }.sortedBy { it.status == "playing" }
}
