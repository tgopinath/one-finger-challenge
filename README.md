# One Finger Challenge

> One Finger. One Chance. One Champion.

A one-finger arcade platform for Android: 10 original mini-games, six modes, global
leaderboards, daily challenges, friend challenges, tournaments, achievements and a premium
subscription. The app shows no ads.

| Part | Where | Stack |
|------|-------|-------|
| Android app | `app/` | Kotlin, Jetpack Compose, Material 3, MVVM, Coroutines/Flow, Navigation Compose, DataStore |
| Backend | `functions/`, `firestore.rules`, `firestore.indexes.json` | Firebase Auth, Firestore, Cloud Functions (TypeScript), FCM, App Check |
| Admin dashboard | `admin/` | Static web app on Firebase Hosting |

## Games

Tap Rush · Don't Touch Red · Perfect Drop · Prism Hop · Reaction Master · Stack Master ·
Ball Escape · Number Blitz · Jump or Die · Last Second

**Prism Blaze** (streak power-up in Prism Hop): clear 5 gates in a row with one or two hops each
and the ball blazes white for 6 seconds; the next wrong-colour gate it meets is smashed instead of
ending the run.

Every game is a pure-Kotlin state machine (`app/src/main/java/.../games/<game>/<Game>Logic.kt`)
with a separate Canvas renderer, so the rules are unit tested on the JVM. Art and sound are
generated in code — no image or audio assets to license.

## Docs

- [Architecture & data contract](docs/ARCHITECTURE.md)
- [Setup, release & Play Store](docs/SETUP.md)
- [Backend deploy, admin, error codes](docs/BACKEND.md)
- [Development checklist](docs/CHECKLIST.md)

## Quick start

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:testDebugUnitTest :app:assembleDebug
(cd functions && npm ci && npm run build && npm test)
```
