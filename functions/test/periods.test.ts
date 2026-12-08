import { test } from "node:test";
import assert from "node:assert/strict";
import { addDays, boardId, dayKey, daysBetween, monthKey, parseDayKey, periodBounds, weekKey } from "../src/periods";

const utc = (s: string) => Date.parse(`${s}T12:00:00Z`);

test("ISO week edge cases", () => {
  assert.equal(weekKey(utc("2026-12-31")), "2026-W53");
  assert.equal(weekKey(utc("2027-01-01")), "2026-W53");
  assert.equal(weekKey(utc("2027-01-04")), "2027-W01");
  assert.equal(weekKey(utc("2021-01-03")), "2020-W53");
  assert.equal(weekKey(utc("2021-01-04")), "2021-W01");
  assert.equal(weekKey(utc("2024-12-30")), "2025-W01");
  assert.equal(weekKey(utc("2026-12-08")), "2026-W50");
});

test("day and month keys are UTC", () => {
  assert.equal(dayKey(Date.parse("2026-12-31T23:59:59.999Z")), "2026-12-31");
  assert.equal(dayKey(Date.parse("2027-01-01T00:00:00Z")), "2027-01-01");
  assert.equal(monthKey(Date.parse("2026-02-28T23:00:00Z")), "2026-02");
});

test("day key helpers", () => {
  assert.equal(parseDayKey("2026-02-30"), null);
  assert.equal(daysBetween("2026-01-01", "2026-12-08"), 341);
  assert.equal(addDays("2026-12-31", 1), "2027-01-01");
});

test("period bounds", () => {
  const w = periodBounds("weekly", "2020-W53");
  assert.equal(new Date(w.startMs).toISOString(), "2020-12-28T00:00:00.000Z");
  assert.equal(new Date(w.endMs).toISOString(), "2021-01-04T00:00:00.000Z");
  const m = periodBounds("monthly", "2026-12");
  assert.equal(new Date(m.endMs).toISOString(), "2027-01-01T00:00:00.000Z");
  const d = periodBounds("daily", "2026-12-08");
  assert.equal(d.endMs - d.startMs, 86_400_000);
  assert.equal(weekKey(periodBounds("weekly", "2026-W53").startMs), "2026-W53");
});

test("board id format", () => {
  assert.equal(boardId("tap_rush", "classic", "weekly", "2026-W50"), "tap_rush__classic__weekly__2026-W50");
  assert.equal(boardId("tap_rush", "classic", "alltime", "all"), "tap_rush__classic__alltime__all");
});
