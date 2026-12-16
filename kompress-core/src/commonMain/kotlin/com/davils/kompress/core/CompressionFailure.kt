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

/**
 * Why kompress refused compressed data or an archive.
 *
 * Every input of kompress may come from an attacker, so every failure is reported as soon as it is detected and
 * nothing is repaired or truncated silently.
 *
 * @since 1.0.0
 */
public enum class CompressionFailure {
    /**
     * The data breaks the format, such as an invalid block type, a prefix code that is over-subscribed, a distance
     * that reaches before the start of the output or a header with a reserved flag.
     *
     * @since 1.0.0
     */
    Corrupt,

    /**
     * The data ends before the format does.
     *
     * @since 1.0.0
     */
    Truncated,

    /**
     * A checksum or a recorded size of the format does not match the data, such as the CRC-32 of gzip or zip or the
     * Adler-32 of zlib.
     *
     * @since 1.0.0
     */
    ChecksumMismatch,

    /**
     * Bytes follow where the format ends.
     *
     * @since 1.0.0
     */
    TrailingData,

    /**
     * The data breaks a limit of the caller, such as [DecompressionLimits.maximumOutputBytes] or the most entries of
     * an archive.
     *
     * @since 1.0.0
     */
    LimitExceeded,

    /**
     * The data uses a feature kompress deliberately does not offer, such as an encrypted zip entry, an unknown
     * compression method or a preset dictionary nobody supplied.
     *
     * @since 1.0.0
     */
    Unsupported,

    /**
     * An entry of an archive is unsafe to extract, such as a path that leaves the target directory, a link that
     * points outside it, a device file or a name a file system interprets.
     *
     * @since 1.0.0
     */
    UnsafeEntry,
}
