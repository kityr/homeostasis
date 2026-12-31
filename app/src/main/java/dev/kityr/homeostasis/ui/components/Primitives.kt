package dev.kityr.homeostasis.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.ButtonStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.ErrorStyle
import dev.kityr.homeostasis.ui.theme.FieldLabelStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.InputStyle
import dev.kityr.homeostasis.ui.theme.LabelStyle
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun TuiCard(
    label: String,
    modifier: Modifier = Modifier,
    trailing: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HomeostasisColors.surface)
            .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
            .padding(HomeostasisDimens.cardPad),
        verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.cardGap),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = LabelStyle, color = HomeostasisColors.muted)
            if (trailing.isNotEmpty()) {
                Text(
                    trailing,
                    style = LabelStyle,
                    color = HomeostasisColors.muted,
                    textAlign = TextAlign.End,
                )
            }
        }
        content()
    }
}

@Composable
fun SegmentedMeter(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val ratio = when {
        !progress.isFinite() -> 0f
        progress < 0f -> 0f
        progress > 1f -> 1f
        else -> progress
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(HomeostasisDimens.meterHeight),
    ) {
        drawRect(HomeostasisColors.border)
        if (ratio <= 0f) return@Canvas
        val gap = 2.dp.toPx()
        var cells = ((size.width + gap) / (8.dp.toPx())).toInt()
        if (cells < 1) cells = 1
        val cellWidth = (size.width - gap * (cells - 1)) / cells
        if (cellWidth < 1f) {
            drawRect(HomeostasisColors.bright, size = size.copy(width = size.width * ratio))
            return@Canvas
        }
        var filled = ceil(ratio * cells - 0.001f).toInt()
        if (filled < 1) filled = 1
        if (filled > cells) filled = cells
        for (i in 0 until filled) {
            drawRect(
                color = HomeostasisColors.bright,
                topLeft = Offset((cellWidth + gap) * i, 0f),
                size = size.copy(width = cellWidth),
            )
        }
    }
}

private const val METER_REWIND_STIFFNESS = 60f

@Composable
fun FastMeter(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val target = when {
        !progress.isFinite() -> 0f
        progress < 0f -> 0f
        progress > 1f -> 1f
        else -> progress
    }
    val animated = remember { Animatable(target) }
    LaunchedEffect(target) {
        if (target >= animated.value) {
            animated.snapTo(target)
        } else {
            animated.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 1f,
                    stiffness = METER_REWIND_STIFFNESS,
                ),
            )
        }
    }
    SegmentedMeter(
        progress = animated.value,
        modifier = modifier.semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(animated.value, 0f..1f)
        },
    )
}

class TuiPress(
    val interaction: MutableInteractionSource,
    val pressed: Boolean,
)

@Composable
fun rememberTuiPress(): TuiPress {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return TuiPress(interaction, pressed)
}

fun Modifier.tuiPressable(
    press: TuiPress,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier = this
    .semantics { stateDescription = if (press.pressed) "pressed" else "idle" }
    .clickable(
        interactionSource = press.interaction,
        indication = null,
        role = role,
        onClick = onClick,
    )

@Composable
fun TuiButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val press = rememberTuiPress()
    val normalBackground = if (primary) HomeostasisColors.bright else HomeostasisColors.raised
    val normalForeground = if (primary) HomeostasisColors.background else HomeostasisColors.text
    val background = if (press.pressed) normalForeground else normalBackground
    val foreground = if (press.pressed) normalBackground else normalForeground
    Box(
        modifier = modifier
            .let { if (testTag != null) it.testTag(testTag) else it }
            .fillMaxWidth()
            .height(HomeostasisDimens.controlHeight)
            .background(background)
            .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
            .tuiPressable(press, Role.Button, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = ButtonStyle, color = foreground)
    }
}

@Composable
fun TuiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val press = rememberTuiPress()
    val normalBackground = if (selected) HomeostasisColors.bright else Color.Transparent
    val normalForeground = if (selected) HomeostasisColors.background else HomeostasisColors.text
    val background = if (press.pressed) normalForeground else normalBackground
    val foreground = if (press.pressed) normalBackground else normalForeground
    Box(
        modifier = modifier
            .let { if (testTag != null) it.testTag(testTag) else it }
            .height(HomeostasisDimens.chipHeight)
            .background(background)
            .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
            .tuiPressable(press, Role.Button, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = ButtonStyle,
            color = foreground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
fun TuiDateField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val press = rememberTuiPress()
    val background = if (press.pressed) HomeostasisColors.text else HomeostasisColors.background
    val foreground = if (press.pressed) HomeostasisColors.background else HomeostasisColors.text
    Column(modifier = modifier) {
        Text(label, style = FieldLabelStyle, color = HomeostasisColors.muted)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .let { if (testTag != null) it.testTag(testTag) else it }
                .fillMaxWidth()
                .height(HomeostasisDimens.controlHeight)
                .background(background)
                .border(
                    HomeostasisDimens.borderWidth,
                    if (press.pressed) HomeostasisColors.bright else HomeostasisColors.border,
                )
                .tuiPressable(press, Role.Button, onClick)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(value, style = InputStyle, color = foreground)
                Text("pick", style = DetailStyle, color = HomeostasisColors.muted)
            }
        }
    }
}

@Composable
fun TuiField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    focused: Boolean,
    numeric: Boolean,
    multiline: Boolean = false,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {},
    testTag: String? = null,
) {
    Column(modifier = modifier) {
        Text(label, style = FieldLabelStyle, color = HomeostasisColors.muted)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (multiline) {
                        Modifier.heightIn(min = HomeostasisDimens.multilineFieldMinHeight)
                    } else {
                        Modifier.height(HomeostasisDimens.controlHeight)
                    },
                )
                .background(HomeostasisColors.background)
                .border(
                    HomeostasisDimens.borderWidth,
                    if (focused) HomeostasisColors.bright else HomeostasisColors.border,
                )
                .padding(
                    horizontal = 12.dp,
                    vertical = if (multiline) 8.dp else 0.dp,
                ),
            contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(placeholder, style = InputStyle, color = HomeostasisColors.muted)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = !multiline,
                minLines = if (multiline) 3 else 1,
                maxLines = if (multiline) 6 else 1,
                textStyle = InputStyle.copy(color = HomeostasisColors.text),
                cursorBrush = SolidColor(HomeostasisColors.bright),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (testTag != null) it.testTag(testTag) else it }
                    .onFocusChanged { if (it.isFocused && !focused) onFocus() },
            )
        }
    }
}

@Composable
fun TuiErrorLine(message: String, modifier: Modifier = Modifier) {
    if (message.isEmpty()) return
    Text(
        "! $message",
        style = ErrorStyle,
        color = HomeostasisColors.bright,
        modifier = modifier.fillMaxWidth(),
    )
}

private data class ParsedPath(val points: List<Offset>, val closed: Boolean)

private fun parseChartPath(path: String): ParsedPath {
    if (path.isBlank()) return ParsedPath(emptyList(), false)
    val points = ArrayList<Offset>()
    var closed = false
    var i = 0
    val n = path.length
    fun skipSpaces() {
        while (i < n && path[i].isWhitespace()) i++
    }
    fun readFloat(): Float? {
        skipSpaces()
        val start = i
        if (i < n && (path[i] == '-' || path[i] == '+')) i++
        var digits = false
        while (i < n && path[i] in '0'..'9') {
            i++
            digits = true
        }
        if (i < n && path[i] == '.') {
            i++
            while (i < n && path[i] in '0'..'9') {
                i++
                digits = true
            }
        }
        if (!digits) return null
        return path.substring(start, i).toFloatOrNull()
    }
    while (true) {
        skipSpaces()
        if (i >= n) break
        val c = path[i]
        if (c == 'M' || c == 'm' || c == 'L' || c == 'l') {
            i++
            continue
        }
        if (c == 'Z' || c == 'z') {
            closed = true
            i++
            continue
        }
        val x = readFloat() ?: break
        val y = readFloat() ?: break
        points.add(Offset(x, y))
    }
    return ParsedPath(points, closed)
}

@Composable
fun PathChart(
    trend: String,
    band: String,
    goal: String,
    modifier: Modifier = Modifier,
    reveal: Float = 1f,
    raw: String = "",
) {
    val trendPath = remember(trend) { parseChartPath(trend) }
    val bandPath = remember(band) { parseChartPath(band) }
    val goalPath = remember(goal) { parseChartPath(goal) }
    val rawPath = remember(raw) { parseChartPath(raw) }
    Canvas(
        modifier = modifier
            .clipToBounds()
            .background(HomeostasisColors.background),
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val scaleX = size.width / 100f
        val scaleY = size.height / 20f
        fun quantized(offset: Offset): Offset {
            val px = (offset.x * scaleX * 0.5f).roundToInt() * 2f
            val py = (offset.y * scaleY * 0.5f).roundToInt() * 2f
            return Offset(px, py)
        }
        fun buildPath(parsed: ParsedPath): Path {
            val p = Path()
            parsed.points.forEachIndexed { index, point ->
                val q = quantized(point)
                if (index == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
            }
            if (parsed.closed) p.close()
            return p
        }
        val revealClamped = reveal.coerceIn(0f, 1f)
        val stroke = Stroke(width = 1.dp.toPx())
        if (goalPath.points.size >= 2) {
            drawPath(buildPath(goalPath), HomeostasisColors.goalLine, style = stroke)
        }
        if (revealClamped > 0.001f) {
            clipRect(right = size.width * revealClamped) {
                if (bandPath.points.size >= 3) {
                    drawPath(buildPath(bandPath), HomeostasisColors.band)
                }
                if (trendPath.points.size >= 2) {
                    drawPath(buildPath(trendPath), HomeostasisColors.bright, style = stroke)
                }
                if (rawPath.points.isNotEmpty()) {
                    val dot = 3.dp.toPx()
                    for (point in rawPath.points) {
                        val q = quantized(point)
                        drawRect(
                            color = HomeostasisColors.text,
                            topLeft = Offset(q.x - dot / 2f, q.y - dot / 2f),
                            size = androidx.compose.ui.geometry.Size(dot, dot),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TuiPlaceholder(title: String, subtitle: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .padding(HomeostasisDimens.pagePad)
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxWidth()
                .background(HomeostasisColors.surface)
                .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
                .padding(HomeostasisDimens.cardPad),
            verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.cardGap),
        ) {
            Text(title, style = LabelStyle, color = HomeostasisColors.muted)
            Text(subtitle, style = BodyStyle, color = HomeostasisColors.text)
            Text("Coming in M6", style = DetailStyle, color = HomeostasisColors.muted)
        }
    }
}
