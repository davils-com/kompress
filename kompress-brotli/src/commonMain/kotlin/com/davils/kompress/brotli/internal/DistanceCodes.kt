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

import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kore.core.annotation.DavilsInternal

private const val CONTEXT_BITS: Int = 2
private const val MAXIMUM_CONTEXT_LENGTH: Int = 5
private const val CONTEXT_LENGTH_OFFSET: Int = 2
private const val RING_CODES: Int = 16
private const val OFFSET_BASE: Int = 2
private const val OFFSET_BIAS: Int = 4

internal class DistanceCodes(
    private val switch: BlockSwitch,
    private val postfixBits: Int,
    private val directCodes: Int,
    private val map: IntArray,
    private val codes: Array<PrefixDecoder>,
) {
    fun readCode(reader: BitReader, copyLength: Int): Int {
        switch.next(reader)
        val context = minOf(a = copyLength, b = MAXIMUM_CONTEXT_LENGTH) - CONTEXT_LENGTH_OFFSET
        return codes[map[(switch.current shl CONTEXT_BITS) + context]].decode(reader)
    }

    fun valueOf(code: Int, reader: BitReader, ring: DistanceRing): Int {
        if (code < RING_CODES) {
            val distance = ring.resolve(code)
            corruptIf(distance <= 0, "a distance of the ring of last distances above zero")
            return distance
        }
        return explicitValueOf(code = code, reader = reader)
    }

    private fun explicitValueOf(code: Int, reader: BitReader): Int {
        if (code < RING_CODES + directCodes) return code - RING_CODES + 1
        val shifted = code - directCodes - RING_CODES
        val extraBits = 1 + (shifted ushr postfixBits + 1)
        val high = shifted ushr postfixBits
        val low = shifted and (1 shl postfixBits) - 1
        val offset = (OFFSET_BASE + (high and 1) shl extraBits) - OFFSET_BIAS
        return (offset + reader.read(extraBits) shl postfixBits) + low + directCodes + 1
    }

    companion object {
        const val SHORT_CODES: Int = RING_CODES
        const val DISTANCE_BITS: Int = 24

        fun alphabetSize(postfixBits: Int, directCodes: Int): Int =
            RING_CODES + directCodes + (2 * DISTANCE_BITS shl postfixBits)
    }
}
