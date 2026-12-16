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

package com.davils.kompress.core.codec

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.intArray
import io.kotest.property.checkAll
import kotlinx.io.Buffer

private const val ALPHABET: Int = 300
private const val MAXIMUM_FREQUENCY: Int = 1_000_000
private const val LONGEST: Int = 15
private const val SHORT_LIMIT: Int = 7
private const val FIBONACCI_SYMBOLS: Int = 30
private const val LONG_CODE: Int = 12
private const val SINGLE: Int = 7
private val fixedRanges: List<Pair<Int, Int>> = listOf(144 to 8, 256 to 9, 280 to 7, 288 to 8)
private val fixedSamples: List<Int> = listOf(0, 143, 144, 255, 256, 279, 280, 287)

private fun encode(lengths: IntArray, symbols: List<Int>): Buffer {
    val codes = PrefixCodes.codes(lengths)
    val buffer = Buffer()
    val writer = BitWriter(buffer)
    symbols.forEach { symbol -> writer.write(value = codes[symbol], count = lengths[symbol]) }
    writer.alignToByte()
    return buffer
}

private fun kraftSum(lengths: IntArray): Double {
    val used = lengths.filter { length -> length > 0 }
    return used.sumOf { length -> 1.0 / (1 shl length) }
}

private fun fibonacci(count: Int): IntArray {
    val pairs = generateSequence(1 to 1) { [previous, current] -> current to previous + current }
    val numbers = pairs.take(count).map { [previous, _] -> previous }
    return numbers.toList().toIntArray()
}

private fun frequencies(): Arb<IntArray> {
    val length = Arb.int(2..ALPHABET)
    return Arb.intArray(length = length, content = Arb.int(0..MAXIMUM_FREQUENCY))
}

private fun corruptionOf(block: () -> Unit): CompressionFailure = shouldThrow<CompressionException>(block).failure

class PrefixCodeTest : FunSpec({
    context("PrefixCodes.lengths") {
        test("gives every used symbol a code within the limit and fills the code") {
            checkAll(frequencies()) { frequencies ->
                frequencies[0] = 1
                frequencies[1] = 1
                val lengths = PrefixCodes.lengths(frequencies = frequencies, maximumBits = LONGEST)
                frequencies.indices.forEach { symbol ->
                    (lengths[symbol] > 0) shouldBe (frequencies[symbol] > 0)
                    lengths[symbol] shouldBeLessThanOrEqual LONGEST
                }
                kraftSum(lengths) shouldBe 1.0
            }
        }

        test("limits skewed frequencies to the longest code") {
            val lengths = PrefixCodes.lengths(frequencies = fibonacci(FIBONACCI_SYMBOLS), maximumBits = SHORT_LIMIT)
            lengths.max() shouldBe SHORT_LIMIT
            kraftSum(lengths) shouldBe 1.0
        }

        test("gives a single symbol one bit and no symbol nothing") {
            val single = PrefixCodes.lengths(frequencies = intArrayOf(0, SINGLE, 0), maximumBits = LONGEST)
            single.toList() shouldBe listOf(0, 1, 0)
            PrefixCodes.lengths(frequencies = intArrayOf(0, 0), maximumBits = LONGEST).toList() shouldBe listOf(0, 0)
        }

        test("refuses impossible arguments") {
            shouldThrow<IllegalArgumentException> { PrefixCodes.lengths(intArrayOf(1, 1), maximumBits = 0) }
            shouldThrow<IllegalArgumentException> { PrefixCodes.lengths(intArrayOf(1, -1), maximumBits = 1) }
            shouldThrow<IllegalArgumentException> { PrefixCodes.lengths(intArrayOf(1, 1, 1), maximumBits = 1) }
        }
    }

    context("PrefixDecoder") {
        test("decodes what the canonical codes encode") {
            checkAll(frequencies()) { frequencies ->
                frequencies[0] = 1
                frequencies[frequencies.lastIndex] = 1
                val lengths = PrefixCodes.lengths(frequencies = frequencies, maximumBits = LONGEST)
                val symbols = frequencies.indices.filter { symbol -> frequencies[symbol] > 0 }
                val reader = BitReader(encode(lengths = lengths, symbols = symbols))
                val decoder = PrefixDecoder.of(lengths)
                symbols.forEach { symbol -> decoder.decode(reader) shouldBe symbol }
            }
        }

        test("decodes the fixed literal code of DEFLATE") {
            val size = fixedRanges.last().first
            val lengths = IntArray(size) { symbol -> fixedRanges.first { [end, _] -> symbol < end }.second }
            val reader = BitReader(encode(lengths = lengths, symbols = fixedSamples))
            val decoder = PrefixDecoder.of(lengths)
            fixedSamples.forEach { symbol -> decoder.decode(reader) shouldBe symbol }
        }

        test("returns a single symbol without reading a bit") {
            PrefixDecoder.single(SINGLE).decode(BitReader(Buffer())) shouldBe SINGLE
            shouldThrow<IllegalArgumentException> { PrefixDecoder.single(-1) }
        }

        test("refuses an over-subscribed, an empty and a malformed code") {
            val malformed = listOf(intArrayOf(1, 1, 1), intArrayOf(0, 0), intArrayOf(LONGEST + 1, 1), intArrayOf(-1, 1))
            malformed.forEach { lengths ->
                corruptionOf { PrefixDecoder.of(lengths) } shouldBe CompressionFailure.Corrupt
            }
        }

        test("refuses an incomplete code unless allowed and then refuses its unused codes") {
            corruptionOf { PrefixDecoder.of(intArrayOf(1)) } shouldBe CompressionFailure.Corrupt
            val decoder = PrefixDecoder.of(lengths = intArrayOf(1), allowIncomplete = true)
            val zero = Buffer()
            zero.writeByte(0)
            decoder.decode(BitReader(zero)) shouldBe 0
            val one = Buffer()
            one.writeByte(1)
            corruptionOf { decoder.decode(BitReader(one)) } shouldBe CompressionFailure.Corrupt
        }

        test("refuses an unused long code of an incomplete code") {
            val decoder = PrefixDecoder.of(lengths = intArrayOf(1, LONG_CODE), allowIncomplete = true)
            val ones = Buffer()
            ones.writeShort(-1)
            corruptionOf { decoder.decode(BitReader(ones)) } shouldBe CompressionFailure.Corrupt
        }
    }
})
