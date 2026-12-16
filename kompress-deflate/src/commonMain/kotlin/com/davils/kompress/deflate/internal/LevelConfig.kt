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

package com.davils.kompress.deflate.internal

internal class LevelConfig(
    val goodLength: Int,
    val lazyLength: Int,
    val niceLength: Int,
    val chainLength: Int,
    val isLazy: Boolean,
) {
    companion object {
        private val levels: List<LevelConfig> = listOf(
            LevelConfig(goodLength = 0, lazyLength = 0, niceLength = 0, chainLength = 0, isLazy = false),
            LevelConfig(goodLength = 4, lazyLength = 4, niceLength = 8, chainLength = 4, isLazy = false),
            LevelConfig(goodLength = 4, lazyLength = 5, niceLength = 16, chainLength = 8, isLazy = false),
            LevelConfig(goodLength = 4, lazyLength = 6, niceLength = 32, chainLength = 32, isLazy = false),
            LevelConfig(goodLength = 4, lazyLength = 4, niceLength = 16, chainLength = 16, isLazy = true),
            LevelConfig(goodLength = 8, lazyLength = 16, niceLength = 32, chainLength = 32, isLazy = true),
            LevelConfig(goodLength = 8, lazyLength = 16, niceLength = 128, chainLength = 128, isLazy = true),
            LevelConfig(goodLength = 8, lazyLength = 32, niceLength = 128, chainLength = 256, isLazy = true),
            LevelConfig(goodLength = 32, lazyLength = 128, niceLength = 258, chainLength = 1_024, isLazy = true),
            LevelConfig(goodLength = 32, lazyLength = 258, niceLength = 258, chainLength = 4_096, isLazy = true),
        )

        fun of(level: Int): LevelConfig = levels[level]
    }
}
