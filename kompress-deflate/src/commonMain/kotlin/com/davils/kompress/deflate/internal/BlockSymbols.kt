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

package com.davils.kompress.deflate.internal

internal const val BLOCK_SYMBOLS: Int = 16_384

internal class BlockSymbols {
    val values: IntArray = IntArray(BLOCK_SYMBOLS)
    val distances: IntArray = IntArray(BLOCK_SYMBOLS)
    val literalFrequencies: IntArray = IntArray(LITERAL_LENGTH_SYMBOLS)
    val distanceFrequencies: IntArray = IntArray(DISTANCE_SYMBOLS)

    var count: Int = 0
        private set

    var rawLength: Int = 0
        private set

    fun literal(value: Int): Boolean {
        values[count] = value
        distances[count] = 0
        literalFrequencies[value] += 1
        rawLength += 1
        count += 1
        return count == BLOCK_SYMBOLS
    }

    fun match(length: Int, distance: Int): Boolean {
        values[count] = length
        distances[count] = distance
        literalFrequencies[FIRST_LENGTH_SYMBOL + lengthCodes[length]] += 1
        distanceFrequencies[distanceCodeOf(distance)] += 1
        rawLength += length
        count += 1
        return count == BLOCK_SYMBOLS
    }

    fun clear() {
        literalFrequencies.fill(0)
        distanceFrequencies.fill(0)
        rawLength = 0
        count = 0
    }
}
