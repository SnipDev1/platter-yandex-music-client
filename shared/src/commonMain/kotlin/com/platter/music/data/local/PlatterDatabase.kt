package com.platter.music.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Database(
    entities = [
        TrackEntity::class,
        CrateEntity::class,
        CrateTrackCrossRef::class,
        OfflineFileEntity::class,
        PlayEventEntity::class,
        TrackLyricsEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
@ConstructedBy(PlatterDatabaseConstructor::class)
abstract class PlatterDatabase : RoomDatabase() {
    abstract fun dao(): PlatterDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tracks ADD COLUMN artistsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tracks ADD COLUMN isPopular INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE tracks ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE crates ADD COLUMN isPopular INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE crates ADD COLUMN isLiked INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS play_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        trackId TEXT NOT NULL,
                        albumId TEXT,
                        playedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_playedAtMs ON play_events (playedAtMs)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_trackId ON play_events (trackId)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE play_events ADD COLUMN artistsJson TEXT NOT NULL DEFAULT '[]'")
                connection.execSQL("ALTER TABLE play_events ADD COLUMN coverUri TEXT")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE play_events ADD COLUMN playId TEXT NOT NULL DEFAULT ''")
                connection.execSQL("ALTER TABLE play_events ADD COLUMN listenedMs INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE play_events ADD COLUMN syncedToCloud INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("UPDATE play_events SET playId = 'legacy-' || id WHERE playId = ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_isLiked ON tracks (isLiked)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_isDisliked ON tracks (isDisliked)")
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_play_events_syncedToCloud_playedAtMs ON play_events (syncedToCloud, playedAtMs)",
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE crates ADD COLUMN year INTEGER")
                connection.execSQL("ALTER TABLE crates ADD COLUMN releaseDate TEXT")
                connection.execSQL("ALTER TABLE offline_files ADD COLUMN coverPath TEXT")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS track_lyrics (
                        trackId TEXT NOT NULL PRIMARY KEY,
                        isSynced INTEGER NOT NULL,
                        linesJson TEXT NOT NULL,
                        fullText TEXT NOT NULL,
                        source TEXT,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_crates_sortOrder ON crates (sortOrder)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_crates_type_isLiked ON crates (type, isLiked)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_crate_tracks_trackId ON crate_tracks (trackId)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_offline_files_coverPath ON offline_files (coverPath)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tracks ADD COLUMN localUri TEXT")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_playId ON play_events (playId)")
            }
        }

        fun allMigrations(): Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
        )
    }
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object PlatterDatabaseConstructor : RoomDatabaseConstructor<PlatterDatabase> {
    override fun initialize(): PlatterDatabase
}
