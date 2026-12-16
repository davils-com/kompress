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

package com.davils.kompress.core

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val DEFAULT_OUTPUT: Long = 256L * 1_024L * 1_024L
private const val DEFAULT_RATIO: Int = 1_100
private const val DEFAULT_METADATA: Int = 64 * 1_024
private const val DEFAULT_MEMBERS: Int = 65_536
private const val OTHER_WINDOW: Int = 65_536

class DecompressionLimitsTest : FunSpec({
    test("has documented defaults") {
        val limits = DecompressionLimits.Default
        limits.maximumOutputBytes shouldBe DEFAULT_OUTPUT
        limits.maximumRatio shouldBe DEFAULT_RATIO
        limits.maximumMetadataBytes shouldBe DEFAULT_METADATA
        limits.maximumMembers shouldBe DEFAULT_MEMBERS
        limits.maximumWindowBytes shouldBe DecompressionLimits.HARD_MAXIMUM_WINDOW_BYTES
    }

    test("accepts every bound at its ends") {
        DecompressionLimits(
            maximumOutputBytes = DecompressionLimits.HARD_MAXIMUM_OUTPUT_BYTES,
            maximumRatio = DecompressionLimits.HARD_MAXIMUM_RATIO,
            maximumMetadataBytes = 0,
            maximumMembers = DecompressionLimits.HARD_MAXIMUM_MEMBERS,
            maximumWindowBytes = DecompressionLimits.MINIMUM_WINDOW_BYTES,
        ).maximumMetadataBytes shouldBe 0
    }

    test("refuses every bound one past its range") {
        shouldThrow<ValidationException> { DecompressionLimits(maximumOutputBytes = 0L) }
        shouldThrow<ValidationException> {
            DecompressionLimits(maximumOutputBytes = DecompressionLimits.HARD_MAXIMUM_OUTPUT_BYTES + 1L)
        }
        shouldThrow<ValidationException> { DecompressionLimits(maximumRatio = 0) }
        shouldThrow<ValidationException> { DecompressionLimits(maximumMetadataBytes = -1) }
        shouldThrow<ValidationException> {
            DecompressionLimits(maximumMetadataBytes = DecompressionLimits.HARD_MAXIMUM_METADATA_BYTES + 1)
        }
        shouldThrow<ValidationException> { DecompressionLimits(maximumMembers = 0) }
        shouldThrow<ValidationException> {
            DecompressionLimits(maximumWindowBytes = DecompressionLimits.MINIMUM_WINDOW_BYTES - 1)
        }
        shouldThrow<ValidationException> {
            DecompressionLimits(maximumWindowBytes = DecompressionLimits.HARD_MAXIMUM_WINDOW_BYTES + 1)
        }
    }

    test("compares, hashes and shows every bound") {
        DecompressionLimits() shouldBe DecompressionLimits.Default
        DecompressionLimits().hashCode() shouldBe DecompressionLimits.Default.hashCode()
        DecompressionLimits(maximumRatio = 2) shouldNotBe DecompressionLimits.Default
        DecompressionLimits(maximumOutputBytes = 2L) shouldNotBe DecompressionLimits.Default
        DecompressionLimits(maximumMetadataBytes = 2) shouldNotBe DecompressionLimits.Default
        DecompressionLimits(maximumMembers = 2) shouldNotBe DecompressionLimits.Default
        DecompressionLimits(maximumWindowBytes = OTHER_WINDOW) shouldNotBe DecompressionLimits.Default
        DecompressionLimits.Default.equals("limits") shouldBe false
        DecompressionLimits.Default.toString() shouldContain "maximumRatio=1100"
    }
})
