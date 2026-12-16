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

import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.fixture.PYTHON_PAX_GLOBAL
import com.davils.kompress.tar.fixture.USTAR_SMALL
import com.davils.kompress.tar.fixture.archive
import com.davils.kompress.tar.fixture.entries
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val SMALL: Int = 2
private const val SMALL_BYTES: Long = 2L

class TarValuesTest : FunSpec({
    test("entries compare, hash and show every property") {
        val [file, link] = entries(archive(USTAR_SMALL)).map { [entry, _] -> entry }
        val again = entries(archive(USTAR_SMALL)).first().first
        file shouldBe again
        file.hashCode() shouldBe again.hashCode()
        file shouldNotBe link
        file shouldNotBe Any()
        val [first, second] = entries(archive(PYTHON_PAX_GLOBAL)).map { [entry, _] -> entry }
        first shouldNotBe second
        file.toString() shouldContain "linkTarget=none"
        link.toString() shouldContain "userName=\"root\""
        link.linkTarget shouldBe EntryPath.parse("dir/hello.txt")
    }

    test("limits compare, hash, show and validate every bound") {
        val limits = TarLimits(
            maximumEntries = SMALL,
            maximumHeaderBytes = SMALL,
            maximumNameLength = SMALL,
            maximumEntryBytes = SMALL_BYTES,
            maximumTotalBytes = SMALL_BYTES,
        )
        limits shouldBe TarLimits(
            maximumEntries = SMALL,
            maximumHeaderBytes = SMALL,
            maximumNameLength = SMALL,
            maximumEntryBytes = SMALL_BYTES,
            maximumTotalBytes = SMALL_BYTES,
        )
        limits.hashCode() shouldBe limits.hashCode()
        limits shouldNotBe TarLimits.Default
        limits shouldNotBe Any()
        listOf(
            TarLimits(maximumEntries = SMALL),
            TarLimits(maximumHeaderBytes = SMALL),
            TarLimits(maximumNameLength = SMALL),
            TarLimits(maximumEntryBytes = SMALL_BYTES),
            TarLimits(maximumTotalBytes = SMALL_BYTES),
        ).forEach { changed -> changed shouldNotBe TarLimits.Default }
        TarLimits.Default.toString() shouldContain "maximumEntries=65536"
        shouldThrow<ValidationException> { TarLimits(maximumEntries = 0) }
        shouldThrow<ValidationException> { TarLimits(maximumHeaderBytes = TarLimits.HARD_MAXIMUM_HEADER_BYTES + 1) }
        shouldThrow<ValidationException> { TarLimits(maximumNameLength = EntryPath.HARD_MAXIMUM_LENGTH + 1) }
        shouldThrow<ValidationException> { TarLimits(maximumEntryBytes = -1L) }
        shouldThrow<ValidationException> { TarLimits(maximumTotalBytes = TarLimits.HARD_MAXIMUM_BYTES + 1L) }
    }
})
