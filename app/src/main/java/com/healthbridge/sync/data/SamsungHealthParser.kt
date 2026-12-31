package com.healthbridge.sync.data

import com.healthbridge.sync.model.ParsedExercise
import com.healthbridge.sync.model.ParsedExportData
import com.healthbridge.sync.model.ParsedHeartRate
import com.healthbridge.sync.model.ParsedHydration
import com.healthbridge.sync.model.ParsedSleepSession
import com.healthbridge.sync.model.ParsedSleepStage
import com.healthbridge.sync.model.ParsedSpo2
import com.healthbridge.sync.model.ParsedStepDay
import com.healthbridge.sync.model.ParsedWeight
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin parser for real Samsung Health "Download personal data" ZIP archives and CSV files.
 * Handles Samsung Health's CSV quirks:
 *  - Line 1 metadata row (table name / version)
 *  - Line 2 namespaced column headers
 *  - Trailing commas and quoted fields
 *  - UTC+HHMM / +HHMM time offsets and epoch ms or formatted UTC datetime strings
 *  - Joining sleep_stage rows onto sleep sessions by sleep_id
 */
object SamsungHealthParser {

    private val DATE_TIME_FORMATS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    )

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    // Samsung Health sleep_stage numeric codes
    const val SAMSUNG_STAGE_AWAKE = 40001
    const val SAMSUNG_STAGE_LIGHT = 40002
    const val SAMSUNG_STAGE_DEEP = 40003
    const val SAMSUNG_STAGE_REM = 40004

    private const val MAX_ZIP_ENTRIES = 500
    private const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L // 50 MB per CSV entry
    private const val MAX_TOTAL_BYTES = 150L * 1024L * 1024L // 150 MB total uncompressed

    fun parseZip(inputStream: InputStream, sourceLabel: String): ParsedExportData {
        val csvEntries = linkedMapOf<String, String>()
        var entryCount = 0
        var totalBytesRead = 0L
        ZipInputStream(inputStream).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "Archive contains too many files (limit: $MAX_ZIP_ENTRIES)." }
                val name = entry.name
                if (!entry.isDirectory && name.endsWith(".csv", ignoreCase = true) && isSupportedFile(name)) {
                    val safeName = name.substringAfterLast('/').substringAfterLast('\\')
                    val text = readBoundedUtf8(zip, MAX_ENTRY_BYTES, MAX_TOTAL_BYTES - totalBytesRead)
                    totalBytesRead += text.toByteArray(StandardCharsets.UTF_8).size
                    csvEntries[safeName] = text
                }
                zip.closeEntry()
            }
        }
        return parseCsvMap(csvEntries, sourceLabel)
    }

    private fun readBoundedUtf8(input: InputStream, entryLimit: Long, remainingTotalLimit: Long): String {
        val effectiveLimit = minOf(entryLimit, remainingTotalLimit).coerceAtLeast(0L)
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            require(total <= effectiveLimit) { "Export file is too large to process safely." }
            out.write(buffer, 0, read)
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    fun parseSingleCsv(fileName: String, content: String): ParsedExportData =
        parseCsvMap(mapOf(fileName.substringAfterLast('/') to content), fileName.substringAfterLast('/'))

    fun parseCsvMap(files: Map<String, String>, sourceLabel: String): ParsedExportData {
        val stepsByDay = linkedMapOf<String, ParsedStepDay>()
        val heartRates = mutableListOf<ParsedHeartRate>()
        val rawSleepSessions = mutableListOf<ParsedSleepSession>()
        val sleepStagesBySleepId = mutableMapOf<String, MutableList<ParsedSleepStage>>()
        val exercises = mutableListOf<ParsedExercise>()
        val weights = mutableListOf<ParsedWeight>()
        val spo2List = mutableListOf<ParsedSpo2>()
        val hydrations = mutableListOf<ParsedHydration>()
        val matchedFiles = mutableListOf<String>()
        val notes = mutableListOf<String>()
        var skippedRows = 0

        // Sort so pedometer_day_summary is processed before step_daily_trend if both exist
        val sortedEntries = files.entries.sortedBy { (name, _) ->
            when {
                name.contains("pedometer_day_summary", ignoreCase = true) -> 0
                name.contains("step_daily_trend", ignoreCase = true) -> 1
                name.contains("sleep_stage", ignoreCase = true) -> 3
                name.contains("sleep", ignoreCase = true) -> 2
                else -> 4
            }
        }

        val hasPedometerSummary = files.keys.any {
            it.contains("pedometer_day_summary", ignoreCase = true)
        }
        val hasStepDailyTrend = files.keys.any {
            it.contains("step_daily_trend", ignoreCase = true)
        }
        if (hasPedometerSummary && hasStepDailyTrend) {
            notes += "Both pedometer_day_summary and step_daily_trend found; preferring pedometer_day_summary to avoid duplicate daily steps."
        }

        for ((fileName, rawContent) in sortedEntries) {
            val lower = fileName.lowercase()
            val table = readSamsungCsv(rawContent) ?: continue

            when {
                lower.contains("pedometer_day_summary") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseStepSummaryRows(table, "pedometer_day_summary")
                    parsed.forEach { stepsByDay[dayKey(it.startEpochMs, it.offsetSeconds)] = it }
                    skippedRows += skipped
                }

                lower.contains("step_daily_trend") -> {
                    if (hasPedometerSummary) continue
                    matchedFiles += fileName
                    val (parsed, skipped) = parseStepSummaryRows(table, "step_daily_trend")
                    parsed.forEach { stepsByDay.putIfAbsent(dayKey(it.startEpochMs, it.offsetSeconds), it) }
                    skippedRows += skipped
                }

                lower.contains("heart_rate") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseHeartRateRows(table)
                    heartRates += parsed
                    skippedRows += skipped
                }

                lower.contains("sleep_stage") -> {
                    matchedFiles += fileName
                    val (stagesMap, skipped) = parseSleepStageRows(table)
                    stagesMap.forEach { (sleepId, stages) ->
                        sleepStagesBySleepId.getOrPut(sleepId) { mutableListOf() }.addAll(stages)
                    }
                    skippedRows += skipped
                }

                lower.contains(".sleep.") || lower.endsWith("sleep.csv") ||
                    (lower.contains("sleep") && !lower.contains("sleep_stage") && !lower.contains("snore") && !lower.contains("combined")) -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseSleepSessionRows(table)
                    rawSleepSessions += parsed
                    skippedRows += skipped
                }

                lower.contains("exercise") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseExerciseRows(table)
                    exercises += parsed
                    skippedRows += skipped
                }

                lower.contains("weight") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseWeightRows(table)
                    weights += parsed
                    skippedRows += skipped
                }

                lower.contains("oxygen_saturation") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseSpo2Rows(table)
                    spo2List += parsed
                    skippedRows += skipped
                }

                lower.contains("water_intake") -> {
                    matchedFiles += fileName
                    val (parsed, skipped) = parseHydrationRows(table)
                    hydrations += parsed
                    skippedRows += skipped
                }
            }
        }

        // Attach parsed sleep stages to their parent sleep sessions
        val mergedSleep = rawSleepSessions.map { session ->
            val attached = sleepStagesBySleepId[session.id]
                .orEmpty()
                .filter { it.endEpochMs > it.startEpochMs }
                .sortedBy { it.startEpochMs }
            session.copy(stages = attached)
        }.distinctBy { it.id }

        if (matchedFiles.isEmpty()) {
            notes += "No supported Samsung Health CSV tables were found in this file."
        }

        return ParsedExportData(
            sourceLabel = sourceLabel,
            steps = stepsByDay.values.sortedBy { it.startEpochMs },
            heartRates = heartRates.distinctBy { it.id }.sortedBy { it.startEpochMs },
            sleepSessions = mergedSleep.sortedBy { it.startEpochMs },
            exercises = exercises.distinctBy { it.id }.sortedBy { it.startEpochMs },
            weights = weights.distinctBy { it.id }.sortedBy { it.timeEpochMs },
            spo2Readings = spo2List.distinctBy { it.id }.sortedBy { it.timeEpochMs },
            hydrationLogs = hydrations.distinctBy { it.id }.sortedBy { it.startEpochMs },
            matchedFiles = matchedFiles,
            skippedRows = skippedRows,
            notes = notes
        )
    }

    internal data class CsvTable(
        val headers: List<String>,
        val rows: List<Map<String, String>>
    )

    internal fun readSamsungCsv(rawContent: String): CsvTable? {
        val cleaned = rawContent.removePrefix("\uFEFF")
        val lines = cleaned.lineSequence()
            .filter { it.isNotBlank() }
            .toList()
        if (lines.size < 2) return null

        // Samsung Health exports start with a metadata row (e.g. "com.samsung.shealth...,123,...")
        val firstFields = splitCsvLine(lines[0])
        val secondFields = splitCsvLine(lines[1])
        val hasMetadataRow = firstFields.firstOrNull()?.startsWith("com.samsung.", ignoreCase = true) == true &&
            (secondFields.any { isKnownHeader(it) } || lines.size >= 3)

        val headerIndex = if (hasMetadataRow) 1 else 0
        if (headerIndex >= lines.size) return null

        val rawHeaders = splitCsvLine(lines[headerIndex])
            .map { normalizeHeader(it) }
        // Trim trailing blank header introduced by Samsung's trailing comma
        val headerCount = rawHeaders.indexOfLast { it.isNotBlank() } + 1
        if (headerCount <= 0) return null
        val headers = rawHeaders.take(headerCount)

        val rows = buildList {
            for (i in (headerIndex + 1) until lines.size) {
                val fields = splitCsvLine(lines[i])
                if (fields.all { it.isBlank() }) continue
                val map = LinkedHashMap<String, String>(headerCount)
                for (c in 0 until headerCount) {
                    val key = headers[c]
                    if (key.isNotBlank()) {
                        map[key] = fields.getOrElse(c) { "" }.trim()
                    }
                }
                add(map)
            }
        }
        return CsvTable(headers = headers, rows = rows)
    }

    private fun parseStepSummaryRows(table: CsvTable, prefix: String): Pair<List<ParsedStepDay>, Int> {
        val out = mutableListOf<ParsedStepDay>()
        var skipped = 0
        for (row in table.rows) {
            val count = row.doubleAny("step_count", "count")?.toLong()
            if (count == null || count <= 0L) {
                skipped++
                continue
            }
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(
                row.firstNonBlank("day_time", "start_time", "create_time"),
                offsetSec
            )
            if (startMs == null) {
                skipped++
                continue
            }
            val endMs = (startMs + DAY_MS - 1000L).coerceAtLeast(startMs + 1000L)
            val distance = row.doubleAny("distance", "distance_m") ?: 0.0
            val calories = row.doubleAny("calorie", "calorie_burned") ?: 0.0
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_${prefix}_${dayKey(startMs, offsetSec)}")

            out += ParsedStepDay(
                id = stableId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                offsetSeconds = offsetSec,
                count = count.coerceAtMost(1_000_000L),
                distanceMeters = distance.coerceAtLeast(0.0),
                caloriesKcal = calories.coerceAtLeast(0.0)
            )
        }
        return out to skipped
    }

    private fun parseHeartRateRows(table: CsvTable): Pair<List<ParsedHeartRate>, Int> {
        val out = mutableListOf<ParsedHeartRate>()
        var skipped = 0
        for (row in table.rows) {
            val bpm = row.doubleAny("heart_rate", "bpm")?.toLong()
            if (bpm == null || bpm !in 20L..280L) {
                skipped++
                continue
            }
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(row.firstNonBlank("start_time", "create_time"), offsetSec)
            if (startMs == null) {
                skipped++
                continue
            }
            val parsedEnd = parseTimestampMs(row["end_time"], offsetSec)
            val endMs = if (parsedEnd != null && parsedEnd > startMs) parsedEnd else startMs + 1000L
            val minBpm = row.doubleAny("min")?.toLong()?.takeIf { it in 20L..280L }
            val maxBpm = row.doubleAny("max")?.toLong()?.takeIf { it in 20L..280L }
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_hr_${startMs}_${endMs}_$bpm")

            out += ParsedHeartRate(
                id = stableId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                offsetSeconds = offsetSec,
                bpm = bpm,
                minBpm = minBpm,
                maxBpm = maxBpm
            )
        }
        return out to skipped
    }

    private fun parseSleepSessionRows(table: CsvTable): Pair<List<ParsedSleepSession>, Int> {
        val out = mutableListOf<ParsedSleepSession>()
        var skipped = 0
        for (row in table.rows) {
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(row["start_time"], offsetSec)
            val endMs = parseTimestampMs(row["end_time"], offsetSec)
            if (startMs == null || endMs == null || endMs <= startMs) {
                skipped++
                continue
            }
            val stableId = row.firstNonBlank("datauuid", "sleep_id")
                ?: deterministicId("hb_sleep_${startMs}_$endMs")
            out += ParsedSleepSession(
                id = stableId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                offsetSeconds = offsetSec,
                stages = emptyList()
            )
        }
        return out to skipped
    }

    private fun parseSleepStageRows(table: CsvTable): Pair<Map<String, List<ParsedSleepStage>>, Int> {
        val map = mutableMapOf<String, MutableList<ParsedSleepStage>>()
        var skipped = 0
        for (row in table.rows) {
            val sleepId = row.firstNonBlank("sleep_id")
            val stageCode = row["stage"]?.toDoubleOrNull()?.toInt()
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(row["start_time"], offsetSec)
            val endMs = parseTimestampMs(row["end_time"], offsetSec)
            if (sleepId.isNullOrBlank() || stageCode == null || startMs == null || endMs == null || endMs <= startMs) {
                skipped++
                continue
            }
            map.getOrPut(sleepId) { mutableListOf() }.add(
                ParsedSleepStage(startEpochMs = startMs, endEpochMs = endMs, stageCode = stageCode)
            )
        }
        return map to skipped
    }

    private fun parseExerciseRows(table: CsvTable): Pair<List<ParsedExercise>, Int> {
        val out = mutableListOf<ParsedExercise>()
        var skipped = 0
        for (row in table.rows) {
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(row["start_time"], offsetSec)
            val durationMs = row["duration"]?.toDoubleOrNull()?.toLong() ?: 0L
            val parsedEnd = parseTimestampMs(row["end_time"], offsetSec)
            if (startMs == null) {
                skipped++
                continue
            }
            val endMs = when {
                parsedEnd != null && parsedEnd > startMs -> parsedEnd
                durationMs > 0L -> startMs + durationMs
                else -> {
                    skipped++
                    continue
                }
            }
            val typeCode = row["exercise_type"]?.toDoubleOrNull()?.toInt() ?: 0
            val distance = row.doubleAny("distance", "distance_m") ?: 0.0
            val calories = row.doubleAny("calorie", "calorie_burned") ?: 0.0
            val comment = row.firstNonBlank("comment", "title", "custom_exercise_name")
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_ex_${startMs}_${endMs}_$typeCode")

            out += ParsedExercise(
                id = stableId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                offsetSeconds = offsetSec,
                samsungExerciseType = typeCode,
                distanceMeters = distance.coerceAtLeast(0.0),
                caloriesKcal = calories.coerceAtLeast(0.0),
                comment = comment
            )
        }
        return out to skipped
    }

    private fun parseWeightRows(table: CsvTable): Pair<List<ParsedWeight>, Int> {
        val out = mutableListOf<ParsedWeight>()
        var skipped = 0
        for (row in table.rows) {
            val kg = row.doubleAny("weight", "weight_kg")
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val timeMs = parseTimestampMs(row.firstNonBlank("start_time", "create_time"), offsetSec)
            if (kg == null || kg !in 1.0..500.0 || timeMs == null) {
                skipped++
                continue
            }
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_wt_${timeMs}_$kg")
            out += ParsedWeight(id = stableId, timeEpochMs = timeMs, offsetSeconds = offsetSec, weightKg = kg)
        }
        return out to skipped
    }

    private fun parseSpo2Rows(table: CsvTable): Pair<List<ParsedSpo2>, Int> {
        val out = mutableListOf<ParsedSpo2>()
        var skipped = 0
        for (row in table.rows) {
            val pct = row.doubleAny("spo2", "oxygen_saturation", "value")
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val timeMs = parseTimestampMs(row.firstNonBlank("start_time", "create_time"), offsetSec)
            if (pct == null || pct !in 50.0..100.0 || timeMs == null) {
                skipped++
                continue
            }
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_spo2_${timeMs}_$pct")
            out += ParsedSpo2(id = stableId, timeEpochMs = timeMs, offsetSeconds = offsetSec, percentage = pct)
        }
        return out to skipped
    }

    private fun parseHydrationRows(table: CsvTable): Pair<List<ParsedHydration>, Int> {
        val out = mutableListOf<ParsedHydration>()
        var skipped = 0
        for (row in table.rows) {
            val amount = row.doubleAny("amount", "volume")
            val offsetSec = parseTimeOffsetSeconds(row["time_offset"])
            val startMs = parseTimestampMs(row.firstNonBlank("start_time", "create_time"), offsetSec)
            if (amount == null || amount <= 0.0 || startMs == null) {
                skipped++
                continue
            }
            // Samsung exports water_intake amount in ml (if small <= 10 it may be liters in custom exports)
            val volumeMl = if (row.containsKey("amount_l")) amount * 1000.0 else amount
            val parsedEnd = parseTimestampMs(row["end_time"], offsetSec)
            val endMs = if (parsedEnd != null && parsedEnd > startMs) parsedEnd else startMs + 60_000L
            val stableId = row.firstNonBlank("datauuid")
                ?: deterministicId("hb_h2o_${startMs}_$volumeMl")
            out += ParsedHydration(
                id = stableId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                offsetSeconds = offsetSec,
                volumeMl = volumeMl.coerceAtMost(20_000.0)
            )
        }
        return out to skipped
    }

    /** RFC-4180 compliant CSV line splitter handling quoted commas and escaped double quotes. */
    internal fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    internal fun normalizeHeader(raw: String): String {
        val trimmed = raw.trim().lowercase()
        // Strip Samsung namespace prefix like "com.samsung.health.weight.weight" -> "weight"
        return when {
            trimmed.contains(" (m)") -> trimmed.replace(" (m)", "_m")
            trimmed.contains(".") -> trimmed.substringAfterLast('.')
            else -> trimmed
        }
    }

    internal fun parseTimeOffsetSeconds(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val cleaned = raw.trim().uppercase().removePrefix("UTC").removePrefix("GMT")
        if (cleaned.isEmpty() || cleaned == "Z") return 0
        val regex = Regex("""^([+-])(\d{2}):?(\d{2})$""")
        val match = regex.matchEntire(cleaned) ?: return 0
        val sign = if (match.groupValues[1] == "-") -1 else 1
        val hours = match.groupValues[2].toIntOrNull() ?: return 0
        val mins = match.groupValues[3].toIntOrNull() ?: return 0
        return sign * (hours * 3600 + mins * 60)
    }

    internal fun parseTimestampMs(raw: String?, offsetSeconds: Int): Long? {
        if (raw.isNullOrBlank()) return null
        val value = raw.trim()

        // Numeric epoch milliseconds (or seconds if 10 digits)
        value.toLongOrNull()?.let { numeric ->
            return when {
                numeric >= 1_000_000_000_000L -> numeric
                numeric >= 100_000_000L -> numeric * 1000L
                else -> null
            }
        }
        value.toDoubleOrNull()?.let { numericDouble ->
            val asLong = numericDouble.toLong()
            if (asLong >= 1_000_000_000_000L) return asLong
        }

        // ISO-8601 instant with offset/Z
        runCatching { return Instant.parse(value).toEpochMilli() }

        // Samsung Health UTC datetime strings (e.g. "2026-10-14 07:32:00.000")
        for (formatter in DATE_TIME_FORMATS) {
            runCatching {
                val ldt = LocalDateTime.parse(value, formatter)
                return ldt.toInstant(ZoneOffset.UTC).toEpochMilli()
            }
        }

        // Date-only fallback anchored at midnight in the row's local offset
        runCatching {
            val ld = LocalDate.parse(value, DATE_FORMAT)
            val zone = ZoneOffset.ofTotalSeconds(offsetSeconds.coerceIn(-64800, 64800))
            return ld.atStartOfDay().toInstant(zone).toEpochMilli()
        }

        return null
    }

    fun dayKey(epochMs: Long, offsetSeconds: Int): String {
        val zone = ZoneOffset.ofTotalSeconds(offsetSeconds.coerceIn(-64800, 64800))
        return Instant.ofEpochMilli(epochMs).atOffset(zone).toLocalDate().toString()
    }

    fun deterministicId(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(StandardCharsets.UTF_8))
        return "hb-" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun isSupportedFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("pedometer_day_summary") ||
            lower.contains("step_daily_trend") ||
            lower.contains("heart_rate") ||
            lower.contains("sleep") ||
            lower.contains("exercise") ||
            lower.contains("weight") ||
            lower.contains("oxygen_saturation") ||
            lower.contains("water_intake")
    }

    private fun isKnownHeader(raw: String): Boolean {
        val h = normalizeHeader(raw)
        return h in setOf(
            "start_time", "end_time", "day_time", "step_count", "heart_rate",
            "sleep_id", "stage", "exercise_type", "weight", "spo2", "amount", "datauuid"
        )
    }

    private fun Map<String, String>.firstNonBlank(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> this[key]?.takeIf { it.isNotBlank() } }

    private fun Map<String, String>.doubleAny(vararg keys: String): Double? =
        keys.firstNotNullOfOrNull { key -> this[key]?.takeIf { it.isNotBlank() }?.toDoubleOrNull() }

    private const val DAY_MS = 86_400_000L
}
