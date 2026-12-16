package com.gopinath.onefinger.domain

/**
 * Unlockable characters. Each one is an original design drawn in code (see CharacterArt) and
 * works as a skin: it replaces the runner in Jump or Die and the ball in Ball Escape. They are
 * earned only by climbing the Level Ladder — never bought.
 */
object Characters {
    enum class Shape { Square, Blob, Ball }
    enum class Mark { None, Bolt, Leaf, Tail, Flame, Crown, Pixels, Star, Glow, Stripes, Visor, Antenna }

    data class Character(
        val id: String,
        val name: String,
        val blurb: String,
        val body: Long,
        val accent: Long,
        val shape: Shape,
        val mark: Mark,
        /** Ladder levels cleared in a row (from level 1) needed to unlock. */
        val unlockLevel: Int,
    )

    val all: List<Character> = listOf(
        Character("blip", "Blip", "The original one-finger hero.", 0xFFFB923C, 0xFFFFFFFF, Shape.Square, Mark.None, 0),
        Character("mochi", "Mochi", "Soft, round and surprisingly quick.", 0xFFF9A8D4, 0xFFBE185D, Shape.Blob, Mark.None, 10),
        Character("bolt", "Bolt", "Carries a spark on its side.", 0xFFFACC15, 0xFF1E293B, Shape.Square, Mark.Bolt, 25),
        Character("sprout", "Sprout", "Grows a leaf every season.", 0xFF4ADE80, 0xFF166534, Shape.Blob, Mark.Leaf, 50),
        Character("comet", "Comet", "Leaves a streak wherever it goes.", 0xFF60A5FA, 0xFFE0F2FE, Shape.Ball, Mark.Tail, 100),
        Character("ember", "Ember", "A warm tuft that never goes out.", 0xFFEF4444, 0xFFFDE047, Shape.Square, Mark.Flame, 150),
        Character("tiger", "Stripe", "Three bold stripes, zero fear.", 0xFFF97316, 0xFF1C1917, Shape.Square, Mark.Stripes, 200),
        Character("frost", "Frost", "Wears an ice crown.", 0xFFA5F3FC, 0xFF0E7490, Shape.Blob, Mark.Crown, 300),
        Character("pixel", "Pixel", "Made of tiny squares.", 0xFFA78BFA, 0xFF4C1D95, Shape.Square, Mark.Pixels, 400),
        Character("astro", "Astro", "Ready for orbit with a visor.", 0xFFE2E8F0, 0xFF0F172A, Shape.Ball, Mark.Visor, 500),
        Character("beep", "Beep", "Listens through its antenna.", 0xFF94A3B8, 0xFF22D3EE, Shape.Square, Mark.Antenna, 600),
        Character("nova", "Nova", "A star on its chest.", 0xFFFFFFFF, 0xFFF59E0B, Shape.Ball, Mark.Star, 800),
        Character("shade", "Shade", "Only its eyes glow.", 0xFF111827, 0xFF34D399, Shape.Blob, Mark.Glow, 1000),
    )

    const val DEFAULT = "blip"

    fun byId(id: String?): Character = all.firstOrNull { it.id == id } ?: all.first()

    fun isUnlocked(c: Character, ladderCleared: Int): Boolean = ladderCleared >= c.unlockLevel

    fun unlocked(ladderCleared: Int): List<Character> = all.filter { isUnlocked(it, ladderCleared) }

    /** Characters that become available when the cleared count goes from [before] to [after]. */
    fun newlyUnlocked(before: Int, after: Int): List<Character> = all.filter { it.unlockLevel in (before + 1)..after }

    /** The selected character, falling back to the default if it is (no longer) unlocked. */
    fun effective(selected: String?, ladderCleared: Int): Character =
        byId(selected).takeIf { isUnlocked(it, ladderCleared) } ?: byId(DEFAULT)
}
