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

private const val INITIAL_CAPACITY: Int = 1_024

internal class Commands {
    private var inserts: IntArray = IntArray(INITIAL_CAPACITY)
    private var copies: IntArray = IntArray(INITIAL_CAPACITY)
    private var outputs: IntArray = IntArray(INITIAL_CAPACITY)
    private var distances: IntArray = IntArray(INITIAL_CAPACITY)

    var size: Int = 0
        private set

    fun add(insert: Int, copy: Int, output: Int, distance: Int) {
        if (size == inserts.size) grow()
        inserts[size] = insert
        copies[size] = copy
        outputs[size] = output
        distances[size] = distance
        size += 1
    }

    fun insert(index: Int): Int = inserts[index]

    fun copy(index: Int): Int = copies[index]

    fun output(index: Int): Int = outputs[index]

    fun distance(index: Int): Int = distances[index]

    fun clear() {
        size = 0
    }

    private fun grow() {
        val capacity = inserts.size * 2
        inserts = inserts.copyOf(capacity)
        copies = copies.copyOf(capacity)
        outputs = outputs.copyOf(capacity)
        distances = distances.copyOf(capacity)
    }
}
