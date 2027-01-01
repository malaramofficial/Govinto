package com.aistudio.govinto.vendor.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [UserSession::class, Shop::class, ShopProduct::class, VendorOrder::class, RestockMarker::class],
    version = 4,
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

        /**
         * v2 -> v3: order fee split + rider assignment + restock marker
         * (new columns on vendor_orders) and the local restock_markers
         * table (orders this device restocked whose Firestore marker
         * write is still pending — see RestockMarker).
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN subtotalPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN deliveryFeePaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN deliveryDistanceKm REAL")
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN riderId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE vendor_orders ADD COLUMN stockRestoredAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS restock_markers (orderId TEXT NOT NULL PRIMARY KEY)")
            }
        }

        /** v3 -> v4: dukaan photo + kilo-bhaav (naye column, default ke saath). */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN photoUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE shop_products ADD COLUMN priceType TEXT NOT NULL DEFAULT 'packet'")
            }
        }

        fun getDatabase(context: Context): VendorAppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VendorAppDatabase::class.java,
                    "govinto_vendor_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
