#!/usr/bin/env python3
# @MadeByLLM("gpt-6.3-astra")
"""Build and publish signed TGX-Next APKs from a local checkout."""

import argparse
import asyncio
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from html import escape
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
COUNTER = Path("version.tgx-next.properties")
ARCHIVE = Path("builds")
NOTES = Path("release-notes")
MAX_NOTES_LENGTH = 750
REPO = "TGX-Next/Telegram-X"
CHANNEL = "@tgxnext"


def require(condition, message):
  if not condition:
    raise ValueError(message)


def run(*args):
  return subprocess.check_output(args, text=True).strip()


def properties(path):
  result = {}
  for line in path.read_text().splitlines():
    if line.strip() and not line.lstrip().startswith(("#", "!")) and "=" in line:
      name, value = line.split("=", 1)
      result[name.strip()] = value.strip()
  return result


def clean_head():
  require(run("git", "branch", "--show-current") == "main", "Switch to main first.")
  require(not run("git", "status", "--porcelain", "--ignore-submodules=none"),
          "Commit or set aside local changes first, including submodules.")
  return run("git", "rev-parse", "HEAD")


# @MadeByLLM("gpt-6.2-sol")
def bump(floor, notes=None):
  commit = clean_head()
  previous = int(properties(COUNTER)["version.app"])
  upstream = int(properties(Path("version.properties"))["version.app"])
  number = max(previous + 1, floor + 1, upstream)
  require(0 < number <= 2099999, "Invalid Android build number.")
  original = COUNTER.read_text()
  updated, count = re.subn(r"(?m)^version\.app=\d+$", f"version.app={number}", original)
  require(count == 1, "Expected one fork version.")
  notes_path = NOTES / f"{number}.txt"
  files = [str(COUNTER)]
  if notes is not None:
    require(not notes_path.exists(), f"Release notes already exist at {notes_path}.")
    notes = notes.read_text(encoding="utf-8").strip()
    require(notes, "Release notes must contain text.")
    check_notes_length(notes)
  try:
    if notes is not None:
      notes_path.write_text(notes + "\n", encoding="utf-8")
      subprocess.run(["git", "add", "--", str(notes_path)], check=True)
      files.append(str(notes_path))
    COUNTER.write_text(updated)
    subprocess.run(["git", "commit", "--only", "-m", f"Bump TGX-Next build to {number}",
                    "-m", f"Prepare the signed APK based on Telegram X build {upstream}.",
                    "--", *files], check=True)
  except (OSError, subprocess.CalledProcessError):
    if run("git", "rev-parse", "HEAD") == commit:
      if COUNTER.read_text() == updated:
        COUNTER.write_text(original)
      if notes is not None and notes_path.exists():
        if str(notes_path) in files:
          subprocess.run(["git", "restore", "--staged", "--", str(notes_path)], check=True)
        notes_path.unlink()
    raise
  print(clean_head())


def checksum(apk):
  with apk.open("rb") as file:
    return hashlib.file_digest(file, "sha256").hexdigest()


def store(path, data):
  temporary = path.with_suffix(".tmp")
  temporary.write_text(json.dumps(data, indent=2) + "\n")
  temporary.replace(path)


def artifact(directory):
  data = json.loads((directory / "release.json").read_text())
  require(Path(data["file"]).name == data["file"] and data["file"].endswith(".apk"),
          "Invalid archived APK name.")
  apk = directory / data["file"]
  digest = checksum(apk)
  require(data["commit"] == directory.name and digest == data["sha256"]
          and apk.with_suffix(".apk.sha256").read_text() == f"{digest}  {apk.name}\n",
          "Release metadata or checksum mismatch.")
  return data, apk


def build():
  commit = clean_head()
  destination = ARCHIVE / commit
  if destination.exists():
    print(artifact(destination)[1])
    return
  number = int(properties(COUNTER)["version.app"])
  local = properties(Path("local.properties"))
  require(local.get("keystore.file") and local.get("app.disable_signing") != "true"
          and local.get("app.experimental") != "true" and local.get("app.id")
          and not local["app.id"].startswith(("org.example.", "com.example.")),
          "Configure a production app ID and release keystore in local.properties.")
  require(int(local.get("app.version", "0")) <= 0, "Remove the app.version override.")
  subprocess.run(["./gradlew", ":app:assembleLatestRelease", "-Pabi=arm64"], check=True)
  require(clean_head() == commit, "Checkout changed during build.")
  output = Path("app/build/outputs/apk/latest/release")
  metadata = json.loads((output / "output-metadata.json").read_text())
  element, = metadata["elements"]
  version = element["versionName"].removesuffix("-arm64-v8a")
  name = element["outputFile"]
  require(metadata["variantName"] == "latestRelease"
          and metadata["applicationId"] == local["app.id"]
          and element["versionCode"] == number * 1000 + 502
          and re.fullmatch(rf"\d+\.\d+\.\d+\.{number}", version)
          and name.endswith(f"-{version}-arm64-v8a.apk") and Path(name).name == name,
          "Unexpected release output or version.")
  tools = Path(local["sdk.dir"]) / "build-tools"
  tools /= properties(Path("version.properties"))["version.build_tools"]
  with tempfile.TemporaryDirectory(dir=ARCHIVE) as staging:
    apk = Path(staging) / name
    shutil.copyfile(output / name, apk)
    subprocess.run([tools / "apksigner", "verify", apk], check=True)
    digest = checksum(apk)
    apk.with_suffix(".apk.sha256").write_text(f"{digest}  {name}\n")
    store(apk.parent / "release.json", {
      "commit": commit, "build": number, "version": version, "file": name,
      "versionCode": element["versionCode"], "sha256": digest
    })
    apk.parent.rename(destination)
  print(destination / name)


# @MadeByLLM("gpt-6.2-sol")
def check_notes_length(notes):
  require(len(notes.encode("utf-16-le")) // 2 <= MAX_NOTES_LENGTH,
          f"Release notes must fit within {MAX_NOTES_LENGTH} UTF-16 units.")


def release_notes(commit, number):
  path = str(NOTES / f"{number}.txt")
  if not run("git", "ls-tree", "--name-only", commit, "--", path):
    return ""
  return run("git", "show", f"{commit}:{path}")


def verify_published_source(commit):
  subprocess.run(["git", "fetch", "--no-tags", "origin",
                  "refs/heads/main:refs/remotes/origin/main"], check=True)
  result = subprocess.run(["git", "merge-base", "--is-ancestor", commit, "origin/main"])
  require(result.returncode == 0, "The archived commit must be on origin/main.")


def telegram_caption(data, notes):
  check_notes_length(notes)
  repository = f"https://github.com/{REPO}"
  commit = escape(data["commit"])
  lines = [
    f"<b>Version</b>: <code>{escape(data['version'])}</code>",
    f'<b>Commit</b>: <a href="{repository}/commit/{commit}">{commit}</a>',
  ]
  if notes:
    lines.extend(("", "<b>What's new</b>", escape(notes)))
  lines.extend(("", f"<b>SHA-256</b>: <code>{escape(data['sha256'])}</code>", "#apk"))
  return "\n".join(lines)


async def publish(commit, retry, message_id):
  from telethon import TelegramClient
  from telethon.sessions import MemorySession

  require(re.fullmatch("[0-9a-f]{7,40}", commit), "Specify a commit SHA.")
  directory = ARCHIVE / run("git", "rev-parse", "--verify", commit + "^{commit}")
  data, apk = artifact(directory)
  state = directory / "release.json"
  if data.get("message_id"):
    print(f"https://t.me/tgxnext/{data['message_id']}")
    return
  if data.get("sending"):
    require(retry or message_id, "Check @tgxnext, then pass --message-id ID if posted "
            "or --retry-telegram if absent.")
  else:
    require(not (retry or message_id), "No uncertain Telegram send to resolve.")
  if message_id is None:
    caption = telegram_caption(data, release_notes(data["commit"], data["build"]))
    verify_published_source(data["commit"])
  local = properties(Path("local.properties"))
  client = TelegramClient(
    MemorySession(), int(local["telegram.api_id"]), local["telegram.api_hash"]
  )
  token = os.environ.get("TGX_RELEASE_BOT_TOKEN")
  require(token, "Set TGX_RELEASE_BOT_TOKEN.")
  await client.start(bot_token=token)
  try:
    channel = await client.get_entity(CHANNEL)
    require(channel.broadcast and channel.admin_rights and channel.admin_rights.post_messages,
            f"Bot needs posting rights in {CHANNEL}.")
    if message_id is not None:
      message = await client.get_messages(channel, ids=message_id)
      require(message and message.file and message.file.name == apk.name
              and data["commit"] in message.raw_text, "Post does not match this build.")
    else:
      uploaded = await client.upload_file(str(apk), file_name=apk.name)
      data["sending"] = True
      store(state, data)
      message = await client.send_file(channel, uploaded, force_document=True,
                                       caption=caption, parse_mode="html")
    data["message_id"] = message.id
    data.pop("sending", None)
    store(state, data)
    print(f"https://t.me/tgxnext/{message.id}")
  finally:
    await client.disconnect()


def main():
  os.chdir(ROOT)
  parser = argparse.ArgumentParser(description=__doc__)
  commands = parser.add_subparsers(dest="command", required=True)
  bump_parser = commands.add_parser("bump", help="Commit the next fork build number locally")
  bump_parser.add_argument("--last-distributed", type=int, default=0)
  bump_parser.add_argument("--notes", type=Path, help="UTF-8 release notes to post with the APK")
  commands.add_parser("build", help="Archive a signed APK for HEAD")
  publish_parser = commands.add_parser("publish", help="Publish an archived build")
  publish_parser.add_argument("sha")
  recovery = publish_parser.add_mutually_exclusive_group()
  recovery.add_argument("--retry-telegram", action="store_true")
  recovery.add_argument("--message-id", type=int)
  args = parser.parse_args()
  ARCHIVE.mkdir(exist_ok=True)
  lock = ARCHIVE / ".release-lock"
  require(not lock.exists(), "Release already running. Check builds/.release-lock.")
  lock.mkdir()
  try:
    if args.command == "bump":
      bump(args.last_distributed, args.notes)
    elif args.command == "build":
      build()
    else:
      asyncio.run(publish(args.sha, args.retry_telegram, args.message_id))
  finally:
    lock.rmdir()


if __name__ == "__main__":
  try:
    main()
  except (ValueError, KeyError, OSError, ImportError, subprocess.CalledProcessError) as error:
    sys.exit(f"Release failed: {error}")
