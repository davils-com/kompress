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

internal class QualityProfile private constructor(
    val hashBits: Int,
    val chainDepth: Int,
    val lazySteps: Int,
    val niceLength: Int,
    val blockBits: Int,
    val maximumTrees: Int,
    val optimalPasses: Int,
) {
    val hasChains: Boolean get() = chainDepth > 1

    val isSkippingAhead: Boolean get() = lazySteps == 0

    companion object {
        private val HASH_BITS: IntArray = intArrayOf(15, 16, 16, 16, 17, 17, 17, 17, 17, 17, 17, 17)
        private val CHAIN_DEPTHS: IntArray = intArrayOf(1, 1, 4, 8, 16, 16, 32, 64, 128, 256, 128, 512)
        private val LAZY_STEPS: IntArray = intArrayOf(0, 0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 4)
        private val NICE_LENGTHS: IntArray = intArrayOf(32, 32, 32, 48, 64, 64, 96, 128, 192, 258, 150, 325)
        private val BLOCK_BITS: IntArray = intArrayOf(16, 16, 16, 16, 18, 18, 18, 18, 18, 18, 20, 20)
        private val MAXIMUM_TREES: IntArray = intArrayOf(1, 1, 1, 1, 1, 4, 4, 6, 8, 10, 16, 16)
        private val OPTIMAL_PASSES: IntArray = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2)

        fun of(quality: Int): QualityProfile = QualityProfile(
            hashBits = HASH_BITS[quality],
            chainDepth = CHAIN_DEPTHS[quality],
            lazySteps = LAZY_STEPS[quality],
            niceLength = NICE_LENGTHS[quality],
            blockBits = BLOCK_BITS[quality],
            maximumTrees = MAXIMUM_TREES[quality],
            optimalPasses = OPTIMAL_PASSES[quality],
        )
    }
}
