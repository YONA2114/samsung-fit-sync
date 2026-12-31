package com.healthbridge.sync.data

import com.healthbridge.sync.model.SyncSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object ExportManager {

    fun snapshotToCsv(snapshot: SyncSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("range,source_name,package_name,steps,distance_m,active_calories_kcal,avg_hr_bpm,sleep_minutes,exercises,latest_weight_kg,latest_spo2_pct,hydration_ml,latest_record_time")
        for (src in snapshot.sources) {
            sb.appendLine(
                listOf(
                    snapshot.range.label,
                    escapeCsv(src.displayName),
                    escapeCsv(src.packageName),
                    src.steps,
                    String.format(Locale.US, "%.1f", src.distanceMeters),
                    String.format(Locale.US, "%.1f", src.activeCaloriesKcal),
                    src.heartRateAvgBpm?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                    src.sleepMinutes,
                    src.exerciseCount,
                    src.latestWeightKg?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                    src.latestSpo2Pct?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                    String.format(Locale.US, "%.0f", src.hydrationMl),
                    src.latestRecordTime?.toString() ?: ""
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun snapshotToJson(snapshot: SyncSnapshot): String {
        val root = JSONObject().apply {
            put("range", snapshot.range.label)
            put("checkedAt", snapshot.checkedAt.toString())
            put("totalStepsDeduplicated", snapshot.totalStepsDeduplicated)
            put("totalStepsRawSum", snapshot.totalStepsRawSum)
            put("totalDistanceMeters", snapshot.totalDistanceMeters)
            put("totalActiveCaloriesKcal", snapshot.totalActiveCaloriesKcal)
            put("totalSleepMinutes", snapshot.totalSleepMinutes)
            put("totalExercises", snapshot.totalExercises)
            put("avgHeartRateBpm", snapshot.avgHeartRateBpm ?: JSONObject.NULL)
            put("latestWeightKg", snapshot.latestWeightKg ?: JSONObject.NULL)
            put("latestSpo2Pct", snapshot.latestSpo2Pct ?: JSONObject.NULL)
            put("totalHydrationMl", snapshot.totalHydrationMl)
            put("samsungActiveLast7Days", snapshot.samsungActiveLast7Days)
            put("googleFitActiveLast7Days", snapshot.googleFitActiveLast7Days)
            val sourcesArray = JSONArray()
            snapshot.sources.forEach { src ->
                sourcesArray.put(
                    JSONObject().apply {
                        put("packageName", src.packageName)
                        put("displayName", src.displayName)
                        put("steps", src.steps)
                        put("distanceMeters", src.distanceMeters)
                        put("activeCaloriesKcal", src.activeCaloriesKcal)
                        put("heartRateAvgBpm", src.heartRateAvgBpm ?: JSONObject.NULL)
                        put("sleepMinutes", src.sleepMinutes)
                        put("exerciseCount", src.exerciseCount)
                        put("latestWeightKg", src.latestWeightKg ?: JSONObject.NULL)
                        put("latestSpo2Pct", src.latestSpo2Pct ?: JSONObject.NULL)
                        put("hydrationMl", src.hydrationMl)
                    }
                )
            }
            put("sources", sourcesArray)
        }
        return root.toString(2)
    }

    private fun escapeCsv(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
}
