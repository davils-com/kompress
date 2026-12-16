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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kore.core.annotation.DavilsInternal

private const val LITERAL_COUNT_BITS: Int = 5
private const val DISTANCE_COUNT_BITS: Int = 5
private const val CODE_LENGTH_COUNT_BITS: Int = 4
private const val MINIMUM_CODE_LENGTH_COUNT: Int = 4
private const val CODE_LENGTH_BITS: Int = 3
private const val PREVIOUS_REPEAT_BITS: Int = 2
private const val PREVIOUS_REPEAT_MINIMUM: Int = 3
private const val SHORT_ZEROS_BITS: Int = 3
private const val SHORT_ZEROS_MINIMUM: Int = 3
private const val LONG_ZEROS_BITS: Int = 7
private const val LONG_ZEROS_MINIMUM: Int = 11

internal fun readDynamicCodes(reader: BitReader): BlockCodes {
    val literalCount = reader.read(LITERAL_COUNT_BITS) + FIRST_LENGTH_SYMBOL
    val distanceCount = reader.read(DISTANCE_COUNT_BITS) + 1
    val codeLengthCount = reader.read(CODE_LENGTH_COUNT_BITS) + MINIMUM_CODE_LENGTH_COUNT
    if (literalCount > LITERAL_LENGTH_SYMBOLS || distanceCount > DISTANCE_SYMBOLS) {
        throw CompressionException(
            CompressionFailure.Corrupt,
            "at most 286 literal and length codes and 30 distance codes",
        )
    }
    val codeLengthLengths = IntArray(CODE_LENGTH_SYMBOLS)
    repeat(codeLengthCount) { index -> codeLengthLengths[codeLengthOrder[index]] = reader.read(CODE_LENGTH_BITS) }
    val codeLengthDecoder = PrefixDecoder.of(codeLengthLengths)
    val lengths = readCodeLengths(reader = reader, decoder = codeLengthDecoder, total = literalCount + distanceCount)
    if (lengths[END_OF_BLOCK] == 0) {
        throw CompressionException(CompressionFailure.Corrupt, "a code for the end of the block")
    }
    val literals = PrefixDecoder.of(lengths.copyOfRange(fromIndex = 0, toIndex = literalCount))
    val distances = distanceDecoderOf(lengths.copyOfRange(fromIndex = literalCount, toIndex = lengths.size))
    return BlockCodes(literals = literals, distances = distances)
}

private fun readCodeLengths(reader: BitReader, decoder: PrefixDecoder, total: Int): IntArray {
    val lengths = IntArray(total)
    var index = 0
    while (index < total) {
        val symbol = decoder.decode(reader)
        index = when (symbol < REPEAT_PREVIOUS) {
            true -> {
                lengths[index] = symbol
                index + 1
            }

            false -> {
                repeatLength(symbol = symbol, reader = reader, lengths = lengths, index = index)
            }
        }
    }
    return lengths
}

private fun repeatLength(symbol: Int, reader: BitReader, lengths: IntArray, index: Int): Int {
    if (symbol == REPEAT_PREVIOUS && index == 0) {
        throw CompressionException(CompressionFailure.Corrupt, "a previous code length to repeat")
    }
    val count = repeatCountOf(symbol = symbol, reader = reader)
    if (count > lengths.size - index) {
        throw CompressionException(CompressionFailure.Corrupt, "a repeated code length within the code lengths")
    }
    val value = when (symbol == REPEAT_PREVIOUS) {
        true -> lengths[index - 1]
        false -> 0
    }
    lengths.fill(element = value, fromIndex = index, toIndex = index + count)
    return index + count
}

private fun repeatCountOf(symbol: Int, reader: BitReader): Int {
    if (symbol == REPEAT_PREVIOUS) return PREVIOUS_REPEAT_MINIMUM + reader.read(PREVIOUS_REPEAT_BITS)
    return when (symbol == REPEAT_SHORT_ZEROS) {
        true -> SHORT_ZEROS_MINIMUM + reader.read(SHORT_ZEROS_BITS)
        false -> LONG_ZEROS_MINIMUM + reader.read(LONG_ZEROS_BITS)
    }
}

private fun distanceDecoderOf(lengths: IntArray): PrefixDecoder? {
    val used = lengths.count { length -> length > 0 }
    if (used == 0) return null
    val isSingle = used == 1 && lengths.sum() == 1
    return PrefixDecoder.of(lengths, allowIncomplete = isSingle)
}
