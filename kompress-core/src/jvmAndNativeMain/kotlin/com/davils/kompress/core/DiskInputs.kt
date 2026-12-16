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

package com.davils.kompress.core

import com.davils.katalog.files.DiskFile

/**
 * Opens the file for reading and runs [block] with a [ByteInput] that reads it from the start to its end; the file
 * is closed when [block] returns or throws.
 *
 * @receiver the file of a katalog disk.
 * @param T the result of [block].
 * @param block reads the input.
 * @return what [block] returns.
 * @throws com.davils.katalog.files.FileException if the file cannot be opened or read.
 * @since 1.0.0
 */
public suspend fun <T> DiskFile.withByteInput(block: suspend (ByteInput) -> T): T = open().use { channel ->
    var position = 0L
    block(
        ByteInput { into, offset, length ->
            val read = channel.read(at = position, into = into, offset = offset, length = length)
            if (read > 0) position += read
            read.takeIf { count -> count > 0 } ?: -1
        },
    )
}

/**
 * Creates the file anew, failing if it exists, and runs [block] with a [ByteOutput] that writes it from the start;
 * the file is closed when [block] returns or throws.
 *
 * @receiver the file of a katalog disk.
 * @param T the result of [block].
 * @param block writes the output.
 * @return what [block] returns.
 * @throws com.davils.katalog.files.FileException if the file exists or cannot be written.
 * @since 1.0.0
 */
public suspend fun <T> DiskFile.withNewByteOutput(block: suspend (ByteOutput) -> T): T = open {
    write()
    createNew()
}.use { channel ->
    var position = 0L
    block(
        ByteOutput { from, offset, length ->
            var written = 0
            while (written < length) {
                written += channel.write(
                    at = position + written,
                    from = from,
                    offset = offset + written,
                    length = length - written,
                )
            }
            position += length
        },
    )
}
