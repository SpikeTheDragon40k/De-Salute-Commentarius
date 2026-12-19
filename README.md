# De Salute Commentarius

🇮🇹 [Per il README italiano clicca qui](README_IT.md)

A private, offline Android health diary for your own measurements: **glucose**, **blood
pressure** with **pulse**, and **weight**, with an optional note. You choose which ones you want
every week; all the others stay optional. In
English and Italian.

> **Not a medical device.** The app does not replace your doctor. It only stores the values you
> type in and shows them back to you; it does not assess them, flag them or give advice. See
> [Disclaimer](#disclaimer).

- Diary table, newest first. Weeks without the measurements you marked as required are shown
  as missed (a week counts when one day has all of them); mark none to keep everything optional
- Extra measurements at any time: any of glucose (fasting, before or after a meal, bedtime,
  other), blood pressure with pulse, and weight
- Add, edit and delete entries, with checks that catch typos
- Medications: your own schedule for each one (times, days, units per dose), each dose recorded
  as taken or skipped, units left with a warning when it is time to reorder. Doses from the last
  7 days with nothing recorded, for example while the phone was off, can be recorded afterwards.
  On-time notifications at each dose time (several medications at the same time share one); they
  only bring you back to the app, where you record the dose, and one when a medication may be
  running low. Names are hidden unless you choose to show them
- Boxes on hand: a summary of the boxes you have (full ones and the open one), as a list or as
  shelves in a cabinet whose doors swing open, with each box labelled with its medication (choose
  in Settings)
- Reminder weekly, on the days you choose (e.g. Mon, Wed, Fri) or every day, at one time for all
  days or a different time per day
- Trends: a chart of each measurement over the last 3 months, the last year or everything (fasting
  glucose as a line, other glucose readings as dots, systolic and diastolic together). The charts
  only join the values you entered; nothing is marked as good or bad
- PDF report you can show your doctor and CSV for a spreadsheet, shared through Android's share
  sheet, optionally with a page of charts and with the medications (a summary page in the PDF,
  every dose in a second CSV)
- Passphrase-encrypted backup and restore
- Light, Dark and Dracula themes (or follow the system)

Free software under the [GNU GPL v3.0](LICENSE). No accounts, no ads, no tracking. Privacy
policy: [PRIVACY.md](PRIVACY.md).

## Privacy model

- **No internet permission.** The app cannot reach the network at all. The build fails if
  `android.permission.INTERNET` appears in the merged manifest, including when a library tries to
  add it. Every exported component except the launcher, Android backup, and WorkManager's
  `ACCESS_NETWORK_STATE` are checked the same way.
- **Encrypted at rest.** The diary is a SQLCipher database with a random 256-bit key. That key is
  stored only wrapped by an Android Keystore key (hardware-backed, StrongBox when available) that
  works only right after you unlock with your fingerprint or screen lock. The app refuses to set
  up on a phone without a screen lock.
- **Locks itself.** After 1 minute in the background by default (immediately or 5 minutes are
  options); the database is closed and the screens' data cleared.
- **Settings** are encrypted too, with a separate Keystore key. They hold preferences only.
- **No Android backup or device transfer** (`allowBackup="false"`, data-extraction rules that
  exclude everything). Use the app's own encrypted backup instead.
- **No screenshots or recents preview** (`FLAG_SECURE`), and the keyboard is asked not to learn
  what you type.
- **Reminders say nothing.** The notification only says it is time for your weekly entry (or
  "Time for a measurement" when it fires on more than one day). Medication reminders say only
  that a medication is due, unless you turn on names; the lock screen never shows them.
- **Exports are the only unencrypted files.** They are created when you share them, in the app's
  private cache, and deleted at the next export or app start. What you share is up to you.

Limits: a rooted or compromised phone is out of scope. Text fields keep their own copy of what you
type in memory while the screen is open.

## Install

Requires Android 13 or later.

Signed APKs are published on [GitHub Releases](../../releases). The easiest way to install and
keep the app up to date is [Obtainium](https://github.com/ImranR98/Obtainium): add this
repository's URL as an app source. You can also download the APK and open it on the phone (allow
installing from your browser or file manager when asked). Each release lists the APK's SHA-256.
The signing certificate's SHA-256 is
`f4c58fc26ea983abef610492ac72e972c5ec45c36f2ddd914de9303e5ada7c4b`.

On first start the app explains what it does, creates the encrypted diary (you confirm with your
fingerprint or screen lock) and lets you choose the reminder day and time.

## Backup and restore

Backups are optional but strongly recommended: **if the phone is lost, reset, or its screen lock is
removed, the diary cannot be recovered without one.** Settings shows a warning while you have no
backup, or when the last one is older than three months.

- **Create:** Settings › Backup › Create backup. Choose where to save
  `desalute-backup-YYYY-MM-DD.dsc` (phone storage, a USB stick, a cloud app's folder), then pick a
  passphrase of at least 12 characters. The passphrase is never stored: keep it somewhere safe.
- **Restore:** Settings › Backup › Restore, pick the file and enter its passphrase. The app shows
  how many entries and medications it contains and replaces the current diary and medications only
  after you confirm. After a lost
  key, start a new diary and restore into it.

File format (`DSC1`): magic, format version, 16-byte salt, PBKDF2-HMAC-SHA256 iteration count
(600,000), 12-byte IV, then AES-256-GCM over a JSON document with all entries, medications, doses and preferences. The
header is authenticated, so a changed or truncated file is rejected, and every value is checked
again on restore.

## Building

Requires JDK 17+ and the Android SDK (`sdk.dir` in `local.properties` or `ANDROID_HOME`).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest   # needs a device or emulator
./gradlew lint
./gradlew checkManifestHardening
./gradlew assembleRelease
```

Dependencies are pinned in `gradle/libs.versions.toml` and checked against
`gradle/verification-metadata.xml`. After changing a dependency, regenerate it starting from an
empty Gradle cache (a warm cache can hide some metadata files that CI then rejects):

```
export GRADLE_USER_HOME=$(mktemp -d)
./gradlew --no-configuration-cache --write-verification-metadata sha256 assembleRelease
./gradlew --no-configuration-cache --write-verification-metadata sha256 lint testDebugUnitTest assembleDebug assembleDebugAndroidTest check
```

## Releasing

Release APKs are signed with a key that never enters the repository.

1. Once: create a keystore and keep it offline, with a backup (losing it means users must
   uninstall to update):
   `keytool -genkeypair -keystore release.jks -alias desalute -keyalg RSA -keysize 4096 -validity 10000`
2. Once: in the GitHub repository settings add the secrets `DSC_KEYSTORE_BASE64`
   (`base64 -w0 release.jks`), `DSC_KEYSTORE_PASSWORD`, `DSC_KEY_ALIAS` and `DSC_KEY_PASSWORD`.
3. Each release: bump `versionCode` and `versionName` in `app/build.gradle.kts` and merge to
   `main`, then start the release either way:
   - **without git** (also from the GitHub app on a phone): Actions › Build › Run workflow, branch
     `main`, version e.g. `1.1.1`; or
   - **with git:** `git tag v1.1.1 && git push origin v1.1.1`.

   The workflow checks the version matches `versionName`, builds, signs, verifies and publishes
   the APK and its SHA-256 on GitHub Releases (creating the tag if needed). If a release with
   that name was already created by hand, it uploads the files into it.

To sign locally instead, put the same four values in a git-ignored `keystore.properties`
(`DSC_KEYSTORE_FILE=/path/to/release.jks` and the three passwords/alias) and run
`./gradlew assembleRelease`.

The build avoids non-reproducible extras (no Google dependency blob in the APK, native libraries
kept as shipped) with F-Droid in mind.

## Disclaimer

- **Not a medical device** and not a substitute for your doctor. The app does not diagnose,
  treat or prevent anything. The validation ranges (for example glucose 20–600 mg/dL) only catch
  typing mistakes; they are not medical targets, and values inside them are not "good".
- **Medications:** the app only repeats the schedule, doses and stock you enter. It does not check
  doses or interactions and gives no advice. Always follow your doctor's or pharmacist's
  instructions.
- **Provided as is**, without any warranty (GPL-3.0, sections 15–16). Check the values you enter.
  The authors accept no liability for lost or incorrect data.
- **Without a backup, your data cannot be recovered** if the phone is lost or reset or its screen
  lock is removed.

## Licence

GNU General Public License v3.0, see [LICENSE](LICENSE). Third-party components:

| Component | Licence |
|---|---|
| AndroidX, Jetpack Compose, Kotlin, Okio | Apache License 2.0 |
| SQLCipher for Android (© Zetetic LLC) | BSD 3-clause; bundles SQLite and LibTomCrypt (public domain) |
| Cinzel font, used by an optional theme | SIL Open Font License 1.1 ([third_party/Cinzel-OFL.txt](third_party/Cinzel-OFL.txt)) |

The full text of each licence is in the app under Settings › About › Open source licences.
