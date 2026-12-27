package dev.kityr.homeostasis.platform.health

import android.content.Context
import android.content.pm.PackageManager
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import dev.kityr.homeostasis.domain.energy.ActiveCalorieDay
import dev.kityr.homeostasis.domain.model.Meal
import dev.kityr.homeostasis.domain.model.WeightEntry
import dev.kityr.homeostasis.domain.time.LocalDate
import dev.kityr.homeostasis.domain.time.Timestamp
import dev.kityr.homeostasis.platform.PlatformUi
import dev.kityr.homeostasis.ui.state.HealthPermissionStatus
import dev.kityr.homeostasis.ui.state.HealthPlatformService
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidHealthService(
    context: Context,
    private val scope: CoroutineScope,
    private val uiProvider: () -> PlatformUi?,
) : HealthPlatformService {
    private val appContext = context.applicationContext
    private val client: HealthConnectClient? = runCatching {
        if (HealthConnectClient.getSdkStatus(appContext) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(appContext)
        } else {
            null
        }
    }.getOrNull()

    @Volatile
    private var pending = false

    @Volatile
    private var lastRefreshMs = 0L

    @Volatile
    private var activeCache: List<ActiveCalorieDay> = emptyList()

    @Volatile
    private var weightCache: WeightEntry? = null

    @Volatile
    private var listener: (() -> Unit)? = null

    override fun setOnChanged(listener: (() -> Unit)?) {
        this.listener = listener
    }

    override fun permissionStatus(): HealthPermissionStatus {
        if (client == null) return HealthPermissionStatus.UNAVAILABLE
        if (pending) return HealthPermissionStatus.PENDING
        return if (grantedPermissions().isNotEmpty()) {
            HealthPermissionStatus.GRANTED
        } else {
            HealthPermissionStatus.DENIED
        }
    }

    override fun requestPermission(): HealthPermissionStatus {
        if (client == null) return HealthPermissionStatus.UNAVAILABLE
        val ui = uiProvider() ?: return HealthPermissionStatus.UNAVAILABLE
        if (pending) return HealthPermissionStatus.PENDING
        pending = true
        val launched = try {
            ui.requestHealthPermissions(REQUIRED_PERMISSIONS) {
                pending = false
                lastRefreshMs = 0L
                listener?.invoke()
            }
        } catch (_: Throwable) {
            pending = false
            return HealthPermissionStatus.UNAVAILABLE
        }
        if (!launched) {
            pending = false
            return HealthPermissionStatus.UNAVAILABLE
        }
        return if (pending) HealthPermissionStatus.PENDING else permissionStatus()
    }

    override fun refresh() {
        val client = client ?: return
        val granted = grantedPermissions()
        if (granted.isEmpty()) {
            activeCache = emptyList()
            weightCache = null
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastRefreshMs < REFRESH_THROTTLE_MS) return
        lastRefreshMs = now
        val readActive = granted.contains(READ_ACTIVE)
        val readWeight = granted.contains(READ_WEIGHT)
        scope.launch {
            val active = withContext(Dispatchers.IO) {
                if (readActive) readActiveSafe(client) else emptyList()
            }
            val weight = withContext(Dispatchers.IO) {
                if (readWeight) readWeightSafe(client) else null
            }
            activeCache = active
            weightCache = weight
            listener?.invoke()
        }
    }

    override fun activeCalories(): List<ActiveCalorieDay> = activeCache

    override fun latestWeight(): WeightEntry? = weightCache

    override fun writeWeight(entry: WeightEntry) {
        val client = client ?: return
        if (!grantedPermissions().contains(WRITE_WEIGHT)) return
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val time = Instant.ofEpochMilli(entry.at.epochMs)
                    val offset = ZoneOffset.ofTotalSeconds(entry.at.offsetMin * 60)
                    val record = WeightRecord(
                        time = time,
                        zoneOffset = offset,
                        weight = Mass.kilograms(entry.kg),
                        metadata = Metadata.manualEntry(),
                    )
                    client.insertRecords(listOf(record))
                }
            }
        }
    }

    override fun writeNutrition(meal: Meal) {
        val client = client ?: return
        if (!grantedPermissions().contains(WRITE_NUTRITION)) return
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val start = Instant.ofEpochMilli(meal.at.epochMs)
                    val end = start.plusSeconds(60)
                    val offset = ZoneOffset.ofTotalSeconds(meal.at.offsetMin * 60)
                    val record = NutritionRecord(
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(),
                        energy = Energy.kilocalories(meal.kcal.toDouble()),
                        protein = if (meal.proteinG > 0) Mass.grams(meal.proteinG) else null,
                        totalCarbohydrate = if (meal.carbsG > 0) Mass.grams(meal.carbsG) else null,
                        totalFat = if (meal.fatG > 0) Mass.grams(meal.fatG) else null,
                        dietaryFiber = if (meal.fiberG > 0) Mass.grams(meal.fiberG) else null,
                        sugar = if (meal.sugarG != null && meal.sugarG > 0) {
                            Mass.grams(meal.sugarG)
                        } else {
                            null
                        },
                        name = meal.description?.takeIf { it.isNotEmpty() },
                    )
                    client.insertRecords(listOf(record))
                }
            }
        }
    }

    private fun grantedPermissions(): Set<String> {
        val result = HashSet<String>()
        for (permission in REQUIRED_PERMISSIONS) {
            try {
                if (appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
                    result.add(permission)
                }
            } catch (_: Throwable) {
            }
        }
        return result
    }

    private suspend fun readActiveSafe(client: HealthConnectClient): List<ActiveCalorieDay> {
        return try {
            val end = Instant.now()
            val start = end.minusSeconds(14L * 24L * 3600L)
            val totals = LinkedHashMap<LocalDate, Double>()
            var pageToken = ""
            var pages = 0
            while (pages < MAX_PAGES) {
                pages++
                val request = ReadRecordsRequest(
                    recordType = ActiveCaloriesBurnedRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    ascendingOrder = true,
                    pageSize = PAGE_SIZE,
                    pageToken = pageToken,
                )
                val response = client.readRecords(request)
                for (record in response.records) {
                    val kcal = record.energy.inKilocalories.coerceAtLeast(0.0)
                    val time = record.startTime
                    val offset = record.startZoneOffset
                        ?: ZoneId.systemDefault().rules.getOffset(time)
                    val local = time.atOffset(offset)
                    val date = LocalDate.of(local.year, local.monthValue, local.dayOfMonth)
                    totals[date] = (totals[date] ?: 0.0) + kcal
                }
                val next = response.pageToken
                if (next.isNullOrEmpty()) break
                pageToken = next
            }
            totals.entries
                .sortedBy { it.key.dayNumber }
                .map { ActiveCalorieDay(it.key, it.value) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun readWeightSafe(client: HealthConnectClient): WeightEntry? {
        return try {
            val start = Instant.ofEpochMilli(0L)
            val end = Instant.now().plusSeconds(86_400L)
            val request = ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = false,
                pageSize = 1,
            )
            val response = client.readRecords(request)
            val record = response.records.firstOrNull() ?: return null
            val time = record.time
            val offset = record.zoneOffset ?: ZoneId.systemDefault().rules.getOffset(time)
            WeightEntry(
                at = Timestamp(time.toEpochMilli(), offset.totalSeconds / 60),
                kg = record.weight.inKilograms,
            )
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val REFRESH_THROTTLE_MS = 30_000L
        private const val PAGE_SIZE = 1000
        private const val MAX_PAGES = 100

        private val READ_ACTIVE =
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        private val READ_WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        private val WRITE_WEIGHT = HealthPermission.getWritePermission(WeightRecord::class)
        private val WRITE_NUTRITION = HealthPermission.getWritePermission(NutritionRecord::class)
        private val REQUIRED_PERMISSIONS = setOf(
            READ_ACTIVE,
            READ_WEIGHT,
            WRITE_WEIGHT,
            WRITE_NUTRITION,
        )
    }
}
