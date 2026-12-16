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

import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.ByteOutput
import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.internal.BLOCK_SIZE
import com.davils.kompress.tar.internal.EntryFields
import com.davils.kompress.tar.internal.SEPARATOR
import com.davils.kompress.tar.internal.WriterState
import com.davils.kompress.tar.internal.headerBlocks
import com.davils.kompress.tar.internal.paddingOf
import com.davils.kompress.tar.internal.relativeLinkName
import kotlinx.io.bytestring.ByteString
import kotlin.time.Instant

private const val CHUNK_BYTES: Int = 64 * 1_024
private const val END_OF_ARCHIVE_BYTES: Int = 2 * BLOCK_SIZE
private const val LINK_MODE: Int = 0x1FF
private const val FILE_FLAG: Char = '0'
private const val HARD_LINK_FLAG: Char = '1'
private const val SYMBOLIC_LINK_FLAG: Char = '2'
private const val DIRECTORY_FLAG: Char = '5'
private const val FILE_PATH: String = "A file needs a path without a trailing /"

/**
 * Writes a tar archive in the pax format of POSIX (IEEE Std 1003.1) to [output], suspending while [output] waits.
 *
 * The output is deterministic: the same calls give the same bytes on every target. Every header is ustar with the
 * owner 0, the group 0, empty owner names and the time [EPOCH] unless one is given; a pax extended header is added only
 * for what ustar cannot hold: a name or a link target that is not ASCII or longer than ustar allows, a size of 8 GiB
 * or more, or a time before 1970, after 2242 or with a fraction of a second. Content is padded to 512 bytes and
 * [finish] writes the two zero blocks that end the archive. A symbolic link is written relative to its own directory.
 *
 * A `.tar.gz` is written by handing the writer a [ByteOutput] over a gzip sink:
 * `val sink = Gzip().compressing(rawSink).buffered()` and `TarWriter { from, offset, length -> sink.write(from,
 * offset, offset + length) }`, closing `sink` after [finish].
 *
 * If a write fails, for example because the content is shorter than its size, the writer is unusable and [finish]
 * writes no end, so that the archive is recognisably truncated. Not thread safe; [output] belongs to the caller.
 *
 * @param output receives the archive.
 * @since 1.0.0
 */
public class TarWriter(private val output: ByteOutput) {
    private var state = WriterState.Open

    /**
     * Adds a directory.
     *
     * @param path the path of the directory; [EntryPath.isDirectory] must be true.
     * @param mode the permission bits, from 0 to [MAXIMUM_MODE]; [DEFAULT_DIRECTORY_MODE] by default.
     * @param modificationTime the time of the last change; [EPOCH] by default.
     * @throws IllegalArgumentException if [path] is no directory or [mode] lies outside its range.
     * @throws IllegalStateException if the writer is finished or failed.
     * @since 1.0.0
     */
    public suspend fun directory(
        path: EntryPath,
        mode: Int = DEFAULT_DIRECTORY_MODE,
        modificationTime: Instant = EPOCH,
    ) {
        require(path.isDirectory) { "A directory needs a path with a trailing /" }
        write(fields(path = path, flag = DIRECTORY_FLAG, mode = mode, modificationTime = modificationTime)) {}
    }

    /**
     * Adds a file with the given content.
     *
     * @param path the path of the file; [EntryPath.isDirectory] must be false.
     * @param content the content.
     * @param mode the permission bits, from 0 to [MAXIMUM_MODE]; [DEFAULT_FILE_MODE] by default.
     * @param modificationTime the time of the last change; [EPOCH] by default.
     * @throws IllegalArgumentException if [path] is a directory or [mode] lies outside its range.
     * @throws IllegalStateException if the writer is finished or failed.
     * @since 1.0.0
     */
    public suspend fun file(
        path: EntryPath,
        content: ByteString,
        mode: Int = DEFAULT_FILE_MODE,
        modificationTime: Instant = EPOCH,
    ) {
        require(!path.isDirectory) { FILE_PATH }
        val bytes = content.toByteArray()
        val fields = fields(path = path, flag = FILE_FLAG, mode = mode, modificationTime = modificationTime)
        write(fields.withSize(bytes.size.toLong())) { output.write(from = bytes, offset = 0, length = bytes.size) }
    }

    /**
     * Adds a file whose content is read from [content]: exactly [size] bytes, and nothing after them.
     *
     * @param path the path of the file; [EntryPath.isDirectory] must be false.
     * @param size the bytes of content, at least 0.
     * @param content the content; the writer reads [size] bytes and leaves it open.
     * @param mode the permission bits, from 0 to [MAXIMUM_MODE]; [DEFAULT_FILE_MODE] by default.
     * @param modificationTime the time of the last change; [EPOCH] by default.
     * @throws IllegalArgumentException if [path] is a directory, [size] is negative, [mode] lies outside its range or
     *   [content] ends before [size] bytes, which also leaves the writer failed.
     * @throws IllegalStateException if the writer is finished or failed.
     * @since 1.0.0
     */
    public suspend fun file(
        path: EntryPath,
        size: Long,
        content: ByteInput,
        mode: Int = DEFAULT_FILE_MODE,
        modificationTime: Instant = EPOCH,
    ) {
        require(!path.isDirectory) { FILE_PATH }
        require(size >= 0L) { "The size is negative" }
        val fields = fields(path = path, flag = FILE_FLAG, mode = mode, modificationTime = modificationTime)
        write(fields.withSize(size)) { copy(input = content, size = size) }
    }

    /**
     * Adds a symbolic link to [target], written relative to the directory of [path].
     *
     * @param path the path of the link; [EntryPath.isDirectory] must be false.
     * @param target the path the link points to, from the root of the archive.
     * @param modificationTime the time of the last change; [EPOCH] by default.
     * @throws IllegalArgumentException if [path] is a directory.
     * @throws IllegalStateException if the writer is finished or failed.
     * @since 1.0.0
     */
    public suspend fun symbolicLink(path: EntryPath, target: EntryPath, modificationTime: Instant = EPOCH) {
        require(!path.isDirectory) { "A link needs a path without a trailing /" }
        val fields = fields(
            path = path,
            flag = SYMBOLIC_LINK_FLAG,
            mode = LINK_MODE,
            modificationTime = modificationTime,
        )
        write(fields.withLinkName(relativeLinkName(path = path, target = target))) {}
    }

    /**
     * Adds a hard link to the earlier entry [target].
     *
     * @param path the path of the link; [EntryPath.isDirectory] must be false.
     * @param target the path of the entry the link points to, from the root of the archive.
     * @param modificationTime the time of the last change; [EPOCH] by default.
     * @throws IllegalArgumentException if [path] is a directory.
     * @throws IllegalStateException if the writer is finished or failed.
     * @since 1.0.0
     */
    public suspend fun hardLink(path: EntryPath, target: EntryPath, modificationTime: Instant = EPOCH) {
        require(!path.isDirectory) { "A link needs a path without a trailing /" }
        val fields = fields(
            path = path,
            flag = HARD_LINK_FLAG,
            mode = DEFAULT_FILE_MODE,
            modificationTime = modificationTime,
        )
        write(fields.withLinkName(nameOf(target))) {}
    }

    /**
     * Writes the two zero blocks that end the archive, unless a write failed; later calls do nothing.
     *
     * @since 1.0.0
     */
    public suspend fun finish() {
        val isComplete = state == WriterState.Open
        state = WriterState.Finished
        if (isComplete) output.write(from = zeros(END_OF_ARCHIVE_BYTES), offset = 0, length = END_OF_ARCHIVE_BYTES)
    }

    private fun fields(path: EntryPath, flag: Char, mode: Int, modificationTime: Instant): EntryFields {
        require(mode in 0..MAXIMUM_MODE) { "The mode lies between 0 and 07777" }
        return EntryFields(flag = flag, name = nameOf(path), mode = mode, modificationTime = modificationTime)
    }

    private suspend fun write(fields: EntryFields, content: suspend () -> Unit) {
        check(state == WriterState.Open) { "The writer is finished or failed" }
        state = WriterState.Failed
        val header = headerBlocks(fields)
        output.write(from = header, offset = 0, length = header.size)
        content()
        val padding = paddingOf(fields.size).toInt()
        if (padding > 0) output.write(from = zeros(padding), offset = 0, length = padding)
        state = WriterState.Open
    }

    private suspend fun copy(input: ByteInput, size: Long) {
        val chunk = ByteArray(CHUNK_BYTES)
        var remaining = size
        while (remaining > 0L) {
            val wanted = minOf(a = remaining, b = CHUNK_BYTES.toLong())
            val read = input.read(into = chunk, offset = 0, length = wanted.toInt())
            require(read > 0) { "The content ended before its size" }
            output.write(from = chunk, offset = 0, length = read)
            remaining -= read
        }
    }

    private fun nameOf(path: EntryPath): String = path.value + SEPARATOR.takeIf { path.isDirectory }.orEmpty()

    private fun zeros(count: Int): ByteArray = ByteArray(count)

    /**
     * The defaults of the writer.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default mode of a file: `0644` octal.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_FILE_MODE: Int = 0x1A4

        /**
         * The default mode of a directory: `0755` octal.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_DIRECTORY_MODE: Int = 0x1ED

        /**
         * The largest mode: `07777` octal, the permission bits with set-user-ID, set-group-ID and sticky.
         *
         * @since 1.0.0
         */
        public const val MAXIMUM_MODE: Int = 0xFFF

        /**
         * The default time of an entry: the start of 1970, so that an archive does not depend on when it was made.
         *
         * @since 1.0.0
         */
        public val EPOCH: Instant = Instant.fromEpochSeconds(0L)
    }
}
