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

package com.davils.kompress.tar.internal

import com.davils.kompress.core.CompressionFailure

private const val CURRENT_DIRECTORY: String = "./"
private const val MAXIMUM_DECIMAL_DIGITS: Int = 18
private const val FIRST_DIGIT: Char = '0'
private const val LAST_DIGIT: Char = '9'

internal fun utf8(bytes: ByteArray, what: String): String {
    val text = bytes.decodeToString()
    val isExact = text.encodeToByteArray().contentEquals(bytes)
    if (!isExact) refuse(CompressionFailure.Unsupported, "$what in UTF-8")
    return text
}

internal fun cString(block: ByteArray, offset: Int, length: Int): ByteArray {
    var end = offset
    val limit = offset + length
    while (end < limit && block[end] != NUL) end++
    return block.copyOfRange(fromIndex = offset, toIndex = end)
}

internal fun withoutCurrentDirectory(name: String): String {
    var start = 0
    while (name.startsWith(CURRENT_DIRECTORY, startIndex = start)) start += CURRENT_DIRECTORY.length
    return name.substring(start)
}

internal fun decimal(text: String, what: String): Long {
    val isDigits = text.all { character -> character in FIRST_DIGIT..LAST_DIGIT }
    val isValid = text.length in 1..MAXIMUM_DECIMAL_DIGITS && isDigits
    if (!isValid) refuse(CompressionFailure.Corrupt, "a decimal $what of at most $MAXIMUM_DECIMAL_DIGITS digits")
    return text.toLong()
}
