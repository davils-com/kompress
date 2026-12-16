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

import kotlinx.io.IOException

/**
 * Thrown when compressed data or an archive is refused; a decompressing source or an archive reader throws it from
 * the read that detects the problem.
 *
 * The message names the failure and what was expected, never the decompressed bytes. Names taken from the input,
 * such as entry names, are shown through `SafeText` of Kore.
 *
 * @property failure why the data was refused.
 * @param detail what the reader expected, such as `a block type other than 3`.
 * @since 1.0.0
 */
public class CompressionException(public val failure: CompressionFailure, detail: String) :
    IOException("The compressed input was refused ($failure): $detail")
