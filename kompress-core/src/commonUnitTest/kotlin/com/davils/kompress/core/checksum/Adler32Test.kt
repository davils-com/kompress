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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private const val WIKIPEDIA: Long = 0x11E60398L
private const val LONG_INPUT: Int = 20_000
private const val MAXIMUM_LENGTH: Int = 200
private const val ALL_ONES: Byte = -1
private const val RANGE_OFFSET: Int = 2
private const val RANGE_LENGTH: Int = 9

class Adler32Test : FunSpec({
    context("value") {
        test("is 1 for no bytes") {
            Adler32().value shouldBe 1L
        }

        test("is the known value of Wikipedia") {
            val adler = Adler32()
            adler.update("Wikipedia".encodeToByteArray())
            adler.value shouldBe WIKIPEDIA
        }
    }

    context("update") {
        test("gives the same value byte by byte as in blocks") {
            checkAll(Arb.byteArray(Arb.int(0..MAXIMUM_LENGTH), Arb.byte())) { bytes ->
                val whole = Adler32()
                whole.update(bytes)
                val single = Adler32()
                bytes.forEach { byte -> single.update(byte.toInt()) }
                single.value shouldBe whole.value
            }
        }

        test("reduces long input of high bytes without overflow") {
            val bytes = ByteArray(LONG_INPUT) { ALL_ONES }
            val whole = Adler32()
            whole.update(bytes)
            val single = Adler32()
            bytes.forEach { byte -> single.update(byte.toInt()) }
            single.value shouldBe whole.value
        }

        test("reads only the given range") {
            val bytes = "--Wikipedia--".encodeToByteArray()
            val adler = Adler32()
            adler.update(bytes = bytes, offset = RANGE_OFFSET, length = RANGE_LENGTH)
            adler.value shouldBe WIKIPEDIA
        }
    }

    context("reset") {
        test("starts again from no bytes") {
            val adler = Adler32()
            adler.update("abc".encodeToByteArray())
            adler.reset()
            adler.value shouldBe 1L
        }
    }

    test("toString shows the value") {
        Adler32().toString() shouldBe "Adler32(value=1)"
    }
})
