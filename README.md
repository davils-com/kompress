# kompress

kompress is the compression library of Davils: DEFLATE and zlib, gzip, Brotli, zip and tar, written in Kotlin for the
JVM, WebAssembly (`wasmJs`) and Kotlin/Native (`linuxX64`, `macosArm64`, `mingwX64`). Every format is decoded strictly
within limits, every encoder writes the same bytes on every target, and archives are extracted only below an empty
directory of a [katalog](https://github.com/davils-com/katalog) disk. It is built on
[Kore](https://github.com/davils-com/kore) and published under the [Apache License 2.0](LICENSE), for enterprise and
critical infrastructure.

| Module | Artifact | What it holds |
|---|---|---|
| `kompress-core` | `com.davils:kompress-core` | `Compression`, `DecompressionLimits`, `CompressionException`, CRC-32 and Adler-32, `EntryPath`, the suspending `ByteInput` and `ByteOutput`, and reading and writing files of a katalog disk |
| `kompress-deflate` | `com.davils:kompress-deflate` | `Deflate` (RFC 1951) and `Zlib` (RFC 1950), levels 0 to 9 |
| `kompress-gzip` | `com.davils:kompress-gzip` | `Gzip` (RFC 1952) with concatenated members |
| `kompress-brotli` | `com.davils:kompress-brotli` | `Brotli` (RFC 7932), qualities 0 to 11, windows of 10 to 24 bits |
| `kompress-zip` | `com.davils:kompress-zip` | `ZipArchive`, `ZipWriter` and extraction, with ZIP64, stored and deflated entries |
| `kompress-tar` | `com.davils:kompress-tar` | `TarReader`, `TarWriter` and extraction, in the ustar and pax formats |
| `kompress-bom` | `com.davils:kompress-bom` | The bill of materials of every module |

| Module | `jvm` | `wasmJs` | `linuxX64` | `macosArm64` | `mingwX64` |
|---|---|---|---|---|---|
| every codec and archive | yes | yes | yes | yes | yes |
| files of a katalog disk (`kompress-core`, `extractTo`, `openZip`, `writeZip`) | yes | - | yes | yes | yes |

On the JVM kompress requires JDK 25 and is a named Java module, such as `com.davils.kompress.zip`.

## Installation

kompress is published to the Davils repository, not to Maven Central:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        mavenCentral()
    }
}
```

```kotlin
// build.gradle.kts
dependencies {
    implementation(platform("com.davils:kompress-bom:1.0.1"))
    implementation("com.davils:kompress-gzip")
    implementation("com.davils:kompress-brotli")
    implementation("com.davils:kompress-zip")
    implementation("com.davils:kompress-tar")
}
```

A Maven build imports the BOM, which manages the JVM artifact of every module:

```xml
<!-- pom.xml -->
<repositories>
    <repository>
        <id>davils</id>
        <url>https://repo.davils.com/releases</url>
    </repository>
</repositories>

<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.davils</groupId>
            <artifactId>kompress-bom</artifactId>
            <version>1.0.1</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.davils</groupId>
        <artifactId>kompress-gzip-jvm</artifactId>
    </dependency>
</dependencies>
```

## Streams

Every stream format is a `Compression`: `compressing(sink)` and `decompressing(source)` over kotlinx-io, `compress` and
`decompress` of a `ByteString` in one call, and the suspending `compress(input, output)` and
`decompress(input, output)` over a `ByteInput` and a `ByteOutput`.

```kotlin
val gzip = Gzip(options = DeflateOptions(level = 9))
val packed = gzip.compress(bytes)
val unpacked = gzip.decompress(packed)

val brotli = Brotli(options = BrotliOptions(quality = 11), limits = DecompressionLimits(maximumOutputBytes = 64L shl 20))
disk.file("data.br").withByteInput { input -> brotli.decompress(input) { from, offset, length -> sink(from, offset, length) } }
```

`flush()` of a compressing sink makes everything written so far decodable, as an HTTP stream needs; `close()` writes the
trailer. A decompressing source decodes only as much as each read asks for.

## Limits

`DecompressionLimits` bounds every decoder: the output (256 MiB by default), the ratio of output to input (1,100 by
default, checked above 1 MiB of output), the metadata of a header (64 KiB), the members of a stream (65,536) and the
window (16 MiB). `ZipLimits` and `TarLimits` add the entries, names, extra fields and total sizes of an archive. Every
limit has a hard ceiling, and what passes a limit fails with `CompressionFailure.LimitExceeded`; nothing is truncated
silently.

## Archives

```kotlin
disk.file("release.zip").openZip { archive ->
    archive.entries.forEach { entry -> println(entry.path) }
    archive.extractTo(disk.directory("unpacked"))
}

disk.file("release.tar").withByteInput { input -> TarReader(input).extractTo(disk.directory("unpacked")) }
```

Every name becomes an `EntryPath`, which is relative, normalized and free of `..`, drive letters, backslashes, control
characters and the device names of Windows. Extraction runs confined below an empty directory, creates only files and
directories, never follows or creates a link and never overwrites a file; links, devices, duplicate and overlapping
entries are refused. Encrypted zip entries and methods other than stored and deflated are refused.

`ZipWriter` and `TarWriter` write deterministic archives: entries in the order written, fixed times unless given, no
owner names. A `tar.gz` is a `TarWriter` over `Gzip().compressing(sink)`.

## Security

See [SECURITY.md](SECURITY.md) for the threat model and for how to report a vulnerability.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and the binding rules in [AGENTS.md](AGENTS.md).
