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

import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.gzip.fixture.head
import com.davils.kompress.gzip.fixture.hexOf
import com.davils.kompress.gzip.fixture.plus
import com.davils.kompress.gzip.fixture.text
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString

private const val SHORT: String = "hello hello hello hello, kompress! hello again, kompress."
private const val HEADER_BYTES: Int = 10
private const val PROPERTY_ITERATIONS: Int = 40
private const val LONGEST_INPUT: Int = 3_000
private const val SYNC_MARKER: String = "0000ffff"
private const val TRAILER: String = "866fca9339000000"
private const val COMPRESSED_SHORT: String = "cb48cdc9c957c0207514b2f3730b8a528b8b15a1"
private const val STORED_SHORT: String = "013900c6ff68656c6c6f2068656c6c6f2068656c6c6f2068656c6c6f2c206b6f6d70726573" +
    "73212068656c6c6f20616761696e2c206b6f6d70726573732e"

private val pins: List<Pair<Int, String>> = listOf(
    0 to "1f8b08000000000004ff" + STORED_SHORT + TRAILER,
    1 to "1f8b08000000000004ff" + COMPRESSED_SHORT + "9289e989997908613d00" + TRAILER,
    6 to PLAIN_HEADER + COMPRESSED_SHORT + "c289e989997908613d00" + TRAILER,
    9 to "1f8b08000000000002ff" + COMPRESSED_SHORT + "c289e989997908613d00" + TRAILER,
)

private const val PLAIN_HEADER: String = "1f8b08000000000000ff"
private val plainLevels: List<Int> = listOf(2, 5, 7, 8)

private fun RawSink.writeBytes(bytes: ByteArray) {
    val buffer = Buffer()
    buffer.write(bytes)
    write(buffer, buffer.size)
}

class GzipEncodingTest : FunSpec({
    test("every level writes the same bytes on every target, with a minimal header") {
        val input = ByteString(SHORT.encodeToByteArray())
        for ((level, expected) in pins) {
            val compressed = Gzip(options = DeflateOptions(level)).compress(input)
            hexOf(compressed) shouldBe expected
            Gzip().decompress(compressed) shouldBe input
        }
        for (level in plainLevels) {
            val compressed = Gzip(options = DeflateOptions(level)).compress(text)
            hexOf(compressed.head(HEADER_BYTES)) shouldBe PLAIN_HEADER
        }
    }

    test("random bytes survive a round trip at every level") {
        checkAll(
            PROPERTY_ITERATIONS,
            Arb.byteArray(Arb.int(0..LONGEST_INPUT), Arb.byte()),
            Arb.int(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL),
        ) { input, level ->
            val gzip = Gzip(options = DeflateOptions(level))
            gzip.decompress(gzip.compress(ByteString(input))) shouldBe ByteString(input)
        }
    }

    test("a flush makes everything written so far decodable") {
        val output = Buffer()
        val sink = Gzip().compressing(output)
        sink.writeBytes(text.toByteArray())
        sink.flush()
        val flushed = output.readByteString()
        hexOf(flushed) shouldEndWith SYNC_MARKER
        sink.writeBytes(text.toByteArray())
        sink.close()
        Gzip().decompress(flushed + output.readByteString()) shouldBe text + text
    }

    test("a sink refuses writes and flushes after it is closed and closes once") {
        val output = Buffer()
        val sink = Gzip().compressing(output)
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), 1L) }
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), -1L) }
        sink.flush()
        output.clear()
        sink.flush()
        output.size shouldBe 0L
        sink.close()
        sink.close()
        shouldThrow<IllegalStateException> { sink.write(Buffer(), 0L) }
        shouldThrow<IllegalStateException> { sink.flush() }
    }

    test("the format compares and shows its options and limits") {
        val limits = DecompressionLimits(maximumMembers = 1)
        Gzip() shouldBe Gzip(options = DeflateOptions(), limits = DecompressionLimits())
        Gzip().hashCode() shouldBe Gzip().hashCode()
        (Gzip(limits = limits) == Gzip()) shouldBe false
        (Gzip(options = DeflateOptions(1)) == Gzip()) shouldBe false
        Gzip().equals("Gzip") shouldBe false
        Gzip().toString() shouldBe "Gzip(options=DeflateOptions(level=6), limits=${DecompressionLimits.Default})"
    }
})
