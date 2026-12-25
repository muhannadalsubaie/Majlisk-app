package com.majlisk.app.ui

import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ripple
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.majlisk.app.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** شاشة كاملة قابلة للتمرير بخلفية التطبيق */
@Composable
fun Screen(modifier: Modifier = Modifier, scroll: Boolean = true, fill: Boolean = false, backdrop: List<androidx.compose.ui.graphics.Color>? = null, content: @Composable ColumnScope.() -> Unit) {
    // خلفية بعمق: أفتح قليلاً في الوسط وأغمق عند الأطراف. backdrop: خلفية الطاولة المختارة من «المظهر» بدل خلفية التطبيق
    Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.drawBehind {
        drawRect(Brush.radialGradient(backdrop, androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.45f), size.maxDimension * 0.75f))
    } else if (Palette.goldMode) Modifier.goldBackdrop() else Modifier.background(Brush.radialGradient(listOf(Palette.green800, Palette.green900), radius = 1400f)))) {
        // fill: المحتوى يملأ طول الشاشة على الأقل، فيقدر Spacer(weight) يدفع ما بعده لأسفلها
        if (fill) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                // التمرير بس لو المحتوى أطول من الشاشة (كانت الطاولة تنسحب وتتمطط كأنها صفحتين وهي كاملة)
                val state = rememberScrollState()
                val inner = if (scroll) Modifier.verticalScroll(state, enabled = state.maxValue > 0) else Modifier
                Column(
                    Modifier.fillMaxWidth().then(inner).heightIn(min = maxHeight).padding(horizontal = 16.dp, vertical = 12.dp).then(modifier),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content,
                )
            }
        } else {
            val m = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)
            Column(
                (if (scroll) m.verticalScroll(rememberScrollState()) else m).then(modifier),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

/** عنوان يقرؤه قارئ الشاشة كعنوان، ويأخذ التركيز عند فتح الشاشة */
@Composable
fun Title(text: String, modifier: Modifier = Modifier, focus: Boolean = true) {
    val req = remember { FocusRequester() }
    Text(
        text,
        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
        color = Palette.gold,
        modifier = modifier.semantics { heading() }.focusRequester(req),
    )
    if (focus) LaunchedEffect(text) { runCatching { req.requestFocus() } }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = Palette.gold, modifier = Modifier.semantics { heading() })
}

/** شريط أعلى الشاشة: سهم الرجوع في البداية (اليمين في العربي)، والعنوان في النص */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, tabRoot: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    // صفحات التبويب الذهبية (الرئيسية، الأصدقاء، الطاولات، المظهر، الباقة، حسابي، الإعدادات): التبويب تحت يكفي، بدون «رجوع»
    val hideBack = tabRoot && LocalInGoldTabs.current
    val back = onBack != null && !hideBack
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (back) BackArrow(onBack!!)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Title(title) }
        actions()
        // مكان بقد السهم على الجهة الثانية: العنوان يبقى في نص الصفحة
        if (back) androidx.compose.foundation.layout.Spacer(Modifier.size(44.dp))
    }
}

/** زر الرجوع أعلى الصفحة: سهم بس، يأشر لجهة البداية (لليمين في العربي)، ويُقرأ «رجوع» */
@Composable
fun BackArrow(onClick: () -> Unit) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = androidx.compose.foundation.shape.CircleShape
    val base = Palette.green700
    val label = com.majlisk.app.i18n.tr("رجوع")
    Box(
        Modifier.size(44.dp)
            .graphicsLayer { val k = if (pressed) 0.94f else 1f; scaleX = k; scaleY = k }
            .shadow(if (pressed) 1.dp else 5.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.22f), base, lerp(base, Color.Black, 0.18f))), shape)
            .border(1.dp, Palette.gold, shape)
            .clickable(interaction, ripple(), role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label; this.role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        val ink = Palette.text
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val w = size.width; val h = size.height; val sw = 2.6.dp.toPx()
            val d = if (rtl) 1f else -1f
            val tip = androidx.compose.ui.geometry.Offset(w / 2 + d * w * 0.42f, h / 2)
            val tail = androidx.compose.ui.geometry.Offset(w / 2 - d * w * 0.42f, h / 2)
            val cap = androidx.compose.ui.graphics.StrokeCap.Round
            drawLine(ink, tail, tip, sw, cap)
            drawLine(ink, tip, androidx.compose.ui.geometry.Offset(tip.x - d * w * 0.34f, h / 2 - h * 0.34f), sw, cap)
            drawLine(ink, tip, androidx.compose.ui.geometry.Offset(tip.x - d * w * 0.34f, h / 2 + h * 0.34f), sw, cap)
        }
    }
}

/** الشاشة معروضة داخل تبويبات الواجهة الذهبية (شريط التبويب تحت) */
val LocalInGoldTabs = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * زر بارز ثلاثي الأبعاد: تدرّج لوني من الأعلى للأسفل وظل تحته، وينضغط للداخل عند اللمس.
 * كل أزرار التطبيق تُبنى منه، فتغيير شكلها يكون هنا فقط.
 */
@Composable
fun RaisedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    base: Color = Palette.gold,
    content: Color = Palette.green900,
    border: Color? = null,
    enabled: Boolean = true,
    description: String? = null,
    minHeight: Dp = 52.dp,
    padding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    fontSize: TextUnit = 18.sp,
    maxLines: Int = Int.MAX_VALUE,
    /** ضغطة مطولة (اختياري)، وتظهر لقارئ الشاشة إجراءً باسم longClickLabel */
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                val k = if (pressed) 0.96f else 1f
                scaleX = k; scaleY = k
                translationY = if (pressed) 2.dp.toPx() else 0f
                alpha = if (enabled) 1f else 0.5f
            }
            .shadow(if (pressed || !enabled) 1.dp else 6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .background(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.22f), base, lerp(base, Color.Black, 0.18f))), shape)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .then(
                if (onLongClick != null) Modifier.combinedClickable(
                    interactionSource = interaction, indication = ripple(), role = Role.Button,
                    onLongClickLabel = longClickLabel, onLongClick = onLongClick,
                    onClick = { if (enabled) onClick() },
                )
                else Modifier.clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onClick),
            )
            .describe(description)
            // قارئ الشاشة: الضغطة المطولة إجراء باسمها (سحب لفوق أو تحت) مثل الآيفون
            .then(if (onLongClick != null && longClickLabel != null) Modifier.semantics {
                customActions = listOf(com.majlisk.app.i18n.A11yAction(longClickLabel) { onLongClick(); true })
            } else Modifier)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        // له وصف خاص: النص الظاهر ما يُقرأ (كان قارئ الشاشة يقرأ الوصف ثم النص، فتنقرأ الطاولة مرتين)
        Text(text, color = content, fontSize = fontSize, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = maxLines, softWrap = maxLines > 1,
            modifier = if (description != null) Modifier.clearAndSetSemantics { } else Modifier)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, description: String? = null) =
    RaisedButton(text, onClick, modifier.fillMaxWidth(), enabled = enabled, description = description)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, description: String? = null, fill: Boolean = false, onLongClick: (() -> Unit)? = null, longClickLabel: String? = null) =
    RaisedButton(
        text, onClick, if (fill) modifier.fillMaxWidth() else modifier,
        base = Palette.green700, content = Palette.text, border = Palette.gold, enabled = enabled, description = description, minHeight = 48.dp,
        onLongClick = onLongClick, longClickLabel = longClickLabel,
    )

/** زر في صف أزرار: يتقاسم العرض مع جيرانه، سطر واحد وطول ثابت، فالصف ما يطول ويدف اللي تحته */
@Composable
fun RowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) =
    RaisedButton(
        text, onClick, modifier,
        base = if (primary) Palette.gold else Palette.green700, content = if (primary) Palette.green900 else Palette.text, border = if (primary) null else Palette.gold,
        minHeight = 44.dp, padding = PaddingValues(horizontal = 4.dp, vertical = 8.dp), fontSize = 14.sp, maxLines = 1,
    )

/** زر الرجوع: صغير في كل الشاشات والقوائم (مع مساحة لمس كافية) */
@Composable
fun BackButton(onClick: () -> Unit, text: String = "رجوع", modifier: Modifier = Modifier) =
    RaisedButton(
        text, onClick, modifier, base = Palette.green700, content = Palette.text, border = Palette.gold,
        minHeight = 40.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp), fontSize = 14.sp,
    )

/** زر صغير (المزايدة، وأزرار صفوف المقاعد) */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true, description: String? = null, compact: Boolean = false) =
    if (compact) RaisedButton(
        text, onClick,
        base = if (primary) Palette.gold else Palette.green700,
        content = if (primary) Palette.green900 else Palette.text,
        border = if (primary) null else Palette.gold,
        enabled = enabled, description = description,
        minHeight = 36.dp, padding = PaddingValues(horizontal = 7.dp, vertical = 5.dp), fontSize = 12.sp, maxLines = 1,
    ) else RaisedButton(
        text, onClick, Modifier.widthIn(min = 64.dp),
        base = if (primary) Palette.gold else Palette.green700,
        content = if (primary) Palette.green900 else Palette.text,
        border = if (primary) null else Palette.gold,
        enabled = enabled, description = description,
        minHeight = 44.dp, padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), fontSize = 15.sp,
    )

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Boolean = true) =
    RaisedButton(text, onClick, if (fill) modifier.fillMaxWidth() else modifier, base = Palette.danger, content = Color.White, minHeight = 48.dp)

/** وصف مختلف عن النص الظاهر (مثل "دعوة صديق للمقعد 2") */
fun Modifier.describe(description: String?): Modifier =
    if (description == null) this else this.semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(description) }

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Palette.textDim, fontSize = 14.sp, modifier = modifier)
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, modifier = modifier)
}

/** مفتاح تشغيل/إيقاف بعنوان ووصف: الصف كله عنصر واحد لقارئ الشاشة */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null) {
    Column(
        Modifier.fillMaxWidth()
            .background(Palette.green800, RoundedCornerShape(14.dp))
            .border(1.dp, if (checked) Palette.gold else Palette.green700, RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .semantics(mergeDescendants = true) { stateDescription = com.majlisk.app.i18n.tr(if (checked) "مفعّل" else "غير مفعّل") }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.text, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(
                checked = checked, onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Palette.green900, checkedTrackColor = Palette.gold, checkedBorderColor = Palette.gold,
                    uncheckedThumbColor = Palette.textDim, uncheckedTrackColor = Palette.green700, uncheckedBorderColor = Palette.green700,
                ),
            )
        }
    }
}

/** صف بعنصر ونص على اليمين وأزرار على اليسار */
@Composable
fun ItemRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).background(Palette.green800, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** نافذة منبثقة بعنوان: قارئ الشاشة يبقى داخلها حتى تُغلق */
@Composable
fun MajliskDialog(title: String, onDismiss: () -> Unit, scroll: androidx.compose.foundation.ScrollState? = null, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    // وهي مفتوحة: إيماءات اللعبة (الدور عند مين، المشاريع...) واقفة
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.majlisk.app.table.TableGestures.openDialogs++
        onDispose { com.majlisk.app.table.TableGestures.openDialogs-- }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()
                .background(Palette.green800, RoundedCornerShape(14.dp))
                .border(1.dp, Palette.gold, RoundedCornerShape(14.dp))
                .verticalScroll(scroll ?: rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // سهم الرجوع فوق في البداية (اليمين في العربي)، والعنوان في النص
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onBack != null) BackArrow(onBack)
                Text(title, color = Palette.gold, fontSize = 21.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { heading() })
                if (onBack != null) androidx.compose.foundation.layout.Spacer(Modifier.size(44.dp))
            }
            content()
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, danger: Boolean = false, onConfirm: () -> Unit, onCancel: () -> Unit) {
    MajliskDialog(title, onCancel, onBack = onCancel) {
        Body(message)
        if (danger) DangerButton(confirm, onConfirm) else PrimaryButton(confirm, onConfirm)
    }
}

/** قسم ينفتح وينقفل (الإعدادات): عنوان بأيقونة وسهم، وتحته محتواه لما ينفتح */
@Composable
fun FoldSection(icon: String, title: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().background(Palette.green800, shape).border(1.dp, Palette.gold.copy(alpha = if (open) 0.45f else 0.18f), shape)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = com.majlisk.app.i18n.tr(title)
                    stateDescription = com.majlisk.app.i18n.tr(if (open) "مفتوح" else "مغلق")
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(icon, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
            Text(title, color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics { })
            Text(if (open) "▴" else "▾", color = Palette.goldSoft, fontSize = 18.sp, modifier = Modifier.clearAndSetSemantics { })
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

/** صف يفتح صفحة (بدون محتوى ينفتح تحته) بنفس شكل الأقسام */
@Composable
fun LinkSection(icon: String, title: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).background(Palette.green800, shape).border(1.dp, Palette.gold.copy(alpha = 0.18f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = com.majlisk.app.i18n.tr(title) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(icon, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { })
        Text(title, color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).clearAndSetSemantics { })
        Text(if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) "‹" else "›", color = Palette.goldSoft, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
    }
}


/**
 * زر/بطاقة بارزة (ثلاثية الأبعاد): حافة غامقة تحتها بعمق depth وظل، والوجه بتدرّج ولمعة خفيفة فوق.
 * الحافة تنرسم تحت الوجه، فنترك لها مكان (padding تحت)
 */
fun Modifier.raised3d(face: Brush, edge: Color, shape: androidx.compose.ui.graphics.Shape, depth: androidx.compose.ui.unit.Dp = 6.dp, rim: Color = Color.White.copy(alpha = 0.18f)): Modifier =
    this.padding(bottom = depth)
        .drawBehind {
            val o = shape.createOutline(size, layoutDirection, this)
            val d = depth.toPx()
            // ظل ناعم تحت الحافة
            translate(top = d + 3.dp.toPx()) { drawOutline(o, Color.Black.copy(alpha = 0.35f)) }
            translate(top = d) { drawOutline(o, edge) }
        }
        .background(face, shape)
        .border(1.dp, Brush.verticalGradient(listOf(rim, Color.Transparent)), shape)

/** ألوان البروز الجاهزة: ذهبي (الزر الأساسي)، أخضر، وغامق (البطاقات والأزرار الثانوية) */
object Raised {
    val gold = Brush.verticalGradient(listOf(Color(0xFFF3DA7A), Color(0xFFD4AF37), Color(0xFFB08A22)))
    val goldEdge = Color(0xFF7A5D12)
    val green = Brush.verticalGradient(listOf(Color(0xFF2F8A62), Color(0xFF1B4D39)))
    val greenEdge = Color(0xFF0A2619)
    val dark = Brush.verticalGradient(listOf(Color(0xFF1D4C39), Color(0xFF123327)))
    val darkEdge = Color(0xFF061710)
}

/** بدون نت: الزر باهت ومكتوب تحته «يحتاج إنترنت»، والضغط يقولها بس (ما يفتح شي) */
const val NEEDS_NET = "يحتاج إنترنت"

/** الألعاب الجديدة اللي تطلع: بدون نت كلها (محركها داخل التطبيق)، حتى لو ما وصلت القائمة ولا مرة */
@Composable
fun shownNewGames(): List<String> = com.majlisk.app.data.Features.stagingGames.collectAsState().value.let { if (isOffline()) com.majlisk.app.data.STAGING_CARD_GAMES else it }

/** ما فيه نت الحين */
@Composable
fun isOffline(): Boolean = !com.majlisk.app.data.Net.online.collectAsState().value

fun netClick(needs: Boolean, f: () -> Unit): () -> Unit = if (needs) ({ com.majlisk.app.a11y.Announcer.announce(NEEDS_NET) }) else f

@Composable
fun NeedsNetLabel(color: Color = Palette.textDim) =
    androidx.compose.material3.Text(com.majlisk.app.i18n.tr(NEEDS_NET), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        modifier = Modifier.clearAndSetSemantics { })
