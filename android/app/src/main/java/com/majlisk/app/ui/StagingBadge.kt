package com.majlisk.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** شريط صغير فوق الشاشة طول ما أنت في الخادم التجريبي (ما ينلمس، وقارئ الشاشة يعرفه من إعلان التحويل والإعدادات) */
@Composable
fun StagingBadge() {
    val on by com.majlisk.app.data.Server.staging.collectAsState()
    if (!on) return
    Box(Modifier.fillMaxWidth().statusBarsPadding().clearAndSetSemantics { }, contentAlignment = Alignment.TopCenter) {
        Text(
            "🧪 الخادم التجريبي", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.background(Color(0xE6FF9800), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
