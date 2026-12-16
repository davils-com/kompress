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
import com.davils.kompress.tar.fixture.GNU_LONG
import com.davils.kompress.tar.fixture.GNU_LONG_LINK
import com.davils.kompress.tar.fixture.GNU_SMALL
import com.davils.kompress.tar.fixture.PAX_LONG
import com.davils.kompress.tar.fixture.PAX_SMALL
import com.davils.kompress.tar.fixture.PYTHON_GNU_BASE256
import com.davils.kompress.tar.fixture.PYTHON_PAX_GLOBAL
import com.davils.kompress.tar.fixture.PYTHON_PAX_UTF8
import com.davils.kompress.tar.fixture.PYTHON_SPECIAL
import com.davils.kompress.tar.fixture.USTAR_PREFIX
import com.davils.kompress.tar.fixture.USTAR_SMALL
import com.davils.kompress.tar.fixture.archive
import com.davils.kompress.tar.fixture.entries
import com.davils.kompress.tar.fixture.inputOf
import com.davils.kompress.tar.fixture.readAll
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private const val FIXTURE_TIME: Long = 1_577_930_645L
private const val PYTHON_TIME: Long = 1_600_000_000L
private const val QUARTER_SECOND: Long = 250_000_000L
private const val FILE_MODE: Int = 0x1A4
private const val DIRECTORY_MODE: Int = 0x1ED
private const val PRIVATE_MODE: Int = 0x180
private const val BIG_USER: Long = 2_097_152L
private const val BIG_GROUP: Long = 4_194_304L
private const val DAY: Long = 86_400L
private const val GLOBAL_GROUP: Long = 42L
private const val HELLO: String = "hello\n"
private const val HELLO_PATH: String = "dir/hello.txt"
private const val LONG_NAME_LENGTH: Int = 120
private const val LONG_TARGET_LENGTH: Int = 110
private const val PREFIX_LENGTH: Int = 60
private const val ROOT_OWNER: String = "root"
private const val ROOT_GROUP: String = "wheel"
private const val DEEP: String = "dir/deep/"
private const val GLOBAL_OWNER: String = "global"
private val fixtureTime: Instant = Instant.fromEpochSeconds(FIXTURE_TIME)

class TarReaderTest : FunSpec({
    context("the same two entries are read from ustar, pax and GNU archives of bsdtar") {
        val fixtures = listOf(USTAR_SMALL, PAX_SMALL, GNU_SMALL)
        withData(nameFn = { text -> text.take(PREFIX_LENGTH) }, ts = fixtures) { fixture ->
            val read = entries(archive(fixture))
            read.map { (entry, _) -> entry.path.value } shouldBe listOf(HELLO_PATH, "dir/link")
            val (file, content) = read.first()
            content shouldBe HELLO
            file.type shouldBe TarEntryType.File
            file.size shouldBe HELLO.length.toLong()
            file.mode shouldBe FILE_MODE
            file.modificationTime shouldBe fixtureTime
            file.userName shouldBe ROOT_OWNER
            file.groupName shouldBe ROOT_GROUP
            file.userId shouldBe 0L
            file.linkTarget shouldBe null
            val link = read.last().first
            link.type shouldBe TarEntryType.SymbolicLink
            link.linkTarget shouldBe EntryPath.parse(HELLO_PATH)
            link.mode shouldBe DIRECTORY_MODE
        }
    }

    context("long names come from the pax path and the GNU long name") {
        withData(nameFn = { text -> text.take(PREFIX_LENGTH) }, ts = listOf(PAX_LONG, GNU_LONG)) { fixture ->
            val read = entries(archive(fixture))
            val directory = read.first().first
            directory.type shouldBe TarEntryType.Directory
            directory.path shouldBe EntryPath.parse(DEEP)
            val (file, content) = read.last()
            file.path.value shouldBe DEEP + "n".repeat(LONG_NAME_LENGTH) + ".txt"
            content shouldBe "long\n"
        }
    }

    test("the prefix field of ustar is joined to the name") {
        val (entry, content) = entries(archive(USTAR_PREFIX)).single()
        entry.path.value shouldBe "pre/" + "p".repeat(PREFIX_LENGTH) + "/" + "q".repeat(PREFIX_LENGTH) + ".txt"
        content shouldBe "prefix\n"
    }

    test("the GNU long link name is the target of a symbolic link") {
        val entry = entries(archive(GNU_LONG_LINK)).single().first
        entry.path.value shouldBe "lnk"
        entry.linkTarget?.value shouldBe "t".repeat(LONG_TARGET_LENGTH)
    }

    test("base-256 numbers of GNU carry large ids and times before 1970") {
        val (entry, content) = entries(archive(PYTHON_GNU_BASE256)).single()
        entry.userId shouldBe BIG_USER
        entry.groupId shouldBe BIG_GROUP
        entry.modificationTime shouldBe Instant.fromEpochSeconds(-DAY)
        entry.mode shouldBe PRIVATE_MODE
        content shouldBe "base256\n"
    }

    test("a global pax header applies to every following entry and the zero padding is accepted") {
        val read = entries(archive(PYTHON_PAX_GLOBAL))
        read.map { (entry, _) -> entry.userName } shouldBe listOf(GLOBAL_OWNER, GLOBAL_OWNER)
        read.map { (entry, _) -> entry.groupId } shouldBe listOf(GLOBAL_GROUP, GLOBAL_GROUP)
        read.map { (_, content) -> content } shouldBe listOf("a\n", "b\n")
    }

    test("pax records carry UTF-8 names and times with fractions") {
        val (entry, content) = entries(archive(PYTHON_PAX_UTF8)).single()
        entry.path.value shouldBe "grüße/ä.txt"
        entry.modificationTime shouldBe Instant.fromEpochSeconds(
            epochSeconds = PYTHON_TIME,
            nanosecondAdjustment = QUARTER_SECOND,
        )
        content shouldBe "umlaut\n"
    }

    test("hard links, devices and FIFOs are read with their kind") {
        val read = entries(archive(PYTHON_SPECIAL)).map { (entry, _) -> entry }
        read.map { entry -> entry.type } shouldBe listOf(
            TarEntryType.File,
            TarEntryType.HardLink,
            TarEntryType.CharacterDevice,
            TarEntryType.BlockDevice,
            TarEntryType.Fifo,
        )
        read[1].linkTarget shouldBe EntryPath.parse("file.txt")
        read.map { entry -> entry.userName } shouldBe List(read.size) { "" }
    }

    test("reading byte by byte gives the same entries") {
        entries(bytes = archive(PAX_LONG), chunk = 1) shouldBe entries(archive(PAX_LONG))
    }

    test("next skips unread content and returns null again after the end") {
        val reader = TarReader(inputOf(archive(USTAR_SMALL)))
        val first = reader.next()
        first?.path shouldBe EntryPath.parse(HELLO_PATH)
        val second = reader.next()
        second?.path shouldBe EntryPath.parse("dir/link")
        reader.content().readAll().size shouldBe 0
        reader.next() shouldBe null
        reader.next() shouldBe null
    }

    test("content is only readable for the current entry") {
        val reader = TarReader(inputOf(archive(USTAR_SMALL)))
        shouldThrow<IllegalStateException> { reader.content() }
        reader.next()
        val content = reader.content()
        val first = ByteArray(1)
        content.read(into = first, offset = 0, length = 1) shouldBe 1
        shouldThrow<IllegalArgumentException> { content.read(into = first, offset = 0, length = 0) }
        shouldThrow<IllegalArgumentException> { content.read(into = first, offset = 1, length = 1) }
        shouldThrow<IllegalArgumentException> { content.read(into = first, offset = -1, length = 1) }
        reader.next()
        shouldThrow<IllegalStateException> { content.read(into = first, offset = 0, length = 1) }
        reader.next()
        shouldThrow<IllegalStateException> { reader.content() }
    }

    test("an input that reads nothing is refused") {
        val reader = TarReader(ByteInput { _, _, _ -> 0 })
        shouldThrow<IllegalStateException> { reader.next() }
        shouldThrow<IllegalStateException> { reader.next() }
    }
})
