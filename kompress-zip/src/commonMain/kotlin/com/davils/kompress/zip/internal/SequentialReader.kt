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

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.zip.RandomAccessInput

private const val CHUNK_BYTES: Int = 64 * 1_024

internal class SequentialReader(private val input: RandomAccessInput, start: Long, private val end: Long) {
    private val chunk = ByteArray(minOf(a = CHUNK_BYTES.toLong(), b = end - start).toInt())
    private var chunkStart = start
    private var chunkLength = 0
    private var cursor = 0

    val position: Long get() = chunkStart + cursor

    suspend fun read(into: ByteArray, length: Int = into.size) {
        if (length > end - position) refuse(CompressionFailure.Corrupt, "a central directory within its recorded size")
        var done = 0
        while (done < length) {
            if (cursor == chunkLength) refill()
            val count = minOf(a = length - done, b = chunkLength - cursor)
            chunk.copyInto(destination = into, destinationOffset = done, startIndex = cursor, endIndex = cursor + count)
            cursor += count
            done += count
        }
    }

    suspend fun bytes(length: Int): ByteArray {
        val bytes = ByteArray(length)
        read(bytes)
        return bytes
    }

    private suspend fun refill() {
        chunkStart += chunkLength
        cursor = 0
        chunkLength = minOf(a = chunk.size.toLong(), b = end - chunkStart).toInt()
        input.readFully(at = chunkStart, into = chunk, length = chunkLength)
    }
}
