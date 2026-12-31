package com.healthbridge.sync.data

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
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Volume
import com.healthbridge.sync.model.MetricCategory
import com.healthbridge.sync.model.ParsedExercise
import com.healthbridge.sync.model.ParsedExportData
import com.healthbridge.sync.model.ParsedHeartRate
import com.healthbridge.sync.model.ParsedHydration
import com.healthbridge.sync.model.ParsedSleepSession
import com.healthbridge.sync.model.ParsedSpo2
import com.healthbridge.sync.model.ParsedStepDay
import com.healthbridge.sync.model.ParsedWeight
import java.time.Instant
import java.time.ZoneOffset

/**
 * Converts parsed Samsung Health records into Health Connect 1.1.0 Record instances.
 * Uses deterministic clientRecordId values so re-importing the same export safely upserts
 * rather than creating duplicates.
 */
object SamsungHealthMapper {

    fun toRecords(
        parsed: ParsedExportData,
        enabledCategories: Set<MetricCategory>
    ): List<Record> = buildList {
        if (MetricCategory.STEPS in enabledCategories) {
            parsed.steps.forEach { day ->
                addAll(mapStepDay(day))
            }
        }
        if (MetricCategory.HEART_RATE in enabledCategories) {
            parsed.heartRates.forEach { hr ->
                add(mapHeartRate(hr))
            }
        }
        if (MetricCategory.SLEEP in enabledCategories) {
            parsed.sleepSessions.forEach { session ->
                add(mapSleep(session))
            }
        }
        if (MetricCategory.EXERCISE in enabledCategories) {
            parsed.exercises.forEach { exercise ->
                addAll(mapExercise(exercise))
            }
        }
        if (MetricCategory.WEIGHT in enabledCategories) {
            parsed.weights.forEach { wt ->
                add(mapWeight(wt))
            }
        }
        if (MetricCategory.SPO2 in enabledCategories) {
            parsed.spo2Readings.forEach { spo2 ->
                add(mapSpo2(spo2))
            }
        }
        if (MetricCategory.HYDRATION in enabledCategories) {
            parsed.hydrationLogs.forEach { log ->
                add(mapHydration(log))
            }
        }
    }

    private fun mapStepDay(day: ParsedStepDay): List<Record> {
        val (start, end) = safeRange(day.startEpochMs, day.endEpochMs)
        val offset = safeOffset(day.offsetSeconds)
        return buildList {
            if (day.count in 1L..1_000_000L) {
                add(
                    StepsRecord(
                        count = day.count,
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(
                            clientRecordId = "hb_steps_${day.id}",
                            clientRecordVersion = 1L
                        )
                    )
                )
            }
            if (day.distanceMeters in 1.0..1_000_000.0) {
                add(
                    DistanceRecord(
                        distance = Length.meters(day.distanceMeters),
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(
                            clientRecordId = "hb_dist_${day.id}",
                            clientRecordVersion = 1L
                        )
                    )
                )
            }
            if (day.caloriesKcal in 1.0..100_000.0) {
                add(
                    ActiveCaloriesBurnedRecord(
                        energy = Energy.kilocalories(day.caloriesKcal),
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(
                            clientRecordId = "hb_cal_${day.id}",
                            clientRecordVersion = 1L
                        )
                    )
                )
            }
        }
    }

    private fun mapHeartRate(hr: ParsedHeartRate): HeartRateRecord {
        val (start, end) = safeRange(hr.startEpochMs, hr.endEpochMs)
        val offset = safeOffset(hr.offsetSeconds)
        val sampleBpm = hr.bpm.coerceIn(20L, 280L)
        return HeartRateRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            samples = listOf(HeartRateRecord.Sample(time = start, beatsPerMinute = sampleBpm)),
            metadata = Metadata.manualEntry(
                clientRecordId = "hb_hr_${hr.id}",
                clientRecordVersion = 1L
            )
        )
    }

    private fun mapSleep(session: ParsedSleepSession): SleepSessionRecord {
        val (start, end) = safeRange(session.startEpochMs, session.endEpochMs)
        val offset = safeOffset(session.offsetSeconds)
        val validStages = session.stages.mapNotNull { stage ->
            val st = Instant.ofEpochMilli(stage.startEpochMs).coerceAtLeast(start)
            val en = Instant.ofEpochMilli(stage.endEpochMs).coerceAtMost(end)
            if (!en.isAfter(st)) return@mapNotNull null
            SleepSessionRecord.Stage(
                startTime = st,
                endTime = en,
                stage = mapSleepStageCode(stage.stageCode)
            )
        }.sortedBy { it.startTime }

        return SleepSessionRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            title = "Sleep (Samsung Health Export)",
            stages = validStages,
            metadata = Metadata.manualEntry(
                clientRecordId = "hb_sleep_${session.id}",
                clientRecordVersion = 1L
            )
        )
    }

    private fun mapExercise(ex: ParsedExercise): List<Record> {
        val (start, end) = safeRange(ex.startEpochMs, ex.endEpochMs)
        val offset = safeOffset(ex.offsetSeconds)
        val mappedType = mapSamsungExerciseType(ex.samsungExerciseType)
        return buildList {
            add(
                ExerciseSessionRecord(
                    startTime = start,
                    startZoneOffset = offset,
                    endTime = end,
                    endZoneOffset = offset,
                    exerciseType = mappedType,
                    title = ex.comment ?: exerciseLabel(mappedType),
                    notes = "Imported from Samsung Health export (type ${ex.samsungExerciseType})",
                    metadata = Metadata.manualEntry(
                        clientRecordId = "hb_ex_${ex.id}",
                        clientRecordVersion = 1L
                    )
                )
            )
            if (ex.distanceMeters in 1.0..500_000.0) {
                add(
                    DistanceRecord(
                        distance = Length.meters(ex.distanceMeters),
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(
                            clientRecordId = "hb_ex_dist_${ex.id}",
                            clientRecordVersion = 1L
                        )
                    )
                )
            }
            if (ex.caloriesKcal in 1.0..50_000.0) {
                add(
                    ActiveCaloriesBurnedRecord(
                        energy = Energy.kilocalories(ex.caloriesKcal),
                        startTime = start,
                        startZoneOffset = offset,
                        endTime = end,
                        endZoneOffset = offset,
                        metadata = Metadata.manualEntry(
                            clientRecordId = "hb_ex_cal_${ex.id}",
                            clientRecordVersion = 1L
                        )
                    )
                )
            }
        }
    }

    private fun mapWeight(wt: ParsedWeight): WeightRecord = WeightRecord(
        time = Instant.ofEpochMilli(wt.timeEpochMs),
        zoneOffset = safeOffset(wt.offsetSeconds),
        weight = Mass.kilograms(wt.weightKg.coerceIn(1.0, 500.0)),
        metadata = Metadata.manualEntry(
            clientRecordId = "hb_wt_${wt.id}",
            clientRecordVersion = 1L
        )
    )

    private fun mapSpo2(spo2: ParsedSpo2): OxygenSaturationRecord = OxygenSaturationRecord(
        time = Instant.ofEpochMilli(spo2.timeEpochMs),
        zoneOffset = safeOffset(spo2.offsetSeconds),
        percentage = Percentage(spo2.percentage.coerceIn(50.0, 100.0)),
        metadata = Metadata.manualEntry(
            clientRecordId = "hb_spo2_${spo2.id}",
            clientRecordVersion = 1L
        )
    )

    private fun mapHydration(log: ParsedHydration): HydrationRecord {
        val (start, end) = safeRange(log.startEpochMs, log.endEpochMs)
        val offset = safeOffset(log.offsetSeconds)
        return HydrationRecord(
            startTime = start,
            startZoneOffset = offset,
            endTime = end,
            endZoneOffset = offset,
            volume = Volume.milliliters(log.volumeMl.coerceIn(1.0, 20_000.0)),
            metadata = Metadata.manualEntry(
                clientRecordId = "hb_h2o_${log.id}",
                clientRecordVersion = 1L
            )
        )
    }

    fun mapSleepStageCode(code: Int): Int = when (code) {
        SamsungHealthParser.SAMSUNG_STAGE_AWAKE -> SleepSessionRecord.STAGE_TYPE_AWAKE
        SamsungHealthParser.SAMSUNG_STAGE_LIGHT -> SleepSessionRecord.STAGE_TYPE_LIGHT
        SamsungHealthParser.SAMSUNG_STAGE_DEEP -> SleepSessionRecord.STAGE_TYPE_DEEP
        SamsungHealthParser.SAMSUNG_STAGE_REM -> SleepSessionRecord.STAGE_TYPE_REM
        else -> SleepSessionRecord.STAGE_TYPE_UNKNOWN
    }

    fun mapSamsungExerciseType(samsungCode: Int): Int = when (samsungCode) {
        1001 -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        1002 -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        11007 -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        14001 -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        13001 -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        10001 -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
        10002 -> ExerciseSessionRecord.EXERCISE_TYPE_PILATES
        10004 -> ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
        10005 -> ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING
        10006 -> ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING
        15001 -> ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL
        15003 -> ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE
        15004 -> ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING
        15006 -> ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
        4001 -> ExerciseSessionRecord.EXERCISE_TYPE_DANCING
        5001 -> ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON
        5005 -> ExerciseSessionRecord.EXERCISE_TYPE_TENNIS
        6001 -> ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL
        6002 -> ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_SOCCER
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }

    private fun exerciseLabel(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength Training"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> "Stair Climbing"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dancing"
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> "Badminton"
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Tennis"
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "Basketball"
        ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_SOCCER -> "Soccer"
        else -> "Workout"
    }

    private fun safeRange(startMs: Long, endMs: Long): Pair<Instant, Instant> {
        val start = Instant.ofEpochMilli(startMs)
        val end = if (endMs > startMs) Instant.ofEpochMilli(endMs) else start.plusSeconds(1)
        return start to end
    }

    private fun safeOffset(offsetSeconds: Int): ZoneOffset =
        ZoneOffset.ofTotalSeconds(offsetSeconds.coerceIn(-64800, 64800))
}
