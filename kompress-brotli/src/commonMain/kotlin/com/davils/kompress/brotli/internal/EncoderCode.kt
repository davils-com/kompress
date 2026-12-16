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

package com.davils.kompress.brotli.internal

import com.davils.kompress.core.codec.PrefixCodes
import com.davils.kore.core.annotation.DavilsInternal

private const val MAXIMUM_CODE_BITS: Int = 15
private const val SIMPLE_MAXIMUM: Int = 4
private const val SIMPLE_MARKER: Int = 1
private const val HSKIP_BITS: Int = 2
private const val NSYM_BITS: Int = 2
private const val REPEAT_PREVIOUS: Int = 16
private const val REPEAT_ZERO: Int = 17
private const val REPEAT_PREVIOUS_BITS: Int = 2
private const val REPEAT_ZERO_BITS: Int = 3
private const val INITIAL_PREVIOUS: Int = 8
private const val MINIMUM_REPEAT: Int = 3
private const val AWKWARD_PREVIOUS_RUN: Int = 7
private const val AWKWARD_ZERO_RUN: Int = 11
private const val PREVIOUS_MASK: Int = 3
private const val ZERO_MASK: Int = 7
private const val SKIP_TWO: Int = 2
private const val SKIP_THREE: Int = 3

internal class EncoderCode private constructor(
    private val alphabetSize: Int,
    private val lengths: IntArray,
    private val codes: IntArray,
    private val used: IntArray,
) {
    fun write(bits: BitBuffer, symbol: Int) {
        bits.write(value = codes[symbol], count = lengths[symbol])
    }

    fun writeDefinition(bits: BitBuffer) {
        if (used.size <= SIMPLE_MAXIMUM) {
            writeSimple(bits)
            return
        }
        writeComplex(bits)
    }

    private fun writeSimple(bits: BitBuffer) {
        bits.write(value = SIMPLE_MARKER, count = HSKIP_BITS)
        bits.write(value = used.size - 1, count = NSYM_BITS)
        val width = bitWidth(alphabetSize - 1)
        val ordered = used.sortedWith(compareBy<Int> { symbol -> lengths[symbol] }.thenBy { symbol -> symbol })
        for (symbol in ordered) bits.write(value = symbol, count = width)
        if (used.size == SIMPLE_MAXIMUM) {
            val isSkewed = lengths[ordered.first()] == 1
            bits.write(value = isSkewed.compareTo(false), count = 1)
        }
    }

    private fun writeComplex(bits: BitBuffer) {
        val runs = LengthRuns.of(lengths)
        val histogram = IntArray(CodeLengthCodes.COUNT)
        for (index in 0 until runs.size) histogram[runs.symbol(index)] += 1
        val lengthLengths = PrefixCodes.lengths(histogram, CodeLengthCodes.MAXIMUM_LENGTH)
        val usedLengths = histogram.count { count -> count > 0 }
        if (usedLengths == 1) lengthLengths.fill(0)
        val lengthCodes = PrefixCodes.codes(lengthLengths)
        writeLengthLengths(
            bits = bits,
            lengthLengths = lengthLengths,
            single = histogram.indexOfFirst { count -> count > 0 },
        )
        for (index in 0 until runs.size) {
            val symbol = runs.symbol(index)
            bits.write(value = lengthCodes[symbol], count = lengthLengths[symbol])
            bits.write(value = runs.extra(index), count = runs.extraBits(index))
        }
    }

    private fun writeLengthLengths(bits: BitBuffer, lengthLengths: IntArray, single: Int) {
        val written = IntArray(CodeLengthCodes.COUNT) { index -> lengthLengths[CodeLengthCodes.symbolAt(index)] }
        val isSingle = lengthLengths.all { length -> length == 0 }
        if (isSingle) written[orderIndexOf(single)] = 1
        val skip = skipOf(written)
        val end = when (isSingle) {
            true -> CodeLengthCodes.COUNT
            false -> written.indexOfLast { length -> length > 0 } + 1
        }
        bits.write(value = skip, count = HSKIP_BITS)
        for (index in skip until end) {
            bits.write(
                value = CodeLengthCodes.writtenCode(written[index]),
                count = CodeLengthCodes.writtenLength(written[index]),
            )
        }
    }

    private fun orderIndexOf(symbol: Int): Int {
        var index = 0
        while (CodeLengthCodes.symbolAt(index) != symbol) index += 1
        return index
    }

    private fun skipOf(written: IntArray): Int {
        if (written[0] != 0 || written[1] != 0) return 0
        return when (written[2] == 0) {
            true -> SKIP_THREE
            false -> SKIP_TWO
        }
    }

    companion object {
        fun of(histogram: IntArray, alphabetSize: Int): EncoderCode {
            val counted = histogram.copyOf(alphabetSize)
            if (counted.all { count -> count == 0 }) counted[0] = 1
            val lengths = PrefixCodes.lengths(counted, MAXIMUM_CODE_BITS)
            val used = counted.indices.filter { symbol -> counted[symbol] > 0 }.toIntArray()
            if (used.size == 1) lengths[used[0]] = 0
            return EncoderCode(
                alphabetSize = alphabetSize,
                lengths = lengths,
                codes = PrefixCodes.codes(lengths),
                used = used,
            )
        }
    }

    private class LengthRuns private constructor(
        private val symbols: IntArray,
        private val extras: IntArray,
        val size: Int,
    ) {
        fun symbol(index: Int): Int = symbols[index]

        fun extra(index: Int): Int = extras[index]

        fun extraBits(index: Int): Int = EXTRA_BITS[symbols[index]]

        companion object {
            private val EXTRA_BITS: IntArray = IntArray(CodeLengthCodes.COUNT).also { bits ->
                bits[REPEAT_PREVIOUS] = REPEAT_PREVIOUS_BITS
                bits[REPEAT_ZERO] = REPEAT_ZERO_BITS
            }

            fun of(lengths: IntArray): LengthRuns {
                val end = lengths.indexOfLast { length -> length > 0 } + 1
                val builder = Builder(end)
                var previous = INITIAL_PREVIOUS
                var index = 0
                while (index < end) {
                    val value = lengths[index]
                    var run = 1
                    while (index + run < end && lengths[index + run] == value) run += 1
                    when (value == 0) {
                        true -> builder.zeros(run)
                        false -> builder.repeats(previous = previous, value = value, count = run)
                    }
                    if (value != 0) previous = value
                    index += run
                }
                return builder.build()
            }
        }

        private class Builder(capacity: Int) {
            private val symbols = IntArray(capacity + 1)
            private val extras = IntArray(capacity + 1)
            private var size = 0

            fun zeros(count: Int) {
                var left = count
                if (left == AWKWARD_ZERO_RUN) {
                    add(symbol = 0, extra = 0)
                    left -= 1
                }
                if (left < MINIMUM_REPEAT) {
                    repeat(left) { add(symbol = 0, extra = 0) }
                    return
                }
                chain(symbol = REPEAT_ZERO, count = left - MINIMUM_REPEAT, mask = ZERO_MASK, shift = REPEAT_ZERO_BITS)
            }

            fun repeats(previous: Int, value: Int, count: Int) {
                var left = count
                if (previous != value) {
                    add(symbol = value, extra = 0)
                    left -= 1
                }
                if (left == AWKWARD_PREVIOUS_RUN) {
                    add(symbol = value, extra = 0)
                    left -= 1
                }
                if (left < MINIMUM_REPEAT) {
                    repeat(left) { add(symbol = value, extra = 0) }
                    return
                }
                chain(
                    symbol = REPEAT_PREVIOUS,
                    count = left - MINIMUM_REPEAT,
                    mask = PREVIOUS_MASK,
                    shift = REPEAT_PREVIOUS_BITS,
                )
            }

            fun build(): LengthRuns = LengthRuns(symbols = symbols, extras = extras, size = size)

            private fun chain(symbol: Int, count: Int, mask: Int, shift: Int) {
                val start = size
                var left = count
                while (true) {
                    add(symbol = symbol, extra = left and mask)
                    left = left ushr shift
                    if (left == 0) break
                    left -= 1
                }
                symbols.reverse(fromIndex = start, toIndex = size)
                extras.reverse(fromIndex = start, toIndex = size)
            }

            private fun add(symbol: Int, extra: Int) {
                symbols[size] = symbol
                extras[size] = extra
                size += 1
            }
        }
    }
}
