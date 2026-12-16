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

package com.davils.kompress.zip

import com.davils.kompress.core.EntryPath

private const val NONE: String = "none"

/**
 * An entry of a [ZipArchive], as its central directory records it after [ZipArchive.open] checked it.
 *
 * Every value is checked: the path is safe, the sizes agree with the local header and the data descriptor and fit
 * the [ZipLimits], and the content lies inside the archive without overlapping another entry. The content itself is
 * checked when [ZipArchive.read] reads it. An entry is immutable and safe to share between threads.
 *
 * @property path the safe path of the entry.
 * @property kind whether the entry is a file, a directory or a link.
 * @property method how the content is compressed.
 * @property size the size of the content in bytes.
 * @property compressedSize the size of the compressed content in bytes.
 * @property crc32 the CRC-32 of the content, from 0 to 2^32 - 1.
 * @property modified the time of last modification, or null if the archive records an invalid one.
 * @property mode the permission bits of Unix, from 0 to `0xFFF`, or null if the entry was not made on Unix.
 * @property dataOffset the position of the compressed content in the archive.
 * @property ordinal the index of the entry in the central directory.
 * @since 1.0.0
 */
public class ZipEntry internal constructor(
    public val path: EntryPath,
    public val kind: ZipEntryKind,
    public val method: ZipMethod,
    public val size: Long,
    public val compressedSize: Long,
    public val crc32: Long,
    public val modified: ZipTimestamp?,
    public val mode: Int?,
    internal val dataOffset: Long,
    internal val ordinal: Int,
) {
    private val identity: List<Any?>
        get() = listOf(path, kind, method, size, compressedSize, crc32, modified, mode, dataOffset)

    /**
     * Compares every recorded value and the position of the content.
     *
     * @param other the other object.
     * @return true if [other] is the same entry.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is ZipEntry && identity == other.identity

    /**
     * Hashes every recorded value and the position of the content.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = identity.hashCode()

    /**
     * Shows the entry with its path escaped.
     *
     * @return the entry as text.
     * @since 1.0.0
     */
    override fun toString(): String = "ZipEntry(path=$path, kind=$kind, method=$method, size=$size, " +
        "compressedSize=$compressedSize, crc32=$crc32, modified=${modified ?: NONE}, mode=${mode ?: NONE})"
}
