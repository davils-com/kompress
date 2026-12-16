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

package com.davils.kompress.core.checksum

private const val POLYNOMIAL: Int = -0x12477ce0
private const val TABLE_SIZE: Int = 256
private const val SLICES: Int = 8
private const val BYTE_BITS: Int = 8
private const val BYTE_MASK: Int = 0xFF
private const val UNSIGNED_MASK: Long = 0xFFFFFFFFL
private const val SECOND_BYTE: Int = 8
private const val THIRD_BYTE: Int = 16
private const val FOURTH_BYTE: Int = 24
private const val WORD_BYTES: Int = 4

private val tables: Array<IntArray> = buildTables()
private val table0: IntArray = tables[0]
private val table1: IntArray = tables[1]
private val table2: IntArray = tables[2]
private val table3: IntArray = tables[SLICES - 5]
private val table4: IntArray = tables[SLICES - 4]
private val table5: IntArray = tables[SLICES - 3]
private val table6: IntArray = tables[SLICES - 2]
private val table7: IntArray = tables[SLICES - 1]

/**
 * The CRC-32 that RFC 1952 defines for gzip and that zip and PNG use as well: the reflected polynomial `0xEDB88320`
 * with an initial value and a final XOR of all ones.
 *
 * A checksum detects accidental corruption only; it is no protection against an attacker, who can forge any value.
 * Not thread safe.
 *
 * @since 1.0.0
 */
public class Crc32 {
    private var state: Int = -1

    /**
     * The checksum of every byte so far, from 0 to 2^32 - 1.
     *
     * @since 1.0.0
     */
    public val value: Long get() = state.inv().toLong() and UNSIGNED_MASK

    /**
     * Adds [length] bytes of [bytes] from [offset].
     *
     * @param bytes the bytes.
     * @param offset the first index, 0 by default.
     * @param length how many bytes, the rest of [bytes] by default.
     * @throws IndexOutOfBoundsException if the range lies outside [bytes].
     * @since 1.0.0
     */
    public fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) {
        checkRange(size = bytes.size, offset = offset, length = length)
        var crc = state
        var index = offset
        val end = offset + length
        while (end - index >= SLICES) {
            crc = sliced(crc = crc, bytes = bytes, index = index)
            index += SLICES
        }
        while (index < end) {
            crc = table0[(crc xor bytes[index].toInt()) and BYTE_MASK] xor (crc ushr BYTE_BITS)
            index += 1
        }
        state = crc
    }

    /**
     * Adds one byte.
     *
     * @param byte the byte, of which only the lowest eight bits count.
     * @since 1.0.0
     */
    public fun update(byte: Int) {
        state = table0[(state xor byte) and BYTE_MASK] xor (state ushr BYTE_BITS)
    }

    /**
     * Starts again from the checksum of no bytes.
     *
     * @since 1.0.0
     */
    public fun reset() {
        state = -1
    }

    /**
     * Shows the checksum.
     *
     * @return the checksum as text.
     * @since 1.0.0
     */
    override fun toString(): String = "Crc32(value=$value)"

    private fun sliced(crc: Int, bytes: ByteArray, index: Int): Int {
        val low = crc xor littleEndianAt(bytes, index)
        val high = littleEndianAt(bytes, index + WORD_BYTES)
        return table7[low and BYTE_MASK] xor
            table6[(low ushr SECOND_BYTE) and BYTE_MASK] xor
            table5[(low ushr THIRD_BYTE) and BYTE_MASK] xor
            table4[low ushr FOURTH_BYTE] xor
            table3[high and BYTE_MASK] xor
            table2[(high ushr SECOND_BYTE) and BYTE_MASK] xor
            table1[(high ushr THIRD_BYTE) and BYTE_MASK] xor
            table0[high ushr FOURTH_BYTE]
    }
}

private fun littleEndianAt(bytes: ByteArray, index: Int): Int = (bytes[index].toInt() and BYTE_MASK) or
    ((bytes[index + 1].toInt() and BYTE_MASK) shl SECOND_BYTE) or
    ((bytes[index + 2].toInt() and BYTE_MASK) shl THIRD_BYTE) or
    ((bytes[index + WORD_BYTES - 1].toInt() and BYTE_MASK) shl FOURTH_BYTE)

private fun buildTables(): Array<IntArray> {
    val first = IntArray(TABLE_SIZE) { byte ->
        var crc = byte
        repeat(BYTE_BITS) { crc = (crc ushr 1) xor (POLYNOMIAL and -(crc and 1)) }
        crc
    }
    val result = Array(SLICES) { IntArray(TABLE_SIZE) }
    first.copyInto(result[0])
    for (slice in 1 until SLICES) {
        val previous = result[slice - 1]
        val current = result[slice]
        repeat(TABLE_SIZE) { byte ->
            current[byte] = first[previous[byte] and BYTE_MASK] xor (previous[byte] ushr BYTE_BITS)
        }
    }
    return result
}

internal fun checkRange(size: Int, offset: Int, length: Int) {
    if (offset < 0 || length < 0 || offset > size - length) {
        throw IndexOutOfBoundsException("The range lies outside the bytes")
    }
}
