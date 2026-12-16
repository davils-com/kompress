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

package com.davils.kompress.deflate.internal

internal const val ZLIB_METHOD_AND_WINDOW: Int = 0x78
internal const val ZLIB_METHOD_MASK: Int = 0x0F
internal const val ZLIB_DEFLATED: Int = 8
internal const val ZLIB_WINDOW_SHIFT: Int = 4
internal const val ZLIB_WINDOW_OFFSET: Int = 8
internal const val ZLIB_MAXIMUM_WINDOW_INFO: Int = 7
internal const val ZLIB_CHECK_DIVISOR: Int = 31
internal const val ZLIB_PRESET_DICTIONARY: Int = 0x20
internal const val ZLIB_LEVEL_SHIFT: Int = 6
internal const val INT_BYTES: Int = 4
internal const val UNSIGNED_INT_MASK: Long = 0xFFFFFFFFL

private val levelFlags: IntArray = intArrayOf(0, 0, 1, 1, 1, 1, 2, 3, 3, 3)

internal fun zlibLevelFlagOf(level: Int): Int = levelFlags[level]
