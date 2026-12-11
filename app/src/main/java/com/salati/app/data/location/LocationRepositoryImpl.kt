package com.salati.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.salati.app.domain.model.City
import com.salati.app.domain.model.LocationSource
import com.salati.app.domain.model.SavedLocation
import com.salati.app.domain.repository.LocationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Uses the platform LocationManager directly (no Google Play Services), so the app
 * works on any Android device and needs no cloud dependency.
 */
class LocationRepositoryImpl(private val context: Context) : LocationRepository {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override suspend fun currentDeviceLocation(): SavedLocation? {
        if (!hasPermission()) return null
        val location = freshLocation() ?: lastKnown() ?: return null
        val (en, ar) = reverseGeocode(location)
        return SavedLocation(
            name = en ?: "%.4f, %.4f".format(Locale.US, location.latitude, location.longitude),
            nameArabic = ar,
            latitude = location.latitude,
            longitude = location.longitude,
            zoneId = ZoneId.systemDefault().id,
            source = LocationSource.GPS,
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun freshLocation(): Location? {
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return null
        return withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    locationManager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    val listener = object : android.location.LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit
                    }
                    @Suppress("DEPRECATION")
                    locationManager.requestSingleUpdate(provider, listener, context.mainLooper)
                    cont.invokeOnCancellation { locationManager.removeUpdates(listener) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? = locationManager.getProviders(true)
        .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }

    /** Best effort; Geocoder may need network and is optional. Returns (English, Arabic) names. */
    private suspend fun reverseGeocode(location: Location): Pair<String?, String?> = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null to null
        fun nameFor(locale: Locale): String? = runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, locale).getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
        }.getOrNull()
        nameFor(Locale.ENGLISH) to nameFor(Locale("ar"))
    }

    override suspend fun cities(): List<City> = CityCatalog.cities
}
