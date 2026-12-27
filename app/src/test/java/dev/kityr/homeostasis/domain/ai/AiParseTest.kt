package dev.kityr.homeostasis.domain.ai

import dev.kityr.homeostasis.domain.model.AiSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiParseTest {
    @Test
    fun parseContractAndLenient() {
        val direct =
            "{\"items\":[{\"name\":\"oats\",\"kcal\":350,\"protein_g\":12.5}," +
                "{\"name\":\"coffee\",\"kcal\":5}]," +
                "\"total_kcal\":355,\"confidence\":0.8,\"notes\":\"estimated\"}"
        var estimate = assertNotNull(aiParseEstimate(direct))
        assertEquals(2, estimate.items.size)
        assertEquals("oats", estimate.items[0].name)
        assertEquals(350L, estimate.items[0].kcal)
        assertTrue(estimate.items[0].hasProteinG)
        assertEquals(12.5, estimate.items[0].proteinG, 1e-4)
        assertFalse(estimate.items[0].hasCarbsG)
        assertEquals("coffee", estimate.items[1].name)
        assertEquals(5L, estimate.items[1].kcal)
        assertTrue(estimate.hasTotalKcal)
        assertEquals(355L, estimate.totalKcal)
        assertTrue(estimate.hasConfidence)
        assertEquals(0.8, estimate.confidence, 1e-4)
        assertEquals("estimated", estimate.notes)

        val fenced =
            "Here is the estimate:\n```json\n" +
                "{\"items\":[{\"name\":\"apple\",\"kcal\":95}],\"total_kcal\":95}\n" +
                "```\nEnjoy."
        estimate = assertNotNull(aiParseEstimate(fenced))
        assertEquals(1, estimate.items.size)
        assertEquals("apple", estimate.items[0].name)
        assertEquals(95L, estimate.totalKcal)

        val embedded =
            "Sure, result: {\"items\":[{\"name\":\"toast\",\"kcal\":120}]," +
                "\"total_kcal\":120} thanks"
        estimate = assertNotNull(aiParseEstimate(embedded))
        assertEquals("toast", estimate.items[0].name)
        assertEquals(120L, estimate.totalKcal)

        val envelope =
            "{\"choices\":[{\"message\":{\"content\":" +
                "\"```json\\n{\\\"items\\\":[{\\\"name\\\":\\\"egg\\\",\\\"kcal\\\":70}]," +
                "\\\"total_kcal\\\":70}\\n```\"}}]}"
        estimate = assertNotNull(aiParseEstimate(envelope))
        assertEquals("egg", estimate.items[0].name)
        assertEquals(70L, estimate.totalKcal)

        val computed = "{\"items\":[{\"name\":\"a\",\"kcal\":100},{\"name\":\"b\",\"kcal\":50}]}"
        estimate = assertNotNull(aiParseEstimate(computed))
        assertTrue(estimate.hasTotalKcal)
        assertEquals(150L, estimate.totalKcal)

        assertNull(aiParseEstimate("not json at all"))
        assertNull(aiParseEstimate("{\"foo\":\"bar\"}"))
        assertNull(aiParseEstimate(""))
    }

    @Test
    fun requestBuildersAndTotals() {
        val settings = AiSettings.default()
        val request = aiBuildChatRequest(settings, "chicken salad", null)
        assertTrue(request.contains("\"model\":\"gpt-4o-mini\""))
        assertTrue(request.contains("\"chicken salad\""))
        assertTrue(request.contains("\"messages\""))
        assertTrue(request.contains("\"system\""))

        val withImage = aiBuildChatRequest(settings, "lunch", "data:image/jpeg;base64,AAAA")
        assertTrue(withImage.contains("\"image_url\""))
        assertTrue(withImage.contains("data:image/jpeg;base64,AAAA"))
        assertTrue(withImage.contains("\"type\":\"image_url\""))

        val testRequest = aiBuildTestRequest(settings)
        assertTrue(testRequest.contains("\"max_tokens\":4"))
        assertTrue(testRequest.contains("Reply with OK."))

        val json =
            "{\"items\":[" +
                "{\"name\":\"a\",\"kcal\":300,\"protein_g\":10,\"carbs_g\":20,\"fat_g\":5," +
                "\"sugar_g\":3}," +
                "{\"name\":\"b\",\"kcal\":200,\"protein_g\":5,\"carbs_g\":30,\"fat_g\":10," +
                "\"sugar_g\":2}]}"
        val estimate = assertNotNull(aiParseEstimate(json))
        assertEquals(500L, aiEstimateTotalKcal(estimate))
        val totals = aiEstimateTotals(estimate)
        assertEquals(15.0, totals.proteinG, 1e-4)
        assertEquals(50.0, totals.carbsG, 1e-4)
        assertEquals(15.0, totals.fatG, 1e-4)
        assertEquals(0.0, totals.fiberG, 1e-4)
        assertTrue(totals.hasSugar)
        assertEquals(5.0, totals.sugarG, 1e-4)
        assertEquals("a, b", aiEstimateDescription(estimate, 128))

        assertEquals(
            "veggie bowl",
            aiEstimateDescription(AiEstimate(notes = "veggie bowl"), 128),
        )
    }
}
