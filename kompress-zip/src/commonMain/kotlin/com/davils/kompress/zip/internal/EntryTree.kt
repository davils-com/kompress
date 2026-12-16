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

package com.davils.kompress.zip.internal

import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.EntryPath
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import com.davils.kore.core.text.SafeText

internal class EntryTree {
    private val root = Node(NodeState.Implied)

    fun add(path: EntryPath) {
        var node = root
        val last = path.segments.lastIndex
        for (index in 0 until last) {
            if (node.state == NodeState.Leaf) conflict(path)
            val segment = path.segments[index]
            node = node.child(segment) ?: node.add(segment = segment, state = NodeState.Implied)
        }
        if (node.state == NodeState.Leaf) conflict(path)
        val state = stateOf(path)
        val existing = node.child(path.segments[last])
        if (existing == null) {
            node.add(segment = path.segments[last], state = state)
            return
        }
        val isImpliedDirectory = existing.state == NodeState.Implied && state == NodeState.Directory
        if (!isImpliedDirectory) conflict(path)
        existing.state = NodeState.Directory
    }

    private fun stateOf(path: EntryPath): NodeState = when (path.isDirectory) {
        true -> NodeState.Directory
        false -> NodeState.Leaf
    }

    private fun conflict(path: EntryPath): Nothing = refuse(
        CompressionFailure.UnsafeEntry,
        "one entry per path, found ${SafeText.quoted(path.value)} twice or below a file",
    )

    private enum class NodeState {
        Implied,
        Directory,
        Leaf,
    }

    private class Node(var state: NodeState) {
        private var children: OrderedMap<String, Node>? = null

        fun child(segment: String): Node? = children?.get(segment)

        fun add(segment: String, state: NodeState): Node {
            val node = Node(state)
            val map = children ?: OrderedMap<String, Node>().also { created -> children = created }
            map[segment] = node
            return node
        }
    }
}
