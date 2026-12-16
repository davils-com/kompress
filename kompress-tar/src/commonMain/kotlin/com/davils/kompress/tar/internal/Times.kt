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

package com.davils.kompress.tar.internal

import com.davils.kompress.core.CompressionFailure
import kotlin.time.Instant

private const val NANOSECOND_DIGITS: Int = 9
private const val NANOSECONDS_PER_SECOND: Int = 1_000_000_000
private const val MINUS: String = "-"
private const val POINT: Char = '.'
private const val WHAT: String = "pax mtime"
private const val FRACTION: String = "a $WHAT of at most $NANOSECOND_DIGITS fractional digits"

internal fun paxTime(text: String): Instant {
    val isNegative = text.startsWith(MINUS)
    val unsigned = text.removePrefix(MINUS)
    val seconds = decimal(text = unsigned.substringBefore(POINT), what = WHAT)
    val hasFraction = POINT in unsigned
    val fraction = unsigned.substringAfter(POINT, missingDelimiterValue = "")
    val isValidFraction = !hasFraction || fraction.length in 1..NANOSECOND_DIGITS
    if (!isValidFraction) refuse(CompressionFailure.Corrupt, FRACTION)
    val padded = fraction.padEnd(NANOSECOND_DIGITS, '0')
    val nanoseconds = decimal(text = padded, what = WHAT)
    if (isNegative) return Instant.fromEpochSeconds(epochSeconds = -seconds, nanosecondAdjustment = -nanoseconds)
    return Instant.fromEpochSeconds(epochSeconds = seconds, nanosecondAdjustment = nanoseconds)
}

internal fun paxTimeText(time: Instant): String {
    val nanoseconds = time.nanosecondsOfSecond
    if (time.epochSeconds >= 0L || nanoseconds == 0) return timeText(time.epochSeconds, nanoseconds)
    return MINUS + timeText(seconds = -(time.epochSeconds + 1L), nanoseconds = NANOSECONDS_PER_SECOND - nanoseconds)
}

private fun timeText(seconds: Long, nanoseconds: Int): String {
    val fraction = nanoseconds.takeIf { value -> value != 0 }?.let { value ->
        val digits = value.toString().padStart(NANOSECOND_DIGITS, '0')
        POINT + digits.trimEnd('0')
    }
    return seconds.toString() + fraction.orEmpty()
}
