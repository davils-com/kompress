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
import com.davils.kompress.deflate.fixture.bits
import com.davils.kompress.deflate.fixture.hexOf
import com.davils.kompress.deflate.fixture.prose
import com.davils.kompress.deflate.fixture.pseudoRandom
import com.davils.kompress.deflate.fixture.text
import com.davils.kompress.deflate.internal.writeStoredBlocks
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray
import kotlinx.io.readByteString
import kotlinx.io.write

private const val LARGE: Int = 200_000
private const val SEED: Int = 3
private const val CHUNK_STEP: Int = 997
private const val PROPERTY_ITERATIONS: Int = 40
private const val LONGEST_RANDOM: Int = 3_000
private const val LONGEST_WORDS: Int = 2_000
private const val STORED_BLOCK_BYTES: Int = 65_535
private const val SYMBOLS_PER_BLOCK: Int = 16_384
private const val STORED_HEADER_BYTES: Int = 5
private const val SYNC_MARKER: String = "0000ffff"
private const val ALPHABET: String = "ab"

private fun compressInChunks(deflate: Deflate, input: ByteArray, chunk: (Int) -> Int): ByteString {
    val output = Buffer()
    val sink = deflate.compressing(output)
    var offset = 0
    var index = 0
    while (offset < input.size) {
        val size = minOf(a = chunk(index), b = input.size - offset)
        sink.write(Buffer().apply { write(input, startIndex = offset, endIndex = offset + size) }, size.toLong())
        offset += size
        index += 1
    }
    sink.close()
    return output.readByteString()
}

private fun RawSink.writeBytes(bytes: ByteArray) {
    val buffer = Buffer()
    buffer.write(bytes)
    write(buffer, buffer.size)
}

class DeflateEncodingTest : FunSpec({
    test("the output does not depend on how the input is split into writes") {
        for (level in DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) {
            val deflate = Deflate(options = DeflateOptions(level))
            val input = prose(size = LARGE, seed = SEED) + pseudoRandom(size = LARGE, seed = SEED)
            val whole = deflate.compress(ByteString(input))
            compressInChunks(deflate = deflate, input = input) { index -> 1 + index * CHUNK_STEP % LARGE } shouldBe
                whole
            compressInChunks(deflate = deflate, input = text.toByteArray()) { 1 } shouldBe deflate.compress(text)
        }
    }

    test("a flush makes everything written so far decodable") {
        for (level in DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) {
            val output = Buffer()
            val sink = Deflate(options = DeflateOptions(level)).compressing(output)
            sink.writeBytes(text.toByteArray())
            sink.flush()
            val flushed = output.readByteString()
            hexOf(flushed) shouldEndWith SYNC_MARKER
            sink.flush()
            output.size shouldBe 0L
            val decoder = DeflateDecoder(
                reader = BitReader(Buffer().apply { write(flushed) }),
                guard = OutputGuard(DecompressionLimits.Default),
            )
            val target = ByteArray(text.size)
            decoder.read(target = target, offset = 0, length = target.size) shouldBe text.size
            ByteString(target) shouldBe text
            sink.writeBytes(text.toByteArray())
            sink.close()
            Deflate().decompress(ByteString(flushed.toByteArray() + output.readByteArray())) shouldBe
                ByteString(text.toByteArray() + text.toByteArray())
        }
    }

    test("a flush before any input writes nothing") {
        val output = Buffer()
        val sink = Deflate().compressing(output)
        sink.flush()
        output.size shouldBe 0L
        sink.close()
        hexOf(output.readByteString()) shouldBe "0300"
    }

    test("random bytes are stored at every level") {
        val input = ByteString(pseudoRandom(size = LARGE, seed = SEED))
        val bound = input.size + (input.size / SYMBOLS_PER_BLOCK + 1) * STORED_HEADER_BYTES
        for (level in 1..DeflateOptions.MAXIMUM_LEVEL) {
            val compressed = Deflate(options = DeflateOptions(level)).compress(input)
            (compressed.size <= bound) shouldBe true
        }
    }

    test("stored blocks hold at most 65,535 bytes") {
        val stored = Deflate(options = DeflateOptions(DeflateOptions.MINIMUM_LEVEL))
        stored.compress(ByteString(ByteArray(STORED_BLOCK_BYTES))).size shouldBe
            STORED_BLOCK_BYTES + STORED_HEADER_BYTES
        stored.compress(ByteString(ByteArray(STORED_BLOCK_BYTES + 1))).size shouldBe
            STORED_BLOCK_BYTES + 1 + 2 * STORED_HEADER_BYTES
        hexOf(stored.compress(ByteString())) shouldBe "010000ffff"
    }

    test("stored blocks longer than 65,535 bytes are split") {
        val input = pseudoRandom(size = STORED_BLOCK_BYTES + 1, seed = SEED)
        val stream = bits {
            writeStoredBlocks(writer = this, bytes = input, offset = 0, length = input.size, final = true)
        }
        stream.size shouldBe input.size + 2 * STORED_HEADER_BYTES
        Deflate().decompress(stream) shouldBe ByteString(input)
    }

    test("random bytes survive a round trip at every level") {
        checkAll(
            PROPERTY_ITERATIONS,
            Arb.byteArray(Arb.int(0..LONGEST_RANDOM), Arb.byte()),
            Arb.int(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL),
        ) { input, level ->
            val deflate = Deflate(options = DeflateOptions(level))
            deflate.decompress(deflate.compress(ByteString(input))) shouldBe ByteString(input)
        }
    }

    test("repetitive bytes survive a round trip at every level") {
        checkAll(
            PROPERTY_ITERATIONS,
            Arb.list(Arb.element(ALPHABET.toList()), 0..LONGEST_WORDS),
            Arb.int(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL),
        ) { characters, level ->
            val input = ByteString(characters.joinToString(separator = "").encodeToByteArray())
            val deflate = Deflate(options = DeflateOptions(level))
            deflate.decompress(deflate.compress(input)) shouldBe input
        }
    }

    test("a sink refuses writes and flushes after it is closed and closes once") {
        val sink = Deflate().compressing(Buffer())
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), 1L) }
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), -1L) }
        sink.close()
        sink.close()
        shouldThrow<IllegalStateException> { sink.write(Buffer(), 0L) }
        shouldThrow<IllegalStateException> { sink.flush() }
    }

    test("the encoder refuses a range outside its source and every call after it finished") {
        val encoder = DeflateEncoder(sink = Buffer(), options = DeflateOptions.Default)
        shouldThrow<IndexOutOfBoundsException> { encoder.write(source = ByteArray(1), offset = -1, length = 1) }
        shouldThrow<IndexOutOfBoundsException> { encoder.write(source = ByteArray(1), offset = 0, length = -1) }
        shouldThrow<IndexOutOfBoundsException> { encoder.write(source = ByteArray(1), offset = 1, length = 1) }
        val output = Buffer()
        val empty = DeflateEncoder(sink = output, options = DeflateOptions.Default)
        empty.write(source = ByteArray(0), offset = 0, length = 0)
        empty.flush()
        output.size shouldBe 0L
        encoder.finish()
        shouldThrow<IllegalStateException> { encoder.write(source = ByteArray(1), offset = 0, length = 1) }
        shouldThrow<IllegalStateException> { encoder.flush() }
        shouldThrow<IllegalStateException> { encoder.finish() }
    }

    test("the format compares and shows its options and limits") {
        val limits = DecompressionLimits(maximumOutputBytes = 1L)
        Deflate() shouldBe Deflate(options = DeflateOptions(), limits = DecompressionLimits())
        Deflate().hashCode() shouldBe Deflate().hashCode()
        (Deflate(limits = limits) == Deflate()) shouldBe false
        (Deflate(options = DeflateOptions(1)) == Deflate()) shouldBe false
        Deflate().equals("Deflate") shouldBe false
        Deflate().toString() shouldBe "Deflate(options=DeflateOptions(level=6), limits=${DecompressionLimits.Default})"
    }

    test("the guard shows its output and refuses negative counts") {
        val guard = OutputGuard(DecompressionLimits.Default)
        guard.toString() shouldBe "OutputGuard(outputBytes=0, limits=${DecompressionLimits.Default})"
        shouldThrow<IllegalArgumentException> { guard.allowance(-1) }
        guard.record(count = 1, consumedBytes = 1L)
        guard.outputBytes shouldBe 1L
        shouldThrow<IllegalArgumentException> { guard.record(count = -1, consumedBytes = 0L) }
        val failure = shouldThrow<CompressionException> {
            OutputGuard(DecompressionLimits(maximumOutputBytes = 1L)).record(count = 2, consumedBytes = 1L)
        }
        failure.failure shouldBe CompressionFailure.LimitExceeded
    }
})
