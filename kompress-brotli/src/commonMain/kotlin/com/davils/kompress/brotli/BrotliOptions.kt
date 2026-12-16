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

package com.davils.kompress.brotli

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "options"
private const val DEFAULT_QUALITY: Int = 5
private const val DEFAULT_WINDOW_BITS: Int = 22

/**
 * The settings of Brotli compression: how hard the encoder searches and how far back it may refer.
 *
 * The options only steer compression; decompression reads the window from the stream and bounds it with
 * [com.davils.kompress.core.DecompressionLimits.maximumWindowBytes]. Every quality and window produce a valid stream
 * of RFC 7932, and the same input with the same options gives the same bytes on every platform. The value is
 * immutable and thread safe.
 *
 * @property quality how hard the encoder searches, from [MINIMUM_QUALITY] (fastest) to [MAXIMUM_QUALITY] (smallest
 *   output); 5 by default. Qualities 0 and 1 hash greedily, 2 to 4 follow hash chains, 5 to 9 match lazily and model
 *   the context of literals, 10 and 11 search deepest and also refer to the static dictionary of RFC 7932.
 * @property windowBits the base-2 logarithm of the sliding window, from [MINIMUM_WINDOW_BITS] to
 *   [MAXIMUM_WINDOW_BITS]; 22 by default. The encoder refers at most `2^windowBits - 16` bytes back and holds about
 *   twice the window in memory, so a large window costs memory on both sides: a decoder needs the full window too.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting lies outside its range.
 * @since 1.0.0
 */
public class BrotliOptions(
    public val quality: Int = DEFAULT_QUALITY,
    public val windowBits: Int = DEFAULT_WINDOW_BITS,
) : Validatable {
    init {
        validateOrThrow(SUBJECT)
    }

    /**
     * Checks every setting against its range.
     *
     * @receiver the validation that collects the violations.
     * @since 1.0.0
     */
    override fun ValidationScope.validate() {
        inRange(property = ::quality, value = quality, range = MINIMUM_QUALITY..MAXIMUM_QUALITY)
        inRange(property = ::windowBits, value = windowBits, range = MINIMUM_WINDOW_BITS..MAXIMUM_WINDOW_BITS)
    }

    /**
     * Compares every setting.
     *
     * @param other the other object.
     * @return true if [other] has the same settings.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean =
        other is BrotliOptions && quality == other.quality && windowBits == other.windowBits

    /**
     * Hashes every setting.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = listOf(quality, windowBits).hashCode()

    /**
     * Shows every setting.
     *
     * @return the options as text.
     * @since 1.0.0
     */
    override fun toString(): String = "BrotliOptions(quality=$quality, windowBits=$windowBits)"

    /**
     * The ranges and the default options.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The fastest quality: 0.
         *
         * @since 1.0.0
         */
        public const val MINIMUM_QUALITY: Int = 0

        /**
         * The quality that compresses best: 11.
         *
         * @since 1.0.0
         */
        public const val MAXIMUM_QUALITY: Int = 11

        /**
         * The smallest window: 10 bits, 1,008 bytes.
         *
         * @since 1.0.0
         */
        public const val MINIMUM_WINDOW_BITS: Int = 10

        /**
         * The largest window of RFC 7932: 24 bits, 16 MiB less 16 bytes.
         *
         * @since 1.0.0
         */
        public const val MAXIMUM_WINDOW_BITS: Int = 24

        /**
         * The default options: quality 5 and a window of 22 bits.
         *
         * @since 1.0.0
         */
        public val Default: BrotliOptions = BrotliOptions()
    }
}
