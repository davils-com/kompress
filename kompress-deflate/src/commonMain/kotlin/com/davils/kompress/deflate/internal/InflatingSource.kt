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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.deflate.DeflateDecoder
import com.davils.kompress.deflate.OutputGuard
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered

internal const val SCRATCH_SIZE: Int = 8_192

internal class InflatingSource(
    source: RawSource,
    limits: DecompressionLimits,
    private val framing: InflateFraming?,
) : RawSource {
    private val input: Source = source.buffered()
    private val reader = BitReader(input)
    private val decoder = DeflateDecoder(reader = reader, guard = OutputGuard(limits))
    private val scratch = ByteArray(SCRATCH_SIZE)
    private var isStarted = false
    private var isEnded = false
    private var isClosed = false
    private var failure: CompressionException? = null

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!isClosed) { "The source is closed" }
        require(byteCount >= 0L) { "The byte count is not negative" }
        failure?.let { failed -> throw failed }
        if (isEnded || byteCount == 0L) return endOrNothing()
        return try {
            decodeInto(sink = sink, byteCount = byteCount)
        } catch (exception: CompressionException) {
            failure = exception
            throw exception
        }
    }

    override fun close() {
        isClosed = true
        input.close()
    }

    private fun endOrNothing(): Long = when (isEnded) {
        true -> -1L
        false -> 0L
    }

    private fun decodeInto(sink: Buffer, byteCount: Long): Long {
        if (!isStarted) {
            isStarted = true
            framing?.begin(reader = reader, decoder = decoder)
        }
        val length = minOf(a = byteCount, b = SCRATCH_SIZE.toLong())
        val produced = decoder.read(target = scratch, offset = 0, length = length.toInt())
        framing?.update(bytes = scratch, offset = 0, length = produced)
        sink.write(source = scratch, startIndex = 0, endIndex = produced)
        if (decoder.isFinished) end()
        return when (produced == 0) {
            true -> -1L
            false -> produced.toLong()
        }
    }

    private fun end() {
        framing?.end(reader)
        if (!reader.isExhausted()) {
            throw CompressionException(CompressionFailure.TrailingData, "the end of the input after the final block")
        }
        isEnded = true
    }
}
