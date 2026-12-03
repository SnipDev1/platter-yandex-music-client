package com.platter.music.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        CrateEntity::class,
        CrateTrackCrossRef::class,
        OfflineFileEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class PlatterDatabase : RoomDatabase() {
    abstract fun dao(): PlatterDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN artistsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN isPopular INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE crates ADD COLUMN isPopular INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE crates ADD COLUMN isLiked INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): PlatterDatabase = Room.databaseBuilder(
            context.applicationContext,
            PlatterDatabase::class.java,
            "platter_cache.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }
}
