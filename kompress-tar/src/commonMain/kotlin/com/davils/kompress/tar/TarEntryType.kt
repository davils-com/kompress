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

package com.davils.kompress.tar

/**
 * The kind of a tar entry, from the type flag of its header.
 *
 * Only [File] and [Directory] are ever extracted; every other kind is refused or skipped, as the caller chooses,
 * because a link may lead outside the target directory and a device file or a FIFO gives access to the system.
 *
 * @since 1.0.0
 */
public enum class TarEntryType {
    /**
     * A regular file, type `0`, the NUL byte of old archives or `7`, a contiguous file, which POSIX reads as a regular
     * file.
     *
     * @since 1.0.0
     */
    File,

    /**
     * A hard link, type `1`, to an earlier entry of the archive.
     *
     * @since 1.0.0
     */
    HardLink,

    /**
     * A symbolic link, type `2`.
     *
     * @since 1.0.0
     */
    SymbolicLink,

    /**
     * A character device, type `3`.
     *
     * @since 1.0.0
     */
    CharacterDevice,

    /**
     * A block device, type `4`.
     *
     * @since 1.0.0
     */
    BlockDevice,

    /**
     * A directory, type `5`.
     *
     * @since 1.0.0
     */
    Directory,

    /**
     * A FIFO, a named pipe, type `6`.
     *
     * @since 1.0.0
     */
    Fifo,
}
