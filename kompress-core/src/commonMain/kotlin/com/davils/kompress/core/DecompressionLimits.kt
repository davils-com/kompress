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

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "limits"
private const val MEBIBYTE: Long = 1_024L * 1_024L
private const val DEFAULT_MAXIMUM_OUTPUT_BYTES: Long = 256L * MEBIBYTE
private const val DEFAULT_MAXIMUM_RATIO: Int = 1_100
private const val DEFAULT_MAXIMUM_METADATA_BYTES: Int = 64 * 1_024
private const val DEFAULT_MAXIMUM_MEMBERS: Int = 65_536
private const val DEFAULT_MAXIMUM_WINDOW_BYTES: Int = 16 * 1_024 * 1_024

/**
 * The bounds of one decompressed stream, so that hostile input cannot demand unbounded output, memory or work.
 *
 * The ratio is checked only once the output passes [RATIO_GRACE_BYTES], so that small inputs which expand well, such
 * as a short run of zeros, are never refused for their ratio alone. DEFLATE cannot expand by more than 1032 to 1, so
 * the default ratio never refuses a single DEFLATE stream; it bounds Brotli and concatenated gzip members.
 *
 * @property maximumOutputBytes the most decompressed bytes, from 1 to [HARD_MAXIMUM_OUTPUT_BYTES]; 256 MiB by
 *   default.
 * @property maximumRatio the most decompressed bytes per compressed byte, from 1 to [HARD_MAXIMUM_RATIO]; 1,100 by
 *   default.
 * @property maximumMetadataBytes the most bytes of metadata a header may carry, such as the name, comment and extra
 *   field of gzip or the metadata blocks of Brotli, from 0 to [HARD_MAXIMUM_METADATA_BYTES]; 64 KiB by default.
 * @property maximumMembers the most members of a stream, such as concatenated gzip members, from 1 to
 *   [HARD_MAXIMUM_MEMBERS]; 65,536 by default.
 * @property maximumWindowBytes the largest sliding window a stream may ask for, such as the window of Brotli, from
 *   32 KiB to [HARD_MAXIMUM_WINDOW_BYTES]; 16 MiB by default, the most Brotli defines.
 * @throws com.davils.kore.core.validation.report.ValidationException if a bound lies outside its range.
 * @since 1.0.0
 */
public class DecompressionLimits(
    public val maximumOutputBytes: Long = DEFAULT_MAXIMUM_OUTPUT_BYTES,
    public val maximumRatio: Int = DEFAULT_MAXIMUM_RATIO,
    public val maximumMetadataBytes: Int = DEFAULT_MAXIMUM_METADATA_BYTES,
    public val maximumMembers: Int = DEFAULT_MAXIMUM_MEMBERS,
    public val maximumWindowBytes: Int = DEFAULT_MAXIMUM_WINDOW_BYTES,
) : Validatable {
    init {
        validateOrThrow(SUBJECT)
    }

    /**
     * Checks every bound against its range.
     *
     * @receiver the validation that collects the violations.
     * @since 1.0.0
     */
    override fun ValidationScope.validate() {
        inRange(property = ::maximumOutputBytes, value = maximumOutputBytes, range = 1L..HARD_MAXIMUM_OUTPUT_BYTES)
        inRange(property = ::maximumRatio, value = maximumRatio, range = 1..HARD_MAXIMUM_RATIO)
        inRange(
            property = ::maximumMetadataBytes,
            value = maximumMetadataBytes,
            range = 0..HARD_MAXIMUM_METADATA_BYTES,
        )
        inRange(property = ::maximumMembers, value = maximumMembers, range = 1..HARD_MAXIMUM_MEMBERS)
        inRange(
            property = ::maximumWindowBytes,
            value = maximumWindowBytes,
            range = MINIMUM_WINDOW_BYTES..HARD_MAXIMUM_WINDOW_BYTES,
        )
    }

    /**
     * Compares every bound.
     *
     * @param other the other object.
     * @return true if [other] has the same bounds.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is DecompressionLimits &&
        maximumOutputBytes == other.maximumOutputBytes &&
        maximumRatio == other.maximumRatio &&
        maximumMetadataBytes == other.maximumMetadataBytes &&
        maximumMembers == other.maximumMembers &&
        maximumWindowBytes == other.maximumWindowBytes

    /**
     * Hashes every bound.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int =
        listOf(maximumOutputBytes, maximumRatio, maximumMetadataBytes, maximumMembers, maximumWindowBytes).hashCode()

    /**
     * Shows every bound.
     *
     * @return the limits as text.
     * @since 1.0.0
     */
    override fun toString(): String = "DecompressionLimits(maximumOutputBytes=$maximumOutputBytes, " +
        "maximumRatio=$maximumRatio, maximumMetadataBytes=$maximumMetadataBytes, maximumMembers=$maximumMembers, " +
        "maximumWindowBytes=$maximumWindowBytes)"

    /**
     * The ranges and the default limits.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The hard ceiling of [maximumOutputBytes]: 1 TiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_OUTPUT_BYTES: Long = 1_024L * 1_024L * MEBIBYTE

        /**
         * The hard ceiling of [maximumRatio]: 1,000,000.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_RATIO: Int = 1_000_000

        /**
         * The hard ceiling of [maximumMetadataBytes]: 16 MiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_METADATA_BYTES: Int = 16 * 1_024 * 1_024

        /**
         * The hard ceiling of [maximumMembers]: 16,777,216.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_MEMBERS: Int = 16_777_216

        /**
         * The smallest [maximumWindowBytes]: 32 KiB, the window of DEFLATE.
         *
         * @since 1.0.0
         */
        public const val MINIMUM_WINDOW_BYTES: Int = 32 * 1_024

        /**
         * The hard ceiling of [maximumWindowBytes]: 16 MiB, the largest window of Brotli.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_WINDOW_BYTES: Int = 16 * 1_024 * 1_024

        /**
         * The output below which [maximumRatio] is not checked: 1 MiB.
         *
         * @since 1.0.0
         */
        public const val RATIO_GRACE_BYTES: Long = MEBIBYTE

        /**
         * The default limits.
         *
         * @since 1.0.0
         */
        public val Default: DecompressionLimits = DecompressionLimits()
    }
}
