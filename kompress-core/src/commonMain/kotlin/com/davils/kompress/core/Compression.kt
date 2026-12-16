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

import kotlinx.io.RawSink
import kotlinx.io.RawSource

/**
 * A compression format that streams: DEFLATE, zlib, gzip or Brotli, each with its options and its
 * [DecompressionLimits].
 *
 * An implementation is immutable and thread safe; every call returns a new stream, and a stream is not thread safe.
 *
 * @since 1.0.0
 */
public interface Compression {
    /**
     * Returns a sink that compresses what is written to it into [sink].
     *
     * `flush()` writes everything written so far in a form a decoder can already read, at a small cost in size, and
     * flushes [sink]. `close()` ends the compressed stream, writes its trailer and closes [sink]; nothing may be
     * written afterwards.
     *
     * @param sink receives the compressed bytes.
     * @return the compressing sink.
     * @since 1.0.0
     */
    public fun compressing(sink: RawSink): RawSink

    /**
     * Returns a source that reads the compressed stream from [source] and returns its decompressed bytes.
     *
     * The source decompresses only as much as each read asks for. It throws [CompressionException] from the read that
     * finds the stream corrupt, truncated, followed by other bytes or beyond the limits. `close()` closes [source].
     *
     * @param source the compressed bytes.
     * @return the decompressing source.
     * @since 1.0.0
     */
    public fun decompressing(source: RawSource): RawSource
}
