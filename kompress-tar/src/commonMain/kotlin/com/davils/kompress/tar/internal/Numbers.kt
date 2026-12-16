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

private const val OCTAL_RADIX: Int = 8
private const val OCTAL_DIGIT_BITS: Int = 3
private const val ZERO_DIGIT: Byte = 0x30
private const val BASE256_MARKER: Int = 0x80
private const val BASE256_NEGATIVE: Int = 0x40
private const val BASE256_LEADING_BITS: Int = 0x3F
private const val BYTE_BITS: Int = 8
private const val BYTE_MASK: Long = 0xFFL
private const val CHECKSUM_DIGITS: Int = 6

internal fun numberField(block: ByteArray, offset: Int, length: Int, field: String): Long {
    val first = block[offset].toInt()
    val isBase256 = first and BASE256_MARKER != 0
    if (isBase256) return base256Field(block = block, offset = offset, length = length, field = field)
    return octalField(block = block, offset = offset, length = length, field = field)
}

internal fun unsignedField(block: ByteArray, offset: Int, length: Int, field: String): Long {
    val value = numberField(block = block, offset = offset, length = length, field = field)
    if (value < 0L) refuse(CompressionFailure.Corrupt, "a $field that is not negative")
    return value
}

internal fun octalField(block: ByteArray, offset: Int, length: Int, field: String): Long {
    val end = offset + length
    var index = offset
    while (index < end && block[index] == SPACE) index++
    var value = 0L
    while (index < end && isOctalDigit(block[index])) {
        value = value * OCTAL_RADIX + (block[index] - ZERO_DIGIT)
        index++
    }
    while (index < end) {
        val isTerminator = block[index] == NUL || block[index] == SPACE
        if (!isTerminator) refuse(CompressionFailure.Corrupt, "an octal $field")
        index++
    }
    return value
}

internal fun checksumMatches(block: ByteArray): Boolean {
    val stored = octalField(block = block, offset = CHECKSUM_OFFSET, length = CHECKSUM_LENGTH, field = "checksum")
    var unsigned = CHECKSUM_LENGTH.toLong() * SPACE
    var signed = unsigned
    for (index in block.indices) {
        if (!isChecksum(index)) {
            unsigned += block[index].toLong() and BYTE_MASK
            signed += block[index]
        }
    }
    return stored == unsigned || stored == signed
}

internal fun writeNumber(block: ByteArray, offset: Int, length: Int, value: Long) {
    val digits = length - 1
    val octalLimit = (1L shl OCTAL_DIGIT_BITS * digits) - 1L
    if (value in 0L..octalLimit) {
        writeOctal(block = block, offset = offset, digits = digits, value = value)
        return
    }
    var rest = value
    var index = offset + length
    do {
        index--
        block[index] = rest.toByte()
        rest = rest shr BYTE_BITS
    } while (index > offset)
    block[offset] = (block[offset].toInt() or BASE256_MARKER).toByte()
}

internal fun writeChecksum(block: ByteArray) {
    var sum = CHECKSUM_LENGTH.toLong() * SPACE
    for (index in block.indices) {
        if (!isChecksum(index)) sum += block[index].toLong() and BYTE_MASK
    }
    writeOctal(block = block, offset = CHECKSUM_OFFSET, digits = CHECKSUM_DIGITS, value = sum)
    block[CHECKSUM_OFFSET + CHECKSUM_DIGITS + 1] = SPACE
}

private fun writeOctal(block: ByteArray, offset: Int, digits: Int, value: Long) {
    var rest = value
    var index = offset + digits
    do {
        index--
        block[index] = (ZERO_DIGIT + (rest % OCTAL_RADIX).toInt()).toByte()
        rest /= OCTAL_RADIX
    } while (index > offset)
    block[offset + digits] = NUL
}

private fun base256Field(block: ByteArray, offset: Int, length: Int, field: String): Long {
    val first = block[offset].toInt()
    val isNegative = first and BASE256_NEGATIVE != 0
    var value = (first and BASE256_LEADING_BITS).toLong()
    if (isNegative) value = first.toLong()
    for (index in offset + 1 until offset + length) {
        val isOutOfRange = value > Long.MAX_VALUE shr BYTE_BITS || value < Long.MIN_VALUE shr BYTE_BITS
        if (isOutOfRange) refuse(CompressionFailure.Unsupported, "a $field that fits 64 bits")
        value = (value shl BYTE_BITS) or (block[index].toLong() and BYTE_MASK)
    }
    return value
}

private fun isChecksum(index: Int): Boolean = index >= CHECKSUM_OFFSET && index < CHECKSUM_OFFSET + CHECKSUM_LENGTH

private fun isOctalDigit(byte: Byte): Boolean = byte - ZERO_DIGIT in 0 until OCTAL_RADIX
