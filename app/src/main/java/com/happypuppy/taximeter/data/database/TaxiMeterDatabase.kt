package com.happypuppy.taximeter.data.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.happypuppy.taximeter.BuildConfig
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
    version = 5,
    exportSchema = true
)
@TypeConverters(TaxiMeterTypeConverters::class)
abstract class TaxiMeterDatabase : RoomDatabase() {
    abstract fun cityPricingDao(): CityPricingDao
    abstract fun surchargeDao(): SurchargeDao
    abstract fun tripHistoryDao(): TripHistoryDao
    abstract fun activeTripSnapshotDao(): ActiveTripSnapshotDao

    companion object {
        const val DATABASE_NAME = "taxi_meter_database"

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_history_cityId` ON `trip_history` (`cityId`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `latitude` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `longitude` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `includedInitialDistanceMeters` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `isUserEdited` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `sourceUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `city_pricing` ADD COLUMN `verifiedOn` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4, MIGRATION_4_5)

        fun getDatabaseCallback(): Callback {
            return object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    if (BuildConfig.DEBUG) {
                        Log.d("TaxiMeterDatabase", "Database onCreate called, prepopulating...")
                    }
                    prepopulateDatabase(db)
                }
            }
        }

        private fun prepopulateDatabase(db: SupportSQLiteDatabase) {
            val currentTime = System.currentTimeMillis()
            val cityIdsByName = mutableMapOf<String, Long>()

            DefaultCityRates.cities(currentTime).forEach { city ->
                val values = ContentValues().apply {
                    put("cityName", city.cityName)
                    put("countryCode", city.countryCode)
                    put("isActive", if (city.isActive) 1 else 0)
                    put("currency", city.currency)
                    put("baseFare", city.baseFare)
                    put("perMileRate", city.perMileRate)
                    put("perKmRate", city.perKmRate)
                    put("perMinuteWait", city.perMinuteWait)
                    put("minimumFare", city.minimumFare)
                    put("distanceUnit", city.distanceUnit.name)
                    put("speedThreshold", city.speedThreshold)
                    put("createdAt", city.createdAt)
                    put("updatedAt", city.updatedAt)
                }
                val rowId = db.insert("city_pricing", SQLiteDatabase.CONFLICT_REPLACE, values)
                if (rowId > 0) {
                    cityIdsByName[city.cityName] = rowId
                }
            }

            DefaultCityRates.surcharges().forEach { surcharge ->
                val cityId = cityIdsByName[surcharge.cityName] ?: return@forEach
                val values = ContentValues().apply {
                    put("cityId", cityId)
                    put("name", surcharge.name)
                    put("type", surcharge.type.name)
                    put("value", surcharge.value)
                    if (surcharge.startTime != null) put("startTime", surcharge.startTime) else putNull("startTime")
                    if (surcharge.endTime != null) put("endTime", surcharge.endTime) else putNull("endTime")
                    if (surcharge.daysOfWeek != null) put("daysOfWeek", surcharge.daysOfWeek) else putNull("daysOfWeek")
                    put("isActive", if (surcharge.isActive) 1 else 0)
                }
                db.insert("surcharges", SQLiteDatabase.CONFLICT_REPLACE, values)
            }
            if (BuildConfig.DEBUG) {
                Log.d("TaxiMeterDatabase", "Inserted ${cityIdsByName.size} cities and baseline surcharges")
            }
        }
    }
}
