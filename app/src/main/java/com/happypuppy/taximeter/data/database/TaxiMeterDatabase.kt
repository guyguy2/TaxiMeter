package com.happypuppy.taximeter.data.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import android.util.Log
import com.happypuppy.taximeter.data.database.dao.ActiveTripSnapshotDao
import com.happypuppy.taximeter.data.database.dao.CityPricingDao
import com.happypuppy.taximeter.data.database.dao.SurchargeDao
import com.happypuppy.taximeter.data.database.dao.TripHistoryDao
import com.happypuppy.taximeter.data.database.entities.ActiveTripSnapshot
import com.happypuppy.taximeter.data.database.entities.CityPricing
import com.happypuppy.taximeter.data.database.entities.Surcharge
import com.happypuppy.taximeter.data.database.entities.TripHistory

@Database(
    entities = [CityPricing::class, Surcharge::class, TripHistory::class, ActiveTripSnapshot::class],
    version = 3,
    exportSchema = false
)
abstract class TaxiMeterDatabase : RoomDatabase() {
    abstract fun cityPricingDao(): CityPricingDao
    abstract fun surchargeDao(): SurchargeDao
    abstract fun tripHistoryDao(): TripHistoryDao
    abstract fun activeTripSnapshotDao(): ActiveTripSnapshotDao

    companion object {
        const val DATABASE_NAME = "taxi_meter_database"
        
        fun getDatabaseCallback(): Callback {
            return object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    Log.d("TaxiMeterDatabase", "Database onCreate called, prepopulating...")
                    prepopulateDatabase(db)
                }
            }
        }
        
        private fun prepopulateDatabase(db: SupportSQLiteDatabase) {
            val currentTime = System.currentTimeMillis()
            Log.d("TaxiMeterDatabase", "Starting database prepopulation...")
            
            val cities = listOf(
                // New York City
                """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare, 
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold, 
                   createdAt, updatedAt) 
                   VALUES ('New York City', 'US', 1, '$', 3.30, 2.50, 1.55, 0.70, 3.30, 'MILE', 
                   12.0, $currentTime, $currentTime)""",
                
                // San Francisco
                """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare, 
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold, 
                   createdAt, updatedAt) 
                   VALUES ('San Francisco', 'US', 0, '$', 3.50, 2.75, 1.71, 0.65, 3.50, 'MILE', 
                   12.0, $currentTime, $currentTime)""",
                
                // London
                """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare, 
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold, 
                   createdAt, updatedAt) 
                   VALUES ('London', 'UK', 0, '£', 3.80, 0, 2.40, 0.40, 3.80, 'KM', 
                   10.0, $currentTime, $currentTime)""",
                
                // Tokyo
                """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare, 
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold, 
                   createdAt, updatedAt) 
                   VALUES ('Tokyo', 'JP', 0, '¥', 500, 0, 420, 50, 500, 'KM', 
                   10.0, $currentTime, $currentTime)""",
                
                // Chicago
                """INSERT INTO city_pricing (cityName, countryCode, isActive, currency, baseFare, 
                   perMileRate, perKmRate, perMinuteWait, minimumFare, distanceUnit, speedThreshold, 
                   createdAt, updatedAt) 
                   VALUES ('Chicago', 'US', 0, '$', 3.25, 2.25, 1.40, 0.42, 3.25, 'MILE', 
                   12.0, $currentTime, $currentTime)"""
            )
            
            cities.forEach { 
                Log.d("TaxiMeterDatabase", "Executing SQL: ${it.take(50)}...")
                db.execSQL(it) 
            }
            Log.d("TaxiMeterDatabase", "Inserted ${cities.size} cities")
            
            // Add sample surcharges
            val surcharges = listOf(
                // NYC Night surcharge
                """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime, 
                   daysOfWeek, isActive) 
                   VALUES (1, 'Night Surcharge', 'FIXED', 1.00, '20:00', '06:00', 
                   '1,2,3,4,5,6,7', 1)""",
                
                // NYC Rush hour surcharge
                """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime, 
                   daysOfWeek, isActive) 
                   VALUES (1, 'Rush Hour', 'FIXED', 2.50, '16:00', '20:00', 
                   '2,3,4,5,6', 1)""",
                
                // SF Airport fee
                """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime, 
                   daysOfWeek, isActive) 
                   VALUES (2, 'Airport Fee', 'FIXED', 5.00, NULL, NULL, 
                   NULL, 1)""",
                
                // Chicago Tech Fee
                """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime, 
                   daysOfWeek, isActive) 
                   VALUES (5, 'Tech Fee', 'FIXED', 0.50, NULL, NULL, 
                   NULL, 1)""",
                
                // Chicago Airport Departure Tax
                """INSERT INTO surcharges (cityId, name, type, value, startTime, endTime, 
                   daysOfWeek, isActive) 
                   VALUES (5, 'Airport Departure Tax', 'FIXED', 4.00, NULL, NULL, 
                   NULL, 1)"""
            )
            
            surcharges.forEach { 
                Log.d("TaxiMeterDatabase", "Executing surcharge SQL: ${it.take(50)}...")
                db.execSQL(it) 
            }
            Log.d("TaxiMeterDatabase", "Inserted ${surcharges.size} surcharges")
            Log.d("TaxiMeterDatabase", "Database prepopulation completed")
        }
    }
}