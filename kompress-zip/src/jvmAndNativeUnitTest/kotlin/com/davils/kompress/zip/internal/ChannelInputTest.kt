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

package com.davils.kompress.zip.internal

import com.davils.katalog.files.Disk
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.files.write
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.coroutines.EmptyCoroutineContext

private const val SIZE: Int = 4
private const val TEXT: String = "hello"

class ChannelInputTest : FunSpec({
    test("reads a file within its bounds") {
        Disk(EmptyCoroutineContext).withTempDirectory { directory ->
            val file = directory.file("data")
            file.write(TEXT)
            file.open().use { channel ->
                val input = ChannelInput(channel = channel, size = TEXT.length.toLong())
                val into = ByteArray(SIZE)
                input.read(at = 1L, into = into, offset = 0, length = SIZE) shouldBe SIZE
                into.decodeToString() shouldBe "ello"
                input.read(at = SIZE.toLong(), into = into, offset = 0, length = SIZE) shouldBe 1
                input.read(at = TEXT.length.toLong(), into = into, offset = 0, length = SIZE) shouldBe -1
                input.read(at = 0L, into = into, offset = 0, length = 0) shouldBe -1
                shouldThrow<IndexOutOfBoundsException> { input.read(at = -1L, into = into, offset = 0, length = 1) }
                shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = -1, length = 1) }
                shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = 0, length = -1) }
                shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = 1, length = SIZE) }
                input.toString() shouldContain "size=5"
            }
        }
    }
})
