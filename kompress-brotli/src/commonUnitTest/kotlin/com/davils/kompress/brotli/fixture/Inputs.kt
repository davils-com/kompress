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

package com.davils.kompress.brotli.fixture

private const val LCG_MULTIPLIER: Long = 1_103_515_245L
private const val LCG_INCREMENT: Long = 12_345L
private const val LCG_MASK: Long = 0x7FFF_FFFFL
private const val HIGH_SHIFT: Int = 16
private const val HIGHER_SHIFT: Int = 20
private const val TEXT_SEED: Long = 7L
private const val BINARY_SEED: Long = 11L
private const val NOISE_SEED: Long = 13L
private const val CAPITAL_EVERY: Int = 9
private const val KINDS: Long = 4L
private const val NIBBLE: Long = 0x0FL
private const val BYTE: Long = 0xFFL
private const val MINIMUM_HISTORY: Int = 8
private const val MAXIMUM_BACK: Int = 64
private const val MINIMUM_RUN: Long = 3L
private const val RUN_SPREAD: Long = 12L

internal const val TEXT_SIZE: Int = 3_000
internal const val BINARY_SIZE: Int = 2_000
internal const val NOISE_SIZE: Int = 300

private val WORDS: List<String> = listOf(
    "the", "of", "and", "information", "compression", "window", "stream", "brotli", "dictionary", "running",
    "<a href=\"index.html\">", "</a>", "with", "for", "from", "that", "is", "data", "encoded", "decoder",
    "über", "café", "Naïve", "日本", "transform", "matched", "quickly", "at",
)
private val SEPARATORS: List<String> = listOf(" ", " ", " ", ", ", ". ", "\n")

internal fun text(size: Int = TEXT_SIZE): ByteArray {
    var state = TEXT_SEED
    val bytes = ArrayList<Byte>()
    var count = 0
    while (bytes.size < size) {
        state = next(state)
        val word = WORDS[pick(state = state, count = WORDS.size)]
        val shaped = capitalized(word = word, isCapital = count % CAPITAL_EVERY == 0)
        state = next(state)
        val piece = shaped + SEPARATORS[pick(state = state, count = SEPARATORS.size)]
        bytes += piece.encodeToByteArray().toList()
        count += 1
    }
    return bytes.take(size).toByteArray()
}

internal fun binary(size: Int = BINARY_SIZE): ByteArray {
    var state = BINARY_SEED
    val bytes = ArrayList<Byte>()
    while (bytes.size < size) {
        state = next(state)
        val kind = (state ushr HIGH_SHIFT) % KINDS
        if (kind == 0L && bytes.size >= MINIMUM_HISTORY) {
            state = next(state)
            val back = 1 + pick(state = state, count = minOf(a = bytes.size, b = MAXIMUM_BACK))
            val run = MINIMUM_RUN + (state ushr HIGHER_SHIFT) % RUN_SPREAD
            repeat(run.toInt()) { bytes += bytes[bytes.size - back] }
            continue
        }
        state = next(state)
        bytes += (((state ushr HIGH_SHIFT) and NIBBLE) * (kind + 1) and BYTE).toByte()
    }
    return bytes.take(size).toByteArray()
}

internal fun noise(size: Int = NOISE_SIZE): ByteArray {
    var state = NOISE_SEED
    return ByteArray(size) {
        state = next(state)
        ((state ushr HIGH_SHIFT) and BYTE).toByte()
    }
}

private fun next(state: Long): Long = state * LCG_MULTIPLIER + LCG_INCREMENT and LCG_MASK

private fun pick(state: Long, count: Int): Int = ((state ushr HIGH_SHIFT) % count).toInt()

private fun capitalized(word: String, isCapital: Boolean): String {
    if (!isCapital) return word
    return word.take(1).uppercase() + word.drop(1)
}
