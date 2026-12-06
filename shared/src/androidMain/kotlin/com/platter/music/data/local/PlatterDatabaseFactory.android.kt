package com.platter.music.data.local

import android.content.Context
import androidx.room.Room

fun createAndroidPlatterDatabase(context: Context): PlatterDatabase {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath("platter_cache.db")
    return Room.databaseBuilder<PlatterDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
        factory = { PlatterDatabaseConstructor.initialize() },
    )
        .addMigrations(*PlatterDatabase.allMigrations())
        .build()
}
