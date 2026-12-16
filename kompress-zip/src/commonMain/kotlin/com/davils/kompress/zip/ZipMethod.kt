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
 * The compression methods of zip entries that kompress reads and writes; every other method is refused.
 *
 * @property code the number the zip format records for the method.
 * @since 1.0.0
 */
public enum class ZipMethod(public val code: Int) {
    /**
     * The content is stored as it is, method 0.
     *
     * @since 1.0.0
     */
    Stored(code = 0),

    /**
     * The content is compressed with DEFLATE (RFC 1951), method 8.
     *
     * @since 1.0.0
     */
    Deflated(code = 8),
}
