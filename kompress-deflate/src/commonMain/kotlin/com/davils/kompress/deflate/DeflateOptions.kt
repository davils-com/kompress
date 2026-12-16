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

package com.davils.kompress.deflate

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "options"

/**
 * The options of the DEFLATE compressor, shared by [Deflate], [Zlib] and the gzip format of kompress.
 *
 * The level trades speed for size like the levels of zlib: 0 stores the data in stored blocks without compression,
 * 1 to 3 search short hash chains and take the first good match, 4 to 9 search longer chains and defer each match by
 * one byte when the next one is longer. Every level is deterministic: the same input, the same calls of `flush()` and
 * the same level give the same bytes on every target and in every release of a major version, however the input is
 * split into writes. The options are immutable and thread safe.
 *
 * @property level the compression level, from [MINIMUM_LEVEL] to [MAXIMUM_LEVEL]; [DEFAULT_LEVEL] by default.
 * @throws com.davils.kore.core.validation.report.ValidationException if [level] lies outside its range.
 * @since 1.0.0
 */
public class DeflateOptions(public val level: Int = DEFAULT_LEVEL) : Validatable {
    init {
        validateOrThrow(SUBJECT)
    }

    /**
     * Checks the level against its range.
     *
     * @receiver the validation that collects the violations.
     * @since 1.0.0
     */
    override fun ValidationScope.validate() {
        inRange(property = ::level, value = level, range = MINIMUM_LEVEL..MAXIMUM_LEVEL)
    }

    /**
     * Compares the level.
     *
     * @param other the other object.
     * @return true if [other] has the same level.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is DeflateOptions && level == other.level

    /**
     * Hashes the level.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = level

    /**
     * Shows the level.
     *
     * @return the options as text.
     * @since 1.0.0
     */
    override fun toString(): String = "DeflateOptions(level=$level)"

    /**
     * The range of the level and the default options.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The lowest level: 0, stored blocks without compression.
         *
         * @since 1.0.0
         */
        public const val MINIMUM_LEVEL: Int = 0

        /**
         * The highest level: 9, the smallest output and the slowest search.
         *
         * @since 1.0.0
         */
        public const val MAXIMUM_LEVEL: Int = 9

        /**
         * The default level: 6, the default of zlib.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_LEVEL: Int = 6

        /**
         * The default options, at [DEFAULT_LEVEL].
         *
         * @since 1.0.0
         */
        public val Default: DeflateOptions = DeflateOptions()
    }
}
