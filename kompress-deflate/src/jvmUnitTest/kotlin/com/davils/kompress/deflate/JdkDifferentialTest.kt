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
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

private const val LARGE: Int = 150_000
private const val SEED: Int = 13
private const val CHUNK: Int = 4_096
private const val HALF: Int = 2

private val inputs: List<ByteArray> = listOf(
    ByteArray(0),
    text.toByteArray(),
    prose(size = LARGE, seed = SEED),
    pseudoRandom(size = LARGE, seed = SEED),
    prose(size = LARGE, seed = SEED) + pseudoRandom(size = LARGE, seed = SEED) + ByteArray(LARGE),
)

private val dictionary: ByteArray = prose(size = CHUNK, seed = SEED + 1)

private fun jdkInflate(compressed: ByteArray, raw: Boolean, presetDictionary: ByteArray = dictionary): ByteArray {
    val inflater = Inflater(raw)
    inflater.setInput(compressed)
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(CHUNK)
    while (!inflater.finished()) {
        if (inflater.needsDictionary()) inflater.setDictionary(presetDictionary)
        val count = inflater.inflate(buffer)
        output.write(buffer, 0, count)
        val isProgressing = count > 0 || inflater.finished() || inflater.needsDictionary() || !inflater.needsInput()
        check(isProgressing) { "The stream ended early" }
    }
    inflater.end()
    return output.toByteArray()
}

private fun jdkDeflate(
    input: ByteArray,
    level: Int,
    raw: Boolean,
    strategy: Int,
    presetDictionary: ByteArray? = null
): ByteArray {
    val deflater = Deflater(level, raw)
    deflater.setStrategy(strategy)
    presetDictionary?.let { bytes -> deflater.setDictionary(bytes) }
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(CHUNK)
    val half = input.size / HALF
    deflater.setInput(input, 0, half)
    while (!deflater.needsInput()) {
        output.write(
            buffer,
            0,
            deflater.deflate(buffer, 0, buffer.size, Deflater.SYNC_FLUSH),
        )
    }
    output.write(buffer, 0, deflater.deflate(buffer, 0, buffer.size, Deflater.SYNC_FLUSH))
    deflater.setInput(input, half, input.size - half)
    deflater.finish()
    while (!deflater.finished()) output.write(buffer, 0, deflater.deflate(buffer))
    deflater.end()
    return output.toByteArray()
}

class JdkDifferentialTest : FunSpec({
    context("the JDK inflates what every level writes") {
        withData(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) { level ->
            inputs.forEach { input ->
                val raw = Deflate(options = DeflateOptions(level)).compress(ByteString(input))
                val zlib = Zlib(options = DeflateOptions(level)).compress(ByteString(input))
                val preset = Zlib(options = DeflateOptions(level), dictionary = ByteString(dictionary)).compress(
                    ByteString(input),
                )
                jdkInflate(compressed = raw.toByteArray(), raw = true) shouldBe input
                jdkInflate(compressed = zlib.toByteArray(), raw = false) shouldBe input
                jdkInflate(compressed = preset.toByteArray(), raw = false, presetDictionary = dictionary) shouldBe input
            }
        }
    }

    context("kompress inflates what the JDK writes at every level and strategy") {
        val strategies = listOf(Deflater.DEFAULT_STRATEGY, Deflater.FILTERED, Deflater.HUFFMAN_ONLY)
        withData(DeflateOptions.MINIMUM_LEVEL..DeflateOptions.MAXIMUM_LEVEL) { level ->
            strategies.forEach { strategy ->
                inputs.forEach { input ->
                    val raw = jdkDeflate(input = input, level = level, raw = true, strategy = strategy)
                    val zlib = jdkDeflate(input = input, level = level, raw = false, strategy = strategy)
                    val preset = jdkDeflate(
                        input = input,
                        level = level,
                        raw = false,
                        strategy = strategy,
                        presetDictionary = dictionary,
                    )
                    Deflate().decompress(ByteString(raw)) shouldBe ByteString(input)
                    Zlib().decompress(ByteString(zlib)) shouldBe ByteString(input)
                    Zlib(dictionary = ByteString(dictionary)).decompress(ByteString(preset)) shouldBe ByteString(input)
                }
            }
        }
    }
})
