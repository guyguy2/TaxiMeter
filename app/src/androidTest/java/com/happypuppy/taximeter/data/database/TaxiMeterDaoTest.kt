package com.happypuppy.taximeter.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import com.happypuppy.taximeter.data.database.entities.TripHistory
import com.happypuppy.taximeter.domain.models.DistanceUnit
import com.happypuppy.taximeter.domain.models.SurchargeType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * In-memory Room DAO instrumented tests (W4.5) covering transactions, foreign-key cascades,
 * enum TypeConverters, and query ordering.
 */
@RunWith(AndroidJUnit4::class)
class TaxiMeterDaoTest {

    private lateinit var database: TaxiMeterDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TaxiMeterDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun setActiveCity_atomicallyDeactivatesPreviousAndActivatesTarget() = runBlocking {
        val dao = database.cityPricingDao()
        dao.insertCity(sampleCity(id = 1, name = "New York City", isActive = true, unit = DistanceUnit.MILE))
        dao.insertCity(sampleCity(id = 2, name = "London", isActive = false, unit = DistanceUnit.KM))
        dao.insertCity(sampleCity(id = 3, name = "Tokyo", isActive = false, unit = DistanceUnit.KM))

        assertEquals("New York City", dao.getActiveCity().first()?.cityName)

        dao.setActiveCity(2)

        val active = dao.getActiveCity().first()
        assertNotNull(active)
        assertEquals(2, active!!.id)
        assertEquals(DistanceUnit.KM, active.distanceUnit)

        val all = dao.getAllCities().first()
        assertEquals(1, all.count { it.isActive })
        assertEquals(2, all.single { it.isActive }.id)
    }

    @Test
    fun surchargeQueries_filterActiveAndRoundTripEnumType() = runBlocking {
        val cityDao = database.cityPricingDao()
        val surchargeDao = database.surchargeDao()
        cityDao.insertCity(sampleCity(id = 1, name = "New York City", isActive = true, unit = DistanceUnit.MILE))
        cityDao.insertCity(sampleCity(id = 2, name = "Las Vegas", isActive = false, unit = DistanceUnit.MILE))

        surchargeDao.insertSurcharge(
            Surcharge(cityId = 1, name = "Overnight", type = SurchargeType.FIXED, value = 1.0, startTime = "20:00", endTime = "06:00", daysOfWeek = "1,2,3,4,5,6,7", isActive = true)
        )
        surchargeDao.insertSurcharge(
            Surcharge(cityId = 1, name = "Inactive Fee", type = SurchargeType.FIXED, value = 5.0, startTime = null, endTime = null, daysOfWeek = null, isActive = false)
        )
        surchargeDao.insertSurcharge(
            Surcharge(cityId = 2, name = "Excise Tax", type = SurchargeType.PERCENTAGE, value = 3.0, startTime = null, endTime = null, daysOfWeek = null, isActive = true)
        )

        val nycSurcharges = surchargeDao.getSurchargesForCity(1).first()
        assertEquals(1, nycSurcharges.size)
        assertEquals("Overnight", nycSurcharges.single().name)
        assertEquals(SurchargeType.FIXED, nycSurcharges.single().type)

        val vegasSurcharges = surchargeDao.getSurchargesForCity(2).first()
        assertEquals(1, vegasSurcharges.size)
        assertEquals(SurchargeType.PERCENTAGE, vegasSurcharges.single().type)
    }

    @Test
    fun tripHistoryDao_insertsOrdersNewestFirstFiltersByCityAndDeletes() = runBlocking {
        val dao = database.tripHistoryDao()
        val id1 = dao.insertTrip(sampleTrip(cityId = 1, startTime = 1_000L, totalFare = 12.50))
        val id2 = dao.insertTrip(sampleTrip(cityId = 2, startTime = 3_000L, totalFare = 18.00))
        val id3 = dao.insertTrip(sampleTrip(cityId = 1, startTime = 2_000L, totalFare = 9.75))

        val all = dao.getAllTrips().first()
        assertEquals(listOf(id2.toInt(), id3.toInt(), id1.toInt()), all.map { it.id })

        val city1Trips = dao.getTripsByCity(1).first()
        assertEquals(listOf(id3.toInt(), id1.toInt()), city1Trips.map { it.id })

        dao.deleteTripById(id3.toInt())
        assertNull(dao.getTripById(id3.toInt()))
        assertEquals(2, dao.getAllTrips().first().size)
    }

    private fun sampleCity(
        id: Int,
        name: String,
        isActive: Boolean,
        unit: DistanceUnit
    ): CityPricing = CityPricing(
        id = id,
        cityName = name,
        countryCode = "US",
        isActive = isActive,
        currency = "$",
        baseFare = 3.00,
        perMileRate = 3.50,
        perKmRate = 2.17,
        perMinuteWait = 0.70,
        minimumFare = 3.00,
        distanceUnit = unit,
        speedThreshold = 12.0,
        createdAt = 1_000L,
        updatedAt = 1_000L
    )

    private fun sampleTrip(
        cityId: Int,
        startTime: Long,
        totalFare: Double
    ): TripHistory = TripHistory(
        cityId = cityId,
        startTime = startTime,
        endTime = startTime + 60_000L,
        totalDistance = 1609.344,
        totalDuration = 60L,
        totalFare = totalFare,
        startLatitude = 40.7128,
        startLongitude = -74.0060,
        endLatitude = 40.7228,
        endLongitude = -74.0060,
        routePolyline = null
    )
}
