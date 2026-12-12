package com.salati.app.smart

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.salati.app.R
import com.salati.app.data.adhkar.AdhkarRepository
import com.salati.app.data.adhkar.AdhkarTrigger
import com.salati.app.data.adhkar.LastTrigger
import com.salati.app.data.adhkar.PlaceType
import com.salati.app.data.adhkar.SmartAdhkarStore
import com.salati.app.data.settings.RuntimeStateStore
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.repository.SettingsRepository
import com.salati.app.domain.usecase.GetPrayerTimesUseCase
import com.salati.app.notifications.NotificationHelper
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Context-aware adhkar: leaving/arriving home, entering/leaving the mosque, getting into the car.
 *
 * Places use the platform LocationManager proximity alerts (no Google Play Services needed, so
 * it works on Huawei/Honor too). The car is detected when the phone connects to the car's
 * Bluetooth that the user picked. Nothing leaves the device.
 */
class SmartAdhkarEngine(
    private val context: Context,
    private val store: SmartAdhkarStore,
    private val adhkar: AdhkarRepository,
    private val notifications: NotificationHelper,
    private val runtime: RuntimeStateStore,
    private val settings: SettingsRepository,
    private val getPrayerTimes: GetPrayerTimesUseCase,
) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBluetoothConnect(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** (Re)registers a proximity alert for every saved place. Idempotent. */
    @SuppressLint("MissingPermission")
    suspend fun registerGeofences() {
        for (id in 0 until MAX_PLACES) {
            pendingFor(id, PendingIntent.FLAG_NO_CREATE)?.let {
                runCatching { locationManager.removeProximityAlert(it) }
                it.cancel()
            }
        }
        if (!hasFineLocation()) return
        val s = store.current()
        val active = s.places.filter {
            (it.type == PlaceType.HOME && s.homeEnabled) || (it.type == PlaceType.MOSQUE && s.mosqueEnabled) || it.type == PlaceType.MARKET
        }
        active.take(MAX_PLACES).forEach { place ->
            val pi = pendingFor(place.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return@forEach
            runCatching {
                locationManager.addProximityAlert(place.latitude, place.longitude, place.radiusMeters, -1, pi)
            }.onFailure { Log.w(TAG, "Proximity alert failed for ${place.name}", it) }
        }
    }

    private fun pendingFor(placeId: Int, flag: Int): PendingIntent? {
        val intent = Intent(context, SmartAdhkarReceiver::class.java)
            .setAction(SmartAdhkarReceiver.ACTION_PROXIMITY)
            .putExtra(SmartAdhkarReceiver.EXTRA_PLACE_ID, placeId)
        // The system adds KEY_PROXIMITY_ENTERING to the intent, so it must be mutable.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, REQUEST_BASE + placeId, intent, flag or mutable)
    }

    suspend fun onProximity(placeId: Int, entering: Boolean) {
        val s = store.current()
        val place = s.places.firstOrNull { it.id == placeId } ?: return
        val trigger = when (place.type) {
            PlaceType.HOME -> if (entering) AdhkarTrigger.ENTER_HOME else AdhkarTrigger.LEAVE_HOME
            PlaceType.MOSQUE -> if (entering) AdhkarTrigger.ENTER_MOSQUE else AdhkarTrigger.LEAVE_MOSQUE
            PlaceType.MARKET -> if (entering) AdhkarTrigger.ENTER_MARKET else return
        }
        runtime.log("Smart adhkar: ${place.type} ${if (entering) "enter" else "exit"}")
        if (!store.tryConsumeCooldown("${place.id}_$entering", COOLDOWN_MS)) return
        fire(trigger)
        // Leaving home close to prayer time: you are probably walking to the mosque.
        if (trigger == AdhkarTrigger.LEAVE_HOME && s.mosqueEnabled && nearPrayerTime()) fire(AdhkarTrigger.GO_TO_MOSQUE)
    }

    suspend fun onBluetoothConnected(address: String?) {
        val s = store.current()
        if (!s.carEnabled || address == null || !address.equals(s.carDeviceAddress, ignoreCase = true)) return
        runtime.log("Smart adhkar: car Bluetooth connected")
        if (store.tryConsumeCooldown("car", CAR_COOLDOWN_MS)) fire(AdhkarTrigger.RIDE_CAR)
    }

    /** Shows the adhkar notification for [trigger] and remembers it for the in-app banner. */
    suspend fun fire(trigger: AdhkarTrigger) {
        val category = adhkar.forTrigger(trigger) ?: return
        store.setLastTrigger(LastTrigger(trigger, System.currentTimeMillis()))
        val first = category.i.firstOrNull()?.t?.lineSequence()?.firstOrNull { it.isNotBlank() } ?: ""
        notifications.showAdhkar(
            notificationId = NotificationHelper.ID_ADHKAR_BASE + trigger.ordinal,
            title = context.getString(titleRes(trigger)),
            body = first,
            categoryId = category.id,
        )
    }

    private suspend fun nearPrayerTime(): Boolean {
        val s = settings.current()
        val loc = s.location ?: return false
        val times = getPrayerTimes(s, LocalDate.now(loc.zone)) ?: return false
        val now = Instant.now()
        return Prayer.obligatory.any { p ->
            val t = times[p]
            val iqama = t.plus(Duration.ofMinutes(s.configFor(p).iqamaDelayMinutes.toLong()))
            now.isAfter(t.minus(Duration.ofMinutes(25))) && now.isBefore(iqama)
        }
    }

    companion object {
        private const val TAG = "SmartAdhkar"
        private const val REQUEST_BASE = 2000
        const val MAX_PLACES = 40
        private const val COOLDOWN_MS = 10 * 60_000L
        private const val CAR_COOLDOWN_MS = 30 * 60_000L

        fun titleRes(trigger: AdhkarTrigger): Int = when (trigger) {
            AdhkarTrigger.LEAVE_HOME -> R.string.trigger_leave_home
            AdhkarTrigger.ENTER_HOME -> R.string.trigger_enter_home
            AdhkarTrigger.GO_TO_MOSQUE -> R.string.trigger_go_mosque
            AdhkarTrigger.ENTER_MOSQUE -> R.string.trigger_enter_mosque
            AdhkarTrigger.LEAVE_MOSQUE -> R.string.trigger_leave_mosque
            AdhkarTrigger.RIDE_CAR -> R.string.trigger_car
            AdhkarTrigger.TRAVEL -> R.string.trigger_travel
            AdhkarTrigger.ENTER_MARKET -> R.string.trigger_market
            AdhkarTrigger.MORNING -> R.string.trigger_morning
            AdhkarTrigger.EVENING -> R.string.trigger_evening
            AdhkarTrigger.AFTER_PRAYER -> R.string.trigger_after_prayer
            AdhkarTrigger.SLEEP -> R.string.trigger_sleep
        }
    }
}
