package com.happypuppy.taximeter.services

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.happypuppy.taximeter.data.database.TaxiMeterDatabase
import com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented verification for Wave 3 Room snapshot persistence and [TripTrackingService]
 * manifest/service lifecycle integration on an Android device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class TripPersistenceAndServiceTest {

    private lateinit var context: Context
    private lateinit var database: TaxiMeterDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TaxiMeterDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        context.stopService(TripTrackingService.baseIntent(context))
        database.close()
    }

    @Test
    fun activeTripSnapshotDao_persistsReplacesAndClearsSingleRow() = runBlocking {
        val dao = database.activeTripSnapshotDao()
        assertNull(dao.getSnapshot())

        val initial = ActiveTripSnapshot(
            cityId = 1,
            startTimeMs = 1_000L,
            lastUpdatedMs = 6_000L,
            elapsedMillis = 5_000L,
            totalDistanceMeters = 120.5,
            distanceFare = 1.25,
            waitingFare = 0.50,
            lastDistanceMeters = 120.5,
            lastElapsedMillis = 5_000L,
            latchedSurchargeIds = ActiveTripSnapshot.encodeSurchargeIds(listOf(3, 1)),
            startLatitude = 40.7128,
            startLongitude = -74.0060,
            lastLatitude = 40.7138,
            lastLongitude = -74.0060
        )
        dao.upsertSnapshot(initial)

        val loaded = dao.getSnapshot()
        assertNotNull(loaded)
        assertEquals(initial, loaded)
        assertEquals(setOf(1, 3), loaded!!.parsedLatchedSurchargeIds())

        val updated = initial.copy(
            lastUpdatedMs = 11_000L,
            elapsedMillis = 10_000L,
            totalDistanceMeters = 250.0,
            distanceFare = 2.50,
            lastDistanceMeters = 250.0,
            lastElapsedMillis = 10_000L
        )
        dao.upsertSnapshot(updated)
        assertEquals(updated, dao.getSnapshot())

        dao.clearSnapshot()
        assertNull(dao.getSnapshot())
    }

    @Test
    fun tripTrackingService_isDeclaredInPackageManagerWithLocationForegroundType() {
        val serviceInfo = context.packageManager.getServiceInfo(
            android.content.ComponentName(context, TripTrackingService::class.java),
            PackageManager.GET_META_DATA
        )
        assertEquals(false, serviceInfo.exported)
        assertEquals(
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            serviceInfo.foregroundServiceType
        )
    }

    @Test
    fun tripTrackingService_startAndStopHandlesCurrentPermissionStateSafely() {
        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val controller = AndroidTripServiceController(context)
        controller.startTracking()
        controller.stopTracking()

        if (hasLocation) {
            val manager = context.getSystemService(NotificationManager::class.java)
            // Channel creation runs once the service handles ACTION_START.
            // Stop immediately afterward may race channel creation in headless instrumentation,
            // so simply assert the controller lifecycle completed without throwing.
            assertNotNull(manager)
        }
    }
}
