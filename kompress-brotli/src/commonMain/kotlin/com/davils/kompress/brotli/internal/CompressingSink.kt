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

package com.davils.kompress.brotli.internal

import com.davils.kompress.brotli.BrotliOptions
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.readTo

private const val CHUNK_BYTES: Int = 8 * 1_024
private const val WINDOW_GAP: Int = 16
private const val DEFAULT_WINDOW_BITS: Int = 16
private const val LONG_WINDOW_BASE: Int = 17
private const val SHORT_WINDOW_BASE: Int = 8
private const val WINDOW_FIELD_BITS: Int = 3
private const val NIBBLE_BITS: Int = 4
private const val MINIMUM_NIBBLES: Int = 4
private const val NIBBLES_FIELD_BITS: Int = 2
private const val METADATA_NIBBLES: Int = 3
private const val METADATA_TAIL_BITS: Int = 3
private const val BYTE_BITS: Int = 8
private const val BIT_MASK: Long = 7L

internal class CompressingSink(private val sink: RawSink, options: BrotliOptions) : RawSink {
    private val profile = QualityProfile.of(options.quality)
    private val windowSize = (1 shl options.windowBits) - WINDOW_GAP
    private val blockSize = 1 shl profile.blockBits
    private val finder = MatchFinder(profile = profile, windowSize = windowSize, blockSize = blockSize)
    private val optimal by lazy {
        OptimalParser(finder = finder, passes = profile.optimalPasses, niceLength = profile.niceLength)
    }
    private val bits = BitBuffer()
    private val ring = DistanceRing()
    private val commands = Commands()
    private val staging = Buffer()
    private val chunk = ByteArray(CHUNK_BYTES)
    private var isClosed = false

    init {
        writeWindowBits(options.windowBits)
    }

    override fun write(source: Buffer, byteCount: Long) {
        check(!isClosed) { "The sink is closed" }
        require(byteCount in 0L..source.size) { "The byte count lies within the source" }
        var left = byteCount
        while (left > 0L) {
            if (finder.pending == blockSize) emitBlock(isLast = false)
            val count = minOf(a = left, b = minOf(a = blockSize - finder.pending, b = CHUNK_BYTES).toLong()).toInt()
            source.readTo(chunk, startIndex = 0, endIndex = count)
            finder.append(source = chunk, offset = 0, length = count)
            left -= count
        }
    }

    override fun flush() {
        check(!isClosed) { "The sink is closed" }
        if (finder.pending > 0) emitBlock(isLast = false)
        if (bits.bitLength and BIT_MASK != 0L) {
            bits.write(value = 0, count = 1)
            bits.write(value = METADATA_NIBBLES, count = NIBBLES_FIELD_BITS)
            bits.write(value = 0, count = METADATA_TAIL_BITS)
            bits.alignToByte()
        }
        drain()
        sink.flush()
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        when (finder.pending > 0) {
            true -> emitBlock(isLast = true)
            false -> writeEmptyLast()
        }
        drain()
        sink.close()
    }

    private fun emitBlock(isLast: Boolean) {
        val length = finder.pending
        val mark = bits.bitLength
        commands.clear()
        when (profile.optimalPasses > 0) {
            true -> optimal.parse(commands = commands, ring = ring)
            false -> finder.parse(commands = commands, ring = ring.copy())
        }
        val next = ring.copy()
        writeHeader(length = length, isLast = isLast, isUncompressed = false)
        MetaBlockWriter(
            finder = finder,
            commands = commands,
            windowSize = windowSize,
            maximumTrees = profile.maximumTrees,
        ).write(bits = bits, ring = next)
        if (isLast) bits.alignToByte()
        val isStored = bits.bitLength - mark > uncompressedBits(mark = mark, length = length, isLast = isLast)
        if (isStored) {
            bits.reset(mark)
            writeUncompressed(length)
            if (isLast) writeEmptyLast()
        }
        if (!isStored) ring.restore(next)
        finder.commit()
        drain()
    }

    private fun uncompressedBits(mark: Long, length: Int, isLast: Boolean): Long {
        val header = 1 + NIBBLES_FIELD_BITS + NIBBLE_BITS * nibblesOf(length) + 1
        val aligned = alignUp(mark + header) + length.toLong() * BYTE_BITS
        val ended = when (isLast) {
            true -> alignUp(aligned + 2)
            false -> aligned
        }
        return ended - mark
    }

    private fun alignUp(position: Long): Long = position + BIT_MASK and BIT_MASK.inv()

    private fun writeUncompressed(length: Int) {
        writeHeader(length = length, isLast = false, isUncompressed = true)
        bits.alignToByte()
        bits.writeBytes(source = finder.data, offset = finder.blockStart, length = length)
    }

    private fun writeHeader(length: Int, isLast: Boolean, isUncompressed: Boolean) {
        val nibbles = nibblesOf(length)
        bits.write(value = isLast.compareTo(false), count = 1)
        if (isLast) bits.write(value = 0, count = 1)
        bits.write(value = nibbles - MINIMUM_NIBBLES, count = NIBBLES_FIELD_BITS)
        bits.write(value = length - 1, count = nibbles * NIBBLE_BITS)
        if (!isLast) bits.write(value = isUncompressed.compareTo(false), count = 1)
    }

    private fun nibblesOf(length: Int): Int {
        val needed = (bitWidth(length - 1) + NIBBLE_BITS - 1) / NIBBLE_BITS
        return maxOf(a = needed, b = MINIMUM_NIBBLES)
    }

    private fun writeEmptyLast() {
        bits.write(value = 1, count = 1)
        bits.write(value = 1, count = 1)
        bits.alignToByte()
    }

    private fun writeWindowBits(windowBits: Int) {
        if (windowBits == DEFAULT_WINDOW_BITS) {
            bits.write(value = 0, count = 1)
            return
        }
        bits.write(value = 1, count = 1)
        if (windowBits > LONG_WINDOW_BASE) {
            bits.write(value = windowBits - LONG_WINDOW_BASE, count = WINDOW_FIELD_BITS)
            return
        }
        bits.write(value = 0, count = WINDOW_FIELD_BITS)
        val short = (windowBits - SHORT_WINDOW_BASE).takeIf { windowBits < LONG_WINDOW_BASE } ?: 0
        bits.write(value = short, count = WINDOW_FIELD_BITS)
    }

    private fun drain() {
        bits.drainTo(staging)
        if (staging.size > 0L) sink.write(staging, staging.size)
    }
}
