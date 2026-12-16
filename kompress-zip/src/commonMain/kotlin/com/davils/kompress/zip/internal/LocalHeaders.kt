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

private const val FLAGS_AT: Int = 6
private const val METHOD_AT: Int = 8
private const val CRC_AT: Int = 14
private const val COMPRESSED_SIZE_AT: Int = 18
private const val SIZE_AT: Int = 22
private const val NAME_LENGTH_AT: Int = 26
private const val EXTRA_LENGTH_AT: Int = 28
private const val DESCRIPTOR_CRC_BYTES: Int = 4
private const val NARROW_SIZE_BYTES: Int = 4
private const val AGREEING_HEADER: String = "a local header that agrees with the central directory"

internal suspend fun locateData(
    input: RandomAccessInput,
    records: List<CentralRecord>,
    end: EndRecord,
    limits: ZipLimits,
): LongArray {
    val dataOffsets = LongArray(records.size)
    val starts = LongArray(records.size)
    val ends = LongArray(records.size)
    records.forEachIndexed { index, record ->
        val dataOffset = dataOffsetOf(input = input, record = record, end = end, limits = limits)
        dataOffsets[index] = dataOffset
        starts[index] = record.localOffset
        val dataEnd = dataOffset + record.compressedSize
        ends[index] = dataEnd + descriptorLength(input = input, record = record, dataEnd = dataEnd, end = end)
    }
    checkNoOverlap(starts = starts, ends = ends)
    return dataOffsets
}

private suspend fun dataOffsetOf(
    input: RandomAccessInput,
    record: CentralRecord,
    end: EndRecord,
    limits: ZipLimits,
): Long {
    val header = input.bytesAt(at = record.localOffset, length = LOCAL_HEADER_SIZE)
    val nameLength = header.u16(NAME_LENGTH_AT)
    val extraLength = header.u16(EXTRA_LENGTH_AT)
    val isMatching =
        header.u32(0) == LOCAL_SIGNATURE &&
            header.u16(FLAGS_AT) == record.flags &&
            header.u16(METHOD_AT) == record.method.code &&
            nameLength == record.name.size
    if (!isMatching) refuse(CompressionFailure.Corrupt, AGREEING_HEADER)
    if (extraLength > limits.maximumExtraBytes) {
        refuse(CompressionFailure.LimitExceeded, "an extra field of at most ${limits.maximumExtraBytes} bytes")
    }
    val variableStart = record.localOffset + LOCAL_HEADER_SIZE
    val dataOffset = variableStart + nameLength + extraLength
    val isInside = dataOffset <= end.directoryOffset && record.compressedSize <= end.directoryOffset - dataOffset
    if (!isInside) refuse(CompressionFailure.Corrupt, "entry data before the central directory")
    val variable = input.bytesAt(at = variableStart, length = nameLength + extraLength)
    val isSameName = record.name.indices.all { index -> variable[index] == record.name[index] }
    if (!isSameName) refuse(CompressionFailure.Corrupt, AGREEING_HEADER)
    val zip64 = zip64FieldOf(variable.copyOfRange(fromIndex = nameLength, toIndex = nameLength + extraLength))
    checkLocalValues(header = header, zip64 = zip64, record = record)
    return dataOffset
}

private fun checkLocalValues(header: ByteArray, zip64: Zip64Field, record: CentralRecord) {
    val size = zip64.valueOr(recorded = header.u32(SIZE_AT), sentinel = INT_SENTINEL, width = ZIP64_WIDTH)
    val compressedSize = zip64.valueOr(
        recorded = header.u32(COMPRESSED_SIZE_AT),
        sentinel = INT_SENTINEL,
        width = ZIP64_WIDTH,
    )
    val isDeferred = record.flags and FLAG_DESCRIPTOR != 0
    val isAgreeing =
        agrees(local = header.u32(CRC_AT), central = record.crc32, isDeferred = isDeferred) &&
            agrees(local = size, central = record.size, isDeferred = isDeferred) &&
            agrees(local = compressedSize, central = record.compressedSize, isDeferred = isDeferred)
    if (!isAgreeing) {
        refuse(CompressionFailure.Corrupt, "a local header with the sizes and CRC-32 of the central directory")
    }
    record.hasLocalZip64 = zip64.isPresent
}

private fun agrees(local: Long, central: Long, isDeferred: Boolean): Boolean =
    local == central || (isDeferred && local == 0L)

private suspend fun descriptorLength(
    input: RandomAccessInput,
    record: CentralRecord,
    dataEnd: Long,
    end: EndRecord,
): Long {
    if (record.flags and FLAG_DESCRIPTOR == 0) return 0L
    return signedOrUnsignedLength(input = input, record = record, dataEnd = dataEnd, end = end).toLong()
}

private suspend fun signedOrUnsignedLength(
    input: RandomAccessInput,
    record: CentralRecord,
    dataEnd: Long,
    end: EndRecord,
): Int {
    val sizeBytes = when (record.hasWideSizes || record.hasLocalZip64) {
        true -> ZIP64_WIDTH
        false -> NARROW_SIZE_BYTES
    }
    val bodyLength = DESCRIPTOR_CRC_BYTES + 2 * sizeBytes
    val signedLength = INT_WIDTH + bodyLength
    val available = minOf(a = end.directoryOffset - dataEnd, b = signedLength.toLong()).toInt()
    val bytes = input.bytesAt(at = dataEnd, length = available)
    val isSigned =
        available >= signedLength &&
            bytes.u32(0) == DESCRIPTOR_SIGNATURE &&
            describes(bytes = bytes, start = INT_WIDTH, sizeBytes = sizeBytes, record = record)
    val isUnsigned =
        available >= bodyLength &&
            describes(bytes = bytes, start = 0, sizeBytes = sizeBytes, record = record)
    if (!isSigned && !isUnsigned) {
        refuse(CompressionFailure.Corrupt, "a data descriptor with the sizes and CRC-32 of the central directory")
    }
    return when (isSigned) {
        true -> signedLength
        false -> bodyLength
    }
}

private fun describes(bytes: ByteArray, start: Int, sizeBytes: Int, record: CentralRecord): Boolean {
    val compressedAt = start + DESCRIPTOR_CRC_BYTES
    val sizeAt = compressedAt + sizeBytes
    return bytes.u32(start) == record.crc32 &&
        sizeAt(bytes = bytes, at = compressedAt, width = sizeBytes) == record.compressedSize &&
        sizeAt(bytes = bytes, at = sizeAt, width = sizeBytes) == record.size
}

private fun sizeAt(bytes: ByteArray, at: Int, width: Int): Long = when (width == ZIP64_WIDTH) {
    true -> bytes.u64(at)
    false -> bytes.u32(at)
}

private fun checkNoOverlap(starts: LongArray, ends: LongArray) {
    val order = starts.indices.sortedBy { index -> starts[index] }
    for (position in 1 until order.size) {
        if (starts[order[position]] < ends[order[position - 1]]) {
            refuse(CompressionFailure.Corrupt, "entries whose data do not overlap")
        }
    }
}
