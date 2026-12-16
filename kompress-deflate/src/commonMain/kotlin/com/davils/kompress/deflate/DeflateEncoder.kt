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

@file:OptIn(DavilsInternal::class)

package com.davils.kompress.deflate

import com.davils.kompress.core.codec.BitWriter
import com.davils.kompress.deflate.internal.BlockEngine
import com.davils.kompress.deflate.internal.LevelConfig
import com.davils.kompress.deflate.internal.LzEngine
import com.davils.kompress.deflate.internal.StoredEngine
import com.davils.kompress.deflate.internal.writeStoredBlocks
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.Sink

private const val FINISHED: String = "The encoder is finished"

/**
 * Encodes raw DEFLATE of RFC 1951 into a [Sink], for the formats of kompress that carry DEFLATE: zlib, gzip and zip.
 *
 * Level 0 writes stored blocks of up to 65,535 bytes. Levels 1 to 9 search matches with hash chains over a window of
 * 32 KiB, whose depth and lazy evaluation grow with the level as in zlib, collect up to 16,384 symbols per block and
 * write each block in the smallest of the stored, the fixed and the dynamic form. The output depends only on the
 * bytes, the calls of [flush] and the level, never on how the bytes are split into writes, and is the same on every
 * target. The memory is bounded: a window of 64 KiB, two hash tables and the symbols of one block. Not thread safe.
 *
 * @since 1.0.0
 */
@DavilsInternal
public class DeflateEncoder internal constructor(sink: Sink, options: DeflateOptions, dictionary: ByteArray?) {
    private val writer = BitWriter(sink)
    private val engine: BlockEngine = when (options.level == DeflateOptions.MINIMUM_LEVEL) {
        true -> StoredEngine(writer)
        false -> LzEngine(writer = writer, config = LevelConfig.of(options.level), dictionary = dictionary)
    }
    private var hasUnflushedInput = false
    private var isDone = false

    /**
     * Creates an encoder at the level of [options].
     *
     * @param sink receives the compressed bytes; the encoder never flushes or closes it.
     * @param options the level.
     * @since 1.0.0
     */
    public constructor(sink: Sink, options: DeflateOptions) : this(sink = sink, options = options, dictionary = null)

    /**
     * Compresses [length] bytes of [source] from [offset].
     *
     * @param source the bytes.
     * @param offset the first index of [source].
     * @param length how many bytes.
     * @throws IndexOutOfBoundsException if the range lies outside [source].
     * @throws IllegalStateException after [finish].
     * @since 1.0.0
     */
    public fun write(source: ByteArray, offset: Int, length: Int) {
        check(!isDone) { FINISHED }
        if (offset < 0 || length < 0 || offset > source.size - length) {
            throw IndexOutOfBoundsException("The range lies outside the source")
        }
        engine.write(source = source, offset = offset, length = length)
        hasUnflushedInput = hasUnflushedInput || length > 0
    }

    /**
     * Writes everything written so far as complete blocks followed by an empty stored block, the sync flush of zlib,
     * so that a decoder can decode every byte written; does nothing if nothing was written since the last flush.
     *
     * @throws IllegalStateException after [finish].
     * @since 1.0.0
     */
    public fun flush() {
        check(!isDone) { FINISHED }
        if (!hasUnflushedInput) return
        engine.flush()
        writeStoredBlocks(writer = writer, bytes = ByteArray(0), offset = 0, length = 0, final = false)
        hasUnflushedInput = false
    }

    /**
     * Writes the final block and the bits up to the next byte boundary; nothing may be written afterwards.
     *
     * @throws IllegalStateException if the encoder is finished already.
     * @since 1.0.0
     */
    public fun finish() {
        check(!isDone) { FINISHED }
        isDone = true
        engine.finish()
        writer.alignToByte()
    }
}
