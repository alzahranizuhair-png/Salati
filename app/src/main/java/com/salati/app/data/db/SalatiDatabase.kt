package com.salati.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SurahEntity::class,
        AyahEntity::class,
        AyahBookmarkEntity::class,
        HadithBookEntity::class,
        HadithEntity::class,
        HadithFavoriteEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SalatiDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao
    abstract fun hadithDao(): HadithDao

    companion object {
        const val NAME = "salati.db"

        fun create(context: Context): SalatiDatabase =
            Room.databaseBuilder(context.applicationContext, SalatiDatabase::class.java, NAME)
                // Content tables are rebuilt from bundled assets; user data is small.
                // Future schema changes must ship real migrations for the bookmark/favourite tables.
                .build()
    }
}
