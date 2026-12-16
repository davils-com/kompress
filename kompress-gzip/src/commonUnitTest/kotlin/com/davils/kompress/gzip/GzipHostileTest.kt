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

package com.davils.kompress.gzip

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.gzip.fixture.GZIP_EMPTY
import com.davils.kompress.gzip.fixture.GZIP_FIELDS
import com.davils.kompress.gzip.fixture.GZIP_LEVEL_9
import com.davils.kompress.gzip.fixture.SECOND_MEMBER
import com.davils.kompress.gzip.fixture.base64
import com.davils.kompress.gzip.fixture.head
import com.davils.kompress.gzip.fixture.hex
import com.davils.kompress.gzip.fixture.members
import com.davils.kompress.gzip.fixture.plus
import com.davils.kompress.gzip.fixture.refusal
import com.davils.kompress.gzip.fixture.text
import com.davils.kompress.gzip.fixture.with
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write

private const val METHOD_INDEX: Int = 2
private const val FLAGS_INDEX: Int = 3
private const val RESERVED_FLAG: Int = 0x20
private const val OTHER_METHOD: Int = 7
private const val FIELD_METADATA_BYTES: Int = 28
private const val EXTRA_BYTES: Int = 8
private const val HEADER_CHECK_OFFSET: Int = 42
private const val TRAILER_BYTES: Int = 8
private const val SIZE_BYTES: Int = 4
private const val MEMBERS: Int = 3
private const val ZERO_BYTES: Int = 2 * 1_024 * 1_024
private const val TIGHT_RATIO: Int = 10
private const val FLIP: Int = 0x01

private fun ByteString.flipped(index: Int): ByteString = with(index = index, value = get(index).toInt() xor FLIP)

class GzipHostileTest : FunSpec({
    val gzip = Gzip()

    test("an empty input is refused as truncated") {
        refusal(gzip, ByteString()) shouldBe CompressionFailure.Truncated
    }

    test("an input that is no gzip member is refused") {
        refusal(gzip, hex("1f8c 0800 00000000 00ff 0300 00000000 00000000")) shouldBe CompressionFailure.Corrupt
        refusal(gzip, hex("78 9c")) shouldBe CompressionFailure.Corrupt
    }

    test("a method other than DEFLATE is refused") {
        refusal(gzip, base64(GZIP_EMPTY).with(index = METHOD_INDEX, value = OTHER_METHOD)) shouldBe
            CompressionFailure.Unsupported
    }

    test("a reserved flag is refused") {
        refusal(gzip, base64(GZIP_EMPTY).with(index = FLAGS_INDEX, value = RESERVED_FLAG)) shouldBe
            CompressionFailure.Corrupt
    }

    test("a wrong CRC-16 of the header is refused") {
        refusal(gzip, base64(GZIP_FIELDS).flipped(HEADER_CHECK_OFFSET)) shouldBe CompressionFailure.ChecksumMismatch
    }

    test("a wrong CRC-32 or size of a member is refused") {
        val member = base64(GZIP_LEVEL_9)
        refusal(gzip, member.flipped(member.size - TRAILER_BYTES)) shouldBe CompressionFailure.ChecksumMismatch
        refusal(gzip, member.flipped(member.size - SIZE_BYTES)) shouldBe CompressionFailure.ChecksumMismatch
    }

    test("bytes after the last member are refused") {
        refusal(gzip, base64(GZIP_LEVEL_9) + hex("00")) shouldBe CompressionFailure.TrailingData
        refusal(gzip, base64(GZIP_LEVEL_9) + hex("1f8c")) shouldBe CompressionFailure.TrailingData
        refusal(gzip, base64(GZIP_LEVEL_9) + hex("1f")) shouldBe CompressionFailure.Truncated
    }

    test("every proper prefix of a member is refused as truncated") {
        for (vector in listOf(GZIP_LEVEL_9, GZIP_FIELDS, GZIP_EMPTY)) {
            val stream = base64(vector)
            for (end in 0 until stream.size) {
                refusal(gzip, stream.head(end)) shouldBe CompressionFailure.Truncated
            }
        }
    }

    test("the metadata limit holds at the limit and refuses one byte more") {
        val stream = base64(GZIP_FIELDS)
        Gzip(limits = DecompressionLimits(maximumMetadataBytes = FIELD_METADATA_BYTES)).decompress(stream) shouldBe text
        val below = Gzip(limits = DecompressionLimits(maximumMetadataBytes = FIELD_METADATA_BYTES - 1))
        refusal(below, stream) shouldBe CompressionFailure.LimitExceeded
        val tooSmallForExtra = Gzip(limits = DecompressionLimits(maximumMetadataBytes = EXTRA_BYTES - 1))
        refusal(tooSmallForExtra, stream) shouldBe CompressionFailure.LimitExceeded
    }

    test("the member limit holds at the limit and refuses one member more") {
        val stream = members()
        Gzip(limits = DecompressionLimits(maximumMembers = MEMBERS)).decompress(stream).size shouldBe
            text.size + SECOND_MEMBER.length
        refusal(Gzip(limits = DecompressionLimits(maximumMembers = MEMBERS - 1)), stream) shouldBe
            CompressionFailure.LimitExceeded
    }

    test("the output limit spans every member") {
        val stream = members()
        val total = (text.size + SECOND_MEMBER.length).toLong()
        Gzip(limits = DecompressionLimits(maximumOutputBytes = total)).decompress(stream).size shouldBe total.toInt()
        refusal(Gzip(limits = DecompressionLimits(maximumOutputBytes = total - 1L)), stream) shouldBe
            CompressionFailure.LimitExceeded
    }

    test("a bomb is refused at the ratio") {
        val bomb = Gzip(options = DeflateOptions(DeflateOptions.MAXIMUM_LEVEL)).compress(
            ByteString(ByteArray(ZERO_BYTES)),
        )
        refusal(Gzip(limits = DecompressionLimits(maximumRatio = TIGHT_RATIO)), bomb) shouldBe
            CompressionFailure.LimitExceeded
        gzip.decompress(bomb).size shouldBe ZERO_BYTES
    }

    test("a source that refused its stream refuses every later read") {
        val compressed = Buffer()
        compressed.write(hex("00"))
        val source = gzip.decompressing(compressed)
        val first = shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) }
        shouldThrow<CompressionException> { source.readAtMostTo(Buffer(), Long.MAX_VALUE) } shouldBe first
        source.close()
        shouldThrow<IllegalStateException> { source.readAtMostTo(Buffer(), 1L) }
        shouldThrow<IllegalArgumentException> { gzip.decompressing(Buffer()).readAtMostTo(Buffer(), -1L) }
    }
})
