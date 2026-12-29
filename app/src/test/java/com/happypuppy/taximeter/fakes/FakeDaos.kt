package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.data.database.dao.ActiveTripSnapshotDao
import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import com.happypuppy.taximeter.data.database.entities.TripHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory DAO fakes backed by [MutableStateFlow]s so tests can drive Room-style
 * reactive queries deterministically without a database.
 */
class FakeCityPricingDao : CityPricingDao {
    val cities = MutableStateFlow<List<CityPricing>>(emptyList())
    val activeCity = MutableStateFlow<CityPricing?>(null)
    private var nextId = 1

    override fun getAllCities(): Flow<List<CityPricing>> = cities

    override suspend fun getAllCitiesOnce(): List<CityPricing> = cities.value

    override fun getActiveCity(): Flow<CityPricing?> = activeCity

    override suspend fun getCityById(cityId: Int): CityPricing? =
        cities.value.find { it.id == cityId }

    override suspend fun insertCity(city: CityPricing): Long {
        val assignedId = if (city.id > 0) {
            if (city.id >= nextId) nextId = city.id + 1
            city.id
        } else {
            nextId++
        }
        val stored = city.copy(id = assignedId)
        cities.update { it + stored }
        if (stored.isActive) activeCity.value = stored
        return assignedId.toLong()
    }

    override suspend fun updateCity(city: CityPricing) {
        cities.update { list -> list.map { if (it.id == city.id) city else it } }
        if (activeCity.value?.id == city.id) {
            activeCity.value = if (city.isActive) city else null
        }
    }

    override suspend fun deleteCityById(cityId: Int) {
        cities.update { list -> list.filterNot { it.id == cityId } }
        if (activeCity.value?.id == cityId) {
            activeCity.value = null
        }
    }

    override suspend fun deactivateAllCities() {
        cities.update { list -> list.map { it.copy(isActive = false) } }
    }

    override suspend fun setActiveCity(cityId: Int) {
        deactivateAllCities()
        val city = getCityById(cityId)?.copy(isActive = true)
        city?.let { updateCity(it) }
        activeCity.value = city
    }
}

class FakeSurchargeDao : SurchargeDao {
    private val surchargesByCity = mutableMapOf<Int, MutableStateFlow<List<Surcharge>>>()
    private var nextId = 1

    /** Backing flow for [cityId]; tests mutate it to simulate DB changes. */
    fun flowFor(cityId: Int): MutableStateFlow<List<Surcharge>> =
        surchargesByCity.getOrPut(cityId) { MutableStateFlow(emptyList()) }

    override fun getSurchargesForCity(cityId: Int): Flow<List<Surcharge>> =
        flowFor(cityId).map { list -> list.filter { it.isActive } }

    override fun getAllSurchargesForCity(cityId: Int): Flow<List<Surcharge>> =
        flowFor(cityId)

    override suspend fun insertSurcharge(surcharge: Surcharge) {
        val assignedId = if (surcharge.id > 0) {
            if (surcharge.id >= nextId) nextId = surcharge.id + 1
            surcharge.id
        } else {
            nextId++
        }
        flowFor(surcharge.cityId).update { it + surcharge.copy(id = assignedId) }
    }

    override suspend fun updateSurcharge(surcharge: Surcharge) {
        flowFor(surcharge.cityId).update { list ->
            list.map { if (it.id == surcharge.id) surcharge else it }
        }
    }

    override suspend fun deleteSurcharge(surcharge: Surcharge) {
        flowFor(surcharge.cityId).update { list -> list.filterNot { it.id == surcharge.id } }
    }

    override suspend fun deleteSurchargesForCity(cityId: Int) {
        flowFor(cityId).value = emptyList()
    }
}

class FakeTripHistoryDao : TripHistoryDao {
    val trips = MutableStateFlow<List<TripHistory>>(emptyList())
    private var nextId = 1

    override fun getAllTrips(): Flow<List<TripHistory>> =
        trips.map { list -> list.sortedByDescending { it.startTime } }

    override fun getTripsByCity(cityId: Int): Flow<List<TripHistory>> =
        trips.map { list -> list.filter { it.cityId == cityId }.sortedByDescending { it.startTime } }

    override suspend fun getTripCountForCity(cityId: Int): Int =
        trips.value.count { it.cityId == cityId }

    override suspend fun getTripById(tripId: Int): TripHistory? =
        trips.value.find { it.id == tripId }

    override suspend fun insertTrip(trip: TripHistory): Long {
        val id = nextId++
        trips.update { it + trip.copy(id = id) }
        return id.toLong()
    }

    override suspend fun updateTrip(trip: TripHistory) {
        trips.update { list -> list.map { if (it.id == trip.id) trip else it } }
    }

    override suspend fun deleteTrip(trip: TripHistory) {
        trips.update { list -> list.filterNot { it.id == trip.id } }
    }

    override suspend fun deleteTripById(tripId: Int) {
        trips.update { list -> list.filterNot { it.id == tripId } }
    }

    override suspend fun deleteAllTrips() {
        trips.value = emptyList()
    }
}

class FakeActiveTripSnapshotDao : ActiveTripSnapshotDao {
    var snapshot: ActiveTripSnapshot? = null
    var upsertCalls = 0
        private set
    var clearCalls = 0
        private set

    override suspend fun getSnapshot(id: Int): ActiveTripSnapshot? =
        snapshot?.takeIf { it.id == id }

    override suspend fun upsertSnapshot(snapshot: ActiveTripSnapshot) {
        upsertCalls++
        this.snapshot = snapshot
    }

    override suspend fun clearSnapshot() {
        clearCalls++
        snapshot = null
    }
}
