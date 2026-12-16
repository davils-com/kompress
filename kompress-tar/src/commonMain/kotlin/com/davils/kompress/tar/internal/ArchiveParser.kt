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

package com.davils.kompress.tar.internal

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.EntryPath
import com.davils.kompress.tar.TarEntry
import com.davils.kompress.tar.TarEntryType
import com.davils.kompress.tar.TarLimits
import kotlin.time.Instant

private const val ROOT: String = "."
private const val ENTRY_NAME: String = "an entry name"
private const val END_OF_ARCHIVE: String = "the two zero blocks that end the archive"

internal class ArchiveParser(private val input: ArchiveInput, private val limits: TarLimits) {
    private val block = ByteArray(BLOCK_SIZE)
    private val global = PaxAttributes()
    private val pending = PendingMetadata()
    private var entries = 0
    private var totalBytes = 0L

    suspend fun next(): TarEntry? {
        var entry: TarEntry? = null
        var isEnded = false
        while (entry == null && !isEnded) {
            val header = readHeader()
            isEnded = header == null
            entry = header?.let { read -> consume(read) }
        }
        if (isEnded) finish()
        return entry
    }

    private suspend fun readHeader(): Header? {
        if (!input.readBlock(block)) refuse(CompressionFailure.Truncated, END_OF_ARCHIVE)
        if (isZero(bytes = block, from = 0, to = BLOCK_SIZE)) return null
        return parseHeader(block)
    }

    private suspend fun finish() {
        if (!pending.isEmpty) refuse(CompressionFailure.Corrupt, "an entry after its extended header")
        if (!input.readBlock(block)) refuse(CompressionFailure.Truncated, END_OF_ARCHIVE)
        if (!isZero(bytes = block, from = 0, to = BLOCK_SIZE)) refuse(CompressionFailure.Corrupt, END_OF_ARCHIVE)
        input.checkPadding()
    }

    private suspend fun consume(header: Header): TarEntry? = when (header.kind) {
        HeaderKind.File -> entryOf(header = header, type = TarEntryType.File)
        HeaderKind.HardLink -> entryOf(header = header, type = TarEntryType.HardLink)
        HeaderKind.SymbolicLink -> entryOf(header = header, type = TarEntryType.SymbolicLink)
        HeaderKind.CharacterDevice -> entryOf(header = header, type = TarEntryType.CharacterDevice)
        HeaderKind.BlockDevice -> entryOf(header = header, type = TarEntryType.BlockDevice)
        HeaderKind.Directory -> entryOf(header = header, type = TarEntryType.Directory)
        HeaderKind.Fifo -> entryOf(header = header, type = TarEntryType.Fifo)
        HeaderKind.LocalAttributes -> localAttributes(header)
        HeaderKind.GlobalAttributes -> globalAttributes(header)
        HeaderKind.LongName -> longNameRead(header)
        HeaderKind.LongLinkName -> longLinkNameRead(header)
    }

    private suspend fun longNameRead(header: Header): TarEntry? {
        pending.longName(longName(header))
        return null
    }

    private suspend fun longLinkNameRead(header: Header): TarEntry? {
        pending.longLinkName(longName(header))
        return null
    }

    private suspend fun localAttributes(header: Header): TarEntry? {
        val attributes = PaxAttributes()
        readPaxRecords(data = metadata(header), target = attributes, isGlobal = false)
        pending.attributes(attributes)
        return null
    }

    private suspend fun globalAttributes(header: Header): TarEntry? {
        if (!pending.isEmpty) refuse(CompressionFailure.Corrupt, "a global header outside of an entry")
        count()
        readPaxRecords(data = metadata(header), target = global, isGlobal = true)
        return null
    }

    private suspend fun metadata(header: Header): ByteArray {
        if (header.size > limits.maximumHeaderBytes) {
            refuse(CompressionFailure.LimitExceeded, "an extended header of at most ${limits.maximumHeaderBytes} bytes")
        }
        val data = ByteArray(header.size.toInt())
        input.readFully(into = data, length = data.size, expected = "the extended header")
        input.skip(count = paddingOf(header.size), expected = "the padding of the extended header")
        return data
    }

    private suspend fun longName(header: Header): ByteArray {
        val data = metadata(header)
        val name = cString(block = data, offset = 0, length = data.size)
        val isTerminated = isZero(bytes = data, from = name.size, to = data.size)
        if (!isTerminated) refuse(CompressionFailure.Corrupt, "a long name followed by nothing but zeros")
        return name
    }

    private fun entryOf(header: Header, type: TarEntryType): TarEntry? {
        count()
        val local = pending.attributes
        val name = text(PaxKeyword.Path, local) ?: utf8(pending.longName ?: header.name, ENTRY_NAME)
        val linkName = text(PaxKeyword.LinkPath, local)
        val linkBytes = pending.longLinkName ?: header.linkName
        val paxSize = text(PaxKeyword.Size, local)?.let { value -> decimal(text = value, what = "pax size") }
        val size = paxSize ?: header.size
        checkSize(type = type, size = size)
        val time = text(PaxKeyword.ModificationTime, local)?.let(::paxTime)
            ?: Instant.fromEpochSeconds(header.modificationTime)
        val owners = Owners(header = header, local = local)
        pending.clear()
        val path = pathOf(name = name, type = type) ?: return null
        return TarEntry(
            path = path,
            type = type,
            size = size,
            mode = header.mode,
            modificationTime = time,
            linkTarget = linkTarget(type = type, path = path) { linkName ?: utf8(linkBytes, "a link name") },
            userId = owners.userId,
            groupId = owners.groupId,
            userName = owners.userName,
            groupName = owners.groupName,
        )
    }

    private fun count() {
        entries++
        if (entries > limits.maximumEntries) {
            refuse(CompressionFailure.LimitExceeded, "at most ${limits.maximumEntries} entries")
        }
    }

    private fun checkSize(type: TarEntryType, size: Long) {
        if (type != TarEntryType.File && size != 0L) refuse(CompressionFailure.Corrupt, "no content for a $type")
        if (size > limits.maximumEntryBytes) {
            refuse(CompressionFailure.LimitExceeded, "an entry of at most ${limits.maximumEntryBytes} bytes")
        }
        totalBytes += size
        if (totalBytes > limits.maximumTotalBytes) {
            refuse(CompressionFailure.LimitExceeded, "entries of at most ${limits.maximumTotalBytes} bytes in total")
        }
    }

    private fun pathOf(name: String, type: TarEntryType): EntryPath? {
        val relative = withoutCurrentDirectory(name)
        val isDirectory = type == TarEntryType.Directory
        val isRoot = isDirectory && name.isNotEmpty() && (relative.isEmpty() || relative == ROOT)
        if (isRoot) return null
        val marked = relative + SEPARATOR.takeIf { isDirectory && !relative.endsWith(SEPARATOR) }.orEmpty()
        val path = EntryPath.parse(marked, limits.maximumNameLength)
        if (path.isDirectory != isDirectory) refuse(CompressionFailure.Corrupt, "a trailing / on directories only")
        return path
    }

    private fun linkTarget(type: TarEntryType, path: EntryPath, linkName: () -> String): EntryPath? {
        val maximum = limits.maximumNameLength
        return when (type) {
            TarEntryType.HardLink -> EntryPath.parse(withoutCurrentDirectory(linkName()), maximum)

            TarEntryType.SymbolicLink -> symbolicLinkTarget(path = path, target = linkName(), maximumLength = maximum)

            TarEntryType.File,
            TarEntryType.Directory,
            TarEntryType.CharacterDevice,
            TarEntryType.BlockDevice,
            TarEntryType.Fifo,
            -> null
        }
    }

    private fun text(keyword: PaxKeyword, local: PaxAttributes?): String? {
        val value = local?.get(keyword) ?: global[keyword]
        return value?.takeUnless { text -> text.isEmpty() }
    }

    private inner class Owners(header: Header, local: PaxAttributes?) {
        val userId: Long = text(PaxKeyword.UserId, local)?.let { value -> decimal(text = value, what = "pax uid") }
            ?: header.userId
        val groupId: Long = text(PaxKeyword.GroupId, local)?.let { value -> decimal(text = value, what = "pax gid") }
            ?: header.groupId
        val userName: String = text(PaxKeyword.UserName, local) ?: utf8(header.userName, "a user name")
        val groupName: String = text(PaxKeyword.GroupName, local) ?: utf8(header.groupName, "a group name")
    }
}
