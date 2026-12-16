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

import com.davils.kompress.core.CompressionFailure

private const val NEWLINE: Byte = 0x0A
private const val EQUALS: Byte = 0x3D
private const val ZERO_DIGIT: Byte = 0x30
private const val DECIMAL_RADIX: Int = 10
private const val MINIMUM_RECORD_TAIL: Int = 4
private const val SPARSE_PREFIX: String = "GNU.sparse."
private const val MALFORMED: String = "a pax record of a length, a space, a key, = , a value and a newline"

internal fun readPaxRecords(data: ByteArray, target: PaxAttributes, isGlobal: Boolean) {
    var position = 0
    while (position < data.size) {
        position = readRecord(data = data, start = position, target = target, isGlobal = isGlobal)
    }
}

private fun readRecord(data: ByteArray, start: Int, target: PaxAttributes, isGlobal: Boolean): Int {
    var index = start
    var length = 0
    while (index < data.size && data[index] - ZERO_DIGIT in 0 until DECIMAL_RADIX && length <= data.size) {
        length = length * DECIMAL_RADIX + (data[index] - ZERO_DIGIT)
        index++
    }
    val digits = index - start
    val hasSpace = digits > 0 && index < data.size && data[index] == SPACE
    val isWellFormed = hasSpace && length in digits + MINIMUM_RECORD_TAIL..data.size - start
    if (!isWellFormed) refuse(CompressionFailure.Corrupt, MALFORMED)
    val end = start + length
    val equals = indexOf(data = data, byte = EQUALS, from = index + 1, to = end - 1)
    val isComplete = data[end - 1] == NEWLINE && equals > index + 1
    if (!isComplete) refuse(CompressionFailure.Corrupt, MALFORMED)
    val key = utf8(data.copyOfRange(fromIndex = index + 1, toIndex = equals), "a pax keyword")
    val keyword = PaxKeyword.of(key)
    if (keyword == null) {
        checkIgnorable(key)
        return end
    }
    if (isGlobal && keyword == PaxKeyword.Size) refuse(CompressionFailure.Unsupported, "no size in a global pax header")
    val value = utf8(data.copyOfRange(fromIndex = equals + 1, toIndex = end - 1), "a pax value")
    target.record(keyword = keyword, value = value, isGlobal = isGlobal)
    return end
}

private fun checkIgnorable(key: String) {
    if (key.startsWith(SPARSE_PREFIX)) refuse(CompressionFailure.Unsupported, "a file without sparse regions")
}

private fun indexOf(data: ByteArray, byte: Byte, from: Int, to: Int): Int {
    for (index in from until to) {
        if (data[index] == byte) return index
    }
    return -1
}
