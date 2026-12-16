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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val SHORT: Int = 5

class EntryPathTest : FunSpec({
    context("parse") {
        test("splits a relative path into its segments") {
            val path = EntryPath.parse("docs/guide/read me.txt")
            path.segments shouldBe listOf("docs", "guide", "read me.txt")
            path.value shouldBe "docs/guide/read me.txt"
            path.isDirectory shouldBe false
        }

        test("reads a trailing slash as a directory") {
            val path = EntryPath.parse("docs/")
            path.segments shouldBe listOf("docs")
            path.isDirectory shouldBe true
        }

        test("refuses every name that could leave the target or that a file system interprets") {
            val unsafe = listOf(
                "", "/", "/etc/passwd", "../x", "a/../../x", "a/./b", "a//b", "C:/x", "c:x", "a\\b",
                "a\u0000b", "a\u001Fb", "a\u007Fb", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "name.", "name ",
                "CON", "con.txt", "dir/NUL", "COM1.log", "lpt9", "aux.tar.gz", "..", ".",
            )
            unsafe.forEach { name ->
                val failure = shouldThrow<CompressionException> { EntryPath.parse(name) }
                failure.failure shouldBe CompressionFailure.UnsafeEntry
            }
        }

        test("accepts names that only resemble reserved ones") {
            listOf("CONSOLE", "com10", "lpt", "auxiliary.txt", ".hidden", "a..b").forEach { name ->
                EntryPath.parse(name).value shouldBe name
            }
        }

        test("refuses a name longer than the limit") {
            EntryPath.parse(name = "abcde", maximumLength = SHORT).value shouldBe "abcde"
            shouldThrow<CompressionException> { EntryPath.parse(name = "abcdef", maximumLength = SHORT) }
                .failure shouldBe CompressionFailure.LimitExceeded
        }

        test("refuses a limit outside its range") {
            shouldThrow<IllegalArgumentException> { EntryPath.parse(name = "a", maximumLength = 0) }
            shouldThrow<IllegalArgumentException> {
                EntryPath.parse(name = "a", maximumLength = EntryPath.HARD_MAXIMUM_LENGTH + 1)
            }
        }

        test("escapes the name in its message") {
            val failure = shouldThrow<CompressionException> { EntryPath.parse("../\u001B[31mx") }
            failure.message.orEmpty() shouldNotContain "\u001B"
        }
    }

    test("compares, hashes and shows the path and its kind") {
        EntryPath.parse("a/b") shouldBe EntryPath.parse("a/b")
        EntryPath.parse("a/b").hashCode() shouldBe EntryPath.parse("a/b").hashCode()
        EntryPath.parse("a/b") shouldNotBe EntryPath.parse("a/b/")
        EntryPath.parse("a/b") shouldNotBe EntryPath.parse("a/c")
        EntryPath.parse("a").equals("a") shouldBe false
        EntryPath.parse("a/").toString() shouldContain "isDirectory=true"
    }
})
