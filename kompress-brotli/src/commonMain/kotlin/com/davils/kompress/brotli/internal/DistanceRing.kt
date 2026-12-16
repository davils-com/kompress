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

private const val RING_SIZE: Int = 4
private const val CODES: Int = 16
private val INITIAL: IntArray = intArrayOf(4, 11, 15, 16)
private val RING_INDEX: IntArray = intArrayOf(0, 1, 2, 3, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1)
private val RING_DELTA: IntArray = intArrayOf(0, 0, 0, 0, -1, 1, -2, 2, -3, 3, -1, 1, -2, 2, -3, 3)

internal class DistanceRing private constructor(private val last: IntArray) {
    constructor() : this(INITIAL.copyOf())

    fun resolve(code: Int): Int = last[RING_INDEX[code]] + RING_DELTA[code]

    fun push(distance: Int) {
        last.copyInto(destination = last, destinationOffset = 1, startIndex = 0, endIndex = RING_SIZE - 1)
        last[0] = distance
    }

    fun codeOf(distance: Int): Int {
        var code = 0
        while (code < CODES && resolve(code) != distance) code += 1
        return code
    }

    fun copy(): DistanceRing = DistanceRing(last.copyOf())

    fun restore(from: DistanceRing) {
        from.last.copyInto(last)
    }
}
