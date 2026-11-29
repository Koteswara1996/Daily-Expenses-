#!/usr/bin/env bash
# Builds a signed release APK and update.json for publishing on GitHub Releases
# without GitHub Actions.
#
# Usage:
#   SIGNING_KEYSTORE_PATH=/path/release.jks SIGNING_STORE_PASSWORD=... \
#   SIGNING_KEY_ALIAS=dailyexpenses SIGNING_KEY_PASSWORD=... \
#   scripts/build-release.sh 1.0.0 "What's new in this version"
#
# Output (in dist/): DailyExpenses-<version>.apk and update.json.
# Then create a GitHub Release with tag v<version> and upload both files.
set -euo pipefail

VERSION="${1:?usage: scripts/build-release.sh <version like 1.2.3> [notes]}"
NOTES="${2:-Bug fixes and improvements.}"
REPO="${GITHUB_REPOSITORY:-MySoftwares1996/Daily-Expenses}"

IFS=. read -r MAJOR MINOR PATCH <<< "$VERSION"
if ! [[ "$MAJOR$MINOR$PATCH" =~ ^[0-9]+$ ]] || [ "$MINOR" -gt 99 ] || [ "$PATCH" -gt 99 ]; then
  echo "Version must look like 1.2.3 (minor and patch up to 99)" >&2; exit 1
fi
CODE=$((MAJOR * 10000 + MINOR * 100 + PATCH))
: "${SIGNING_KEYSTORE_PATH:?set SIGNING_KEYSTORE_PATH}" "${SIGNING_STORE_PASSWORD:?}" "${SIGNING_KEY_ALIAS:?}" "${SIGNING_KEY_PASSWORD:?}"

cd "$(dirname "$0")/.."
./gradlew --no-daemon testReleaseUnitTest assembleRelease \
  -PappVersionName="$VERSION" -PappVersionCode="$CODE" \
  -PupdateUrl="https://github.com/$REPO/releases/latest/download/update.json"

mkdir -p dist
APK="DailyExpenses-$VERSION.apk"
cp app/build/outputs/apk/release/app-release.apk "dist/$APK"
SHA=$(sha256sum "dist/$APK" | cut -d' ' -f1)
python3 - "$CODE" "$VERSION" "https://github.com/$REPO/releases/download/v$VERSION/$APK" "$SHA" "$NOTES" > dist/update.json <<'PY'
import json, sys
code, name, url, sha, notes = sys.argv[1:]
print(json.dumps({"versionCode": int(code), "versionName": name, "apkUrl": url, "sha256": sha, "notes": notes}, indent=2))
PY
echo "Built dist/$APK (versionCode $CODE) and dist/update.json"
