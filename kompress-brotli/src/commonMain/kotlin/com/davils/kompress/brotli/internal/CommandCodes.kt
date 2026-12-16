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

internal class CommandCodes(private val switch: BlockSwitch, private val codes: Array<PrefixDecoder>) {
    fun decode(reader: BitReader): Int {
        switch.next(reader)
        return codes[switch.current].decode(reader)
    }
}
