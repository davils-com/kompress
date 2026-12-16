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
import com.davils.kore.core.annotation.DavilsInternal

private const val SYMBOL_SPACE: Int = 32_768
private const val REPEAT_PREVIOUS: Int = 16
private const val INITIAL_REPEATED_LENGTH: Int = 8
private const val REPEAT_PREVIOUS_EXTRA_BITS: Int = 2
private const val REPEAT_ZERO_EXTRA_BITS: Int = 3
private const val MINIMUM_REPEAT: Int = 3

internal class SymbolLengths(private val alphabetSize: Int) {
    private var symbol: Int = 0
    private var previous: Int = INITIAL_REPEATED_LENGTH
    private var repeated: Int = 0
    private var repeatedLength: Int = 0

    val lengths: IntArray = IntArray(alphabetSize)

    var space: Int = SYMBOL_SPACE
        private set

    val isOpen: Boolean get() = symbol < alphabetSize && space > 0

    fun single(length: Int) {
        repeated = 0
        lengths[symbol] = length
        if (length != 0) {
            previous = length
            space -= SYMBOL_SPACE shr length
        }
        symbol += 1
    }

    fun repeat(code: Int, reader: BitReader) {
        val isPrevious = code == REPEAT_PREVIOUS
        val extraBits = when (isPrevious) {
            true -> REPEAT_PREVIOUS_EXTRA_BITS
            false -> REPEAT_ZERO_EXTRA_BITS
        }
        val length = when (isPrevious) {
            true -> previous
            false -> 0
        }
        if (repeatedLength != length) {
            repeated = 0
            repeatedLength = length
        }
        val before = repeated
        if (repeated > 0) repeated = repeated - 2 shl extraBits
        repeated += reader.read(extraBits) + MINIMUM_REPEAT
        val delta = repeated - before
        corruptIf(symbol + delta > alphabetSize, "a repeat within the alphabet")
        lengths.fill(length, fromIndex = symbol, toIndex = symbol + delta)
        symbol += delta
        if (length != 0) space -= delta * (SYMBOL_SPACE shr length)
    }
}
