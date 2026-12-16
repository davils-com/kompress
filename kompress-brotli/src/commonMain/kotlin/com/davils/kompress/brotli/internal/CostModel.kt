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

private const val LITERAL_SYMBOLS: Int = 256
private const val DISTANCE_SYMBOLS: Int = 64
private const val COST_SHIFT: Int = 12
private const val UNIT: Int = 16
private const val BYTE_MASK: Int = 0xFF
private const val DEFAULT_CODE_BITS: Int = 2
private const val DEFAULT_CODE_GROUP: Int = 4
private const val DEFAULT_DISTANCE_BITS: Int = 3
private const val DEFAULT_DISTANCE_GROUP: Int = 8
private const val LAST_DISTANCE_BITS: Int = 1
private const val DISTANCE_OFFSET: Int = 3
private const val CACHED_LENGTHS: Int = 4_096

internal class CostModel private constructor(
    private val literals: IntArray,
    private val insertCodes: IntArray,
    private val copyCodes: IntArray,
    private val distanceSymbols: IntArray,
) {
    private val insertCosts = IntArray(CACHED_LENGTHS) { length -> insertCostOf(length) }
    private val copyCosts = IntArray(CACHED_LENGTHS) { length -> copyCostOf(length) }

    val lastDistance: Int = LAST_DISTANCE_BITS * UNIT

    fun literal(value: Int): Int = literals[value]

    fun command(insert: Int, copy: Int): Int {
        val insertCost = insertCosts.getOrElse(insert) { length -> insertCostOf(length) }
        return insertCost + copyCosts.getOrElse(copy) { length -> copyCostOf(length) }
    }

    private fun insertCostOf(length: Int): Int {
        val code = LengthCodes.insertCodeFor(length)
        return insertCodes[code] + UNIT * LengthCodes.insertExtra(code)
    }

    private fun copyCostOf(length: Int): Int {
        val code = LengthCodes.copyCodeFor(length)
        return copyCodes[code] + UNIT * LengthCodes.copyExtra(code)
    }

    fun distance(distance: Int): Int {
        val shifted = distance + DISTANCE_OFFSET
        val extraBits = log2Floor(shifted) - 1
        val symbol = DistanceCodes.SHORT_CODES + 2 * (extraBits - 1) + ((shifted ushr extraBits) and 1)
        return distanceSymbols[symbol] + UNIT * extraBits
    }

    companion object {
        fun initial(data: ByteArray, start: Int, end: Int): CostModel {
            val histogram = IntArray(LITERAL_SYMBOLS)
            for (index in start until end) histogram[data[index].toInt() and BYTE_MASK] += 1
            return CostModel(
                literals = costsOf(histogram),
                insertCodes = defaults(
                    size = LengthCodes.LENGTH_CODES,
                    bits = DEFAULT_CODE_BITS,
                    group = DEFAULT_CODE_GROUP,
                ),
                copyCodes = defaults(
                    size = LengthCodes.LENGTH_CODES,
                    bits = DEFAULT_CODE_BITS,
                    group = DEFAULT_CODE_GROUP,
                ),
                distanceSymbols = defaults(
                    size = DISTANCE_SYMBOLS,
                    bits = DEFAULT_DISTANCE_BITS,
                    group = DEFAULT_DISTANCE_GROUP,
                ),
            )
        }

        fun of(data: ByteArray, start: Int, commands: Commands): CostModel {
            val literals = IntArray(LITERAL_SYMBOLS)
            val inserts = IntArray(LengthCodes.LENGTH_CODES)
            val copies = IntArray(LengthCodes.LENGTH_CODES)
            val distances = IntArray(DISTANCE_SYMBOLS)
            var position = start
            var previous = 0
            for (index in 0 until commands.size) {
                val insert = commands.insert(index)
                for (literal in position until position + insert) literals[data[literal].toInt() and BYTE_MASK] += 1
                inserts[LengthCodes.insertCodeFor(insert)] += 1
                position += insert + commands.output(index)
                val distance = commands.distance(index)
                if (distance > 0) {
                    copies[LengthCodes.copyCodeFor(commands.copy(index))] += 1
                    distances[symbolOf(distance = distance, previous = previous)] += 1
                    previous = distance
                }
            }
            return CostModel(
                literals = costsOf(literals),
                insertCodes = costsOf(inserts),
                copyCodes = costsOf(copies),
                distanceSymbols = costsOf(distances),
            )
        }

        private fun symbolOf(distance: Int, previous: Int): Int {
            if (distance == previous) return 0
            val shifted = distance + DISTANCE_OFFSET
            val extraBits = log2Floor(shifted) - 1
            return DistanceCodes.SHORT_CODES + 2 * (extraBits - 1) + ((shifted ushr extraBits) and 1)
        }

        private fun defaults(size: Int, bits: Int, group: Int): IntArray =
            IntArray(size) { symbol -> UNIT * (bits + symbol / group) }

        private fun costsOf(histogram: IntArray): IntArray {
            val total = histogram.sum() + histogram.size
            val whole = Entropy.log2(total)
            return IntArray(histogram.size) { symbol ->
                (whole - Entropy.log2(histogram[symbol] + 1) ushr COST_SHIFT).toInt()
            }
        }
    }
}
