package dev.kityr.homeostasis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.ui.components.SegmentedMeter
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.ui.components.TuiCard
import dev.kityr.homeostasis.ui.components.TuiChip
import dev.kityr.homeostasis.ui.components.TuiErrorLine
import dev.kityr.homeostasis.ui.components.TuiDateField
import dev.kityr.homeostasis.ui.components.TuiField
import dev.kityr.homeostasis.ui.form.OnboardingForm
import dev.kityr.homeostasis.ui.form.OnboardingStep
import dev.kityr.homeostasis.ui.form.SettingsField
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.UiState
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.FieldLabelStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.WordmarkStyle

private const val ONBOARDING_STEP_COUNT = 4

@Composable
fun OnboardingScreen(state: UiState, mainState: MainState) {
    val form = state.onboarding ?: return
    val scroll = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen-onboarding"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(
                        start = HomeostasisDimens.pagePad,
                        end = HomeostasisDimens.pagePad,
                        top = HomeostasisDimens.topPad,
                        bottom = HomeostasisDimens.bottomPad,
                    ),
                verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
            ) {
                Text("homeostasis", style = WordmarkStyle, color = HomeostasisColors.bright)
                Text(
                    "setup ${form.step.ordinal + 1} / $ONBOARDING_STEP_COUNT",
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                    modifier = Modifier.testTag("onboarding-step"),
                )
                SegmentedMeter(
                    progress = (form.step.ordinal + 1).toFloat() / ONBOARDING_STEP_COUNT,
                )
                when (form.step) {
                    OnboardingStep.PROFILE -> OnboardingProfileStep(form, mainState)
                    OnboardingStep.FEATURES -> OnboardingFeaturesStep(form, mainState)
                    OnboardingStep.FASTING -> OnboardingFastingStep(form, mainState)
                    OnboardingStep.RESTORE -> OnboardingRestoreStep(form, mainState)
                }
            }
            OnboardingActionBar(form, mainState)
        }
    }
}

@Composable
private fun OnboardingActionBar(form: OnboardingForm, mainState: MainState) {
    val secondaryLabel = when {
        form.step != OnboardingStep.PROFILE -> "back"
        form.fromSettings -> "cancel"
        else -> "skip setup"
    }
    val secondaryTag = when {
        form.step != OnboardingStep.PROFILE -> "onboarding-back"
        form.fromSettings -> "onboarding-cancel"
        else -> "onboarding-skip"
    }
    val primaryLabel = if (form.step == OnboardingStep.RESTORE) "finish" else "next"
    val primaryTag = if (form.step == OnboardingStep.RESTORE) "onboarding-finish" else "onboarding-next"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomeostasisColors.background)
            .drawBehind {
                drawLine(
                    color = HomeostasisColors.border,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = HomeostasisDimens.borderWidth.toPx(),
                )
            }
            .padding(
                start = HomeostasisDimens.pagePad,
                end = HomeostasisDimens.pagePad,
                top = 10.dp,
                bottom = 10.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TuiErrorLine(form.error, Modifier.testTag("onboarding-error"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
        ) {
            TuiButton(
                label = secondaryLabel,
                primary = false,
                onClick = mainState::onboardingSecondary,
                modifier = Modifier.weight(1f),
                testTag = secondaryTag,
            )
            TuiButton(
                label = primaryLabel,
                primary = true,
                onClick = mainState::onboardingNext,
                modifier = Modifier.weight(1f),
                testTag = primaryTag,
            )
        }
    }
}

@Composable
private fun OnboardingProfileStep(form: OnboardingForm, mainState: MainState) {
    val settingsForm = form.settingsForm
    TuiCard(label = "PROFILE") {
        OnboardingField(
            form,
            SettingsField.BIRTH_DATE,
            mainState,
        )
        OnboardingField(
            form,
            SettingsField.HEIGHT,
            mainState,
        )
        ChipSection("SEX") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "male",
                    selected = settingsForm.draft.profile.sex == Sex.MALE,
                    onClick = { mainState.onboardingSetSex(Sex.MALE) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-sex-male",
                )
                TuiChip(
                    label = "female",
                    selected = settingsForm.draft.profile.sex == Sex.FEMALE,
                    onClick = { mainState.onboardingSetSex(Sex.FEMALE) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-sex-female",
                )
            }
        }
        ChipSection("ACTIVITY") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = listOf("sedentary", "light", "moderate", "active", "very active")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (i in 0..2) {
                        ActivityChip(form, mainState, i, labels[i], Modifier.weight(1f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActivityChip(form, mainState, 3, labels[3], Modifier.weight(1f))
                    ActivityChip(form, mainState, 4, labels[4], Modifier.weight(1f))
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        ChipSection("UNITS") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "metric",
                    selected = settingsForm.draft.units == Units.METRIC,
                    onClick = { mainState.onboardingSetUnits(Units.METRIC) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-units-metric",
                )
                TuiChip(
                    label = "imperial",
                    selected = settingsForm.draft.units == Units.IMPERIAL,
                    onClick = { mainState.onboardingSetUnits(Units.IMPERIAL) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-units-imperial",
                )
            }
        }
    }
}

@Composable
private fun OnboardingField(
    form: OnboardingForm,
    index: Int,
    mainState: MainState,
) {
    val settingsForm = form.settingsForm
    if (settingsForm.fieldIsDate(index)) {
        TuiDateField(
            label = settingsForm.fieldLabel(index),
            value = settingsForm.fieldText(index),
            onClick = mainState::onboardingOpenBirthDatePicker,
            modifier = Modifier.fillMaxWidth(),
            testTag = "onboarding-field-$index",
        )
    } else {
        TuiField(
            label = settingsForm.fieldLabel(index),
            value = settingsForm.fieldText(index),
            onValueChange = { mainState.onboardingUpdateField(index, it) },
            placeholder = settingsForm.fieldPlaceholder(index),
            focused = settingsForm.focus == index,
            numeric = settingsForm.fieldIsNumeric(index),
            onFocus = { mainState.onboardingSetFocus(index) },
            modifier = Modifier.fillMaxWidth(),
            testTag = "onboarding-field-$index",
        )
    }
}

@Composable
private fun ActivityChip(
    form: OnboardingForm,
    mainState: MainState,
    index: Int,
    label: String,
    modifier: Modifier,
) {
    TuiChip(
        label = label,
        selected = form.settingsForm.draft.profile.activity == ActivityLevel.entries[index],
        onClick = { mainState.onboardingSetActivity(ActivityLevel.entries[index]) },
        modifier = modifier,
        testTag = "onboarding-activity-$index",
    )
}

@Composable
private fun OnboardingFeaturesStep(form: OnboardingForm, mainState: MainState) {
    val features = form.settingsForm.draft.features
    TuiCard(label = "FEATURES") {
        Text(
            "choose which parts to use; you can change this later in settings",
            style = BodyStyle,
            color = HomeostasisColors.text,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TuiChip(
                label = "fasting",
                selected = features.fasting,
                onClick = { mainState.onboardingSetFastingEnabled(!features.fasting) },
                modifier = Modifier.weight(1f),
                testTag = "onboarding-feature-fasting",
            )
            TuiChip(
                label = "weighing",
                selected = features.weighing,
                onClick = { mainState.onboardingSetWeighingEnabled(!features.weighing) },
                modifier = Modifier.weight(1f),
                testTag = "onboarding-feature-weighing",
            )
            TuiChip(
                label = "calories",
                selected = features.calories,
                onClick = { mainState.onboardingSetCaloriesEnabled(!features.calories) },
                modifier = Modifier.weight(1f),
                testTag = "onboarding-feature-calories",
            )
        }
        Text(
            "existing data is kept if you turn something off",
            style = DetailStyle,
            color = HomeostasisColors.muted,
        )
    }
}

@Composable
private fun OnboardingFastingStep(form: OnboardingForm, mainState: MainState) {
    val draft = form.settingsForm.draft
    TuiCard(label = "FASTING") {
        if (!draft.features.fasting) {
            Text(
                "fasting is off; enable it in settings if you want to track fasts",
                style = BodyStyle,
                color = HomeostasisColors.text,
                modifier = Modifier.testTag("onboarding-fasting-note"),
            )
        } else if (!draft.features.calories) {
            Text(
                "meal-log mode needs calories enabled; classic will be used",
                style = BodyStyle,
                color = HomeostasisColors.text,
                modifier = Modifier.testTag("onboarding-fasting-note"),
            )
            TuiChip(
                label = "classic",
                selected = true,
                onClick = { mainState.onboardingSetMode(FastMode.CLASSIC) },
                modifier = Modifier.fillMaxWidth(),
                testTag = "onboarding-mode-classic",
            )
        } else {
            Text(
                "meal-log derives fasts from logged meals; classic uses a manual start/stop timer",
                style = DetailStyle,
                color = HomeostasisColors.muted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "meal-log",
                    selected = draft.mode == FastMode.MEAL_LOG,
                    onClick = { mainState.onboardingSetMode(FastMode.MEAL_LOG) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-mode-meal-log",
                )
                TuiChip(
                    label = "classic",
                    selected = draft.mode == FastMode.CLASSIC,
                    onClick = { mainState.onboardingSetMode(FastMode.CLASSIC) },
                    modifier = Modifier.weight(1f),
                    testTag = "onboarding-mode-classic",
                )
            }
        }
    }
}

@Composable
private fun OnboardingRestoreStep(form: OnboardingForm, mainState: MainState) {
    TuiCard(label = "RESTORE") {
        Text(
            "optional: restore a JSON backup or import a Zero export",
            style = BodyStyle,
            color = HomeostasisColors.text,
        )
        Text(
            "restoring a backup replaces records and settings; Zero import merges fasts, weights, and moods",
            style = DetailStyle,
            color = HomeostasisColors.muted,
        )
        TuiField(
            label = "ZERO PASSWORD",
            value = form.zeroPassword,
            onValueChange = mainState::onboardingSetZeroPassword,
            placeholder = "optional zip password",
            focused = false,
            numeric = false,
            modifier = Modifier.fillMaxWidth(),
            testTag = "onboarding-zero-password",
        )
        if (form.status.isNotEmpty()) {
            Text(
                form.status,
                style = DetailStyle,
                color = HomeostasisColors.text,
                modifier = Modifier.testTag("onboarding-status"),
            )
        }
        TuiButton(
            label = "restore backup (.json)",
            primary = false,
            onClick = mainState::onboardingRestoreBackup,
            testTag = "onboarding-restore-backup",
        )
        TuiButton(
            label = "import zero (.zip)",
            primary = false,
            onClick = mainState::onboardingImportZero,
            testTag = "onboarding-import-zero",
        )
        Text(
            "you can finish without restoring anything",
            style = DetailStyle,
            color = HomeostasisColors.muted,
        )
    }
}

@Composable
private fun ChipSection(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = FieldLabelStyle, color = HomeostasisColors.muted)
        content()
    }
}
