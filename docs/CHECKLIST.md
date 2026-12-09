# Development checklist

Status: [x] done and verified · [~] built, needs real accounts/devices to verify · [ ] not started

## Phase 1 — Foundation
- [x] Gradle project (AGP 9.2, Kotlin 2.4, Compose BOM, Material 3), debug/release build types, signing via ~/.gradle/gradle.properties
- [x] Design system: colours, type, shapes, gradient cards, buttons, chips, podium, score type
- [x] Navigation Compose graph + bottom bar (Home, Games, Leaderboard, Challenges, Profile)
- [x] Splash (animated finger), onboarding (3 slides, Skip / Get Started)
- [~] Auth: guest (anonymous), Google (Credential Manager), email/password, privacy + terms
- [x] Home dashboard: header, daily hero with countdown + rank, featured / popular / recent / new

## Phase 2 — Game engine
- [x] GameLogic / BaseGame / GameConfig / Rng / Difficulty / Geometry
- [x] Play host: countdown, HUD, pause/resume, lifecycle auto-pause, game over, retry
- [x] Procedural audio (tap, success, fail, celebrate, music loop) + haptics, independent toggles
- [x] 10 games: tap_rush, dont_touch_red, perfect_drop, prism_hop, reaction_master, stack_master, ball_escape, number_blitz, jump_or_die, last_second
- [x] All modes: classic, time attack 30/60, endless, daily, friend, tournament

## Phase 3 — Backend
- [~] Firestore schema, rules, indexes
- [~] startSession / submitScore with validation, rate limit, duplicate block
- [~] Leaderboards: daily/weekly/monthly/all-time × global/country/friends, pagination, own rank
- [~] Profiles + stats sync

## Phase 4 — Social
- [~] Friend challenges + deep links + result comparison
- [x] Daily challenge + rewards + streak
- [x] Share result card (bitmap → share sheet)
- [x] Achievements (9 badges)
- [~] Referral with abuse limits, weekly champion, tournaments
- [~] Push notifications (FCM) with per-type toggles

## Phase 5 — Monetization
- [~] Play Billing subscription + server verification

## Phase 6 — Admin
- [~] Web dashboard: KPIs, retention, boards, daily challenge, games, moderation, suspicious scores, rewards, notifications, monetization

## Phase 7 — Testing & launch
- [x] Unit tests: every game's scoring, difficulty, collision, timer, reaction, PB, ranking, validation, daily rules, auth, purchases
- [x] Functions tests
- [~] Debug APK + release AAB configuration, R8 rules
- [x] SETUP.md (Firebase, Play Console, signing, deploy)
- [~] Device matrix (needs your devices / Firebase Test Lab)
