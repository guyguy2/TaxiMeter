package com.happypuppy.taximeter.di

import com.happypuppy.taximeter.services.AndroidTripServiceController
import com.happypuppy.taximeter.services.MeterSoundPlayer
import com.happypuppy.taximeter.services.SoundPoolMeterSoundPlayer
import com.happypuppy.taximeter.services.TripServiceController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ServiceModule {

    @Binds
    @Singleton
    abstract fun bindTripServiceController(
        controller: AndroidTripServiceController
    ): TripServiceController

    @Binds
    @Singleton
    abstract fun bindMeterSoundPlayer(
        player: SoundPoolMeterSoundPlayer
    ): MeterSoundPlayer
}
