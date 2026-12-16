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

import com.davils.kompress.brotli.internal.BitBuffer
import com.davils.kompress.brotli.internal.EncoderCode
import com.davils.kompress.brotli.internal.LengthCodes
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteString

private const val NIBBLE_BITS: Int = 4
private const val MINIMUM_NIBBLES: Int = 4
private const val NIBBLES_FIELD_BITS: Int = 2
private const val METADATA_NIBBLES: Int = 3
private const val SKIP_BYTES_BITS: Int = 2
private const val BYTE_BITS: Int = 8
private const val POSTFIX_BITS: Int = 2
private const val DIRECT_BITS: Int = 4
private const val MODE_BITS: Int = 2
private const val LITERAL_SYMBOLS: Int = 256
private const val DISTANCE_BASE_SYMBOLS: Int = 16
private const val DISTANCE_SPAN: Int = 48
private const val CATEGORIES: Int = 3
private const val BYTE_MASK: Int = 0xFF
private const val COUNT_SHIFT_BITS: Int = 3

internal class StreamBuilder {
    private val bits = BitBuffer()

    fun bits(value: Int, count: Int): StreamBuilder {
        bits.write(value = value, count = count)
        return this
    }

    fun window16(): StreamBuilder = bits(value = 0, count = 1)

    fun align(): StreamBuilder {
        bits.alignToByte()
        return this
    }

    fun lastEmpty(): StreamBuilder {
        bits(value = 1, count = 1)
        bits(value = 1, count = 1)
        return align()
    }

    fun header(length: Int, isLast: Boolean, isUncompressed: Boolean = false): StreamBuilder {
        val nibbles = maxOf(a = MINIMUM_NIBBLES, b = (bitWidthOf(length - 1) + NIBBLE_BITS - 1) / NIBBLE_BITS)
        bits(value = isLast.compareTo(false), count = 1)
        if (isLast) bits(value = 0, count = 1)
        bits(value = nibbles - MINIMUM_NIBBLES, count = NIBBLES_FIELD_BITS)
        bits(value = length - 1, count = nibbles * NIBBLE_BITS)
        if (!isLast) bits(value = isUncompressed.compareTo(false), count = 1)
        return this
    }

    fun metadata(content: ByteArray, isLast: Boolean = false): StreamBuilder {
        bits(value = isLast.compareTo(false), count = 1)
        if (isLast) bits(value = 0, count = 1)
        bits(value = METADATA_NIBBLES, count = NIBBLES_FIELD_BITS)
        bits(value = 0, count = 1)
        val count = (bitWidthOf(content.size - 1) + BYTE_BITS - 1) / BYTE_BITS
        bits(value = minOf(a = content.size, b = 1) * maxOf(a = count, b = 1), count = SKIP_BYTES_BITS)
        if (content.isNotEmpty()) bits(value = content.size - 1, count = maxOf(a = count, b = 1) * BYTE_BITS)
        align()
        bits.writeBytes(source = content, offset = 0, length = content.size)
        return this
    }

    fun raw(content: ByteArray): StreamBuilder {
        bits.writeBytes(source = content, offset = 0, length = content.size)
        return this
    }

    fun simpleCodes(
        literals: IntArray,
        commands: IntArray,
        distances: IntArray,
        postfixBits: Int = 0,
        directCodes: Int = 0,
    ): Codes {
        repeat(times = CATEGORIES) { bits(value = 0, count = 1) }
        bits(value = postfixBits, count = POSTFIX_BITS)
        bits(value = directCodes shr postfixBits, count = DIRECT_BITS)
        bits(value = 0, count = MODE_BITS)
        bits(value = 0, count = 1)
        bits(value = 0, count = 1)
        val distanceSymbols = DISTANCE_BASE_SYMBOLS + directCodes + (DISTANCE_SPAN shl postfixBits)
        val codes = Codes(
            literal = codeOf(symbols = literals, alphabetSize = LITERAL_SYMBOLS),
            command = codeOf(symbols = commands, alphabetSize = LengthCodes.COMMAND_SYMBOLS),
            distance = codeOf(symbols = distances, alphabetSize = distanceSymbols),
        )
        codes.literal.writeDefinition(bits)
        codes.command.writeDefinition(bits)
        codes.distance.writeDefinition(bits)
        return codes
    }

    fun code(symbols: IntArray, alphabetSize: Int): EncoderCode {
        val code = codeOf(symbols = symbols, alphabetSize = alphabetSize)
        code.writeDefinition(bits)
        return code
    }

    fun count(value: Int): StreamBuilder {
        if (value == 1) return bits(value = 0, count = 1)
        val shift = bitWidthOf(value - 1) - 1
        bits(value = 1, count = 1)
        bits(value = shift, count = COUNT_SHIFT_BITS)
        return bits(value = value - 1 - (1 shl shift), count = shift)
    }

    fun symbol(code: EncoderCode, symbol: Int): StreamBuilder {
        code.write(bits = bits, symbol = symbol)
        return this
    }

    fun command(codes: Codes, insert: Int, copy: Int, isImplicit: Boolean = false): StreamBuilder {
        val insertCode = LengthCodes.insertCodeFor(insert)
        val copyCode = LengthCodes.copyCodeFor(copy)
        val symbol = commandOf(insert = insert, copy = copy, isImplicit = isImplicit)
        symbol(code = codes.command, symbol = symbol)
        bits(value = insert - LengthCodes.insertBase(insertCode), count = LengthCodes.insertExtra(insertCode))
        bits(value = copy - LengthCodes.copyBase(copyCode), count = LengthCodes.copyExtra(copyCode))
        return this
    }

    fun literals(codes: Codes, text: String): StreamBuilder {
        for (byte in text.encodeToByteArray()) symbol(code = codes.literal, symbol = byte.toInt() and BYTE_MASK)
        return this
    }

    fun distance(codes: Codes, symbol: Int, extra: Int = 0, extraBits: Int = 0): StreamBuilder {
        symbol(code = codes.distance, symbol = symbol)
        return bits(value = extra, count = extraBits)
    }

    fun build(): ByteString {
        bits.alignToByte()
        val buffer = Buffer()
        bits.drainTo(buffer)
        return buffer.readByteString()
    }

    class Codes(val literal: EncoderCode, val command: EncoderCode, val distance: EncoderCode)

    private fun codeOf(symbols: IntArray, alphabetSize: Int): EncoderCode {
        val histogram = IntArray(alphabetSize)
        for (symbol in symbols) histogram[symbol] += 1
        return EncoderCode.of(histogram = histogram, alphabetSize = alphabetSize)
    }

    private fun bitWidthOf(value: Int): Int = Int.SIZE_BITS - value.countLeadingZeroBits()

    companion object {
        fun opened(length: Int, isLast: Boolean): StreamBuilder {
            val builder = StreamBuilder()
            builder.window16()
            return builder.header(length = length, isLast = isLast)
        }

        fun commandOf(insert: Int, copy: Int, isImplicit: Boolean = false): Int = LengthCodes.commandSymbol(
            insertCode = LengthCodes.insertCodeFor(insert),
            copyCode = LengthCodes.copyCodeFor(copy),
            implicitDistance = isImplicit,
        )

        fun literalsOf(text: String): IntArray {
            val bytes = text.encodeToByteArray()
            return IntArray(bytes.size) { index -> bytes[index].toInt() and BYTE_MASK }
        }
    }
}

internal fun stream(content: StreamBuilder.() -> Unit): ByteString {
    val builder = StreamBuilder()
    builder.content()
    return builder.build()
}
