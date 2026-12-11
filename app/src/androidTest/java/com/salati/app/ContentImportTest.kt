package com.salati.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.salati.app.data.db.SalatiDatabase
import com.salati.app.data.importer.ContentImporter
import com.salati.app.data.settings.RuntimeStateStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes

/** Integration test: imports the real bundled assets into an in-memory database. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ContentImportTest {

    @Test
    fun importsWholeQuranAndBukhari() = runTest(timeout = 5.minutes) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SalatiDatabase::class.java).build()
        val runtime = RuntimeStateStore(context)
        runtime.setImportedContentVersion(0)
        val importer = ContentImporter(context, db, runtime)

        importer.importAll()

        assertEquals(114, db.quranDao().surahs().first().size)
        assertEquals(ContentImporter.EXPECTED_AYAHS, db.quranDao().ayahCount())
        assertEquals(7, db.quranDao().ayahs(1).first().size)
        assertTrue(db.quranDao().ayahs(2).first()[254].tafsir.isNotBlank()) // Ayat al-Kursi
        assertTrue(db.hadithDao().hadithCount() > 7000)
        assertTrue(importer.isUpToDate())
        db.close()
    }
}
