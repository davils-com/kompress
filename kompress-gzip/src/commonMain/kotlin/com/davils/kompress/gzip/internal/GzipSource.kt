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

package com.davils.kompress.gzip.internal

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.deflate.DeflateDecoder
import com.davils.kompress.deflate.OutputGuard
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered

internal class GzipSource(source: RawSource, limits: DecompressionLimits) : RawSource {
    private val input: Source = source.buffered()
    private val reader = BitReader(input)
    private val header = HeaderReader(reader = reader, limits = limits)
    private val decoder = DeflateDecoder(reader = reader, guard = OutputGuard(limits))
    private val checksum = Crc32()
    private val scratch = ByteArray(SCRATCH_SIZE)
    private var memberBytes = 0L
    private var members = 0
    private var isInMember = false
    private var isEnded = false
    private var isClosed = false
    private var failure: CompressionException? = null

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!isClosed) { "The source is closed" }
        require(byteCount >= 0L) { "The byte count is not negative" }
        failure?.let { failed -> throw failed }
        if (isEnded || byteCount == 0L) return endOrNothing()
        return try {
            decodeInto(sink = sink, length = minOf(a = byteCount, b = SCRATCH_SIZE.toLong()).toInt())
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

    private fun decodeInto(sink: Buffer, length: Int): Long {
        var produced = 0
        while (produced == 0 && !isEnded) produced = step(length)
        sink.write(source = scratch, startIndex = 0, endIndex = produced)
        return when (produced == 0) {
            true -> -1L
            false -> produced.toLong()
        }
    }

    private fun step(length: Int): Int {
        if (!isInMember) beginMember()
        val produced = decoder.read(target = scratch, offset = 0, length = length)
        checksum.update(bytes = scratch, offset = 0, length = produced)
        memberBytes += produced
        if (decoder.isFinished) endMember()
        return produced
    }

    private fun beginMember() {
        header.read(isFirst = members == 0, members = members)
        members += 1
        checksum.reset()
        memberBytes = 0L
        decoder.reset()
        isInMember = true
    }

    private fun endMember() {
        val crc = reader.read(INT_BITS).toLong() and UNSIGNED_INT_MASK
        val size = reader.read(INT_BITS).toLong() and UNSIGNED_INT_MASK
        if (crc != checksum.value) {
            throw CompressionException(CompressionFailure.ChecksumMismatch, "the CRC-32 of the member")
        }
        if (size != memberBytes and UNSIGNED_INT_MASK) {
            throw CompressionException(CompressionFailure.ChecksumMismatch, "the size of the member modulo 2^32")
        }
        isInMember = false
        isEnded = reader.isExhausted()
    }
}
