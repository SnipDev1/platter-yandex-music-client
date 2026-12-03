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
        PlayEventEntity::class,
    ],
    version = 6,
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

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS play_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        trackId TEXT NOT NULL,
                        albumId TEXT,
                        playedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_playedAtMs ON play_events (playedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_trackId ON play_events (trackId)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE play_events ADD COLUMN artistsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE play_events ADD COLUMN coverUri TEXT")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE play_events ADD COLUMN playId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE play_events ADD COLUMN listenedMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE play_events ADD COLUMN syncedToCloud INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE play_events SET playId = 'legacy-' || id WHERE playId = ''")
            }
        }

        fun create(context: Context): PlatterDatabase = Room.databaseBuilder(
            context.applicationContext,
            PlatterDatabase::class.java,
            "platter_cache.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
    }
}
