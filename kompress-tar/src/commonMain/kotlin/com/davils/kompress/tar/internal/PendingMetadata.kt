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

import com.davils.kompress.core.CompressionFailure

private const val ONE_PER_ENTRY: String = "at most one extended header of each kind per entry"

internal class PendingMetadata {
    var attributes: PaxAttributes? = null
        private set
    var longName: ByteArray? = null
        private set
    var longLinkName: ByteArray? = null
        private set

    val isEmpty: Boolean get() = attributes == null && longName == null && longLinkName == null

    fun attributes(value: PaxAttributes) {
        if (attributes != null) refuse(CompressionFailure.Corrupt, ONE_PER_ENTRY)
        attributes = value
    }

    fun longName(value: ByteArray) {
        if (longName != null) refuse(CompressionFailure.Corrupt, ONE_PER_ENTRY)
        longName = value
    }

    fun longLinkName(value: ByteArray) {
        if (longLinkName != null) refuse(CompressionFailure.Corrupt, ONE_PER_ENTRY)
        longLinkName = value
    }

    fun clear() {
        attributes = null
        longName = null
        longLinkName = null
    }
}
