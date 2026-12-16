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

package com.davils.kompress.deflate

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kompress.deflate.internal.BLOCK_TYPE_BITS
import com.davils.kompress.deflate.internal.BlockCodes
import com.davils.kompress.deflate.internal.DISTANCE_SYMBOLS
import com.davils.kompress.deflate.internal.DYNAMIC_BLOCK
import com.davils.kompress.deflate.internal.END_OF_BLOCK
import com.davils.kompress.deflate.internal.FIRST_LENGTH_SYMBOL
import com.davils.kompress.deflate.internal.FIXED_BLOCK
import com.davils.kompress.deflate.internal.HistoryWindow
import com.davils.kompress.deflate.internal.LENGTH_CODES
import com.davils.kompress.deflate.internal.SHORT_BITS
import com.davils.kompress.deflate.internal.SHORT_MASK
import com.davils.kompress.deflate.internal.STORED_BLOCK
import com.davils.kompress.deflate.internal.WINDOW_SIZE
import com.davils.kompress.deflate.internal.distanceBases
import com.davils.kompress.deflate.internal.distanceExtraBits
import com.davils.kompress.deflate.internal.fixedBlockCodes
import com.davils.kompress.deflate.internal.lengthBases
import com.davils.kompress.deflate.internal.lengthExtraBits
import com.davils.kompress.deflate.internal.readDynamicCodes
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Decodes raw DEFLATE of RFC 1951 from a [BitReader], incrementally, for the formats of kompress that carry DEFLATE:
 * zlib, gzip and zip.
 *
 * Each [read] decodes only as much as it returns. The decoder keeps the 32 KiB window of DEFLATE and nothing else, so
 * its memory is constant; its work grows linearly with the input and the output. It refuses the reserved block type,
 * a stored block whose length is not confirmed by its complement, an over-subscribed or incomplete prefix code (only a
 * distance code with a single code of one bit may be incomplete, as zlib allows), more than 286 literal and length
 * codes or 30 distance codes, a repeated code length without a previous one or beyond the counts, a block without a
 * code for its end, the length codes 286 and 287, the distance codes 30 and 31 and a distance before the start of the
 * output. Every byte it produces passes [guard] first.
 *
 * After the final block the reader stands at the byte boundary that follows it, so that a container reads its
 * trailer from [reader], with [BitReader.takeUnreadBytes] if it reads on from the source. Not thread safe.
 *
 * @param reader the compressed bits.
 * @param guard bounds the output.
 * @since 1.0.0
 */
@DavilsInternal
public class DeflateDecoder(private val reader: BitReader, private val guard: OutputGuard) {
    private val history = HistoryWindow()
    private var state = State.Header
    private var isFinalBlock = false
    private var storedRemaining = 0
    private var codes: BlockCodes = fixedBlockCodes
    private var copyLength = 0
    private var copyDistance = 0

    internal var maximumDistance: Int = WINDOW_SIZE

    /**
     * Whether the final block has been decoded completely.
     *
     * @since 1.0.0
     */
    public val isFinished: Boolean get() = state == State.Done

    /**
     * Decodes up to [length] bytes into [target] at [offset]; returns fewer only at the end of the stream.
     *
     * @param target receives the decompressed bytes.
     * @param offset the first index of [target] to fill.
     * @param length the most bytes to decode.
     * @return the bytes decoded, 0 once [isFinished].
     * @throws CompressionException if the stream is corrupt or truncated or passes the limits of [guard].
     * @throws IndexOutOfBoundsException if the range lies outside [target].
     * @since 1.0.0
     */
    public fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || offset > target.size - length) {
            throw IndexOutOfBoundsException("The range lies outside the target")
        }
        val allowed = guard.allowance(length)
        var produced = 0
        while (produced < allowed && state != State.Done) {
            produced += step(target = target, offset = offset + produced, length = allowed - produced)
        }
        guard.record(count = produced, consumedBytes = reader.bytesRead)
        return produced
    }

    /**
     * Starts a new stream on the same reader and guard, as the next member of gzip does, reusing the memory of the
     * window; no distance of the new stream reaches into the output of the previous one.
     *
     * @since 1.0.0
     */
    public fun reset() {
        history.reset()
        state = State.Header
        isFinalBlock = false
        storedRemaining = 0
        codes = fixedBlockCodes
        copyLength = 0
        copyDistance = 0
    }

    internal fun preset(dictionary: ByteArray) {
        history.append(source = dictionary, offset = 0, length = dictionary.size)
    }

    private fun step(target: ByteArray, offset: Int, length: Int): Int = when (state) {
        State.Header -> readHeader()
        State.Stored -> stored(target = target, offset = offset, length = length)
        State.Huffman -> huffman(target = target, offset = offset, length = length)
        State.Done -> 0
    }

    private fun readHeader(): Int {
        isFinalBlock = reader.readBit()
        val type = reader.read(BLOCK_TYPE_BITS)
        when (type) {
            STORED_BLOCK -> beginStored()
            FIXED_BLOCK -> beginHuffman(fixedBlockCodes)
            DYNAMIC_BLOCK -> beginHuffman(readDynamicCodes(reader))
        }
        if (state == State.Header) {
            throw CompressionException(CompressionFailure.Corrupt, "a block type other than 3")
        }
        return 0
    }

    private fun beginStored() {
        reader.alignToByte()
        val length = reader.read(SHORT_BITS)
        val complement = reader.read(SHORT_BITS)
        if (length != complement xor SHORT_MASK) {
            throw CompressionException(CompressionFailure.Corrupt, "a stored length confirmed by its complement")
        }
        storedRemaining = length
        state = State.Stored
    }

    private fun beginHuffman(blockCodes: BlockCodes) {
        codes = blockCodes
        state = State.Huffman
    }

    private fun stored(target: ByteArray, offset: Int, length: Int): Int {
        if (storedRemaining == 0) return endBlock()
        val count = minOf(a = storedRemaining, b = length)
        reader.readAlignedBytes(target = target, offset = offset, length = count)
        history.append(source = target, offset = offset, length = count)
        storedRemaining -= count
        return count
    }

    private fun huffman(target: ByteArray, offset: Int, length: Int): Int {
        var count = drainCopy(target = target, offset = offset, length = length)
        while (count < length && state == State.Huffman) {
            count += symbol(target = target, offset = offset + count, length = length - count)
        }
        return count
    }

    private fun symbol(target: ByteArray, offset: Int, length: Int): Int {
        val symbol = codes.literals.decode(reader)
        if (symbol < END_OF_BLOCK) {
            val value = symbol.toByte()
            history.literal(value)
            target[offset] = value
            return 1
        }
        return when (symbol == END_OF_BLOCK) {
            true -> endBlock()
            false -> match(symbol = symbol, target = target, offset = offset, length = length)
        }
    }

    private fun match(symbol: Int, target: ByteArray, offset: Int, length: Int): Int {
        copyLength = lengthOf(symbol)
        copyDistance = distanceOf(codes.distances)
        return drainCopy(target = target, offset = offset, length = length)
    }

    private fun lengthOf(symbol: Int): Int {
        val code = symbol - FIRST_LENGTH_SYMBOL
        if (code >= LENGTH_CODES) {
            throw CompressionException(CompressionFailure.Corrupt, "a length code other than 286 and 287")
        }
        return lengthBases[code] + reader.read(lengthExtraBits[code])
    }

    private fun distanceOf(decoder: PrefixDecoder?): Int {
        val code = decoder?.decode(reader) ?: DISTANCE_SYMBOLS
        if (code >= DISTANCE_SYMBOLS) {
            throw CompressionException(
                CompressionFailure.Corrupt,
                "a distance code the block defines, other than 30 and 31",
            )
        }
        val distance = distanceBases[code] + reader.read(distanceExtraBits[code])
        if (distance > minOf(a = history.size, b = maximumDistance.toLong())) {
            throw CompressionException(CompressionFailure.Corrupt, "a distance within the output and the window")
        }
        return distance
    }

    private fun drainCopy(target: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(a = copyLength, b = length)
        history.copy(distance = copyDistance, length = count, target = target, offset = offset)
        copyLength -= count
        return count
    }

    private fun endBlock(): Int {
        state = when (isFinalBlock) {
            true -> State.Done
            false -> State.Header
        }
        if (isFinalBlock) reader.alignToByte()
        return 0
    }

    private enum class State {
        Header,
        Stored,
        Huffman,
        Done,
    }
}
