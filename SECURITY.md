# Security Policy

## Supported Versions

Security fixes are released for the latest minor version of the current major release.

| Version | Supported |
|---------|-----------|
| 1.0.x   | Yes       |

## Reporting a Vulnerability

**Do not open a public issue for a security problem.**

Report it privately through GitHub's
[private vulnerability reporting](https://github.com/davils-com/kompress/security/advisories/new),
or by email to development@davils.com.

Please include the affected kompress version, module and target (JVM, Wasm or Kotlin/Native), a description of the
impact, the steps to reproduce it, ideally as a Kotlin test with the input as a constant, and any mitigation you are
aware of. We acknowledge a report within three working days and agree on a disclosure date with you.

## Threat Model

kompress is a library: it runs in the process and with the privileges of the application that uses it, and it trusts
the platform below it and the file system of the katalog disk it is given. It assumes that an attacker controls:

- every **compressed stream** kompress decodes: DEFLATE, zlib, gzip and Brotli, including their headers, block
  structures, prefix codes, distances, metadata and trailers,
- every **archive** kompress reads: the headers, names, link targets, sizes, offsets, extra fields, counts and comments
  of zip and tar archives, and the order and overlap of their entries,
- the **size and shape** of that input, up to truncated, overlong, nested and self-referencing streams built to
  expand without bound (compression bombs),
- the **names** an archive asks kompress to create on disk.

The properties that must hold are the correctness of every decoded byte, the integrity checks of every format, the
confinement of every extracted entry below its target directory, the availability of the application under hostile
input, and the safety of `toString` output and exception messages.

kompress defends against this attacker with decoders that are strict and verify every checksum, limits with hard
ceilings on output, ratio, metadata, members, windows, entries, names and sizes (`DecompressionLimits` and the limits
of each archive format), entry paths that cannot leave their directory (`EntryPath`), extraction that runs confined
below an empty directory of a katalog disk, never follows or creates a link and never overwrites a file, and text from
the input that is escaped through `SafeText` of Kore. Its codecs are written in Kotlin and allocate memory only within
the limits, so the same input behaves the same on every target.

What is not covered:

- **Checksums are no authentication.** CRC-32 and Adler-32 detect accidents, not an attacker, who can recompute them.
  Data that must be authentic is signed or authenticated before it is decompressed, for example with krypt.
- **Compression leaks length.** Compressing secrets together with data an attacker chooses, as in CRIME and BREACH,
  lets the attacker learn the secrets from the compressed size. kompress cannot prevent this; do not compress secrets
  together with attacker-controlled data.
- **A shared target directory.** Extraction requires an empty directory and must not run while another process writes
  into it.
- **Encrypted zip entries** are refused, never decrypted.

## Security Practices

- Every decoder has hostile tests: input truncated at every position, corrupt and oversized input, every limit at the
  limit and one past it, and compression bombs.
- Every encoder is deterministic and checked against the reference tools.
- The build is reproducible, every dependency is locked and verified by signature or checksum, and the pipeline scans
  for vulnerabilities, secrets and licenses on every build.
