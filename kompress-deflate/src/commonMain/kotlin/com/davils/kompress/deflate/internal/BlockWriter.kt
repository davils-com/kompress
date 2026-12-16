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

import com.davils.kompress.core.codec.BitWriter
import com.davils.kompress.core.codec.PrefixCodes
import com.davils.kore.core.annotation.DavilsInternal

internal class BlockWriter(private val writer: BitWriter) {
    fun write(symbols: BlockSymbols, raw: ByteArray, rawOffset: Int, final: Boolean) {
        symbols.literalFrequencies[END_OF_BLOCK] = 1
        val dynamic = DynamicEncoding.of(
            literalFrequencies = symbols.literalFrequencies,
            distanceFrequencies = symbols.distanceFrequencies,
        )
        val fixedBits = HEADER_BITS +
            dataBitsOf(
                symbols = symbols,
                literalLengths = fixedLiteralLengthLengths,
                distanceLengths = fixedDistanceLengths,
            )
        val dynamicBits = HEADER_BITS +
            dynamic.headerBits +
            dataBitsOf(
                symbols = symbols,
                literalLengths = dynamic.literalLengths,
                distanceLengths = dynamic.distanceLengths,
            )
        val storedBits = when (rawOffset >= 0) {
            true -> storedBitsOf(pendingBits = writer.pendingBits, length = symbols.rawLength)
            false -> Long.MAX_VALUE
        }
        val smallest = minOf(a = storedBits, b = fixedBits, c = dynamicBits)
        if (storedBits == smallest) {
            writeStoredBlocks(
                writer = writer,
                bytes = raw,
                offset = rawOffset,
                length = symbols.rawLength,
                final = final,
            )
            return
        }
        when (fixedBits == smallest) {
            true -> writeFixed(symbols = symbols, final = final)
            false -> writeDynamic(symbols = symbols, dynamic = dynamic, final = final)
        }
    }

    private fun writeFixed(symbols: BlockSymbols, final: Boolean) {
        writer.write(value = blockHeaderOf(type = FIXED_BLOCK, final = final), count = HEADER_BITS)
        writeData(
            symbols = symbols,
            literals = Code(lengths = fixedLiteralLengthLengths, codes = fixedLiteralLengthCodes),
            distances = Code(lengths = fixedDistanceLengths, codes = fixedDistanceCodes),
        )
    }

    private fun writeDynamic(symbols: BlockSymbols, dynamic: DynamicEncoding, final: Boolean) {
        writer.write(value = blockHeaderOf(type = DYNAMIC_BLOCK, final = final), count = HEADER_BITS)
        dynamic.writeHeader(writer)
        writeData(
            symbols = symbols,
            literals = Code(lengths = dynamic.literalLengths, codes = PrefixCodes.codes(dynamic.literalLengths)),
            distances = Code(lengths = dynamic.distanceLengths, codes = PrefixCodes.codes(dynamic.distanceLengths)),
        )
    }

    private fun writeData(symbols: BlockSymbols, literals: Code, distances: Code) {
        repeat(symbols.count) { index ->
            val value = symbols.values[index]
            val distance = symbols.distances[index]
            when (distance == 0) {
                true -> literals.write(writer = writer, symbol = value)
                false -> writeMatch(length = value, distance = distance, literals = literals, distances = distances)
            }
        }
        literals.write(writer = writer, symbol = END_OF_BLOCK)
    }

    private fun writeMatch(length: Int, distance: Int, literals: Code, distances: Code) {
        val lengthCode = lengthCodes[length]
        literals.write(writer = writer, symbol = FIRST_LENGTH_SYMBOL + lengthCode)
        writer.write(value = length - lengthBases[lengthCode], count = lengthExtraBits[lengthCode])
        val distanceCode = distanceCodeOf(distance)
        distances.write(writer = writer, symbol = distanceCode)
        writer.write(value = distance - distanceBases[distanceCode], count = distanceExtraBits[distanceCode])
    }

    private fun dataBitsOf(symbols: BlockSymbols, literalLengths: IntArray, distanceLengths: IntArray): Long {
        var bits = 0L
        symbols.literalFrequencies.forEachIndexed { symbol, frequency ->
            val extra = when (symbol > END_OF_BLOCK) {
                true -> lengthExtraBits[symbol - FIRST_LENGTH_SYMBOL]
                false -> 0
            }
            bits += frequency.toLong() * (literalLengths[symbol] + extra)
        }
        symbols.distanceFrequencies.forEachIndexed { code, frequency ->
            bits += frequency.toLong() * (distanceLengths[code] + distanceExtraBits[code])
        }
        return bits
    }

    private class Code(private val lengths: IntArray, private val codes: IntArray) {
        fun write(writer: BitWriter, symbol: Int) {
            writer.write(value = codes[symbol], count = lengths[symbol])
        }
    }
}
