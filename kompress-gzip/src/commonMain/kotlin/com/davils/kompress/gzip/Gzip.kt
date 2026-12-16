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

package com.davils.kompress.gzip

import com.davils.kompress.core.Compression
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.gzip.internal.GzipSink
import com.davils.kompress.gzip.internal.GzipSource
import kotlinx.io.RawSink
import kotlinx.io.RawSource

/**
 * The gzip format of RFC 1952: DEFLATE members, each behind a header and followed by the CRC-32 and the size of its
 * data.
 *
 * Decompression reads every concatenated member, as `gzip -d` does, and returns their data one after the other. Each
 * header must start with the magic `1f 8b` ([CompressionFailure.Corrupt] for the first member, and
 * [CompressionFailure.TrailingData] for bytes after a complete member that are no member), name the method 8
 * ([CompressionFailure.Unsupported] otherwise) and leave the reserved flags unset. Its extra field, name and comment
 * together may hold at most [DecompressionLimits.maximumMetadataBytes] bytes and are skipped, never interpreted; the
 * CRC-16 of the header is verified when it is present. The DEFLATE data is decoded as strictly as by
 * [com.davils.kompress.deflate.Deflate], and the CRC-32 and the size modulo 2^32 of each member are always verified
 * ([CompressionFailure.ChecksumMismatch]). An empty input is refused as [CompressionFailure.Truncated]. All members
 * together are bounded by [limits]: the output, the ratio and [DecompressionLimits.maximumMembers]. CRC-32 detects
 * accidental corruption only, never tampering.
 *
 * Compression writes one member with a minimal, deterministic header: no flags, MTIME 0, XFL 2 at level 9 and 4 at
 * levels 0 and 1 as zlib writes it, and the operating system 255, unknown. It is deterministic, see
 * [DeflateOptions]. An instance is immutable and thread safe; a stream is not.
 *
 * @property options the level of compression.
 * @property limits the bounds of decompression.
 * @since 1.0.0
 */
public class Gzip(
    public val options: DeflateOptions = DeflateOptions.Default,
    public val limits: DecompressionLimits = DecompressionLimits.Default,
) : Compression {
    /**
     * Returns a sink that compresses what is written to it into [sink] as one gzip member.
     *
     * The header is written with the first bytes that reach [sink]. `flush()` performs a sync flush, so that a decoder
     * can decode every byte written. `close()` writes the final block, the CRC-32 and the size and closes [sink].
     *
     * @param sink receives the compressed bytes.
     * @return the compressing sink.
     * @since 1.0.0
     */
    override fun compressing(sink: RawSink): RawSink = GzipSink(sink = sink, options = options)

    /**
     * Returns a source that decompresses the gzip members of [source], only as much as each read asks for.
     *
     * A read throws [CompressionException] when it finds a member corrupt, truncated, with a wrong CRC-32 or size,
     * followed by bytes that are no member or beyond [limits]; every later read throws it again. `close()` closes
     * [source].
     *
     * @param source the compressed bytes.
     * @return the decompressing source.
     * @since 1.0.0
     */
    override fun decompressing(source: RawSource): RawSource = GzipSource(source = source, limits = limits)

    /**
     * Compares the options and the limits.
     *
     * @param other the other object.
     * @return true if [other] is a [Gzip] with the same options and limits.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is Gzip && options == other.options && limits == other.limits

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
    override fun toString(): String = "Gzip(options=$options, limits=$limits)"
}
