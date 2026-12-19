package com.happypuppy.taximeter.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun migrate4To5_preservesExistingDataAndAddsRateMetadataDefaults() {
        helper.createDatabase(TEST_DB_4_5, 4).apply {
            execSQL(
                """INSERT INTO city_pricing (id, cityName, countryCode, isActive, currency, baseFare,
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
                   createdAt, updatedAt)
                   VALUES (1, 'New York City', 'US', 1, '$', 3.0, 3.5, 2.17, 0.7, 3.0, 'MILE', 12.0, 100, 100)"""
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB_4_5,
            5,
            true,
            TaxiMeterDatabase.MIGRATION_4_5
        )

        migratedDb.query(
            """SELECT cityName, latitude, longitude, includedInitialDistanceMeters, isUserEdited,
               sourceUrl, verifiedOn FROM city_pricing WHERE id = 1"""
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("New York City", cursor.getString(0))
            assertEquals(0.0, cursor.getDouble(1), 0.0001)
            assertEquals(0.0, cursor.getDouble(2), 0.0001)
            assertEquals(0.0, cursor.getDouble(3), 0.0001)
            assertEquals(0, cursor.getInt(4))
            assertEquals("", cursor.getString(5))
            assertEquals("", cursor.getString(6))
        }
        migratedDb.close()
    }

    @Test
    fun migrate3To5_runsFullMigrationChain() {
        helper.createDatabase(TEST_DB_3_5, 3).apply {
            execSQL(
                """INSERT INTO city_pricing (id, cityName, countryCode, isActive, currency, baseFare,
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
                   createdAt, updatedAt)
                   VALUES (2, 'Tokyo', 'JP', 1, '¥', 500.0, 694.0, 431.0, 70.59, 500.0, 'KM', 10.0, 100, 100)"""
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB_3_5,
            5,
            true,
            TaxiMeterDatabase.MIGRATION_3_4,
            TaxiMeterDatabase.MIGRATION_4_5
        )

        migratedDb.query("SELECT cityName, isUserEdited FROM city_pricing WHERE id = 2").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Tokyo", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
        }
        migratedDb.close()
    }

    @Test
    fun migrate5To6_dropsRoutePolylineAndAddsBreakdownDefaults() {
        helper.createDatabase(TEST_DB_5_6, 5).apply {
            execSQL(
                """INSERT INTO trip_history (id, cityId, startTime, endTime, totalDistance,
                   totalDuration, totalFare, startLatitude, startLongitude, endLatitude, endLongitude,
                   routePolyline)
                   VALUES (11, 1, 1000, 2000, 2500.0, 180, 12.75, 40.7, -74.0, 40.72, -73.99, 'abc')"""
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB_5_6,
            6,
            true,
            TaxiMeterDatabase.MIGRATION_5_6
        )

        migratedDb.query("PRAGMA table_info(`trip_history`)").use { cursor ->
            val columns = mutableSetOf<String>()
            while (cursor.moveToNext()) {
                columns.add(cursor.getString(1))
            }
            assertFalse("routePolyline should be dropped", columns.contains("routePolyline"))
            assertTrue(columns.contains("baseFare"))
            assertTrue(columns.contains("actualPaidAmount"))
        }

        migratedDb.query(
            """SELECT id, totalFare, baseFare, distanceFare, waitingFare, surchargesFare,
               surchargesDetail, actualPaidAmount FROM trip_history WHERE id = 11"""
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(11, cursor.getInt(0))
            assertEquals(12.75, cursor.getDouble(1), 0.001)
            assertEquals(0.0, cursor.getDouble(2), 0.001)
            assertEquals(0.0, cursor.getDouble(3), 0.001)
            assertEquals(0.0, cursor.getDouble(4), 0.001)
            assertEquals(0.0, cursor.getDouble(5), 0.001)
            assertEquals("", cursor.getString(6))
            assertTrue(cursor.isNull(7))
            assertNull(cursor.getString(7))
        }
        migratedDb.close()
    }

    @Test
    fun migrate3To6_runsFullMigrationChain() {
        helper.createDatabase(TEST_DB_3_6, 3).apply {
            execSQL(
                """INSERT INTO city_pricing (id, cityName, countryCode, isActive, currency, baseFare,
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold,
                   createdAt, updatedAt)
                   VALUES (2, 'Tokyo', 'JP', 1, '¥', 500.0, 694.0, 431.0, 70.59, 500.0, 'KM', 10.0, 100, 100)"""
            )
            execSQL(
                """INSERT INTO trip_history (id, cityId, startTime, endTime, totalDistance,
                   totalDuration, totalFare, startLatitude, startLongitude, endLatitude, endLongitude,
                   routePolyline)
                   VALUES (3, 2, 1000, 2000, 1000.0, 90, 900.0, 35.68, 139.76, NULL, NULL, 'legacy')"""
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB_3_6,
            6,
            true,
            *TaxiMeterDatabase.MIGRATIONS
        )

        migratedDb.query("SELECT id, totalFare, surchargesDetail FROM trip_history WHERE id = 3").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(3, cursor.getInt(0))
            assertEquals(900.0, cursor.getDouble(1), 0.001)
            assertEquals("", cursor.getString(2))
        }
        migratedDb.close()
    }

    private companion object {
        const val TEST_DB = "migration-test-db"
        const val TEST_DB_4_5 = "migration-test-db-4-5"
        const val TEST_DB_3_5 = "migration-test-db-3-5"
        const val TEST_DB_5_6 = "migration-test-db-5-6"
        const val TEST_DB_3_6 = "migration-test-db-3-6"
    }
}
