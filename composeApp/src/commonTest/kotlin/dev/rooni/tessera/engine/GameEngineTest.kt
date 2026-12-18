package dev.rooni.tessera.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GameEngineTest {
    @Test
    fun bitboardClearsRowAndColumnSimultaneously() {
        var mask = 0L
        for (c in 0 until 7) {
            mask = mask or (1L shl c)
        }
        for (r in 1 until 8) {
            mask = mask or (1L shl (r * 8 + 7))
        }
        val dot = PieceCatalog.byId.getValue(0)
        assertTrue(Bitboard.canPlace(mask, dot, 0, 7))
        val outcome = Bitboard.previewClears(mask, dot, 0, 7)
        assertEquals(listOf(0), outcome.clearedRows)
        assertEquals(listOf(7), outcome.clearedCols)
        assertEquals(0L, outcome.nextMask)
    }

    @Test
    fun fairDealerLimitsGiantsPerTrio() {
        val rng = SplitMix64(123456789L)
        val bag = mutableListOf<Int>()
        repeat(200) { idx ->
            val trio = FairDealer.dealTrio(0L, idx * 250, bag, rng)
            assertEquals(3, trio.size)
            val giants = trio.count { it.tier == PieceTier.GIANT }
            assertTrue(giants <= 1)
        }
    }

    @Test
    fun saveAndRestorePreservesExactState() {
        val engine = GameEngine(initialSeed = 42L)
        val first = engine.snapshot()
        val slot0 = first.tray[0]
        val piece = PieceCatalog.byId.getValue(slot0.pieceId)
        assertTrue(Bitboard.canPlace(0L, piece, 0, 0))
        val after = engine.place(0, 0, 0)
        assertNotNull(after)

        val saved = engine.toSavedState()
        val restoredEngine = GameEngine(initialSeed = 999L)
        val restored = restoredEngine.restore(saved)

        assertEquals(after.score, restored.score)
        assertEquals(after.boardMask, restored.boardMask)
        assertEquals(after.tray, restored.tray)
        assertFalse(restored.isGameOver)
    }

    @Test
    fun fairDealerFindsSolvableTrioOnDenseBoardWhenBagHasOne() {
        var mask = -1L
        for (c in 0 until 4) {
            mask = mask and (1L shl c).inv()
        }
        val rng = SplitMix64(777L)
        val bag = FairDealer.buildBag(12_000, rng)
        val trio = FairDealer.dealTrio(mask, 12_000, bag, rng)
        assertEquals(3, trio.size)
        assertTrue(FairDealer.isTrioSolvable(mask, trio))
    }
}
