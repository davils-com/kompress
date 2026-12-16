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

package com.davils.kompress.gzip

import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.gzip.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private const val LARGE: Int = 100_000
private const val MULTIPLIER: Int = 31
private const val SHIFT: Int = 7

private val inputs: List<ByteArray> = listOf(
    ByteArray(0),
    text.toByteArray(),
    ByteArray(LARGE) { index -> (index * MULTIPLIER xor (index ushr SHIFT)).toByte() },
)

private fun jdkGzip(input: ByteArray, flushHalf: Boolean): ByteArray {
    val output = ByteArrayOutputStream()
    GZIPOutputStream(output, true).use { stream ->
        val half = input.size / 2
        stream.write(input, 0, half)
        if (flushHalf) stream.flush()
        stream.write(input, half, input.size - half)
    }
    return output.toByteArray()
}

private fun jdkGunzip(compressed: ByteArray): ByteArray =
    GZIPInputStream(ByteArrayInputStream(compressed)).use { stream -> stream.readAllBytes() }

class GzipJdkDifferentialTest : FunSpec({
    context("the JDK reads what every level writes") {
        withData(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) { level ->
            for (input in inputs) {
                val compressed = Gzip(options = DeflateOptions(level)).compress(ByteString(input))
                jdkGunzip(compressed.toByteArray()) shouldBe input
            }
        }
    }

    test("kompress reads what the JDK writes, flushed and concatenated") {
        for (input in inputs) {
            val flushed = jdkGzip(input = input, flushHalf = true)
            val plain = jdkGzip(input = input, flushHalf = false)
            Gzip().decompress(ByteString(flushed)) shouldBe ByteString(input)
            Gzip().decompress(ByteString(plain + flushed)) shouldBe ByteString(input + input)
        }
    }
})
