# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 1.0.2 - 2026-12-29

Version 1.0.1 was tagged but never published. This is the first release after 1.0.0.

### Changed

- **kompress builds on Kore 3.5.0, katalog 2.0.2, Kreate 5.12.2 and the pipeline of kotlin-workflow 2.2.0.** The JVM
  variants of every module now declare `org.gradle.jvm.version` 25, so Gradle refuses kompress on an older JDK when it
  resolves the dependencies and not at run time. What kompress reads and writes is unchanged.

### Fixed

- **`kompress-bom` manages the `-jvm` artifact of every module**, such as `com.davils:kompress-gzip-jvm`, so a Maven
  build that imports it needs no version of its own for them.

## 1.0.0 - 2026-12-16

The first release of kompress, the compression library of Davils, for the JVM, WebAssembly and Kotlin/Native, built
with Kotlin 2.5.0 and Kreate 5.12.0 on Kore 3.4.1 and katalog 2.0.0.

### Added

- **`kompress-core`**: the `Compression` contract with `compress` and `decompress` of a `ByteString` and over the
  suspending `ByteInput` and `ByteOutput`; `DecompressionLimits` for output, ratio, metadata, members and window, each
  with a hard ceiling; `CompressionException` with its `CompressionFailure`; `Crc32` and `Adler32`; `EntryPath`, the
  safe path of an archive entry; reading and writing files of a katalog disk through `withByteInput` and
  `withNewByteOutput`.
- **`kompress-deflate`**: `Deflate` (RFC 1951) and `Zlib` (RFC 1950) with `DeflateOptions`, levels 0 to 9, a sync
  flush and preset dictionaries for zlib; output that depends only on the bytes, the flushes and the level.
- **`kompress-gzip`**: `Gzip` (RFC 1952) with concatenated members, header check, CRC-32 and ISIZE verified, and name,
  comment and extra field bounded.
- **`kompress-brotli`**: `Brotli` (RFC 7932) with `BrotliOptions`, qualities 0 to 11 and windows of 10 to 24 bits, the
  static dictionary and all 121 transforms; large-window Brotli is refused.
- **`kompress-zip`**: `ZipArchive` over a `RandomAccessInput` with ZIP64, data descriptors, UTF-8 and CP437 names,
  stored and deflated entries, refusing overlapping, duplicate, encrypted and multi-disk archives; `ZipWriter`;
  `openZip`, `writeZip` and `extractTo` for files of a katalog disk.
- **`kompress-tar`**: `TarReader` and `TarWriter` for ustar and pax with GNU long names, base-256 numbers and global
  headers; `extractTo` that refuses links, devices and FIFOs or skips them on request.
- **`kompress-bom`**: the bill of materials of every module.
