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

package com.davils.kompress.zip.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.codepoints
import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val LONGEST: Int = 64
private const val HEX: Int = 16
private val SURROGATES: IntRange = 0xD800..0xDFFF

private fun hex(text: String): ByteArray {
    val digits = text.split(' ')
    return ByteArray(digits.size) { index -> digits[index].toInt(radix = HEX).toByte() }
}

class NameCodecTest : FunSpec({
    test("decodes every valid UTF-8 string") {
        val scalars = Arb.codepoints().filter { codepoint -> codepoint.value !in SURROGATES }
        checkAll(Arb.string(0..LONGEST, scalars)) { text ->
            decodeUtf8OrNull(text.encodeToByteArray()) shouldBe text
        }
        decodeUtf8OrNull(hex("F0 9F 98 80")) shouldBe "\uD83D\uDE00"
        decodeUtf8OrNull(hex("F4 8F BF BF")) shouldBe "\uDBFF\uDFFF"
        decodeUtf8OrNull(hex("EF BF BF")) shouldBe "\uFFFF"
        decodeUtf8OrNull(hex("C2 80")) shouldBe "\u0080"
    }

    test("refuses overlong, surrogate, out of range and broken sequences") {
        listOf(
            hex("C0 80"),
            hex("C1 BF"),
            hex("E0 80 80"),
            hex("E0 9F BF"),
            hex("ED A0 80"),
            hex("ED BF BF"),
            hex("F0 80 80 80"),
            hex("F4 90 80 80"),
            hex("F5 80 80 80"),
            hex("80"),
            hex("C2"),
            hex("E2 82"),
            hex("C2 41"),
            hex("E2 41 82"),
            hex("FF"),
        ).forEach { sequence -> decodeUtf8OrNull(sequence) shouldBe null }
    }

    test("decodes CP437 with its graphic upper half") {
        decodeCp437(hex("41 80 9B E1 FF")) shouldBe "A\u00C7\u00A2\u00DF\u00A0"
        decodeCp437(ByteArray(0)) shouldBe ""
    }
})
