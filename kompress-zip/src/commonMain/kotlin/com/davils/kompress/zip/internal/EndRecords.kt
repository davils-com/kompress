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
import com.davils.kompress.zip.RandomAccessInput
import com.davils.kompress.zip.ZipLimits
import kotlinx.io.bytestring.ByteString

private const val DISK_AT: Int = 4
private const val DIRECTORY_DISK_AT: Int = 6
private const val DISK_ENTRIES_AT: Int = 8
private const val ENTRIES_AT: Int = 10
private const val DIRECTORY_SIZE_AT: Int = 12
private const val DIRECTORY_OFFSET_AT: Int = 16
private const val COMMENT_LENGTH_AT: Int = 20
private const val LOCATOR_DISK_AT: Int = 4
private const val LOCATOR_OFFSET_AT: Int = 8
private const val LOCATOR_DISKS_AT: Int = 16
private const val RECORD_SIZE_AT: Int = 4
private const val RECORD_DISK_AT: Int = 16
private const val RECORD_DIRECTORY_DISK_AT: Int = 20
private const val RECORD_DISK_ENTRIES_AT: Int = 24
private const val RECORD_ENTRIES_AT: Int = 32
private const val RECORD_DIRECTORY_SIZE_AT: Int = 40
private const val RECORD_DIRECTORY_OFFSET_AT: Int = 48
private const val SINGLE_DISK: String = "an archive on a single disk"
private val sentinels: LongArray =
    longArrayOf(SHORT_SENTINEL, SHORT_SENTINEL, SHORT_SENTINEL, SHORT_SENTINEL, INT_SENTINEL, INT_SENTINEL)

internal suspend fun readEndRecord(input: RandomAccessInput, limits: ZipLimits): EndRecord {
    val size = input.size
    if (size < END_SIZE) refuse(CompressionFailure.Corrupt, "an end of central directory record")
    val window = minOf(a = size, b = (MAXIMUM_FIELD_BYTES + END_SIZE).toLong()).toInt()
    val tail = input.bytesAt(at = size - window, length = window)
    val found = endIndexIn(tail)
    val position = size - window + found
    val commentLength = tail.u16(found + COMMENT_LENGTH_AT)
    if (commentLength > limits.maximumCommentBytes) {
        refuse(CompressionFailure.LimitExceeded, "an archive comment of at most ${limits.maximumCommentBytes} bytes")
    }
    val record = tail.copyOfRange(fromIndex = found, toIndex = found + END_SIZE)
    val directory = directoryOf(input = input, record = record, position = position)
    checkDirectory(directory = directory, limits = limits)
    val commentStart = found + END_SIZE
    return EndRecord(
        entryCount = directory.entries,
        directoryOffset = directory.offset,
        directoryEnd = directory.end,
        comment = ByteString(tail, startIndex = commentStart, endIndex = commentStart + commentLength),
    )
}

private fun endIndexIn(tail: ByteArray): Int {
    var found = -1
    var count = 0
    var index = tail.size - END_SIZE
    while (index >= 0) {
        val isRecord =
            tail.u32(index) == END_SIGNATURE &&
                index + END_SIZE + tail.u16(index + COMMENT_LENGTH_AT) == tail.size
        if (isRecord && found < 0) found = index
        if (isRecord) count++
        index--
    }
    if (count != 1) refuse(CompressionFailure.Corrupt, "one end of central directory record, found $count")
    return found
}

private suspend fun directoryOf(input: RandomAccessInput, record: ByteArray, position: Long): DirectoryBounds {
    val locator = locatorBefore(input = input, position = position)
    if (locator == null) return plainDirectory(record = record, position = position)
    return zip64Directory(
        input = input,
        record = record,
        locator = locator,
        locatorPosition = position - ZIP64_LOCATOR_SIZE,
    )
}

private fun plainDirectory(record: ByteArray, position: Long): DirectoryBounds {
    val isSingleDisk =
        record.u16(DISK_AT) == 0 &&
            record.u16(DIRECTORY_DISK_AT) == 0 &&
            record.u16(DISK_ENTRIES_AT) == record.u16(ENTRIES_AT)
    if (!isSingleDisk) refuse(CompressionFailure.Unsupported, SINGLE_DISK)
    return DirectoryBounds(
        entries = record.u16(ENTRIES_AT).toLong(),
        size = record.u32(DIRECTORY_SIZE_AT),
        offset = record.u32(DIRECTORY_OFFSET_AT),
        end = position,
    )
}

private suspend fun locatorBefore(input: RandomAccessInput, position: Long): ByteArray? {
    if (position < ZIP64_LOCATOR_SIZE) return null
    val locator = input.bytesAt(at = position - ZIP64_LOCATOR_SIZE, length = ZIP64_LOCATOR_SIZE)
    return locator.takeIf { bytes -> bytes.u32(0) == ZIP64_LOCATOR_SIGNATURE }
}

private suspend fun zip64Directory(
    input: RandomAccessInput,
    record: ByteArray,
    locator: ByteArray,
    locatorPosition: Long,
): DirectoryBounds {
    val isSingleDisk = locator.u32(LOCATOR_DISK_AT) == 0L && locator.u32(LOCATOR_DISKS_AT) <= 1L
    if (!isSingleDisk) refuse(CompressionFailure.Unsupported, SINGLE_DISK)
    val offset = locator.u64(LOCATOR_OFFSET_AT)
    val isInside = offset >= 0 && offset <= locatorPosition - ZIP64_END_SIZE
    if (!isInside) refuse(CompressionFailure.Corrupt, "a ZIP64 end of central directory record inside the archive")
    val zip64 = input.bytesAt(at = offset, length = ZIP64_END_SIZE)
    val recordSize = zip64.u64(RECORD_SIZE_AT)
    val isRecord =
        zip64.u32(0) == ZIP64_END_SIGNATURE &&
            recordSize >= ZIP64_END_FIXED_SIZE &&
            recordSize == locatorPosition - offset - ZIP64_END_LEADING_SIZE
    if (!isRecord) refuse(CompressionFailure.Corrupt, "a ZIP64 end of central directory record before its locator")
    val directory = DirectoryBounds(
        entries = zip64.u64(RECORD_ENTRIES_AT),
        size = zip64.u64(RECORD_DIRECTORY_SIZE_AT),
        offset = zip64.u64(RECORD_DIRECTORY_OFFSET_AT),
        end = offset,
    )
    val isZip64SingleDisk =
        zip64.u32(RECORD_DISK_AT) == 0L &&
            zip64.u32(RECORD_DIRECTORY_DISK_AT) == 0L &&
            zip64.u64(RECORD_DISK_ENTRIES_AT) == directory.entries
    if (!isZip64SingleDisk) refuse(CompressionFailure.Unsupported, SINGLE_DISK)
    checkAgrees(record = record, directory = directory)
    return directory
}

private fun checkAgrees(record: ByteArray, directory: DirectoryBounds) {
    val recorded = longArrayOf(
        record.u16(DISK_AT).toLong(),
        record.u16(DIRECTORY_DISK_AT).toLong(),
        record.u16(DISK_ENTRIES_AT).toLong(),
        record.u16(ENTRIES_AT).toLong(),
        record.u32(DIRECTORY_SIZE_AT),
        record.u32(DIRECTORY_OFFSET_AT),
    )
    val actual = longArrayOf(0L, 0L, directory.entries, directory.entries, directory.size, directory.offset)
    val isAgreeing = recorded.indices.all { index ->
        recorded[index] == sentinels[index] || recorded[index] == actual[index]
    }
    if (!isAgreeing) refuse(CompressionFailure.Corrupt, "an end of central directory record that agrees with ZIP64")
}

private fun checkDirectory(directory: DirectoryBounds, limits: ZipLimits) {
    val isInside =
        directory.entries >= 0 &&
            directory.size >= 0 &&
            directory.offset >= 0 &&
            directory.size <= directory.end &&
            directory.offset == directory.end - directory.size
    if (!isInside) refuse(CompressionFailure.Corrupt, "a central directory that ends where its end record starts")
    if (directory.entries > limits.maximumEntries) {
        refuse(CompressionFailure.LimitExceeded, "at most ${limits.maximumEntries} entries, found ${directory.entries}")
    }
    if (directory.entries * CENTRAL_HEADER_SIZE > directory.size) {
        refuse(CompressionFailure.Corrupt, "a central directory large enough for ${directory.entries} entries")
    }
}
