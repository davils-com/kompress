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

import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.fixture.Pin
import com.davils.kompress.deflate.fixture.hexOf
import com.davils.kompress.deflate.fixture.prose
import com.davils.kompress.deflate.fixture.pseudoRandom
import com.davils.kompress.deflate.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val PROSE_BYTES: Int = 100_000
private const val RANDOM_BYTES: Int = 40_000
private const val PROSE_SEED: Int = 11
private const val RANDOM_SEED: Int = 5
private const val SHORT_A: String =
    "013900c6ff68656c6c6f2068656c6c6f2068656c6c6f2068656c6c6f2c20" +
        "6b6f6d7072657373212068656c6c6f20616761696e2c206b6f6d70726573732e"
private const val SHORT_B: String =
    "cb48cdc9c957c0207514b2f3730b8a528b8b15a19289e989997908613d00"
private const val SHORT_C: String =
    "cb48cdc9c957c0207514b2f3730b8a528b8b15a1c289e989997908613d00"
private const val SHORT: String = "hello hello hello hello, kompress! hello again, kompress."

private val pins: List<Pin> = listOf(
    Pin(
        level = 0,
        short = SHORT_A,
        textSize = 3174,
        textCrc = 578_305_666L,
        mixedSize = 240_020,
        mixedCrc = 3_740_056_747L,
    ),
    Pin(
        level = 1,
        short = SHORT_B,
        textSize = 201,
        textCrc = 2_517_828_893L,
        mixedSize = 79_459,
        mixedCrc = 1_290_408_121L,
    ),
    Pin(
        level = 2,
        short = SHORT_B,
        textSize = 201,
        textCrc = 2_517_828_893L,
        mixedSize = 75_338,
        mixedCrc = 1_765_761_119L,
    ),
    Pin(
        level = 3,
        short = SHORT_B,
        textSize = 201,
        textCrc = 2_517_828_893L,
        mixedSize = 72_389,
        mixedCrc = 3_468_677_314L,
    ),
    Pin(
        level = 4,
        short = SHORT_C,
        textSize = 201,
        textCrc = 2_517_828_893L,
        mixedSize = 70_999,
        mixedCrc = 2_184_014_255L,
    ),
    Pin(
        level = 5,
        short = SHORT_C,
        textSize = 201,
        textCrc = 2_517_828_893L,
        mixedSize = 69_492,
        mixedCrc = 3_310_558_130L,
    ),
    Pin(
        level = 6,
        short = SHORT_C,
        textSize = 204,
        textCrc = 4_176_634_419L,
        mixedSize = 67_510,
        mixedCrc = 3_954_596_094L,
    ),
    Pin(
        level = 7,
        short = SHORT_C,
        textSize = 204,
        textCrc = 4_176_634_419L,
        mixedSize = 66_679,
        mixedCrc = 2_844_626_788L,
    ),
    Pin(
        level = 8,
        short = SHORT_C,
        textSize = 204,
        textCrc = 4_176_634_419L,
        mixedSize = 65_877,
        mixedCrc = 1_177_423_999L,
    ),
    Pin(
        level = 9,
        short = SHORT_C,
        textSize = 204,
        textCrc = 4_176_634_419L,
        mixedSize = 65_867,
        mixedCrc = 1_373_080_690L,
    ),
)

private val mixed: ByteString = ByteString(
    prose(size = PROSE_BYTES, seed = PROSE_SEED) +
        pseudoRandom(size = RANDOM_BYTES, seed = RANDOM_SEED) +
        prose(size = PROSE_BYTES, seed = PROSE_SEED),
)

private fun crcOf(bytes: ByteString): Long = Crc32().apply { update(bytes.toByteArray()) }.value

class DeflatePinnedOutputTest : FunSpec({
    test("every level writes the same bytes on every target") {
        for (pin in pins) {
            val deflate = Deflate(options = DeflateOptions(pin.level))
            val short = deflate.compress(ByteString(SHORT.encodeToByteArray()))
            val compressedText = deflate.compress(text)
            val compressedMixed = deflate.compress(mixed)
            hexOf(short) shouldBe pin.short
            compressedText.size shouldBe pin.textSize
            crcOf(compressedText) shouldBe pin.textCrc
            compressedMixed.size shouldBe pin.mixedSize
            crcOf(compressedMixed) shouldBe pin.mixedCrc
            deflate.decompress(compressedMixed) shouldBe mixed
        }
    }
})
