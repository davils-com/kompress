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

package com.davils.kompress.zip.fixture

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.zip.RandomAccessInput
import com.davils.kompress.zip.ZipArchive
import com.davils.kompress.zip.ZipEntry
import com.davils.kompress.zip.ZipLimits
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.ByteString
import kotlin.io.encoding.Base64

internal fun base64(text: String): ByteString = ByteString(Base64.decode(text))

internal suspend fun open(bytes: ByteString, limits: ZipLimits = ZipLimits.Default): ZipArchive =
    ZipArchive.open(input = RandomAccessInput.of(bytes), limits = limits)

internal fun ZipArchive.entry(path: String): ZipEntry = entries.single { entry -> entry.path.value == path }

internal suspend fun ZipArchive.text(path: String): String {
    val content = readBytes(entry(path))
    return content.toByteArray().decodeToString()
}

internal fun crcOf(bytes: ByteArray): Long {
    val crc = Crc32()
    crc.update(bytes)
    return crc.value
}

internal suspend fun refusal(block: suspend () -> Unit): CompressionFailure =
    shouldThrow<CompressionException> { block() }.failure

internal suspend fun shouldRefuse(
    bytes: ByteString,
    failure: CompressionFailure,
    limits: ZipLimits = ZipLimits.Default
) {
    refusal { open(bytes = bytes, limits = limits) } shouldBe failure
}
