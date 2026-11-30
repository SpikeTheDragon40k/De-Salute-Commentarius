# De Salute Commentarius

A private, offline Android diary for one weekly health entry: **fasting glucose**, **blood
pressure**, **pulse** and **weight**, with an optional note. In English and Italian.

- Diary table, newest first, with missed weeks marked
- Extra measurements at any time: any of glucose (fasting, before or after a meal, bedtime,
  other), blood pressure with pulse, and weight
- Add, edit and delete entries, with checks that catch typos
- Weekly reminder on the day and time you choose
- PDF report for your doctor and CSV for a spreadsheet, shared through Android's share sheet
- Passphrase-encrypted backup and restore
- Light, Dark and Dracula themes (or follow the system)

Free software under the [GNU GPL v3.0](LICENSE). No accounts, no ads, no tracking.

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
- **Reminders say nothing.** The notification only says it is time for your weekly entry.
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
  how many entries it contains and replaces the current diary only after you confirm. After a lost
  key, start a new diary and restore into it.

File format (`DSC1`): magic, format version, 16-byte salt, PBKDF2-HMAC-SHA256 iteration count
(600,000), 12-byte IV, then AES-256-GCM over a JSON document with all entries and preferences. The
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

## Licence

GNU General Public License v3.0, see [LICENSE](LICENSE). Third-party components: AndroidX, Kotlin
and Okio (Apache 2.0), SQLCipher (BSD-style), and the Cinzel font used by an optional theme
(SIL Open Font License 1.1, see [third_party/Cinzel-OFL.txt](third_party/Cinzel-OFL.txt)).
