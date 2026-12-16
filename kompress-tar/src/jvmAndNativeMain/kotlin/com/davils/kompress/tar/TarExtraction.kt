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

package com.davils.kompress.tar

import com.davils.katalog.files.DiskDirectory
import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.ByteOutput
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.ExtractionTarget
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val CHUNK_BYTES: Int = 64 * 1_024

/**
 * Extracts the remaining entries of the archive into [directory], which must exist and be empty.
 *
 * Only files and directories are created, confined below [directory] through `ExtractionTarget` of kompress-core:
 * no path can leave it, a file is created new and never overwritten, so an archive that names a path twice or puts a
 * file where a directory is needed is refused with [CompressionFailure.UnsafeEntry]. A directory entry for a
 * directory that exists already is accepted. Links, device files and FIFOs are never created: [specialEntries]
 * decides whether they refuse the archive, the default, or are skipped. Modes, times and owners are not applied. On a
 * refusal the directory keeps what was extracted before it, so the caller discards the directory. Every limit of the
 * reader applies.
 *
 * @receiver the reader, positioned before the first entry to extract.
 * @param directory the empty directory of a katalog disk to extract to.
 * @param specialEntries what to do with links, device files and FIFOs; [SpecialEntryPolicy.Refuse] by default.
 * @return how many files and directories were extracted.
 * @throws CompressionException if the archive is refused, [directory] is not empty or an entry is unsafe.
 * @throws com.davils.katalog.files.FileException if the disk fails.
 * @since 1.0.0
 */
public suspend fun TarReader.extractTo(
    directory: DiskDirectory,
    specialEntries: SpecialEntryPolicy = SpecialEntryPolicy.Refuse,
): Int = ExtractionTarget.into(directory) { target ->
    var extracted = 0
    var entry = next()
    while (entry != null) {
        extracted += extract(target = target, entry = entry, specialEntries = specialEntries)
        entry = next()
    }
    extracted
}

private suspend fun TarReader.extract(
    target: ExtractionTarget,
    entry: TarEntry,
    specialEntries: SpecialEntryPolicy,
): Int = when (entry.type) {
    TarEntryType.File -> file(target = target, entry = entry)

    TarEntryType.Directory -> directory(target = target, entry = entry)

    TarEntryType.HardLink,
    TarEntryType.SymbolicLink,
    TarEntryType.CharacterDevice,
    TarEntryType.BlockDevice,
    TarEntryType.Fifo,
    -> special(entry = entry, specialEntries = specialEntries)
}

private suspend fun TarReader.file(target: ExtractionTarget, entry: TarEntry): Int {
    target.file(entry.path) { output -> copy(input = content(), output = output) }
    return 1
}

private suspend fun directory(target: ExtractionTarget, entry: TarEntry): Int {
    target.directory(entry.path)
    return 1
}

private fun special(entry: TarEntry, specialEntries: SpecialEntryPolicy): Int = when (specialEntries) {
    SpecialEntryPolicy.Refuse -> refused(entry)
    SpecialEntryPolicy.Skip -> 0
}

private fun refused(entry: TarEntry): Nothing = throw CompressionException(
    CompressionFailure.UnsafeEntry,
    "a file or a directory, found the ${entry.type} ${SafeText.quoted(entry.path.value)}",
)

private suspend fun copy(input: ByteInput, output: ByteOutput) {
    val chunk = ByteArray(CHUNK_BYTES)
    var read = input.read(into = chunk, offset = 0, length = chunk.size)
    while (read > 0) {
        output.write(from = chunk, offset = 0, length = read)
        read = input.read(into = chunk, offset = 0, length = chunk.size)
    }
}
