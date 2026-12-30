# Development checklist

Status: [x] done and verified · [~] built, needs real accounts/devices to verify · [ ] not started

## Phase 1 — Foundation
- [ ] Gradle project (AGP 9.2, Kotlin 2.4, Compose BOM, Material 3), debug/release build types, signing via ~/.gradle/gradle.properties
- [ ] Design system: colours, type, shapes, gradient cards, buttons, chips, podium, score type
- [ ] Navigation Compose graph + bottom bar (Home, Games, Leaderboard, Challenges, Profile)
- [ ] Splash (animated finger), onboarding (3 slides, Skip / Get Started)
- [ ] Auth: guest (anonymous), Google (Credential Manager), email/password, privacy + terms
- [ ] Home dashboard: header, daily hero with countdown + rank, featured / popular / recent / new

## Phase 2 — Game engine
- [ ] GameLogic / BaseGame / GameConfig / Rng / Difficulty / Geometry
- [ ] Play host: countdown, HUD, pause/resume, lifecycle auto-pause, game over, retry
- [ ] Procedural audio (tap, success, fail, celebrate, music loop) + haptics, independent toggles
- [ ] 10 games: tap_rush, dont_touch_red, perfect_drop, prism_hop, reaction_master, stack_master, ball_escape, number_blitz, jump_or_die, last_second
- [ ] Trending pack (8): chai_pour, hit_six, reel_rush, ladoo_catch, signal_go, rickshaw_rush, phone_balance, rangoli_dots; first 3 open, each goal reached opens the next
- [ ] All modes: classic, time attack 30/60, endless, daily, friend, tournament

## Phase 3 — Backend
- [ ] Firestore schema, rules, indexes
- [ ] startSession / submitScore with validation, rate limit, duplicate block
- [ ] Leaderboards: daily/weekly/monthly/all-time × global/country/friends, pagination, own rank
- [ ] Profiles + stats sync

## Phase 4 — Social
- [ ] Friend challenges + deep links + result comparison
- [ ] Daily challenge + rewards + streak
- [ ] Share result card (bitmap → share sheet)
- [ ] Achievements (9 badges)
- [ ] Referral with abuse limits, weekly champion, tournaments
- [ ] Push notifications (FCM) with per-type toggles

## Phase 5 — Monetization
- [ ] Play Billing subscription + server verification

## Phase 6 — Admin
- [ ] Web dashboard: KPIs, retention, boards, daily challenge, games, moderation, suspicious scores, rewards, notifications, monetization

## Phase 7 — Testing & launch
- [ ] Unit tests: every game's scoring, difficulty, collision, timer, reaction, PB, ranking, validation, daily rules, auth, purchases
- [ ] Functions tests
- [ ] Debug APK + release AAB configuration, R8 rules
- [ ] SETUP.md (Firebase, Play Console, signing, deploy)
- [ ] Device matrix (needs your devices / Firebase Test Lab)
