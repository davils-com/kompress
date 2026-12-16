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

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "timestamp"
private const val MONTHS: Int = 12
private const val LAST_HOUR: Int = 23
private const val LAST_MINUTE: Int = 59
private const val LAST_SECOND: Int = 58
private const val SECOND_STEP: Int = 2
private const val FEBRUARY: Int = 2
private val monthDays: IntArray = intArrayOf(0, 31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
private const val LEAP_CYCLE: Int = 4
private const val CENTURY: Int = 100
private const val GREGORIAN_CYCLE: Int = 400
private const val YEAR_SHIFT: Int = 9
private const val MONTH_SHIFT: Int = 5
private const val HOUR_SHIFT: Int = 11
private const val MINUTE_SHIFT: Int = 5
private const val FIVE_BITS: Int = 0x1F
private const val FOUR_BITS: Int = 0x0F
private const val SIX_BITS: Int = 0x3F
private const val SEVEN_BITS: Int = 0x7F

/**
 * The time of last modification of a zip entry, in the local time of the writer as MS-DOS records it: from 1980 to
 * 2107, to two seconds.
 *
 * A zip archive does not record a time zone, so the value is a calendar date and a time of day, not an instant.
 *
 * @property year the year, from [MINIMUM_YEAR] to [MAXIMUM_YEAR].
 * @property month the month, from 1 to 12.
 * @property day the day of the month, from 1 to the last day of [month] in [year].
 * @property hour the hour, from 0 to 23.
 * @property minute the minute, from 0 to 59.
 * @property second the second, an even number from 0 to 58.
 * @throws com.davils.kore.core.validation.report.ValidationException if a field lies outside its range.
 * @since 1.0.0
 */
public class ZipTimestamp(
    public val year: Int,
    public val month: Int,
    public val day: Int,
    public val hour: Int = 0,
    public val minute: Int = 0,
    public val second: Int = 0,
) : Validatable {
    init {
        validateOrThrow(SUBJECT)
    }

    internal val dosDate: Int get() = (year - MINIMUM_YEAR shl YEAR_SHIFT) or (month shl MONTH_SHIFT) or day

    internal val dosTime: Int get() = (hour shl HOUR_SHIFT) or (minute shl MINUTE_SHIFT) or second / SECOND_STEP

    /**
     * Checks every field against its range.
     *
     * @receiver the validation that collects the violations.
     * @since 1.0.0
     */
    override fun ValidationScope.validate() {
        inRange(property = ::year, value = year, range = MINIMUM_YEAR..MAXIMUM_YEAR)
        inRange(property = ::month, value = month, range = 1..MONTHS)
        inRange(property = ::day, value = day, range = 1..daysIn(year = year, month = month))
        inRange(property = ::hour, value = hour, range = 0..LAST_HOUR)
        inRange(property = ::minute, value = minute, range = 0..LAST_MINUTE)
        inRange(property = ::second, value = second, range = 0..LAST_SECOND)
        if (second % SECOND_STEP != 0) fail(property = ::second, message = "The second of a zip timestamp is even")
    }

    /**
     * Compares every field.
     *
     * @param other the other object.
     * @return true if [other] is the same timestamp.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is ZipTimestamp &&
        year == other.year &&
        month == other.month &&
        day == other.day &&
        hour == other.hour &&
        minute == other.minute &&
        second == other.second

    /**
     * Hashes every field.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = 31 * dosDate + dosTime

    /**
     * Shows the timestamp as `yyyy-MM-ddTHH:mm:ss`.
     *
     * @return the timestamp as text.
     * @since 1.0.0
     */
    override fun toString(): String =
        "$year-${twoDigits(month)}-${twoDigits(day)}T${twoDigits(hour)}:${twoDigits(minute)}:${twoDigits(second)}"

    /**
     * The range of years and the default timestamp.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The first year MS-DOS can record: 1980.
         *
         * @since 1.0.0
         */
        public const val MINIMUM_YEAR: Int = 1_980

        /**
         * The last year MS-DOS can record: 2107.
         *
         * @since 1.0.0
         */
        public const val MAXIMUM_YEAR: Int = 2_107

        /**
         * The earliest timestamp, 1980-01-01T00:00:00, which [ZipWriter] records by default so that the same entries
         * give the same archive.
         *
         * @since 1.0.0
         */
        public val Default: ZipTimestamp = ZipTimestamp(year = MINIMUM_YEAR, month = 1, day = 1)

        internal fun fromDos(date: Int, time: Int): ZipTimestamp? {
            val year = MINIMUM_YEAR + ((date shr YEAR_SHIFT) and SEVEN_BITS)
            val month = (date shr MONTH_SHIFT) and FOUR_BITS
            val day = date and FIVE_BITS
            val hour = (time shr HOUR_SHIFT) and FIVE_BITS
            val minute = (time shr MINUTE_SHIFT) and SIX_BITS
            val second = (time and FIVE_BITS) * SECOND_STEP
            val isValid =
                month in 1..MONTHS &&
                    day in 1..daysIn(year = year, month = month) &&
                    hour <= LAST_HOUR &&
                    minute <= LAST_MINUTE &&
                    second <= LAST_SECOND
            if (!isValid) return null
            return ZipTimestamp(year = year, month = month, day = day, hour = hour, minute = minute, second = second)
        }
    }
}

private fun daysIn(year: Int, month: Int): Int {
    val leapDay = when (month == FEBRUARY && isLeap(year)) {
        true -> 1
        false -> 0
    }
    return monthDays.getOrElse(month) { 0 } + leapDay
}

private fun isLeap(year: Int): Boolean = year % LEAP_CYCLE == 0 && (year % CENTURY != 0 || year % GREGORIAN_CYCLE == 0)

private fun twoDigits(value: Int): String = value.toString().padStart(length = 2, padChar = '0')
