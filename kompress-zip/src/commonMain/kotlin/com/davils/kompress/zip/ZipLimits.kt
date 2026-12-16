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

import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.EntryPath
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "limits"
private const val GIBIBYTE: Long = 1_024L * 1_024L * 1_024L
private const val DEFAULT_MAXIMUM_ENTRIES: Int = 65_536
private const val DEFAULT_MAXIMUM_TOTAL_BYTES: Long = 4L * GIBIBYTE

/**
 * The bounds of one zip archive, so that a hostile archive cannot demand unbounded memory, work or output.
 *
 * [ZipArchive.open] checks every bound against what the central directory records before it reads any content: the
 * number of entries, the length of every name, extra field and comment, the size of every entry against [entry] and
 * the sum of the sizes. Reading an entry then checks that its content has exactly the recorded size, so that the
 * recorded sizes bound the output as well.
 *
 * @property maximumEntries the most entries, from 1 to [HARD_MAXIMUM_ENTRIES]; 65,536 by default.
 * @property maximumNameLength the longest name of an entry in characters, from 1 to
 *   [EntryPath.HARD_MAXIMUM_LENGTH]; [EntryPath.DEFAULT_MAXIMUM_LENGTH] by default.
 * @property maximumExtraBytes the most bytes of the extra field of one header, from 0 to [HARD_MAXIMUM_FIELD_BYTES];
 *   65,535 by default, the most the format can record.
 * @property maximumCommentBytes the most bytes of the comment of the archive or of an entry, from 0 to
 *   [HARD_MAXIMUM_FIELD_BYTES]; 65,535 by default, the most the format can record.
 * @property maximumTotalBytes the largest sum of the sizes of all entries, from 0 to [HARD_MAXIMUM_TOTAL_BYTES];
 *   4 GiB by default.
 * @property entry the limits of the content of each entry: its size against
 *   [DecompressionLimits.maximumOutputBytes] and its ratio against [DecompressionLimits.maximumRatio].
 * @throws com.davils.kore.core.validation.report.ValidationException if a bound lies outside its range.
 * @since 1.0.0
 */
public class ZipLimits(
    public val maximumEntries: Int = DEFAULT_MAXIMUM_ENTRIES,
    public val maximumNameLength: Int = EntryPath.DEFAULT_MAXIMUM_LENGTH,
    public val maximumExtraBytes: Int = HARD_MAXIMUM_FIELD_BYTES,
    public val maximumCommentBytes: Int = HARD_MAXIMUM_FIELD_BYTES,
    public val maximumTotalBytes: Long = DEFAULT_MAXIMUM_TOTAL_BYTES,
    public val entry: DecompressionLimits = DecompressionLimits.Default,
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
        inRange(property = ::maximumEntries, value = maximumEntries, range = 1..HARD_MAXIMUM_ENTRIES)
        inRange(
            property = ::maximumNameLength,
            value = maximumNameLength,
            range = 1..EntryPath.HARD_MAXIMUM_LENGTH,
        )
        inRange(property = ::maximumExtraBytes, value = maximumExtraBytes, range = 0..HARD_MAXIMUM_FIELD_BYTES)
        inRange(property = ::maximumCommentBytes, value = maximumCommentBytes, range = 0..HARD_MAXIMUM_FIELD_BYTES)
        inRange(property = ::maximumTotalBytes, value = maximumTotalBytes, range = 0L..HARD_MAXIMUM_TOTAL_BYTES)
    }

    /**
     * Compares every bound.
     *
     * @param other the other object.
     * @return true if [other] has the same bounds.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is ZipLimits &&
        maximumEntries == other.maximumEntries &&
        maximumNameLength == other.maximumNameLength &&
        maximumExtraBytes == other.maximumExtraBytes &&
        maximumCommentBytes == other.maximumCommentBytes &&
        maximumTotalBytes == other.maximumTotalBytes &&
        entry == other.entry

    /**
     * Hashes every bound.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = listOf(
        maximumEntries,
        maximumNameLength,
        maximumExtraBytes,
        maximumCommentBytes,
        maximumTotalBytes,
        entry,
    ).hashCode()

    /**
     * Shows every bound.
     *
     * @return the limits as text.
     * @since 1.0.0
     */
    override fun toString(): String = "ZipLimits(maximumEntries=$maximumEntries, " +
        "maximumNameLength=$maximumNameLength, maximumExtraBytes=$maximumExtraBytes, " +
        "maximumCommentBytes=$maximumCommentBytes, maximumTotalBytes=$maximumTotalBytes, entry=$entry)"

    /**
     * The ranges and the default limits.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The hard ceiling of [maximumEntries]: 16,777,216.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_ENTRIES: Int = 16_777_216

        /**
         * The hard ceiling of [maximumExtraBytes] and [maximumCommentBytes]: 65,535, the most a zip header records.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_FIELD_BYTES: Int = 65_535

        /**
         * The hard ceiling of [maximumTotalBytes]: 1 PiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_TOTAL_BYTES: Long = 1_024L * 1_024L * GIBIBYTE

        /**
         * The default limits.
         *
         * @since 1.0.0
         */
        public val Default: ZipLimits = ZipLimits()
    }
}
