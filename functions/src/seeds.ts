/**
 * Deterministic seeds. Must stay byte-for-byte identical to app/.../domain/Seeds.kt:
 * FNV-1a 32-bit over the UTF-8 bytes of "<gameId>|<mode>|<key>", unsigned result.
 */

const FNV_OFFSET_BASIS = 0x811c9dc5; // 2166136261
const FNV_PRIME = 0x01000193; // 16777619

export function fnv1a32(input: string): number {
  let hash = FNV_OFFSET_BASIS;
  const bytes = Buffer.from(input, "utf8");
  for (const byte of bytes) {
    hash ^= byte;
    hash = Math.imul(hash, FNV_PRIME);
  }
  return hash >>> 0;
}

export function seedFor(gameId: string, mode: string, key: string): number {
  return fnv1a32(`${gameId}|${mode}|${key}`);
}
