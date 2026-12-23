#!/usr/bin/env bash
# Use the same prebuilt XcodeGen on both GitHub Mac architectures.
set -euo pipefail
tmp="$(mktemp -d "$RUNNER_TEMP/daybreak-generator.XXXXXX")"
zip="$tmp/xcodegen.zip"
curl -fsSL --retry 3 --max-time 120 -o "$zip" \
  https://github.com/yonaskolb/XcodeGen/releases/download/2.49.1/xcodegen.zip
printf '%s  %s\n' 85a9fc411a8d0c1679093b9cd56f6cc4d6b360758eb8a0819cc730e10730f63b "$zip" | shasum -a 256 -c -
unzip -q "$zip" -d "$tmp"
chmod +x "$tmp/xcodegen/bin/xcodegen"
"$tmp/xcodegen/bin/xcodegen" generate
