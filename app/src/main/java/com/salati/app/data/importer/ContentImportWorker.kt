package com.salati.app.data.importer

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.salati.app.SalatiApp

/** One-time background import of the bundled Quran and Hadith content (not time critical). */
class ContentImportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val importer = (applicationContext as SalatiApp).container.contentImporter
        return try {
            importer.importAll { progress -> setProgress(workDataOf(KEY_PROGRESS to progress)) }
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Content import failed", e)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val UNIQUE_NAME = "content_import"
        const val KEY_PROGRESS = "progress"
        private const val TAG = "ContentImport"

        fun enqueue(context: Context, replace: Boolean = false) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ContentImportWorker>().build(),
            )
        }
    }
}
