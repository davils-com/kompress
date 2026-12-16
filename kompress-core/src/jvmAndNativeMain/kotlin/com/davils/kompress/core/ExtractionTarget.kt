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

package com.davils.kompress.core

import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.FileError
import com.davils.katalog.files.FileException
import com.davils.katalog.files.ensureExists
import com.davils.katalog.files.isEmpty
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val SEPARATOR: String = "/"

/**
 * The directory of a katalog disk the entries of an archive are extracted to, shared by the archive formats of
 * kompress.
 *
 * [into] works inside [DiskDirectory.confined], so no path and no link below the directory can lead out of it, and
 * requires the directory to be empty, so that everything in it comes from the archive; kompress never creates a link.
 * A file is created new and never overwritten: an entry whose path exists already is refused, which also refuses an
 * archive that names one file twice. Not thread safe.
 *
 * @since 1.0.0
 */
@DavilsInternal
public class ExtractionTarget private constructor(private val root: DiskDirectory) {
    /**
     * Creates the directory of [entry] and its parents.
     *
     * @param entry the path of a directory entry.
     * @throws CompressionException with [CompressionFailure.UnsafeEntry] if a file is in the way.
     * @since 1.0.0
     */
    public suspend fun directory(entry: EntryPath) {
        guarded(entry) { root.directory(entry.value).ensureExists() }
    }

    /**
     * Creates the file of [entry], with its parent directories, and lets [content] write it.
     *
     * @param entry the path of a file entry.
     * @param content writes the content of the file.
     * @throws CompressionException with [CompressionFailure.UnsafeEntry] if the path exists already or a file is in
     *   the way of a parent directory.
     * @since 1.0.0
     */
    public suspend fun file(entry: EntryPath, content: suspend (ByteOutput) -> Unit) {
        val parents = entry.segments.dropLast(1)
        if (parents.isNotEmpty()) guarded(entry) { root.directory(parents.joinToString(SEPARATOR)).ensureExists() }
        val channel = guarded(entry) {
            root.file(entry.value).open {
                write()
                createNew()
            }
        }
        channel.use { opened ->
            var position = 0L
            content(
                ByteOutput { from, offset, length ->
                    var written = 0
                    while (written < length) {
                        written += opened.write(
                            at = position + written,
                            from = from,
                            offset = offset + written,
                            length = length - written,
                        )
                    }
                    position += length
                },
            )
        }
    }

    private suspend fun <T> guarded(entry: EntryPath, block: suspend () -> T): T = try {
        block()
    } catch (failure: FileException) {
        if (failure.error !in refusedErrors) throw failure
        throw CompressionException(
            CompressionFailure.UnsafeEntry,
            "a new path inside the target directory, found ${SafeText.quoted(entry.value)}",
        )
    }

    /**
     * Opens extraction targets.
     *
     * @since 1.0.0
     */
    public companion object {
        private val refusedErrors: Set<FileError> = setOf(
            FileError.AlreadyExists,
            FileError.NotDirectory,
            FileError.IsDirectory,
            FileError.ConfinementBreach,
            FileError.LinkLoop,
        )

        /**
         * Runs [block] with the target [directory], confined below it.
         *
         * @param T the result of [block].
         * @param directory the empty directory to extract to.
         * @param block extracts the entries.
         * @return what [block] returns.
         * @throws CompressionException with [CompressionFailure.UnsafeEntry] if [directory] is not empty.
         * @throws com.davils.katalog.files.FileException if the disk fails.
         * @since 1.0.0
         */
        public suspend fun <T> into(directory: DiskDirectory, block: suspend (ExtractionTarget) -> T): T {
            if (!directory.isEmpty()) {
                throw CompressionException(CompressionFailure.UnsafeEntry, "an empty directory to extract to")
            }
            return directory.confined { root -> block(ExtractionTarget(root)) }
        }
    }
}
