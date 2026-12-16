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

private const val FRACTION_BITS: Int = 16
private const val MANTISSA_BITS: Int = 30
private const val TABLE_SIZE: Int = 4_096

internal object Entropy {
    const val ONE_BIT: Long = 1L shl FRACTION_BITS

    private val TABLE: LongArray = LongArray(TABLE_SIZE) { value -> computeLog2(value) }

    fun log2(value: Int): Long {
        if (value < TABLE_SIZE) return TABLE[value]
        return computeLog2(value)
    }

    fun cost(histogram: IntArray, total: Int): Long {
        var sum = 0L
        for (count in histogram) {
            if (count > 0) sum += count * log2(count)
        }
        return total * log2(total) - sum
    }

    fun distinct(histogram: IntArray): Int = histogram.count { count -> count > 0 }

    private fun computeLog2(value: Int): Long {
        if (value <= 1) return 0L
        val whole = Int.SIZE_BITS - 1 - value.countLeadingZeroBits()
        var mantissa = (value.toLong() shl MANTISSA_BITS) ushr whole
        var result = whole.toLong() shl FRACTION_BITS
        val two = 2L shl MANTISSA_BITS
        for (bit in FRACTION_BITS - 1 downTo 0) {
            mantissa = mantissa * mantissa ushr MANTISSA_BITS
            if (mantissa >= two) {
                mantissa = mantissa ushr 1
                result = result or (1L shl bit)
            }
        }
        return result
    }
}
