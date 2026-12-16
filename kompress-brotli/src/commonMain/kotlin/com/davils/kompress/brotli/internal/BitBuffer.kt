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

package com.davils.kompress.brotli.internal

import kotlinx.io.Buffer

private const val INITIAL_BYTES: Int = 4_096
private const val BYTE_BITS: Int = 8
private const val BIT_MASK: Int = 7
private const val BYTE_SHIFT: Int = 3
private const val SLACK_BYTES: Int = 8

internal class BitBuffer {
    private var bytes: ByteArray = ByteArray(INITIAL_BYTES)

    var bitLength: Long = 0L
        private set

    fun write(value: Int, count: Int) {
        ensureCapacity((bitLength + count ushr BYTE_SHIFT).toInt() + SLACK_BYTES)
        var bits = value.toLong() and (1L shl count) - 1L
        var position = bitLength
        var left = count
        while (left > 0) {
            val index = (position ushr BYTE_SHIFT).toInt()
            val offset = (position and BIT_MASK.toLong()).toInt()
            bytes[index] = (bytes[index].toInt() or (bits shl offset).toInt()).toByte()
            val taken = minOf(a = BYTE_BITS - offset, b = left)
            bits = bits ushr taken
            position += taken
            left -= taken
        }
        bitLength = position
    }

    fun alignToByte() {
        val partial = (bitLength and BIT_MASK.toLong()).toInt()
        if (partial != 0) write(value = 0, count = BYTE_BITS - partial)
    }

    fun writeBytes(source: ByteArray, offset: Int, length: Int) {
        val start = (bitLength ushr BYTE_SHIFT).toInt()
        ensureCapacity(start + length + SLACK_BYTES)
        source.copyInto(destination = bytes, destinationOffset = start, startIndex = offset, endIndex = offset + length)
        bitLength += length.toLong() shl BYTE_SHIFT
    }

    fun reset(mark: Long) {
        val keep = (mark ushr BYTE_SHIFT).toInt()
        val used = (bitLength + BIT_MASK ushr BYTE_SHIFT).toInt()
        val partial = (mark and BIT_MASK.toLong()).toInt()
        bytes.fill(0, fromIndex = keep + 1, toIndex = maxOf(a = used, b = keep + 1))
        bytes[keep] = (bytes[keep].toInt() and (1 shl partial) - 1).toByte()
        bitLength = mark
    }

    fun drainTo(sink: Buffer) {
        val complete = (bitLength ushr BYTE_SHIFT).toInt()
        sink.write(bytes, startIndex = 0, endIndex = complete)
        val partial = bytes[complete]
        bytes.fill(0, fromIndex = 0, toIndex = complete + 1)
        bytes[0] = partial
        bitLength = bitLength and BIT_MASK.toLong()
    }

    private fun ensureCapacity(size: Int) {
        if (size <= bytes.size) return
        bytes = bytes.copyOf(maxOf(a = size, b = bytes.size * 2))
    }
}
