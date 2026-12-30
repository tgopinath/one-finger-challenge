# One Finger Challenge — Architecture

> One Finger. One Chance. One Champion.

This file is the contract between the Android app (`app/`), the Firebase backend
(`functions/`, `firestore.rules`, `firestore.indexes.json`) and the admin dashboard
(`admin/`). Change the contract here first.

## 1. Repository layout

```
one-finger-challenge/
├── app/                      Android app (Kotlin, Compose, Material 3, MVVM)
│   └── src/main/java/com/gopinath/onefinger/
│       ├── core/engine/      Game engine: GameLogic, BaseGame, GameConfig, Rng, Difficulty, Geometry
│       ├── core/audio/       Procedural synth (no audio files, no licensed music)
│       ├── core/haptics/     Vibration wrapper
│       ├── games/<game>/     One package per game: <Game>Logic.kt (pure Kotlin) + <Game>Renderer.kt (Canvas)
│       ├── data/model/       Domain models
│       ├── data/local/       DataStore-backed offline store (profile, bests, history, settings)
│       ├── data/remote/      Firebase backend (guarded by BuildConfig.FIREBASE_CONFIGURED)
│       ├── data/repo/        Repositories used by ViewModels (local-first, cloud sync when online)
│       ├── domain/           Pure rules: scoring caps, achievements, streaks, daily challenge, periods
│       ├── monetization/     Play Billing (premium subscription + entitlement)
│       ├── notifications/    FCM service + channels
│       └── ui/               theme/, components/, nav/, screens/<screen>/
├── functions/                Cloud Functions (TypeScript, Node 22)
├── admin/                    Admin dashboard (static web app on Firebase Hosting)
├── firestore.rules
├── firestore.indexes.json
├── firebase.json
└── docs/                     ARCHITECTURE.md, SETUP.md, CHECKLIST.md
```

## 2. Game engine

Every game is a pure-Kotlin state machine with no Android imports, so the scoring,
difficulty, collision and timer rules are unit tested on the JVM.

```kotlin
interface GameLogic {
    val id: GameId
    fun start(width: Float, height: Float, config: GameConfig)
    fun update(dtMs: Long)          // fixed-step friendly; dt is clamped to 50 ms
    fun onTap(x: Float, y: Float)   // the only input: one finger
    val status: RunStatus           // Running | Over
    val hud: Hud                    // score, time left, lives, label
    fun drainEvents(): List<GameEvent>   // Tap, Hit, Perfect, Coin, Miss, Fail, LevelUp → audio + haptics
    fun result(): RunResult         // score, durationMs, stats (map) for the game-over screen and the server
    val canContinue: Boolean; fun continueRun()
}
```

`BaseGame` owns elapsed time, the seeded `Rng`, the time-attack clock, lives and the
event queue. A renderer is `fun DrawScope.render(logic, textMeasurer)`; the host
(`PlayScreen`) runs a `withFrameNanos` loop, bumps one frame counter that only the
Canvas draw phase reads (no recomposition per frame), auto-pauses on `ON_PAUSE`,
and shows countdown → HUD → pause sheet → game-over.

Adding a game = one `GameInfo` entry in `GameRegistry` + a logic + a renderer.

### Games (ids are stable, used by the server)

| id | Title | Core rule | Score |
|----|-------|-----------|-------|
| `tap_rush` | Tap Rush | Targets pop up and shrink; skull targets are dangerous | +10 hit (+combo), −5 expired, −15 skull |
| `dont_touch_red` | Don't Touch Red | Tap green/blue circles, a red tap ends the run, missed circles cost a life | +1 per circle, +2 for small fast ones |
| `perfect_drop` | Perfect Drop | A block slides on a crane rail; tap to drop it, it falls onto the stack; overhang is sliced | 1 per placement, +2 perfect, × combo |
| `prism_hop` | Prism Hop | Ball hops up through sliding colour gates; pass only through your colour; prisms change colour | 1 per gate, +1 per prism |
| `reaction_master` | Reaction Master | Wait, then tap on the signal; early = false start | Σ max(0, 1000 − ms) over 5 rounds |
| `stack_master` | Stack Master | Platforms slide in from alternating sides; tap to lock; misalignment narrows | 1 per layer, +3 perfect, regrow after 4 perfects |
| `ball_escape` | Ball Escape | Ball zig-zags up a maze corridor; tap flips direction; collect coins | distance/10 + 5 per coin |
| `number_blitz` | Number Blitz | Tap numbers in ascending order; boards grow and the clock tightens | +10 per number, −15 wrong, +50 per board |
| `jump_or_die` | Jump or Die | Auto-runner; one tap = one fixed jump | metres run |
| `last_second` | Last Second | Stop the clock at exactly the target time; the display hides after a while | Σ max(0, 1000 − diff ms) over 3 rounds |

### Trending pack (`domain/TrendingPack.kt`)

Eight original games themed on everyday Indian internet culture. No characters, music,
brands, real people or meme images: every visual is drawn in code. The first three are open;
reaching a pack game's goal score (in any mode, from personal bests) opens the next one in pack
order. Locks apply only when a player picks a game; daily, tournament and friend runs always
open. The pack is **not** part of the daily rotation, which stays on the original ten games.
Classic/endless have 3 lives where noted; the 30 s / 60 s modes swap lives for small penalties.

| id | Title | Core rule | Score | Goal |
|----|-------|-----------|-------|------|
| `chai_pour` | Chai Pour | Tap to start pouring, tap to stop on the line; pours speed up, the good band narrows | perfect 10 + 2 × streak (max +10), good 3–9 | 50 |
| `hit_six` | Sixer Time | Tap as the ball reaches the bat; ±35 ms six, ±80 four, ±140 single, else a wicket (3) | runs | 24 |
| `reel_rush` | Reel Rush | Like only reels of the trending topic as the feed scrolls; the trend switches every 6–9 reels | 10 + 2 × combo (max +20) | 150 |
| `ladoo_catch` | Ladoo Catch | Tap a column to slide the plate; catch ladoos, dodge chillies | 2 (+1 per 5 combo, max +3), golden 10 | 40 |
| `signal_go` | Signal Go | Tap on green; red/amber tease = jumped, late = honk, walk sign = hold | 10–100 by reaction, +5 per held walk sign | 300 |
| `rickshaw_rush` | Rickshaw Rush | Tap left/right half to change lane on a 3-lane road; every row is provably escapable | metres (screen height = 10 m) + 5 per token | 100 |
| `phone_balance` | Don't Drop the Phone | Tap the side the phone leans to; notification buzzes knock it; drops at 55° | 10 per second + 3 per buzz survived | 150 |
| `rangoli_dots` | Rangoli Dots | Repeat a lit dot sequence on a diamond grid; +1 dot per pattern, grid grows 3→4→5 | 2 per dot + 5 × length per pattern | 50 |

### Modes

| Mode | Rule | Ranked? |
|------|------|---------|
| `classic` | The game's natural rules | yes |
| `time_attack` | Same game against a 30 s or 60 s clock (`time_attack_30`, `time_attack_60`) | yes |
| `endless` | No clock, lives where the game has them, difficulty ramps forever | yes |
| `daily` | Today's game, seed and rules shared by everyone | yes (daily board) |
| `friend` | Classic rules with the challenger's seed | challenge only |
| `tournament` | Fixed game + mode + seed set by admins, time-boxed | tournament board |

Seeds: `seed = fnv1a32("<gameId>|<mode>|<key>")` where `key` is the UTC date for the
daily, the challenge id for friend challenges, the tournament id for tournaments, and
a random value for everything else. Kotlin (`domain/Seeds.kt`) and TypeScript
(`functions/src/seeds.ts`) implement the same FNV-1a 32-bit hash.

## 3. Data model (Firestore)

All timestamps are Firestore `Timestamp`s. **(S)** = written only by Cloud Functions
(Admin SDK). Clients never write official scores, leaderboards, coins or premium.

| Collection | Fields | Writers |
|-----------|--------|---------|
| `users/{uid}` | uid, username, usernameLower, email, avatarId, avatarUrl, countryCode, createdAt, totalGamesPlayed (S), totalPlayTimeMs (S), totalCoins (S), premiumStatus (S: `none`/`active`/`grace`/`expired`), premiumUntil (S), streakDays (S), lastPlayedDay (S), referralCode (S), referredBy (S), banned (S), fcmToken | owner may write only username/usernameLower/avatarId/avatarUrl/countryCode/fcmToken |
| `games/{gameId}` | gameId, title, description, thumbnailUrl, category, isActive, difficulty, averageDuration, version, featured, isNew | admin |
| `game_sessions/{sessionId}` | sessionId, uid, gameId, mode, seed, challengeId?, tournamentId?, startedAt, completedAt, submittedScore, validatedScore, status (`started`/`validated`/`rejected`/`expired`), rejectReason? | (S) |
| `scores/{scoreId}` | scoreId (= sessionId), uid, gameId, mode, score, durationMs, achievedAt, verified, leaderboardPeriod, flagged, flagReasons[] | (S) |
| `leaderboards/{boardId}` | leaderboardId, gameId, mode, period (`daily`/`weekly`/`monthly`/`alltime`), periodKey, countryCode (`ALL`), updatedAt, entryCount | (S) |
| `leaderboards/{boardId}/entries/{uid}` | uid, username, avatarId, countryCode, score, achievedAt | (S) |
| `daily_challenges/{yyyy-MM-dd}` | challengeId, gameId, mode, challengeDate, rules, seed, startAt, endAt, rewardCoins | (S) / admin |
| `tournaments/{id}` | id, title, gameId, mode, seed, startAt, endAt, entryRule (`min_games:3` etc.), rewards[], status | admin |
| `achievements/{id}` | achievementId, title, description, icon, requirement, reward | admin |
| `user_achievements/{uid_achId}` | uid, achievementId, unlockedAt | (S) |
| `friendships/{id}` | friendshipId, senderUid, receiverUid, status (`pending`/`accepted`/`declined`), createdAt, participants[] | sender creates `pending`; receiver sets `accepted`/`declined`; either deletes |
| `challenges/{id}` | challengeId, creatorUid, opponentUid?, gameId, mode, seed, targetScore, creatorScore, opponentScore, status (`open`/`accepted`/`completed`/`expired`), expiresAt | (S) |
| `transactions/{id}` | transactionId, uid, type (`daily_reward`/`streak`/`referral`/`achievement`/`purchase`/`admin_grant`/`tournament`), amount, createdAt, referenceId | (S) |
| `notifications/{id}` | notificationId, uid, title, message, type, read, createdAt | (S); owner may set `read` only |
| `purchases/{token}` | uid, productId, purchaseToken, state, expiryTime, verifiedAt | (S) |
| `rate_limits/{uid}` | windowStart, count | (S) |
| `admin_stats/{yyyy-MM-dd}` | users, dau, mau, gamesPlayed, avgSessionMs, retentionD1, retentionD7, premiumActive, revenueMicros | (S) |

Board id: `{gameId}__{mode}__{period}__{periodKey}` e.g.
`tap_rush__classic__weekly__2026-W50`, all-time key = `all`.
Period keys are UTC: daily `yyyy-MM-dd`, weekly ISO `YYYY-Www`, monthly `yyyy-MM`.
Daily and weekly boards "reset" because the key changes; old boards are kept for
history and pruned by a scheduled function after 90 days.

Rank = `count(entries where score > myScore) + 1` (Firestore aggregation query, one
read per 1000 index entries) so the user's position is shown even off the first page
without scanning scores. Pages are 50 entries, ordered `score desc, achievedAt asc`.
Country tab = same board filtered `countryCode == X` (composite index).
Friends tab = all-time board, `uid in [friends…]` (chunks of 30).

## 4. Callable Cloud Functions (region `asia-south1`)

All callables require Firebase Auth (anonymous allowed) and App Check (enforced in
production, `enforceAppCheck` env flag).

| Callable | Request | Response | Rules |
|---------|---------|----------|-------|
| `startSession` | `{gameId, mode, challengeId?, tournamentId?}` | `{sessionId, seed, serverStartMs}` | game active; user not banned; rate limit 30 sessions / 10 min; daily/friend/tournament seeds are fixed by the server |
| `submitScore` | `{sessionId, score, durationMs, stats, continued}` | `{accepted, validatedScore, personalBest, ranks: {daily, weekly, monthly, alltime}, coinsAwarded, rejectReason?}` | session owned, status `started`, not older than 30 min; `durationMs ≤ server elapsed + 3 s` and `≥ minDuration`; `score ≤ maxScore(game, mode, durationMs)` (see `scoreRules`); `continued` runs are stored but never ranked; transaction marks session `validated` so a second submit is rejected (`duplicate`); suspicious-but-possible scores are accepted with `flagged = true` for admin review |
| `createChallenge` | `{gameId, sessionId}` (a validated session) | `{challengeId, link}` | max 20 open challenges per user |
| `acceptChallenge` | `{challengeId}` | `{gameId, mode, seed, targetScore, creatorName}` | not your own, not expired |
| `claimDailyReward` | `{}` | `{coins, streakDays}` | once per UTC day, requires ≥1 validated session that day; streak = consecutive days, a missed day restarts at 1 (never removes coins) |
| `redeemReferral` | `{code}` | `{ok}` | account < 7 days, not self, reward both only after the new user has 3 validated sessions; max 20 referrals rewarded per referrer per month |
| `verifyPurchase` | `{productId, purchaseToken}` | `{premiumStatus, premiumUntil}` | verified with Google Play Developer API (`androidpublisher` v3), acknowledged server-side |
| `deleteAccount` | `{}` | `{ok}` | deletes user doc, entries, sessions; anonymises scores; deletes the Auth user |
| admin: `adminSetGameActive`, `adminUpsertDailyChallenge`, `adminUpsertTournament`, `adminModerateUser`, `adminReviewScore`, `adminGrantCoins`, `adminSendNotification` | … | … | caller must have custom claim `admin: true` |

Scheduled: `rotateDailyChallenge` (00:00 UTC), `weeklyChampion` (Mon 00:05 UTC),
`aggregateAdminStats` (hourly), `pruneOldBoards` (daily), `dailyReminder` (17:00 IST,
topic `daily`, respects per-user opt-out by topic subscription).
Triggers: `onFriendChallengeCompleted` → FCM "Friend beat your score".

### Score caps (`scoreRules`, mirrored in `app/.../domain/ScoreRules.kt`)

`maxScore = base + perSecond × durationSeconds`, plus absolute caps:

| game | perSecond | absolute | minDurationMs |
|------|-----------|----------|---------------|
| tap_rush | 60 | 6000 (classic) | 3000 |
| dont_touch_red | 8 | 100000 | 1500 |
| perfect_drop | 12 | 100000 | 1000 |
| prism_hop | 4 | 100000 | 1000 |
| reaction_master | — | 5000 (5 × 1000) | 2500 |
| stack_master | 14 | 100000 | 1000 |
| ball_escape | 40 | 1000000 | 1000 |
| number_blitz | 90 | 100000 | 2000 |
| jump_or_die | 30 | 1000000 | 1000 |
| last_second | — | 3000 (3 × 1000) | 9000 |
| chai_pour | 20 | 100000 | 1000 |
| hit_six | 6 | 100000 | 1500 |
| rickshaw_rush | 40 | 1000000 | 1000 |
| phone_balance | 15 | 1000000 | 500 |
| reel_rush | 80 | 100000 | 1500 |
| ladoo_catch | 30 | 100000 | 1000 |
| signal_go | 60 | 100000 | 1500 |
| rangoli_dots | 20 | 100000 | 2000 |

Reaction Master also rejects any round under 100 ms (`stats.bestMs < 100`), which is
below human reaction time.

Round-based games (`reaction_master`, `last_second`) play unlimited rounds in
`time_attack_*` and `endless`, so their cap is
`1000 × max(1, floor(durationMs / minRoundMs))` with `minRoundMs` 1400 and 2000; the
absolute 5000 / 3000 caps apply to classic/daily/friend/tournament only. Tap Rush's
absolute cap likewise applies only to its 30-second modes.

## 5. Offline-first

- `LocalStore` (DataStore, JSON) holds profile, settings, per game+mode personal
  bests, last 200 runs, unlocked achievements, streak, pending submissions.
- Runs are always saved locally first. If online + signed in (anonymous counts), the
  session is submitted; if offline the run is queued and retried on next launch only
  while the session is < 30 min old (after that the server rejects it — the personal
  best still stands).
- Without `google-services.json` the app builds in **local mode**: everything works
  except global boards, friend sync and server rewards, which show a clear
  "Online features are off in this build" state.

## 6. Security summary

- Firestore rules deny every client write to `scores`, `leaderboards`, `game_sessions`,
  `transactions`, `purchases`, `challenges`, `daily_challenges`, `user_achievements`,
  `admin_stats`, and to server-owned `users` fields.
- App Check (Play Integrity) on callables; debug provider in debug builds.
- Rate limiting per uid in `rate_limits`; duplicate submits blocked by the session
  state transaction.
- Admin dashboard: Google sign-in + custom claim `admin` checked by rules and callables.

## 7. Monetization rules

- The app shows no ads of any kind. A run ends straight at the game-over screen
  (no continues).
- Premium (`ofc_premium` subscription, base plans `monthly`, `yearly`):
  exclusive themes and avatars, advanced stats. No score or ranking advantage, ever.
- Coins are cosmetic only (themes, avatars).
