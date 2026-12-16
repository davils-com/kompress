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

import com.davils.kompress.core.codec.PrefixCodes
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kore.core.annotation.DavilsInternal

internal const val WINDOW_SIZE: Int = 32_768
internal const val WINDOW_MASK: Int = WINDOW_SIZE - 1
internal const val END_OF_BLOCK: Int = 256
internal const val FIRST_LENGTH_SYMBOL: Int = 257
internal const val LITERAL_LENGTH_SYMBOLS: Int = 286
internal const val DISTANCE_SYMBOLS: Int = 30
internal const val CODE_LENGTH_SYMBOLS: Int = 19
internal const val MINIMUM_MATCH: Int = 3
internal const val MAXIMUM_MATCH: Int = 258
internal const val MAXIMUM_CODE_BITS: Int = 15
internal const val MAXIMUM_CODE_LENGTH_BITS: Int = 7
internal const val MAXIMUM_STORED_LENGTH: Int = 65_535
internal const val BYTE_BITS: Int = 8
internal const val BYTE_MASK: Int = 0xFF
internal const val SHORT_BITS: Int = 16
internal const val SHORT_MASK: Int = 0xFFFF
internal const val BLOCK_TYPE_BITS: Int = 2
internal const val STORED_BLOCK: Int = 0
internal const val FIXED_BLOCK: Int = 1
internal const val DYNAMIC_BLOCK: Int = 2
internal const val HEADER_BITS: Int = 3
internal const val REPEAT_PREVIOUS: Int = 16
internal const val REPEAT_SHORT_ZEROS: Int = 17
internal const val REPEAT_LONG_ZEROS: Int = 18
internal const val LENGTH_CODES: Int = 29

private const val FIXED_LITERAL_LENGTH_SYMBOLS: Int = 288
private const val FIXED_DISTANCE_SYMBOLS: Int = 32
private const val FIXED_DISTANCE_BITS: Int = 5
private const val FIXED_SHORT_LITERALS_END: Int = 144
private const val FIXED_LONG_LITERALS_END: Int = 256
private const val FIXED_SHORT_LENGTHS_END: Int = 280
private const val FIXED_SHORT_BITS: Int = 7
private const val FIXED_MIDDLE_BITS: Int = 8
private const val FIXED_LONG_BITS: Int = 9
private const val DISTANCE_TABLE_SIZE: Int = 512
private const val NEAR_DISTANCES: Int = 256
private const val FAR_DISTANCE_SHIFT: Int = 7

internal val lengthBases: IntArray = intArrayOf(
    3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258,
)

internal val lengthExtraBits: IntArray = intArrayOf(
    0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
)

internal val distanceBases: IntArray = intArrayOf(
    1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1_025, 1_537, 2_049, 3_073, 4_097,
    6_145, 8_193, 12_289, 16_385, 24_577,
)

internal val distanceExtraBits: IntArray = intArrayOf(
    0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13,
)

internal val codeLengthOrder: IntArray = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

internal val fixedLiteralLengthLengths: IntArray = IntArray(FIXED_LITERAL_LENGTH_SYMBOLS) { FIXED_MIDDLE_BITS }.apply {
    fill(element = FIXED_LONG_BITS, fromIndex = FIXED_SHORT_LITERALS_END, toIndex = FIXED_LONG_LITERALS_END)
    fill(element = FIXED_SHORT_BITS, fromIndex = FIXED_LONG_LITERALS_END, toIndex = FIXED_SHORT_LENGTHS_END)
}

internal val fixedDistanceLengths: IntArray = IntArray(FIXED_DISTANCE_SYMBOLS) { FIXED_DISTANCE_BITS }

internal val fixedLiteralLengthCodes: IntArray = PrefixCodes.codes(fixedLiteralLengthLengths)

internal val fixedDistanceCodes: IntArray = PrefixCodes.codes(fixedDistanceLengths)

internal val fixedBlockCodes: BlockCodes = BlockCodes(
    literals = PrefixDecoder.of(fixedLiteralLengthLengths),
    distances = PrefixDecoder.of(fixedDistanceLengths),
)

internal val lengthCodes: IntArray = IntArray(MAXIMUM_MATCH + 1).apply {
    lengthBases.forEachIndexed { code, base ->
        val end = minOf(a = base + (1 shl lengthExtraBits[code]), b = MAXIMUM_MATCH + 1)
        fill(element = code, fromIndex = base, toIndex = end)
    }
}

private val distanceCodes: IntArray = IntArray(DISTANCE_TABLE_SIZE).apply {
    distanceBases.forEachIndexed { code, base ->
        val first = base - 1
        val end = first + (1 shl distanceExtraBits[code])
        when (first < NEAR_DISTANCES) {
            true -> {
                fill(element = code, fromIndex = first, toIndex = end)
            }

            false -> {
                fill(
                    element = code,
                    fromIndex = NEAR_DISTANCES + (first ushr FAR_DISTANCE_SHIFT),
                    toIndex = NEAR_DISTANCES + (end ushr FAR_DISTANCE_SHIFT),
                )
            }
        }
    }
}

internal fun distanceCodeOf(distance: Int): Int {
    val index = distance - 1
    return when (index < NEAR_DISTANCES) {
        true -> distanceCodes[index]
        false -> distanceCodes[NEAR_DISTANCES + (index ushr FAR_DISTANCE_SHIFT)]
    }
}
