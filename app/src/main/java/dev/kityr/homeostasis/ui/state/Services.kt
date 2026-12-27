package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.model.AiSettings
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.WeightEntry

enum class DataFileKind(val defaultName: String) {
    ZERO_ZIP("zero-fasting-data.zip"),
    JSON_BACKUP("homeostasis-backup.json"),
}

sealed class DataReadResult {
    data class Data(val name: String, val bytes: ByteArray) : DataReadResult()
    data class Error(val message: String) : DataReadResult()
    object Cancelled : DataReadResult()
}

sealed class DataWriteResult {
    object Saved : DataWriteResult()
    data class Error(val message: String) : DataWriteResult()
    object Cancelled : DataWriteResult()
}

interface DataFileGateway {
    fun read(kind: DataFileKind, onResult: (DataReadResult) -> Unit)
    fun write(
        kind: DataFileKind,
        suggestedName: String,
        bytes: ByteArray,
        onResult: (DataWriteResult) -> Unit,
    )
}

object UnavailableDataFileGateway : DataFileGateway {
    override fun read(kind: DataFileKind, onResult: (DataReadResult) -> Unit) {
        onResult(DataReadResult.Error("file picker unavailable"))
    }

    override fun write(
        kind: DataFileKind,
        suggestedName: String,
        bytes: ByteArray,
        onResult: (DataWriteResult) -> Unit,
    ) {
        onResult(DataWriteResult.Error("file picker unavailable"))
    }
}

sealed class ImagePickResult {
    data class Picked(val name: String, val dataUrl: String) : ImagePickResult()
    data class Error(val message: String) : ImagePickResult()
    object Cancelled : ImagePickResult()
}

fun interface ImagePickerGateway {
    fun pick(onResult: (ImagePickResult) -> Unit)
}

object UnavailableImagePickerGateway : ImagePickerGateway {
    override fun pick(onResult: (ImagePickResult) -> Unit) {
        onResult(ImagePickResult.Error("image picker unavailable"))
    }
}

enum class HealthPermissionStatus { UNAVAILABLE, DENIED, GRANTED, PENDING, NOT_REQUESTED }

interface HealthPlatformService {
    fun permissionStatus(): HealthPermissionStatus
    fun requestPermission(): HealthPermissionStatus
    fun refresh() {}
    fun activeCalories(): List<ActiveCalorieDay> = emptyList()
    fun latestWeight(): WeightEntry? = null
    fun writeWeight(entry: WeightEntry) {}
    fun writeNutrition(meal: Meal) {}
    fun setOnChanged(listener: (() -> Unit)?) {}
}

object UnavailableHealthPlatformService : HealthPlatformService {
    override fun permissionStatus(): HealthPermissionStatus = HealthPermissionStatus.UNAVAILABLE

    override fun requestPermission(): HealthPermissionStatus = HealthPermissionStatus.UNAVAILABLE
}

fun interface AiTestService {
    fun test(settings: AiSettings): String

    fun testAsync(settings: AiSettings, onResult: (String) -> Unit) {
        onResult(test(settings))
    }
}

object OfflineAiTestService : AiTestService {
    override fun test(settings: AiSettings): String {
        if (settings.baseUrl.isEmpty() || settings.model.isEmpty()) {
            return "config: base URL and model are required"
        }
        return "offline: HTTP transport is not configured for this Android build"
    }
}
