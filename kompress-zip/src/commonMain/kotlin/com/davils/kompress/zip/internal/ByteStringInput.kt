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

import com.davils.kompress.zip.RandomAccessInput
import kotlinx.io.bytestring.ByteString

internal class ByteStringInput(private val bytes: ByteString) : RandomAccessInput {
    override val size: Long get() = bytes.size.toLong()

    override suspend fun read(at: Long, into: ByteArray, offset: Int, length: Int): Int {
        checkPositionalRange(at = at, size = into.size, offset = offset, length = length)
        if (at >= size) return -1
        val count = minOf(a = length.toLong(), b = size - at).toInt()
        bytes.copyInto(
            destination = into,
            destinationOffset = offset,
            startIndex = at.toInt(),
            endIndex = at.toInt() + count,
        )
        return count
    }

    override fun toString(): String = "RandomAccessInput(size=$size)"
}
