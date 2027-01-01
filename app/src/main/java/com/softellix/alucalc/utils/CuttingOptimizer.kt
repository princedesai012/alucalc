package com.softellix.alucalc.utils

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * One stock bar (e.g. 15 feet) and the pieces cut from it.
 * [wasteInches] is negative only when a single piece is longer than the
 * largest stock bar; such a piece is still placed alone in the largest bar
 * so the screen can warn about it instead of silently dropping it.
 */
data class BarPlan(
    val stockFeet: Int,
    val piecesInches: List<Double>,
    val wasteInches: Double
)

/**
 * Cutting plan for one material (handle or interlock).
 * Objective: least total stock length (least wastage), tie-break fewer bars.
 * Bars may mix stock sizes; every bar does not need to be the same size.
 */
data class MaterialPlan(
    val totalPieces: Int,
    val bars: List<BarPlan>,
    val barsBySize: Map<Int, Int>,
    val totalStockFeet: Double,
    val wastageInches: Double,
    val wastagePercent: Double
)

/**
 * 1D cutting-stock optimizer for handle / interlock bars.
 *
 * Factory stock comes in 12, 15 and 16 feet. Given the piece lengths from
 * the window calculation, this decides how many bars of which size to order
 * and which pieces to cut from each bar so wastage is minimum.
 *
 * All maths is done in integer doro (1 inch = 8 doro) to avoid float errors:
 * 12 ft = 1152 doro, 15 ft = 1440 doro, 16 ft = 1536 doro.
 *
 * Search: deterministic first-fit / best-fit decreasing with different
 * stock-opening strategies, plus seeded randomized greedy restarts, then a
 * local improvement pass (downgrade a bar to a smaller stock size when its
 * pieces fit, and try to eliminate the emptiest bar by moving its pieces
 * into the remaining bars). Pure Kotlin, no Android imports, so it can be
 * unit tested on the JVM.
 */
object CuttingOptimizer {

    private const val DORO_PER_INCH = 8

    private enum class FitMode { FIRST, BEST }
    private enum class OpenStrategy { SMALLEST, LARGEST, MIDDLE, RANDOM }

    private class Bar(
        var stockDoro: Int,
        var usedDoro: Int = 0,
        val pieces: MutableList<Int> = mutableListOf()
    ) {
        fun copy(): Bar = Bar(stockDoro, usedDoro, pieces.toMutableList())
    }

    fun solve(
        piecesInches: List<Double>,
        stockFeet: List<Int> = listOf(12, 15, 16),
        kerfInches: Double = 0.0
    ): MaterialPlan {
        val stocksDoro = stockFeet.map { it * 12 * DORO_PER_INCH }.sorted()
        val kerfDoro = (kerfInches * DORO_PER_INCH).roundToInt()
        val piecesDoro = piecesInches
            .filter { it > 0.0 }
            .map { (it * DORO_PER_INCH).roundToInt() }
            .sortedDescending()

        if (piecesDoro.isEmpty() || stocksDoro.isEmpty()) {
            return MaterialPlan(0, emptyList(), emptyMap(), 0.0, 0.0, 0.0)
        }

        val largestStock = stocksDoro.last()
        val oversize = piecesDoro.filter { it > largestStock }
        val normal = piecesDoro.filter { it <= largestStock }

        fun fits(bar: Bar, piece: Int): Boolean {
            // n pieces need (n - 1) cuts, so the kerf of the new cut is
            // charged only when the bar already holds a piece.
            return bar.usedDoro + piece + kerfDoro * bar.pieces.size <= bar.stockDoro
        }

        fun openBar(piece: Int, strategy: OpenStrategy, random: Random): Bar {
            val fitting = stocksDoro.filter { piece <= it }
            val stock = when (strategy) {
                OpenStrategy.SMALLEST -> fitting.first()
                OpenStrategy.LARGEST -> fitting.last()
                OpenStrategy.MIDDLE -> fitting[fitting.size / 2]
                OpenStrategy.RANDOM -> fitting[random.nextInt(fitting.size)]
            }
            return Bar(stock)
        }

        fun greedy(
            order: List<Int>,
            fitMode: FitMode,
            strategy: OpenStrategy,
            random: Random
        ): List<Bar> {
            val bars = mutableListOf<Bar>()
            for (piece in order) {
                var bestIndex = -1
                var bestLeftover = Int.MAX_VALUE
                for (i in bars.indices) {
                    val bar = bars[i]
                    if (!fits(bar, piece)) continue
                    if (fitMode == FitMode.FIRST) {
                        bestIndex = i
                        break
                    }
                    val leftover = bar.stockDoro -
                        (bar.usedDoro + piece + kerfDoro * bar.pieces.size)
                    if (leftover < bestLeftover) {
                        bestLeftover = leftover
                        bestIndex = i
                    }
                }
                if (bestIndex == -1) {
                    bars.add(openBar(piece, strategy, random))
                    bestIndex = bars.lastIndex
                }
                val bar = bars[bestIndex]
                bar.usedDoro += piece
                bar.pieces.add(piece)
            }
            return bars
        }

        fun improve(input: List<Bar>): List<Bar> {
            var bars = input.map { it.copy() }

            // Downgrade each bar to the smallest stock size its pieces fit in.
            for (bar in bars) {
                val needed = bar.usedDoro +
                    if (bar.pieces.isEmpty()) 0 else kerfDoro * (bar.pieces.size - 1)
                for (stock in stocksDoro) {
                    if (stock < bar.stockDoro && needed <= stock) {
                        bar.stockDoro = stock
                        break
                    }
                }
            }

            // Try to eliminate a bar completely by moving its pieces into
            // the other bars (emptiest bar first).
            var changed = true
            while (changed && bars.size > 1) {
                changed = false
                val victimOrder = bars.indices
                    .sortedByDescending { bars[it].stockDoro - bars[it].usedDoro }
                for (victimIndex in victimOrder) {
                    val victim = bars[victimIndex]
                    val others = bars.filterIndexed { i, _ -> i != victimIndex }
                    // Simulate placement before touching the real bars.
                    val simUsed = others.map { it.usedDoro }.toMutableList()
                    val simCount = others.map { it.pieces.size }.toMutableList()
                    val placement = mutableListOf<Pair<Int, Int>>()
                    var ok = true
                    for (piece in victim.pieces.sortedDescending()) {
                        var candIndex = -1
                        var candLeftover = Int.MAX_VALUE
                        for (i in others.indices) {
                            if (simUsed[i] + piece + kerfDoro * simCount[i] <= others[i].stockDoro) {
                                val leftover = others[i].stockDoro -
                                    (simUsed[i] + piece + kerfDoro * simCount[i])
                                if (leftover < candLeftover) {
                                    candLeftover = leftover
                                    candIndex = i
                                }
                            }
                        }
                        if (candIndex == -1) {
                            ok = false
                            break
                        }
                        simUsed[candIndex] += piece
                        simCount[candIndex] += 1
                        placement.add(candIndex to piece)
                    }
                    if (ok) {
                        for ((i, piece) in placement) {
                            others[i].usedDoro += piece
                            others[i].pieces.add(piece)
                        }
                        bars = others
                        changed = true
                        break
                    }
                }
            }
            return bars
        }

        fun totalStock(bars: List<Bar>): Int = bars.sumOf { it.stockDoro }

        val random = Random(42)
        val candidates = mutableListOf<List<Bar>>()

        // Deterministic heuristics.
        for (fitMode in listOf(FitMode.FIRST, FitMode.BEST)) {
            for (strategy in listOf(
                OpenStrategy.SMALLEST,
                OpenStrategy.LARGEST,
                OpenStrategy.MIDDLE
            )) {
                candidates.add(greedy(normal, fitMode, strategy, random))
            }
        }

        // Seeded randomized restarts; count scaled so a few hundred pieces
        // still finish quickly on a phone.
        val restarts = (120000 / maxOf(normal.size, 1)).coerceIn(60, 3000)
        val strategies = listOf(
            OpenStrategy.SMALLEST,
            OpenStrategy.LARGEST,
            OpenStrategy.MIDDLE,
            OpenStrategy.RANDOM,
            OpenStrategy.RANDOM
        )
        repeat(restarts) {
            val order = normal.sortedByDescending {
                it * (0.65 + 0.7 * random.nextDouble())
            }
            val fitMode = if (random.nextDouble() < 0.7) FitMode.BEST else FitMode.FIRST
            val strategy = strategies[random.nextInt(strategies.size)]
            candidates.add(greedy(order, fitMode, strategy, random))
        }

        // Improve only the best few *diverse* candidates (different mixes of
        // stock sizes), otherwise the improvement pass dominates the runtime.
        val sortedCandidates = candidates.sortedWith(
            compareBy({ totalStock(it) }, { it.size })
        )
        val seenSignatures = mutableSetOf<List<Int>>()
        val diverse = mutableListOf<List<Bar>>()
        for (bars in sortedCandidates) {
            val signature = bars.map { it.stockDoro }.sorted()
            if (seenSignatures.add(signature)) {
                diverse.add(bars)
                if (diverse.size >= 40) break
            }
        }

        var best: List<Bar>? = null
        for (bars in diverse) {
            val improved = improve(bars)
            val current = best
            if (current == null ||
                totalStock(improved) < totalStock(current) ||
                (totalStock(improved) == totalStock(current) && improved.size < current.size)
            ) {
                best = improved
            }
        }

        val finalBars = (best ?: emptyList()).toMutableList()
        // Oversize pieces: one largest bar each, waste goes negative so the
        // screen can warn instead of the piece disappearing.
        for (piece in oversize) {
            finalBars.add(Bar(largestStock, piece, mutableListOf(piece)))
        }

        val barPlans = finalBars.map { bar ->
            BarPlan(
                stockFeet = bar.stockDoro / (12 * DORO_PER_INCH),
                piecesInches = bar.pieces.sortedDescending()
                    .map { it.toDouble() / DORO_PER_INCH },
                wasteInches = (bar.stockDoro - bar.usedDoro).toDouble() / DORO_PER_INCH
            )
        }.sortedWith(
            compareByDescending<BarPlan> { it.stockFeet }
                .thenByDescending { it.piecesInches.sum() }
        )

        val totalStockDoro = finalBars.sumOf { it.stockDoro }
        val totalPiecesDoro = finalBars.sumOf { it.usedDoro }
        val wastageDoro = totalStockDoro - totalPiecesDoro

        return MaterialPlan(
            totalPieces = piecesDoro.size,
            bars = barPlans,
            barsBySize = barPlans.groupingBy { it.stockFeet }.eachCount()
                .toSortedMap(compareByDescending { it }),
            totalStockFeet = totalStockDoro.toDouble() / (12 * DORO_PER_INCH),
            wastageInches = wastageDoro.toDouble() / DORO_PER_INCH,
            wastagePercent = if (totalStockDoro > 0) {
                wastageDoro.toDouble() / totalStockDoro * 100.0
            } else {
                0.0
            }
        )
    }
}
