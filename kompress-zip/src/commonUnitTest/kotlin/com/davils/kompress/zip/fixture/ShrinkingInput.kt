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

package com.davils.kompress.zip.fixture

import com.davils.kompress.zip.RandomAccessInput
import kotlinx.io.bytestring.ByteString

internal class ShrinkingInput(bytes: ByteString) : RandomAccessInput {
    private val input = RandomAccessInput.of(bytes)
    var isShrunk: Boolean = false

    override val size: Long get() = input.size

    override suspend fun read(at: Long, into: ByteArray, offset: Int, length: Int): Int {
        if (isShrunk) return -1
        return input.read(at = at, into = into, offset = offset, length = length)
    }
}
