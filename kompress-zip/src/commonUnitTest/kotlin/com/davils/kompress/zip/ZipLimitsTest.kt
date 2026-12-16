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
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.EntryPath
import com.davils.kompress.zip.fixture.RawArchive
import com.davils.kompress.zip.fixture.RawEntry
import com.davils.kompress.zip.fixture.open
import com.davils.kompress.zip.fixture.shouldRefuse
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlinx.io.bytestring.ByteString

private const val NAME_LENGTH: Int = 8
private const val EXTRA_BYTES: Int = 8
private const val COMMENT_BYTES: Int = 4
private const val CONTENT_BYTES: Int = 16
private const val BOMB_BYTES: Int = 2 * 1_024 * 1_024
private const val LOW_RATIO: Int = 100
private const val HIGH_RATIO: Int = 2_000
private const val ENTRIES: Int = 3
private const val GIBIBYTE: Long = 1_024L * 1_024L * 1_024L
private const val DEFAULT_TOTAL: Long = 4L * GIBIBYTE
private const val DEFAULT_ENTRIES: Int = 65_536
private const val FIELD_HEADER: Int = 4
private const val UNKNOWN_ID: Byte = 0x55

private fun entries(count: Int): ByteArray {
    val archive = RawArchive(List(count) { index -> RawEntry(name = "e$index", content = ByteArray(CONTENT_BYTES)) })
    return archive.build().toByteArray()
}

private fun named(name: String): RawArchive = RawArchive(RawEntry(name = name, content = ByteArray(0)))

private fun extraOf(length: Int): ByteArray =
    byteArrayOf(UNKNOWN_ID, UNKNOWN_ID, (length - FIELD_HEADER).toByte(), 0) + ByteArray(length - FIELD_HEADER)

class ZipLimitsTest : FunSpec({
    test("has documented defaults") {
        val limits = ZipLimits.Default
        limits.maximumEntries shouldBe DEFAULT_ENTRIES
        limits.maximumNameLength shouldBe EntryPath.DEFAULT_MAXIMUM_LENGTH
        limits.maximumExtraBytes shouldBe ZipLimits.HARD_MAXIMUM_FIELD_BYTES
        limits.maximumCommentBytes shouldBe ZipLimits.HARD_MAXIMUM_FIELD_BYTES
        limits.maximumTotalBytes shouldBe DEFAULT_TOTAL
        limits.entry shouldBe DecompressionLimits.Default
    }

    test("accepts every bound at its ends and refuses one past them") {
        ZipLimits(
            maximumEntries = ZipLimits.HARD_MAXIMUM_ENTRIES,
            maximumNameLength = EntryPath.HARD_MAXIMUM_LENGTH,
            maximumExtraBytes = 0,
            maximumCommentBytes = 0,
            maximumTotalBytes = ZipLimits.HARD_MAXIMUM_TOTAL_BYTES,
        ).maximumExtraBytes shouldBe 0
        ZipLimits(maximumEntries = 1, maximumNameLength = 1, maximumTotalBytes = 0L).maximumEntries shouldBe 1
        shouldThrow<ValidationException> { ZipLimits(maximumEntries = 0) }
        shouldThrow<ValidationException> { ZipLimits(maximumEntries = ZipLimits.HARD_MAXIMUM_ENTRIES + 1) }
        shouldThrow<ValidationException> { ZipLimits(maximumNameLength = 0) }
        shouldThrow<ValidationException> { ZipLimits(maximumNameLength = EntryPath.HARD_MAXIMUM_LENGTH + 1) }
        shouldThrow<ValidationException> { ZipLimits(maximumExtraBytes = -1) }
        shouldThrow<ValidationException> { ZipLimits(maximumExtraBytes = ZipLimits.HARD_MAXIMUM_FIELD_BYTES + 1) }
        shouldThrow<ValidationException> { ZipLimits(maximumCommentBytes = -1) }
        shouldThrow<ValidationException> { ZipLimits(maximumCommentBytes = ZipLimits.HARD_MAXIMUM_FIELD_BYTES + 1) }
        shouldThrow<ValidationException> { ZipLimits(maximumTotalBytes = -1L) }
        shouldThrow<ValidationException> { ZipLimits(maximumTotalBytes = ZipLimits.HARD_MAXIMUM_TOTAL_BYTES + 1L) }
    }

    test("compares, hashes and shows every bound") {
        ZipLimits() shouldBe ZipLimits.Default
        ZipLimits().hashCode() shouldBe ZipLimits.Default.hashCode()
        ZipLimits(maximumEntries = 1) shouldNotBe ZipLimits.Default
        ZipLimits(maximumNameLength = 1) shouldNotBe ZipLimits.Default
        ZipLimits(maximumExtraBytes = 1) shouldNotBe ZipLimits.Default
        ZipLimits(maximumCommentBytes = 1) shouldNotBe ZipLimits.Default
        ZipLimits(maximumTotalBytes = 1L) shouldNotBe ZipLimits.Default
        ZipLimits(entry = DecompressionLimits(maximumRatio = 1)) shouldNotBe ZipLimits.Default
        ZipLimits.Default.equals("limits") shouldBe false
        ZipLimits.Default.toString() shouldContain "maximumEntries=65536"
    }

    test("bounds the number of entries") {
        val bytes = ByteString(entries(ENTRIES))
        open(bytes = bytes, limits = ZipLimits(maximumEntries = ENTRIES)).entries.size shouldBe ENTRIES
        shouldRefuse(
            bytes = bytes,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(maximumEntries = ENTRIES - 1),
        )
    }

    test("bounds the length of names") {
        val bytes = named("a".repeat(NAME_LENGTH)).build()
        open(bytes = bytes, limits = ZipLimits(maximumNameLength = NAME_LENGTH)).entries.size shouldBe 1
        shouldRefuse(
            bytes = bytes,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(maximumNameLength = NAME_LENGTH - 1),
        )
        val long = named("a".repeat(NAME_LENGTH * 3 + 1)).build()
        shouldRefuse(
            bytes = long,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(maximumNameLength = NAME_LENGTH),
        )
    }

    test("bounds the extra fields of both headers") {
        val central = named("a")
        central.entries.single().centralExtra = extraOf(EXTRA_BYTES)
        val local = named("a")
        local.entries.single().localExtra = extraOf(EXTRA_BYTES)
        listOf(central.build(), local.build()).forEach { bytes ->
            open(bytes = bytes, limits = ZipLimits(maximumExtraBytes = EXTRA_BYTES)).entries.size shouldBe 1
            shouldRefuse(
                bytes = bytes,
                failure = CompressionFailure.LimitExceeded,
                limits = ZipLimits(maximumExtraBytes = EXTRA_BYTES - 1),
            )
        }
    }

    test("bounds the comments of the archive and of entries") {
        val archive = named("a")
        archive.comment = ByteArray(COMMENT_BYTES)
        val entry = named("a")
        entry.entries.single().comment = ByteArray(COMMENT_BYTES)
        listOf(archive.build(), entry.build()).forEach { bytes ->
            open(bytes = bytes, limits = ZipLimits(maximumCommentBytes = COMMENT_BYTES)).entries.size shouldBe 1
            shouldRefuse(
                bytes = bytes,
                failure = CompressionFailure.LimitExceeded,
                limits = ZipLimits(maximumCommentBytes = COMMENT_BYTES - 1),
            )
        }
    }

    test("bounds the total size of all entries") {
        val bytes = ByteString(entries(ENTRIES))
        val total = (ENTRIES * CONTENT_BYTES).toLong()
        open(bytes = bytes, limits = ZipLimits(maximumTotalBytes = total)).entries.size shouldBe ENTRIES
        shouldRefuse(
            bytes = bytes,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(maximumTotalBytes = total - 1),
        )
    }

    test("bounds the size and the ratio of every entry") {
        val bytes = named("a").build()
        val sized = RawArchive(RawEntry(name = "a", content = ByteArray(CONTENT_BYTES))).build()
        val limit = DecompressionLimits(maximumOutputBytes = CONTENT_BYTES.toLong())
        open(bytes = sized, limits = ZipLimits(entry = limit)).entries.size shouldBe 1
        shouldRefuse(
            bytes = sized,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(entry = DecompressionLimits(maximumOutputBytes = CONTENT_BYTES - 1L)),
        )
        open(bytes).entries.size shouldBe 1
        val bomb = RawArchive(RawEntry.deflated(name = "bomb", content = ByteArray(BOMB_BYTES))).build()
        val archive = open(bytes = bomb, limits = ZipLimits(entry = DecompressionLimits(maximumRatio = HIGH_RATIO)))
        archive.readBytes(archive.entries.single()).size shouldBe BOMB_BYTES
        shouldRefuse(
            bytes = bomb,
            failure = CompressionFailure.LimitExceeded,
            limits = ZipLimits(entry = DecompressionLimits(maximumRatio = LOW_RATIO)),
        )
    }
})
