package dev.kityr.homeostasis

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import org.junit.Rule
import org.junit.Test

class HomeostasisAppTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shellShowsWordmarkAndNavigation() {
        composeRule.setContent {
            HomeostasisTheme { HomeostasisApp() }
        }
        composeRule.onNodeWithText("HOMEOSTASIS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-history").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-stats").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-settings").assertIsDisplayed()
    }

    @Test
    fun navigationSwitchesTab() {
        composeRule.setContent {
            HomeostasisTheme { HomeostasisApp() }
        }
        composeRule.onNodeWithTag("nav-settings").performClick()
        composeRule.onNodeWithTag("screen-settings").assertIsDisplayed()
    }
}
