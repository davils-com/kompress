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

package com.davils.kompress.core

/**
 * A suspending source of bytes, such as a file of a katalog disk, a network channel or the content of an archive
 * entry.
 *
 * @since 1.0.0
 */
public fun interface ByteInput {
    /**
     * Reads at most [length] bytes into [into] from [offset], suspending until at least one byte is there or the input
     * ended.
     *
     * @param into receives the bytes.
     * @param offset the first index of [into] to fill.
     * @param length the most bytes to read, at least 1.
     * @return how many bytes were read, at least 1, or -1 at the end of the input.
     * @since 1.0.0
     */
    public suspend fun read(into: ByteArray, offset: Int, length: Int): Int
}
