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

package com.davils.kompress.gzip.internal

internal const val FIRST_MAGIC: Int = 0x1F
internal const val SECOND_MAGIC: Int = 0x8B
internal const val DEFLATED: Int = 8
internal const val BYTE_BITS: Int = 8
internal const val INT_BITS: Int = 32
internal const val UNSIGNED_INT_MASK: Long = 0xFFFFFFFFL
internal const val SHORT_MASK: Long = 0xFFFFL
internal const val HEADER_CHECK_FLAG: Int = 0x02
internal const val EXTRA_FLAG: Int = 0x04
internal const val NAME_FLAG: Int = 0x08
internal const val COMMENT_FLAG: Int = 0x10
internal const val RESERVED_FLAGS: Int = 0xE0
internal const val UNKNOWN_SYSTEM: Int = 0xFF
internal const val SLOWEST_EXTRA_FLAGS: Int = 2
internal const val FASTEST_EXTRA_FLAGS: Int = 4
internal const val TIME_AND_SYSTEM_BYTES: Int = 6
internal const val FAST_LEVEL: Int = 2
internal const val SCRATCH_SIZE: Int = 8_192
