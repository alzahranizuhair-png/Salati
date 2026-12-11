package com.salati.app.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.salati.app.R
import com.salati.app.domain.model.Prayer
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@StringRes
fun prayerLabelRes(prayer: Prayer, friday: Boolean = false): Int = when (prayer) {
    Prayer.FAJR -> R.string.prayer_fajr
    Prayer.SUNRISE -> R.string.prayer_sunrise
    Prayer.DHUHR -> if (friday) R.string.prayer_jumuah else R.string.prayer_dhuhr
    Prayer.ASR -> R.string.prayer_asr
    Prayer.MAGHRIB -> R.string.prayer_maghrib
    Prayer.ISHA -> R.string.prayer_isha
}

fun currentLocale(context: Context): Locale = context.resources.configuration.locales[0]

fun isArabic(context: Context): Boolean = currentLocale(context).language == "ar"

/** Formats a time respecting the user's 12/24-hour preference and the app language (Arabic digits in Arabic). */
fun formatTime(context: Context, instant: Instant, zone: ZoneId): String {
    val locale = currentLocale(context)
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return DateTimeFormatter.ofPattern(pattern, locale)
        .withDecimalStyle(java.time.format.DecimalStyle.of(locale))
        .format(instant.atZone(zone))
}

fun formatGregorianDate(context: Context, instant: Instant, zone: ZoneId): String {
    val locale = currentLocale(context)
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
        .withLocale(locale)
        .withDecimalStyle(java.time.format.DecimalStyle.of(locale))
        .format(instant.atZone(zone))
}

/** "02:15:09" style countdown, localised digits. */
fun formatCountdown(context: Context, duration: Duration): String {
    val total = duration.seconds.coerceAtLeast(0)
    val text = "%02d:%02d:%02d".format(Locale.US, total / 3600, (total % 3600) / 60, total % 60)
    return localizeDigits(context, text)
}

fun localizeDigits(context: Context, text: String): String =
    if (isArabic(context)) text.map { c -> if (c in '0'..'9') '٠' + (c - '0') else c }.joinToString("") else text

fun localizedNumber(context: Context, n: Int): String = localizeDigits(context, n.toString())
