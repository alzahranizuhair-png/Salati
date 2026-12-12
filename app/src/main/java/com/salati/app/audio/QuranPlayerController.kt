package com.salati.app.audio

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.salati.app.domain.model.Reciter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RecitationState(
    val surah: Int = 0,
    val ayah: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val active: Boolean = false,
    val error: Boolean = false,
)

/**
 * UI-side controller for [QuranPlaybackService]. Builds a playlist of single-ayah
 * files so the reader can highlight the ayah being recited.
 */
class QuranPlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private var controller: MediaController? = null

    private val _state = MutableStateFlow(RecitationState())
    val state: StateFlow<RecitationState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = true, isPlaying = false, isBuffering = false) }
        }
    }

    private suspend fun connect(): MediaController = mutex.withLock {
        controller?.takeIf { it.isConnected }?.let { return@withLock it }
        val token = SessionToken(context, ComponentName(context, QuranPlaybackService::class.java))
        val c = MediaController.Builder(context, token).buildAsync().await()
        c.addListener(listener)
        controller = c
        c
    }

    /**
     * Plays ayahs [fromAyah]..[toAyah] of [surah]. Use fromAyah == toAyah for a single ayah.
     */
    fun play(surah: Int, surahName: String, fromAyah: Int, toAyah: Int, reciter: Reciter, repeatEach: Int = 1) {
        scope.launch {
            val c = runCatching { connect() }.getOrElse {
                _state.update { s -> s.copy(error = true) }
                return@launch
            }
            val items = (fromAyah..toAyah).flatMap { ayah -> List(repeatEach.coerceIn(1, 20)) { k -> ayah to k } }.map { (ayah, k) ->
                MediaItem.Builder()
                    .setMediaId("$surah:$ayah:$k")
                    .setUri(reciter.ayahUrl(surah, ayah))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("$surahName · $ayah")
                            .setArtist(reciter.nameArabic)
                            .build(),
                    )
                    .build()
            }
            _state.value = RecitationState(surah = surah, ayah = fromAyah, active = true, isBuffering = true)
            c.setMediaItems(items)
            c.prepare()
            c.play()
        }
    }

    fun togglePause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun stop() {
        controller?.let { c ->
            c.stop()
            c.clearMediaItems()
        }
        _state.value = RecitationState()
    }

    fun clearError() = _state.update { it.copy(error = false) }

    private fun publish(player: Player) {
        val parts = player.currentMediaItem?.mediaId?.split(":")
        val surah = parts?.getOrNull(0)?.toIntOrNull() ?: 0
        val ayah = parts?.getOrNull(1)?.toIntOrNull() ?: 0
        val ended = player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE
        _state.update {
            it.copy(
                surah = surah,
                ayah = ayah,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                active = player.mediaItemCount > 0 && !ended,
                error = if (player.isPlaying) false else it.error,
            )
        }
    }
}
