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

import com.davils.kompress.zip.fixture.RawArchive
import com.davils.kompress.zip.fixture.RawEntry
import com.davils.kompress.zip.fixture.open
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlinx.io.bytestring.ByteString

private const val LEAP_YEAR: Int = 2_000
private const val CENTURY_YEAR: Int = 2_100
private const val COMMON_YEAR: Int = 1_981
private const val FEBRUARY: Int = 2
private const val APRIL: Int = 4
private const val LEAP_DAY: Int = 29
private const val LAST_DAY: Int = 31
private const val SHORT_LAST_DAY: Int = 30
private const val HOURS: Int = 24
private const val MINUTES: Int = 60
private const val ODD_SECOND: Int = 1
private const val SECONDS: Int = 60
private const val MONTHS: Int = 12
private const val SIZE: Int = 4
private const val HELLO: String = "hello"
private const val DEFLATED: Int = 8

private fun sameTimestamp(): ZipTimestamp =
    ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = LEAP_DAY, hour = 1, minute = 2, second = 2)

class ValuesTest : FunSpec({
    test("validates every field of a timestamp") {
        ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = LEAP_DAY).day shouldBe LEAP_DAY
        ZipTimestamp(year = ZipTimestamp.MAXIMUM_YEAR, month = MONTHS, day = LAST_DAY).year shouldBe
            ZipTimestamp.MAXIMUM_YEAR
        ZipTimestamp(year = COMMON_YEAR, month = APRIL, day = SHORT_LAST_DAY).month shouldBe APRIL
        shouldThrow<ValidationException> { ZipTimestamp(year = CENTURY_YEAR, month = FEBRUARY, day = LEAP_DAY) }
        shouldThrow<ValidationException> { ZipTimestamp(year = COMMON_YEAR, month = FEBRUARY, day = LEAP_DAY) }
        shouldThrow<ValidationException> { ZipTimestamp(year = COMMON_YEAR, month = APRIL, day = LAST_DAY) }
        shouldThrow<ValidationException> { ZipTimestamp(year = ZipTimestamp.MINIMUM_YEAR - 1, month = 1, day = 1) }
        shouldThrow<ValidationException> { ZipTimestamp(year = ZipTimestamp.MAXIMUM_YEAR + 1, month = 1, day = 1) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 0, day = 1) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = -1, day = 1) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = MONTHS + 1, day = 1) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 1, day = 0) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 1, day = 1, hour = HOURS) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 1, day = 1, minute = MINUTES) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 1, day = 1, second = ODD_SECOND) }
        shouldThrow<ValidationException> { ZipTimestamp(year = LEAP_YEAR, month = 1, day = 1, second = SECONDS) }
    }

    test("compares, hashes and shows a timestamp") {
        val timestamp = ZipTimestamp(
            year = LEAP_YEAR,
            month = FEBRUARY,
            day = LEAP_DAY,
            hour = 1,
            minute = 2,
            second = 2,
        )
        timestamp shouldBe ZipTimestamp(
            year = LEAP_YEAR,
            month = FEBRUARY,
            day = LEAP_DAY,
            hour = 1,
            minute = 2,
            second = 2,
        )
        timestamp.hashCode() shouldBe
            sameTimestamp().hashCode()
        timestamp.toString() shouldBe "2000-02-29T01:02:02"
        ZipTimestamp.Default.toString() shouldBe "1980-01-01T00:00:00"
        listOf(
            ZipTimestamp(year = COMMON_YEAR, month = FEBRUARY, day = 1, hour = 1, minute = 2, second = 2),
            ZipTimestamp(year = LEAP_YEAR, month = 1, day = LEAP_DAY, hour = 1, minute = 2, second = 2),
            ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = 1, hour = 1, minute = 2, second = 2),
            ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = LEAP_DAY, hour = 2, minute = 2, second = 2),
            ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = LEAP_DAY, hour = 1, minute = 1, second = 2),
            ZipTimestamp(year = LEAP_YEAR, month = FEBRUARY, day = LEAP_DAY, hour = 1, minute = 2, second = 0),
        ).forEach { other -> other shouldNotBe timestamp }
        timestamp.equals(HELLO) shouldBe false
    }

    test("reads only valid MS-DOS timestamps") {
        ZipTimestamp.fromDos(date = 0x21, time = 0) shouldBe ZipTimestamp.Default
        ZipTimestamp.fromDos(date = 0, time = 0) shouldBe null
        ZipTimestamp.fromDos(date = 0x1A1, time = 0) shouldBe null
        ZipTimestamp.fromDos(date = 0x5E, time = 0) shouldBe null
        ZipTimestamp.fromDos(date = 0x20, time = 0) shouldBe null
        ZipTimestamp.fromDos(date = 0x21, time = 0xC000) shouldBe null
        ZipTimestamp.fromDos(date = 0x21, time = 0x0780) shouldBe null
        ZipTimestamp.fromDos(date = 0x21, time = 0x001E) shouldBe null
    }

    test("compares, hashes and shows an entry") {
        val bytes = RawArchive(RawEntry(name = "a", content = HELLO.encodeToByteArray())).build()
        val entry = open(bytes).entries.single()
        val again = open(bytes).entries.single()
        entry shouldBe again
        entry.hashCode() shouldBe again.hashCode()
        entry.toString() shouldContain "\"a\""
        val bare = RawEntry(name = "bare", content = ByteArray(0))
        bare.madeBy = 0
        bare.date = 0
        val bareEntry = open(RawArchive(bare).build()).entries.single()
        bareEntry.toString() shouldContain "modified=none, mode=none"
        entry.equals(HELLO) shouldBe false
        entry.size shouldBe HELLO.length.toLong()
        entry.compressedSize shouldBe HELLO.length.toLong()
        entry.crc32 shouldNotBe 0L
        val renamed = open(RawArchive(RawEntry(name = "b", content = HELLO.encodeToByteArray())).build())
        renamed.entries.single() shouldNotBe entry
        open(bytes).toString() shouldBe "ZipArchive(entries=1)"
        open(bytes).limits shouldBe ZipLimits.Default
    }

    test("records the codes of the methods") {
        ZipMethod.Stored.code shouldBe 0
        ZipMethod.Deflated.code shouldBe DEFLATED
    }

    test("reads an input in memory within its bounds") {
        val input = RandomAccessInput.of(ByteString(HELLO.encodeToByteArray()))
        val into = ByteArray(SIZE)
        input.size shouldBe HELLO.length.toLong()
        input.read(at = 1L, into = into, offset = 0, length = SIZE) shouldBe SIZE
        into.decodeToString() shouldBe "ello"
        input.read(at = SIZE.toLong(), into = into, offset = 0, length = SIZE) shouldBe 1
        input.read(at = HELLO.length.toLong(), into = into, offset = 0, length = SIZE) shouldBe -1
        shouldThrow<IndexOutOfBoundsException> { input.read(at = -1L, into = into, offset = 0, length = 1) }
        shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = -1, length = 1) }
        shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = 0, length = -1) }
        shouldThrow<IndexOutOfBoundsException> { input.read(at = 0L, into = into, offset = 1, length = SIZE) }
        input.toString() shouldBe "RandomAccessInput(size=5)"
    }
})
