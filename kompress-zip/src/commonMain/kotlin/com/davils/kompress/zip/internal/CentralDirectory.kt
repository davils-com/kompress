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
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.EntryPath
import com.davils.kompress.zip.RandomAccessInput
import com.davils.kompress.zip.ZipEntryKind
import com.davils.kompress.zip.ZipLimits
import com.davils.kompress.zip.ZipMethod
import com.davils.kompress.zip.ZipTimestamp

private const val MADE_BY_AT: Int = 4
private const val FLAGS_AT: Int = 8
private const val METHOD_AT: Int = 10
private const val TIME_AT: Int = 12
private const val DATE_AT: Int = 14
private const val CRC_AT: Int = 16
private const val COMPRESSED_SIZE_AT: Int = 20
private const val SIZE_AT: Int = 24
private const val NAME_LENGTH_AT: Int = 28
private const val EXTRA_LENGTH_AT: Int = 30
private const val COMMENT_LENGTH_AT: Int = 32
private const val DISK_AT: Int = 34
private const val EXTERNAL_AT: Int = 38
private const val OFFSET_AT: Int = 42
private const val HOST_SHIFT: Int = 8
private const val MODE_SHIFT: Int = 16
private const val MODE_MASK: Long = 0xFFFFL
private const val UTF8_BYTES_PER_CHAR: Int = 3
private const val UNSUPPORTED_FLAGS: Int =
    FLAG_ENCRYPTED or FLAG_PATCHED or FLAG_STRONG_ENCRYPTION or FLAG_MASKED_HEADERS

internal suspend fun readCentralDirectory(
    input: RandomAccessInput,
    end: EndRecord,
    limits: ZipLimits,
): List<CentralRecord> {
    val reader = SequentialReader(input = input, start = end.directoryOffset, end = end.directoryEnd)
    val header = ByteArray(CENTRAL_HEADER_SIZE)
    val records = ArrayList<CentralRecord>(end.entryCount.toInt())
    val tree = EntryTree()
    var total = 0L
    repeat(end.entryCount.toInt()) {
        reader.read(header)
        val record = recordOf(header = header, reader = reader, end = end, limits = limits)
        tree.add(record.path)
        if (record.size > limits.maximumTotalBytes - total) {
            refuse(CompressionFailure.LimitExceeded, "entries of at most ${limits.maximumTotalBytes} bytes in total")
        }
        total += record.size
        records.add(record)
    }
    if (reader.position != end.directoryEnd) {
        refuse(CompressionFailure.Corrupt, "a central directory of exactly ${end.entryCount} entries")
    }
    return records
}

private suspend fun recordOf(
    header: ByteArray,
    reader: SequentialReader,
    end: EndRecord,
    limits: ZipLimits,
): CentralRecord {
    if (header.u32(0) != CENTRAL_SIGNATURE) refuse(CompressionFailure.Corrupt, "a central directory file header")
    checkLengths(header = header, limits = limits)
    val flags = header.u16(FLAGS_AT)
    if (flags and UNSUPPORTED_FLAGS != 0) refuse(CompressionFailure.Unsupported, "an entry without encryption")
    val method = methodOf(header.u16(METHOD_AT))
    val name = reader.bytes(header.u16(NAME_LENGTH_AT))
    val zip64 = zip64FieldOf(reader.bytes(header.u16(EXTRA_LENGTH_AT)))
    reader.bytes(header.u16(COMMENT_LENGTH_AT))
    val size = zip64.valueOr(recorded = header.u32(SIZE_AT), sentinel = INT_SENTINEL, width = ZIP64_WIDTH)
    val compressedSize = zip64.valueOr(
        recorded = header.u32(COMPRESSED_SIZE_AT),
        sentinel = INT_SENTINEL,
        width = ZIP64_WIDTH,
    )
    val offset = zip64.valueOr(recorded = header.u32(OFFSET_AT), sentinel = INT_SENTINEL, width = ZIP64_WIDTH)
    val disk = zip64.valueOr(recorded = header.u16(DISK_AT).toLong(), sentinel = SHORT_SENTINEL, width = INT_WIDTH)
    if (disk != 0L) refuse(CompressionFailure.Unsupported, "an archive on a single disk")
    val path = EntryPath.parse(name = nameOf(bytes = name, flags = flags), maximumLength = limits.maximumNameLength)
    val mode = modeOf(header)
    val kind = kindOf(path = path, mode = mode)
    val sizes = RecordedSizes(
        crc32 = header.u32(CRC_AT),
        compressedSize = compressedSize,
        size = size,
        hasWideSizes = header.u32(SIZE_AT) == INT_SENTINEL || header.u32(COMPRESSED_SIZE_AT) == INT_SENTINEL,
    )
    val record = CentralRecord(
        path = path,
        kind = kind,
        method = method,
        flags = flags,
        sizes = sizes,
        localOffset = offset,
        name = name,
        mode = mode?.and(MODE_PERMISSIONS),
        modified = ZipTimestamp.fromDos(date = header.u16(DATE_AT), time = header.u16(TIME_AT)),
    )
    checkRecord(record = record, end = end, limits = limits.entry)
    return record
}

private fun checkLengths(header: ByteArray, limits: ZipLimits) {
    val longestName = limits.maximumNameLength.toLong() * UTF8_BYTES_PER_CHAR
    if (header.u16(NAME_LENGTH_AT) > longestName) {
        refuse(CompressionFailure.LimitExceeded, "a name of at most ${limits.maximumNameLength} characters")
    }
    if (header.u16(EXTRA_LENGTH_AT) > limits.maximumExtraBytes) {
        refuse(CompressionFailure.LimitExceeded, "an extra field of at most ${limits.maximumExtraBytes} bytes")
    }
    if (header.u16(COMMENT_LENGTH_AT) > limits.maximumCommentBytes) {
        refuse(CompressionFailure.LimitExceeded, "an entry comment of at most ${limits.maximumCommentBytes} bytes")
    }
}

private fun methodOf(code: Int): ZipMethod = ZipMethod.entries.firstOrNull { method -> method.code == code }
    ?: refuse(CompressionFailure.Unsupported, "the method stored or deflated, found $code")

private fun nameOf(bytes: ByteArray, flags: Int): String {
    val isUtf8 = flags and FLAG_UTF8 != 0
    return when (isUtf8) {
        true -> decodeUtf8OrNull(bytes) ?: refuse(CompressionFailure.Corrupt, "a name in valid UTF-8")
        false -> decodeCp437(bytes)
    }
}

private fun modeOf(header: ByteArray): Int? {
    val host = header.u16(MADE_BY_AT) shr HOST_SHIFT
    val isUnix = host == HOST_UNIX || host == HOST_DARWIN
    return ((header.u32(EXTERNAL_AT) shr MODE_SHIFT) and MODE_MASK).toInt().takeIf { isUnix }
}

private fun kindOf(path: EntryPath, mode: Int?): ZipEntryKind {
    val type = (mode ?: 0) and MODE_TYPE_MASK
    val isLink = type == MODE_LINK
    val isConsistent = !(isLink && path.isDirectory) && !(type == MODE_DIRECTORY && !path.isDirectory)
    if (!isConsistent) refuse(CompressionFailure.Corrupt, "a name that agrees with the kind of its entry")
    if (path.isDirectory) return ZipEntryKind.Directory
    return when (isLink) {
        true -> ZipEntryKind.Link
        false -> ZipEntryKind.File
    }
}

private fun checkRecord(record: CentralRecord, end: EndRecord, limits: DecompressionLimits) {
    val isConsistent =
        (record.method != ZipMethod.Stored || record.compressedSize == record.size) &&
            (record.kind != ZipEntryKind.Directory || record.size == 0L)
    if (!isConsistent) refuse(CompressionFailure.Corrupt, "sizes that agree with the method and kind of the entry")
    val isInside =
        record.localOffset <= end.directoryOffset - LOCAL_HEADER_SIZE &&
            record.compressedSize <= end.directoryOffset
    if (!isInside) refuse(CompressionFailure.Corrupt, "entry data before the central directory")
    if (record.size > limits.maximumOutputBytes) {
        refuse(CompressionFailure.LimitExceeded, "an entry of at most ${limits.maximumOutputBytes} bytes")
    }
    val isRatioExceeded =
        record.size > DecompressionLimits.RATIO_GRACE_BYTES &&
            (record.size - 1) / limits.maximumRatio >= record.compressedSize
    if (isRatioExceeded) refuse(CompressionFailure.LimitExceeded, "an entry within the ratio ${limits.maximumRatio}")
}
