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

private const val PARENT: String = ".."
private const val CURRENT: String = "."

internal fun symbolicLinkTarget(path: EntryPath, target: String, maximumLength: Int): EntryPath {
    if (target.length > maximumLength) {
        refuse(CompressionFailure.LimitExceeded, "a link target of at most $maximumLength characters")
    }
    if (target.startsWith(SEPARATOR)) refuse(CompressionFailure.UnsafeEntry, "a relative link target")
    val isDirectory = target.endsWith(SEPARATOR)
    val segments = path.segments.dropLast(1).toMutableList()
    val parts = target.removeSuffix(SEPARATOR).split(SEPARATOR)
    parts.filterNot { part -> part == CURRENT }.forEach { part -> step(segments = segments, part = part) }
    val suffix = SEPARATOR.takeIf { isDirectory }.orEmpty()
    return EntryPath.parse(segments.joinToString(SEPARATOR) + suffix, maximumLength)
}

internal fun relativeLinkName(path: EntryPath, target: EntryPath): String {
    val parent = path.segments.dropLast(1)
    val common = commonPrefixLength(first = parent, second = target.segments)
    val shared = minOf(a = common, b = target.segments.size - 1)
    val ups = List(parent.size - shared) { PARENT }
    val rest = target.segments.drop(shared)
    return (ups + rest).joinToString(SEPARATOR) + SEPARATOR.takeIf { target.isDirectory }.orEmpty()
}

private fun step(segments: MutableList<String>, part: String) {
    if (part != PARENT) {
        segments.add(part)
        return
    }
    if (segments.isEmpty()) refuse(CompressionFailure.UnsafeEntry, "a link target inside the archive")
    segments.removeAt(segments.lastIndex)
}

private fun commonPrefixLength(first: List<String>, second: List<String>): Int {
    var length = 0
    while (length < first.size && length < second.size && first[length] == second[length]) length++
    return length
}
