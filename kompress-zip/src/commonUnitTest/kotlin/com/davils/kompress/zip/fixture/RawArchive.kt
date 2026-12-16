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

package com.davils.kompress.zip.fixture

import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString
import kotlinx.io.writeIntLe
import kotlinx.io.writeLongLe
import kotlinx.io.writeShortLe

private const val LOCAL: Int = 0x04034b50
private const val CENTRAL: Int = 0x02014b50
private const val END: Int = 0x06054b50
private const val ZIP64_END: Int = 0x06064b50
private const val ZIP64_LOCATOR: Int = 0x07064b50
private const val VERSION: Int = 20
private const val ZIP64_VERSION: Int = 45
private const val ZIP64_RECORD_SIZE: Long = 44L

internal class RawArchive(entries: List<RawEntry>) {
    val entries: MutableList<RawEntry> = entries.toMutableList()
    var comment: ByteArray = ByteArray(0)
    var commentLength: Int? = null
    var disk: Int = 0
    var directoryDisk: Int = 0
    var diskEntries: Int? = null
    var totalEntries: Int? = null
    var directorySize: Long? = null
    var directoryOffset: Long? = null
    var hasZip64: Boolean = false
    var zip64Entries: Long? = null
    var zip64DiskEntries: Long? = null
    var zip64DirectorySize: Long? = null
    var zip64DirectoryOffset: Long? = null
    var zip64Disk: Int = 0
    var zip64DirectoryDisk: Int = 0
    var zip64RecordSize: Long = ZIP64_RECORD_SIZE
    var zip64RecordOffset: Long? = null
    var locatorDisk: Int = 0
    var locatorDisks: Int = 1
    var prefix: ByteArray = ByteArray(0)
    var trailing: ByteArray = ByteArray(0)

    constructor(vararg entries: RawEntry) : this(entries.toList())

    fun build(): ByteString {
        val out = Buffer()
        out.write(prefix)
        val offsets = entries.map { entry -> writeLocal(out = out, entry = entry) }
        val start = out.size
        entries.forEachIndexed { index, entry -> writeCentral(out = out, entry = entry, offset = offsets[index]) }
        val size = out.size - start
        if (hasZip64) writeZip64(out = out, start = start, size = size)
        writeEnd(out = out, start = start, size = size)
        out.write(trailing)
        return out.readByteString()
    }

    private fun writeLocal(out: Buffer, entry: RawEntry): Long {
        val offset = out.size
        out.writeIntLe(LOCAL)
        out.writeShortLe(VERSION.toShort())
        out.writeShortLe((entry.localFlags ?: entry.flags).toShort())
        out.writeShortLe((entry.localMethod ?: entry.method).toShort())
        out.writeShortLe(entry.time.toShort())
        out.writeShortLe(entry.date.toShort())
        out.writeIntLe((entry.localCrc ?: entry.crc).toInt())
        out.writeIntLe((entry.localCompressedSize ?: entry.compressedSize).toInt())
        out.writeIntLe((entry.localSize ?: entry.size).toInt())
        out.writeShortLe(entry.localName.size.toShort())
        out.writeShortLe(entry.localExtra.size.toShort())
        out.write(entry.localName)
        out.write(entry.localExtra)
        out.write(entry.data)
        out.write(entry.descriptor)
        return offset
    }

    private fun writeCentral(out: Buffer, entry: RawEntry, offset: Long) {
        out.writeIntLe(CENTRAL)
        out.writeShortLe(entry.madeBy.toShort())
        out.writeShortLe(VERSION.toShort())
        out.writeShortLe(entry.flags.toShort())
        out.writeShortLe(entry.method.toShort())
        out.writeShortLe(entry.time.toShort())
        out.writeShortLe(entry.date.toShort())
        out.writeIntLe(entry.crc.toInt())
        out.writeIntLe(entry.compressedSize.toInt())
        out.writeIntLe(entry.size.toInt())
        out.writeShortLe(entry.name.size.toShort())
        out.writeShortLe(entry.centralExtra.size.toShort())
        out.writeShortLe(entry.comment.size.toShort())
        out.writeShortLe(entry.disk.toShort())
        out.writeShortLe(0)
        out.writeIntLe(entry.external.toInt())
        out.writeIntLe((entry.offset ?: offset).toInt())
        out.write(entry.name)
        out.write(entry.centralExtra)
        out.write(entry.comment)
    }

    private fun writeZip64(out: Buffer, start: Long, size: Long) {
        val recordOffset = out.size
        val count = entries.size.toLong()
        out.writeIntLe(ZIP64_END)
        out.writeLongLe(zip64RecordSize)
        out.writeShortLe(ZIP64_VERSION.toShort())
        out.writeShortLe(ZIP64_VERSION.toShort())
        out.writeIntLe(zip64Disk)
        out.writeIntLe(zip64DirectoryDisk)
        out.writeLongLe(zip64DiskEntries ?: zip64Entries ?: count)
        out.writeLongLe(zip64Entries ?: count)
        out.writeLongLe(zip64DirectorySize ?: size)
        out.writeLongLe(zip64DirectoryOffset ?: start)
        out.writeIntLe(ZIP64_LOCATOR)
        out.writeIntLe(locatorDisk)
        out.writeLongLe(zip64RecordOffset ?: recordOffset)
        out.writeIntLe(locatorDisks)
    }

    private fun writeEnd(out: Buffer, start: Long, size: Long) {
        out.writeIntLe(END)
        out.writeShortLe(disk.toShort())
        out.writeShortLe(directoryDisk.toShort())
        out.writeShortLe((diskEntries ?: totalEntries ?: entries.size).toShort())
        out.writeShortLe((totalEntries ?: entries.size).toShort())
        out.writeIntLe((directorySize ?: size).toInt())
        out.writeIntLe((directoryOffset ?: start).toInt())
        out.writeShortLe((commentLength ?: comment.size).toShort())
        out.write(comment)
    }
}
