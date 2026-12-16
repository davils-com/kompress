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

private const val BUCKET_BITS: Int = 15
private const val BYTE_MASK: Int = 0xFF
private const val HASH_MULTIPLIER: Int = 0x1E35A7BD
private const val SECOND_SHIFT: Int = 8
private const val THIRD_SHIFT: Int = 16
private const val FOURTH_SHIFT: Int = 24
private const val SPACE: Byte = 0x20
private const val SPACE_TRANSFORM: Int = 1

internal class DictionaryMatcher {
    private val heads: IntArray = IntArray(1 shl BUCKET_BITS) { -1 }
    private val lengths: IntArray
    private val indices: IntArray
    private val next: IntArray

    var length: Int = 0
        private set

    var output: Int = 0
        private set

    var distance: Int = 0
        private set

    init {
        val words = (StaticDictionary.MINIMUM_WORD_LENGTH..StaticDictionary.MAXIMUM_WORD_LENGTH).sumOf { wordLength ->
            1 shl StaticDictionary.sizeBits(wordLength)
        }
        lengths = IntArray(words)
        indices = IntArray(words)
        next = IntArray(words)
        index()
    }

    private fun index() {
        var entry = 0
        for (wordLength in StaticDictionary.MINIMUM_WORD_LENGTH..StaticDictionary.MAXIMUM_WORD_LENGTH) {
            val count = 1 shl StaticDictionary.sizeBits(wordLength)
            for (index in 0 until count) {
                val start = StaticDictionary.offset(wordLength) + index * wordLength
                val bucket = bucketOf(first = StaticDictionary.byteAt(start), start = start)
                lengths[entry] = wordLength
                indices[entry] = index
                next[entry] = heads[bucket]
                heads[bucket] = entry
                entry += 1
            }
        }
    }

    fun search(data: ByteArray, position: Int, end: Int, distanceBase: Int) {
        length = 0
        output = 0
        distance = 0
        var entry = heads[bucketOf(data = data, position = position)]
        while (entry >= 0) {
            examine(entry = entry, data = data, position = position, end = end, distanceBase = distanceBase)
            entry = next[entry]
        }
    }

    private fun examine(entry: Int, data: ByteArray, position: Int, end: Int, distanceBase: Int) {
        val wordLength = lengths[entry]
        val isLonger = wordLength + 1 > output && position + wordLength <= end
        if (!isLonger || !matches(entry = entry, data = data, position = position)) return
        val bits = StaticDictionary.sizeBits(wordLength)
        val hasSpace = position + wordLength < end && data[position + wordLength] == SPACE
        val transform = hasSpace.compareTo(false) * SPACE_TRANSFORM
        length = wordLength
        output = wordLength + transform
        distance = distanceBase + ((transform shl bits) or indices[entry])
    }

    private fun matches(entry: Int, data: ByteArray, position: Int): Boolean {
        val wordLength = lengths[entry]
        val start = StaticDictionary.offset(wordLength) + indices[entry] * wordLength
        var index = 0
        while (index < wordLength &&
            data[position + index].toInt() and BYTE_MASK == StaticDictionary.byteAt(
                start + index,
            )
        ) {
            index += 1
        }
        return index == wordLength
    }

    private fun bucketOf(first: Int, start: Int): Int {
        val value = first or
            (StaticDictionary.byteAt(start + 1) shl SECOND_SHIFT) or
            (StaticDictionary.byteAt(start + 2) shl THIRD_SHIFT) or
            (StaticDictionary.byteAt(start + 3) shl FOURTH_SHIFT)
        return value * HASH_MULTIPLIER ushr Int.SIZE_BITS - BUCKET_BITS
    }

    private fun bucketOf(data: ByteArray, position: Int): Int {
        val value = (data[position].toInt() and BYTE_MASK) or
            ((data[position + 1].toInt() and BYTE_MASK) shl SECOND_SHIFT) or
            ((data[position + 2].toInt() and BYTE_MASK) shl THIRD_SHIFT) or
            ((data[position + 3].toInt() and BYTE_MASK) shl FOURTH_SHIFT)
        return value * HASH_MULTIPLIER ushr Int.SIZE_BITS - BUCKET_BITS
    }
}
