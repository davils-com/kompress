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

import com.davils.kompress.brotli.internal.CompressingSink
import com.davils.kompress.brotli.internal.DecompressingSource
import com.davils.kompress.core.Compression
import com.davils.kompress.core.DecompressionLimits
import kotlinx.io.RawSink
import kotlinx.io.RawSource

/**
 * Brotli of RFC 7932, written in Kotlin: decompression of every stream the RFC defines, within [limits], and
 * deterministic compression at the quality and window of [options].
 *
 * Decompression reads the window, every meta-block, its prefix codes, context maps and commands, the ring of the last
 * distances and the references to the static dictionary with its 121 transforms. It refuses with
 * [com.davils.kompress.core.CompressionException]:
 * - [com.davils.kompress.core.CompressionFailure.Corrupt] for an invalid prefix code, context map or length, a
 *   reserved bit or padding bit that is not zero, a distance that reaches before the output and is no dictionary
 *   word, an unknown transform and every length that overruns its meta-block;
 * - [com.davils.kompress.core.CompressionFailure.Truncated] if the input ends before the last meta-block;
 * - [com.davils.kompress.core.CompressionFailure.TrailingData] if bytes follow the last meta-block;
 * - [com.davils.kompress.core.CompressionFailure.Unsupported] for the large window of Large-Window Brotli, which RFC
 *   7932 does not define;
 * - [com.davils.kompress.core.CompressionFailure.LimitExceeded] if the window is larger than
 *   [DecompressionLimits.maximumWindowBytes], the metadata of the stream larger than
 *   [DecompressionLimits.maximumMetadataBytes] in total, or the output larger than
 *   [DecompressionLimits.maximumOutputBytes] or [DecompressionLimits.maximumRatio] times the input once it passed
 *   [DecompressionLimits.RATIO_GRACE_BYTES]. A dictionary reference that produces no byte counts as one byte, so that
 *   no stream can make the decoder work without output.
 *
 * A decompressing source holds the window, at most `2^WBITS` bytes, and grows it only as the output does; it
 * decompresses at most 64 KiB and reads at most about 1 MiB of input per read. A compressing sink holds about twice
 * the window of [options] and one meta-block of up to 1 MiB; `flush()` ends the current meta-block and aligns the
 * stream to a byte with an empty metadata block, as the reference encoder does.
 *
 * The class is immutable and thread safe; a stream it returns is not.
 *
 * @property options the quality and window of compression.
 * @property limits the bounds of decompression.
 * @since 1.0.0
 */
public class Brotli(
    public val options: BrotliOptions = BrotliOptions.Default,
    public val limits: DecompressionLimits = DecompressionLimits.Default,
) : Compression {
    /**
     * Returns a sink that compresses what is written to it into a Brotli stream in [sink].
     *
     * @param sink receives the Brotli stream.
     * @return the compressing sink.
     * @since 1.0.0
     */
    override fun compressing(sink: RawSink): RawSink = CompressingSink(sink = sink, options = options)

    /**
     * Returns a source that decompresses the Brotli stream of [source] within [limits].
     *
     * @param source the Brotli stream.
     * @return the decompressing source; its reads throw [com.davils.kompress.core.CompressionException] when the
     *   stream is refused.
     * @since 1.0.0
     */
    override fun decompressing(source: RawSource): RawSource = DecompressingSource(source = source, limits = limits)

    /**
     * Compares the options and the limits.
     *
     * @param other the other object.
     * @return true if [other] is Brotli with the same options and limits.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is Brotli && options == other.options && limits == other.limits

    /**
     * Hashes the options and the limits.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = listOf(options, limits).hashCode()

    /**
     * Shows the options and the limits.
     *
     * @return the format as text.
     * @since 1.0.0
     */
    override fun toString(): String = "Brotli(options=$options, limits=$limits)"
}
