package com.salati.app.domain.sound

import com.salati.app.domain.model.SilenceStrategy
import kotlinx.serialization.Serializable

/**
 * What Salati changed when it silenced the phone, persisted so it survives
 * process death and reboots.
 */
@Serializable
data class SilenceSession(
    val strategy: SilenceStrategy,
    /** Ringer mode or interruption filter that was active before Salati changed it. */
    val previousValue: Int,
    /** The value Salati applied, used to detect manual changes by the user. */
    val appliedValue: Int,
    val restoreAtEpochMillis: Long,
    val prayerName: String,
)

sealed interface RestoreAction {
    /** Put [value] back (ringer mode or interruption filter, depending on strategy). */
    data class Restore(val value: Int) : RestoreAction
    /** Turn the Salati DND rule off; Android restores the user's own state. */
    data object DeactivateRule : RestoreAction
    /** The user changed the mode manually after Salati silenced the phone: leave it alone. */
    data object LeaveUserChoice : RestoreAction
}

/**
 * Decides how to restore sound safely. Pure logic, unit tested.
 *
 * Rule: only undo our own change. If the current value no longer equals what Salati
 * applied, the user changed it on purpose and we must not override that.
 */
object SoundRestorePolicy {

    fun decide(session: SilenceSession, currentValue: Int): RestoreAction = when (session.strategy) {
        SilenceStrategy.DND_RULE -> RestoreAction.DeactivateRule
        SilenceStrategy.DND_FILTER,
        SilenceStrategy.RINGER_SILENT,
        SilenceStrategy.RINGER_VIBRATE ->
            if (currentValue == session.appliedValue) RestoreAction.Restore(session.previousValue)
            else RestoreAction.LeaveUserChoice
    }

    /**
     * When prayer windows overlap (e.g. a long Maghrib window reaching Isha), keep the
     * original previous state and only extend the restore time.
     */
    fun merge(existing: SilenceSession?, newRestoreAt: Long, prayerName: String): SilenceSession? =
        existing?.copy(
            restoreAtEpochMillis = maxOf(existing.restoreAtEpochMillis, newRestoreAt),
            prayerName = prayerName,
        )

    /** Whether silencing would be a no-op because the phone is already at least that quiet. */
    fun alreadyQuiet(strategy: SilenceStrategy, currentValue: Int, targetValue: Int): Boolean = when (strategy) {
        // Ringer modes: SILENT(0) < VIBRATE(1) < NORMAL(2)
        SilenceStrategy.RINGER_SILENT, SilenceStrategy.RINGER_VIBRATE -> currentValue <= targetValue
        // Interruption filters: ALL(1) < PRIORITY(2) < NONE(3) < ALARMS(4); anything but ALL is already DND
        SilenceStrategy.DND_FILTER -> currentValue != INTERRUPTION_FILTER_ALL && currentValue != INTERRUPTION_FILTER_UNKNOWN
        SilenceStrategy.DND_RULE -> false
    }

    // Mirrors android.app.NotificationManager constants to keep this class platform-free.
    const val INTERRUPTION_FILTER_UNKNOWN = 0
    const val INTERRUPTION_FILTER_ALL = 1
    const val INTERRUPTION_FILTER_PRIORITY = 2
    const val RINGER_MODE_SILENT = 0
    const val RINGER_MODE_VIBRATE = 1
    const val RINGER_MODE_NORMAL = 2
}
