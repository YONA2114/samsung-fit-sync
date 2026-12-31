package com.healthbridge.sync.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.healthbridge.sync.model.ConnectedAppStatus
import com.healthbridge.sync.model.DuplicateWarning
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.ImportResult
import com.healthbridge.sync.model.MetricCategory
import com.healthbridge.sync.model.ParsedExportData
import com.healthbridge.sync.model.SourceMetricBreakdown
import com.healthbridge.sync.model.SyncSnapshot
import com.healthbridge.sync.model.TimeRange
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass

class HealthConnectManager(private val context: Context) {

    fun getStatus(): HealthConnectStatus =
        when (HealthConnectClient.getSdkStatus(context, AppConstants.HEALTH_CONNECT_PACKAGE)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.UNAVAILABLE
        }

    fun getClientOrNull(): HealthConnectClient? =
        if (getStatus() == HealthConnectStatus.AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }

    suspend fun getGrantedPermissions(): Set<String> {
        val client = getClientOrNull() ?: return emptySet()
        return runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
    }

    fun isHistoryFeatureAvailable(): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
    }

    fun isBackgroundReadFeatureAvailable(): Boolean {
        val client = getClientOrNull() ?: return false
        return runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            openAppInfo(context.packageName)
        }
    }

    fun isAppInstalled(packageName: String): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)

    fun getInstalledCatalogPackages(): Set<String> =
        HealthAppsCatalog.knownPackageNames()
            .filter { isAppInstalled(it) }
            .toSet()

    fun openAppInfo(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAppOrStore(packageName: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
        val intent = launch ?: Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName")
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            val web = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(web) }
        }
    }

    fun openHealthConnectSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        } else {
            context.packageManager.getLaunchIntentForPackage(AppConstants.HEALTH_CONNECT_PACKAGE)
                ?: Intent(Settings.ACTION_SETTINGS)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(fallback) }
        }
    }

    fun openPlayStoreForHealthConnect() {
        val uriString = "market://details?id=${AppConstants.HEALTH_CONNECT_PACKAGE}&url=healthconnect%3A%2F%2Fonboarding"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
            setPackage("com.android.vending")
            putExtra("overlay", true)
            putExtra("callerId", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openAppOrStore(AppConstants.HEALTH_CONNECT_PACKAGE)
        }
    }

    suspend fun loadSnapshot(range: TimeRange): SyncSnapshot {
        val client = getClientOrNull()
            ?: error("Health Connect is not available on this device.")
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val start = if (range == TimeRange.TODAY) {
            LocalDate.now(zone).atStartOfDay(zone).toInstant()
        } else {
            now.minus(Duration.ofDays(range.days))
        }
        val filter = TimeRangeFilter.between(start, now)

        val stepsRecords = readAll(client, StepsRecord::class, filter)
        val distanceRecords = readAll(client, DistanceRecord::class, filter)
        val caloriesRecords = readAll(client, ActiveCaloriesBurnedRecord::class, filter)
        val hrRecords = readAll(client, HeartRateRecord::class, filter)
        val sleepRecords = readAll(client, SleepSessionRecord::class, filter)
        val exerciseRecords = readAll(client, ExerciseSessionRecord::class, filter)
        val weightRecords = readAll(client, WeightRecord::class, filter)
        val spo2Records = readAll(client, OxygenSaturationRecord::class, filter)
        val hydrationRecords = readAll(client, HydrationRecord::class, filter)

        val aggregate = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(
                        StepsRecord.COUNT_TOTAL,
                        DistanceRecord.DISTANCE_TOTAL,
                        ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
                    ),
                    timeRangeFilter = filter
                )
            )
        }.getOrNull()

        val totalStepsDeduplicated = aggregate?.get(StepsRecord.COUNT_TOTAL)
            ?: stepsRecords.sumOf { it.count }
        val totalDistanceMeters = aggregate?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters
            ?: distanceRecords.sumOf { it.distance.inMeters }
        val totalActiveCalories = aggregate?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories
            ?: caloriesRecords.sumOf { it.energy.inKilocalories }

        val sourceBuckets = linkedMapOf<String, MutableSourceBucket>()
        fun bucket(pkg: String): MutableSourceBucket =
            sourceBuckets.getOrPut(pkg) { MutableSourceBucket(pkg, displayNameForPackage(pkg)) }

        stepsRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.steps += it.count
            b.bumpLatest(it.endTime)
        }
        distanceRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.distanceMeters += it.distance.inMeters
            b.bumpLatest(it.endTime)
        }
        caloriesRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.caloriesKcal += it.energy.inKilocalories
            b.bumpLatest(it.endTime)
        }
        hrRecords.forEach { rec ->
            val b = bucket(rec.metadata.dataOrigin.packageName)
            rec.samples.forEach { sample ->
                b.hrSum += sample.beatsPerMinute
                b.hrCount += 1
            }
            b.bumpLatest(rec.endTime)
        }
        sleepRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.sleepMinutes += Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0L)
            b.bumpLatest(it.endTime)
        }
        exerciseRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.exerciseCount += 1
            b.bumpLatest(it.endTime)
        }
        weightRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            if (b.latestWeightTime == null || it.time.isAfter(b.latestWeightTime)) {
                b.latestWeightTime = it.time
                b.latestWeightKg = it.weight.inKilograms
            }
            b.bumpLatest(it.time)
        }
        spo2Records.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            if (b.latestSpo2Time == null || it.time.isAfter(b.latestSpo2Time)) {
                b.latestSpo2Time = it.time
                b.latestSpo2Pct = it.percentage.value
            }
            b.bumpLatest(it.time)
        }
        hydrationRecords.forEach {
            val b = bucket(it.metadata.dataOrigin.packageName)
            b.hydrationMl += it.volume.inMilliliters
            b.bumpLatest(it.endTime)
        }

        val sources = sourceBuckets.values
            .map { it.toImmutable() }
            .sortedByDescending { it.steps + it.exerciseCount * 1000L + it.sleepMinutes }

        val allHrSamples = hrRecords.flatMap { it.samples }.map { it.beatsPerMinute }
        val totalSleepMinutes = sleepRecords
            .sumOf { Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0L) }
        val totalStepsRawSum = stepsRecords.sumOf { it.count }

        val warnings = buildList {
            if (totalStepsDeduplicated > 0 && totalStepsRawSum > totalStepsDeduplicated) {
                val overlapPct = (
                    ((totalStepsRawSum - totalStepsDeduplicated).toDouble() / totalStepsDeduplicated) * 100.0
                    ).roundToInt()
                if (overlapPct >= AppConstants.STEP_OVERLAP_THRESHOLD_PCT && sources.count { it.steps > 0 } >= 2) {
                    add(
                        DuplicateWarning(
                            metric = "Steps",
                            message = "Multiple apps wrote overlapping step counts (raw sum $totalStepsRawSum vs. deduplicated $totalStepsDeduplicated). Health Connect merges them, but check Google Fit's \"Track your activities\" toggle to prevent double counting.",
                            overlapPercent = overlapPct
                        )
                    )
                }
            }
        }

        // Check 7-day & 30-day activity across ALL Health Connect sources (curated + auto-detected!)
        val last7Start = now.minus(Duration.ofDays(7))
        val last30Start = now.minus(Duration.ofDays(30))
        val latestByPackage7 = mutableMapOf<String, Instant>()
        val latestByPackage30 = mutableMapOf<String, Instant>()
        collectLatestByPackage(client, TimeRangeFilter.between(last30Start, now), latestByPackage30)
        latestByPackage30.forEach { (pkg, instant) ->
            if (!instant.isBefore(last7Start)) {
                latestByPackage7[pkg] = instant
            }
        }
        val samsungLastSeen = latestByPackage7[AppConstants.SAMSUNG_HEALTH_PACKAGE]
        val fitLastSeen = latestByPackage7[AppConstants.GOOGLE_FIT_PACKAGE]
        val installedCatalog = getInstalledCatalogPackages()

        val allRelevantPackages = linkedSetOf<String>()
        allRelevantPackages.addAll(installedCatalog)
        allRelevantPackages.addAll(latestByPackage30.keys.filter { it != context.packageName })

        val detectedApps = allRelevantPackages.map { pkg ->
            val spec = HealthAppsCatalog.findByPackage(pkg)
            val isSystem = HealthAppsCatalog.isAnonymizedSystemOrigin(pkg)
            val latest = latestByPackage30[pkg]
            ConnectedAppStatus(
                packageName = pkg,
                displayName = spec?.displayName ?: displayNameForPackage(pkg),
                shortName = spec?.shortName ?: shortDisplayName(pkg),
                brandColorHex = spec?.brandColorHex ?: if (isSystem) 0xFF0D9488L else 0xFF0F766EL,
                installed = pkg in installedCatalog || (!isSystem && isAppInstalled(pkg)),
                activeLast7Days = pkg in latestByPackage7,
                activeLast30Days = latest != null,
                latestRecordTime = latest,
                category = spec?.category,
                support = spec?.support,
                syncHint = spec?.syncHint,
                isSystemSensor = isSystem
            )
        }.sortedWith(
            compareByDescending<ConnectedAppStatus> { it.activeLast7Days }
                .thenByDescending { it.category == com.healthbridge.sync.model.HealthAppCategory.CORE }
                .thenByDescending { it.installed }
                .thenBy { it.displayName.lowercase() }
        )

        return SyncSnapshot(
            range = range,
            totalStepsDeduplicated = totalStepsDeduplicated,
            totalStepsRawSum = totalStepsRawSum,
            totalDistanceMeters = totalDistanceMeters,
            totalActiveCaloriesKcal = totalActiveCalories,
            totalSleepMinutes = totalSleepMinutes,
            totalExercises = exerciseRecords.size,
            avgHeartRateBpm = allHrSamples.takeIf { it.isNotEmpty() }?.average(),
            minHeartRateBpm = allHrSamples.minOrNull(),
            maxHeartRateBpm = allHrSamples.maxOrNull(),
            latestWeightKg = weightRecords.maxByOrNull { it.time }?.weight?.inKilograms,
            latestSpo2Pct = spo2Records.maxByOrNull { it.time }?.percentage?.value,
            totalHydrationMl = hydrationRecords.sumOf { it.volume.inMilliliters },
            sources = sources,
            samsungActiveLast7Days = samsungLastSeen != null,
            googleFitActiveLast7Days = fitLastSeen != null,
            samsungLastSeen = samsungLastSeen,
            googleFitLastSeen = fitLastSeen,
            warnings = warnings,
            detectedApps = detectedApps,
            checkedAt = now
        )
    }

    suspend fun importParsedExport(
        parsed: ParsedExportData,
        enabledCategories: Set<MetricCategory>,
        skipExistingOverlap: Boolean,
        onProgress: (Float, String) -> Unit
    ): ImportResult {
        val client = getClientOrNull()
            ?: error("Health Connect is not available on this device.")

        var filtered = parsed
        var skippedExisting = 0

        if (skipExistingOverlap && parsed.steps.isNotEmpty() && MetricCategory.STEPS in enabledCategories) {
            onProgress(0.05f, "Checking existing Samsung Health / Google Fit days...")
            val range = parsed.dateRangeEpochMs()
            if (range != null) {
                val existingStepDays = readExistingStepDays(
                    client,
                    Instant.ofEpochMilli(range.first).minus(Duration.ofDays(1)),
                    Instant.ofEpochMilli(range.second).plus(Duration.ofDays(1))
                )
                val keptSteps = parsed.steps.filter { day ->
                    val key = SamsungHealthParser.dayKey(day.startEpochMs, day.offsetSeconds)
                    if (key in existingStepDays) {
                        skippedExisting++
                        false
                    } else {
                        true
                    }
                }
                filtered = filtered.copy(steps = keptSteps)
            }
        }

        val records = SamsungHealthMapper.toRecords(filtered, enabledCategories)
        if (records.isEmpty()) {
            onProgress(1f, "Nothing new to import.")
            return ImportResult(
                insertedCount = 0,
                skippedExistingCount = skippedExisting,
                failedBatches = 0,
                details = listOf("All selected records were already present or empty.")
            )
        }

        val batches = records.chunked(AppConstants.MAX_BATCH_SIZE)
        var inserted = 0
        var failedBatches = 0
        val details = mutableListOf<String>()

        batches.forEachIndexed { index, batch ->
            val progress = 0.1f + (index.toFloat() / batches.size.coerceAtLeast(1)) * 0.9f
            onProgress(progress, "Writing batch ${index + 1} of ${batches.size} (${batch.size} records)...")
            runCatching {
                client.insertRecords(batch)
                inserted += batch.size
            }.onFailure { err ->
                failedBatches++
                val safeReason = when (err) {
                    is SecurityException -> "Health Connect permission required."
                    is IllegalArgumentException -> "One or more rows had invalid values."
                    else -> "Temporary write error. Try again."
                }
                details += "Batch ${index + 1} skipped: $safeReason"
            }
        }

        onProgress(1f, "Import complete")
        return ImportResult(
            insertedCount = inserted,
            skippedExistingCount = skippedExisting,
            failedBatches = failedBatches,
            details = details
        )
    }

    private suspend fun readExistingStepDays(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): Set<String> {
        val zone = ZoneId.systemDefault()
        val days = mutableSetOf<String>()
        runCatching {
            val records = readAll(client, StepsRecord::class, TimeRangeFilter.between(start, end))
            records.forEach { rec ->
                if (rec.metadata.dataOrigin.packageName != context.packageName) {
                    val date = rec.startTime.atZone(zone).toLocalDate().toString()
                    days += date
                }
            }
        }
        return days
    }

    private suspend fun collectLatestByPackage(
        client: HealthConnectClient,
        filter: TimeRangeFilter,
        out: MutableMap<String, Instant>
    ) {
        fun record(pkg: String, time: Instant) {
            val prev = out[pkg]
            if (prev == null || time.isAfter(prev)) out[pkg] = time
        }
        runCatching {
            readAll(client, StepsRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
        runCatching {
            readAll(client, DistanceRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
        runCatching {
            readAll(client, HeartRateRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
        runCatching {
            readAll(client, SleepSessionRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
        runCatching {
            readAll(client, ExerciseSessionRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
        runCatching {
            readAll(client, WeightRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.time)
            }
        }
        runCatching {
            readAll(client, OxygenSaturationRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.time)
            }
        }
        runCatching {
            readAll(client, HydrationRecord::class, filter).forEach {
                record(it.metadata.dataOrigin.packageName, it.endTime)
            }
        }
    }

    private suspend fun <T : Record> readAll(
        client: HealthConnectClient,
        type: KClass<T>,
        filter: TimeRangeFilter
    ): List<T> {
        val results = mutableListOf<T>()
        var pageToken: String? = null
        var safetyPages = 0
        do {
            val response = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = type,
                        timeRangeFilter = filter,
                        pageSize = 1000,
                        pageToken = pageToken
                    )
                )
            }.getOrNull() ?: break
            results += response.records
            pageToken = response.pageToken
            safetyPages++
        } while (!pageToken.isNullOrEmpty() && safetyPages < 15)
        return results
    }

    private fun displayNameForPackage(packageName: String): String {
        HealthAppsCatalog.findByPackage(packageName)?.let { return it.displayName }
        return when (packageName) {
            context.packageName -> "HealthBridge (Imported)"
            "com.google.android.apps.healthdata" -> "Health Connect"
            else -> {
                if (HealthAppsCatalog.isAnonymizedSystemOrigin(packageName)) {
                    "${Build.MODEL} (Phone)"
                } else {
                    runCatching {
                        val info = context.packageManager.getApplicationInfo(packageName, 0)
                        context.packageManager.getApplicationLabel(info).toString()
                    }.getOrElse {
                        packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                    }
                }
            }
        }
    }

    private fun shortDisplayName(packageName: String): String {
        HealthAppsCatalog.findByPackage(packageName)?.let { return it.shortName }
        if (HealthAppsCatalog.isAnonymizedSystemOrigin(packageName)) return "Phone"
        return displayNameForPackage(packageName).take(10)
    }

    private class MutableSourceBucket(
        val packageName: String,
        val displayName: String
    ) {
        var steps: Long = 0L
        var distanceMeters: Double = 0.0
        var caloriesKcal: Double = 0.0
        var hrSum: Long = 0L
        var hrCount: Int = 0
        var sleepMinutes: Long = 0L
        var exerciseCount: Int = 0
        var latestWeightKg: Double? = null
        var latestWeightTime: Instant? = null
        var latestSpo2Pct: Double? = null
        var latestSpo2Time: Instant? = null
        var hydrationMl: Double = 0.0
        var latestRecordTime: Instant? = null

        fun bumpLatest(instant: Instant) {
            if (latestRecordTime == null || instant.isAfter(latestRecordTime)) {
                latestRecordTime = instant
            }
        }

        fun toImmutable() = SourceMetricBreakdown(
            packageName = packageName,
            displayName = displayName,
            steps = steps,
            distanceMeters = distanceMeters,
            activeCaloriesKcal = caloriesKcal,
            heartRateAvgBpm = if (hrCount > 0) hrSum.toDouble() / hrCount else null,
            heartRateSamples = hrCount,
            sleepMinutes = sleepMinutes,
            exerciseCount = exerciseCount,
            latestWeightKg = latestWeightKg,
            latestSpo2Pct = latestSpo2Pct,
            hydrationMl = hydrationMl,
            latestRecordTime = latestRecordTime
        )
    }
}
