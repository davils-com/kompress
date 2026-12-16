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

import kotlin.time.Instant

internal class EntryFields(
    val flag: Char,
    val name: String,
    val mode: Int,
    val modificationTime: Instant,
    val size: Long = 0L,
    val linkName: String = "",
) {
    fun withSize(size: Long): EntryFields = EntryFields(
        flag = flag,
        name = name,
        mode = mode,
        modificationTime = modificationTime,
        size = size,
        linkName = linkName,
    )

    fun withLinkName(linkName: String): EntryFields = EntryFields(
        flag = flag,
        name = name,
        mode = mode,
        modificationTime = modificationTime,
        size = size,
        linkName = linkName,
    )
}
