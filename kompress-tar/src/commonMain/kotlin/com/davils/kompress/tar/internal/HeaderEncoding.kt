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

import kotlin.time.Instant

private const val MAXIMUM_OCTAL_SIZE: Long = (1L shl 33) - 1L
private const val PAX_FLAG: Char = 'x'
private const val PAX_NAME: String = "././@PaxHeader"
private const val PAX_MODE: Int = 0x1A4
private const val ASCII_LIMIT: Int = 0x80
private const val REPLACEMENT: Char = '_'
private const val DECIMAL_RADIX: Int = 10
private const val UNSPLIT: Int = -1
private const val PAX: Int = -2

internal fun headerBlocks(fields: EntryFields): ByteArray {
    val name = checkedBytes(fields.name)
    val linkName = checkedBytes(fields.linkName)
    val split = splitIndex(name)
    val isPaxName = split == PAX
    val isLinkFitting = isAscii(linkName) && linkName.size <= NAME_LENGTH
    val time = fields.modificationTime
    val isTimeFitting = time.nanosecondsOfSecond == 0 && time.epochSeconds in 0L..MAXIMUM_OCTAL_SIZE
    val records = listOfNotNull(
        record(key = PaxKeyword.Path.key, value = fields.name).takeIf { isPaxName },
        record(key = PaxKeyword.LinkPath.key, value = fields.linkName).takeUnless { isLinkFitting },
        record(key = PaxKeyword.Size.key, value = fields.size.toString()).takeIf { fields.size > MAXIMUM_OCTAL_SIZE },
        record(key = PaxKeyword.ModificationTime.key, value = paxTimeText(time)).takeUnless { isTimeFitting },
    )
    val start = maxOf(a = split + 1, b = 0)
    val ustar = ustarBlock(
        fields = fields,
        name = name.copyOfRange(fromIndex = start, toIndex = name.size).takeUnless { isPaxName }
            ?: fallbackName(fields.name),
        prefix = name.copyOfRange(fromIndex = 0, toIndex = maxOf(a = split, b = 0)),
        linkName = linkName.takeIf { isLinkFitting } ?: fallbackName(fields.linkName),
    )
    if (records.isEmpty()) return ustar
    val data = records.reduce { joined, next -> joined + next }
    val padding = ByteArray(paddingOf(data.size.toLong()).toInt())
    return paxHeader(data.size) + data + padding + ustar
}

internal fun splitIndex(name: ByteArray): Int {
    val isFitting = isAscii(name) && name.size <= NAME_LENGTH
    if (isFitting || !isAscii(name)) return UNSPLIT.takeIf { isFitting } ?: PAX
    val index = name.indices.firstOrNull { position ->
        name[position] == SLASH && name.size - position - 1 <= NAME_LENGTH
    } ?: PAX
    return index.takeIf { position -> position <= PREFIX_LENGTH && position < name.size - 1 } ?: PAX
}

private fun paxHeader(size: Int): ByteArray {
    val fields = EntryFields(
        flag = PAX_FLAG,
        name = PAX_NAME,
        mode = PAX_MODE,
        modificationTime = Instant.fromEpochSeconds(0L),
        size = size.toLong(),
    )
    val name = PAX_NAME.encodeToByteArray()
    return ustarBlock(fields = fields, name = name, prefix = ByteArray(0), linkName = ByteArray(0))
}

private fun ustarBlock(fields: EntryFields, name: ByteArray, prefix: ByteArray, linkName: ByteArray): ByteArray {
    val block = ByteArray(BLOCK_SIZE)
    name.copyInto(block, destinationOffset = NAME_OFFSET)
    writeNumber(block = block, offset = MODE_OFFSET, length = ID_LENGTH, value = fields.mode.toLong())
    writeNumber(block = block, offset = USER_ID_OFFSET, length = ID_LENGTH, value = 0L)
    writeNumber(block = block, offset = GROUP_ID_OFFSET, length = ID_LENGTH, value = 0L)
    writeNumber(block = block, offset = SIZE_OFFSET, length = SIZE_LENGTH, value = fields.size)
    writeNumber(block = block, offset = TIME_OFFSET, length = TIME_LENGTH, value = fields.modificationTime.epochSeconds)
    block[TYPE_OFFSET] = fields.flag.code.toByte()
    linkName.copyInto(block, destinationOffset = LINK_NAME_OFFSET)
    posixMagic.copyInto(block, destinationOffset = MAGIC_OFFSET)
    writeNumber(block = block, offset = DEVICE_MAJOR_OFFSET, length = ID_LENGTH, value = 0L)
    writeNumber(block = block, offset = DEVICE_MINOR_OFFSET, length = ID_LENGTH, value = 0L)
    prefix.copyInto(block, destinationOffset = PREFIX_OFFSET)
    writeChecksum(block)
    return block
}

private fun record(key: String, value: String): ByteArray {
    val body = " $key=$value\n".encodeToByteArray()
    var length = body.size + digitsOf(body.size)
    if (digitsOf(length) > digitsOf(body.size)) length++
    return length.toString().encodeToByteArray() + body
}

private fun digitsOf(value: Int): Int {
    var digits = 1
    var rest = value / DECIMAL_RADIX
    while (rest > 0) {
        digits++
        rest /= DECIMAL_RADIX
    }
    return digits
}

private fun checkedBytes(text: String): ByteArray {
    val bytes = text.encodeToByteArray()
    require(bytes.decodeToString() == text) { "A name holds an unpaired surrogate" }
    return bytes
}

private fun fallbackName(text: String): ByteArray {
    val ascii = text.map { character -> character.takeIf { candidate -> candidate.code < ASCII_LIMIT } ?: REPLACEMENT }
    val kept = ascii.take(NAME_LENGTH)
    return kept.joinToString("").encodeToByteArray()
}

private fun isAscii(bytes: ByteArray): Boolean = bytes.all { byte -> byte >= 0 }
