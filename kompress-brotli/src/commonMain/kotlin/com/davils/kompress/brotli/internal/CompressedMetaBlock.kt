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

internal class CompressedMetaBlock(
    private val reader: BitReader,
    private val window: OutputWindow,
    private val ring: DistanceRing,
    private val codes: MetaBlockCodes,
    length: Int,
    private val onEmptyWord: () -> Unit,
) {
    private var remaining: Int = length
    private var phase: Phase = Phase.Command
    private var pendingLiterals: Int = 0
    private var pendingCopy: Int = 0
    private var copyLength: Int = 0
    private var distance: Int = 0
    private var isImplicitDistance: Boolean = false
    private val word: ByteArray = ByteArray(Transforms.MAXIMUM_LENGTH)
    private var wordLength: Int = 0
    private var wordPosition: Int = 0

    var isFinished: Boolean = false
        private set

    fun run(budget: Int): Int {
        var done = 0
        while (done < budget && !isFinished) done += step(budget - done)
        return done
    }

    private fun step(budget: Int): Int = when (phase) {
        Phase.Command -> {
            readCommand()
            0
        }

        Phase.Literals -> {
            literals(budget)
        }

        Phase.Copy -> {
            copy(budget)
        }

        Phase.Word -> {
            word(budget)
        }
    }

    private fun readCommand() {
        if (remaining == 0) {
            isFinished = true
            return
        }
        val symbol = codes.commands.decode(reader)
        val insertCode = LengthCodes.insertCodeOf(symbol)
        val copyCode = LengthCodes.copyCodeOf(symbol)
        val insertLength = LengthCodes.insertBase(insertCode) + reader.read(LengthCodes.insertExtra(insertCode))
        copyLength = LengthCodes.copyBase(copyCode) + reader.read(LengthCodes.copyExtra(copyCode))
        isImplicitDistance = LengthCodes.isImplicitDistance(symbol)
        corruptIf(insertLength > remaining, "literals within the length of the meta-block")
        pendingLiterals = insertLength
        phase = Phase.Literals
        if (insertLength == 0) afterLiterals()
    }

    private fun literals(budget: Int): Int {
        val count = minOf(a = budget, b = pendingLiterals)
        repeat(count) {
            window.put(codes.literals.decode(reader = reader, last = window.last(), secondLast = window.secondLast()))
        }
        pendingLiterals -= count
        remaining -= count
        if (pendingLiterals == 0) afterLiterals()
        return count
    }

    private fun afterLiterals() {
        if (remaining == 0) {
            isFinished = true
            return
        }
        val code = when (isImplicitDistance) {
            true -> 0
            false -> codes.distances.readCode(reader = reader, copyLength = copyLength)
        }
        val value = codes.distances.valueOf(code = code, reader = reader, ring = ring)
        val limit = window.distanceLimit()
        if (value > limit) {
            startWord(value - limit - 1)
            return
        }
        corruptIf(copyLength > remaining, "a copy within the length of the meta-block")
        if (code != 0) ring.push(value)
        distance = value
        pendingCopy = copyLength
        phase = Phase.Copy
    }

    private fun startWord(wordId: Int) {
        val isWordLength = copyLength in StaticDictionary.MINIMUM_WORD_LENGTH..StaticDictionary.MAXIMUM_WORD_LENGTH
        corruptIf(!isWordLength, "a distance within the window or a dictionary word of 4 to 24 bytes")
        val bits = StaticDictionary.sizeBits(copyLength)
        val index = wordId and (1 shl bits) - 1
        val transform = wordId ushr bits
        corruptIf(transform >= Transforms.COUNT, "a transform of the static dictionary")
        wordLength = Transforms.apply(
            id = transform,
            word = StaticDictionary.offset(copyLength) + index * copyLength,
            length = copyLength,
            target = word,
        )
        corruptIf(wordLength > remaining, "a dictionary word within the length of the meta-block")
        wordPosition = 0
        phase = Phase.Word
    }

    private fun copy(budget: Int): Int {
        val count = minOf(a = budget, b = pendingCopy)
        window.copy(distance = distance, length = count)
        pendingCopy -= count
        remaining -= count
        if (pendingCopy == 0) phase = Phase.Command
        return count
    }

    private fun word(budget: Int): Int {
        val count = minOf(a = budget, b = wordLength - wordPosition)
        window.putAll(source = word, offset = wordPosition, length = count)
        wordPosition += count
        remaining -= count
        if (wordPosition == wordLength) phase = Phase.Command
        if (count == 0) onEmptyWord()
        return maxOf(a = count, b = 1)
    }

    private enum class Phase {
        Command,
        Literals,
        Copy,
        Word,
    }
}
