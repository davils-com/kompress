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

package com.davils.kompress.deflate.internal

import com.davils.kompress.core.codec.BitWriter
import com.davils.kore.core.annotation.DavilsInternal

private const val NONE: Int = -1
private const val HASH_BITS: Int = 15
private const val HASH_SIZE: Int = 1 shl HASH_BITS
private const val HASH_MASK: Int = HASH_SIZE - 1
private const val HASH_SHIFT: Int = 5
private const val MINIMUM_LOOKAHEAD: Int = MAXIMUM_MATCH + MINIMUM_MATCH + 1
private const val MAXIMUM_DISTANCE: Int = WINDOW_SIZE - MINIMUM_LOOKAHEAD
private const val TOO_FAR: Int = 4_096
private const val NO_MATCH: Int = MINIMUM_MATCH - 1
private const val GOOD_CHAIN_SHIFT: Int = 2

internal class LzEngine(writer: BitWriter, private val config: LevelConfig, dictionary: ByteArray?) : BlockEngine {
    private val window = ByteArray(2 * WINDOW_SIZE)
    private val head = IntArray(HASH_SIZE) { NONE }
    private val previous = IntArray(WINDOW_SIZE) { NONE }
    private val symbols = BlockSymbols()
    private val blocks = BlockWriter(writer)
    private var start = 0
    private var lookahead = 0
    private var blockStart = 0
    private var isMatchAvailable = false
    private var matchLength = NO_MATCH
    private var matchStart = 0
    private var previousLength = NO_MATCH
    private var previousMatch = 0

    init {
        dictionary?.let { bytes -> preset(bytes) }
    }

    override fun write(source: ByteArray, offset: Int, length: Int) {
        var from = offset
        var left = length
        while (left > 0) {
            if (start + lookahead == window.size) {
                compress(flush = false)
                slide()
            }
            val chunk = minOf(a = left, b = window.size - start - lookahead)
            source.copyInto(
                destination = window,
                destinationOffset = start + lookahead,
                startIndex = from,
                endIndex = from + chunk,
            )
            lookahead += chunk
            from += chunk
            left -= chunk
        }
    }

    override fun flush() {
        compress(flush = true)
        if (symbols.count > 0) emitBlock(final = false)
    }

    override fun finish() {
        compress(flush = true)
        emitBlock(final = true)
    }

    private fun preset(dictionary: ByteArray) {
        val kept = minOf(a = dictionary.size, b = WINDOW_SIZE)
        dictionary.copyInto(destination = window, destinationOffset = 0, startIndex = dictionary.size - kept)
        var position = 0
        while (position + MINIMUM_MATCH <= kept) {
            insert(position)
            position += 1
        }
        start = kept
        blockStart = kept
    }

    private fun compress(flush: Boolean) {
        val minimum = when (flush) {
            true -> 1
            false -> MINIMUM_LOOKAHEAD
        }
        while (lookahead >= minimum) {
            when (config.isLazy) {
                true -> lazyStep()
                false -> greedyStep()
            }
        }
        if (flush && isMatchAvailable) {
            literal(start - 1)
            isMatchAvailable = false
        }
    }

    private fun greedyStep() {
        val candidate = insertIfComplete()
        val length = when (isReachable(candidate)) {
            true -> longestMatch(candidate = candidate, bestLength = NO_MATCH)
            false -> NO_MATCH
        }
        if (length < MINIMUM_MATCH) {
            literal(start)
            start += 1
            lookahead -= 1
            return
        }
        match(length = length, distance = start - matchStart)
        lookahead -= length
        val isInsertingAll = length <= config.lazyLength && lookahead >= MINIMUM_MATCH
        when (isInsertingAll) {
            true -> {
                repeat(length - 1) {
                    start += 1
                    insert(start)
                }
            }

            false -> {
                start += length - 1
            }
        }
        start += 1
    }

    private fun lazyStep() {
        val candidate = insertIfComplete()
        previousLength = matchLength
        previousMatch = matchStart
        matchLength = NO_MATCH
        if (isReachable(candidate) && previousLength < config.lazyLength) {
            matchLength = longestMatch(candidate = candidate, bestLength = previousLength)
            val isTooFar = matchLength == MINIMUM_MATCH && start - matchStart > TOO_FAR
            if (isTooFar) matchLength = NO_MATCH
        }
        if (previousLength >= MINIMUM_MATCH && matchLength <= previousLength) {
            emitPrevious()
            return
        }
        if (isMatchAvailable) literal(start - 1)
        isMatchAvailable = true
        start += 1
        lookahead -= 1
    }

    private fun emitPrevious() {
        val lastInsert = start + lookahead - MINIMUM_MATCH
        match(length = previousLength, distance = start - 1 - previousMatch)
        lookahead -= previousLength - 1
        repeat(previousLength - 2) {
            start += 1
            if (start <= lastInsert) insert(start)
        }
        isMatchAvailable = false
        matchLength = NO_MATCH
        start += 1
    }

    private fun isReachable(candidate: Int): Boolean = candidate != NONE && start - candidate <= MAXIMUM_DISTANCE

    private fun insertIfComplete(): Int = when (lookahead >= MINIMUM_MATCH) {
        true -> insert(start)
        false -> NONE
    }

    private fun insert(position: Int): Int {
        val hash = hashAt(position)
        val candidate = head[hash]
        previous[position and WINDOW_MASK] = candidate
        head[hash] = position
        return candidate
    }

    private fun hashAt(position: Int): Int {
        val first = window[position].toInt() and BYTE_MASK
        val second = window[position + 1].toInt() and BYTE_MASK
        val third = window[position + 2].toInt() and BYTE_MASK
        return ((first shl 2 * HASH_SHIFT) xor (second shl HASH_SHIFT) xor third) and HASH_MASK
    }

    private fun longestMatch(candidate: Int, bestLength: Int): Int {
        val longest = minOf(a = MAXIMUM_MATCH, b = lookahead)
        val nice = minOf(a = config.niceLength, b = lookahead)
        val limit = maxOf(a = start - MAXIMUM_DISTANCE, b = NONE)
        var chain = when (bestLength >= config.goodLength) {
            true -> config.chainLength ushr GOOD_CHAIN_SHIFT
            false -> config.chainLength
        }
        var best = bestLength
        var current = candidate
        var isSearching = best < nice
        while (isSearching) {
            val length = matchLengthAt(candidate = current, best = best, longest = longest)
            if (length > best) {
                matchStart = current
                best = length
            }
            current = previous[current and WINDOW_MASK]
            chain -= 1
            isSearching = best < nice && current > limit && chain > 0
        }
        return best
    }

    private fun matchLengthAt(candidate: Int, best: Int, longest: Int): Int {
        if (window[candidate + best] != window[start + best]) return 0
        var length = 0
        while (length < longest && window[candidate + length] == window[start + length]) length += 1
        return length
    }

    private fun literal(position: Int) {
        val isFull = symbols.literal(window[position].toInt() and BYTE_MASK)
        if (isFull) emitBlock(final = false)
    }

    private fun match(length: Int, distance: Int) {
        val isFull = symbols.match(length = length, distance = distance)
        if (isFull) emitBlock(final = false)
    }

    private fun emitBlock(final: Boolean) {
        blocks.write(symbols = symbols, raw = window, rawOffset = blockStart, final = final)
        blockStart += symbols.rawLength
        symbols.clear()
    }

    private fun slide() {
        window.copyInto(destination = window, destinationOffset = 0, startIndex = WINDOW_SIZE)
        start -= WINDOW_SIZE
        blockStart -= WINDOW_SIZE
        matchStart = maxOf(a = matchStart - WINDOW_SIZE, b = NONE)
        previousMatch = maxOf(a = previousMatch - WINDOW_SIZE, b = NONE)
        for (index in head.indices) head[index] = maxOf(a = head[index] - WINDOW_SIZE, b = NONE)
        for (index in previous.indices) previous[index] = maxOf(a = previous[index] - WINDOW_SIZE, b = NONE)
    }
}
