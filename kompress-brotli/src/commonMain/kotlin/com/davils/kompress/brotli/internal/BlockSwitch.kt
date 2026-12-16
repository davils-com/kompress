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

package com.davils.kompress.brotli.internal

import com.davils.kompress.core.codec.BitReader
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kore.core.annotation.DavilsInternal

private const val TYPE_OFFSET: Int = 2
private const val REPEAT_PREVIOUS_TYPE: Int = 0

internal class BlockSwitch private constructor(
    private val types: Int,
    private val typeCode: PrefixDecoder,
    private val countCode: PrefixDecoder,
    private var remaining: Int,
) {
    var current: Int = 0
        private set
    private var previous: Int = 1

    val count: Int get() = types

    fun next(reader: BitReader) {
        if (remaining == 0) switch(reader)
        remaining -= 1
    }

    private fun switch(reader: BitReader) {
        if (types == 1) {
            remaining = Int.MAX_VALUE
            return
        }
        val type = typeOf(typeCode.decode(reader))
        previous = current
        current = type
        remaining = readBlockCount(reader = reader, code = countCode)
    }

    private fun typeOf(symbol: Int): Int {
        if (symbol >= TYPE_OFFSET) return symbol - TYPE_OFFSET
        return when (symbol == REPEAT_PREVIOUS_TYPE) {
            true -> previous
            false -> (current + 1) % types
        }
    }

    companion object {
        fun read(codes: PrefixCodeReader, reader: BitReader): BlockSwitch {
            val types = codes.readCount()
            if (types == 1) {
                val none = PrefixDecoder.single(0)
                return BlockSwitch(types = 1, typeCode = none, countCode = none, remaining = Int.MAX_VALUE)
            }
            val typeCode = codes.readCode(types + TYPE_OFFSET)
            val countCode = codes.readCode(LengthCodes.BLOCK_COUNT_SYMBOLS)
            val count = readBlockCount(reader = reader, code = countCode)
            return BlockSwitch(types = types, typeCode = typeCode, countCode = countCode, remaining = count)
        }

        private fun readBlockCount(reader: BitReader, code: PrefixDecoder): Int {
            val symbol = code.decode(reader)
            return LengthCodes.blockCountBase(symbol) + reader.read(LengthCodes.blockCountExtra(symbol))
        }
    }
}
