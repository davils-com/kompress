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

package com.davils.kompress.core.codec

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.pair
import io.kotest.property.checkAll
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

private const val BYTE_A: Int = 0xA5
private const val BYTE_B: Int = 0x3C
private const val BYTE_C: Int = 0x07
private const val ALL_ONES: Int = 0xFF
private const val MAXIMUM_FIELDS: Int = 50
private const val WIDE: Int = 32
private const val NIBBLE: Int = 4
private const val NIBBLE_MASK: Int = 0xF
private const val BYTE: Int = 8
private const val SIX: Int = 6
private const val THREE: Int = 3
private const val TWELVE: Int = 12
private const val SIXTEEN: Int = 16
private const val FIVE_ONES: Int = 0x1F
private val counted: List<Byte> = listOf(1, 2, 3, 4)

private fun bufferOf(vararg bytes: Int): Buffer {
    val buffer = Buffer()
    bytes.forEach { byte -> buffer.writeByte(byte.toByte()) }
    return buffer
}

class BitStreamTest : FunSpec({
    context("BitReader") {
        test("reads the lowest bit of a byte first") {
            val reader = BitReader(bufferOf(BYTE_A))
            reader.readBit() shouldBe true
            reader.readBit() shouldBe false
            reader.read(SIX) shouldBe (BYTE_A ushr 2)
            reader.bytesRead shouldBe 1L
        }

        test("reads a field across bytes") {
            val reader = BitReader(bufferOf(BYTE_A, BYTE_B))
            reader.read(NIBBLE) shouldBe (BYTE_A and NIBBLE_MASK)
            reader.read(BYTE) shouldBe (((BYTE_B and NIBBLE_MASK) shl NIBBLE) or (BYTE_A ushr NIBBLE))
            reader.bitsAvailable shouldBe NIBBLE
        }

        test("peeks zero bits past the end but refuses to skip them") {
            val reader = BitReader(bufferOf(1))
            reader.peek(TWELVE) shouldBe 1
            val failure = shouldThrow<CompressionException> { reader.skip(TWELVE) }
            failure.failure shouldBe CompressionFailure.Truncated
        }

        test("aligns to the next byte and reads whole bytes") {
            val reader = BitReader(bufferOf(ALL_ONES, 1, 2, 3, 4))
            reader.read(THREE)
            reader.alignToByte() shouldBe FIVE_ONES
            reader.peek(SIXTEEN)
            val target = ByteArray(counted.size)
            reader.readAlignedBytes(target = target, offset = 0, length = counted.size)
            target.toList() shouldBe counted
            reader.isExhausted() shouldBe true
        }

        test("refuses aligned bytes beyond the end") {
            val reader = BitReader(bufferOf(1))
            val failure = shouldThrow<CompressionException> {
                reader.readAlignedBytes(target = ByteArray(2), offset = 0, length = 2)
            }
            failure.failure shouldBe CompressionFailure.Truncated
        }

        test("hands back whole bytes pulled ahead") {
            val reader = BitReader(bufferOf(BYTE_A, BYTE_B, BYTE_C))
            reader.peek(SIXTEEN)
            reader.takeUnreadBytes().toList() shouldBe listOf(BYTE_A.toByte(), BYTE_B.toByte())
            reader.bytesRead shouldBe 0L
            reader.isExhausted() shouldBe false
        }

        test("refuses a peek of more than 32 bits") {
            shouldThrow<IllegalArgumentException> { BitReader(Buffer()).peek(WIDE + 1) }
            shouldThrow<IllegalArgumentException> { BitReader(Buffer()).skip(-1) }
        }

        test("refuses aligned work off a byte boundary") {
            val reader = BitReader(bufferOf(1, 2))
            reader.read(1)
            shouldThrow<IllegalStateException> { reader.takeUnreadBytes() }
            shouldThrow<IllegalStateException> {
                reader.readAlignedBytes(target = ByteArray(1), offset = 0, length = 1)
            }
        }
    }

    context("BitWriter") {
        test("writes what BitReader reads") {
            val fields = Arb.list(Arb.pair(k = Arb.int(0..WIDE), v = Arb.int()), 0..MAXIMUM_FIELDS)
            checkAll(fields) { written ->
                val buffer = Buffer()
                val writer = BitWriter(buffer)
                written.forEach { [width, value] -> writer.write(value = value, count = width) }
                writer.alignToByte()
                val reader = BitReader(buffer)
                written.forEach { [width, value] ->
                    val mask = ((1L shl width) - 1L).toInt()
                    reader.read(width) shouldBe (value and mask)
                }
            }
        }

        test("pads with zero bits and writes aligned bytes") {
            val buffer = Buffer()
            val writer = BitWriter(buffer)
            writer.write(value = 1, count = 1)
            writer.pendingBits shouldBe 1
            writer.alignToByte()
            writer.alignToByte()
            writer.writeAlignedBytes(source = counted.toByteArray(), offset = 1, length = 2)
            writer.bytesWritten shouldBe counted.size - 1L
            buffer.readByteArray().toList() shouldBe listOf<Byte>(1, 2, counted[2])
        }

        test("refuses more than 32 bits and aligned bytes off a byte boundary") {
            val writer = BitWriter(Buffer())
            shouldThrow<IllegalArgumentException> { writer.write(value = 0, count = WIDE + 1) }
            writer.write(value = 1, count = THREE)
            shouldThrow<IllegalStateException> {
                writer.writeAlignedBytes(source = ByteArray(1), offset = 0, length = 1)
            }
        }
    }
})
