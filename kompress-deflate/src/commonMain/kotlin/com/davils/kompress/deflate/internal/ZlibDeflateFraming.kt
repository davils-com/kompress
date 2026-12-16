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

import com.davils.kompress.core.checksum.Adler32
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Sink

internal class ZlibDeflateFraming(private val level: Int, private val dictionaryId: Long?) : DeflateFraming {
    private val checksum = Adler32()

    override fun begin(output: Sink) {
        val dictionaryFlag = when (dictionaryId == null) {
            true -> 0
            false -> ZLIB_PRESET_DICTIONARY
        }
        val flags = (zlibLevelFlagOf(level) shl ZLIB_LEVEL_SHIFT) or dictionaryFlag
        val header = (ZLIB_METHOD_AND_WINDOW shl BYTE_BITS) or flags
        val checked = header + ZLIB_CHECK_DIVISOR - header % ZLIB_CHECK_DIVISOR
        output.writeShort(checked.toShort())
        dictionaryId?.let { id -> output.writeInt(id.toInt()) }
    }

    override fun update(bytes: ByteArray, offset: Int, length: Int) {
        checksum.update(bytes = bytes, offset = offset, length = length)
    }

    override fun end(output: Sink) {
        output.writeInt(checksum.value.toInt())
    }
}
