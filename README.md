# De Salute Commentarius

A private, offline Android diary for one weekly health entry: fasting glucose, blood pressure
and pulse, with an optional note.

> **Status:** early development (milestone 6 of 7). Not ready for real use yet.

## Privacy model

- **No internet permission.** The app cannot reach the network. The build fails if
  `android.permission.INTERNET` ever appears in the merged manifest, including when a library
  tries to add it.
- **Encrypted at rest:** the diary lives in a SQLCipher database. Its random 256-bit key is
  stored only wrapped by an Android Keystore key (hardware-backed, StrongBox when available) that
  works only right after you unlock with your fingerprint or screen lock. The app refuses to set
  up on a phone without a screen lock, and locks itself after a minute in the background.
- **No Android backup or device transfer:** `allowBackup="false"` and data-extraction rules
  that exclude everything. Use the app's own passphrase-encrypted backup instead.
- **No screenshots or recents preview** (`FLAG_SECURE`).
- No accounts, analytics, crash reporting or ads. No personal data is hard-coded.

## Install

Signed APKs will be published on GitHub Releases and can be installed and kept up to date with
[Obtainium](https://github.com/ImranR98/Obtainium). Requires Android 13 or later.

## Backup and restore

Planned for milestone 6: a manual backup file encrypted with a passphrase you choose
(AES-256-GCM, PBKDF2-HMAC-SHA256, 600,000 iterations), saved wherever you pick. Without a backup,
losing your phone or removing its screen lock means losing the diary.

## Building

Requires JDK 17+ and the Android SDK (`sdk.dir` in `local.properties` or `ANDROID_HOME`).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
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

## Licence

GNU General Public License v3.0, see [LICENSE](LICENSE).
