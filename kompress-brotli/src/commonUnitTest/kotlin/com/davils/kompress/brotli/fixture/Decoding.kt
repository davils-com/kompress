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

package com.davils.kompress.brotli.fixture

import com.davils.kompress.brotli.Brotli
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.decompress
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.io.bytestring.ByteString
import kotlin.io.encoding.Base64

internal fun base64(text: String): ByteString = ByteString(Base64.Mime.decode(text))

internal fun decoded(stream: ByteString, limits: DecompressionLimits = DecompressionLimits.Default): ByteArray {
    val format = Brotli(limits = limits)
    return format.decompress(stream).toByteArray()
}

internal fun refusal(
    stream: ByteString,
    limits: DecompressionLimits = DecompressionLimits.Default
): CompressionFailure {
    val thrown = shouldThrow<CompressionException> { decoded(stream = stream, limits = limits) }
    return thrown.failure
}
