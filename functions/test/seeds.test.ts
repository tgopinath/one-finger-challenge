import { test } from "node:test";
import assert from "node:assert/strict";
import { fnv1a32, seedFor } from "../src/seeds";

test("fnv1a32 known vectors", () => {
  assert.equal(fnv1a32(""), 2166136261);
  assert.equal(fnv1a32("a"), 3826002220);
  assert.equal(fnv1a32("foobar"), 0xbf9cf968);
});

test("seedFor is unsigned, deterministic and key-sensitive", () => {
  const a = seedFor("tap_rush", "daily", "2026-12-08");
  assert.equal(a, fnv1a32("tap_rush|daily|2026-12-08"));
  assert.equal(a, seedFor("tap_rush", "daily", "2026-12-08"));
  assert.notEqual(a, seedFor("tap_rush", "daily", "2026-12-09"));
  assert.ok(a >= 0 && a <= 0xffffffff && Number.isInteger(a));
});

test("fnv1a32 hashes UTF-8 bytes", () => {
  // "é" is 0xC3 0xA9 in UTF-8.
  let h = 0x811c9dc5;
  for (const b of [0xc3, 0xa9]) h = Math.imul(h ^ b, 0x01000193);
  assert.equal(fnv1a32("é"), h >>> 0);
});
