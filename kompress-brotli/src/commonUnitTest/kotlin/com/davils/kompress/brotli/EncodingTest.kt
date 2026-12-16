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

package com.davils.kompress.brotli

import com.davils.kompress.brotli.fixture.binary
import com.davils.kompress.brotli.fixture.decoded
import com.davils.kompress.brotli.fixture.noise
import com.davils.kompress.brotli.fixture.text
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray
import kotlinx.io.readByteString

private const val ITERATIONS: Int = 25
private const val MAXIMUM_SIZE: Int = 3_000
private const val SMALL_WINDOW: Int = 10
private const val LARGE_INPUT: Int = 300_000
private const val SLIDING_QUALITY: Int = 1
private const val LAZY_QUALITY: Int = 7
private const val CHUNK: Int = 777
private const val EMPTY_STREAM_SIZE: Int = 2
private const val NOISE_OVERHEAD: Int = 20
private const val STORED_SIZE: Int = 70_000
private const val LONG_RUN: Int = 5_000
private val PHRASE: ByteArray = "The information of the compression. Information".encodeToByteArray()
private val WINDOWS: List<Int> = listOf(10, 12, 16, 17, 18, 22, 24)
private val ALPHABET: List<Byte> = listOf(0, 1, 2, 'a'.code.toByte(), 'b'.code.toByte(), ' '.code.toByte(), -1)

class EncodingTest : FunSpec({
    context("every quality round-trips text, binary data and noise") {
        withData(BrotliOptions.MINIMUM_QUALITY..BrotliOptions.MAXIMUM_QUALITY) { quality ->
            val format = Brotli(BrotliOptions(quality = quality))
            val inputs = listOf(
                text(),
                binary(),
                noise(),
                ByteArray(0),
                byteArrayOf(1),
                ByteArray(MAXIMUM_SIZE),
                PHRASE,
            )
            for (input in inputs) {
                decoded(format.compress(ByteString(input))) shouldBe input
            }
        }
    }

    test("random input round-trips at every quality and window") {
        val sizes = Arb.int(0..MAXIMUM_SIZE)
        val qualities = Arb.int(BrotliOptions.MINIMUM_QUALITY..BrotliOptions.MAXIMUM_QUALITY)
        val bytes = Arb.byteArray(length = sizes, content = Arb.byte())
        val windows = Arb.element(WINDOWS)
        checkAll(iterations = ITERATIONS, genA = bytes, genB = qualities, genC = windows) { input, quality, bits ->
            val format = Brotli(BrotliOptions(quality = quality, windowBits = bits))
            decoded(format.compress(ByteString(input))) shouldBe input
        }
    }

    test("repetitive input round-trips at every quality and window") {
        val inputs = Arb.list(Arb.element(ALPHABET), 0..MAXIMUM_SIZE)
        val qualities = Arb.int(BrotliOptions.MINIMUM_QUALITY..BrotliOptions.MAXIMUM_QUALITY)
        val windows = Arb.element(WINDOWS)
        checkAll(iterations = ITERATIONS, genA = inputs, genB = qualities, genC = windows) { list, quality, bits ->
            val input = list.toByteArray()
            val format = Brotli(BrotliOptions(quality = quality, windowBits = bits))
            decoded(format.compress(ByteString(input))) shouldBe input
        }
    }

    test("input longer than the window and several blocks slides the history") {
        val sample = text()
        val input = ByteArray(LARGE_INPUT) { index -> sample[index % sample.size] }
        for (quality in listOf(SLIDING_QUALITY, LAZY_QUALITY)) {
            val format = Brotli(BrotliOptions(quality = quality, windowBits = SMALL_WINDOW))
            val compressed = format.compress(ByteString(input))
            val generous = DecompressionLimits(maximumRatio = DecompressionLimits.HARD_MAXIMUM_RATIO)
            decoded(stream = compressed, limits = generous) shouldBe input
        }
    }

    test("the deepest qualities handle literal runs and copies longer than their cost tables") {
        val input = ByteArray(LONG_RUN) + noise(LONG_RUN) + ByteArray(LONG_RUN)
        for (quality in listOf(BrotliOptions.MAXIMUM_QUALITY - 1, BrotliOptions.MAXIMUM_QUALITY)) {
            decoded(Brotli(BrotliOptions(quality = quality)).compress(ByteString(input))) shouldBe input
        }
    }

    test("text compresses and noise grows by only a few bytes") {
        Brotli().compress(ByteString(text())).size shouldBeLessThan text().size / 2
        Brotli().compress(ByteString(noise())).size shouldBeLessThan noise().size + NOISE_OVERHEAD
    }

    test("incompressible input longer than a block is stored in several meta-blocks") {
        val sample = noise(STORED_SIZE)
        for (quality in listOf(BrotliOptions.MINIMUM_QUALITY, LAZY_QUALITY)) {
            val format = Brotli(BrotliOptions(quality = quality))
            decoded(format.compress(ByteString(sample))) shouldBe sample
        }
    }

    test("a write of more bytes than the source holds is refused") {
        val sink = Brotli().compressing(Buffer())
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), 1L) }
    }

    test("the empty input becomes the window and the empty last meta-block") {
        Brotli().compress(ByteString()).size shouldBe 1
        Brotli(BrotliOptions(windowBits = SMALL_WINDOW)).compress(ByteString()).size shouldBe EMPTY_STREAM_SIZE
    }

    test("writes in pieces give the same stream as one write") {
        val input = text()
        val whole = Brotli().compress(ByteString(input))
        val output = Buffer()
        val sink = Brotli().compressing(output)
        for (offset in input.indices step CHUNK) {
            val piece = Buffer()
            piece.write(input, startIndex = offset, endIndex = minOf(a = offset + CHUNK, b = input.size))
            sink.write(piece, piece.size)
        }
        sink.close()
        output.readByteString() shouldBe whole
    }

    test("a flush makes everything written so far decodable") {
        val output = Buffer()
        val sink = Brotli().compressing(output)
        val first = text()
        val piece = Buffer()
        piece.write(first)
        sink.write(piece, piece.size)
        sink.flush()
        sink.flush()
        val flushed = output.copy()
        val raw = Brotli().decompressing(flushed)
        val source = raw.buffered()
        source.readByteArray(first.size) shouldBe first
        val second = binary()
        piece.write(second)
        sink.write(piece, piece.size)
        sink.close()
        sink.close()
        decoded(output.readByteString()) shouldBe first + second
    }

    test("a flush before any input aligns the header") {
        val output = Buffer()
        val sink = Brotli().compressing(output)
        sink.flush()
        sink.close()
        decoded(output.readByteString()).size shouldBe 0
    }

    test("a closed sink refuses further writes and flushes") {
        val sink = Brotli().compressing(Buffer())
        sink.close()
        shouldThrow<IllegalStateException> { sink.write(Buffer(), 0L) }
        shouldThrow<IllegalStateException> { sink.flush() }
    }
})
