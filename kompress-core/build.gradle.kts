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

plugins {
    id("kompress.kotlin-library")
}

kreate {
    project {
        description = "The core of kompress, the compression library of Davils: the contract of every format, the " +
            "limits that bound decompression, CRC-32 and Adler-32, the failures and safe entry paths of archives and " +
            "their extraction to a katalog disk, for the JVM, WebAssembly and Kotlin/Native."
    }
}

dependencies {
    commonMainApi(libs.kore.core)
    commonMainApi(libs.kotlinx.io.core)
    commonMainApi(libs.kotlinx.coroutines.core)

    constraints {
        commonMainApi(libs.kotlinx.atomicfu)
    }
}

configurations.matching { configuration -> configuration.name == "jvmAndNativeMainApi" }.configureEach {
    dependencies.add(project.dependencies.create(libs.katalog.files.get()))
}

val testConfigurations: Set<String> = setOf(
    "commonUnitTestImplementation",
    "wasmJsTestImplementation",
    "nativeTestImplementation",
)

configurations.matching { configuration -> configuration.name in testConfigurations }.configureEach {
    dependencies.add(project.dependencies.create(libs.kotlinx.coroutines.test.get()))
}
