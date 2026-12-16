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

package com.davils.kompress.deflate.internal

internal class HistoryWindow {
    private val bytes = ByteArray(WINDOW_SIZE)
    private var position = 0

    var size: Long = 0L
        private set

    fun reset() {
        position = 0
        size = 0L
    }

    fun literal(value: Byte) {
        bytes[position] = value
        position = position + 1 and WINDOW_MASK
        size += 1
    }

    fun append(source: ByteArray, offset: Int, length: Int) {
        val kept = minOf(a = length, b = WINDOW_SIZE)
        var from = offset + length - kept
        var left = kept
        while (left > 0) {
            val chunk = minOf(a = left, b = WINDOW_SIZE - position)
            source.copyInto(
                destination = bytes,
                destinationOffset = position,
                startIndex = from,
                endIndex = from + chunk,
            )
            position = position + chunk and WINDOW_MASK
            from += chunk
            left -= chunk
        }
        size += length
    }

    fun copy(distance: Int, length: Int, target: ByteArray, offset: Int) {
        var from = position - distance and WINDOW_MASK
        var to = position
        repeat(length) { index ->
            val value = bytes[from]
            bytes[to] = value
            target[offset + index] = value
            from = from + 1 and WINDOW_MASK
            to = to + 1 and WINDOW_MASK
        }
        position = to
        size += length
    }
}
