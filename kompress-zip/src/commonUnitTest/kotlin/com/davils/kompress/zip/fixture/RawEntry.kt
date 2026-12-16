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

package com.davils.kompress.zip.fixture

import com.davils.kompress.core.compress
import com.davils.kompress.deflate.Deflate
import kotlinx.io.bytestring.ByteString

private const val UTF8_FLAG: Int = 0x0800
private const val UNIX_MADE_BY: Int = 0x031E
private const val REGULAR_FILE: Long = 0x81A40000L
private const val DEFLATED: Int = 8

internal class RawEntry(name: String, content: ByteArray) {
    var name: ByteArray = name.encodeToByteArray()
    var localName: ByteArray = this.name
    var data: ByteArray = content
    var method: Int = 0
    var localMethod: Int? = null
    var flags: Int = UTF8_FLAG
    var localFlags: Int? = null
    var crc: Long = crcOf(content)
    var localCrc: Long? = null
    var size: Long = content.size.toLong()
    var localSize: Long? = null
    var compressedSize: Long = content.size.toLong()
    var localCompressedSize: Long? = null
    var centralExtra: ByteArray = ByteArray(0)
    var localExtra: ByteArray = ByteArray(0)
    var comment: ByteArray = ByteArray(0)
    var madeBy: Int = UNIX_MADE_BY
    var external: Long = REGULAR_FILE
    var disk: Int = 0
    var time: Int = 0
    var date: Int = 0x21
    var offset: Long? = null
    var descriptor: ByteArray = ByteArray(0)

    companion object {
        fun deflated(name: String, content: ByteArray): RawEntry {
            val entry = RawEntry(name = name, content = content)
            val compressed = Deflate().compress(ByteString(content))
            entry.data = compressed.toByteArray()
            entry.method = DEFLATED
            entry.compressedSize = entry.data.size.toLong()
            return entry
        }
    }
}
