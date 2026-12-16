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

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.zip.fixture.entry
import com.davils.kompress.zip.fixture.open
import com.davils.kompress.zip.fixture.refusal
import com.davils.kompress.zip.fixture.text
import com.davils.kompress.zip.internal.Zip64Thresholds
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.buffered
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.io.readByteString
import kotlinx.io.writeString

private const val FILE_MODE: Int = 0x1A4
private const val DIRECTORY_MODE: Int = 0x1ED
private const val YEAR: Int = 2_024
private const val MONTH: Int = 2
private const val DAY: Int = 29
private const val HOUR: Int = 23
private const val MINUTE: Int = 59
private const val SECOND: Int = 58
private const val LARGEST_CONTENT: Int = 4_096
private const val MOST_ENTRIES: Int = 5
private const val LONG_NAME_CHARACTERS: Int = 40_000
private const val SMALL_THRESHOLD: Long = 4L
private const val SMALL_COUNT: Long = 2L
private const val PROPERTY_ITERATIONS: Int = 50
private const val BYTE_MASK: Int = 0xFF
private const val CENTRAL_ONLY: Long = 40L
private const val DATA_ONLY: Long = 100L
private const val HEX: Int = 16
private const val STORED_NAME: String = "docs/stored.txt"
private const val DEFLATED_NAME: String = "docs/deflated.txt"
private const val STREAMED_NAME: String = "streamed.txt"

private const val PINNED: String =
    "504b03040a00000800000000210000000000000000000000000002000000642f504b03040a000008000000002100ac2a93d8" +
        "020000000200000007000000642f612e7478746869504b0304140000080800000021000b48f925070000001e000000050000" +
        "00622e7478744b4c4a56c08d01504b01022d030a000008000000002100000000000000000000000000020000000000000000" +
        "001000ed4100000000642f504b01022d030a000008000000002100ac2a93d802000000020000000700000000000000000000" +
        "00a48120000000642f612e747874504b01022d03140000080800000021000b48f925070000001e0000000500000000000000" +
        "00000000a48147000000622e747874504b0506000000000300030098000000710000000000"

private fun archiveOf(
    thresholds: Zip64Thresholds = Zip64Thresholds.Standard,
    timestamp: ZipTimestamp = ZipTimestamp.Default,
    block: (ZipWriter) -> Unit,
): ByteString {
    val buffer = Buffer()
    val writer = ZipWriter(
        sink = buffer,
        timestamp = timestamp,
        options = DeflateOptions.Default,
        thresholds = thresholds,
    )
    writer.use(block)
    return buffer.readByteString()
}

private fun RawSink.writeText(text: String) {
    val sink = buffered()
    sink.writeString(text)
    sink.close()
}

private fun hexOf(bytes: ByteString): String = bytes.toByteArray().joinToString(separator = "") { byte ->
    val digits = (byte.toInt() and BYTE_MASK).toString(radix = HEX)
    digits.padStart(length = 2, padChar = '0')
}

class ZipWriterTest : FunSpec({
    test("writes directories, stored, deflated and streamed files that read back") {
        val bytes = archiveOf { writer ->
            writer.directory("docs")
            writer.file(name = STORED_NAME, content = "stored".encodeToByteString(), method = ZipMethod.Stored)
            writer.file(name = DEFLATED_NAME, content = "deflated ".repeat(MOST_ENTRIES).encodeToByteString())
            writer.file(STREAMED_NAME).writeText("streamed")
            writer.directory("empty/")
        }
        val archive = open(bytes)
        archive.entries.map { entry -> entry.path.value } shouldBe
            listOf("docs", STORED_NAME, DEFLATED_NAME, STREAMED_NAME, "empty")
        archive.text(STORED_NAME) shouldBe "stored"
        archive.text(DEFLATED_NAME) shouldBe "deflated ".repeat(MOST_ENTRIES)
        archive.text(STREAMED_NAME) shouldBe "streamed"
        archive.entry("docs").kind shouldBe ZipEntryKind.Directory
        archive.entry("docs").mode shouldBe DIRECTORY_MODE
        archive.entry(STORED_NAME).mode shouldBe FILE_MODE
        archive.entry(STORED_NAME).method shouldBe ZipMethod.Stored
        archive.entry(STREAMED_NAME).method shouldBe ZipMethod.Deflated
        archive.entry(STREAMED_NAME).modified shouldBe ZipTimestamp.Default
    }

    test("writes the same bytes for the same entries") {
        val bytes = archiveOf { writer ->
            writer.directory("d/")
            writer.file(name = "d/a.txt", content = "hi".encodeToByteString(), method = ZipMethod.Stored)
            writer.file(name = "b.txt", content = "abc abc abc abc abc abc abc ab".encodeToByteString())
        }
        hexOf(bytes) shouldBe PINNED
    }

    test("records the timestamp it is given") {
        val timestamp = ZipTimestamp(
            year = YEAR,
            month = MONTH,
            day = DAY,
            hour = HOUR,
            minute = MINUTE,
            second = SECOND,
        )
        val bytes = archiveOf(timestamp = timestamp) { writer -> writer.file(name = "a", content = ByteString()) }
        open(bytes).entry("a").modified shouldBe timestamp
    }

    test("round-trips any contents through every way of writing") {
        val contents = Arb.list(
            Arb.byteArray(length = Arb.int(0..LARGEST_CONTENT), content = Arb.byte()),
            0..MOST_ENTRIES,
        )
        checkAll(PROPERTY_ITERATIONS, contents) { files ->
            val bytes = archiveOf { writer ->
                files.forEachIndexed { index, content ->
                    val method = ZipMethod.entries[index % ZipMethod.entries.size]
                    writer.file(name = "f$index", content = ByteString(content), method = method)
                    val sink = writer.file("s$index").buffered()
                    sink.write(content)
                    sink.close()
                }
            }
            val archive = open(bytes)
            files.forEachIndexed { index, content ->
                archive.readBytes(archive.entry("f$index")) shouldBe ByteString(content)
                archive.readBytes(archive.entry("s$index")) shouldBe ByteString(content)
            }
        }
    }

    test("writes ZIP64 records where sizes, offsets and the number of entries need them") {
        val thresholds = Zip64Thresholds(size = SMALL_THRESHOLD, count = SMALL_COUNT)
        val bytes = archiveOf(thresholds = thresholds) { writer ->
            writer.directory("d")
            writer.file(name = "d/small", content = "ab".encodeToByteString(), method = ZipMethod.Stored)
            writer.file(name = "d/large", content = "abcdefgh".encodeToByteString())
            writer.file("d/streamed").writeText("streamed content")
            writer.file("d/empty").close()
        }
        val archive = open(bytes)
        archive.entries.size shouldBe MOST_ENTRIES
        archive.text("d/small") shouldBe "ab"
        archive.text("d/large") shouldBe "abcdefgh"
        archive.text("d/streamed") shouldBe "streamed content"
        archive.text("d/empty") shouldBe ""
    }

    test("refuses unsafe, duplicate and conflicting names") {
        val unsafe = listOf("../evil", "/absolute", "a\\b", "a//b", "con.txt")
        unsafe.forEach { name ->
            refusal { archiveOf { writer -> writer.file(name = name, content = ByteString()) } } shouldBe
                CompressionFailure.UnsafeEntry
        }
        refusal { archiveOf { writer -> writer.file(name = "dir/", content = ByteString()) } } shouldBe
            CompressionFailure.UnsafeEntry
        refusal { archiveOf { writer -> writer.file(name = "dir/") } } shouldBe CompressionFailure.UnsafeEntry
        refusal {
            archiveOf { writer ->
                writer.file(name = "a", content = ByteString())
                writer.file(name = "a", content = ByteString())
            }
        } shouldBe CompressionFailure.UnsafeEntry
        refusal {
            archiveOf { writer ->
                writer.file(name = "a", content = ByteString())
                writer.directory("a/b")
            }
        } shouldBe CompressionFailure.UnsafeEntry
        refusal {
            archiveOf { writer ->
                writer.directory("a")
                writer.file(name = "a", content = ByteString())
            }
        } shouldBe CompressionFailure.UnsafeEntry
        refusal {
            archiveOf { writer ->
                writer.directory("a/b/")
                writer.directory("a/b")
            }
        } shouldBe
            CompressionFailure.UnsafeEntry
        refusal { archiveOf { writer -> writer.file(name = "x\uD800", content = ByteString()) } } shouldBe
            CompressionFailure.UnsafeEntry
        refusal {
            archiveOf { writer -> writer.file(name = "ä".repeat(LONG_NAME_CHARACTERS), content = ByteString()) }
        } shouldBe
            CompressionFailure.LimitExceeded
    }

    test("accepts a directory after a file below it") {
        val bytes = archiveOf { writer ->
            writer.file(name = "a/b", content = ByteString())
            writer.directory("a")
        }
        open(bytes).entries.size shouldBe 2
    }

    test("allows one entry at a time and nothing after close") {
        val buffer = Buffer()
        val writer = ZipWriter(buffer)
        val sink = writer.file("open")
        shouldThrow<IllegalStateException> { writer.file(name = "other", content = ByteString()) }
        shouldThrow<IllegalStateException> { writer.close() }
        sink.flush()
        sink.close()
        sink.close()
        shouldThrow<IllegalStateException> { sink.write(Buffer(), 0L) }
        shouldThrow<IllegalStateException> { sink.flush() }
        writer.toString() shouldContain "entries=1"
        writer.close()
        writer.close()
        shouldThrow<IllegalStateException> { writer.directory("late") }
        writer.toString() shouldContain "isClosed=true"
    }

    test("refuses a byte count beyond the source of a streamed entry") {
        val writer = ZipWriter(Buffer())
        val sink = writer.file("entry")
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), 1L) }
        shouldThrow<IllegalArgumentException> { sink.write(Buffer(), -1L) }
    }
    test("writes ZIP64 end records for the size or the offset of the central directory alone") {
        val sizeOnly = archiveOf(thresholds = Zip64Thresholds(size = CENTRAL_ONLY, count = Long.MAX_VALUE)) { writer ->
            writer.directory("d")
        }
        open(sizeOnly).entries.single().kind shouldBe ZipEntryKind.Directory
        val offsetOnly = archiveOf(thresholds = Zip64Thresholds(size = DATA_ONLY, count = Long.MAX_VALUE)) { writer ->
            writer.file(name = "f", content = ByteString(ByteArray(DATA_ONLY.toInt())), method = ZipMethod.Stored)
        }
        open(offsetOnly).entries.single().size shouldBe DATA_ONLY
    }
})
