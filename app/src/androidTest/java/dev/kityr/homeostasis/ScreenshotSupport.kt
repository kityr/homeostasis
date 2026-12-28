package dev.kityr.homeostasis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.data.store.AndroidSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.ui.HomeostasisApp
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.theme.HomeostasisTheme
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

const val SCREENSHOT_NOW_MS = 1_770_000_000_000L

fun screenshotPopulatedState(stores: MutableList<Store>): MainState {
    val fixedNow = Timestamp(SCREENSHOT_NOW_MS, 0)
    val store = Store.openInMemory(AndroidSqlDriverFactory)
    stores.add(store)
    store.saveSettings(Settings.default())
    val day = 86_400_000L
    for (i in 0..5) {
        val at = Timestamp(fixedNow.epochMs - (6 - i) * day, 0)
        val kg = 81.5 - i * 0.25
        store.insertWeight(WeightEntry(at = at, kg = kg))
    }
    store.insertMeal(
        Meal.manual(Timestamp(fixedNow.epochMs - 3_600_000L, 0), 420)
            .copy(description = "oats"),
    )
    store.insertMeal(
        Meal.manual(Timestamp(fixedNow.epochMs - 5 * 3_600_000L, 0), 650)
            .copy(description = "chicken salad"),
    )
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

fun captureApp(
    composeRule: ComposeContentTestRule,
    state: MainState,
    widthDp: Int,
    heightDp: Int,
): Bitmap {
    composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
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
    }
    composeRule.waitForIdle()
    return composeRule.onNodeWithTag("capture-frame").captureToImage().asAndroidBitmap()
}

fun hasNonBackgroundContent(bitmap: Bitmap): Boolean {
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

fun saveScreenshot(context: Context, name: String, bitmap: Bitmap): File {
    val dir = File(context.filesDir, "screenshots").apply { mkdirs() }
    val file = File(dir, name)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    return file
}

fun loadGolden(context: Context, name: String): Bitmap? {
    return try {
        context.assets.open("goldens/$name").use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) {
        null
    }
}

fun goldenDiffRatio(actual: Bitmap, golden: Bitmap, channelThreshold: Int = 16): Double {
    if (actual.width != golden.width || actual.height != golden.height) return 1.0
    val total = actual.width * actual.height
    val a = IntArray(total)
    val g = IntArray(total)
    actual.getPixels(a, 0, actual.width, 0, 0, actual.width, actual.height)
    golden.getPixels(g, 0, golden.width, 0, 0, golden.width, golden.height)
    var changed = 0
    for (i in 0 until total) {
        val pa = a[i]
        val pg = g[i]
        val dr = abs(((pa shr 16) and 0xFF) - ((pg shr 16) and 0xFF))
        val dg = abs(((pa shr 8) and 0xFF) - ((pg shr 8) and 0xFF))
        val db = abs((pa and 0xFF) - (pg and 0xFF))
        if (dr > channelThreshold || dg > channelThreshold || db > channelThreshold) changed++
    }
    return changed.toDouble() / total.toDouble()
}
