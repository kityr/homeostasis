package dev.kityr.homeostasis.data.zero

import dev.kityr.homeostasis.data.store.JdbcSqlDriverFactory
import dev.kityr.homeostasis.data.store.Store
import dev.kityr.homeostasis.data.store.StoreStatus
import dev.kityr.homeostasis.domain.model.Fast
import dev.kityr.homeostasis.domain.model.FastOrigin
import dev.kityr.homeostasis.domain.model.MoodEntry
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ZeroTest {
    private val fixturePassword = "2adec0fb-bdb4-464f-a035-4890f358bf9c"

    private fun sampleData(): ZeroData {
        val start1 = assertNotNull(zeroParseIsoMs("2026-01-10T20:00:00Z"))
        val end1 = assertNotNull(zeroParseIsoMs("2026-01-11T12:00:00Z"))
        val start2 = assertNotNull(zeroParseIsoMs("2026-01-12T18:30:00.500Z"))
        val weight1 = assertNotNull(zeroParseIsoMs("2026-01-11T07:30:00Z"))
        val weight2 = assertNotNull(zeroParseIsoMs("2025-12-20T07:30:00Z"))
        val mood1 = assertNotNull(zeroParseIsoMs("2026-01-11T09:00:00Z"))

        return ZeroData(
            fasts = mutableListOf(
                Fast(
                    start = Timestamp(start1, 180),
                    end = Timestamp(end1, 180),
                    targetMin = 16 * 60,
                    origin = FastOrigin.ZERO,
                    notes = "slept badly",
                    mood = "tired",
                ),
                Fast(
                    start = Timestamp(start2, 180),
                    end = null,
                    targetMin = 18 * 60,
                    origin = FastOrigin.ZERO,
                ),
            ),
            weights = mutableListOf(
                WeightEntry(at = Timestamp(weight1, 180), kg = 75.8),
                WeightEntry(at = Timestamp(weight2, 180), kg = 73.2),
            ),
            moods = mutableListOf(
                MoodEntry(at = Timestamp(mood1, 180), emotion = 3, note = "good day"),
            ),
        )
    }

    @Test
    fun timestampRoundTrip() {
        val ms = assertNotNull(zeroParseIsoMs("2024-02-19T17:00:00Z"))
        assertEquals("2024-02-19T17:00:00Z", zeroFormatIsoMs(ms))
        val offsetMs = assertNotNull(zeroParseIsoMs("2024-02-19T20:00:00+03:00"))
        assertEquals(ms, offsetMs)
        val fractional = assertNotNull(zeroParseIsoMs("2026-12-26T15:30:04.131606211Z"))
        assertEquals(131L, fractional % 1000)
        assertEquals("2026-12-26T15:30:04.131Z", zeroFormatIsoMs(fractional))
        val old = assertNotNull(zeroParseIsoMs("1969-12-31T23:59:59Z"))
        assertEquals(-1000L, old)
        assertEquals("1969-12-31T23:59:59Z", zeroFormatIsoMs(old))
        assertNull(zeroParseIsoMs("not-a-timestamp"))
        assertNull(zeroParseIsoMs("2026-01-01T00:00:00"))
    }

    @Test
    fun exportZipRoundTrip() {
        val data = sampleData()
        val exported = zeroExportZip(data)
        assertEquals(ZeroStatus.OK, exported.status)
        val bytes = assertNotNull(exported.bytes)

        val imported = zeroImportZip(bytes, null)
        assertEquals(ZeroStatus.OK, imported.status, imported.error)
        val result = imported.data
        assertEquals(2, result.fasts.size)
        assertEquals(2, result.weights.size)
        assertEquals(1, result.moods.size)

        val closed = result.fasts[0]
        assertEquals(FastOrigin.ZERO, closed.origin)
        assertEquals(data.fasts[0].start.epochMs, closed.start.epochMs)
        assertNotNull(closed.end)
        assertEquals(data.fasts[0].end!!.epochMs, closed.end.epochMs)
        assertEquals(960, closed.targetMin)
        assertEquals("slept badly", closed.notes)
        assertEquals("tired", closed.mood)

        val open = result.fasts[1]
        assertNull(open.end)
        assertEquals(1080, open.targetMin)
        assertEquals(500L, open.start.epochMs % 1000)

        assertEquals(75.8, result.weights[0].kg, 1e-4)
        assertEquals(73.2, result.weights[1].kg, 1e-4)
        assertEquals(data.weights[0].at.epochMs, result.weights[0].at.epochMs)
        assertEquals(3, result.moods[0].emotion)
        assertEquals("good day", result.moods[0].note)
        assertEquals(data.moods[0].at.epochMs, result.moods[0].at.epochMs)
    }

    @Test
    fun syntheticFirestoreFields() {
        val biodata =
            "{\"fast_data\":[" +
                "{\"FastID\":\"11111111-1111-4111-8111-111111111111\"," +
                "\"StartDTM\":\"2026-01-15T23:30:00Z\",\"EndDTM\":\"2026-01-16T15:30:00Z\"," +
                "\"GoalHours\":18,\"IsEnded\":true,\"GoalID\":\"eighteen-intermittent\"}," +
                "{\"FastID\":\"22222222-2222-4222-8222-222222222222\"," +
                "\"StartDTM\":\"2026-01-20T20:00:00Z\",\"EndDTM\":\"2026-01-20T21:00:00Z\"," +
                "\"GoalHours\":16,\"IsEnded\":false,\"GoalID\":\"sixteen-intermittent\"}]," +
                "\"weight_data\":[{\"id\":7,\"userID\":\"u\",\"log_dtm\":\"2026-01-16T07:00:00Z\"," +
                "\"weightKG\":80.5}]," +
                "\"mood_data\":[{\"ID\":9,\"Timestamp\":\"2026-01-16T07:05:00Z\"," +
                "\"Emotion\":2,\"Note\":\"\"}]}"
        val firestore =
            "{\"user\":{\"timeZone\":\"Europe/Moscow\"},\"fasts\":[" +
                "{\"data\":{\"id\":\"11111111-1111-4111-8111-111111111111\"," +
                "\"startTimeZone\":\"Europe/Moscow\",\"endTimeZone\":\"Europe/Moscow\"," +
                "\"notes\":\"felt strong\",\"mood\":{\"label\":\"proud\"}," +
                "\"goal\":{\"hours\":16,\"adjustedGoalHours\":15.6}}}," +
                "{\"data\":{\"id\":\"22222222-2222-4222-8222-222222222222\"," +
                "\"startTimeZone\":\"Europe/Moscow\",\"endTimeZone\":null," +
                "\"notes\":\"\",\"mood\":null}}]}"
        val result = zeroImportJson(biodata, firestore)
        assertEquals(ZeroStatus.OK, result.status, result.error)
        val data = result.data
        assertEquals(2, data.fasts.size)
        val first = data.fasts[0]
        assertEquals(FastOrigin.ZERO, first.origin)
        assertEquals(18 * 60, first.targetMin)
        assertEquals(180, first.start.offsetMin)
        assertEquals(16, first.start.localDate.day)
        assertEquals(1, first.start.localDate.month)
        assertNotNull(first.end)
        assertEquals(180, first.end.offsetMin)
        assertEquals("felt strong", first.notes)
        assertEquals("{\"label\":\"proud\"}", first.mood)

        val open = data.fasts[1]
        assertNull(open.end)
        assertNull(open.notes)
        assertNull(open.mood)

        assertEquals(1, data.weights.size)
        assertEquals(7L, data.weights[0].id)
        assertEquals(180, data.weights[0].at.offsetMin)
        assertEquals(80.5, data.weights[0].kg, 1e-4)
        assertEquals(1, data.moods.size)
        assertEquals(2, data.moods[0].emotion)
        assertNull(data.moods[0].note)
        assertEquals(180, data.moods[0].at.offsetMin)
    }

    @Test
    fun mergeDedupes() {
        val base = ZeroData()
        val incoming = sampleData()
        val first = zeroDataMerge(base, incoming)
        assertEquals(2, first.fastsAdded)
        assertEquals(2, first.weightsAdded)
        assertEquals(1, first.moodsAdded)

        val second = zeroDataMerge(base, incoming)
        assertEquals(0, second.fastsAdded)
        assertEquals(0, second.weightsAdded)
        assertEquals(0, second.moodsAdded)
        assertEquals(5, second.duplicatesSkipped)
        assertEquals(2, base.fasts.size)

        val sameStart = ZeroData(
            fasts = mutableListOf(
                base.fasts[0].copy(id = 99, end = base.fasts[0].end!!.copy(epochMs = base.fasts[0].end!!.epochMs + 3_600_000, offsetMin = 0)),
            ),
        )
        val summary = zeroDataMerge(base, sameStart)
        assertEquals(1, summary.fastsAdded)
        assertEquals(3, base.fasts.size)

        val existing = base.weights[0]
        val sameWeight = ZeroData(
            weights = mutableListOf(
                WeightEntry(
                    id = 12345,
                    at = Timestamp(existing.at.epochMs + 3_600_000, existing.at.offsetMin),
                    kg = existing.kg,
                ),
            ),
        )
        assertEquals(0, zeroDataMerge(base, sameWeight).weightsAdded)

        val heavier = ZeroData(
            weights = mutableListOf(
                WeightEntry(id = 2, at = existing.at, kg = existing.kg + 0.5),
            ),
        )
        assertEquals(1, zeroDataMerge(base, heavier).weightsAdded)
    }

    @Test
    fun rejectsBadData() {
        val garbage = byteArrayOf(0, 1, 2, 3)
        assertTrue(zeroImportZip(garbage, null).status != ZeroStatus.OK)
        assertTrue(zeroImportJson("not json", null).status != ZeroStatus.OK)
        assertTrue(
            zeroImportJson("{\"fast_data\":[{\"FastID\":\"x\"}]}", null).status != ZeroStatus.OK,
        )
        val empty = zeroImportJson("{}", null)
        assertEquals(ZeroStatus.OK, empty.status)
        assertEquals(0, empty.data.fasts.size)
    }

    @Test
    fun realFixtureImports() {
        val resource = "/fixtures/zero/zero-fasting-data_045d8dc7-0c6f-4d8d-a4f7-559b03ff57e1.zip"
        val stream = javaClass.getResourceAsStream(resource)
        assertNotNull(stream, "fixture missing: $resource")
        val bytes = stream.use { it.readBytes() }

        assertEquals(ZeroStatus.ERR_PASSWORD_REQUIRED, zeroImportZip(bytes, null).status)
        val imported = zeroImportZip(bytes, fixturePassword)
        assertEquals(ZeroStatus.OK, imported.status, imported.error)
        val data = imported.data
        if (data.fasts.isEmpty()) return
        assertEquals(1054, data.fasts.size)
        assertEquals(3, data.weights.size)
        assertEquals(3, data.moods.size)

        val first = data.fasts[0]
        assertEquals(FastOrigin.ZERO, first.origin)
        val expectedStart = assertNotNull(zeroParseIsoMs("2024-02-19T17:00:00Z"))
        assertEquals(expectedStart, first.start.epochMs)
        assertEquals(18 * 60, first.targetMin)
        assertNotNull(first.end)
        assertEquals(180, first.start.offsetMin)

        val open = data.fasts.firstOrNull { it.end == null }
        assertNotNull(open)
        val openStart = assertNotNull(zeroParseIsoMs("2026-12-26T15:21:00Z"))
        assertEquals(openStart, open.start.epochMs)
        assertEquals(16 * 60, open.targetMin)

        assertEquals(75.8, data.weights[0].kg, 1e-4)
        assertEquals(1668119813L, data.weights[0].id)
        assertEquals(3, data.moods.size)
        assertEquals(3, data.moods[0].emotion)

        val copy = ZeroData()
        zeroDataMerge(copy, data)
        val summary = zeroDataMerge(copy, data)
        assertEquals(0, summary.fastsAdded)
        assertEquals(0, summary.weightsAdded)
        assertEquals(0, summary.moodsAdded)
        assertEquals(1060, summary.duplicatesSkipped)
    }

    @Test
    fun storeImportExportRoundTrip() {
        val store = Store.openInMemory(JdbcSqlDriverFactory)
        val incoming = sampleData()
        val imported = store.importZero(incoming)
        assertEquals(StoreStatus.OK, imported.status)
        assertEquals(2, imported.summary.fastsAdded)
        assertEquals(2, imported.summary.weightsAdded)
        assertEquals(1, imported.summary.moodsAdded)
        assertEquals(0, imported.summary.duplicatesSkipped)

        val again = store.importZero(incoming)
        assertEquals(StoreStatus.OK, again.status)
        assertEquals(0, again.summary.fastsAdded)
        assertEquals(0, again.summary.weightsAdded)
        assertEquals(0, again.summary.moodsAdded)
        assertEquals(5, again.summary.duplicatesSkipped)

        val exported = store.exportZero()
        assertEquals(StoreStatus.OK, exported.status)
        val bytes = assertNotNull(exported.bytes)
        val reimported = zeroImportZip(bytes, null)
        assertEquals(ZeroStatus.OK, reimported.status, reimported.error)
        assertEquals(2, reimported.data.fasts.size)
        assertEquals(2, reimported.data.weights.size)
        assertEquals(1, reimported.data.moods.size)
        store.close()
    }
}
