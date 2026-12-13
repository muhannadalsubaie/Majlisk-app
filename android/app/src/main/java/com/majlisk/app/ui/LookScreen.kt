package com.majlisk.app.ui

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
fun LookScreen(onBack: () -> Unit) {
    // «الواجهة»: لون الواجهة الذهبية وخلفيتها (أول تبويب)
    var game by remember { mutableStateOf("ui") }
    val pick = { f: () -> Unit -> f(); Look.save() }
    Screen {
        TopBar("المظهر", onBack = onBack)
        // خيار واحد: تختار منه (الواجهة أو اللعبة)، والصفحة تحته تتغير حسب اختيارك
        // البولينج (تجريبي): للحسابات المسموح لها بالخادم التجريبي بس
        val bowlingAllowed by com.majlisk.app.data.Features.staging.collectAsState()
        val items = listOf("ui" to "الواجهة", "baloot" to "بلوت", "domino" to "دومينو", "jackaroo" to "جاكارو", "ludo" to "لودو",
            "tarneeb" to "طرنيب", "trix" to "تريكس", "konkan" to "كنكان", "shayeb" to "شايب") +
            (if (bowlingAllowed) listOf("bowling" to "بولينج") else emptyList())
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var bowlBall by remember { mutableStateOf(com.majlisk.app.bowling.BowlingLooks.ball(ctx)) }
        var bowlHall by remember { mutableStateOf(com.majlisk.app.bowling.BowlingLooks.hall(ctx)) }
        val label = (items.firstOrNull { it.first == game } ?: items[0]).second
        var open by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth()) {
            SecondaryButton("تخصيص المظهر: $label ▾", { open = true }, fill = true, description = "تخصيص المظهر، $label، قائمة")
            androidx.compose.material3.DropdownMenu(open, { open = false }, containerColor = Palette.green800) {
                items.forEach { (id, n) ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (id == game) "✓ $n" else n, color = Palette.text, fontSize = 17.sp) },
                        onClick = { game = id; open = false },
                    )
                }
            }
        }
        // معاينة
        Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF23303D), Pro.night))).clearAndSetSemantics { },
            contentAlignment = Alignment.Center) {
            when (game) {
                // البولينج: القاعة المختارة وكورتك فوقها
                "bowling" -> Box(Modifier.size(150.dp).clip(RoundedCornerShape(18.dp)).clearAndSetSemantics {
                    contentDescription = "معاينة: قاعة " + com.majlisk.app.bowling.BowlingLooks.HALLS.first { it.id == bowlHall }.name + " وكورة " + (com.majlisk.app.bowling.BowlingLooks.BALLS.firstOrNull { it.id == bowlBall }?.name ?: "") }) {
                    val hall = com.majlisk.app.bowling.BowlingLooks.HALLS.first { it.id == bowlHall }
                    val ball = com.majlisk.app.bowling.BowlingLooks.BALLS.firstOrNull { it.id == bowlBall } ?: com.majlisk.app.bowling.BowlingLooks.BALLS[0]
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(hall.image), null, Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(ball.image), null,
                        Modifier.size(64.dp).align(Alignment.BottomCenter).padding(bottom = 6.dp))
                }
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
                in Look.CARD_GAMES -> Box(Modifier.size(230.dp, 130.dp).background(Look.cardsFeltAny(game), RoundedCornerShape(65.dp))
                    .border(3.dp, Look.cardsRimAny(game), RoundedCornerShape(65.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(30.dp, 42.dp).background(Color.White, RoundedCornerShape(5.dp)).border(2.dp, Look.CARD_EDGES[Look.edgeOf(game)].colors[0], RoundedCornerShape(5.dp)))
                }
                "jackaroo" -> Box(Modifier.size(130.dp).background(Brush.linearGradient(Look.JK_BOARDS[Look.jkBoard].colors.take(2)), CutCornerShape(29)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp).background(Look.JK_BOARDS[Look.jkBoard].colors[2], CutCornerShape(29)))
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
            "bowling" -> {
                Section("قاعة البولينج") {
                    com.majlisk.app.bowling.BowlingLooks.HALLS.forEach { h ->
                        Choice(h.name, bowlHall == h.id, { bowlHall = h.id; com.majlisk.app.bowling.BowlingLooks.setHall(ctx, h.id) }, desc = h.desc) {
                            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(h.image), null,
                                Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        }
                    }
                }
                Section("كورتك") {
                    com.majlisk.app.bowling.BowlingLooks.BALLS.forEach { b ->
                        Choice(b.name, bowlBall == b.id, { bowlBall = b.id; com.majlisk.app.bowling.BowlingLooks.setBall(ctx, b.id) }, desc = b.desc) {
                            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(b.image), null, Modifier.size(44.dp))
                        }
                    }
                }
            }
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
                // وجه الورق وإطاره: لهالعبة بس
                CardLooks(game)
            }
            "jackaroo" -> Section("لوحة الجاكارو") {
                Look.JK_BOARDS.forEachIndexed { i, o -> Choice(o.name, Look.jkBoard == i, { pick { Look.jkBoard = i } }) {
                    Box(Modifier.size(42.dp).background(Brush.linearGradient(o.colors.take(2)), CutCornerShape(29)), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(14.dp).background(o.colors[2], CutCornerShape(29)))
                    }
                } }
            }
            else -> Section("نرد اللودو") {
                Look.DICE.forEachIndexed { i, o -> Choice(o.name, Look.ludoDice == i, { pick { Look.ludoDice = i } }) {
                    Box(Modifier.size(38.dp).background(o.colors[0], RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(8.dp).background(o.colors[1], CircleShape))
                    }
                } }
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
