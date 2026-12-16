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

package com.davils.kompress.gzip.internal

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.core.codec.BitReader
import com.davils.kore.core.annotation.DavilsInternal

internal class HeaderReader(private val reader: BitReader, private val limits: DecompressionLimits) {
    private val checksum = Crc32()
    private var metadataLeft = 0

    fun read(isFirst: Boolean, members: Int) {
        checksum.reset()
        metadataLeft = limits.maximumMetadataBytes
        readMagic(isFirst)
        if (members >= limits.maximumMembers) {
            throw CompressionException(CompressionFailure.LimitExceeded, "at most ${limits.maximumMembers} members")
        }
        val flags = readMethodAndFlags()
        repeat(TIME_AND_SYSTEM_BYTES) { byte() }
        readFields(flags)
    }

    private fun readMethodAndFlags(): Int {
        if (byte() != DEFLATED) {
            throw CompressionException(CompressionFailure.Unsupported, "the compression method 8, DEFLATE")
        }
        val flags = byte()
        if (flags and RESERVED_FLAGS != 0) {
            throw CompressionException(CompressionFailure.Corrupt, "a header without reserved flags")
        }
        return flags
    }

    private fun readMagic(isFirst: Boolean) {
        val isGzip = byte() == FIRST_MAGIC && byte() == SECOND_MAGIC
        if (isGzip) return
        val failure = when (isFirst) {
            true -> CompressionFailure.Corrupt
            false -> CompressionFailure.TrailingData
        }
        throw CompressionException(failure, "the gzip magic 1f 8b at the start of a member")
    }

    private fun readFields(flags: Int) {
        if (flags and EXTRA_FLAG != 0) readExtra()
        if (flags and NAME_FLAG != 0) readTerminated()
        if (flags and COMMENT_FLAG != 0) readTerminated()
        if (flags and HEADER_CHECK_FLAG != 0) checkHeader()
    }

    private fun readExtra() {
        val length = byte() or (byte() shl BYTE_BITS)
        spend(length)
        repeat(length) { byte() }
    }

    private fun readTerminated() {
        var value = byte()
        while (value != 0) {
            spend(1)
            value = byte()
        }
    }

    private fun checkHeader() {
        val expected = checksum.value and SHORT_MASK
        val recorded = reader.read(BYTE_BITS) or (reader.read(BYTE_BITS) shl BYTE_BITS)
        if (recorded.toLong() != expected) {
            throw CompressionException(CompressionFailure.ChecksumMismatch, "the CRC-16 of the header")
        }
    }

    private fun spend(bytes: Int) {
        if (bytes > metadataLeft) {
            throw CompressionException(
                CompressionFailure.LimitExceeded,
                "at most ${limits.maximumMetadataBytes} bytes of extra field, name and comment",
            )
        }
        metadataLeft -= bytes
    }

    private fun byte(): Int {
        val value = reader.read(BYTE_BITS)
        checksum.update(value)
        return value
    }
}
