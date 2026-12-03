package com.platter.music.data.local

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlinx.coroutines.Dispatchers

fun createDesktopPlatterDatabase(dbFile: File): PlatterDatabase {
    dbFile.parentFile?.mkdirs()
    return Room.databaseBuilder<PlatterDatabase>(
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(*PlatterDatabase.allMigrations())
        .build()
}
