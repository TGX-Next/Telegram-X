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
MAX_NOTES_LENGTH = 750
RELEASE_NOTES_HEADING = "Release notes:\n\n"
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
  command = ["git", "commit", "--only", "-m", f"Bump TGX-Next build to {number}",
             "-m", f"Prepare the signed APK based on Telegram X build {upstream}."]
  if notes is not None:
    notes = notes.read_text(encoding="utf-8").strip()
    require(notes, "Release notes must contain text.")
    check_notes_length(notes)
    command.extend(["-m", RELEASE_NOTES_HEADING + notes])
  try:
    COUNTER.write_text(updated)
    subprocess.run([*command, "--", str(COUNTER)], check=True)
  except (OSError, subprocess.CalledProcessError):
    if run("git", "rev-parse", "HEAD") == commit:
      if COUNTER.read_text() == updated:
        COUNTER.write_text(original)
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
  bump_commit = run("git", "log", "-1", "--first-parent", "--format=%H",
                    commit, "--", str(COUNTER))
  if not bump_commit:
    return ""
  message = run("git", "show", "-s", "--format=%B", bump_commit)
  _, separator, notes = message.partition("\n\n" + RELEASE_NOTES_HEADING)
  if separator:
    return notes.strip()
  # Notes from builds predating the commit-message format remain in Git history.
  legacy_path = f"release-notes/{number}.txt"
  if run("git", "ls-tree", "--name-only", bump_commit, "--", legacy_path):
    return run("git", "show", f"{bump_commit}:{legacy_path}")
  return ""


def verify_published_source(commit):
  subprocess.run(["git", "fetch", "--no-tags", "origin",
                  "refs/heads/main:refs/remotes/origin/main"], check=True)
  result = subprocess.run(["git", "merge-base", "--is-ancestor", commit, "origin/main"])
  require(result.returncode == 0, "The archived commit must be on origin/main.")


# @MadeByLLM("gpt-6")
def previous_release(commit):
  published = []
  for path in ARCHIVE.glob("*/release.json"):
    release = json.loads(path.read_text())
    previous = release["commit"]
    if release.get("message_id") and previous != commit:
      require(previous == path.parent.name and re.fullmatch("[0-9a-f]{40}", previous),
              "Invalid archived release commit.")
      published.append((release["message_id"], release["build"], previous))
  if published:
    _, number, previous = max(published)
    return number, previous

  # Archives may be local to another machine. Use the previous fork version in that case.
  bumps = run("git", "log", "-2", "--first-parent", "--format=%H",
              commit, "--", str(COUNTER)).splitlines()
  if len(bumps) == 2:
    previous = bumps[1]
    counter = run("git", "show", f"{previous}:{COUNTER}")
    number = int(re.search(r"(?m)^version\.app=(\d+)$", counter).group(1))
    return number, previous
  return None


def telegram_caption(data, notes, previous):
  check_notes_length(notes)
  repository = f"https://github.com/{REPO}"
  commit = escape(data["commit"])
  lines = [f"<b>Version</b>: <code>{escape(data['version'])}</code>"]
  if previous:
    number, base = previous
    lines.append(f'<b>Changes from {number}:</b> <a href="{repository}/compare/{base}...{commit}">'
                 f'{base[:8]}...{commit[:8]}</a>')
  else:
    lines.append(f'<b>Commit</b>: <a href="{repository}/commit/{commit}">{commit[:8]}</a>')
  lines.append("<b>Supports</b>: Android 13+ (64-bit devices)")
  if notes:
    lines.extend(("", "<b>What's new</b>", escape(notes)))
  lines.extend(("", "#apk"))
  return "\n".join(lines)


# @MadeByLLM("gpt-6")
def message_has_release_commit(message, commit):
  # Old captions display the commit; new ones carry it in the link entity.
  if commit in message.raw_text:
    return True
  repository = f"https://github.com/{REPO}"
  for entity in message.entities or ():
    url = getattr(entity, "url", "")
    if url == f"{repository}/commit/{commit}" or (
      url.startswith(f"{repository}/compare/") and url.endswith(f"...{commit}")
    ):
      return True
  return False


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
    verify_published_source(data["commit"])
    previous = previous_release(data["commit"])
    caption = telegram_caption(data, release_notes(data["commit"], data["build"]), previous)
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
              and message_has_release_commit(message, data["commit"]),
              "Post does not match this build.")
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
