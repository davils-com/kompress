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

package com.davils.kompress.core

import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString
import kotlinx.io.write

/**
 * Compresses [data] in one call.
 *
 * @receiver the format.
 * @param data the bytes to compress.
 * @return the compressed stream, complete with its trailer.
 * @since 1.0.0
 */
public fun Compression.compress(data: ByteString): ByteString = Buffer().use { compressed ->
    val sink = compressing(compressed).buffered()
    sink.use { opened -> opened.write(data) }
    compressed.readByteString()
}

/**
 * Decompresses [data] in one call, within the limits of the format.
 *
 * @receiver the format.
 * @param data a complete compressed stream.
 * @return the decompressed bytes.
 * @throws CompressionException if [data] is corrupt, truncated, followed by other bytes or beyond the limits.
 * @since 1.0.0
 */
public fun Compression.decompress(data: ByteString): ByteString = Buffer().use { compressed ->
    compressed.write(data)
    val source = decompressing(compressed).buffered()
    source.use { opened -> opened.readByteString() }
}
