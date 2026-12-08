package com.salati.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

/** جدولة منبّه الأذان القادم (منبّه واحد فقط في كل مرة، ويعيد جدولة نفسه بعد كل أذان) */
object AdhanScheduler {
    const val ACTION_ADHAN = "com.salati.app.ADHAN"
    const val ACTION_RESTORE = "com.salati.app.RESTORE"
    private val FIVE = intArrayOf(PrayerCalc.FAJR, PrayerCalc.DHUHR, PrayerCalc.ASR, PrayerCalc.MAGHRIB, PrayerCalc.ISHA)

    fun pi(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, MuteReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = pi(ctx, ACTION_ADHAN, 100)
        am.cancel(p)
        val mute = Prefs.muteOn(ctx)
        val notify = Prefs.notifyOn(ctx)
        if (!mute && !notify) return
        val now = System.currentTimeMillis()
        for (dayOff in 0..1) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_MONTH, dayOff)
            val t = Prayer.timesFor(ctx, cal)
            for (i in FIVE) {
                if (t[i] <= now + 5_000) continue
                if (!notify && !Prefs.mutePrayer(ctx, i)) continue
                Prefs.sp(ctx).edit().putInt("next_prayer", i).putLong("next_at", t[i]).apply()
                setExact(ctx, am, t[i], p)
                return
            }
        }
    }

    fun scheduleRestore(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        setExact(ctx, am, at, pi(ctx, ACTION_RESTORE, 101))
    }

    fun cancelRestore(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, ACTION_RESTORE, 101))
    }

    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false
    }

    private fun setExact(ctx: Context, am: AlarmManager, at: Long, p: PendingIntent) {
        try {
            if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        }
    }
}

/** كتم الجوال واسترجاع وضعه السابق */
object Muter {
    fun hasDndAccess(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted ?: false

    fun isMuted(ctx: Context) = Prefs.sp(ctx).getBoolean("muted_by_app", false)
    fun restoreAt(ctx: Context) = Prefs.sp(ctx).getLong("restore_at", 0L)

    /** prayer = -1 للتجربة */
    fun mute(ctx: Context, prayer: Int, minutesOverride: Int?) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val sp = Prefs.sp(ctx)
        if (!isMuted(ctx)) sp.edit().putInt("saved_ringer", am.ringerMode).apply()

        var applied = -1
        if (am.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            applied = AudioManager.RINGER_MODE_SILENT
        } else {
            val targets = if (hasDndAccess(ctx))
                listOf(AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE)
            else listOf(AudioManager.RINGER_MODE_VIBRATE)
            for (t in targets) {
                try {
                    am.ringerMode = t
                    applied = t
                    break
                } catch (_: Exception) {
                }
            }
        }

        val friday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val minutes = minutesOverride
            ?: if (prayer == PrayerCalc.DHUHR && friday) Prefs.muteFri(ctx) else Prefs.muteMin(ctx)
        val until = System.currentTimeMillis() + minutes * 60_000L
        sp.edit().putBoolean("muted_by_app", true).putInt("applied_ringer", applied)
            .putLong("restore_at", until).apply()
        AdhanScheduler.scheduleRestore(ctx, until)
        Notify.muted(ctx, prayer, until, applied)
    }

    fun restore(ctx: Context) {
        val sp = Prefs.sp(ctx)
        AdhanScheduler.cancelRestore(ctx)
        if (!isMuted(ctx)) return
        val saved = sp.getInt("saved_ringer", AudioManager.RINGER_MODE_NORMAL)
        val applied = sp.getInt("applied_ringer", -1)
        val am = ctx.getSystemService(AudioManager::class.java)
        // لا نغيّر شيئاً إذا المستخدم غيّر الوضع بنفسه أثناء الكتم
        if (am != null && applied != -1 && applied != saved && am.ringerMode == applied) {
            try { am.ringerMode = saved } catch (_: Exception) {}
        }
        sp.edit().putBoolean("muted_by_app", false).apply()
        Notify.cancel(ctx)
    }
}

object Notify {
    private const val CH = "adhan"
    private const val ID = 7

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CH) == null) {
            val ch = NotificationChannel(CH, "تنبيهات الأذان", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null)
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun builder(ctx: Context, title: String, body: String) =
        NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(C.GREEN)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)

    fun muted(ctx: Context, prayer: Int, until: Long, applied: Int) {
        val title = if (prayer in 0..5) "حان الآن وقت صلاة ${PrayerCalc.NAMES[prayer]}" else "تجربة الكتم"
        val body = when (applied) {
            AudioManager.RINGER_MODE_SILENT -> "🔕 تم كتم الجوال حتى ${Fmt.time(until)}"
            AudioManager.RINGER_MODE_VIBRATE ->
                "📳 تم تحويل الجوال للاهتزاز حتى ${Fmt.time(until)} — للكتم الكامل امنح صلاحية «عدم الإزعاج» من الإعدادات"
            else -> "تعذّر كتم الجوال — امنح صلاحية «عدم الإزعاج» من إعدادات التطبيق"
        }
        val unmute = AdhanScheduler.pi(ctx, AdhanScheduler.ACTION_RESTORE, 102)
        val n = builder(ctx, title, body)
            .setOngoing(applied != -1)
            .addAction(0, "إلغاء الكتم الآن", unmute)
            .build()
        post(ctx, n)
    }

    fun adhan(ctx: Context, prayer: Int) {
        post(ctx, builder(ctx, "حان الآن وقت صلاة ${PrayerCalc.NAMES[prayer]}", "حيّ على الصلاة، حيّ على الفلاح").build())
    }

    @SuppressLint("MissingPermission")
    private fun post(ctx: Context, n: android.app.Notification) {
        channel(ctx)
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(ctx).notify(ID, n)
    }

    fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID)
}

class MuteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            AdhanScheduler.ACTION_ADHAN -> {
                val sp = Prefs.sp(ctx)
                val p = sp.getInt("next_prayer", PrayerCalc.DHUHR)
                val at = sp.getLong("next_at", 0L)
                val late = System.currentTimeMillis() - at
                if (late < 15 * 60_000L) {
                    if (Prefs.muteOn(ctx) && Prefs.mutePrayer(ctx, p)) Muter.mute(ctx, p, null)
                    else if (Prefs.notifyOn(ctx)) Notify.adhan(ctx, p)
                }
                AdhanScheduler.schedule(ctx)
            }
            AdhanScheduler.ACTION_RESTORE -> Muter.restore(ctx)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Muter.isMuted(ctx)) {
            val at = Muter.restoreAt(ctx)
            if (at <= System.currentTimeMillis()) Muter.restore(ctx)
            else AdhanScheduler.scheduleRestore(ctx, at)
        }
        AdhanScheduler.schedule(ctx)
    }
}
