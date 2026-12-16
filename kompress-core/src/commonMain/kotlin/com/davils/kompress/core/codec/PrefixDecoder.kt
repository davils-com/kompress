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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal

private const val MAXIMUM_CODE_BITS: Int = 15
private const val ROOT_BITS: Int = 9
private const val LENGTH_BITS: Int = 4
private const val LENGTH_MASK: Int = 0xF
private const val NO_SYMBOL: Int = -1

/**
 * Decodes the symbols of a canonical prefix code, as DEFLATE and Brotli define it, from a [BitReader].
 *
 * The code is built from the length of the code of every symbol and looked up in a table of two levels: a root of at
 * most nine bits and one table for each root entry whose codes are longer. A decoder is immutable and thread safe.
 *
 * @since 1.0.0
 */
@DavilsInternal
public class PrefixDecoder private constructor(
    private val table: IntArray,
    private val rootBits: Int,
    private val maximumBits: Int,
    private val single: Int,
) {
    /**
     * Reads one code and returns its symbol.
     *
     * @param reader the bits.
     * @return the symbol.
     * @throws CompressionException if the bits are no code of an incomplete code or the stream ends first.
     * @since 1.0.0
     */
    public fun decode(reader: BitReader): Int {
        if (single != NO_SYMBOL) return single
        val root = table[reader.peek(rootBits)]
        val entry = root.takeIf { value -> value >= 0 } ?: table[-root + (reader.peek(maximumBits) ushr rootBits)]
        if (entry == 0) throw CompressionException(CompressionFailure.Corrupt, "a code of the prefix code")
        reader.skip(entry and LENGTH_MASK)
        return entry ushr LENGTH_BITS
    }

    /**
     * Builds decoders.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Builds the canonical code of [lengths], where the length of an unused symbol is 0.
         *
         * @param lengths the length of the code of every symbol, from 0 to 15.
         * @param allowIncomplete whether codes may be left unused, as DEFLATE allows for a distance code with a
         *   single code; decoding an unused code then fails.
         * @return the decoder.
         * @throws CompressionException if a length is out of range, no symbol has a code, the code is
         *   over-subscribed or it is incomplete and [allowIncomplete] is false.
         * @since 1.0.0
         */
        public fun of(lengths: IntArray, allowIncomplete: Boolean = false): PrefixDecoder {
            val counts = countsOf(lengths)
            val maximum = (MAXIMUM_CODE_BITS downTo 1).firstOrNull { bits -> counts[bits] > 0 }
                ?: throw CompressionException(CompressionFailure.Corrupt, "a prefix code with at least one symbol")
            checkKraft(counts = counts, allowIncomplete = allowIncomplete)
            val root = minOf(a = maximum, b = ROOT_BITS)
            val table = TableBuilder(rootBits = root, maximumBits = maximum)
            val next = firstCodesOf(counts)
            lengths.forEachIndexed { symbol, length ->
                if (length > 0) {
                    table.place(symbol = symbol, code = next[length], length = length)
                    next[length] += 1
                }
            }
            return PrefixDecoder(table = table.build(), rootBits = root, maximumBits = maximum, single = NO_SYMBOL)
        }

        /**
         * Builds the code of a single symbol, which takes no bits, as Brotli defines it.
         *
         * @param symbol the symbol every decode returns.
         * @return the decoder.
         * @since 1.0.0
         */
        public fun single(symbol: Int): PrefixDecoder {
            require(symbol >= 0) { "A symbol is not negative" }
            return PrefixDecoder(table = IntArray(0), rootBits = 0, maximumBits = 0, single = symbol)
        }

        private fun countsOf(lengths: IntArray): IntArray {
            val counts = IntArray(MAXIMUM_CODE_BITS + 1)
            lengths.forEach { length ->
                if (length !in 0..MAXIMUM_CODE_BITS) {
                    throw CompressionException(CompressionFailure.Corrupt, "a code length from 0 to 15")
                }
                counts[length] += 1
            }
            counts[0] = 0
            return counts
        }

        private fun checkKraft(counts: IntArray, allowIncomplete: Boolean) {
            var left = 1
            for (bits in 1..MAXIMUM_CODE_BITS) {
                left = left * 2 - counts[bits]
                if (left < 0) {
                    throw CompressionException(CompressionFailure.Corrupt, "a prefix code that is not over-subscribed")
                }
            }
            if (left > 0 && !allowIncomplete) {
                throw CompressionException(CompressionFailure.Corrupt, "a complete prefix code")
            }
        }

        internal fun firstCodesOf(counts: IntArray): IntArray {
            val next = IntArray(MAXIMUM_CODE_BITS + 1)
            var code = 0
            for (bits in 1..MAXIMUM_CODE_BITS) {
                val previous = code + counts[bits - 1]
                code = previous shl 1
                next[bits] = code
            }
            return next
        }
    }

    private class TableBuilder(private val rootBits: Int, private val maximumBits: Int) {
        private val subBits = maximumBits - rootBits
        private var entries = IntArray(1 shl rootBits)
        private var size = 1 shl rootBits

        fun place(symbol: Int, code: Int, length: Int) {
            val reversed = reverse(code = code, length = length)
            val leaf = (symbol shl LENGTH_BITS) or length
            if (length <= rootBits) {
                fill(start = 0, first = reversed, step = 1 shl length, end = 1 shl rootBits, value = leaf)
                return
            }
            val rootMask = (1 shl rootBits) - 1
            val start = subTableOf(reversed and rootMask)
            val high = reversed ushr rootBits
            val subLength = length - rootBits
            fill(start = start, first = high, step = 1 shl subLength, end = 1 shl subBits, value = leaf)
        }

        fun build(): IntArray = entries.copyOf(size)

        private fun subTableOf(root: Int): Int {
            val existing = entries[root]
            if (existing < 0) return -existing
            val start = size
            size += 1 shl subBits
            if (size > entries.size) entries = entries.copyOf(maxOf(a = size, b = entries.size * 2))
            entries[root] = -start
            return start
        }

        private fun fill(start: Int, first: Int, step: Int, end: Int, value: Int) {
            var index = first
            while (index < end) {
                entries[start + index] = value
                index += step
            }
        }
    }
}
