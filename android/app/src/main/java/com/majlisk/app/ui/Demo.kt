package com.majlisk.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.majlisk.app.data.Online
import com.majlisk.app.data.Profile
import com.majlisk.app.data.Session

/**
 * وضع العرض لصور المتجر (نسخة التطوير فقط، ما يشتغل في نسخة المتجر):
 * يفتح شاشة حقيقية من التطبيق بملف لاعب ثابت وحالة لعب محفوظة بدل الخادم.
 * adb shell am start -n com.majlisk.app/.MainActivity --es demo baloot --ei demoColor 0 --ei demoBg 1
 */
object Demo {
    fun setup(free: Boolean, color: Int, bg: Int) {
        Session.demoProfile(Profile(
            username = "أبو فهد", coins = 1250, loaded = true,
            proUntil = if (free) 0 else System.currentTimeMillis() + 300L * 24 * 3600 * 1000,
            terms = 99,
        ))
        Online.demoCount(1284)
        UiTheme.color = color; UiTheme.background = bg
        Palette.goldMode = !free
    }
}

@Composable
fun DemoRoot(screen: String) {
    val profile by Session.profile.collectAsState()
    when (screen) {
        "home" -> GoldTabs(Route.Menu, {}) { GoldMenuScreen(profile, {}, {}) }
        "free" -> MainMenuScreen(profile, {})
        "pro" -> ProScreen(profile, {}, {})
        "look" -> GoldTabs(Route.Look, {}) { LookScreen {} }
        else -> com.majlisk.app.table.TableScreen("demo:$screen", "u1") {}
    }
}
