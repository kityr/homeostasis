package dev.kityr.homeostasis.ui.form

import dev.kityr.homeostasis.domain.model.Settings

enum class OnboardingStep { PROFILE, FEATURES, FASTING, RESTORE }

data class OnboardingForm(
    val step: OnboardingStep = OnboardingStep.PROFILE,
    val settingsForm: SettingsForm = SettingsForm.open(
        Settings.default().copy(onboardingComplete = false),
    ),
    val zeroPassword: String = "",
    val status: String = "",
    val error: String = "",
    val fromSettings: Boolean = false,
) {
    fun setStep(value: OnboardingStep): OnboardingForm =
        copy(step = value, error = "", status = "", zeroPassword = "")

    fun setError(message: String): OnboardingForm = copy(error = message)

    fun setStatus(message: String): OnboardingForm = copy(status = message, error = "")

    fun setZeroPassword(text: String): OnboardingForm =
        copy(
            zeroPassword = text
                .filter { it.code >= 0x20 && it.code != 0x7F }
                .take(128),
        )

    fun previousStep(): OnboardingForm = when (step) {
        OnboardingStep.PROFILE -> this
        OnboardingStep.FEATURES -> setStep(OnboardingStep.PROFILE)
        OnboardingStep.FASTING -> setStep(OnboardingStep.FEATURES)
        OnboardingStep.RESTORE -> setStep(OnboardingStep.FASTING)
    }

    companion object {
        fun open(settings: Settings, fromSettings: Boolean = false): OnboardingForm =
            OnboardingForm(
                step = OnboardingStep.PROFILE,
                settingsForm = SettingsForm.open(
                    settings.copy(onboardingComplete = false),
                ),
                fromSettings = fromSettings,
            )
    }
}
