# Shalatku

Package `com.example.shalatku`. A prayer-tracking utility app: real daily prayer
schedule (location-based), a Qibla direction finder, a persistent prayer checklist, and
a tasbih counter with a persistent round-size setting. No login, no account, fully
usable offline after the first successful load (falls back to a fixed location/sample
schedule if network or location isn't available).

> **Verified building.** A real Android SDK (command-line tools, platform 36/37,
> build-tools 36/37) was installed in the dev environment and
> `./gradlew assembleDebug testDebugUnitTest assembleRelease` was run end-to-end:
> debug and release (R8-minified) APKs both build, and all 18 ViewModel unit tests
> (fakes for Room/DataStore/location, no device needed) pass. Three real bugs were
> found and fixed this way: a non-existent KSP plugin version, a missing
> `hasRoute<T>()` import resolving to the wrong overload, and a test fake missing the
> new `observeByDates` DAO method. This does **not** cover anything that only shows up
> on a real device/emulator (actual Compose UI rendering, real SQLite behavior, a live
> network call, actual location permission flow) — do that pass before a release.

## What it does

- **Home** — today's prayer schedule, loaded from the free [AlAdhan API](https://aladhan.com/)
  using the device's last-known coarse location (falls back to Yogyakarta if location
  isn't available). Shows a loading indicator, a short reminder line (from the free
  jsonplaceholder test API), and the Qibla bearing in degrees from true North. Load /
  Load (fail) / Cancel buttons exercise the loading/error/cancellation states directly.
- **Tracker** — toggle each prayer done for today; tapping a row opens **Prayer Detail**.
  The checklist is backed by Room, so it survives an app restart (not just rotation).
- **Tasbih** — a dhikr counter with a selectable round size (33/99/100). The round size
  is backed by DataStore, so it also survives an app restart.
- **Log** — a 7-day x 5-prayer grid (still sample data, not wired to the real history).

## Architecture

```
MainActivity.kt / ShalatkuApp()      top-level NavHost + NavigationBar (M17/M18)
ShalatkuViewModel.kt                 single source of truth; onEvent() entry point
ShalatkuUiState.kt / ShalatkuEvent.kt state + the events the UI can send
data/
  PrayerLogEntry.kt, PrayerLogDao.kt,    Room: persists the done-prayer checklist
  ShalatkuDatabase.kt, DatabaseProvider.kt
  ShalatkuDataStore.kt,                  DataStore: persists the tasbih round size
  ShalatkuSettingsRepository.kt (+ RoundSizeRepository interface)
  Reminder.kt, ReminderApiService.kt,    Retrofit: reminder text (jsonplaceholder,
  RetrofitClient.kt                      for the Coroutines/Retrofit teaching pattern)
  PrayerScheduleApiService.kt,           Retrofit: real schedule + Qibla direction
  AladhanClient.kt                       (AlAdhan API, no key required)
  LocationProvider.kt (+ LocationSource interface)   device location, with a fallback
  PrayerRepository.kt                    ties the three API clients together
Destinations.kt, PrayerDetailScreen.kt   Navigation routes + the secondary destination
HomeScreen.kt, TrackerScreen.kt,         screens (stateless, state hoisted from
TasbihScreen.kt, LogScreen.kt            ShalatkuApp via ShalatkuViewModel)
```

`ShalatkuViewModel`'s constructor takes `dao: PrayerLogDao`, `settingsRepository:
RoundSizeRepository`, `locationProvider: LocationSource`, and `repository:
PrayerRepository = PrayerRepository()`. The first three are interfaces specifically so
the ViewModel is unit-testable with plain in-memory fakes (see
`ShalatkuViewModelTest.kt`) without touching Room, DataStore, or Play Services at all.

## Open and build

1. Install Android Studio and let it install **Android SDK Platform 37**
   (`compileSdk = 37`) when it asks.
2. **File > Open** and choose this folder. Android Studio creates `local.properties`
   itself (git-ignored).
3. Wait for Gradle sync — this pulls new dependencies not in the original template:
   `navigation-compose`, `kotlinx-serialization-json`, `retrofit` + `converter-gson`,
   `room-runtime`/`room-ktx`/`room-compiler` (via the `ksp` plugin, not `kapt`),
   `datastore-preferences`, `play-services-location`. Use a JDK 17+ (the bundled one is
   fine).
4. Run on an emulator or phone (**minSdk 26**). Grant the location permission when
   prompted (Home's schedule/Qibla still work without it, using the Yogyakarta
   fallback).

Command line (needs `ANDROID_HOME` or `local.properties` with `sdk.dir=...`):

```bash
./gradlew assembleDebug testDebugUnitTest
```

## Versions (updated from the frozen template baseline)

| Item | Version |
|---|---|
| Android Gradle Plugin | 9.4.1 |
| Kotlin | 2.3.21 |
| Compose BOM | 2026.09.00 |
| Navigation Compose | 2.10.2 |
| kotlinx-serialization-json | 1.11.0 |
| Retrofit / converter-gson | 3.0.0 |
| Room (+ KSP) | 2.7.1 |
| DataStore Preferences | 1.1.1 |
| Play Services Location | 21.3.0 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 26 |

## Known limits / what's left before a real Play Store release

- **Launcher icon**: replaced the placeholder crescent-only icon with a crescent +
  star adaptive icon. Still a simple vector shape, not a designed brand mark — good
  enough to ship, worth a real design pass.
- **No real onboarding for the location permission rationale** — it's requested
  bluntly on first launch. A short explanation screen would be more polish-appropriate.
- **Log screen now shows real data** — wired to the Room `prayer_log` table via
  `PrayerLogDao.observeByDates`, showing the actual last 7 days per prayer.
- **No automated UI/instrumented tests** — only the ViewModel's JVM unit tests (with
  fakes) exist; nothing exercises real Compose UI, Room's real SQLite behavior, or an
  actual network call end-to-end, and nothing has run on a device/emulator yet.
- **ProGuard/R8 is now on for release** (`isMinifyEnabled = true`, `isShrinkResources =
  true`) with real keep rules for Retrofit/Gson reflection and Room entities in
  `proguard-rules.pro` — `assembleRelease` builds clean with these rules, but the
  resulting APK is unsigned and has not been installed/run anywhere.
- **Play Store submission itself** (Play Console account, signing key, privacy policy,
  store listing copy/screenshots) is explicitly out of scope for this pass — the code
  is meant to be ready to test and iterate on, not submitted yet.
- A ViewModel survives rotation, not process death, same as before — Room/DataStore
  persistence is what now survives process death/app restart, by design.

See `NOTES.md` (if present) for earlier instructor notes on StateFlow pitfalls, which
still apply to the parts of the ViewModel that predate this pass.
