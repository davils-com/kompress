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

package com.davils.kompress.deflate

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.fixture.DICTIONARY
import com.davils.kompress.deflate.fixture.RAW_FAR
import com.davils.kompress.deflate.fixture.ZLIB_DICTIONARY
import com.davils.kompress.deflate.fixture.ZLIB_LEVEL_0
import com.davils.kompress.deflate.fixture.ZLIB_LEVEL_1
import com.davils.kompress.deflate.fixture.ZLIB_LEVEL_6
import com.davils.kompress.deflate.fixture.ZLIB_LEVEL_9
import com.davils.kompress.deflate.fixture.ZLIB_SMALL_WINDOW
import com.davils.kompress.deflate.fixture.base64
import com.davils.kompress.deflate.fixture.hex
import com.davils.kompress.deflate.fixture.hexOf
import com.davils.kompress.deflate.fixture.prose
import com.davils.kompress.deflate.fixture.refusal
import com.davils.kompress.deflate.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val STORED_TEXT_BYTES: Int = 300
private const val HEADER_BYTES: Int = 2
private const val DICTIONARY_HEADER_BYTES: Int = 6
private const val LARGE_DICTIONARY_BYTES: Int = 40_000
private const val SEED: Int = 9
private const val LAST_BYTE_FLIP: Int = 1
private const val FAR_OUTPUT_BYTES: Int = 32_771

private val dictionary: ByteString = ByteString(DICTIONARY.encodeToByteArray())

private val headers: List<Pair<Int, String>> = listOf(
    0 to "7801",
    1 to "7801",
    2 to "785e",
    3 to "785e",
    4 to "785e",
    5 to "785e",
    6 to "789c",
    7 to "78da",
    8 to "78da",
    9 to "78da",
)

private fun ByteString.head(size: Int): ByteString = substring(startIndex = 0, endIndex = size)

class ZlibTest : FunSpec({
    val zlib = Zlib()

    test("the vectors of zlib decode to the text") {
        val vectors = listOf(ZLIB_LEVEL_1, ZLIB_LEVEL_6, ZLIB_LEVEL_9, ZLIB_SMALL_WINDOW)
        for (vector in vectors) {
            zlib.decompress(base64(vector)) shouldBe text
        }
        zlib.decompress(base64(ZLIB_LEVEL_0)) shouldBe text.head(STORED_TEXT_BYTES)
    }

    test("the header carries the level as RFC 1950 assigns it") {
        for ((level, header) in headers) {
            val compressed = Zlib(options = DeflateOptions(level)).compress(text)
            hexOf(compressed.head(HEADER_BYTES)) shouldBe header
            zlib.decompress(compressed) shouldBe text
        }
    }

    test("an empty stream matches zlib") {
        hexOf(zlib.compress(ByteString())) shouldBe "789c030000000001"
        zlib.decompress(hex("789c030000000001")) shouldBe ByteString()
    }

    test("a preset dictionary is used when its Adler-32 matches") {
        val withDictionary = Zlib(dictionary = dictionary)
        withDictionary.decompress(base64(ZLIB_DICTIONARY)) shouldBe text
        val compressed = withDictionary.compress(text)
        hexOf(compressed.head(DICTIONARY_HEADER_BYTES)) shouldBe "78bbb5ea11c2"
        withDictionary.decompress(compressed) shouldBe text
        (compressed.size < zlib.compress(text).size) shouldBe true
        refusal(zlib, compressed) shouldBe CompressionFailure.Unsupported
    }

    test("a preset dictionary nobody supplied or with another Adler-32 is refused") {
        refusal(zlib, base64(ZLIB_DICTIONARY)) shouldBe CompressionFailure.Unsupported
        val other = Zlib(dictionary = ByteString("another dictionary".encodeToByteArray()))
        refusal(other, base64(ZLIB_DICTIONARY)) shouldBe CompressionFailure.Unsupported
        withDictionaryFreeStream(other) shouldBe text
    }

    test("a dictionary longer than the window survives a round trip at every level") {
        val large = ByteString(prose(size = LARGE_DICTIONARY_BYTES, seed = SEED))
        for (level in DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) {
            val format = Zlib(options = DeflateOptions(level), dictionary = large)
            format.decompress(format.compress(text)) shouldBe text
            format.decompress(format.compress(large)) shouldBe large
        }
    }

    test("a broken header is refused") {
        refusal(zlib, hex("789d 0300 00000001")) shouldBe CompressionFailure.Corrupt
        refusal(zlib, hex("7709 0300 00000001")) shouldBe CompressionFailure.Unsupported
        refusal(zlib, hex("881c 0300 00000001")) shouldBe CompressionFailure.Corrupt
    }

    test("a distance beyond the window the header declares is refused") {
        val stream = ByteString(
            hex("081d").toByteArray() + base64(RAW_FAR).toByteArray() + hex("b8188422").toByteArray(),
        )
        refusal(zlib, stream) shouldBe CompressionFailure.Corrupt
        val declared = ByteString(
            hex("78da").toByteArray() + base64(RAW_FAR).toByteArray() + hex("b8188422").toByteArray(),
        )
        zlib.decompress(declared).size shouldBe FAR_OUTPUT_BYTES
    }

    test("a wrong Adler-32 is refused") {
        val stream = base64(ZLIB_LEVEL_6).toByteArray()
        stream[stream.lastIndex] = (stream.last().toInt() xor LAST_BYTE_FLIP).toByte()
        refusal(zlib, ByteString(stream)) shouldBe CompressionFailure.ChecksumMismatch
    }

    test("every proper prefix is refused as truncated and bytes after the end are refused") {
        val stream = base64(ZLIB_LEVEL_9)
        for (end in 0 until stream.size) {
            refusal(zlib, stream.head(end)) shouldBe CompressionFailure.Truncated
        }
        refusal(zlib, ByteString(stream.toByteArray() + byteArrayOf(0))) shouldBe CompressionFailure.TrailingData
    }

    test("the output limit holds at the limit and refuses one byte more") {
        val stream = base64(ZLIB_LEVEL_9)
        Zlib(limits = DecompressionLimits(maximumOutputBytes = text.size.toLong())).decompress(stream) shouldBe text
        val below = Zlib(limits = DecompressionLimits(maximumOutputBytes = text.size.toLong() - 1L))
        refusal(below, stream) shouldBe CompressionFailure.LimitExceeded
    }

    test("the format compares and shows its options, limits and the size of its dictionary") {
        Zlib() shouldBe Zlib(options = DeflateOptions(), limits = DecompressionLimits(), dictionary = null)
        Zlib(dictionary = dictionary) shouldBe Zlib(dictionary = ByteString(DICTIONARY.encodeToByteArray()))
        Zlib(dictionary = dictionary).hashCode() shouldBe Zlib(dictionary = dictionary).hashCode()
        (Zlib(dictionary = dictionary) == Zlib()) shouldBe false
        (Zlib(options = DeflateOptions(1)) == Zlib()) shouldBe false
        (Zlib(limits = DecompressionLimits(maximumOutputBytes = 1L)) == Zlib()) shouldBe false
        Zlib().equals(Deflate()) shouldBe false
        Zlib(dictionary = dictionary).toString() shouldBe
            "Zlib(options=DeflateOptions(level=6), limits=${DecompressionLimits.Default}, " +
            "dictionaryBytes=${dictionary.size})"
        Zlib().toString() shouldBe
            "Zlib(options=DeflateOptions(level=6), limits=${DecompressionLimits.Default}, dictionaryBytes=0)"
    }
})

private fun withDictionaryFreeStream(format: Zlib): ByteString = format.decompress(base64(ZLIB_LEVEL_6))
