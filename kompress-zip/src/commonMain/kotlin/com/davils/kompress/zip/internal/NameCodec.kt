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

package com.davils.kompress.zip.internal

private const val ASCII_END: Int = 0x80
private const val BYTE_MASK: Int = 0xFF
private const val CONTINUATION_MASK: Int = 0xC0
private const val CONTINUATION: Int = 0x80
private const val SIX_BITS: Int = 0x3F
private const val TWO_BYTE_START: Int = 0xC2
private const val THREE_BYTE_START: Int = 0xE0
private const val FOUR_BYTE_START: Int = 0xF0
private const val FOUR_BYTE_END: Int = 0xF4
private const val TWO_BYTE_PAYLOAD: Int = 0x1F
private const val THREE_BYTE_PAYLOAD: Int = 0x0F
private const val FOUR_BYTE_PAYLOAD: Int = 0x07
private const val SHIFT: Int = 6
private const val THREE_BYTE_MINIMUM: Int = 0x800
private const val FOUR_BYTE_MINIMUM: Int = 0x10000
private const val SURROGATE_START: Int = 0xD800
private const val SURROGATE_END: Int = 0xDFFF
private const val LAST_CODE_POINT: Int = 0x10FFFF
private const val HIGH_SURROGATE: Int = 0xD800
private const val LOW_SURROGATE: Int = 0xDC00
private const val SURROGATE_SHIFT: Int = 10
private const val SURROGATE_MASK: Int = 0x3FF

private const val CP437_HIGH: String =
    "\u00C7\u00FC\u00E9\u00E2\u00E4\u00E0\u00E5\u00E7\u00EA\u00EB\u00E8\u00EF\u00EE\u00EC\u00C4\u00C5" +
        "\u00C9\u00E6\u00C6\u00F4\u00F6\u00F2\u00FB\u00F9\u00FF\u00D6\u00DC\u00A2\u00A3\u00A5\u20A7\u0192" +
        "\u00E1\u00ED\u00F3\u00FA\u00F1\u00D1\u00AA\u00BA\u00BF\u2310\u00AC\u00BD\u00BC\u00A1\u00AB\u00BB" +
        "\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255D\u255C\u255B\u2510" +
        "\u2514\u2534\u252C\u251C\u2500\u253C\u255E\u255F\u255A\u2554\u2569\u2566\u2560\u2550\u256C\u2567" +
        "\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256B\u256A\u2518\u250C\u2588\u2584\u258C\u2590\u2580" +
        "\u03B1\u00DF\u0393\u03C0\u03A3\u03C3\u00B5\u03C4\u03A6\u0398\u03A9\u03B4\u221E\u03C6\u03B5\u2229" +
        "\u2261\u00B1\u2265\u2264\u2320\u2321\u00F7\u2248\u00B0\u2219\u00B7\u221A\u207F\u00B2\u25A0\u00A0"

internal fun decodeCp437(bytes: ByteArray): String {
    val text = StringBuilder(bytes.size)
    for (byte in bytes) {
        val value = byte.toInt() and BYTE_MASK
        val isAscii = value < ASCII_END
        when (isAscii) {
            true -> text.append(value.toChar())
            false -> text.append(CP437_HIGH[value - ASCII_END])
        }
    }
    return text.toString()
}

internal fun decodeUtf8OrNull(bytes: ByteArray): String? {
    val text = StringBuilder(bytes.size)
    var index = 0
    while (index < bytes.size) {
        val consumed = appendCodePoint(bytes = bytes, index = index, text = text)
        if (consumed == 0) return null
        index += consumed
    }
    return text.toString()
}

private fun appendCodePoint(bytes: ByteArray, index: Int, text: StringBuilder): Int {
    val lead = bytes[index].toInt() and BYTE_MASK
    val length = sequenceLength(lead)
    val codePoint = codePointOf(bytes = bytes, index = index, length = length)
    if (codePoint < 0) return 0
    appendTo(text = text, codePoint = codePoint)
    return length
}

private fun sequenceLength(lead: Int): Int = sequenceLengths[lead]

private val lengthRanges: List<Pair<IntRange, Int>> = listOf(
    0 until ASCII_END to 1,
    TWO_BYTE_START until THREE_BYTE_START to 2,
    THREE_BYTE_START until FOUR_BYTE_START to 3,
    FOUR_BYTE_START..FOUR_BYTE_END to 4,
)

private val sequenceLengths: IntArray = IntArray(BYTE_MASK + 1) { lead ->
    lengthRanges.firstOrNull { (range, _) -> lead in range }?.second ?: 0
}

private fun codePointOf(bytes: ByteArray, index: Int, length: Int): Int {
    val isComplete = length > 0 && index + length <= bytes.size
    if (!isComplete) return -1
    var codePoint = (bytes[index].toInt() and BYTE_MASK) and leadPayloads[length]
    var isValid = true
    for (next in index + 1 until index + length) {
        val byte = bytes[next].toInt() and BYTE_MASK
        isValid = isValid && byte and CONTINUATION_MASK == CONTINUATION
        codePoint = (codePoint shl SHIFT) or (byte and SIX_BITS)
    }
    val isAllowed =
        isValid &&
            codePoint >= minimums[length] &&
            codePoint <= LAST_CODE_POINT &&
            codePoint !in SURROGATE_START..SURROGATE_END
    return codePoint.takeIf { isAllowed } ?: -1
}

private val leadPayloads: IntArray = intArrayOf(0, BYTE_MASK, TWO_BYTE_PAYLOAD, THREE_BYTE_PAYLOAD, FOUR_BYTE_PAYLOAD)

private val minimums: IntArray = intArrayOf(0, 0, ASCII_END, THREE_BYTE_MINIMUM, FOUR_BYTE_MINIMUM)

private fun appendTo(text: StringBuilder, codePoint: Int) {
    val isBasic = codePoint < FOUR_BYTE_MINIMUM
    when (isBasic) {
        true -> {
            text.append(codePoint.toChar())
        }

        false -> {
            val offset = codePoint - FOUR_BYTE_MINIMUM
            text.append((HIGH_SURROGATE + (offset shr SURROGATE_SHIFT)).toChar())
            text.append((LOW_SURROGATE + (offset and SURROGATE_MASK)).toChar())
        }
    }
}
