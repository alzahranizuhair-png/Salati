package com.salati.app.domain

import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.sound.RestoreAction
import com.salati.app.domain.sound.SilenceSession
import com.salati.app.domain.sound.SoundRestorePolicy
import com.salati.app.domain.sound.SoundRestorePolicy.INTERRUPTION_FILTER_ALL
import com.salati.app.domain.sound.SoundRestorePolicy.INTERRUPTION_FILTER_PRIORITY
import com.salati.app.domain.sound.SoundRestorePolicy.RINGER_MODE_NORMAL
import com.salati.app.domain.sound.SoundRestorePolicy.RINGER_MODE_SILENT
import com.salati.app.domain.sound.SoundRestorePolicy.RINGER_MODE_VIBRATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundRestorePolicyTest {

    private fun session(strategy: SilenceStrategy, previous: Int, applied: Int, restoreAt: Long = 1000) =
        SilenceSession(strategy, previous, applied, restoreAt, "DHUHR")

    @Test
    fun restoresPreviousRingerWhenUnchanged() {
        val s = session(SilenceStrategy.RINGER_SILENT, RINGER_MODE_NORMAL, RINGER_MODE_SILENT)
        assertEquals(RestoreAction.Restore(RINGER_MODE_NORMAL), SoundRestorePolicy.decide(s, RINGER_MODE_SILENT))
    }

    @Test
    fun leavesManualChangeAlone() {
        val s = session(SilenceStrategy.RINGER_SILENT, RINGER_MODE_NORMAL, RINGER_MODE_SILENT)
        assertEquals(RestoreAction.LeaveUserChoice, SoundRestorePolicy.decide(s, RINGER_MODE_VIBRATE))
    }

    @Test
    fun restoresInterruptionFilter() {
        val s = session(SilenceStrategy.DND_FILTER, INTERRUPTION_FILTER_ALL, INTERRUPTION_FILTER_PRIORITY)
        assertEquals(RestoreAction.Restore(INTERRUPTION_FILTER_ALL), SoundRestorePolicy.decide(s, INTERRUPTION_FILTER_PRIORITY))
    }

    @Test
    fun zenRuleIsAlwaysJustDeactivated() {
        val s = session(SilenceStrategy.DND_RULE, 0, 0)
        assertEquals(RestoreAction.DeactivateRule, SoundRestorePolicy.decide(s, 123))
    }

    @Test
    fun overlappingWindowsKeepOriginalPreviousState() {
        val first = session(SilenceStrategy.RINGER_SILENT, RINGER_MODE_NORMAL, RINGER_MODE_SILENT, restoreAt = 1000)
        val merged = SoundRestorePolicy.merge(first, 5000, "ISHA")!!
        assertEquals(RINGER_MODE_NORMAL, merged.previousValue)
        assertEquals(5000, merged.restoreAtEpochMillis)
        assertNull(SoundRestorePolicy.merge(null, 5000, "ISHA"))
        // Never shortens an existing window
        assertEquals(1000, SoundRestorePolicy.merge(first, 500, "ISHA")!!.restoreAtEpochMillis)
    }

    @Test
    fun alreadyQuietDetection() {
        assertTrue(SoundRestorePolicy.alreadyQuiet(SilenceStrategy.RINGER_VIBRATE, RINGER_MODE_SILENT, RINGER_MODE_VIBRATE))
        assertFalse(SoundRestorePolicy.alreadyQuiet(SilenceStrategy.RINGER_SILENT, RINGER_MODE_NORMAL, RINGER_MODE_SILENT))
        assertTrue(SoundRestorePolicy.alreadyQuiet(SilenceStrategy.DND_FILTER, INTERRUPTION_FILTER_PRIORITY, INTERRUPTION_FILTER_PRIORITY))
        assertFalse(SoundRestorePolicy.alreadyQuiet(SilenceStrategy.DND_FILTER, INTERRUPTION_FILTER_ALL, INTERRUPTION_FILTER_PRIORITY))
    }
}
