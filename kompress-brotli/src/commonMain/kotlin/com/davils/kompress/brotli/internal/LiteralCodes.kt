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
import com.davils.kompress.core.codec.PrefixDecoder
import com.davils.kore.core.annotation.DavilsInternal

private const val CONTEXT_BITS: Int = 6

internal class LiteralCodes(
    private val switch: BlockSwitch,
    private val modes: IntArray,
    private val map: IntArray,
    private val codes: Array<PrefixDecoder>,
) {
    fun decode(reader: BitReader, last: Int, secondLast: Int): Int {
        switch.next(reader)
        val type = switch.current
        val context = ContextLookup.id(mode = modes[type], last = last, secondLast = secondLast)
        return codes[map[(type shl CONTEXT_BITS) + context]].decode(reader)
    }
}
