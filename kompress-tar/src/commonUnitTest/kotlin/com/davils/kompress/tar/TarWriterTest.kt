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

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.fixture.blockRange
import com.davils.kompress.tar.fixture.blocksOf
import com.davils.kompress.tar.fixture.entries
import com.davils.kompress.tar.fixture.inputOf
import com.davils.kompress.tar.fixture.readAll
import com.davils.kompress.tar.fixture.single
import com.davils.kompress.tar.fixture.written
import com.davils.kompress.tar.internal.BLOCK_SIZE
import com.davils.kompress.tar.internal.EntryFields
import com.davils.kompress.tar.internal.SIZE_LENGTH
import com.davils.kompress.tar.internal.SIZE_OFFSET
import com.davils.kompress.tar.internal.TYPE_OFFSET
import com.davils.kompress.tar.internal.headerBlocks
import com.davils.kompress.tar.internal.numberField
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.pattern
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Instant

private const val PINNED: String =
    "ZGlyLw==!@96!MDAwMDc1NQAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMDAwMDAwMDAwMDAAMDA3NzYzACA1!@100!d" +
        "XN0YXIAMDA=!@64!MDAwMDAwMAAwMDAwMDAw.ZGlyL2hlbGxvLnR4dA==!@87!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMD" +
        "AwMDAwMDAwMDYAMDAwMDAwMDAwMDAAMDExNjIzACAw!@100!dXN0YXIAMDA=!@64!MDAwMDAwMAAwMDAwMDAw.aGVsbG8K.Z" +
        "GlyL2xpbms=!@92!MDAwMDc3NwAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAwMDAAMDAwMDAwMDAwMDAAMDEyNTA0ACAyaGVs" +
        "bG8udHh0!@91!dXN0YXIAMDA=!@64!MDAwMDAwMAAwMDAwMDAw.aGFyZA==!@96!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAA" +
        "MDAwMDAwMDAwMDAAMDAwMDAwMDAwMDAAMDEyNDU1ACAxZGlyL2hlbGxvLnR4dA==!@87!dXN0YXIAMDA=!@64!MDAwMDAwMA" +
        "AwMDAwMDAw.Li8uL0BQYXhIZWFkZXI=!@86!MDAwMDY0NAAwMDAwMDAwADAwMDAwMDAAMDAwMDAwMDAyNzIAMDAwMDAwMDAw" +
        "MDAAMDExNDc0ACB4!@100!dXN0YXIAMDA=!@64!MDAwMDAwMAAwMDAwMDAw.MTczIHBhdGg9w6QveHh4eHh4eHh4eHh4eHh4" +
        "eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4" +
        "eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4" +
        "eAoxMyBtdGltZT0xLjUK.Xy94eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh" +
        "4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eHh4eDAwMDA2NDQAMDAwMDAwMAAwMDAwMDAwADAwMDA" +
        "wMDAwMDA2ADAwMDAwMDAwMDAxADAzNjQwMgAgMA==!@100!dXN0YXIAMDA=!@64!MDAwMDAwMAAwMDAwMDAw.aGVsbG8K.."
private const val PAX_FLAG: Byte = 0x78
private const val FILE_FLAG: Byte = 0x30
private const val CUSTOM_MODE: Int = 0x1C0
private const val LONG_SEGMENT: Int = 90
private const val TOO_LONG: Int = 160
private const val BIG_SIZE: Long = 1L shl 34
private const val FRACTION: Long = 500_000_000L
private const val FUTURE: Long = 1L shl 40
private const val MAXIMUM_SEGMENTS: Int = 4
private const val MAXIMUM_CONTENT: Int = 1_500
private const val SHORT: Long = 5L
private const val MODE_OVERFLOW: Int = 0x1000
private const val HELLO_PATH: String = "dir/hello.txt"
private const val EMPTY_FILE_BLOCKS: Int = 3
private const val HELLO_TEXT: String = "hello\n"
private val hello: ByteString = HELLO_TEXT.encodeToByteString()

private suspend fun pinnedArchive(): ByteArray = written {
    directory(EntryPath.parse("dir/"))
    file(path = EntryPath.parse(HELLO_PATH), content = hello)
    symbolicLink(path = EntryPath.parse("dir/link"), target = EntryPath.parse(HELLO_PATH))
    hardLink(path = EntryPath.parse("hard"), target = EntryPath.parse(HELLO_PATH))
    file(
        path = EntryPath.parse("\u00e4/" + "x".repeat(TOO_LONG)),
        content = hello,
        modificationTime = Instant.fromEpochSeconds(epochSeconds = 1L, nanosecondAdjustment = FRACTION),
    )
}

class TarWriterTest : FunSpec({
    test("the output is pinned to fixed bytes") {
        blocksOf(pinnedArchive()) shouldBe PINNED
    }

    test("the written archive reads back with the defaults") {
        val read = entries(pinnedArchive())
        read.map { (entry, _) -> entry.type } shouldBe listOf(
            TarEntryType.Directory,
            TarEntryType.File,
            TarEntryType.SymbolicLink,
            TarEntryType.HardLink,
            TarEntryType.File,
        )
        val (file, content) = read[1]
        content shouldBe HELLO_TEXT
        file.mode shouldBe TarWriter.DEFAULT_FILE_MODE
        file.modificationTime shouldBe TarWriter.EPOCH
        file.userName shouldBe ""
        val (directory, _, symbolicLink, hardLink) = read.map { (entry, _) -> entry }
        directory.mode shouldBe TarWriter.DEFAULT_DIRECTORY_MODE
        symbolicLink.linkTarget shouldBe EntryPath.parse(HELLO_PATH)
        hardLink.linkTarget shouldBe EntryPath.parse(HELLO_PATH)
    }

    test("names that ustar cannot hold go into a pax header, others are split at a /") {
        val split = "a".repeat(LONG_SEGMENT) + "/" + "b".repeat(LONG_SEGMENT)
        val unsplittable = "c".repeat(TOO_LONG)
        val names = listOf(
            split,
            unsplittable,
            "\u00e4.txt",
            "d/" + "e".repeat(TOO_LONG) + "/f",
            "g".repeat(TOO_LONG) + "/",
        )
        names.forEach { name ->
            val path = EntryPath.parse(name)
            val bytes = written {
                if (path.isDirectory) directory(path)
                if (!path.isDirectory) file(path = path, content = hello)
            }
            single(bytes).path shouldBe path
        }
        written { file(path = EntryPath.parse(split), content = hello) }[TYPE_OFFSET] shouldBe FILE_FLAG
        written { file(path = EntryPath.parse(unsplittable), content = hello) }[TYPE_OFFSET] shouldBe PAX_FLAG
    }

    test("links with long or relative targets read back to the same target") {
        val target = EntryPath.parse("x/" + "y".repeat(TOO_LONG) + "/")
        val bytes = written {
            symbolicLink(path = EntryPath.parse("a/b/link"), target = target)
            symbolicLink(path = EntryPath.parse("a/b/up"), target = EntryPath.parse("a/b"))
            symbolicLink(path = EntryPath.parse("a/b/c/l"), target = EntryPath.parse("a/b/"))
            symbolicLink(path = EntryPath.parse("u"), target = EntryPath.parse("\u00e4"))
            hardLink(path = EntryPath.parse("hard"), target = target)
        }
        entries(bytes).map { (entry, _) -> entry.linkTarget } shouldBe listOf(
            target,
            EntryPath.parse("a/b"),
            EntryPath.parse("a/b/"),
            EntryPath.parse("\u00e4"),
            target,
        )
    }

    test("times outside ustar and every mode read back") {
        val times = listOf(
            Instant.fromEpochSeconds(epochSeconds = -1L, nanosecondAdjustment = FRACTION),
            Instant.fromEpochSeconds(-SHORT),
            Instant.fromEpochSeconds(epochSeconds = 1L, nanosecondAdjustment = FRACTION),
            Instant.fromEpochSeconds(FUTURE),
        )
        times.forEach { time ->
            val bytes = written {
                file(
                    path = EntryPath.parse("t"),
                    content = hello,
                    mode = CUSTOM_MODE,
                    modificationTime = time,
                )
            }
            val entry = entries(bytes).single().first
            entry.modificationTime shouldBe time
            entry.mode shouldBe CUSTOM_MODE
        }
    }

    test("a size of 8 GiB or more is written to a pax header and as a base-256 number") {
        val fields = EntryFields(flag = '0', name = "big", mode = 0, modificationTime = TarWriter.EPOCH).withSize(
            BIG_SIZE,
        )
        val blocks = headerBlocks(fields)
        val records = blocks.blockRange(1..1).decodeToString()
        records.trimEnd('\u0000') shouldBe "20 size=17179869184\n"
        numberField(
            block = blocks.blockRange(2..2),
            offset = SIZE_OFFSET,
            length = SIZE_LENGTH,
            field = "size",
        ) shouldBe
            BIG_SIZE
    }

    test("random files round trip") {
        val segments = Arb.list(Arb.pattern("[a-z0-9_]{1,12}"), 1..MAXIMUM_SEGMENTS)
        val contents = Arb.byteArray(length = Arb.int(0..MAXIMUM_CONTENT), content = Arb.byte())
        checkAll(segments, contents) { names, content ->
            val path = EntryPath.parse(names.joinToString("/"))
            val reader = TarReader(inputOf(written { file(path = path, content = ByteString(content)) }))
            val entry = reader.next()
            entry?.path shouldBe path
            reader.content().readAll() shouldBe content
            reader.next() shouldBe null
        }
    }

    test("invalid calls are refused and a failed writer writes no end") {
        val writer = TarWriter { _, _, _ -> }
        shouldThrow<IllegalArgumentException> { writer.directory(EntryPath.parse("d")) }
        shouldThrow<IllegalArgumentException> { writer.file(path = EntryPath.parse("d/"), content = hello) }
        val emptyInput = inputOf(ByteArray(0))
        shouldThrow<IllegalArgumentException> {
            writer.file(
                path = EntryPath.parse("d/"),
                size = 0L,
                content = emptyInput,
            )
        }
        shouldThrow<IllegalArgumentException> {
            writer.file(
                path = EntryPath.parse("f"),
                content = hello,
                mode = MODE_OVERFLOW,
            )
        }
        shouldThrow<IllegalArgumentException> { writer.file(path = EntryPath.parse("f"), content = hello, mode = -1) }
        shouldThrow<IllegalArgumentException> {
            writer.file(
                path = EntryPath.parse("f"),
                size = -1L,
                content = inputOf(ByteArray(0)),
            )
        }
        shouldThrow<IllegalArgumentException> {
            writer.symbolicLink(
                path = EntryPath.parse("l/"),
                target = EntryPath.parse("f"),
            )
        }
        shouldThrow<IllegalArgumentException> {
            writer.hardLink(
                path = EntryPath.parse("l/"),
                target = EntryPath.parse("f"),
            )
        }
        shouldThrow<IllegalArgumentException> { writer.file(path = EntryPath.parse("\ud800"), content = hello) }
        val sink = Buffer()
        val failing = TarWriter { from, offset, length ->
            sink.write(
                from,
                startIndex = offset,
                endIndex = offset + length,
            )
        }
        shouldThrow<IllegalArgumentException> {
            failing.file(
                path = EntryPath.parse("f"),
                size = SHORT,
                content = inputOf(ByteArray(1)),
            )
        }
        shouldThrow<IllegalStateException> { failing.directory(EntryPath.parse("d/")) }
        val before = sink.size
        failing.finish()
        sink.size shouldBe before
        val finished = TarWriter { _, _, _ -> }
        finished.finish()
        finished.finish()
        shouldThrow<IllegalStateException> { finished.directory(EntryPath.parse("d/")) }
        val empty = ByteInput { _, _, _ -> -1 }
        written { file(path = EntryPath.parse("e"), size = 0L, content = empty) }.size shouldBe
            BLOCK_SIZE * EMPTY_FILE_BLOCKS
    }
})
