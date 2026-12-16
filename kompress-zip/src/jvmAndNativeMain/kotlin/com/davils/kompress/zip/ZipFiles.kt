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

package com.davils.kompress.zip

import com.davils.katalog.files.DiskDirectory
import com.davils.katalog.files.DiskFile
import com.davils.katalog.files.WriteOptions
import com.davils.katalog.files.write
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.ExtractionTarget
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.zip.internal.ChannelInput
import com.davils.kompress.zip.internal.refuse
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * Opens the zip archive in this file, runs [block] with it and closes the file afterwards, also when [block] throws.
 *
 * The archive is checked as [ZipArchive.open] does before [block] runs; [block] must not keep the archive, because
 * the file is closed when it returns.
 *
 * @receiver the file of a katalog disk.
 * @param T the result of [block].
 * @param limits the bounds of the archive; [ZipLimits.Default] by default.
 * @param block reads the archive.
 * @return what [block] returns.
 * @throws com.davils.kompress.core.CompressionException as [ZipArchive.open] does.
 * @throws com.davils.katalog.files.FileException if the file cannot be opened or read.
 * @since 1.0.0
 */
public suspend fun <T> DiskFile.openZip(limits: ZipLimits = ZipLimits.Default, block: suspend (ZipArchive) -> T): T =
    open().use { channel ->
        val input = ChannelInput(channel = channel, size = channel.size().bytes)
        block(ZipArchive.open(input = input, limits = limits))
    }

/**
 * Extracts every entry of the archive into [directory], which must exist and be empty.
 *
 * Extraction is confined below [directory]: directories are created, files are created new and never overwrite
 * anything, and no path or link on the disk can lead out of [directory]. An archive with a link is refused before
 * anything is written. Every file is checked against its size and CRC-32 while it is written; when an entry fails,
 * extraction stops and leaves what it wrote so far, including the failed file, which the caller removes.
 *
 * @receiver the archive.
 * @param directory the empty directory to extract to.
 * @throws com.davils.kompress.core.CompressionException with [CompressionFailure.UnsafeEntry] if the archive has a
 *   link, [directory] is not empty or an entry would overwrite something or leave [directory]; and as
 *   [ZipArchive.read] does.
 * @throws com.davils.katalog.files.FileException if the disk fails.
 * @since 1.0.0
 */
public suspend fun ZipArchive.extractTo(directory: DiskDirectory) {
    val link = entries.firstOrNull { entry -> entry.kind == ZipEntryKind.Link }
    if (link != null) refuse(CompressionFailure.UnsafeEntry, "no links, found ${SafeText.quoted(link.path.value)}")
    ExtractionTarget.into(directory) { target ->
        entries.forEach { entry ->
            when (entry.kind == ZipEntryKind.Directory) {
                true -> target.directory(entry.path)
                false -> target.file(entry.path) { output -> read(entry = entry, output = output) }
            }
        }
    }
}

/**
 * Writes a zip archive to this file through a [ZipWriter] that [content] fills, atomically and durably unless
 * [options] say otherwise: a reader sees the old file or the whole archive, never a part of it.
 *
 * @receiver the file of a katalog disk.
 * @param timestamp the time of last modification of every entry; [ZipTimestamp.Default] by default.
 * @param deflate the options of DEFLATE for deflated entries; [DeflateOptions.Default] by default.
 * @param options declares parents, permissions, what happens to an existing file and whether to write in place.
 * @param content writes the entries; the writer is closed when it returns and must not escape.
 * @throws com.davils.katalog.files.FileException if the file cannot be written.
 * @throws com.davils.kompress.core.CompressionException as the functions of [ZipWriter] do.
 * @since 1.0.0
 */
public suspend fun DiskFile.writeZip(
    timestamp: ZipTimestamp = ZipTimestamp.Default,
    deflate: DeflateOptions = DeflateOptions.Default,
    options: WriteOptions.() -> Unit = {},
    content: (ZipWriter) -> Unit,
) {
    write(options = options) { sink ->
        ZipWriter(sink = sink, timestamp = timestamp, options = deflate).use { writer -> content(writer) }
    }
}
