package com.majlisk.app.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import com.majlisk.app.table.PoolArt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.majlisk.app.a11y.Announcer
import com.majlisk.app.data.Look

/** خيار واحد: مربع يبين الشكل، واسمه تحته، ويُقرأ «الاسم، مختار» */
@Composable
private fun Choice(name: String, selected: Boolean, onPick: () -> Unit, desc: String? = null, swatch: @Composable () -> Unit) {
    Column(
        Modifier.width(86.dp).clip(RoundedCornerShape(16.dp)).background(Pro.deep)
            .border(if (selected) 2.dp else 1.dp, if (selected) Pro.gold else Pro.goldLight.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { onPick(); Announcer.announce("اخترت $name") }
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(name) + (desc?.let { "، $it" } ?: ""); this.selected = selected }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.height(44.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { swatch() }
        Text(name, color = if (selected) Pro.goldLight else Color(0xFFF4EFE2), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics { })
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    SectionTitle(title)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

private fun shapeOf(i: Int): Shape = when (i) {
    1 -> RoundedCornerShape(26)
    2 -> CutCornerShape(29)
    3 -> RoundedCornerShape(6)
    else -> CircleShape
}

/**
 * تخصيص الشكل (الباقة الاحترافية): طاولة البلوت وورقها، والدومينو، ولوحة الجاكارو، ونرد اللودو.
 * الاختيار يتحفظ في جوالك ويطلع لك أنت بس.
 */
@Composable
fun LookScreen(start: String = "ui", onBack: () -> Unit) {
    // «الواجهة»: لون الواجهة الذهبية وخلفيتها (أول تبويب)
    var game by remember { mutableStateOf(start) }
    val pick = { f: () -> Unit -> f(); Look.save() }
    Screen {
        TopBar("المظهر", onBack = onBack)
        // خيار واحد: تختار منه (الواجهة أو اللعبة)، والصفحة تحته تتغير حسب اختيارك
        val items = listOf("ui" to "الواجهة", "baloot" to "بلوت", "domino" to "دومينو", "jackaroo" to "جاكارو", "ludo" to "لودو",
            "tarneeb" to "طرنيب", "trix" to "تريكس", "konkan" to "كنكان", "shayeb" to "شايب\u200F") +
            // ألعاب الخادم التجريبي: بس للي يشوفها
            com.majlisk.app.data.Features.stagingGames.collectAsState().value.let { sg -> listOf("lono" to "لونو", "n99" to "99", "farkle" to "فاركل", "scopa" to "سكوبا", "pool" to "بلياردو").filter { it.first in sg } }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val label = (items.firstOrNull { it.first == game } ?: items[0]).second
        var open by remember { mutableStateOf(false) }
        // القائمة بعرض الزر كامل، تنزل تحته، والأسماء في النص
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth
            SecondaryButton("تخصيص المظهر: $label ▾", { open = true }, fill = true, description = "تخصيص المظهر، $label، قائمة")
            androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Palette.green800,
                modifier = Modifier.width(w), shape = RoundedCornerShape(18.dp)) {
                items.forEach { (id, n) ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (id == game) "✓ $n" else n, color = if (id == game) Pro.goldLight else Palette.text, fontSize = 17.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                        onClick = { game = id; open = false },
                    )
                }
            }
        }
        // معاينة
        // المعاينة على خلفية الشاشة المختارة لهاللعبة
        val previewBg = if (game in Look.BG_GAMES) Look.bgColors(game, any = true) else null
        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp)).background(previewBg?.let { Brush.radialGradient(it) } ?: Brush.linearGradient(listOf(Color(0xFF23303D), Pro.night))).clearAndSetSemantics { },
            contentAlignment = Alignment.Center) {
            when (game) {
                // الواجهة: الرئيسية مصغّرة باللون والخلفية المختارة
                "ui" -> Column(Modifier.size(150.dp, 150.dp).clip(RoundedCornerShape(18.dp)).goldBackdrop().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(22.dp).background(Brush.verticalGradient(listOf(Pro.goldLight, Pro.goldDark)), CircleShape))
                        Box(Modifier.size(50.dp, 7.dp).background(Color(0xFFF4EFE2).copy(alpha = 0.8f), RoundedCornerShape(4.dp)))
                    }
                    Box(Modifier.fillMaxWidth().height(16.dp).background(UiTheme.card, RoundedCornerShape(6.dp)))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.weight(1f).height(36.dp).background(Brush.linearGradient(listOf(Palette.tileTop, Pro.gold, Palette.tileBottom)), RoundedCornerShape(8.dp)))
                        Box(Modifier.weight(1f).height(36.dp).background(UiTheme.card2, RoundedCornerShape(8.dp)))
                    }
                    Row(Modifier.fillMaxWidth().height(22.dp).background(Brush.verticalGradient(listOf(UiTheme.cur.card2, UiTheme.cur.card)), RoundedCornerShape(8.dp)),
                        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        repeat(4) { i -> Box(Modifier.size(8.dp).background(if (i == 0) Pro.goldLight else Color(0xFF9AA6B2), CircleShape)) }
                    }
                }
                "baloot" -> Box(Modifier.widthIn(max = 150.dp).fillMaxWidth().aspectRatio(1f).graphicsLayer { rotationX = 40f; cameraDistance = 4.5f * density }
                    .shadow(12.dp, shapeOf(Look.balootShape)).background(Brush.radialGradient(Look.RIMS[Look.balootRim].colors), shapeOf(Look.balootShape)).padding(8.dp)
                    .clip(shapeOf(Look.balootShape)).background(Brush.radialGradient(Look.FELTS[Look.balootFelt].colors)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(30.dp, 42.dp).background(Color.White, RoundedCornerShape(5.dp)).border(2.dp, Look.CARD_EDGES[Look.edgeOf("baloot")].colors[0], RoundedCornerShape(5.dp)))
                }
                "domino" -> Box(Modifier.size(230.dp, 130.dp).background(Brush.verticalGradient(Look.RIMS[Look.dominoRim].colors), RoundedCornerShape(18.dp)).padding(5.dp)
                    .background(Brush.radialGradient(Look.FELTS[Look.dominoFelt].colors.take(2)), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    val t = Look.TILES[Look.dominoTile].colors
                    val s = Look.SIZES[Look.dominoSize].second
                    Row(Modifier.background(t[0], RoundedCornerShape(6.dp)).border(1.dp, t[2], RoundedCornerShape(6.dp)).size((64 * s).dp, (32 * s).dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Box(Modifier.size(6.dp).background(t[1], CircleShape)) }
                        Box(Modifier.width(1.5.dp).height((24 * s).dp).background(t[1].copy(alpha = 0.8f)))
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) { repeat(2) { Box(Modifier.size(6.dp).background(t[1], CircleShape)) } }
                    }
                }
                // التريكس: لوحة صفوف التركس مصغّرة بالشكل واللون المختار
                "trix" -> Column(Modifier.size(230.dp, 130.dp).background(Look.cardsFeltAny(game), Look.trixShapeOf(oval = false, any = true))
                    .border(3.dp, Look.cardsRimAny(game), Look.trixShapeOf(oval = false, any = true)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceEvenly) {
                    repeat(4) { r ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
                            repeat(listOf(5, 3, 7, 1)[r]) { Box(Modifier.size(14.dp, 20.dp).background(Color.White, RoundedCornerShape(3.dp)).border(1.dp, Look.CARD_EDGES[Look.edgeOf(game)].colors[0], RoundedCornerShape(3.dp))) }
                        }
                    }
                }
                // ٩٩ وسكوبا وفاركل: الطاولة المجسّمة بشكلها وحافتها ولونها، على الخلفية المختارة
                in Look.WIDE_LOOK -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val sh = Look.wideShape(game, any = true)
                    Box(Modifier.size(150.dp, 140.dp).graphicsLayer { rotationX = 26f; cameraDistance = 6f * density }
                        .shadow(10.dp, sh).background(Brush.verticalGradient(Look.rimColors(game, any = true)), sh).padding(7.dp)
                        .clip(sh).background(Brush.radialGradient(Look.feltColors(game, any = true))), contentAlignment = Alignment.Center) {
                        if (game == "farkle") {
                            val d = Look.DICE.getOrElse(Look.farkleDice) { Look.DICE[0] }.colors
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(3) { Box(Modifier.size(26.dp).background(d[0], RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { Box(Modifier.size(6.dp).background(d[1], CircleShape)) } }
                            }
                        } else Box(Modifier.size(30.dp, 42.dp).background(Color.White, RoundedCornerShape(5.dp)).border(2.dp, Look.CARD_EDGES[Look.edgeOf(game)].colors[0], RoundedCornerShape(5.dp)))
                    }
                }
                // فاركل (قديم): نرد على طاولته باللون المختار
                "farkle" -> Box(Modifier.size(230.dp, 130.dp).background(Look.cardsFeltAny(game), RoundedCornerShape(65.dp))
                    .border(3.dp, Look.cardsRimAny(game), RoundedCornerShape(65.dp)), contentAlignment = Alignment.Center) {
                    val d = Look.DICE.getOrElse(Look.farkleDice) { Look.DICE[0] }.colors
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { Box(Modifier.size(34.dp).background(d[0], RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { Box(Modifier.size(7.dp).background(d[1], CircleShape)) } }
                    }
                }
                in Look.CARD_GAMES -> Box(Modifier.size(230.dp, 130.dp).background(Look.cardsFeltAny(game), RoundedCornerShape(65.dp))
                    .border(3.dp, Look.cardsRimAny(game), RoundedCornerShape(65.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(30.dp, 42.dp).background(Color.White, RoundedCornerShape(5.dp)).border(2.dp, Look.CARD_EDGES[Look.edgeOf(game)].colors[0], RoundedCornerShape(5.dp)))
                }
                // البلياردو: الطاولة المختارة، والعصا المختارة قدامها
                "pool" -> Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val c = androidx.compose.ui.platform.LocalContext.current
                    val img = remember(Look.poolTableI) {
                        c.assets.open(PoolArt.TABLES.getOrElse(Look.poolTableI) { PoolArt.TABLES[0] }.file).use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }?.asImageBitmap()
                    }
                    img?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxHeight().aspectRatio(1200f / 2288f)) }
                    CueSwatch(Look.poolCueI, Look.poolShapeI, Modifier.weight(1f).height(40.dp), 0.45f)
                }
                "jackaroo" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    JkSwatch(Look.JK_BOARDS.getOrElse(Look.jkBoard) { Look.JK_BOARDS[0] }.colors, 130f)
                    Box(Modifier.size(44.dp, 62.dp).background(Color.White, RoundedCornerShape(6.dp)).border(2.dp, Look.CARD_EDGES.getOrElse(Look.edgeOf(game)) { Look.CARD_EDGES[0] }.colors[0], RoundedCornerShape(6.dp)))
                }
                else -> {
                    val d = Look.DICE[Look.ludoDice].colors
                    Box(Modifier.size(70.dp).shadow(8.dp, RoundedCornerShape(16.dp)).background(d[0], RoundedCornerShape(16.dp)).padding(12.dp)) {
                        Box(Modifier.size(10.dp).background(d[1], CircleShape).align(Alignment.TopStart))
                        Box(Modifier.size(10.dp).background(d[1], CircleShape).align(Alignment.Center))
                        Box(Modifier.size(10.dp).background(d[1], CircleShape).align(Alignment.BottomEnd))
                    }
                }
            }
        }
        when (game) {
            "ui" -> {
                Section("لون الواجهة") {
                    UiTheme.COLORS.forEachIndexed { i, o -> Choice(o.name, UiTheme.color == i, { UiTheme.color = i; UiTheme.save() }) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(o.glow, o.deep))).border(3.dp, o.mid, CircleShape))
                    } }
                }
                Section("الخلفية") {
                    UiTheme.BACKGROUNDS.forEachIndexed { i, n -> Choice(n, UiTheme.background == i, { UiTheme.background = i; UiTheme.save() }) {
                        Box(Modifier.size(48.dp, 40.dp).clip(RoundedCornerShape(10.dp)).goldBackdrop(UiTheme.cur, i))
                    } }
                }
            }
            "baloot" -> {
                Section("ترتيب الطاولة") {
                    Look.BALOOT_LAYOUTS.forEachIndexed { i, n -> Choice(n, Look.balootLayout == i, { pick { Look.balootLayout = i } }) { LayoutSwatch(under = i == 1) } }
                }
                Section("شكل الطاولة") {
                    Look.SHAPES.forEachIndexed { i, n -> Choice(n, Look.balootShape == i, { pick { Look.balootShape = i } }) {
                        Box(Modifier.size(48.dp, 36.dp).background(Color(0xFF1B7557), shapeOf(i)).border(3.dp, Color(0xFF8B5A2B), shapeOf(i)))
                    } }
                }
                Section("لون الطاولة") {
                    Look.FELTS.forEachIndexed { i, o -> Choice(o.name, Look.balootFelt == i, { pick { Look.balootFelt = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.radialGradient(o.colors), RoundedCornerShape(12.dp)))
                    } }
                }
                Section("حافة الطاولة") {
                    Look.RIMS.forEachIndexed { i, o -> Choice(o.name, Look.balootRim == i, { pick { Look.balootRim = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.verticalGradient(o.colors), CircleShape))
                    } }
                }
                CardLooks("baloot")
            }
            "domino" -> {
                Section("لون الطاولة") {
                    Look.FELTS.forEachIndexed { i, o -> Choice(o.name, Look.dominoFelt == i, { pick { Look.dominoFelt = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.radialGradient(o.colors), RoundedCornerShape(12.dp)))
                    } }
                }
                Section("حافة الطاولة") {
                    Look.RIMS.forEachIndexed { i, o -> Choice(o.name, Look.dominoRim == i, { pick { Look.dominoRim = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.verticalGradient(o.colors), RoundedCornerShape(10.dp)))
                    } }
                }
                Section("لون الأحجار") {
                    Look.TILES.forEachIndexed { i, o -> Choice(o.name, Look.dominoTile == i, { pick { Look.dominoTile = i } }) {
                        Box(Modifier.size(48.dp, 24.dp).background(o.colors[0], RoundedCornerShape(5.dp)).border(1.dp, o.colors[2], RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(6.dp).background(o.colors[1], CircleShape))
                        }
                    } }
                }
                Section("حجم الأحجار") {
                    Look.SIZES.forEachIndexed { i, (n, s) -> Choice(n, Look.dominoSize == i, { pick { Look.dominoSize = i } }) {
                        Box(Modifier.size((22 * s).dp, (40 * s).dp).background(Color(0xFFFAF7EE), RoundedCornerShape(4.dp)))
                    } }
                }
            }
            in Look.CARD_GAMES -> {
                if (game in Look.WIDE_LOOK) Section("شكل الطاولة") {
                    Look.WIDE_SHAPES.forEachIndexed { i, n -> Choice(n, (Look.gameShape[game] ?: 0) == i, { pick { Look.gameShape[game] = i } }) {
                        val sh = when (i) { 1 -> RoundedCornerShape(16); 2 -> CutCornerShape(14); 3 -> RoundedCornerShape(4); else -> RoundedCornerShape(42) }
                        Box(Modifier.size(40.dp, 44.dp).background(Look.cardsFeltAny(game), sh).border(3.dp, Look.cardsRimAny(game), sh))
                    } }
                }
                Section("لون الطاولة") {
                    Look.FELTS.forEachIndexed { i, o -> Choice(o.name, (Look.gameFelt[game] ?: 0) == i, { pick { Look.gameFelt[game] = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.radialGradient(o.colors), RoundedCornerShape(12.dp)))
                    } }
                }
                Section("حافة الطاولة") {
                    Look.RIMS.forEachIndexed { i, o -> Choice(o.name, (Look.gameRim[game] ?: 0) == i, { pick { Look.gameRim[game] = i } }) {
                        Box(Modifier.size(40.dp).background(Brush.verticalGradient(o.colors), CircleShape))
                    } }
                }
                // التريكس: شكل الطاولة (الزوايا بس، والمقاس نفسه)
                if (game == "trix") Section("شكل الطاولة") {
                    Look.TRIX_SHAPES.forEachIndexed { i, n -> Choice(n, Look.trixShape == i, { pick { Look.trixShape = i } }) {
                        val sh = when (i) { 1 -> RoundedCornerShape(7.dp); 2 -> CutCornerShape(7.dp); 3 -> RoundedCornerShape(2.dp); else -> RoundedCornerShape(14.dp) }
                        Box(Modifier.size(52.dp, 36.dp).background(Look.cardsFeltAny(game), sh).border(2.dp, Look.cardsRimAny(game), sh))
                    } }
                }
                // فاركل: لون النرد بدل الورق. لونو ورقها بتصميمها الخاص (ما يتغير وجهها)
                if (game == "farkle") Section("لون النرد") {
                    Look.DICE.forEachIndexed { i, o -> Choice(o.name, Look.farkleDice == i, { pick { Look.farkleDice = i } }) {
                        Box(Modifier.size(38.dp).background(o.colors[0], RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(8.dp).background(o.colors[1], CircleShape))
                        }
                    } }
                }
                // وجه الورق وإطاره: لهالعبة بس
                else if (game != "lono") CardLooks(game)
            }
            "jackaroo" -> {
                Section("لوحة الجاكارو") {
                    Look.JK_BOARDS.forEachIndexed { i, o -> Choice(o.name, Look.jkBoard == i, { pick { Look.jkBoard = i } }) { JkSwatch(o.colors, 42f) } }
                }
                CardLooks(game)
            }
            "pool" -> {
                Section("لون الطاولة") {
                    PoolArt.TABLES.forEachIndexed { i, o -> Choice(o.name, Look.poolTableI == i, { pick { Look.poolTableI = i } }) {
                        Box(Modifier.size(34.dp, 44.dp).background(Brush.radialGradient(listOf(Color(o.light), Color(o.dark))), RoundedCornerShape(7.dp)).border(4.dp, Color(0xFF5C3A1A), RoundedCornerShape(7.dp)))
                    } }
                }
                Section("لون العصا") {
                    PoolArt.CUES.forEachIndexed { i, o -> Choice(o.name, Look.poolCueI == i, { pick { Look.poolCueI = i } }) { CueSwatch(i, Look.poolShapeI, Modifier.size(72.dp, 24.dp)) } }
                }
                Section("شكل العصا") {
                    PoolArt.SHAPES.forEachIndexed { i, n -> Choice(n, Look.poolShapeI == i, { pick { Look.poolShapeI = i } }) { CueSwatch(Look.poolCueI, i, Modifier.size(72.dp, 24.dp)) } }
                }
            }
            else -> Section("نرد اللودو") {
                Look.DICE.forEachIndexed { i, o -> Choice(o.name, Look.ludoDice == i, { pick { Look.ludoDice = i } }) {
                    Box(Modifier.size(38.dp).background(o.colors[0], RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(8.dp).background(o.colors[1], CircleShape))
                    }
                } }
            }
        }
        // خلفية شاشة الطاولة: لكل لعبة لحالها، ومستقلة عن لون الطاولة
        if (game in Look.BG_GAMES) Section("خلفية الشاشة") {
            Look.BGS.forEachIndexed { i, o -> Choice(o.name, (Look.gameBg[game] ?: 0) == i, { pick { Look.gameBg[game] = i } }) {
                Box(Modifier.size(48.dp, 40.dp).clip(RoundedCornerShape(10.dp)).then(
                    if (o.colors.isEmpty()) Modifier.goldBackdrop() else Modifier.background(Brush.radialGradient(o.colors))
                ).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp)))
            } }
        }
    }
}

/** مقبض العصا بشكله ولونه (من from إلى آخرها، على العرض كامل) */
@Composable
private fun CueSwatch(color: Int, shape: Int, modifier: Modifier, from: Float = 0.56f) {
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    androidx.compose.foundation.Canvas(modifier.clip(RoundedCornerShape(3.dp))) {
        val len = size.width / (1 - from)
        val h = 13.dp.toPx()
        drawIntoCanvas { c ->
            c.save(); c.translate(-from * len, size.height / 2)
            PoolArt.drawCue(c.nativeCanvas, paint, len, h * 0.43f, h, color, shape)
            c.restore()
        }
    }
}

/** صورة مصغرة للوحة الجاكارو: إطارها ووجهها وخانة محفورة */
@Composable
private fun JkSwatch(c: List<Color>, size: Float) {
    Box(Modifier.size(size.dp).background(Brush.linearGradient(c.subList(2, 4)), CutCornerShape(29)), contentAlignment = Alignment.Center) {
        Box(Modifier.size((size * 0.86f).dp).background(Brush.linearGradient(c.take(2)), CutCornerShape(29)), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy((size * 0.07f).dp)) {
                repeat(3) { Box(Modifier.size((size * 0.15f).dp).background(Brush.verticalGradient(c.subList(4, 6)), CircleShape)) }
            }
        }
    }
}

/** وجه الورق وإطاره: كل لعبة ورق لها اختيارها لحالها */
@Composable
private fun CardLooks(game: String) {
    val pick = { f: () -> Unit -> f(); Look.save() }
    Section("وجه الورق") {
        Look.FACES.forEachIndexed { i, n -> Choice(n, Look.faceOf(game) == i, { pick { Look.setFace(game, i) } }) {
            val (bg, ink) = when (i) { 2 -> Color(0xFFFFF8E1) to Color(0xFF2A1E05); 3 -> Color(0xFF1F2A35) to Color(0xFFF1DDA0); else -> Color.White to Color(0xFF111111) }
            Box(Modifier.size(30.dp, 42.dp).background(bg, RoundedCornerShape(5.dp)).border(1.dp, if (i >= 2) Color(0xFFD9B45A) else Color(0xFFCFC9B8), RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                Text(if (i == 1) "A" else "♠", color = ink, fontSize = if (i == 1) 20.sp else 18.sp, fontWeight = FontWeight.ExtraBold)
            }
        } }
    }
    Section("إطار الورق") {
        Look.CARD_EDGES.forEachIndexed { i, o -> Choice(o.name, Look.edgeOf(game) == i, { pick { Look.setEdge(game, i) } }) {
            Box(Modifier.size(28.dp, 40.dp).background(Color.White, RoundedCornerShape(5.dp)).border(2.dp, o.colors[0], RoundedCornerShape(5.dp)))
        } }
    }
}

/** صورة مصغرة لترتيب شاشة البلوت: الطاولة، وأوراقك، والأزرار */
@Composable
private fun LayoutSwatch(under: Boolean) {
    val bar: @Composable () -> Unit = { Box(Modifier.size(30.dp, 4.dp).background(Palette.gold, CircleShape)) }
    Column(Modifier.size(46.dp, 44.dp).background(Color(0x59000000), RoundedCornerShape(7.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(26.dp, 13.dp).background(Color(0xFF1B7557), RoundedCornerShape(50)))
        if (!under) bar()
        Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
            repeat(4) {
                Box(Modifier.size(12.dp, 17.dp).background(Color.White, RoundedCornerShape(1.5.dp)).border(0.5.dp, Color(0x59000000), RoundedCornerShape(1.5.dp)))
            }
        }
        if (under) bar()
    }
}
