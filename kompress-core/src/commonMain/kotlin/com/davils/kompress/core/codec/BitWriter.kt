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

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Sink

private const val BYTE_BITS: Int = 8
private const val MAXIMUM_BITS: Int = 32

/**
 * Writes a stream of bits to [sink], least significant bit first, as DEFLATE and Brotli pack them. Not thread safe.
 *
 * @param sink receives every completed byte at once.
 * @since 1.0.0
 */
@DavilsInternal
public class BitWriter(private val sink: Sink) {
    private var bits: Long = 0L
    private var pending: Int = 0

    /**
     * The bytes written to the sink so far.
     *
     * @since 1.0.0
     */
    public var bytesWritten: Long = 0L
        private set

    /**
     * The bits written but not yet completed to a byte.
     *
     * @since 1.0.0
     */
    public val pendingBits: Int get() = pending

    /**
     * Writes the lowest [count] bits of [value], the lowest bit first.
     *
     * @param value the bits.
     * @param count from 0 to 32.
     * @since 1.0.0
     */
    public fun write(value: Int, count: Int) {
        require(count in 0..MAXIMUM_BITS) { "A write takes 0 to 32 bits" }
        val mask = (1L shl count) - 1L
        val masked = value.toLong() and mask
        bits = bits or (masked shl pending)
        pending += count
        while (pending >= BYTE_BITS) {
            sink.writeByte(bits.toByte())
            bits = bits ushr BYTE_BITS
            pending -= BYTE_BITS
            bytesWritten += 1
        }
    }

    /**
     * Writes zero bits up to the next byte boundary.
     *
     * @since 1.0.0
     */
    public fun alignToByte() {
        val partial = pending % BYTE_BITS
        if (partial != 0) write(value = 0, count = BYTE_BITS - partial)
    }

    /**
     * Writes [length] bytes of [source] from [offset]; the writer must be at a byte boundary.
     *
     * @param source the bytes.
     * @param offset the first index of [source].
     * @param length how many bytes.
     * @since 1.0.0
     */
    public fun writeAlignedBytes(source: ByteArray, offset: Int, length: Int) {
        check(pending == 0) { "The writer is not at a byte boundary" }
        sink.write(source, startIndex = offset, endIndex = offset + length)
        bytesWritten += length
    }
}
