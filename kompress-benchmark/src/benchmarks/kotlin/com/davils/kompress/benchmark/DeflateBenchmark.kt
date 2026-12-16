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

package com.davils.kompress.benchmark

import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import com.davils.kompress.deflate.DeflateOptions
import com.davils.kompress.gzip.Gzip
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.io.bytestring.ByteString
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@State(Scope.Benchmark)
class DeflateBenchmark {
    @Param("1", "6", "9")
    var level: Int = DeflateOptions.DEFAULT_LEVEL

    private val data = text(PAYLOAD_BYTES)
    private var gzip = Gzip()
    private var compressed = ByteString()

    @Setup
    fun prepare() {
        gzip = Gzip(options = DeflateOptions(level = level))
        compressed = gzip.compress(data)
    }

    @Benchmark
    fun gzipCompress(): ByteString = gzip.compress(data)

    @Benchmark
    fun gzipDecompress(): ByteString = gzip.decompress(compressed)

    @Benchmark
    fun jdkGzipCompress(): Int {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { stream -> stream.write(data.toByteArray()) }
        return output.size()
    }

    @Benchmark
    fun jdkGzipDecompress(): Int = GZIPInputStream(ByteArrayInputStream(compressed.toByteArray())).use { stream ->
        stream.readAllBytes().size
    }

    private companion object {
        const val PAYLOAD_BYTES: Int = 256 * KIBIBYTE
    }
}
