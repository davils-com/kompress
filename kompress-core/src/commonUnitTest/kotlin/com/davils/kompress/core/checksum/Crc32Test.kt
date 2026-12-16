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

package com.davils.kompress.core.checksum

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private const val CHECK_VALUE: Long = 0xCBF43926L
private const val MAXIMUM_LENGTH: Int = 200
private const val SIZE: Int = 4
private const val LATE: Int = 3
private const val RANGE_OFFSET: Int = 2
private const val RANGE_LENGTH: Int = 9

class Crc32Test : FunSpec({
    context("value") {
        test("is 0 for no bytes") {
            Crc32().value shouldBe 0L
        }

        test("is the check value of the standard for 123456789") {
            val crc = Crc32()
            crc.update("123456789".encodeToByteArray())
            crc.value shouldBe CHECK_VALUE
        }
    }

    context("update") {
        test("gives the same value byte by byte as in slices of eight") {
            checkAll(Arb.byteArray(Arb.int(0..MAXIMUM_LENGTH), Arb.byte())) { bytes ->
                val whole = Crc32()
                whole.update(bytes)
                val single = Crc32()
                bytes.forEach { byte -> single.update(byte.toInt()) }
                single.value shouldBe whole.value
            }
        }

        test("reads only the given range") {
            val bytes = "xx123456789yy".encodeToByteArray()
            val crc = Crc32()
            crc.update(bytes = bytes, offset = RANGE_OFFSET, length = RANGE_LENGTH)
            crc.value shouldBe CHECK_VALUE
        }

        test("refuses a range outside the bytes") {
            val bytes = ByteArray(SIZE)
            shouldThrow<IndexOutOfBoundsException> { Crc32().update(bytes = bytes, offset = LATE, length = 2) }
            shouldThrow<IndexOutOfBoundsException> { Crc32().update(bytes = bytes, offset = -1, length = 1) }
            shouldThrow<IndexOutOfBoundsException> { Crc32().update(bytes = bytes, offset = 0, length = -1) }
        }
    }

    context("reset") {
        test("starts again from no bytes") {
            val crc = Crc32()
            crc.update("abc".encodeToByteArray())
            crc.reset()
            crc.value shouldBe 0L
        }
    }

    test("toString shows the value") {
        Crc32().toString() shouldBe "Crc32(value=0)"
    }
})
