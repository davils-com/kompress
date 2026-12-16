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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.checksum.Adler32
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.deflate.DeflateDecoder
import com.davils.kore.core.annotation.DavilsInternal

internal class ZlibInflateFraming(private val dictionary: ByteArray?, private val dictionaryId: Long) : InflateFraming {
    private val checksum = Adler32()

    override fun begin(reader: BitReader, decoder: DeflateDecoder) {
        val method = reader.read(BYTE_BITS)
        val flags = reader.read(BYTE_BITS)
        checkHeader(method = method, flags = flags)
        val windowInfo = method ushr ZLIB_WINDOW_SHIFT
        if (windowInfo > ZLIB_MAXIMUM_WINDOW_INFO) {
            throw CompressionException(CompressionFailure.Corrupt, "a window of at most 32 KiB, CINFO 7 or less")
        }
        decoder.maximumDistance = 1 shl windowInfo + ZLIB_WINDOW_OFFSET
        if (flags and ZLIB_PRESET_DICTIONARY != 0) presetDictionary(reader = reader, decoder = decoder)
    }

    override fun update(bytes: ByteArray, offset: Int, length: Int) {
        checksum.update(bytes = bytes, offset = offset, length = length)
    }

    override fun end(reader: BitReader) {
        if (readBigEndianInt(reader) != checksum.value) {
            throw CompressionException(CompressionFailure.ChecksumMismatch, "the Adler-32 of the decompressed data")
        }
    }

    private fun checkHeader(method: Int, flags: Int) {
        if (((method shl BYTE_BITS) or flags) % ZLIB_CHECK_DIVISOR != 0) {
            throw CompressionException(CompressionFailure.Corrupt, "a header whose FCHECK makes it a multiple of 31")
        }
        if (method and ZLIB_METHOD_MASK != ZLIB_DEFLATED) {
            throw CompressionException(CompressionFailure.Unsupported, "the compression method 8, DEFLATE")
        }
    }

    private fun presetDictionary(reader: BitReader, decoder: DeflateDecoder) {
        val id = readBigEndianInt(reader)
        val known = dictionary?.takeIf { id == dictionaryId }
            ?: throw CompressionException(CompressionFailure.Unsupported, "a preset dictionary that was supplied")
        decoder.preset(known)
    }

    private fun readBigEndianInt(reader: BitReader): Long {
        var value = 0L
        repeat(INT_BYTES) { value = (value shl BYTE_BITS) or reader.read(BYTE_BITS).toLong() }
        return value
    }
}
