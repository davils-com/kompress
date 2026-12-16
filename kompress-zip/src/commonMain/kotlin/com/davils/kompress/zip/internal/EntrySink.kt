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

package com.davils.kompress.zip.internal

import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.deflate.Deflate
import com.davils.kompress.deflate.DeflateOptions
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.readTo

private const val CHUNK_BYTES: Int = 8 * 1_024

internal class EntrySink(
    output: ZipOutput,
    options: DeflateOptions,
    private val finished: (EntrySink) -> Unit,
) : RawSink {
    private val deflating: RawSink = Deflate(options = options).compressing(DataSink(output))
    private val crc = Crc32()
    private val chunk = ByteArray(CHUNK_BYTES)
    private val staging = Buffer()
    private var isClosed = false

    var size: Long = 0L
        private set

    val crc32: Long get() = crc.value

    override fun write(source: Buffer, byteCount: Long) {
        check(!isClosed) { "The entry is closed" }
        require(byteCount in 0L..source.size) { "The byte count lies outside the source" }
        var left = byteCount
        while (left > 0L) {
            val count = minOf(a = left, b = CHUNK_BYTES.toLong()).toInt()
            source.readTo(chunk, startIndex = 0, endIndex = count)
            crc.update(bytes = chunk, offset = 0, length = count)
            staging.write(chunk, startIndex = 0, endIndex = count)
            deflating.write(staging, count.toLong())
            left -= count
            size += count
        }
    }

    override fun flush() {
        check(!isClosed) { "The entry is closed" }
        deflating.flush()
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        deflating.close()
        finished(this)
    }
}
