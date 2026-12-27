package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.time.Timestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlatformSeamTest {
    @Test
    fun defaultServicesReportUnavailableWithoutCrashing() {
        assertEquals(
            HealthPermissionStatus.UNAVAILABLE,
            UnavailableHealthPlatformService.permissionStatus(),
        )
        assertEquals(
            HealthPermissionStatus.UNAVAILABLE,
            UnavailableHealthPlatformService.requestPermission(),
        )
        assertTrue(UnavailableHealthPlatformService.activeCalories().isEmpty())
        assertEquals(null, UnavailableHealthPlatformService.latestWeight())

        var readMessage = ""
        UnavailableDataFileGateway.read(DataFileKind.ZERO_ZIP) {
            readMessage = (it as DataReadResult.Error).message
        }
        assertEquals("file picker unavailable", readMessage)
        var writeMessage = ""
        UnavailableDataFileGateway.write(DataFileKind.JSON_BACKUP, "backup.json", byteArrayOf()) {
            writeMessage = (it as DataWriteResult.Error).message
        }
        assertEquals("file picker unavailable", writeMessage)

        var imageMessage = ""
        UnavailableImagePickerGateway.pick {
            imageMessage = (it as ImagePickResult.Error).message
        }
        assertEquals("image picker unavailable", imageMessage)
    }

    @Test
    fun offlineAiServicesReportConfigAndOfflineStates() {
        assertEquals(
            "config: base URL and model are required",
            OfflineAiTestService.test(AiSettings.default().copy(baseUrl = "")),
        )
        assertEquals(
            "offline: HTTP transport is not configured for this Android build",
            OfflineAiTestService.test(AiSettings.default()),
        )
        val estimate = OfflineAiEstimateService.estimate(
            AiSettings.default(),
            "oats",
            "",
        )
        assertTrue(estimate is AiEstimateOutcome.Failure)
        assertTrue((estimate as AiEstimateOutcome.Failure).message.startsWith("offline:"))

        val meal = Meal.manual(Timestamp(0, 0), 100)
        UnavailableHealthPlatformService.writeNutrition(meal)
    }
}
