package dev.kityr.homeostasis.domain.history

import dev.kityr.homeostasis.domain.fasting.startFast
import dev.kityr.homeostasis.domain.format.MIDDLE_DOT
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.Settings
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.domain.units.Units
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HistoryTest {
    private fun hts(y: Int, m: Int, day: Int, h: Int, min: Int): Timestamp =
        Timestamp.fromLocalDate(LocalDate.of(y, m, day), h, min, 0)

    @Test
    fun ordersAndFormats() {
        val settings = Settings.default()
        val now = hts(2026, 3, 2, 12, 0)
        val meals = listOf(
            Meal.manual(hts(2026, 3, 1, 20, 0), 700).copy(description = "dinner"),
            Meal.manual(hts(2026, 3, 2, 8, 0), 1250).copy(description = "oats"),
        )
        val weight = WeightEntry(3, hts(2026, 3, 2, 7, 30), 79.6)
        val fast = startFast(hts(2026, 2, 28, 20, 0), 16 * 60)
            .copy(id = 4, end = hts(2026, 3, 1, 12, 0))

        val items = historyBuild(settings, meals, listOf(weight), listOf(fast), now)
        assertEquals(5, items.size)
        assertEquals(HistoryItemKind.MEAL, items[0].kind)
        assertEquals("2026-03-02 $MIDDLE_DOT 08:00", items[0].whenText)
        assertEquals("1,250 kcal $MIDDLE_DOT oats", items[0].summary)
        assertEquals(HistoryItemKind.WEIGHT, items[1].kind)
        assertEquals("79.6 kg", items[1].summary)
        assertEquals(HistoryItemKind.MEAL, items[2].kind)
        assertEquals("2026-03-01 $MIDDLE_DOT 20:00", items[2].whenText)
        assertEquals("700 kcal $MIDDLE_DOT dinner", items[2].summary)
        assertEquals(HistoryItemKind.FAST_DERIVED, items[3].kind)
        assertEquals("12 h $MIDDLE_DOT derived", items[3].summary)
        assertEquals(0L, items[3].recordId)
        assertEquals(HistoryItemKind.FAST_STORED, items[4].kind)
        assertEquals(4L, items[4].recordId)
        assertEquals("16 h $MIDDLE_DOT manual", items[4].summary)

        val imperial = settings.copy(units = Units.IMPERIAL)
        val second = historyBuild(imperial, emptyList(), listOf(weight), emptyList(), now)
        assertEquals(1, second.size)
        assertEquals("175.5 lb", second[0].summary)
    }

    @Test
    fun derivedFastsRequireCaloriesFeature() {
        val settings = Settings.default().let {
            it.copy(features = it.features.copy(calories = false))
        }
        val now = hts(2026, 3, 2, 12, 0)
        val meals = listOf(
            Meal.manual(hts(2026, 3, 1, 20, 0), 700),
            Meal.manual(hts(2026, 3, 2, 8, 0), 500),
        )
        val items = historyBuild(settings, meals, emptyList(), emptyList(), now)
        assertTrue(items.none { it.kind == HistoryItemKind.FAST_DERIVED })
    }

    @Test
    fun dayFilterUsesLocalDateAndAllDaysKeepsEverything() {
        val settings = Settings.default().let {
            it.copy(features = it.features.copy(calories = false))
        }
        val now = hts(2026, 3, 2, 12, 0)
        val meals = listOf(
            Meal.manual(hts(2026, 3, 1, 20, 0), 700),
            Meal.manual(hts(2026, 3, 2, 8, 0), 900),
        )
        val items = historyBuild(settings, meals, emptyList(), emptyList(), now)
        assertEquals(2, historyDayFilter(items, null).size)
        val day = items.filter { historyDayFilter(listOf(it), LocalDate.of(2026, 3, 2)).size == 1 }
        assertEquals(1, day.size)
        assertEquals("900 kcal", day[0].summary)
        val filtered = historyDayFilter(items, LocalDate.of(2026, 3, 1))
        assertEquals(1, filtered.size)
        assertEquals("700 kcal", filtered[0].summary)
        assertTrue(historyDayFilter(items, LocalDate.of(2026, 2, 28)).isEmpty())
    }

    @Test
    fun emptyAndOpenFast() {
        val settings = Settings.default()
        val now = hts(2026, 3, 2, 12, 0)
        assertTrue(historyBuild(settings, emptyList(), emptyList(), emptyList(), now).isEmpty())

        val open = startFast(hts(2026, 3, 1, 20, 0), 16 * 60)
            .copy(id = 9, origin = FastOrigin.ZERO)
        val items = historyBuild(settings, emptyList(), emptyList(), listOf(open), now)
        assertEquals(1, items.size)
        assertEquals("16 h $MIDDLE_DOT zero $MIDDLE_DOT open", items[0].summary)
    }
}
