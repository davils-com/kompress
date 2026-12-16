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

package com.davils.kompress.tar.internal

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.CompressionFailure

private const val BUFFER_BYTES: Int = 64 * 1_024
private const val MAXIMUM_PADDING_BYTES: Long = 1_024L * 1_024L
private const val PADDING: String = "at most $MAXIMUM_PADDING_BYTES bytes of zeros after the archive"

internal class ArchiveInput(private val input: ByteInput) {
    private val buffer = ByteArray(BUFFER_BYTES)
    private var start = 0
    private var end = 0
    private var isEnded = false

    suspend fun readBlock(block: ByteArray): Boolean {
        if (!fill()) return false
        readFully(into = block, length = BLOCK_SIZE, expected = "a complete header block")
        return true
    }

    suspend fun readFully(into: ByteArray, length: Int, expected: String) {
        var done = 0
        while (done < length) {
            if (!fill()) refuse(CompressionFailure.Truncated, expected)
            val count = minOf(a = length - done, b = end - start)
            buffer.copyInto(destination = into, destinationOffset = done, startIndex = start, endIndex = start + count)
            start += count
            done += count
        }
    }

    suspend fun readAtMost(into: ByteArray, offset: Int, length: Int): Int {
        if (!fill()) return -1
        val count = minOf(a = length, b = end - start)
        buffer.copyInto(destination = into, destinationOffset = offset, startIndex = start, endIndex = start + count)
        start += count
        return count
    }

    suspend fun skip(count: Long, expected: String) {
        var remaining = count
        while (remaining > 0L) {
            if (!fill()) refuse(CompressionFailure.Truncated, expected)
            val skipped = minOf(a = remaining, b = (end - start).toLong()).toInt()
            start += skipped
            remaining -= skipped
        }
    }

    suspend fun checkPadding() {
        var padding = 0L
        while (fill()) {
            padding += end - start
            val isTrailing = !isZero(bytes = buffer, from = start, to = end) || padding > MAXIMUM_PADDING_BYTES
            if (isTrailing) refuse(CompressionFailure.TrailingData, PADDING)
            start = end
        }
    }

    private suspend fun fill(): Boolean {
        if (start == end && !isEnded) refill()
        return start < end
    }

    private suspend fun refill() {
        val read = input.read(into = buffer, offset = 0, length = buffer.size)
        check(read != 0) { "The input read no bytes" }
        start = 0
        end = maxOf(a = read, b = 0)
        isEnded = read < 0
    }
}
