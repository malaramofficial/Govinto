package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserSession::class,
        Listing::class,
        ChatMessage::class,
        Shop::class,
        ShopProduct::class,
        CustomerOrder::class
    ],
    version = 13,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun goVintoDao(): GoVintoDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v3 -> v4: price String -> pricePaise Long (paise, so Rs 99.50 stays exact),
         * chat_messages gains listingCloudId / senderUid / cloudId columns.
         * No user data is deleted (the old fallbackToDestructiveMigration is gone).
         *
         * The CREATE TABLE statements below must match the schema Room generates
         * from the entities exactly (column order, types and DEFAULTs) — Room
         * validates the migrated schema on open. Verify once on a device that
         * still has a v3 database before shipping this to existing users.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE listings_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        category TEXT NOT NULL,
                        titleEn TEXT NOT NULL,
                        titleHi TEXT NOT NULL,
                        pricePaise INTEGER NOT NULL DEFAULT 0,
                        descEn TEXT NOT NULL,
                        descHi TEXT NOT NULL,
                        sellerNameEn TEXT NOT NULL,
                        sellerNameHi TEXT NOT NULL,
                        sellerRating REAL NOT NULL DEFAULT 0.0,
                        isSold INTEGER NOT NULL DEFAULT 0,
                        isUploadedByUser INTEGER NOT NULL DEFAULT 0,
                        imageResName TEXT NOT NULL DEFAULT '',
                        customImageUri TEXT NOT NULL DEFAULT '',
                        createdAt INTEGER NOT NULL,
                        cloudId TEXT NOT NULL DEFAULT '',
                        ownerUid TEXT NOT NULL DEFAULT ''
                    )"""
                )
                db.execSQL(
                    """INSERT INTO listings_new (id, category, titleEn, titleHi, pricePaise, descEn, descHi,
                        sellerNameEn, sellerNameHi, sellerRating, isSold, isUploadedByUser, imageResName,
                        customImageUri, createdAt, cloudId, ownerUid)
                       SELECT id, category, titleEn, titleHi,
                        CAST(price AS INTEGER) * 100,
                        descEn, descHi, sellerNameEn, sellerNameHi, sellerRating, isSold,
                        isUploadedByUser, imageResName, customImageUri, createdAt, cloudId, ownerUid
                       FROM listings"""
                )
                db.execSQL("DROP TABLE listings")
                db.execSQL("ALTER TABLE listings_new RENAME TO listings")
                db.execSQL("CREATE UNIQUE INDEX index_listings_cloudId ON listings (cloudId)")

                db.execSQL(
                    """CREATE TABLE chat_messages_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        listingId INTEGER NOT NULL,
                        listingCloudId TEXT NOT NULL DEFAULT '',
                        sender TEXT NOT NULL,
                        senderUid TEXT NOT NULL DEFAULT '',
                        messageText TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        cloudId TEXT NOT NULL DEFAULT ''
                    )"""
                )
                db.execSQL(
                    """INSERT INTO chat_messages_new (id, listingId, listingCloudId, sender, senderUid,
                        messageText, timestamp, cloudId)
                       SELECT id, listingId, '', sender, '', messageText, timestamp, 'legacy_' || id
                       FROM chat_messages"""
                )
                db.execSQL("DROP TABLE chat_messages")
                db.execSQL("ALTER TABLE chat_messages_new RENAME TO chat_messages")
                db.execSQL("CREATE UNIQUE INDEX index_chat_messages_cloudId ON chat_messages (cloudId)")
            }
        }

        /**
         * v4 -> v5: shop ordering arrives. Adds three NEW tables (shops,
         * shop_products, customer_orders) — no existing table is touched, so
         * old listings and chat history are preserved exactly.
         * The CREATE TABLE statements must match the schema Room generates
         * from Shop / ShopProduct / CustomerOrder exactly.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE shops (
                        shopId TEXT NOT NULL PRIMARY KEY,
                        ownerUid TEXT NOT NULL DEFAULT '',
                        name TEXT NOT NULL DEFAULT '',
                        ownerName TEXT NOT NULL DEFAULT '',
                        ownerPhone TEXT NOT NULL DEFAULT '',
                        area TEXT NOT NULL DEFAULT '',
                        address TEXT NOT NULL DEFAULT '',
                        category TEXT NOT NULL DEFAULT 'General Store',
                        isOpen INTEGER NOT NULL DEFAULT 1,
                        createdAt INTEGER NOT NULL
                    )"""
                )
                db.execSQL(
                    """CREATE TABLE shop_products (
                        productId TEXT NOT NULL PRIMARY KEY,
                        shopId TEXT NOT NULL DEFAULT '',
                        nameEn TEXT NOT NULL DEFAULT '',
                        nameHi TEXT NOT NULL DEFAULT '',
                        pricePaise INTEGER NOT NULL DEFAULT 0,
                        unit TEXT NOT NULL DEFAULT '',
                        stock INTEGER NOT NULL DEFAULT 0,
                        imageUrl TEXT NOT NULL DEFAULT '',
                        available INTEGER NOT NULL DEFAULT 1,
                        createdAt INTEGER NOT NULL
                    )"""
                )
                db.execSQL("CREATE INDEX index_shop_products_shopId ON shop_products (shopId)")
                db.execSQL(
                    """CREATE TABLE customer_orders (
                        orderId TEXT NOT NULL PRIMARY KEY,
                        shopId TEXT NOT NULL DEFAULT '',
                        shopName TEXT NOT NULL DEFAULT '',
                        customerUid TEXT NOT NULL DEFAULT '',
                        customerName TEXT NOT NULL DEFAULT '',
                        customerPhone TEXT NOT NULL DEFAULT '',
                        customerAddress TEXT NOT NULL DEFAULT '',
                        itemsJson TEXT NOT NULL DEFAULT '[]',
                        subtotalPaise INTEGER NOT NULL DEFAULT 0,
                        deliveryFeePaise INTEGER NOT NULL DEFAULT 0,
                        totalPaise INTEGER NOT NULL DEFAULT 0,
                        paymentMethod TEXT NOT NULL DEFAULT 'COD',
                        status TEXT NOT NULL DEFAULT 'PLACED',
                        pickupOtp TEXT NOT NULL DEFAULT '',
                        deliveryOtp TEXT NOT NULL DEFAULT '',
                        createdAt INTEGER NOT NULL
                    )"""
                )
            }
        }

        /**
         * v5 -> v6: service-area gate. Adds the shop's registered GPS point
         * and delivery radius to `shops` (new columns only — old rows keep
         * working, with NULL location = legacy path until the vendor app
         * saves a location). The v4->v5 CREATE TABLE above is untouched:
         * a v4 database runs MIGRATION_4_5 first, then this one.
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN shopLat REAL")
                db.execSQL("ALTER TABLE shops ADD COLUMN shopLng REAL")
                db.execSQL("ALTER TABLE shops ADD COLUMN deliveryRadiusKm REAL NOT NULL DEFAULT 8.0")
            }
        }

        /**
         * v6 -> v7 (round-3): shops.nameHi (order doc shopNameHi), orders.riderName
         * (show assigned rider), user_session.uid (auth reconciliation / privacy).
         * New columns with defaults only — no data loss.
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN nameHi TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customer_orders ADD COLUMN riderName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_session ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v7 -> v8 (store-review fix): shops.productCount (hide empty/test
         * shops from Home), shops.isDemoShop (reviewer demo shop),
         * shops.isApproved (explicit false hides a shop). New columns with
         * defaults only — cached shops re-sync from Firestore on launch.
         */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN productCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE shops ADD COLUMN isDemoShop INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE shops ADD COLUMN isApproved INTEGER NOT NULL DEFAULT 1")
            }
        }

        /**
         * v8 -> v9 (polish): customer_orders.pickedUpAt — when the rider
         * picked the order up, so the customer app can run the honest
         * 30-minute countdown from pickup. 0 = not recorded yet.
         */
        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customer_orders ADD COLUMN pickedUpAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v9 -> v10 (professional order page): customer_orders.riderPhone —
         * assigned rider ka mobile, jab rider side order par likhe. Blank
         * matlab call button nahi dikhega.
         */
        // (MIGRATION_9_10 neeche hai; v10 -> v11 usse pehle rakha hai
        // taaki naya migration upar dikhe.)
        /**
         * v10 -> v11: customer_orders.smallOrderFeePaise — order card par
         * checkout jaisa alag breakup (delivery + chhota-order shulk).
         */
        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customer_orders ADD COLUMN smallOrderFeePaise INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v11 -> v12 (Flipkart-style cards): shop_products.mrpPaise /
         * rating / ratingCount — kata MRP, % off aur rating goli sirf
         * asal data par. New columns with defaults only.
         */
        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shop_products ADD COLUMN mrpPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE shop_products ADD COLUMN rating REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE shop_products ADD COLUMN ratingCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v12 -> v13 (dukaan photo + kilo-bhaav): shops.photoUrl,
         * shop_products.priceType — naye column default ke saath,
         * purana data jaisa tha waisa.
         */
        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN photoUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE shop_products ADD COLUMN priceType TEXT NOT NULL DEFAULT 'packet'")
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customer_orders ADD COLUMN riderPhone TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "govinto_database"
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
