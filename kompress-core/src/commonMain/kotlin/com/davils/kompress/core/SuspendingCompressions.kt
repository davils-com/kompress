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

package com.davils.kompress.core

import com.davils.kompress.core.codec.RefillingSource
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.readTo

private const val CHUNK_BYTES: Int = 64 * 1_024

/**
 * Compresses everything [input] holds into [output], suspending while either waits; the work of compressing runs on
 * the caller's thread between the suspensions, one chunk of 64 KiB at a time.
 *
 * @receiver the format.
 * @param input the bytes to compress, read to their end.
 * @param output receives the complete compressed stream.
 * @since 1.0.0
 */
public suspend fun Compression.compress(input: ByteInput, output: ByteOutput) {
    val chunk = ByteArray(CHUNK_BYTES)
    Buffer().use { compressed ->
        compressing(compressed).use { sink ->
            while (true) {
                val read = input.read(into = chunk, offset = 0, length = chunk.size)
                if (read < 0) break
                writeChunk(sink = sink, chunk = chunk, length = read)
                drain(buffer = compressed, output = output, chunk = chunk)
            }
        }
        drain(buffer = compressed, output = output, chunk = chunk)
    }
}

/**
 * Decompresses the stream [input] holds into [output], within the limits of the format, suspending while either
 * waits; the work of decompressing runs on the caller's thread between the suspensions.
 *
 * Up to 4 MiB of compressed bytes are buffered ahead, and every 64 KiB of output may consume at most that much input,
 * which every stream a real encoder writes keeps by far; a stream that needs more is refused with
 * [CompressionFailure.LimitExceeded].
 *
 * @receiver the format.
 * @param input the compressed bytes, read to their end.
 * @param output receives the decompressed bytes.
 * @throws CompressionException if the stream is corrupt, truncated, followed by other bytes or beyond the limits.
 * @since 1.0.0
 */
public suspend fun Compression.decompress(input: ByteInput, output: ByteOutput) {
    RefillingSource(input).use { refilling ->
        decompressing(refilling).use { source -> pump(refilling = refilling, source = source, output = output) }
    }
}

private suspend fun pump(refilling: RefillingSource, source: RawSource, output: ByteOutput) {
    val chunk = ByteArray(CHUNK_BYTES)
    Buffer().use { decompressed ->
        while (true) {
            refilling.topUp()
            val read = source.readAtMostTo(decompressed, CHUNK_BYTES.toLong())
            if (read < 0L) break
            drain(buffer = decompressed, output = output, chunk = chunk)
        }
    }
}

private fun writeChunk(sink: RawSink, chunk: ByteArray, length: Int) {
    Buffer().use { staged ->
        staged.write(chunk, startIndex = 0, endIndex = length)
        sink.write(staged, length.toLong())
    }
}

private suspend fun drain(buffer: Buffer, output: ByteOutput, chunk: ByteArray) {
    while (!buffer.exhausted()) {
        val length = minOf(a = buffer.size, b = chunk.size.toLong()).toInt()
        buffer.readTo(chunk, startIndex = 0, endIndex = length)
        output.write(from = chunk, offset = 0, length = length)
    }
}
