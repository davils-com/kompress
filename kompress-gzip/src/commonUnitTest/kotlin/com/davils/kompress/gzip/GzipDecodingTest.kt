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

import com.davils.kompress.core.decompress
import com.davils.kompress.gzip.fixture.GZIP_EMPTY
import com.davils.kompress.gzip.fixture.GZIP_FIELDS
import com.davils.kompress.gzip.fixture.GZIP_LEVEL_1
import com.davils.kompress.gzip.fixture.GZIP_LEVEL_6
import com.davils.kompress.gzip.fixture.GZIP_LEVEL_9
import com.davils.kompress.gzip.fixture.SECOND_MEMBER
import com.davils.kompress.gzip.fixture.base64
import com.davils.kompress.gzip.fixture.members
import com.davils.kompress.gzip.fixture.plus
import com.davils.kompress.gzip.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write

private const val ONE_BYTE: Long = 1L

class GzipDecodingTest : FunSpec({
    val gzip = Gzip()

    test("the members gzip writes at several levels decode to the text") {
        for (vector in listOf(GZIP_LEVEL_1, GZIP_LEVEL_6, GZIP_LEVEL_9)) {
            gzip.decompress(base64(vector)) shouldBe text
        }
    }

    test("a member of nothing decodes to nothing") {
        gzip.decompress(base64(GZIP_EMPTY)) shouldBe ByteString()
    }

    test("concatenated members decode one after the other") {
        val second = ByteString(SECOND_MEMBER.encodeToByteArray())
        gzip.decompress(members()) shouldBe text + second
        gzip.decompress(base64(GZIP_EMPTY) + base64(GZIP_EMPTY)) shouldBe ByteString()
    }

    test("a header with an extra field, a name, a comment and a CRC-16 decodes") {
        gzip.decompress(base64(GZIP_FIELDS)) shouldBe text
    }

    test("a source decodes one byte per read when asked for one byte") {
        val compressed = Buffer()
        compressed.write(members())
        val source = gzip.decompressing(compressed)
        val output = Buffer()
        source.readAtMostTo(output, 0L) shouldBe 0L
        val reads = generateSequence { source.readAtMostTo(output, ONE_BYTE).takeIf { count -> count != -1L } }.count()
        reads shouldBe text.size + SECOND_MEMBER.length
        source.readAtMostTo(output, ONE_BYTE) shouldBe -1L
        source.readAtMostTo(output, 0L) shouldBe -1L
        source.close()
    }
})
