package com.salati.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.salati.app.R
import com.salati.app.domain.model.Prayer
import com.salati.app.scheduling.AlarmReceiver
import com.salati.app.ui.MainActivity
import com.salati.app.ui.common.prayerLabelRes

class NotificationHelper(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val adhan = NotificationChannel(CHANNEL_ADHAN, context.getString(R.string.channel_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_adhan_desc)
            setSound(null, null) // audio comes from the playback service
            enableVibration(false)
        }
        val prayer = NotificationChannel(CHANNEL_PRAYER, context.getString(R.string.channel_prayer), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_prayer_desc)
        }
        val silent = NotificationChannel(CHANNEL_SILENT, context.getString(R.string.channel_silent), NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.channel_silent_desc)
            setSound(null, null)
        }
        val fallbackSound = com.salati.app.audio.AdhanSoundCatalog.defaultUri(context)
        val adhanFallback = NotificationChannel(CHANNEL_ADHAN_FALLBACK, context.getString(R.string.channel_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_adhan_desc)
            setSound(
                fallbackSound,
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
        }
        val adhkar = NotificationChannel(CHANNEL_ADHKAR, context.getString(R.string.channel_adhkar), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.channel_adhkar_desc)
        }
        nm.createNotificationChannels(listOf(adhan, prayer, silent, adhanFallback, adhkar))
    }

    /** Used only when Android refuses to start the Adhan service: the channel sound is the Adhan. */
    fun showAdhanFallback(prayer: Prayer, friday: Boolean) {
        val name = context.getString(prayerLabelRes(prayer, friday))
        post(ID_ADHAN, NotificationCompat.Builder(context, CHANNEL_ADHAN_FALLBACK)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_adhan_title, name))
            .setContentText(context.getString(R.string.notif_prayer_time_body, name))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build())
    }

    /** Context adhkar (leaving home, entering the mosque, riding the car ...). Tapping opens the category. */
    fun showAdhkar(notificationId: Int, title: String, body: String, categoryId: Int) {
        val open = PendingIntent.getActivity(
            context, REQ_ADHKAR_BASE + categoryId,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_ADHKAR, categoryId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(notificationId, NotificationCompat.Builder(context, CHANNEL_ADHKAR)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .setContentIntent(open)
            .build())
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun adhanNotification(prayer: Prayer, friday: Boolean): Notification {
        val name = context.getString(prayerLabelRes(prayer, friday))
        val stop = PendingIntent.getService(
            context, REQ_STOP_ADHAN,
            Intent(context, com.salati.app.audio.AdhanPlaybackService::class.java).setAction(com.salati.app.audio.AdhanPlaybackService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_adhan_title, name))
            .setContentText(context.getString(R.string.notif_adhan_body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(openApp())
            .setDeleteIntent(stop)
            .addAction(R.drawable.ic_stat_salati, context.getString(R.string.action_stop_adhan), stop)
            .build()
    }

    fun showPrayerTime(prayer: Prayer, friday: Boolean) {
        val name = context.getString(prayerLabelRes(prayer, friday))
        post(ID_PRAYER, NotificationCompat.Builder(context, CHANNEL_PRAYER)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_adhan_title, name))
            .setContentText(context.getString(R.string.notif_prayer_time_body, name))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build())
    }

    fun showIqama(prayer: Prayer, friday: Boolean) {
        val name = context.getString(prayerLabelRes(prayer, friday))
        post(ID_IQAMA, NotificationCompat.Builder(context, CHANNEL_PRAYER)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_iqama_title, name))
            .setContentText(context.getString(R.string.notif_iqama_body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setTimeoutAfter(15 * 60_000L)
            .setContentIntent(openApp())
            .build())
    }

    fun showPreAlert(prayer: Prayer, friday: Boolean, minutes: Int) {
        val name = context.getString(prayerLabelRes(prayer, friday))
        post(ID_PRE_ALERT, NotificationCompat.Builder(context, CHANNEL_PRAYER)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_pre_alert_title, name, minutes))
            .setContentText(context.getString(R.string.notif_pre_alert_body))
            .setAutoCancel(true)
            .setTimeoutAfter(minutes * 60_000L)
            .setContentIntent(openApp())
            .build())
    }

    fun showSilentActive(prayer: Prayer, friday: Boolean, untilText: String) {
        val name = context.getString(prayerLabelRes(prayer, friday))
        val restore = PendingIntent.getBroadcast(
            context, REQ_RESTORE_NOW,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RESTORE_NOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(ID_SILENT, NotificationCompat.Builder(context, CHANNEL_SILENT)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.notif_silent_title, name))
            .setContentText(context.getString(R.string.silent_active_body, untilText))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp())
            .addAction(R.drawable.ic_stat_salati, context.getString(R.string.restore_now), restore)
            .build())
    }

    fun cancelSilentActive() = manager.cancel(ID_SILENT)

    fun showDndPermissionNeeded() {
        val intent = PendingIntent.getActivity(
            context, REQ_DND_SETTINGS,
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(ID_DND_PERMISSION, NotificationCompat.Builder(context, CHANNEL_PRAYER)
            .setSmallIcon(R.drawable.ic_stat_salati)
            .setContentTitle(context.getString(R.string.perm_dnd))
            .setContentText(context.getString(R.string.notif_permission_dnd))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_permission_dnd)))
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build())
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, REQ_OPEN_APP,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun post(id: Int, notification: Notification) {
        if (!canPost()) return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    companion object {
        const val CHANNEL_ADHAN = "adhan"
        const val CHANNEL_PRAYER = "prayer"
        const val CHANNEL_SILENT = "prayer_silence"
        const val CHANNEL_ADHAN_FALLBACK = "adhan_fallback_v1"
        const val CHANNEL_ADHKAR = "adhkar"
        const val ID_ADHKAR_BASE = 100

        const val ID_ADHAN = 1
        const val ID_PRAYER = 2
        const val ID_IQAMA = 3
        const val ID_PRE_ALERT = 4
        const val ID_SILENT = 5
        const val ID_DND_PERMISSION = 6

        private const val REQ_STOP_ADHAN = 1
        private const val REQ_RESTORE_NOW = 2
        private const val REQ_OPEN_APP = 3
        private const val REQ_DND_SETTINGS = 4
        private const val REQ_ADHKAR_BASE = 1000
    }
}
