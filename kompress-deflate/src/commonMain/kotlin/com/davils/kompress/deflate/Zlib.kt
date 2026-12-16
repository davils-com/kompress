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
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kompress.core.checksum.Adler32
import com.davils.kompress.deflate.internal.DeflatingSink
import com.davils.kompress.deflate.internal.InflatingSource
import com.davils.kompress.deflate.internal.ZlibDeflateFraming
import com.davils.kompress.deflate.internal.ZlibInflateFraming
import kotlinx.io.RawSink
import kotlinx.io.RawSource
import kotlinx.io.bytestring.ByteString

/**
 * The zlib format of RFC 1950: DEFLATE behind a two-byte header and followed by the Adler-32 of the data.
 *
 * Decompression checks the header first: FCHECK must make it a multiple of 31, the method must be 8 (DEFLATE,
 * [CompressionFailure.Unsupported] otherwise) and the window at most 32 KiB; distances never reach past the window
 * the header declares. A stream with a preset dictionary (FDICT) is refused with [CompressionFailure.Unsupported]
 * unless [dictionary] is given and its Adler-32 equals the DICTID of the stream. The DEFLATE data is decoded as
 * strictly as by [Deflate], the Adler-32 is always verified ([CompressionFailure.ChecksumMismatch]) and every byte
 * after it is refused. The output is bounded by [limits]. Adler-32 detects accidental corruption only, never tampering.
 *
 * Compression writes the header zlib writes: CMF `0x78` and the FLEVEL of the level as RFC 1950 assigns it (0 for
 * levels 0 and 1, 1 for 2 to 5, 2 for 6 and 3 for 7 to 9), FDICT and the DICTID when [dictionary] is given, in which
 * case matches may reach into the last 32 KiB of the dictionary. It is deterministic, see [DeflateOptions]. An
 * instance is immutable and thread safe; a stream is not.
 *
 * @property options the level of compression.
 * @property limits the bounds of decompression.
 * @property dictionary the preset dictionary, or null for none.
 * @since 1.0.0
 */
public class Zlib(
    public val options: DeflateOptions = DeflateOptions.Default,
    public val limits: DecompressionLimits = DecompressionLimits.Default,
    public val dictionary: ByteString? = null,
) : Compression {
    private val dictionaryBytes: ByteArray? = dictionary?.toByteArray()
    private val dictionaryId: Long? = dictionaryBytes?.let { bytes -> Adler32().apply { update(bytes) }.value }

    /**
     * Returns a sink that compresses what is written to it into [sink] in the zlib format.
     *
     * The header is written with the first bytes that reach [sink]. `flush()` performs a sync flush, so that a decoder
     * can decode every byte written. `close()` writes the final block and the Adler-32 and closes [sink].
     *
     * @param sink receives the compressed bytes.
     * @return the compressing sink.
     * @since 1.0.0
     */
    override fun compressing(sink: RawSink): RawSink = DeflatingSink(
        sink = sink,
        options = options,
        dictionary = dictionaryBytes,
        framing = ZlibDeflateFraming(level = options.level, dictionaryId = dictionaryId),
    )

    /**
     * Returns a source that decompresses a zlib stream from [source], only as much as each read asks for.
     *
     * A read throws [CompressionException] when it finds the stream corrupt, truncated, followed by other bytes, with
     * a wrong Adler-32 or beyond [limits]; every later read throws it again. `close()` closes [source].
     *
     * @param source the compressed bytes.
     * @return the decompressing source.
     * @since 1.0.0
     */
    override fun decompressing(source: RawSource): RawSource = InflatingSource(
        source = source,
        limits = limits,
        framing = ZlibInflateFraming(dictionary = dictionaryBytes, dictionaryId = dictionaryId ?: 0L),
    )

    /**
     * Compares the options, the limits and the dictionary.
     *
     * @param other the other object.
     * @return true if [other] is a [Zlib] with the same options, limits and dictionary.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean =
        other is Zlib && options == other.options && limits == other.limits && dictionary == other.dictionary

    /**
     * Hashes the options, the limits and the dictionary.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = listOf(options, limits, dictionary).hashCode()

    /**
     * Shows the options, the limits and the size of the dictionary, never its content.
     *
     * @return the format as text.
     * @since 1.0.0
     */
    override fun toString(): String = "Zlib(options=$options, limits=$limits, dictionaryBytes=${dictionary?.size ?: 0})"
}
