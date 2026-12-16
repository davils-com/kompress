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

import com.davils.kompress.core.CompressionFailure

internal fun parseHeader(block: ByteArray): Header {
    if (!checksumMatches(block)) refuse(CompressionFailure.ChecksumMismatch, "a header whose checksum matches it")
    val isPosix = startsWith(block = block, offset = MAGIC_OFFSET, expected = posixMagic)
    val isGnu = startsWith(block = block, offset = MAGIC_OFFSET, expected = gnuMagic)
    if (!isPosix && !isGnu) refuse(CompressionFailure.Unsupported, "a header in the ustar or GNU format")
    val kind = HeaderKind.of(block[TYPE_OFFSET])
    unsignedField(block = block, offset = DEVICE_MAJOR_OFFSET, length = ID_LENGTH, field = "device major number")
    unsignedField(block = block, offset = DEVICE_MINOR_OFFSET, length = ID_LENGTH, field = "device minor number")
    val mode = unsignedField(block = block, offset = MODE_OFFSET, length = ID_LENGTH, field = "mode")
    return Header(
        kind = kind,
        name = nameOf(block = block, isPosix = isPosix),
        linkName = cString(block = block, offset = LINK_NAME_OFFSET, length = NAME_LENGTH),
        mode = (mode and MODE_BITS).toInt(),
        userId = unsignedField(block = block, offset = USER_ID_OFFSET, length = ID_LENGTH, field = "user id"),
        groupId = unsignedField(block = block, offset = GROUP_ID_OFFSET, length = ID_LENGTH, field = "group id"),
        size = unsignedField(block = block, offset = SIZE_OFFSET, length = SIZE_LENGTH, field = "size"),
        modificationTime = numberField(block = block, offset = TIME_OFFSET, length = TIME_LENGTH, field = "time"),
        userName = cString(block = block, offset = USER_NAME_OFFSET, length = OWNER_NAME_LENGTH),
        groupName = cString(block = block, offset = GROUP_NAME_OFFSET, length = OWNER_NAME_LENGTH),
    )
}

private fun nameOf(block: ByteArray, isPosix: Boolean): ByteArray {
    val name = cString(block = block, offset = NAME_OFFSET, length = NAME_LENGTH)
    val prefix = cString(block = block, offset = PREFIX_OFFSET, length = PREFIX_LENGTH)
    if (!isPosix || prefix.isEmpty()) return name
    return prefix + SLASH + name
}

private fun startsWith(block: ByteArray, offset: Int, expected: ByteArray): Boolean =
    expected.indices.all { index -> block[offset + index] == expected[index] }
