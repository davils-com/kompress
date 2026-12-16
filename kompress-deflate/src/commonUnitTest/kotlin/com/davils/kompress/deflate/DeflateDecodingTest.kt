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

import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.fixture.RAW_FAR
import com.davils.kompress.deflate.fixture.RAW_FIXED
import com.davils.kompress.deflate.fixture.RAW_HUFFMAN_ONLY
import com.davils.kompress.deflate.fixture.RAW_LEVEL_1
import com.davils.kompress.deflate.fixture.RAW_LEVEL_6
import com.davils.kompress.deflate.fixture.RAW_LEVEL_9
import com.davils.kompress.deflate.fixture.RAW_NO_DISTANCE
import com.davils.kompress.deflate.fixture.RAW_SINGLE_DISTANCE
import com.davils.kompress.deflate.fixture.RAW_STORED
import com.davils.kompress.deflate.fixture.base64
import com.davils.kompress.deflate.fixture.hex
import com.davils.kompress.deflate.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write

private const val STORED_TEXT_BYTES: Int = 300
private const val FAR_REPEATS: Int = 32_767
private const val ONE_BYTE: Long = 1L

class DeflateDecodingTest : FunSpec({
    val deflate = Deflate()

    test("the vectors of zlib decode to the text") {
        val vectors = listOf(RAW_LEVEL_1, RAW_LEVEL_6, RAW_LEVEL_9, RAW_FIXED, RAW_HUFFMAN_ONLY)
        for (vector in vectors) {
            deflate.decompress(base64(vector)) shouldBe text
        }
    }

    test("a stored block decodes to its bytes") {
        val expected = ByteString(text.toByteArray().copyOf(STORED_TEXT_BYTES))
        deflate.decompress(base64(RAW_STORED)) shouldBe expected
    }

    test("the farthest distance and the longest length decode") {
        val expected = "x" + "a".repeat(FAR_REPEATS) + "xaa"
        deflate.decompress(base64(RAW_FAR)) shouldBe ByteString(expected.encodeToByteArray())
    }

    test("a distance code with a single code of one bit and a block without distance codes decode") {
        deflate.decompress(base64(RAW_SINGLE_DISTANCE)) shouldBe ByteString("aaaa".encodeToByteArray())
        deflate.decompress(base64(RAW_NO_DISTANCE)) shouldBe ByteString("abab".encodeToByteArray())
    }

    test("empty streams decode to nothing") {
        deflate.decompress(hex("0300")) shouldBe ByteString()
        deflate.decompress(hex("010000ffff")) shouldBe ByteString()
        deflate.decompress(hex("000000ffff 0300")) shouldBe ByteString()
    }

    test("a source decodes one byte per read when asked for one byte") {
        val compressed = Buffer()
        compressed.write(base64(RAW_LEVEL_9))
        val source = deflate.decompressing(compressed)
        val output = Buffer()
        source.readAtMostTo(output, 0L) shouldBe 0L
        val reads = generateSequence { source.readAtMostTo(output, ONE_BYTE).takeIf { count -> count != -1L } }.count()
        reads shouldBe text.size
        source.readAtMostTo(output, ONE_BYTE) shouldBe -1L
        source.readAtMostTo(output, 0L) shouldBe -1L
        source.close()
        output.size shouldBe text.size.toLong()
    }
})
