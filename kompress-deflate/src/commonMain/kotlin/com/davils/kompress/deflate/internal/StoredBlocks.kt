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

private const val STORED_LENGTH_BITS: Int = 2 * SHORT_BITS

internal fun writeStoredBlocks(writer: BitWriter, bytes: ByteArray, offset: Int, length: Int, final: Boolean) {
    var position = offset
    var left = length
    do {
        val chunk = minOf(a = left, b = MAXIMUM_STORED_LENGTH)
        left -= chunk
        writer.write(value = blockHeaderOf(type = STORED_BLOCK, final = final && left == 0), count = HEADER_BITS)
        writer.alignToByte()
        writer.write(value = chunk, count = SHORT_BITS)
        writer.write(value = chunk xor SHORT_MASK, count = SHORT_BITS)
        writer.writeAlignedBytes(source = bytes, offset = position, length = chunk)
        position += chunk
    } while (left > 0)
}

internal fun storedBitsOf(pendingBits: Int, length: Int): Long {
    val chunks = maxOf(a = 1, b = (length + MAXIMUM_STORED_LENGTH - 1) / MAXIMUM_STORED_LENGTH)
    val firstHeader = HEADER_BITS + paddingOf(pendingBits + HEADER_BITS)
    val laterHeaders = (chunks - 1).toLong() * BYTE_BITS
    return firstHeader + laterHeaders + chunks.toLong() * STORED_LENGTH_BITS + length.toLong() * BYTE_BITS
}

internal fun blockHeaderOf(type: Int, final: Boolean): Int {
    val finalBit = when (final) {
        true -> 1
        false -> 0
    }
    return finalBit or (type shl 1)
}

private fun paddingOf(bits: Int): Int = (BYTE_BITS - bits % BYTE_BITS) % BYTE_BITS
