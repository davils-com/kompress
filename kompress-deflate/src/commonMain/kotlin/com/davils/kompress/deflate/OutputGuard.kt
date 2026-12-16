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

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Keeps the output of one decompressed stream within [DecompressionLimits], shared by the formats of kompress that
 * decode DEFLATE.
 *
 * A decoder asks for its [allowance] before it decodes, so it never produces more than one byte past
 * [DecompressionLimits.maximumOutputBytes], and [record]s what it produced together with the compressed bytes it has
 * consumed so far. A format with several members, such as gzip, shares one guard between them, so the limits bound
 * the whole stream. Not thread safe.
 *
 * @param limits the limits of the stream.
 * @since 1.0.0
 */
@DavilsInternal
public class OutputGuard(private val limits: DecompressionLimits) {
    /**
     * The decompressed bytes recorded so far.
     *
     * @since 1.0.0
     */
    public var outputBytes: Long = 0L
        private set

    /**
     * Returns how many of [requested] bytes a decoder may produce now: at most one more than the limit leaves, so that
     * a stream one byte too long is detected.
     *
     * @param requested the bytes the caller asks for, not negative.
     * @return the bytes the decoder may produce.
     * @since 1.0.0
     */
    public fun allowance(requested: Int): Int {
        require(requested >= 0) { "The requested bytes are not negative" }
        val remaining = limits.maximumOutputBytes - outputBytes + 1L
        return minOf(a = requested.toLong(), b = remaining).toInt()
    }

    /**
     * Records [count] decompressed bytes and checks the limits.
     *
     * @param count the bytes just produced, not negative.
     * @param consumedBytes every compressed byte consumed so far.
     * @throws CompressionException with [CompressionFailure.LimitExceeded] if the output passes
     *   [DecompressionLimits.maximumOutputBytes], or passes [DecompressionLimits.RATIO_GRACE_BYTES] and
     *   [DecompressionLimits.maximumRatio] times [consumedBytes].
     * @since 1.0.0
     */
    public fun record(count: Int, consumedBytes: Long) {
        require(count >= 0) { "The recorded bytes are not negative" }
        outputBytes += count
        if (outputBytes > limits.maximumOutputBytes) {
            throw CompressionException(
                CompressionFailure.LimitExceeded,
                "at most ${limits.maximumOutputBytes} decompressed bytes",
            )
        }
        val isRatioExceeded = outputBytes > DecompressionLimits.RATIO_GRACE_BYTES &&
            outputBytes > limits.maximumRatio.toLong() * consumedBytes
        if (isRatioExceeded) {
            throw CompressionException(
                CompressionFailure.LimitExceeded,
                "at most ${limits.maximumRatio} decompressed bytes per compressed byte",
            )
        }
    }

    /**
     * Shows the recorded output.
     *
     * @return the guard as text.
     * @since 1.0.0
     */
    override fun toString(): String = "OutputGuard(outputBytes=$outputBytes, limits=$limits)"
}
