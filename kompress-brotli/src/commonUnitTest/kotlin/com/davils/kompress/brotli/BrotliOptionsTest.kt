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

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val QUALITY: Int = 9
private const val WINDOW_BITS: Int = 18

class BrotliOptionsTest : FunSpec({
    test("the defaults are quality 5 with a window of 22 bits") {
        BrotliOptions.Default.quality shouldBe BrotliOptions().quality
        BrotliOptions.Default.windowBits shouldBe BrotliOptions().windowBits
        BrotliOptions.Default shouldBe BrotliOptions()
    }

    test("every quality and window inside the ranges is accepted") {
        for (quality in BrotliOptions.MINIMUM_QUALITY..BrotliOptions.MAXIMUM_QUALITY) {
            BrotliOptions(quality = quality).quality shouldBe quality
        }
        for (bits in BrotliOptions.MINIMUM_WINDOW_BITS..BrotliOptions.MAXIMUM_WINDOW_BITS) {
            BrotliOptions(windowBits = bits).windowBits shouldBe bits
        }
    }

    test("a quality or window outside the ranges is refused") {
        shouldThrow<ValidationException> { BrotliOptions(quality = BrotliOptions.MINIMUM_QUALITY - 1) }
        shouldThrow<ValidationException> { BrotliOptions(quality = BrotliOptions.MAXIMUM_QUALITY + 1) }
        shouldThrow<ValidationException> { BrotliOptions(windowBits = BrotliOptions.MINIMUM_WINDOW_BITS - 1) }
        shouldThrow<ValidationException> { BrotliOptions(windowBits = BrotliOptions.MAXIMUM_WINDOW_BITS + 1) }
    }

    test("options and formats compare, hash and show every setting") {
        val options = BrotliOptions(quality = QUALITY, windowBits = WINDOW_BITS)
        options shouldBe BrotliOptions(quality = QUALITY, windowBits = WINDOW_BITS)
        options.hashCode() shouldBe BrotliOptions(quality = QUALITY, windowBits = WINDOW_BITS).hashCode()
        options shouldNotBe BrotliOptions(quality = QUALITY)
        options shouldNotBe BrotliOptions(windowBits = WINDOW_BITS)
        options.equals("options") shouldBe false
        options.toString() shouldBe "BrotliOptions(quality=9, windowBits=18)"
        val format = Brotli(options = options)
        format shouldBe Brotli(options = BrotliOptions(quality = QUALITY, windowBits = WINDOW_BITS))
        format.hashCode() shouldBe Brotli(options = options).hashCode()
        format shouldNotBe Brotli()
        format.equals(options) shouldBe false
        format.toString() shouldContain "BrotliOptions(quality=9, windowBits=18)"
    }
})
