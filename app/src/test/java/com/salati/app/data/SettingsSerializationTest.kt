package com.salati.app.data

import com.salati.app.data.settings.SettingsDataStore
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.AdhanSound
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.text.ArabicNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSerializationTest {

    @Test
    fun prayerConfigsRoundTrip() {
        val configs = PrayerConfig.defaults() + (Prayer.ISHA to PrayerConfig(
            adhanMode = AdhanMode.NOTIFICATION,
            sound = AdhanSound(bundledId = null, customUri = "content://x/y", customName = "my.mp3"),
            iqamaDelayMinutes = 12,
            prayerDurationMinutes = 25,
            preAlertMinutes = 10,
        ))
        val decoded = SettingsDataStore.decodeConfigs(SettingsDataStore.encodeConfigs(configs))
        assertEquals(configs, decoded)
    }

    @Test
    fun corruptOrMissingDataFallsBackToDefaults() {
        assertEquals(PrayerConfig.defaults(), SettingsDataStore.decodeConfigs(null))
        assertEquals(PrayerConfig.defaults(), SettingsDataStore.decodeConfigs("{not json"))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val raw = """{"items":{"FAJR":{"iqamaDelayMinutes":30,"futureField":true}}}"""
        assertEquals(30, SettingsDataStore.decodeConfigs(raw).getValue(Prayer.FAJR).iqamaDelayMinutes)
    }

    @Test
    fun arabicNormalizationMatchesAssetPreprocessing() {
        assertEquals("بسم الله الرحمن الرحيم", ArabicNormalizer.normalize("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"))
        assertEquals("الصلاه", ArabicNormalizer.normalize("الصَّلَاة"))
        assertEquals("abc", ArabicNormalizer.escapeLike("a%b_c"))
    }
}
