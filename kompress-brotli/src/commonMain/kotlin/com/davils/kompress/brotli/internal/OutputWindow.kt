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

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import kotlinx.io.Buffer

private const val INITIAL_BITS: Int = 16
private const val WINDOW_GAP: Int = 16
private const val BYTE_MASK: Int = 0xFF

internal class OutputWindow(windowBits: Int, private val limits: DecompressionLimits) {
    private val fullSize: Int = 1 shl windowBits
    private var ring: ByteArray = ByteArray(1 shl minOf(a = windowBits, b = INITIAL_BITS))
    private var mask: Int = ring.size - 1
    private var drained: Long = 0L

    val maximumDistance: Int = fullSize - WINDOW_GAP

    val stepLimit: Int = fullSize / 2

    var total: Long = 0L
        private set

    fun distanceLimit(): Int = minOf(a = total, b = maximumDistance.toLong()).toInt()

    fun last(): Int = backAt(1)

    fun secondLast(): Int = backAt(2)

    fun put(value: Int) {
        if (total == ring.size.toLong()) grow()
        ring[(total and mask.toLong()).toInt()] = value.toByte()
        total += 1
    }

    fun putAll(source: ByteArray, offset: Int, length: Int) {
        var done = 0
        while (done < length) {
            if (total == ring.size.toLong()) grow()
            val position = (total and mask.toLong()).toInt()
            val chunk = minOf(a = length - done, b = ring.size - position)
            source.copyInto(
                destination = ring,
                destinationOffset = position,
                startIndex = offset + done,
                endIndex = offset + done + chunk,
            )
            total += chunk
            done += chunk
        }
    }

    fun copy(distance: Int, length: Int) {
        var done = 0
        while (done < length) {
            if (total == ring.size.toLong()) grow()
            val target = (total and mask.toLong()).toInt()
            val from = (total - distance and mask.toLong()).toInt()
            val chunk = minOf(a = length - done, b = ring.size - target, c = ring.size - from)
            copyWithin(from = from, target = target, length = chunk, distance = distance)
            total += chunk
            done += chunk
        }
    }

    fun drainTo(sink: Buffer): Int {
        val pending = (total - drained).toInt()
        var done = 0
        while (done < pending) {
            val position = (drained + done and mask.toLong()).toInt()
            val chunk = minOf(a = pending - done, b = ring.size - position)
            sink.write(ring, startIndex = position, endIndex = position + chunk)
            done += chunk
        }
        drained = total
        return pending
    }

    fun checkLimits(work: Long, consumed: Long) {
        refuseIf(
            condition = work > limits.maximumOutputBytes,
            failure = CompressionFailure.LimitExceeded,
            detail = "at most ${limits.maximumOutputBytes} decompressed bytes",
        )
        val isRatioBreached = work > DecompressionLimits.RATIO_GRACE_BYTES && work > limits.maximumRatio * consumed
        refuseIf(
            condition = isRatioBreached,
            failure = CompressionFailure.LimitExceeded,
            detail = "at most ${limits.maximumRatio} decompressed bytes per compressed byte",
        )
    }

    private fun copyWithin(from: Int, target: Int, length: Int, distance: Int) {
        if (distance >= length || from > target) {
            ring.copyInto(destination = ring, destinationOffset = target, startIndex = from, endIndex = from + length)
            return
        }
        var done = 0
        while (done < length) {
            val chunk = minOf(a = distance, b = length - done)
            ring.copyInto(
                destination = ring,
                destinationOffset = target + done,
                startIndex = from + done,
                endIndex = from + done + chunk,
            )
            done += chunk
        }
    }

    private fun backAt(back: Int): Int {
        if (total < back) return 0
        return ring[(total - back and mask.toLong()).toInt()].toInt() and BYTE_MASK
    }

    private fun grow() {
        if (ring.size == fullSize) return
        ring = ring.copyOf(minOf(a = ring.size * 2, b = fullSize))
        mask = ring.size - 1
    }
}
