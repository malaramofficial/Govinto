package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [UserSession::class, Listing::class, ChatMessage::class], version = 4, exportSchema = false)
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

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "govinto_database"
                )
                    .addMigrations(MIGRATION_3_4)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
