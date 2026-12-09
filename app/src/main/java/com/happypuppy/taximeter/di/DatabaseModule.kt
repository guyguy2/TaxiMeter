package com.happypuppy.taximeter.di

import android.content.Context
import androidx.room.Room
import com.happypuppy.taximeter.BuildConfig
import com.happypuppy.taximeter.data.database.TaxiMeterDatabase
import com.happypuppy.taximeter.data.database.dao.ActiveTripSnapshotDao
import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    
    @Provides
    @Singleton
    fun provideTaxiMeterDatabase(@ApplicationContext context: Context): TaxiMeterDatabase {
        val builder = Room.databaseBuilder(
            context,
            TaxiMeterDatabase::class.java,
            TaxiMeterDatabase.DATABASE_NAME
        )
            .addCallback(TaxiMeterDatabase.getDatabaseCallback())
            .addMigrations(*TaxiMeterDatabase.MIGRATIONS)

        if (BuildConfig.DEBUG) {
            builder.fallbackToDestructiveMigration(dropAllTables = true)
        }

        return builder.build()
    }
    
    @Provides
    fun provideCityPricingDao(database: TaxiMeterDatabase): CityPricingDao {
        return database.cityPricingDao()
    }
    
    @Provides
    fun provideSurchargeDao(database: TaxiMeterDatabase): SurchargeDao {
        return database.surchargeDao()
    }
    
    @Provides
    fun provideTripHistoryDao(database: TaxiMeterDatabase): TripHistoryDao {
        return database.tripHistoryDao()
    }

    @Provides
    fun provideActiveTripSnapshotDao(database: TaxiMeterDatabase): ActiveTripSnapshotDao {
        return database.activeTripSnapshotDao()
    }
}