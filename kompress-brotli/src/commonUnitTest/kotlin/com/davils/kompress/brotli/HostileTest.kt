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

import com.davils.kompress.brotli.fixture.Crafted
import com.davils.kompress.brotli.fixture.StreamBuilder
import com.davils.kompress.brotli.fixture.base64
import com.davils.kompress.brotli.fixture.binaryVectors
import com.davils.kompress.brotli.fixture.decoded
import com.davils.kompress.brotli.fixture.refusal
import com.davils.kompress.brotli.fixture.stream
import com.davils.kompress.brotli.fixture.textVectors
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write

private const val WINDOW_16: Int = 65_520
private const val PLAIN_VECTOR: String = "text.q5"
private const val TEXT_SIZE: Int = 3_000
private const val GREETING: String = "hello"
private const val WINDOW_FIELD_BITS: Int = 3
private const val LARGE_WINDOW_MARKER: Int = 1
private const val NIBBLES_FIELD_BITS: Int = 2
private const val METADATA_NIBBLES: Int = 3
private const val FIVE_NIBBLES: Int = 1
private const val NIBBLE_BITS: Int = 4
private const val FOUR_NIBBLES: Int = 16
private const val TWO_SKIP_BYTES: Int = 2
private const val BYTE_BITS: Int = 8
private const val HSKIP_BITS: Int = 2
private const val SIMPLE: Int = 1
private const val COMMAND_BITS: Int = 10
private const val OUT_OF_ALPHABET: Int = 1_000
private const val LETTER_A: Int = 0x61
private const val CODE_LENGTH_ENTRIES: Int = 18
private const val RLE_FIELD_BITS: Int = 4
private const val RLE_SIX: Int = 6
private const val CONTEXT_ALPHABET_BITS: Int = 3
private const val MODE_AND_DISTANCE_BITS: Int = 8
private const val BOMB_SIZE: Int = 4 * 1_024 * 1_024
private const val BOMB_COPY: Int = BOMB_SIZE - 1
private const val TRANSFORM_LIMIT: Int = 121
private const val WORD_BITS: Int = 10
private const val EMPTY_WORDS: Int = 1_000
private const val WORK_LIMIT: Long = 500L
private const val METADATA_SIZE: Int = 3
private const val LONG_COPY: Int = 30

class HostileTest : FunSpec({
    test("a truncated stream is refused at every length") {
        val streams = listOf(
            base64(textVectors.getValue("text.q0")),
            base64(textVectors.getValue("text.q11")),
            base64(binaryVectors.getValue("binary.q9")),
            Crafted.allTransforms(),
        )
        for (stream in streams) {
            for (length in 0 until stream.size) {
                refusal(stream.substring(startIndex = 0, endIndex = length)) shouldBeIn listOf(
                    CompressionFailure.Truncated,
                    CompressionFailure.Corrupt,
                )
            }
        }
    }

    test("bytes after the last meta-block are refused") {
        val stream = base64(textVectors.getValue(PLAIN_VECTOR)).toByteArray()
        refusal(ByteString(stream + byteArrayOf(0))) shouldBe CompressionFailure.TrailingData
    }

    test("padding bits must be zero") {
        val ended = stream {
            window16()
            repeat(times = PADDED_BITS) { bits(value = 1, count = 1) }
        }
        refusal(ended) shouldBe CompressionFailure.Corrupt
        val stored = stream {
            window16()
            header(length = 1, isLast = false, isUncompressed = true)
            bits(value = 1, count = 1)
            align()
            raw(byteArrayOf(1))
            lastEmpty()
        }
        refusal(stored) shouldBe CompressionFailure.Corrupt
    }

    test("the large window of Large-Window Brotli is unsupported") {
        val large = stream {
            bits(value = 1, count = 1)
            bits(value = 0, count = WINDOW_FIELD_BITS)
            bits(value = LARGE_WINDOW_MARKER, count = WINDOW_FIELD_BITS)
            lastEmpty()
        }
        refusal(large) shouldBe CompressionFailure.Unsupported
    }

    test("a window above the limit is refused") {
        val limits = DecompressionLimits(maximumWindowBytes = WINDOW_16 - 1)
        refusal(stream = Crafted.literalsOnly(GREETING), limits = limits) shouldBe CompressionFailure.LimitExceeded
    }

    test("a reserved bit and lengths with superfluous zeros are refused") {
        val reserved = stream {
            window16()
            bits(value = 0, count = 1)
            bits(value = METADATA_NIBBLES, count = NIBBLES_FIELD_BITS)
            bits(value = 1, count = 1)
        }
        refusal(reserved) shouldBe CompressionFailure.Corrupt
        val nibbles = stream {
            window16()
            bits(value = 0, count = 1)
            bits(value = FIVE_NIBBLES, count = NIBBLES_FIELD_BITS)
            bits(value = 0, count = FOUR_NIBBLES)
            bits(value = 0, count = NIBBLE_BITS)
        }
        refusal(nibbles) shouldBe CompressionFailure.Corrupt
        val bytes = stream {
            window16()
            bits(value = 0, count = 1)
            bits(value = METADATA_NIBBLES, count = NIBBLES_FIELD_BITS)
            bits(value = 0, count = 1)
            bits(value = TWO_SKIP_BYTES, count = NIBBLES_FIELD_BITS)
            bits(value = 1, count = BYTE_BITS)
            bits(value = 0, count = BYTE_BITS)
        }
        refusal(bytes) shouldBe CompressionFailure.Corrupt
    }

    test("metadata within the limit is skipped and beyond it refused") {
        val metadata = stream {
            window16()
            metadata(ByteArray(METADATA_SIZE))
            lastEmpty()
        }
        decoded(stream = metadata, limits = DecompressionLimits(maximumMetadataBytes = METADATA_SIZE)).size shouldBe 0
        val tight = DecompressionLimits(maximumMetadataBytes = METADATA_SIZE - 1)
        refusal(stream = metadata, limits = tight) shouldBe CompressionFailure.LimitExceeded
    }

    test("the output may reach the limit but not pass it") {
        val stream = base64(textVectors.getValue(PLAIN_VECTOR))
        decoded(stream = stream, limits = DecompressionLimits(maximumOutputBytes = TEXT_SIZE.toLong())).size shouldBe
            TEXT_SIZE
        refusal(stream = stream, limits = DecompressionLimits(maximumOutputBytes = TEXT_SIZE - 1L)) shouldBe
            CompressionFailure.LimitExceeded
    }

    test("a bomb that repeats a long copy is refused by its ratio") {
        val bomb = Crafted.copyAfterLiteral(length = BOMB_SIZE, copy = BOMB_COPY, distance = 1)
        refusal(bomb) shouldBe CompressionFailure.LimitExceeded
        val generous = DecompressionLimits(maximumRatio = DecompressionLimits.HARD_MAXIMUM_RATIO)
        decoded(stream = bomb, limits = generous).size shouldBe BOMB_SIZE
    }

    test("dictionary words without output count against the limits") {
        val limits = DecompressionLimits(maximumOutputBytes = WORK_LIMIT)
        refusal(stream = Crafted.emptyWords(EMPTY_WORDS), limits = limits) shouldBe CompressionFailure.LimitExceeded
    }

    test("simple prefix codes with repeated or foreign symbols are refused") {
        val repeated = stream {
            metaBlockHeader()
            bits(value = SIMPLE, count = HSKIP_BITS)
            bits(value = 1, count = HSKIP_BITS)
            bits(value = LETTER_A, count = BYTE_BITS)
            bits(value = LETTER_A, count = BYTE_BITS)
        }
        refusal(repeated) shouldBe CompressionFailure.Corrupt
        val foreign = stream {
            metaBlockHeader()
            bits(value = SIMPLE, count = HSKIP_BITS)
            bits(value = 0, count = HSKIP_BITS)
            bits(value = LETTER_A, count = BYTE_BITS)
            bits(value = SIMPLE, count = HSKIP_BITS)
            bits(value = 0, count = HSKIP_BITS)
            bits(value = OUT_OF_ALPHABET, count = COMMAND_BITS)
        }
        refusal(foreign) shouldBe CompressionFailure.Corrupt
    }

    test("incomplete and overfull complex prefix codes are refused") {
        val lengths = stream {
            metaBlockHeader()
            bits(value = 0, count = HSKIP_BITS)
            codeLength(1)
            codeLength(2)
            repeat(CODE_LENGTH_ENTRIES - 2) { codeLength(0) }
        }
        refusal(lengths) shouldBe CompressionFailure.Corrupt
        val symbols = stream {
            metaBlockHeader()
            bits(value = 0, count = HSKIP_BITS)
            codeLength(1)
            codeLength(1)
            bits(value = 1, count = 1)
            repeat(times = PADDED_BITS) { bits(value = 0, count = 1) }
        }
        refusal(symbols) shouldBe CompressionFailure.Corrupt
        val repeats = stream {
            metaBlockHeader()
            bits(value = 0, count = HSKIP_BITS)
            repeat(LEADING_ZERO_LENGTHS) { codeLength(0) }
            codeLength(1)
            repeat(times = PADDED_BITS) { codeLength(0) }
            codeLength(1)
            repeat(times = PADDED_BITS) {
                bits(value = 1, count = 1)
                bits(value = REPEAT_ALL, count = REPEAT_ZERO_BITS)
            }
        }
        refusal(repeats) shouldBe CompressionFailure.Corrupt
    }

    test("a run of the context map beyond its size is refused") {
        val map = stream {
            window16()
            header(length = 1, isLast = true)
            bits(value = 0, count = CATEGORIES)
            bits(value = 0, count = MODE_AND_DISTANCE_BITS)
            bits(value = 1, count = 1)
            bits(value = 0, count = COUNT_SHIFT_BITS)
            bits(value = 1, count = 1)
            bits(value = RLE_SIX - 1, count = RLE_FIELD_BITS)
            bits(value = SIMPLE, count = HSKIP_BITS)
            bits(value = 0, count = HSKIP_BITS)
            bits(value = RLE_SIX, count = CONTEXT_ALPHABET_BITS)
            bits(value = 1, count = RLE_SIX)
        }
        refusal(map) shouldBe CompressionFailure.Corrupt
    }

    test("distances of the ring below one are refused") {
        refusal(Crafted.ringBelowZero()) shouldBe CompressionFailure.Corrupt
    }

    test("inserts, copies and words beyond the meta-block are refused") {
        refusal(shrunk(Crafted.literalsOnly(GREETING))) shouldBe CompressionFailure.Corrupt
        refusal(Crafted.copyAfterLiteral(length = 3, copy = 4, distance = 1)) shouldBe CompressionFailure.Corrupt
        refusal(Crafted.copyAfterLiteral(length = 3, copy = 4, distance = 2 + 1)) shouldBe CompressionFailure.Corrupt
    }

    test("references before the output that are no dictionary word are refused") {
        refusal(Crafted.copyAfterLiteral(length = 3, copy = 2, distance = 5)) shouldBe CompressionFailure.Corrupt
        refusal(Crafted.copyAfterLiteral(length = LONG_COPY + 1, copy = LONG_COPY, distance = 5)) shouldBe
            CompressionFailure.Corrupt
        val unknown = 2 + (TRANSFORM_LIMIT shl WORD_BITS)
        refusal(Crafted.copyAfterLiteral(length = 5, copy = 4, distance = unknown)) shouldBe CompressionFailure.Corrupt
    }

    test("a refused source stays refused and the input is never read after its end") {
        val input = Buffer()
        input.write(base64(textVectors.getValue(PLAIN_VECTOR)).substring(startIndex = 0, endIndex = TRUNCATED))
        val source = Brotli().decompressing(input)
        val first = shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) }
        val second = shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) }
        second shouldBe first
        source.close()
        shouldThrow<IllegalStateException> { source.readAtMostTo(Buffer(), 1L) }
    }

    test("highly compressible input passes only a ratio that allows it") {
        val zeros = Brotli().compress(ByteString(ByteArray(BOMB_SIZE)))
        refusal(zeros) shouldBe CompressionFailure.LimitExceeded
        val generous = DecompressionLimits(maximumRatio = DecompressionLimits.HARD_MAXIMUM_RATIO)
        decoded(stream = zeros, limits = generous).size shouldBe BOMB_SIZE
    }
})

private const val REPEAT_ALL: Int = 7
private const val PADDED_BITS: Int = 3
private const val CATEGORIES: Int = 3
private const val COUNT_SHIFT_BITS: Int = 3
private const val REPEAT_ZERO_BITS: Int = 3
private const val LEADING_ZERO_LENGTHS: Int = 6
private const val TRUNCATED: Int = 100

private fun StreamBuilder.metaBlockHeader() {
    window16()
    header(length = 1, isLast = true)
    bits(value = 0, count = CATEGORIES)
    bits(value = 0, count = MODE_AND_DISTANCE_BITS)
    bits(value = 0, count = 1)
    bits(value = 0, count = 1)
}

private fun StreamBuilder.codeLength(length: Int) {
    bits(value = CODE_LENGTH_CODES[length], count = CODE_LENGTH_BITS[length])
}

private val CODE_LENGTH_CODES: IntArray = intArrayOf(0, 7, 3, 2, 1, 15)
private val CODE_LENGTH_BITS: IntArray = intArrayOf(2, 4, 3, 2, 2, 4)

private fun shrunk(stream: ByteString): ByteString {
    val bytes = stream.toByteArray()
    bytes[0] = (bytes[0].toInt() and SHRINK_MASK).toByte()
    return ByteString(bytes)
}

private const val SHRINK_MASK: Int = 0x7F
