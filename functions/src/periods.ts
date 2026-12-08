/**
 * UTC period keys for leaderboards (ARCHITECTURE §3):
 * daily `yyyy-MM-dd`, weekly ISO `YYYY-Www`, monthly `yyyy-MM`, alltime `all`.
 */
import type { Period } from "./constants";

const DAY_MS = 24 * 60 * 60 * 1000;

function pad(n: number, width = 2): string {
  return String(n).padStart(width, "0");
}

export function dayKey(ms: number): string {
  const d = new Date(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

export function monthKey(ms: number): string {
  const d = new Date(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}`;
}

/** ISO-8601 week-numbering year and week (weeks start Monday; week 1 holds the first Thursday). */
export function isoWeek(ms: number): { year: number; week: number } {
  const d = new Date(startOfUtcDay(ms));
  const dayOfWeek = d.getUTCDay() === 0 ? 7 : d.getUTCDay(); // Mon=1..Sun=7
  // Thursday of the same ISO week decides the year.
  const thursday = new Date(d.getTime() + (4 - dayOfWeek) * DAY_MS);
  const year = thursday.getUTCFullYear();
  const jan1 = Date.UTC(year, 0, 1);
  const week = Math.floor((thursday.getTime() - jan1) / DAY_MS / 7) + 1;
  return { year, week };
}

export function weekKey(ms: number): string {
  const { year, week } = isoWeek(ms);
  return `${year}-W${pad(week)}`;
}

export function periodKey(period: Period, ms: number): string {
  switch (period) {
    case "daily":
      return dayKey(ms);
    case "weekly":
      return weekKey(ms);
    case "monthly":
      return monthKey(ms);
    case "alltime":
      return "all";
  }
}

export function allPeriodKeys(ms: number): Record<Period, string> {
  return {
    daily: dayKey(ms),
    weekly: weekKey(ms),
    monthly: monthKey(ms),
    alltime: "all",
  };
}

export function startOfUtcDay(ms: number): number {
  return Math.floor(ms / DAY_MS) * DAY_MS;
}

/** Parses `yyyy-MM-dd` to the UTC midnight epoch ms, or null if invalid. */
export function parseDayKey(key: string): number | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(key);
  if (!m) return null;
  const ms = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return dayKey(ms) === key ? ms : null;
}

/** Whole UTC days from `fromKey` to `toKey` (positive when toKey is later). */
export function daysBetween(fromKey: string, toKey: string): number {
  const a = parseDayKey(fromKey);
  const b = parseDayKey(toKey);
  if (a === null || b === null) throw new Error(`bad day key: ${fromKey} / ${toKey}`);
  return Math.round((b - a) / DAY_MS);
}

export function addDays(key: string, days: number): string {
  const ms = parseDayKey(key);
  if (ms === null) throw new Error(`bad day key: ${key}`);
  return dayKey(ms + days * DAY_MS);
}

/** Monday 00:00 UTC of ISO week `week` in ISO year `year`. */
function isoWeekStart(year: number, week: number): number {
  const jan4 = Date.UTC(year, 0, 4);
  const jan4Dow = new Date(jan4).getUTCDay() || 7;
  const week1Monday = jan4 - (jan4Dow - 1) * DAY_MS;
  return week1Monday + (week - 1) * 7 * DAY_MS;
}

/** [startMs, endMs) for a period key. Alltime spans everything. */
export function periodBounds(period: Period, key: string): { startMs: number; endMs: number } {
  switch (period) {
    case "daily": {
      const start = parseDayKey(key);
      if (start === null) throw new Error(`bad daily key ${key}`);
      return { startMs: start, endMs: start + DAY_MS };
    }
    case "weekly": {
      const m = /^(\d{4})-W(\d{2})$/.exec(key);
      if (!m) throw new Error(`bad weekly key ${key}`);
      const start = isoWeekStart(Number(m[1]), Number(m[2]));
      return { startMs: start, endMs: start + 7 * DAY_MS };
    }
    case "monthly": {
      const m = /^(\d{4})-(\d{2})$/.exec(key);
      if (!m) throw new Error(`bad monthly key ${key}`);
      const y = Number(m[1]);
      const mo = Number(m[2]) - 1;
      return { startMs: Date.UTC(y, mo, 1), endMs: Date.UTC(y, mo + 1, 1) };
    }
    case "alltime":
      return { startMs: 0, endMs: Number.MAX_SAFE_INTEGER };
  }
}

export function boardId(gameId: string, mode: string, period: Period, key: string): string {
  return `${gameId}__${mode}__${period}__${key}`;
}

export const DAY_IN_MS = DAY_MS;
