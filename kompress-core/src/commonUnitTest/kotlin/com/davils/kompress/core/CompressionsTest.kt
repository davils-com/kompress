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

import com.davils.kompress.core.codec.RefillingSource
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray

private const val LARGE: Int = 300_000
private const val SMALL_CHUNK: Int = 1_000
private const val AHEAD: Int = 64 * 1_024

private fun inputOf(bytes: ByteArray, chunk: Int): ByteInput {
    var position = 0
    return ByteInput { into, offset, length ->
        val count = minOf(a = length, b = chunk, c = bytes.size - position)
        bytes.copyInto(
            destination = into,
            destinationOffset = offset,
            startIndex = position,
            endIndex = position + count,
        )
        position += count
        count.takeIf { read -> read > 0 } ?: -1
    }
}

private const val PATTERN_PERIOD: Int = 251
private const val GREEDY_FACTOR: Int = 20

private fun patternOf(size: Int): ByteArray = ByteArray(size) { index -> (index % PATTERN_PERIOD).toByte() }

class CompressionsTest : FunSpec({
    context("one call") {
        test("compresses and decompresses a byte string") {
            val data = ByteString(patternOf(SMALL_CHUNK))
            Mirrored().compress(data) shouldBe data
            Mirrored().decompress(data) shouldBe data
        }
    }

    context("suspending") {
        test("compresses everything the input holds into the output") {
            runTest {
                val data = patternOf(LARGE)
                val output = Buffer()
                Mirrored().compress(inputOf(bytes = data, chunk = SMALL_CHUNK)) { from, offset, length ->
                    output.write(from, startIndex = offset, endIndex = offset + length)
                }
                output.readByteArray().contentEquals(data) shouldBe true
            }
        }

        test("decompresses everything the input holds into the output") {
            runTest {
                val data = patternOf(LARGE)
                val output = Buffer()
                Mirrored().decompress(inputOf(bytes = data, chunk = SMALL_CHUNK)) { from, offset, length ->
                    output.write(from, startIndex = offset, endIndex = offset + length)
                }
                output.readByteArray().contentEquals(data) shouldBe true
            }
        }
    }

    context("RefillingSource") {
        test("refuses a decoder that needs more than the buffered input") {
            runTest {
                val failure = shouldThrow<CompressionException> {
                    val input = inputOf(bytes = patternOf(LARGE * GREEDY_FACTOR), chunk = SMALL_CHUNK)
                    Greedy().decompress(input) { _, _, _ -> }
                }
                failure.failure shouldBe CompressionFailure.LimitExceeded
                failure.message.orEmpty() shouldContain "per read"
            }
        }

        test("buffers at least 64 KiB ahead") {
            shouldThrow<IllegalArgumentException> {
                RefillingSource(input = inputOf(bytes = ByteArray(0), chunk = 1), aheadBytes = AHEAD - 1)
            }
        }

        test("ends after the input ended and its buffer was read") {
            runTest {
                val source = RefillingSource(input = inputOf(bytes = byteArrayOf(1, 2), chunk = 1), aheadBytes = AHEAD)
                source.topUp()
                val sink = Buffer()
                source.readAtMostTo(sink, Long.MAX_VALUE) shouldBe 2L
                source.readAtMostTo(sink, Long.MAX_VALUE) shouldBe -1L
                source.close()
            }
        }
    }
})
