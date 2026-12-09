package com.happypuppy.taximeter.di

import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.data.preferences.SharedPrefsAppPreferences
import com.happypuppy.taximeter.data.rates.AssetBundledRatesSource
import com.happypuppy.taximeter.data.rates.BundledRatesSource
import com.happypuppy.taximeter.data.repository.CityRepository
import com.happypuppy.taximeter.data.repository.RoomCityRepository
import com.happypuppy.taximeter.data.repository.RoomSurchargeRepository
import com.happypuppy.taximeter.data.repository.RoomTripRepository
import com.happypuppy.taximeter.data.repository.SurchargeRepository
import com.happypuppy.taximeter.data.repository.TripRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindCityRepository(repo: RoomCityRepository): CityRepository

    @Binds
    @Singleton
    abstract fun bindSurchargeRepository(repo: RoomSurchargeRepository): SurchargeRepository

    @Binds
    @Singleton
    abstract fun bindTripRepository(repo: RoomTripRepository): TripRepository

    @Binds
    @Singleton
    abstract fun bindBundledRatesSource(source: AssetBundledRatesSource): BundledRatesSource

    @Binds
    @Singleton
    abstract fun bindAppPreferences(prefs: SharedPrefsAppPreferences): AppPreferences
}
