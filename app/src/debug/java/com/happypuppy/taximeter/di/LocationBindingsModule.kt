package com.happypuppy.taximeter.di

import com.happypuppy.taximeter.services.DebugLocationController
import com.happypuppy.taximeter.services.DebugLocationProvider
import com.happypuppy.taximeter.services.LocationProvider
import com.happypuppy.taximeter.services.LocationService
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Debug builds: the ViewModel talks to a simulating decorator around the real provider. */
@Module
@InstallIn(SingletonComponent::class)
abstract class LocationBindingsModule {

    @Binds
    abstract fun bindLocationProvider(impl: DebugLocationProvider): LocationProvider

    @Binds
    abstract fun bindDebugLocationController(impl: DebugLocationProvider): DebugLocationController

    companion object {
        @Provides
        @Singleton
        fun provideDebugLocationProvider(real: LocationService): DebugLocationProvider =
            DebugLocationProvider(real)
    }
}
