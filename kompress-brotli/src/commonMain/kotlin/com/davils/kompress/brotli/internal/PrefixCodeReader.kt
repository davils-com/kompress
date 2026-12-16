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

private const val SIMPLE_MARKER: Int = 1
private const val HSKIP_BITS: Int = 2
private const val NSYM_BITS: Int = 2
private const val FOUR_SYMBOLS: Int = 4
private const val CODE_LENGTH_CODES: Int = 18
private const val CODE_LENGTH_SPACE: Int = 32
private const val CODE_LENGTH_PEEK_BITS: Int = 4
private const val REPEAT_PREVIOUS: Int = 16
private const val COUNT_SHIFT_BITS: Int = 3
private const val RLE_MAXIMUM_BITS: Int = 4
private const val MOVE_TO_FRONT_SIZE: Int = 256

internal class PrefixCodeReader(private val reader: BitReader) {
    fun readCode(alphabetSize: Int): PrefixDecoder {
        val skip = reader.read(HSKIP_BITS)
        if (skip == SIMPLE_MARKER) return readSimple(alphabetSize)
        return readComplex(alphabetSize = alphabetSize, skip = skip)
    }

    fun readCount(): Int {
        if (!reader.readBit()) return 1
        val bits = reader.read(COUNT_SHIFT_BITS)
        return (1 shl bits) + reader.read(bits) + 1
    }

    fun readContextMap(size: Int, trees: Int): IntArray {
        val map = IntArray(size)
        if (trees == 1) return map
        val runBits = when (reader.readBit()) {
            true -> reader.read(RLE_MAXIMUM_BITS) + 1
            false -> 0
        }
        val code = readCode(trees + runBits)
        var index = 0
        while (index < size) {
            val symbol = code.decode(reader)
            val isRun = symbol in 1..runBits
            val length = when (isRun) {
                true -> (1 shl symbol) + reader.read(symbol)
                false -> 1
            }
            corruptIf(index + length > size, "a run of the context map within its size")
            map[index] = maxOf(a = symbol - runBits, b = 0)
            index += length
        }
        if (reader.readBit()) inverseMoveToFront(map)
        return map
    }

    private fun readSimple(alphabetSize: Int): PrefixDecoder {
        val count = reader.read(NSYM_BITS) + 1
        val bits = bitWidth(alphabetSize - 1)
        val symbols = IntArray(count)
        for (index in 0 until count) {
            val symbol = reader.read(bits)
            corruptIf(symbol >= alphabetSize, "a symbol of the alphabet in a simple prefix code")
            for (earlier in 0 until index) {
                corruptIf(condition = symbols[earlier] == symbol, detail = "distinct symbols in a simple prefix code")
            }
            symbols[index] = symbol
        }
        if (count == 1) return PrefixDecoder.single(symbols[0])
        val isSkewed = count == FOUR_SYMBOLS && reader.readBit()
        val shape = CodeLengthCodes.simpleLengths(count = count, skewed = isSkewed)
        val lengths = IntArray(alphabetSize)
        for (index in 0 until count) lengths[symbols[index]] = shape[index]
        return PrefixDecoder.of(lengths)
    }

    private fun readComplex(alphabetSize: Int, skip: Int): PrefixDecoder {
        val codeLengthLengths = IntArray(CODE_LENGTH_CODES)
        var space = CODE_LENGTH_SPACE
        var used = 0
        var lastUsed = 0
        var index = skip
        while (index < CODE_LENGTH_CODES && space > 0) {
            val symbol = CodeLengthCodes.symbolAt(index)
            val length = readCodeLengthLength()
            codeLengthLengths[symbol] = length
            if (length != 0) {
                space -= CODE_LENGTH_SPACE shr length
                used += 1
                lastUsed = symbol
            }
            index += 1
        }
        corruptIf(used != 1 && space != 0, "a complete code of the code lengths")
        val lengthCode = when (used == 1) {
            true -> PrefixDecoder.single(lastUsed)
            false -> PrefixDecoder.of(codeLengthLengths)
        }
        return PrefixDecoder.of(readSymbolLengths(alphabetSize = alphabetSize, lengthCode = lengthCode))
    }

    private fun readCodeLengthLength(): Int {
        val peeked = reader.peek(CODE_LENGTH_PEEK_BITS)
        reader.skip(CodeLengthCodes.prefixLength(peeked))
        return CodeLengthCodes.prefixValue(peeked)
    }

    private fun readSymbolLengths(alphabetSize: Int, lengthCode: PrefixDecoder): IntArray {
        val state = SymbolLengths(alphabetSize)
        while (state.isOpen) {
            val code = lengthCode.decode(reader)
            when (code < REPEAT_PREVIOUS) {
                true -> state.single(code)
                false -> state.repeat(code = code, reader = reader)
            }
        }
        corruptIf(state.space != 0, "a complete prefix code")
        return state.lengths
    }

    private fun inverseMoveToFront(map: IntArray) {
        val order = IntArray(MOVE_TO_FRONT_SIZE) { value -> value }
        for (index in map.indices) {
            val position = map[index]
            val value = order[position]
            map[index] = value
            order.copyInto(destination = order, destinationOffset = 1, startIndex = 0, endIndex = position)
            order[0] = value
        }
    }
}

internal fun bitWidth(value: Int): Int = Int.SIZE_BITS - value.countLeadingZeroBits()
