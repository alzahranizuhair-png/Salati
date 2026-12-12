package com.salati.app.audio

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.salati.app.SalatiApp
import com.salati.app.domain.model.AdhanSound
import com.salati.app.domain.model.Prayer
import com.salati.app.notifications.NotificationHelper

/**
 * Plays the full Adhan as a short-lived foreground service (type mediaPlayback).
 *
 * Audio uses USAGE_ALARM so it follows the alarm volume and is allowed through
 * Salati's own Do Not Disturb rule and the silent ringer, while normal calls and
 * notifications stay silent. Audio focus is requested, so the Adhan does not play
 * over an active phone call.
 */
class AdhanPlaybackService : Service() {

    private var player: ExoPlayer? = null
    private var triedFallback = false
    private val handler = Handler(Looper.getMainLooper())
    private val safetyStop = Runnable { stopPlayback() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val prayer = intent.getStringExtra(EXTRA_PRAYER)?.let { runCatching { Prayer.valueOf(it) }.getOrNull() } ?: Prayer.DHUHR
                val friday = intent.getBooleanExtra(EXTRA_FRIDAY, false)
                val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse) ?: AdhanSoundCatalog.defaultUri(this)
                val notifications = (application as SalatiApp).container.notifications
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.ID_ADHAN,
                    notifications.adhanNotification(prayer, friday),
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
                )
                triedFallback = false
                startPlayback(uri)
                handler.removeCallbacks(safetyStop)
                handler.postDelayed(safetyStop, MAX_PLAY_MS)
            }
            ACTION_STOP -> stopPlayback()
            else -> stopPlayback()
        }
        return START_NOT_STICKY
    }

    @OptIn(UnstableApi::class)
    private fun startPlayback(uri: Uri) {
        player?.release()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_ALARM)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) stopPlayback()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "Adhan playback failed for $uri", error)
                        // A custom file may have been deleted or its permission revoked.
                        if (!triedFallback) {
                            triedFallback = true
                            startPlayback(AdhanSoundCatalog.defaultUri(this@AdhanPlaybackService))
                        } else {
                            stopPlayback()
                        }
                    }
                })
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                play()
            }
    }

    private fun stopPlayback() {
        handler.removeCallbacks(safetyStop)
        player?.release()
        player = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(safetyStop)
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.salati.app.action.PLAY_ADHAN"
        const val ACTION_STOP = "com.salati.app.action.STOP_ADHAN"
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_FRIDAY = "friday"
        private const val TAG = "AdhanPlayback"
        private const val MAX_PLAY_MS = 8 * 60_000L

        /** @return false if the system refused to start the foreground service. */
        fun start(context: Context, prayer: Prayer, sound: AdhanSound, friday: Boolean = false): Boolean {
            val intent = Intent(context, AdhanPlaybackService::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_PRAYER, prayer.name)
                .putExtra(EXTRA_FRIDAY, friday)
                .putExtra(EXTRA_URI, AdhanSoundCatalog.uriFor(context, sound).toString())
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                // e.g. ForegroundServiceStartNotAllowedException if started outside an exempt context.
                Log.e(TAG, "Could not start Adhan service", e)
                false
            }
        }

        /** Preview from settings; uses the same path as a real Adhan. */
        fun preview(context: Context, sound: AdhanSound) { start(context, Prayer.DHUHR, sound) }

        fun stop(context: Context) {
            context.startService(Intent(context, AdhanPlaybackService::class.java).setAction(ACTION_STOP))
        }
    }
}
