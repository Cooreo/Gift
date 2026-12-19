package com.cooreo.gift.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PeriodEntity::class,
        DayLogEntity::class,
        CustomSymptomEntity::class,
        ImportRecordEntity::class,
        RawImportEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class GiftDatabase : RoomDatabase() {
    abstract fun giftDao(): GiftDao

    companion object {
        private const val DATABASE_NAME = "gift-private.db"

        /** Version 1 contains periods and day logs; version 2 adds import provenance and custom symptoms. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_symptoms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_symptoms_label` ON `custom_symptoms` (`label`)")
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `import_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceName` TEXT NOT NULL, `importedAt` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `periodsCount` INTEGER NOT NULL, `logsCount` INTEGER NOT NULL)",
                )
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_records_contentHash` ON `import_records` (`contentHash`)")
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `raw_import` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentHash` TEXT NOT NULL, `entryName` TEXT NOT NULL, `recordIndex` INTEGER NOT NULL, `fields` TEXT NOT NULL, `payload` TEXT NOT NULL)",
                )
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_raw_import_contentHash_entryName_recordIndex` ON `raw_import` (`contentHash`, `entryName`, `recordIndex`)")
            }
        }

        @Volatile
        private var instance: GiftDatabase? = null

        fun getInstance(context: Context): GiftDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                GiftDatabase::class.java,
                DATABASE_NAME,
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
