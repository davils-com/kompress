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

import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.zip.internal.Zip64Thresholds
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry as JavaEntry

private const val LARGEST_CONTENT: Int = 8_192
private const val MOST_ENTRIES: Int = 4
private const val ITERATIONS: Int = 25
private const val MANY_ENTRIES: Int = 70_000
private const val SMALL_THRESHOLD: Long = 4L
private const val SMALL_COUNT: Long = 2L

private fun written(thresholds: Zip64Thresholds, files: List<ByteArray>): ByteArray {
    val buffer = Buffer()
    ZipWriter(
        sink = buffer,
        timestamp = ZipTimestamp.Default,
        options = DeflateOptions.Default,
        thresholds = thresholds,
    ).use { writer ->
        writer.directory("dir")
        files.forEachIndexed { index, content ->
            writer.file(name = "dir/stored$index", content = ByteString(content), method = ZipMethod.Stored)
            writer.file(name = "dir/deflated$index", content = ByteString(content))
            val sink = writer.file("dir/streamed$index").buffered()
            sink.write(content)
            sink.close()
        }
    }
    return buffer.readByteString().toByteArray()
}

private fun javaFileContents(bytes: ByteArray): Map<String, ByteString> {
    val file = Files.createTempFile("kompress", ".zip")
    try {
        Files.write(file, bytes)
        return ZipFile(file.toFile()).use { zip ->
            val entries = zip.entries().toList()
            entries.associate { entry ->
                entry.name to ByteString(zip.getInputStream(entry).use { stream -> stream.readBytes() })
            }
        }
    } finally {
        Files.delete(file)
    }
}

private fun javaStreamContents(bytes: ByteArray): Map<String, ByteString> {
    val contents = LinkedHashMap<String, ByteString>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { stream ->
        var entry = stream.nextEntry
        while (entry != null) {
            contents[entry.name] = ByteString(stream.readBytes())
            entry = stream.nextEntry
        }
    }
    return contents
}

private fun expected(files: List<ByteArray>): Map<String, ByteString> {
    val contents = LinkedHashMap<String, ByteString>()
    contents["dir/"] = ByteString()
    files.forEachIndexed { index, content ->
        contents["dir/stored$index"] = ByteString(content)
        contents["dir/deflated$index"] = ByteString(content)
        contents["dir/streamed$index"] = ByteString(content)
    }
    return contents
}

private fun manyEntries(): ByteArrayOutputStream {
    val output = ByteArrayOutputStream()
    ZipOutputStream(output).use { zip ->
        repeat(MANY_ENTRIES) { index ->
            zip.putNextEntry(JavaEntry("e$index"))
            zip.closeEntry()
        }
    }
    return output
}

class JavaZipTest : FunSpec({
    val contents = Arb.list(Arb.byteArray(length = Arb.int(0..LARGEST_CONTENT), content = Arb.byte()), 0..MOST_ENTRIES)

    test("java.util.zip reads every archive the writer makes") {
        checkAll(ITERATIONS, contents) { files ->
            val bytes = written(thresholds = Zip64Thresholds.Standard, files = files)
            javaFileContents(bytes) shouldBe expected(files)
            javaStreamContents(bytes) shouldBe expected(files)
        }
    }

    test("java.util.zip reads the ZIP64 records of the writer") {
        checkAll(ITERATIONS, contents) { files ->
            val thresholds = Zip64Thresholds(size = SMALL_THRESHOLD, count = SMALL_COUNT)
            javaFileContents(written(thresholds = thresholds, files = files)) shouldBe expected(files)
        }
    }

    test("reads what java.util.zip writes") {
        checkAll(ITERATIONS, contents) { files ->
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                files.forEachIndexed { index, content ->
                    zip.putNextEntry(JavaEntry("f$index"))
                    zip.write(content)
                    zip.closeEntry()
                }
            }
            val archive = ZipArchive.open(RandomAccessInput.of(ByteString(output.toByteArray())))
            archive.entries.map { entry -> archive.readBytes(entry) } shouldBe files.map { content ->
                ByteString(
                    content,
                )
            }
        }
    }

    test("reads the ZIP64 end records java.util.zip writes for many entries") {
        val output = manyEntries()
        val limits = ZipLimits(maximumEntries = MANY_ENTRIES)
        val archive = ZipArchive.open(input = RandomAccessInput.of(ByteString(output.toByteArray())), limits = limits)
        archive.entries.size shouldBe MANY_ENTRIES
        val last = archive.entries.last()
        last.path.value shouldBe "e${MANY_ENTRIES - 1}"
    }
})
