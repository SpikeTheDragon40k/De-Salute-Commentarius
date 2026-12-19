# De Salute Commentarius

Private, offline Android health diary, weekly by default: fasting glucose (mg/dL),
blood pressure (systolic/diastolic, mmHg), pulse (bpm), weight (kg), optional note.
Open source (GPL-3.0), meant for anyone to install on their own phone: no accounts,
nothing personal hard-coded, first run must be self-explanatory.
Full spec: https://claude.ai/artifact/Tp6MBeXc9esZtrehkLmyh4

## Non-negotiable rules

- **Never add the `INTERNET` permission**, or any library that needs network access
  (analytics, crash reporting, ads, remote config, fonts from the web). CI fails the
  build if `INTERNET` appears in the merged manifest.
- Never log health values, passphrases or keys. No `println`/`Log` with user data.
- All user data lives in the SQLCipher database or encrypted DataStore. No plaintext
  files except temporary exports in `cache/exports/`, deleted after sharing.
- `android:allowBackup="false"` and `dataExtractionRules` excluding everything stay in place.
- `FLAG_SECURE` stays on `MainActivity`.
- Every component `exported="false"` except the launcher activity.
- Ask before adding any new dependency; prefer platform APIs. Pin versions in
  `gradle/libs.versions.toml` and keep Gradle dependency verification enabled.
- Never change the Room schema without a hand-written migration and a migration test.
- No hard-coded UI strings: everything in `res/values/strings.xml` (English),
  `res/values-it/strings.xml` (Italian) and `res/values-la/strings.xml` (hidden Latin). Add all
  translations in the same change (lint fails on a missing one).

## Stack

- Kotlin, Jetpack Compose, Material 3, single activity, MVVM (ViewModel + StateFlow),
  Navigation Compose, manual DI via `AppContainer` (no Hilt).
- minSdk 33, targetSdk = latest stable, Gradle Kotlin DSL, R8 on release.
- Room + SQLCipher (`net.zetetic:sqlcipher-android`) for storage.
- Android Keystore AES-256-GCM key (`setUserAuthenticationRequired(true)`,
  `AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`, StrongBox when available,
  `setInvalidatedByBiometricEnrollment(false)`) wraps a random 32-byte DB passphrase.
  Do NOT use `setUnlockedDeviceRequired(true)`: after a "weak" (Class 2) face unlock such keys
  stay unusable (seen on an Honor Magic Pad 4). Version 1 keys had it; they are replaced after
  the next successful unlock (`DSK1` → `DSK2` wrapped-key file). Unlock via BiometricPrompt with a `CryptoObject`; zero the
  passphrase bytes after opening the DB.
- AlarmManager exact alarms (`SCHEDULE_EXACT_ALARM`, inexact 10-minute window without it) for dose
  reminders: `DosePlan` (times, start day, names only if shown) is copied from the database on
  every unlock into `dose_plan.bin`, encrypted with the settings key; one alarm at a time, one
  notification per time, which only opens the medications screen. After a reboot, reminders that
  fell while off are mentioned once (`handledUpTo`). The plan also holds `LowStock`: the day each
  medication reaches its reorder threshold if doses are taken as scheduled; the next dose alarm
  from that day shows one "may be running low" notification per episode.
- WorkManager one-time work, rescheduled after each fire, for the reminder: weekly, chosen days or
  every day, one time for all days or per-day times (`ReminderPlan` picks the next slot).
- `android.graphics.pdf.PdfDocument` for the PDF report; hand-written CSV writer. With "Include
  medications", the PDF adds a per-medication page (taken, skipped, not recorded, as needed) and
  the CSV export shares a second file of doses (`DoseReport`).
- Charts (Trends screen from the diary top bar, and a PDF page with "Include charts"): `Charts`
  builds the data (pure Kotlin, tested), `ChartPainter` draws it on a platform `Canvas`, so the app
  (Compose `nativeCanvas`) and the PDF share one drawing. Neutral inks, round grid values only; no
  target bands or good/bad colours.
- Storage Access Framework for backup files; FileProvider + share sheet for exports.
- Backup: `DSC1` format, AES-256-GCM, PBKDF2-HMAC-SHA256 with 600,000 iterations,
  16-byte salt, 12-byte IV, JSON payload (v4: entries, settings incl. dose reminder switches and stock view, medications, dose logs;
  older payloads read with no medications and default dose settings).

## Layout

```
app/src/main/java/dev/spike/desalute/
  MainActivity.kt, AppContainer.kt
  data/       Entry, EntryDao, AppDatabase, migrations, EntryRepository,
              Medication, MedicationDao, MedicationRepository, DoseSlots
  security/   KeystoreManager, DbKeyProvider, BiometricAuthenticator, LockState
  reminder/   ReminderScheduler, ReminderWorker, BootReceiver
  export/     PdfReportWriter, CsvWriter, ShareHelper
  backup/     BackupFormat, BackupCrypto, BackupManager
  ui/         lock/, diary/, entry/, export/, settings/, onboarding/, medication/, theme/
app/schemas/  Room schema JSON (exportSchema = true)
```

## Data model

- `Entry` (schema v3): measuredAt, zoneId, systolic?, diastolic?, pulse?, note, createdAt,
  updatedAt, weightGrams? (kg × 1000, multiple of 100). Blood pressure and pulse are all present
  or all null.
- `GlucoseReading`: entryId (FK, cascade delete), context enum
  (`FASTING`, `PRE_MEAL`, `POST_MEAL`, `BEDTIME`, `OTHER`), valueMgDl, measuredAt?.
  The UI creates at most one reading per Entry, of the type the user picks; keep the model general.
- An Entry has any of glucose, blood pressure with pulse, and weight, and can be added at any
  time. Every measurement is optional unless the user marks it *required* (`RequiredMeasure`:
  FASTING_GLUCOSE, BLOOD_PRESSURE, WEIGHT; chips on the first-run reminder step and in Settings ›
  Reminder). New installs require nothing; settings and backups from before 1.7.0 require all three.
- A week is *complete* when one day (in the entries' own time zone) has every required measurement,
  possibly across several entries of that day (`Completeness.coveredDates`).
- Missed weeks are computed, never stored: an ISO week (Mon–Sun) with no complete day
  between the first Entry of any kind and the last completed week. Shown as muted rows in
  the diary and as "no entry" rows plus a count in the PDF. With nothing required there are no
  missed weeks and no "this week" card.
- `Medication` (schema v4): name, unitsPerBox, stock (units left, never negative), reorderDays
  (0 = no warning). `MedicationTime`: medicationId (FK, cascade), minuteOfDay, daysMask
  (bit = `DayOfWeek.ordinal`), units. `DoseLog`: medicationId (FK, cascade), scheduledAt? (the slot
  it answers; null = taken as needed), at, zoneId, status (`TAKEN`, `SKIPPED`), units (0 if skipped).
  One log per slot; "taken" subtracts its units from the stock in the same transaction and undo
  adds them back. Slots are computed (`DoseSlots`), never stored; unrecorded slots of the last
  7 days are offered for recording afterwards. The app only repeats what the user enters: no dose
  calculation, no interaction checks, no advice.
- Boxes on hand (`StockScreen`, from the medications top bar): `StockBoxes` turns stock into full
  boxes plus one open box; shown as a list or as 2.5D shelves in a cabinet whose doors swing open
  once (`StockView`, chosen in Settings). Box colours come from the name, never from the amount.
- Settings (encrypted DataStore, `SettingsCodec` v7): required measurements, reminder frequency/days/times, dose reminders on/off and show names, stock view (list/shelves), language, theme, Romanus-unlocked flag, auto-lock,
  optional PDF name (empty by default), last backup date.

## Validation (input plausibility, not medical targets)

glucose 20–600 mg/dL · systolic 60–260 · diastolic 30–160 and < systolic ·
pulse 30–220 · weight 20–350 kg, one decimal, comma or point · note ≤ 500 chars · date not
in the future · at least one of glucose, blood pressure (all three of systolic, diastolic,
pulse) or weight.

## Look and feel

- Default themes: follow system (Light/Dark), Light, Dark, Dracula (official Dracula
  palette). Plain Material 3 look and neutral launcher icon.
- Easter egg: 15 taps on the app version in Settings › About unlock the hidden
  **Romanus** theme. Countdown toast from tap 10 ("5 more…"); at 15 the toast says
  "Ave! Roman theme unlocked" / "Ave! Tema Romano sbloccato". Tap counter resets after
  a 2-second pause. Unlock flag persists in settings; Romanus then shows in the theme
  picker and can be switched off like any theme. Never mention it elsewhere in the UI.
- Romanus: marble white background, terracotta + bronze accents, Cinzel for title and
  headings only (bundled in `res/font`, OFL, never downloaded), laurel-wreath
  decoration, Roman-numeral week numbers in headings. Optional laurel launcher icon
  via `activity-alias` while Romanus is active.
- Body text and numbers in a plain, legible font in every theme.
- More hidden extras (never mentioned in the UI): **Legio Currit** runner (Romanus: long-press
  the laurel; best score in settings), **Idus Martiae** (15 March: dagger + "Cave Idus Martias!"
  on the lock screen and that day's reminder), **Lingua Latina** (typing `SPQR` as the PDF name
  unlocks a Latin UI; `values-la`, Latin dates/weekdays in `LocalizedDates`; the per-app
  `locales_config.xml` is hand-written with en/it only so Latin stays out of system settings).
  Every new string needs English, Italian and Latin.

## Wording and notices (keep in every change)

- Not a medical device: never claim to monitor, manage, diagnose, treat or prevent anything.
- No colours, icons or alarms that judge a value (no red/green on readings). The error colour is
  only for implausible input. Target ranges, if ever added: entered by the user, display only.
- "Not a medical device, not a substitute for your doctor" and "provided as is; no liability for
  lost data; without a backup data cannot be recovered" stay in Settings › About, on the first-run
  screen and in README/README_IT; the PDF footer keeps its short notice.
- Settings › About › Open source licences shows full texts from `res/raw/licence_*.txt`; a new
  dependency with a new licence adds its text there (SQLCipher's BSD licence requires it).
- `README.md` (English) and `README_IT.md` stay in step; `PRIVACY.md` must match the manifest's
  permissions.

## Key loss

Backups are optional. If the Keystore key is invalidated, explain it and offer restore.
Settings shows a persistent warning while no backup exists; first run mentions it once.

## Commands

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
./gradlew lint
./gradlew checkManifestHardening   # no INTERNET, no backup, only launcher exported
./gradlew assembleRelease
# after any dependency change, regenerate verification metadata with an EMPTY Gradle cache
# (a warm cache hides some BOM/parent POMs and CI then fails), then re-check from empty:
export GRADLE_USER_HOME=$(mktemp -d)
./gradlew --no-configuration-cache --write-verification-metadata sha256 assembleRelease
./gradlew --no-configuration-cache --write-verification-metadata sha256 lint testDebugUnitTest assembleDebug assembleDebugAndroidTest check
export GRADLE_USER_HOME=$(mktemp -d) && ./gradlew clean assembleRelease
# signed release: DSC_KEYSTORE_FILE, DSC_KEYSTORE_PASSWORD, DSC_KEY_ALIAS, DSC_KEY_PASSWORD
# from env or git-ignored keystore.properties; CI signs and publishes on tags v* (see README)
```

## Licence and release

- GPL-3.0 (`LICENSE` in repo root). Only add dependencies with GPL-3.0-compatible licences.
- Public on GitHub, mirrored to Codeberg. Signed APKs on GitHub Releases (Obtainium);
  aim for reproducible builds so F-Droid is possible later.
- README: privacy model (no internet permission), install, backup/restore.
- Store texts and icon for F-Droid live in `fastlane/metadata/android/{en-US,it}/` (F-Droid reads them
  from the tagged commit). Each release adds `changelogs/<versionCode>.txt` in both languages
  (max 500 characters) and keeps the APK name `de-salute-commentarius-vX.Y.Z.apk`, so F-Droid's
  reproducible-build check and auto update keep working.

## Working style

- The owner knows Python well and is newer to Kotlin/Android: explain non-obvious
  Android or Kotlin concepts briefly in commit messages or PR notes, not in code comments.
- Work milestone by milestone (see spec): 1 skeleton + hardening + CI, 2 encrypted
  storage + lock, 3 diary, 4 reminder, 5 export, 6 backup, 7 i18n/polish/tests/APK.
- Each milestone ends with passing unit tests and a debug build.
- Security-sensitive code (security/, backup/) gets tests for failure paths: wrong
  passphrase, tampered file, missing key.
