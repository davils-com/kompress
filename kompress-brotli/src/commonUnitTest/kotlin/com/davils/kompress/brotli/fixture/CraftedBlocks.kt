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

package com.davils.kompress.brotli.fixture

import com.davils.kompress.brotli.fixture.StreamBuilder.Companion.commandOf
import com.davils.kompress.brotli.fixture.StreamBuilder.Companion.literalsOf
import com.davils.kompress.brotli.internal.EncoderCode
import com.davils.kompress.brotli.internal.LengthCodes
import com.davils.kompress.brotli.internal.StaticDictionary
import com.davils.kompress.brotli.internal.Transforms
import kotlinx.io.bytestring.ByteString

private const val TYPES: Int = 2
private const val TYPE_SYMBOLS: Int = 4
private const val PREVIOUS_TYPE: Int = 0
private const val NEXT_TYPE: Int = 1
private const val SECOND_TYPE: Int = 3
private const val BLOCK_COUNT_SYMBOLS: Int = 26
private const val COUNT_EXTRA_BITS: Int = 2
private const val UTF8_MODE: Int = 2
private const val SIGNED_MODE: Int = 3
private const val MODE_BITS: Int = 2
private const val POSTFIX_AND_DIRECT_BITS: Int = 6
private const val RLE_FIELD_BITS: Int = 4
private const val RLE_SIX: Int = 6
private const val RUN_OF_63: Int = 5
private const val RUN_OF_63_EXTRA: Int = 31
private const val LITERAL_SYMBOLS: Int = 256
private const val DISTANCE_SYMBOLS: Int = 64
private const val DISTANCE_CONTEXTS: Int = 4
private const val DISTANCE_ONE_OR_TWO: Int = 16
private const val DISTANCE_THREE_OR_FOUR: Int = 17
private const val COPY_TWO: Int = 2
private const val COPY_THREE: Int = 3
private const val FIRST_EXPLICIT: Int = 16
private const val DISTANCE_OFFSET: Int = 3
private const val WINDOW_16: Int = 65_520
private const val STORED_COPY: Int = 4

internal object CraftedBlocks {
    const val SWITCHES_TEXT: String = "ababxabxbaaa"

    fun switches(): ByteString {
        val builder = StreamBuilder.opened(length = SWITCHES_TEXT.length, isLast = true)
        val literalTypes = typesWithCount(builder = builder, firstCount = 2)
        val commandTypes = typesWithCount(builder = builder, firstCount = 1)
        val distanceTypes = typesWithCount(builder = builder, firstCount = 1)
        builder.bits(value = 0, count = POSTFIX_AND_DIRECT_BITS)
        builder.bits(value = UTF8_MODE, count = MODE_BITS).bits(value = SIGNED_MODE, count = MODE_BITS)
        builder.count(TYPES)
        builder.bits(value = 1, count = 1)
        builder.bits(value = RLE_SIX - 1, count = RLE_FIELD_BITS)
        val literalMap = builder.code(
            symbols = intArrayOf(RUN_OF_63, RLE_SIX, RLE_SIX + 1),
            alphabetSize = TYPES + RLE_SIX,
        )
        builder.symbol(code = literalMap, symbol = RLE_SIX).bits(value = 0, count = RLE_SIX)
        builder.symbol(code = literalMap, symbol = RLE_SIX + 1)
        builder.symbol(code = literalMap, symbol = RUN_OF_63).bits(value = RUN_OF_63_EXTRA, count = RUN_OF_63)
        builder.bits(value = 1, count = 1)
        builder.count(TYPES).bits(value = 0, count = 1)
        val distanceMap = builder.code(symbols = intArrayOf(0, 1), alphabetSize = TYPES)
        repeat(DISTANCE_CONTEXTS) { builder.symbol(code = distanceMap, symbol = 0) }
        repeat(DISTANCE_CONTEXTS) { builder.symbol(code = distanceMap, symbol = 1) }
        builder.bits(value = 0, count = 1)
        val literals = listOf(
            builder.code(symbols = literalsOf("ab"), alphabetSize = LITERAL_SYMBOLS),
            builder.code(symbols = literalsOf("x"), alphabetSize = LITERAL_SYMBOLS),
        )
        val commands = listOf(
            builder.code(
                symbols = intArrayOf(commandOf(insert = 2, copy = COPY_TWO)),
                alphabetSize = LengthCodes.COMMAND_SYMBOLS,
            ),
            builder.code(
                symbols = intArrayOf(commandOf(insert = 1, copy = COPY_THREE)),
                alphabetSize = LengthCodes.COMMAND_SYMBOLS,
            ),
        )
        val distances = listOf(
            builder.code(symbols = intArrayOf(DISTANCE_ONE_OR_TWO), alphabetSize = DISTANCE_SYMBOLS),
            builder.code(symbols = intArrayOf(DISTANCE_THREE_OR_FOUR), alphabetSize = DISTANCE_SYMBOLS),
        )
        builder.symbol(code = commands[0], symbol = commandOf(insert = 2, copy = COPY_TWO))
        builder.symbol(code = literals[0], symbol = 'a'.code).symbol(code = literals[0], symbol = 'b'.code)
        builder.symbol(code = distances[0], symbol = DISTANCE_ONE_OR_TWO).bits(value = 1, count = 1)
        switch(builder = builder, types = commandTypes, symbol = NEXT_TYPE, count = 0)
        builder.symbol(code = commands[1], symbol = commandOf(insert = 1, copy = COPY_THREE))
        switch(builder = builder, types = literalTypes, symbol = SECOND_TYPE, count = 0)
        builder.symbol(code = literals[1], symbol = 'x'.code)
        switch(builder = builder, types = distanceTypes, symbol = NEXT_TYPE, count = 0)
        builder.symbol(code = distances[1], symbol = DISTANCE_THREE_OR_FOUR).bits(value = 0, count = 1)
        switch(builder = builder, types = commandTypes, symbol = PREVIOUS_TYPE, count = 0)
        builder.symbol(code = commands[0], symbol = commandOf(insert = 2, copy = COPY_TWO))
        switch(builder = builder, types = literalTypes, symbol = PREVIOUS_TYPE, count = 1)
        builder.symbol(code = literals[0], symbol = 'b'.code).symbol(code = literals[0], symbol = 'a'.code)
        switch(builder = builder, types = distanceTypes, symbol = NEXT_TYPE, count = 0)
        builder.symbol(code = distances[0], symbol = DISTANCE_ONE_OR_TWO).bits(value = 0, count = 1)
        return builder.build()
    }

    fun uniformLiterals(): ByteString {
        val all = IntArray(LITERAL_SYMBOLS) { symbol -> symbol }
        val builder = StreamBuilder.opened(length = LITERAL_SYMBOLS, isLast = false)
        val codes = builder.simpleCodes(
            literals = all,
            commands = intArrayOf(commandOf(insert = LITERAL_SYMBOLS, copy = STORED_COPY)),
            distances = intArrayOf(0),
        )
        builder.command(codes = codes, insert = LITERAL_SYMBOLS, copy = STORED_COPY)
        for (symbol in all) builder.symbol(code = codes.literal, symbol = symbol)
        builder.lastEmpty()
        return builder.build()
    }

    fun words(entries: List<IntArray>): ByteString {
        val target = ByteArray(Transforms.MAXIMUM_LENGTH)
        val outputs = entries.map { (length, index, transform) ->
            Transforms.apply(
                id = transform,
                word = wordOffset(length = length, index = index),
                length = length,
                target = target,
            )
        }
        val builder = StreamBuilder.opened(length = outputs.sum(), isLast = true)
        val codes = builder.simpleCodes(
            literals = intArrayOf(0),
            commands = commandsOf(entries),
            distances = IntArray(DISTANCE_SYMBOLS) { symbol -> symbol },
        )
        var position = 0
        for ((entry, output) in entries.zip(outputs)) {
            val (length, index, transform) = entry
            val wordId = (transform shl StaticDictionary.sizeBits(length)) or index
            builder.command(codes = codes, insert = 0, copy = length)
            val distance = minOf(a = position, b = WINDOW_16) + 1 + wordId
            val shifted = distance + DISTANCE_OFFSET
            val extraBits = Int.SIZE_BITS - 2 - shifted.countLeadingZeroBits()
            val prefix = (shifted ushr extraBits) and 1
            builder.distance(
                codes = codes,
                symbol = FIRST_EXPLICIT + 2 * (extraBits - 1) + prefix,
                extra = shifted - (2 + prefix shl extraBits),
                extraBits = extraBits,
            )
            position += output
        }
        return builder.build()
    }

    private fun commandsOf(entries: List<IntArray>): IntArray {
        val symbols = entries.map { (length) -> commandOf(insert = 0, copy = length) }
        return symbols.distinct().toIntArray()
    }

    private fun wordOffset(length: Int, index: Int): Int = StaticDictionary.offset(length) + index * length

    private fun typesWithCount(builder: StreamBuilder, firstCount: Int): Types {
        builder.count(TYPES)
        val type = builder.code(
            symbols = intArrayOf(PREVIOUS_TYPE, NEXT_TYPE, SECOND_TYPE),
            alphabetSize = TYPE_SYMBOLS,
        )
        val count = builder.code(symbols = intArrayOf(0), alphabetSize = BLOCK_COUNT_SYMBOLS)
        builder.bits(value = firstCount - 1, count = COUNT_EXTRA_BITS)
        return Types(type = type, count = count)
    }

    private fun switch(builder: StreamBuilder, types: Types, symbol: Int, count: Int) {
        builder.symbol(code = types.type, symbol = symbol).symbol(code = types.count, symbol = 0)
        builder.bits(value = count, count = COUNT_EXTRA_BITS)
    }

    private class Types(val type: EncoderCode, val count: EncoderCode)
}
