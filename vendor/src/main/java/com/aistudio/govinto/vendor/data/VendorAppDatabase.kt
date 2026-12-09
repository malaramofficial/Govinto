package com.aistudio.govinto.vendor.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [UserSession::class, Shop::class, ShopProduct::class, VendorOrder::class],
    version = 1,
    exportSchema = false
)
abstract class VendorAppDatabase : RoomDatabase() {
    abstract fun vendorDao(): VendorDao

    companion object {
        @Volatile
        private var INSTANCE: VendorAppDatabase? = null

        fun getDatabase(context: Context): VendorAppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VendorAppDatabase::class.java,
                    "govinto_vendor_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
