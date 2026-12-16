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

package com.davils.kompress.deflate.internal

import com.davils.kompress.deflate.DeflateEncoder
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSink

internal class DeflatingSink(
    private val sink: RawSink,
    options: DeflateOptions,
    dictionary: ByteArray?,
    private val framing: DeflateFraming?,
) : RawSink {
    private val output = Buffer()
    private val encoder = DeflateEncoder(sink = output, options = options, dictionary = dictionary)
    private val scratch = ByteArray(SCRATCH_SIZE)
    private var isClosed = false

    init {
        framing?.begin(output)
    }

    override fun write(source: Buffer, byteCount: Long) {
        check(!isClosed) { "The sink is closed" }
        require(byteCount in 0L..source.size) { "The byte count lies between 0 and the size of the source" }
        var left = byteCount
        while (left > 0L) {
            val end = minOf(a = left, b = SCRATCH_SIZE.toLong())
            val chunk = source.readAtMostTo(sink = scratch, startIndex = 0, endIndex = end.toInt())
            framing?.update(bytes = scratch, offset = 0, length = chunk)
            encoder.write(source = scratch, offset = 0, length = chunk)
            left -= chunk
            if (output.size >= SCRATCH_SIZE) emit()
        }
    }

    override fun flush() {
        check(!isClosed) { "The sink is closed" }
        encoder.flush()
        emit()
        sink.flush()
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        try {
            encoder.finish()
            framing?.end(output)
            emit()
        } finally {
            sink.close()
        }
    }

    private fun emit() {
        if (output.size > 0L) sink.write(source = output, byteCount = output.size)
    }
}
