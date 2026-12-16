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

package com.davils.kompress.brotli.internal

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.codec.BitReader
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.buffered

private const val READ_BUDGET: Long = 64L * 1_024L
private const val INPUT_BUDGET: Long = 1_024L * 1_024L
private const val SKIP_CHUNK: Int = 8 * 1_024
private const val DEFAULT_WINDOW_BITS: Int = 16
private const val LONG_WINDOW_BASE: Int = 17
private const val SHORT_WINDOW_BASE: Int = 8
private const val WINDOW_FIELD_BITS: Int = 3
private const val LARGE_WINDOW_MARKER: Int = 1
private const val WINDOW_GAP: Int = 16
private const val NIBBLES_FIELD_BITS: Int = 2
private const val METADATA_NIBBLES: Int = 3
private const val MINIMUM_NIBBLES: Int = 4
private const val NIBBLE_BITS: Int = 4
private const val SKIP_BYTES_BITS: Int = 2
private const val BYTE_BITS: Int = 8
private const val PLACEHOLDER_WINDOW_BITS: Int = 10

internal class DecompressingSource(source: RawSource, private val limits: DecompressionLimits) : RawSource {
    private val input = source.buffered()
    private val reader = BitReader(input)
    private val ring = DistanceRing()
    private val skipped = ByteArray(SKIP_CHUNK)
    private var window: OutputWindow = OutputWindow(windowBits = PLACEHOLDER_WINDOW_BITS, limits = limits)
    private var phase: Phase = Phase.StreamHeader
    private var isLast: Boolean = false
    private var pending: Int = 0
    private var metadataBytes: Long = 0L
    private var emptyWords: Long = 0L
    private var failure: CompressionException? = null
    private var isClosed: Boolean = false

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!isClosed) { "The source is closed" }
        require(byteCount >= 0L) { "The byte count is not negative" }
        failure?.let { earlier -> throw earlier }
        try {
            return decodeInto(sink = sink, byteCount = byteCount)
        } catch (refused: CompressionException) {
            failure = refused
            throw refused
        }
    }

    override fun close() {
        isClosed = true
        input.close()
    }

    private fun decodeInto(sink: Buffer, byteCount: Long): Long {
        val budget = minOf(a = byteCount, b = READ_BUDGET).toInt()
        val inputLimit = reader.bytesRead + INPUT_BUDGET
        var done = 0
        var written = 0L
        while (done < budget && isOpen(written = written, inputLimit = inputLimit)) {
            val step = minOf(a = budget - done, b = stepLimit())
            done += step(step)
            written += checkAndDrain(sink)
        }
        if (written == 0L && phase == Phase.Ended && byteCount > 0L) return -1L
        return written
    }

    private fun isOpen(written: Long, inputLimit: Long): Boolean {
        val isPausing = written > 0L && phase == Phase.MetaBlockHeader
        return phase != Phase.Ended && reader.bytesRead < inputLimit && !isPausing
    }

    private fun stepLimit(): Int = window.stepLimit

    private fun checkAndDrain(sink: Buffer): Int {
        window.checkLimits(work = window.total + emptyWords, consumed = reader.bytesRead)
        return window.drainTo(sink)
    }

    private fun step(budget: Int): Int = when (val current = phase) {
        Phase.StreamHeader -> readStreamHeader()
        Phase.MetaBlockHeader -> readMetaBlockHeader()
        Phase.Metadata -> skipMetadata()
        Phase.Uncompressed -> copyUncompressed(budget)
        is Phase.Compressed -> runCompressed(block = current.block, budget = budget)
        Phase.Ended -> 0
    }

    private fun readStreamHeader(): Int {
        val bits = readWindowBits()
        val size = (1 shl bits) - WINDOW_GAP
        refuseIf(
            condition = size > limits.maximumWindowBytes,
            failure = CompressionFailure.LimitExceeded,
            detail = "a window of at most ${limits.maximumWindowBytes} bytes",
        )
        window = OutputWindow(windowBits = bits, limits = limits)
        phase = Phase.MetaBlockHeader
        return 0
    }

    private fun readWindowBits(): Int {
        if (!reader.readBit()) return DEFAULT_WINDOW_BITS
        val long = reader.read(WINDOW_FIELD_BITS)
        return when (long == 0) {
            true -> readShortWindowBits()
            false -> LONG_WINDOW_BASE + long
        }
    }

    private fun readShortWindowBits(): Int {
        val short = reader.read(WINDOW_FIELD_BITS)
        refuseIf(
            condition = short == LARGE_WINDOW_MARKER,
            failure = CompressionFailure.Unsupported,
            detail = "a window of RFC 7932 rather than the large window of Large-Window Brotli",
        )
        return when (short == 0) {
            true -> LONG_WINDOW_BASE
            false -> SHORT_WINDOW_BASE + short
        }
    }

    private fun readMetaBlockHeader(): Int {
        isLast = reader.readBit()
        val isEmpty = isLast && reader.readBit()
        when (isEmpty) {
            true -> finish()
            false -> readMetaBlockKind()
        }
        return 0
    }

    private fun readMetaBlockKind() {
        val nibbles = reader.read(NIBBLES_FIELD_BITS)
        if (nibbles == METADATA_NIBBLES) {
            readMetadataHeader()
            return
        }
        val length =
            readLength(count = nibbles + MINIMUM_NIBBLES, unitBits = NIBBLE_BITS, shortest = MINIMUM_NIBBLES) + 1
        val isUncompressed = !isLast && reader.readBit()
        when (isUncompressed) {
            true -> startUncompressed(length)
            false -> startCompressed(length)
        }
    }

    private fun readLength(count: Int, unitBits: Int, shortest: Int): Int {
        var value = 0
        for (index in 0 until count) {
            val unit = reader.read(unitBits)
            val isSuperfluous = index == count - 1 && count > shortest && unit == 0
            corruptIf(isSuperfluous, "a length without a superfluous zero at its end")
            value = value or (unit shl index * unitBits)
        }
        return value
    }

    private fun readMetadataHeader() {
        corruptIf(reader.readBit(), "a reserved bit of zero")
        val count = reader.read(SKIP_BYTES_BITS)
        val length = when (count == 0) {
            true -> 0
            false -> readLength(count = count, unitBits = BYTE_BITS, shortest = 1) + 1
        }
        metadataBytes += length
        refuseIf(
            condition = metadataBytes > limits.maximumMetadataBytes,
            failure = CompressionFailure.LimitExceeded,
            detail = "at most ${limits.maximumMetadataBytes} bytes of metadata",
        )
        alignWithZeros()
        pending = length
        phase = Phase.Metadata
    }

    private fun skipMetadata(): Int {
        val count = minOf(a = pending, b = SKIP_CHUNK)
        reader.readAlignedBytes(target = skipped, offset = 0, length = count)
        pending -= count
        if (pending == 0) endMetaBlock()
        return 0
    }

    private fun startUncompressed(length: Int) {
        alignWithZeros()
        pending = length
        phase = Phase.Uncompressed
    }

    private fun copyUncompressed(budget: Int): Int {
        val count = minOf(a = pending, b = minOf(a = budget, b = SKIP_CHUNK))
        reader.readAlignedBytes(target = skipped, offset = 0, length = count)
        window.putAll(source = skipped, offset = 0, length = count)
        pending -= count
        if (pending == 0) endMetaBlock()
        return count
    }

    private fun startCompressed(length: Int) {
        val block = CompressedMetaBlock(
            reader = reader,
            window = window,
            ring = ring,
            codes = MetaBlockCodes.read(reader),
            length = length,
            onEmptyWord = { emptyWords += 1 },
        )
        phase = Phase.Compressed(block)
    }

    private fun runCompressed(block: CompressedMetaBlock, budget: Int): Int {
        val done = block.run(budget)
        if (block.isFinished) endMetaBlock()
        return done
    }

    private fun endMetaBlock() {
        phase = Phase.MetaBlockHeader
        if (isLast) finish()
    }

    private fun finish() {
        alignWithZeros()
        refuseIf(
            condition = !reader.isExhausted(),
            failure = CompressionFailure.TrailingData,
            detail = "the end of the input after the last meta-block",
        )
        phase = Phase.Ended
    }

    private fun alignWithZeros() {
        corruptIf(reader.alignToByte() != 0, "padding bits of zero")
    }

    private sealed interface Phase {
        data object StreamHeader : Phase

        data object MetaBlockHeader : Phase

        data object Metadata : Phase

        data object Uncompressed : Phase

        class Compressed(val block: CompressedMetaBlock) : Phase

        data object Ended : Phase
    }
}
