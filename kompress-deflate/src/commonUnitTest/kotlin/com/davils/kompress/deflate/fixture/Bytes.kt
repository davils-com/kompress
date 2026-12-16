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

@file:OptIn(DavilsInternal::class)

package com.davils.kompress.deflate.fixture

import com.davils.kompress.core.Compression
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.codec.BitWriter
import com.davils.kompress.core.decompress
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString
import kotlin.io.encoding.Base64

private const val TEXT_LINES: Int = 60
private const val SEED_MULTIPLIER: Int = 1_103_515_245
private const val SEED_INCREMENT: Int = 12_345
private const val SEED_SHIFT: Int = 16
private const val WORDS: Int = 8

private val words: List<String> = listOf("alpha ", "beta ", "gamma ", "delta ", "kompress ", "deflate ", "zlib ", "\n")

private val lines: String = (0 until TEXT_LINES).joinToString(separator = " ") { index ->
    "line $index: the quick brown fox jumps over the lazy dog"
}

internal val text: ByteString = ByteString(lines.encodeToByteArray())

internal fun base64(value: String): ByteString = ByteString(Base64.decode(value))

internal fun hex(value: String): ByteString = ByteString(
    value.filterNot { character -> character == ' ' }.hexToByteArray(),
)

internal fun hexOf(bytes: ByteString): String = bytes.toByteArray().toHexString()

internal fun bytesOf(vararg values: Int): ByteString = ByteString(
    ByteArray(values.size) { index -> values[index].toByte() },
)

internal fun refusal(compression: Compression, data: ByteString): CompressionFailure =
    shouldThrow<CompressionException> { compression.decompress(data) }.failure

internal fun bits(block: BitWriter.() -> Unit): ByteString {
    val buffer = Buffer()
    val writer = BitWriter(buffer)
    writer.block()
    writer.alignToByte()
    return buffer.readByteString()
}

internal fun pseudoRandom(size: Int, seed: Int): ByteArray {
    var state = seed
    return ByteArray(size) {
        state = state * SEED_MULTIPLIER + SEED_INCREMENT
        (state ushr SEED_SHIFT).toByte()
    }
}

internal fun prose(size: Int, seed: Int): ByteArray {
    var state = seed
    val builder = StringBuilder()
    while (builder.length < size) {
        state = state * SEED_MULTIPLIER + SEED_INCREMENT
        builder.append(words[(state ushr SEED_SHIFT) and WORDS - 1])
    }
    return builder.substring(startIndex = 0, endIndex = size).encodeToByteArray()
}
