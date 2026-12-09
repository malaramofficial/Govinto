package com.aistudio.govinto.vendor.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [UserSession::class, Shop::class, ShopProduct::class, VendorOrder::class],
    version = 2,
    exportSchema = false
)
abstract class VendorAppDatabase : RoomDatabase() {
    abstract fun vendorDao(): VendorDao

    companion object {
        @Volatile
        private var INSTANCE: VendorAppDatabase? = null

        /**
         * v1 -> v2: service-area gate. Adds the shop's registered GPS point
         * and delivery radius to `shops` (new columns only — old rows keep
         * working, with NULL location until the shopkeeper saves one).
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN shopLat REAL")
                db.execSQL("ALTER TABLE shops ADD COLUMN shopLng REAL")
                db.execSQL("ALTER TABLE shops ADD COLUMN deliveryRadiusKm REAL NOT NULL DEFAULT 8.0")
            }
        }

        fun getDatabase(context: Context): VendorAppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VendorAppDatabase::class.java,
                    "govinto_vendor_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
