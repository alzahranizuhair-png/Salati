package com.salati.app.domain.calc

import com.salati.app.domain.model.Coordinates
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Great-circle Qibla bearing and distance to the Kaaba. */
object QiblaCalculator {
    val KAABA = Coordinates(21.4225, 39.8262)
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Initial great-circle bearing from [from] to the Kaaba, degrees clockwise from true north (0..360). */
    fun bearing(from: Coordinates): Double {
        val phi1 = Math.toRadians(from.latitude)
        val phi2 = Math.toRadians(KAABA.latitude)
        val dLambda = Math.toRadians(KAABA.longitude - from.longitude)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(from: Coordinates): Double {
        val phi1 = Math.toRadians(from.latitude)
        val phi2 = Math.toRadians(KAABA.latitude)
        val dPhi = phi2 - phi1
        val dLambda = Math.toRadians(KAABA.longitude - from.longitude)
        val a = sin(dPhi / 2).let { it * it } + cos(phi1) * cos(phi2) * sin(dLambda / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    fun normalize(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0

    /** Signed smallest difference target - current in (-180, 180]. */
    fun angleDelta(current: Double, target: Double): Double {
        var d = normalize(target) - normalize(current)
        if (d > 180) d -= 360
        if (d <= -180) d += 360
        return d
    }
}
