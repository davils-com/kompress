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
import com.davils.kore.core.annotation.DavilsInternal

private const val POSTFIX_BITS: Int = 2
private const val DIRECT_BITS: Int = 4
private const val MODE_BITS: Int = 2
private const val LITERAL_SYMBOLS: Int = 256
private const val DISTANCE_CONTEXTS: Int = 4

internal class MetaBlockCodes(val literals: LiteralCodes, val commands: CommandCodes, val distances: DistanceCodes) {
    companion object {
        fun read(reader: BitReader): MetaBlockCodes {
            val prefix = PrefixCodeReader(reader)
            val literalSwitch = BlockSwitch.read(codes = prefix, reader = reader)
            val commandSwitch = BlockSwitch.read(codes = prefix, reader = reader)
            val distanceSwitch = BlockSwitch.read(codes = prefix, reader = reader)
            val postfixBits = reader.read(POSTFIX_BITS)
            val directCodes = reader.read(DIRECT_BITS) shl postfixBits
            val modes = IntArray(literalSwitch.count) { reader.read(MODE_BITS) }
            val literalTrees = prefix.readCount()
            val literalMap = prefix.readContextMap(
                size = ContextLookup.CONTEXTS * literalSwitch.count,
                trees = literalTrees,
            )
            val distanceTrees = prefix.readCount()
            val distanceMap = prefix.readContextMap(
                size = DISTANCE_CONTEXTS * distanceSwitch.count,
                trees = distanceTrees,
            )
            val literalCodes = Array(literalTrees) { prefix.readCode(LITERAL_SYMBOLS) }
            val commandCodes = Array(commandSwitch.count) { prefix.readCode(LengthCodes.COMMAND_SYMBOLS) }
            val distanceAlphabet = DistanceCodes.alphabetSize(postfixBits = postfixBits, directCodes = directCodes)
            val distanceCodes = Array(distanceTrees) { prefix.readCode(distanceAlphabet) }
            return MetaBlockCodes(
                literals = LiteralCodes(switch = literalSwitch, modes = modes, map = literalMap, codes = literalCodes),
                commands = CommandCodes(switch = commandSwitch, codes = commandCodes),
                distances = DistanceCodes(
                    switch = distanceSwitch,
                    postfixBits = postfixBits,
                    directCodes = directCodes,
                    map = distanceMap,
                    codes = distanceCodes,
                ),
            )
        }
    }
}
