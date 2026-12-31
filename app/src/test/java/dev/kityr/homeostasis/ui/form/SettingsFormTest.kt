package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.data.store.JdbcSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.model.ActivityLevel
import dev.kityr.homeostasis.domain.model.FastMode
import dev.kityr.homeostasis.domain.model.GoalBasis
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.Sex
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SettingsFormTest {
    private fun form() = SettingsForm.open(Settings.default())

    private fun settingsNow(): Timestamp = Timestamp.fromLocalDate(
        LocalDate.of(2026, 3, 2),
        12,
        0,
        0,
    )

    private fun SettingsForm.clearAndType(field: Int, text: String): SettingsForm {
        var f = setFocus(field)
        while (true) {
            f = f.backspace() ?: break
        }
        return f.insertText(text) ?: f
    }

    @Test
    fun openAndMetadata() {
        val current = Settings.default()
        val form = SettingsForm.open(current)
        assertEquals("1990-01-01", form.fieldText(SettingsField.BIRTH_DATE))
        assertEquals("175.0", form.fieldText(SettingsField.HEIGHT))
        assertEquals("75.0", form.fieldText(SettingsField.TARGET_WEIGHT))
        assertEquals("-0.50", form.fieldText(SettingsField.RATE))
        assertEquals("2026-12-31", form.fieldText(SettingsField.TARGET_DATE))
        assertEquals("16.0", form.fieldText(SettingsField.FAST_TARGET))
        assertEquals("12.0", form.fieldText(SettingsField.FAST_THRESHOLD))
        assertEquals("https://api.openai.com/v1", form.fieldText(SettingsField.AI_BASE_URL))
        assertEquals("gpt-4o-mini", form.fieldText(SettingsField.AI_MODEL))
        assertEquals("HEIGHT (CM)", form.fieldLabel(SettingsField.HEIGHT))
        assertEquals("TARGET WEIGHT (KG)", form.fieldLabel(SettingsField.TARGET_WEIGHT))
        assertEquals("VLM BASE URL", form.fieldLabel(SettingsField.AI_BASE_URL))
        assertFalse(form.fieldIsNumeric(SettingsField.BIRTH_DATE))
        assertFalse(form.fieldIsNumeric(SettingsField.TARGET_DATE))
        assertTrue(form.fieldIsDate(SettingsField.BIRTH_DATE))
        assertTrue(form.fieldIsDate(SettingsField.TARGET_DATE))
        assertFalse(form.fieldIsDate(SettingsField.HEIGHT))
        assertFalse(form.fieldIsNumeric(SettingsField.AI_BASE_URL))
        assertTrue(form.fieldIsNumeric(SettingsField.HEIGHT))
        assertTrue(form.fieldIsNumeric(SettingsField.RATE))
        assertEquals(0, form.focus)
        assertFalse(form.focusActive)
    }

    @Test
    fun filteringFocusAndBackspace() {
        var form = form()
        form = form.clearAndType(SettingsField.HEIGHT, "17a5.3.4")
        assertEquals("175.34", form.fieldText(SettingsField.HEIGHT))
        form = form.clearAndType(SettingsField.RATE, "-0.5x-2")
        assertEquals("-0.52", form.fieldText(SettingsField.RATE))

        form = form.focusNext()
        assertEquals(SettingsField.TARGET_DATE, form.focus)
        form = form.focusPrev()
        assertEquals(SettingsField.RATE, form.focus)
        form = form.setFocus(99)
        assertEquals(SettingsField.COUNT - 1, form.focus)
        form = form.setFocus(-5)
        assertEquals(0, form.focus)
        assertNotNull(form.backspace())

        val replaced = form.setFocus(SettingsField.HEIGHT).replaceFieldText(
            SettingsField.HEIGHT,
            "18ab0.5.2",
        )
        assertEquals("180.52", replaced.fieldText(SettingsField.HEIGHT))
    }

    @Test
    fun togglesUnitsAndPresets() {
        var form = form().setUnits(Units.IMPERIAL)
        assertEquals("HEIGHT (IN)", form.fieldLabel(SettingsField.HEIGHT))
        assertEquals("68.9", form.fieldText(SettingsField.HEIGHT))
        assertEquals("165.3", form.fieldText(SettingsField.TARGET_WEIGHT))
        assertEquals("-1.10", form.fieldText(SettingsField.RATE))
        form = form.setUnits(Units.METRIC)
        assertEquals("175.0", form.fieldText(SettingsField.HEIGHT))
        assertEquals("75.0", form.fieldText(SettingsField.TARGET_WEIGHT))

        form = form.clearAndType(SettingsField.HEIGHT, "180.0")
        form = form.applyBmiPreset(22.0)
        assertEquals("71.3", form.fieldText(SettingsField.TARGET_WEIGHT))
        form = form.applyBmiPreset(18.5)
        assertEquals("59.9", form.fieldText(SettingsField.TARGET_WEIGHT))

        form = form.setFastPreset(18)
        assertEquals("18.0", form.fieldText(SettingsField.FAST_TARGET))
        form = form.setSex(Sex.FEMALE)
            .setActivity(ActivityLevel.ACTIVE)
            .toggleHealth()
            .setBasis(GoalBasis.DATE)
            .setMode(FastMode.CLASSIC)
            .setCalorieRounding(false)
        assertEquals(Sex.FEMALE, form.draft.profile.sex)
        assertEquals(ActivityLevel.ACTIVE, form.draft.profile.activity)
        assertTrue(form.draft.profile.healthConnect)
        assertEquals(GoalBasis.DATE, form.draft.goal.basis)
        assertEquals(FastMode.CLASSIC, form.draft.mode)
        assertFalse(form.draft.roundCaloriesUp)
    }

    @Test
    fun submitValidationAndPersistence() {
        val current = Settings.default()
        var form = form()
        val now = settingsNow()

        form = form.replaceFieldText(SettingsField.BIRTH_DATE, "not-a-date")
        var result = form.submit(now)
        assertFalse(result.settings != null)
        assertTrue(result.form.error.contains("birth date"))
        assertEquals("not-a-date", result.form.fieldText(SettingsField.BIRTH_DATE))

        form = result.form.replaceFieldText(SettingsField.BIRTH_DATE, "2030-01-01")
        result = form.submit(now)
        assertEquals("birth date cannot be in the future", result.form.error)

        form = result.form.replaceFieldText(SettingsField.BIRTH_DATE, "1992-05-06")
            .clearAndType(SettingsField.FAST_THRESHOLD, "20.0")
        result = form.submit(now)
        assertEquals("threshold cannot exceed target", result.form.error)

        form = result.form.clearAndType(SettingsField.FAST_THRESHOLD, "12.0")
            .clearAndType(SettingsField.HEIGHT, "10.0")
        result = form.submit(now)
        assertEquals("height looks out of range", result.form.error)

        form = SettingsForm.open(current)
            .replaceFieldText(SettingsField.BIRTH_DATE, "1992-05-06")
            .setSex(Sex.FEMALE)
            .setActivity(ActivityLevel.ACTIVE)
            .toggleHealth()
            .setMode(FastMode.CLASSIC)
            .setBasis(GoalBasis.DATE)
            .setFastPreset(18)
            .setUnits(Units.IMPERIAL)
            .setCalorieRounding(false)
        result = form.submit(now)
        val out = assertNotNull(result.settings)
        assertEquals("", result.form.error)
        assertEquals(Sex.FEMALE, out.profile.sex)
        assertEquals(ActivityLevel.ACTIVE, out.profile.activity)
        assertTrue(out.profile.healthConnect)
        assertEquals(FastMode.CLASSIC, out.mode)
        assertEquals(GoalBasis.DATE, out.goal.basis)
        assertEquals(Units.IMPERIAL, out.units)
        assertFalse(out.roundCaloriesUp)
        assertEquals(18 * 60, out.fast.targetMin)
        assertEquals(175.0, out.profile.heightCm, 0.05)
        assertEquals(75.0, out.goal.targetWeightKg, 0.05)
        assertEquals(-0.5, out.goal.rateKgPerWeek, 0.01)

        val store = Store.openInMemory(JdbcSqlDriverFactory)
        assertEquals(StoreStatus.OK, store.saveSettings(out))
        val loaded = store.loadSettings()
        assertEquals(StoreStatus.OK, loaded.status)
        assertTrue(loaded.found)
        val settings = assertNotNull(loaded.settings)
        assertEquals(Units.IMPERIAL, settings.units)
        assertEquals(Sex.FEMALE, settings.profile.sex)
        assertEquals(18 * 60, settings.fast.targetMin)
        assertEquals(LocalDate.of(1992, 5, 6), settings.profile.birthDate)
        assertFalse(settings.roundCaloriesUp)
        store.close()
    }

    @Test
    fun aiConfigurationFields() {
        var form = form()
        assertEquals(
            "https://api.openai.com/v1",
            form.fieldText(SettingsField.AI_BASE_URL),
        )
        assertEquals("gpt-4o-mini", form.fieldText(SettingsField.AI_MODEL))
        assertEquals("VLM BASE URL", form.fieldLabel(SettingsField.AI_BASE_URL))
        assertFalse(form.fieldIsNumeric(SettingsField.AI_BASE_URL))

        form = form.clearAndType(SettingsField.AI_BASE_URL, "http://localhost:11434/v1")
            .clearAndType(SettingsField.AI_API_KEY, "secret-key")
            .clearAndType(SettingsField.AI_MODEL, "local-model")
            .setUnits(Units.IMPERIAL)
        assertEquals("http://localhost:11434/v1", form.fieldText(SettingsField.AI_BASE_URL))
        form = form.setUnits(Units.METRIC)
        assertEquals("secret-key", form.fieldText(SettingsField.AI_API_KEY))
        form = form.setStatus("connection ok")
        assertEquals("connection ok", form.status)

        val result = form.submit(settingsNow())
        val out = assertNotNull(result.settings)
        assertEquals("http://localhost:11434/v1", out.ai.baseUrl)
        assertEquals("secret-key", out.ai.apiKey)
        assertEquals("local-model", out.ai.model)
        val ai = form.aiSettings()
        assertEquals("http://localhost:11434/v1", ai.baseUrl)
        assertEquals("local-model", ai.model)
    }

    @Test
    fun featureTogglesDraftAndSubmit() {
        val form = form()
            .setFastingEnabled(false)
            .setWeighingEnabled(false)
            .setCaloriesEnabled(false)
        assertFalse(form.draft.features.fasting)
        assertFalse(form.draft.features.weighing)
        assertFalse(form.draft.features.calories)
        val result = form.submit(settingsNow())
        val out = assertNotNull(result.settings)
        assertFalse(out.features.fasting)
        assertFalse(out.features.weighing)
        assertFalse(out.features.calories)

        val disabled = SettingsForm.open(Settings.default())
            .clearAndType(SettingsField.TARGET_WEIGHT, "9999")
            .clearAndType(SettingsField.FAST_TARGET, "0")
            .setWeighingEnabled(false)
            .setFastingEnabled(false)
            .submit(settingsNow())
        val preserved = assertNotNull(disabled.settings)
        assertEquals(75.0, preserved.goal.targetWeightKg, 1e-6)
        assertEquals(16 * 60, preserved.fast.targetMin)
    }

    @Test
    fun resetConfirmationRequiresTextAndClearsOnScopeChange() {
        var form = form()
        assertFalse(form.resetConfirmed())
        form = form.replaceFieldText(SettingsField.RESET_CONFIRM, "reset")
        assertFalse(form.resetConfirmed())
        form = form.replaceFieldText(SettingsField.RESET_CONFIRM, "RESET")
        assertTrue(form.resetConfirmed())
        form = form.setResetRecordsOnly(true)
        assertTrue(form.resetRecordsOnly)
        assertEquals("", form.fieldText(SettingsField.RESET_CONFIRM))
        assertFalse(form.resetConfirmed())
    }

    @Test
    fun healthTogglesAndStatus() {
        val current = Settings.default()
        val form = SettingsForm.open(current)
            .toggleHealthReadActive()
            .toggleHealthWriteWeight()
            .setHealthStatus("platform unavailable on this device")
        assertEquals("platform unavailable on this device", form.healthStatus)
        assertFalse(form.draft.health.readActiveCalories)
        assertTrue(form.draft.health.writeWeight)
        val result = form.submit(settingsNow())
        val out = assertNotNull(result.settings)
        assertFalse(out.health.readActiveCalories)
        assertTrue(out.health.readWeight)
        assertTrue(out.health.writeWeight)
        assertFalse(out.health.writeNutrition)
    }
}
