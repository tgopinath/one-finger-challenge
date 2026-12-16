package com.gopinath.onefinger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharactersTest {
    @Test fun idsAreUniqueAndUnlocksAreReachableOnTheLadder() {
        assertEquals(Characters.all.size, Characters.all.map { it.id }.toSet().size)
        assertEquals(Characters.DEFAULT, Characters.all.first().id)
        assertEquals(0, Characters.all.first().unlockLevel)
        Characters.all.forEach { assertTrue(it.unlockLevel in 0..Ladder.SIZE) }
        assertEquals(Characters.all.map { it.unlockLevel }.sorted(), Characters.all.map { it.unlockLevel })
        assertEquals(Characters.all.size, Characters.unlocked(Ladder.SIZE).size)
    }

    @Test fun unlockingFollowsClearedLevels() {
        assertEquals(listOf("blip"), Characters.unlocked(0).map { it.id })
        assertEquals(listOf("mochi"), Characters.newlyUnlocked(9, 10).map { it.id })
        assertTrue(Characters.newlyUnlocked(10, 10).isEmpty())
        assertEquals(listOf("bolt", "sprout"), Characters.newlyUnlocked(20, 60).map { it.id })
    }

    @Test fun lockedSelectionFallsBackToDefault() {
        assertEquals("blip", Characters.effective("shade", 999).id)
        assertEquals("shade", Characters.effective("shade", 1000).id)
        assertEquals("blip", Characters.effective("nope", 1000).id)
        assertFalse(Characters.isUnlocked(Characters.byId("nova"), 799))
    }

    @Test fun ladderProgressKeepsBestStarsAndOpensLevelsInOrder() {
        var stars = emptyMap<String, Int>()
        assertTrue(Ladder.isOpen(stars, 1)); assertFalse(Ladder.isOpen(stars, 2))
        stars = Ladder.record(stars, 1, 2)
        stars = Ladder.record(stars, 1, 1)
        assertEquals(2, stars["1"])
        stars = Ladder.record(stars, 2, 0)
        assertEquals(null, stars["2"])
        assertTrue(Ladder.isOpen(stars, 2)); assertFalse(Ladder.isOpen(stars, 3))
    }
}
