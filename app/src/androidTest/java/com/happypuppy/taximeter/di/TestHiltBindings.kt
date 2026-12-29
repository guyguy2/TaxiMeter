package com.happypuppy.taximeter.di

import android.content.Context
import androidx.room.Room
import com.happypuppy.taximeter.data.database.TaxiMeterDatabase
import com.happypuppy.taximeter.data.database.dao.ActiveTripSnapshotDao
import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import com.happypuppy.taximeter.domain.models.DebugLocationData
import com.happypuppy.taximeter.domain.models.GpsFix
import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.LocationProvider
import com.happypuppy.taximeter.services.MeterSoundEvent
import com.happypuppy.taximeter.services.MeterSoundPlayer
import com.happypuppy.taximeter.services.TripServiceController
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton

/**
 * Controllable [LocationProvider] used by `@HiltAndroidTest` instrumented suites so tests
 * drive deterministic GPS fixes without relying on device/emulator GPS hardware.
 */
class InstrumentedFakeLocationProvider : LocationProvider {
    private val updates = MutableSharedFlow<GpsFix>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationUpdates: Flow<GpsFix> = updates

    private val availability = MutableSharedFlow<Boolean>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val locationAvailability: Flow<Boolean> = availability

    @Volatile
    var permissionGranted: Boolean = true

    @Volatile
    var lastKnownFix: GpsFix? = null

    @Volatile
    var startCalls: Int = 0
        private set

    @Volatile
    var stopCalls: Int = 0
        private set

    fun emit(fix: GpsFix) {
        updates.tryEmit(fix)
    }

    fun emitAvailability(available: Boolean) {
        availability.tryEmit(available)
    }

    override fun startLocationUpdates(): Boolean {
        startCalls++
        return permissionGranted
    }

    override fun stopLocationUpdates() {
        stopCalls++
    }

    override suspend fun getLastKnownLocation(): GpsFix? =
        if (permissionGranted) lastKnownFix else null
}

class InstrumentedFakeDebugLocationController : DebugLocationController {
    @Volatile
    private var enabled = false

    @Volatile
    private var data = DebugLocationData()

    override fun enableDebugMode(enabled: Boolean) {
        this.enabled = enabled
    }

    override fun setDebugLocationData(speed: Float, distance: Double) {
        if (!enabled) return
        data = DebugLocationData(speed = speed, distance = distance, isManual = true)
    }

    override fun getCurrentLocationData(): DebugLocationData = data

    override fun isInDebugMode(): Boolean = enabled
}

class InstrumentedFakeTripServiceController : TripServiceController {
    @Volatile
    var startCalls: Int = 0
        private set

    @Volatile
    var stopCalls: Int = 0
        private set

    override fun startTracking() {
        startCalls++
    }

    override fun stopTracking() {
        stopCalls++
    }
}

class InstrumentedFakeMeterSoundPlayer : MeterSoundPlayer {
    val playedEvents = java.util.Collections.synchronizedList(mutableListOf<MeterSoundEvent>())

    @Volatile
    var isEnabled: Boolean = false
        private set

    override fun play(event: MeterSoundEvent) {
        playedEvents.add(event)
    }

    override fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    override fun release() {
        // No-op in fake.
    }
}

/**
 * Deterministic [Clock] fixed at Tuesday 2026-12-08 12:00:00 UTC by default so time-windowed
 * surcharges (overnight / weekday rush hour) never vary by host wall clock.
 */
class MutableTestClock(
    initialMillis: Long = DEFAULT_INITIAL_MILLIS,
    private val zoneId: ZoneId = ZoneOffset.UTC
) : Clock() {
    private val currentMillis = AtomicLong(initialMillis)

    fun setMillis(millis: Long) {
        currentMillis.set(millis)
    }

    fun advanceByMillis(deltaMillis: Long) {
        currentMillis.addAndGet(deltaMillis)
    }

    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = MutableTestClock(currentMillis.get(), zone)

    override fun instant(): Instant = Instant.ofEpochMilli(currentMillis.get())

    companion object {
        val DEFAULT_INITIAL_MILLIS: Long = Instant.parse("2026-12-08T12:00:00Z").toEpochMilli()
    }
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [DatabaseModule::class]
)
object TestDatabaseModule {

    @Provides
    @Singleton
    fun provideInMemoryDatabase(@ApplicationContext context: Context): TaxiMeterDatabase =
        Room.inMemoryDatabaseBuilder(context, TaxiMeterDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Provides
    fun provideCityPricingDao(database: TaxiMeterDatabase): CityPricingDao =
        database.cityPricingDao()

    @Provides
    fun provideSurchargeDao(database: TaxiMeterDatabase): SurchargeDao =
        database.surchargeDao()

    @Provides
    fun provideTripHistoryDao(database: TaxiMeterDatabase): TripHistoryDao =
        database.tripHistoryDao()

    @Provides
    fun provideActiveTripSnapshotDao(database: TaxiMeterDatabase): ActiveTripSnapshotDao =
        database.activeTripSnapshotDao()
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [LocationBindingsModule::class]
)
object TestLocationBindingsModule {

    @Provides
    @Singleton
    fun provideFakeLocationProvider(): InstrumentedFakeLocationProvider =
        InstrumentedFakeLocationProvider()

    @Provides
    @Singleton
    fun bindLocationProvider(impl: InstrumentedFakeLocationProvider): LocationProvider = impl

    @Provides
    @Singleton
    fun provideFakeDebugLocationController(): InstrumentedFakeDebugLocationController =
        InstrumentedFakeDebugLocationController()

    @Provides
    @Singleton
    fun bindDebugLocationController(
        impl: InstrumentedFakeDebugLocationController
    ): DebugLocationController = impl
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [ServiceModule::class]
)
object TestServiceModule {

    @Provides
    @Singleton
    fun provideFakeTripServiceController(): InstrumentedFakeTripServiceController =
        InstrumentedFakeTripServiceController()

    @Provides
    @Singleton
    fun bindTripServiceController(
        impl: InstrumentedFakeTripServiceController
    ): TripServiceController = impl

    @Provides
    @Singleton
    fun provideFakeMeterSoundPlayer(): InstrumentedFakeMeterSoundPlayer =
        InstrumentedFakeMeterSoundPlayer()

    @Provides
    @Singleton
    fun bindMeterSoundPlayer(
        impl: InstrumentedFakeMeterSoundPlayer
    ): MeterSoundPlayer = impl
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [TimeModule::class]
)
object TestTimeModule {

    @Provides
    @Singleton
    fun provideMutableTestClock(): MutableTestClock = MutableTestClock()

    @Provides
    @Singleton
    fun bindClock(clock: MutableTestClock): Clock = clock
}
