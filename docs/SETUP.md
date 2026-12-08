# Setup & deployment

## 1. Build the app (works with no accounts at all)

Requirements: Android Studio (its bundled JDK 25), Android SDK 36/37.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:testDebugUnitTest      # 80 JVM + Robolectric tests
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

Without `app/google-services.json` the app builds in **local mode**: all 10 games, modes,
personal bests, streaks, achievements, offline friend-challenge links, sharing and the shop
work; global leaderboards, accounts, friends, tournaments, server rewards and purchases show
an "online features are off in this build" state. Debug builds use Google's AdMob test ids.

## 2. Turn on online features (Firebase)

1. Create a Firebase project (Blaze plan, needed for Cloud Functions and scheduled jobs).
2. Add an Android app with package `com.gopinath.onefinger` (and `com.gopinath.onefinger.debug`
   for debug builds). Add the SHA-1/SHA-256 of your debug and release keys.
3. Download `google-services.json` into `app/`. The build detects it and switches on Firebase,
   Crashlytics and Analytics automatically.
4. Authentication → enable **Anonymous**, **Google** and **Email/Password**.
5. Copy the **Web client id** (Authentication → Google → Web SDK configuration) into
   `~/.gradle/gradle.properties`:
   ```properties
   onefinger.googleWebClientId=1234567890-abc.apps.googleusercontent.com
   ```
6. App Check → register the app with **Play Integrity**. In debug builds the App Check debug
   provider prints a token to logcat; add it under App Check → Manage debug tokens.
7. Deploy rules, indexes, functions and the dashboard — see `docs/BACKEND.md`.

## 3. Release configuration

Put secrets in `~/.gradle/gradle.properties`, never in the repo:

```properties
release.storeFile=/absolute/path/onefinger-upload.jks
release.storePassword=…
release.keyAlias=onefinger
release.keyPassword=…
onefinger.admobAppId=ca-app-pub-XXXX~YYYY
onefinger.admobInterstitialId=ca-app-pub-XXXX/IIII
onefinger.admobRewardedId=ca-app-pub-XXXX/RRRR
onefinger.linkHost=onefinger.baniantreee.com
onefinger.privacyUrl=https://onefinger.baniantreee.com/privacy
onefinger.termsUrl=https://onefinger.baniantreee.com/terms
```

```bash
keytool -genkey -v -keystore onefinger-upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias onefinger
./gradlew :app:bundleRelease     # app/build/outputs/bundle/release/app-release.aab  (Play upload)
./gradlew :app:assembleRelease   # app/build/outputs/apk/release/app-release.apk
```

Release builds are minified with R8 (`app/proguard-rules.pro`). If the AdMob ids are blank the
release build simply shows no ads.

## 4. Google Play Console

- Create the app, upload the AAB to internal testing first.
- Monetization → Subscriptions → product **`ofc_premium`** with base plans **`monthly`** and
  **`yearly`** (ids containing "year" are labelled Yearly in the app).
- Link a Google Cloud service account with *View financial data* + *Manage orders* so the
  `verifyPurchase` function can call the Play Developer API (`docs/BACKEND.md` §2).
- Data safety: the app collects user ID, username, country, game activity, device ids (ads,
  analytics, crash logs) and email when the player signs in.
- Content rating: no gambling, no real-money prizes; coins are cosmetic only.

## 5. AdMob

Create an app + one interstitial and one rewarded unit, then fill the ids above. Set up the
GDPR/US-state consent messages in AdMob → Privacy & messaging; the app shows them through
Google UMP and exposes "Ad privacy choices" in Settings when required.

## 6. Links

`onefinger.linkHost` must serve the landing page from `admin/link.html` (Firebase Hosting
rewrites `/c/**` and `/i/**`) and `/.well-known/assetlinks.json` with your release SHA-256 so
links open the app directly. The privacy policy and terms URLs must point at your own pages.

## 7. Device testing checklist

Not yet run on hardware; do these on a low-end phone, a mid-range phone and a tablet:

- [ ] Airplane mode mid-run → run finishes, shows "saved — will be ranked when online", ranks after reconnect (within 30 min)
- [ ] Background the app mid-run → auto-pauses; resume restarts a 3-2-1 countdown
- [ ] Incoming call / notification shade during play → paused
- [ ] Rotate / split-screen → portrait-locked activity, no crash
- [ ] Switch quickly between all 10 games 20× → no crash or leak (Android Studio profiler)
- [ ] 60 FPS in each game (Profile GPU rendering) on the low-end device
- [ ] Sound, music and vibration toggles each work on their own
- [ ] Open a challenge link from WhatsApp with the app installed and not installed
- [ ] Purchase with a Play license tester; cancel; restore on a second device
