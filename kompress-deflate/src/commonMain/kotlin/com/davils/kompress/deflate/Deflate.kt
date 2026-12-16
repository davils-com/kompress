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

import com.davils.kompress.core.Compression
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.deflate.internal.DeflatingSink
import com.davils.kompress.deflate.internal.InflatingSource
import kotlinx.io.RawSink
import kotlinx.io.RawSource

/**
 * Raw DEFLATE of RFC 1951, without a header or a checksum.
 *
 * Decompression is strict: it refuses the reserved block type, stored lengths that their complement does not confirm,
 * invalid, over-subscribed and incomplete prefix codes (only a distance code with a single one-bit code may be
 * incomplete, as zlib allows), the length codes 286 and 287, the distance codes 30 and 31, distances before the start
 * of the output, a stream that ends before its final block and every byte after the final block. Raw DEFLATE carries
 * no checksum, so corruption that keeps the stream valid goes unnoticed; prefer [Zlib] or gzip where the format is
 * free. The output is bounded by [limits]; the memory of a stream is constant, about 50 KiB to decompress and 450 KiB
 * to compress, and its work grows linearly with its input and output.
 *
 * Compression is deterministic at every level, see [DeflateOptions]. An instance is immutable and thread safe; a
 * stream is not.
 *
 * @property options the level of compression.
 * @property limits the bounds of decompression.
 * @since 1.0.0
 */
public class Deflate(
    public val options: DeflateOptions = DeflateOptions.Default,
    public val limits: DecompressionLimits = DecompressionLimits.Default,
) : Compression {
    /**
     * Returns a sink that compresses what is written to it into [sink] as raw DEFLATE.
     *
     * `flush()` performs a sync flush: the blocks so far and an empty stored block, so that a decoder can decode
     * every byte written. `close()` writes the final block and closes [sink].
     *
     * @param sink receives the compressed bytes.
     * @return the compressing sink.
     * @since 1.0.0
     */
    override fun compressing(sink: RawSink): RawSink =
        DeflatingSink(sink = sink, options = options, dictionary = null, framing = null)

    /**
     * Returns a source that decompresses raw DEFLATE from [source], only as much as each read asks for.
     *
     * A read throws [CompressionException] when it finds the stream corrupt, truncated, followed by other bytes or
     * beyond [limits]; every later read throws it again. `close()` closes [source].
     *
     * @param source the compressed bytes.
     * @return the decompressing source.
     * @since 1.0.0
     */
    override fun decompressing(source: RawSource): RawSource =
        InflatingSource(source = source, limits = limits, framing = null)

    /**
     * Compares the options and the limits.
     *
     * @param other the other object.
     * @return true if [other] is a [Deflate] with the same options and limits.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is Deflate && options == other.options && limits == other.limits

    /**
     * Hashes the options and the limits.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = 31 * options.hashCode() + limits.hashCode()

    /**
     * Shows the options and the limits.
     *
     * @return the format as text.
     * @since 1.0.0
     */
    override fun toString(): String = "Deflate(options=$options, limits=$limits)"
}
