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

package com.davils.kompress.tar.internal

internal const val BLOCK_SIZE: Int = 512
internal const val NAME_OFFSET: Int = 0
internal const val NAME_LENGTH: Int = 100
internal const val MODE_OFFSET: Int = 100
internal const val USER_ID_OFFSET: Int = 108
internal const val GROUP_ID_OFFSET: Int = 116
internal const val ID_LENGTH: Int = 8
internal const val SIZE_OFFSET: Int = 124
internal const val SIZE_LENGTH: Int = 12
internal const val TIME_OFFSET: Int = 136
internal const val TIME_LENGTH: Int = 12
internal const val CHECKSUM_OFFSET: Int = 148
internal const val CHECKSUM_LENGTH: Int = 8
internal const val TYPE_OFFSET: Int = 156
internal const val LINK_NAME_OFFSET: Int = 157
internal const val MAGIC_OFFSET: Int = 257
internal const val USER_NAME_OFFSET: Int = 265
internal const val GROUP_NAME_OFFSET: Int = 297
internal const val OWNER_NAME_LENGTH: Int = 32
internal const val DEVICE_MAJOR_OFFSET: Int = 329
internal const val DEVICE_MINOR_OFFSET: Int = 337
internal const val PREFIX_OFFSET: Int = 345
internal const val PREFIX_LENGTH: Int = 155
internal const val MODE_BITS: Long = 0xFFFL
internal const val NUL: Byte = 0
internal const val SPACE: Byte = 0x20
internal const val SLASH: Byte = 0x2F
internal const val SEPARATOR: String = "/"
internal val posixMagic: ByteArray = "ustar\u000000".encodeToByteArray()
internal val gnuMagic: ByteArray = "ustar  \u0000".encodeToByteArray()

internal fun paddingOf(size: Long): Long = (BLOCK_SIZE - size % BLOCK_SIZE) % BLOCK_SIZE

internal fun isZero(bytes: ByteArray, from: Int, to: Int): Boolean {
    for (index in from until to) {
        if (bytes[index] != NUL) return false
    }
    return true
}
