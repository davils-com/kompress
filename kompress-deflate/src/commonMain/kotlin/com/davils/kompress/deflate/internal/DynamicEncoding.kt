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

@file:OptIn(DavilsInternal::class)

package com.davils.kompress.deflate.internal

import com.davils.kompress.core.codec.BitWriter
import com.davils.kompress.core.codec.PrefixCodes
import com.davils.kore.core.annotation.DavilsInternal

private const val COUNT_BITS: Long = 14L
private const val CODE_LENGTH_BITS: Int = 3
private const val MINIMUM_CODE_LENGTH_COUNT: Int = 4
private const val LITERAL_COUNT_BITS: Int = 5
private const val DISTANCE_COUNT_BITS: Int = 5
private const val CODE_LENGTH_COUNT_BITS: Int = 4
private const val PREVIOUS_REPEAT_BITS: Int = 2
private const val PREVIOUS_REPEAT_MINIMUM: Int = 3
private const val PREVIOUS_REPEAT_MAXIMUM: Int = 6
private const val SHORT_ZEROS_BITS: Int = 3
private const val SHORT_ZEROS_MINIMUM: Int = 3
private const val LONG_ZEROS_BITS: Int = 7
private const val LONG_ZEROS_MINIMUM: Int = 11
private const val LONG_ZEROS_MAXIMUM: Int = 138
private const val MINIMUM_USED_SYMBOLS: Int = 2

private val codeLengthExtraBits: IntArray = IntArray(CODE_LENGTH_SYMBOLS).apply {
    set(index = REPEAT_PREVIOUS, value = PREVIOUS_REPEAT_BITS)
    set(index = REPEAT_SHORT_ZEROS, value = SHORT_ZEROS_BITS)
    set(index = REPEAT_LONG_ZEROS, value = LONG_ZEROS_BITS)
}

internal class DynamicEncoding private constructor(
    val literalLengths: IntArray,
    val distanceLengths: IntArray,
    private val sequence: CodeLengthSequence,
) {
    private val literalCount = countOf(lengths = literalLengths, minimum = FIRST_LENGTH_SYMBOL)
    private val distanceCount = countOf(lengths = distanceLengths, minimum = 1)
    private val codeLengthLengths: IntArray
    private val codeLengthCount: Int

    init {
        val frequencies = IntArray(CODE_LENGTH_SYMBOLS)
        repeat(sequence.size) { index -> frequencies[sequence.symbols[index]] += 1 }
        codeLengthLengths = lengthsOf(frequencies = frequencies, maximumBits = MAXIMUM_CODE_LENGTH_BITS)
        val lastUsed = codeLengthOrder.indexOfLast { symbol -> codeLengthLengths[symbol] > 0 }
        codeLengthCount = maxOf(a = lastUsed + 1, b = MINIMUM_CODE_LENGTH_COUNT)
    }

    val headerBits: Long
        get() {
            var bits = COUNT_BITS + codeLengthCount.toLong() * CODE_LENGTH_BITS
            repeat(sequence.size) { index ->
                val symbol = sequence.symbols[index]
                bits += codeLengthLengths[symbol] + extraBitsOf(symbol)
            }
            return bits
        }

    fun writeHeader(writer: BitWriter) {
        writer.write(value = literalCount - FIRST_LENGTH_SYMBOL, count = LITERAL_COUNT_BITS)
        writer.write(value = distanceCount - 1, count = DISTANCE_COUNT_BITS)
        writer.write(value = codeLengthCount - MINIMUM_CODE_LENGTH_COUNT, count = CODE_LENGTH_COUNT_BITS)
        repeat(codeLengthCount) { index ->
            writer.write(value = codeLengthLengths[codeLengthOrder[index]], count = CODE_LENGTH_BITS)
        }
        val codes = PrefixCodes.codes(codeLengthLengths)
        repeat(sequence.size) { index ->
            val symbol = sequence.symbols[index]
            writer.write(value = codes[symbol], count = codeLengthLengths[symbol])
            writer.write(value = sequence.extras[index], count = extraBitsOf(symbol))
        }
    }

    companion object {
        fun of(literalFrequencies: IntArray, distanceFrequencies: IntArray): DynamicEncoding {
            val literalLengths = lengthsOf(frequencies = literalFrequencies, maximumBits = MAXIMUM_CODE_BITS)
            val distanceLengths = lengthsOf(frequencies = distanceFrequencies, maximumBits = MAXIMUM_CODE_BITS)
            val literalCount = countOf(lengths = literalLengths, minimum = FIRST_LENGTH_SYMBOL)
            val distanceCount = countOf(lengths = distanceLengths, minimum = 1)
            val all = literalLengths.copyOf(literalCount) + distanceLengths.copyOf(distanceCount)
            return DynamicEncoding(
                literalLengths = literalLengths,
                distanceLengths = distanceLengths,
                sequence = CodeLengthSequence.of(all),
            )
        }

        private fun lengthsOf(frequencies: IntArray, maximumBits: Int): IntArray {
            val adjusted = frequencies.copyOf()
            var missing = MINIMUM_USED_SYMBOLS - adjusted.count { frequency -> frequency > 0 }
            var symbol = 0
            while (missing > 0) {
                if (adjusted[symbol] == 0) {
                    adjusted[symbol] = 1
                    missing -= 1
                }
                symbol += 1
            }
            return PrefixCodes.lengths(frequencies = adjusted, maximumBits = maximumBits)
        }

        private fun countOf(lengths: IntArray, minimum: Int): Int =
            maxOf(a = lengths.indexOfLast { length -> length > 0 } + 1, b = minimum)

        private fun extraBitsOf(symbol: Int): Int = codeLengthExtraBits[symbol]
    }

    private class CodeLengthSequence(val symbols: IntArray, val extras: IntArray, val size: Int) {
        companion object {
            fun of(lengths: IntArray): CodeLengthSequence {
                val builder = Builder(lengths.size)
                var index = 0
                while (index < lengths.size) {
                    val value = lengths[index]
                    var run = 1
                    while (index + run < lengths.size && lengths[index + run] == value) run += 1
                    builder.run(value = value, count = run)
                    index += run
                }
                return builder.build()
            }
        }

        private class Builder(capacity: Int) {
            private val symbols = IntArray(capacity)
            private val extras = IntArray(capacity)
            private var size = 0

            fun run(value: Int, count: Int) {
                when (value == 0) {
                    true -> zeros(count)
                    false -> repeated(value = value, count = count)
                }
            }

            fun build(): CodeLengthSequence = CodeLengthSequence(symbols = symbols, extras = extras, size = size)

            private fun zeros(count: Int) {
                var left = count
                while (left >= LONG_ZEROS_MINIMUM) {
                    val chunk = minOf(a = left, b = LONG_ZEROS_MAXIMUM)
                    add(symbol = REPEAT_LONG_ZEROS, extra = chunk - LONG_ZEROS_MINIMUM)
                    left -= chunk
                }
                if (left >= SHORT_ZEROS_MINIMUM) {
                    add(symbol = REPEAT_SHORT_ZEROS, extra = left - SHORT_ZEROS_MINIMUM)
                    left = 0
                }
                repeat(left) { add(symbol = 0, extra = 0) }
            }

            private fun repeated(value: Int, count: Int) {
                add(symbol = value, extra = 0)
                var left = count - 1
                while (left >= PREVIOUS_REPEAT_MINIMUM) {
                    val chunk = minOf(a = left, b = PREVIOUS_REPEAT_MAXIMUM)
                    add(symbol = REPEAT_PREVIOUS, extra = chunk - PREVIOUS_REPEAT_MINIMUM)
                    left -= chunk
                }
                repeat(left) { add(symbol = value, extra = 0) }
            }

            private fun add(symbol: Int, extra: Int) {
                symbols[size] = symbol
                extras[size] = extra
                size += 1
            }
        }
    }
}
