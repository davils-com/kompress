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

package com.davils.kompress.tar

import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.readText
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.files.write
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.fixture.PAX_LONG
import com.davils.kompress.tar.fixture.PYTHON_SPECIAL
import com.davils.kompress.tar.fixture.USTAR_SMALL
import com.davils.kompress.tar.fixture.archive
import com.davils.kompress.tar.fixture.inputOf
import com.davils.kompress.tar.fixture.patched
import com.davils.kompress.tar.fixture.written
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.coroutines.EmptyCoroutineContext

private const val LONG_NAME_LENGTH: Int = 120
private const val HELLO_PATH: String = "dir/hello.txt"
private const val TWICE: String = "twice"
private const val THREE_ENTRIES: Int = 3
private val disk: Disk = Disk(EmptyCoroutineContext)
private val content: ByteString = "content".encodeToByteString()

private suspend fun extracted(
    bytes: ByteArray,
    specialEntries: SpecialEntryPolicy = SpecialEntryPolicy.Refuse,
    check: suspend (DiskDirectory) -> Unit = {},
): Int = disk.withTempDirectory { directory ->
    val count = TarReader(inputOf(bytes)).extractTo(directory = directory, specialEntries = specialEntries)
    check(directory)
    count
}

private suspend fun extractionRefusal(bytes: ByteArray): CompressionFailure =
    shouldThrow<CompressionException> { extracted(bytes) }.failure

class TarExtractionTest : FunSpec({
    test("files and directories are extracted into the empty directory") {
        extracted(archive(PAX_LONG)) { directory ->
            directory.file("dir/deep/" + "n".repeat(LONG_NAME_LENGTH) + ".txt").readText() shouldBe "long\n"
        } shouldBe 2
    }

    test("links, devices and FIFOs are refused by default and skipped on request") {
        extractionRefusal(archive(USTAR_SMALL)) shouldBe CompressionFailure.UnsafeEntry
        extractionRefusal(archive(PYTHON_SPECIAL)) shouldBe CompressionFailure.UnsafeEntry
        extracted(bytes = archive(USTAR_SMALL), specialEntries = SpecialEntryPolicy.Skip) { directory ->
            directory.file(HELLO_PATH).readText() shouldBe "hello\n"
            directory.entry("dir/link").exists() shouldBe false
        } shouldBe 1
        extracted(bytes = archive(PYTHON_SPECIAL), specialEntries = SpecialEntryPolicy.Skip) { directory ->
            directory.entry("chr").exists() shouldBe false
            directory.entry("hard").exists() shouldBe false
        } shouldBe 1
    }

    test("a path named twice or a file in the way of a directory is refused") {
        val twice = written {
            file(path = EntryPath.parse(TWICE), content = content)
            file(path = EntryPath.parse(TWICE), content = content)
        }
        extractionRefusal(twice) shouldBe CompressionFailure.UnsafeEntry
        val inTheWay = written {
            file(path = EntryPath.parse(TWICE), content = content)
            file(path = EntryPath.parse("$TWICE/inner"), content = content)
        }
        extractionRefusal(inTheWay) shouldBe CompressionFailure.UnsafeEntry
        val directoryOverFile = written {
            file(path = EntryPath.parse(TWICE), content = content)
            directory(EntryPath.parse("$TWICE/"))
        }
        extractionRefusal(directoryOverFile) shouldBe CompressionFailure.UnsafeEntry
        val directoryTwice = written {
            directory(EntryPath.parse("d/"))
            directory(EntryPath.parse("d/"))
            file(path = EntryPath.parse("d/f"), content = content)
        }
        extracted(directoryTwice) shouldBe THREE_ENTRIES
    }

    test("a directory that is not empty is refused and nothing is written to it") {
        disk.withTempDirectory { directory ->
            directory.file("existing").write("x")
            val reader = TarReader(inputOf(archive(PAX_LONG)))
            val refusal = shouldThrow<CompressionException> { reader.extractTo(directory) }
            refusal.failure shouldBe CompressionFailure.UnsafeEntry
            directory.entry("dir").exists() shouldBe false
        }
    }

    test("a corrupt archive fails the extraction") {
        val corrupt = archive(PAX_LONG).patched(offset = 0, text = "x")
        extractionRefusal(corrupt) shouldBe CompressionFailure.ChecksumMismatch
    }
})
