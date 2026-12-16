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

package com.davils.kompress.brotli.internal

import kotlin.io.encoding.Base64

private const val BYTE_MASK: Int = 0xFF

internal object StaticDictionary {
    const val SIZE: Int = 122_784
    const val MINIMUM_WORD_LENGTH: Int = 4
    const val MAXIMUM_WORD_LENGTH: Int = 24

    private val SIZE_BITS: IntArray = intArrayOf(
        0, 0, 0, 0, 10, 10, 11, 11, 10, 10, 10, 10, 10, 9, 9, 8, 7, 7, 8, 7, 7, 6, 6, 5, 5,
    )

    private val OFFSETS: IntArray = IntArray(MAXIMUM_WORD_LENGTH + 2).also { offsets ->
        for (length in MINIMUM_WORD_LENGTH..MAXIMUM_WORD_LENGTH) {
            offsets[length + 1] = offsets[length] + (length shl SIZE_BITS[length])
        }
    }

    private val BYTES: ByteArray by lazy { decode() }

    fun sizeBits(length: Int): Int = SIZE_BITS[length]

    fun offset(length: Int): Int = OFFSETS[length]

    fun byteAt(index: Int): Int = BYTES[index].toInt() and BYTE_MASK

    fun copy(from: Int, target: ByteArray, offset: Int, length: Int) {
        BYTES.copyInto(destination = target, destinationOffset = offset, startIndex = from, endIndex = from + length)
    }

    fun bytes(): ByteArray = BYTES.copyOf()

    private fun decode(): ByteArray {
        val text = dictionaryBase64.joinToString(separator = "")
        return Base64.Mime.decode(text)
    }
}
