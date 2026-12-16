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
import com.davils.kompress.brotli.fixture.CraftedBlocks
import com.davils.kompress.brotli.fixture.NOISE_VECTOR
import com.davils.kompress.brotli.fixture.base64
import com.davils.kompress.brotli.fixture.binary
import com.davils.kompress.brotli.fixture.binaryVectors
import com.davils.kompress.brotli.fixture.decoded
import com.davils.kompress.brotli.fixture.noise
import com.davils.kompress.brotli.fixture.stream
import com.davils.kompress.brotli.fixture.text
import com.davils.kompress.brotli.fixture.textVectors
import com.davils.kompress.core.DecompressionLimits
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.io.write

private const val ALL_TRANSFORMS: String = """
JnF1b3Q7ZG9tYWluICBjb21tb24gdGF0dXNFdmVudHMgbWFzdGVyIHRoZSAgc3lzdGVtcyBhY3Rpb24gYmFubmVyIG9mIFJlbW92
ZXNjcm9sbCBhbmQgZGF0ZWdsb2JhLCBtZWRpdW0gZmlsdGVyLCAgTnVtYmVyIGNoYW5nZSBpbiByZXN1bHQgdG8gZSBwdWJsaWMg
c2NyZWVuImNob29zZS5ub3JtYWwiPnRyYXZlbAppc3Nzb3VyY2VddGFyZ2V0IGZvciBpbmdtb2R1bW9iaWxlIGEgc3dpdGNoIHRo
YXQgIFBob3Rvc2JvcmRlci4gLnJlZ2lvbiBpdHNlbGYsIGFsYWN0aXZlIHdpdGggY29sdW1uJ3JlY29yZCBmcm9tIGZvbGxvdyBi
eSA+IHRoZSBsZW5ndGhmYWZyaWVuZC4gVGhlIExBWU9VVGF1dGhvciBvbiBjcmVhdGUgYXMgcmV2aWV3IGlzIHNlcnZlaW5nIHBs
YXllZAoJcGxheWVyOiBleHBhbmQuIHBvbGljeWVkIHNlcmllcyhQZXJzb24sIGRlc2lnbiBhdCBtb250aHNseSAgdGhlIGZvcmNl
cyBvZiB1IFBlb3BsZSwgRW5lcmd5Ii5uYXR1cmUoU0VBUkNIIEZpZ3VyZSI+aGF2aW5nPSIgY3VzdG9tLi5jb20vb2Zmc2V0IHRo
ZSBsZXR0ZXIgb2YgdGhlIFdpbmRvdydzdWJtaXQuIFRoaXMgcmVuZGVyLC5ncm91cHMgVXBsb2FkKEhlYWx0aC5tZXRob2Qgbm90
ICB2aWRlb3M9InNjaG9vbGVyICBGVVRVUkUgc2hhZG93YWwgIERFQkFURXZhbHVlcz0nT0JKRUNUIk90aGVycy4gIHJpZ2h0cyhs
ZWFndWVmdWwgIENocm9tZS4gc2ltcGxlaXZlIG5vdGljZWxlc3MgU0hBUkVEJ2VuZGluZ2VzdCAgU2Vhc29uLlJFUE9SVCI+IG9u
bGluZT0nU3F1YXJlLGJ1dHRvbml6ZSBJTUFHRVMuwqBlbmFibGUgbW92aW5nLExhdGVzdD0iV0lOVEVSPSJGcmFuY2VvdXMgUEVS
SU9ELCBTdHJvbmc9JyBSZXBlYXQsIExPTkRPTj0iIERFVEFJTCwgRk9STUVELERFTUFORChTRUNVUkUuICBQQVNTRUQuVE9HR0xF
PScgUExBQ0VTLiAgRGV2aWNlPSIgU1RBVElDPScgQ2l0aWVzPSc=
"""
private const val EMPTY_WORDS: Int = 3
private const val UPPERCASE_WORDS: String = "2JHYr9mI5Lio5paH2JHYj9mo5Lio5paCWkg65VpoOuU="
private const val SIX: Int = 6
private const val FOUR: Int = 4
private const val TWO_BYTE_WORD: Int = 627
private const val THREE_BYTE_WORD: Int = 628
private const val CUT_WORD: Int = 436
private const val UPPERCASE_FIRST: Int = 9
private const val UPPERCASE_ALL: Int = 44
private const val LITERALS: Int = 256
private const val HUGE_METADATA: Int = 1_500_000
private const val GREETING: String = "hello"
private const val METADATA_SIZE: Int = 300
private const val LONG_METADATA: Int = 20_000
private const val SMALL_READ: Long = 7L
private const val ONE_BYTE_STREAM: String = "Bg=="
private const val REFERENCE_EMPTY_STREAM: String = "oQE="

class DecodingTest : FunSpec({
    context("the streams of the reference encoder at every quality and window decode to their input") {
        withData(textVectors.keys) { name ->
            val stream = textVectors.getValue(name)
            decoded(base64(stream)) shouldBe text()
        }
        withData(binaryVectors.keys) { name ->
            val stream = binaryVectors.getValue(name)
            decoded(base64(stream)) shouldBe binary()
        }
    }

    test("incompressible input arrives in uncompressed meta-blocks") {
        decoded(base64(NOISE_VECTOR)) shouldBe noise()
    }

    test("the empty stream of the reference encoder decodes to nothing") {
        decoded(base64(REFERENCE_EMPTY_STREAM)).size shouldBe 0
        decoded(base64(ONE_BYTE_STREAM)).size shouldBe 0
    }

    test("every transform of the static dictionary is applied as the reference decoder applies it") {
        decoded(Crafted.allTransforms()) shouldBe base64(ALL_TRANSFORMS).toByteArray()
    }

    test("block types and counts switch for literals, commands and distances with context maps") {
        decoded(CraftedBlocks.switches()).decodeToString() shouldBe CraftedBlocks.SWITCHES_TEXT
    }

    test("a complex prefix code whose code lengths use a single code decodes") {
        decoded(CraftedBlocks.uniformLiterals()) shouldBe ByteArray(LITERALS) { index -> index.toByte() }
    }

    test("uppercase transforms flip the case of multi-byte characters within the word only") {
        val entries = listOf(
            intArrayOf(SIX, TWO_BYTE_WORD, UPPERCASE_FIRST),
            intArrayOf(SIX, THREE_BYTE_WORD, UPPERCASE_FIRST),
            intArrayOf(SIX, TWO_BYTE_WORD, UPPERCASE_ALL),
            intArrayOf(SIX, THREE_BYTE_WORD, UPPERCASE_ALL),
            intArrayOf(FOUR, CUT_WORD, UPPERCASE_ALL),
            intArrayOf(FOUR, CUT_WORD, UPPERCASE_FIRST),
        )
        decoded(CraftedBlocks.words(entries)) shouldBe base64(UPPERCASE_WORDS).toByteArray()
    }

    test("simple prefix codes, literals and an insert that ends the meta-block decode") {
        decoded(Crafted.literalsOnly(GREETING)).decodeToString() shouldBe GREETING
    }

    test("direct distance codes and postfix bits decode") {
        decoded(Crafted.postfixDistances()).decodeToString() shouldBe Crafted.POSTFIX_TEXT
    }

    test("a copy may overlap its own output") {
        decoded(Crafted.copyAfterLiteral(length = 5, copy = 4, distance = 1)).decodeToString() shouldBe "aaaaa"
    }

    test("dictionary words that produce no bytes are allowed") {
        decoded(Crafted.emptyWords(EMPTY_WORDS)).decodeToString() shouldBe "z"
    }

    test("metadata blocks are skipped and uncompressed meta-blocks are copied") {
        val built = stream {
            window16()
            metadata(ByteArray(METADATA_SIZE) { index -> index.toByte() })
            metadata(ByteArray(0))
            metadata(ByteArray(LONG_METADATA))
            header(length = GREETING.length, isLast = false, isUncompressed = true)
            align()
            raw(GREETING.encodeToByteArray())
            metadata(content = ByteArray(1), isLast = true)
        }
        decoded(built).decodeToString() shouldBe GREETING
    }

    test("metadata larger than one read of input is skipped over several reads") {
        val built = stream {
            window16()
            metadata(ByteArray(HUGE_METADATA))
            lastEmpty()
        }
        val limits = DecompressionLimits(maximumMetadataBytes = HUGE_METADATA)
        decoded(stream = built, limits = limits).size shouldBe 0
    }

    test("a stream may end with the empty last meta-block") {
        val built = stream {
            window16()
            header(length = GREETING.length, isLast = false, isUncompressed = true)
            align()
            raw(GREETING.encodeToByteArray())
            lastEmpty()
        }
        decoded(built).decodeToString() shouldBe GREETING
    }

    test("the window of the stream may be as large as the limit") {
        val stream = Crafted.literalsOnly(GREETING)
        val limits = DecompressionLimits(maximumWindowBytes = WINDOW_16)
        decoded(stream = stream, limits = limits).decodeToString() shouldBe GREETING
    }

    test("a source decompresses only as much as each read asks for") {
        val compressed = Buffer()
        compressed.write(base64(textVectors.getValue("text.q11")))
        val source = Brotli().decompressing(compressed)
        val sink = Buffer()
        source.readAtMostTo(sink, 0L) shouldBe 0L
        source.readAtMostTo(sink, SMALL_READ) shouldBe SMALL_READ
        val rest = source.buffered().readByteArray()
        sink.readByteArray() + rest shouldBe text()
    }

    test("a source reports the end with minus one and closes its input") {
        val compressed = Buffer()
        compressed.write(base64(ONE_BYTE_STREAM))
        val source = Brotli().decompressing(compressed)
        source.readAtMostTo(Buffer(), SMALL_READ) shouldBe -1L
        source.readAtMostTo(Buffer(), 0L) shouldBe 0L
        shouldThrow<IllegalArgumentException> { source.readAtMostTo(Buffer(), -1L) }
        source.close()
    }
})

private const val WINDOW_16: Int = 65_520
