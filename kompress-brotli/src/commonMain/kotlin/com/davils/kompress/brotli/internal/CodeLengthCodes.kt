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

private const val SIMPLE_SHAPES_OFFSET: Int = 2

internal object CodeLengthCodes {
    const val COUNT: Int = 18
    const val MAXIMUM_LENGTH: Int = 5

    private val ORDER: IntArray = intArrayOf(1, 2, 3, 4, 0, 5, 17, 6, 16, 7, 8, 9, 10, 11, 12, 13, 14, 15)
    private val PREFIX_LENGTHS: IntArray = intArrayOf(2, 2, 2, 3, 2, 2, 2, 4, 2, 2, 2, 3, 2, 2, 2, 4)
    private val PREFIX_VALUES: IntArray = intArrayOf(0, 4, 3, 2, 0, 4, 3, 1, 0, 4, 3, 2, 0, 4, 3, 5)
    private val WRITTEN_CODES: IntArray = intArrayOf(0, 7, 3, 2, 1, 15)
    private val WRITTEN_LENGTHS: IntArray = intArrayOf(2, 4, 3, 2, 2, 4)
    private val SIMPLE_SHAPES: Array<IntArray> = arrayOf(
        intArrayOf(1, 1),
        intArrayOf(1, 2, 2),
        intArrayOf(2, 2, 2, 2),
        intArrayOf(1, 2, 3, 3),
    )

    fun symbolAt(index: Int): Int = ORDER[index]

    fun prefixLength(peeked: Int): Int = PREFIX_LENGTHS[peeked]

    fun prefixValue(peeked: Int): Int = PREFIX_VALUES[peeked]

    fun writtenCode(length: Int): Int = WRITTEN_CODES[length]

    fun writtenLength(length: Int): Int = WRITTEN_LENGTHS[length]

    fun simpleLengths(count: Int, skewed: Boolean): IntArray {
        val extra = when (skewed) {
            true -> 1
            false -> 0
        }
        return SIMPLE_SHAPES[count - SIMPLE_SHAPES_OFFSET + extra]
    }
}
