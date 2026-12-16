/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.kompress.brotli.internal

private const val TREE_BASE_BITS: Long = 24L
private const val TREE_SYMBOL_BITS: Long = 4L
private const val MODES: Int = 4

internal class LiteralModel(val mode: Int, val trees: Int, val map: IntArray) {
    companion object {
        fun single(): LiteralModel = LiteralModel(
            mode = ContextLookup.LSB6,
            trees = 1,
            map = IntArray(ContextLookup.CONTEXTS),
        )

        fun choose(histograms: Array<Array<IntArray>>, maximumTrees: Int): LiteralModel {
            var best = Clustering(histograms = histograms[0], maximumTrees = maximumTrees)
            var bestMode = 0
            for (mode in 1 until MODES) {
                val candidate = Clustering(histograms = histograms[mode], maximumTrees = maximumTrees)
                if (candidate.cost < best.cost) {
                    best = candidate
                    bestMode = mode
                }
            }
            return LiteralModel(mode = bestMode, trees = best.trees, map = best.map)
        }
    }

    private class Clustering(histograms: Array<IntArray>, maximumTrees: Int) {
        private val count = histograms.size
        private val merged: Array<IntArray> = Array(count) { index -> histograms[index].copyOf() }
        private val totals = IntArray(count) { index -> histograms[index].sum() }
        private val costs = LongArray(count) { index -> Entropy.cost(merged[index], totals[index]) }
        private val owners = IntArray(count) { index -> index }
        private val alive = BooleanArray(count) { index -> totals[index] > 0 }
        private val deltas = Array(count) { LongArray(count) }

        val cost: Long
        val trees: Int
        val map: IntArray

        init {
            for (first in 0 until count) refresh(first)
            val live = mergeAll(maximumTrees)
            map = numbered()
            trees = maxOf(a = live, b = 1)
            cost = (0 until count).filter { index -> alive[index] }.sumOf { index -> costs[index] + overhead(index) }
        }

        private fun mergeAll(maximumTrees: Int): Int {
            var live = alive.count { flag -> flag }
            while (live > 1 && mergeBest(force = live > maximumTrees)) live -= 1
            return live
        }

        private fun mergeBest(force: Boolean): Boolean {
            var bestFirst = -1
            var bestSecond = -1
            var bestDelta = Long.MAX_VALUE
            for (first in 0 until count) {
                if (!alive[first]) continue
                for (second in first + 1 until count) {
                    val isBetter = alive[second] && deltas[first][second] < bestDelta
                    if (isBetter) {
                        bestDelta = deltas[first][second]
                        bestFirst = first
                        bestSecond = second
                    }
                }
            }
            val isMerging = force || bestDelta < 0L
            if (isMerging) merge(into = bestFirst, from = bestSecond)
            return isMerging
        }

        private fun merge(into: Int, from: Int) {
            val target = merged[into]
            val source = merged[from]
            for (symbol in target.indices) target[symbol] += source[symbol]
            totals[into] += totals[from]
            costs[into] = Entropy.cost(target, totals[into])
            alive[from] = false
            for (index in owners.indices) {
                if (owners[index] == from) owners[index] = into
            }
            refresh(into)
        }

        private fun refresh(first: Int) {
            if (!alive[first]) return
            for (second in 0 until count) {
                if (second == first || !alive[second]) continue
                val delta = mergedCost(first = first, second = second) -
                    costs[first] -
                    costs[second] -
                    minOf(a = overhead(first), b = overhead(second))
                deltas[first][second] = delta
                deltas[second][first] = delta
            }
        }

        private fun mergedCost(first: Int, second: Int): Long {
            val left = merged[first]
            val right = merged[second]
            var sum = 0L
            for (symbol in left.indices) {
                val total = left[symbol] + right[symbol]
                if (total > 0) sum += total * Entropy.log2(total)
            }
            val total = totals[first] + totals[second]
            return total * Entropy.log2(total) - sum
        }

        private fun overhead(index: Int): Long =
            (TREE_BASE_BITS + TREE_SYMBOL_BITS * Entropy.distinct(merged[index])) * Entropy.ONE_BIT

        private fun numbered(): IntArray {
            val numbers = IntArray(count) { -1 }
            val result = IntArray(count)
            var next = 0
            var previous = 0
            for (index in 0 until count) {
                val owner = owners[index]
                if (totals[owner] == 0) {
                    result[index] = previous
                    continue
                }
                if (numbers[owner] < 0) {
                    numbers[owner] = next
                    next += 1
                }
                result[index] = numbers[owner]
                previous = result[index]
            }
            return result
        }
    }
}
