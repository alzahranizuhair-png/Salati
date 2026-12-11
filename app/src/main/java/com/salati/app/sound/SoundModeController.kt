package com.salati.app.sound

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import android.util.Log
import androidx.annotation.RequiresApi
import com.salati.app.R
import com.salati.app.data.settings.RuntimeStateStore
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.sound.RestoreAction
import com.salati.app.domain.sound.SilenceSession
import com.salati.app.domain.sound.SoundRestorePolicy
import com.salati.app.ui.MainActivity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Silences the phone for prayer and restores it afterwards, using only public,
 * permission-gated Android APIs. Never bypasses user or system restrictions:
 *  - Without Do Not Disturb access it falls back to vibrate (allowed for every app).
 *  - It only restores what it changed; manual changes by the user are respected.
 *  - State is persisted, so restoration survives process death and reboot.
 */
class SoundModeController(
    private val context: Context,
    private val runtime: RuntimeStateStore,
) {
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mutex = Mutex()

    fun hasPolicyAccess(): Boolean = notificationManager.isNotificationPolicyAccessGranted

    /** The strategy that can actually be used given permissions and API level. */
    fun effectiveStrategy(requested: SilenceStrategy): SilenceStrategy = when {
        requested == SilenceStrategy.RINGER_VIBRATE -> requested
        !hasPolicyAccess() -> SilenceStrategy.RINGER_VIBRATE
        requested == SilenceStrategy.DND_RULE && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> SilenceStrategy.DND_FILTER
        else -> requested
    }

    /**
     * Starts (or extends) prayer silence until [restoreAtMillis].
     * @return the active session, or null if nothing was changed (phone already quiet / failure).
     */
    suspend fun silence(requested: SilenceStrategy, restoreAtMillis: Long, prayerName: String): SilenceSession? =
        mutex.withLock {
            val existing = runtime.currentSession()
            if (existing != null) {
                val merged = SoundRestorePolicy.merge(existing, restoreAtMillis, prayerName)!!
                runtime.saveSession(merged)
                if (merged.strategy == SilenceStrategy.DND_RULE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { setRuleActive(true) }
                }
                return@withLock merged
            }
            val strategy = effectiveStrategy(requested)
            val session = try {
                apply(strategy, restoreAtMillis, prayerName)
            } catch (e: SecurityException) {
                Log.w(TAG, "Not allowed to apply $strategy, falling back to vibrate", e)
                runCatching { apply(SilenceStrategy.RINGER_VIBRATE, restoreAtMillis, prayerName) }.getOrNull()
            }
            session?.also { runtime.saveSession(it) }
        }

    private suspend fun apply(strategy: SilenceStrategy, restoreAt: Long, prayerName: String): SilenceSession? =
        when (strategy) {
            SilenceStrategy.DND_RULE -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !setRuleActive(true)) null
                else SilenceSession(strategy, 0, 0, restoreAt, prayerName)
            }
            SilenceStrategy.DND_FILTER -> {
                val current = notificationManager.currentInterruptionFilter
                val target = NotificationManager.INTERRUPTION_FILTER_PRIORITY
                if (SoundRestorePolicy.alreadyQuiet(strategy, current, target)) null
                else {
                    notificationManager.setInterruptionFilter(target)
                    SilenceSession(strategy, current, target, restoreAt, prayerName)
                }
            }
            SilenceStrategy.RINGER_SILENT, SilenceStrategy.RINGER_VIBRATE -> {
                val current = audioManager.ringerMode
                val target = if (strategy == SilenceStrategy.RINGER_SILENT) AudioManager.RINGER_MODE_SILENT
                else AudioManager.RINGER_MODE_VIBRATE
                if (SoundRestorePolicy.alreadyQuiet(strategy, current, target)) null
                else {
                    audioManager.ringerMode = target
                    SilenceSession(strategy, current, target, restoreAt, prayerName)
                }
            }
        }

    /** Restores the previous sound mode if a session is active. Safe to call repeatedly. */
    suspend fun restore(): Boolean = mutex.withLock {
        val session = runtime.currentSession() ?: return@withLock false
        val current = when (session.strategy) {
            SilenceStrategy.DND_FILTER -> notificationManager.currentInterruptionFilter
            SilenceStrategy.RINGER_SILENT, SilenceStrategy.RINGER_VIBRATE -> audioManager.ringerMode
            SilenceStrategy.DND_RULE -> 0
        }
        try {
            when (val action = SoundRestorePolicy.decide(session, current)) {
                RestoreAction.DeactivateRule ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setRuleActive(false)
                is RestoreAction.Restore ->
                    if (session.strategy == SilenceStrategy.DND_FILTER) {
                        if (hasPolicyAccess()) notificationManager.setInterruptionFilter(action.value)
                    } else {
                        audioManager.ringerMode = action.value
                    }
                RestoreAction.LeaveUserChoice -> Log.i(TAG, "User changed sound mode manually; leaving it")
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not restore sound mode", e)
        } finally {
            runtime.clearSession()
        }
        true
    }

    /** @return true if the rule state was applied. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun setRuleActive(active: Boolean): Boolean {
        val id = ensureRule() ?: return false
        val state = if (active) Condition.STATE_TRUE else Condition.STATE_FALSE
        val summary = context.getString(R.string.channel_silent)
        notificationManager.setAutomaticZenRuleState(id, Condition(CONDITION_URI, summary, state))
        return true
    }

    /** Creates Salati's automatic DND rule once; recreates it if the user deleted it. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun ensureRule(): String? {
        runtime.zenRuleId()?.let { id ->
            if (notificationManager.getAutomaticZenRule(id) != null) return id
        }
        // Silence calls, messages and notifications; let alarms (Adhan) and media through.
        val policy = ZenPolicy.Builder()
            .disallowAllSounds()
            .allowAlarms(true)
            .allowMedia(true)
            .build()
        val rule = AutomaticZenRule(
            context.getString(R.string.app_name),
            null,
            ComponentName(context, MainActivity::class.java),
            CONDITION_URI,
            policy,
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            true,
        )
        val id = notificationManager.addAutomaticZenRule(rule) ?: return null
        runtime.setZenRuleId(id)
        return id
    }

    private companion object {
        const val TAG = "SoundModeController"
        val CONDITION_URI: Uri = Uri.parse("condition://com.salati.app/prayer")
    }
}
