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

package com.davils.kompress.tar.internal

import com.davils.kompress.core.CompressionFailure

private const val BYTE_MASK: Int = 0xFF

internal enum class HeaderKind(private val flags: String) {
    File("0\u00007"),
    HardLink("1"),
    SymbolicLink("2"),
    CharacterDevice("3"),
    BlockDevice("4"),
    Directory("5"),
    Fifo("6"),
    LocalAttributes("x"),
    GlobalAttributes("g"),
    LongName("L"),
    LongLinkName("K"),
    ;

    companion object {
        fun of(flag: Byte): HeaderKind {
            val code = flag.toInt() and BYTE_MASK
            return entries.firstOrNull { kind -> code.toChar() in kind.flags }
                ?: refuse(CompressionFailure.Unsupported, "a supported entry type, found type code $code")
        }
    }
}
