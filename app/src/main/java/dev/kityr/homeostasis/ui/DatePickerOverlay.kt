package dev.kityr.homeostasis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.domain.format.fmtClockForDate
import dev.kityr.homeostasis.domain.time.monthShort
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.ui.components.TuiChip
import dev.kityr.homeostasis.ui.components.rememberTuiPress
import dev.kityr.homeostasis.ui.components.tuiPressable
import dev.kityr.homeostasis.ui.form.DatePickerForm
import dev.kityr.homeostasis.ui.form.DatePickerTarget
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.LabelStyle

private val WEEKDAYS = listOf("mo", "tu", "we", "th", "fr", "sa", "su")

@Composable
fun BoxScope.DatePickerOverlay(form: DatePickerForm?, mainState: MainState) {
    if (form == null) return
    val backdropInteraction = remember { MutableInteractionSource() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HomeostasisColors.backdrop)
                .clickable(
                    interactionSource = backdropInteraction,
                    indication = null,
                    onClick = mainState::datePickerCancel,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(HomeostasisDimens.pagePad)
                .background(HomeostasisColors.surface)
                .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
                .padding(HomeostasisDimens.cardPad)
                .verticalScroll(rememberScrollState())
                .testTag("date-picker-panel"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                datePickerTitle(form.target),
                style = LabelStyle,
                color = HomeostasisColors.muted,
                modifier = Modifier.testTag("date-picker-title"),
            )
            Text(
                "${form.selected.format()} \u00B7 ${fmtClockForDate(form.selected)}",
                style = BodyStyle,
                color = HomeostasisColors.bright,
                modifier = Modifier.testTag("date-picker-value"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TuiChip(
                    label = "-10y",
                    selected = false,
                    onClick = { mainState.datePickerShiftYear(-10) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-year-back10",
                )
                TuiChip(
                    label = "-1y",
                    selected = false,
                    onClick = { mainState.datePickerShiftYear(-1) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-year-back",
                )
                Text(
                    form.year.toString(),
                    style = BodyStyle,
                    color = HomeostasisColors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.2f),
                )
                TuiChip(
                    label = "+1y",
                    selected = false,
                    onClick = { mainState.datePickerShiftYear(1) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-year-forward",
                )
                TuiChip(
                    label = "+10y",
                    selected = false,
                    onClick = { mainState.datePickerShiftYear(10) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-year-forward10",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TuiChip(
                    label = "<",
                    selected = false,
                    onClick = { mainState.datePickerShiftMonth(-1) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-month-prev",
                )
                Text(
                    monthShort(form.month),
                    style = BodyStyle,
                    color = HomeostasisColors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(2f),
                )
                TuiChip(
                    label = ">",
                    selected = false,
                    onClick = { mainState.datePickerShiftMonth(1) },
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-month-next",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WEEKDAYS.forEach { label ->
                    Text(
                        label,
                        style = DetailStyle,
                        color = HomeostasisColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val cells = form.cells()
            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (day in week) {
                        if (day == null) {
                            Spacer(Modifier.weight(1f).height(34.dp))
                        } else {
                            DateDayCell(
                                day = day,
                                selected = day == form.selected.day,
                                onClick = { mainState.datePickerSelectDay(day) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            if (form.target == DatePickerTarget.HISTORY_DAY) {
                TuiButton(
                    label = "all days",
                    primary = false,
                    onClick = mainState::datePickerAllDays,
                    testTag = "date-picker-all-days",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
            ) {
                TuiButton(
                    label = "cancel",
                    primary = false,
                    onClick = mainState::datePickerCancel,
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-cancel",
                )
                TuiButton(
                    label = "select",
                    primary = true,
                    onClick = mainState::datePickerConfirm,
                    modifier = Modifier.weight(1f),
                    testTag = "date-picker-confirm",
                )
            }
        }
    }
}

@Composable
private fun DateDayCell(
    day: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = rememberTuiPress()
    val normalBackground = if (selected) HomeostasisColors.bright else Color.Transparent
    val normalForeground = if (selected) HomeostasisColors.background else HomeostasisColors.text
    val background = if (press.pressed) normalForeground else normalBackground
    val foreground = if (press.pressed) normalBackground else normalForeground
    Box(
        modifier = modifier
            .height(34.dp)
            .background(background)
            .border(
                HomeostasisDimens.borderWidth,
                if (selected || press.pressed) HomeostasisColors.bright else HomeostasisColors.border,
            )
            .tuiPressable(press, Role.Button, onClick)
            .testTag("date-picker-day-$day"),
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), style = DetailStyle, color = foreground)
    }
}

private fun datePickerTitle(target: DatePickerTarget): String = when (target) {
    DatePickerTarget.BIRTH_DATE, DatePickerTarget.ONBOARDING_BIRTH_DATE -> "BIRTH DATE"
    DatePickerTarget.TARGET_DATE -> "TARGET DATE"
    DatePickerTarget.HISTORY_DAY -> "SELECT DAY"
}
