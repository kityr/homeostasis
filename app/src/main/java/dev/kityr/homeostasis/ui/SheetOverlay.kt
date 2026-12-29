package dev.kityr.homeostasis.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.ui.components.TuiErrorLine
import dev.kityr.homeostasis.ui.components.TuiField
import dev.kityr.homeostasis.ui.form.AiEstimateField
import dev.kityr.homeostasis.ui.form.EditFastField
import dev.kityr.homeostasis.ui.form.EditMealField
import dev.kityr.homeostasis.ui.form.EditWeightField
import dev.kityr.homeostasis.ui.form.SheetForm
import dev.kityr.homeostasis.ui.form.SheetKind
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.LabelStyle

@Composable
fun BoxScope.SheetOverlay(
    sheet: SheetForm?,
    compact: Boolean,
    mainState: MainState,
    aiBusy: Boolean = false,
    showAi: Boolean = true,
) {
    var lastSheet by remember { mutableStateOf<SheetForm?>(null) }
    if (sheet != null) lastSheet = sheet
    AnimatedVisibility(
        visible = sheet != null,
        enter = fadeIn(tween(140)) + slideInVertically(tween(180)) { it / 3 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 3 },
    ) {
        val display = sheet ?: lastSheet ?: return@AnimatedVisibility
        SheetContent(display, compact, mainState, aiBusy, showAi)
    }
}

@Composable
private fun SheetContent(
    form: SheetForm,
    compact: Boolean,
    mainState: MainState,
    aiBusy: Boolean,
    showAi: Boolean,
) {
    val margin = if (compact) 4.dp else HomeostasisDimens.pagePad
    val pad = if (compact) 8.dp else HomeostasisDimens.cardPad
    val gap = if (compact) 6.dp else HomeostasisDimens.cardGap
    val density = LocalDensity.current
    val shake = remember { Animatable(0f) }

    LaunchedEffect(form.error) {
        if (form.error.isNotEmpty()) {
            shake.snapTo(0f)
            shake.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 240
                    0f at 0
                    8f at 50
                    -8f at 100
                    5f at 150
                    -5f at 190
                    0f at 240
                },
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HomeostasisColors.backdrop)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = mainState::closeSheet,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxWidth()
                .then(if (compact) Modifier else Modifier.navigationBarsPadding())
                .padding(horizontal = margin, vertical = margin)
                .graphicsLayer { translationX = shake.value * density.density }
                .background(HomeostasisColors.surface)
                .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .testTag("sheet-panel"),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Text(
                form.title,
                style = LabelStyle,
                color = HomeostasisColors.muted,
                modifier = Modifier.testTag("sheet-title"),
            )
            SheetFields(form, gap, mainState)
            if (form.kind == SheetKind.AI_ESTIMATE) {
                if (form.attachmentName.isNotEmpty()) {
                    Text(
                        "image: ${form.attachmentName}",
                        style = DetailStyle,
                        color = HomeostasisColors.text,
                        modifier = Modifier.testTag("sheet-image-name"),
                    )
                }
                TuiButton(
                    label = if (form.attachmentName.isEmpty()) "pick image" else "change image",
                    primary = false,
                    onClick = mainState::pickAiImage,
                    testTag = "sheet-pick-image",
                )
            }
            if (aiBusy) {
                Text(
                    "estimating...",
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                    modifier = Modifier.testTag("sheet-ai-busy"),
                )
            }
            TuiErrorLine(form.error, Modifier.testTag("sheet-error"))
            if (form.kind == SheetKind.LOG_MEAL && showAi) {
                TuiButton(
                    label = "VLM analysis",
                    primary = false,
                    onClick = mainState::openAiEstimateFromMealSheet,
                    testTag = "sheet-ai",
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                TuiButton(
                    label = "cancel",
                    primary = false,
                    onClick = mainState::closeSheet,
                    modifier = Modifier.weight(1f),
                    testTag = "sheet-cancel",
                )
                TuiButton(
                    label = form.saveLabel,
                    primary = true,
                    onClick = { mainState.submitSheet() },
                    modifier = Modifier.weight(1f),
                    testTag = "sheet-save",
                )
            }
        }
    }
}

@Composable
private fun SheetField(
    form: SheetForm,
    index: Int,
    mainState: MainState,
    modifier: Modifier = Modifier,
) {
    TuiField(
        label = form.fieldLabel(index),
        value = form.fieldText(index),
        onValueChange = { mainState.updateSheetField(index, it) },
        placeholder = form.fieldPlaceholder(index),
        focused = form.focus == index,
        numeric = form.fieldIsNumeric(index),
        multiline = form.fieldIsMultiline(index),
        onFocus = { mainState.setSheetFocus(index) },
        modifier = modifier,
        testTag = "field-$index",
    )
}

@Composable
private fun SheetRow(gap: Dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

@Composable
private fun SheetFields(form: SheetForm, gap: Dp, mainState: MainState) {
    when (form.kind) {
        SheetKind.LOG_MEAL -> {
            SheetField(form, 0, mainState, Modifier.fillMaxWidth())
            SheetField(form, 1, mainState, Modifier.fillMaxWidth())
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, 2, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, 3, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, 4, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, 5, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, 6, mainState) }
                Spacer(Modifier.weight(1f))
            }
        }
        SheetKind.LOG_WEIGH_IN -> SheetField(form, 0, mainState, Modifier.fillMaxWidth())
        SheetKind.EDIT_MEAL -> {
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.DATE, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.TIME, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.KCAL, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.DESCRIPTION, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.PROTEIN, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.CARBS, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.FAT, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.FIBER, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditMealField.SUGAR, mainState) }
                Spacer(Modifier.weight(1f))
            }
        }
        SheetKind.EDIT_WEIGHT -> {
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditWeightField.DATE, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditWeightField.TIME, mainState) }
            }
            SheetField(form, EditWeightField.WEIGHT, mainState, Modifier.fillMaxWidth())
        }
        SheetKind.EDIT_FAST -> {
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditFastField.START_DATE, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditFastField.START_TIME, mainState) }
            }
            SheetRow(gap) {
                Box(Modifier.weight(1f)) { SheetField(form, EditFastField.END_DATE, mainState) }
                Box(Modifier.weight(1f)) { SheetField(form, EditFastField.END_TIME, mainState) }
            }
            SheetField(form, EditFastField.TARGET_HOURS, mainState, Modifier.fillMaxWidth())
        }
        SheetKind.AI_ESTIMATE -> {
            SheetField(form, AiEstimateField.DESCRIPTION, mainState, Modifier.fillMaxWidth())
        }
        SheetKind.NONE -> Unit
    }
}
