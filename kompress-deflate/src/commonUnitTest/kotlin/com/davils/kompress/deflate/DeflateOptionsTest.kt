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

package com.davils.kompress.deflate

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val TOO_HIGH: Int = 10
private const val FASTEST: Int = 1

class DeflateOptionsTest : FunSpec({
    test("the level lies between 0 and 9") {
        shouldThrow<ValidationException> { DeflateOptions(-1) }
        shouldThrow<ValidationException> { DeflateOptions(TOO_HIGH) }
        DeflateOptions(DeflateOptions.MINIMUM_LEVEL).level shouldBe 0
        DeflateOptions(DeflateOptions.MAXIMUM_LEVEL).level shouldBe DeflateOptions.MAXIMUM_LEVEL
    }

    test("the default level is 6") {
        DeflateOptions.Default.level shouldBe DeflateOptions.DEFAULT_LEVEL
        DeflateOptions.Default shouldBe DeflateOptions()
    }

    test("options compare, hash and show their level") {
        DeflateOptions(FASTEST) shouldBe DeflateOptions(FASTEST)
        DeflateOptions(FASTEST).hashCode() shouldBe FASTEST
        (DeflateOptions(FASTEST) == DeflateOptions.Default) shouldBe false
        DeflateOptions.Default.equals(DeflateOptions.DEFAULT_LEVEL) shouldBe false
        DeflateOptions(FASTEST).toString() shouldBe "DeflateOptions(level=1)"
    }
})
