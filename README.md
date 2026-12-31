# Penut Flow

Minimal offline voice typing overlay for Android powered by Telegram's [TinyASR](https://github.com/dkaraush/tinyasr) engine.

## Features

- **On-device speech recognition**: Runs Telegram TinyASR (`INT4` Zipformer/Zapformer + Silero VAD + optional `tinypar` paragraph formatting) locally on the phone CPU with big-core pinning.
- **No languages bundled**: Ships lean with zero language packs pre-installed. Download any of the 38 packs (75+ languages & script variants, ~30–38 MB each) on demand from inside the app.
- **Floating overlay**: Minimal draggable, edge-snapping pill over other apps with reactive waveform bars and a single-line live preview.
- **Direct text insertion**: Inserts dictated text at the cursor via Accessibility Service, with automatic clipboard fallback.
- **First-start permission setup**: Guides through Microphone, Overlay, Run in Background (battery optimization exemption), Notifications, and optional Auto-insert.
- **Minimal UI**: Obsidian & muted warm-sand palette, vector icons only, compact labels.

## Building Locally

Requirements: JDK 21, Android SDK 35, NDK `27.3.13750724`, CMake `3.22.1`, Rust stable with `aarch64-linux-android` and `x86_64-linux-android`.

```bash
./scripts/build-native.sh
./gradlew assembleRelease -PsplitApks=true
```

## GitHub Actions & Releases

The workflow at [.github/workflows/build.yml](.github/workflows/build.yml):

1. Cross-compiles the vendored `native/tinyasr` Rust crate for `arm64-v8a` and `x86_64`.
2. Builds `arm64-v8a`, `x86_64`, and `universal` release APKs with SHA-256 checksums.
3. Uploads APKs as workflow artifacts on every push to `main` and pull request.
4. Publishes a GitHub Release automatically on pushing a `v*` tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`) or running the workflow manually with `publish_release: true`.

### Optional Release Signing Secrets

If not configured, APKs are signed with the CI debug keystore so they remain directly installable. For production upgrades with a stable key, add these repository secrets:

- `PENUT_KEYSTORE_BASE64`
- `PENUT_KEYSTORE_PASSWORD`
- `PENUT_KEY_ALIAS`
- `PENUT_KEY_PASSWORD`

## License & Attribution

TinyASR inference engine (`native/tinyasr`) is © Telegram Messenger / contributors, Apache License 2.0. Language packs, Silero VAD (MIT), and `tinypar` (Apache-2.0) are downloaded on demand from `TelegramMessenger/TinyASR` (Hugging Face) with `dkaraush/tinyasr` (GitHub) as fallback.
