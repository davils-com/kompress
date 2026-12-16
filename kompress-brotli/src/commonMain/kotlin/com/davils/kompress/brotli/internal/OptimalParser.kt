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

private const val MINIMUM_MATCH: Int = 4
private const val MINIMUM_LAST_MATCH: Int = 2
private const val CANDIDATES: Int = 32
private const val RELAX_ALL_BELOW: Int = 64
private const val BYTE_MASK: Int = 0xFF
private const val UNREACHED: Int = Int.MAX_VALUE

internal class OptimalParser(private val finder: MatchFinder, private val passes: Int, private val niceLength: Int) {
    private val lengths = IntArray(CANDIDATES)
    private val distances = IntArray(CANDIDATES)
    private val words = DictionaryMatcher()
    private var costs = IntArray(0)
    private var outputs = IntArray(0)
    private var copies = IntArray(0)
    private var sources = IntArray(0)
    private var lasts = IntArray(0)
    private var runs = IntArray(0)

    fun parse(commands: Commands, ring: DistanceRing) {
        finder.prepare()
        val start = finder.blockStart
        var model = CostModel.initial(data = finder.data, start = start, end = finder.dataEnd)
        repeat(passes - 1) {
            val snapshot = finder.snapshot()
            run(model = model, commands = commands, last = ring.resolve(0))
            model = CostModel.of(data = finder.data, start = start, commands = commands)
            commands.clear()
            finder.restore(snapshot)
        }
        run(model = model, commands = commands, last = ring.resolve(0))
    }

    private fun run(model: CostModel, commands: Commands, last: Int) {
        val start = finder.blockStart
        val size = finder.dataEnd - start
        allocate(size)
        costs[0] = 0
        lasts[0] = last
        var skipUntil = 0
        for (offset in 0 until size) {
            val position = start + offset
            if (offset >= skipUntil) {
                relaxLiteral(offset = offset, value = finder.data[position].toInt() and BYTE_MASK, model = model)
                skipUntil = maxOf(a = skipUntil, b = expand(offset = offset, position = position, model = model))
            }
            finder.insertAt(position)
        }
        emit(commands = commands, size = size)
    }

    private fun allocate(size: Int) {
        if (costs.size < size + 1) {
            costs = IntArray(size + 1)
            outputs = IntArray(size + 1)
            copies = IntArray(size + 1)
            sources = IntArray(size + 1)
            lasts = IntArray(size + 1)
            runs = IntArray(size + 1)
        }
        costs.fill(UNREACHED, fromIndex = 0, toIndex = size + 1)
    }

    private fun relaxLiteral(offset: Int, value: Int, model: CostModel) {
        val cost = costs[offset] + model.literal(value)
        if (cost >= costs[offset + 1]) return
        costs[offset + 1] = cost
        outputs[offset + 1] = 0
        lasts[offset + 1] = lasts[offset]
        runs[offset + 1] = runs[offset] + 1
    }

    private fun expand(offset: Int, position: Int, model: CostModel): Int {
        val end = finder.dataEnd
        val maximum = end - position
        val limit = finder.limitAt(position)
        val last = lasts[offset]
        if (last <= limit) {
            val length = finder.lengthAt(from = position - last, to = position, maximum = maximum)
            for (copy in MINIMUM_LAST_MATCH..minOf(a = length, b = RELAX_ALL_BELOW)) {
                relaxMatch(
                    offset = offset,
                    output = copy,
                    copy = copy,
                    distance = last,
                    cost = model.lastDistance,
                    model = model,
                )
            }
        }
        if (position + MINIMUM_MATCH > end) return 0
        var reach = 0
        val found = finder.collect(position = position, lengths = lengths, distances = distances)
        var shortest = MINIMUM_MATCH
        for (candidate in 0 until found) {
            val length = lengths[candidate]
            val distance = distances[candidate]
            val cost = when (distance == last) {
                true -> model.lastDistance
                false -> model.distance(distance)
            }
            for (copy in shortest until minOf(a = length, b = RELAX_ALL_BELOW)) {
                relaxMatch(offset = offset, output = copy, copy = copy, distance = distance, cost = cost, model = model)
            }
            relaxMatch(offset = offset, output = length, copy = length, distance = distance, cost = cost, model = model)
            shortest = length + 1
            if (length >= niceLength) reach = offset + length
        }
        relaxWord(offset = offset, position = position, limit = limit, model = model)
        return reach
    }

    private fun relaxWord(offset: Int, position: Int, limit: Int, model: CostModel) {
        val matcher = words
        matcher.search(data = finder.data, position = position, end = finder.dataEnd, distanceBase = limit + 1)
        if (matcher.length == 0) return
        relaxEdge(
            offset = offset,
            output = matcher.output,
            copy = matcher.length,
            distance = matcher.distance,
            cost = model.distance(matcher.distance),
            model = model,
            next = lasts[offset],
        )
    }

    private fun relaxMatch(offset: Int, output: Int, copy: Int, distance: Int, cost: Int, model: CostModel) {
        relaxEdge(
            offset = offset,
            output = output,
            copy = copy,
            distance = distance,
            cost = cost,
            model = model,
            next = distance,
        )
    }

    private fun relaxEdge(offset: Int, output: Int, copy: Int, distance: Int, cost: Int, model: CostModel, next: Int) {
        val total = costs[offset] + model.command(insert = runs[offset], copy = copy) + cost
        val target = offset + output
        if (total >= costs[target]) return
        costs[target] = total
        outputs[target] = output
        copies[target] = copy
        sources[target] = distance
        lasts[target] = next
        runs[target] = 0
    }

    private fun emit(commands: Commands, size: Int) {
        val path = ArrayList<Int>()
        var offset = size
        while (offset > 0) {
            val output = outputs[offset]
            if (output > 0) path += offset
            offset -= maxOf(a = output, b = 1)
        }
        var literalStart = 0
        for (index in path.indices.reversed()) {
            val target = path[index]
            val output = outputs[target]
            val begin = target - output
            commands.add(
                insert = begin - literalStart,
                copy = copies[target],
                output = output,
                distance = sources[target],
            )
            literalStart = target
        }
        if (literalStart < size) commands.add(insert = size - literalStart, copy = 0, output = 0, distance = 0)
    }
}
