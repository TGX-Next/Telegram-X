<h1 align="center">Telegram X – Next</h1>

<p align="center">
  <img src="./images/feature.png" alt="Telegram X logo on a blue illustrated background" />
</p>

<p align="center">
  <a href="./docs/ANDROID_13_ARM64.md">
    <img src="https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android"
      alt="Android 13 and newer" />
  </a>
  <a href="./docs/ANDROID_13_ARM64.md">
    <img src="https://img.shields.io/badge/ABI-arm64--v8a-2787C8" alt="arm64-v8a" />
  </a>
  <a href="./LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-2787C8" alt="GPL 3.0 license" />
  </a>
</p>

**Telegram X – Next (TGX-Next)** is a free and open-source [Telegram](https://telegram.org/)
client for Android, based on Telegram X and powered by [TDLib](https://core.telegram.org/tdlib).
The fork brings CameraX to in-app capture and extends forum topic controls while keeping the
chat interface and themes familiar to Telegram X users.

## Navigation

- [Build and install TGX-Next](#build)
- [Report a bug or suggest a feature](https://github.com/TGX-Next/Telegram-X/issues)
- Project documentation
  - [Android 13 and arm64 migration](docs/ANDROID_13_ARM64.md)
  - [CameraX migration](docs/CAMERAX_MIGRATION.md)
  - [Contributor guide](docs/GUIDE.md)
- [Telegram X upstream](https://github.com/TGX-Android/Telegram-X#readme)
  - [Official Telegram X on Google Play][upstream-play]
  - [Official APKs and build information][upstream-builds]
  - [Official APK checksum bot][upstream-checksums]

## Features

<img src="./images/utya-duck.png" align="right" width="25%"
  alt="Utya the duck holding a paper plane" />

**Chat folders and multiple accounts.** Group conversations into folders and switch accounts
from the same app.

**Forum topic controls.** Forward messages directly into a topic, select several topics at
once, and manage their notifications from the forum.

**CameraX capture.** Take photos, record videos and round video messages, or scan a QR code in
the app. The system camera is also available for photos and regular videos.

**Privacy settings.** Lock the app with a passcode, review active sessions, and control who can
see your phone number or add you to groups.

**Themes and chat styles.** Choose Modern or Bubbles, set a chat text size, or import a custom
`.tgx-theme` file.

## Build

### Tech stack

- [TDLib](https://core.telegram.org/tdlib) connects the app to the Telegram API over MTProto.
- Java and Kotlin power the native Android interface. [App source](app/src/main)
- CameraX handles in-app capture. [Camera implementation](docs/CAMERAX_MIGRATION.md)
- C and C++ libraries handle media and calls, with Rust used by tlottie for animated stickers
  and emoji. [Native source](app/jni)

### Requirements

- Android 13 or later (API 33+) on `arm64-v8a`. The Gradle build flavor is `latest`.
- JDK 25, Git with Git LFS, and [rustup](https://rustup.rs/).
- `wget` and `unzip` for the Android command-line tools installer. The SDK, NDK, CMake, and
  Rust versions are pinned in [version.properties](version.properties).

<details>
<summary>Host-specific setup</summary>

- **macOS.** With Homebrew, use `brew install git git-lfs openjdk@25 rustup wget`.
- **Linux.** Install GCC to link Rust build scripts and generate Opus DNN weights.
- **Windows.** Run the setup scripts in [MSYS2](https://www.msys2.org/) UCRT64 with Git LFS,
  GCC, Perl, Make, and diffutils. Set `msys2.dir` in `local.properties` before building.

</details>

### Build and install a debug APK

```shell
git lfs install
git clone --recursive https://github.com/TGX-Next/Telegram-X tgx
cd tgx
scripts/setup-rust.sh
scripts/setup.sh
```

If you already cloned without submodules, run `git submodule update --init --recursive` before
setup. `scripts/setup.sh` installs the Android toolchain and prompts for app configuration if
`local.properties` is missing. Use [local.properties.sample](local.properties.sample) as a
reference and set `rust.dir` to the value printed by `scripts/setup-rust.sh`. Run the Rust setup
again when `version.rust` changes.

Build the debug APK with the Gradle wrapper.

```shell
./gradlew :app:assembleLatestDebug
```

To install it on a connected ARM64 device, run the install task.

```shell
./gradlew :app:installLatestDebug -Pabi=arm64
```

<details>
<summary>Build and maintenance commands</summary>

| Task | Command |
| --- | --- |
| Check submodules and Git LFS files | `./gradlew :app:validateGitSetup` |
| Run Android lint | `./gradlew :app:lintLatestDebug` |
| Check the native compiler cache | `ccache --show-stats` |
| Build without the native compiler cache | `CCACHE_DISABLE=1 ./gradlew :app:assembleLatestDebug` |

For faster C/C++ rebuilds, install [ccache](https://ccache.dev/) and put it on `PATH` before
configuring the native build. After the first compilation, matching sources, headers, and flags
can reuse cached objects. Avoid `clean` during normal development so Gradle and Ninja can
reuse their outputs.

</details>

### Publishing a build

Set `telegram.api_id` and `telegram.api_hash` in `local.properties` using your own Telegram API
credentials. [Obtain Telegram API credentials](https://core.telegram.org/api/obtaining_api_id)

For Firebase push notifications, set `google_services.file` to the `google-services.json` for
your application ID. [Firebase setup for Android](https://firebase.google.com/docs/android/setup)

<!-- @MadeByLLM("gpt-6.3-astra") -->

Use Python 3.11+ from a clean local `main` checkout. Set the production `app.id`,
`app.name` and `keystore.file` in `local.properties`. The latter points to the signing
properties file. Keep credentials and keys outside Git. Disable experimental mode and
remove any local `app.version` override.

The fork tracks its build in [version.tgx-next.properties](version.tgx-next.properties).
Each bump takes the higher of the previous fork number plus one and the integrated
Telegram X number in `version.properties`. If an earlier distribution used a higher
number than the fork counter, pass `--last-distributed N` to `bump`.

```shell
python3 scripts/release.py bump
python3 scripts/release.py build
```

The first command commits the counter locally. The second builds the signed
`latestRelease` ARM64 APK and archives it with its SHA-256 and metadata under
`builds/<commit-sha>/`. Retry a failed build on the same commit with `build`.
The [release skill](.agents/skills/tgx-release/SKILL.md) runs both commands for a
new version, including after a branch integration that increases the upstream number.
To include a changelog when bumping manually, pass `--notes /path/to/notes.txt`
with short UTF-8 notes written for users. The bump saves them in its commit message.
The publisher reads the notes from the build's version bump and puts them
in the Telegram caption with the APK. Keep them within the 750 UTF-16 unit limit.

To publish, ensure the archived commit is on `origin/main` so the commit link
in the post works. Give the bot permission to post in
`@tgxnext` and set `TGX_RELEASE_BOT_TOKEN` in the environment. Telethon uses the
Telegram API credentials from `local.properties` and an in-memory MTProto bot session.
Install Telethon in a virtual environment or use [uv](https://docs.astral.sh/uv/).

```shell
# When HEAD is the archived bump commit
uv run --with telethon==1.45.0 python scripts/release.py publish "$(git rev-parse HEAD)"
```

The publisher posts the APK as a document with its version, Android compatibility,
changelog, and a `Changes from` link showing the two abbreviated commits. It compares
with the last published build recorded in the local archive. If no previous publication
is recorded, it compares with the previous fork version in Git history, when available.
The SHA-256 is available in the local archive.
Keep the archive and retry from the same machine to resume interrupted uploads.
If Telegram delivery is uncertain,
check the channel and append `--message-id ID` for an existing post or
`--retry-telegram` after confirming the post is absent.

## Contributing

Bug reports and patches for TGX-Next are welcome. Use the [issue template](docs/ISSUE_TEMPLATE.md)
for reproduction steps and the [security policy](docs/SECURITY.md) for vulnerability reports.

Read the [contributor guide](docs/GUIDE.md) and [code style](docs/CODE_STYLE.md) before making a
change. Use the [pull request checklist](docs/PULL_REQUEST_TEMPLATE.md) to document how you
verified it.

## LICENSE

Copyright © 2014 Telegram X authors. Additional work by TGX-Next contributors.

TGX-Next is licensed under the [GNU General Public License](LICENSE), version 3 or later.

```text
Copyright (C) 2014 Telegram X authors
Additional work by TGX-Next contributors

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program. If not, see <https://www.gnu.org/licenses/>.
```

Third-party components may have their own licenses. [Third-party dependencies](docs/THIRDPARTY.md)

[upstream-play]: https://play.google.com/store/apps/details?id=org.thunderdog.challegram
[upstream-builds]: https://t.me/tgx_log
[upstream-checksums]: https://t.me/tgx_bot
