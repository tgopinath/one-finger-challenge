# Backend: Firebase functions, rules and admin dashboard

The contract is `docs/ARCHITECTURE.md`. This file covers how to run, deploy and look after
the backend.

```
firebase.json            Firestore + Functions + Hosting (public = admin/)
.firebaserc.example      copy to .firebaserc and set your project id
firestore.rules          security rules
firestore.indexes.json   composite indexes + collection-group override for entries.uid
functions/               Cloud Functions (TypeScript, Node 22, region asia-south1)
  src/                   seeds, periods, scoreRules, rateLimit, leaderboards, sessions,
                         challenges, rewards, billing, account, admin, scheduled, notify, …
  test/                  node:test unit tests for the pure modules
  scripts/setAdmin.ts    grants the admin custom claim
admin/                   static admin dashboard + public link landing page (link.html)
```

## 1. First deploy

You need Node 22, a Firebase project on the **Blaze** plan (Cloud Functions and Cloud
Scheduler require billing), and the Firebase CLI (`npm i -g firebase-tools`).

```bash
firebase login
cp .firebaserc.example .firebaserc          # put your project id in it
firebase use <projectId>                   # or: firebase use --add

cd functions
npm install
cp .env.example .env                       # edit the values, see §2
npm run build && npm test
cd ..

firebase deploy --only firestore,functions,hosting
```

In the Firebase console, enable:

- **Authentication** → Anonymous, Google, Email/Password. Add the hosting domain(s) to
  *Authorized domains* (needed by the dashboard's Google sign-in).
- **Firestore** in Native mode. Pick `asia-south1` (Mumbai) to match the functions.
- **App Check** → register the Android app with Play Integrity, and add the debug token(s)
  of your debug builds.
- **Cloud Messaging**: nothing to configure. The app subscribes to the `daily` topic.

Index builds take a few minutes after the first deploy. Until an index is ready, the query
that needs it fails with `FAILED_PRECONDITION` and a link to the missing index.

## 2. Parameters (`functions/.env`)

| Name | Default | Purpose |
|------|---------|---------|
| `PLAY_PACKAGE_NAME` | `com.gopinath.onefinger` | Application id used for Play Developer API calls |
| `ENFORCE_APP_CHECK` | `true` | Rejects user callables without a valid App Check token. Set `false` only for the emulator or early internal testing. Admin callables never require App Check, because the web dashboard has no attestation provider. They require the `admin` claim instead. |
| `LINK_HOST` | `onefinger.baniantreee.com` | Host used in friend challenge links (`https://<host>/c/<id>?g=&s=&t=&n=`) |

Use `.env.<projectId>` for per-project values (for example a staging project).

### Google Play verification (`verifyPurchase`, `refreshPremium`)

The functions call the Android Publisher API v3 (`purchases.subscriptionsv2.get`, then
`purchases.subscriptions.acknowledge`) with the runtime service account. No key file is
needed:

1. Google Cloud console → APIs & Services → enable **Google Play Android Developer API** in
   the Firebase project.
2. Find the functions' runtime service account. For 2nd-gen functions this is the default
   compute account, `<projectNumber>-compute@developer.gserviceaccount.com`, unless you set
   another.
3. Play Console → **Users and permissions** → *Invite new user* → that service account
   email. Grant *View financial data* and *Manage orders and subscriptions* for the app.
   Permissions can take up to 24 h to apply.
4. Create the subscription `ofc_premium` with base plans `monthly` and `yearly`.

The app must call `BillingFlowParams.Builder.setObfuscatedAccountId(sha256hex(uid))`. The
server rejects a purchase whose obfuscated account id belongs to another uid
(`account_mismatch`). A token already linked to another uid is rejected with
`token_owned_by_other`.

Renewals and cancellations are picked up by `refreshPremium` (daily, 01:30 UTC). It
re-verifies users whose `premiumUntil` has passed. For instant updates, add Real-time
Developer Notifications (Pub/Sub) later. They are not wired up yet.

## 3. Admin access

```bash
# one-off, with credentials that can manage Firebase Auth users
gcloud auth application-default login        # or export GOOGLE_APPLICATION_CREDENTIALS=key.json
cd functions
npm run set-admin -- you@example.com --project <projectId>
npm run set-admin -- you@example.com --project <projectId> --remove
```

The account must have signed in once (Google) so the Auth user exists. After the claim
changes, sign out of the dashboard and back in.

Dashboard setup:

1. Firebase console → Project settings → *Your apps* → add a **Web app**.
2. Copy `admin/config.example.js` to `admin/config.js` (gitignored) and paste the config.
3. Deploy hosting: `firebase deploy --only hosting`. The dashboard is at
   `https://<projectId>.web.app/`.

Without `config.js` the page shows setup steps. An account without the claim sees "Not
authorized". All writes go through the admin callables (`adminSetGameActive`,
`adminUpsertDailyChallenge`, `adminUpsertTournament`, `adminModerateUser`,
`adminReviewScore`, `adminGrantCoins`, `adminSendNotification`). Each one checks
`request.auth.token.admin == true` and writes an `admin_audit` row.

## 4. Links: challenge / invite landing page and App Links

Hosting rewrites `/c/**` and `/i/**` to `admin/link.html`. That page:

- on Android, opens `onefinger://challenge/<id>?<query>` or `onefinger://invite/<code>`
  through an `intent://` URL, falling back to Google Play;
- otherwise shows the challenge (game, score, name) and a Google Play button.

To connect `LINK_HOST` (for example `onefinger.baniantreee.com`), go to Hosting → *Add
custom domain* and add the DNS records it asks for.

To let verified App Links open the app with no chooser, fill in
`admin/.well-known/assetlinks.json`:

```bash
# upload key / debug key
keytool -list -v -keystore <your.jks> -alias <alias> | grep SHA256
```

Play App Signing re-signs releases, so also copy the **app signing key** SHA-256 from Play
Console → *Test and release → App integrity*. Put every fingerprint (colon-separated,
uppercase) into `sha256_cert_fingerprints`, redeploy hosting, and add an
`autoVerify="true"` intent filter for `https://<LINK_HOST>/c/` and `/i/` in the app
manifest.

## 5. Local development

```bash
cd functions && npm run build
firebase emulators:start --only auth,firestore,functions,hosting
```

In `admin/config.js`, set `useEmulators = true`. Functions read `functions/.env`. Set
`ENFORCE_APP_CHECK=false` there for emulator runs.

Tests (pure modules only, no emulator needed):

```bash
cd functions && npm test
```

## 6. Scheduled jobs

| Function | Schedule | What it does |
|----------|----------|--------------|
| `rotateDailyChallenge` | 00:00 UTC | Creates today's and tomorrow's `daily_challenges` doc if missing (game = table order, index = days since 2026-01-01 mod 10, reward 50). Admin-scheduled days are kept. |
| `weeklyChampion` | Mon 00:05 UTC | Winner of each game's previous `classic` weekly board gets 200 coins + push; the board gets `champion` |
| `aggregateAdminStats` | hourly at :55 UTC | Writes `admin_stats/{today}` with count/sum/avg aggregations |
| `pruneOldBoards` | 00:30 UTC | Deletes period boards whose `periodEndAt` is more than 90 days ago; marks abandoned sessions `expired` |
| `dailyReminder` | 17:00 IST | Push to topic `daily` |
| `hourlyMaintenance` | hourly | Starts/finishes tournaments (pays reward tiers), expires old friend challenges |
| `refreshPremium` | 01:30 UTC | Re-verifies lapsed premium subscriptions |

## 7. Cost notes

- **Reads per submit**: about 10 document reads plus 4 `count()` aggregations (one per
  board). An aggregation costs one read per 1,000 index entries matched, so ranks stay cheap
  even on big boards.
- **Writes per submit**: session, score, user stats and up to 4 entries + 4 board docs.
  Only boards where the run is a new best are written.
- `aggregateAdminStats` runs about 12 aggregation queries an hour, roughly 300 a day. Each
  one is billed per 1,000 matched index entries, so with fewer than 1 M users this is well
  under a dollar a month.
- Cloud Scheduler: 7 jobs. The first 3 jobs per billing account are free, then about
  US$0.10 per job per month.
- Functions run with `memory: 256MiB` and `maxInstances: 20` (set in `src/index.ts`). Raise
  `maxInstances` before a launch spike. Rate limiting (30 sessions / 10 min per user) stops
  any one user from driving cost.
- Old daily and weekly boards are pruned after 90 days. Scores and transactions are kept.
  Add a TTL policy on `game_sessions.startedAt` if storage grows.
- Hosting serves the dashboard and the link page within the free tier at this size.

## 8. Error codes the app sees

Callables throw `HttpsError` with `details.reason` set where the app needs to branch:

| Code | `details.reason` | From |
|------|------------------|------|
| `unauthenticated` | — | any (no Firebase Auth) |
| `permission-denied` | `banned` | startSession, claimDailyReward, createChallenge |
| `failed-precondition` | `game_inactive`, `not_todays_game` (+`gameId`), `own_challenge`, `challenge_taken`, `challenge_closed`, `tournament_closed` | startSession |
| `resource-exhausted` | `rate_limited` (+`retryAfterMs`) | startSession |
| `already-exists` | `already_claimed` | claimDailyReward |
| `failed-precondition` | `no_validated_session` | claimDailyReward |
| `failed-precondition` | `invalid_code`, `self_referral`, `already_referred`, `account_too_old`, `circular_referral`, `referrer_banned`, `no_profile` | redeemReferral |
| `failed-precondition` / `resource-exhausted` | `session_not_validated`, `continued_run` / `too_many_open_challenges` | createChallenge |
| `failed-precondition` | `own_challenge`, `challenge_expired`, `challenge_closed`, `challenge_taken` | acceptChallenge |
| `invalid-argument` / `permission-denied` / `unavailable` | `unknown_product`, `invalid_token` / `token_owned_by_other`, `account_mismatch` / `play_unavailable` | verifyPurchase |

`submitScore` does not throw for validation failures. It returns `accepted: false` with
`rejectReason` set to one of `duplicate`, `expired`, `invalid_score`, `invalid_duration`,
`too_short`, `duration_mismatch`, `score_cap` or `impossible_reaction`. It throws only
`not-found` (unknown session) and `permission-denied` (someone else's session).

## 9. Where it is deployed

The game shares the **gopinath-apps** project (the Google account had no project quota left
for a dedicated one) but is isolated inside it:

| Piece | Location |
|------|----------|
| Firestore | named database `onefinger` (asia-south1) — the `(default)` database used by other apps is untouched |
| Functions | codebase `onefinger`, region asia-south1 |
| Hosting | site `onefinger-challenge` → https://onefinger-challenge.web.app |
| Android apps | `com.gopinath.onefinger`, `com.gopinath.onefinger.debug` |

Firebase Auth is shared by every app in the project, so guests from other apps exist in the
same user list; the game only reads its own `onefinger` database.

Deploy everything with `scripts/deploy-backend.sh` (needs the Blaze plan).
