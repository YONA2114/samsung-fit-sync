package com.healthbridge.sync

import com.healthbridge.sync.data.SamsungHealthParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SamsungHealthParserTest {

    @Test
    fun parsesMetadataRowTrailingCommasAndNamespacedHeaders() {
        val csv = """
            com.samsung.shealth.tracker.pedometer_day_summary,12,0,2026-10-14 00:00:00.000,
            day_time,step_count,distance,calorie,time_offset,datauuid,
            1760400000000,8421,6234.5,312.4,UTC+0530,uuid-day-1,
            1760486400000,0,0,0,UTC+0530,uuid-day-zero,
            1760572800000,10150,7502.1,388.0,+0530,uuid-day-2,
        """.trimIndent()

        val result = SamsungHealthParser.parseSingleCsv(
            "com.samsung.shealth.tracker.pedometer_day_summary.20261015.csv",
            csv
        )

        assertEquals(2, result.steps.size)
        assertEquals(1, result.skippedRows)
        assertEquals(8421L, result.steps[0].count)
        assertEquals(6234.5, result.steps[0].distanceMeters, 0.01)
        assertEquals(19800, result.steps[0].offsetSeconds)
        assertEquals("uuid-day-1", result.steps[0].id)
        assertEquals(10150L, result.steps[1].count)
    }

    @Test
    fun prefersPedometerSummaryOverStepDailyTrendToPreventDoubleCount() {
        val pedometerCsv = """
            com.samsung.shealth.tracker.pedometer_day_summary,1
            day_time,step_count,distance,calorie,time_offset,datauuid
            1760400000000,9000,6700.0,320.0,UTC+0000,ped-1
        """.trimIndent()

        val trendCsv = """
            com.samsung.shealth.step_daily_trend,1
            day_time,count,distance,calorie,time_offset,datauuid
            1760400000000,9000,6700.0,320.0,UTC+0000,trend-1
        """.trimIndent()

        val zipBytes = createZip(
            mapOf(
                "export/com.samsung.shealth.step_daily_trend.csv" to trendCsv,
                "export/com.samsung.shealth.tracker.pedometer_day_summary.csv" to pedometerCsv
            )
        )

        val parsed = SamsungHealthParser.parseZip(ByteArrayInputStream(zipBytes), "samsung_export.zip")
        assertEquals(1, parsed.steps.size)
        assertEquals("ped-1", parsed.steps[0].id)
        assertTrue(parsed.notes.any { it.contains("preferring pedometer_day_summary") })
    }

    @Test
    fun joinsSleepStagesOntoParentSleepSession() {
        val sleepCsv = """
            com.samsung.shealth.sleep,1
            start_time,end_time,time_offset,datauuid
            2026-10-14 23:00:00.000,2026-10-15 07:00:00.000,UTC+0000,sleep-abc
        """.trimIndent()

        val stageCsv = """
            com.samsung.health.sleep_stage,1
            sleep_id,stage,start_time,end_time,time_offset
            sleep-abc,40002,2026-10-14 23:00:00.000,2026-10-15 01:00:00.000,UTC+0000
            sleep-abc,40003,2026-10-15 01:00:00.000,2026-10-15 02:30:00.000,UTC+0000
            sleep-abc,40004,2026-10-15 02:30:00.000,2026-10-15 03:30:00.000,UTC+0000
        """.trimIndent()

        val parsed = SamsungHealthParser.parseCsvMap(
            mapOf(
                "com.samsung.shealth.sleep.csv" to sleepCsv,
                "com.samsung.health.sleep_stage.csv" to stageCsv
            ),
            "sleep_test"
        )

        assertEquals(1, parsed.sleepSessions.size)
        assertEquals(3, parsed.sleepSessions[0].stages.size)
        assertEquals(SamsungHealthParser.SAMSUNG_STAGE_LIGHT, parsed.sleepSessions[0].stages[0].stageCode)
        assertEquals(SamsungHealthParser.SAMSUNG_STAGE_DEEP, parsed.sleepSessions[0].stages[1].stageCode)
        assertEquals(SamsungHealthParser.SAMSUNG_STAGE_REM, parsed.sleepSessions[0].stages[2].stageCode)
    }

    @Test
    fun parsesHeartRateExerciseWeightSpo2AndHydration() {
        val hrCsv = """
            com.samsung.shealth.tracker.heart_rate,1
            start_time,end_time,heart_rate,min,max,time_offset,datauuid
            2026-10-14 08:00:00.000,2026-10-14 08:01:00.000,72,68,78,UTC+0000,hr-1
            2026-10-14 08:02:00.000,2026-10-14 08:03:00.000,999,0,0,UTC+0000,hr-bad
        """.trimIndent()

        val exerciseCsv = """
            com.samsung.shealth.exercise,1
            start_time,end_time,duration,exercise_type,distance,calorie,comment,time_offset,datauuid
            2026-10-14 06:30:00.000,,1800000,1002,5000.0,340.5,"Morning, park run",UTC+0000,ex-1
        """.trimIndent()

        val weightCsv = """
            com.samsung.health.weight,1
            start_time,com.samsung.health.weight.weight,time_offset,datauuid
            2026-10-14 07:00:00.000,71.4,UTC+0000,wt-1
        """.trimIndent()

        val spo2Csv = """
            com.samsung.health.oxygen_saturation,1
            start_time,spo2,time_offset,datauuid
            2026-10-14 07:05:00.000,98,UTC+0000,sp-1
        """.trimIndent()

        val waterCsv = """
            com.samsung.health.water_intake,1
            start_time,amount,time_offset,datauuid
            2026-10-14 09:00:00.000,500,UTC+0000,w-1
        """.trimIndent()

        val parsed = SamsungHealthParser.parseCsvMap(
            mapOf(
                "com.samsung.shealth.tracker.heart_rate.csv" to hrCsv,
                "com.samsung.shealth.exercise.csv" to exerciseCsv,
                "com.samsung.health.weight.csv" to weightCsv,
                "com.samsung.health.oxygen_saturation.csv" to spo2Csv,
                "com.samsung.health.water_intake.csv" to waterCsv
            ),
            "multi_test"
        )

        assertEquals(1, parsed.heartRates.size)
        assertEquals(72L, parsed.heartRates[0].bpm)
        assertEquals(1, parsed.exercises.size)
        assertEquals(1002, parsed.exercises[0].samsungExerciseType)
        assertEquals("Morning, park run", parsed.exercises[0].comment)
        assertEquals(1_800_000L, parsed.exercises[0].endEpochMs - parsed.exercises[0].startEpochMs)
        assertEquals(1, parsed.weights.size)
        assertEquals(71.4, parsed.weights[0].weightKg, 0.01)
        assertEquals(1, parsed.spo2Readings.size)
        assertEquals(98.0, parsed.spo2Readings[0].percentage, 0.01)
        assertEquals(1, parsed.hydrationLogs.size)
        assertEquals(500.0, parsed.hydrationLogs[0].volumeMl, 0.01)
        assertEquals(1, parsed.skippedRows)
    }

    @Test
    fun parsesTimeOffsetsAndDeterministicIds() {
        assertEquals(19800, SamsungHealthParser.parseTimeOffsetSeconds("UTC+0530"))
        assertEquals(-18000, SamsungHealthParser.parseTimeOffsetSeconds("-05:00"))
        assertEquals(0, SamsungHealthParser.parseTimeOffsetSeconds("UTC+0000"))

        val idA = SamsungHealthParser.deterministicId("seed-1")
        val idB = SamsungHealthParser.deterministicId("seed-1")
        val idC = SamsungHealthParser.deterministicId("seed-2")
        assertEquals(idA, idB)
        assertNotEquals(idA, idC)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZipWithTooManyEntries() {
        val entries = (1..505).associate { "file_$it.txt" to "x" }
        val zipBytes = createZip(entries)
        SamsungHealthParser.parseZip(ByteArrayInputStream(zipBytes), "too_many.zip")
    }

    private fun createZip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
