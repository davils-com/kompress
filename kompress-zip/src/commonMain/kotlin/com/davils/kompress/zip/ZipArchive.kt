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

package com.davils.kompress.zip

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.ByteOutput
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.Deflate
import com.davils.kompress.zip.internal.CentralRecord
import com.davils.kompress.zip.internal.CheckedOutput
import com.davils.kompress.zip.internal.RangeInput
import com.davils.kompress.zip.internal.locateData
import com.davils.kompress.zip.internal.readCentralDirectory
import com.davils.kompress.zip.internal.readEndRecord
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString

private const val CHUNK_BYTES: Int = 64 * 1_024

/**
 * A zip archive (PKWARE APPNOTE 6.3.10) read from a [RandomAccessInput], with its entries checked before any content
 * is read.
 *
 * [open] reads the end of central directory record, the ZIP64 records where they exist and the central directory,
 * which is the source of truth, and checks every local header against it. It refuses an archive that spans several
 * disks, that records an entry twice or a path below a file, whose entries overlap one another or the central
 * directory (the overlap bomb), whose headers disagree, or that breaks a bound of [ZipLimits]. Entries are stored or
 * deflated; encryption and every other method are refused as [com.davils.kompress.core.CompressionFailure.Unsupported].
 * Names are UTF-8 when the entry says so and CP437 otherwise, and every name is an [com.davils.kompress.core.EntryPath].
 *
 * An archive holds no resources of its own: the caller owns the input and keeps it open while the archive reads it.
 * An archive is immutable; reading entries from several coroutines at once is safe when the input is.
 *
 * @property entries the entries in the order of the central directory.
 * @property comment the comment of the archive, as the archive records it.
 * @property limits the bounds the archive was checked against and its entries are read with.
 * @since 1.0.0
 */
public class ZipArchive private constructor(
    private val input: RandomAccessInput,
    public val entries: List<ZipEntry>,
    public val comment: ByteString,
    public val limits: ZipLimits,
) {
    /**
     * Reads the content of [entry] into [output], decompressed and checked against its size and its CRC-32.
     *
     * The content goes to [output] while it is decompressed, before its size and checksum are known to be right, so
     * the caller discards what [output] received when this function throws. The content never exceeds the recorded
     * size, which [limits] bound.
     *
     * @param entry an entry of this archive.
     * @param output receives the content.
     * @throws IllegalArgumentException if [entry] belongs to another archive.
     * @throws com.davils.kompress.core.CompressionException if the content is corrupt or truncated, has another size
     *   or CRC-32 than the recorded ones, with [com.davils.kompress.core.CompressionFailure.ChecksumMismatch], or
     *   breaks [ZipLimits.entry].
     * @throws kotlinx.io.IOException if the input cannot be read.
     * @since 1.0.0
     */
    public suspend fun read(entry: ZipEntry, output: ByteOutput) {
        require(entries.getOrNull(entry.ordinal) === entry) { "The entry belongs to another archive" }
        val end = entry.dataOffset + entry.compressedSize
        val compressed = RangeInput(input = input, start = entry.dataOffset, end = end)
        val checked = CheckedOutput(output = output, entry = entry)
        when (entry.method) {
            ZipMethod.Stored -> copy(input = compressed, output = checked)
            ZipMethod.Deflated -> Deflate(limits = limits.entry).decompress(input = compressed, output = checked)
        }
        checked.finish()
    }

    /**
     * Reads the content of [entry] into memory, decompressed and checked as [read] does.
     *
     * @param entry an entry of this archive.
     * @return the content.
     * @throws IllegalArgumentException if [entry] belongs to another archive.
     * @throws com.davils.kompress.core.CompressionException as [read] does.
     * @throws kotlinx.io.IOException if the input cannot be read.
     * @since 1.0.0
     */
    public suspend fun readBytes(entry: ZipEntry): ByteString = Buffer().use { content ->
        read(entry = entry) { from, offset, length ->
            content.write(source = from, startIndex = offset, endIndex = offset + length)
        }
        content.readByteString()
    }

    /**
     * Shows the number of entries.
     *
     * @return the archive as text.
     * @since 1.0.0
     */
    override fun toString(): String = "ZipArchive(entries=${entries.size})"

    /**
     * Opens archives.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Reads and checks the central directory and every local header of the archive in [input].
         *
         * The work grows linearly with the size of the central directory and the number of entries, which [limits]
         * bound before anything else is read.
         *
         * @param input the archive.
         * @param limits the bounds of the archive; [ZipLimits.Default] by default.
         * @return the archive.
         * @throws com.davils.kompress.core.CompressionException if the archive is corrupt or truncated, with
         *   [com.davils.kompress.core.CompressionFailure.Corrupt] or
         *   [com.davils.kompress.core.CompressionFailure.Truncated], uses encryption, another method or several disks,
         *   with [com.davils.kompress.core.CompressionFailure.Unsupported], has an unsafe, duplicate or conflicting
         *   path, with [com.davils.kompress.core.CompressionFailure.UnsafeEntry], or breaks [limits], with
         *   [com.davils.kompress.core.CompressionFailure.LimitExceeded].
         * @throws kotlinx.io.IOException if the input cannot be read.
         * @since 1.0.0
         */
        public suspend fun open(input: RandomAccessInput, limits: ZipLimits = ZipLimits.Default): ZipArchive {
            val end = readEndRecord(input = input, limits = limits)
            val records = readCentralDirectory(input = input, end = end, limits = limits)
            val dataOffsets = locateData(input = input, records = records, end = end, limits = limits)
            val entries = records.mapIndexed { index, record ->
                entryOf(record = record, dataOffset = dataOffsets[index], ordinal = index)
            }
            return ZipArchive(input = input, entries = entries, comment = end.comment, limits = limits)
        }

        private fun entryOf(record: CentralRecord, dataOffset: Long, ordinal: Int): ZipEntry = ZipEntry(
            path = record.path,
            kind = record.kind,
            method = record.method,
            size = record.size,
            compressedSize = record.compressedSize,
            crc32 = record.crc32,
            modified = record.modified,
            mode = record.mode,
            dataOffset = dataOffset,
            ordinal = ordinal,
        )

        private suspend fun copy(input: ByteInput, output: ByteOutput) {
            val chunk = ByteArray(CHUNK_BYTES)
            var read = input.read(into = chunk, offset = 0, length = chunk.size)
            while (read >= 0) {
                output.write(from = chunk, offset = 0, length = read)
                read = input.read(into = chunk, offset = 0, length = chunk.size)
            }
        }
    }
}
