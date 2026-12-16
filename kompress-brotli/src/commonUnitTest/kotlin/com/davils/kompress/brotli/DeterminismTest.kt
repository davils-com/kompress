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

package com.davils.kompress.brotli

import com.davils.kompress.brotli.fixture.base64
import com.davils.kompress.brotli.fixture.binary
import com.davils.kompress.brotli.fixture.binaryPins
import com.davils.kompress.brotli.fixture.text
import com.davils.kompress.brotli.fixture.textPins
import com.davils.kompress.brotli.fixture.windowPins
import com.davils.kompress.core.compress
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val PINNED_TEXT: Int = 1_000
private const val PINNED_BINARY: Int = 500
private const val PINNED_QUALITY: Int = 5

class DeterminismTest : FunSpec({
    test("every quality writes the same bytes on every platform, which the reference decoder reads") {
        val input = ByteString(text(PINNED_TEXT))
        for (quality in BrotliOptions.MINIMUM_QUALITY..BrotliOptions.MAXIMUM_QUALITY) {
            Brotli(BrotliOptions(quality = quality)).compress(input) shouldBe base64(textPins[quality])
        }
    }

    test("every window writes the same bytes on every platform") {
        val input = ByteString(text(PINNED_TEXT))
        for ([bits, pin] in windowPins) {
            Brotli(BrotliOptions(quality = PINNED_QUALITY, windowBits = bits)).compress(input) shouldBe base64(pin)
        }
    }

    test("binary input writes the same bytes on every platform") {
        val input = ByteString(binary(PINNED_BINARY))
        for ([quality, pin] in binaryPins) {
            Brotli(BrotliOptions(quality = quality)).compress(input) shouldBe base64(pin)
        }
    }
})
