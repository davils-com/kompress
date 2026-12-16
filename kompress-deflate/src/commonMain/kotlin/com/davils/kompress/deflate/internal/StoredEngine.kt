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

import com.davils.kompress.core.codec.BitWriter
import com.davils.kore.core.annotation.DavilsInternal

internal class StoredEngine(private val writer: BitWriter) : BlockEngine {
    private val buffer = ByteArray(MAXIMUM_STORED_LENGTH)
    private var size = 0

    override fun write(source: ByteArray, offset: Int, length: Int) {
        var from = offset
        var left = length
        while (left > 0) {
            if (size == buffer.size) emit(final = false)
            val chunk = minOf(a = left, b = buffer.size - size)
            source.copyInto(destination = buffer, destinationOffset = size, startIndex = from, endIndex = from + chunk)
            size += chunk
            from += chunk
            left -= chunk
        }
    }

    override fun flush() {
        emit(final = false)
    }

    override fun finish() {
        emit(final = true)
    }

    private fun emit(final: Boolean) {
        writeStoredBlocks(writer = writer, bytes = buffer, offset = 0, length = size, final = final)
        size = 0
    }
}
