package com.salati.app

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salati.app.domain.model.LocationSource
import com.salati.app.domain.model.SavedLocation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Integration test: settings → planner → AlarmManager. */
@RunWith(AndroidJUnit4::class)
class SchedulingTest {

    @Test
    fun reschedulingRegistersAnAlarmClock() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = (context as SalatiApp).container
        container.settingsRepository.setLocation(
            SavedLocation("Makkah", "مكة المكرمة", 21.4225, 39.8262, "Asia/Riyadh", LocationSource.CITY),
        )
        container.scheduleCoordinator.rescheduleAll()

        val am = context.getSystemService(AlarmManager::class.java)
        if (container.alarmScheduler.canScheduleExact()) {
            val next = am.nextAlarmClock
            assertNotNull("An Adhan alarm clock should be registered", next)
            assertTrue(next!!.triggerTime > System.currentTimeMillis())
        }
    }
}
