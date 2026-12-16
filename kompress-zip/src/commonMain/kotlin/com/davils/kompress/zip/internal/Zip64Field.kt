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

import com.davils.kompress.core.CompressionFailure

internal class Zip64Field(private val data: ByteArray?) {
    private var position = 0

    val isPresent: Boolean get() = data != null

    fun valueOr(recorded: Long, sentinel: Long, width: Int): Long {
        if (recorded != sentinel) return recorded
        val bytes = data ?: refuse(CompressionFailure.Corrupt, "a ZIP64 extra field for a value of $sentinel")
        return take(bytes = bytes, width = width)
    }

    private fun take(bytes: ByteArray, width: Int): Long {
        if (position + width > bytes.size) refuse(CompressionFailure.Corrupt, "a ZIP64 extra field long enough")
        val value = when (width == ZIP64_WIDTH) {
            true -> bytes.u64(position)
            false -> bytes.u32(position)
        }
        position += width
        if (value < 0) refuse(CompressionFailure.Corrupt, "a ZIP64 value below 2^63")
        return value
    }
}
