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

private const val IDENTITY: Int = 0
private const val OMIT_LAST_1: Int = 1
private const val OMIT_LAST_2: Int = 2
private const val OMIT_LAST_3: Int = 3
private const val OMIT_LAST_4: Int = 4
private const val OMIT_LAST_5: Int = 5
private const val OMIT_LAST_6: Int = 6
private const val OMIT_LAST_7: Int = 7
private const val OMIT_LAST_8: Int = 8
private const val OMIT_LAST_9: Int = 9
private const val UPPERCASE_FIRST: Int = 10
private const val UPPERCASE_ALL: Int = 11
private const val OMIT_FIRST_BASE: Int = 11
private const val OMIT_FIRST_1: Int = 12
private const val OMIT_FIRST_2: Int = 13
private const val OMIT_FIRST_3: Int = 14
private const val OMIT_FIRST_4: Int = 15
private const val OMIT_FIRST_5: Int = 16
private const val OMIT_FIRST_6: Int = 17
private const val OMIT_FIRST_7: Int = 18
private const val OMIT_FIRST_9: Int = 20
private const val ASCII_LIMIT: Int = 0xC0
private const val TWO_BYTE_LIMIT: Int = 0xE0
private const val CASE_BIT: Int = 0x20
private const val THREE_BYTE_FLIP: Int = 5
private const val BYTE_MASK: Int = 0xFF
private const val EMPTY: String = ""
private const val TEXT_0: String = " "
private const val TEXT_1: String = " of "
private const val TEXT_2: String = " the "
private const val TEXT_3: String = "'"
private const val TEXT_4: String = "("
private const val TEXT_5: String = ","
private const val TEXT_6: String = ", "
private const val TEXT_7: String = "."
private const val TEXT_8: String = ". "
private const val TEXT_9: String = "='"
private const val TEXT_10: String = "=\""
private const val TEXT_11: String = "\""
private const val TEXT_12: String = "\">"

internal object Transforms {
    const val COUNT: Int = 121
    const val MAXIMUM_LENGTH: Int = 64

    private val PREFIXES: Array<ByteArray>
    private val OPERATIONS: IntArray
    private val SUFFIXES: Array<ByteArray>

    init {
        val all = listOf(
            transform(prefix = EMPTY, operation = IDENTITY, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = OMIT_FIRST_1, suffix = EMPTY),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_2),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = EMPTY),
            transform(prefix = "s ", operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_1),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " and "),
            transform(prefix = EMPTY, operation = OMIT_FIRST_2, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_1, suffix = EMPTY),
            transform(prefix = TEXT_6, operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_6),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " in "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " to "),
            transform(prefix = "e ", operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_11),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_7),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_12),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "\n"),
            transform(prefix = EMPTY, operation = OMIT_LAST_3, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "]"),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " for "),
            transform(prefix = EMPTY, operation = OMIT_FIRST_3, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_2, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " a "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " that "),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_8),
            transform(prefix = TEXT_7, operation = IDENTITY, suffix = EMPTY),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_6),
            transform(prefix = EMPTY, operation = OMIT_FIRST_4, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " with "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_3),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " from "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " by "),
            transform(prefix = EMPTY, operation = OMIT_FIRST_5, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_FIRST_6, suffix = EMPTY),
            transform(prefix = TEXT_2, operation = IDENTITY, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_4, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = ". The "),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " on "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " as "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " is "),
            transform(prefix = EMPTY, operation = OMIT_LAST_7, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_1, suffix = "ing "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "\n\t"),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = ":"),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_8),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ed "),
            transform(prefix = EMPTY, operation = OMIT_FIRST_9, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_FIRST_7, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_6, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_4),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_6),
            transform(prefix = EMPTY, operation = OMIT_LAST_8, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " at "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ly "),
            transform(prefix = TEXT_2, operation = IDENTITY, suffix = TEXT_1),
            transform(prefix = EMPTY, operation = OMIT_LAST_5, suffix = EMPTY),
            transform(prefix = EMPTY, operation = OMIT_LAST_9, suffix = EMPTY),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_6),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_11),
            transform(prefix = TEXT_7, operation = IDENTITY, suffix = TEXT_4),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_12),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_10),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_7),
            transform(prefix = ".com/", operation = IDENTITY, suffix = EMPTY),
            transform(prefix = TEXT_2, operation = IDENTITY, suffix = " of the "),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_3),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = ". This "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_5),
            transform(prefix = TEXT_7, operation = IDENTITY, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_4),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_7),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = " not "),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_10),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "er "),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_0),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "al "),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = EMPTY),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = TEXT_9),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_11),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_8),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_4),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ful "),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_8),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ive "),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "less "),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_3),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "est "),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_7),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_12),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_9),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_5),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ize "),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_7),
            transform(prefix = "\u00A0", operation = IDENTITY, suffix = EMPTY),
            transform(prefix = TEXT_0, operation = IDENTITY, suffix = TEXT_5),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_10),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_10),
            transform(prefix = EMPTY, operation = IDENTITY, suffix = "ous "),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_6),
            transform(prefix = EMPTY, operation = UPPERCASE_FIRST, suffix = TEXT_9),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_5),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_10),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_6),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_5),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_4),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_8),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_7),
            transform(prefix = EMPTY, operation = UPPERCASE_ALL, suffix = TEXT_9),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_8),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_10),
            transform(prefix = TEXT_0, operation = UPPERCASE_ALL, suffix = TEXT_9),
            transform(prefix = TEXT_0, operation = UPPERCASE_FIRST, suffix = TEXT_9),
        )
        PREFIXES = Array(all.size) { index -> all[index].prefix }
        OPERATIONS = IntArray(all.size) { index -> all[index].operation }
        SUFFIXES = Array(all.size) { index -> all[index].suffix }
    }

    fun apply(id: Int, word: Int, length: Int, target: ByteArray): Int {
        val prefix = PREFIXES[id]
        prefix.copyInto(target)
        val operation = OPERATIONS[id]
        val firstOmitted = (operation - OMIT_FIRST_BASE).takeIf { operation > OMIT_FIRST_BASE } ?: 0
        val skip = minOf(a = firstOmitted, b = length)
        val omit = operation.takeIf { operation in OMIT_LAST_1..OMIT_LAST_9 } ?: 0
        val kept = (length - skip - omit).coerceAtLeast(0)
        StaticDictionary.copy(from = word + skip, target = target, offset = prefix.size, length = kept)
        uppercase(operation = operation, target = target, start = prefix.size, end = prefix.size + kept)
        val suffix = SUFFIXES[id]
        suffix.copyInto(destination = target, destinationOffset = prefix.size + kept)
        return prefix.size + kept + suffix.size
    }

    private fun uppercase(operation: Int, target: ByteArray, start: Int, end: Int) {
        if (operation != UPPERCASE_FIRST && operation != UPPERCASE_ALL) return
        var position = start
        val limit = end.takeIf { operation == UPPERCASE_ALL } ?: minOf(a = start + 1, b = end)
        while (position < limit) {
            position += uppercaseAt(target = target, position = position, end = end)
        }
    }

    private fun uppercaseAt(target: ByteArray, position: Int, end: Int): Int {
        val lead = target[position].toInt() and BYTE_MASK
        if (lead < ASCII_LIMIT) {
            if (lead in 'a'.code..'z'.code) target[position] = (lead xor CASE_BIT).toByte()
            return 1
        }
        val step = when (lead < TWO_BYTE_LIMIT) {
            true -> 2
            false -> 3
        }
        val flipped = position + step - 1
        val flip = when (step == 2) {
            true -> CASE_BIT
            false -> THREE_BYTE_FLIP
        }
        if (flipped < end) target[flipped] = (target[flipped].toInt() xor flip).toByte()
        return step
    }

    private fun transform(prefix: String, operation: Int, suffix: String): Transform =
        Transform(prefix = prefix.encodeToByteArray(), operation = operation, suffix = suffix.encodeToByteArray())

    private class Transform(val prefix: ByteArray, val operation: Int, val suffix: ByteArray)
}
