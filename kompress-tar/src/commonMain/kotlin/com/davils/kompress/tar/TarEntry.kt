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

import com.davils.kompress.core.EntryPath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

private const val NO_TARGET: String = "none"

/**
 * The header of one entry of a tar archive, as [TarReader.next] returns it, with every pax and GNU extension already
 * applied. The content of the entry is read through [TarReader.content]. An entry is immutable.
 *
 * @property path the safe path of the entry; [EntryPath.isDirectory] is true exactly for a [TarEntryType.Directory].
 * @property type the kind of the entry.
 * @property size the bytes of content, 0 for every kind but [TarEntryType.File].
 * @property mode the permission bits, from 0 to `07777` octal, such as `0644`.
 * @property modificationTime the time of the last change, to the nanosecond when a pax header records it.
 * @property linkTarget for a link, the entry it points to as a path from the root of the archive: a hard link names
 *   it directly, a symbolic link is resolved against its own directory; null for every other kind.
 * @property userId the numeric owner.
 * @property groupId the numeric group.
 * @property userName the name of the owner, empty if the archive records none.
 * @property groupName the name of the group, empty if the archive records none.
 * @since 1.0.0
 */
public class TarEntry internal constructor(
    public val path: EntryPath,
    public val type: TarEntryType,
    public val size: Long,
    public val mode: Int,
    public val modificationTime: Instant,
    public val linkTarget: EntryPath?,
    public val userId: Long,
    public val groupId: Long,
    public val userName: String,
    public val groupName: String,
) {
    /**
     * Compares every property.
     *
     * @param other the other object.
     * @return true if [other] is an entry with the same properties.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean = other is TarEntry &&
        path == other.path &&
        type == other.type &&
        size == other.size &&
        mode == other.mode &&
        modificationTime == other.modificationTime &&
        linkTarget == other.linkTarget &&
        userId == other.userId &&
        groupId == other.groupId &&
        userName == other.userName &&
        groupName == other.groupName

    /**
     * Hashes every property.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = listOf(
        path,
        type,
        size,
        mode,
        modificationTime,
        linkTarget,
        userId,
        groupId,
        userName,
        groupName,
    ).hashCode()

    /**
     * Shows every property; names from the archive are escaped.
     *
     * @return the entry as text.
     * @since 1.0.0
     */
    override fun toString(): String = "TarEntry(path=$path, type=$type, size=$size, mode=$mode, " +
        "modificationTime=$modificationTime, linkTarget=${linkTarget ?: NO_TARGET}, " +
        "userId=$userId, groupId=$groupId, userName=${SafeText.quoted(userName)}, groupName=${SafeText.quoted(groupName)})"
}
