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

package com.davils.kompress.core.codec

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Source
import kotlinx.io.readTo

private const val BYTE_BITS: Int = 8
private const val BYTE_MASK: Long = 0xFFL
private const val MAXIMUM_PEEK_BITS: Int = 32

/**
 * Reads a stream of bits from [source], least significant bit first, as DEFLATE and Brotli pack them.
 *
 * The reader pulls a byte from [source] only when it needs one of its bits, so it holds at most four bytes it has not
 * used. A peek past the end of [source] reads zero bits, which lets a decoder look up a short prefix code in the last
 * byte; a skip or read past the end throws [CompressionException] with [CompressionFailure.Truncated]. Not thread safe.
 *
 * @param source the bytes.
 * @since 1.0.0
 */
@DavilsInternal
public class BitReader(private val source: Source) {
    private var bits: Long = 0L
    private var available: Int = 0

    /**
     * The bytes pulled from the source so far, including those whose bits are still unread.
     *
     * @since 1.0.0
     */
    public var bytesRead: Long = 0L
        private set

    /**
     * The bits pulled from the source and not read yet.
     *
     * @since 1.0.0
     */
    public val bitsAvailable: Int get() = available

    /**
     * Returns the next [count] bits without reading them; bits past the end of the source are zero.
     *
     * @param count from 0 to 32.
     * @return the bits, the first one in the lowest position.
     * @since 1.0.0
     */
    public fun peek(count: Int): Int {
        require(count in 0..MAXIMUM_PEEK_BITS) { "A peek takes 0 to 32 bits" }
        fill(count)
        return (bits and maskOf(count)).toInt()
    }

    /**
     * Drops the next [count] bits.
     *
     * @param count from 0 to 32.
     * @throws CompressionException if the source ends first.
     * @since 1.0.0
     */
    public fun skip(count: Int) {
        require(count in 0..MAXIMUM_PEEK_BITS) { "A skip takes 0 to 32 bits" }
        if (!fill(count)) throw CompressionException(CompressionFailure.Truncated, "$count more bits")
        bits = bits ushr count
        available -= count
    }

    /**
     * Reads the next [count] bits.
     *
     * @param count from 0 to 32.
     * @return the bits, the first one in the lowest position.
     * @throws CompressionException if the source ends first.
     * @since 1.0.0
     */
    public fun read(count: Int): Int {
        val value = peek(count)
        skip(count)
        return value
    }

    /**
     * Reads the next bit.
     *
     * @return true if it is 1.
     * @throws CompressionException if the source ends first.
     * @since 1.0.0
     */
    public fun readBit(): Boolean = read(1) == 1

    /**
     * Drops the bits up to the next byte boundary of the stream.
     *
     * @return the dropped bits, so that a format may require them to be zero.
     * @since 1.0.0
     */
    public fun alignToByte(): Int {
        val partial = available % BYTE_BITS
        return read(partial)
    }

    /**
     * Reads [length] whole bytes into [target] at [offset]; the reader must be at a byte boundary.
     *
     * @param target receives the bytes.
     * @param offset the first index of [target] to fill.
     * @param length how many bytes to read.
     * @throws CompressionException if the source ends first.
     * @since 1.0.0
     */
    public fun readAlignedBytes(target: ByteArray, offset: Int, length: Int) {
        check(available % BYTE_BITS == 0) { "The reader is not at a byte boundary" }
        val buffered = minOf(a = length, b = available / BYTE_BITS)
        repeat(buffered) { index -> target[offset + index] = read(BYTE_BITS).toByte() }
        val direct = length - buffered
        if (direct == 0) return
        if (!source.request(direct.toLong())) {
            throw CompressionException(CompressionFailure.Truncated, "$length more bytes")
        }
        source.readTo(target, startIndex = offset + buffered, endIndex = offset + length)
        bytesRead += direct
    }

    /**
     * Hands back the whole bytes pulled from the source but not read, after the stream ended at a byte boundary, so
     * that a container can read its trailer from them first.
     *
     * @return the unread bytes, at most four.
     * @since 1.0.0
     */
    public fun takeUnreadBytes(): ByteArray {
        check(available % BYTE_BITS == 0) { "The reader is not at a byte boundary" }
        val unread = ByteArray(available / BYTE_BITS) { read(BYTE_BITS).toByte() }
        bytesRead -= unread.size
        return unread
    }

    /**
     * Tells whether neither unread bits nor further bytes remain.
     *
     * @return true at the end of the stream.
     * @since 1.0.0
     */
    public fun isExhausted(): Boolean = available == 0 && !source.request(1L)

    private fun fill(count: Int): Boolean {
        while (available < count) {
            if (!source.request(1L)) return false
            val next = source.readByte().toLong() and BYTE_MASK
            bits = bits or (next shl available)
            available += BYTE_BITS
            bytesRead += 1
        }
        return true
    }

    private fun maskOf(count: Int): Long = (1L shl count) - 1L
}
