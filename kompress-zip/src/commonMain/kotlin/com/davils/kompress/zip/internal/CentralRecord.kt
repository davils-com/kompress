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

import com.davils.kompress.core.EntryPath
import com.davils.kompress.zip.ZipEntryKind
import com.davils.kompress.zip.ZipMethod
import com.davils.kompress.zip.ZipTimestamp

internal class CentralRecord(
    val path: EntryPath,
    val kind: ZipEntryKind,
    val method: ZipMethod,
    val flags: Int,
    val sizes: RecordedSizes,
    val localOffset: Long,
    val name: ByteArray,
    val mode: Int?,
    val modified: ZipTimestamp?,
) {
    var hasLocalZip64: Boolean = false

    val crc32: Long get() = sizes.crc32

    val compressedSize: Long get() = sizes.compressedSize

    val size: Long get() = sizes.size

    val hasWideSizes: Boolean get() = sizes.hasWideSizes
}
