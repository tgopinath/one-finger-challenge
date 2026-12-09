#!/usr/bin/env python3
"""Generates the `oneFinger` block of the shared gopinath-apps Realtime Database rules.

Free (Spark) mode has no Cloud Functions, so the rules are the only guard:
- a player can write only their own entries and profile;
- a leaderboard entry can only go up, must be stamped with the server time, must name a real
  board, and must stay under the same per-game score cap the app and functions use
  (app/.../domain/Rules.kt ScoreRules, functions/src/scoreRules.ts);
- friend requests can't be accepted by the person who sent them.

Usage: python3 backend-rtdb/build_rules.py > backend-rtdb/oneFinger.rules.json
"""
import json

GAMES = {
    # game: (perSecond, absolute, minDurationMs, minRoundMs, fixedCap)
    "tap_rush": (60, 1_000_000, 3_000, None, 6_000),
    "dont_touch_red": (8, 100_000, 1_500, None, None),
    "perfect_drop": (12, 100_000, 1_000, None, None),
    "prism_hop": (4, 100_000, 1_000, None, None),
    "reaction_master": (0, 1_000_000, 2_500, 1_400, 5_000),
    "stack_master": (14, 100_000, 1_000, None, None),
    "ball_escape": (40, 1_000_000, 1_000, None, None),
    "number_blitz": (90, 100_000, 2_000, None, None),
    "jump_or_die": (30, 1_000_000, 1_000, None, None),
    "last_second": (0, 1_000_000, 9_000, 2_000, 3_000),
}
# Ranked modes only: friend runs and continued runs never reach a board.
MODES = ["classic", "time_attack_30", "time_attack_60", "endless", "daily", "tournament"]
FIXED_MODES = ["classic", "daily", "tournament"]

S = "newData.child('score').val()"
D = "newData.child('durationMs').val()"


def cap(game):
    per, absolute, _min, round_ms, fixed = GAMES[game]
    if round_ms:
        base = f"({S} <= 1000 || {S} <= 1000 * {D} / {round_ms})"
    else:
        base = f"{S} <= 50 + {per} * {D} / 1000"
    parts = [base, f"{S} <= {absolute}"]
    if fixed:
        fixed_mode = " || ".join(f"$boardId.contains('__{m}__')" for m in FIXED_MODES)
        parts.append(f"(!({fixed_mode}) || {S} <= {fixed})")
    return " && ".join(parts)


def per_game():
    clauses = []
    for g, (_p, _a, min_ms, _r, _f) in GAMES.items():
        clauses.append(f"($boardId.beginsWith('{g}__') && {D} >= {min_ms} && {cap(g)})")
    return "(" + " || ".join(clauses) + ")"


board_re = "/^(" + "|".join(GAMES) + ")__(" + "|".join(MODES) + ")__(daily__[0-9]{4}-[0-9]{2}-[0-9]{2}|weekly__[0-9]{4}-W[0-9]{2}|monthly__[0-9]{4}-[0-9]{2}|alltime__all)$/"

entry_validate = " && ".join([
    "newData.hasChildren(['score', 'durationMs', 'achievedAt', 'username', 'avatarId', 'countryCode'])",
    f"$boardId.matches({board_re})",
    f"{S} >= 0",
    f"(!data.exists() || {S} > data.child('score').val())",
    "newData.child('achievedAt').val() == now",
    f"{D} <= 3600000",
    per_game(),
])

rules = {
    ".read": False,
    ".write": False,
    "profiles": {
        ".read": "auth != null",
        ".indexOn": ["usernameLower"],
        "$uid": {
            ".write": "auth != null && auth.uid == $uid",
            ".validate": " && ".join([
                "newData.hasChildren(['username', 'usernameLower', 'avatarId', 'countryCode'])",
                "newData.child('username').val().matches(/^[A-Za-z0-9_]{3,16}$/)",
                "newData.child('usernameLower').val() == newData.child('username').val().toLowerCase()",
                "newData.child('avatarId').isNumber() && newData.child('avatarId').val() >= 0 && newData.child('avatarId').val() <= 23",
                "newData.child('countryCode').isString() && newData.child('countryCode').val().matches(/^([A-Z]{2})?$/)",
            ]),
        },
    },
    "boards": {
        ".read": "auth != null",
        "$boardId": {
            ".indexOn": ["score", "countryCode"],
            "$uid": {
                ".write": "auth != null && auth.uid == $uid",
                ".validate": entry_validate,
                "username": {".validate": "newData.isString() && newData.val().matches(/^[A-Za-z0-9_]{3,16}$/)"},
                "avatarId": {".validate": "newData.isNumber() && newData.val() >= 0 && newData.val() <= 23"},
                "countryCode": {".validate": "newData.isString() && newData.val().matches(/^([A-Z]{2})?$/)"},
                "score": {".validate": "newData.isNumber()"},
                "durationMs": {".validate": "newData.isNumber()"},
                "achievedAt": {".validate": "newData.isNumber()"},
                "$other": {".validate": False},
            },
        },
    },
    # Index of the boards a player is on, so "delete account" can remove every entry.
    "userBoards": {
        "$uid": {
            ".read": "auth != null && auth.uid == $uid",
            ".write": "auth != null && auth.uid == $uid",
            "$boardId": {".validate": f"newData.val() == true && $boardId.matches({board_re})"},
        },
    },
    "friends": {
        "$uid": {
            ".read": "auth != null && auth.uid == $uid",
            "$other": {
                ".write": "auth != null && (auth.uid == $uid || auth.uid == $other) && $uid != $other",
                ".validate": "(newData.child('status').val() == 'pending' && !data.exists() && newData.child('incoming').val() == (auth.uid != $uid)) || "
                             "(newData.child('status').val() == 'accepted' && data.exists() && data.child('incoming').val() == (auth.uid == $uid))",
            },
        },
    },
    # Written by the owner from the Firebase console.
    "tournaments": {".read": "auth != null", ".write": False},
}

print(json.dumps(rules, indent=2))
