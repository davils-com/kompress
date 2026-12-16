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

import java.time.Duration

plugins {
    id("kompress.base")
}

kreate {
    assurance {
        standards {
            enabled = true
            reviewEvery = Duration.ofDays(365)

            inventory {
                includes.set(setOf("*.md", "kompress-*/src/**"))
            }

            rfc(1950) {
                note = "The zlib format: the header with its check bits, DEFLATE inside and the Adler-32 trailer, " +
                    "read and written by kompress-deflate; a preset dictionary is refused unless the caller names it."
            }
            rfc(1951) {
                note = "DEFLATE: stored, fixed and dynamic blocks, read by kompress-deflate within the limits of the " +
                    "caller and written deterministically at levels 0 to 9."
            }
            rfc(1952) {
                note = "The gzip format of kompress-gzip: concatenated members, the header check, CRC-32 and ISIZE " +
                    "verified, reserved flags refused, name, comment and extra field bounded."
            }
            rfc(7932) {
                note = "Brotli: the decoder and the encoder of kompress-brotli with the static dictionary of " +
                    "appendix A, whose SHA-256 the tests check."
            }
            document("PKWARE APPNOTE") {
                note = "The zip format of kompress-zip, version 6.3.10: the central directory, ZIP64, data " +
                    "descriptors and the methods stored and deflate; encryption and other methods are refused."
                url = "https://pkwaredownloads.blob.core.windows.net/pem/APPNOTE.txt"
            }
            document("IEEE Std 1003.1") {
                note = "The ustar and pax formats of kompress-tar, as POSIX defines them in the description of pax."
                url = "https://pubs.opengroup.org/onlinepubs/9799919799/utilities/pax.html"
            }
        }
    }
}
