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

@file:OptIn(DavilsInternal::class)

package com.davils.kompress.zip

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.EntryPath
import com.davils.kompress.core.checksum.Crc32
import com.davils.kompress.core.compress
import com.davils.kompress.deflate.Deflate
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.zip.internal.CENTRAL_SIGNATURE
import com.davils.kompress.zip.internal.DESCRIPTOR_SIGNATURE
import com.davils.kompress.zip.internal.DOS_DIRECTORY
import com.davils.kompress.zip.internal.END_SIGNATURE
import com.davils.kompress.zip.internal.EntrySink
import com.davils.kompress.zip.internal.EntryTree
import com.davils.kompress.zip.internal.FLAG_DESCRIPTOR
import com.davils.kompress.zip.internal.FLAG_UTF8
import com.davils.kompress.zip.internal.INT_SENTINEL
import com.davils.kompress.zip.internal.LOCAL_SIGNATURE
import com.davils.kompress.zip.internal.MAXIMUM_FIELD_BYTES
import com.davils.kompress.zip.internal.MODE_DIRECTORY_DEFAULT
import com.davils.kompress.zip.internal.MODE_FILE
import com.davils.kompress.zip.internal.SHORT_SENTINEL
import com.davils.kompress.zip.internal.VERSION_DEFLATED
import com.davils.kompress.zip.internal.VERSION_MADE_BY
import com.davils.kompress.zip.internal.VERSION_STORED
import com.davils.kompress.zip.internal.VERSION_ZIP64
import com.davils.kompress.zip.internal.WrittenEntry
import com.davils.kompress.zip.internal.ZIP64_END_FIXED_SIZE
import com.davils.kompress.zip.internal.ZIP64_END_SIGNATURE
import com.davils.kompress.zip.internal.ZIP64_EXTRA_ID
import com.davils.kompress.zip.internal.ZIP64_LOCATOR_SIGNATURE
import com.davils.kompress.zip.internal.ZIP64_WIDTH
import com.davils.kompress.zip.internal.Zip64Thresholds
import com.davils.kompress.zip.internal.ZipOutput
import com.davils.kompress.zip.internal.decodeUtf8OrNull
import com.davils.kompress.zip.internal.refuse
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.io.RawSink
import kotlinx.io.bytestring.ByteString

private const val MODE_SHIFT: Int = 16
private const val EXTRA_HEADER_BYTES: Int = 4
private const val LOCAL_ZIP64_BYTES: Int = 2 * ZIP64_WIDTH
private const val NO_VALUE: Long = 0L

/**
 * Writes a zip archive (PKWARE APPNOTE 6.3.10) to a [RawSink], deterministically: the same calls with the same
 * content give the same bytes on every target.
 *
 * Entries are written in the order of the calls, every one with the same [timestamp], the UTF-8 flag, the permissions
 * `0644` for files and `0755` for directories as made on Unix, and no extra field but ZIP64. ZIP64 records are written
 * exactly where a size, an offset or the number of entries needs them. [file] with content writes the sizes in the
 * local header; [file] without content streams the entry through DEFLATE and writes the sizes in a data descriptor with
 * its signature. Every name becomes an [EntryPath] first, and a name used twice or below a file is refused, so that
 * [ZipArchive] reads every archive this writer makes.
 *
 * [close] writes the central directory and closes the sink. A writer is not thread safe, and after a call threw it is
 * left in an unknown state and must be discarded.
 *
 * @param sink receives the archive; [close] closes it.
 * @param timestamp the time of last modification of every entry; [ZipTimestamp.Default] by default.
 * @param options the options of DEFLATE for deflated entries; [DeflateOptions.Default] by default.
 * @param thresholds the sizes and the number of entries from which ZIP64 records are written.
 * @since 1.0.0
 */
public class ZipWriter internal constructor(
    sink: RawSink,
    private val timestamp: ZipTimestamp,
    private val options: DeflateOptions,
    private val thresholds: Zip64Thresholds,
) : AutoCloseable {
    private val output = ZipOutput(sink)
    private val written = ArrayList<WrittenEntry>()
    private val tree = EntryTree()
    private var current: EntrySink? = null
    private var isClosed = false

    /**
     * Creates a writer.
     *
     * @param sink receives the archive; [close] closes it.
     * @param timestamp the time of last modification of every entry; [ZipTimestamp.Default] by default.
     * @param options the options of DEFLATE for deflated entries; [DeflateOptions.Default] by default.
     * @since 1.0.0
     */
    public constructor(
        sink: RawSink,
        timestamp: ZipTimestamp = ZipTimestamp.Default,
        options: DeflateOptions = DeflateOptions.Default,
    ) : this(sink = sink, timestamp = timestamp, options = options, thresholds = Zip64Thresholds.Standard)

    /**
     * Writes a directory entry; its name gets a trailing `/` if it has none.
     *
     * @param name the path of the directory, with `/` between its segments.
     * @throws com.davils.kompress.core.CompressionException with [CompressionFailure.UnsafeEntry] if [name] is unsafe
     *   or already written, or with [CompressionFailure.LimitExceeded] if it is longer than 65,535 bytes in UTF-8.
     * @throws IllegalStateException if the writer is closed or a streamed entry is still open.
     * @throws kotlinx.io.IOException if the sink fails.
     * @since 1.0.0
     */
    public fun directory(name: String) {
        checkWritable()
        val nameBytes = nameOf(name = "${name.removeSuffix("/")}/", isDirectory = true)
        val entry = WrittenEntry(
            name = nameBytes,
            isDirectory = true,
            method = ZipMethod.Stored.code,
            flags = FLAG_UTF8,
            crc32 = NO_VALUE,
            compressedSize = NO_VALUE,
            size = NO_VALUE,
            offset = output.position,
        )
        writeLocal(entry)
        written.add(entry)
    }

    /**
     * Writes a file entry with [content], whose sizes and CRC-32 go into the local header.
     *
     * @param name the path of the file, with `/` between its segments and no trailing `/`.
     * @param content the content.
     * @param method how to compress the content; [ZipMethod.Deflated] by default.
     * @throws com.davils.kompress.core.CompressionException with [CompressionFailure.UnsafeEntry] if [name] is unsafe,
     *   names a directory or is already written, or with [CompressionFailure.LimitExceeded] if it is longer than
     *   65,535 bytes in UTF-8.
     * @throws IllegalStateException if the writer is closed or a streamed entry is still open.
     * @throws kotlinx.io.IOException if the sink fails.
     * @since 1.0.0
     */
    public fun file(name: String, content: ByteString, method: ZipMethod = ZipMethod.Deflated) {
        checkWritable()
        val nameBytes = nameOf(name = name, isDirectory = false)
        val crc = Crc32()
        crc.update(content.toByteArray())
        val data = when (method) {
            ZipMethod.Stored -> content
            ZipMethod.Deflated -> Deflate(options = options).compress(content)
        }
        val entry = WrittenEntry(
            name = nameBytes,
            isDirectory = false,
            method = method.code,
            flags = FLAG_UTF8,
            crc32 = crc.value,
            compressedSize = data.size.toLong(),
            size = content.size.toLong(),
            offset = output.position,
        )
        writeLocal(entry)
        output.bytes(data)
        written.add(entry)
    }

    /**
     * Starts a deflated file entry whose content is written to the returned sink; closing the sink ends the entry
     * with a data descriptor. No other entry can be written until it is closed.
     *
     * @param name the path of the file, with `/` between its segments and no trailing `/`.
     * @return the sink of the content, which the caller closes.
     * @throws com.davils.kompress.core.CompressionException as [file] with content does.
     * @throws IllegalStateException if the writer is closed or a streamed entry is still open.
     * @throws kotlinx.io.IOException if the sink fails.
     * @since 1.0.0
     */
    public fun file(name: String): RawSink {
        checkWritable()
        val nameBytes = nameOf(name = name, isDirectory = false)
        val offset = output.position
        writeLocal(
            WrittenEntry(
                name = nameBytes,
                isDirectory = false,
                method = ZipMethod.Deflated.code,
                flags = FLAG_UTF8 or FLAG_DESCRIPTOR,
                crc32 = NO_VALUE,
                compressedSize = NO_VALUE,
                size = NO_VALUE,
                offset = offset,
            ),
        )
        val dataStart = output.position
        val sink = EntrySink(output = output, options = options) { finished ->
            finishStreamed(sink = finished, name = nameBytes, offset = offset, dataStart = dataStart)
        }
        current = sink
        return sink
    }

    /**
     * Writes the central directory, the ZIP64 records where needed and the end of central directory record, and
     * closes the sink. Closing a closed writer does nothing.
     *
     * @throws IllegalStateException if a streamed entry is still open.
     * @throws kotlinx.io.IOException if the sink fails.
     * @since 1.0.0
     */
    override fun close() {
        if (isClosed) return
        check(current == null) { "Close the open entry before the archive" }
        isClosed = true
        val directoryOffset = output.position
        written.forEach { entry -> writeCentral(entry) }
        writeEnd(directoryOffset = directoryOffset, directorySize = output.position - directoryOffset)
        output.close()
    }

    /**
     * Shows the number of entries written so far.
     *
     * @return the writer as text.
     * @since 1.0.0
     */
    override fun toString(): String = "ZipWriter(entries=${written.size}, isClosed=$isClosed)"

    private fun checkWritable() {
        check(!isClosed) { "The archive is closed" }
        check(current == null) { "Close the open entry first" }
    }

    private fun nameOf(name: String, isDirectory: Boolean): ByteArray {
        val path = EntryPath.parse(name = name, maximumLength = EntryPath.HARD_MAXIMUM_LENGTH)
        if (path.isDirectory != isDirectory) {
            refuse(CompressionFailure.UnsafeEntry, "a file name without a trailing /, found ${SafeText.quoted(name)}")
        }
        val bytes = name.encodeToByteArray()
        if (decodeUtf8OrNull(bytes) != name) {
            refuse(CompressionFailure.UnsafeEntry, "a name of whole characters, found ${SafeText.quoted(name)}")
        }
        if (bytes.size > MAXIMUM_FIELD_BYTES) {
            refuse(CompressionFailure.LimitExceeded, "a name of at most $MAXIMUM_FIELD_BYTES bytes in UTF-8")
        }
        tree.add(path)
        return bytes
    }

    private fun finishStreamed(sink: EntrySink, name: ByteArray, offset: Long, dataStart: Long) {
        val entry = WrittenEntry(
            name = name,
            isDirectory = false,
            method = ZipMethod.Deflated.code,
            flags = FLAG_UTF8 or FLAG_DESCRIPTOR,
            crc32 = sink.crc32,
            compressedSize = output.position - dataStart,
            size = sink.size,
            offset = offset,
        )
        val isWide = needsZip64(entry.size) || needsZip64(entry.compressedSize)
        output.u32(DESCRIPTOR_SIGNATURE)
        output.u32(entry.crc32)
        writeSize(value = entry.compressedSize, isWide = isWide)
        writeSize(value = entry.size, isWide = isWide)
        written.add(entry)
        current = null
    }

    private fun writeSize(value: Long, isWide: Boolean) {
        when (isWide) {
            true -> output.u64(value)
            false -> output.u32(value)
        }
    }

    private fun writeLocal(entry: WrittenEntry) {
        val hasZip64 = hasLocalZip64(entry)
        output.u32(LOCAL_SIGNATURE)
        output.u16(versionOf(entry = entry, hasZip64 = hasZip64))
        output.u16(entry.flags)
        output.u16(entry.method)
        output.u16(timestamp.dosTime)
        output.u16(timestamp.dosDate)
        output.u32(entry.crc32)
        output.u32(capped(value = entry.compressedSize, isZip64 = hasZip64))
        output.u32(capped(value = entry.size, isZip64 = hasZip64))
        output.u16(entry.name.size)
        output.u16(localExtraLength(hasZip64))
        output.bytes(entry.name)
        if (!hasZip64) return
        output.u16(ZIP64_EXTRA_ID)
        output.u16(LOCAL_ZIP64_BYTES)
        output.u64(entry.size)
        output.u64(entry.compressedSize)
    }

    private fun writeCentral(entry: WrittenEntry) {
        val wideValues = listOf(entry.size, entry.compressedSize, entry.offset).filter { value -> needsZip64(value) }
        val hasZip64 = wideValues.isNotEmpty() || hasLocalZip64(entry)
        output.u32(CENTRAL_SIGNATURE)
        output.u16(VERSION_MADE_BY)
        output.u16(versionOf(entry = entry, hasZip64 = hasZip64))
        output.u16(entry.flags)
        output.u16(entry.method)
        output.u16(timestamp.dosTime)
        output.u16(timestamp.dosDate)
        output.u32(entry.crc32)
        output.u32(capped(value = entry.compressedSize, isZip64 = needsZip64(entry.compressedSize)))
        output.u32(capped(value = entry.size, isZip64 = needsZip64(entry.size)))
        output.u16(entry.name.size)
        output.u16(centralExtraLength(wideValues.size))
        output.u16(0)
        output.u16(0)
        output.u16(0)
        output.u32(externalAttributesOf(entry))
        output.u32(capped(value = entry.offset, isZip64 = needsZip64(entry.offset)))
        output.bytes(entry.name)
        if (wideValues.isEmpty()) return
        output.u16(ZIP64_EXTRA_ID)
        output.u16(wideValues.size * ZIP64_WIDTH)
        wideValues.forEach { value -> output.u64(value) }
    }

    private fun writeEnd(directoryOffset: Long, directorySize: Long) {
        val count = written.size.toLong()
        val isCountWide = count >= thresholds.count
        val isSizeWide = needsZip64(directorySize)
        val isOffsetWide = needsZip64(directoryOffset)
        if (isCountWide || isSizeWide || isOffsetWide) {
            writeZip64End(count = count, directoryOffset = directoryOffset, directorySize = directorySize)
        }
        val recordedCount = capped(value = count, isZip64 = isCountWide, sentinel = SHORT_SENTINEL).toInt()
        output.u32(END_SIGNATURE)
        output.u16(0)
        output.u16(0)
        output.u16(recordedCount)
        output.u16(recordedCount)
        output.u32(capped(value = directorySize, isZip64 = isSizeWide))
        output.u32(capped(value = directoryOffset, isZip64 = isOffsetWide))
        output.u16(0)
    }

    private fun writeZip64End(count: Long, directoryOffset: Long, directorySize: Long) {
        val recordOffset = output.position
        output.u32(ZIP64_END_SIGNATURE)
        output.u64(ZIP64_END_FIXED_SIZE)
        output.u16(VERSION_MADE_BY)
        output.u16(VERSION_ZIP64)
        output.u32(0L)
        output.u32(0L)
        output.u64(count)
        output.u64(count)
        output.u64(directorySize)
        output.u64(directoryOffset)
        output.u32(ZIP64_LOCATOR_SIGNATURE)
        output.u32(0L)
        output.u64(recordOffset)
        output.u32(1L)
    }

    private fun hasLocalZip64(entry: WrittenEntry): Boolean = entry.flags and FLAG_DESCRIPTOR == 0 &&
        (needsZip64(entry.size) || needsZip64(entry.compressedSize))

    private fun needsZip64(value: Long): Boolean = value >= thresholds.size

    private fun versionOf(entry: WrittenEntry, hasZip64: Boolean): Int {
        if (hasZip64) return VERSION_ZIP64
        return when (entry.method == ZipMethod.Deflated.code) {
            true -> VERSION_DEFLATED
            false -> VERSION_STORED
        }
    }

    private fun localExtraLength(hasZip64: Boolean): Int = when (hasZip64) {
        true -> EXTRA_HEADER_BYTES + LOCAL_ZIP64_BYTES
        false -> 0
    }

    private fun centralExtraLength(wideCount: Int): Int = when (wideCount > 0) {
        true -> EXTRA_HEADER_BYTES + wideCount * ZIP64_WIDTH
        false -> 0
    }

    private fun capped(value: Long, isZip64: Boolean, sentinel: Long = INT_SENTINEL): Long = when (isZip64) {
        true -> sentinel
        false -> value
    }

    private fun externalAttributesOf(entry: WrittenEntry): Long = when (entry.isDirectory) {
        true -> (MODE_DIRECTORY_DEFAULT.toLong() shl MODE_SHIFT) or DOS_DIRECTORY.toLong()
        false -> MODE_FILE.toLong() shl MODE_SHIFT
    }
}
