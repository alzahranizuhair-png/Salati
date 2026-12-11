package com.salati.app.data.importer

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.salati.app.data.settings.RuntimeStateStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

sealed interface ContentState {
    data object Ready : ContentState
    data class Importing(val progress: Float) : ContentState
    data object Failed : ContentState
}

/** Exposes whether the offline Quran/Hadith database is ready, for the UI. */
class ContentReadiness(private val context: Context, runtime: RuntimeStateStore) {

    val state: Flow<ContentState> = combine(
        runtime.importedContentVersion,
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(ContentImportWorker.UNIQUE_NAME),
    ) { version, infos ->
        if (version >= ContentImporter.CONTENT_VERSION) {
            ContentState.Ready
        } else {
            val info = infos.lastOrNull()
            when (info?.state) {
                WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> ContentState.Failed
                else -> ContentState.Importing(info?.progress?.getFloat(ContentImportWorker.KEY_PROGRESS, 0f) ?: 0f)
            }
        }
    }.distinctUntilChanged()

    fun retry() = ContentImportWorker.enqueue(context, replace = true)
}
