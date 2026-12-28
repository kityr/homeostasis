package dev.kityr.homeostasis

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import dev.kityr.homeostasis.data.store.AndroidSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Rule

class LifecycleBackTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val store = Store.openInMemory(AndroidSqlDriverFactory)
    private var now = Timestamp(1_770_000_000_000L, 0)

    @After
    fun tearDown() {
        store.close()
    }

    @Test
    fun backgroundResumePreservesSheetInputAndRefreshesClock() {
        store.saveSettings(Settings.default())
        val state = MainState(store, { now })
        state.load()
        composeRule.setContent {
            HomeostasisTheme { HomeostasisApp(state) }
        }
        composeRule.onNodeWithTag("log-meal").performClick()
        composeRule.onNodeWithTag("field-0").performTextInput("450")
        composeRule.onNodeWithTag("field-1").performTextInput("oats")

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        now = Timestamp(now.epochMs + 60_000L, 0)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        val sheet = state.state.value.sheet
        assertEquals("450", sheet?.fieldText(0))
        assertEquals("oats", sheet?.fieldText(1))
        assertEquals(now, state.state.value.now)
        composeRule.onNodeWithTag("field-0").assertExists()
    }
}
