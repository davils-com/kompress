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

import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.fixture.prose
import com.davils.kompress.deflate.fixture.pseudoRandom
import com.davils.kompress.deflate.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString

private const val LARGE: Int = 300_000
private const val SEED: Int = 7

class DeflateRoundTripTest : FunSpec({
    test("every level restores large prose and random bytes") {
        for (level in DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) {
            val deflate = Deflate(options = DeflateOptions(level))
            val inputs = listOf(
                text,
                ByteString(prose(size = LARGE, seed = SEED)),
                ByteString(pseudoRandom(size = LARGE, seed = SEED)),
            )
            inputs.forEach { input -> deflate.decompress(deflate.compress(input)) shouldBe input }
        }
    }
})
