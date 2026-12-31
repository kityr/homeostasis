package dev.kityr.homeostasis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.domain.energy.BMI_PRESET_HIGH
import dev.kityr.homeostasis.domain.energy.BMI_PRESET_LOW
import dev.kityr.homeostasis.domain.energy.BMI_PRESET_TARGET
import dev.kityr.homeostasis.domain.energy.healthyWeightRange
import dev.kityr.homeostasis.domain.format.fmtWeight
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.units.Units
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.BuildConfig
import dev.kityr.homeostasis.ui.components.TuiCard
import dev.kityr.homeostasis.ui.components.TuiChip
import dev.kityr.homeostasis.ui.components.TuiErrorLine
import dev.kityr.homeostasis.ui.components.TuiDateField
import dev.kityr.homeostasis.ui.components.TuiField
import dev.kityr.homeostasis.ui.components.rememberTuiPress
import dev.kityr.homeostasis.ui.components.tuiPressable
import dev.kityr.homeostasis.ui.form.SettingsField
import dev.kityr.homeostasis.ui.form.SettingsForm
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.SettingsPage
import dev.kityr.homeostasis.ui.state.UiState
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.FieldLabelStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.WordmarkStyle

private const val DATA_HINT = "zero fasting export (.zip) or homeostasis backup (.json)"

@Composable
fun SettingsScreen(state: UiState, mainState: MainState) {
    val form = state.settingsForm ?: return
    val page = state.settingsPage
    val scroll = rememberScrollState()
    val requesters = remember {
        List(SettingsField.COUNT) { BringIntoViewRequester() }
    }
    val safeFocus = form.focus.coerceIn(0, SettingsField.COUNT - 1)
    LaunchedEffect(form.focus, form.focusActive) {
        if (form.focusActive) requesters[safeFocus].bringIntoView()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen-settings"),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("settings", style = WordmarkStyle, color = HomeostasisColors.bright)
                    if (page != SettingsPage.INDEX) {
                        TuiChip(
                            label = "menu",
                            selected = false,
                            onClick = mainState::settingsBack,
                            testTag = "settings-back",
                        )
                    }
                }
                when (page) {
                    SettingsPage.INDEX -> SettingsIndex(form, mainState)
                    SettingsPage.PROFILE -> ProfileCard(form, mainState, requesters)
                    SettingsPage.FEATURES -> FeaturesCard(form, mainState)
                    SettingsPage.HEALTH -> HealthCard(form, mainState)
                    SettingsPage.GOAL -> {
                        if (form.draft.features.weighing) GoalCard(form, mainState, requesters)
                    }
                    SettingsPage.UNITS -> UnitsCard(form, mainState)
                    SettingsPage.CALORIES -> {
                        if (form.draft.features.calories) CaloriesCard(form, mainState)
                    }
                    SettingsPage.FASTING -> {
                        if (form.draft.features.fasting) FastingCard(form, mainState, requesters)
                    }
                    SettingsPage.VLM -> {
                        if (form.draft.features.calories) VlmCard(form, mainState, requesters)
                    }
                    SettingsPage.DATA -> DataCard(form, mainState, requesters)
                }
                Text(
                    "version ${BuildConfig.VERSION_NAME}",
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                    modifier = Modifier.testTag("settings-version"),
                )
            }
            SettingsActionBar(form, mainState)
        }
    }
}

private data class SettingsMenuItem(
    val page: SettingsPage,
    val key: String,
    val label: String,
    val detail: String,
)

@Composable
private fun SettingsIndex(form: SettingsForm, mainState: MainState) {
    val features = form.draft.features
    val items = buildList {
        add(SettingsMenuItem(SettingsPage.PROFILE, "profile", "profile", "birth date, height"))
        add(SettingsMenuItem(SettingsPage.FEATURES, "features", "features", "fasting, weighing, calories"))
        if (features.calories || features.weighing) {
            add(SettingsMenuItem(SettingsPage.HEALTH, "health", "health", "permissions, write-back"))
        }
        if (features.weighing) {
            add(SettingsMenuItem(SettingsPage.GOAL, "goal", "goal", "target, rate or date"))
        }
        add(SettingsMenuItem(SettingsPage.UNITS, "units", "units", "metric or imperial"))
        if (features.calories) {
            add(SettingsMenuItem(SettingsPage.CALORIES, "calories", "calories", "rounding"))
        }
        if (features.fasting) {
            add(SettingsMenuItem(SettingsPage.FASTING, "fasting", "fasting", "mode, target, threshold"))
        }
        if (features.calories) {
            add(SettingsMenuItem(SettingsPage.VLM, "vlm", "vlm analysis", "endpoint, key, model"))
        }
        add(SettingsMenuItem(SettingsPage.DATA, "data", "data", "backup, zero, reset"))
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEach { item ->
            SettingsMenuRow(
                label = item.label,
                detail = item.detail,
                onClick = { mainState.settingsOpenPage(item.page) },
                testTag = "settings-menu-${item.key}",
            )
        }
    }
}

@Composable
private fun SettingsMenuRow(
    label: String,
    detail: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val press = rememberTuiPress()
    val background = if (press.pressed) HomeostasisColors.text else HomeostasisColors.surface
    val foreground = if (press.pressed) HomeostasisColors.background else HomeostasisColors.text
    val secondary = if (press.pressed) HomeostasisColors.background else HomeostasisColors.muted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(background)
            .border(
                HomeostasisDimens.borderWidth,
                if (press.pressed) HomeostasisColors.bright else HomeostasisColors.border,
            )
            .tuiPressable(press, Role.Button, onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = BodyStyle, color = foreground)
        Text(detail, style = DetailStyle, color = secondary)
    }
}

@Composable
private fun SettingsActionBar(form: SettingsForm, mainState: MainState) {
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
        TuiErrorLine(form.error, Modifier.testTag("settings-error"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
        ) {
            TuiButton(
                label = "cancel",
                primary = false,
                onClick = mainState::cancelSettings,
                modifier = Modifier.weight(1f),
                testTag = "settings-cancel",
            )
            TuiButton(
                label = "save settings",
                primary = true,
                onClick = { mainState.submitSettings() },
                modifier = Modifier.weight(1f),
                testTag = "settings-save",
            )
        }
    }
}

@Composable
private fun DataCard(
    form: SettingsForm,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    TuiCard(label = "DATA") {
        Text(DATA_HINT, style = DetailStyle, color = HomeostasisColors.muted)
        SettingsFieldRow(form, SettingsField.ZERO_PASSWORD, mainState, requesters)
        if (form.dataStatus.isNotEmpty()) {
            Text(
                form.dataStatus,
                style = DetailStyle,
                color = HomeostasisColors.text,
                modifier = Modifier.testTag("data-status"),
            )
        }
        TuiButton(
            label = "import zero (.zip)",
            primary = true,
            onClick = mainState::dataImportZero,
            testTag = "data-import-zero",
        )
        TuiButton(
            label = "export zero (.zip)",
            primary = false,
            onClick = mainState::dataExportZero,
            testTag = "data-export-zero",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
        ) {
            TuiButton(
                label = "export backup",
                primary = false,
                onClick = mainState::dataExportBackup,
                modifier = Modifier.weight(1f),
                testTag = "data-export-backup",
            )
            TuiButton(
                label = "import backup",
                primary = false,
                onClick = mainState::dataImportBackup,
                modifier = Modifier.weight(1f),
                testTag = "data-import-backup",
            )
        }
        TuiButton(
            label = "restore backup (replace)",
            primary = false,
            onClick = mainState::dataRestoreBackup,
            testTag = "data-restore-backup",
        )
        TuiButton(
            label = "setup wizard",
            primary = false,
            onClick = mainState::openOnboarding,
            testTag = "data-setup-wizard",
        )
        ChipSection("RESET DATA") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TuiChip(
                        label = "records only",
                        selected = form.resetRecordsOnly,
                        onClick = { mainState.settingsSetResetRecordsOnly(true) },
                        modifier = Modifier.weight(1f),
                        testTag = "reset-scope-records",
                    )
                    TuiChip(
                        label = "everything",
                        selected = !form.resetRecordsOnly,
                        onClick = { mainState.settingsSetResetRecordsOnly(false) },
                        modifier = Modifier.weight(1f),
                        testTag = "reset-scope-all",
                    )
                }
                Text(
                    if (form.resetRecordsOnly) {
                        "deletes all records; keeps settings"
                    } else {
                        "deletes all records and settings"
                    },
                    style = DetailStyle,
                    color = HomeostasisColors.muted,
                )
                SettingsFieldRow(form, SettingsField.RESET_CONFIRM, mainState, requesters)
                TuiButton(
                    label = "reset data",
                    primary = false,
                    onClick = mainState::dataReset,
                    testTag = "data-reset",
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(
    form: SettingsForm,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    TuiCard(label = "PROFILE") {
        SettingsFieldRow(form, SettingsField.BIRTH_DATE, mainState, requesters)
        SettingsFieldRow(form, SettingsField.HEIGHT, mainState, requesters)
        ChipSection("SEX") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "male",
                    selected = form.draft.profile.sex == Sex.MALE,
                    onClick = { mainState.settingsSetSex(Sex.MALE) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-sex-male",
                )
                TuiChip(
                    label = "female",
                    selected = form.draft.profile.sex == Sex.FEMALE,
                    onClick = { mainState.settingsSetSex(Sex.FEMALE) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-sex-female",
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
        if (form.draft.features.calories || form.draft.features.weighing) {
            ChipSection("HEALTH PLATFORM") {
                TuiChip(
                    label = if (form.draft.profile.healthConnect) "enabled" else "disabled",
                    selected = form.draft.profile.healthConnect,
                    onClick = mainState::settingsToggleHealth,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings-health-platform",
                )
            }
        }
    }
}

@Composable
private fun FeaturesCard(form: SettingsForm, mainState: MainState) {
    TuiCard(label = "FEATURES") {
        Text(
            "turn off parts you do not use; existing data is kept",
            style = DetailStyle,
            color = HomeostasisColors.muted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TuiChip(
                label = "fasting",
                selected = form.draft.features.fasting,
                onClick = {
                    mainState.settingsSetFastingEnabled(!form.draft.features.fasting)
                },
                modifier = Modifier.weight(1f),
                testTag = "settings-feature-fasting",
            )
            TuiChip(
                label = "weighing",
                selected = form.draft.features.weighing,
                onClick = {
                    mainState.settingsSetWeighingEnabled(!form.draft.features.weighing)
                },
                modifier = Modifier.weight(1f),
                testTag = "settings-feature-weighing",
            )
            TuiChip(
                label = "calories",
                selected = form.draft.features.calories,
                onClick = {
                    mainState.settingsSetCaloriesEnabled(!form.draft.features.calories)
                },
                modifier = Modifier.weight(1f),
                testTag = "settings-feature-calories",
            )
        }
    }
}

@Composable
private fun ActivityChip(
    form: SettingsForm,
    mainState: MainState,
    index: Int,
    label: String,
    modifier: Modifier,
) {
    TuiChip(
        label = label,
        selected = form.draft.profile.activity == ActivityLevel.entries[index],
        onClick = { mainState.settingsSetActivity(ActivityLevel.entries[index]) },
        modifier = modifier,
        testTag = "settings-activity-$index",
    )
}

@Composable
private fun HealthCard(form: SettingsForm, mainState: MainState) {
    val calories = form.draft.features.calories
    val weighing = form.draft.features.weighing
    if (!calories && !weighing) return
    TuiCard(label = "HEALTH") {
        if (form.healthStatus.isNotEmpty()) {
            Text(
                form.healthStatus,
                style = DetailStyle,
                color = HomeostasisColors.muted,
                modifier = Modifier.testTag("health-status"),
            )
        }
        ChipSection("PERMISSIONS & WRITE-BACK") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (calories && weighing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HealthOptionChip(
                            label = "read active",
                            selected = form.draft.health.readActiveCalories,
                            onClick = mainState::settingsToggleReadActive,
                            modifier = Modifier.weight(1f),
                            testTag = "health-read-active",
                        )
                        HealthOptionChip(
                            label = "read weight",
                            selected = form.draft.health.readWeight,
                            onClick = mainState::settingsToggleReadWeight,
                            modifier = Modifier.weight(1f),
                            testTag = "health-read-weight",
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HealthOptionChip(
                            label = "write weight",
                            selected = form.draft.health.writeWeight,
                            onClick = mainState::settingsToggleWriteWeight,
                            modifier = Modifier.weight(1f),
                            testTag = "health-write-weight",
                        )
                        HealthOptionChip(
                            label = "write nutrition",
                            selected = form.draft.health.writeNutrition,
                            onClick = mainState::settingsToggleWriteNutrition,
                            modifier = Modifier.weight(1f),
                            testTag = "health-write-nutrition",
                        )
                    }
                } else if (calories) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HealthOptionChip(
                            label = "read active",
                            selected = form.draft.health.readActiveCalories,
                            onClick = mainState::settingsToggleReadActive,
                            modifier = Modifier.weight(1f),
                            testTag = "health-read-active",
                        )
                        HealthOptionChip(
                            label = "write nutrition",
                            selected = form.draft.health.writeNutrition,
                            onClick = mainState::settingsToggleWriteNutrition,
                            modifier = Modifier.weight(1f),
                            testTag = "health-write-nutrition",
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HealthOptionChip(
                            label = "read weight",
                            selected = form.draft.health.readWeight,
                            onClick = mainState::settingsToggleReadWeight,
                            modifier = Modifier.weight(1f),
                            testTag = "health-read-weight",
                        )
                        HealthOptionChip(
                            label = "write weight",
                            selected = form.draft.health.writeWeight,
                            onClick = mainState::settingsToggleWriteWeight,
                            modifier = Modifier.weight(1f),
                            testTag = "health-write-weight",
                        )
                    }
                }
            }
        }
        TuiButton(
            label = "request permission",
            primary = false,
            onClick = { mainState.requestHealthPermission() },
            testTag = "health-permission",
        )
    }
}

@Composable
private fun HealthOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    testTag: String,
) {
    TuiChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        testTag = testTag,
    )
}

@Composable
private fun GoalCard(
    form: SettingsForm,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    val units = form.draft.units
    val (lowKg, highKg) = healthyWeightRange(form.heightCm())
    val healthy = "healthy range ${fmtWeight(lowKg, units)}\u2013" +
        "${fmtWeight(highKg, units)} ${units.weightUnit}"
    TuiCard(label = "GOAL") {
        SettingsFieldRow(form, SettingsField.TARGET_WEIGHT, mainState, requesters)
        ChipSection("BASIS") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "rate",
                    selected = form.draft.goal.basis == GoalBasis.RATE,
                    onClick = { mainState.settingsSetBasis(GoalBasis.RATE) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-basis-rate",
                )
                TuiChip(
                    label = "date",
                    selected = form.draft.goal.basis == GoalBasis.DATE,
                    onClick = { mainState.settingsSetBasis(GoalBasis.DATE) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-basis-date",
                )
            }
        }
        SettingsFieldRow(form, SettingsField.RATE, mainState, requesters)
        SettingsFieldRow(form, SettingsField.TARGET_DATE, mainState, requesters)
        Text(healthy, style = DetailStyle, color = HomeostasisColors.muted)
        ChipSection("BMI PRESETS") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BmiChip(form, mainState, "18.5", BMI_PRESET_LOW, Modifier.weight(1f))
                BmiChip(form, mainState, "22", BMI_PRESET_TARGET, Modifier.weight(1f))
                BmiChip(form, mainState, "24.9", BMI_PRESET_HIGH, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BmiChip(
    form: SettingsForm,
    mainState: MainState,
    label: String,
    preset: Double,
    modifier: Modifier,
) {
    TuiChip(
        label = label,
        selected = false,
        onClick = { mainState.settingsApplyBmiPreset(preset) },
        modifier = modifier,
        testTag = "settings-bmi-$label",
    )
}

@Composable
private fun UnitsCard(form: SettingsForm, mainState: MainState) {
    TuiCard(label = "UNITS") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TuiChip(
                label = "metric",
                selected = form.draft.units == Units.METRIC,
                onClick = { mainState.settingsSetUnits(Units.METRIC) },
                modifier = Modifier.weight(1f),
                testTag = "settings-units-metric",
            )
            TuiChip(
                label = "imperial",
                selected = form.draft.units == Units.IMPERIAL,
                onClick = { mainState.settingsSetUnits(Units.IMPERIAL) },
                modifier = Modifier.weight(1f),
                testTag = "settings-units-imperial",
            )
        }
    }
}

@Composable
private fun CaloriesCard(form: SettingsForm, mainState: MainState) {
    TuiCard(label = "CALORIES") {
        ChipSection("ROUNDING") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "exact",
                    selected = !form.draft.roundCaloriesUp,
                    onClick = { mainState.settingsSetCalorieRounding(false) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-rounding-exact",
                )
                TuiChip(
                    label = "round up 100",
                    selected = form.draft.roundCaloriesUp,
                    onClick = { mainState.settingsSetCalorieRounding(true) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-rounding-up-100",
                )
            }
        }
        Text(
            "rounds daily intake up to the next 100 kcal",
            style = DetailStyle,
            color = HomeostasisColors.muted,
        )
    }
}

@Composable
private fun FastingCard(
    form: SettingsForm,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    TuiCard(label = "FASTING") {
        if (form.draft.features.calories) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiChip(
                    label = "meal-log",
                    selected = form.draft.mode == FastMode.MEAL_LOG,
                    onClick = { mainState.settingsSetMode(FastMode.MEAL_LOG) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-mode-meal-log",
                )
                TuiChip(
                    label = "classic",
                    selected = form.draft.mode == FastMode.CLASSIC,
                    onClick = { mainState.settingsSetMode(FastMode.CLASSIC) },
                    modifier = Modifier.weight(1f),
                    testTag = "settings-mode-classic",
                )
            }
        } else {
            Text(
                "meal-log mode needs calories enabled; using classic",
                style = DetailStyle,
                color = HomeostasisColors.muted,
            )
        }
        ChipSection("TARGET PRESET") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (hours in listOf(12, 14, 16, 18)) {
                        FastPresetChip(form, mainState, hours, Modifier.weight(1f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FastPresetChip(form, mainState, 20, Modifier.weight(1f))
                    FastPresetChip(form, mainState, 24, Modifier.weight(1f))
                    TuiChip(
                        label = "custom",
                        selected = false,
                        onClick = {
                            mainState.settingsSetFocus(SettingsField.FAST_TARGET)
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "settings-preset-custom",
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        SettingsFieldRow(form, SettingsField.FAST_TARGET, mainState, requesters)
        SettingsFieldRow(form, SettingsField.FAST_THRESHOLD, mainState, requesters)
    }
}

@Composable
private fun FastPresetChip(
    form: SettingsForm,
    mainState: MainState,
    hours: Int,
    modifier: Modifier,
) {
    TuiChip(
        label = "${hours}h",
        selected = form.draft.fast.targetMin == hours * 60,
        onClick = { mainState.settingsSetFastPreset(hours) },
        modifier = modifier,
        testTag = "settings-preset-${hours}h",
    )
}

@Composable
private fun VlmCard(
    form: SettingsForm,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    TuiCard(label = "VLM ANALYSIS") {
        SettingsFieldRow(form, SettingsField.AI_BASE_URL, mainState, requesters)
        SettingsFieldRow(form, SettingsField.AI_API_KEY, mainState, requesters)
        SettingsFieldRow(form, SettingsField.AI_MODEL, mainState, requesters)
        TuiButton(
            label = "test connection",
            primary = false,
            onClick = mainState::testAiConnection,
            testTag = "ai-test",
        )
        if (form.status.isNotEmpty()) {
            Text(
                form.status,
                style = DetailStyle,
                color = HomeostasisColors.text,
                modifier = Modifier.testTag("ai-status"),
            )
        }
    }
}

@Composable
private fun ChipSection(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = FieldLabelStyle, color = HomeostasisColors.muted)
        content()
    }
}

@Composable
private fun SettingsFieldRow(
    form: SettingsForm,
    index: Int,
    mainState: MainState,
    requesters: List<BringIntoViewRequester>,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .bringIntoViewRequester(requesters[index])
    if (form.fieldIsDate(index)) {
        TuiDateField(
            label = form.fieldLabel(index),
            value = form.fieldText(index),
            onClick = { mainState.openSettingsDatePicker(index) },
            modifier = modifier,
            testTag = "settings-field-$index",
        )
    } else {
        TuiField(
            label = form.fieldLabel(index),
            value = form.fieldText(index),
            onValueChange = { mainState.settingsUpdateField(index, it) },
            placeholder = form.fieldPlaceholder(index),
            focused = form.focus == index,
            numeric = form.fieldIsNumeric(index),
            onFocus = { mainState.settingsSetFocus(index) },
            modifier = modifier,
            testTag = "settings-field-$index",
        )
    }
}
