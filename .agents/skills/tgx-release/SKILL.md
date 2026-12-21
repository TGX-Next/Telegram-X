---
name: tgx-release
description: Bump the TGX-Next build number, build a signed APK, retry a local build, or publish an archived APK with release notes to @tgxnext. Use for TGX-Next version bumps and releases.
---

# TGX-Next releases

<!-- @MadeByLLM("gpt-6.3-astra") -->

Follow [the publisher setup](../../../README.md#publishing-a-build). Work from local
`main`. Preserve unrelated changes. A request for a new version or bump authorizes
the dedicated local bump commit and signed build.

<!-- @MadeByLLM("gpt-6.2-sol") -->

1. Inspect the commits since the last APK published in `@tgxnext`. Find its SHA in
   the channel caption or the local archive with a recorded `message_id`. If
   neither is available, use the last fork bump and disclose that baseline. Read the relevant diffs
   and write a short English changelog for users in a temporary UTF-8 file.
   Prefer concrete changes people can see or use. Group related fixes and leave
   routine maintenance out. Use one `•` bullet per line and aim for 750 characters
   so the full notes fit in Telegram. For a maintenance-only build, describe
   the release accurately without inventing user-visible changes.
   Run `python3 scripts/release.py bump --notes /path/to/notes.txt` once to include
   the notes in the bump commit message. If the last distributed build exceeds the fork
   counter, also pass `--last-distributed N`.
2. Immediately run `python3 scripts/release.py build` on the resulting commit.
   For a build retry or a request to compile the current version, start here.
   If the build fails, report the existing bump SHA and retry on that SHA.
3. Only for an explicit publication request, run
   `python3 scripts/release.py publish <SHA>` for the requested archive. The SHA
   must already be on origin/main. Pushing main requires a separate request.
   Follow the recovery instructions in the README for interrupted uploads.

Report the version, commit, APK path, SHA-256 and validation results in Portuguese.
Include the Telegram post URL when published. Keep tokens, signing data and session material private.
