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

package com.davils.kompress.gzip.fixture

import com.davils.kompress.core.Compression
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.decompress
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.io.bytestring.ByteString
import kotlin.io.encoding.Base64

private const val TEXT_LINES: Int = 60

private val lines: String = (0 until TEXT_LINES).joinToString(separator = " ") { index ->
    "line $index: the quick brown fox jumps over the lazy dog"
}

internal val text: ByteString = ByteString(lines.encodeToByteArray())

internal fun base64(value: String): ByteString = ByteString(Base64.decode(value))

internal fun hex(value: String): ByteString {
    val digits = value.filterNot { character -> character == ' ' }
    return ByteString(digits.hexToByteArray())
}

internal fun hexOf(bytes: ByteString): String = bytes.toByteArray().toHexString()

internal fun ByteString.head(size: Int): ByteString = substring(startIndex = 0, endIndex = size)

internal operator fun ByteString.plus(other: ByteString): ByteString = ByteString(toByteArray() + other.toByteArray())

internal fun ByteString.with(index: Int, value: Int): ByteString {
    val bytes = toByteArray()
    bytes[index] = value.toByte()
    return ByteString(bytes)
}

internal fun members(): ByteString = base64(GZIP_LEVEL_6) + base64(GZIP_SECOND) + base64(GZIP_EMPTY)

internal fun refusal(compression: Compression, data: ByteString): CompressionFailure =
    shouldThrow<CompressionException> { compression.decompress(data) }.failure
