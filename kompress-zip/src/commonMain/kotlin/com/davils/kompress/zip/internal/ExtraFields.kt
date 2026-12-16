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

private const val FIELD_HEADER_SIZE: Int = 4

internal fun zip64FieldOf(extra: ByteArray): Zip64Field {
    var found: ByteArray? = null
    var index = 0
    while (index < extra.size) {
        if (index + FIELD_HEADER_SIZE > extra.size) refuse(CompressionFailure.Corrupt, "an extra field of whole fields")
        val id = extra.u16(index)
        val length = extra.u16(index + 2)
        val start = index + FIELD_HEADER_SIZE
        if (length > extra.size - start) refuse(CompressionFailure.Corrupt, "an extra field of whole fields")
        val isEncrypted = id == AES_EXTRA_ID || id == STRONG_ENCRYPTION_EXTRA_ID
        if (isEncrypted) refuse(CompressionFailure.Unsupported, "an entry without encryption")
        val isZip64 = id == ZIP64_EXTRA_ID
        if (isZip64 && found != null) refuse(CompressionFailure.Corrupt, "a single ZIP64 extra field")
        if (isZip64) found = extra.copyOfRange(fromIndex = start, toIndex = start + length)
        index = start + length
    }
    return Zip64Field(found)
}
