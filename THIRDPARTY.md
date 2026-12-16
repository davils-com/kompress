# Third-Party Material

## The static dictionary of Brotli

`kompress-brotli` embeds the static dictionary of 122,784 bytes and the word transforms that RFC 7932 defines in its
appendices A and B, which every Brotli decoder needs. They are data, not code; kompress embeds them unchanged, and a test
checks the SHA-256 of the dictionary that RFC 7932 states, `20e42eb1b511c21806d4d227d07e5dd06877d8ce7b3a817f378f313653f35c70`.

| Material | Used in | Source | License |
|---|---|---|---|
| The static dictionary and the transforms of Brotli | `kompress-brotli/src/commonMain` | [RFC 7932](https://www.rfc-editor.org/rfc/rfc7932), appendices A and B, identical to [google/brotli](https://github.com/google/brotli) | [MIT License](https://github.com/google/brotli/blob/master/LICENSE), Copyright 2016 Google Inc. |

The known-answer streams and archives in the tests were made with the command-line tools `gzip`, `zip`, `bsdtar` and
`brotli`; they are data, not material of those tools.

The build and the tests depend on libraries under their own licenses; `gradle/verification-metadata.xml` records each
of them, and the Trivy license scan of `./gradlew check` checks them.
