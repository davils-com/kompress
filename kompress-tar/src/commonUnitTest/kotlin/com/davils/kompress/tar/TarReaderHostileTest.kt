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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.fixture.GNU_LONG
import com.davils.kompress.tar.fixture.PAX_LONG
import com.davils.kompress.tar.fixture.PAX_SMALL
import com.davils.kompress.tar.fixture.PYTHON_PAX_GLOBAL
import com.davils.kompress.tar.fixture.USTAR_SMALL
import com.davils.kompress.tar.fixture.archive
import com.davils.kompress.tar.fixture.blockRange
import com.davils.kompress.tar.fixture.entries
import com.davils.kompress.tar.fixture.field
import com.davils.kompress.tar.fixture.inputOf
import com.davils.kompress.tar.fixture.patched
import com.davils.kompress.tar.fixture.refusal
import com.davils.kompress.tar.fixture.resummed
import com.davils.kompress.tar.fixture.single
import com.davils.kompress.tar.fixture.withHeader
import com.davils.kompress.tar.fixture.written
import com.davils.kompress.tar.internal.BLOCK_SIZE
import com.davils.kompress.tar.internal.CHECKSUM_LENGTH
import com.davils.kompress.tar.internal.CHECKSUM_OFFSET
import com.davils.kompress.tar.internal.LINK_NAME_OFFSET
import com.davils.kompress.tar.internal.MAGIC_OFFSET
import com.davils.kompress.tar.internal.MODE_OFFSET
import com.davils.kompress.tar.internal.NAME_LENGTH
import com.davils.kompress.tar.internal.NAME_OFFSET
import com.davils.kompress.tar.internal.SIZE_LENGTH
import com.davils.kompress.tar.internal.SIZE_OFFSET
import com.davils.kompress.tar.internal.TIME_LENGTH
import com.davils.kompress.tar.internal.TIME_OFFSET
import com.davils.kompress.tar.internal.TYPE_OFFSET
import com.davils.kompress.tar.internal.USER_NAME_OFFSET
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val LINK_HEADER: Int = 2
private const val GNU_LAST_BLOCK: Int = 6
private const val OCTAL_RADIX: Int = 8
private const val MAGIC_LENGTH: Int = 8
private const val BASE256_FRAME: Int = 3
private const val NUL: String = "\u0000"
private const val OVERLONG_DIGITS: Int = 19
private const val NEGATIVE_MILLISECONDS: Long = -1_500L
private const val PAX_GROUP: Long = 8L
private const val END_BLOCK: Int = 3
private const val GNU_LONG_DATA: Int = 2
private const val GNU_LONG_HEADER: Int = 1
private const val PAX_HEADER_SIZE: Int = 193
private const val LONG_NAME_SIZE: Int = 134
private const val EARLY_END: Int = 130
private const val LONG_NAME_LENGTH: Int = 133
private const val HELLO_SIZE: Long = 6L
private const val HIGH_BYTE: Byte = -28
private const val MEBIBYTE: Int = 1_024 * 1_024
private const val ZERO_BLOCKS: Int = 2
private const val GARBAGE: Byte = 7
private const val BIG_SIZE: String = "00000010000 "
private const val GIANT_SIZE: String = "77777777777 "
private const val NEGATIVE_SIZE: String = "ÿÿÿÿÿÿÿÿÿÿÿÿ"

private fun ustar(): ByteArray = archive(USTAR_SMALL)

private suspend fun paxArchive(records: String, type: Char = 'x'): ByteArray {
    val base = written { file(path = EntryPath.parse("a.txt"), content = ByteString(1)) }
    val data = records.encodeToByteArray()
    val padded = ByteArray(BLOCK_SIZE).also { block -> data.copyInto(block) }
    val size = data.size.toString(radix = OCTAL_RADIX).padStart(SIZE_LENGTH - 1, '0')
    val typed = base.blockRange(0..0).patched(offset = TYPE_OFFSET, text = type.toString())
    val header = typed.patched(offset = SIZE_OFFSET, text = "$size\u0000").resummed(0)
    return header + padded + base
}

private fun record(entry: String): String {
    val body = " $entry\n"
    var length = body.length + body.length.toString().length
    if (length.toString().length > body.length.toString().length) length++
    return "$length$body"
}

class TarReaderHostileTest : FunSpec({
    test("a wrong checksum is refused and the signed sum of old writers is accepted") {
        refusal(ustar().patched(offset = NAME_OFFSET, text = "x")) shouldBe CompressionFailure.ChecksumMismatch
        val highName = archive(PAX_SMALL).patched(offset = NAME_OFFSET, bytes = byteArrayOf(HIGH_BYTE))
        val signed = highName.resummed(
            block = 0,
            signed = true,
        )
        entries(signed) shouldHaveSize 2
        refusal(ustar().patched(offset = CHECKSUM_OFFSET, text = NUL.repeat(CHECKSUM_LENGTH))) shouldBe
            CompressionFailure.ChecksumMismatch
    }

    context("numeric fields are strictly octal or base-256") {
        withData(
            ts = listOf(
                "0000000x006 " to CompressionFailure.Corrupt,
                "000000 0006 " to CompressionFailure.Corrupt,
                "\u0080\u0001" + NUL.repeat(SIZE_LENGTH - BASE256_FRAME) + "\u0006" to CompressionFailure.Unsupported,
                NEGATIVE_SIZE to CompressionFailure.Corrupt,
                BIG_SIZE to CompressionFailure.Truncated,
            ),
        ) { (size, failure) ->
            refusal(ustar().withHeader(block = 0, offset = SIZE_OFFSET, text = size)) shouldBe
                failure
        }
    }

    test("octal fields accept leading spaces, NUL or space termination and base-256 values") {
        val accepted = listOf(
            "      6\u0000    ",
            "00000000006\u0000",
            "000000000006",
            "\u0080" + "\u0000".repeat(10) + "\u0006",
        )
        accepted.forEach { size ->
            entries(ustar().withHeader(block = 0, offset = SIZE_OFFSET, text = size)).first().first.size shouldBe
                HELLO_SIZE
        }
        refusal(ustar().withHeader(block = 0, offset = MODE_OFFSET, text = "0006z4 \u0000")) shouldBe
            CompressionFailure.Corrupt
        val spaced = entries(ustar().withHeader(block = 0, offset = MODE_OFFSET, text = " ".repeat(MAGIC_LENGTH)))
        spaced.first().first.mode shouldBe 0
        val overflow = "\u00ff\u0080" + NUL.repeat(TIME_LENGTH - 2)
        refusal(ustar().withHeader(block = 0, offset = TIME_OFFSET, text = overflow)) shouldBe
            CompressionFailure.Unsupported
    }

    test("an archive truncated anywhere is refused") {
        listOf(archive(USTAR_SMALL), archive(PAX_LONG), archive(GNU_LONG)).forEach { bytes ->
            for (length in 0 until bytes.size) {
                refusal(bytes.copyOf(length)) shouldBe CompressionFailure.Truncated
            }
        }
    }

    test("the end of the archive is two zero blocks followed by nothing but zeros") {
        val complete = ustar()
        refusal(complete.copyOf(complete.size - BLOCK_SIZE)) shouldBe CompressionFailure.Truncated
        refusal(complete + byteArrayOf(GARBAGE)) shouldBe CompressionFailure.TrailingData
        entries(complete + ByteArray(MEBIBYTE - ZERO_BLOCKS * BLOCK_SIZE)) shouldHaveSize 2
        refusal(complete + ByteArray(MEBIBYTE + 1)) shouldBe CompressionFailure.TrailingData
        val loneZero = complete.copyOf(END_BLOCK * BLOCK_SIZE) +
            ByteArray(BLOCK_SIZE) +
            complete.blockRange(0..0)
        refusal(loneZero) shouldBe CompressionFailure.Corrupt
    }

    test("unsafe names and link targets are refused") {
        refusal(ustar().withHeader(block = 0, offset = NAME_OFFSET, text = field("../evil", NAME_LENGTH))) shouldBe
            CompressionFailure.UnsafeEntry
        refusal(ustar().withHeader(block = 0, offset = NAME_OFFSET, text = field("/etc/passwd", NAME_LENGTH))) shouldBe
            CompressionFailure.UnsafeEntry
        listOf("../../escape", "/etc/shadow", "a//b", "..").forEach { target ->
            refusal(
                ustar().withHeader(block = LINK_HEADER, offset = LINK_NAME_OFFSET, text = field(target, NAME_LENGTH)),
            ) shouldBe
                CompressionFailure.UnsafeEntry
        }
        val inside = ustar().withHeader(
            block = LINK_HEADER,
            offset = LINK_NAME_OFFSET,
            text = field("./x/../y/", NAME_LENGTH),
        )
        val link = entries(inside).last()
        link.first.linkTarget shouldBe EntryPath.parse("dir/y/")
        val tooLong = ustar().withHeader(block = LINK_HEADER, offset = LINK_NAME_OFFSET, text = "a".repeat(NAME_LENGTH))
        refusal(tooLong, TarLimits(maximumNameLength = NAME_LENGTH - 1)) shouldBe CompressionFailure.LimitExceeded
    }

    test("names that are not UTF-8 or mark a file as a directory are refused") {
        listOf(NAME_OFFSET, USER_NAME_OFFSET).forEach { offset ->
            val patched = ustar().patched(offset = offset, bytes = byteArrayOf(HIGH_BYTE))
            refusal(patched.resummed(0)) shouldBe CompressionFailure.Unsupported
        }
        refusal(ustar().withHeader(block = 0, offset = NAME_OFFSET, text = field("dir/", NAME_LENGTH))) shouldBe
            CompressionFailure.Corrupt
        val directory = ustar().withHeader(block = LINK_HEADER, offset = TYPE_OFFSET, text = "5")
        refusal(
            directory.withHeader(block = LINK_HEADER, offset = SIZE_OFFSET, text = "00000000001 "),
        ) shouldBe CompressionFailure.Corrupt
    }

    test("unknown formats and entry types are refused") {
        refusal(ustar().withHeader(block = 0, offset = MAGIC_OFFSET, text = NUL.repeat(MAGIC_LENGTH))) shouldBe
            CompressionFailure.Unsupported
        listOf("S", "D", "V", "X").forEach { type ->
            refusal(ustar().withHeader(block = 0, offset = TYPE_OFFSET, text = type)) shouldBe
                CompressionFailure.Unsupported
        }
    }

    test("the root directory is passed over and a leading ./ is dropped") {
        val base = written {
            directory(EntryPath.parse("xx/"))
            file(path = EntryPath.parse("xx/f"), content = ByteString(1))
        }
        val rooted = base
            .withHeader(block = 0, offset = NAME_OFFSET, text = field("./", NAME_LENGTH))
            .withHeader(block = 1, offset = NAME_OFFSET, text = field("././xx/f", NAME_LENGTH))
        entries(rooted).map { (entry, _) -> entry.path.value } shouldBe listOf("xx/f")
        val dot = base.withHeader(block = 0, offset = NAME_OFFSET, text = field(".", NAME_LENGTH))
        entries(dot) shouldHaveSize 1
        refusal(base.withHeader(block = 0, offset = NAME_OFFSET, text = field("", NAME_LENGTH))) shouldBe
            CompressionFailure.UnsafeEntry
    }

    test("pax headers override the ustar fields, and an empty value restores them") {
        val overridden = single(paxArchive(record("path=b.txt") + record("uname=u") + record("comment=x")))
        overridden.path.value shouldBe "b.txt"
        overridden.userName shouldBe "u"
        single(paxArchive(record("path="))).path.value shouldBe "a.txt"
        single(paxArchive(records = record("uname=g"), type = 'g')).userName shouldBe "g"
        single(paxArchive(records = record("uname="), type = 'g')).userName shouldBe ""
        val time = single(paxArchive(record("mtime=-1.5"))).modificationTime
        time.toEpochMilliseconds() shouldBe NEGATIVE_MILLISECONDS
        val owners = single(paxArchive(record("size=1") + record("uid=7") + record("gid=8") + record("gname=gg")))
        owners.groupId shouldBe PAX_GROUP
        owners.groupName shouldBe "gg"
    }

    context("malformed or unsupported pax records are refused") {
        withData(
            ts = listOf(
                "5 a=b" to CompressionFailure.Corrupt,
                "x a=b\n" to CompressionFailure.Corrupt,
                "3 a=b\n" to CompressionFailure.Corrupt,
                "99 a=b\n" to CompressionFailure.Corrupt,
                "6 a=b\u0000" to CompressionFailure.Corrupt,
                "6 =ab\n" to CompressionFailure.Corrupt,
                "6 abc\n" to CompressionFailure.Corrupt,
                "6a=bc\n" to CompressionFailure.Corrupt,
                record("size=x1") to CompressionFailure.Corrupt,
                record("size=" + "1".repeat(OVERLONG_DIGITS)) to CompressionFailure.Corrupt,
                record("mtime=1.") to CompressionFailure.Corrupt,
                record("mtime=.5") to CompressionFailure.Corrupt,
                record("mtime=1.0000000001") to CompressionFailure.Corrupt,
                record("GNU.sparse.size=1") to CompressionFailure.Unsupported,
                record("size=1025") to CompressionFailure.Truncated,
                record("uid=-1") to CompressionFailure.Corrupt,
                "12345" to CompressionFailure.Corrupt,
                "9 a=b\n" to CompressionFailure.Corrupt,
            ),
        ) { (records, failure) -> refusal(paxArchive(records)) shouldBe failure }
        refusal(paxArchive(records = record("size=1"), type = 'g')) shouldBe CompressionFailure.Unsupported
    }

    test("extended headers must precede exactly one entry") {
        val pax = archive(PAX_SMALL)
        val twice = pax.blockRange(0..1) + pax
        refusal(twice) shouldBe CompressionFailure.Corrupt
        val dangling = pax.blockRange(0..1) + ByteArray(2 * BLOCK_SIZE)
        refusal(dangling) shouldBe CompressionFailure.Corrupt
        val globalAfterLocal = pax.blockRange(0..1) + archive(PYTHON_PAX_GLOBAL)
        refusal(globalAfterLocal) shouldBe CompressionFailure.Corrupt
        val gnu = archive(GNU_LONG)
        val longTwice = gnu.blockRange(0..GNU_LONG_DATA) + gnu.blockRange(GNU_LONG_HEADER..GNU_LAST_BLOCK)
        refusal(longTwice) shouldBe CompressionFailure.Corrupt
        val linkTwice = gnu.withHeader(block = GNU_LONG_HEADER, offset = TYPE_OFFSET, text = "K")
        val doubled = linkTwice.blockRange(0..GNU_LONG_DATA) + linkTwice.blockRange(GNU_LONG_HEADER..GNU_LAST_BLOCK)
        refusal(doubled) shouldBe CompressionFailure.Corrupt
        refusal(gnu.blockRange(0..GNU_LONG_DATA) + ByteArray(2 * BLOCK_SIZE)) shouldBe CompressionFailure.Corrupt
        refusal(linkTwice.blockRange(0..GNU_LONG_DATA) + ByteArray(2 * BLOCK_SIZE)) shouldBe CompressionFailure.Corrupt
        val early = gnu.patched(offset = GNU_LONG_DATA * BLOCK_SIZE + EARLY_END, bytes = byteArrayOf(0))
        refusal(early) shouldBe CompressionFailure.Corrupt
    }

    test("every limit holds at the limit and refuses one past it") {
        val pax = archive(PAX_LONG)
        val gnu = archive(GNU_LONG)
        entries(pax, TarLimits(maximumHeaderBytes = PAX_HEADER_SIZE)) shouldHaveSize 2
        refusal(pax, TarLimits(maximumHeaderBytes = PAX_HEADER_SIZE - 1)) shouldBe CompressionFailure.LimitExceeded
        entries(gnu, TarLimits(maximumHeaderBytes = LONG_NAME_SIZE)) shouldHaveSize 2
        refusal(gnu, TarLimits(maximumHeaderBytes = LONG_NAME_SIZE - 1)) shouldBe CompressionFailure.LimitExceeded
        entries(gnu, TarLimits(maximumNameLength = LONG_NAME_LENGTH)) shouldHaveSize 2
        refusal(gnu, TarLimits(maximumNameLength = LONG_NAME_LENGTH - 1)) shouldBe CompressionFailure.LimitExceeded
        entries(ustar(), TarLimits(maximumEntries = 2)) shouldHaveSize 2
        refusal(ustar(), TarLimits(maximumEntries = 1)) shouldBe CompressionFailure.LimitExceeded
        refusal(archive(PYTHON_PAX_GLOBAL), TarLimits(maximumEntries = 2)) shouldBe CompressionFailure.LimitExceeded
        entries(ustar(), TarLimits(maximumEntryBytes = HELLO_SIZE, maximumTotalBytes = HELLO_SIZE)) shouldHaveSize 2
        refusal(ustar(), TarLimits(maximumEntryBytes = HELLO_SIZE - 1)) shouldBe CompressionFailure.LimitExceeded
        refusal(ustar(), TarLimits(maximumTotalBytes = HELLO_SIZE - 1)) shouldBe CompressionFailure.LimitExceeded
    }

    test("a giant extended header is refused before it is read") {
        val giant = archive(PAX_SMALL).withHeader(block = 0, offset = SIZE_OFFSET, text = GIANT_SIZE)
        refusal(giant) shouldBe CompressionFailure.LimitExceeded
        val longName = archive(GNU_LONG).withHeader(block = GNU_LONG_HEADER, offset = SIZE_OFFSET, text = GIANT_SIZE)
        refusal(longName) shouldBe CompressionFailure.LimitExceeded
    }

    test("a truncated content stays truncated") {
        val reader = TarReader(inputOf(ustar().copyOf(BLOCK_SIZE + 2)))
        reader.next()
        val content = reader.content()
        val buffer = ByteArray(BLOCK_SIZE)
        content.read(into = buffer, offset = 0, length = BLOCK_SIZE) shouldBe 2
        shouldThrow<CompressionException> { content.read(into = buffer, offset = 0, length = BLOCK_SIZE) }
        shouldThrow<CompressionException> { content.read(into = buffer, offset = 0, length = BLOCK_SIZE) }
    }

    test("a refused archive leaves the reader unusable") {
        val reader = TarReader(inputOf(ustar().patched(offset = NAME_OFFSET, text = "x")))
        shouldThrow<CompressionException> { reader.next() }
        shouldThrow<IllegalStateException> { reader.next() }
    }
})
