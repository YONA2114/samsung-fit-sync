package com.healthbridge.sync

import com.healthbridge.sync.data.HealthAppsCatalog
import com.healthbridge.sync.model.HealthAppCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthAppsCatalogTest {

    @Test
    fun includesRequestedAppsWithUniquePackageNames() {
        val packages = HealthAppsCatalog.knownPackageNames()
        assertEquals("Package names must be unique", packages.size, packages.toSet().size)

        listOf(
            "com.sec.android.app.shealth",
            "com.google.android.apps.fitness",
            "com.strava",
            "com.noisefit",
            "com.realme.link",
            "com.coveiot.android.boat",
            "com.fitbit.FitbitMobile",
            "com.garmin.android.apps.connectmobile",
            "com.huami.watch.hmwatchmanager",
            "com.xiaomi.wearable"
        ).forEach { pkg ->
            assertNotNull("Missing expected app: $pkg", HealthAppsCatalog.findByPackage(pkg))
        }
    }

    @Test
    fun filtersByQueryCategoryAndInstalledSet() {
        val installed = setOf("com.strava", "com.noisefit", "com.sec.android.app.shealth")

        val noiseMatches = HealthAppsCatalog.filterApps(
            apps = HealthAppsCatalog.ALL_APPS,
            installedPackages = installed,
            query = "noise",
            filterCategory = null,
            installedOnly = false
        )
        assertEquals(listOf("com.noisefit"), noiseMatches.map { it.packageName })

        val installedWatches = HealthAppsCatalog.filterApps(
            apps = HealthAppsCatalog.ALL_APPS,
            installedPackages = installed,
            query = "",
            filterCategory = HealthAppCategory.WATCHES,
            installedOnly = true
        )
        assertEquals(listOf("com.noisefit"), installedWatches.map { it.packageName })
    }

    @Test
    fun detectsAnonymizedAndroid17PhoneOrigins() {
        assertTrue(HealthAppsCatalog.isAnonymizedSystemOrigin("android.j59dc6c112a1f33978ddd3e35df081861"))
        assertTrue(HealthAppsCatalog.isAnonymizedSystemOrigin("j59dc6c112a1f33978ddd3e35df081861"))
        assertFalse(HealthAppsCatalog.isAnonymizedSystemOrigin("com.google.android.apps.fitness"))
        assertFalse(HealthAppsCatalog.isAnonymizedSystemOrigin("com.strava"))
    }
}
