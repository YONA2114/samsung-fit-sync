package com.healthbridge.sync.data

import com.healthbridge.sync.model.HealthAppCategory
import com.healthbridge.sync.model.HealthAppSpec
import com.healthbridge.sync.model.HealthConnectSupport

/**
 * Curated catalog of popular health & fitness apps with verified Play Store package names.
 * Color values are ARGB Longs to keep this object pure-Kotlin (zero Android dependencies for JVM tests).
 */
object HealthAppsCatalog {

    val ALL_APPS: List<HealthAppSpec> = listOf(
        HealthAppSpec(
            packageName = "com.sec.android.app.shealth",
            displayName = "Samsung Health",
            shortName = "Samsung",
            category = HealthAppCategory.CORE,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF1428A0L,
            syncHint = "Settings → Health Connect → Allow all. If it stalls, tap App Info → Force stop, then reopen.",
            supportsHistoricalZip = true
        ),
        HealthAppSpec(
            packageName = "com.google.android.apps.fitness",
            displayName = "Google Fit",
            shortName = "Fit",
            category = HealthAppCategory.CORE,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF15803DL,
            syncHint = "Profile → Settings → Sync Fit with Health Connect. Turn off 'Track your activities' if your watch counts steps."
        ),
        HealthAppSpec(
            packageName = "com.strava",
            displayName = "Strava",
            shortName = "Strava",
            category = HealthAppCategory.WORKOUTS,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFFFC4C02L,
            syncHint = "You → Settings → Manage Apps and Devices → Health Connect → allow read & write workouts."
        ),
        HealthAppSpec(
            packageName = "com.noisefit",
            displayName = "NoiseFit (Noise Health)",
            shortName = "NoiseFit",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF0EA5E9L,
            syncHint = "Profile / Settings → Google Fit or Health Connect → allow steps, sleep, heart rate & workouts."
        ),
        HealthAppSpec(
            packageName = "com.realme.link",
            displayName = "realme Link (Fitness)",
            shortName = "realme",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFFD97706L,
            syncHint = "Health / Me → Settings → Third-party / Health Connect → allow realme Link in Health Connect."
        ),
        HealthAppSpec(
            packageName = "com.coveiot.android.boat",
            displayName = "boAt Crest",
            shortName = "boAt",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.LIMITED,
            brandColorHex = 0xFFDC2626L,
            syncHint = "Profile → Connected Apps / Health Sync. Some models sync via Google Fit or Health Connect when enabled."
        ),
        HealthAppSpec(
            packageName = "com.fitbit.FitbitMobile",
            displayName = "Fitbit / Google Health",
            shortName = "Fitbit",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF0D9488L,
            syncHint = "You → Settings → Health Connect → turn on read/write for the metrics you want shared."
        ),
        HealthAppSpec(
            packageName = "com.garmin.android.apps.connectmobile",
            displayName = "Garmin Connect",
            shortName = "Garmin",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF0284C7L,
            syncHint = "More → Settings → Connected Apps → Health Connect (check Health Connect permissions if missing)."
        ),
        HealthAppSpec(
            packageName = "com.huami.watch.hmwatchmanager",
            displayName = "Zepp (Amazfit)",
            shortName = "Zepp",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF2563EBL,
            syncHint = "Profile → Add accounts → Health Connect (or Google Fit) → allow workouts, steps & sleep."
        ),
        HealthAppSpec(
            packageName = "com.xiaomi.wearable",
            displayName = "Mi Fitness (Xiaomi)",
            shortName = "Mi Fit",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFFEA580CL,
            syncHint = "Profile → Third-party data → Health Connect → turn on sync."
        ),
        HealthAppSpec(
            packageName = "fi.polar.polarflow",
            displayName = "Polar Flow",
            shortName = "Polar",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFFE11D48L,
            syncHint = "More → General settings → Health Connect → connect & allow training/sleep sync."
        ),
        HealthAppSpec(
            packageName = "com.stt.android.suunto",
            displayName = "Suunto",
            shortName = "Suunto",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF334155L,
            syncHint = "Profile → Partner services → Health Connect → enable sync."
        ),
        HealthAppSpec(
            packageName = "com.whoop.android",
            displayName = "WHOOP",
            shortName = "WHOOP",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF1E293BL,
            syncHint = "More → App Settings → Integrations → Health Connect → turn on read/write."
        ),
        HealthAppSpec(
            packageName = "com.ouraring.oura",
            displayName = "Oura",
            shortName = "Oura",
            category = HealthAppCategory.WATCHES,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF475569L,
            syncHint = "Menu → Settings → Data Sharing → Health Connect → allow sync."
        ),
        HealthAppSpec(
            packageName = "com.nike.plusgps",
            displayName = "Nike Run Club",
            shortName = "NRC",
            category = HealthAppCategory.WORKOUTS,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF111827L,
            syncHint = "Profile → Settings → Partners → Health Connect → allow workout sharing."
        ),
        HealthAppSpec(
            packageName = "fit.cure.android",
            displayName = "cult.fit",
            shortName = "cult.fit",
            category = HealthAppCategory.WORKOUTS,
            support = HealthConnectSupport.LIMITED,
            brandColorHex = 0xFFDB2777L,
            syncHint = "Profile → Settings → Connected Apps / Health Connect (or connect via Google Fit)."
        ),
        HealthAppSpec(
            packageName = "com.healthifyme.basic",
            displayName = "Healthify (HealthifyMe)",
            shortName = "Healthify",
            category = HealthAppCategory.NUTRITION,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF16A34AL,
            syncHint = "Profile → Apps & Devices → Health Connect / Google Fit → link steps, water & weight."
        ),
        HealthAppSpec(
            packageName = "com.myfitnesspal.android",
            displayName = "MyFitnessPal",
            shortName = "MFP",
            category = HealthAppCategory.NUTRITION,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF0066EEL,
            syncHint = "More → Apps & Devices → Health Connect → link workouts, weight & nutrition."
        ),
        HealthAppSpec(
            packageName = "com.cronometer.android.gold",
            displayName = "Cronometer",
            shortName = "Crono",
            category = HealthAppCategory.NUTRITION,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFFF97316L,
            syncHint = "More → Connect Apps & Devices → Health Connect → toggle on."
        ),
        HealthAppSpec(
            packageName = "nl.appyhapps.healthsync",
            displayName = "Health Sync",
            shortName = "HealthSync",
            category = HealthAppCategory.CORE,
            support = HealthConnectSupport.DIRECT,
            brandColorHex = 0xFF65A30DL,
            syncHint = "Optional paid bridge (trial expires). Pause duplicate step sync if Samsung Health is already connected."
        )
    )

    private val BY_PACKAGE: Map<String, HealthAppSpec> = ALL_APPS.associateBy { it.packageName }

    fun findByPackage(packageName: String): HealthAppSpec? = BY_PACKAGE[packageName]

    fun brandColorFor(packageName: String): Long = BY_PACKAGE[packageName]?.brandColorHex ?: 0xFF0F766EL

    fun knownPackageNames(): List<String> = ALL_APPS.map { it.packageName }

    fun isAnonymizedSystemOrigin(packageName: String): Boolean {
        val suffix = packageName.substringAfterLast('.')
        return Regex("""^[a-zA-Z]?[0-9a-fA-F]{24,}$""").matches(suffix)
    }

    fun filterApps(
        apps: List<HealthAppSpec>,
        installedPackages: Set<String>,
        query: String,
        filterCategory: HealthAppCategory?,
        installedOnly: Boolean
    ): List<HealthAppSpec> {
        val q = query.trim().lowercase()
        return apps.filter { spec ->
            if (installedOnly && spec.packageName !in installedPackages) return@filter false
            if (filterCategory != null && spec.category != filterCategory) return@filter false
            if (q.isNotEmpty()) {
                spec.displayName.lowercase().contains(q) ||
                    spec.shortName.lowercase().contains(q) ||
                    spec.packageName.lowercase().contains(q)
            } else {
                true
            }
        }
    }
}
