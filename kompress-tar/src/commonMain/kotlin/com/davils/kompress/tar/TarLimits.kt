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

package com.davils.kompress.tar

import com.davils.kompress.core.EntryPath
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "limits"
private const val KIBIBYTE: Int = 1_024
private const val MEBIBYTE: Long = 1_024L * 1_024L
private const val DEFAULT_MAXIMUM_ENTRIES: Int = 65_536
private const val DEFAULT_MAXIMUM_HEADER_BYTES: Int = 64 * KIBIBYTE
private const val DEFAULT_MAXIMUM_ENTRY_BYTES: Long = 256L * MEBIBYTE
private const val DEFAULT_MAXIMUM_TOTAL_BYTES: Long = 1_024L * MEBIBYTE

/**
 * The bounds a [TarReader] keeps, so that a hostile archive cannot demand unbounded memory, work or output.
 *
 * Every bound is checked against the header before the data it announces is read; a bound that is passed fails with
 * [com.davils.kompress.core.CompressionFailure.LimitExceeded].
 *
 * @property maximumEntries the most entries, global pax headers included, from 1 to [HARD_MAXIMUM_ENTRIES]; 65,536 by
 *   default.
 * @property maximumHeaderBytes the largest pax header, GNU long name or GNU long link name, from 1 to
 *   [HARD_MAXIMUM_HEADER_BYTES]; 64 KiB by default. Unknown pax keywords are ignored but count against it.
 * @property maximumNameLength the longest entry name and link target in characters, from 1 to
 *   [EntryPath.HARD_MAXIMUM_LENGTH]; [EntryPath.DEFAULT_MAXIMUM_LENGTH] by default.
 * @property maximumEntryBytes the most bytes of content of one entry, from 0 to [HARD_MAXIMUM_BYTES]; 256 MiB by
 *   default.
 * @property maximumTotalBytes the most bytes of content of all entries together, from 0 to [HARD_MAXIMUM_BYTES]; 1 GiB
 *   by default.
 * @throws com.davils.kore.core.validation.report.ValidationException if a bound lies outside its range.
 * @since 1.0.0
 */
public class TarLimits(
    public val maximumEntries: Int = DEFAULT_MAXIMUM_ENTRIES,
    public val maximumHeaderBytes: Int = DEFAULT_MAXIMUM_HEADER_BYTES,
    public val maximumNameLength: Int = EntryPath.DEFAULT_MAXIMUM_LENGTH,
    public val maximumEntryBytes: Long = DEFAULT_MAXIMUM_ENTRY_BYTES,
    public val maximumTotalBytes: Long = DEFAULT_MAXIMUM_TOTAL_BYTES,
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
        inRange(property = ::maximumHeaderBytes, value = maximumHeaderBytes, range = 1..HARD_MAXIMUM_HEADER_BYTES)
        inRange(property = ::maximumNameLength, value = maximumNameLength, range = 1..EntryPath.HARD_MAXIMUM_LENGTH)
        inRange(property = ::maximumEntryBytes, value = maximumEntryBytes, range = 0L..HARD_MAXIMUM_BYTES)
        inRange(property = ::maximumTotalBytes, value = maximumTotalBytes, range = 0L..HARD_MAXIMUM_BYTES)
    }

    /**
     * Compares every bound.
     *
     * @param other the other object.
     * @return true if [other] has the same bounds.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is TarLimits &&
        maximumEntries == other.maximumEntries &&
        maximumHeaderBytes == other.maximumHeaderBytes &&
        maximumNameLength == other.maximumNameLength &&
        maximumEntryBytes == other.maximumEntryBytes &&
        maximumTotalBytes == other.maximumTotalBytes

    /**
     * Hashes every bound.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int =
        listOf(maximumEntries, maximumHeaderBytes, maximumNameLength, maximumEntryBytes, maximumTotalBytes).hashCode()

    /**
     * Shows every bound.
     *
     * @return the limits as text.
     * @since 1.0.0
     */
    override fun toString(): String = "TarLimits(maximumEntries=$maximumEntries, " +
        "maximumHeaderBytes=$maximumHeaderBytes, maximumNameLength=$maximumNameLength, " +
        "maximumEntryBytes=$maximumEntryBytes, maximumTotalBytes=$maximumTotalBytes)"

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
         * The hard ceiling of [maximumHeaderBytes]: 16 MiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_HEADER_BYTES: Int = 16 * KIBIBYTE * KIBIBYTE

        /**
         * The hard ceiling of [maximumEntryBytes] and [maximumTotalBytes]: 16 TiB.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_BYTES: Long = 16L * MEBIBYTE * MEBIBYTE

        /**
         * The default limits.
         *
         * @since 1.0.0
         */
        public val Default: TarLimits = TarLimits()
    }
}
