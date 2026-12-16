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

/**
 * What an entry of a zip archive is.
 *
 * @since 1.0.0
 */
public enum class ZipEntryKind {
    /**
     * A regular file; every entry that is neither a directory nor a link, including the special files of Unix such as
     * a FIFO, which extraction writes as a regular file.
     *
     * @since 1.0.0
     */
    File,

    /**
     * A directory, whose name ends with `/` and which has no content.
     *
     * @since 1.0.0
     */
    Directory,

    /**
     * A symbolic link made on Unix, whose content is the target of the link. Extraction refuses it.
     *
     * @since 1.0.0
     */
    Link,
}
