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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.zip.RandomAccessInput

private const val BYTE_MASK: Int = 0xFF
private const val UNSIGNED_INT_MASK: Long = 0xFFFFFFFFL
private const val BYTE_BITS: Int = 8
private const val SHORT_BITS: Int = 16
private const val INT_BITS: Int = 32
private const val SHORT_BYTES: Int = 2

internal fun ByteArray.u16(at: Int): Int {
    val low = this[at].toInt() and BYTE_MASK
    val high = this[at + 1].toInt() and BYTE_MASK
    return low or (high shl BYTE_BITS)
}

internal fun ByteArray.u32(at: Int): Long {
    val low = u16(at).toLong()
    val high = u16(at + SHORT_BYTES).toLong()
    return (low or (high shl SHORT_BITS)) and UNSIGNED_INT_MASK
}

internal fun ByteArray.u64(at: Int): Long = u32(at) or (u32(at + INT_WIDTH) shl INT_BITS)

internal fun refuse(failure: CompressionFailure, detail: String): Nothing = throw CompressionException(failure, detail)

internal suspend fun RandomAccessInput.readFully(at: Long, into: ByteArray, length: Int = into.size) {
    var done = 0
    while (done < length) {
        val read = read(at = at + done, into = into, offset = done, length = length - done)
        if (read <= 0) refuse(CompressionFailure.Truncated, "${length - done} more bytes at offset ${at + done}")
        done += read
    }
}

internal suspend fun RandomAccessInput.bytesAt(at: Long, length: Int): ByteArray {
    val bytes = ByteArray(length)
    readFully(at = at, into = bytes)
    return bytes
}

internal fun checkPositionalRange(at: Long, size: Int, offset: Int, length: Int) {
    val isOutside = at < 0 || offset < 0 || length < 0
    if (isOutside || offset > size - length) throw IndexOutOfBoundsException("The range lies outside the bytes")
}
