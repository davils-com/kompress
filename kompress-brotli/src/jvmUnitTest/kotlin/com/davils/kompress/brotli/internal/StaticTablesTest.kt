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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.security.MessageDigest

private const val DICTIONARY_SHA_256: String = "20e42eb1b511c21806d4d227d07e5dd06877d8ce7b3a817f378f313653f35c70"
private const val CONTEXT_TABLE_SHA_256: String = "0e4abc034ef46244934d117f15876cd477d0fb2ac94a023093338e72e37f7ad9"
private const val HEX_DIGITS: String = "0123456789abcdef"
private const val NIBBLE_SHIFT: Int = 4
private const val NIBBLE_MASK: Int = 0x0F

class StaticTablesTest : FunSpec({
    test("the static dictionary is the one of RFC 7932 appendix A") {
        val bytes = StaticDictionary.bytes()
        bytes.size shouldBe StaticDictionary.SIZE
        sha256(bytes) shouldBe DICTIONARY_SHA_256
    }

    test("the context lookup table is the one of RFC 7932 section 7.1 and the reference decoder") {
        val table = ContextLookup.table()
        sha256(ByteArray(table.size) { index -> table[index].toByte() }) shouldBe CONTEXT_TABLE_SHA_256
    }
})

private fun sha256(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val text = StringBuilder()
    for (byte in digest) {
        val value = byte.toInt()
        text.append(HEX_DIGITS[(value shr NIBBLE_SHIFT) and NIBBLE_MASK]).append(HEX_DIGITS[value and NIBBLE_MASK])
    }
    return text.toString()
}
