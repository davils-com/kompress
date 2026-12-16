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

package com.davils.kompress.tar.internal

internal class PaxAttributes {
    private val values: Array<String?> = arrayOfNulls(PaxKeyword.entries.size)

    operator fun get(keyword: PaxKeyword): String? = values[keyword.ordinal]

    fun record(keyword: PaxKeyword, value: String, isGlobal: Boolean) {
        values[keyword.ordinal] = value.takeUnless { isGlobal && value.isEmpty() }
    }
}
