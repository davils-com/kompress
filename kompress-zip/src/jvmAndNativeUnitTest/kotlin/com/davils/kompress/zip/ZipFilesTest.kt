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

package com.davils.kompress.zip

import com.davils.katalog.files.Disk
import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.exists
import com.davils.katalog.files.readBytes
import com.davils.katalog.files.readText
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.files.write
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.buffered
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.io.writeString
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.encoding.Base64

private const val INFO_ZIP_WITH_LINK: String =
    "UEsDBAoAAAAAANZrIlgbOHLLCwAAAAsAAAAJAAAAaGVsbG8udHh0aGVsbG8sIHppcApQSwMECgAAAAAAtFmQXbvOYBIJAAAACQAA" +
        "AAQAAABsaW5raGVsbG8udHh0UEsBAh4DCgAAAAAA1msiWBs4cssLAAAACwAAAAkAAAAAAAAAAQAAAKSBAAAAAGhlbGxvLnR4dFBL" +
        "AQIeAwoAAAAAALRZkF27zmASCQAAAAkAAAAEAAAAAAAAAAAAAADtoTIAAABsaW5rUEsFBgAAAAACAAIAaQAAAF0AAAAAAA=="

private const val SAMPLE: String = "sample.zip"
private const val README: String = "docs/readme.txt"
private const val README_TEXT: String = "read me"
private const val STREAMED: String = "streamed.txt"
private const val SAMPLE_ENTRIES: Int = 3

private fun disk(): Disk = Disk(EmptyCoroutineContext)

private suspend fun DiskDirectory.writeSample() {
    file(SAMPLE).writeZip { writer ->
        writer.directory("docs")
        writer.file(name = README, content = README_TEXT.encodeToByteString())
        val sink = writer.file(STREAMED).buffered()
        sink.writeString("streamed")
        sink.close()
    }
}

class ZipFilesTest : FunSpec({
    test("writes an archive to a file, opens it and extracts it") {
        disk().withTempDirectory { directory ->
            directory.writeSample()
            val target = directory.directory("out")
            target.ensureExists()
            val names = directory.file(SAMPLE).openZip { archive ->
                archive.extractTo(target)
                archive.entries.map { entry -> entry.path.value }
            }
            names shouldBe listOf("docs", README, STREAMED)
            target.file(README).readText() shouldBe README_TEXT
            target.file(STREAMED).readText() shouldBe "streamed"
            target.directory("docs").exists() shouldBe true
        }
    }

    test("refuses a target that is not empty and an archive with a link") {
        disk().withTempDirectory { directory ->
            directory.writeSample()
            directory.file(SAMPLE).openZip { archive ->
                shouldThrow<CompressionException> { archive.extractTo(directory) }.failure shouldBe
                    CompressionFailure.UnsafeEntry
            }
            directory.file("link.zip").write(Base64.decode(INFO_ZIP_WITH_LINK))
            val target = directory.directory("links")
            target.ensureExists()
            directory.file("link.zip").openZip { archive ->
                shouldThrow<CompressionException> { archive.extractTo(target) }.failure shouldBe
                    CompressionFailure.UnsafeEntry
            }
            target.file("hello.txt").exists() shouldBe false
        }
    }

    test("reads an archive file at every position") {
        disk().withTempDirectory { directory ->
            directory.writeSample()
            val bytes = directory.file(SAMPLE).readBytes()
            directory.file(SAMPLE).openZip(limits = ZipLimits(maximumEntries = SAMPLE_ENTRIES)) { archive ->
                val readme = archive.readBytes(archive.entries[1])
                readme.toByteArray().decodeToString() shouldBe README_TEXT
                archive.toString() shouldBe "ZipArchive(entries=3)"
            }
            bytes.size shouldBe directory.file(SAMPLE).readBytes().size
        }
    }
})
