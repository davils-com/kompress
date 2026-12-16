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

package com.davils.kompress.deflate.fixture

import com.davils.kompress.core.codec.BitWriter
import com.davils.kompress.core.codec.PrefixCodes
import com.davils.kompress.deflate.internal.CODE_LENGTH_SYMBOLS
import com.davils.kompress.deflate.internal.DYNAMIC_BLOCK
import com.davils.kompress.deflate.internal.FIRST_LENGTH_SYMBOL
import com.davils.kompress.deflate.internal.FIXED_BLOCK
import com.davils.kompress.deflate.internal.REPEAT_PREVIOUS
import com.davils.kompress.deflate.internal.codeLengthOrder
import com.davils.kompress.deflate.internal.fixedDistanceCodes
import com.davils.kompress.deflate.internal.fixedDistanceLengths
import com.davils.kompress.deflate.internal.fixedLiteralLengthCodes
import com.davils.kompress.deflate.internal.fixedLiteralLengthLengths
import com.davils.kore.core.annotation.DavilsInternal

private const val BLOCK_TYPE_BITS: Int = 2
private const val COUNT_BITS: Int = 5
private const val CODE_LENGTH_COUNT_BITS: Int = 4
private const val CODE_LENGTH_BITS: Int = 3
private const val PLAIN_LENGTH_BITS: Int = 4

private val plainLengths: IntArray = IntArray(CODE_LENGTH_SYMBOLS) { symbol ->
    when (symbol < REPEAT_PREVIOUS) {
        true -> PLAIN_LENGTH_BITS
        false -> 0
    }
}

private val plainCodes: IntArray = PrefixCodes.codes(plainLengths)

internal fun BitWriter.blockHeader(final: Boolean, type: Int) {
    write(value = finalBitOf(final), count = 1)
    write(value = type, count = BLOCK_TYPE_BITS)
}

internal fun BitWriter.fixedHeader(final: Boolean) {
    blockHeader(final = final, type = FIXED_BLOCK)
}

internal fun BitWriter.fixedLiteral(symbol: Int) {
    write(value = fixedLiteralLengthCodes[symbol], count = fixedLiteralLengthLengths[symbol])
}

internal fun BitWriter.fixedDistance(code: Int) {
    write(value = fixedDistanceCodes[code], count = fixedDistanceLengths[code])
}

internal fun BitWriter.dynamicCounts(final: Boolean, literals: Int, distances: Int, codeLengths: Int) {
    blockHeader(final = final, type = DYNAMIC_BLOCK)
    write(value = literals - FIRST_LENGTH_SYMBOL, count = COUNT_BITS)
    write(value = distances - 1, count = COUNT_BITS)
    write(value = codeLengths - CODE_LENGTH_COUNT_BITS, count = CODE_LENGTH_COUNT_BITS)
}

internal fun BitWriter.codeLengthLengths(lengths: IntArray) {
    codeLengthOrder.forEach { symbol -> write(value = lengths[symbol], count = CODE_LENGTH_BITS) }
}

internal fun BitWriter.dynamicHeader(final: Boolean, literalLengths: IntArray, distanceLengths: IntArray) {
    dynamicCounts(
        final = final,
        literals = literalLengths.size,
        distances = distanceLengths.size,
        codeLengths = CODE_LENGTH_SYMBOLS,
    )
    codeLengthLengths(plainLengths)
    (literalLengths + distanceLengths).forEach { length ->
        write(value = plainCodes[length], count = PLAIN_LENGTH_BITS)
    }
}

internal fun BitWriter.symbol(lengths: IntArray, symbol: Int) {
    write(value = PrefixCodes.codes(lengths)[symbol], count = lengths[symbol])
}

internal fun lengthsOf(size: Int, vararg assigned: Pair<Int, Int>): IntArray {
    val lengths = IntArray(size)
    assigned.forEach { (symbol, length) -> lengths[symbol] = length }
    return lengths
}

private fun finalBitOf(final: Boolean): Int = when (final) {
    true -> 1
    false -> 0
}
