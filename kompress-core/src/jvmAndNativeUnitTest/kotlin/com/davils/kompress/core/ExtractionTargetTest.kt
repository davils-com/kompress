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

@file:OptIn(DavilsInternal::class)

package com.davils.kompress.core

import com.davils.katalog.files.Disk
import com.davils.katalog.files.readText
import com.davils.katalog.files.withTempDirectory
import com.davils.katalog.files.write
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext

private fun disk(): Disk = Disk(EmptyCoroutineContext)

private suspend fun ExtractionTarget.text(path: String, text: String) {
    file(EntryPath.parse(path)) { output ->
        val bytes = text.encodeToByteArray()
        output.write(from = bytes, offset = 0, length = bytes.size)
    }
}

class ExtractionTargetTest : FunSpec({
    test("creates directories and files below the target") {
        runTest {
            disk().withTempDirectory { directory ->
                ExtractionTarget.into(directory) { target ->
                    target.directory(EntryPath.parse("empty/"))
                    target.text(path = "docs/guide/a.txt", text = "alpha")
                    target.text(path = "b.txt", text = "beta")
                }
                directory.file("docs/guide/a.txt").readText() shouldBe "alpha"
                directory.file("b.txt").readText() shouldBe "beta"
            }
        }
    }

    test("refuses a directory that is not empty") {
        runTest {
            disk().withTempDirectory { directory ->
                directory.file("present").write("x")
                shouldThrow<CompressionException> { ExtractionTarget.into(directory) { } }
                    .failure shouldBe CompressionFailure.UnsafeEntry
            }
        }
    }

    test("never overwrites a file and never writes through one") {
        runTest {
            disk().withTempDirectory { directory ->
                ExtractionTarget.into(directory) { target ->
                    target.text(path = "a", text = "first")
                    shouldThrow<CompressionException> { target.text(path = "a", text = "second") }
                        .failure shouldBe CompressionFailure.UnsafeEntry
                    shouldThrow<CompressionException> { target.text(path = "a/b", text = "below") }
                        .failure shouldBe CompressionFailure.UnsafeEntry
                    shouldThrow<CompressionException> { target.directory(EntryPath.parse("a/")) }
                        .failure shouldBe CompressionFailure.UnsafeEntry
                }
                directory.file("a").readText() shouldBe "first"
            }
        }
    }

    test("reads and writes files through suspending input and output") {
        runTest {
            disk().withTempDirectory { directory ->
                val file = directory.file("data")
                val bytes = "kompress".encodeToByteArray()
                file.withNewByteOutput { output -> output.write(from = bytes, offset = 0, length = bytes.size) }
                val read = ByteArray(bytes.size)
                val count = file.withByteInput { input -> input.read(into = read, offset = 0, length = read.size) }
                count shouldBe bytes.size
                read.decodeToString() shouldBe "kompress"
                val after = file.withByteInput { input ->
                    input.read(into = read, offset = 0, length = read.size)
                    input.read(into = read, offset = 0, length = read.size)
                }
                after shouldBe -1
            }
        }
    }
})
