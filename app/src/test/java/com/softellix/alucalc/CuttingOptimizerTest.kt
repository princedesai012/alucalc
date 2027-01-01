package com.softellix.alucalc

import com.softellix.alucalc.utils.CuttingOptimizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CuttingOptimizerTest {

    @Test
    fun exactFit_two72InchPieces_one12FeetBarZeroWaste() {
        val plan = CuttingOptimizer.solve(listOf(72.0, 72.0))
        assertEquals(1, plan.bars.size)
        assertEquals(12, plan.bars[0].stockFeet)
        assertEquals(0.0, plan.wastageInches, 0.001)
        assertEquals(2, plan.totalPieces)
    }

    @Test
    fun mixedStock_beatsSingleSize() {
        // 90 + 90 = 15 ft exact and 72 + 72 = 12 ft exact -> 27 ft total,
        // zero waste. Any single stock size needs more total material.
        val plan = CuttingOptimizer.solve(listOf(90.0, 90.0, 72.0, 72.0))
        assertEquals(27.0, plan.totalStockFeet, 0.001)
        assertEquals(0.0, plan.wastageInches, 0.001)
        assertEquals(mapOf(15 to 1, 12 to 1), plan.barsBySize)
    }

    @Test
    fun manyPieces_allPlacedExactlyOnce_noBarOverfilled() {
        val random = Random(7)
        val pieces = mutableListOf<Double>()
        // Simulate 100 windows: handle 2 pcs, interlock 2/4/6 pcs by track.
        repeat(100) {
            val height = random.nextInt(36, 73) + random.nextInt(0, 8) / 8.0
            val length = height - 1.5
            repeat(2) { pieces.add(length) }
            val interlockPcs = when (random.nextInt(0, 3)) {
                0 -> 2
                1 -> 4
                else -> 6
            }
            repeat(interlockPcs) { pieces.add(length) }
        }

        val plan = CuttingOptimizer.solve(pieces)

        val placed = plan.bars.flatMap { it.piecesInches }.sorted()
        assertEquals(pieces.sorted(), placed)
        assertEquals(pieces.size, plan.totalPieces)
        for (bar in plan.bars) {
            assertTrue(
                "bar overfilled: ${bar.piecesInches} in ${bar.stockFeet} ft",
                bar.piecesInches.sum() <= bar.stockFeet * 12.0 + 0.001
            )
        }
        assertTrue(plan.wastagePercent < 10.0)
    }

    @Test
    fun emptyInput_emptyPlan() {
        val plan = CuttingOptimizer.solve(emptyList())
        assertEquals(0, plan.totalPieces)
        assertTrue(plan.bars.isEmpty())
        assertEquals(0.0, plan.totalStockFeet, 0.001)
        assertEquals(0.0, plan.wastagePercent, 0.001)
    }

    @Test
    fun oversizePiece_stillPlacedAloneInLargestBar() {
        val plan = CuttingOptimizer.solve(listOf(200.0, 50.0))
        assertEquals(2, plan.totalPieces)
        val oversizeBar = plan.bars.first { it.piecesInches.contains(200.0) }
        assertEquals(16, oversizeBar.stockFeet)
        assertTrue(oversizeBar.wasteInches < 0)
    }
}
