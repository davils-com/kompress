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

package com.davils.kompress.zip.internal

internal const val LOCAL_SIGNATURE: Long = 0x04034b50L
internal const val CENTRAL_SIGNATURE: Long = 0x02014b50L
internal const val END_SIGNATURE: Long = 0x06054b50L
internal const val ZIP64_END_SIGNATURE: Long = 0x06064b50L
internal const val ZIP64_LOCATOR_SIGNATURE: Long = 0x07064b50L
internal const val DESCRIPTOR_SIGNATURE: Long = 0x08074b50L

internal const val LOCAL_HEADER_SIZE: Int = 30
internal const val CENTRAL_HEADER_SIZE: Int = 46
internal const val END_SIZE: Int = 22
internal const val ZIP64_END_SIZE: Int = 56
internal const val ZIP64_END_FIXED_SIZE: Long = 44L
internal const val ZIP64_END_LEADING_SIZE: Long = 12L
internal const val ZIP64_LOCATOR_SIZE: Int = 20

internal const val MAXIMUM_FIELD_BYTES: Int = 65_535
internal const val SHORT_SENTINEL: Long = 0xFFFFL
internal const val INT_SENTINEL: Long = 0xFFFFFFFFL
internal const val SHORT_WIDTH: Int = 4
internal const val ZIP64_WIDTH: Int = 8
internal const val INT_WIDTH: Int = 4

internal const val ZIP64_EXTRA_ID: Int = 0x0001
internal const val STRONG_ENCRYPTION_EXTRA_ID: Int = 0x0017
internal const val AES_EXTRA_ID: Int = 0x9901

internal const val FLAG_ENCRYPTED: Int = 0x0001
internal const val FLAG_DESCRIPTOR: Int = 0x0008
internal const val FLAG_PATCHED: Int = 0x0020
internal const val FLAG_STRONG_ENCRYPTION: Int = 0x0040
internal const val FLAG_UTF8: Int = 0x0800
internal const val FLAG_MASKED_HEADERS: Int = 0x2000

internal const val HOST_UNIX: Int = 3
internal const val HOST_DARWIN: Int = 19
internal const val MODE_TYPE_MASK: Int = 0xF000
internal const val MODE_DIRECTORY: Int = 0x4000
internal const val MODE_LINK: Int = 0xA000
internal const val MODE_PERMISSIONS: Int = 0xFFF
internal const val MODE_FILE: Int = 0x81A4
internal const val DOS_DIRECTORY: Int = 0x10
internal const val MODE_DIRECTORY_DEFAULT: Int = 0x41ED

internal const val VERSION_STORED: Int = 10
internal const val VERSION_DEFLATED: Int = 20
internal const val VERSION_ZIP64: Int = 45
internal const val VERSION_MADE_BY: Int = (HOST_UNIX shl 8) or VERSION_ZIP64
