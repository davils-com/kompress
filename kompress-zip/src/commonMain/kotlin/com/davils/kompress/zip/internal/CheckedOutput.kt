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

import com.davils.kompress.core.ByteOutput
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.zip.ZipEntry

internal class CheckedOutput(private val output: ByteOutput, private val entry: ZipEntry) : ByteOutput {
    private val crc = Crc32()
    private var written = 0L

    override suspend fun write(from: ByteArray, offset: Int, length: Int) {
        if (length > entry.size - written) {
            refuse(CompressionFailure.ChecksumMismatch, "content of the recorded ${entry.size} bytes")
        }
        crc.update(bytes = from, offset = offset, length = length)
        written += length
        output.write(from = from, offset = offset, length = length)
    }

    fun finish() {
        if (written != entry.size) {
            refuse(CompressionFailure.ChecksumMismatch, "content of the recorded ${entry.size} bytes, found $written")
        }
        if (crc.value != entry.crc32) refuse(CompressionFailure.ChecksumMismatch, "content with the recorded CRC-32")
    }
}
