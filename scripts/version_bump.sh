#!/bin/bash
# @MadeByLLM("gpt-6.3-astra")
set -eu

if [[ $# -gt 2 || ${1:-version.app} != version.app ||
      ${2:-version.properties} != version.properties ]]; then
  echo "Only application bumps are supported. See scripts/release.py bump --help." >&2
  exit 2
fi
exec python3 "$(dirname "$0")/release.py" bump
