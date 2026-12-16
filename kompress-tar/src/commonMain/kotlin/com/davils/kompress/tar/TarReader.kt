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
import com.davils.kompress.tar.internal.ArchiveInput
import com.davils.kompress.tar.internal.ArchiveParser
import com.davils.kompress.tar.internal.EntryContent
import com.davils.kompress.tar.internal.ReaderState

/**
 * Reads a tar archive in the ustar or pax format of POSIX (IEEE Std 1003.1, the description of `pax`), and the GNU
 * format as far as it agrees with them, entry by entry from [input], suspending while [input] waits.
 *
 * [next] returns the entries one after the other; the content of the current entry is read through [content] before
 * the next call of [next], which skips what was not read. Every header is checked: its checksum (the unsigned sum of
 * POSIX or the signed sum of old writers), its magic (`ustar\0` with version `00`, or the GNU `ustar  \0`), every
 * numeric field (octal digits ended by NUL or space, or the base-256 numbers of GNU for large values), and the end of
 * the archive: two zero blocks, followed by nothing but at most 1 MiB of zero padding. pax extended headers (`x`)
 * supply `path`, `linkpath`, `size`, `mtime`, `uid`, `gid`, `uname` and `gname` and ignore other keywords; global pax
 * headers (`g`) apply to every following entry; GNU long names (`L`) and long link names (`K`) are read. Names are
 * UTF-8; a leading `./` is dropped, and the entry `./` of the root directory itself is passed over.
 *
 * Refused with [com.davils.kompress.core.CompressionException]: a wrong checksum
 * ([com.davils.kompress.core.CompressionFailure.ChecksumMismatch]); a malformed field, a lone zero block or
 * content on an entry that has none ([com.davils.kompress.core.CompressionFailure.Corrupt]); an archive that ends
 * early ([com.davils.kompress.core.CompressionFailure.Truncated]); other bytes after the end
 * ([com.davils.kompress.core.CompressionFailure.TrailingData]); sparse files, other entry types, other formats and
 * names that are not UTF-8 ([com.davils.kompress.core.CompressionFailure.Unsupported]); a name or a link target that
 * is absolute, contains `..` that leaves the archive or is otherwise unsafe as an
 * [com.davils.kompress.core.EntryPath] ([com.davils.kompress.core.CompressionFailure.UnsafeEntry]); and every bound
 * of [limits] ([com.davils.kompress.core.CompressionFailure.LimitExceeded]), checked before the data is read. After a
 * refusal, or when a read of [input] fails or is cancelled, the reader is unusable.
 *
 * A `.tar.gz` is read by handing the reader a [ByteInput] over the decompressed bytes, such as
 * `ByteInput { into, offset, length -> refilling.topUp(); gunzipped.readAtMostTo(into, offset, offset + length) }`
 * with `gunzipped = Gzip().decompressing(refilling).buffered()` over a `RefillingSource` of kompress-core. Not thread
 * safe; [input] stays open and belongs to the caller.
 *
 * @param input the archive.
 * @param limits the bounds of the archive.
 * @since 1.0.0
 */
public class TarReader(input: ByteInput, limits: TarLimits = TarLimits.Default) {
    private val archive = ArchiveInput(input)
    private val parser = ArchiveParser(input = archive, limits = limits)
    private var current: EntryContent? = null
    private var state = ReaderState.Reading

    /**
     * Skips what is left of the current entry and reads the header of the next one.
     *
     * @return the next entry, or null after the end of the archive, which has then been checked to the end of the
     *   input.
     * @throws com.davils.kompress.core.CompressionException if the archive is refused, as the class describes.
     * @throws IllegalStateException if an earlier call failed.
     * @since 1.0.0
     */
    public suspend fun next(): TarEntry? {
        check(state != ReaderState.Failed) { "The reader failed on an earlier entry" }
        if (state == ReaderState.Ended) return null
        state = ReaderState.Failed
        current?.finish()
        current = null
        val entry = parser.next()
        current = entry?.let { read -> EntryContent(input = archive, size = read.size) }
        state = ReaderState.Reading
        if (entry == null) state = ReaderState.Ended
        return entry
    }

    /**
     * The content of the entry [next] returned last: exactly [TarEntry.size] bytes, then the end. A read throws
     * [com.davils.kompress.core.CompressionException] with [com.davils.kompress.core.CompressionFailure.Truncated] if
     * the archive ends first, and [IllegalStateException] after [next] moved on.
     *
     * @return the content of the current entry.
     * @throws IllegalStateException if [next] has not returned an entry yet or returned null.
     * @since 1.0.0
     */
    public fun content(): ByteInput = checkNotNull(current) { "No entry is current; call next() first" }
}
