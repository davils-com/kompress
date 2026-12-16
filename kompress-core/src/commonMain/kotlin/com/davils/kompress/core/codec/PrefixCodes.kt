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

package com.davils.kompress.core.codec

import com.davils.kore.core.annotation.DavilsInternal

private const val MAXIMUM_CODE_BITS: Int = 15

/**
 * Builds the code lengths of a length-limited canonical prefix code from the frequencies of its symbols, by the
 * package-merge algorithm, and the codes of those lengths, so that an encoder writes what [PrefixDecoder] reads.
 *
 * The result depends only on the frequencies: ties are broken by the symbol, so every platform builds the same code.
 *
 * @since 1.0.0
 */
@DavilsInternal
public object PrefixCodes {
    /**
     * Returns the optimal code lengths of at most [maximumBits] bits for [frequencies]; a symbol of frequency 0 gets
     * length 0, and a single used symbol gets length 1.
     *
     * @param frequencies how often each symbol occurs, none negative.
     * @param maximumBits the longest code, from 1 to 15, with room for every used symbol.
     * @return the length of the code of every symbol.
     * @since 1.0.0
     */
    public fun lengths(frequencies: IntArray, maximumBits: Int): IntArray {
        require(maximumBits in 1..MAXIMUM_CODE_BITS) { "A code is 1 to 15 bits long" }
        require(frequencies.all { frequency -> frequency >= 0 }) { "A frequency is not negative" }
        val used = frequencies.indices.filter { symbol -> frequencies[symbol] > 0 }
        val room = 1 shl maximumBits
        require(used.size <= room) { "The code has room for every used symbol" }
        val lengths = IntArray(frequencies.size)
        if (used.size == 1) lengths[used.first()] = 1
        if (used.size < 2) return lengths
        val byFrequency = compareBy<Int> { symbol -> frequencies[symbol] }
        val leaves = used.sortedWith(byFrequency.thenBy { symbol -> symbol })
        val depths = PackageMerge(leaves = leaves, frequencies = frequencies).depths(maximumBits)
        depths.forEachIndexed { index, depth -> lengths[leaves[index]] = depth }
        return lengths
    }

    /**
     * Returns the canonical code of every symbol of [lengths], bit-reversed so that [BitWriter.write] puts its first
     * bit first; the code of an unused symbol is 0.
     *
     * @param lengths the length of the code of every symbol, from 0 to 15.
     * @return the reversed code of every symbol.
     * @since 1.0.0
     */
    public fun codes(lengths: IntArray): IntArray {
        val counts = IntArray(MAXIMUM_CODE_BITS + 1)
        lengths.forEach { length -> counts[length] += 1 }
        counts[0] = 0
        val next = PrefixDecoder.firstCodesOf(counts)
        return IntArray(lengths.size) { symbol ->
            val length = lengths[symbol]
            val code = next[length]
            next[length] += 1
            reverse(code = code, length = length).takeIf { length > 0 } ?: 0
        }
    }

    private class PackageMerge(private val leaves: List<Int>, private val frequencies: IntArray) {
        private val weights = mutableListOf<Long>()
        private val lefts = mutableListOf<Int>()
        private val rights = mutableListOf<Int>()

        fun depths(maximumBits: Int): IntArray {
            val leafItems = leaves.indices.map { index ->
                item(weight = frequencies[leaves[index]].toLong(), left = -1 - index, right = 0)
            }
            var level = leafItems
            repeat(maximumBits - 1) { level = merge(leafItems = leafItems, packages = packagesOf(level)) }
            val depths = IntArray(leaves.size)
            level.take(2 * leaves.size - 2).forEach { selected -> count(item = selected, depths = depths) }
            return depths
        }

        private fun item(weight: Long, left: Int, right: Int): Int {
            weights += weight
            lefts += left
            rights += right
            return weights.lastIndex
        }

        private fun packagesOf(level: List<Int>): List<Int> = (0 until level.size / 2).map { pair ->
            val left = level[2 * pair]
            val right = level[2 * pair + 1]
            item(weight = weights[left] + weights[right], left = left, right = right)
        }

        private fun merge(leafItems: List<Int>, packages: List<Int>): List<Int> {
            val merged = ArrayList<Int>(leafItems.size + packages.size)
            var leaf = 0
            var pack = 0
            while (leaf < leafItems.size || pack < packages.size) {
                val isLeafNext = pack >= packages.size ||
                    (leaf < leafItems.size && weights[leafItems[leaf]] <= weights[packages[pack]])
                when (isLeafNext) {
                    true -> {
                        merged += leafItems[leaf]
                        leaf += 1
                    }

                    false -> {
                        merged += packages[pack]
                        pack += 1
                    }
                }
            }
            return merged
        }

        private fun count(item: Int, depths: IntArray) {
            val stack = ArrayDeque<Int>()
            stack.addLast(item)
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                val left = lefts[current]
                if (left < 0) {
                    depths[-1 - left] += 1
                    continue
                }
                stack.addLast(left)
                stack.addLast(rights[current])
            }
        }
    }
}
