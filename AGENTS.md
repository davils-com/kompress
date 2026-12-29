# AGENTS.md

Binding rules for every agent and every person working in this repository. kompress is the compression library of
Davils: DEFLATE and zlib, gzip, Brotli, zip and tar, written in Kotlin for the JVM, WebAssembly (`wasmJs`) and
Kotlin/Native, with the same bytes and the same behaviour on every target. It is built on
[Kore](https://github.com/davils-com/kore), published under the Apache License 2.0 and built for enterprise and
critical infrastructure, with security and correctness first: every input may come from an attacker.

## Repository

| Module | Artifact | Purpose |
|---|---|---|
| `kompress-core` | `com.davils:kompress-core` | The `Compression` contract of every stream format, `DecompressionLimits`, `CompressionException` and `CompressionFailure`, CRC-32 and Adler-32, `EntryPath` for safe archive paths, and the `@DavilsInternal` building blocks the formats share: bit reader and writer, canonical prefix codes and the extraction target |
| `kompress-deflate` | `com.davils:kompress-deflate` | `Deflate` (RFC 1951) and `Zlib` (RFC 1950): decompression within the limits and deterministic compression at levels 0 to 9 |
| `kompress-gzip` | `com.davils:kompress-gzip` | `Gzip` (RFC 1952) with concatenated members, header check, CRC-32 and ISIZE |
| `kompress-brotli` | `com.davils:kompress-brotli` | `Brotli` (RFC 7932): decompression and compression at qualities 0 to 11, with the static dictionary |
| `kompress-zip` | `com.davils:kompress-zip` | Reading, writing and safe extraction of zip archives with ZIP64, stored and deflate entries |
| `kompress-tar` | `com.davils:kompress-tar` | Reading, writing and safe extraction of tar archives in the ustar and pax formats |
| `kompress-bom` | `com.davils:kompress-bom` | The bill of materials of every module and of its `-jvm` artifact for Maven; `kompressBomCheck` compares the POM with the modules |
| `kompress-benchmark` | - | JMH throughput benchmarks on the JVM; never published |
| `build-logic` | - | One convention plugin per concern, composed by `kompress.kotlin-library` for a library module, `kompress.bom` for the BOM, `kompress.benchmark` for the benchmark module and `kompress.root` for the root project; they hold nothing but `plugins { }` and `kreate { }` |

`kompress-core` builds on `com.davils:kore-core`, `kotlinx-io-core`, `kotlinx-coroutines-core` and, on the JVM and
Kotlin/Native, `com.davils:katalog-files`; `kompress-deflate`, `kompress-brotli` and
`kompress-tar` on `kompress-core`; `kompress-gzip` and `kompress-zip` on `kompress-deflate`.

The package of a module is `com.davils.kompress.<module>` without dashes, and its Java module has the same name. It is
declared in `src/jvmMain/java/module-info.java` of the module, which exports only packages with public API, never an
`internal` package.

## Targets

Every library module is Kotlin Multiplatform with the targets `jvm`, `wasmJs`, `linuxX64`, `macosArm64` and
`mingwX64`. The Wasm tests run under Node.js; the tests of a native target run on a host of its operating system.

- Code lives in `src/commonMain/kotlin`. kompress has no platform code of its own: files are read, written and
  extracted through `katalog-files`, whose disk exists on the JVM and Kotlin/Native, so everything that touches a disk
  lives in `src/jvmAndNativeMain/kotlin`, the source set Kreate's `sharedSourceSets { jvmAndNative }` adds. kompress
  declares no `expect` or `actual` class.
- Every encoder is deterministic: the same input and options give the same bytes on every target and in every
  release of a major version, which tests with fixed expected bytes in `commonUnitTest` pin.

## Verify

```bash
./gradlew check
```

Nothing is done until it is green. `check` compiles with warnings as errors (Kotlin with progressive mode and extra
warnings, javac with `-Xlint:all -Werror`), runs Detekt with type resolution, the Kreate rule set and `allRules` over
the main and the test sources, the tests on the JVM, on Wasm and on the native target of the host, Kover verification
at 97 % of lines, branches and instructions, the API and semver check, the license header check, the changelog check,
every Trivy scan, the standards audit and the Kreate assurance gate, which blocks on every finding. The gate reads
OSV.dev and deps.dev and Trivy downloads its database, so `check` needs the network. The build runs on JDK 25;
toolchains are never downloaded.

## Code rules

Enforced by Detekt with the Kreate rule set, the `libraries` rule set, `allRules` and warnings as errors, without a
baseline, for main and test sources alike. Build scripts and `build-logic` follow the same rules.

- **License header first.** Every `.kt`, `.kts`, `.java`, `.properties` and YAML file starts with the Apache 2.0
  header, byte for byte as in the existing files.
- **No comments.** No `//`, no `/* */` other than the license header. Names, types and tests carry the intent.
- **KDoc on public API only**, with `@param`, `@return`, `@throws` and `@since`. A new declaration gets the version it
  first ships in; existing `@since` values never change. KDoc states behaviour on invalid input, the limits that apply,
  thread safety and every security consideration.
- **No `else`.** Return early; a `when` over a sealed type or an enum is exhaustive without `else ->`. At most two
  `return` statements per function.
- **At most two chained calls.** Name intermediate results and computed conditions.
- **Named arguments** for every call with more than three arguments or with several arguments of one type.
- **One top-level type per file**, named after it; a file of functions is named after its role.
- **No package for a single file**, except the root package and `internal` packages.
- **No `!!`, no `lateinit`.**
- **Explicit API.** Everything is `internal` unless a consumer needs it. What another kompress module needs but a
  consumer does not is public and annotated with Kore's `@DavilsInternal`.
- **Names.** No type, file, function or property carries the name of the library as a prefix: `Deflate`, never
  `KompressDeflate`. The ids of the Gradle plugins keep their `kompress.` prefix. kompress uses the annotations of Kore, such as
  `DavilsInternal` and `DavilsDsl`, and declares none of its own.
- **Immutable values.** Public types are immutable. No public `data class`: a public value declares its
  properties in the constructor and writes `equals`, `hashCode` and `toString` by hand, which is why `UseDataClass` is
  off in `detekt.yaml`; `value class` stays allowed.
- **Kotlin first.** The codecs stream through `RawSource` and `RawSink` of kotlinx-io: compression is work on the
  caller's thread, and the caller decides when to read the next chunk. Input and output that wait, such as files and
  network channels, are suspending `ByteInput` and `ByteOutput`, and the archives read and write through them. Atomics come from `kotlin.concurrent.atomics` through a local
  `@OptIn(ExperimentalAtomicApi::class)`; experimental API never appears in a public signature.
- **Nothing global.** No mutable singletons, no static configuration, no global registry, no global caches, no
  threads or timers of the library's own.
- **No logging.** kompress has no logger and no log types; it reports through its results and through
  `CompressionException`.

## Security rules

Every input of kompress may come from an attacker: compressed streams, archive headers, entry names, sizes, offsets,
extra fields, links and every count a format records.

- **Limits before work.** Every decoder honours its limits with hard ceilings, such as `DecompressionLimits`: output,
  ratio, metadata, members and window; archives bound their entries, names, extra fields and total size. Nothing is
  truncated silently: what passes a limit fails with `CompressionFailure.LimitExceeded`.
- **Strict decoding.** A stream is either decoded completely and exactly or refused: invalid prefix codes, distances
  before the start of the output, reserved values, wrong checksums and sizes, and bytes after the end are refused.
  Checksums are always verified.
- **No input decides the complexity.** Work and memory grow linearly with the output and are bounded by the limits.
  Grammars are hand-written parsers, never regular expressions. Maps keyed by input are bounded and use `OrderedMap`
  or `OrderedIndex` of Kore.
- **Archives never escape.** Every entry name becomes an `EntryPath` before it is used; links that point outside the
  target, device files, duplicate and overlapping entries are refused. Extraction goes through `ExtractionTarget`
  only, into an empty directory, and never overwrites.
- **Escape untrusted text exactly once, at the sink.** Every `toString` and exception message that shows a name from
  the input writes it through `SafeText` of Kore; decompressed bytes never appear in a message.
- **Every decoder has hostile tests**: truncated at every position, corrupt, overlong and nested input, every limit at
  the limit and one past it, and known-answer vectors of the standards.

## Tests

- Kotest `FunSpec` only, Kotest assertions only, no mocking library.
- Tests live in `src/commonUnitTest/kotlin`, which runs on every target, in the package of the code they test. Tests
  that compare with `java.util.zip` live in `src/jvmUnitTest/kotlin`. A `fixture` folder holds at least two files.
- Known-answer vectors made by reference tools, such as `gzip`, `zip`, `tar` and `brotli`, are checked in as hex or
  Base64 constants; tests start no processes.
- Every change ships with its tests; a fixed weakness ships with a test that would have caught it.

## Build

- A library module applies exactly one plugin, `id("kompress.kotlin-library")`, and declares nothing but its description
  and its dependencies; the BOM applies `id("kompress.bom")`.
- `kompress-benchmark` applies only `id("kompress.benchmark")`. Its benchmarks live in `src/benchmarks/kotlin` and depend
  on the published modules through `benchmarksImplementation`. It is never published and has no API dump, no BOM
  entry and no release entry. `check` compiles the benchmarks and runs Detekt over them, but never runs JMH; the
  commands that do are in `CONTRIBUTING.md`.
- `build-logic` holds no Kotlin classes, no tasks and no Gradle API calls beyond reading the version catalog, with one
  exception: `BomCheck`, the task behind `kompressBomCheck`. Every plugin configures one concern and applies `kompress.base`:

  | Plugin | Configures |
  |---|---|
  | `kompress.base` | The Kreate plugin, the group and the version |
  | `kompress.dependency-locking` | Strict locking of every configuration |
  | `kompress.git-hooks` | The Git hooks |
  | `kompress.trivy` | Every Trivy scan |
  | `kompress.assurance` | The assurance gate and its `ignore` rules |
  | `kompress.standards` | The standards kompress follows, reviewed in `standards.lock` |
  | `kompress.platform` | The JDK, the Kotlin compiler, the targets and the Java module name |
  | `kompress.web-tools` | Node.js and Yarn for the Wasm target |
  | `kompress.testing` | Kotest and the test suites |
  | `kompress.detekt` | Detekt and its reports |
  | `kompress.coverage` | Kover and its verification |
  | `kompress.api-validation` | The API dump and the semver check |
  | `kompress.docs` | Dokka |
  | `kompress.publish` | The POM, the release guard and the Davils repository |
  | `kompress.archives` | The legal files and the manifest of every archive |
  | `kompress.tool-classpaths` | The version floors on the class paths of the build tools |
  | `kompress.changelog` | The changelog check |
  | `kompress.license-header` | The license header check |
  | `kompress.bom` | The Java platform of the BOM and its publication |
  | `kompress.benchmark` | The unpublished benchmark module on Kotlin/JVM: JMH through Kreate, the `main` and `smoke` profiles and the regression gate |

- Dependencies are declared in `gradle/libs.versions.toml`. kompress depends on Kore, katalog-files, kotlinx-io and the coroutines only; libraries
  of JetBrains may be added when they are needed, every other dependency needs the approval of a maintainer. kompress
  never wraps a native compression library or `java.util.zip`: every format is written in Kotlin, so that every
  target behaves the same.
- Only `repo.davils.com` serves `com.davils`, through `exclusiveContent`; nothing is resolved from `mavenLocal()`. A
  local build installed by `kreateLocalPublish` comes only through the repository the Kreate settings plugin
  declares, and only while local mode is on, never in CI.
- After a dependency changes, refresh the locks and the verification metadata in one run and review what changed:

  ```bash
  ./gradlew kreateResolveAndLockAll :build-logic:dependencies --write-locks --write-verification-metadata pgp,sha256 --export-keys --no-configuration-cache
  ```

- kompress builds only with released versions of Kreate and the Davils libraries it uses, trusted by the Davils release key
  `36F578E8AD2D4391E0FA6C18154C625FAD370063`. The one exception for unsigned builds is the exact trust rule of Kreate
  for `-local-SNAPSHOT` builds, which the pipeline removes before every CI build; no other trust rule for unsigned
  or snapshot artifacts is ever added.
- An `ignore` rule of the assurance gate has a reason, the exact module and an expiry no more than six months ahead.
  CRITICAL and HIGH findings can never be ignored.
- Every standard kompress names is declared in `build-logic/src/main/kotlin/kompress.standards.gradle.kts` and reviewed with
  `./gradlew kreateStandardsReview --standard=<id> --note="..."`. Prefer `rfc()`, `draft()` and `github()` over
  `document()`, whose fingerprints differ between machines.

## Kore internals

kompress opts into these `@DavilsInternal` declarations of Kore; Kore changes them only in a major version:
`SafeText.quoted`, and `OrderedMap` for the paths of zip entries, keyed by input. A new use is added here and to the table of Kore's `AGENTS.md`.

## Public API

The `api/*.api` dumps are the contract. `kreateApiCheck` fails on every unrecorded change and `kreateApiSemverCheck`
on a version that does not match it. A deliberate change is recorded with `./gradlew kreateApiDump` and gets a
`CHANGELOG.md` entry. A breaking change needs a major version and a commit marked as breaking. Deprecate before
removing: `@Deprecated` with a `ReplaceWith`, for at least one minor release. Every module carries the same version.
## Releases

The version lives in `gradle.properties` and nowhere else; `kreateReleaseGuard` refuses every other version. Every
build without a release tag is a `-SNAPSHOT`. A release is a tag without a `v`, such as `1.0.0`, on a commit of `main`.
Snapshots go to `https://repo.davils.com/snapshots`, releases to `https://repo.davils.com/releases`, never to Maven
Central. The pipeline publishes with `publishAllPublicationsToDavilsRepository --no-configuration-cache` and signs
with `ORG_GRADLE_PROJECT_signingInMemoryKey`, `…KeyId` and `…KeyPassword`.
## Git

Work on `develop`, release from `main`. Conventional Commits in English with the module as scope, such as
`feat(deflate): ...` or `build: ...`. Small commits, one concern each. Commit only when asked. No `Co-Authored-By`
trailer and no other attribution to tools or AI assistants.
