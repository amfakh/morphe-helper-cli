---
name: morphe-helper-cli
description: Download the original APK of an Android app (a specific version and build code, or the latest) with the morphe-helper-cli CLI in the helper-for-morphe fork, which reuses the Morphe Helper's source parsers (Morphe Link, APKMirror, APKPure, APKCube, Uptodown, Aptoide) and its Fast Mode, then verifies the file. Use whenever the user wants to fetch, download or find an original/stock APK, XAPK or APKM for patching, check which source has a version or build, or says "download APK X version Y", "get the original build", "which source has this version", even if they never name the CLI.
---

# Download an original APK

The tool is the `:cli` module of this repository, a fork of `rushiranpise/helper-for-morphe`. It compiles the upstream parsers in place through `:core`, so the sources behave like the Android app's Fast Mode. Nothing is installed globally.

## Build and run

```bash
# JDK 21 is required, e.g. macOS Homebrew: /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export JAVA_HOME=<path to a JDK 21>
sh ./gradlew :cli:installDist -q        # from the repository root
cli/build/install/morphe-helper-cli/bin/morphe-helper-cli <package> [flags]
```

Both the build and the launcher need `JAVA_HOME`. Rebuild only after pulling or editing the repo; `cli/build/install/morphe-helper-cli/bin/morphe-helper-cli` (`.bat` on Windows) is the binary. Only macOS has been tested.

## Flags

| Flag | Meaning |
|---|---|
| `-v VERSION`, `-c CODE` | Version name and build code. Neither given means the latest release. |
| `-s SOURCE` | One of `morphelink apkmirror apkpure apkcube uptodown aptoide`; default is every source in order. |
| `-a ABI`, `-o DIR`, `-j N` | ABI (default `arm64-v8a`), output folder, connections (default 4). |
| `--url-only` | Resolve only, print the direct URL, download nothing. |
| `--json` | One JSON object on stdout: `ok`, `source`, `versionName`, `versionCode`, `fileKind`, `url`, `path`, `size`, or `errors` and `browserLinks` on failure. Exit code 1 on failure. |
| `--browser` | Print each source's page for the request and open the first. |
| `--allow-mismatch` | Accept a source that has the version name but another build code. |
| `--policy requested\|latest\|ask` | `latest` takes the newest release and rejects one not newer than `-v`. |
| `--form-factor mobile\|tv\|wearable\|automotive`, `--file-type apk\|apks\|apkm\|xapk`, `--no-split` | Narrow the build. |
| `--codes`, `--device-code`, `--compatible`, `--hint-url` | Extra acceptable build codes, the ABI's build code, other version names, starting pages. |

Defaults live in `~/.config/morphe-helper-cli/config.json` (`sources` order and enabled set, `abi`, `connections`, `output`, `policy`); flags override it. `MORPHE_HELPER_DEBUG=1` prints the Fast Mode steps and the parsers' logs to stderr.

## What it does

1. Fast Mode walks the sources in order and takes the first one that has the exact build as a direct download. A source with the right name but another build code is skipped unless accepted. A source whose file sits behind a captcha is skipped, and its page is listed in `browserLinks`.
2. The download is segmented and resumable, then verified: the SHA-256 the source published (APKMirror and Uptodown only), package, secondary-build marker, version name, build code, form factor, and "latest is newer than requested". A failed check deletes the file and exits 1 with `rejected <source>: <reason>`.

## Limits

- APKMirror answers HTTP 403 to the CLI (Cloudflare), and Uptodown and APKCube usually sit behind a captcha. The CLI cannot pass them; give the user the `browserLinks` URL to download by hand, then check the file's package, version and build code.
- With `--policy latest`, Uptodown can return an older version than the real latest; verification rejects it only when `-v` is given.
- No negative cache, no VirusTotal scan, no history, and no min-SDK check (there is no device).
- Prompts (`--policy ask`, "use it anyway?") only appear in an interactive terminal without `--json`; elsewhere the answer is the safe default.
- Aptoide's web pages are gone, so only its API result is used.

## Reporting

Say which source delivered the file and quote its version and build code from the JSON. A file taken from a source that does not publish a hash was checked against the manifest only; say so when it matters.
