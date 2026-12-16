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

private const val MINIMUM_MATCH: Int = 4
private const val HASH_MULTIPLIER: Int = 0x1E35A7BD
private const val BYTE_MASK: Int = 0xFF
private const val SECOND_SHIFT: Int = 8
private const val THIRD_SHIFT: Int = 16
private const val FOURTH_SHIFT: Int = 24
private const val LITERAL_SCORE: Int = 135
private const val BASE_SCORE: Int = 1_920
private const val DISTANCE_PENALTY: Int = 30
private const val LAST_DISTANCE_BONUS: Int = 15
private const val LAZY_MARGIN: Int = 175
private const val RING_CANDIDATES: Int = 4
private const val MAXIMUM_CHAIN_BITS: Int = 20
private const val SKIP_SHIFT: Int = 5
private const val MAXIMUM_SKIP: Int = 16
private const val GROWTH_FLOOR: Int = 1 shl 16

internal class MatchFinder(private val profile: QualityProfile, private val windowSize: Int, blockSize: Int) {
    private val capacity: Int = windowSize + 2 * blockSize
    private val head: IntArray = IntArray(1 shl profile.hashBits) { -1 }
    private val chainMask: Int = (1 shl minOf(a = bitWidth(windowSize), b = MAXIMUM_CHAIN_BITS)) - 1
    private val chain: IntArray = IntArray((chainMask + 1).takeIf { profile.hasChains } ?: 0)
    private val ringPenalties: IntArray = intArrayOf(0, 39, 43, 43)
    private var hashed: Int = 0
    private var bestLength: Int = 0
    private var bestOutput: Int = 0
    private var bestDistance: Int = 0
    private var bestScore: Int = 0

    var data: ByteArray = ByteArray(minOf(a = capacity, b = maxOf(a = GROWTH_FLOOR, b = 2 * blockSize)))
        private set

    var base: Long = 0L
        private set

    private var end: Int = 0

    var blockStart: Int = 0
        private set

    val pending: Int get() = end - blockStart

    val dataEnd: Int get() = end

    fun append(source: ByteArray, offset: Int, length: Int) {
        makeRoom(length)
        source.copyInto(destination = data, destinationOffset = end, startIndex = offset, endIndex = offset + length)
        end += length
    }

    fun commit() {
        blockStart = end
    }

    fun parse(commands: Commands, ring: DistanceRing) {
        prepare()
        var position = blockStart
        var literalStart = blockStart
        var misses = 0
        while (position + MINIMUM_MATCH <= end) {
            search(position = position, ring = ring)
            if (bestLength == 0) {
                insertAt(position)
                misses += 1
                position += skipOf(misses)
                continue
            }
            misses = 0
            position = deferred(position = position, ring = ring)
            commands.add(
                insert = position - literalStart,
                copy = bestLength,
                output = bestOutput,
                distance = bestDistance,
            )
            remember(ring)
            for (covered in position until position + bestOutput) insertAt(covered)
            position += bestOutput
            literalStart = position
        }
        hashed = maxOf(a = hashed, b = minOf(a = position, b = end))
        if (literalStart < end) commands.add(insert = end - literalStart, copy = 0, output = 0, distance = 0)
    }

    fun limitAt(position: Int): Int = minOf(a = windowSize.toLong(), b = base + position).toInt()

    fun lengthAt(from: Int, to: Int, maximum: Int): Int = matchLength(from = from, to = to, maximum = maximum)

    fun collect(position: Int, lengths: IntArray, distances: IntArray): Int {
        val maximum = end - position
        val reach = minOf(a = limitAt(position), b = chainMask)
        var candidate = head[hashAt(position)]
        var depth = 0
        var found = 0
        var longest = MINIMUM_MATCH - 1
        val depthLimit = profile.chainDepth
        while (candidate >= 0 && depth < depthLimit && position - candidate <= reach) {
            val length = longerLength(from = candidate, to = position, maximum = maximum, longest = longest)
            if (length > longest) {
                lengths[found] = length
                distances[found] = position - candidate
                found += 1
                longest = length
            }
            candidate = nextCandidate(candidate)
            depth += 1
            if (longest >= profile.niceLength || found == lengths.size) depth = depthLimit
        }
        return found
    }

    fun snapshot(): IntArray = head.copyOf() + chain.copyOf() + intArrayOf(hashed)

    fun restore(snapshot: IntArray) {
        snapshot.copyInto(destination = head, endIndex = head.size)
        snapshot.copyInto(destination = chain, startIndex = head.size, endIndex = head.size + chain.size)
        hashed = snapshot.last()
    }

    private fun skipOf(misses: Int): Int {
        if (!profile.isSkippingAhead) return 1
        return minOf(a = 1 + (misses ushr SKIP_SHIFT), b = MAXIMUM_SKIP)
    }

    private fun deferred(position: Int, ring: DistanceRing): Int {
        var current = position
        var step = 0
        while (step < profile.lazySteps && current + 1 + MINIMUM_MATCH <= end) {
            val length = bestLength
            val output = bestOutput
            val distance = bestDistance
            val score = bestScore
            insertAt(current)
            search(position = current + 1, ring = ring)
            if (bestScore <= score + LAZY_MARGIN) {
                bestLength = length
                bestOutput = output
                bestDistance = distance
                bestScore = score
                return current
            }
            current += 1
            step += 1
        }
        return current
    }

    private fun remember(ring: DistanceRing) {
        if (ring.codeOf(bestDistance) != 0) ring.push(bestDistance)
    }

    private fun search(position: Int, ring: DistanceRing) {
        bestLength = 0
        bestOutput = 0
        bestDistance = 0
        bestScore = 0
        val maximum = end - position
        val limit = minOf(a = windowSize.toLong(), b = base + position).toInt()
        for (index in 0 until RING_CANDIDATES) {
            val distance = ring.resolve(index)
            if (distance <= limit) {
                val length = matchLength(from = position - distance, to = position, maximum = maximum)
                val score = LITERAL_SCORE * length + BASE_SCORE + LAST_DISTANCE_BONUS - ringPenalties[index]
                consider(length = length, distance = distance, score = score)
            }
        }
        searchChain(position = position, maximum = maximum, limit = limit)
    }

    private fun searchChain(position: Int, maximum: Int, limit: Int) {
        val reach = minOf(a = limit, b = chainMask)
        var candidate = head[hashAt(position)]
        var depth = 0
        while (candidate >= 0 && depth < profile.chainDepth && position - candidate <= reach) {
            val distance = position - candidate
            val length = longerLength(from = candidate, to = position, maximum = maximum, longest = bestLength)
            consider(length = length, distance = distance, score = explicitScore(length = length, distance = distance))
            candidate = nextCandidate(candidate)
            depth += 1
            if (bestLength >= profile.niceLength) depth = profile.chainDepth
        }
    }

    private fun nextCandidate(candidate: Int): Int {
        if (!profile.hasChains) return -1
        return chain[(base + candidate).toInt() and chainMask]
    }

    private fun consider(length: Int, distance: Int, score: Int) {
        if (length < MINIMUM_MATCH || score <= bestScore) return
        bestLength = length
        bestOutput = length
        bestDistance = distance
        bestScore = score
    }

    private fun explicitScore(length: Int, distance: Int): Int =
        LITERAL_SCORE * length + BASE_SCORE - DISTANCE_PENALTY * log2Floor(distance)

    private fun longerLength(from: Int, to: Int, maximum: Int, longest: Int): Int {
        val isPossible = longest < maximum && data[from + longest] == data[to + longest]
        if (!isPossible) return 0
        return matchLength(from = from, to = to, maximum = maximum)
    }

    private fun matchLength(from: Int, to: Int, maximum: Int): Int {
        var length = 0
        while (length < maximum && data[from + length] == data[to + length]) length += 1
        return length
    }

    fun prepare() {
        while (hashed < blockStart) {
            insertAt(hashed)
            hashed += 1
        }
    }

    fun insertAt(position: Int) {
        if (position + MINIMUM_MATCH > end) return
        val hash = hashAt(position)
        if (head[hash] == position) return
        if (profile.hasChains) chain[(base + position).toInt() and chainMask] = head[hash]
        head[hash] = position
        hashed = maxOf(a = hashed, b = position + 1)
    }

    private fun hashAt(position: Int): Int {
        val value = (data[position].toInt() and BYTE_MASK) or
            ((data[position + 1].toInt() and BYTE_MASK) shl SECOND_SHIFT) or
            ((data[position + 2].toInt() and BYTE_MASK) shl THIRD_SHIFT) or
            ((data[position + 3].toInt() and BYTE_MASK) shl FOURTH_SHIFT)
        return value * HASH_MULTIPLIER ushr Int.SIZE_BITS - profile.hashBits
    }

    private fun makeRoom(length: Int) {
        if (end + length <= data.size) return
        if (data.size < capacity) {
            data = data.copyOf(
                minOf(a = capacity, b = maxOf(a = data.size * 2, b = end + length)),
            )
        }
        if (end + length > data.size) slide()
    }

    private fun slide() {
        val shift = maxOf(a = blockStart - windowSize, b = 0)
        data.copyInto(destination = data, destinationOffset = 0, startIndex = shift, endIndex = end)
        base += shift
        end -= shift
        blockStart -= shift
        hashed = maxOf(a = hashed - shift, b = 0)
        rebase(table = head, shift = shift)
        rebase(table = chain, shift = shift)
    }

    private fun rebase(table: IntArray, shift: Int) {
        for (index in table.indices) {
            val moved = table[index] - shift
            table[index] = moved.takeIf { moved >= 0 } ?: -1
        }
    }
}

internal fun log2Floor(value: Int): Int = Int.SIZE_BITS - 1 - value.countLeadingZeroBits()
