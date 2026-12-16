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

private const val LITERAL_SYMBOLS: Int = 256
private const val DISTANCE_SYMBOLS: Int = 64
private const val MODES: Int = 4
private const val CATEGORIES: Int = 3
private const val BYTE_MASK: Int = 0xFF
private const val TRAILING_COPY_CODE: Int = 2
private const val POSTFIX_BITS: Int = 2
private const val DIRECT_BITS: Int = 4
private const val MODE_BITS: Int = 2
private const val COUNT_SHIFT_BITS: Int = 3
private const val RLE_FIELD_BITS: Int = 4
private const val MOVE_TO_FRONT_SIZE: Int = 256
private const val DISTANCE_OFFSET: Int = 3
private const val NO_DISTANCE: Int = -1
private const val MAXIMUM_RLE: Int = 6

internal class MetaBlockWriter(
    private val finder: MatchFinder,
    private val commands: Commands,
    private val windowSize: Int,
    private val maximumTrees: Int,
) {
    private val count = commands.size
    private val symbols = IntArray(count)
    private val distanceSymbols = IntArray(count)
    private val distanceExtras = IntArray(count)
    private val distanceExtraBits = IntArray(count)
    private val commandHistogram = IntArray(LengthCodes.COMMAND_SYMBOLS)
    private val distanceHistogram = IntArray(DISTANCE_SYMBOLS)
    private val isModeled = maximumTrees > 1
    private val literalHistograms: Array<Array<IntArray>> =
        Array(modesOf(isModeled)) { Array(ContextLookup.CONTEXTS) { IntArray(LITERAL_SYMBOLS) } }

    fun write(bits: BitBuffer, ring: DistanceRing) {
        prepare(ring)
        val model = when (isModeled) {
            true -> LiteralModel.choose(histograms = literalHistograms, maximumTrees = maximumTrees)
            false -> LiteralModel.single()
        }
        val literalCodes = literalCodesOf(model)
        val commandCode = EncoderCode.of(histogram = commandHistogram, alphabetSize = LengthCodes.COMMAND_SYMBOLS)
        val distanceCode = EncoderCode.of(histogram = distanceHistogram, alphabetSize = DISTANCE_SYMBOLS)
        repeat(CATEGORIES) { bits.write(value = 0, count = 1) }
        bits.write(value = 0, count = POSTFIX_BITS)
        bits.write(value = 0, count = DIRECT_BITS)
        bits.write(value = model.mode, count = MODE_BITS)
        writeCount(bits = bits, value = model.trees)
        if (model.trees > 1) writeContextMap(bits = bits, map = model.map, trees = model.trees)
        writeCount(bits = bits, value = 1)
        for (code in literalCodes) code.writeDefinition(bits)
        commandCode.writeDefinition(bits)
        distanceCode.writeDefinition(bits)
        writeCommands(
            bits = bits,
            model = model,
            codes = WriterCodes(literals = literalCodes, command = commandCode, distance = distanceCode),
        )
    }

    private fun prepare(ring: DistanceRing) {
        var position = finder.blockStart
        for (index in 0 until count) {
            val insert = commands.insert(index)
            for (literal in position until position + insert) countLiteral(literal)
            position += insert
            val insertCode = LengthCodes.insertCodeFor(insert)
            distanceSymbols[index] = NO_DISTANCE
            if (commands.distance(index) == 0) {
                symbols[index] = LengthCodes.commandSymbol(
                    insertCode = insertCode,
                    copyCode = TRAILING_COPY_CODE,
                    implicitDistance = true,
                )
            }
            if (commands.distance(index) != 0) {
                prepareCopy(
                    index = index,
                    insertCode = insertCode,
                    position = position,
                    ring = ring,
                )
            }
            position += commands.output(index)
            commandHistogram[symbols[index]] += 1
        }
    }

    private fun prepareCopy(index: Int, insertCode: Int, position: Int, ring: DistanceRing) {
        val distance = commands.distance(index)
        val copyCode = LengthCodes.copyCodeFor(commands.copy(index))
        val limit = minOf(a = windowSize.toLong(), b = finder.base + position).toInt()
        val code = ring.codeOf(distance)
        val isImplicit = code == 0 && LengthCodes.usesImplicitDistance(insertCode = insertCode, copyCode = copyCode)
        symbols[index] = LengthCodes.commandSymbol(
            insertCode = insertCode,
            copyCode = copyCode,
            implicitDistance = isImplicit,
        )
        if (distance <= limit && code != 0) ring.push(distance)
        if (isImplicit) return
        val isShort = code < DistanceCodes.SHORT_CODES
        val symbol = when (isShort) {
            true -> code
            false -> explicitSymbol(distance)
        }
        distanceSymbols[index] = symbol
        if (!isShort) {
            val shifted = distance + DISTANCE_OFFSET
            val extraBits = log2Floor(shifted) - 1
            val prefix = (shifted ushr extraBits) and 1
            distanceExtras[index] = shifted - (2 + prefix shl extraBits)
            distanceExtraBits[index] = extraBits
        }
        distanceHistogram[symbol] += 1
    }

    private fun explicitSymbol(distance: Int): Int {
        val shifted = distance + DISTANCE_OFFSET
        val extraBits = log2Floor(shifted) - 1
        val prefix = (shifted ushr extraBits) and 1
        return DistanceCodes.SHORT_CODES + 2 * (extraBits - 1) + prefix
    }

    private fun countLiteral(position: Int) {
        val value = byteAt(position)
        val last = byteAt(position - 1)
        val secondLast = byteAt(position - 2)
        for (mode in literalHistograms.indices) {
            literalHistograms[mode][ContextLookup.id(mode = mode, last = last, secondLast = secondLast)][value] += 1
        }
    }

    private fun byteAt(position: Int): Int {
        if (position < 0) return 0
        return finder.data[position].toInt() and BYTE_MASK
    }

    private fun literalCodesOf(model: LiteralModel): List<EncoderCode> {
        val histograms = Array(model.trees) { IntArray(LITERAL_SYMBOLS) }
        val source = literalHistograms[minOf(a = model.mode, b = literalHistograms.size - 1)]
        for (context in 0 until ContextLookup.CONTEXTS) {
            val target = histograms[model.map[context]]
            val counts = source[context]
            for (symbol in 0 until LITERAL_SYMBOLS) target[symbol] += counts[symbol]
        }
        return histograms.map { histogram -> EncoderCode.of(histogram = histogram, alphabetSize = LITERAL_SYMBOLS) }
    }

    private fun writeCommands(bits: BitBuffer, model: LiteralModel, codes: WriterCodes) {
        var position = finder.blockStart
        for (index in 0 until count) {
            val insert = commands.insert(index)
            val insertCode = LengthCodes.insertCodeFor(insert)
            codes.command.write(bits = bits, symbol = symbols[index])
            bits.write(value = insert - LengthCodes.insertBase(insertCode), count = LengthCodes.insertExtra(insertCode))
            val copy = commands.copy(index).takeIf { commands.distance(index) != 0 } ?: LengthCodes.copyBase(
                TRAILING_COPY_CODE,
            )
            val copyCode = LengthCodes.copyCodeFor(copy)
            bits.write(value = copy - LengthCodes.copyBase(copyCode), count = LengthCodes.copyExtra(copyCode))
            for (literal in position until position + insert) {
                val context = ContextLookup.id(
                    mode = model.mode,
                    last = byteAt(literal - 1),
                    secondLast = byteAt(literal - 2),
                )
                codes.literals[model.map[context]].write(bits = bits, symbol = byteAt(literal))
            }
            position += insert + commands.output(index)
            val symbol = distanceSymbols[index]
            if (symbol != NO_DISTANCE) {
                codes.distance.write(bits = bits, symbol = symbol)
                bits.write(value = distanceExtras[index], count = distanceExtraBits[index])
            }
        }
    }

    private class WriterCodes(val literals: List<EncoderCode>, val command: EncoderCode, val distance: EncoderCode)

    companion object {
        private fun modesOf(isModeled: Boolean): Int = when (isModeled) {
            true -> MODES
            false -> 1
        }

        fun writeCount(bits: BitBuffer, value: Int) {
            if (value == 1) {
                bits.write(value = 0, count = 1)
                return
            }
            val shift = log2Floor(value - 1)
            bits.write(value = 1, count = 1)
            bits.write(value = shift, count = COUNT_SHIFT_BITS)
            bits.write(value = value - 1 - (1 shl shift), count = shift)
        }

        fun writeContextMap(bits: BitBuffer, map: IntArray, trees: Int) {
            val indices = moveToFront(map)
            val runBits = longestZeroRunBits(indices)
            val symbols = IntArray(indices.size)
            val extras = IntArray(indices.size)
            var size = 0
            var index = 0
            while (index < indices.size) {
                var run = 0
                while (index + run < indices.size && indices[index + run] == 0) run += 1
                if (run == 0) {
                    symbols[size] = indices[index] + runBits
                    size += 1
                    index += 1
                    continue
                }
                index += run
                while (run > 0) {
                    val prefix = minOf(a = log2Floor(run), b = runBits)
                    val taken = minOf(a = run, b = (2 shl prefix) - 1)
                    symbols[size] = prefix
                    extras[size] = taken - (1 shl prefix)
                    size += 1
                    run -= taken
                }
            }
            val histogram = IntArray(trees + runBits)
            for (entry in 0 until size) histogram[symbols[entry]] += 1
            val code = EncoderCode.of(histogram = histogram, alphabetSize = trees + runBits)
            bits.write(value = 1, count = 1)
            bits.write(value = runBits - 1, count = RLE_FIELD_BITS)
            code.writeDefinition(bits)
            for (entry in 0 until size) {
                code.write(bits = bits, symbol = symbols[entry])
                bits.write(value = extras[entry], count = symbols[entry].takeIf { symbol -> symbol <= runBits } ?: 0)
            }
            bits.write(value = 1, count = 1)
        }

        private fun moveToFront(map: IntArray): IntArray {
            val order = IntArray(MOVE_TO_FRONT_SIZE) { value -> value }
            return IntArray(map.size) { index ->
                val value = map[index]
                var position = 0
                while (order[position] != value) position += 1
                order.copyInto(destination = order, destinationOffset = 1, startIndex = 0, endIndex = position)
                order[0] = value
                position
            }
        }

        private fun longestZeroRunBits(indices: IntArray): Int {
            var longest = 0
            var run = 0
            for (value in indices) {
                run = (run + 1).takeIf { value == 0 } ?: 0
                longest = maxOf(a = longest, b = run)
            }
            return minOf(a = log2Floor(maxOf(a = longest, b = 2)), b = MAXIMUM_RLE)
        }
    }
}
