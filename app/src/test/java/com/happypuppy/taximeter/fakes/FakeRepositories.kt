package com.happypuppy.taximeter.fakes

import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.data.repository.TripRepository
import com.happypuppy.taximeter.domain.models.ActiveTripState
import com.happypuppy.taximeter.domain.models.CityRate
import com.happypuppy.taximeter.domain.models.SurchargeRule
import com.happypuppy.taximeter.domain.models.TripRecord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeCityRepository : CityRepository {
    val cities = MutableStateFlow<List<CityRate>>(emptyList())
    val activeCity = MutableStateFlow<CityRate?>(null)
    var nextFailure: Throwable? = null
    private var nextId = 1

    override fun getAllCities(): Flow<List<CityRate>> = cities

    override fun getActiveCity(): Flow<CityRate?> = activeCity

    override suspend fun getAllCitiesOnce(): Result<List<CityRate>> = consumeFailure {
        cities.value
    }

    override suspend fun getCityById(cityId: Int): Result<CityRate?> = consumeFailure {
        cities.value.find { it.id == cityId }
    }

    override suspend fun setActiveCity(cityId: Int): Result<Unit> = consumeFailure {
        cities.update { list -> list.map { it.copy(isActive = it.id == cityId) } }
        activeCity.value = cities.value.find { it.id == cityId }
    }

    override suspend fun insertCity(city: CityRate): Result<Int> = consumeFailure {
        val assignedId = if (city.id > 0) {
            if (city.id >= nextId) nextId = city.id + 1
            city.id
        } else {
            val maxExisting = cities.value.maxOfOrNull { it.id } ?: 0
            val allocated = maxOf(nextId, maxExisting + 1)
            nextId = allocated + 1
            allocated
        }
        val stored = city.copy(id = assignedId)
        cities.update { it + stored }
        if (stored.isActive) activeCity.value = stored
        assignedId
    }

    override suspend fun updateCity(city: CityRate): Result<Unit> = consumeFailure {
        cities.update { list -> list.map { if (it.id == city.id) city else it } }
        if (activeCity.value?.id == city.id) {
            activeCity.value = if (city.isActive) city else null
        }
    }

    override suspend fun deleteCityById(cityId: Int): Result<Unit> = consumeFailure {
        cities.update { list -> list.filterNot { it.id == cityId } }
        if (activeCity.value?.id == cityId) {
            activeCity.value = null
        }
    }

    private inline fun <T> consumeFailure(block: () -> T): Result<T> {
        val failure = nextFailure
        if (failure != null) {
            nextFailure = null
            return Result.failure(failure)
        }
        return Result.success(block())
    }
}

class FakeSurchargeRepository : SurchargeRepository {
    private val surchargesByCity = mutableMapOf<Int, MutableStateFlow<List<SurchargeRule>>>()
    private var nextId = 1

    fun flowFor(cityId: Int): MutableStateFlow<List<SurchargeRule>> =
        surchargesByCity.getOrPut(cityId) { MutableStateFlow(emptyList()) }

    override fun getSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>> =
        flowFor(cityId).map { list -> list.filter { it.isActive } }

    override fun getAllSurchargesForCity(cityId: Int): Flow<List<SurchargeRule>> =
        flowFor(cityId)

    override suspend fun insertSurcharge(surcharge: SurchargeRule): Result<Unit> {
        val assignedId = if (surcharge.id > 0) {
            if (surcharge.id >= nextId) nextId = surcharge.id + 1
            surcharge.id
        } else {
            nextId++
        }
        flowFor(surcharge.cityId).update { it + surcharge.copy(id = assignedId) }
        return Result.success(Unit)
    }

    override suspend fun updateSurcharge(surcharge: SurchargeRule): Result<Unit> {
        flowFor(surcharge.cityId).update { list ->
            list.map { if (it.id == surcharge.id) surcharge else it }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteSurcharge(surcharge: SurchargeRule): Result<Unit> {
        flowFor(surcharge.cityId).update { list -> list.filterNot { it.id == surcharge.id } }
        return Result.success(Unit)
    }

    override suspend fun replaceSurchargesForCity(
        cityId: Int,
        surcharges: List<SurchargeRule>
    ): Result<Unit> {
        val assigned = surcharges.map { rule ->
            rule.copy(id = nextId++, cityId = cityId)
        }
        flowFor(cityId).value = assigned
        return Result.success(Unit)
    }
}

class FakeTripRepository : TripRepository {
    val trips = MutableStateFlow<List<TripRecord>>(emptyList())
    var activeSnapshot: ActiveTripState? = null
    var upsertSnapshotCalls = 0
        private set
    var clearSnapshotCalls = 0
        private set
    var nextSaveTripFailure: Throwable? = null
    var saveTripGate: CompletableDeferred<Unit>? = null
    var saveSnapshotGate: CompletableDeferred<Unit>? = null
    private var nextId = 1

    override fun getAllTrips(): Flow<List<TripRecord>> =
        trips.map { list -> list.sortedByDescending { it.startTime } }

    override fun getTripsByCity(cityId: Int): Flow<List<TripRecord>> =
        trips.map { list -> list.filter { it.cityId == cityId }.sortedByDescending { it.startTime } }

    override suspend fun getTripCountForCity(cityId: Int): Result<Int> =
        Result.success(trips.value.count { it.cityId == cityId })

    override suspend fun getTripById(tripId: Int): Result<TripRecord?> =
        Result.success(trips.value.find { it.id == tripId })

    override suspend fun saveTrip(trip: TripRecord): Result<Long> {
        saveTripGate?.let { gate ->
            saveTripGate = null
            gate.await()
        }
        val failure = nextSaveTripFailure
        if (failure != null) {
            nextSaveTripFailure = null
            return Result.failure(failure)
        }
        val id = if (trip.id > 0) {
            if (trip.id >= nextId) nextId = trip.id + 1
            trip.id
        } else {
            nextId++
        }
        trips.update { it + trip.copy(id = id) }
        return Result.success(id.toLong())
    }

    override suspend fun updateTrip(trip: TripRecord): Result<Unit> {
        trips.update { list -> list.map { if (it.id == trip.id) trip else it } }
        return Result.success(Unit)
    }

    override suspend fun deleteTrip(trip: TripRecord): Result<Unit> {
        trips.update { list -> list.filterNot { it.id == trip.id } }
        return Result.success(Unit)
    }

    override suspend fun deleteTripById(tripId: Int): Result<Unit> {
        trips.update { list -> list.filterNot { it.id == tripId } }
        return Result.success(Unit)
    }

    override suspend fun deleteAllTrips(): Result<Unit> {
        trips.value = emptyList()
        return Result.success(Unit)
    }

    override suspend fun getActiveTripSnapshot(): Result<ActiveTripState?> =
        Result.success(activeSnapshot)

    override suspend fun saveActiveTripSnapshot(snapshot: ActiveTripState): Result<Unit> {
        saveSnapshotGate?.let { gate ->
            saveSnapshotGate = null
            gate.await()
        }
        upsertSnapshotCalls++
        activeSnapshot = snapshot
        return Result.success(Unit)
    }

    override suspend fun clearActiveTripSnapshot(): Result<Unit> {
        clearSnapshotCalls++
        activeSnapshot = null
        return Result.success(Unit)
    }
}
