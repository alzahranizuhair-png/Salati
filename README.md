# Salati · صلاتي

A native Android prayer-times app: Umm Al-Qura prayer times, full Adhan, automatic silent/DND during prayer, Qibla, the Quran with tafsir and per-ayah recitation, and Sahih al-Bukhari. Arabic and English, light and dark themes, offline-first.

## Build

Requirements: Android Studio Ladybug or newer (or JDK 17 + Android SDK 35).

```bash
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew connectedDebugAndroidTest   # instrumented tests (device/emulator)
```

**No Android Studio?** Push the project to a GitHub repository. The included workflow (`.github/workflows/android.yml`) runs the tests and uploads the debug and release APKs as a build artifact (Actions → latest run → *salati-apk*).

Release signing reads `SALATI_KEYSTORE`, `SALATI_KEYSTORE_PASSWORD`, `SALATI_KEY_ALIAS` and `SALATI_KEY_PASSWORD` from the environment. Without them, the release APK is signed with the debug key, which is fine for sideloading but not for Play.

## Architecture

Clean Architecture in a single module, organised by layer:

```
domain/     pure Kotlin, no Android: models, PrayerTimeCalculator, QiblaCalculator,
            HijriCalendar, PrayerEventPlanner, SoundRestorePolicy, repository interfaces
data/       Room (Quran, Hadith, bookmarks, favourites), DataStore (settings + runtime
            state), asset importer (WorkManager), LocationManager, city catalogue
scheduling/ AlarmManager wrapper, AlarmReceiver, SystemEventsReceiver, RescheduleWorker,
            PrayerScheduleCoordinator
sound/      SoundModeController (DND rule / interruption filter / ringer)
audio/      AdhanPlaybackService (Media3), QuranPlaybackService (MediaSessionService),
            QuranPlayerController, disk cache
ui/         Jetpack Compose + Material 3, one ViewModel per screen (MVVM)
di/         AppContainer: manual dependency injection
```

The prayer, scheduling and restore logic sits in `domain/` with no Android types, so it is covered by plain JVM unit tests.

## Key decisions

**Prayer times.** I implemented Umm Al-Qura directly rather than adding a library: Fajr 18.5°, Asr with shadow factor 1, Isha 90 minutes after Maghrib (optionally 120 in Ramadan), and iterative solar-position refinement. It was checked against the reference *adhan* library across 10 cities and a full year: 3,180 comparisons, maximum difference 2 minutes, usually 0–1. High latitudes fall back to middle-of-the-night for Fajr. Unit tests pin the reference values.

**Exact timing.** The Adhan and the sound restore use `AlarmManager.setAlarmClock()`. These alarms are exact, exempt from Doze and its 9-minute rate limit, and allowed to start a foreground service. Iqama and pre-alert reminders use `setExactAndAllowWhileIdle()`. If the user hasn't granted *Alarms & reminders*, the app falls back to inexact alarms and the Home screen explains why. WorkManager runs only a 6-hourly safety-net reschedule and the one-time content import. It never handles prayer timing.

**Silent workflow.** At Adhan time the app silences the phone, plays the Adhan and schedules a restore at *Adhan + Iqama delay + prayer length*. Each prayer has its own settings. There are four silencing methods:
- *DND rule* (default, Android 10+): an `AutomaticZenRule` owned by Salati that silences calls and notifications but lets alarms through. When the app deactivates the rule, Android restores the user's own DND state, so a manual DND is never clobbered.
- *DND filter* and *silent ringer*: the previous value is saved and restored only if the phone is still in the state Salati set. If the user changed it manually, that choice is respected (`SoundRestorePolicy`).
- *Vibrate*: needs no special access. The app also falls back to it when DND access is missing.
- If two prayer windows overlap, the restore time is extended and the original state is kept.

The session is persisted in DataStore. After a reboot, app update, time change or time-zone change, `PrayerScheduleCoordinator` re-arms all alarms and immediately restores sound if a window ended while the phone was off. Nothing uses hidden APIs or bypasses permissions.

**Adhan audio** plays with `USAGE_ALARM`, so it follows the alarm volume and passes through Salati's own DND rule and the silent ringer. It requests audio focus, so it won't play over a phone call. An alarm delivered more than 10 minutes late (for example, the phone was off) silences the phone but doesn't play the Adhan. Custom files are kept via a persisted SAF URI permission, and if a custom file fails to play the app falls back to the bundled Adhan.

**Offline content.** About 24 MB of JSON-lines assets is streamed into Room on first launch, batched in transactions, with a progress bar. Bookmarks and favourites live in their own tables, so a content update never wipes them. Search uses an Arabic normaliser (diacritics, alef forms, taa marbuta) that matches `tools/prepare_data.py`.

**Recitation** streams one MP3 per ayah from everyayah.com through a 512 MB Media3 disk cache, so an ayah plays offline after it has been heard once. A playlist of single ayahs lets the reader highlight and auto-scroll to the ayah being recited. Lock-screen controls come from `MediaSessionService`. This is the only feature that needs the internet.

**Location** uses the platform `LocationManager` (no Google Play Services), a built-in list of 100+ cities, or manual coordinates. The app refreshes GPS only in the foreground, so it doesn't need background location.

**Language.** `AppCompatDelegate.setApplicationLocales` with `locales_config.xml` gives per-app language on Android 8–15. Quran text is always laid out right-to-left. Numbers use Arabic-Indic digits in Arabic.

## Permissions

| Permission | Why | How it's granted |
|---|---|---|
| Notifications | Adhan / Iqama notifications | Runtime prompt (13+) |
| Alarms & reminders | On-time Adhan | System settings link |
| Do Not Disturb access | Silence and restore | System settings link |
| Location | GPS prayer times / Qibla | Runtime prompt (optional) |
| Foreground service (media playback) | Adhan and recitation | Manifest |
| Internet | Recitation streaming only | Manifest |

The in-app Permissions screen shows the status of each one and links to the right system page. It also links to battery-optimisation settings for phones that kill alarms aggressively.

## Data sources: check before publishing

| Content | Source |
|---|---|
| Quran text (KFGQPC Hafs), Saheeh International | github.com/fawazahmed0/quran-api |
| Tafsir Al-Muyassar | github.com/spa5k/tafsir_api |
| Sahih al-Bukhari, Arabic and English (7,277 hadith) | github.com/AhmedBaset/hadith-json |
| Adhan recordings | github.com/abodehq/Athan-MP3 (no licence stated) |
| Fonts: Amiri Quran, IBM Plex Sans Arabic | Google Fonts, SIL OFL |

The Adhan recordings come from a repository with no stated licence, and the hadith and translation texts have their own terms. Confirm redistribution rights for every source above, or swap in recordings and texts you have rights to (replace the files in `res/raw`), before publishing on Google Play. `tools/prepare_data.py` rebuilds the assets.

## Manual test checklist

1. Choose Makkah. Times should match the Umm Al-Qura calendar.
2. Grant DND access. In Settings → Prayers → Dhuhr, set Iqama to 1 minute and prayer length to 1 minute. Tap *Test Adhan*.
3. Temporarily move the device clock to just before a prayer: Adhan plays, DND turns on, a restore notification appears, and sound comes back after the window ends.
4. During a silence window, turn DND off manually. Salati must not turn it back on.
5. Reboot during a window: sound is restored on time (or immediately if the window has already ended).
6. Change the time zone: times and alarms update.
7. Quran: tap an ayah, then play it. Switch reciters during playback. Change the font size and colour. Turn on airplane mode and replay the same ayah from cache.
8. Switch the language to English and back to Arabic.
