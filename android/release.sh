#!/usr/bin/env bash
#
# Builds signed per-ABI APKs and publishes them as a GitHub release that the
# app's own updater picks up.
#
#   ./release.sh 2.1 notes.md          build, then publish android-v2.1
#   ./release.sh 2.1 notes.md --build-only
#
# The version is written into app/build.gradle.kts; commit that afterwards.
# Releases are tagged android-v<version> because this repository's releases
# also carry the macOS app, and the updater only looks at android-v tags.
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="maqbool-dev/grabby"
GRADLE_FILE="$ROOT/app/build.gradle.kts"
DIST="$ROOT/../dist-android"

fail() { printf "\033[1;31merror:\033[0m %s\n" "$*" >&2; exit 1; }
step() { printf "\033[1;34m==>\033[0m %s\n" "$*"; }

VERSION="${1:-}"
NOTES="${2:-}"
BUILD_ONLY=0
[[ "${3:-}" == "--build-only" ]] && BUILD_ONLY=1

[[ "$VERSION" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]] || fail "usage: ./release.sh <version, e.g. 2.1> <notes.md> [--build-only]"
[[ -n "$NOTES" && -f "$NOTES" ]] || fail "release notes file required: the first lines show on the in-app update card"
[[ -f "$ROOT/keystore.properties" ]] || fail "keystore.properties missing — an unsigned APK can't update an installed copy"

# 2.1 -> 20100, 2.1.3 -> 20103: always increases with the version.
IFS=. read -r MAJOR MINOR PATCH <<< "$VERSION"
CODE=$(( MAJOR * 10000 + MINOR * 100 + ${PATCH:-0} ))
CURRENT=$(grep -oE 'versionCode = [0-9]+' "$GRADLE_FILE" | grep -oE '[0-9]+')
(( CODE > CURRENT )) || fail "versionCode $CODE must be above the current $CURRENT, or Android won't treat it as an update"

if [[ -z "${JAVA_HOME:-}" ]] && command -v brew >/dev/null; then
  JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"; export JAVA_HOME
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

step "Setting version $VERSION (code $CODE)"
sed -i '' -E "s/versionCode = [0-9]+/versionCode = $CODE/; s/versionName = \"[^\"]+\"/versionName = \"$VERSION\"/" "$GRADLE_FILE"

step "Building signed release APKs"
(cd "$ROOT" && ./gradlew --no-daemon -q assembleRelease)

OUT="$ROOT/app/build/outputs/apk/release"
mkdir -p "$DIST"
ASSETS=()
for pair in "arm64-v8a:arm64" "armeabi-v7a:armv7" "x86_64:x86_64" "universal:universal"; do
  abi="${pair%%:*}"; name="${pair##*:}"
  src="$OUT/app-$abi-release.apk"
  [[ -f "$src" ]] || fail "missing $src"
  dst="$DIST/Grabby-$VERSION-$name.apk"
  cp "$src" "$dst"
  ASSETS+=("$dst")
done

# Every asset must carry the same certificate as the installed app, or the
# update is refused on the phone.
SIGNER="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)/apksigner"
for apk in "${ASSETS[@]}"; do
  "$SIGNER" verify --print-certs "$apk" | grep -q "CN=Grabby" || fail "$(basename "$apk") isn't signed with the Grabby key"
done
step "Built and verified:"
for apk in "${ASSETS[@]}"; do printf "    %s  %s\n" "$(du -h "$apk" | cut -f1)" "$(basename "$apk")"; done

if [[ "$BUILD_ONLY" -eq 1 ]]; then exit 0; fi

step "Publishing android-v$VERSION"
gh release create "android-v$VERSION" "${ASSETS[@]}" \
  --repo "$REPO" \
  --title "Grabby $VERSION for Android" \
  --notes-file "$NOTES"

step "Done: https://github.com/$REPO/releases/tag/android-v$VERSION"
echo "    Commit the version bump in app/build.gradle.kts."
