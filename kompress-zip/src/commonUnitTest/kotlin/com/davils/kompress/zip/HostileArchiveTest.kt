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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.zip.fixture.BSDTAR_DEFLATED
import com.davils.kompress.zip.fixture.INFO_ZIP
import com.davils.kompress.zip.fixture.INFO_ZIP_64
import com.davils.kompress.zip.fixture.RawArchive
import com.davils.kompress.zip.fixture.RawEntry
import com.davils.kompress.zip.fixture.ShrinkingInput
import com.davils.kompress.zip.fixture.base64
import com.davils.kompress.zip.fixture.entry
import com.davils.kompress.zip.fixture.open
import com.davils.kompress.zip.fixture.refusal
import com.davils.kompress.zip.fixture.shouldRefuse
import com.davils.kompress.zip.fixture.text
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray
import kotlinx.io.writeIntLe
import kotlinx.io.writeLongLe
import kotlinx.io.writeShortLe

private const val CONTENT: String = "zip content zip content zip content"
private const val SENTINEL_INT: Long = 0xFFFFFFFFL
private const val SENTINEL_SHORT: Int = 0xFFFF
private const val ZIP64_ID: Int = 0x0001
private const val AES_ID: Int = 0x9901
private const val STRONG_ID: Int = 0x0017
private const val ENCRYPTED: Int = 0x0001
private const val DESCRIPTOR: Int = 0x0008
private const val STRONG: Int = 0x0040
private const val AES_METHOD: Int = 99
private const val LINK_TYPE: Long = 0xA1FF0000L
private const val DIRECTORY_TYPE: Long = 0x41ED0000L
private const val DOS_MADE_BY: Int = 0x0014
private const val DESCRIPTOR_SIGNATURE: Int = 0x08074b50
private const val END_SIGNATURE: Int = 0x06054b50
private const val END_SIZE: Int = 22
private const val LOCAL_HEADER_SIZE: Int = 31
private const val NEGATIVE: Long = -1L
private const val BAD_DOS_DATE: Int = 0x0000
private const val BYTE_MASK: Int = 0xFF
private const val NAME: String = "a.txt"
private val OVERLONG_NUL: ByteArray = byteArrayOf(0xC0.toByte(), 0x80.toByte())
private val CP437_A_UMLAUT: ByteArray = byteArrayOf(0x84.toByte())
private const val INT_BYTES: Int = 4
private const val FAR_AWAY: Long = 1L shl 40
private const val DARWIN_MADE_BY: Int = 0x1314
private const val FILE_MODE: Int = 0x1A4
private const val DESCRIPTOR_COMPRESSED_SIZE_AT: Int = 8
private const val INSIDE: String = "PK\u0005\u0006 inside"

private fun content(): ByteArray = CONTENT.encodeToByteArray()

private fun extra(id: Int, vararg values: Long, width: Int = 8): ByteArray {
    val buffer = Buffer()
    buffer.writeShortLe(id.toShort())
    buffer.writeShortLe((values.size * width).toShort())
    values.forEach { value ->
        when (width == Long.SIZE_BYTES) {
            true -> buffer.writeLongLe(value)
            false -> buffer.writeIntLe(value.toInt())
        }
    }
    return buffer.readByteArray()
}

private fun descriptor(entry: RawEntry, isSigned: Boolean, isWide: Boolean): ByteArray {
    val buffer = Buffer()
    if (isSigned) buffer.writeIntLe(DESCRIPTOR_SIGNATURE)
    buffer.writeIntLe(entry.crc.toInt())
    listOf(entry.compressedSize, entry.size).forEach { value ->
        when (isWide) {
            true -> buffer.writeLongLe(value)
            false -> buffer.writeIntLe(value.toInt())
        }
    }
    return buffer.readByteArray()
}

private fun single(configure: RawEntry.() -> Unit): ByteString {
    val entry = RawEntry.deflated(name = NAME, content = content())
    entry.configure()
    return RawArchive(entry).build()
}

private fun zip64Archive(configure: RawArchive.() -> Unit): ByteString = archive {
    hasZip64 = true
    configure()
}

private fun archive(configure: RawArchive.() -> Unit): ByteString {
    val archive = RawArchive(RawEntry(name = NAME, content = content()))
    archive.configure()
    return archive.build()
}

private suspend fun readAll(bytes: ByteString) {
    val archive = open(bytes)
    archive.entries.forEach { entry -> archive.readBytes(entry) }
}

class HostileArchiveTest : FunSpec({
    test("reads what the raw builder makes") {
        open(single { }).text(NAME) shouldBe CONTENT
        open(archive { }).text(NAME) shouldBe CONTENT
    }

    test("refuses names that leave the target directory") {
        listOf("../evil.txt", "/etc/passwd", "a/../../b", "C:\\windows", "a\\..\\b", "./a", "").forEach { name ->
            shouldRefuse(
                bytes = RawArchive(RawEntry(name = name, content = content())).build(),
                failure = CompressionFailure.UnsafeEntry,
            )
        }
    }

    test("refuses duplicate entries and entries below a file") {
        val conflicts = listOf(
            listOf("a", "a"),
            listOf("a", "a/"),
            listOf("a/", "a"),
            listOf("a", "a/b"),
            listOf("a/b", "a"),
        )
        conflicts.forEach { names ->
            val entries = names.map { name -> RawEntry(name = name, content = ByteArray(0)) }
            shouldRefuse(bytes = RawArchive(entries).build(), failure = CompressionFailure.UnsafeEntry)
        }
        open(RawArchive(RawEntry("a/b", ByteArray(0)), RawEntry("a/", ByteArray(0))).build()).entries.size shouldBe 2
    }

    test("refuses entries whose data overlap, the overlap bomb") {
        val innerArchive = RawArchive(RawEntry(name = "b", content = content())).build()
        val inner = innerArchive.toByteArray()
        val quoted = inner.copyOfRange(fromIndex = 0, toIndex = LOCAL_HEADER_SIZE + CONTENT.length)
        val outer = RawEntry(name = "a", content = quoted)
        val second = RawEntry(name = "b", content = content())
        second.offset = LOCAL_HEADER_SIZE.toLong()
        shouldRefuse(bytes = RawArchive(outer, second).build(), failure = CompressionFailure.Corrupt)
        val first = RawEntry(name = "a", content = content())
        val shared = RawEntry(name = "a2", content = content())
        shared.offset = 0L
        shouldRefuse(bytes = RawArchive(first, shared).build(), failure = CompressionFailure.Corrupt)
    }

    test("refuses an entry whose data runs into the next entry or the central directory") {
        val stretched = RawEntry(name = "a", content = content())
        stretched.size += 1
        stretched.compressedSize += 1
        shouldRefuse(
            bytes = RawArchive(stretched, RawEntry(name = "b", content = content())).build(),
            failure = CompressionFailure.Corrupt,
        )
        shouldRefuse(bytes = RawArchive(stretched).build(), failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { offset = SENTINEL_INT - 1 }, failure = CompressionFailure.Corrupt)
    }

    test("refuses a wrong CRC-32 and wrong sizes when the content is read") {
        val crc = open(single { crc = crc xor 1L })
        refusal { crc.readBytes(crc.entries.single()) } shouldBe CompressionFailure.ChecksumMismatch
        val stored = open(archive { entries.single().crc = entries.single().crc xor 1L })
        refusal { stored.readBytes(stored.entries.single()) } shouldBe CompressionFailure.ChecksumMismatch
        val longer = open(single { size += 1 })
        refusal { longer.readBytes(longer.entries.single()) } shouldBe CompressionFailure.ChecksumMismatch
        val shorter = open(single { size -= 1 })
        refusal { shorter.readBytes(shorter.entries.single()) } shouldBe CompressionFailure.ChecksumMismatch
        val padded = open(
            single {
                data += byteArrayOf(0)
                compressedSize += 1
            },
        )
        refusal { padded.readBytes(padded.entries.single()) } shouldBe CompressionFailure.TrailingData
        val cut = open(
            single {
                data = data.copyOf(data.size - 1)
                compressedSize -= 1
            },
        )
        refusal { cut.readBytes(cut.entries.single()) } shouldBeIn
            listOf(CompressionFailure.Truncated, CompressionFailure.Corrupt)
    }

    test("refuses sizes that disagree between the headers") {
        shouldRefuse(bytes = single { localSize = size + 1 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { localCompressedSize = compressedSize + 1 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { localCrc = crc + 1 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(
            bytes = archive { entries.single().size = entries.single().size + 1 },
            failure = CompressionFailure.Corrupt,
        )
        shouldRefuse(
            bytes = archive {
                entries.single().name = "a/".encodeToByteArray()
                entries.single().localName = entries.single().name
            },
            failure = CompressionFailure.Corrupt,
        )
    }

    test("checks data descriptors with and without signature and with ZIP64 sizes") {
        listOf(true, false).forEach { isSigned ->
            val bytes = single {
                flags = flags or DESCRIPTOR
                localCrc = 0L
                localSize = 0L
                localCompressedSize = 0L
                descriptor = descriptor(entry = this, isSigned = isSigned, isWide = false)
            }
            open(bytes).text(NAME) shouldBe CONTENT
        }
        val wide = single {
            flags = flags or DESCRIPTOR
            localCompressedSize = SENTINEL_INT
            localSize = SENTINEL_INT
            localExtra = extra(ZIP64_ID, 0L, 0L)
            descriptor = descriptor(entry = this, isSigned = true, isWide = true)
        }
        open(wide).text(NAME) shouldBe CONTENT
        val wrong = single {
            flags = flags or DESCRIPTOR
            descriptor = descriptor(entry = this, isSigned = true, isWide = false)
            descriptor[descriptor.size - 1] = 1
        }
        shouldRefuse(bytes = wrong, failure = CompressionFailure.Corrupt)
        val missing = single { flags = flags or DESCRIPTOR }
        shouldRefuse(bytes = missing, failure = CompressionFailure.Corrupt)
    }

    test("refuses local headers that disagree with the central directory") {
        shouldRefuse(bytes = single { localName = "b.txt".encodeToByteArray() }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { localName = "a.tx".encodeToByteArray() }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { localFlags = 0 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { localMethod = 0 }, failure = CompressionFailure.Corrupt)
        open(archive { prefix = byteArrayOf(0, 0, 0, 0) }).text(NAME) shouldBe CONTENT
    }

    test("refuses encryption and unknown methods") {
        shouldRefuse(bytes = single { flags = flags or ENCRYPTED }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = single { flags = flags or STRONG }, failure = CompressionFailure.Unsupported)
        shouldRefuse(
            bytes = single { centralExtra = extra(AES_ID, 1L, width = INT_BYTES) },
            failure = CompressionFailure.Unsupported,
        )
        shouldRefuse(bytes = single { centralExtra = extra(STRONG_ID) }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = single { method = AES_METHOD }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = single { method = 1 }, failure = CompressionFailure.Unsupported)
    }

    test("refuses archives on several disks") {
        shouldRefuse(bytes = archive { disk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = archive { directoryDisk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = archive { diskEntries = 0 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = single { disk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(
            bytes = single {
                disk = SENTINEL_SHORT
                centralExtra = extra(ZIP64_ID, 1L, width = INT_BYTES)
            },
            failure = CompressionFailure.Unsupported,
        )
        shouldRefuse(bytes = zip64Archive { locatorDisk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = zip64Archive { locatorDisks = 2 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = zip64Archive { zip64Disk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = zip64Archive { zip64DiskEntries = 0L }, failure = CompressionFailure.Unsupported)
    }

    test("reads ZIP64 values and refuses bogus ones") {
        val wideEntry = single {
            size = SENTINEL_INT
            compressedSize = SENTINEL_INT
            offset = SENTINEL_INT
            localSize = SENTINEL_INT
            localCompressedSize = SENTINEL_INT
            centralExtra = extra(ZIP64_ID, CONTENT.length.toLong(), data.size.toLong(), 0L)
            localExtra = extra(ZIP64_ID, CONTENT.length.toLong(), data.size.toLong())
        }
        open(wideEntry).text(NAME) shouldBe CONTENT
        open(
            zip64Archive {
                totalEntries = SENTINEL_SHORT
                directorySize = SENTINEL_INT
            },
        ).text(NAME) shouldBe
            CONTENT
        shouldRefuse(bytes = single { size = SENTINEL_INT }, failure = CompressionFailure.Corrupt)
        val short = single {
            size = SENTINEL_INT
            centralExtra = extra(ZIP64_ID, 1L, width = INT_BYTES)
        }
        shouldRefuse(bytes = short, failure = CompressionFailure.Corrupt)
        val negative = single {
            size = SENTINEL_INT
            centralExtra = extra(ZIP64_ID, NEGATIVE)
        }
        shouldRefuse(bytes = negative, failure = CompressionFailure.Corrupt)
        shouldRefuse(
            bytes = single { centralExtra = extra(ZIP64_ID, 1L) + extra(ZIP64_ID, 1L) },
            failure = CompressionFailure.Corrupt,
        )
        shouldRefuse(bytes = single { centralExtra = byteArrayOf(1, 0, 0) }, failure = CompressionFailure.Corrupt)
        shouldRefuse(
            bytes = single { centralExtra = byteArrayOf(1, 0, INT_BYTES.toByte(), 0) },
            failure = CompressionFailure.Corrupt,
        )
        shouldRefuse(bytes = zip64Archive { zip64RecordSize = 0L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64RecordOffset = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64RecordOffset = NEGATIVE }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64Entries = 2L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64DirectorySize = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64DirectoryOffset = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { zip64Entries = NEGATIVE }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { directoryOffset = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = zip64Archive { disk = 2 }, failure = CompressionFailure.Corrupt)
    }

    test("refuses a central directory that does not end at its end record") {
        shouldRefuse(bytes = archive { directoryOffset = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { directorySize = 1L }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { totalEntries = 2 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { totalEntries = 0 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { directorySize = SENTINEL_INT }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { entries.single().offset = 1L }, failure = CompressionFailure.Corrupt)
        open(RawArchive().build()).entries shouldBe emptyList()
    }

    test("finds exactly one end record and nothing after it") {
        shouldRefuse(bytes = archive { trailing = byteArrayOf(0) }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = archive { commentLength = 1 }, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = ByteString(), failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = ByteString(ByteArray(END_SIZE)), failure = CompressionFailure.Corrupt)
        val fake = Buffer()
        fake.writeIntLe(END_SIGNATURE)
        fake.write(ByteArray(END_SIZE - Int.SIZE_BYTES - Short.SIZE_BYTES))
        fake.writeShortLe(0)
        val ambiguous = archive { comment = fake.readByteArray() }
        shouldRefuse(bytes = ambiguous, failure = CompressionFailure.Corrupt)
        open(archive { comment = INSIDE.encodeToByteArray() }).comment.size shouldBe INSIDE.length
    }

    test("refuses invalid UTF-8 names and names that disagree with their kind") {
        shouldRefuse(
            bytes = single {
                name = "a".encodeToByteArray() + OVERLONG_NUL
                localName = name
            },
            failure = CompressionFailure.Corrupt,
        )
        val cp437 = single {
            flags = 0
            name = "a".encodeToByteArray() + CP437_A_UMLAUT
            localName = name
        }
        val cp437Entry = open(cp437).entries.single()
        cp437Entry.path.value shouldBe "a\u00E4"
        val directoryLink = single {
            external = LINK_TYPE
            name = "l/".encodeToByteArray()
            localName = name
        }
        shouldRefuse(bytes = directoryLink, failure = CompressionFailure.Corrupt)
        shouldRefuse(bytes = single { external = DIRECTORY_TYPE }, failure = CompressionFailure.Corrupt)
        shouldRefuse(
            bytes = RawArchive(RawEntry(name = "d/", content = content())).build(),
            failure = CompressionFailure.Corrupt,
        )
        val dos = open(
            single {
                madeBy = DOS_MADE_BY
                external = DIRECTORY_TYPE
            },
        )
        dos.entries.single().mode shouldBe null
        open(single { date = BAD_DOS_DATE }).entries.single().modified shouldBe null
        val stored = RawEntry(name = "s", content = content())
        stored.compressedSize -= 1
        shouldRefuse(bytes = RawArchive(stored).build(), failure = CompressionFailure.Corrupt)
    }

    test("refuses every truncation of an archive") {
        listOf(INFO_ZIP, INFO_ZIP_64, BSDTAR_DEFLATED).forEach { text ->
            val bytes = base64(text)
            for (length in 0 until bytes.size) {
                shouldThrow<CompressionException> { readAll(bytes.substring(startIndex = 0, endIndex = length)) }
            }
        }
    }

    test("refuses or reads every corruption of the central directory, never anything else") {
        val bytes = base64(INFO_ZIP).toByteArray()
        for (index in 0 until bytes.size) {
            val corrupted = bytes.copyOf()
            corrupted[index] = (corrupted[index].toInt() xor BYTE_MASK).toByte()
            try {
                readAll(ByteString(corrupted))
            } catch (refused: CompressionException) {
                refused.failure shouldNotBe null
            }
        }
    }

    test("refuses an entry of another archive") {
        val first = open(archive { })
        val second = open(archive { })
        shouldThrow<IllegalArgumentException> { first.readBytes(second.entries.single()) }
        first.entry(NAME) shouldBe second.entry(NAME)
    }
    test("refuses an input that ends earlier than it said") {
        val shrinking = ShrinkingInput(archive { })
        val archive = ZipArchive.open(shrinking)
        shrinking.isShrunk = true
        refusal { archive.readBytes(archive.entries.single()) } shouldBe CompressionFailure.Truncated
        refusal { ZipArchive.open(shrinking) } shouldBe CompressionFailure.Truncated
    }

    test("refuses bogus bounds of the ZIP64 records") {
        shouldRefuse(bytes = zip64Archive { zip64DirectoryDisk = 1 }, failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = zip64Archive { zip64RecordOffset = FAR_AWAY }, failure = CompressionFailure.Corrupt)
        val negativeEntries = zip64Archive {
            totalEntries = SENTINEL_SHORT
            zip64Entries = NEGATIVE
        }
        shouldRefuse(bytes = negativeEntries, failure = CompressionFailure.Corrupt)
        val negativeSize = zip64Archive {
            directorySize = SENTINEL_INT
            zip64DirectorySize = NEGATIVE
        }
        shouldRefuse(bytes = negativeSize, failure = CompressionFailure.Corrupt)
        val negativeOffset = zip64Archive {
            directoryOffset = SENTINEL_INT
            zip64DirectoryOffset = NEGATIVE
        }
        shouldRefuse(bytes = negativeOffset, failure = CompressionFailure.Corrupt)
        val largeSize = zip64Archive {
            directorySize = SENTINEL_INT
            zip64DirectorySize = FAR_AWAY
        }
        shouldRefuse(bytes = largeSize, failure = CompressionFailure.Corrupt)
    }

    test("refuses a path below a file deeper down") {
        val entries = listOf(
            RawEntry(name = "a", content = ByteArray(0)),
            RawEntry(name = "a/b/c", content = ByteArray(0)),
        )
        shouldRefuse(bytes = RawArchive(entries).build(), failure = CompressionFailure.UnsafeEntry)
    }

    test("reads the mode of entries made on macOS") {
        open(single { madeBy = DARWIN_MADE_BY }).entries.single().mode shouldBe FILE_MODE
    }

    test("checks an unsigned descriptor followed by another entry and every value of a descriptor") {
        val first = RawEntry.deflated(name = "first", content = content())
        first.flags = first.flags or DESCRIPTOR
        first.descriptor = descriptor(entry = first, isSigned = false, isWide = false)
        val archive = open(RawArchive(first, RawEntry(name = "second", content = content())).build())
        archive.text("first") shouldBe CONTENT
        val wrongSize = single {
            flags = flags or DESCRIPTOR
            descriptor = descriptor(entry = this, isSigned = true, isWide = false)
            descriptor[DESCRIPTOR_COMPRESSED_SIZE_AT] = (descriptor[DESCRIPTOR_COMPRESSED_SIZE_AT] + 1).toByte()
        }
        shouldRefuse(bytes = wrongSize, failure = CompressionFailure.Corrupt)
    }
})
