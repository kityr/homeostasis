package dev.kityr.homeostasis.ui.state

import dev.kityr.homeostasis.domain.model.AiSettings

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

enum class HealthPermissionStatus { UNAVAILABLE, DENIED, GRANTED, PENDING, NOT_REQUESTED }

interface HealthPlatformService {
    fun permissionStatus(): HealthPermissionStatus
    fun requestPermission(): HealthPermissionStatus
}

object UnavailableHealthPlatformService : HealthPlatformService {
    override fun permissionStatus(): HealthPermissionStatus = HealthPermissionStatus.UNAVAILABLE

    override fun requestPermission(): HealthPermissionStatus = HealthPermissionStatus.UNAVAILABLE
}

fun interface AiTestService {
    fun test(settings: AiSettings): String
}

object OfflineAiTestService : AiTestService {
    override fun test(settings: AiSettings): String {
        if (settings.baseUrl.isEmpty() || settings.model.isEmpty()) {
            return "config: base URL and model are required"
        }
        return "offline: HTTP transport is not configured for this Android build"
    }
}
