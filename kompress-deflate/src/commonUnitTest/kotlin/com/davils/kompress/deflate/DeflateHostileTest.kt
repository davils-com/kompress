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

package com.davils.kompress.deflate

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.fixture.RAW_FAR
import com.davils.kompress.deflate.fixture.RAW_FIXED
import com.davils.kompress.deflate.fixture.RAW_LEVEL_9
import com.davils.kompress.deflate.fixture.RAW_SINGLE_DISTANCE
import com.davils.kompress.deflate.fixture.RAW_STORED
import com.davils.kompress.deflate.fixture.base64
import com.davils.kompress.deflate.fixture.bits
import com.davils.kompress.deflate.fixture.blockHeader
import com.davils.kompress.deflate.fixture.codeLengthLengths
import com.davils.kompress.deflate.fixture.dynamicCounts
import com.davils.kompress.deflate.fixture.dynamicHeader
import com.davils.kompress.deflate.fixture.fixedDistance
import com.davils.kompress.deflate.fixture.fixedHeader
import com.davils.kompress.deflate.fixture.fixedLiteral
import com.davils.kompress.deflate.fixture.hex
import com.davils.kompress.deflate.fixture.lengthsOf
import com.davils.kompress.deflate.fixture.refusal
import com.davils.kompress.deflate.fixture.symbol
import com.davils.kompress.deflate.fixture.text
import com.davils.kompress.deflate.internal.CODE_LENGTH_SYMBOLS
import com.davils.kompress.deflate.internal.END_OF_BLOCK
import com.davils.kompress.deflate.internal.FIRST_LENGTH_SYMBOL
import com.davils.kompress.deflate.internal.REPEAT_LONG_ZEROS
import com.davils.kompress.deflate.internal.REPEAT_PREVIOUS
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write

private const val RESERVED_TYPE: Int = 3
private const val TOO_MANY_LITERALS: Int = 287
private const val TOO_MANY_DISTANCES: Int = 31
private const val LITERALS: Int = 257
private const val SHORTEST_CODE_LENGTHS: Int = 4
private const val CODE_LENGTH_BITS: Int = 3
private const val LONG_ZEROS_EXTRA_BITS: Int = 7
private const val MOST_LONG_ZEROS: Int = 127
private const val LENGTH_286: Int = 286
private const val LENGTH_287: Int = 287
private const val DISTANCE_30: Int = 30
private const val DISTANCE_31: Int = 31
private const val LETTER: Int = 'a'.code
private const val OTHER_LETTER: Int = 'b'.code
private const val DISTANCE_TWO_CODE: Int = 1
private const val SMALL_LIMIT: Long = 1_024L
private const val ZERO_BYTES: Int = 2 * 1_024 * 1_024
private const val TIGHT_RATIO: Int = 10

class DeflateHostileTest : FunSpec({
    val deflate = Deflate()

    test("the reserved block type is refused") {
        refusal(deflate, bits { blockHeader(final = true, type = RESERVED_TYPE) }) shouldBe CompressionFailure.Corrupt
    }

    test("a stored length that its complement does not confirm is refused") {
        refusal(deflate, hex("01 0100 0000 61")) shouldBe CompressionFailure.Corrupt
    }

    test("more than 286 literal and length codes or 30 distance codes are refused") {
        val literals = bits {
            dynamicCounts(
                final = true,
                literals = TOO_MANY_LITERALS,
                distances = 1,
                codeLengths = CODE_LENGTH_SYMBOLS,
            )
        }
        val distances = bits {
            dynamicCounts(
                final = true,
                literals = LITERALS,
                distances = TOO_MANY_DISTANCES,
                codeLengths = CODE_LENGTH_SYMBOLS,
            )
        }
        refusal(deflate, literals) shouldBe CompressionFailure.Corrupt
        refusal(deflate, distances) shouldBe CompressionFailure.Corrupt
    }

    test("an incomplete or over-subscribed code length code is refused") {
        val incomplete = bits {
            dynamicCounts(final = true, literals = LITERALS, distances = 1, codeLengths = SHORTEST_CODE_LENGTHS)
            write(value = 1, count = CODE_LENGTH_BITS)
            repeat(SHORTEST_CODE_LENGTHS - 1) { write(value = 0, count = CODE_LENGTH_BITS) }
        }
        val oversubscribed = bits {
            dynamicCounts(final = true, literals = LITERALS, distances = 1, codeLengths = SHORTEST_CODE_LENGTHS)
            repeat(SHORTEST_CODE_LENGTHS) { write(value = 1, count = CODE_LENGTH_BITS) }
        }
        refusal(deflate, incomplete) shouldBe CompressionFailure.Corrupt
        refusal(deflate, oversubscribed) shouldBe CompressionFailure.Corrupt
    }

    test("a repeat without a previous length or beyond the counts is refused") {
        val repeatLengths = lengthsOf(CODE_LENGTH_SYMBOLS, 0 to 1, REPEAT_PREVIOUS to 1)
        val withoutPrevious = bits {
            dynamicCounts(final = true, literals = LITERALS, distances = 1, codeLengths = CODE_LENGTH_SYMBOLS)
            codeLengthLengths(repeatLengths)
            symbol(lengths = repeatLengths, symbol = REPEAT_PREVIOUS)
            write(value = 0, count = 2)
        }
        val zerosLengths = lengthsOf(CODE_LENGTH_SYMBOLS, 0 to 1, REPEAT_LONG_ZEROS to 1)
        val overflowing = bits {
            dynamicCounts(final = true, literals = LITERALS, distances = 1, codeLengths = CODE_LENGTH_SYMBOLS)
            codeLengthLengths(zerosLengths)
            repeat(2) {
                symbol(lengths = zerosLengths, symbol = REPEAT_LONG_ZEROS)
                write(value = MOST_LONG_ZEROS, count = LONG_ZEROS_EXTRA_BITS)
            }
        }
        refusal(deflate, withoutPrevious) shouldBe CompressionFailure.Corrupt
        refusal(deflate, overflowing) shouldBe CompressionFailure.Corrupt
    }

    test("a block without a code for its end is refused") {
        val literals = lengthsOf(LITERALS, 0 to 1, 1 to 1)
        val stream = bits { dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(1)) }
        refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
    }

    test("an incomplete literal and length code is refused") {
        val literals = lengthsOf(LITERALS, END_OF_BLOCK to 1)
        val stream = bits { dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(1, 1)) }
        refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
    }

    test("an incomplete distance code is refused unless it is a single code of one bit") {
        val literals = lengthsOf(LITERALS, LETTER to 1, END_OF_BLOCK to 1)
        val twoBits = bits { dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(2)) }
        val partial = bits {
            dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(1, 2))
        }
        refusal(deflate, twoBits) shouldBe CompressionFailure.Corrupt
        refusal(deflate, partial) shouldBe CompressionFailure.Corrupt
    }

    test("a match in a block without distance codes is refused") {
        val literals = lengthsOf(FIRST_LENGTH_SYMBOL + 1, LETTER to 1, END_OF_BLOCK to 2, FIRST_LENGTH_SYMBOL to 2)
        val stream = bits {
            dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(0))
            symbol(lengths = literals, symbol = LETTER)
            symbol(lengths = literals, symbol = FIRST_LENGTH_SYMBOL)
        }
        refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
    }

    test("an unused code of a single distance code is refused") {
        val literals = lengthsOf(FIRST_LENGTH_SYMBOL + 1, LETTER to 1, END_OF_BLOCK to 2, FIRST_LENGTH_SYMBOL to 2)
        val stream = bits {
            dynamicHeader(final = true, literalLengths = literals, distanceLengths = intArrayOf(1))
            symbol(lengths = literals, symbol = LETTER)
            symbol(lengths = literals, symbol = FIRST_LENGTH_SYMBOL)
            write(value = 1, count = 1)
        }
        refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
    }

    test("the length codes 286 and 287 and the distance codes 30 and 31 are refused") {
        for (code in listOf(LENGTH_286, LENGTH_287)) {
            val stream = bits {
                fixedHeader(final = true)
                fixedLiteral(LETTER)
                fixedLiteral(code)
                fixedDistance(0)
            }
            refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
        }
        for (code in listOf(DISTANCE_30, DISTANCE_31)) {
            val stream = bits {
                fixedHeader(final = true)
                fixedLiteral(LETTER)
                fixedLiteral(FIRST_LENGTH_SYMBOL)
                fixedDistance(code)
            }
            refusal(deflate, stream) shouldBe CompressionFailure.Corrupt
        }
    }

    test("a distance before the start of the output is refused, also across blocks") {
        val tooFar = bits {
            fixedHeader(final = true)
            fixedLiteral(LETTER)
            fixedLiteral(FIRST_LENGTH_SYMBOL)
            fixedDistance(DISTANCE_TWO_CODE)
        }
        val reaching = bits {
            fixedHeader(final = false)
            fixedLiteral(LETTER)
            fixedLiteral(OTHER_LETTER)
            fixedLiteral(END_OF_BLOCK)
            fixedHeader(final = true)
            fixedLiteral(FIRST_LENGTH_SYMBOL)
            fixedDistance(DISTANCE_TWO_CODE)
            fixedLiteral(END_OF_BLOCK)
        }
        refusal(deflate, tooFar) shouldBe CompressionFailure.Corrupt
        deflate.decompress(reaching) shouldBe ByteString("ababa".encodeToByteArray())
    }

    test("every proper prefix of a stream is refused as truncated") {
        val vectors = listOf(RAW_LEVEL_9, RAW_FIXED, RAW_STORED, RAW_FAR, RAW_SINGLE_DISTANCE)
        for (vector in vectors) {
            val stream = base64(vector)
            for (end in 0 until stream.size) {
                refusal(deflate, stream.substring(startIndex = 0, endIndex = end)) shouldBe CompressionFailure.Truncated
            }
        }
    }

    test("a stream without a final block is refused as truncated") {
        refusal(deflate, hex("000000ffff")) shouldBe CompressionFailure.Truncated
    }

    test("bytes after the final block are refused") {
        refusal(deflate, hex("0300 00")) shouldBe CompressionFailure.TrailingData
        val stream = base64(RAW_LEVEL_9)
        refusal(deflate, ByteString(stream.toByteArray() + byteArrayOf(0))) shouldBe CompressionFailure.TrailingData
    }

    test("the output limit holds at the limit and refuses one byte more") {
        val stream = base64(RAW_LEVEL_9)
        Deflate(limits = DecompressionLimits(maximumOutputBytes = text.size.toLong())).decompress(stream) shouldBe text
        val below = Deflate(limits = DecompressionLimits(maximumOutputBytes = text.size.toLong() - 1L))
        refusal(below, stream) shouldBe CompressionFailure.LimitExceeded
    }

    test("a bomb is refused at the output limit and at the ratio") {
        val bomb = Deflate(options = DeflateOptions(DeflateOptions.MAXIMUM_LEVEL)).compress(
            ByteString(ByteArray(ZERO_BYTES)),
        )
        refusal(Deflate(limits = DecompressionLimits(maximumOutputBytes = SMALL_LIMIT)), bomb) shouldBe
            CompressionFailure.LimitExceeded
        refusal(Deflate(limits = DecompressionLimits(maximumRatio = TIGHT_RATIO)), bomb) shouldBe
            CompressionFailure.LimitExceeded
        deflate.decompress(bomb).size shouldBe ZERO_BYTES
    }

    test("the ratio is checked only past its grace") {
        val grace = DecompressionLimits.RATIO_GRACE_BYTES.toInt()
        val strict = Deflate(limits = DecompressionLimits(maximumRatio = 1))
        val atGrace = deflate.compress(ByteString(ByteArray(grace)))
        val pastGrace = deflate.compress(ByteString(ByteArray(grace + 1)))
        strict.decompress(atGrace).size shouldBe grace
        refusal(strict, pastGrace) shouldBe CompressionFailure.LimitExceeded
    }

    test("a source that refused its stream refuses every later read and names no data") {
        val compressed = Buffer()
        compressed.write(hex("0300 00"))
        val source = deflate.decompressing(compressed)
        val first = shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) }
        val second = shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) }
        second shouldBe first
        first.message.orEmpty() shouldNotContain "line"
        source.close()
        shouldThrow<IllegalStateException> { source.readAtMostTo(Buffer(), 1L) }
    }

    test("a source refuses a negative byte count") {
        val source = deflate.decompressing(Buffer())
        shouldThrow<IllegalArgumentException> { source.readAtMostTo(Buffer(), -1L) }
    }

    test("the decoder refuses a range outside its target") {
        val decoder = DeflateDecoder(reader = BitReader(Buffer()), guard = OutputGuard(DecompressionLimits.Default))
        shouldThrow<IndexOutOfBoundsException> { decoder.read(target = ByteArray(1), offset = -1, length = 1) }
        shouldThrow<IndexOutOfBoundsException> { decoder.read(target = ByteArray(1), offset = 0, length = -1) }
        shouldThrow<IndexOutOfBoundsException> { decoder.read(target = ByteArray(1), offset = 1, length = 1) }
    }

    test("a reset decoder starts a new stream whose distances cannot reach the previous one") {
        val first = bits {
            fixedHeader(final = true)
            fixedLiteral(LETTER)
            fixedLiteral(OTHER_LETTER)
            fixedLiteral(END_OF_BLOCK)
        }
        val second = bits {
            fixedHeader(final = true)
            fixedLiteral(FIRST_LENGTH_SYMBOL)
            fixedDistance(DISTANCE_TWO_CODE)
            fixedLiteral(END_OF_BLOCK)
        }
        val input = Buffer()
        input.write(first)
        input.write(second)
        val decoder = DeflateDecoder(reader = BitReader(input), guard = OutputGuard(DecompressionLimits.Default))
        val target = ByteArray(text.size)
        decoder.read(target = target, offset = 0, length = target.size) shouldBe 2
        decoder.isFinished shouldBe true
        decoder.read(target = target, offset = 0, length = target.size) shouldBe 0
        decoder.reset()
        decoder.isFinished shouldBe false
        val failure = shouldThrow<CompressionException> {
            decoder.read(
                target = target,
                offset = 0,
                length = target.size,
            )
        }
        failure.failure shouldBe CompressionFailure.Corrupt
    }
})
