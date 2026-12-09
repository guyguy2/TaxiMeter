package com.happypuppy.taximeter.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies Room schema migration from baseline v3 to v4 preserves user data and creates the
 * `trip_history(cityId)` index without schema mismatch.
 */
@RunWith(AndroidJUnit4::class)
class TaxiMeterMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TaxiMeterDatabase::class.java
    )

    @Test
    fun migrate3To4_preservesExistingDataAndCreatesCityIdIndex() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL(
                """INSERT INTO city_pricing (id, cityName, countryCode, isActive, currency, baseFare,
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
                   createdAt, updatedAt)
                   VALUES (1, 'New York City', 'US', 1, '$', 3.0, 3.5, 2.17, 0.7, 3.0, 'MILE', 12.0, 100, 100)"""
            )
            execSQL(
                """INSERT INTO trip_history (id, cityId, startTime, endTime, totalDistance,
                   totalDuration, totalFare, startLatitude, startLongitude, endLatitude, endLongitude,
                   routePolyline)
                   VALUES (7, 1, 1000, 2000, 1609.0, 60, 8.50, 40.7, -74.0, 40.71, -74.0, NULL)"""
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            TaxiMeterDatabase.MIGRATION_3_4
        )

        migratedDb.query("SELECT id, cityId, totalFare FROM trip_history WHERE id = 7").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7, cursor.getInt(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals(8.50, cursor.getDouble(2), 0.001)
        }
        migratedDb.close()
    }

    private companion object {
        const val TEST_DB = "migration-test-db"
    }
}
