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

package com.davils.kompress.brotli.internal

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure

internal fun refuse(failure: CompressionFailure, detail: String): Nothing = throw CompressionException(failure, detail)

internal fun refuseIf(condition: Boolean, failure: CompressionFailure, detail: String) {
    if (condition) refuse(failure = failure, detail = detail)
}

internal fun corruptIf(condition: Boolean, detail: String) {
    refuseIf(condition = condition, failure = CompressionFailure.Corrupt, detail = detail)
}
