package com.salati.app

import android.content.Context
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

class CalcMethod(val nameAr: String, val fajr: Double, val isha: Double, val ishaIsMinutes: Boolean)

/**
 * حساب فلكي لمواقيت الصلاة (نفس خوارزمية PrayTimes المعروفة) — يعمل بدون إنترنت.
 */
object PrayerCalc {
    const val FAJR = 0
    const val SUNRISE = 1
    const val DHUHR = 2
    const val ASR = 3
    const val MAGHRIB = 4
    const val ISHA = 5

    val NAMES = arrayOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

    val METHODS = listOf(
        CalcMethod("أم القرى (السعودية)", 18.5, 90.0, true),
        CalcMethod("رابطة العالم الإسلامي", 18.0, 17.0, false),
        CalcMethod("الهيئة المصرية العامة للمساحة", 19.5, 17.5, false),
        CalcMethod("جامعة العلوم الإسلامية - كراتشي", 18.0, 18.0, false),
        CalcMethod("أمريكا الشمالية (ISNA)", 15.0, 15.0, false),
        CalcMethod("دبي", 18.2, 18.2, false),
        CalcMethod("الكويت", 18.0, 17.5, false),
        CalcMethod("قطر", 18.0, 90.0, true),
    )

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun dsin(d: Double) = sin(rad(d))
    private fun dcos(d: Double) = cos(rad(d))
    private fun dtan(d: Double) = tan(rad(d))
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)
    private fun timeDiff(a: Double, b: Double) = fixHour(b - a)

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    /** يرجع [الميل، معادلة الزمن] */
    private fun sunPos(jd: Double): DoubleArray {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(deg(atan2(dcos(e) * dsin(l), dcos(l))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = deg(asin(dsin(e) * dsin(l)))
        return doubleArrayOf(decl, eqt)
    }

    /**
     * يرجع الأوقات بالساعات (توقيت محلي) بالترتيب: فجر، شروق، ظهر، عصر، مغرب، عشاء
     */
    fun compute(
        y: Int, m: Int, d: Int, lat: Double, lng: Double, tz: Double,
        method: CalcMethod, asrFactor: Int, ramadan: Boolean
    ): DoubleArray {
        val jDate = julian(y, m, d) - lng / (15.0 * 24.0)

        fun midDay(t: Double) = fixHour(12 - sunPos(jDate + t)[1])

        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sunPos(jDate + t)[0]
            val noon = midDay(t)
            val x = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
            if (x < -1.0 || x > 1.0) return Double.NaN
            val tt = deg(acos(x)) / 15.0
            return noon + if (ccw) -tt else tt
        }

        fun asrTime(t: Double): Double {
            val decl = sunPos(jDate + t)[0]
            val angle = -deg(atan(1.0 / (asrFactor + dtan(abs(lat - decl)))))
            return angleTime(angle, t, false)
        }

        val defaults = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        var guess = defaults.copyOf()
        var r = DoubleArray(6)
        repeat(2) {
            val t = DoubleArray(6) { i -> guess[i] / 24.0 }
            r = doubleArrayOf(
                angleTime(method.fajr, t[0], true),
                angleTime(0.833, t[1], true),
                midDay(t[2]),
                asrTime(t[3]),
                angleTime(0.833, t[4], false),
                if (method.ishaIsMinutes) 18.0 else angleTime(method.isha, t[5], false)
            )
            guess = DoubleArray(6) { i -> if (r[i].isNaN()) defaults[i] else r[i] }
        }

        val sunrise = r[1]
        val sunset = r[4]
        val night = timeDiff(sunset, sunrise)

        // تعديل خطوط العرض العالية (طريقة نسبة الزاوية)
        var fajr = r[0]
        val fajrPortion = method.fajr / 60.0 * night
        if (fajr.isNaN() || timeDiff(fajr, sunrise) > fajrPortion) fajr = sunrise - fajrPortion

        var isha: Double
        if (method.ishaIsMinutes) {
            // أم القرى: ١٢٠ دقيقة في رمضان
            val mins = if (ramadan) method.isha + 30 else method.isha
            isha = sunset + mins / 60.0
        } else {
            isha = r[5]
            val ishaPortion = method.isha / 60.0 * night
            if (isha.isNaN() || timeDiff(sunset, isha) > ishaPortion) isha = sunset + ishaPortion
        }

        val shift = tz - lng / 15.0
        return doubleArrayOf(fajr, sunrise, r[2], r[3], sunset, isha).map { it + shift }.toDoubleArray()
    }
}

object Prayer {
    /** أوقات اليوم المعطى بالمللي ثانية */
    fun timesFor(ctx: Context, day: Calendar): LongArray {
        val mid = (day.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val noon = mid.timeInMillis + 12 * 3600_000L
        val tz = TimeZone.getDefault().getOffset(noon) / 3600_000.0
        val method = PrayerCalc.METHODS.getOrElse(Prefs.method(ctx)) { PrayerCalc.METHODS[0] }
        val ramadan = Hijri.of(noon)[1] == 8
        val h = PrayerCalc.compute(
            mid.get(Calendar.YEAR), mid.get(Calendar.MONTH) + 1, mid.get(Calendar.DAY_OF_MONTH),
            Prefs.lat(ctx), Prefs.lng(ctx), tz, method,
            if (Prefs.hanafi(ctx)) 2 else 1, ramadan
        )
        return LongArray(6) { i ->
            val mins = if (h[i].isNaN()) 0L else (h[i] * 60.0).roundToLong()
            mid.timeInMillis + (mins + Prefs.adj(ctx, i)) * 60_000L
        }
    }
}
