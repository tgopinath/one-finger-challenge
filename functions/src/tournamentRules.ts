/**
 * Pure tournament rules: entry rule parsing and reward assignment.
 */

export interface RewardTier {
  rankFrom: number;
  rankTo: number;
  coins: number;
}

export interface RankedEntry {
  uid: string;
  score: number;
  gamesPlayed: number;
  achievedAtMs: number;
}

/** `min_games:3` → 3; `none` or anything else → 1. */
export function minGamesFromRule(rule: unknown): number {
  if (typeof rule !== "string") return 1;
  const m = /^min_games:(\d{1,3})$/.exec(rule);
  return m ? Math.max(1, Number(m[1])) : 1;
}

/**
 * Orders eligible entries (score desc, earlier first) and assigns coins per tier.
 * Ineligible entries (too few games) are skipped and do not take a rank.
 */
export function assignTournamentRewards(
  entries: RankedEntry[],
  minGames: number,
  tiers: RewardTier[],
): { uid: string; rank: number; coins: number; score: number }[] {
  const eligible = entries
    .filter((e) => e.gamesPlayed >= minGames)
    .sort((a, b) => b.score - a.score || a.achievedAtMs - b.achievedAtMs);
  return eligible.map((e, i) => {
    const rank = i + 1;
    const tier = tiers.find((t) => rank >= t.rankFrom && rank <= t.rankTo);
    return { uid: e.uid, rank, coins: tier?.coins ?? 0, score: e.score };
  });
}
