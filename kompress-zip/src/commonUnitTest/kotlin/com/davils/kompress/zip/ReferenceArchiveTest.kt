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

package com.davils.kompress.zip

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.zip.fixture.BSDTAR_DEFLATED
import com.davils.kompress.zip.fixture.BSDTAR_STORED
import com.davils.kompress.zip.fixture.INFO_ZIP
import com.davils.kompress.zip.fixture.INFO_ZIP_64
import com.davils.kompress.zip.fixture.INFO_ZIP_COMMENT
import com.davils.kompress.zip.fixture.INFO_ZIP_ENCRYPTED
import com.davils.kompress.zip.fixture.INFO_ZIP_PIPE_64
import com.davils.kompress.zip.fixture.INFO_ZIP_STREAMED
import com.davils.kompress.zip.fixture.INFO_ZIP_STREAMED_FILES
import com.davils.kompress.zip.fixture.JAVA_ZIP
import com.davils.kompress.zip.fixture.PYTHON_BZIP_2
import com.davils.kompress.zip.fixture.base64
import com.davils.kompress.zip.fixture.entry
import com.davils.kompress.zip.fixture.open
import com.davils.kompress.zip.fixture.shouldRefuse
import com.davils.kompress.zip.fixture.text
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val HELLO: String = "hello, zip\n"
private const val HELLO_NAME: String = "hello.txt"
private const val REPEAT_NAME: String = "dir/repeat.txt"
private const val EMPTY_NAME: String = "dir/sub/empty.txt"
private const val LINK_NAME: String = "link"
private const val BSDTAR_ENTRIES: Int = 7
private const val REPEATS: Int = 300
private const val JAVA_LINES: Int = 40
private const val FILE_MODE: Int = 0x1A4
private const val DIRECTORY_MODE: Int = 0x1ED
private const val LINK_MODE: Int = 0x1ED
private const val FIFO_MODE: Int = 0x1B0
private const val YEAR: Int = 2_024
private const val HOUR: Int = 13
private const val MINUTE: Int = 30
private const val SECOND: Int = 44
private const val CP437_NAME: String = "dir/gr├╝├ƒe.txt"

private val repeated: String = "abc".repeat(REPEATS) + "\n"

class ReferenceArchiveTest : FunSpec({
    test("reads files, directories, a CP437 name and a link written by Info-ZIP") {
        val archive = open(base64(INFO_ZIP))
        archive.entries.map { entry -> entry.path.value } shouldBe
            listOf(HELLO_NAME, "dir", REPEAT_NAME, CP437_NAME, "dir/sub", EMPTY_NAME, LINK_NAME)
        archive.entries.map { entry -> entry.kind } shouldBe listOf(
            ZipEntryKind.File,
            ZipEntryKind.Directory,
            ZipEntryKind.File,
            ZipEntryKind.File,
            ZipEntryKind.Directory,
            ZipEntryKind.File,
            ZipEntryKind.Link,
        )
        archive.text(HELLO_NAME) shouldBe HELLO
        archive.text(REPEAT_NAME) shouldBe repeated
        archive.text(CP437_NAME) shouldBe "x"
        archive.text(EMPTY_NAME) shouldBe ""
        archive.text(LINK_NAME) shouldBe HELLO_NAME
        archive.entry(REPEAT_NAME).method shouldBe ZipMethod.Deflated
        archive.entry(HELLO_NAME).mode shouldBe FILE_MODE
        archive.entry("dir").mode shouldBe DIRECTORY_MODE
        archive.entry(LINK_NAME).mode shouldBe LINK_MODE
        archive.entry(HELLO_NAME).modified shouldBe
            ZipTimestamp(year = YEAR, month = 1, day = 2, hour = HOUR, minute = MINUTE, second = SECOND)
        archive.comment.size shouldBe 0
    }

    test("reads the ZIP64 records of Info-ZIP") {
        val archive = open(base64(INFO_ZIP_64))
        archive.entries.map { entry -> entry.path.value } shouldBe listOf(HELLO_NAME, REPEAT_NAME)
        archive.text(HELLO_NAME) shouldBe HELLO
        archive.text(REPEAT_NAME) shouldBe repeated
    }

    test("reads entries Info-ZIP streamed from standard input and to a pipe") {
        val pipe = open(base64(INFO_ZIP_PIPE_64))
        pipe.text("-") shouldBe HELLO + repeated
        pipe.entry("-").kind shouldBe ZipEntryKind.File
        pipe.entry("-").mode shouldBe FIFO_MODE
        open(base64(INFO_ZIP_STREAMED)).text("-") shouldBe HELLO + repeated
        val files = open(base64(INFO_ZIP_STREAMED_FILES))
        files.text(HELLO_NAME) shouldBe HELLO
        files.text(REPEAT_NAME) shouldBe repeated
    }

    test("reads the comment of the archive") {
        val archive = open(base64(INFO_ZIP_COMMENT))
        archive.comment.toByteArray().decodeToString() shouldBe "archive comment"
        archive.text(HELLO_NAME) shouldBe HELLO
    }

    test("reads the descriptors and extra fields of bsdtar") {
        val deflated = open(base64(BSDTAR_DEFLATED))
        deflated.entries.size shouldBe BSDTAR_ENTRIES
        deflated.text(HELLO_NAME) shouldBe HELLO
        deflated.text(REPEAT_NAME) shouldBe repeated
        deflated.text(EMPTY_NAME) shouldBe ""
        deflated.entry(LINK_NAME).kind shouldBe ZipEntryKind.Link
        val stored = open(base64(BSDTAR_STORED))
        stored.entry(HELLO_NAME).method shouldBe ZipMethod.Stored
        stored.text(HELLO_NAME) shouldBe HELLO
        stored.text(EMPTY_NAME) shouldBe ""
    }

    test("reads the UTF-8 names, descriptors and comment of java.util.zip") {
        val archive = open(base64(JAVA_ZIP))
        archive.entries.map { entry -> entry.path.value } shouldBe
            listOf("docs", "docs/readme.txt", "stored-ä.txt", "empty.bin")
        archive.entry("docs").kind shouldBe ZipEntryKind.Directory
        archive.entry("docs").mode shouldBe null
        archive.text("docs/readme.txt") shouldBe "Java wrote this line.\n".repeat(JAVA_LINES)
        archive.text("stored-ä.txt") shouldBe "stored ümlaut\n"
        archive.text("empty.bin") shouldBe ""
        archive.comment.toByteArray().decodeToString() shouldBe "java comment"
    }

    test("refuses encryption and methods other than stored and deflated") {
        shouldRefuse(bytes = base64(INFO_ZIP_ENCRYPTED), failure = CompressionFailure.Unsupported)
        shouldRefuse(bytes = base64(PYTHON_BZIP_2), failure = CompressionFailure.Unsupported)
    }
})
