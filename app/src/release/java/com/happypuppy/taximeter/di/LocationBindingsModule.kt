package com.happypuppy.taximeter.di

import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.LocationProvider
import com.happypuppy.taximeter.services.LocationService
import com.happypuppy.taximeter.services.NoOpDebugLocationController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Release builds: the real provider is used directly and debug control is a no-op. */
@Module
@InstallIn(SingletonComponent::class)
abstract class LocationBindingsModule {

    @Binds
    abstract fun bindLocationProvider(impl: LocationService): LocationProvider

    @Binds
    abstract fun bindDebugLocationController(impl: NoOpDebugLocationController): DebugLocationController
}
