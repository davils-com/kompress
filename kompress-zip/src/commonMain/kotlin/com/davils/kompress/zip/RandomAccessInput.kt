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

package com.davils.kompress.zip

import com.davils.kompress.zip.internal.ByteStringInput
import kotlinx.io.bytestring.ByteString

/**
 * Bytes that can be read at any position, such as a zip archive in memory or an open file.
 *
 * A zip archive is read from its end: the central directory at the end lists the entries, and each entry is read at
 * the position the directory records. The input never changes while an archive reads it; an input whose size or
 * content changes while it is read may make the archive refuse it, but never read outside [size].
 *
 * @since 1.0.0
 */
public interface RandomAccessInput {
    /**
     * The number of bytes of the input.
     *
     * @since 1.0.0
     */
    public val size: Long

    /**
     * Reads up to [length] bytes from position [at] into [into] from index [offset].
     *
     * @param at the position of the first byte, from 0 to [size].
     * @param into receives the bytes.
     * @param offset the first index of [into] to fill.
     * @param length the most bytes to read.
     * @return the number of bytes read, at least 1 when [length] is positive and [at] lies before [size], or -1 when
     *   [at] is [size] or beyond.
     * @throws IndexOutOfBoundsException if [at] is negative or the range lies outside [into].
     * @throws kotlinx.io.IOException if the bytes cannot be read.
     * @since 1.0.0
     */
    public suspend fun read(at: Long, into: ByteArray, offset: Int, length: Int): Int

    /**
     * Creates inputs.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Returns an input over [bytes], which is safe to read from several coroutines at once.
         *
         * @param bytes the bytes.
         * @return the input.
         * @since 1.0.0
         */
        public fun of(bytes: ByteString): RandomAccessInput = ByteStringInput(bytes)
    }
}
