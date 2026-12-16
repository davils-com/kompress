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

private const val MODULUS: Int = 65_521
private const val BLOCK: Int = 5_552
private const val HALF_BITS: Int = 16
private const val BYTE_MASK: Int = 0xFF

/**
 * The Adler-32 checksum of RFC 1950, as zlib uses it.
 *
 * A checksum detects accidental corruption only; it is no protection against an attacker. Not thread safe.
 *
 * @since 1.0.0
 */
public class Adler32 {
    private var low: Int = 1
    private var high: Int = 0

    /**
     * The checksum of every byte so far, from 0 to 2^32 - 1.
     *
     * @since 1.0.0
     */
    public val value: Long get() = (high.toLong() shl HALF_BITS) or low.toLong()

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
        var index = offset
        val end = offset + length
        var sumLow = low.toLong()
        var sumHigh = high.toLong()
        while (index < end) {
            val stop = minOf(a = end, b = index + BLOCK)
            while (index < stop) {
                sumLow += bytes[index].toInt() and BYTE_MASK
                sumHigh += sumLow
                index += 1
            }
            sumLow %= MODULUS
            sumHigh %= MODULUS
        }
        low = sumLow.toInt()
        high = sumHigh.toInt()
    }

    /**
     * Adds one byte.
     *
     * @param byte the byte, of which only the lowest eight bits count.
     * @since 1.0.0
     */
    public fun update(byte: Int) {
        low = (low + (byte and BYTE_MASK)) % MODULUS
        high = (high + low) % MODULUS
    }

    /**
     * Starts again from the checksum of no bytes.
     *
     * @since 1.0.0
     */
    public fun reset() {
        low = 1
        high = 0
    }

    /**
     * Shows the checksum.
     *
     * @return the checksum as text.
     * @since 1.0.0
     */
    override fun toString(): String = "Adler32(value=$value)"
}
