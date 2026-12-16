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

import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.Sink
import kotlinx.io.buffered
import kotlinx.io.bytestring.ByteString
import kotlinx.io.write
import kotlinx.io.writeIntLe
import kotlinx.io.writeLongLe
import kotlinx.io.writeShortLe

internal class ZipOutput(sink: RawSink) {
    private val sink: Sink = sink.buffered()

    var position: Long = 0L
        private set

    fun u16(value: Int) {
        sink.writeShortLe(value.toShort())
        position += 2
    }

    fun u32(value: Long) {
        sink.writeIntLe(value.toInt())
        position += INT_WIDTH
    }

    fun u64(value: Long) {
        sink.writeLongLe(value)
        position += ZIP64_WIDTH
    }

    fun bytes(bytes: ByteArray) {
        sink.write(bytes)
        position += bytes.size
    }

    fun bytes(bytes: ByteString) {
        sink.write(bytes)
        position += bytes.size
    }

    fun write(source: Buffer, byteCount: Long) {
        sink.write(source, byteCount)
        position += byteCount
    }

    fun flush() {
        sink.flush()
    }

    fun close() {
        sink.close()
    }
}
