package com.happypuppy.taximeter.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 6,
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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rebuild trip_history rather than ALTER TABLE DROP COLUMN for SQLite 3.32 (API 31).
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trip_history_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cityId` INTEGER NOT NULL,
                        `startTime` INTEGER NOT NULL,
                        `endTime` INTEGER,
                        `totalDistance` REAL NOT NULL,
                        `totalDuration` INTEGER NOT NULL,
                        `totalFare` REAL NOT NULL,
                        `startLatitude` REAL NOT NULL,
                        `startLongitude` REAL NOT NULL,
                        `endLatitude` REAL,
                        `endLongitude` REAL,
                        `baseFare` REAL NOT NULL DEFAULT 0.0,
                        `distanceFare` REAL NOT NULL DEFAULT 0.0,
                        `waitingFare` REAL NOT NULL DEFAULT 0.0,
                        `surchargesFare` REAL NOT NULL DEFAULT 0.0,
                        `surchargesDetail` TEXT NOT NULL DEFAULT '',
                        `actualPaidAmount` REAL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `trip_history_new` (
                        `id`, `cityId`, `startTime`, `endTime`, `totalDistance`, `totalDuration`,
                        `totalFare`, `startLatitude`, `startLongitude`, `endLatitude`, `endLongitude`,
                        `baseFare`, `distanceFare`, `waitingFare`, `surchargesFare`,
                        `surchargesDetail`, `actualPaidAmount`
                    )
                    SELECT
                        `id`, `cityId`, `startTime`, `endTime`, `totalDistance`, `totalDuration`,
                        `totalFare`, `startLatitude`, `startLongitude`, `endLatitude`, `endLongitude`,
                        0.0, 0.0, 0.0, 0.0, '', NULL
                    FROM `trip_history`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `trip_history`")
                db.execSQL("ALTER TABLE `trip_history_new` RENAME TO `trip_history`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_history_cityId` ON `trip_history` (`cityId`)")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
    }
}
