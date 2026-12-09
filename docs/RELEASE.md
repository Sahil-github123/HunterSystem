# Hunter System: release APK guide

The release build is the real app: smaller and faster than the debug build (R8 shrinking and optimisation), signed with your own key, and installable on any Android 8.0+ phone.

## 1. Create your signing key (one time)

`keytool` comes with Java, which you already have.

```bash
mkdir -p ~/keys
keytool -genkeypair -v -keystore ~/keys/hunter-release.jks -alias hunter -keyalg RSA -keysize 2048 -validity 10000
```

It asks for a password (twice) and some name fields; any values are fine (e.g. your first name, "Personal", "IN"). Type `yes` at the end.

## 2. Tell Gradle where the key is (one time)

Replace `YOUR_PASSWORD` with the password from step 1 (it's used for both lines):

```bash
cat > ~/HunterSystem/keystore.properties <<'EOF'
storeFile=/home/sahilp/keys/hunter-release.jks
storePassword=YOUR_PASSWORD
keyAlias=hunter
keyPassword=YOUR_PASSWORD
EOF
chmod 600 ~/HunterSystem/keystore.properties
```

`keystore.properties` and `*.jks` are in `.gitignore`, so they never go to GitHub.

## 3. Back up the key (important)

Copy `~/keys/hunter-release.jks` and the password somewhere safe (a USB drive, or Google Drive in a private folder). **If you lose the key, you can't publish updates:** phones would refuse the new APK and you'd have to uninstall (losing data on that phone, unless restored from a backup file).

## 4. Build the release APK

```bash
cd ~/HunterSystem && ./gradlew assembleRelease
ls -lh app/build/outputs/apk/release/
```

The file is `app/build/outputs/apk/release/app-release.apk`. If you only see `app-release-unsigned.apk`, step 2 is missing or the path in `keystore.properties` is wrong.

## 5. Move your data from the test build to the real app

The debug build (`Hunter (debug)`) and the release build (`Hunter System`) are separate apps with separate data.

1. In **Hunter (debug)**: Profile → Data → **Save to file** (or Share backup to Drive).
2. Install the release app:
   ```bash
   adb install app/build/outputs/apk/release/app-release.apk
   ```
3. Open **Hunter System**. On the first screen tap **Restore from a backup file** and pick the backup. Everything comes back (photos excepted: set them again on the Rank tab).
4. When you've checked it, remove the test build: `adb uninstall app.huntersystem.debug`

## 6. Updating later

For each new version I bump `versionCode` in `app/build.gradle.kts`. You run:

```bash
cd ~/HunterSystem && git pull && ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

`-r` replaces the app and **keeps all data**, as long as it's signed with the same key. The database migrates itself (v1 → v2 → v3 so far).

## 7. Sharing with friends

- Send `app-release.apk` over WhatsApp, Telegram or Drive.
- On their phone: tap the file → allow **Install unknown apps** for that app when asked → Install. Play Protect may say the developer is unknown: tap **More details → Install anyway**.
- For updates, send them the new APK; installing it over the old one keeps their data.
- Their data stays on their phone. No account, nothing is sent anywhere (the app has no internet permission).

## Size notes

- R8 removes unused code and resources (`isMinifyEnabled`, `isShrinkResources`).
- Per-ABI split APKs aren't worth it here: the only native library is a tiny one from Compose, so a single universal APK is simplest to share.
- An Android App Bundle (`.aab`) is only for the Play Store, so it isn't used.
