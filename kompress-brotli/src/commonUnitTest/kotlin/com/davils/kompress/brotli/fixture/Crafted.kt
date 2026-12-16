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
import com.davils.kompress.brotli.internal.StaticDictionary
import com.davils.kompress.brotli.internal.Transforms
import kotlinx.io.bytestring.ByteString

private const val ONE_EXTRA_BIT: Int = 1
private const val FIRST_EXPLICIT: Int = 16
private const val DISTANCE_OFFSET: Int = 3
private const val ALL_DISTANCES: Int = 64
private const val WORD_LENGTH: Int = 6
private const val SHORT_WORD: Int = 4
private const val EMPTY_TRANSFORM: Int = 54
private const val LAST_MINUS_THREE: Int = 8
private const val COPY_TWO: Int = 2
private const val COPY_THREE: Int = 3
private const val COPY_FOUR: Int = 4
private const val POSTFIX_BITS: Int = 1
private const val DIRECT_CODES: Int = 4
private const val POSTFIX_EXPLICIT: Int = 20
private const val DIRECT_TWO: Int = 17
private const val WINDOW_16: Int = 65_520

internal object Crafted {
    const val POSTFIX_TEXT: String = "abcdefghbcdcd"

    fun literalsOnly(text: String): ByteString {
        val builder = StreamBuilder.opened(length = text.length, isLast = true)
        val codes = builder.simpleCodes(
            literals = literalsOf(text),
            commands = intArrayOf(commandOf(insert = text.length, copy = COPY_FOUR, isImplicit = true)),
            distances = intArrayOf(0),
        )
        builder.command(codes = codes, insert = text.length, copy = COPY_FOUR, isImplicit = true)
        builder.literals(codes = codes, text = text)
        return builder.build()
    }

    fun postfixDistances(): ByteString {
        val builder = StreamBuilder.opened(length = POSTFIX_TEXT.length, isLast = true)
        val first = "abcdefgh"
        val codes = builder.simpleCodes(
            literals = literalsOf(first),
            commands = intArrayOf(
                commandOf(insert = first.length, copy = COPY_THREE),
                commandOf(insert = 0, copy = COPY_TWO),
            ),
            distances = intArrayOf(POSTFIX_EXPLICIT, DIRECT_TWO),
            postfixBits = POSTFIX_BITS,
            directCodes = DIRECT_CODES,
        )
        builder.command(codes = codes, insert = first.length, copy = COPY_THREE).literals(codes = codes, text = first)
        builder.distance(codes = codes, symbol = POSTFIX_EXPLICIT, extra = 1, extraBits = ONE_EXTRA_BIT)
        builder.command(codes = codes, insert = 0, copy = COPY_TWO).distance(codes = codes, symbol = DIRECT_TWO)
        return builder.build()
    }

    fun allTransforms(): ByteString {
        val outputs = IntArray(Transforms.COUNT) { transform -> transformedLength(transform) }
        val builder = StreamBuilder.opened(length = outputs.sum(), isLast = true)
        val codes = builder.simpleCodes(
            literals = intArrayOf(0),
            commands = intArrayOf(commandOf(insert = 0, copy = WORD_LENGTH)),
            distances = IntArray(ALL_DISTANCES) { symbol -> symbol },
        )
        var position = 0
        for (transform in 0 until Transforms.COUNT) {
            val wordId = (transform shl StaticDictionary.sizeBits(WORD_LENGTH)) or transform
            builder.command(codes = codes, insert = 0, copy = WORD_LENGTH)
            explicitDistance(
                builder = builder,
                codes = codes,
                distance = minOf(a = position, b = WINDOW_16) + 1 + wordId,
            )
            position += outputs[transform]
        }
        return builder.build()
    }

    fun emptyWords(count: Int): ByteString {
        val builder = StreamBuilder.opened(length = 1, isLast = true)
        val empty = commandOf(insert = 0, copy = SHORT_WORD)
        val last = commandOf(insert = 1, copy = SHORT_WORD, isImplicit = true)
        val distance = 1 + (EMPTY_TRANSFORM shl StaticDictionary.sizeBits(SHORT_WORD))
        val codes = builder.simpleCodes(
            literals = literalsOf("z"),
            commands = intArrayOf(empty, last),
            distances = intArrayOf(explicitSymbol(distance)),
        )
        repeat(count) {
            builder.command(codes = codes, insert = 0, copy = SHORT_WORD)
            explicitDistance(builder = builder, codes = codes, distance = distance)
        }
        builder.command(codes = codes, insert = 1, copy = SHORT_WORD, isImplicit = true)
        builder.literals(codes = codes, text = "z")
        return builder.build()
    }

    fun copyAfterLiteral(length: Int, copy: Int, distance: Int): ByteString {
        val builder = StreamBuilder.opened(length = length, isLast = true)
        val codes = builder.simpleCodes(
            literals = literalsOf("a"),
            commands = intArrayOf(commandOf(insert = 1, copy = copy)),
            distances = intArrayOf(explicitSymbol(distance)),
        )
        builder.command(codes = codes, insert = 1, copy = copy).literals(codes = codes, text = "a")
        explicitDistance(builder = builder, codes = codes, distance = distance)
        return builder.build()
    }

    fun ringBelowZero(): ByteString {
        val builder = StreamBuilder.opened(length = 1 + 2 * COPY_TWO, isLast = true)
        val codes = builder.simpleCodes(
            literals = literalsOf("a"),
            commands = intArrayOf(commandOf(insert = 1, copy = COPY_TWO), commandOf(insert = 0, copy = COPY_TWO)),
            distances = intArrayOf(FIRST_EXPLICIT, LAST_MINUS_THREE),
        )
        builder.command(codes = codes, insert = 1, copy = COPY_TWO).literals(codes = codes, text = "a")
        builder.distance(codes = codes, symbol = FIRST_EXPLICIT, extraBits = ONE_EXTRA_BIT)
        builder.command(codes = codes, insert = 0, copy = COPY_TWO).distance(codes = codes, symbol = LAST_MINUS_THREE)
        return builder.build()
    }

    fun transformedLength(transform: Int): Int {
        val target = ByteArray(Transforms.MAXIMUM_LENGTH)
        val word = StaticDictionary.offset(WORD_LENGTH) + transform * WORD_LENGTH
        return Transforms.apply(id = transform, word = word, length = WORD_LENGTH, target = target)
    }

    fun explicitSymbol(distance: Int): Int {
        val shifted = distance + DISTANCE_OFFSET
        val extraBits = log2(shifted) - 1
        return FIRST_EXPLICIT + 2 * (extraBits - 1) + ((shifted ushr extraBits) and 1)
    }

    private fun explicitDistance(builder: StreamBuilder, codes: StreamBuilder.Codes, distance: Int) {
        val shifted = distance + DISTANCE_OFFSET
        val extraBits = log2(shifted) - 1
        val prefix = (shifted ushr extraBits) and 1
        builder.distance(
            codes = codes,
            symbol = explicitSymbol(distance),
            extra = shifted - (2 + prefix shl extraBits),
            extraBits = extraBits,
        )
    }

    private fun log2(value: Int): Int = Int.SIZE_BITS - 1 - value.countLeadingZeroBits()
}
