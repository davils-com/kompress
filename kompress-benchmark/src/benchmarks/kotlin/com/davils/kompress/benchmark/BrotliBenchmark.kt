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

import com.davils.kompress.brotli.Brotli
import com.davils.kompress.brotli.BrotliOptions
import com.davils.kompress.core.compress
import com.davils.kompress.core.decompress
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import kotlinx.io.bytestring.ByteString

@State(Scope.Benchmark)
class BrotliBenchmark {
    @Param("1", "5", "9", "11")
    var quality: Int = BrotliOptions.Default.quality

    private val data = text(PAYLOAD_BYTES)
    private var brotli = Brotli()
    private var compressed = ByteString()

    @Setup
    fun prepare() {
        brotli = Brotli(options = BrotliOptions(quality = quality))
        compressed = brotli.compress(data)
    }

    @Benchmark
    fun compress(): ByteString = brotli.compress(data)

    @Benchmark
    fun decompress(): ByteString = brotli.decompress(compressed)

    private companion object {
        const val PAYLOAD_BYTES: Int = 256 * KIBIBYTE
    }
}
