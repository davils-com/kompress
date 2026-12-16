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

package com.davils.kompress.core.codec

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSource

private const val CHUNK_BYTES: Int = 64 * 1_024
private const val DEFAULT_AHEAD_BYTES: Int = 4 * 1_024 * 1_024

/**
 * A blocking [RawSource] over a suspending [ByteInput], so that a decoder that pulls its bytes can run over a file
 * of a katalog disk or a network channel: [topUp] suspends until [aheadBytes] bytes are buffered or the input ended,
 * and the reads of the decoder in between take only buffered bytes.
 *
 * A read that finds the buffer empty before the input ended throws [CompressionException] with
 * [CompressionFailure.LimitExceeded]: the decoder needed more input between two top-ups than [aheadBytes]. Closing
 * does nothing; the caller closes [input]. Not thread safe.
 *
 * @param input the suspending input.
 * @param aheadBytes how many bytes [topUp] buffers, at least 64 KiB; 4 MiB by default.
 * @since 1.0.0
 */
@DavilsInternal
public class RefillingSource(private val input: ByteInput, private val aheadBytes: Int = DEFAULT_AHEAD_BYTES) :
    RawSource {
    private val buffer = Buffer()
    private val chunk = ByteArray(CHUNK_BYTES)
    private var isEnded = false

    init {
        require(aheadBytes >= CHUNK_BYTES) { "At least 64 KiB are buffered ahead" }
    }

    /**
     * Reads from the input until [aheadBytes] bytes are buffered or the input ended.
     *
     * @since 1.0.0
     */
    public suspend fun topUp() {
        while (!isEnded && buffer.size < aheadBytes) {
            val read = input.read(into = chunk, offset = 0, length = chunk.size)
            isEnded = read < 0
            if (read > 0) buffer.write(chunk, startIndex = 0, endIndex = read)
        }
    }

    /**
     * Moves buffered bytes into [sink].
     *
     * @param sink receives the bytes.
     * @param byteCount the most bytes to move.
     * @return how many bytes were moved, or -1 at the end of the input.
     * @throws CompressionException if the buffer ran empty before the input ended.
     * @since 1.0.0
     */
    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        if (!buffer.exhausted()) return buffer.readAtMostTo(sink, byteCount)
        if (!isEnded) {
            throw CompressionException(
                CompressionFailure.LimitExceeded,
                "a stream that needs at most $aheadBytes compressed bytes per read",
            )
        }
        return -1L
    }

    /**
     * Does nothing; the caller closes the input.
     *
     * @since 1.0.0
     */
    override fun close() {
        buffer.clear()
    }
}
