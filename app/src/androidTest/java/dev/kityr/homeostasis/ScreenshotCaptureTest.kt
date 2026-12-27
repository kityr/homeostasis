package dev.kityr.homeostasis

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.kityr.homeostasis.data.store.AndroidSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.state.HistoryTab
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.ScreenKind
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test

class ScreenshotCaptureTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val stores = mutableListOf<Store>()
    private val fixedNow = Timestamp(1_770_000_000_000L, 0)

    @After
    fun tearDown() {
        stores.forEach { it.close() }
        stores.clear()
    }

    private fun populatedState(): MainState {
        val store = Store.openInMemory(AndroidSqlDriverFactory)
        stores.add(store)
        val day = 86_400_000L
        for (i in 0..5) {
            val at = Timestamp(fixedNow.epochMs - (6 - i) * day, 0)
            val kg = 81.5 - i * 0.25
            store.insertWeight(WeightEntry(at = at, kg = kg))
        }
        store.insertMeal(Meal.manual(Timestamp(fixedNow.epochMs - 3_600_000L, 0), 420).copy(description = "oats"))
        store.insertMeal(Meal.manual(Timestamp(fixedNow.epochMs - 5 * 3_600_000L, 0), 650).copy(description = "chicken salad"))
        store.insertFast(
            Fast(
                start = Timestamp(fixedNow.epochMs - 16 * 3_600_000L, 0),
                end = Timestamp(fixedNow.epochMs - 4 * 3_600_000L, 0),
                targetMin = 16 * 60,
                origin = FastOrigin.MANUAL,
            ),
        )
        val state = MainState(store, { fixedNow })
        state.load()
        return state
    }

    private fun capture(name: String, widthDp: Int, heightDp: Int, state: MainState) {
        composeRule.setContent {
            HomeostasisTheme {
                Box(
                    modifier = Modifier
                        .requiredSize(widthDp.dp, heightDp.dp)
                        .testTag("capture-frame"),
                ) {
                    HomeostasisApp(state)
                }
            }
        }
        composeRule.waitForIdle()
        val bitmap = composeRule.onNodeWithTag("capture-frame").captureToImage().asAndroidBitmap()
        assertTrue(bitmap.width > 0 && bitmap.height > 0)
        assertTrue(hasNonBackgroundContent(bitmap))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.filesDir, "screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun hasNonBackgroundContent(bitmap: Bitmap): Boolean {
        val background = bitmap.getPixel(0, bitmap.height - 1)
        var different = 0
        val stepX = (bitmap.width / 24).coerceAtLeast(1)
        val stepY = (bitmap.height / 40).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (bitmap.getPixel(x, y) != background) different++
                x += stepX
            }
            y += stepY
        }
        return different > 10
    }

    @Test
    fun captureDashboard390x844() {
        val state = populatedState()
        capture("dashboard-390x844.png", 390, 844, state)
    }

    @Test
    fun captureDashboard420x900AndMealSheet() {
        val state = populatedState()
        state.openLogMeal()
        capture("meal-sheet-420x900.png", 420, 900, state)
    }

    @Test
    fun captureHistory390x844() {
        val state = populatedState()
        state.openScreen(ScreenKind.HISTORY)
        capture("history-meals-390x844.png", 390, 844, state)
    }

    @Test
    fun captureHistoryFasts420x900() {
        val state = populatedState()
        state.openScreen(ScreenKind.HISTORY)
        state.setHistoryTab(HistoryTab.FASTS)
        capture("history-fasts-420x900.png", 420, 900, state)
    }

    @Test
    fun captureStats390x844() {
        val state = populatedState()
        state.openScreen(ScreenKind.STATS)
        capture("stats-390x844.png", 390, 844, state)
    }

    @Test
    fun captureSettings390x844() {
        val state = populatedState()
        state.openScreen(ScreenKind.SETTINGS)
        capture("settings-390x844.png", 390, 844, state)
    }

    @Test
    fun captureEditMealSheet420x900() {
        val state = populatedState()
        state.openEditMeal(state.state.value.meals.firstOrNull())
        capture("edit-meal-sheet-420x900.png", 420, 900, state)
    }
}
