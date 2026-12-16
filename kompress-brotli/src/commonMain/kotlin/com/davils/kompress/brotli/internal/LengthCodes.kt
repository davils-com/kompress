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

private const val CELL_SHIFT: Int = 6
private const val CODE_SHIFT: Int = 3
private const val CODE_MASK: Int = 7
private const val GROUP: Int = 8
private const val GROUPS: Int = 3
private const val IMPLICIT_CELLS: Int = 2
private const val IMPLICIT_COPY_CODES: Int = 16

internal object LengthCodes {
    const val COMMAND_SYMBOLS: Int = 704
    const val BLOCK_COUNT_SYMBOLS: Int = 26
    const val LENGTH_CODES: Int = 24

    private val INSERT_BASE: IntArray = intArrayOf(
        0, 1, 2, 3, 4, 5, 6, 8, 10, 14, 18, 26, 34, 50, 66, 98, 130, 194, 322, 578, 1_090, 2_114, 6_210, 22_594,
    )
    private val INSERT_EXTRA: IntArray = intArrayOf(
        0, 0, 0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 7, 8, 9, 10, 12, 14, 24,
    )
    private val COPY_BASE: IntArray = intArrayOf(
        2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 14, 18, 22, 30, 38, 54, 70, 102, 134, 198, 326, 582, 1_094, 2_118,
    )
    private val COPY_EXTRA: IntArray = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 7, 8, 9, 10, 24,
    )
    private val BLOCK_COUNT_BASE: IntArray = intArrayOf(
        1, 5, 9, 13, 17, 25, 33, 41, 49, 65, 81, 97, 113, 145, 177, 209, 241, 305, 369, 497, 753, 1_265, 2_289,
        4_337, 8_433, 16_625,
    )
    private val BLOCK_COUNT_EXTRA: IntArray = intArrayOf(
        2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 6, 6, 7, 8, 9, 10, 11, 12, 13, 24,
    )
    private val CELL_INSERT: IntArray = intArrayOf(0, 0, 0, 0, 8, 8, 0, 16, 8, 16, 16)
    private val CELL_COPY: IntArray = intArrayOf(0, 8, 0, 8, 0, 8, 16, 0, 16, 8, 16)
    private val EXPLICIT_CELLS: IntArray = intArrayOf(2, 3, 6, 4, 5, 8, 7, 9, 10)

    fun insertBase(code: Int): Int = INSERT_BASE[code]

    fun insertExtra(code: Int): Int = INSERT_EXTRA[code]

    fun copyBase(code: Int): Int = COPY_BASE[code]

    fun copyExtra(code: Int): Int = COPY_EXTRA[code]

    fun blockCountBase(code: Int): Int = BLOCK_COUNT_BASE[code]

    fun blockCountExtra(code: Int): Int = BLOCK_COUNT_EXTRA[code]

    fun insertCodeOf(symbol: Int): Int = CELL_INSERT[symbol ushr CELL_SHIFT] + ((symbol ushr CODE_SHIFT) and CODE_MASK)

    fun copyCodeOf(symbol: Int): Int = CELL_COPY[symbol ushr CELL_SHIFT] + (symbol and CODE_MASK)

    fun isImplicitDistance(symbol: Int): Boolean = symbol ushr CELL_SHIFT < IMPLICIT_CELLS

    fun insertCodeFor(length: Int): Int = codeFor(bases = INSERT_BASE, value = length)

    fun copyCodeFor(length: Int): Int = codeFor(bases = COPY_BASE, value = length)

    fun commandSymbol(insertCode: Int, copyCode: Int, implicitDistance: Boolean): Int {
        val low = ((insertCode and CODE_MASK) shl CODE_SHIFT) or (copyCode and CODE_MASK)
        val isImplicit = implicitDistance && insertCode < GROUP && copyCode < IMPLICIT_COPY_CODES
        if (isImplicit) return (copyCode / GROUP shl CELL_SHIFT) or low
        val cell = EXPLICIT_CELLS[insertCode / GROUP * GROUPS + copyCode / GROUP]
        return (cell shl CELL_SHIFT) or low
    }

    fun usesImplicitDistance(insertCode: Int, copyCode: Int): Boolean =
        insertCode < GROUP && copyCode < IMPLICIT_COPY_CODES

    private fun codeFor(bases: IntArray, value: Int): Int {
        var code = 0
        while (code + 1 < bases.size && bases[code + 1] <= value) code += 1
        return code
    }
}
