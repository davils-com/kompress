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

package com.davils.kompress.tar.fixture

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.tar.TarEntry
import com.davils.kompress.tar.TarLimits
import com.davils.kompress.tar.TarReader
import com.davils.kompress.tar.TarWriter
import com.davils.kompress.tar.internal.BLOCK_SIZE
import com.davils.kompress.tar.internal.CHECKSUM_LENGTH
import com.davils.kompress.tar.internal.CHECKSUM_OFFSET
import io.kotest.assertions.throwables.shouldThrow
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlin.io.encoding.Base64

private const val BLOCK_SEPARATOR: Char = '.'
private const val SEGMENT_SEPARATOR: String = "!"
private const val ZERO_RUN: String = "@"
private const val MINIMUM_ZERO_RUN: Int = 24
private const val DEFAULT_CHUNK: Int = 7
private const val OCTAL_RADIX: Int = 8
private const val CHECKSUM_DIGITS: Int = 6
private const val BYTE_MASK: Int = 0xFF
private const val SPACE: Int = 0x20
private const val READ_CHUNK: Int = 3
private const val ZERO: Byte = 0

internal fun archive(text: String): ByteArray {
    val parts = text.split(BLOCK_SEPARATOR)
    val bytes = ByteArray(parts.size * BLOCK_SIZE)
    parts.forEachIndexed { index, part -> blockOf(part).copyInto(bytes, destinationOffset = index * BLOCK_SIZE) }
    return bytes
}

internal fun blocksOf(bytes: ByteArray): String {
    val blocks = (bytes.indices step BLOCK_SIZE).map { start ->
        var end = start + BLOCK_SIZE
        while (end > start && bytes[end - 1] == ZERO) end--
        segmentsOf(bytes.copyOfRange(fromIndex = start, toIndex = end))
    }
    return blocks.joinToString(BLOCK_SEPARATOR.toString())
}

private fun blockOf(text: String): ByteArray {
    val segments = text.split(SEGMENT_SEPARATOR).filter { segment -> segment.isNotEmpty() }
    val decoded = segments.map { segment ->
        val zeros = segment.removePrefix(ZERO_RUN).toIntOrNull()
        zeros?.takeIf { segment.startsWith(ZERO_RUN) }?.let(::ByteArray) ?: Base64.decode(segment)
    }
    return decoded.fold(ByteArray(0)) { joined, next -> joined + next }
}

private fun segmentsOf(block: ByteArray): String {
    val segments = mutableListOf<String>()
    var start = 0
    var index = 0
    while (index < block.size) {
        var end = index
        while (end < block.size && block[end] == ZERO) end++
        val isRun = end - index >= MINIMUM_ZERO_RUN
        if (isRun) {
            segments += Base64.encode(block.copyOfRange(fromIndex = start, toIndex = index))
            segments += ZERO_RUN + (end - index)
            start = end
        }
        index = maxOf(a = end, b = index + 1)
    }
    segments += Base64.encode(block.copyOfRange(fromIndex = start, toIndex = block.size))
    return segments.filter { segment -> segment.isNotEmpty() }.joinToString(SEGMENT_SEPARATOR)
}

internal fun inputOf(bytes: ByteArray, chunk: Int = DEFAULT_CHUNK): ByteInput {
    var position = 0
    return ByteInput { into, offset, length ->
        val wanted = minOf(a = length, b = chunk)
        val count = minOf(a = wanted, b = bytes.size - position)
        val end = position + count
        bytes.copyInto(destination = into, destinationOffset = offset, startIndex = position, endIndex = end)
        position += count
        count.takeIf { read -> read > 0 } ?: -1
    }
}

internal suspend fun ByteInput.readAll(): ByteArray {
    val buffer = Buffer()
    val chunk = ByteArray(READ_CHUNK)
    var read = read(into = chunk, offset = 0, length = chunk.size)
    while (read > 0) {
        buffer.write(chunk, startIndex = 0, endIndex = read)
        read = read(into = chunk, offset = 0, length = chunk.size)
    }
    return buffer.readByteArray()
}

internal suspend fun entries(
    bytes: ByteArray,
    limits: TarLimits = TarLimits.Default,
    chunk: Int = DEFAULT_CHUNK,
): List<Pair<TarEntry, String>> {
    val reader = TarReader(input = inputOf(bytes = bytes, chunk = chunk), limits = limits)
    val read = mutableListOf<Pair<TarEntry, String>>()
    var entry = reader.next()
    while (entry != null) {
        val content = reader.content()
        read += entry to content.readAll().decodeToString()
        entry = reader.next()
    }
    return read
}

internal suspend fun single(bytes: ByteArray): TarEntry {
    val read = entries(bytes)
    return read.single().first
}

internal fun ByteArray.blockRange(blocks: IntRange): ByteArray =
    copyOfRange(fromIndex = blocks.first * BLOCK_SIZE, toIndex = (blocks.last + 1) * BLOCK_SIZE)

internal suspend fun refusal(bytes: ByteArray, limits: TarLimits = TarLimits.Default): CompressionFailure =
    shouldThrow<CompressionException> { entries(bytes = bytes, limits = limits) }.failure

internal suspend fun written(block: suspend TarWriter.() -> Unit): ByteArray {
    val buffer = Buffer()
    val writer = TarWriter { from, offset, length ->
        buffer
            .write(from, startIndex = offset, endIndex = offset + length)
    }
    writer.block()
    writer.finish()
    return buffer.readByteArray()
}

internal fun ByteArray.patched(offset: Int, bytes: ByteArray): ByteArray {
    val copy = copyOf()
    bytes.copyInto(copy, destinationOffset = offset)
    return copy
}

internal fun ByteArray.patched(offset: Int, text: String): ByteArray =
    patched(offset = offset, bytes = ByteArray(text.length) { index -> text[index].code.toByte() })

internal fun ByteArray.resummed(block: Int, signed: Boolean = false): ByteArray {
    val start = block * BLOCK_SIZE
    var sum = CHECKSUM_LENGTH * SPACE
    for (index in start until start + BLOCK_SIZE) {
        val isChecksum = index - start in CHECKSUM_OFFSET until CHECKSUM_OFFSET + CHECKSUM_LENGTH
        val value = this[index].toInt()
        if (!isChecksum && signed) sum += value
        if (!isChecksum && !signed) sum += value and BYTE_MASK
    }
    val digits = sum.toString(OCTAL_RADIX).padStart(CHECKSUM_DIGITS, '0')
    return patched(offset = start + CHECKSUM_OFFSET, text = "$digits\u0000 ")
}

internal fun ByteArray.withHeader(block: Int, offset: Int, text: String): ByteArray =
    patched(offset = block * BLOCK_SIZE + offset, text = text).resummed(block)

internal fun field(text: String, length: Int): String = text.padEnd(length, '\u0000')
