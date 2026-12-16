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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val SEPARATOR: Char = '/'
private const val FIRST_PRINTABLE: Char = ' '
private const val DELETE: Char = '\u007F'
private val forbiddenCharacters: Set<Char> = setOf('\\', ':', '*', '?', '"', '<', '>', '|')
private val reservedNames: Set<String> = setOf("CON", "PRN", "AUX", "NUL") +
    (1..9).flatMap { number -> listOf("COM$number", "LPT$number") }

/**
 * The path of an archive entry that is safe to extract on every operating system: relative, normalized and free of
 * every name a file system interprets.
 *
 * [parse] refuses rather than repairs: an absolute path, a drive letter, a backslash, a segment `.` or `..`, an empty
 * segment, a control character, a character Windows forbids in names (`\ : * ? " < > |`), a segment that ends in a dot
 * or a space and a name Windows reserves for a device, such as `CON` or `com1.txt`. A path that would leave the target
 * directory can therefore never be built. A path is immutable.
 *
 * @property segments the names of the path, from the outermost directory to the entry itself.
 * @property isDirectory whether the entry is a directory, written with a trailing `/` in the archive.
 * @since 1.0.0
 */
public class EntryPath private constructor(public val segments: List<String>, public val isDirectory: Boolean) {
    /**
     * The path with `/` between its segments and without a trailing `/`.
     *
     * @since 1.0.0
     */
    public val value: String get() = segments.joinToString(SEPARATOR.toString())

    /**
     * Compares the segments and the kind.
     *
     * @param other the other object.
     * @return true if [other] is the same path.
     * @since 1.0.0
     */
    override fun equals(other: Any?): Boolean =
        other is EntryPath && segments == other.segments && isDirectory == other.isDirectory

    /**
     * Hashes the segments and the kind.
     *
     * @return the hash.
     * @since 1.0.0
     */
    override fun hashCode(): Int = 31 * segments.hashCode() + isDirectory.hashCode()

    /**
     * Shows the path, escaped.
     *
     * @return the path as text.
     * @since 1.0.0
     */
    override fun toString(): String = "EntryPath(${SafeText.quoted(value)}, isDirectory=$isDirectory)"

    /**
     * Parses paths.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The default longest name: 4,096 characters.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_MAXIMUM_LENGTH: Int = 4_096

        /**
         * The hard ceiling of the longest name: 65,535 characters, the most a zip header can record.
         *
         * @since 1.0.0
         */
        public const val HARD_MAXIMUM_LENGTH: Int = 65_535

        /**
         * Parses the name of an entry as an archive records it, where a trailing `/` marks a directory.
         *
         * @param name the name from the archive.
         * @param maximumLength the longest name, from 1 to 65,535 characters; 4,096 by default.
         * @return the path.
         * @throws CompressionException with [CompressionFailure.UnsafeEntry] if [name] is unsafe and with
         *   [CompressionFailure.LimitExceeded] if it is longer than [maximumLength].
         * @since 1.0.0
         */
        public fun parse(name: String, maximumLength: Int = DEFAULT_MAXIMUM_LENGTH): EntryPath {
            require(maximumLength in 1..HARD_MAXIMUM_LENGTH) { "The longest name lies between 1 and 65535" }
            if (name.length > maximumLength) {
                throw CompressionException(
                    CompressionFailure.LimitExceeded,
                    "a name of at most $maximumLength characters",
                )
            }
            val isDirectory = name.endsWith(SEPARATOR)
            val segments = name.removeSuffix(SEPARATOR.toString()).split(SEPARATOR)
            segments.forEach { segment -> checkSegment(segment = segment, name = name) }
            return EntryPath(segments = segments.toList(), isDirectory = isDirectory)
        }

        private fun checkSegment(segment: String, name: String) {
            val isUnsafe = segment.isEmpty() ||
                segment == "." ||
                segment == ".." ||
                segment.any { character -> character < FIRST_PRINTABLE || character == DELETE } ||
                segment.any { character -> character in forbiddenCharacters } ||
                segment.endsWith('.') ||
                segment.endsWith(' ') ||
                segment.substringBefore('.').uppercase() in reservedNames
            if (isUnsafe) {
                throw CompressionException(
                    CompressionFailure.UnsafeEntry,
                    "a safe relative path, found ${SafeText.quoted(name)}",
                )
            }
        }
    }
}
