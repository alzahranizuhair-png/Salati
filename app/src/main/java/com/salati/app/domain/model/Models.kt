package com.salati.app.domain.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The five obligatory prayers plus sunrise (shown but never scheduled as a prayer). */
enum class Prayer(val isObligatory: Boolean) {
    FAJR(true), SUNRISE(false), DHUHR(true), ASR(true), MAGHRIB(true), ISHA(true);

    companion object {
        val obligatory: List<Prayer> = entries.filter { it.isObligatory }
    }
}

data class Coordinates(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "longitude out of range: $longitude" }
    }
}

/** Prayer times for one local calendar day, as absolute instants. */
data class PrayerTimes(
    val date: LocalDate,
    val zoneId: ZoneId,
    val times: Map<Prayer, Instant>,
) {
    operator fun get(prayer: Prayer): Instant = times.getValue(prayer)
}

@Serializable
enum class LocationSource { GPS, CITY, MANUAL }

@Serializable
data class SavedLocation(
    val name: String,
    val nameArabic: String? = null,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
    val source: LocationSource,
) {
    val coordinates: Coordinates get() = Coordinates(latitude, longitude)
    val zone: ZoneId get() = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())
    fun displayName(arabic: Boolean): String = if (arabic && !nameArabic.isNullOrBlank()) nameArabic else name
}

@Serializable
enum class AdhanMode { FULL_ADHAN, NOTIFICATION, OFF }

/** How the phone is silenced during prayer. */
@Serializable
enum class SilenceStrategy {
    /** API 29+: an AutomaticZenRule owned by Salati. Android itself restores the user's state. */
    DND_RULE,
    /** Global interruption filter (priority). The previous filter is restored. */
    DND_FILTER,
    /** Ringer mode silent. The previous ringer mode is restored. */
    RINGER_SILENT,
    /** Ringer mode vibrate. Needs no special permission. */
    RINGER_VIBRATE,
}

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** A bundled Adhan voice or a user-picked file (content:// URI with persisted permission). */
@Serializable
data class AdhanSound(val bundledId: String? = BUNDLED_DEFAULT, val customUri: String? = null, val customName: String? = null) {
    val isCustom: Boolean get() = customUri != null

    companion object {
        const val BUNDLED_DEFAULT = "makkah"
        const val BUNDLED_FAJR = "fajr"
    }
}

@Serializable
data class PrayerConfig(
    val adhanMode: AdhanMode = AdhanMode.FULL_ADHAN,
    val sound: AdhanSound = AdhanSound(),
    val silentEnabled: Boolean = true,
    /** Minutes between the Adhan and the Iqama. */
    val iqamaDelayMinutes: Int = 20,
    val iqamaReminder: Boolean = true,
    /** Minutes the phone stays silent after the Iqama (the prayer itself). */
    val prayerDurationMinutes: Int = 15,
    /** Notification this many minutes before the Adhan; 0 disables it. */
    val preAlertMinutes: Int = 0,
) {
    /** Total silent window measured from the Adhan. */
    val silentWindowMinutes: Int get() = iqamaDelayMinutes + prayerDurationMinutes

    fun sanitized(): PrayerConfig = copy(
        iqamaDelayMinutes = iqamaDelayMinutes.coerceIn(0, MAX_IQAMA),
        prayerDurationMinutes = prayerDurationMinutes.coerceIn(1, MAX_DURATION),
        preAlertMinutes = preAlertMinutes.coerceIn(0, MAX_PRE_ALERT),
    )

    companion object {
        const val MAX_IQAMA = 60
        const val MAX_DURATION = 90
        const val MAX_PRE_ALERT = 60

        /** Typical Saudi mosque Iqama delays (Umm Al-Qura calendar practice). */
        fun defaultFor(prayer: Prayer): PrayerConfig = when (prayer) {
            Prayer.FAJR -> PrayerConfig(iqamaDelayMinutes = 25, sound = AdhanSound(AdhanSound.BUNDLED_FAJR))
            Prayer.DHUHR -> PrayerConfig(iqamaDelayMinutes = 20)
            Prayer.ASR -> PrayerConfig(iqamaDelayMinutes = 20)
            Prayer.MAGHRIB -> PrayerConfig(iqamaDelayMinutes = 10)
            Prayer.ISHA -> PrayerConfig(iqamaDelayMinutes = 20)
            Prayer.SUNRISE -> PrayerConfig(adhanMode = AdhanMode.OFF, silentEnabled = false, iqamaReminder = false)
        }

        fun defaults(): Map<Prayer, PrayerConfig> = Prayer.obligatory.associateWith { defaultFor(it) }
    }
}

data class QuranReaderPrefs(
    val fontSizeSp: Float = 26f,
    /** ARGB colour for the Arabic text; 0 means "theme default". */
    val textColorArgb: Long = 0L,
    val showTranslation: Boolean = false,
    val reciterId: String = Reciter.DEFAULT_ID,
    val lastReadSurah: Int = 0,
    val lastReadAyah: Int = 0,
)

data class AppSettings(
    val location: SavedLocation? = null,
    val autoUpdateGps: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val hijriOffsetDays: Int = 0,
    val ramadanIshaExtension: Boolean = true,
    val silenceStrategy: SilenceStrategy = SilenceStrategy.DND_RULE,
    val prayerConfigs: Map<Prayer, PrayerConfig> = PrayerConfig.defaults(),
    val reader: QuranReaderPrefs = QuranReaderPrefs(),
) {
    fun configFor(prayer: Prayer): PrayerConfig =
        prayerConfigs[prayer] ?: PrayerConfig.defaultFor(prayer)
}

data class Reciter(val id: String, val nameArabic: String, val nameEnglish: String) {
    /** everyayah.com stores one file per ayah: SSSAAA.mp3 */
    fun ayahUrl(surah: Int, ayah: Int): String =
        "https://everyayah.com/data/$id/%03d%03d.mp3".format(surah, ayah)

    companion object {
        const val DEFAULT_ID = "Alafasy_128kbps"
        val all = listOf(
            Reciter("Alafasy_128kbps", "مشاري العفاسي", "Mishary Alafasy"),
            Reciter("Abdurrahmaan_As-Sudais_192kbps", "عبدالرحمن السديس", "Abdurrahman As-Sudais"),
            Reciter("Saood_ash-Shuraym_128kbps", "سعود الشريم", "Saud Ash-Shuraim"),
            Reciter("Maher_AlMuaiqly_64kbps", "ماهر المعيقلي", "Maher Al-Muaiqly"),
            Reciter("Yasser_Ad-Dussary_128kbps", "ياسر الدوسري", "Yasser Ad-Dossari"),
            Reciter("Ghamadi_40kbps", "سعد الغامدي", "Saad Al-Ghamdi"),
            Reciter("Abdul_Basit_Murattal_192kbps", "عبدالباسط عبدالصمد", "Abdul Basit (Murattal)"),
            Reciter("Husary_128kbps", "محمود خليل الحصري", "Mahmoud Khalil Al-Husary"),
            Reciter("Minshawy_Murattal_128kbps", "محمد صديق المنشاوي", "Mohamed Siddiq Al-Minshawi"),
            Reciter("Abu_Bakr_Ash-Shaatree_128kbps", "أبو بكر الشاطري", "Abu Bakr Ash-Shaatree"),
            Reciter("Hudhaify_128kbps", "علي الحذيفي", "Ali Al-Hudhaify"),
        )

        fun byId(id: String): Reciter = all.firstOrNull { it.id == id } ?: all.first()
    }
}

data class Surah(
    val number: Int,
    val nameArabic: String,
    val nameEnglish: String,
    val nameTranslation: String,
    val isMakki: Boolean,
    val ayahCount: Int,
)

data class Ayah(
    val surah: Int,
    val number: Int,
    val juz: Int,
    val page: Int,
    val sajda: Boolean,
    val textArabic: String,
    val translation: String,
    val tafsir: String,
    val bookmarked: Boolean = false,
) {
    val id: Int get() = surah * 1000 + number
}

data class AyahSearchResult(val surah: Int, val ayah: Int, val surahName: String, val text: String)

data class HadithBook(val id: Int, val titleArabic: String, val titleEnglish: String, val hadithCount: Int)

data class Hadith(
    val id: Int,
    val number: Int,
    val bookId: Int,
    val arabic: String,
    val narratorEnglish: String,
    val textEnglish: String,
    val favorite: Boolean,
)

data class City(
    val nameEnglish: String,
    val nameArabic: String,
    val countryEnglish: String,
    val countryArabic: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
)
